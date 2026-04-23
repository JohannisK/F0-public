package nl.johannisk.dummydrivers

object Joe : Driver {
    override fun getNumber(): Int = 55
    override fun getRoute(): String = "joe"
    override fun getLivery(): Pair<String, String> = Pair("#FFFF00", "#00FFFF")
    override fun getEngine(): Int = 0
    override fun getBreaking(): Int = 10
    override fun getSteering(): Int = 0
    override fun getHost(): String = "http://johans-macbook-pro.local"

    override fun handlePit(pitView: PitView): PitAction = PitAction(true)

    override fun handleDrive(driverView: DriverView): DriverAction {
        return PerfectLapAI.drive(driverView, getEngine(), getBreaking(), getSteering())
    }
}
