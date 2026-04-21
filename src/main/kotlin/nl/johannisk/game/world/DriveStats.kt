package nl.johannisk.game.world

data class DriveStats (
    var sector: Int = 0,
    var lane: Int = 0,
    var position: Double = 0.0,
    var oldspeed: Double = 0.0,
    var newspeed: Double = 0.0,
    var startTime: Long? = null,
    var endTime: Long? = null,
    var crashed: Boolean = false)
