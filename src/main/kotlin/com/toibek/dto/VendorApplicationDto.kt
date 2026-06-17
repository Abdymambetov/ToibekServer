package com.toibek.dto

import kotlinx.serialization.Serializable

@Serializable
data class CreateVendorApplicationRequest(
    val name: String,
    val organization: String,
    val phone: String,
    val city: String,
    val address: String? = null,
    val category: String, // RESTAURANT, ARTIST, HOST, DECORATION, EQUIPMENT
    val description: String,
    val instagram: String? = null
)

@Serializable
data class VendorApplicationResponse(
    val id: String,
    val userId: String,
    val name: String,
    val organization: String,
    val phone: String,
    val city: String,
    val address: String?,
    val category: String,
    val description: String,
    val instagram: String?,
    val status: String, // PENDING, APPROVED, REJECTED
    val adminComment: String?,
    val createdAt: String,
    val updatedAt: String
)

@Serializable
data class RejectApplicationRequest(
    val adminComment: String
)
