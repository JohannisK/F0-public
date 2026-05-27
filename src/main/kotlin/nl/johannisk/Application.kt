package nl.johannisk

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.*
import io.ktor.server.application.install
import io.ktor.server.netty.EngineMain
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.johannisk.db.configureDatabase
import nl.johannisk.dummydrivers.Driver
import nl.johannisk.dummydrivers.DriverAction
import nl.johannisk.dummydrivers.DriverView
import nl.johannisk.dummydrivers.DummyDrivers
import nl.johannisk.dummydrivers.PitAction
import nl.johannisk.dummydrivers.PitView
import nl.johannisk.game.restoreWeekendState
import nl.johannisk.game.restoreWorldState
import nl.johannisk.game.startGameLoop
import nl.johannisk.game.startPersistWorker
import kotlin.collections.forEach

val isServer = false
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
                        }*/"http://localhost:8080/driver"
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