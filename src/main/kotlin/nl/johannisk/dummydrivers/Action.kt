package nl.johannisk.dummydrivers

import kotlinx.serialization.Serializable

@Serializable
data class DriverAction(
    val pedal: Int,
    val steer: Int,
    val enterPit: Boolean
)

@Serializable
data class PitAction(
    val leavePit: Boolean
)