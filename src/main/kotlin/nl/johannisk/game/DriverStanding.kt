package nl.johannisk.game

import kotlinx.serialization.Serializable

@Serializable
data class DriverStanding(
    val position: Int?,
    val driverNumber: Int,
    val driverName: String,
    val bestLapTimeMs: Long?,
    val lapsCompleted: Int
)
