package nl.johannisk.game

import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopPreparing
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withLock
import nl.johannisk.game.weekend.Weekend
import nl.johannisk.game.world.World
import org.slf4j.LoggerFactory
import kotlin.time.Clock

private var gameLoopJob: Job? = null
private val log = LoggerFactory.getLogger("GameLoop")

fun Application.startGameLoop() {
    gameLoopJob = launch {
        while (true) {
            // Hold carsGate for at least REQUEST_TIMEOUT_MILLIS (padding with
            // an in-gate delay if active work finishes faster), then release
            // and spend any remaining tick time outside the locks so /api/cars
            // serves freely during the idle window.
            val start = Clock.System.now().toEpochMilliseconds()
            var pollDriversDone = 0L
            var updateWorldDone = 0L
            var gateHeld = 0L
            World.carsGate.withLock {
                World.mutex.withLock {
                    Weekend.tick()
                    pollDrivers()
                    pollDriversDone = Clock.System.now().toEpochMilliseconds() - start
                    World.tick()
                    updateWorldDone = Clock.System.now().toEpochMilliseconds() - start
                }
                val active = Clock.System.now().toEpochMilliseconds() - start
                val padGate = (GameConfig.REQUEST_TIMEOUT_MILLIS - active).coerceAtLeast(0)
                if (padGate > 0) delay(padGate)
                gateHeld = Clock.System.now().toEpochMilliseconds() - start
            }
            val elapsed = Clock.System.now().toEpochMilliseconds() - start
            val delay = (GameConfig.TICK_MILLIS - elapsed).coerceAtLeast(0)
            log.info("Tick: pollDrivers{$pollDriversDone}, updateWorld{${updateWorldDone - pollDriversDone}}, gateHeld{$gateHeld}, delay{$delay}")
            delay(delay)
        }
    }

    monitor.subscribe(ApplicationStopPreparing) {
        val job = gameLoopJob ?: return@subscribe
        log.info("Stopping game loop before application shutdown")
        runBlocking { job.cancelAndJoin() }
        gameLoopJob = null
        log.info("Game loop stopped")
    }
}