package nl.johannisk.dummydrivers

object Max : Driver {
    override fun getNumber(): Int = 2
    override fun getRoute(): String = "max"
    override fun getLivery(): Pair<String, String> = Pair("#FF0011", "#00FFFF")
    override fun getEngine(): Int = 4
    override fun getBreaking(): Int = 3
    override fun getSteering(): Int = 3
    override fun getHost(): String = "http://johans-macbook-pro.local"

    // Physics constants based on car configuration
    private val physics = DriverAI.CarPhysics(
        maxSpeed = 330.0 + 3.0 * getEngine(),  // 345 km/h
        maxBraking = 80.0 + 4.0 * getBreaking(),  // 92 km/h per tick
        lateralG = 50.0 * (0.6 + 0.8 * (getSteering() / 10.0)),  // 38 m/s²
        safetyFactor = 0.93  // 95% of theoretical max in corners
    )

    override fun handlePit(pitView: PitView): PitAction = PitAction(true)

    override fun handleDrive(driverView: DriverView): DriverAction {
        //return DriverAI.calculateDriveAction(driverView, physics, "Max")
        return PerfectLapAI.drive(driverView, getEngine(), getBreaking(), getSteering())
    }
}
