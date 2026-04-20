package nl.johannisk.game.track

data class Segment(
    val segmentId: Int,
    val lane: Int,
    val startX: Double,
    val startY: Double,
    val endX: Double,
    val endY: Double,
    val radius: Double,
    val distance: Double
)
