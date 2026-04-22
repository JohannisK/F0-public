package nl.johannisk.db

import kotlinx.coroutines.Dispatchers
import nl.johannisk.game.WeekendSnapshot
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.experimental.newSuspendedTransaction
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.upsert

object WeekendRepository {

    suspend fun save(snapshot: WeekendSnapshot) {
        newSuspendedTransaction(Dispatchers.IO) {
            WeekendStateTable.upsert {
                it[id] = 1
                it[currentIndex] = snapshot.currentIndex
                it[fp1Start] = snapshot.fp1Start
                it[fp1End] = snapshot.fp1End
                it[fp2Start] = snapshot.fp2Start
                it[fp2End] = snapshot.fp2End
                it[qStart] = snapshot.qStart
                it[qEnd] = snapshot.qEnd
                it[raceStart] = snapshot.raceStart
                it[laps] = snapshot.laps
                it[firstFinish] = snapshot.firstFinish
            }
        }
    }

    fun load(): WeekendSnapshot? = transaction {
        WeekendStateTable.selectAll().firstOrNull()?.let { row ->
            WeekendSnapshot(
                currentIndex = row[WeekendStateTable.currentIndex],
                fp1Start = row[WeekendStateTable.fp1Start],
                fp1End = row[WeekendStateTable.fp1End],
                fp2Start = row[WeekendStateTable.fp2Start],
                fp2End = row[WeekendStateTable.fp2End],
                qStart = row[WeekendStateTable.qStart],
                qEnd = row[WeekendStateTable.qEnd],
                raceStart = row[WeekendStateTable.raceStart],
                laps = row[WeekendStateTable.laps],
                firstFinish = row[WeekendStateTable.firstFinish],
            )
        }
    }
}
