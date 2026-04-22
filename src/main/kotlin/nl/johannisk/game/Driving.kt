package nl.johannisk.game

import nl.johannisk.game.physics.CarPhysics
import nl.johannisk.game.weekend.Weekend
import nl.johannisk.game.world.Driver
import nl.johannisk.game.world.LapStats
import nl.johannisk.game.world.World
import nl.johannisk.game.world.World.driversOnTrack
import nl.johannisk.game.world.World.track
import kotlin.time.Clock

fun calculateSlipstream() {
    val byLane = World.driversOnTrack.groupBy { it.car.driveStats.lane }
    for ((lane, drivers) in byLane) {
        if (drivers.size == 1) {
            drivers[0].car.distanceToCarInFront = null
            continue
        }
        val trackLength = track.getLength(lane)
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
    val tickNow = Clock.System.now().toEpochMilliseconds()
    driversOnTrack.sortedBy { it.order }.forEach { driver ->
        val stats = driver.car.driveStats
        val physics = CarPhysics(driver.car)

        stats.crashed = false
        stats.lane += stats.steer

        val oldSpeed = stats.speed
        val newSpeed = physics.nextSpeed(driver.car.distanceToCarInFront)
        stats.speed = newSpeed

        val oldPosition = stats.position
        val oldSegment = stats.segment
        val laneLength = track.getLength(stats.lane)
        val distanceTraveled = newSpeed / 7.2
        stats.position = (oldPosition + distanceTraveled) % laneLength

        val seg = track.getSegmentAtDistance(stats.lane, stats.position)
        val nextStart = track.getSegment(seg.segmentId + 1, stats.lane)?.distance ?: laneLength
        val newSegment = seg.segmentId
        stats.segment = newSegment
        stats.positionInSegment = (stats.position - seg.distance) / (nextStart - seg.distance)

        if (oldSegment != newSegment) {
            //val updatedSegmentSpeeds = driver.car.lapStats.segmentSpeeds.toMutableMap()
            var id = oldSegment
            while (id != newSegment) {
                id = (id + 1) % track.totalSegments
                val enteredSegment = track.getSegment(id, stats.lane) ?: continue

                // 0. entry speed: linearly interpolate between old and new speed by how far into the tick we entered
                val distanceToEntry = (enteredSegment.distance - oldPosition + laneLength) % laneLength
                val fraction = if (distanceTraveled > 0.0) (distanceToEntry / distanceTraveled).coerceIn(0.0, 1.0) else 1.0
                val entrySpeed = oldSpeed + (newSpeed - oldSpeed) * fraction

                // 1. another car in this segment (same lane, not us)?
                if (driversOnTrack.any { it !== driver && it.car.driveStats.segment == id && it.car.driveStats.lane == stats.lane }) {
                    println("Collision")
                    driver.car.driveStats.crashed = true
                    if (Weekend.current.collisions) {
                        crash(driver, id)
                    }
                }

                // 2. can we make the corner at this entry speed?
                if (entrySpeed > physics.cornerMaxSpeed(enteredSegment.radius)) {
                    println("Corner")
                    driver.car.driveStats.crashed = true
                    crash(driver, id)
                }

                // 3. did we cross the finish line on entry to this segment?
                if (id == 0) {
                    val crossingTime = tickNow - ((1.0 - fraction) * .5 * 1000).toLong()
                    if(driver.car.lapStats.segmentSpeeds.size == track.totalSegments) {
                        println("Lap")
                        val lap = driver.car.lapStats
                        lap.endTime = crossingTime
                        driver.car.phase.lapCount++
                        if (driver.car.phase.bestLap == null || (lap.startTime != null && (lap.endTime!! - lap.startTime!!) < driver.car.phase.bestLap!!)) {
                            driver.car.phase.bestLap = lap.endTime!! - lap.startTime!!
                            driver.car.phase.fastestLapSegmentSpeeds = lap.segmentSpeeds
                        }
                        if (driver.car.weekendStats.bestLap == null || (lap.startTime != null && (lap.endTime!! - lap.startTime!!) < driver.car.weekendStats.bestLap!!)) {
                            driver.car.weekendStats.bestLap = lap.endTime!! - lap.startTime!!
                            driver.car.weekendStats.fastestLapSegmentSpeeds = lap.segmentSpeeds
                        }
                    }
                    driver.car.lapStats = LapStats()
                    driver.car.lapStats.startTime = crossingTime
                }

                // 4. record the entry speed
                driver.car.lapStats.segmentSpeeds[id] = entrySpeed
            }
        }
    }
}

fun crash(driver: Driver, id: Int) {

}
