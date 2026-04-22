package nl.johannisk.rest

import kotlinx.serialization.Serializable

@Serializable
data class DriverStandingResponse(
    val standing: Int?,
    val driverNumber: Int,
    val driverName: String,
    val livery1: String,
    val livery2: String,
    val bestLapTimeMs: Long?,
    val lapsCompleted: Int
)
