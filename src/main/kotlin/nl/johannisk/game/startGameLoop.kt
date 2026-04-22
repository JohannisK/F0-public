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
import kotlin.time.Clock

private var gameLoopJob: Job? = null

fun Application.startGameLoop() {
    gameLoopJob = launch {
        while (true) {
            val start = Clock.System.now().toEpochMilliseconds()
            World.mutex.withLock {
                Weekend.tick()
                World.tick()
            }
            val elapsed = Clock.System.now().toEpochMilliseconds() - start
            delay((500L - elapsed).coerceAtLeast(0))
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