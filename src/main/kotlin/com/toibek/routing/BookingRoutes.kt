package com.toibek.routing

import com.toibek.dto.*
import com.toibek.services.AvailabilityService
import com.toibek.services.BookingService
import com.toibek.services.NotificationService
import com.toibek.services.ServiceListingService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.datetime.LocalDate

fun Route.bookingRoutes(
    bookingService: BookingService,
    availabilityService: AvailabilityService,
    notificationService: NotificationService,
    serviceListingService: ServiceListingService,
) {
    route("/bookings") {
        authenticate("auth-jwt") {
            post {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asString()

                if (userId == null) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@post
                }

                try {
                    val request = call.receive<CreateBookingRequest>()
                    val date = try {
                        LocalDate.parse(request.date)
                    } catch (e: Exception) {
                        call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid date (use YYYY-MM-DD)"))
                        return@post
                    }

                    if (!availabilityService.isDateBookable(request.serviceId, date)) {
                        call.respond(
                            HttpStatusCode.Conflict,
                            ErrorResponse("Selected date is not available")
                        )
                        return@post
                    }

                    val booking = bookingService.createBooking(
                        customerId = userId,
                        serviceId = request.serviceId,
                        eventDate = date,
                        phone = request.phone,
                        comment = request.comment,
                        guests = request.guests
                    )

                    try {
                        val svc = serviceListingService.getServiceById(request.serviceId)
                        println("[TOIBEK_PUSH] booking created, vendorId=${svc?.vendorId}")
                        svc?.let {
                            notificationService.sendNotification(
                                userId = it.vendorId,
                                title = "Новая бронь",
                                body = "${booking.serviceTitle} • ${booking.date}",
                                type = com.toibek.models.NotificationType.BOOKING_CONFIRMED,
                                referenceId = booking.id,
                            )
                        }
                    } catch (e: Exception) {
                        println("[TOIBEK_PUSH] notify vendor failed: ${e.message}")
                        e.printStackTrace()
                    }

                    call.respond(HttpStatusCode.Created, booking)
                } catch (e: IllegalArgumentException) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse(e.message ?: "Bad request"))
                } catch (e: Exception) {
                    e.printStackTrace()
                    call.respond(HttpStatusCode.InternalServerError, ErrorResponse("Booking failed: ${e.message}"))
                }
            }

            get {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asString()

                if (userId == null) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@get
                }

                val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
                val pageSize = call.request.queryParameters["pageSize"]?.toIntOrNull() ?: 20

                val bookings = bookingService.getBookingsByCustomer(userId, page, pageSize)
                call.respond(bookings)
            }

            get("/vendor/my-incoming") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asString()
                val role = principal?.payload?.getClaim("role")?.asString()

                if (userId == null) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@get
                }
                if (role != "VENDOR" && role != "ADMIN") {
                    call.respond(HttpStatusCode.Forbidden, ErrorResponse("Only vendors"))
                    return@get
                }

                val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
                val pageSize = call.request.queryParameters["pageSize"]?.toIntOrNull() ?: 50

                val bookings = bookingService.getBookingsByVendor(userId, page, pageSize)
                call.respond(bookings)
            }

            get("/{id}") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asString()
                val role = principal?.payload?.getClaim("role")?.asString()
                val id = call.parameters["id"] ?: run {
                    call.respond(HttpStatusCode.BadRequest)
                    return@get
                }

                if (userId == null) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@get
                }

                val booking = bookingService.getBookingById(id)
                if (booking == null) {
                    call.respond(HttpStatusCode.NotFound)
                    return@get
                }

                if (booking.customerId != userId && role != "ADMIN" && role != "VENDOR") {
                    call.respond(HttpStatusCode.Forbidden)
                    return@get
                }
                call.respond(booking)
            }

            put("/{id}/status") {
                val principal = call.principal<JWTPrincipal>()
                val role = principal?.payload?.getClaim("role")?.asString()
                val id = call.parameters["id"] ?: run {
                    call.respond(HttpStatusCode.BadRequest)
                    return@put
                }

                if (role != "ADMIN" && role != "VENDOR") {
                    call.respond(HttpStatusCode.Forbidden)
                    return@put
                }

                try {
                    val request = call.receive<UpdateBookingStatusRequest>()
                    val updated = bookingService.updateBookingStatus(id, request.status)

                    if (updated == null) {
                        call.respond(HttpStatusCode.NotFound)
                        return@put
                    }

                    when (updated.status) {
                        "CONFIRMED" -> notificationService.sendBookingConfirmation(updated)
                        "CANCELLED" -> notificationService.sendNotification(
                            userId = updated.customerId,
                            title = "Бронь отменена",
                            body = "Ваша бронь \"${updated.serviceTitle}\" была отменена.",
                            type = com.toibek.models.NotificationType.BOOKING_CANCELLED,
                            referenceId = updated.id,
                        )
                        "COMPLETED" -> notificationService.sendRatingPrompt(updated)
                    }

                    call.respond(updated)
                } catch (e: Exception) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse(e.message ?: "Bad request"))
                }
            }

            put("/{id}/payment") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asString()
                val id = call.parameters["id"] ?: run {
                    call.respond(HttpStatusCode.BadRequest)
                    return@put
                }

                if (userId == null) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@put
                }

                try {
                    val request = call.receive<Map<String, String>>()
                    val paymentStatus = request["paymentStatus"] ?: run {
                        call.respond(HttpStatusCode.BadRequest, ErrorResponse("paymentStatus is required"))
                        return@put
                    }
                    val paymentId = request["paymentId"]

                    val updated = bookingService.updatePaymentStatus(id, paymentStatus, paymentId)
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
                val id = call.parameters["id"] ?: run {
                    call.respond(HttpStatusCode.BadRequest)
                    return@delete
                }

                if (userId == null) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@delete
                }

                val cancelled = bookingService.cancelBooking(id, userId)
                if (cancelled == null) {
                    call.respond(HttpStatusCode.NotFound)
                    return@delete
                }
                call.respond(cancelled)
            }
        }
    }
}
