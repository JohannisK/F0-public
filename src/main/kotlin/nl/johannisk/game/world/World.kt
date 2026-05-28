package nl.johannisk.game.world

import kotlinx.coroutines.sync.Mutex
import nl.johannisk.game.*
import nl.johannisk.game.weekend.Weekend
import nl.johannisk.game.world.World.mutex
import nl.johannisk.game.world.track.Track
import nl.johannisk.rest.CarPositionResponse

object World {

    /** Guards all game-state reads and mutations. Held by the game loop during its active phase. */
    val mutex = Mutex()

    /**
     * Gate for `/api/cars` polling: held by the game loop for at least
     * `REQUEST_TIMEOUT_MILLIS` each tick (active work + any padding), then
     * released for the remainder of the tick. Handlers block while the gate is
     * held and serve freely during the idle window. Take this BEFORE [mutex]
     * to avoid lock-order inversions.
     */
    val carsGate = Mutex()

    val track: Track = Track.loadZandvoort()

    val driversOnTrack = mutableListOf<Driver>()
    val driversInPit = mutableListOf<Driver>()
    val drivers
        get() = (driversOnTrack + driversInPit).toList()

    fun tick() {
        if(Weekend.current.shouldUpdate) {
            leavePit()
            drive()
            determineOrder()
        }

        persistChannel.trySend(snapshotTick())
    }

    fun getCars(): List<CarPositionResponse> {
        return driversOnTrack.map { CarPositionResponse(
            it.name,
            it.number,
            it.car.livery1,
            it.car.livery2,
            it.car.driveStats.lane,
            it.car.driveStats.position,
            it.car.driveStats.segment,
            it.car.driveStats.positionInSegment,
            it.car.driveStats.speed,
            false
        ) } + driversInPit.map { CarPositionResponse(
            it.name,
            it.number,
            it.car.livery1,
            it.car.livery2,
            2,
            3590.0 - (5 * driversInPit.indexOf(it)),
            0,
            0.0,
            0.0,
            true
        )}
    }
}
