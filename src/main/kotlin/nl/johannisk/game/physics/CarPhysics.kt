package nl.johannisk.game.physics

import nl.johannisk.game.world.Car
import nl.johannisk.game.world.World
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

        val fNet = when {
            pedal > 0 -> {
                val throttle = pedal / 5.0
                val fPower = throttle * enginePower / maxOf(v, MIN_VELOCITY_FOR_POWER)
                val fGripLimit = lateralFriction * MASS * G
                minOf(fPower, fGripLimit) - fDrag
            }
            pedal < 0 -> {
                val brake = -pedal / 5.0
                -(brake * brakeFriction * MASS * G + fDrag)
            }
            else -> -fDrag
        }

        val newVms = maxOf(0.0, v + (fNet / MASS) * TICK_SECONDS)
        return newVms * 3.6
    }

    fun cornerMaxSpeed(radius: Double): Double {
        if (radius >= STRAIGHT_RADIUS) return Double.POSITIVE_INFINITY
        return sqrt(lateralFriction * G * radius) * 3.6
    }

    fun canMakeCorner(radius: Double): Boolean =
        car.driveStats.speed <= cornerMaxSpeed(radius)

    private fun slipstreamFactor(distance: Double?): Double {
        if (distance == null || distance >= SLIPSTREAM_MAX_DISTANCE) return 0.0
        if (distance <= SLIPSTREAM_MIN_DISTANCE) return 1.0
        return (SLIPSTREAM_MAX_DISTANCE - distance) / (SLIPSTREAM_MAX_DISTANCE - SLIPSTREAM_MIN_DISTANCE)
    }
}
