package nl.johannisk.game.physics

import nl.johannisk.game.PIT_EXIT_LENGTH
import nl.johannisk.game.PIT_EXIT_POSITION
import nl.johannisk.game.PIT_LANE
import nl.johannisk.game.world.Car
import nl.johannisk.game.world.World
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.sqrt

class CarPhysics(private val car: Car) {

    companion object {
        private const val G = 9.81
        private const val AIR_DENSITY = 1.225

        private const val MASS = 740.0
        private const val DRAG_AREA = 1.0
        private const val TICK_SECONDS = 0.5

        private const val ENGINE_POWER_MIN = 250_000.0
        private const val ENGINE_POWER_MAX = 650_000.0
        private const val BRAKE_FRICTION_MIN = 0.9
        private const val BRAKE_FRICTION_MAX = 2.0
        private const val LATERAL_FRICTION_MIN = 0.9
        private const val LATERAL_FRICTION_MAX = 2.0

        private const val SLIPSTREAM_MIN_DISTANCE = 10.0
        private const val SLIPSTREAM_MAX_DISTANCE = 50.0
        private const val SLIPSTREAM_DRAG_REDUCTION = 0.25

        private const val MIN_VELOCITY_FOR_POWER = 5.0
        private const val STRAIGHT_RADIUS = 500.0

        private const val GRAVEL_MAX_SPEED_KMH = 30.0
        private const val GRAVEL_EXTRA_DECEL_MS2 = 30.0

        // Downforce: extra normal force (N) added per m/s of speed. Grows linearly with v.
        private const val DOWNFORCE_COEFFICIENT = 100.0

        private fun investmentFactor(investment: Int): Double =
            log2(investment + 1.0) / log2(11.0)

        private fun lerp(a: Double, b: Double, t: Double): Double = a + (b - a) * t
    }

    private val enginePower = lerp(ENGINE_POWER_MIN, ENGINE_POWER_MAX, investmentFactor(car.engine))
    private val brakeFriction = lerp(BRAKE_FRICTION_MIN, BRAKE_FRICTION_MAX, investmentFactor(car.breaks))
    private val lateralFriction = lerp(LATERAL_FRICTION_MIN, LATERAL_FRICTION_MAX, investmentFactor(car.steering))

    fun nextSpeed(distanceToCarInFront: Double? = null): Double {
        val v = car.driveStats.speed / 3.6
        val s = slipstreamFactor(distanceToCarInFront)
        val pedal = car.driveStats.pedal

        val effectiveDragArea = DRAG_AREA * (1.0 - SLIPSTREAM_DRAG_REDUCTION * s)
        val fDrag = 0.5 * AIR_DENSITY * effectiveDragArea * v * v

        val normalForce = MASS * G + DOWNFORCE_COEFFICIENT * v
        val fNet = when {
            pedal > 0 -> {
                val throttle = pedal / 5.0
                val fPower = throttle * enginePower / maxOf(v, MIN_VELOCITY_FOR_POWER)
                val fGripLimit = lateralFriction * normalForce
                minOf(fPower, fGripLimit) - fDrag
            }
            pedal < 0 -> {
                val brake = -pedal / 5.0
                -(brake * brakeFriction * normalForce + fDrag)
            }
            else -> -fDrag
        }

        var newVms = maxOf(0.0, v + (fNet / MASS) * TICK_SECONDS)

        if (isOnGravel()) {
            val capMs = GRAVEL_MAX_SPEED_KMH / 3.6
            if (newVms > capMs) {
                newVms = maxOf(capMs, newVms - GRAVEL_EXTRA_DECEL_MS2 * TICK_SECONDS)
            }
        }

        return newVms * 3.6
    }

    private fun isOnGravel(): Boolean {
        val lane = car.driveStats.lane
        if (lane != 2 && lane != -2) return false
        if (lane != PIT_LANE) return true
        val pos = car.driveStats.position
        val pitExitEnd = PIT_EXIT_POSITION + PIT_EXIT_LENGTH
        return pos < PIT_EXIT_POSITION || pos > pitExitEnd
    }

    fun cornerMaxSpeed(radius: Double): Double {
        //if (abs(radius) >= STRAIGHT_RADIUS) return Double.POSITIVE_INFINITY
        // v² ≤ r · μ · (g + α·v/m)  →  v² − (r·μ·α/m)·v − r·μ·g ≤ 0
        val absRadius = abs(radius)
        val b = lateralFriction * DOWNFORCE_COEFFICIENT * absRadius / MASS
        val c = lateralFriction * G * absRadius
        val vMaxMs = (b + sqrt(b * b + 4.0 * c)) / 2.0
        return vMaxMs * 3.6
    }

    fun canMakeCorner(radius: Double): Boolean =
        car.driveStats.speed <= cornerMaxSpeed(radius)

    private fun slipstreamFactor(distance: Double?): Double {
        if (distance == null || distance >= SLIPSTREAM_MAX_DISTANCE) return 0.0
        if (distance <= SLIPSTREAM_MIN_DISTANCE) return 1.0
        return (SLIPSTREAM_MAX_DISTANCE - distance) / (SLIPSTREAM_MAX_DISTANCE - SLIPSTREAM_MIN_DISTANCE)
    }
}
