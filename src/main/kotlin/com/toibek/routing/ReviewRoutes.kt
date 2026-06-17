package com.toibek.routing

import com.toibek.dto.*
import com.toibek.services.ReviewService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.reviewRoutes(reviewService: ReviewService) {
    route("/reviews") {
        // Public — list reviews for a service
        get("/service/{serviceId}") {
            val serviceId = call.parameters["serviceId"] ?: run {
                call.respond(HttpStatusCode.BadRequest)
                return@get
            }

            val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
            val pageSize = call.request.queryParameters["pageSize"]?.toIntOrNull() ?: 20

            val reviews = reviewService.getReviewsByService(serviceId, page, pageSize)
            call.respond(reviews)
        }

        authenticate("auth-jwt") {
            post {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asString()

                if (userId == null) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@post
                }

                try {
                    val request = call.receive<CreateReviewRequest>()
                    val review = reviewService.createReview(
                        customerId = userId,
                        serviceId = request.serviceId,
                        bookingId = request.bookingId,
                        rating = request.rating,
                        title = request.title,
                        comment = request.comment
                    )

                    call.respond(HttpStatusCode.Created, review)
                } catch (e: Exception) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse(e.message ?: "Bad request"))
                }
            }

            get("/my-reviews") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asString()

                if (userId == null) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@get
                }

                val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
                val pageSize = call.request.queryParameters["pageSize"]?.toIntOrNull() ?: 20

                val reviews = reviewService.getReviewsByCustomer(userId, page, pageSize)
                call.respond(reviews)
            }

            get("/{id}") {
                val id = call.parameters["id"] ?: run {
                    call.respond(HttpStatusCode.BadRequest)
                    return@get
                }

                val review = reviewService.getReviewById(id)
                if (review == null) {
                    call.respond(HttpStatusCode.NotFound)
                    return@get
                }
                call.respond(review)
            }

            put("/{id}") {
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

                val review = reviewService.getReviewById(id)
                if (review == null) {
                    call.respond(HttpStatusCode.NotFound)
                    return@put
                }
                if (review.customerId != userId) {
                    call.respond(HttpStatusCode.Forbidden)
                    return@put
                }

                try {
                    val request = call.receive<Map<String, String?>>()
                    val rating = request["rating"]?.toIntOrNull()
                    val title = request["title"]
                    val comment = request["comment"]

                    val updated = reviewService.updateReview(id, rating, title, comment)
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

                val review = reviewService.getReviewById(id)
                if (review == null) {
                    call.respond(HttpStatusCode.NotFound)
                    return@delete
                }
                if (review.customerId != userId && role != "ADMIN") {
                    call.respond(HttpStatusCode.Forbidden)
                    return@delete
                }

                val deleted = reviewService.deleteReview(id)
                if (deleted) call.respond(HttpStatusCode.NoContent) else call.respond(HttpStatusCode.NotFound)
            }

            put("/{id}/approve") {
                val principal = call.principal<JWTPrincipal>()
                val role = principal?.payload?.getClaim("role")?.asString()
                val id = call.parameters["id"] ?: run {
                    call.respond(HttpStatusCode.BadRequest)
                    return@put
                }

                if (role != "ADMIN") {
                    call.respond(HttpStatusCode.Forbidden)
                    return@put
                }

                val approved = reviewService.approveReview(id)
                if (approved == null) {
                    call.respond(HttpStatusCode.NotFound)
                    return@put
                }
                call.respond(approved)
            }
        }
    }
}
