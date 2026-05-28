package nl.johannisk.game.world

data class WeekendStats(
    var bestLap: Long? = null,
    var maxSpeed: Double = 0.0,
    var crashCount: Int = 0,
    var collisionCount: Int = 0,
    var lapCount: Int = 0,
    var fastestLapSegmentSpeeds: Map<Int, Double> = mutableMapOf()
)