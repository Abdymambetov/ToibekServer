package com.toibek

import com.toibek.routing.*
import com.toibek.security.RefreshTokenService
import com.toibek.services.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Application.configureRouting(
    imageService: ImageService,
    notificationService: NotificationService
) {
    val config = environment.config

    val userService = UserService()
    val refreshTokenService = RefreshTokenService()
    val authService = AuthService(userService, refreshTokenService)
    val serviceListingService = ServiceListingService()
    val availabilityService = AvailabilityService()
    val bookingService = BookingService()
    val reviewService = ReviewService()
    val paymentService = PaymentService().apply { init(config) }
    val vendorApplicationService = VendorApplicationService(userService)

    routing {
        get("/") {
            call.respond(mapOf("status" to "ok", "service" to "ToiBek API"))
        }

        authRoutes(userService, authService)
        userRoutes(userService)
        serviceRoutes(serviceListingService, availabilityService)
        bookingRoutes(bookingService, availabilityService, notificationService, serviceListingService)
        reviewRoutes(reviewService)
        paymentRoutes(paymentService, bookingService)
        webhookRoutes(paymentService, bookingService, notificationService)
        imageRoutes(imageService, serviceListingService)
        notificationRoutes(notificationService)
        vendorApplicationRoutes(vendorApplicationService, notificationService, userService)
        seedRoutes()
    }
}
