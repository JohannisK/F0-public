package nl.johannisk.dummydrivers

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Common AI logic for racing drivers
 */
object DriverAIOld {

    data class CarPhysics(
        val preferedLane: Int,
        val maxSpeed: Double,
        val maxBraking: Double,
        val lateralG: Double,
        val safetyFactor: Double
    )

    /**
     * Main driving logic - matches Joe's exact implementation
     */
    fun calculateDriveAction(
        driverView: DriverView,
        physics: CarPhysics,
        driverName: String
    ): DriverAction {

        // Account for 500ms tick delay - predict where we'll be next tick
        // Distance = (speed / 3.6) * 0.5 seconds
        val currentSpeed = driverView.speed
        val distanceNextTick = (currentSpeed / 3.6) * 0.5  // meters
        val segmentsNextTick = (distanceNextTick / 3).toInt()  // ~3m per segment estimate

        // Calculate target speeds considering lookahead
        val targetSpeedLookahead = calculateOptimalSpeed(driverView, physics, segmentsNextTick)

        // For acceleration: find the minimum safe speed within the entire lookahead range
        // Don't accelerate beyond what ANY segment in lookahead allows
        var minSpeedInLookahead = 360.0
        for (offset in 0..segmentsNextTick) {
            val speedAtOffset = calculateOptimalSpeed(driverView, physics, offset)
            if (speedAtOffset < minSpeedInLookahead) {
                minSpeedInLookahead = speedAtOffset
            }
        }

        val targetLane = calculateOptimalLane(driverView, physics.preferedLane)
        //val targetLane = physics.preferedLane

        // Decision logic:
        // - If we need to brake (target < current), use lookahead to brake early
        // - If we can accelerate, ensure we don't exceed safe speed for ANY segment in lookahead
        val targetSpeed = if (targetSpeedLookahead < currentSpeed) {
            // Need to brake - use lookahead
            targetSpeedLookahead
        } else {
            // Can accelerate - but don't exceed any segment's limit within lookahead
            minSpeedInLookahead
        }

        val pedal = chooseOptimalPedal(driverView.speed, targetSpeed)
        val steer = toTargetLane(driverView.lane, targetLane)

        //println("$driverName - Speed: ${currentSpeed.toInt()} km/h, Target: ${targetSpeed.toInt()} km/h, Pedal: $pedal, Steering: ${steer}, Ahead: $segmentsNextTick, Lane: ${driverView.lane}, Crashed: ${driverView.crashed}")

        return DriverAction(pedal, steer, false)
    }

    /**
     * Calculate optimal speed using backward propagation from corners
     * For each segment ahead, calculate the maximum safe speed considering:
     * 1. Corner speed limit (physics formula)
     * 2. Braking distance needed to reach that speed
     * Uses F1 physics: max_speed = sqrt(radius * 50) * 3.6 (5G lateral acceleration limit)
     *
     * @param lookaheadOffset How many segments ahead to shift our view (for 500ms prediction)
     */
    private fun calculateOptimalSpeed(
        driverView: DriverView,
        physics: CarPhysics,
        lookaheadOffset: Int = 0
    ): Double {
        val segments = driverView.segments
        val currentLane = driverView.lane

        // Step 1: Calculate target speed for each segment based on corner radius
        // Shift all segments by lookaheadOffset to account for 500ms delay
        val segmentTargetSpeeds = mutableMapOf<Int, Double>()

        for (offset in 0..20) {
            val actualOffset = offset + lookaheadOffset
            if (actualOffset > 20) break  // Beyond our vision

            val segmentLanes = segments[actualOffset] ?: continue
            val laneSegment = segmentLanes[currentLane] ?: continue

            val absRadius = abs(laneSegment.radius)

            // Calculate max safe speed for this segment
            // Server formula: lateralG = 50.0 * (0.6 + 0.8 * (steering / 10.0))
            // Server uses >= 500.0 for no speed limit (999999.0)
            val maxSegmentSpeed = if (absRadius >= 500.0) {
                360.0  // Straight or very gentle turn - server doesn't limit these
            } else {
                // Physics from server: v² = r * a, where a = lateralG
                // lateralG is car-specific based on steering investment
                val maxSpeedMs = sqrt(absRadius * physics.lateralG)
                val theoreticalMax = maxSpeedMs * 3.6
                theoreticalMax * physics.safetyFactor
            }

            // Check for cars ahead
            if (laneSegment.car.isNotEmpty() && offset < 5) {
                val carSpeed = laneSegment.car.minOfOrNull { it.speed }!!
                if (carSpeed < maxSegmentSpeed) {
                    segmentTargetSpeeds[offset] = carSpeed * 0.9
                    continue
                }
            }

            segmentTargetSpeeds[offset] = maxSegmentSpeed
        }

        // Step 2: Backward propagation - calculate max speed at each segment
        // considering braking capability (pedal -3 average: ~54 km/h per tick)
        val maxSpeedAtSegment = mutableMapOf<Int, Double>()

        // Start from the furthest segment and work backwards
        for (offset in 20 downTo 0) {
            val targetSpeed = segmentTargetSpeeds[offset] ?: 360.0

            // Initialize with the segment's corner speed limit
            maxSpeedAtSegment[offset] = targetSpeed

            // Look ahead at future segments to see if we need to slow down earlier
            for (futureOffset in (offset + 1)..20) {
                val futureMaxSpeed = maxSpeedAtSegment[futureOffset] ?: continue
                val segmentsBetween = futureOffset - offset

                // Calculate max speed we can have NOW and still brake to futureMaxSpeed
                // Server formula: brakingPerTick = 80.0 + (120.0 - 80.0) * (brakesInvestment / 10.0)
                // With pedal -3 (60% brake): deceleration = brakingPerTick * 0.6
                // Need to account for brake lock efficiency (>=0.5)

                // Use conservative estimate: pedal -3 gives ~60% of max braking
                val brakingPower = physics.maxBraking * 0.6  // km/h per tick with pedal -3

                // How much speed can we add per segment of braking distance?
                // This is approximate: if we need X segments to brake, we can be
                // going ~(X * brakingPower) faster
                val maxSpeedIncrease = segmentsBetween * brakingPower * 0.8  // 0.8 safety factor

                val allowedSpeed = futureMaxSpeed + maxSpeedIncrease

                // Take the minimum of corner limit and braking limit
                if (allowedSpeed < maxSpeedAtSegment[offset]!!) {
                    maxSpeedAtSegment[offset] = allowedSpeed
                }
            }

            // Cap at maximum speed
            maxSpeedAtSegment[offset] = maxSpeedAtSegment[offset]!!.coerceAtMost(360.0)
        }

        // Return the target speed for the current segment (offset 0)
        return maxSpeedAtSegment[0] ?: 360.0
    }

    /**
     * Calculate optimal lane to avoid traffic and find racing line
     */
    private fun calculateOptimalLane(driverView: DriverView, preferedLane: Int): Int {
        val currentLane = driverView.lane

        // Check for cars in current lane ahead
        var carAheadInCurrentLane = false
        for (offset in 0..10) {
            val segmentLanes = driverView.segments[offset] ?: continue
            val laneData = segmentLanes[currentLane] ?: continue
            if (laneData.car != null) {
                carAheadInCurrentLane = true
                break
            }
        }

        // If there's a car ahead, try to find a clear lane
        if (carAheadInCurrentLane) {
            // Check adjacent lanes for clearance
            for (laneDelta in listOf(-1, 1)) {
                val checkLane = currentLane + laneDelta
                if (checkLane < -1 || checkLane > 1) continue

                var clearPath = true
                for (offset in 0..10) {
                    val segmentLanes = driverView.segments[offset] ?: continue
                    val laneData = segmentLanes[checkLane] ?: continue
                    if (laneData.car != null) {
                        clearPath = false
                        break
                    }
                }

                if (clearPath) {
                    return checkLane
                }
            }
        }

        // Default: prefer middle lane (0) for balanced racing line
        return when {
            currentLane < preferedLane && !hasCarInLane(driverView, currentLane + 1) -> currentLane + 1
            currentLane > preferedLane && !hasCarInLane(driverView, currentLane - 1) -> currentLane - 1
            else -> currentLane
        }
    }

    /**
     * Check if there's a car in the specified lane in the next few segments
     */
    private fun hasCarInLane(driverView: DriverView, lane: Int): Boolean {
        for (offset in 0..3) {
            val segmentLanes = driverView.segments[offset] ?: continue
            val laneData = segmentLanes[lane] ?: continue
            if (laneData.car != null) return true
        }
        return false
    }

    /**
     * Choose pedal position based on current and target speed
     * Uses progressive braking: ramp up from -1 to -5
     */
    private fun chooseOptimalPedal(currentSpeed: Double, targetSpeed: Double): Int {
        val speedDifference = targetSpeed - currentSpeed

        return when {
            // Progressive braking
            speedDifference < -100.0 -> -5
            speedDifference < -60.0 -> -5
            speedDifference < -40.0 -> -5
            speedDifference < -25.0 -> -3
            speedDifference < -10.0 -> -1
            speedDifference < -5.0 -> -1

            // Coasting
            speedDifference < 5.0 -> 0

            // Acceleration with traction control
            speedDifference < 10.0 -> 1

            // Low speed acceleration - avoid wheel spin
            currentSpeed < 40.0 && speedDifference > 10.0 -> 2
            currentSpeed < 80.0 && speedDifference > 20.0 -> 3
            currentSpeed < 120.0 && speedDifference > 30.0 -> 4

            // High speed acceleration
            speedDifference < 30.0 -> 3
            speedDifference < 60.0 -> 4

            else -> 5
        }
    }

    /**
     * Steer toward target lane
     */
    private fun toTargetLane(currentLane: Int, targetLane: Int): Int {
        return when {
            currentLane < targetLane -> 1
            currentLane > targetLane -> -1
            else -> 0
        }
    }
}
