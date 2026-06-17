package com.toibek.dto

import kotlinx.serialization.Serializable

@Serializable
data class DayAvailabilityResponse(
    val date: String, // ISO YYYY-MM-DD
    val status: String // FREE, BOOKED, OFF
)

@Serializable
data class MonthAvailabilityResponse(
    val serviceId: String,
    val month: String, // YYYY-MM
    val days: List<DayAvailabilityResponse>
)

@Serializable
data class SetAvailabilityRequest(
    val date: String, // YYYY-MM-DD
    val status: String // FREE, BOOKED, OFF
)
