package com.toibek.services

import com.toibek.database.DatabaseFactory
import com.toibek.dto.VendorApplicationResponse
import com.toibek.models.UserRole
import com.toibek.models.VendorApplicationStatus
import com.toibek.models.VendorApplications
import kotlinx.datetime.Clock
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.select
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import java.util.UUID

class VendorApplicationService(
    private val userService: UserService
) {

    suspend fun submit(
        userId: String,
        name: String,
        organization: String,
        phone: String,
        city: String,
        address: String?,
        category: String,
        description: String,
        instagram: String?
    ): VendorApplicationResponse = DatabaseFactory.dbQuery {
        val userUuid = UUID.fromString(userId)

        val existingPending = VendorApplications
            .select {
                (VendorApplications.userId eq userUuid) and
                    (VendorApplications.status eq VendorApplicationStatus.PENDING.name)
            }
            .singleOrNull()
        if (existingPending != null) {
            throw IllegalStateException("Уже есть заявка на рассмотрении")
        }

        val existingApproved = VendorApplications
            .select {
                (VendorApplications.userId eq userUuid) and
                    (VendorApplications.status eq VendorApplicationStatus.APPROVED.name)
            }
            .singleOrNull()
        if (existingApproved != null) {
            throw IllegalStateException("Вы уже партнёр")
        }

        val id = VendorApplications.insert {
            it[VendorApplications.userId] = userUuid
            it[VendorApplications.name] = name
            it[VendorApplications.organization] = organization
            it[VendorApplications.phone] = phone
            it[VendorApplications.city] = city
            it[VendorApplications.address] = address
            it[VendorApplications.category] = category
            it[VendorApplications.description] = description
            it[VendorApplications.instagram] = instagram
            it[VendorApplications.status] = VendorApplicationStatus.PENDING.name
        }[VendorApplications.id].value

        rowToResponse(VendorApplications.select { VendorApplications.id eq id }.single())
    }

    suspend fun getMyLatest(userId: String): VendorApplicationResponse? = DatabaseFactory.dbQuery {
        VendorApplications
            .select { VendorApplications.userId eq UUID.fromString(userId) }
            .orderBy(VendorApplications.createdAt, SortOrder.DESC)
            .limit(1)
            .map { rowToResponse(it) }
            .singleOrNull()
    }

    suspend fun listByStatus(status: String?, page: Int = 1, pageSize: Int = 50): List<VendorApplicationResponse> =
        DatabaseFactory.dbQuery {
            val query = if (status != null) {
                VendorApplications.select { VendorApplications.status eq status.uppercase() }
            } else {
                VendorApplications.selectAll()
            }
            query
                .orderBy(VendorApplications.createdAt, SortOrder.DESC)
                .limit(pageSize, offset = ((page - 1) * pageSize).toLong())
                .map { rowToResponse(it) }
        }

    suspend fun approve(applicationId: String): VendorApplicationResponse {
        val application = DatabaseFactory.dbQuery {
            VendorApplications.select { VendorApplications.id eq UUID.fromString(applicationId) }
                .singleOrNull()
        } ?: throw IllegalArgumentException("Заявка не найдена")

        if (application[VendorApplications.status] != VendorApplicationStatus.PENDING.name) {
            throw IllegalStateException("Заявка уже обработана")
        }

        val applicantId = application[VendorApplications.userId].toString()
        userService.updateRole(applicantId, UserRole.VENDOR)
            ?: throw IllegalStateException("Не удалось обновить роль пользователя")

        return DatabaseFactory.dbQuery {
            VendorApplications.update({ VendorApplications.id eq UUID.fromString(applicationId) }) {
                it[VendorApplications.status] = VendorApplicationStatus.APPROVED.name
                it[VendorApplications.updatedAt] = Clock.System.now()
            }
            rowToResponse(
                VendorApplications.select { VendorApplications.id eq UUID.fromString(applicationId) }.single()
            )
        }
    }

    suspend fun reject(applicationId: String, adminComment: String): VendorApplicationResponse =
        DatabaseFactory.dbQuery {
            val application = VendorApplications
                .select { VendorApplications.id eq UUID.fromString(applicationId) }
                .singleOrNull()
                ?: throw IllegalArgumentException("Заявка не найдена")

            if (application[VendorApplications.status] != VendorApplicationStatus.PENDING.name) {
                throw IllegalStateException("Заявка уже обработана")
            }

            VendorApplications.update({ VendorApplications.id eq UUID.fromString(applicationId) }) {
                it[VendorApplications.status] = VendorApplicationStatus.REJECTED.name
                it[VendorApplications.adminComment] = adminComment
                it[VendorApplications.updatedAt] = Clock.System.now()
            }
            rowToResponse(
                VendorApplications.select { VendorApplications.id eq UUID.fromString(applicationId) }.single()
            )
        }

    private fun rowToResponse(row: ResultRow) = VendorApplicationResponse(
        id = row[VendorApplications.id].toString(),
        userId = row[VendorApplications.userId].toString(),
        name = row[VendorApplications.name],
        organization = row[VendorApplications.organization],
        phone = row[VendorApplications.phone],
        city = row[VendorApplications.city],
        address = row[VendorApplications.address],
        category = row[VendorApplications.category],
        description = row[VendorApplications.description],
        instagram = row[VendorApplications.instagram],
        status = row[VendorApplications.status],
        adminComment = row[VendorApplications.adminComment],
        createdAt = row[VendorApplications.createdAt].toString(),
        updatedAt = row[VendorApplications.updatedAt].toString()
    )
}
