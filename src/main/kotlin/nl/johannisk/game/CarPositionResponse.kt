package nl.johannisk.game

@kotlinx.serialization.Serializable
data class CarPositionResponse(
    val driverName: String,
    val driverNumber: Int,
    val livery1: String,
    val livery2: String,
    val lane: Int,
    val position: Double,
    val speed: Double
)
