package com.toibek.models

import org.jetbrains.exposed.dao.id.UUIDTable
import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.kotlin.datetime.date
import org.jetbrains.exposed.sql.kotlin.datetime.timestamp
import kotlinx.datetime.Clock

object Availabilities : UUIDTable("availabilities") {
    val serviceId = uuid("service_id").references(ServiceListings.id, onDelete = ReferenceOption.CASCADE)
    val date = date("date")
    val status = varchar("status", 16).default("FREE") // FREE, BOOKED, OFF
    val createdAt = timestamp("created_at").default(Clock.System.now())
    val updatedAt = timestamp("updated_at").default(Clock.System.now())

    init {
        uniqueIndex("availabilities_service_date_unique", serviceId, date)
    }
}

enum class AvailabilityStatus {
    FREE,
    BOOKED,
    OFF
}
