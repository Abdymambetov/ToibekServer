package com.toibek.models

import org.jetbrains.exposed.dao.id.UUIDTable
import org.jetbrains.exposed.sql.kotlin.datetime.date
import org.jetbrains.exposed.sql.kotlin.datetime.timestamp
import kotlinx.datetime.Clock

object Bookings : UUIDTable("bookings") {
    val customerId = uuid("customer_id").references(Users.id)
    val serviceId = uuid("service_id").references(ServiceListings.id)
    val eventDate = date("event_date")
    val numberOfGuests = integer("number_of_guests").default(1)
    val phone = varchar("phone", 32)
    val comment = text("comment").nullable()
    val totalPrice = decimal("total_price", 12, 2)
    val currency = varchar("currency", 8).default("KGS")
    val status = varchar("status", 20).default("PENDING") // PENDING, CONFIRMED, CANCELLED, COMPLETED
    val paymentStatus = varchar("payment_status", 20).default("PENDING") // PENDING, PAID, REFUNDED
    val paymentId = varchar("payment_id", 255).nullable()
    val createdAt = timestamp("created_at").default(Clock.System.now())
    val updatedAt = timestamp("updated_at").default(Clock.System.now())
}

enum class BookingStatus {
    PENDING,
    CONFIRMED,
    CANCELLED,
    COMPLETED
}

enum class PaymentStatus {
    PENDING,
    PAID,
    REFUNDED
}
