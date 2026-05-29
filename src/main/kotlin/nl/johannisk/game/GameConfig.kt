package nl.johannisk.game

/**
 * Single source of truth for the game's tick rate. Change [TICK_SECONDS] to
 * experiment — the game-loop pacing, physics integration, speed→distance
 * conversion, and the dummy-driver prediction windows all read from here.
 */
object GameConfig {
    const val TICK_SECONDS: Double = 0.25
    const val TICK_MILLIS: Long = (TICK_SECONDS * 1000).toLong()
    const val REQUEST_TIMEOUT: Double = 0.240
    const val REQUEST_TIMEOUT_MILLIS: Long = (REQUEST_TIMEOUT * 1000).toLong()
}
