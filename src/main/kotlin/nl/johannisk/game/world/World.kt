package nl.johannisk.game.world

import kotlinx.coroutines.sync.Mutex
import nl.johannisk.game.determineOrder
import nl.johannisk.game.leavePit
import nl.johannisk.game.presentation.CarPositionResponse
import nl.johannisk.game.persistChannel
import nl.johannisk.game.pollDrivers
import nl.johannisk.game.snapshotDrivers
import nl.johannisk.game.world.track.Track
import nl.johannisk.game.weekend.Weekend

object World {

    val mutex = Mutex()

    val track: Track = Track.loadZandvoort()

    val driversOnTrack = mutableListOf<Driver>()
    val driversInPit = mutableListOf<Driver>()
    val drivers
        get() = (driversOnTrack + driversInPit).toList()

    suspend fun tick() {
        //dummy driving
        if(Weekend.current.shouldUpdate) {
            determineOrder()
            pollDrivers()
            leavePit()
            driversOnTrack.forEach {
                it.car.driveStats.position += 40;
                it.car.driveStats.position %= track.getLength(it.car.driveStats.lane)
            }
        }
        //dummy driving

        persistChannel.trySend(snapshotDrivers())
    }

    fun getCars(): List<CarPositionResponse> {
        return driversOnTrack.map { CarPositionResponse(
            it.name,
            it.number,
            it.car.livery1,
            it.car.livery2,
            it.car.driveStats.lane,
            it.car.driveStats.position,
            it.car.driveStats.newspeed
        ) }
    }
}
