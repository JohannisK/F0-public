package nl.johannisk.game

import nl.johannisk.game.world.Car
import nl.johannisk.game.world.LapStats

fun positionCar(car: Car, lane: Int, position: Double, resetLapStats: Boolean = true) {
    car.driveStats.lane = lane
    car.driveStats.position = position
    car.driveStats.speed = 0.0
    car.driveStats.pedal = 0
    car.driveStats.steer = 0
    if (resetLapStats) {
        car.lapStats = LapStats()
    }
}
