package nl.johannisk.game.world



class Driver(
    var number: Int,
    var name: String,
    var pass: String,
    var host: String,
    var sourceAddress: String,
    var resolvedIps: List<String>,
    var car: Car,
    var order: Int = 0,
    var errorCount: Int
)