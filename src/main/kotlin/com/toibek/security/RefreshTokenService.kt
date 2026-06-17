package com.toibek.security

import com.toibek.database.DatabaseFactory
import com.toibek.models.RefreshTokens
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.select
import org.jetbrains.exposed.sql.update
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import kotlin.time.Duration.Companion.days

class RefreshTokenService {

    sealed interface RotateResult {
        data class Success(val newRefreshToken: String, val userId: String) : RotateResult
        data object Invalid : RotateResult
    }

    suspend fun issue(
        userId: String,
        userAgent: String? = null,
        ip: String? = null,
    ): String = DatabaseFactory.dbQuery {
        insertNewToken(UUID.fromString(userId), userAgent, ip).rawToken
    }

    suspend fun rotate(
        rawToken: String,
        userAgent: String? = null,
        ip: String? = null,
    ): RotateResult = DatabaseFactory.dbQuery {
        val hash = sha256Hex(rawToken)
        val row = RefreshTokens.select { RefreshTokens.tokenHash eq hash }.singleOrNull()
            ?: return@dbQuery RotateResult.Invalid

        val userId = row[RefreshTokens.userId]
        val expired = row[RefreshTokens.expiresAt] <= Clock.System.now()
        val revoked = row[RefreshTokens.revokedAt] != null
        val replaced = row[RefreshTokens.replacedBy] != null

        if (replaced) {
            // True reuse: a rotated token reappeared. Kill the whole active set for this user.
            revokeAllActiveFor(userId)
            return@dbQuery RotateResult.Invalid
        }
        if (revoked) {
            // Explicitly revoked (logout) — just deny, don't escalate.
            return@dbQuery RotateResult.Invalid
        }
        if (expired) {
            RefreshTokens.update({ RefreshTokens.id eq row[RefreshTokens.id] }) {
                it[RefreshTokens.revokedAt] = Clock.System.now()
            }
            return@dbQuery RotateResult.Invalid
        }

        val newRecord = insertNewToken(userId, userAgent, ip)
        RefreshTokens.update({ RefreshTokens.id eq row[RefreshTokens.id] }) {
            it[RefreshTokens.revokedAt] = Clock.System.now()
            it[RefreshTokens.replacedBy] = newRecord.id
        }

        RotateResult.Success(newRecord.rawToken, userId.toString())
    }

    suspend fun revoke(rawToken: String): Boolean = DatabaseFactory.dbQuery {
        val hash = sha256Hex(rawToken)
        val updated = RefreshTokens.update({
            (RefreshTokens.tokenHash eq hash) and (RefreshTokens.revokedAt.isNull())
        }) {
            it[RefreshTokens.revokedAt] = Clock.System.now()
        }
        updated > 0
    }

    suspend fun revokeAllForUser(userId: String): Int = DatabaseFactory.dbQuery {
        revokeAllActiveFor(UUID.fromString(userId))
    }

    private fun revokeAllActiveFor(userId: UUID): Int {
        return RefreshTokens.update({
            (RefreshTokens.userId eq userId) and (RefreshTokens.revokedAt.isNull())
        }) {
            it[RefreshTokens.revokedAt] = Clock.System.now()
        }
    }

    private data class InsertedToken(val id: UUID, val rawToken: String)

    private fun insertNewToken(userId: UUID, userAgent: String?, ip: String?): InsertedToken {
        val raw = generateRawToken()
        val hash = sha256Hex(raw)
        val now = Clock.System.now()
        val expiresAt: Instant = now.plus(JwtConfig.getRefreshTtlDays().days)
        val id = RefreshTokens.insert {
            it[RefreshTokens.userId] = userId
            it[RefreshTokens.tokenHash] = hash
            it[RefreshTokens.issuedAt] = now
            it[RefreshTokens.expiresAt] = expiresAt
            it[RefreshTokens.userAgent] = userAgent
            it[RefreshTokens.ip] = ip
        }[RefreshTokens.id].value
        return InsertedToken(id, raw)
    }

    private fun generateRawToken(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return urlSafeEncoder.encodeToString(bytes)
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return buildString(digest.size * 2) {
            for (b in digest) append(String.format("%02x", b))
        }
    }

    @Suppress("UNUSED_PARAMETER")
    private fun rowToUserId(row: ResultRow): String = row[RefreshTokens.userId].toString()

    companion object {
        private val secureRandom = SecureRandom()
        private val urlSafeEncoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
    }
}
