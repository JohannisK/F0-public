package nl.johannisk.game

import kotlinx.serialization.Serializable
import nl.johannisk.game.world.World

private val LANES = listOf(-2, -1, 0, 1, 2)

fun createOverview(): Map<Int, Map<Int, Lane>> {
    val track = World.track

    val cars = mutableMapOf<Int, MutableMap<Int, MutableList<CarInView>>>()
    val overview = mutableMapOf<Int, MutableMap<Int, Lane>>()
    for (segmentId in 0 until track.totalSegments) {
        for (lane in LANES) {
            val seg = track.getSegment(segmentId, lane) ?: continue
            val carList = mutableListOf<CarInView>()
            cars.getOrPut(segmentId) { mutableMapOf() }[lane] = carList
            overview.getOrPut(segmentId) { mutableMapOf() }[lane] =
                Lane(radius = seg.radius, distance = seg.distance, car = carList)
        }
    }

    World.driversOnTrack.forEach { driver ->
        val stats = driver.car.driveStats
        cars[stats.segment]?.get(stats.lane)?.add(
            CarInView(
                order = driver.order,
                driverNumber = driver.number,
                braking = stats.pedal < 0,
                speed = stats.newspeed,
                positionInSegment = stats.positionInSegment
            )
        )
    }

    return overview
}


@Serializable
data class Lane(
    val radius: Double,
    val distance: Double,
    val car: List<CarInView>
)

@Serializable
data class CarInView(
    val order: Int,
    val driverNumber: Int,
    val braking: Boolean,
    val speed: Double,
    val positionInSegment: Double
)
