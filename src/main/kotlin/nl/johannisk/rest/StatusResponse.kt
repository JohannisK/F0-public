package nl.johannisk.rest

import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
data class StatusResponse(
    val phase: String,
    val start: Instant?,
    val end: Instant?,
    val totalLaps: Int?,
    val currentLap: Int?
)
