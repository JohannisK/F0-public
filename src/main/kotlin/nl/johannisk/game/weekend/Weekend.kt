package nl.johannisk.game.weekend

import nl.johannisk.game.persistChannel
import nl.johannisk.game.snapshotTick
import nl.johannisk.game.weekend.phases.FreePractise1
import nl.johannisk.game.weekend.phases.FreePractise2
import nl.johannisk.game.weekend.phases.Phase
import nl.johannisk.game.weekend.phases.Podium
import nl.johannisk.game.weekend.phases.PreSeason
import nl.johannisk.game.weekend.phases.Qualifying
import nl.johannisk.game.weekend.phases.Race
import nl.johannisk.rest.ValidationResult
import nl.johannisk.rest.WeekendConfigRequest
import org.slf4j.LoggerFactory
import kotlin.time.Clock
import kotlin.time.Duration

object Weekend {
    private val log = LoggerFactory.getLogger("nl.johannisk.game.weekend.Weekend")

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

    fun getConfig(): WeekendConfigRequest {
        val preSeason = phases[0] as PreSeason
        val fp1 = phases[1] as FreePractise1
        val fp2 = phases[2] as FreePractise2
        val quali = phases[3] as Qualifying
        val race = phases[4] as Race
        return WeekendConfigRequest(
            fp1Start = preSeason.fp1Start,
            fp1End = fp1.fp1End,
            fp2Start = fp2.fp2Start,
            fp2End = fp2.fp2End,
            qStart = quali.qStart,
            qEnd = quali.qEnd,
            rStart = race.raceStart,
            rLaps = race.laps
        )
    }

    fun updateConfig(config: WeekendConfigRequest): ValidationResult {
        // Validate ordering
        if (config.fp1Start >= config.fp1End) return ValidationResult.Error("FP1 duration must be positive")
        if (config.fp1End > config.fp2Start) return ValidationResult.Error("FP1 must end before FP2 starts")
        if (config.fp2Start >= config.fp2End) return ValidationResult.Error("FP2 duration must be positive")
        if (config.fp2End > config.qStart) return ValidationResult.Error("FP2 must end before Qualifying starts")
        if (config.qStart >= config.qEnd) return ValidationResult.Error("Qualifying duration must be positive")
        if (config.qEnd > config.rStart) return ValidationResult.Error("Qualifying must end before Race starts")
        if (config.rLaps < 1 || config.rLaps > 100) return ValidationResult.Error("Race laps must be between 1 and 100")

        val preSeason = phases[0] as PreSeason
        val fp1 = phases[1] as FreePractise1
        val fp2 = phases[2] as FreePractise2
        val quali = phases[3] as Qualifying
        val race = phases[4] as Race

        // Only update phase boundaries that haven't already elapsed. Phase indices:
        // 0 PreSeason, 1 FP1, 2 FP2, 3 Qualifying, 4 Race, 5 Podium.
        val idx = currentIndex
        if (idx < 1) preSeason.fp1Start = config.fp1Start
        if (idx <= 1) fp1.fp1End = config.fp1End
        if (idx < 2) fp2.fp2Start = config.fp2Start
        if (idx <= 2) fp2.fp2End = config.fp2End
        if (idx < 3) quali.qStart = config.qStart
        if (idx <= 3) quali.qEnd = config.qEnd
        if (idx < 4) {
            race.raceStart = config.rStart
            race.laps = config.rLaps
        }

        log.info(
            "Weekend config updated: FP1 {} → {}, FP2 {} → {}, Q {} → {}, Race @ {} ({} laps)",
            preSeason.fp1Start, fp1.fp1End, fp2.fp2Start, fp2.fp2End, quali.qStart, quali.qEnd, race.raceStart, race.laps
        )

        // Mirror the game-loop pattern: push the latest snapshot into the persist
        // channel so the async worker writes it to the DB.
        persistChannel.trySend(snapshotTick())

        return ValidationResult.Success
    }
}