package com.toibek.security

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.toibek.dto.UserResponse
import io.ktor.server.config.*
import java.util.*

data class AccessToken(val token: String, val expiresInSeconds: Long)

object JwtConfig {
    private lateinit var secret: String
    private lateinit var issuer: String
    private lateinit var audience: String
    private lateinit var realm: String
    private var accessTtlSeconds: Long = 900
    private var refreshTtlDays: Long = 30

    fun init(config: ApplicationConfig) {
        secret = config.property("jwt.secret").getString()
        issuer = config.property("jwt.issuer").getString()
        audience = config.property("jwt.audience").getString()
        realm = config.property("jwt.realm").getString()
        accessTtlSeconds = config.propertyOrNull("jwt.accessTtlSeconds")?.getString()?.toLong() ?: 900
        refreshTtlDays = config.propertyOrNull("jwt.refreshTtlDays")?.getString()?.toLong() ?: 30
    }

    fun generateAccessToken(user: UserResponse): AccessToken {
        val expiresAtMs = System.currentTimeMillis() + accessTtlSeconds * 1000
        val token = JWT.create()
            .withAudience(audience)
            .withIssuer(issuer)
            .withClaim("userId", user.id)
            .withClaim("email", user.email)
            .withClaim("role", user.role)
            .withExpiresAt(Date(expiresAtMs))
            .sign(Algorithm.HMAC256(secret))
        return AccessToken(token, accessTtlSeconds)
    }

    fun getSecret() = secret
    fun getIssuer() = issuer
    fun getAudience() = audience
    fun getRealm() = realm
    fun getAccessTtlSeconds() = accessTtlSeconds
    fun getRefreshTtlDays() = refreshTtlDays
}
