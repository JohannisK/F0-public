package nl.johannisk

import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.launch
import nl.johannisk.db.configureDatabase
import nl.johannisk.dummydrivers.*
import nl.johannisk.game.restoreWeekendState
import nl.johannisk.game.restoreWorldState
import nl.johannisk.game.startGameLoop
import nl.johannisk.game.startPersistWorker

val isServer = true
val isClient = !isServer

fun main(args: Array<String>) {
    EngineMain.main(args)
}

fun Application.module() {
    install(ContentNegotiation) {
        json()
    }
    if(isServer) {
        configureDatabase()
        restoreWeekendState()
        restoreWorldState()
        startPersistWorker()
    }
    if (isClient) {
        val drivers = DummyDrivers.subList(0, 16)
        configureRouting(drivers)
        monitor.subscribe(ServerReady) {
            for (driver in drivers) {
                val jsonString = """
        {
            "driverNumber": ${driver.getNumber()},
            "driverName": "${driver.getRoute()}",
            "driverPass": "security!!!!",
            "livery1": "${driver.getLivery().first}",
            "livery2": "${driver.getLivery().second}",
            "engine": ${driver.getEngine()},
            "breaks": ${driver.getBreaking()},
            "steering": ${driver.getSteering()},
            "host": "${driver.getHost()}:${
                    environment.config.property("ktor.deployment.port").getString()
                }/${driver.getRoute()}"
        }
    """.trimIndent()

                launch {
                    val client = HttpClient() {}
                    client.post(
                       /* "${driver.getHost()}:${
                            environment.config.property("ktor.deployment.port").getString()
                        }*/"http://192.168.1.39:8080/driver"
                    ) {
                        contentType(ContentType.Application.Json)
                        setBody(jsonString)
                    }
                    //println("Driver Registration: ${post.status}: ${post.body<String>()}")
                }
            }
        }
    }
    if(isServer) {
        startGameLoop()
        configureRouting()
    }
}

private fun Application.configureRouting(drivers: List<Driver>) {
    routing {
        drivers.forEach { driver ->
            route(driver.getRoute()) {
                get("/heartbeat") {
                    call.respond(HttpStatusCode.OK)
                }
                post("/pit") {
                    try {
                        val pitAction: PitAction = driver.handlePit(call.receive<PitView>())
                        call.respond(HttpStatusCode.OK, pitAction)
                    } catch (e: Exception) {
                        //println("Exception in /pit for ${driver.getRoute()}: $e")
                        call.respond(HttpStatusCode.OK, PitAction(true))
                    }
                }
                post("/drive") {
                    try {
                        val driverAction: DriverAction = driver.handleDrive(call.receive<DriverView>())
                        call.respond(HttpStatusCode.OK, driverAction)
                    } catch (e: Exception) {
                        //println("Exception in /drive for ${driver.getRoute()}: $e")
                        call.respond(HttpStatusCode.OK, DriverAction(0, 0, false))
                    }
                }
            }
        }
    }
}