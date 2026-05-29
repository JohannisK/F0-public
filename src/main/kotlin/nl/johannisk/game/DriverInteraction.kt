package nl.johannisk.game

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import nl.johannisk.game.presentation.DriverView
import nl.johannisk.game.presentation.PitView
import nl.johannisk.game.weekend.Weekend
import nl.johannisk.game.world.Driver
import nl.johannisk.game.world.World
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("ClientInteraction")

private val client = HttpClient {
    install(ContentNegotiation) {
        json()
    }
    install(HttpTimeout) {
        requestTimeoutMillis = GameConfig.REQUEST_TIMEOUT_MILLIS
        connectTimeoutMillis = GameConfig.REQUEST_TIMEOUT_MILLIS
        socketTimeoutMillis = GameConfig.REQUEST_TIMEOUT_MILLIS
    }
    expectSuccess = true
}

fun determineOrder() {
    val (crashed, healthy) = World.driversOnTrack.partition {
        it.car.driveStats.crashed > 0 || it.car.driveStats.collided > 0
    }
    val inPit = World.driversInPit

    var order = 0
    if (healthy.isNotEmpty()) {
        val sorted = healthy.sortedBy { it.car.positionOnLane0() }
        val n = sorted.size
        val lapLength = World.track.getLength(0)

        var maxGap = -1.0
        var gapIdx = 0
        for (i in 0 until n) {
            val here = sorted[i].car.positionOnLane0()
            val next = sorted[(i + 1) % n].car.positionOnLane0()
            val gap = if (i < n - 1) next - here else lapLength - here + next
            if (gap > maxGap) {
                maxGap = gap
                gapIdx = i
            }
        }

        var idx = gapIdx
        repeat(n) {
            sorted[idx].order = order++
            idx = (idx - 1 + n) % n
        }
    }

    crashed.forEach { it.order = order++ }
    inPit.forEach { it.order = order++ }
}

suspend fun pollDrivers() = coroutineScope {
    if (Weekend.current.shouldUpdate) {
        val overview = createOverview()
        val trackPolls = World.driversOnTrack.map { driver ->
            async {
                poll<DriverAction>(driver, "drive", DriverView.build(driver, overview))?.let { action ->
                    driver.car.driveStats.pedal = action.pedal.coerceIn(-5, 5)
                    driver.car.driveStats.steer = action.steer.coerceIn(-1, 1)
                    driver.car.driveStats.inPit = action.enterPit
                }
            }
        }

        val pitView = PitView.build()
        val pitPolls = World.driversInPit.map { driver ->
            async {
                poll<PitAction>(driver, "pit", pitView)?.let { action ->
                    driver.car.driveStats.inPit = !action.leavePit
                }
            }
        }

        trackPolls.awaitAll()
        pitPolls.awaitAll()
    } else {
        (World.driversOnTrack + World.driversInPit).map { driver ->
            async { heartbeat(driver) }
        }.awaitAll()
    }
}

private suspend inline fun <reified T> poll(driver: Driver, path: String, body: Any): T? {
    return try {
        val response: T = client.post("${driver.host.removeSuffix("/")}/$path") {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()
        driver.errorCount = 0
        response
    } catch (e: Exception) {
        driver.errorCount++
        log.warn("{} poll /{} failed (errorCount={}): {}", driver.name, path, driver.errorCount, e.message)
        if(driver.errorCount > 40) {
            driver.car.driveStats.inPit = true
        }
        null
    }
}

private suspend fun heartbeat(driver: Driver) {
    try {
        client.get("${driver.host.removeSuffix("/")}/heartbeat")
        driver.errorCount = 0
    } catch (e: Exception) {
        driver.errorCount++
        if(driver.errorCount < 5 || driver.errorCount % 50 == 0) {
            log.warn("{} heartbeat failed (errorCount={}): {}", driver.name, driver.errorCount, e.message)
        }
    }
}

@Serializable
data class DriverAction(
    val pedal: Int,
    val steer: Int,
    val enterPit: Boolean
)

@Serializable
data class PitAction(
    val leavePit: Boolean
)
