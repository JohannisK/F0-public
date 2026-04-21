package nl.johannisk.game.weekend.phases

import nl.johannisk.game.presentation.DriverStandingResponse
import nl.johannisk.game.weekend.Weekend
import nl.johannisk.game.world.DriveStats
import nl.johannisk.game.world.Driver
import nl.johannisk.game.world.World
import nl.johannisk.rest.StatusResponse
import kotlin.math.min
import kotlin.time.Clock
import kotlin.time.Instant

sealed interface Phase {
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
            it.car.phase.bestLap = it.number.toLong()
        }
        World.driversInPit.addAll(sorted(allDrivers))
    }

    fun sorted(allDrivers: List<Driver>): Collection<Driver>
}

data class PreSeason(var fp1Start: Instant) : Phase {
    override val isFinished: Boolean
        get() = Clock.System.now() > fp1Start
    override val collisions = false
    override val canPit = false
    override val shouldUpdate = false
    override val canRegister = true
    override val canModifyCar = true
    override val status: StatusResponse
        get() = StatusResponse("Pre-Season", null, (fp1Start.epochSeconds - Clock.System.now().epochSeconds).coerceAtLeast(0))
    override val standings: List<DriverStandingResponse>
        get() = (World.driversOnTrack + World.driversInPit).map {
                DriverStandingResponse(
                    null,
                    it.car.driverNumber,
                    it.name,
                    null,
                    0
                )
            }

    override fun sorted(allDrivers: List<Driver>): Collection<Driver> {
        return allDrivers
    }
}

data class FreePractise1(var fp1End: Instant) : Phase {
    override val isFinished: Boolean
        get() = Clock.System.now() > fp1End
                override val collisions = false
    override val canPit = true
    override val shouldUpdate = true
    override val canRegister = true
    override val canModifyCar = true
    override val status: StatusResponse
        get() = StatusResponse("Free Practise 1", null, (fp1End.epochSeconds - Clock.System.now().epochSeconds).coerceAtLeast(0))
    override val standings: List<DriverStandingResponse>
        get() = World.drivers
            .sortedWith(compareBy(nullsLast()) { it.car.phase.bestLap })
            .mapIndexed { index, driver ->
            DriverStandingResponse(
                index,
                driver.car.driverNumber,
                driver.name,
                driver.car.phase.bestLap,
                driver.car.phase.lapCount
            )
        }

    override fun sorted(allDrivers: List<Driver>): Collection<Driver> {
        return allDrivers
    }
}

data class FreePractise2(var fp2Start: Instant, var fp2End: Instant) : Phase {
    override val isFinished: Boolean
        get() = Clock.System.now() > fp2End
    override val collisions = true
    override val canPit = true
    override val shouldUpdate: Boolean
        get() = Clock.System.now() > fp2Start
    override val canRegister = true
    override val canModifyCar = true
    override val status: StatusResponse
        get() = StatusResponse("Free Practise 2", (fp2Start.epochSeconds - Clock.System.now().epochSeconds).coerceAtLeast(0), (fp2End.epochSeconds - Clock.System.now().epochSeconds).coerceAtLeast(0))
    override val standings: List<DriverStandingResponse>
        get() = World.drivers
            .sortedWith(compareBy(nullsLast()) { it.car.phase.bestLap })
            .mapIndexed { index, driver ->
                DriverStandingResponse(
                    index,
                    driver.car.driverNumber,
                    driver.name,
                    driver.car.phase.bestLap,
                    driver.car.phase.lapCount
                )
            }

    override fun sorted(allDrivers: List<Driver>): Collection<Driver> {
        return allDrivers.sortedWith(compareByDescending(nullsLast()) { it.car.previousPhase.bestLap })
    }
}

data class Qualifying(var qStart: Instant, var qEnd: Instant) : Phase {
    override val isFinished: Boolean
        get() = Clock.System.now() > qEnd
    override val collisions = true
    override val canPit = true
    override val shouldUpdate: Boolean
        get() = Clock.System.now() > qStart
    override val canRegister = false
    override val canModifyCar = false
    override val status: StatusResponse
        get() = StatusResponse("Qualifying", (qStart.epochSeconds - Clock.System.now().epochSeconds).coerceAtLeast(0), (qEnd.epochSeconds - Clock.System.now().epochSeconds).coerceAtLeast(0))
    override val standings: List<DriverStandingResponse>
        get() = World.drivers
            .sortedWith(compareBy(nullsLast()) { it.car.phase.bestLap })
            .mapIndexed { index, driver ->
                DriverStandingResponse(
                    index,
                    driver.car.driverNumber,
                    driver.name,
                    driver.car.phase.bestLap,
                    driver.car.phase.lapCount
                )
            }

    override fun sorted(allDrivers: List<Driver>): Collection<Driver> {
        return allDrivers.sortedWith(compareBy(nullsLast()) { it.car.previousPhase.bestLap })
    }
}

data class Race(var raceStart: Instant, var laps: Int) : Phase {
    override val isFinished: Boolean
        get() = isRaceDone()
    override val collisions = true
    override val canPit = true
    override val shouldUpdate: Boolean
        get() = Clock.System.now() > raceStart
    override val canRegister = false
    override val canModifyCar = false
    override val status: StatusResponse
        get() = StatusResponse("Race", (raceStart.epochSeconds - Clock.System.now().epochSeconds).coerceAtLeast(0), null)
    override val standings: List<DriverStandingResponse>
        get() = World.drivers
            .sortedWith(
                compareBy<Driver> { it.car.phase.finished == null }
                    .thenBy { it.car.phase.finished ?: Long.MAX_VALUE }
                    .thenByDescending { it.car.phase.lapCount + World.track.convertPosition(it.car.driveStats.lane, it.car.driveStats.position, 0) }
            )
            .mapIndexed { index, driver ->
                DriverStandingResponse(
                    index,
                    driver.car.driverNumber,
                    driver.name,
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
            driver.car.driveStats = DriveStats()
            val targetLane = 1 - (index % 3)
            driver.car.driveStats.position = World.track.getLength(targetLane) - (40 + index * 20)
            driver.car.driveStats.lane = targetLane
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
