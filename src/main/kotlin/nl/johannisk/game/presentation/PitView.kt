package nl.johannisk.game.presentation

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
                    lane = d.car.driveStats.lane,
                    position = d.car.driveStats.position,
                    speed = d.car.driveStats.speed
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
    val lane: Int,
    val position: Double,
    val speed: Double
)

@Serializable
data class CarInPit(
    val order: Int,
    val driverNumber: Int
)
