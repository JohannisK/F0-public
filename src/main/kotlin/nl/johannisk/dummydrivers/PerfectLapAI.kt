package nl.johannisk.dummydrivers

import nl.johannisk.game.GameConfig
import nl.johannisk.game.physics.CarPhysics
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Hybrid planner:
 *
 *   1. Pick a lane ({-1, 0, +1}, furthest car ahead wins).
 *   2. Build a per-offset *speed envelope* across the full 20-segment view by
 *      running a backward-propagation of the corner limits. envelope[k] is the max
 *      speed we're allowed to be doing at offset k and still brake down for every
 *      future corner within the horizon.
 *   3. Depth-3 tree search over pedal ∈ [-5..+5], simulating one tick per step with
 *      the server's exact physics. Any branch whose simulated speed exceeds the
 *      envelope at any offset it crosses is pruned. The root picks the pedal whose
 *      best surviving descendant travels the furthest.
 *   4. If every root branch is pruned, emergency brake (pedal -5).
 */
object PerfectLapAI {

    private const val G = 9.81
    private const val AIR_DENSITY = 1.225
    private const val DRAG_AREA = 1.0
    private const val MASS = 740.0
    private const val DOWNFORCE_COEFFICIENT = 1.8
    private const val STRAIGHT_RADIUS = 500.0
    private const val SEGMENT_LENGTH = 10.0
    private const val MIN_VELOCITY_FOR_POWER = 5.0
    private const val CORNER_SAFETY_FACTOR = 0.98

    /** Safety buffer behind another car: we cap the envelope at their speed this many metres before them. */
    private const val MIN_FOLLOW_DISTANCE_METERS = 10.0

    // Prediction window in *real seconds* — the tree-search depth is derived
    // from this so changing GameConfig.TICK_SECONDS doesn't shrink the planning
    // horizon. Clamped because the search is exponential in depth (11^depth).
    private const val PREDICTION_WINDOW_SECONDS = 1.5
    private val SEARCH_DEPTH: Int = (PREDICTION_WINDOW_SECONDS / GameConfig.TICK_SECONDS).toInt().coerceIn(2, 5)
    private const val LOOKAHEAD_SEGMENTS = 20
    private val PEDAL_OPTIONS = (-5..5).toList()

    private const val ENGINE_POWER_MIN = CarPhysics.ENGINE_POWER_MIN
    private const val ENGINE_POWER_MAX = CarPhysics.ENGINE_POWER_MAX
    private const val BRAKE_FRICTION_MIN = CarPhysics.BRAKE_FRICTION_MIN
    private const val BRAKE_FRICTION_MAX = CarPhysics.BRAKE_FRICTION_MAX
    private const val LATERAL_FRICTION_MIN = CarPhysics.LATERAL_FRICTION_MIN
    private const val LATERAL_FRICTION_MAX = CarPhysics.LATERAL_FRICTION_MAX

    fun drive(view: DriverView, engine: Int, breaks: Int, steering: Int): DriverAction {
        val ctx = PhysicsCtx(
            muLat = lerp(LATERAL_FRICTION_MIN, LATERAL_FRICTION_MAX, invFactor(steering)),
            muBrake = lerp(BRAKE_FRICTION_MIN, BRAKE_FRICTION_MAX, invFactor(breaks)),
            enginePower = lerp(ENGINE_POWER_MIN, ENGINE_POWER_MAX, invFactor(engine)),
        )

        // Lane.distance at offset 0 is the signed distance ahead from the viewer to
        // our current segment's start — a negative value since we've already passed
        // it. Negate to get how far we've progressed into the current segment.
        val startPos = -(view.segments[0]?.get(view.lane)?.distance ?: 0.0)
        val currentSpeedMs = view.speed / 3.6
        val targetLane = pickLane(view)
        val targetEnvelope = buildEnvelope(view, targetLane, ctx)
        val targetPedal = findBestPedal(targetEnvelope, ctx, currentSpeedMs, startPos)

        val (finalLane, finalPedal) = if (targetLane == view.lane || targetPedal != null) {
            targetLane to (targetPedal ?: -5)
        } else {
            // Committing to the switch this tick would crash within the search horizon.
            // Stay in the current lane for one more tick, but respect the target lane's
            // envelope too so we brake in preparation for next tick's switch.
            val currentEnvelope = buildEnvelope(view, view.lane, ctx)
            val prepEnvelope = DoubleArray(currentEnvelope.size) { i ->
                minOf(currentEnvelope[i], targetEnvelope[i])
            }
            view.lane to (findBestPedal(prepEnvelope, ctx, currentSpeedMs, startPos) ?: -5)
        }

        val steer = when {
            finalLane > view.lane -> 1
            finalLane < view.lane -> -1
            else                  -> 0
        }
        return DriverAction(finalPedal, steer, false)
    }

    private data class PhysicsCtx(val muLat: Double, val muBrake: Double, val enginePower: Double)
    private data class StepResult(val speed: Double, val pos: Double)

    /**
     * envelope[k] = maximum speed (m/s) the car can be doing at offset k such that a
     * conservative brake profile reaches each subsequent corner at or below its limit.
     * Uses `a = μ_brake · g` (understates server's real decel once downforce kicks in,
     * which keeps the envelope on the safe side).
     *
     * Also caps the envelope for cars in front on [lane]: from [MIN_FOLLOW_DISTANCE_METERS]
     * behind each such car onwards, we can't exceed that car's current speed. Because
     * they keep moving, matching their speed at the follow-offset guarantees we never
     * close the gap — so backward propagation brakes us down in time.
     */
    private fun buildEnvelope(view: DriverView, lane: Int, ctx: PhysicsCtx): DoubleArray {
        val cornerMax = DoubleArray(LOOKAHEAD_SEGMENTS + 1) { offset ->
            val laneData = view.segments[offset]?.get(lane)
            if (laneData == null) Double.MAX_VALUE
            else cornerMaxSpeedMs(laneData.radius, ctx.muLat) * CORNER_SAFETY_FACTOR
        }

        // Traffic cap — for each car ahead on our (post-steer) target lane, cap the
        // envelope at-and-past the follow-offset to their current speed.
        val trafficMax = DoubleArray(LOOKAHEAD_SEGMENTS + 1) { Double.MAX_VALUE }
        for (car in view.cars) {
            if (car.lane != lane) continue
            if (car.distance <= 0.0) continue
            val theirSpeedMs = car.speed / 3.6
            val followDistance = (car.distance - MIN_FOLLOW_DISTANCE_METERS).coerceAtLeast(0.0)
            val capOffset = (followDistance / SEGMENT_LENGTH).toInt().coerceIn(0, LOOKAHEAD_SEGMENTS)
            for (offset in capOffset..LOOKAHEAD_SEGMENTS) {
                if (theirSpeedMs < trafficMax[offset]) trafficMax[offset] = theirSpeedMs
            }
        }

        val envelope = DoubleArray(LOOKAHEAD_SEGMENTS + 1) { Double.MAX_VALUE }
        val a = ctx.muBrake * G
        for (offset in LOOKAHEAD_SEGMENTS downTo 0) {
            var allowed = minOf(cornerMax[offset], trafficMax[offset])
            for (future in (offset + 1)..LOOKAHEAD_SEGMENTS) {
                val futureMax = envelope[future]
                if (futureMax == Double.MAX_VALUE) continue
                val distance = (future - offset) * SEGMENT_LENGTH
                val maxHere = sqrt(futureMax * futureMax + 2.0 * a * distance)
                if (maxHere < allowed) allowed = maxHere
            }
            envelope[offset] = allowed
        }
        return envelope
    }

    private fun findBestPedal(envelope: DoubleArray, ctx: PhysicsCtx, currentSpeedMs: Double, startPos: Double): Int? {
        var best = 0
        var bestDistance = Double.NEGATIVE_INFINITY
        for (pedal in PEDAL_OPTIONS) {
            val step = simulateTick(envelope, ctx, currentSpeedMs, startPos, pedal) ?: continue
            val subtree = search(envelope, ctx, step.speed, step.pos, SEARCH_DEPTH - 1)
            if (subtree > bestDistance) {
                bestDistance = subtree
                best = pedal
            }
        }
        return if (bestDistance == Double.NEGATIVE_INFINITY) null else best
    }

    private fun search(envelope: DoubleArray, ctx: PhysicsCtx, speed: Double, pos: Double, remaining: Int): Double {
        if (remaining == 0) return pos
        var best = Double.NEGATIVE_INFINITY
        for (pedal in PEDAL_OPTIONS) {
            val step = simulateTick(envelope, ctx, speed, pos, pedal) ?: continue
            val d = search(envelope, ctx, step.speed, step.pos, remaining - 1)
            if (d > best) best = d
        }
        return if (best == Double.NEGATIVE_INFINITY) pos else best
    }

    private fun simulateTick(
        envelope: DoubleArray, ctx: PhysicsCtx,
        speedMs: Double, startPos: Double, pedal: Int
    ): StepResult? {
        val newSpeedMs = computeNewSpeed(speedMs, pedal, ctx)
        val distance = newSpeedMs * GameConfig.TICK_SECONDS
        val endPos = startPos + distance

        val startOffset = (startPos / SEGMENT_LENGTH).toInt()
        val endOffset = (endPos / SEGMENT_LENGTH).toInt()
        for (offset in (startOffset + 1)..endOffset) {
            if (offset > LOOKAHEAD_SEGMENTS) break
            val limit = envelope[offset]
            if (limit == Double.MAX_VALUE) continue
            val fraction = if (distance > 0.0) ((offset * SEGMENT_LENGTH - startPos) / distance).coerceIn(0.0, 1.0) else 1.0
            val entrySpeed = speedMs + (newSpeedMs - speedMs) * fraction
            if (entrySpeed > limit) return null
        }
        return StepResult(newSpeedMs, endPos)
    }

    private fun computeNewSpeed(v: Double, pedal: Int, ctx: PhysicsCtx): Double {
        val fDrag = 0.5 * AIR_DENSITY * DRAG_AREA * v * v
        val normalForce = MASS * G + DOWNFORCE_COEFFICIENT * v * v
        val fNet = when {
            pedal > 0 -> {
                val throttle = pedal / 5.0
                val fPower = throttle * ctx.enginePower / maxOf(v, MIN_VELOCITY_FOR_POWER)
                val fGripLimit = ctx.muLat * normalForce
                minOf(fPower, fGripLimit) - fDrag
            }
            pedal < 0 -> {
                val brake = -pedal / 5.0
                -(brake * ctx.muBrake * normalForce + fDrag)
            }
            else -> -fDrag
        }
        return maxOf(0.0, v + (fNet / MASS) * GameConfig.TICK_SECONDS)
    }

    private fun pickLane(view: DriverView): Int {
        val candidates = listOf(-1, 0, 1)
        /*if(view.lane == -1) return 0
        if(view.lane == 1) return 0
        return if (Random.nextBoolean()) -1 else 1*/
        // "Distance" here is measured in segments to the next car ahead on each lane
        // (MAX_VALUE when nothing is ahead within the view's horizon). Higher is better.
        val horizon = LOOKAHEAD_SEGMENTS * SEGMENT_LENGTH
        val distances = candidates.associateWith { lane ->
            view.cars
                .filter { it.lane == lane && it.distance > 0.0 && it.distance <= horizon }
                .minOfOrNull { (it.distance / SEGMENT_LENGTH).toInt() }
                ?: Int.MAX_VALUE
        }
        val max = distances.values.max()
        val current = view.lane
        if (current in candidates && distances[current] == max) return current
        return distances.entries.first { it.value == max }.key
    }

    private fun cornerMaxSpeedMs(radius: Double, muLat: Double): Double {
        val r = abs(radius)
        if (r >= STRAIGHT_RADIUS) return Double.MAX_VALUE
        val denom = MASS - r * muLat * DOWNFORCE_COEFFICIENT
        if (denom <= 0.0) return Double.MAX_VALUE
        return sqrt(r * muLat * MASS * G / denom)
    }

    private fun invFactor(investment: Int): Double = log2(investment + 1.0) / log2(11.0)

    private fun lerp(a: Double, b: Double, t: Double): Double = a + (b - a) * t
}
