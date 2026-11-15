package nl.nanartravel.app.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "saved_routes")
data class SavedRouteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fromStationId: String,
    val toStationId: String,
    val pinned: Boolean = false,
    val platformAlerts: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    /** The stations as [JourneyCodec] writes them: a searched stop or address is only known for this session. */
    val fromStationJson: String? = null,
    val toStationJson: String? = null,
)

@Dao
interface SavedRouteDao {
    @Query("SELECT * FROM saved_routes ORDER BY pinned DESC, createdAt ASC")
    fun observeAll(): Flow<List<SavedRouteEntity>>

    @Query("SELECT * FROM saved_routes WHERE fromStationId = :fromId AND toStationId = :toId LIMIT 1")
    suspend fun find(fromId: String, toId: String): SavedRouteEntity?

    @Query("SELECT COUNT(*) FROM saved_routes")
    suspend fun count(): Int

    @Insert
    suspend fun insert(route: SavedRouteEntity): Long

    @Query("UPDATE saved_routes SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("UPDATE saved_routes SET platformAlerts = :enabled WHERE id = :id")
    suspend fun setPlatformAlerts(id: Long, enabled: Boolean)

    @Query("UPDATE saved_routes SET fromStationId = :fromId, toStationId = :toId, fromStationJson = :fromJson, toStationJson = :toJson WHERE id = :id")
    suspend fun updateEndpoints(id: Long, fromId: String, toId: String, fromJson: String?, toJson: String?)

    @Query("DELETE FROM saved_routes WHERE id = :id")
    suspend fun delete(id: Long)
}

/** A specific timed journey the traveller saved, with its reminder settings. */
@Entity(tableName = "scheduled_trips", indices = [Index(value = ["journeyKey"], unique = true)])
data class ScheduledTripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** The journey's id, which identifies it across refreshes of the search results. */
    val journeyKey: String,
    /** Door-to-door departure and arrival, kept as columns for sorting and clean-up. */
    val departureEpochMs: Long,
    val arrivalEpochMs: Long,
    /** Minutes before departure to remind, or null for no reminder. */
    val reminderMinutes: Int? = null,
    val transferAlerts: Boolean = false,
    /** The full journey as written by [JourneyCodec], so its timeline opens without a network. */
    val journeyJson: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Dao
interface ScheduledTripDao {
    @Query("SELECT * FROM scheduled_trips ORDER BY departureEpochMs ASC")
    fun observeAll(): Flow<List<ScheduledTripEntity>>

    @Query("SELECT * FROM scheduled_trips ORDER BY departureEpochMs ASC")
    suspend fun getAll(): List<ScheduledTripEntity>

    @Query("SELECT * FROM scheduled_trips WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): ScheduledTripEntity?

    @Query("SELECT * FROM scheduled_trips WHERE journeyKey = :journeyKey LIMIT 1")
    suspend fun findByKey(journeyKey: String): ScheduledTripEntity?

    @Insert
    suspend fun insert(trip: ScheduledTripEntity): Long

    @Query("UPDATE scheduled_trips SET reminderMinutes = :minutes WHERE id = :id")
    suspend fun setReminder(id: Long, minutes: Int?)

    @Query("UPDATE scheduled_trips SET transferAlerts = :enabled WHERE id = :id")
    suspend fun setTransferAlerts(id: Long, enabled: Boolean)

    @Query("DELETE FROM scheduled_trips WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM scheduled_trips WHERE arrivalEpochMs < :cutoffEpochMs")
    suspend fun deleteArrivedBefore(cutoffEpochMs: Long)
}

/** Adds [ScheduledTripEntity]. The statements must match what Room generates for the entity exactly. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `scheduled_trips` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`journeyKey` TEXT NOT NULL, " +
                "`departureEpochMs` INTEGER NOT NULL, " +
                "`arrivalEpochMs` INTEGER NOT NULL, " +
                "`reminderMinutes` INTEGER, " +
                "`transferAlerts` INTEGER NOT NULL, " +
                "`journeyJson` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_scheduled_trips_journeyKey` " +
                "ON `scheduled_trips` (`journeyKey`)",
        )
    }
}

/** Stores the stations of a saved route, so routes to searched stops and addresses survive a restart. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `saved_routes` ADD COLUMN `fromStationJson` TEXT")
        db.execSQL("ALTER TABLE `saved_routes` ADD COLUMN `toStationJson` TEXT")
    }
}

@Database(entities = [SavedRouteEntity::class, ScheduledTripEntity::class], version = 3, exportSchema = false)
abstract class NanartravelDatabase : RoomDatabase() {
    abstract fun savedRouteDao(): SavedRouteDao
    abstract fun scheduledTripDao(): ScheduledTripDao
}
