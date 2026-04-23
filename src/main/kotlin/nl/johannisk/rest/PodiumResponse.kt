package nl.johannisk.rest

import kotlinx.serialization.Serializable
import nl.johannisk.db.Drivers
import nl.johannisk.game.weekend.Weekend
import nl.johannisk.game.weekend.phases.FreePractise1
import nl.johannisk.game.weekend.phases.FreePractise2
import nl.johannisk.game.weekend.phases.Podium
import nl.johannisk.game.weekend.phases.Qualifying
import nl.johannisk.game.weekend.phases.Race
import nl.johannisk.game.world.World
import nl.johannisk.game.world.World.drivers

@Serializable
data class PodiumResponse(
    val finalized: Boolean,
    val standings: List<DriverPodiumEntry>,
    val honoraryMentions: HonoraryMentions
)

@Serializable
data class DriverPodiumEntry(
    val position: Int,
    val driverNumber: Int,
    val driverName: String,
    val lapsCompleted: Int,
    val bestRaceLapMs: Long?,
    val bestLapByPhase: Map<String, Long>,
    val lapsByPhase: Map<String, Int>,
    val topSpeed: Double,
    val crashes: Int
)

@Serializable
data class HonoraryMentions(
    val topSpeed: TopSpeedMention?,
    val bestLap: BestLapMention?,
    val mostCrashes: CrashMention?,
    val cleanestDriver: CleanestDriverMention?
)

@Serializable
data class TopSpeedMention(
    val driverName: String,
    val driverNumber: Int,
    val topSpeed: Double
)

@Serializable
data class BestLapMention(
    val driverName: String,
    val driverNumber: Int,
    val phase: String,
    val lapTimeMs: Long
)

@Serializable
data class CrashMention(
    val driverName: String,
    val driverNumber: Int,
    val crashes: Int
)

@Serializable
data class CleanestDriverMention(
    val driverName: String,
    val driverNumber: Int,
    val crashes: Int
)


fun createPodium(): PodiumResponse {
    val fp1 = Weekend.phases[1] as FreePractise1
    val fp2 = Weekend.phases[2] as FreePractise2
    val quali = Weekend.phases[3] as Qualifying
    val race = Weekend.phases[4] as Race
    val podium = Weekend.phases[5] as Podium


    val finalized = Weekend.current is Podium
    val baseStandings = if (finalized) podium.standings else race.standings

    val standings = baseStandings
        .sortedBy { it.standing ?: Int.MAX_VALUE }
        .mapIndexedNotNull { index, standing ->
            val driver = drivers.firstOrNull { it.name == standing.driverName } ?: return@mapIndexedNotNull null
            val perPhaseBest = driver.car.phaseStats
                .mapNotNull { (key, stats) -> stats.bestLap?.let { Weekend.phases[key].status.phase to it } }
                .toMap()
            val perPhaseLaps = driver.car.phaseStats
                .entries.associate { (key, stats) -> Weekend.phases[key].status.phase to stats.lapCount }
            DriverPodiumEntry(
                position = standing.standing ?: (index + 1),
                driverNumber = standing.driverNumber,
                driverName = standing.driverName,
                lapsCompleted = standing.lapsCompleted,
                bestRaceLapMs = standing.bestLapTimeMs,
                bestLapByPhase = perPhaseBest,
                lapsByPhase = perPhaseLaps,
                topSpeed = driver.car.weekendStats.maxSpeed,
                crashes = driver.car.weekendStats.crashCount
            )
        }

    val topSpeedMention = drivers
        .maxByOrNull { it.car.weekendStats.maxSpeed }
        ?.let { TopSpeedMention(it.name, it.number, it.car.weekendStats.maxSpeed) }

    val bestLapMention = drivers
        .flatMap { d ->
            d.car.phaseStats.mapNotNull { (key, stats) ->
                stats.bestLap?.let { Triple(d, Weekend.phases[key].status.phase, it) }
            }
        }
        .minByOrNull { it.third }
        ?.let { (d, phase, lapMs) -> BestLapMention(d.name, d.number, phase, lapMs) }


    val mostCrashesMention = drivers
        .maxByOrNull { it.car.weekendStats.crashCount }
        ?.let { CrashMention(it.name, it.number, it.car.weekendStats.crashCount) }

    val cleanestDriverMention = drivers
        .minByOrNull { it.car.weekendStats.crashCount }
        ?.let { CleanestDriverMention(it.name, it.number, it.car.weekendStats.crashCount) }

    return PodiumResponse(
        finalized = finalized,
        standings = standings,
        honoraryMentions = HonoraryMentions(
            topSpeed = topSpeedMention,
            bestLap = bestLapMention,
            mostCrashes = mostCrashesMention,
            cleanestDriver = cleanestDriverMention
        )
    )
}