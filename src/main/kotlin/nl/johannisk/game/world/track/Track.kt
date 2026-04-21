package nl.johannisk.game.world.track

import nl.johannisk.game.track.Segment

class Track(private val segments: List<Segment>) {

    val totalSegments: Int = segments.count { it.lane == 0 }

    fun getLength(lane: Int): Double {
        val segment = getSegment(totalSegments - 1, lane)
        return requireNotNull(segment).distance + 10
    }
    fun getSegment(segmentId: Int, lane: Int): Segment? =
        segments.find { it.segmentId == segmentId && it.lane == lane }

    fun getSegmentAtDistance(lane: Int, distance: Double): Segment {
        val laneSegments = segments.filter { it.lane == lane }.sortedBy { it.distance }
        return laneSegments.findLast { it.distance <= distance } ?: laneSegments.first()
    }

    fun convertPosition(fromLane: Int, fromPosition: Double, toLane: Int): Double {
        val fromSegment = getSegmentAtDistance(fromLane, fromPosition)
        val toSegment = getSegment(fromSegment.segmentId, toLane) ?: return fromPosition

        val progressInSegment = (fromPosition - fromSegment.distance) /
            (if (fromSegment.segmentId < totalSegments - 1) {
                val nextSegment = getSegment(fromSegment.segmentId + 1, fromLane)
                (nextSegment?.distance ?: (fromSegment.distance + 10.0)) - fromSegment.distance
            } else {
                10.0
            })

        val toSegmentLength = if (toSegment.segmentId < totalSegments - 1) {
            val nextToSegment = getSegment(toSegment.segmentId + 1, toLane)
            (nextToSegment?.distance ?: (toSegment.distance + 10.0)) - toSegment.distance
        } else {
            10.0
        }

        return toSegment.distance + (progressInSegment * toSegmentLength)
    }

    companion object {
        fun loadZandvoort(): Track {
            val csvContent = Track::class.java.getResourceAsStream("/Zandvoort.csv")
                ?.use { it.bufferedReader().readText() }
                ?: throw IllegalStateException("Could not load Zandvoort.csv")

            val segments = csvContent.lines()
                .drop(1)
                .filter { it.isNotBlank() }
                .map { line ->
                    val parts = line.split(",")
                    Segment(
                        segmentId = parts[0].toInt(),
                        lane = parts[1].toInt(),
                        startX = parts[2].toDouble(),
                        startY = parts[3].toDouble(),
                        endX = parts[4].toDouble(),
                        endY = parts[5].toDouble(),
                        radius = parts[6].toDouble(),
                        distance = parts[7].toDouble()
                    )
                }

            return Track(segments)
        }
    }
}
