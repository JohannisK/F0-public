package nl.johannisk.game

import nl.johannisk.game.world.Car
import nl.johannisk.game.world.LapStats
import nl.johannisk.game.world.World

fun positionCar(car: Car, lane: Int, position: Double, resetLapStats: Boolean = true) {
    val track = World.track
    val seg = track.getSegmentAtDistance(lane, position)
    val nextStart = track.getSegment(seg.segmentId + 1, lane)?.distance ?: track.getLength(lane)

    car.driveStats.lane = lane
    car.driveStats.position = position
    car.driveStats.segment = seg.segmentId
    car.driveStats.positionInSegment = (position - seg.distance) / (nextStart - seg.distance)
    car.driveStats.speed = 0.0
    car.driveStats.pedal = 0
    car.driveStats.steer = 0
    if(resetLapStats) {
        car.lapStats = LapStats()
    }
}
