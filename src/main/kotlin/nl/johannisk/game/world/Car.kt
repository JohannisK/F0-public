package nl.johannisk.game.world

import nl.johannisk.game.weekend.Weekend

class Car(
    var livery1: String,
    var livery2: String,
    var engine: Int,
    var breaks: Int,
    var steering: Int,
    var driveStats: DriveStats,
    var weekendStats: WeekendStats,
    var phaseStats: MutableMap<Int, PhaseStats> = mutableMapOf(),
    var lapStats: LapStats) {

    val previousPhase: PhaseStats
        get() {
            if(!phaseStats.containsKey(Weekend.currentIndex - 1)) {
                phaseStats[Weekend.currentIndex - 1] = PhaseStats()
            }
            return phaseStats[Weekend.currentIndex - 1]!!
        }
    val phase: PhaseStats
        get() {
            if(!phaseStats.containsKey(Weekend.currentIndex)) {
                phaseStats[Weekend.currentIndex] = PhaseStats()
            }
            return phaseStats[Weekend.currentIndex]!!
        }
    var distanceToCarInFront: Double? = null;

    fun positionOnLane0(): Double {
        val lane = driveStats.lane
        val pos = driveStats.position
        return if (lane == 0) pos else World.track.convertPosition(lane, pos, 0)
    }
}