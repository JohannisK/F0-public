package nl.johannisk.game

import kotlinx.serialization.Serializable
import nl.johannisk.game.world.World

private val LANES = listOf(-2, -1, 0, 1, 2)

fun createOverview(): Map<Int, Map<Int, Lane>> {
    val track = World.track

    val overview = mutableMapOf<Int, MutableMap<Int, Lane>>()
    for (segmentId in 0 until track.totalSegments) {
        for (lane in LANES) {
            val seg = track.getSegment(segmentId, lane) ?: continue
            overview.getOrPut(segmentId) { mutableMapOf() }[lane] =
                Lane(radius = seg.radius, distance = seg.distance)
        }
    }
    return overview
}


@Serializable
data class Lane(
    val radius: Double,
    val distance: Double,
)

@Serializable
data class CarInView(
    val order: Int,
    val driverNumber: Int,
    val braking: Boolean,
    val speed: Double,
    val lane: Int,
    val distance: Double,
)
