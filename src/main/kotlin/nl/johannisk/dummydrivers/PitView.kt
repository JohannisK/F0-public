package nl.johannisk.dummydrivers

import kotlinx.serialization.Serializable

@Serializable
data class PitView(
    val carsOnTrack: List<CarOnTrack>,
    val carsInPit: List<CarInPit>
)

@Serializable
data class CarOnTrack(
    val driverNumber: Int,
    val sector: Int,
    val lane: Int,
    val position: Double,
    val speed: Double
)

@Serializable
data class CarInPit(
    val order: Int,
    val driverNumber: Int
)
