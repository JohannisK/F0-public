package nl.johannisk.game

import nl.johannisk.game.physics.CarPhysics
import nl.johannisk.game.weekend.Weekend
import nl.johannisk.game.weekend.phases.Race
import nl.johannisk.game.world.Driver
import nl.johannisk.game.world.DriveStats
import nl.johannisk.game.world.LapStats
import nl.johannisk.game.world.World.driversInPit
import nl.johannisk.game.world.World.driversOnTrack
import nl.johannisk.game.world.World.track
import nl.johannisk.game.world.segment
import org.slf4j.LoggerFactory
import kotlin.math.max
import kotlin.random.Random
import kotlin.time.Clock

private val log = LoggerFactory.getLogger("Driving")

/** You crash if your motion line ends within this distance of another car on the same lane. */
private const val COLLISION_GAP_METERS = 5.0

/** After a crash we shuffle back 7.5 m at a time while within 7.5 m of another car on our gravel lane. */
private const val GRAVEL_BACKOFF_METERS = 7.5

/** Don't drop crashed cars anywhere this close (on either side) to the pit-exit opening on gravel lane +2. */
private const val PIT_EXIT_MARGIN_METERS = 100.0

/** How many ticks a crash / collision locks steering for (~1 real second). */
private val STUN_TICKS: Int
    get() = (1000 / GameConfig.TICK_MILLIS).toInt().coerceAtLeast(1)

/** How many ticks steering is locked after a lane change (anti-weaving). */
private const val STEER_COOLDOWN_TICKS = 1

/** Multiplicative speed penalty applied when a lane change actually happens. */
private const val LANE_CHANGE_SPEED_FACTOR = 0.98

/** The nearest same-lane other car we're about to hit (or have ended within the safety gap of). */
data class Collision(val other: Driver, val fwd: Double)

/** One segment boundary crossed during a tick. */
private data class SegmentEntry(val id: Int, val fraction: Double, val entrySpeed: Double, val allowedSpeed: Double, val enteredDistance: Double)

/** A driver's intended motion this tick, before any crash rewind is applied. */
private data class Movement(
    val oldLane: Int,
    val oldPosition: Double,
    val oldSegment: Int,
    val oldSpeed: Double,
    val newSpeed: Double,
    val distance: Double,
    val newPosition: Double,
    val newSegment: Int,
    val laneLength: Double,
)

/** Where the car actually ends up this tick. */
private data class Landing(
    val lane: Int,
    val position: Double,
    val speed: Double,
    val crashed: Boolean,
    val repositioned: Boolean,
)


fun drive() {
    calculateSlipstream()
    val tickNow = Clock.System.now().toEpochMilliseconds()
    val driversToPit: MutableList<Driver> = mutableListOf()
    driversOnTrack.sortedBy { it.order }.forEach { driver ->
        if (driver.car.driveStats.inPit && Weekend.current.canPit) {
            driversToPit.add(driver)
            return@forEach
        }

        // 2. Tick the stun countdowns; apply steering when free.
        tickStunAndMaybeSteer(driver)

        // 3. Work out how far forward we'd travel.
        val physics = CarPhysics(driver.car)
        val movement = advance(driver, physics)

        // 4. Did we drive through / end up within the safety gap of another car on our lane?
        val collision = detectCollision(driver, movement)

        // 5. Walk crossed segments; first one we can't corner at is the crash.
        val (entries, cornerCrash) = collectSegments(physics, movement, collision)

        // 6. Resolve — may relocate to gravel, and may just set a one-tick flag.
        val landing = resolveOutcome(driver, movement, collision, cornerCrash)
        commit(driver.car.driveStats, landing)

        if (movedForward(movement, landing)) {
            recordSegmentEntries(driver, entries, tickNow, driversToPit)
        }
    }
    driversOnTrack.removeAll(driversToPit)
    driversInPit.addAll(driversToPit)
}

/**
 * Step 2 — decrement any active stun timers, and if the driver isn't locked this
 * tick, clear `collided` (its purpose is a one-frame flag in non-collision phases)
 * and apply their requested steering.
 */
private fun tickStunAndMaybeSteer(driver: Driver) {
    val stats = driver.car.driveStats
    var locked = false
    if (stats.crashed > 0) {
        stats.crashed--
        locked = true
    }
    if (stats.collided > 0 && Weekend.current.collisions) {
        stats.collided--
        locked = true
    }
    if (stats.steerCooldown > 0) {
        stats.steerCooldown--
        locked = true
    }
    if (!locked) {
        stats.collided = 0
        if (stats.steer != 0) {
            val newLane = (stats.lane + stats.steer).coerceIn(-2, 2)
            if (newLane != stats.lane) {
                stats.position = track.convertPosition(stats.lane, stats.position, newLane)
                stats.lane = newLane
                stats.speed *= LANE_CHANGE_SPEED_FACTOR
                stats.steerCooldown = STEER_COOLDOWN_TICKS
            }
            stats.steer = 0
        }
    }
}

/**
 * Step 3 — compute the motion we'd make this tick. Does not mutate driveStats; the
 * tick's real commit happens after we know whether we crashed.
 */
private fun advance(driver: Driver, physics: CarPhysics): Movement {
    val stats = driver.car.driveStats
    val oldLane = stats.lane
    val oldPosition = stats.position
    val oldSegment = stats.segment
    val oldSpeed = stats.speed
    val newSpeed = physics.nextSpeed(driver.car.distanceToCarInFront)
    val laneLength = track.getLength(oldLane)
    val distance = (newSpeed / 3.6) * GameConfig.TICK_SECONDS
    val newPosition = (oldPosition + distance) % laneLength
    val newSegment = track.getSegmentAtDistance(oldLane, newPosition).segmentId
    return Movement(oldLane, oldPosition, oldSegment, oldSpeed, newSpeed, distance, newPosition, newSegment, laneLength)
}

/**
 * Step 4 — nearest other car on our lane whose forward distance from our pre-tick
 * position is within `distance + COLLISION_GAP_METERS`. Captures both "passed
 * through" (fwd <= distance) and "ended within the gap" (fwd > distance).
 */
private fun detectCollision(driver: Driver, m: Movement): Collision? =
    driversOnTrack.asSequence()
        .filter { it !== driver && it.car.driveStats.lane == m.oldLane }
        .mapNotNull { other ->
            var fwd = (other.car.driveStats.position - m.oldPosition) % m.laneLength
            if (fwd < 0) fwd += m.laneLength
            if (fwd <= m.distance + COLLISION_GAP_METERS) Collision(other, fwd) else null
        }
        .minByOrNull { it.fwd }

/**
 * Step 5 — walk every segment boundary we crossed this tick. Every entered
 * boundary is added to [entries] — including the one the driver couldn't corner
 * at — so `lapStats.segmentSpeeds` doesn't silently lose the crash segment. The
 * first entry whose speed exceeds the corner max is returned as [cornerCrash].
 *
 * Truncation rules:
 * - Corner crashes always break the walk: the car is repositioned to gravel, so
 *   segments past the crash point were never reached.
 * - Car-on-car collisions only truncate when the current phase has
 *   `collisions == true` (real reposition). In non-collision phases the motion
 *   completes through and past the other car, so we must keep recording all
 *   crossed segments — otherwise `lapStats.segmentSpeeds` is missing ids and
 *   the size==totalSegments lap-count check never fires.
 */
private fun collectSegments(
    physics: CarPhysics,
    m: Movement,
    collision: Collision?,
): Pair<List<SegmentEntry>, SegmentEntry?> {
    val entries = mutableListOf<SegmentEntry>()
    var cornerCrash: SegmentEntry? = null
    if (m.oldSegment == m.newSegment) return entries to null

    var id = m.oldSegment
    while (id != m.newSegment) {
        id = (id + 1) % track.totalSegments
        val enteredSegment = track.getSegment(id, m.oldLane) ?: continue
        val distanceToEntry = (enteredSegment.distance - m.oldPosition + m.laneLength) % m.laneLength
        if (collision != null && distanceToEntry > collision.fwd && Weekend.current.collisions) break
        val fraction = if (m.distance > 0.0) (distanceToEntry / m.distance).coerceIn(0.0, 1.0) else 1.0
        val entrySpeed = m.oldSpeed + (m.newSpeed - m.oldSpeed) * fraction
        val allowedSpeed = physics.cornerMaxSpeed(enteredSegment.radius)
        val entry = SegmentEntry(id, fraction, entrySpeed, allowedSpeed, enteredSegment.distance)
        entries += entry
        if (entrySpeed > allowedSpeed) {
            cornerCrash = entry
            break
        }
    }
    return entries to cornerCrash
}

/**
 * Step 6 — classify the tick's outcome and, if we crashed, reposition to gravel.
 *
 * Corner crashes are hard — full stun + reposition, regardless of phase. Car-to-car
 * collisions are only "hard" when the current phase has `collisions == true`;
 * otherwise we set `collided = 1` so the driver sees it for one frame (polled at
 * the start of the next tick) and move on normally.
 */
private fun resolveOutcome(
    driver: Driver,
    m: Movement,
    collision: Collision?,
    cornerCrash: SegmentEntry?,
): Landing {
    val stats = driver.car.driveStats
    val collisionsOn = Weekend.current.collisions

    val crashLocation: Double? = when {
        cornerCrash != null -> cornerCrash.enteredDistance
        collision != null && collision.fwd <= m.distance -> (m.oldPosition + collision.fwd) % m.laneLength
        collision != null -> m.newPosition
        else -> null
    }

    if (crashLocation == null) {
        return Landing(m.oldLane, m.newPosition, m.newSpeed, crashed = false, repositioned = false)
    }

    if (cornerCrash != null) {
        log.info("${driver.name} did not make the corner at ${cornerCrash.id}. ${cornerCrash.entrySpeed} was more then ${cornerCrash.allowedSpeed}")
        stats.crashed = STUN_TICKS
        driver.car.phase.crashCount++
        driver.car.weekendStats.crashCount++
    } else {
        log.info("${driver.name} drove into ${collision?.other?.name} at ${collision?.other?.car?.driveStats?.segment}")
        stats.collided = if (collisionsOn) STUN_TICKS else 1
        driver.car.phase.collisionCount++
        driver.car.weekendStats.collisionCount++
    }

    val actuallyReposition = cornerCrash != null || collisionsOn
    if (!actuallyReposition) {
        // Non-collision phase: finish the motion as normal, just flagged for one frame.
        return Landing(m.oldLane, m.newPosition, m.newSpeed, crashed = true, repositioned = false)
    }

    val (finalLane, finalPos) = placeOnGravel(driver, m.oldLane, crashLocation)
    return Landing(finalLane, finalPos, speed = 0.0, crashed = true, repositioned = true)
}

/**
 * Drop a crashed car on one of the two gravel lanes (random ±2), avoiding the
 * pit-exit region plus a margin, then walk backwards in [GRAVEL_BACKOFF_METERS]
 * steps while any other car on that gravel lane is within that distance.
 */
private fun placeOnGravel(driver: Driver, crashLane: Int, crashPos: Double): Pair<Int, Double> {
    val initialLane = if (Random.nextBoolean()) -2 else 2
    val posOnInitialLane = if (initialLane == crashLane) crashPos
    else track.convertPosition(crashLane, crashPos, initialLane)

    // Avoid landing on (or right next to) the pit-exit section of lane +2.
    val pitBlockStart = PIT_EXIT_POSITION - PIT_EXIT_MARGIN_METERS
    val pitBlockEnd = PIT_EXIT_POSITION + PIT_EXIT_LENGTH + PIT_EXIT_MARGIN_METERS
    val (finalLane, startPos) = if (initialLane == 2 && posOnInitialLane in pitBlockStart..pitBlockEnd) {
        val alt = -2
        alt to track.convertPosition(initialLane, posOnInitialLane, alt)
    } else initialLane to posOnInitialLane

    val laneLength = track.getLength(finalLane)
    var pos = startPos
    val maxSteps = (laneLength / GRAVEL_BACKOFF_METERS).toInt() + 1
    repeat(maxSteps) {
        val tooClose = driversOnTrack.any { other ->
            if (other === driver) return@any false
            if (other.car.driveStats.lane != finalLane) return@any false
            var fwd = (other.car.driveStats.position - pos) % laneLength
            if (fwd < 0) fwd += laneLength
            fwd < GRAVEL_BACKOFF_METERS || fwd > laneLength - GRAVEL_BACKOFF_METERS
        }
        if (!tooClose) return finalLane to pos
        pos = (pos - GRAVEL_BACKOFF_METERS + laneLength) % laneLength
    }
    return finalLane to pos
}

/** Commit the tick's final location onto the driver's stats. */
private fun commit(stats: DriveStats, landing: Landing) {
    stats.lane = landing.lane
    stats.position = landing.position
    stats.speed = landing.speed
    if (landing.repositioned) {
        stats.pedal = 0
        stats.steer = 0
    }
}

/**
 * Did the driver's landing end up strictly ahead of where they started, measured
 * on the original lane and wrap-aware? Gravel back-off can push the landing
 * behind the start, in which case the forward-travel segments aren't recorded.
 */
private fun movedForward(m: Movement, landing: Landing): Boolean {
    val landingOnOldLane = if (landing.lane == m.oldLane) landing.position
    else track.convertPosition(landing.lane, landing.position, m.oldLane)
    var fwd = (landingOnOldLane - m.oldPosition) % m.laneLength
    if (fwd < 0) fwd += m.laneLength
    val half = m.laneLength / 2
    return fwd > 0.0 && fwd <= half
}

/**
 * Commit lap crossings, best-lap updates, race-finish handling, and per-segment
 * entry speeds for the segments we actually travelled through this tick.
 */
private fun recordSegmentEntries(
    driver: Driver,
    entries: List<SegmentEntry>,
    tickNow: Long,
    driversToPit: MutableList<Driver>,
) {
    for (entry in entries) {
        if (entry.id == 0) {
            val crossingTime = tickNow - ((1.0 - entry.fraction) * GameConfig.TICK_MILLIS).toLong()
            if (driver.car.lapStats.segmentSpeeds.size == track.totalSegments) {
                val lap = driver.car.lapStats
                lap.endTime = crossingTime
                driver.car.phase.lapCount++
                driver.car.weekendStats.lapCount++
                if (driver.car.phase.bestLap == null || (lap.startTime != null && (lap.endTime!! - lap.startTime!!) < driver.car.phase.bestLap!!)) {
                    driver.car.phase.bestLap = lap.endTime!! - lap.startTime!!
                    driver.car.phase.fastestLapSegmentSpeeds = lap.segmentSpeeds
                }
                if (driver.car.weekendStats.bestLap == null || (lap.startTime != null && (lap.endTime!! - lap.startTime!!) < driver.car.weekendStats.bestLap!!)) {
                    driver.car.weekendStats.bestLap = lap.endTime!! - lap.startTime!!
                    driver.car.weekendStats.fastestLapSegmentSpeeds = lap.segmentSpeeds
                }
                if (Weekend.current is Race) {
                    val race = Weekend.current as Race
                    if (driver.car.phase.lapCount == race.laps && driver.car.phase.finished == null) {
                        driver.car.phase.finished = crossingTime
                    } else if (driver.car.phase.lapCount >= race.laps) {
                        driver.car.phase.lapCount = race.laps
                        driversToPit += driver
                    }
                }
            } else {
                log.info("This SHOULDN'T happen")
            }
            driver.car.lapStats = LapStats()
            driver.car.lapStats.startTime = crossingTime
        }
        driver.car.lapStats.segmentSpeeds[entry.id] = entry.entrySpeed
        driver.car.phase.maxSpeed = max(driver.car.phase.maxSpeed, entry.entrySpeed)
        driver.car.weekendStats.maxSpeed = max(driver.car.weekendStats.maxSpeed, entry.entrySpeed)
    }
}


fun calculateSlipstream() {
    val byLane = driversOnTrack.groupBy { it.car.driveStats.lane }
    for ((lane, drivers) in byLane) {
        if (drivers.size == 1) {
            drivers[0].car.distanceToCarInFront = null
            continue
        }
        val trackLength = track.getLength(lane)
        val sorted = drivers.sortedBy { it.car.driveStats.position }
        val n = sorted.size
        for (i in 0 until n) {
            val here = sorted[i].car.driveStats.position
            val next = sorted[(i + 1) % n].car.driveStats.position
            val distance = if (i < n - 1) next - here else trackLength - here + next
            sorted[i].car.distanceToCarInFront = distance
        }
    }
}
