package nl.johannisk.game.views

import kotlinx.serialization.Serializable
import nl.johannisk.game.Lane
import nl.johannisk.game.world.Driver
import nl.johannisk.game.world.World

@Serializable
data class DriverView(
    val order: Int,
    val driverNumber: Int,
    val pedal: Int,
    val steer: Int,
    val speed: Double,
    val lane: Int,
    val crashed: Boolean,
    val positionInSegment: Double,
    val segments: Map<Int, Map<Int, Lane>>
) {
    companion object {
        fun build(driver: Driver, segments: Map<Int, Map<Int, Lane>>): DriverView {
            val stats = driver.car.driveStats
            val totalSegments = World.track.totalSegments
            val rotated = (-10..20).associateWith { offset ->
                val absoluteId = ((stats.segment + offset) % totalSegments + totalSegments) % totalSegments
                segments[absoluteId].orEmpty().mapValues { (_, lane) ->
                    lane.copy(car = lane.car.filter { it.driverNumber != driver.number })
                }
            }
            return DriverView(
                driver.order,
                driver.number,
                stats.pedal,
                stats.steer,
                100.0,//stats.newspeed,
                stats.lane,
                stats.crashed,
                stats.positionInSegment,
                rotated
            )
        }
    }
}