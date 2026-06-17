package com.toibek.routing

import com.toibek.dto.CreateVendorApplicationRequest
import com.toibek.dto.ErrorResponse
import com.toibek.dto.RejectApplicationRequest
import com.toibek.models.NotificationType
import com.toibek.models.UserRole
import com.toibek.services.NotificationService
import com.toibek.services.UserService
import com.toibek.services.VendorApplicationService
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route

private val ALLOWED_CATEGORIES = setOf("RESTAURANT", "ARTIST", "HOST", "DECORATION", "EQUIPMENT")

fun Route.vendorApplicationRoutes(
    service: VendorApplicationService,
    notificationService: NotificationService,
    userService: UserService,
) {
    route("/vendor") {
        authenticate("auth-jwt") {

            post("/apply") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asString()
                    ?: return@post call.respond(HttpStatusCode.Unauthorized)

                try {
                    val request = call.receive<CreateVendorApplicationRequest>()

                    val category = request.category.uppercase()
                    if (category !in ALLOWED_CATEGORIES) {
                        return@post call.respond(
                            HttpStatusCode.BadRequest,
                            ErrorResponse("Недопустимая категория. Доступно: ${ALLOWED_CATEGORIES.joinToString()}")
                        )
                    }
                    if (request.name.isBlank() || request.organization.isBlank() ||
                        request.phone.isBlank() || request.city.isBlank() ||
                        request.description.isBlank()
                    ) {
                        return@post call.respond(
                            HttpStatusCode.BadRequest,
                            ErrorResponse("Заполните все обязательные поля")
                        )
                    }

                    val application = service.submit(
                        userId = userId,
                        name = request.name.trim(),
                        organization = request.organization.trim(),
                        phone = request.phone.trim(),
                        city = request.city.trim(),
                        address = request.address?.trim()?.ifBlank { null },
                        category = category,
                        description = request.description.trim(),
                        instagram = request.instagram?.trim()?.ifBlank { null }
                    )

                    try {
                        val admins = userService.getUserIdsByRole(UserRole.ADMIN)
                        println("[TOIBEK_PUSH] notifying ${admins.size} admin(s) about new application")
                        for (adminId in admins) {
                            notificationService.sendNotification(
                                userId = adminId,
                                title = "Новая заявка партнёра",
                                body = "${application.name} (${application.organization}) подал заявку",
                                type = NotificationType.VENDOR_APPLICATION_NEW,
                                referenceId = application.id,
                            )
                        }
                    } catch (e: Exception) {
                        println("[TOIBEK_PUSH] notify admins failed: ${e.message}")
                        e.printStackTrace()
                    }

                    call.respond(HttpStatusCode.Created, application)
                } catch (e: IllegalStateException) {
                    call.respond(HttpStatusCode.Conflict, ErrorResponse(e.message ?: "Conflict"))
                } catch (e: Exception) {
                    e.printStackTrace()
                    call.respond(
                        HttpStatusCode.InternalServerError,
                        ErrorResponse(e.message ?: "Не удалось создать заявку")
                    )
                }
            }

            get("/applications/me") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asString()
                    ?: return@get call.respond(HttpStatusCode.Unauthorized)

                val application = service.getMyLatest(userId)
                if (application == null) {
                    call.respond(HttpStatusCode.NoContent)
                } else {
                    call.respond(application)
                }
            }

            get("/applications") {
                val principal = call.principal<JWTPrincipal>()
                val role = principal?.payload?.getClaim("role")?.asString()
                if (role != "ADMIN") {
                    return@get call.respond(HttpStatusCode.Forbidden)
                }

                val statusParam = call.request.queryParameters["status"]
                val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
                val pageSize = call.request.queryParameters["pageSize"]?.toIntOrNull() ?: 50

                call.respond(service.listByStatus(statusParam, page, pageSize))
            }

            put("/applications/{id}/approve") {
                val principal = call.principal<JWTPrincipal>()
                val role = principal?.payload?.getClaim("role")?.asString()
                if (role != "ADMIN") {
                    return@put call.respond(HttpStatusCode.Forbidden)
                }

                val id = call.parameters["id"]
                    ?: return@put call.respond(HttpStatusCode.BadRequest)

                try {
                    val application = service.approve(id)
                    try {
                        notificationService.sendNotification(
                            userId = application.userId,
                            title = "Заявка одобрена!",
                            body = "Вы стали партнёром Toibek. Войдите снова — откроется панель партнёра.",
                            type = NotificationType.VENDOR_APPLICATION_APPROVED,
                            referenceId = application.id,
                        )
                    } catch (e: Exception) {
                        println("[TOIBEK_PUSH] notify applicant about approval failed: ${e.message}")
                    }
                    call.respond(application)
                } catch (e: IllegalArgumentException) {
                    call.respond(HttpStatusCode.NotFound, ErrorResponse(e.message ?: "Not found"))
                } catch (e: IllegalStateException) {
                    call.respond(HttpStatusCode.Conflict, ErrorResponse(e.message ?: "Conflict"))
                } catch (e: Exception) {
                    e.printStackTrace()
                    call.respond(
                        HttpStatusCode.InternalServerError,
                        ErrorResponse(e.message ?: "Не удалось одобрить заявку")
                    )
                }
            }

            put("/applications/{id}/reject") {
                val principal = call.principal<JWTPrincipal>()
                val role = principal?.payload?.getClaim("role")?.asString()
                if (role != "ADMIN") {
                    return@put call.respond(HttpStatusCode.Forbidden)
                }

                val id = call.parameters["id"]
                    ?: return@put call.respond(HttpStatusCode.BadRequest)

                try {
                    val request = call.receive<RejectApplicationRequest>()
                    if (request.adminComment.isBlank()) {
                        return@put call.respond(
                            HttpStatusCode.BadRequest,
                            ErrorResponse("Комментарий обязателен")
                        )
                    }
                    val application = service.reject(id, request.adminComment.trim())
                    try {
                        notificationService.sendNotification(
                            userId = application.userId,
                            title = "Заявка отклонена",
                            body = "Причина: ${application.adminComment ?: request.adminComment.trim()}",
                            type = NotificationType.VENDOR_APPLICATION_REJECTED,
                            referenceId = application.id,
                        )
                    } catch (e: Exception) {
                        println("[TOIBEK_PUSH] notify applicant about rejection failed: ${e.message}")
                    }
                    call.respond(application)
                } catch (e: IllegalArgumentException) {
                    call.respond(HttpStatusCode.NotFound, ErrorResponse(e.message ?: "Not found"))
                } catch (e: IllegalStateException) {
                    call.respond(HttpStatusCode.Conflict, ErrorResponse(e.message ?: "Conflict"))
                } catch (e: Exception) {
                    e.printStackTrace()
                    call.respond(
                        HttpStatusCode.InternalServerError,
                        ErrorResponse(e.message ?: "Не удалось отклонить заявку")
                    )
                }
            }
        }
    }
}
