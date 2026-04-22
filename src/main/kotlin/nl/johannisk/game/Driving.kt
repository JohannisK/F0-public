package nl.johannisk.game

import nl.johannisk.game.physics.CarPhysics
import nl.johannisk.game.world.World
import nl.johannisk.game.world.World.driversOnTrack
import nl.johannisk.game.world.World.track

fun calculateSlipstream() {
    val byLane = World.driversOnTrack.groupBy { it.car.driveStats.lane }
    for ((lane, drivers) in byLane) {
        if (drivers.size == 1) {
            drivers[0].car.distanceToCarInFront = null
            continue
        }
        val trackLength = World.track.getLength(lane)
        val sorted = drivers.sortedBy { it.car.driveStats.position }
        val n = sorted.size
        for (i in 0 until n) {
            val here = sorted[i].car.driveStats.position
            val next = sorted[(i + 1) % n].car.driveStats.position
            val distance = if (i < n - 1) next - here else trackLength - here + next
            sorted[i].car.distanceToCarInFront = distance
        }
    }
}

fun drive() {
    driversOnTrack.sortedBy { it.order }.forEach {
        it.car.driveStats.lane += it.car.driveStats.steer
        val nextSpeed = CarPhysics(it.car).nextSpeed(it.car.distanceToCarInFront)
        it.car.driveStats.speed = nextSpeed
        it.car.driveStats.position += it.car.driveStats.speed / 7.2
        it.car.driveStats.position %= track.getLength(it.car.driveStats.lane)

        val seg = track.getSegmentAtDistance(it.car.driveStats.lane, it.car.driveStats.position)
        val nextStart = track.getSegment(seg.segmentId + 1, it.car.driveStats.lane)?.distance
            ?: track.getLength(it.car.driveStats.lane)
        it.car.driveStats.segment = seg.segmentId
        it.car.driveStats.positionInSegment = (it.car.driveStats.position - seg.distance) / (nextStart - seg.distance)
    }
}
