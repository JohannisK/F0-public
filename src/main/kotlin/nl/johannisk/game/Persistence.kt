package nl.johannisk.game

import io.ktor.server.application.Application
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import nl.johannisk.db.DriverRepository
import nl.johannisk.db.WeekendRepository
import nl.johannisk.game.weekend.Weekend
import nl.johannisk.game.weekend.phases.FreePractise1
import nl.johannisk.game.weekend.phases.FreePractise2
import nl.johannisk.game.weekend.phases.PreSeason
import nl.johannisk.game.weekend.phases.Qualifying
import nl.johannisk.game.weekend.phases.Race
import nl.johannisk.game.world.Car
import nl.johannisk.game.world.Driver
import nl.johannisk.game.world.DriveStats
import nl.johannisk.game.world.LapStats
import nl.johannisk.game.world.PhaseStats
import nl.johannisk.game.world.WeekendStats
import nl.johannisk.game.world.World
import org.slf4j.LoggerFactory
import kotlin.time.Instant

private val log = LoggerFactory.getLogger("nl.johannisk.game.Persistence")

data class DriverSnapshot(
    val number: Int,
    val name: String,
    val pass: String,
    val host: String,
    val sourceAddress: String,
    val resolvedIps: List<String>,
    val onTrack: Boolean,
    val order: Int,
    val errorCount: Int,
    val car: CarSnapshot
)

data class CarSnapshot(
    val livery1: String,
    val livery2: String,
    val engine: Int,
    val breaks: Int,
    val steering: Int,
    val driveStats: DriveStats,
    val phaseStats: Map<Int, PhaseStats>,
    val weekendStats: WeekendStats,
    val lapStats: LapStats
)

data class WeekendSnapshot(
    val currentIndex: Int,
    val fp1Start: Long,
    val fp1End: Long,
    val fp2Start: Long,
    val fp2End: Long,
    val qStart: Long,
    val qEnd: Long,
    val raceStart: Long,
    val laps: Int,
    val firstFinish: Long?
)

data class TickSnapshot(
    val drivers: List<DriverSnapshot>,
    val weekend: WeekendSnapshot
)

internal val persistChannel = Channel<TickSnapshot>(Channel.CONFLATED)

internal fun snapshotTick(): TickSnapshot = TickSnapshot(snapshotDrivers(), snapshotWeekend())

private fun snapshotDrivers(): List<DriverSnapshot> =
    World.driversOnTrack.map { it.toSnapshot(onTrack = true) } +
        World.driversInPit.map { it.toSnapshot(onTrack = false) }

private fun snapshotWeekend(): WeekendSnapshot {
    val phases = Weekend.phases
    val preSeason = phases[0] as PreSeason
    val fp1 = phases[1] as FreePractise1
    val fp2 = phases[2] as FreePractise2
    val q = phases[3] as Qualifying
    val race = phases[4] as Race
    return WeekendSnapshot(
        currentIndex = Weekend.currentIndex,
        fp1Start = preSeason.fp1Start.epochSeconds,
        fp1End = fp1.fp1End.epochSeconds,
        fp2Start = fp2.fp2Start.epochSeconds,
        fp2End = fp2.fp2End.epochSeconds,
        qStart = q.qStart.epochSeconds,
        qEnd = q.qEnd.epochSeconds,
        raceStart = race.raceStart.epochSeconds,
        laps = race.laps,
        firstFinish = race.firstFinish?.epochSeconds
    )
}

private fun Driver.toSnapshot(onTrack: Boolean) = DriverSnapshot(
    number = number,
    name = name,
    pass = pass,
    host = host,
    sourceAddress = sourceAddress,
    resolvedIps = resolvedIps,
    onTrack = onTrack,
    order = order,
    errorCount = errorCount,
    car = car.toSnapshot()
)

private fun Car.toSnapshot() = CarSnapshot(
    livery1 = livery1,
    livery2 = livery2,
    engine = engine,
    breaks = breaks,
    steering = steering,
    driveStats = driveStats.copy(),
    phaseStats = phaseStats.mapValues { (_, v) -> v.copy() },
    weekendStats = weekendStats.copy(),
    lapStats = LapStats(
        startTime = lapStats.startTime,
        endTime = lapStats.endTime,
        segmentSpeeds = lapStats.segmentSpeeds.toMutableMap()
    )
)

fun Application.startPersistWorker() {
    launch(Dispatchers.IO) {
        for (snap in persistChannel) {
            try {
                DriverRepository.upsertAll(snap.drivers)
                WeekendRepository.save(snap.weekend)
            } catch (e: Exception) {
                log.error("Persist failed", e)
            }
        }
    }
}

fun Application.restoreWorldState() {
    val (onTrack, inPit) = DriverRepository.loadAll().partition { (_, isOnTrack) -> isOnTrack }
    World.driversOnTrack.addAll(onTrack.map { it.first })
    World.driversInPit.addAll(inPit.map { it.first })
    log.info(
        "Restored {} driver(s): {} on track, {} in pit",
        onTrack.size + inPit.size, onTrack.size, inPit.size
    )
}

fun Application.restoreWeekendState() {
    val snap = WeekendRepository.load() ?: run {
        log.info("No weekend state in DB, using fresh schedule")
        return
    }
    val phases = Weekend.phases
    (phases[0] as PreSeason).fp1Start = Instant.fromEpochSeconds(snap.fp1Start)
    (phases[1] as FreePractise1).fp1End = Instant.fromEpochSeconds(snap.fp1End)
    val fp2 = phases[2] as FreePractise2
    fp2.fp2Start = Instant.fromEpochSeconds(snap.fp2Start)
    fp2.fp2End = Instant.fromEpochSeconds(snap.fp2End)
    val q = phases[3] as Qualifying
    q.qStart = Instant.fromEpochSeconds(snap.qStart)
    q.qEnd = Instant.fromEpochSeconds(snap.qEnd)
    val race = phases[4] as Race
    race.raceStart = Instant.fromEpochSeconds(snap.raceStart)
    race.laps = snap.laps
    race.firstFinish = snap.firstFinish?.let { Instant.fromEpochSeconds(it) }
    Weekend.currentIndex = snap.currentIndex
    log.info("Restored weekend state: phase {} of {}", snap.currentIndex, phases.size)
}
