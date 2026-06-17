package com.toibek.models

import org.jetbrains.exposed.dao.id.UUIDTable
import org.jetbrains.exposed.sql.kotlin.datetime.timestamp
import kotlinx.datetime.Clock

object RefreshTokens : UUIDTable("refresh_tokens") {
    val userId = uuid("user_id").references(Users.id)
    val tokenHash = varchar("token_hash", 64).uniqueIndex()
    val issuedAt = timestamp("issued_at").default(Clock.System.now())
    val expiresAt = timestamp("expires_at").index()
    val revokedAt = timestamp("revoked_at").nullable()
    val replacedBy = uuid("replaced_by").references(RefreshTokens.id).nullable()
    val userAgent = varchar("user_agent", 255).nullable()
    val ip = varchar("ip", 45).nullable()

    init {
        index(false, userId, revokedAt)
    }
}
