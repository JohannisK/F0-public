package nl.johannisk.game

import io.ktor.server.application.Application
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import nl.johannisk.db.DriverRepository
import nl.johannisk.game.world.Car
import nl.johannisk.game.world.Driver
import nl.johannisk.game.world.DriveStats
import nl.johannisk.game.world.PhaseStats
import nl.johannisk.game.world.WeekendStats
import nl.johannisk.game.world.World
import org.slf4j.LoggerFactory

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
    val weekendStats: WeekendStats
)

internal val persistChannel = Channel<List<DriverSnapshot>>(Channel.CONFLATED)

internal fun snapshotDrivers(): List<DriverSnapshot> =
    World.driversOnTrack.map { it.toSnapshot(onTrack = true) } +
        World.driversInPit.map { it.toSnapshot(onTrack = false) }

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
    weekendStats = weekendStats.copy()
)

fun Application.startPersistWorker() {
    launch(Dispatchers.IO) {
        for (snapshot in persistChannel) {
            try {
                DriverRepository.upsertAll(snapshot)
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
