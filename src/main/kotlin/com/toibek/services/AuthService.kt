package com.toibek.services

import com.toibek.dto.AuthResponse
import com.toibek.dto.UserResponse
import com.toibek.security.JwtConfig
import com.toibek.security.RefreshTokenService

class AuthService(
    private val userService: UserService,
    private val refreshTokenService: RefreshTokenService,
) {

    suspend fun issueSession(
        user: UserResponse,
        userAgent: String? = null,
        ip: String? = null,
    ): AuthResponse {
        val access = JwtConfig.generateAccessToken(user)
        val refresh = refreshTokenService.issue(user.id, userAgent, ip)
        return AuthResponse(
            accessToken = access.token,
            refreshToken = refresh,
            expiresIn = access.expiresInSeconds,
            user = user,
        )
    }

    suspend fun refresh(
        rawRefreshToken: String,
        userAgent: String? = null,
        ip: String? = null,
    ): AuthResponse? {
        val result = refreshTokenService.rotate(rawRefreshToken, userAgent, ip)
        if (result !is RefreshTokenService.RotateResult.Success) return null
        val user = userService.getUserById(result.userId) ?: run {
            refreshTokenService.revoke(result.newRefreshToken)
            return null
        }
        if (!user.isActive) {
            refreshTokenService.revokeAllForUser(user.id)
            return null
        }
        val access = JwtConfig.generateAccessToken(user)
        return AuthResponse(
            accessToken = access.token,
            refreshToken = result.newRefreshToken,
            expiresIn = access.expiresInSeconds,
            user = user,
        )
    }

    suspend fun logout(rawRefreshToken: String?) {
        if (rawRefreshToken.isNullOrBlank()) return
        refreshTokenService.revoke(rawRefreshToken)
    }
}
