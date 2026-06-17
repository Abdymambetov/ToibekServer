package com.toibek.services

import com.toibek.database.DatabaseFactory
import com.toibek.dto.BookingResponse
import com.toibek.models.BookingStatus
import com.toibek.models.Bookings
import com.toibek.models.PaymentStatus
import com.toibek.models.ServiceListings
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import java.math.BigDecimal
import java.util.UUID

class BookingService {
    suspend fun createBooking(
        customerId: String,
        serviceId: String,
        eventDate: LocalDate,
        phone: String,
        comment: String?,
        guests: Int?
    ): BookingResponse {
        val bookingId = DatabaseFactory.dbQuery {
            val service = ServiceListings.select { ServiceListings.id eq UUID.fromString(serviceId) }.singleOrNull()
                ?: throw IllegalArgumentException("Service not found")

            val capacity = service[ServiceListings.capacity]
            val numberOfGuests = guests ?: 1
            if (capacity != null && numberOfGuests > capacity) {
                throw IllegalArgumentException("Number of guests exceeds capacity (max: $capacity)")
            }

            val totalPrice = service[ServiceListings.price]
            val currency = service[ServiceListings.currency]

            Bookings.insert { row ->
                row[Bookings.customerId] = UUID.fromString(customerId)
                row[Bookings.serviceId] = UUID.fromString(serviceId)
                row[Bookings.eventDate] = eventDate
                row[Bookings.phone] = phone
                row[Bookings.comment] = comment
                row[Bookings.numberOfGuests] = numberOfGuests
                row[Bookings.totalPrice] = totalPrice
                row[Bookings.currency] = currency
                row[Bookings.status] = BookingStatus.PENDING.name
                row[Bookings.paymentStatus] = PaymentStatus.PENDING.name
            }[Bookings.id].value.toString()
        }

        return getBookingById(bookingId) ?: throw IllegalStateException("Failed to retrieve created booking")
    }

    suspend fun getBookingById(id: String): BookingResponse? = DatabaseFactory.dbQuery {
        Bookings.join(ServiceListings, JoinType.INNER, Bookings.serviceId, ServiceListings.id)
            .select { Bookings.id eq UUID.fromString(id) }
            .map { rowToBooking(it) }
            .singleOrNull()
    }

    suspend fun getBookingsByCustomer(customerId: String, page: Int = 1, pageSize: Int = 20): List<BookingResponse> =
        DatabaseFactory.dbQuery {
            Bookings.join(ServiceListings, JoinType.INNER, Bookings.serviceId, ServiceListings.id)
                .select { Bookings.customerId eq UUID.fromString(customerId) }
                .orderBy(Bookings.createdAt, SortOrder.DESC)
                .limit(pageSize, offset = ((page - 1) * pageSize).toLong())
                .map { rowToBooking(it) }
        }

    suspend fun getBookingsByService(serviceId: String, page: Int = 1, pageSize: Int = 20): List<BookingResponse> =
        DatabaseFactory.dbQuery {
            Bookings.join(ServiceListings, JoinType.INNER, Bookings.serviceId, ServiceListings.id)
                .select { Bookings.serviceId eq UUID.fromString(serviceId) }
                .orderBy(Bookings.createdAt, SortOrder.DESC)
                .limit(pageSize, offset = ((page - 1) * pageSize).toLong())
                .map { rowToBooking(it) }
        }

    suspend fun getBookingsByVendor(vendorId: String, page: Int = 1, pageSize: Int = 50): List<BookingResponse> =
        DatabaseFactory.dbQuery {
            Bookings.join(ServiceListings, JoinType.INNER, Bookings.serviceId, ServiceListings.id)
                .select { ServiceListings.vendorId eq UUID.fromString(vendorId) }
                .orderBy(Bookings.eventDate, SortOrder.DESC)
                .limit(pageSize, offset = ((page - 1) * pageSize).toLong())
                .map { rowToBooking(it) }
        }

    suspend fun updateBookingStatus(id: String, status: String, paymentStatus: String? = null): BookingResponse? =
        DatabaseFactory.dbQuery {
            Bookings.update({ Bookings.id eq UUID.fromString(id) }) {
                try {
                    it[Bookings.status] = BookingStatus.valueOf(status.uppercase()).name
                } catch (e: IllegalArgumentException) { /* ignore */ }
                if (paymentStatus != null) {
                    try {
                        it[Bookings.paymentStatus] = PaymentStatus.valueOf(paymentStatus.uppercase()).name
                    } catch (e: IllegalArgumentException) { /* ignore */ }
                }
                it[Bookings.updatedAt] = Clock.System.now()
            }
            getBookingById(id)
        }

    suspend fun updatePaymentStatus(id: String, paymentStatus: String, paymentId: String? = null): BookingResponse? =
        DatabaseFactory.dbQuery {
            Bookings.update({ Bookings.id eq UUID.fromString(id) }) {
                try {
                    it[Bookings.paymentStatus] = PaymentStatus.valueOf(paymentStatus.uppercase()).name
                } catch (e: IllegalArgumentException) { /* ignore */ }
                if (paymentId != null) it[Bookings.paymentId] = paymentId
                it[Bookings.updatedAt] = Clock.System.now()
            }
            getBookingById(id)
        }

    suspend fun cancelBooking(id: String, customerId: String): BookingResponse? = DatabaseFactory.dbQuery {
        val booking = Bookings.select {
            (Bookings.id eq UUID.fromString(id)) and (Bookings.customerId eq UUID.fromString(customerId))
        }.singleOrNull()

        booking?.let {
            Bookings.update({ Bookings.id eq UUID.fromString(id) }) {
                it[Bookings.status] = BookingStatus.CANCELLED.name
                it[Bookings.updatedAt] = Clock.System.now()
            }
            getBookingById(id)
        }
    }

    private fun rowToBooking(row: ResultRow): BookingResponse {
        val title = row.getOrNull(ServiceListings.title) ?: ""
        return BookingResponse(
            id = row[Bookings.id].toString(),
            customerId = row[Bookings.customerId].toString(),
            serviceId = row[Bookings.serviceId].toString(),
            serviceTitle = title,
            date = row[Bookings.eventDate].toString(),
            phone = row[Bookings.phone],
            comment = row[Bookings.comment],
            guests = row[Bookings.numberOfGuests],
            totalPrice = row[Bookings.totalPrice].toDouble(),
            currency = row[Bookings.currency],
            status = row[Bookings.status],
            paymentStatus = row[Bookings.paymentStatus],
            paymentId = row[Bookings.paymentId],
            createdAt = row[Bookings.createdAt].toString(),
            updatedAt = row[Bookings.updatedAt].toString()
        )
    }
}
