package com.toibek.routing

import com.toibek.dto.*
import com.toibek.services.ImageService
import com.toibek.services.ServiceListingService
import io.ktor.http.*
import io.ktor.http.content.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.io.File

fun Route.imageRoutes(imageService: ImageService, serviceListingService: ServiceListingService) {
    // Public route to serve uploaded files
    route("/uploads") {
        get("/{subdirectory}/{filename}") {
            val subdirectory = call.parameters["subdirectory"] ?: run {
                call.respond(HttpStatusCode.BadRequest)
                return@get
            }
            val filename = call.parameters["filename"] ?: run {
                call.respond(HttpStatusCode.BadRequest)
                return@get
            }

            if (subdirectory !in listOf("services", "users", "general")) {
                call.respond(HttpStatusCode.Forbidden)
                return@get
            }

            val file = File("uploads/$subdirectory/$filename")
            if (!file.exists() || !file.isFile) {
                call.respond(HttpStatusCode.NotFound)
                return@get
            }

            val contentType = when (filename.substringAfterLast('.').lowercase()) {
                "jpg", "jpeg" -> ContentType.Image.JPEG
                "png" -> ContentType.Image.PNG
                "webp" -> ContentType("image", "webp")
                "gif" -> ContentType.Image.GIF
                else -> ContentType.Application.OctetStream
            }

            val fileBytes = file.readBytes()
            call.respondBytes(fileBytes, contentType)
        }
    }

    route("/images") {
        authenticate("auth-jwt") {
            // Upload one or more images for a service
            post("/services/{serviceId}") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asString()
                val role = principal?.payload?.getClaim("role")?.asString()
                val serviceId = call.parameters["serviceId"] ?: run {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("Service ID required"))
                    return@post
                }

                if (userId == null) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@post
                }

                val service = serviceListingService.getServiceById(serviceId)
                if (service == null) {
                    call.respond(HttpStatusCode.NotFound, ErrorResponse("Service not found"))
                    return@post
                }
                if (service.vendorId != userId && role != "ADMIN") {
                    call.respond(HttpStatusCode.Forbidden, ErrorResponse("Not authorized to upload images for this service"))
                    return@post
                }

                try {
                    val multipartData = call.receiveMultipart()
                    val uploadedImages = mutableListOf<com.toibek.services.ImageUploadResult>()

                    multipartData.forEachPart { part ->
                        when (part) {
                            is PartData.FileItem -> {
                                val fileName = part.originalFileName ?: "image"
                                val contentType = part.contentType?.toString() ?: "application/octet-stream"

                                val validation = imageService.validateImageFile(
                                    fileName = fileName,
                                    contentType = contentType,
                                    size = part.headers[HttpHeaders.ContentLength]?.toLongOrNull() ?: 0L
                                )

                                if (!validation.isValid) {
                                    call.respond(
                                        HttpStatusCode.BadRequest,
                                        ValidationErrorResponse(error = "Validation failed", details = validation.errors)
                                    )
                                    return@forEachPart
                                }

                                val fileBytes = part.streamProvider().readBytes()
                                val result = imageService.uploadImage(
                                    fileBytes = fileBytes,
                                    fileName = fileName,
                                    contentType = contentType,
                                    serviceId = serviceId
                                )
                                uploadedImages.add(result)
                            }
                            else -> {}
                        }
                        part.dispose()
                    }

                    if (uploadedImages.isEmpty()) {
                        call.respond(HttpStatusCode.BadRequest, ErrorResponse("No image files provided"))
                        return@post
                    }

                    call.respond(
                        HttpStatusCode.Created,
                        ImageUploadResponse(
                            message = "Images uploaded successfully",
                            images = uploadedImages.map {
                                ImageInfo(
                                    url = it.url,
                                    fileName = it.fileName,
                                    size = it.size.toLong(),
                                    contentType = it.contentType
                                )
                            }
                        )
                    )
                } catch (e: com.toibek.services.ImageUploadException) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse(e.message ?: "Upload failed"))
                } catch (e: Exception) {
                    call.respond(HttpStatusCode.InternalServerError, ErrorResponse(e.message ?: "Upload failed"))
                }
            }

            post("/users/profile") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asString()

                if (userId == null) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@post
                }

                try {
                    val multipartData = call.receiveMultipart()
                    var uploadedImage: com.toibek.services.ImageUploadResult? = null

                    multipartData.forEachPart { part ->
                        when (part) {
                            is PartData.FileItem -> {
                                val fileName = part.originalFileName ?: "image"
                                val contentType = part.contentType?.toString() ?: "application/octet-stream"

                                val validation = imageService.validateImageFile(
                                    fileName = fileName,
                                    contentType = contentType,
                                    size = part.headers[HttpHeaders.ContentLength]?.toLongOrNull() ?: 0L
                                )

                                if (!validation.isValid) {
                                    call.respond(
                                        HttpStatusCode.BadRequest,
                                        ValidationErrorResponse(error = "Validation failed", details = validation.errors)
                                    )
                                    return@forEachPart
                                }

                                val fileBytes = part.streamProvider().readBytes()
                                uploadedImage = imageService.uploadImage(
                                    fileBytes = fileBytes,
                                    fileName = fileName,
                                    contentType = contentType,
                                    userId = userId
                                )
                            }
                            else -> {}
                        }
                        part.dispose()
                    }

                    if (uploadedImage == null) {
                        call.respond(HttpStatusCode.BadRequest, ErrorResponse("No image file provided"))
                        return@post
                    }

                    call.respond(
                        HttpStatusCode.Created,
                        SingleImageUploadResponse(
                            message = "Profile image uploaded successfully",
                            image = ImageInfo(
                                url = uploadedImage!!.url,
                                fileName = uploadedImage!!.fileName,
                                size = uploadedImage!!.size.toLong(),
                                contentType = uploadedImage!!.contentType
                            )
                        )
                    )
                } catch (e: com.toibek.services.ImageUploadException) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse(e.message ?: "Upload failed"))
                } catch (e: Exception) {
                    call.respond(HttpStatusCode.InternalServerError, ErrorResponse(e.message ?: "Upload failed"))
                }
            }

            delete("/services/{serviceId}") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asString()
                val role = principal?.payload?.getClaim("role")?.asString()
                val serviceId = call.parameters["serviceId"] ?: run {
                    call.respond(HttpStatusCode.BadRequest)
                    return@delete
                }

                if (userId == null) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@delete
                }

                val imageUrl = call.request.queryParameters["url"] ?: run {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("Image URL required"))
                    return@delete
                }

                val service = serviceListingService.getServiceById(serviceId)
                if (service == null) {
                    call.respond(HttpStatusCode.NotFound)
                    return@delete
                }
                if (service.vendorId != userId && role != "ADMIN") {
                    call.respond(HttpStatusCode.Forbidden)
                    return@delete
                }

                val deleted = imageService.deleteImage(imageUrl, serviceId)
                if (deleted) {
                    call.respond(HttpStatusCode.OK, MessageResponse("Image deleted successfully"))
                } else {
                    call.respond(HttpStatusCode.NotFound, ErrorResponse("Image not found"))
                }
            }

            get("/services/{serviceId}") {
                val serviceId = call.parameters["serviceId"] ?: run {
                    call.respond(HttpStatusCode.BadRequest)
                    return@get
                }

                val images = imageService.getServiceImages(serviceId)
                call.respond(ImagesListResponse(images = images))
            }
        }
    }
}
