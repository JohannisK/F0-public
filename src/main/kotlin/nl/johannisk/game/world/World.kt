package nl.johannisk.game.world

import nl.johannisk.game.track.Track

object World {

    val track: Track = Track.loadZandvoort()

    val driversOnTrack = mutableListOf<Driver>()
    val driversInPit = mutableListOf<Driver>()
    val drivers
        get() = (driversOnTrack + driversInPit).toList()

    fun tick() {

    }
}
