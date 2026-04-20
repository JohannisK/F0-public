package nl.johannisk.game.weekend.phases

import nl.johannisk.game.world.World
import nl.johannisk.rest.StatusResponse
import kotlin.time.Clock
import kotlin.time.Instant

sealed interface Phase {
    val collisions: Boolean
    val canPit: Boolean
    val shouldUpdate: Boolean
    val canRegister: Boolean
    val canModifyCar: Boolean

    fun getStatus(): StatusResponse

    fun initPhase(previousPhase: Phase) {
        val allDrivers = World.drivers
        World.driversOnTrack.clear()
        World.driversInPit.clear()
        World.driversInPit.addAll(allDrivers)
    }
}

data class PreSeason(var fp1Start: Instant) : Phase {
    override val collisions = false
    override val canPit = false
    override val shouldUpdate = false
    override val canRegister = true
    override val canModifyCar = true

    override fun getStatus(): StatusResponse {
        return StatusResponse("Pre-Season", null, (fp1Start.epochSeconds - Clock.System.now().epochSeconds).coerceAtLeast(0))
    }
}