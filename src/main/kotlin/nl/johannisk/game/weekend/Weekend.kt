package nl.johannisk.game.weekend

import nl.johannisk.game.weekend.phases.Phase
import nl.johannisk.game.weekend.phases.PreSeason
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

object Weekend {
    private var currentIndex: Int = 0
    val current: Phase
        get() = phases[currentIndex]

    val phases: List<Phase> = listOf(
        PreSeason(Clock.System.now().plus(Duration.parse("10m"))),
    )

    fun tick() {

    }
}