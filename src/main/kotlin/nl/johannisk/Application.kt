package nl.johannisk

import io.ktor.server.application.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.serialization.kotlinx.json.*
import nl.johannisk.db.configureDatabase
import nl.johannisk.game.restoreWeekendState
import nl.johannisk.game.restoreWorldState
import nl.johannisk.game.startGameLoop
import nl.johannisk.game.startPersistWorker

fun main(args: Array<String>) {
    EngineMain.main(args)
}

fun Application.module() {
    install(ContentNegotiation) {
        json()
    }
    configureDatabase()
    restoreWeekendState()
    restoreWorldState()
    startPersistWorker()
    startGameLoop()
    configureRouting()
}
