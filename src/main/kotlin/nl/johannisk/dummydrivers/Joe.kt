package nl.johannisk.dummydrivers

object Joe : Driver {
    override fun getNumber(): Int = 55
    override fun getRoute(): String = "joe"
    override fun getLivery(): Pair<String, String> = Pair("#FFFF00", "#00FFFF")
    override fun getEngine(): Int = 0
    override fun getBreaking(): Int = 10
    override fun getSteering(): Int = 0
    override fun getHost(): String = "http://johans-macbook-pro.local"

    // Physics constants based on car configuration
    private val physics = DriverAI.CarPhysics(
        maxSpeed = 330.0 + 3.0 * getEngine(),  // 336 km/h
        maxBraking = 80.0 + 4.0 * getBreaking(),  // 100 km/h per tick
        lateralG = 50.0 * (0.6 + 0.8 * (getSteering() / 10.0)),  // 42 m/s²
        safetyFactor = 0.7
    )

    override fun handlePit(pitView: PitView): PitAction = PitAction(true)

    override fun handleDrive(driverView: DriverView): DriverAction {
        // return DriverAI.calculateDriveAction(driverView, physics, "Joe")
        return PerfectLapAI.drive(driverView, getEngine(), getBreaking(), getSteering())
    }
}
