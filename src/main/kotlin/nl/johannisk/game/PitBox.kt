package nl.johannisk.game

import nl.johannisk.game.world.World.driversInPit
import nl.johannisk.game.world.World.driversOnTrack

private const val PIT_EXIT_POSITION = 3600.0
private const val PIT_EXIT_LANE = 2
private const val PIT_EXIT_SPEED = 100.0
private const val PIT_EXIT_PEDAL = 2

fun leavePit() {
    driversInPit.find { !it.car.driveStats.inPit }?.let {
        driversInPit.remove(it)
        driversOnTrack.add(it)
        it.car.driveStats.lane = PIT_EXIT_LANE
        it.car.driveStats.position = PIT_EXIT_POSITION
        it.car.driveStats.oldspeed = PIT_EXIT_SPEED
        it.car.driveStats.newspeed = PIT_EXIT_SPEED
        it.car.driveStats.pedal = PIT_EXIT_PEDAL
        it.car.driveStats.steer = 0
    }
}