package nl.johannisk.game

import nl.johannisk.game.world.World.driversInPit
import nl.johannisk.game.world.World.driversOnTrack

const val PIT_LANE = 2
const val PIT_EXIT_LENGTH = 150.0
const val PIT_EXIT_POSITION = 3600.0

private const val PIT_EXIT_SPEED = 100.0
private const val PIT_EXIT_PEDAL = 2

fun leavePit() {
    driversInPit.sortedBy { it.order }.find { !it.car.driveStats.inPit && it.car.phase.finished == null }?.let {
        driversInPit.remove(it)
        driversOnTrack.add(it)
        positionCar(it.car, PIT_LANE, PIT_EXIT_POSITION)
        it.car.driveStats.speed = PIT_EXIT_SPEED
        it.car.driveStats.pedal = PIT_EXIT_PEDAL
    }
}