package nl.johannisk.game.presentation

import kotlinx.serialization.Serializable
import nl.johannisk.game.CarInView
import nl.johannisk.game.Lane
import nl.johannisk.game.world.Driver
import nl.johannisk.game.world.World
import nl.johannisk.game.world.positionInSegment
import nl.johannisk.game.world.segment

@Serializable
data class DriverView(
    val order: Int,
    val driverNumber: Int,
    val pedal: Int,
    val steer: Int,
    val speed: Double,
    val lane: Int,
    val crashed: Boolean,
    val segments: Map<Int, Map<Int, Lane>>,
    val cars: List<CarInView>,
) {
    companion object {
        private const val WINDOW_BEHIND = 10
        private const val WINDOW_AHEAD = 20

        fun build(driver: Driver, segments: Map<Int, Map<Int, Lane>>): DriverView {
            val stats = driver.car.driveStats
            val track = World.track
            val totalSegments = track.totalSegments

            val viewerLane = stats.lane
            val viewerPos = stats.position
            val viewerLaneLength = track.getLength(viewerLane)
            val half = viewerLaneLength / 2.0

            val rotated = (-WINDOW_BEHIND..WINDOW_AHEAD).associateWith { offset ->
                val absoluteId = ((stats.segment + offset) % totalSegments + totalSegments) % totalSegments
                // Signed distance ahead from the viewer to this segment's start,
                // measured on the viewer's lane and wrapped to [-half, +half].
                // Negative = behind us. Same segment id on every lane (uniform
                // coverage), so one value applies to all lanes at this offset.
                val segOnViewerLane = track.getSegment(absoluteId, viewerLane)
                val distanceAhead = if (segOnViewerLane == null) offset * 10.0 else {
                    var d = (segOnViewerLane.distance - viewerPos) % viewerLaneLength
                    if (d < 0) d += viewerLaneLength
                    if (d > half) d -= viewerLaneLength
                    d
                }
                segments[absoluteId].orEmpty().mapValues { (_, laneData) ->
                    laneData.copy(distance = distanceAhead)
                }
            }

            val cars = World.driversOnTrack
                .asSequence()
                .filter { it !== driver }
                .mapNotNull { other ->
                    val otherStats = other.car.driveStats
                    // Segment-window filter. Segment ids are consistent across lanes,
                    // so we can compare ids directly.
                    val rawOffset = otherStats.segment - stats.segment
                    val wrappedOffset = ((rawOffset % totalSegments) + totalSegments) % totalSegments
                    val signedOffset = if (wrappedOffset > totalSegments / 2) wrappedOffset - totalSegments else wrappedOffset
                    if (signedOffset !in -WINDOW_BEHIND..WINDOW_AHEAD) return@mapNotNull null

                    // Transpose the other car onto the viewer's lane, then compute a
                    // signed along-track distance wrapped to [-half, +half].
                    val transposed = if (otherStats.lane == viewerLane) otherStats.position
                        else track.convertPosition(otherStats.lane, otherStats.position, viewerLane)
                    var d = (transposed - stats.position) % viewerLaneLength
                    if (d < 0) d += viewerLaneLength
                    if (d > half) d -= viewerLaneLength

                    CarInView(
                        order = other.order,
                        driverNumber = other.number,
                        braking = otherStats.pedal < 0,
                        speed = otherStats.speed,
                        lane = otherStats.lane,
                        distance = d,
                    )
                }
                .toList()

            return DriverView(
                driver.order,
                driver.number,
                stats.pedal,
                stats.steer,
                stats.speed,
                stats.lane,
                crashed = stats.crashed > 0 || stats.collided > 0,
                rotated,
                cars,
            )
        }
    }
}
