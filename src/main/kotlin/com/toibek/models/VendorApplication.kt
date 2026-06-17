package com.toibek.models

import kotlinx.datetime.Clock
import org.jetbrains.exposed.dao.id.UUIDTable
import org.jetbrains.exposed.sql.kotlin.datetime.timestamp

object VendorApplications : UUIDTable("vendor_applications") {
    val userId = uuid("user_id").references(Users.id)
    val name = varchar("name", 128)
    val organization = varchar("organization", 255)
    val phone = varchar("phone", 32)
    val city = varchar("city", 128)
    val address = varchar("address", 512).nullable()
    val category = varchar("category", 32) // RESTAURANT, ARTIST, HOST, DECORATION, EQUIPMENT
    val description = text("description")
    val instagram = varchar("instagram", 128).nullable()
    val status = varchar("status", 16).default("PENDING") // PENDING, APPROVED, REJECTED
    val adminComment = text("admin_comment").nullable()
    val createdAt = timestamp("created_at").default(Clock.System.now())
    val updatedAt = timestamp("updated_at").default(Clock.System.now())
}

enum class VendorApplicationStatus {
    PENDING,
    APPROVED,
    REJECTED
}
