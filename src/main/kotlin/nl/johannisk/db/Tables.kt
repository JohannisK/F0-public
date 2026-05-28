package nl.johannisk.db

import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table

object Drivers : Table("drivers") {
    val name = varchar("name", 64)
    val number = integer("number")
    val pass = varchar("pass", 128)
    val host = varchar("host", 512)
    val sourceAddress = varchar("source_address", 64)
    val resolvedIps = text("resolved_ips")
    val onTrack = bool("on_track")
    val order = integer("driver_order")
    val errorCount = integer("error_count")

    override val primaryKey = PrimaryKey(name)
}

object Cars : Table("cars") {
    val driverName = varchar("driver_name", 64)
        .references(Drivers.name, onDelete = ReferenceOption.CASCADE, onUpdate = ReferenceOption.CASCADE)
    val livery1 = varchar("livery1", 32)
    val livery2 = varchar("livery2", 32)
    val engine = integer("engine")
    val breaks = integer("breaks")
    val steering = integer("steering")
    val driveLane = integer("drive_lane")
    val drivePosition = double("drive_position")
    val driveSpeed = double("drive_speed")
    val driveCrashed = integer("drive_crashed")
    val driveCollided = integer("drive_collided")
    val driveSteerCooldown = integer("drive_steer_cooldown")
    val driveInPit = bool("drive_in_pit")
    val drivePedal = integer("drive_pedal")
    val driveSteer = integer("drive_steer")

    val weekendBestLap = long("weekend_best_lap").nullable()
    val weekendMaxSpeed = double("weekend_max_speed")
    val weekendCrashCount = integer("weekend_crash_count")
    val weekendCollisionCount = integer("weekend_collision_count")
    val weekendLapCount = integer("weekend_lap_count")
    val weekendFastestLapSegmentSpeeds = text("weekend_fastest_lap_segment_speeds")

    val lapStartTime = long("lap_start_time").nullable()
    val lapEndTime = long("lap_end_time").nullable()
    val lapSegmentSpeeds = text("lap_segment_speeds")

    override val primaryKey = PrimaryKey(driverName)
}

object WeekendStateTable : Table("weekend_state") {
    val id = integer("id")
    val currentIndex = integer("current_index")
    val fp1Start = long("fp1_start")
    val fp1End = long("fp1_end")
    val fp2Start = long("fp2_start")
    val fp2End = long("fp2_end")
    val qStart = long("q_start")
    val qEnd = long("q_end")
    val raceStart = long("race_start")
    val laps = integer("laps")
    val firstFinish = long("first_finish").nullable()

    override val primaryKey = PrimaryKey(id)
}

object PhaseStatsTable : Table("phase_stats") {
    val driverName = varchar("driver_name", 64)
        .references(Drivers.name, onDelete = ReferenceOption.CASCADE, onUpdate = ReferenceOption.CASCADE)
    val phase = integer("phase")
    val finished = long("finished").nullable()
    val bestLap = long("best_lap").nullable()
    val maxSpeed = double("max_speed")
    val crashCount = integer("crash_count")
    val collisionCount = integer("collision_count")
    val lapCount = integer("lap_count")
    val fastestLapSegmentSpeeds = text("fastest_lap_segment_speeds")

    override val primaryKey = PrimaryKey(driverName, phase)
}
