package nl.johannisk.game.weekend

import nl.johannisk.game.weekend.phases.FreePractise1
import nl.johannisk.game.weekend.phases.FreePractise2
import nl.johannisk.game.weekend.phases.Phase
import nl.johannisk.game.weekend.phases.Podium
import nl.johannisk.game.weekend.phases.PreSeason
import nl.johannisk.game.weekend.phases.Qualifying
import nl.johannisk.game.weekend.phases.Race
import kotlin.time.Clock
import kotlin.time.Duration

object Weekend {
    var currentIndex: Int = 0
    val previous: Phase
        get() = phases[currentIndex - 1]
    val current: Phase
        get() = phases[currentIndex]

    val fp1Start = Clock.System.now().plus(Duration.parse("10s"))
    /*
    val fp1End = fp1Start + Duration.parse("30s")
    val fp2Start = fp1End + Duration.parse("10s")
    val fp2End = fp2Start + Duration.parse("30s")
    val qStart = fp2End + Duration.parse("10s")
    val qEnd = qStart + Duration.parse("30s")
    val raceStart = qEnd + Duration.parse("10s")
    val laps = 2
     */

    val fp1End = fp1Start + Duration.parse("3m")
    val fp2Start = fp1End + Duration.parse("10s")
    val fp2End = fp2Start + Duration.parse("3m")
    val qStart = fp2End + Duration.parse("1s")
    val qEnd = qStart + Duration.parse("3m")
    val raceStart = qEnd + Duration.parse("1s")
    val laps = 2
    val phases: List<Phase> = listOf(
        PreSeason(fp1Start),
        FreePractise1(fp1End),
        FreePractise2(fp2Start, fp2End),
        Qualifying(qStart, qEnd),
        Race(raceStart, laps),
        Podium(),
    )

    fun tick() {
        if (current.isFinished) {
            currentIndex++
            current.initPhase()
        }
    }
}