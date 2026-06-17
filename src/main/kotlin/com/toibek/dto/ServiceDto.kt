package com.toibek.dto

import kotlinx.serialization.Serializable

@Serializable
data class CreateServiceRequest(
    val title: String,
    val description: String,
    val category: String, // RESTAURANT, ARTIST, HOST, DECORATION, EQUIPMENT
    val city: String,
    val location: String? = null,
    val phone: String? = null,
    val price: Double,
    val currency: String = "KGS",
    val capacity: Int? = null,
    val images: List<String>? = null,
    val amenities: List<String>? = null
)

@Serializable
data class UpdateServiceRequest(
    val title: String? = null,
    val description: String? = null,
    val category: String? = null,
    val city: String? = null,
    val location: String? = null,
    val phone: String? = null,
    val price: Double? = null,
    val currency: String? = null,
    val capacity: Int? = null,
    val images: List<String>? = null,
    val amenities: List<String>? = null,
    val isActive: Boolean? = null,
    val isPopular: Boolean? = null
)

@Serializable
data class ServiceResponse(
    val id: String,
    val vendorId: String,
    val title: String,
    val description: String,
    val category: String,
    val city: String,
    val location: String?,
    val phone: String?,
    val price: Double,
    val currency: String,
    val capacity: Int?,
    val images: List<String>?,
    val imageUrl: String?,
    val amenities: List<String>?,
    val rating: Double,
    val reviewCount: Int,
    val isActive: Boolean,
    val isPopular: Boolean,
    val createdAt: String,
    val updatedAt: String
)

@Serializable
data class ServiceSearchResponse(
    val services: List<ServiceResponse>,
    val total: Int,
    val page: Int,
    val pageSize: Int
)
