package nl.johannisk.game.world

class LapStats (val startTime: Long? = null,
                var endTime: Long? = null,
                var segmentSpeeds: Map<Int, Double> = emptyMap())