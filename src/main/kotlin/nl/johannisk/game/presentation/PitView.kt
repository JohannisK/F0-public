package nl.johannisk.game.views

import kotlinx.serialization.Serializable
import nl.johannisk.game.world.World

@Serializable
data class PitView(
    val carsOnTrack: List<CarOnTrack>,
    val carsInPit: List<CarInPit>
) {
    companion object {
        fun build(): PitView {
            val carsOnTrack = World.driversOnTrack.map { d ->
                CarOnTrack(
                    driverNumber = d.number,
                    segment = d.car.driveStats.segment,
                    lane = d.car.driveStats.lane,
                    position = d.car.driveStats.position,
                    positionInSegment = d.car.driveStats.positionInSegment,
                    speed = d.car.driveStats.newspeed
                )
            }

            val carsInPit = World.driversInPit.map { d ->
                CarInPit(
                    order = d.order,
                    driverNumber = d.number
                )
            }

            return PitView(
                carsOnTrack = carsOnTrack,
                carsInPit = carsInPit
            )
        }
    }
}

@Serializable
data class CarOnTrack(
    val driverNumber: Int,
    val segment: Int,
    val lane: Int,
    val positionInSegment: Double,
    val position: Double,
    val speed: Double
)

@Serializable
data class CarInPit(
    val order: Int,
    val driverNumber: Int
)
