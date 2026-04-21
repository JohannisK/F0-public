package nl.johannisk.dummydrivers

interface Driver {
    fun getNumber() : Int
    fun getRoute() : String
    fun getLivery() : Pair<String, String>
    fun getEngine() : Int
    fun getBreaking() : Int
    fun getSteering() : Int
    fun handlePit(pitView: PitView) : PitAction
    fun handleDrive(driverView: DriverView) : DriverAction
    fun getHost(): String
}