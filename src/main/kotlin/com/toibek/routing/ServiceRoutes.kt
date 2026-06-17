package com.toibek.routing

import com.toibek.dto.*
import com.toibek.models.AvailabilityStatus
import com.toibek.services.AvailabilityService
import com.toibek.services.ServiceListingService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

fun Route.serviceRoutes(
    serviceListingService: ServiceListingService,
    availabilityService: AvailabilityService
) {
    route("/services") {
        // Public endpoints
        get {
            val category = call.request.queryParameters["category"]
            val city = call.request.queryParameters["city"]
            val query = call.request.queryParameters["query"]
            val minPrice = call.request.queryParameters["minPrice"]?.toDoubleOrNull()
            val maxPrice = call.request.queryParameters["maxPrice"]?.toDoubleOrNull()
            val minRating = call.request.queryParameters["minRating"]?.toDoubleOrNull()
            val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
            val pageSize = call.request.queryParameters["pageSize"]?.toIntOrNull() ?: 20

            try {
                val (services, total) = serviceListingService.searchServices(
                    category = category,
                    city = city,
                    query = query,
                    minPrice = minPrice,
                    maxPrice = maxPrice,
                    minRating = minRating,
                    page = page,
                    pageSize = pageSize
                )

                call.respond(
                    ServiceSearchResponse(
                        services = services,
                        total = total,
                        page = page,
                        pageSize = pageSize
                    )
                )
            } catch (e: Exception) {
                call.respond(HttpStatusCode.InternalServerError, ErrorResponse(e.message ?: "Internal server error"))
            }
        }

        get("/{id}") {
            val id = call.parameters["id"] ?: run {
                call.respond(HttpStatusCode.BadRequest)
                return@get
            }

            val service = serviceListingService.getServiceById(id)
            if (service == null) {
                call.respond(HttpStatusCode.NotFound)
                return@get
            }
            call.respond(service)
        }

        // Public availability for the calendar widget on the client.
        // GET /services/{id}/availability?month=YYYY-MM (month optional, defaults to current month UTC).
        get("/{id}/availability") {
            val id = call.parameters["id"] ?: run {
                call.respond(HttpStatusCode.BadRequest)
                return@get
            }
            val monthParam = call.request.queryParameters["month"]

            val (year, mon) = if (monthParam == null) {
                val today = Clock.System.now().toLocalDateTime(TimeZone.UTC).date
                today.year to today.monthNumber
            } else {
                val parts = monthParam.split("-")
                val y = parts.getOrNull(0)?.toIntOrNull()
                val m = parts.getOrNull(1)?.toIntOrNull()
                if (y == null || m == null || m !in 1..12) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid month format (use YYYY-MM)"))
                    return@get
                }
                y to m
            }

            val service = serviceListingService.getServiceById(id)
            if (service == null) {
                call.respond(HttpStatusCode.NotFound)
                return@get
            }

            val response = availabilityService.getMonthAvailability(id, year, mon)
            call.respond(response)
        }

        authenticate("auth-jwt") {
            post {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asString()
                val role = principal?.payload?.getClaim("role")?.asString()

                if (userId == null) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@post
                }
                if (role != "VENDOR" && role != "ADMIN") {
                    call.respond(HttpStatusCode.Forbidden, ErrorResponse("Only vendors can create services"))
                    return@post
                }

                try {
                    val request = call.receive<CreateServiceRequest>()
                    val service = serviceListingService.createService(
                        vendorId = userId,
                        title = request.title,
                        description = request.description,
                        category = request.category,
                        city = request.city,
                        location = request.location,
                        phone = request.phone,
                        price = request.price,
                        currency = request.currency,
                        capacity = request.capacity,
                        images = request.images,
                        amenities = request.amenities
                    )
                    call.respond(HttpStatusCode.Created, service)
                } catch (e: Exception) {
                    e.printStackTrace()
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse(e.message ?: "Bad request"))
                }
            }

            put("/{id}") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asString()
                val role = principal?.payload?.getClaim("role")?.asString()
                val id = call.parameters["id"] ?: run {
                    call.respond(HttpStatusCode.BadRequest)
                    return@put
                }

                if (userId == null) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@put
                }

                val service = serviceListingService.getServiceById(id)
                if (service == null) {
                    call.respond(HttpStatusCode.NotFound)
                    return@put
                }
                if (service.vendorId != userId && role != "ADMIN") {
                    call.respond(HttpStatusCode.Forbidden)
                    return@put
                }

                try {
                    val request = call.receive<UpdateServiceRequest>()
                    val updated = serviceListingService.updateService(
                        id = id,
                        title = request.title,
                        description = request.description,
                        category = request.category,
                        city = request.city,
                        location = request.location,
                        phone = request.phone,
                        price = request.price,
                        currency = request.currency,
                        capacity = request.capacity,
                        images = request.images,
                        amenities = request.amenities,
                        isActive = request.isActive,
                        isPopular = request.isPopular
                    )
                    if (updated == null) {
                        call.respond(HttpStatusCode.NotFound)
                        return@put
                    }
                    call.respond(updated)
                } catch (e: Exception) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse(e.message ?: "Bad request"))
                }
            }

            delete("/{id}") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asString()
                val role = principal?.payload?.getClaim("role")?.asString()
                val id = call.parameters["id"] ?: run {
                    call.respond(HttpStatusCode.BadRequest)
                    return@delete
                }

                if (userId == null) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@delete
                }

                val service = serviceListingService.getServiceById(id)
                if (service == null) {
                    call.respond(HttpStatusCode.NotFound)
                    return@delete
                }
                if (service.vendorId != userId && role != "ADMIN") {
                    call.respond(HttpStatusCode.Forbidden)
                    return@delete
                }

                val deleted = serviceListingService.deleteService(id)
                if (deleted) call.respond(HttpStatusCode.NoContent) else call.respond(HttpStatusCode.NotFound)
            }

            get("/vendor/my-services") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asString()

                if (userId == null) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@get
                }

                val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
                val pageSize = call.request.queryParameters["pageSize"]?.toIntOrNull() ?: 20

                val list = serviceListingService.getServicesByVendor(userId, page, pageSize)
                call.respond(list)
            }

            // Vendor sets/overrides availability for a single date (FREE / OFF).
            // BOOKED is derived from bookings, not settable directly.
            put("/{id}/availability") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asString()
                val role = principal?.payload?.getClaim("role")?.asString()
                val id = call.parameters["id"] ?: run {
                    call.respond(HttpStatusCode.BadRequest)
                    return@put
                }

                if (userId == null) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@put
                }

                val service = serviceListingService.getServiceById(id)
                if (service == null) {
                    call.respond(HttpStatusCode.NotFound)
                    return@put
                }
                if (service.vendorId != userId && role != "ADMIN") {
                    call.respond(HttpStatusCode.Forbidden)
                    return@put
                }

                try {
                    val request = call.receive<SetAvailabilityRequest>()
                    val date = LocalDate.parse(request.date)
                    val status = AvailabilityStatus.valueOf(request.status.uppercase())
                    if (status == AvailabilityStatus.BOOKED) {
                        call.respond(
                            HttpStatusCode.BadRequest,
                            ErrorResponse("BOOKED is derived from bookings — set FREE or OFF instead")
                        )
                        return@put
                    }
                    availabilityService.setStatus(id, date, status)
                    call.respond(MessageResponse("Availability updated"))
                } catch (e: Exception) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse(e.message ?: "Bad request"))
                }
            }
        }
    }
}
