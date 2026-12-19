package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import com.example.data.model.JournalRecord
import com.example.data.model.PaperPosition
import com.example.data.model.RuleConfig
import kotlinx.coroutines.flow.Flow

@Dao
interface RuleDao {
    @Query("SELECT * FROM rule_config WHERE id = 1 LIMIT 1")
    fun observeRules(): Flow<RuleConfig?>

    @Query("SELECT * FROM rule_config WHERE id = 1 LIMIT 1")
    suspend fun getRulesOnce(): RuleConfig?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRules(config: RuleConfig)
}

@Dao
interface PositionDao {
    @Query("SELECT * FROM paper_positions WHERE isOpen = 1 ORDER BY openedAtMs DESC")
    fun observeOpenPositions(): Flow<List<PaperPosition>>

    @Query("SELECT * FROM paper_positions WHERE isOpen = 1")
    suspend fun getOpenPositionsOnce(): List<PaperPosition>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPosition(position: PaperPosition): Long

    @Update
    suspend fun updatePosition(position: PaperPosition)

    @Query("DELETE FROM paper_positions")
    suspend fun clearAll()
}

@Dao
interface JournalDao {
    @Query("SELECT * FROM journal_records ORDER BY timestampMs DESC")
    fun observeAllRecords(): Flow<List<JournalRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: JournalRecord): Long

    @Query("UPDATE journal_records SET userNote = :note WHERE id = :id")
    suspend fun updateNote(id: Long, note: String)

    @Query("DELETE FROM journal_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM journal_records")
    suspend fun clearAll()
}

@Database(
    entities = [RuleConfig::class, PaperPosition::class, JournalRecord::class],
    version = 5,
    exportSchema = false
)
abstract class DeskDatabase : RoomDatabase() {
    abstract fun ruleDao(): RuleDao
    abstract fun positionDao(): PositionDao
    abstract fun journalDao(): JournalDao

    companion object {
        @Volatile
        private var INSTANCE: DeskDatabase? = null

        fun getInstance(context: Context): DeskDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DeskDatabase::class.java,
                    "tenseat_fx_desk.db"
                ).fallbackToDestructiveMigration(true)
                    .build().also { INSTANCE = it }
            }
        }
    }
}
