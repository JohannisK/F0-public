package nl.johannisk.dummydrivers

import kotlinx.serialization.Serializable

@Serializable
data class DriverView (
    val order: Int,
    val driverNumber: Int,
    val pedal: Int,
    val steer: Int,
    val speed: Double,
    val lane: Int,
    val crashed: Boolean,
    val positionInSegment: Double,
    val segments: Map<Int, Map<Int, Lane>>,
    val cars: List<CarInView>,
)

@Serializable
data class Lane (
    val radius: Double,
    val distance: Double,
)

@Serializable
data class CarInView (
    val order: Int,
    val driverNumber: Int,
    val braking: Boolean,
    val speed: Double,
    val lane: Int,
    val distance: Double,
)
