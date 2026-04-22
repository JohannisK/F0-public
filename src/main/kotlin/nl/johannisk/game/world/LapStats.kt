package nl.johannisk.game.world

class LapStats (var startTime: Long? = null,
                var endTime: Long? = null,
                var segmentSpeeds: MutableMap<Int, Double> = mutableMapOf())