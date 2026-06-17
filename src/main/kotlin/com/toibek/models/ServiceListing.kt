package com.toibek.models

import org.jetbrains.exposed.dao.id.UUIDTable
import org.jetbrains.exposed.sql.kotlin.datetime.timestamp
import java.math.BigDecimal
import kotlinx.datetime.Clock

object ServiceListings : UUIDTable("service_listings") {
    val vendorId = uuid("vendor_id").references(Users.id)
    val title = varchar("title", 255)
    val description = text("description")
    val category = varchar("category", 50) // RESTAURANT, ARTIST, HOST, DECORATION, EQUIPMENT
    val city = varchar("city", 100)
    val address = varchar("address", 255).nullable()
    val phone = varchar("phone", 32).nullable()
    val price = decimal("price", 12, 2)
    val currency = varchar("currency", 8).default("KGS")
    val capacity = integer("capacity").nullable()
    val images = text("images").nullable() // JSON array of image URLs
    val amenities = text("amenities").nullable() // JSON array
    val rating = decimal("rating", 3, 2).default(BigDecimal.ZERO)
    val reviewCount = integer("review_count").default(0)
    val isActive = bool("is_active").default(true)
    val isPopular = bool("is_popular").default(false)
    val createdAt = timestamp("created_at").default(Clock.System.now())
    val updatedAt = timestamp("updated_at").default(Clock.System.now())
}

enum class ServiceCategory {
    RESTAURANT,
    ARTIST,
    HOST,
    DECORATION,
    EQUIPMENT
}
