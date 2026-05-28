package nl.johannisk.rest

import kotlinx.serialization.Serializable

@Serializable
data class CarPositionResponse(
    val driverName: String,
    val driverNumber: Int,
    val livery1: String,
    val livery2: String,
    val lane: Int,
    val position: Double,
    val segment: Int,
    val positionInSegment: Double,
    val speed: Double,
    val inPit: Boolean
)
