package nl.johannisk

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.*
import io.ktor.server.http.content.staticResources
import io.ktor.server.plugins.origin
import io.ktor.server.request.receive
import io.ktor.server.response.*
import io.ktor.server.routing.*
import nl.johannisk.game.registerDriver
import nl.johannisk.game.world.World
import nl.johannisk.rest.DriverRequest
import nl.johannisk.rest.ValidationResult
import nl.johannisk.service.DriverService

fun Application.configureRouting() {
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
            //call.respond(RaceWeekend.phase.getStandings())
        }

        get("/api/status") {
            //call.respond(RaceWeekend.phase.getStatus())
        }

        get("/api/podium") {
            //call.respond(PodiumStatsService.compute())
        }

        get("/api/fastestLap/{driver}") {
            val driver = call.parameters["driver"]
            if (driver.isNullOrBlank()) {
                call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing driver"))
                return@get
            }
            val phase = RaceWeekend.phase
            val phaseName = when (phase) {
                is PreSeason -> null
                is Podium -> "Race"
                else -> phase::class.simpleName
            }
            val speeds = phaseName?.let { FastestLapService.getSegmentSpeeds(it, driver) }
            call.respond(speeds ?: emptyMap<Int, Double>())
        }

        authenticate("auth-basic") {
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
                if (call.isAdmin()) {
                    call.respond(World.getState())
                } else {
                    call.respond(HttpStatusCode.Unauthorized)
                }
            }

            get("/api/drivers") {
                if (call.isAdmin()) {
                    val drivers = Drivers.all().map {
                        AdminDriverResponse(
                            name = it.name,
                            host = it.host,
                            driverNumber = it.car.driverNumber,
                            sourceAddress = it.sourceAddress,
                            resolvedIps = it.resolvedIps
                        )
                    }
                    call.respond(drivers)
                } else {
                    call.respond(HttpStatusCode.Unauthorized)
                }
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
                when (val result = DriverService.deleteDriver(name)) {
                    is ValidationResult.Success -> call.respond(HttpStatusCode.NoContent)
                    is ValidationResult.Error -> {
                        val status = if (result.message.contains("not found")) HttpStatusCode.NotFound else HttpStatusCode.BadRequest
                        call.respond(status, mapOf("error" to result.message))
                    }
                }
            }

            route("/api/weekend/config") {
                get {
                    if (call.isAdmin()) {
                        call.respond(RaceWeekend.getConfig())
                    } else {
                        call.respond(HttpStatusCode.Unauthorized)
                    }
                }

                put {
                    if (call.isAdmin()) {
                        val config = call.receive<WeekendConfigRequest>()
                        when (val result = RaceWeekend.updateConfig(config)) {
                            is ValidationResult.Success -> call.respond(HttpStatusCode.OK, RaceWeekend.getConfig())
                            is ValidationResult.Error -> call.respond(
                                HttpStatusCode.BadRequest,
                                mapOf("error" to result.message)
                            )
                        }
                    } else {
                        call.respond(HttpStatusCode.Unauthorized)
                    }
                }
            }
        }
    }
}

private fun RoutingCall.isAdmin() = principal<UserIdPrincipal>()?.name == "admin"
