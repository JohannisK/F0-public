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
    val driveSegment = integer("drive_segment")
    val driveLane = integer("drive_lane")
    val drivePositionInSegment = double("drive_position_in_segment")
    val drivePosition = double("drive_position")
    val driveOldspeed = double("drive_oldspeed")
    val driveNewspeed = double("drive_newspeed")
    val driveStartTime = long("drive_start_time").nullable()
    val driveEndTime = long("drive_end_time").nullable()
    val driveCrashed = bool("drive_crashed")
    val driveInPit = bool("drive_in_pit")
    val drivePedal = integer("drive_pedal")
    val driveSteer = integer("drive_steer")

    val weekendBestLap = long("weekend_best_lap").nullable()
    val weekendMaxSpeed = double("weekend_max_speed")
    val weekendCrashCount = integer("weekend_crash_count")
    val weekendLapCount = integer("weekend_lap_count")

    override val primaryKey = PrimaryKey(driverName)
}

object PhaseStatsTable : Table("phase_stats") {
    val driverName = varchar("driver_name", 64)
        .references(Drivers.name, onDelete = ReferenceOption.CASCADE, onUpdate = ReferenceOption.CASCADE)
    val phase = integer("phase")
    val finished = long("finished").nullable()
    val bestLap = long("best_lap").nullable()
    val maxSpeed = double("max_speed")
    val crashCount = integer("crash_count")
    val lapCount = integer("lap_count")

    override val primaryKey = PrimaryKey(driverName, phase)
}
