package com.toibek.routing

import com.toibek.dto.*
import com.toibek.dto.ErrorResponse
import com.toibek.services.AuthService
import com.toibek.services.UserService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.plugins.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.authRoutes(userService: UserService, authService: AuthService) {
    route("/auth") {
        post("/register") {
            try {
                val request = call.receive<RegisterRequest>()

                if (!request.email.matches(Regex("^[A-Za-z0-9+_.-]+@(.+)$"))) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid email format"))
                    return@post
                }

                val existingUser = userService.getUserByEmail(request.email)
                if (existingUser != null) {
                    call.respond(HttpStatusCode.Conflict, ErrorResponse("User with this email already exists"))
                    return@post
                }

                if (request.password.length < 6) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("Password must be at least 6 characters"))
                    return@post
                }

                val user = userService.createUser(
                    email = request.email,
                    password = request.password,
                    firstName = request.firstName,
                    lastName = request.lastName,
                    phone = request.phone,
                    role = request.role
                )

                val response = authService.issueSession(user, userAgent = call.request.userAgent(), ip = call.clientIp())
                call.respond(HttpStatusCode.Created, response)
            } catch (e: Exception) {
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError, ErrorResponse(e.message ?: "Registration failed"))
            }
        }

        post("/login") {
            try {
                val request = call.receive<LoginRequest>()

                val user = userService.getUserByEmail(request.email)
                if (user == null || !user.isActive) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse("Invalid credentials"))
                    return@post
                }

                val isValid = userService.verifyPassword(request.email, request.password)
                if (!isValid) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse("Invalid credentials"))
                    return@post
                }

                val response = authService.issueSession(user, userAgent = call.request.userAgent(), ip = call.clientIp())
                call.respond(response)
            } catch (e: Exception) {
                call.respond(HttpStatusCode.InternalServerError, ErrorResponse(e.message ?: "Login failed"))
            }
        }

        post("/refresh") {
            try {
                val request = call.receive<RefreshRequest>()
                if (request.refreshToken.isBlank()) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("Refresh token is required"))
                    return@post
                }
                val response = authService.refresh(
                    rawRefreshToken = request.refreshToken,
                    userAgent = call.request.userAgent(),
                    ip = call.clientIp(),
                )
                if (response == null) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse("Refresh token invalid or expired"))
                    return@post
                }
                call.respond(response)
            } catch (e: Exception) {
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError, ErrorResponse(e.message ?: "Refresh failed"))
            }
        }

        authenticate("auth-jwt") {
            post("/logout") {
                try {
                    val request = runCatching { call.receive<LogoutRequest>() }.getOrNull()
                    authService.logout(request?.refreshToken)
                    call.respond(HttpStatusCode.NoContent)
                } catch (e: Exception) {
                    call.respond(HttpStatusCode.InternalServerError, ErrorResponse(e.message ?: "Logout failed"))
                }
            }

            get("/me") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asString()

                if (userId == null) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse("Invalid token"))
                    return@get
                }

                val user = userService.getUserById(userId)
                if (user == null) {
                    call.respond(HttpStatusCode.NotFound, ErrorResponse("User not found"))
                    return@get
                }

                call.respond(user)
            }
        }
    }
}

private fun ApplicationCall.clientIp(): String? =
    request.headers["X-Forwarded-For"]?.split(",")?.firstOrNull()?.trim()
        ?: request.origin.remoteAddress
