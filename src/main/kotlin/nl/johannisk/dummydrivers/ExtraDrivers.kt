package nl.johannisk.dummydrivers

/**
 * 36 extra dummy drivers, each hosted on the F0 server itself (so the server
 * polls its own routes). Numbers are unique across the whole roster; livery
 * colours and engine/brake/steering splits are varied to give the grid some
 * character. All delegate to [PerfectLapAI].
 */

private const val HOST = "http://localhost"

abstract class Bot(
    private val number: Int,
    private val route: String,
    private val livery1: String,
    private val livery2: String,
    private val engine: Int,
    private val breaking: Int,
    private val steering: Int,
) : Driver {
    override fun getNumber(): Int = number
    override fun getRoute(): String = route
    override fun getLivery(): Pair<String, String> = livery1 to livery2
    override fun getEngine(): Int = engine
    override fun getBreaking(): Int = breaking
    override fun getSteering(): Int = steering
    override fun getHost(): String = HOST
    override fun handlePit(pitView: PitView): PitAction = PitAction(true)
    override fun handleDrive(driverView: DriverView): DriverAction =
        PerfectLapAI.drive(driverView, getEngine(), getBreaking(), getSteering())
}

object Lewis  : Bot(44, "lewis",  "#00D2BE", "#000000", engine = 3, breaking = 3, steering = 4)
object Kimi   : Bot( 7, "kimi",   "#900000", "#FFFFFF", engine = 2, breaking = 4, steering = 4)
object Seb    : Bot( 5, "seb",    "#DC0000", "#FFEB00", engine = 4, breaking = 3, steering = 3)
object Fern   : Bot(14, "fern",   "#0090FF", "#FF87BC", engine = 3, breaking = 4, steering = 3)
object Nico   : Bot( 6, "nico",   "#00D2BE", "#E6E6E6", engine = 4, breaking = 4, steering = 2)
object Val    : Bot(77, "val",    "#900000", "#C92D4B", engine = 2, breaking = 5, steering = 3)
object Danny  : Bot( 3, "danny",  "#FF8700", "#0000FF", engine = 5, breaking = 2, steering = 3)
object Checo  : Bot(11, "checo",  "#1E2D80", "#DC0000", engine = 3, breaking = 4, steering = 3)
object Charles: Bot(16, "charles","#DC0000", "#000000", engine = 4, breaking = 3, steering = 3)
object Carlos : Bot(56, "carlos", "#DC0000", "#FFEB00", engine = 3, breaking = 3, steering = 4)
object Lando  : Bot( 4, "lando",  "#FF8700", "#000000", engine = 4, breaking = 3, steering = 3)
object Oscar  : Bot(81, "oscar",  "#FF8700", "#0000FF", engine = 3, breaking = 3, steering = 4)
object George : Bot(63, "george", "#00D2BE", "#000000", engine = 2, breaking = 3, steering = 5)
object Pierre : Bot(10, "pierre", "#0090FF", "#FFFFFF", engine = 3, breaking = 4, steering = 3)
object Esteban: Bot(31, "esteban","#0090FF", "#FF87BC", engine = 4, breaking = 3, steering = 3)
object Lance  : Bot(18, "lance",  "#006F62", "#CEDC00", engine = 3, breaking = 4, steering = 3)
object Yuki   : Bot(22, "yuki",   "#2B4562", "#FFFFFF", engine = 5, breaking = 3, steering = 2)
object Kev    : Bot(20, "kev",    "#B6BABD", "#E6002B", engine = 4, breaking = 4, steering = 2)
object Alex   : Bot(23, "alex",   "#005AFF", "#FFFFFF", engine = 3, breaking = 3, steering = 4)
object Guanyu : Bot(24, "guanyu", "#900000", "#C92D4B", engine = 3, breaking = 4, steering = 3)
object Mick   : Bot(47, "mick",   "#B6BABD", "#000000", engine = 3, breaking = 3, steering = 4)
object Ayrton : Bot(12, "ayrton", "#FFD700", "#008000", engine = 5, breaking = 2, steering = 3)
object NikiL  : Bot( 1, "niki",   "#FF0000", "#000000", engine = 4, breaking = 3, steering = 3)
object Jackie : Bot( 8, "jackie", "#003399", "#FFFFFF", engine = 3, breaking = 3, steering = 4)
object Alain  : Bot(15, "alain",  "#FF8700", "#FFFFFF", engine = 3, breaking = 4, steering = 3)
object Jim    : Bot(17, "jim",    "#FFFFFF", "#FF0000", engine = 5, breaking = 2, steering = 3)
object Nigel  : Bot(19, "nigel",  "#FFFF00", "#000080", engine = 4, breaking = 3, steering = 3)
object Damon  : Bot(21, "damon",  "#FFFFFF", "#0000FF", engine = 3, breaking = 4, steering = 3)
object Mika   : Bot(25, "mika",   "#C0C0C0", "#000000", engine = 3, breaking = 3, steering = 4)
object Davy   : Bot(26, "davy",   "#FFFFFF", "#FF0000", engine = 4, breaking = 3, steering = 3)
object Rubens : Bot(28, "rubens", "#DC0000", "#FFEB00", engine = 3, breaking = 4, steering = 3)
object Jenson : Bot(29, "jenson", "#FFFFFF", "#0000FF", engine = 4, breaking = 3, steering = 3)
object Felipe : Bot(30, "felipe", "#DC0000", "#FFEB00", engine = 3, breaking = 3, steering = 4)
object Mark   : Bot(32, "mark",   "#1E2D80", "#FFEB00", engine = 4, breaking = 3, steering = 3)
object Jarno  : Bot(33, "jarno",  "#FFFF00", "#0000FF", engine = 3, breaking = 4, steering = 3)
object Heikki : Bot(34, "heikki", "#C0C0C0", "#008000", engine = 3, breaking = 3, steering = 4)

/** The full extra-driver roster, in the order the server should grid them. */
val ExtraDrivers: List<Driver> = listOf(
    Lewis, Kimi, Seb, Fern, Nico, Val, Danny, Checo, Charles, Carlos,
    Lando, Oscar, George, Pierre, Esteban, Lance, Yuki, Kev, Alex, Guanyu,
    Mick, Ayrton, NikiL, Jackie, Alain, Jim, Nigel, Damon, Mika, Davy,
    Rubens, Jenson, Felipe, Mark, Jarno, Heikki,
)
