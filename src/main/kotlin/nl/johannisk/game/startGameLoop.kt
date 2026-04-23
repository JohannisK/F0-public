package nl.johannisk.game

import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopPreparing
import io.ktor.server.application.log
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
            val start = Clock.System.now().toEpochMilliseconds()
            var pollDriversDone = 0L;
            World.mutex.withLock {
                Weekend.tick()
                pollDrivers()
                pollDriversDone = Clock.System.now().toEpochMilliseconds() - start
                World.tick()
            }
            val elapsed = Clock.System.now().toEpochMilliseconds() - start
            val delay = (GameConfig.TICK_MILLIS - elapsed).coerceAtLeast(0)
            delay(delay)
            log.info("Tick: pollDrivers{$pollDriversDone}, updateWorld{${elapsed - pollDriversDone}}, delay{$delay}")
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