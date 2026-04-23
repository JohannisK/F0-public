package nl.johannisk.rest

import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
data class WeekendConfigRequest(
    val fp1Start: Instant,
    val fp1End: Instant,
    val fp2Start: Instant,
    val fp2End: Instant,
    val qStart: Instant,
    val qEnd: Instant,
    val rStart: Instant,
    val rLaps: Int
)
