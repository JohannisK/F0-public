package nl.johannisk.game.weekend.phases

import nl.johannisk.game.positionCar
import nl.johannisk.game.weekend.Weekend
import nl.johannisk.game.world.DriveStats
import nl.johannisk.game.world.Driver
import nl.johannisk.game.world.LapStats
import nl.johannisk.game.world.World
import nl.johannisk.game.world.World.track
import nl.johannisk.rest.DriverStandingResponse
import nl.johannisk.rest.StatusResponse
import kotlin.math.min
import kotlin.time.Clock
import kotlin.time.Instant

sealed interface Phase {
    val key: String
    val isFinished: Boolean
    val collisions: Boolean
    val canPit: Boolean
    val shouldUpdate: Boolean
    val canRegister: Boolean
    val canModifyCar: Boolean
    val status: StatusResponse
    val standings: List<DriverStandingResponse>

    fun initPhase() {
        val allDrivers = World.drivers
        World.driversOnTrack.clear()
        World.driversInPit.clear()
        allDrivers.forEach {
            it.car.driveStats = DriveStats()
            it.car.lapStats = LapStats()
        }
        World.driversInPit.addAll(sorted(allDrivers))
    }

    fun sorted(allDrivers: List<Driver>): Collection<Driver>
}

data class PreSeason(var fp1Start: Instant) : Phase {
    override val key = "PRESEASON"
    override val isFinished: Boolean
        get() = Clock.System.now() > fp1Start
    override val collisions = false
    override val canPit = false
    override val shouldUpdate = false
    override val canRegister = true
    override val canModifyCar = true
    override val status: StatusResponse
        get() = StatusResponse("Pre-Season", null, fp1Start, null, null)
    override val standings: List<DriverStandingResponse>
        get() = (World.driversOnTrack + World.driversInPit).map {
                DriverStandingResponse(
                    null,
                    it.number,
                    it.name,
                    it.car.livery1,
                    it.car.livery2,
                    null,
                    0
                )
            }

    override fun sorted(allDrivers: List<Driver>): Collection<Driver> {
        return allDrivers
    }
}

data class FreePractise1(var fp1End: Instant) : Phase {
    override val key = "FP1"
    override val isFinished: Boolean
        get() = Clock.System.now() > fp1End
                override val collisions = false
    override val canPit = true
    override val shouldUpdate = true
    override val canRegister = true
    override val canModifyCar = true
    override val status: StatusResponse
        get() = StatusResponse("Free Practise 1", null, fp1End, null, null)
    override val standings: List<DriverStandingResponse>
        get() = World.drivers
            .sortedWith(compareBy(nullsLast()) { it.car.phase.bestLap })
            .mapIndexed { index, driver ->
            DriverStandingResponse(
                index + 1,
                driver.number,
                driver.name,
                driver.car.livery1,
                driver.car.livery2,
                driver.car.phase.bestLap,
                driver.car.phase.lapCount
            )
        }

    override fun sorted(allDrivers: List<Driver>): Collection<Driver> {
        return allDrivers
    }
}

data class FreePractise2(var fp2Start: Instant, var fp2End: Instant) : Phase {
    override val key = "FP2"
    override val isFinished: Boolean
        get() = Clock.System.now() > fp2End
    override val collisions = true
    override val canPit = true
    override val shouldUpdate: Boolean
        get() = Clock.System.now() > fp2Start
    override val canRegister = true
    override val canModifyCar = true
    override val status: StatusResponse
        get() = StatusResponse("Free Practise 2", fp2Start, fp2End, null, null)
    override val standings: List<DriverStandingResponse>
        get() = World.drivers
            .sortedWith(compareBy(nullsLast()) { it.car.phase.bestLap })
            .mapIndexed { index, driver ->
                DriverStandingResponse(
                    index + 1,
                    driver.number,
                    driver.name,
                    driver.car.livery1,
                    driver.car.livery2,
                    driver.car.phase.bestLap,
                    driver.car.phase.lapCount
                )
            }

    override fun sorted(allDrivers: List<Driver>): Collection<Driver> {
        return allDrivers.sortedWith(compareByDescending(nullsLast()) { it.car.previousPhase.bestLap })
    }
}

data class Qualifying(var qStart: Instant, var qEnd: Instant) : Phase {
    override val key = "Q"
    override val isFinished: Boolean
        get() = Clock.System.now() > qEnd
    override val collisions = true
    override val canPit = true
    override val shouldUpdate: Boolean
        get() = Clock.System.now() > qStart
    override val canRegister = false
    override val canModifyCar = false
    override val status: StatusResponse
        get() = StatusResponse("Qualifying", qStart, qEnd, null, null)
    override val standings: List<DriverStandingResponse>
        get() = World.drivers
            .sortedWith(compareBy(nullsLast()) { it.car.phase.bestLap })
            .mapIndexed { index, driver ->
                DriverStandingResponse(
                    index + 1,
                    driver.number,
                    driver.name,
                    driver.car.livery1,
                    driver.car.livery2,
                    driver.car.phase.bestLap,
                    driver.car.phase.lapCount
                )
            }

    override fun sorted(allDrivers: List<Driver>): Collection<Driver> {
        return allDrivers.sortedWith(compareBy(nullsLast()) { it.car.previousPhase.bestLap })
    }
}

data class Race(var raceStart: Instant, var laps: Int) : Phase {
    override val key = "R"
    override val isFinished: Boolean
        get() = isRaceDone()
    override val collisions = true
    override val canPit = false
    override val shouldUpdate: Boolean
        get() = Clock.System.now() > raceStart
    override val canRegister = false
    override val canModifyCar = false
    override val status: StatusResponse
        get() = StatusResponse("Race", raceStart, null, laps,
            World.drivers.maxOfOrNull { it.car.phase.lapCount + 1 }?.coerceAtMost(laps)?.or(1)
        )
    override val standings: List<DriverStandingResponse>
        get() = World.drivers
            .sortedWith(
                compareBy<Driver> { it.car.phase.finished == null }
                    .thenBy { it.car.phase.finished ?: Long.MAX_VALUE }
                    .thenByDescending { (it.car.phase.lapCount * track.getLength(0)) + track.convertPosition(it.car.driveStats.lane, it.car.driveStats.position, 0) }
            )
            .mapIndexed { index, driver ->
                DriverStandingResponse(
                    index + 1,
                    driver.number,
                    driver.name,
                    driver.car.livery1,
                    driver.car.livery2,
                    driver.car.phase.bestLap,
                    min(driver.car.phase.lapCount, ((Weekend.phases.find { it is Race }) as Race).laps)
                )
            }

    override fun initPhase() {
        val allDrivers = World.drivers
        World.driversOnTrack.clear()
        World.driversInPit.clear()
        World.driversOnTrack.addAll(sorted(allDrivers))
        allDrivers.forEachIndexed { index, driver ->
            val targetLane = 1 - (index % 3)
            val startPosition = track.getLength(targetLane) - (40 + index * 20)
            positionCar(driver.car, targetLane, startPosition)
        }
    }

    override fun sorted(allDrivers: List<Driver>): Collection<Driver> {
        return allDrivers.sortedWith(compareBy(nullsLast()) { it.car.previousPhase.bestLap })
    }

    var firstFinish: Instant? = null

    private fun isRaceDone(): Boolean {
        return if (World.drivers.all { it.car.phase.finished != null }) {
            true
        } else if(
            World.drivers.any { it.car.phase.finished != null } &&
            firstFinish != null &&
            (Clock.System.now().epochSeconds - firstFinish!!.epochSeconds).coerceAtLeast(0) > 180) {
            true
        } else {
            if (World.drivers.any { it.car.phase.finished != null } && firstFinish == null) {
                firstFinish = Clock.System.now()
            }
            false
        }
    }
}

class Podium() : Phase {
    override val key = "P"
    override val isFinished: Boolean
        get() = false
    override val collisions = false
    override val canPit = false
    override val shouldUpdate: Boolean
        get() = false
    override val canRegister = false
    override val canModifyCar = false
    override val status: StatusResponse
        get() = StatusResponse("Podium", null, null, null, null)

    private var frozenStandings: List<DriverStandingResponse> = emptyList()

    override val standings: List<DriverStandingResponse>
        get() = frozenStandings

    override fun initPhase() {
        // Snapshot the final race standings the moment the podium phase begins.
        // After this point, nothing the race or world does can change what we expose.
        frozenStandings = Weekend.previous.standings.toList()
    }

    override fun sorted(allDrivers: List<Driver>): Collection<Driver> {
        return allDrivers
    }
}
