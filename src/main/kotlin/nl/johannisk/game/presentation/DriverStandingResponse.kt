package nl.johannisk.game.presentation

import kotlinx.serialization.Serializable

@Serializable
data class DriverStandingResponse(
    val position: Int?,
    val driverNumber: Int,
    val driverName: String,
    val bestLapTimeMs: Long?,
    val lapsCompleted: Int
)
