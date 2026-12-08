package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_incidents")
data class CachedIncidentEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val activationMethod: String,
    val status: String,
    val locationStatus: String,
    val latitude: Double?,
    val longitude: Double?,
    val accuracyMeters: Double?,
    val readableAddress: String?,
    val emergencyMessage: String,
    val shareLink: String?,
    val notes: String?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val pendingCloudSync: Boolean
)

@Entity(tableName = "cached_attempts")
data class CachedAttemptEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val incidentId: String,
    val contactId: String,
    val contactName: String,
    val contactPhone: String,
    val channel: String,
    val deliveryStatus: String,
    val detail: String?,
    val createdAtMillis: Long,
    val pendingCloudSync: Boolean
)

@Dao
interface SentraCacheDao {
    @Query("SELECT * FROM cached_incidents WHERE userId = :userId ORDER BY createdAtMillis DESC")
    fun observeIncidents(userId: String): Flow<List<CachedIncidentEntity>>

    @Query("SELECT * FROM cached_incidents WHERE userId = :userId AND pendingCloudSync = 1")
    suspend fun getPendingSyncIncidents(userId: String): List<CachedIncidentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIncident(incident: CachedIncidentEntity)

    @Query("UPDATE cached_incidents SET pendingCloudSync = 0 WHERE id = :incidentId")
    suspend fun markIncidentSynced(incidentId: String)

    @Query("SELECT * FROM cached_attempts WHERE userId = :userId AND incidentId = :incidentId")
    fun observeAttempts(userId: String, incidentId: String): Flow<List<CachedAttemptEntity>>

    @Query("SELECT * FROM cached_attempts WHERE userId = :userId AND pendingCloudSync = 1")
    suspend fun getPendingSyncAttempts(userId: String): List<CachedAttemptEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttempt(attempt: CachedAttemptEntity)

    @Query("UPDATE cached_attempts SET pendingCloudSync = 0 WHERE id = :attemptId")
    suspend fun markAttemptSynced(attemptId: String)

    @Query("DELETE FROM cached_incidents WHERE userId = :userId")
    suspend fun deleteUserIncidents(userId: String)

    @Query("DELETE FROM cached_attempts WHERE userId = :userId")
    suspend fun deleteUserAttempts(userId: String)
}

@Database(
    entities = [CachedIncidentEntity::class, CachedAttemptEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SentraLocalDatabase : RoomDatabase() {
    abstract fun cacheDao(): SentraCacheDao

    companion object {
        @Volatile
        private var INSTANCE: SentraLocalDatabase? = null

        fun getInstance(context: Context): SentraLocalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SentraLocalDatabase::class.java,
                    "sentra_offline_cache.db"
                ).fallbackToDestructiveMigration(dropAllTables = true).build().also { INSTANCE = it }
            }
        }
    }
}
