package nl.johannisk

import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.http.content.*
import io.ktor.server.plugins.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.sync.withLock
import nl.johannisk.db.DriverRepository
import nl.johannisk.game.registerDriver
import nl.johannisk.game.weekend.Weekend
import nl.johannisk.game.world.World
import nl.johannisk.rest.AdminDriverResponse
import nl.johannisk.rest.DriverRequest
import nl.johannisk.rest.ValidationResult
import nl.johannisk.rest.WeekendConfigRequest
import nl.johannisk.rest.createPodium

fun Application.configureRouting() {
    install(ContentNegotiation) {
        json()
    }
    install(Authentication) {
        basic("auth-basic") {
            realm = "F0 Admin"
            validate { credentials ->
                if (credentials.name == "admin" && credentials.password == "106476164086516498651469cbgf2b62v7q3vc1364q89t7g9fqigcb4i73wfgqi7f") {
                    UserIdPrincipal(credentials.name)
                } else null
            }
        }
    }
    routing {
        staticResources("/", "static")

        route("driver") {
            post {
                val driverRequest = call.receive<DriverRequest>()
                val sourceAddress = call.request.origin.remoteAddress
                when (val result = registerDriver(driverRequest, sourceAddress)) {
                    is ValidationResult.Success -> {
                        call.respond(HttpStatusCode.OK, driverRequest)
                    }
                    is ValidationResult.Error -> {
                        call.respond(HttpStatusCode.BadRequest, mapOf("error" to result.message))
                    }
                }
            }
        }

        get("/api/standings") {
            val standings = World.mutex.withLock { Weekend.current.standings }
            call.respond(standings)
        }

        get("/api/status") {
            val status = World.mutex.withLock { Weekend.current.status }
            call.respond(status)
        }

        get("/api/podium") {
            val podium = World.mutex.withLock { createPodium() }
            call.respond(podium)
        }

        get("/api/fastestLaps/{driver}") {
            val driver = call.parameters["driver"]
            if (driver.isNullOrBlank()) {
                call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing driver"))
                return@get
            }
            val speeds = World.mutex.withLock {
                World.drivers.firstOrNull { it.name == driver }
                    ?.car?.weekendStats?.fastestLapSegmentSpeeds
                    ?.toMap()
            }
            call.respond(speeds ?: emptyMap<Int, Double>())
        }

        authenticate("auth-basic") {
            get("/api/login") {
                if (call.isAdmin()) {
                    call.respond(HttpStatusCode.OK, "OK")
                }

                call.respond(HttpStatusCode.Unauthorized)
            }
            get("/track/zandvoort.csv") {
                if (call.isAdmin()) {
                    val csvContent = this::class.java.classLoader.getResource("Zandvoort.csv")?.readText()
                    if (csvContent != null) {
                        call.respondText(csvContent, ContentType.Text.CSV)
                    } else {
                        call.respond(HttpStatusCode.NotFound, "Track data not found")
                    }
                } else {
                    call.respond(HttpStatusCode.Unauthorized)
                }
            }

            get("/api/cars") {
                if (!call.isAdmin()) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@get
                }
                // carsGate is held by the game loop only during the active part of
                // each tick; during the inter-tick delay handlers go straight through.
                // Snapshot under both locks, respond outside.
                val cars = World.carsGate.withLock {
                    World.mutex.withLock { World.getCars() }
                }
                call.respond(cars)
            }

            get("/api/drivers") {
                if (!call.isAdmin()) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@get
                }
                val drivers = World.mutex.withLock {
                    World.drivers.map {
                        AdminDriverResponse(
                            name = it.name,
                            host = it.host,
                            driverNumber = it.number,
                            sourceAddress = it.sourceAddress,
                            resolvedIps = it.resolvedIps
                        )
                    }
                }
                call.respond(drivers)
            }

            delete("/api/drivers/{name}") {
                if (!call.isAdmin()) {
                    call.respond(HttpStatusCode.Unauthorized)
                    return@delete
                }
                val name = call.parameters["name"]
                if (name.isNullOrBlank()) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing driver name"))
                    return@delete
                }
                World.mutex.withLock {
                    World.driversOnTrack.removeIf { name == it.name }
                    World.driversInPit.removeIf { name == it.name }
                }
                DriverRepository.deleteByName(name)
                call.respond(HttpStatusCode.NoContent)
            }

            route("/api/weekend/config") {
                get {
                    if (!call.isAdmin()) {
                        call.respond(HttpStatusCode.Unauthorized)
                        return@get
                    }
                    val config = World.mutex.withLock { Weekend.getConfig() }
                    call.respond(config)
                }

                put {
                    if (!call.isAdmin()) {
                        call.respond(HttpStatusCode.Unauthorized)
                        return@put
                    }
                    val config = call.receive<WeekendConfigRequest>()
                    val outcome = World.mutex.withLock {
                        when (val result = Weekend.updateConfig(config)) {
                            is ValidationResult.Success -> ValidationResult.Success to Weekend.getConfig()
                            is ValidationResult.Error -> result to null
                        }
                    }
                    when (val result = outcome.first) {
                        is ValidationResult.Success -> call.respond(HttpStatusCode.OK, outcome.second!!)
                        is ValidationResult.Error -> call.respond(
                            HttpStatusCode.BadRequest,
                            mapOf("error" to result.message)
                        )
                    }
                }
            }
        }
    }
}

private fun RoutingCall.isAdmin() = principal<UserIdPrincipal>()?.name == "admin"
