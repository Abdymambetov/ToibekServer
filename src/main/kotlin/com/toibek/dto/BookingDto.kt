package com.toibek.dto

import kotlinx.serialization.Serializable

@Serializable
data class CreateBookingRequest(
    val serviceId: String,
    val date: String, // YYYY-MM-DD
    val phone: String,
    val comment: String? = null,
    val guests: Int? = null
)

@Serializable
data class BookingResponse(
    val id: String,
    val customerId: String,
    val serviceId: String,
    val serviceTitle: String,
    val date: String, // YYYY-MM-DD
    val phone: String,
    val comment: String?,
    val guests: Int,
    val totalPrice: Double,
    val currency: String,
    val status: String,
    val paymentStatus: String,
    val paymentId: String?,
    val createdAt: String,
    val updatedAt: String
)

@Serializable
data class UpdateBookingStatusRequest(
    val status: String
)
