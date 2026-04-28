package nl.johannisk.game.world

/**
 * Single source of truth for where the car is: [lane] and [position] along that
 * lane. [segment] and [positionInSegment] are derived extension properties.
 */
data class DriveStats(
    var lane: Int = 0,
    var position: Double = 0.0,
    var speed: Double = 0.0,
    var crashed: Int = 0,
    var collided: Int = 0,
    var inPit: Boolean = true,
    var pedal: Int = 0,
    var steer: Int = 0,
    var steerCooldown: Int = 0,
)

/** Which segment id [lane, position] currently falls in. Read from [World.track]. */
val DriveStats.segment: Int
    get() = World.track.getSegmentAtDistance(lane, position).segmentId

/** How far through the current segment we are, in [0, 1). Read from [World.track]. */
val DriveStats.positionInSegment: Double
    get() {
        val track = World.track
        val seg = track.getSegmentAtDistance(lane, position)
        val nextStart = track.getSegment(seg.segmentId + 1, lane)?.distance ?: track.getLength(lane)
        return (position - seg.distance) / (nextStart - seg.distance)
    }
