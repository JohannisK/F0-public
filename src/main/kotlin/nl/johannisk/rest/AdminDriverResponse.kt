package nl.johannisk.rest

import kotlinx.serialization.Serializable

@Serializable
data class AdminDriverResponse(
    val name: String,
    val host: String,
    val driverNumber: Int,
    val sourceAddress: String,
    val resolvedIps: List<String>
)
