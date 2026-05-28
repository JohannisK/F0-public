package nl.johannisk.db

import kotlinx.coroutines.Dispatchers
import nl.johannisk.game.DriverSnapshot
import nl.johannisk.game.world.Car
import nl.johannisk.game.world.Driver
import nl.johannisk.game.world.DriveStats
import nl.johannisk.game.world.LapStats
import nl.johannisk.game.world.PhaseStats
import nl.johannisk.game.world.WeekendStats
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.experimental.newSuspendedTransaction
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.upsert

object DriverRepository {

    suspend fun upsertAll(snapshots: List<DriverSnapshot>) {
        newSuspendedTransaction(Dispatchers.IO) {
            snapshots.forEach { s ->
                Drivers.upsert {
                    it[name] = s.name
                    it[number] = s.number
                    it[pass] = s.pass
                    it[host] = s.host
                    it[sourceAddress] = s.sourceAddress
                    it[resolvedIps] = s.resolvedIps.joinToString(",")
                    it[onTrack] = s.onTrack
                    it[order] = s.order
                    it[errorCount] = s.errorCount
                }
                Cars.upsert {
                    val d = s.car.driveStats
                    val w = s.car.weekendStats
                    val l = s.car.lapStats
                    it[driverName] = s.name
                    it[livery1] = s.car.livery1
                    it[livery2] = s.car.livery2
                    it[engine] = s.car.engine
                    it[breaks] = s.car.breaks
                    it[steering] = s.car.steering
                    it[driveLane] = d.lane
                    it[drivePosition] = d.position
                    it[driveSpeed] = d.speed
                    it[driveCrashed] = d.crashed
                    it[driveCollided] = d.collided
                    it[driveSteerCooldown] = d.steerCooldown
                    it[driveInPit] = d.inPit
                    it[drivePedal] = d.pedal
                    it[driveSteer] = d.steer
                    it[weekendBestLap] = w.bestLap
                    it[weekendMaxSpeed] = w.maxSpeed
                    it[weekendCrashCount] = w.crashCount
                    it[weekendCollisionCount] = w.collisionCount
                    it[weekendLapCount] = w.lapCount
                    it[weekendFastestLapSegmentSpeeds] = encodeSegmentSpeeds(w.fastestLapSegmentSpeeds)
                    it[lapStartTime] = l.startTime
                    it[lapEndTime] = l.endTime
                    it[lapSegmentSpeeds] = encodeSegmentSpeeds(l.segmentSpeeds)
                }
                PhaseStatsTable.deleteWhere { driverName eq s.name }
                s.car.phaseStats.forEach { (phaseName, p) ->
                    PhaseStatsTable.upsert {
                        it[driverName] = s.name
                        it[phase] = phaseName
                        it[finished] = p.finished
                        it[bestLap] = p.bestLap
                        it[maxSpeed] = p.maxSpeed
                        it[crashCount] = p.crashCount
                        it[collisionCount] = p.collisionCount
                        it[lapCount] = p.lapCount
                        it[fastestLapSegmentSpeeds] = encodeSegmentSpeeds(p.fastestLapSegmentSpeeds)
                    }
                }
            }
        }
    }

    suspend fun deleteByName(name: String) {
        newSuspendedTransaction(Dispatchers.IO) {
            // Cars and PhaseStatsTable cascade on delete from Drivers, so this is enough.
            Drivers.deleteWhere { Drivers.name eq name }
        }
    }

    fun loadAll(): List<Pair<Driver, Boolean>> = transaction {
        val phasesByDriver = PhaseStatsTable.selectAll().groupBy { it[PhaseStatsTable.driverName] }

        (Drivers innerJoin Cars).selectAll().map { row ->
            val name = row[Drivers.name]
            val phases = phasesByDriver[name].orEmpty()
                .associate { it[PhaseStatsTable.phase] to it.toPhaseStats() }
                .toMutableMap()
            row.toDriver(phases) to row[Drivers.onTrack]
        }
    }

    private fun ResultRow.toPhaseStats() = PhaseStats(
        finished = this[PhaseStatsTable.finished],
        bestLap = this[PhaseStatsTable.bestLap],
        maxSpeed = this[PhaseStatsTable.maxSpeed],
        crashCount = this[PhaseStatsTable.crashCount],
        collisionCount = this[PhaseStatsTable.collisionCount],
        lapCount = this[PhaseStatsTable.lapCount],
        fastestLapSegmentSpeeds = decodeSegmentSpeeds(this[PhaseStatsTable.fastestLapSegmentSpeeds]),
    )

    private fun ResultRow.toDriver(phaseStats: MutableMap<Int, PhaseStats>): Driver {
        val car = Car(
            livery1 = this[Cars.livery1],
            livery2 = this[Cars.livery2],
            engine = this[Cars.engine],
            breaks = this[Cars.breaks],
            steering = this[Cars.steering],
            driveStats = DriveStats(
                lane = this[Cars.driveLane],
                position = this[Cars.drivePosition],
                speed = this[Cars.driveSpeed],
                crashed = this[Cars.driveCrashed],
                collided = this[Cars.driveCollided],
                steerCooldown = this[Cars.driveSteerCooldown],
                inPit = this[Cars.driveInPit],
                pedal = this[Cars.drivePedal],
                steer = this[Cars.driveSteer],
            ),
            phaseStats = phaseStats,
            weekendStats = WeekendStats(
                bestLap = this[Cars.weekendBestLap],
                maxSpeed = this[Cars.weekendMaxSpeed],
                crashCount = this[Cars.weekendCrashCount],
                collisionCount = this[Cars.weekendCollisionCount],
                lapCount = this[Cars.weekendLapCount],
                fastestLapSegmentSpeeds = decodeSegmentSpeeds(this[Cars.weekendFastestLapSegmentSpeeds]),
            ),
            lapStats = LapStats(
                startTime = this[Cars.lapStartTime],
                endTime = this[Cars.lapEndTime],
                segmentSpeeds = decodeSegmentSpeeds(this[Cars.lapSegmentSpeeds]).toMutableMap(),
            ),
        )
        return Driver(
            number = this[Drivers.number],
            name = this[Drivers.name],
            pass = this[Drivers.pass],
            host = this[Drivers.host],
            sourceAddress = this[Drivers.sourceAddress],
            resolvedIps = this[Drivers.resolvedIps].split(",").filter { it.isNotBlank() },
            car = car,
            order = this[Drivers.order],
            errorCount = this[Drivers.errorCount],
        )
    }

    private fun encodeSegmentSpeeds(map: Map<Int, Double>): String =
        map.entries.joinToString(",") { "${it.key}:${it.value}" }

    private fun decodeSegmentSpeeds(encoded: String): Map<Int, Double> {
        if (encoded.isEmpty()) return emptyMap()
        return encoded.split(",").associate {
            val (k, v) = it.split(":")
            k.toInt() to v.toDouble()
        }
    }
}
