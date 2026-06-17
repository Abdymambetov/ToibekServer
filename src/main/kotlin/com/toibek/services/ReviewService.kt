package com.toibek.services

import com.toibek.database.DatabaseFactory
import com.toibek.dto.ReviewResponse
import com.toibek.models.Reviews
import com.toibek.models.ServiceListings
import com.toibek.models.Users
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import java.math.BigDecimal
import kotlinx.datetime.Clock
import java.util.UUID

class ReviewService {
    suspend fun createReview(
        customerId: String,
        serviceId: String,
        bookingId: String?,
        rating: Int,
        title: String?,
        comment: String?
    ): ReviewResponse {
        if (rating < 1 || rating > 5) {
            throw IllegalArgumentException("Rating must be between 1 and 5")
        }

        val id = DatabaseFactory.dbQuery {
            Reviews.insert {
                it[Reviews.customerId] = UUID.fromString(customerId)
                it[Reviews.serviceId] = UUID.fromString(serviceId)
                it[Reviews.bookingId] = bookingId?.let { UUID.fromString(it) }
                it[Reviews.rating] = rating
                it[Reviews.title] = title
                it[Reviews.comment] = comment
                it[Reviews.isVerified] = bookingId != null
            }[Reviews.id].value
        }

        updateServiceRating(serviceId)

        return getReviewById(id.toString())
            ?: throw IllegalStateException("Failed to retrieve created review")
    }

    suspend fun getReviewById(id: String): ReviewResponse? = DatabaseFactory.dbQuery {
        Reviews.join(Users, JoinType.INNER, Reviews.customerId, Users.id)
            .select { Reviews.id eq UUID.fromString(id) }
            .map { rowToReview(it) }
            .singleOrNull()
    }

    suspend fun getReviewsByService(serviceId: String, page: Int = 1, pageSize: Int = 20): List<ReviewResponse> =
        DatabaseFactory.dbQuery {
            Reviews.join(Users, JoinType.INNER, Reviews.customerId, Users.id)
                .select { Reviews.serviceId eq UUID.fromString(serviceId) }
                .andWhere { Reviews.isApproved eq true }
                .orderBy(Reviews.createdAt, SortOrder.DESC)
                .limit(pageSize, offset = ((page - 1) * pageSize).toLong())
                .map { rowToReview(it) }
        }

    suspend fun getReviewsByCustomer(customerId: String, page: Int = 1, pageSize: Int = 20): List<ReviewResponse> =
        DatabaseFactory.dbQuery {
            Reviews.join(Users, JoinType.INNER, Reviews.customerId, Users.id)
                .select { Reviews.customerId eq UUID.fromString(customerId) }
                .orderBy(Reviews.createdAt, SortOrder.DESC)
                .limit(pageSize, offset = ((page - 1) * pageSize).toLong())
                .map { rowToReview(it) }
        }

    suspend fun updateReview(id: String, rating: Int?, title: String?, comment: String?): ReviewResponse? =
        DatabaseFactory.dbQuery {
            if (rating != null && (rating < 1 || rating > 5)) {
                throw IllegalArgumentException("Rating must be between 1 and 5")
            }

            val review = Reviews.select { Reviews.id eq UUID.fromString(id) }.singleOrNull()
            val serviceId = review?.get(Reviews.serviceId)?.toString()

            Reviews.update({ Reviews.id eq UUID.fromString(id) }) {
                if (rating != null) it[Reviews.rating] = rating
                if (title != null) it[Reviews.title] = title
                if (comment != null) it[Reviews.comment] = comment
                it[Reviews.updatedAt] = Clock.System.now()
            }

            serviceId?.let { updateServiceRating(it) }

            getReviewById(id)
        }

    suspend fun deleteReview(id: String): Boolean = DatabaseFactory.dbQuery {
        val review = Reviews.select { Reviews.id eq UUID.fromString(id) }.singleOrNull()
        val serviceId = review?.get(Reviews.serviceId)?.toString()

        val deleted = Reviews.deleteWhere { Reviews.id eq UUID.fromString(id) } > 0

        if (deleted && serviceId != null) {
            updateServiceRating(serviceId)
        }

        deleted
    }

    suspend fun approveReview(id: String): ReviewResponse? = DatabaseFactory.dbQuery {
        Reviews.update({ Reviews.id eq UUID.fromString(id) }) {
            it[Reviews.isApproved] = true
            it[Reviews.updatedAt] = Clock.System.now()
        }
        getReviewById(id)
    }

    private suspend fun updateServiceRating(serviceId: String) = DatabaseFactory.dbQuery {
        val ratings = Reviews.select {
            (Reviews.serviceId eq UUID.fromString(serviceId)) and (Reviews.isApproved eq true)
        }.map { it[Reviews.rating] }

        if (ratings.isNotEmpty()) {
            val average = ratings.average()
            ServiceListings.update({ ServiceListings.id eq UUID.fromString(serviceId) }) {
                it[ServiceListings.rating] = BigDecimal.valueOf(average)
                it[ServiceListings.reviewCount] = ratings.size
            }
        } else {
            ServiceListings.update({ ServiceListings.id eq UUID.fromString(serviceId) }) {
                it[ServiceListings.rating] = BigDecimal.ZERO
                it[ServiceListings.reviewCount] = 0
            }
        }
    }

    private fun rowToReview(row: ResultRow): ReviewResponse {
        val firstName = row.getOrNull(Users.firstName)
        val lastName = row.getOrNull(Users.lastName)
        val customerName = if (firstName != null || lastName != null) {
            "${firstName.orEmpty()} ${lastName.orEmpty()}".trim().ifEmpty { null }
        } else null

        return ReviewResponse(
            id = row[Reviews.id].toString(),
            customerId = row[Reviews.customerId].toString(),
            serviceId = row[Reviews.serviceId].toString(),
            bookingId = row.getOrNull(Reviews.bookingId)?.toString(),
            rating = row[Reviews.rating],
            title = row[Reviews.title],
            comment = row[Reviews.comment],
            isVerified = row[Reviews.isVerified],
            isApproved = row[Reviews.isApproved],
            createdAt = row[Reviews.createdAt].toString(),
            updatedAt = row[Reviews.updatedAt].toString(),
            customerName = customerName
        )
    }
}
