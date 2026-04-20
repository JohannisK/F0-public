package nl.johannisk.rest

import kotlinx.serialization.Serializable

@Serializable
data class StatusResponse(
    val phase: String,
    val secondsTillStart: Long?,
    val secondsTillEnd: Long?
)
