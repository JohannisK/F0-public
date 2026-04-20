package nl.johannisk.game.world

class Car(
    var driverNumber: Int,
    var livery1: String,
    var livery2: String,
    var engine: Int,
    var breaks: Int,
    var steering: Int,
    var sector: Int = 0,
    var lane: Int = 0,
    var position: Double = 0.0,
    var oldspeed: Double = 0.0,
    var newspeed: Double = 0.0,
    var maxSpeed: Double = 0.0,
    var crashCount: Int = 0,
    var lapCount: Int = 0,
    var startTime: Long? = null,
    var endTime: Long? = null,
    var crashed: Boolean = false) {
}