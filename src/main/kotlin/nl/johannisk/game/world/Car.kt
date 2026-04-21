package nl.johannisk.game.world

import nl.johannisk.game.weekend.Weekend

class Car(
    var driverNumber: Int,
    var livery1: String,
    var livery2: String,
    var engine: Int,
    var breaks: Int,
    var steering: Int,
    var driveStats: DriveStats,
    var weekendStats: WeekendStats,
    var phaseStats: MutableMap<String, PhaseStats> = mutableMapOf()) {
    val previousPhase: PhaseStats
        get() {
            if(!phaseStats.containsKey(Weekend.previous.toString())) {
                phaseStats[Weekend.previous.toString()] = PhaseStats()
            }
            return phaseStats[Weekend.previous.toString()]!!
        }
    val phase: PhaseStats
        get() {
            if(!phaseStats.containsKey(Weekend.current.toString())) {
                phaseStats[Weekend.current.toString()] = PhaseStats()
            }
            return phaseStats[Weekend.current.toString()]!!
        }
}