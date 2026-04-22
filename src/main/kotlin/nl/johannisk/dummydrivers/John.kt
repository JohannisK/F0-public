package nl.johannisk.dummydrivers

object John : Driver {
    override fun getNumber(): Int = 37
    override fun getRoute(): String = "john"
    override fun getLivery(): Pair<String, String> = Pair("#00FF00", "#000000")
    override fun getEngine(): Int = 0
    override fun getBreaking(): Int = 0
    override fun getSteering(): Int = 10
    override fun getHost(): String = "http://localhost"

    // Physics constants based on car configuration
    private val physics = DriverAI.CarPhysics(
        maxSpeed = 330.0 + 3.0 * getEngine(),  // 345 km/h
        maxBraking = 80.0 + 4.0 * getBreaking(),  // 92 km/h per tick
        lateralG = 50.0 * (0.6 + 0.8 * (getSteering() / 10.0)),  // 38 m/s²
        safetyFactor = 0.6  // 60% of theoretical max in corners
    )

    override fun handlePit(pitView: PitView): PitAction = PitAction(true)

    override fun handleDrive(driverView: DriverView): DriverAction {
        //return DriverAI.calculateDriveAction(driverView, physics, "John")
        return PerfectLapAI.drive(driverView, getEngine(), getBreaking(), getSteering())
    }
}
