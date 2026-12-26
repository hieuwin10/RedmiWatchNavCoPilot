package com.redmiwatch.navcopilot.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "ride_tracks",
    indices = [Index(value = ["sessionId"], unique = true)]
)
data class RideTrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: String,
    val title: String,
    val sourcePackage: String,
    val startTimeEpochMs: Long,
    val endTimeEpochMs: Long,
    val totalDistanceMeters: Float,
    val maxSpeedKmh: Float,
    val avgSpeedKmh: Float,
    val pointCount: Int,
    val importedAtEpochMs: Long = System.currentTimeMillis()
)

@Dao
interface RideTrackDao {
    @Query("SELECT * FROM ride_tracks ORDER BY startTimeEpochMs DESC LIMIT 30")
    fun observeRecent(): Flow<List<RideTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(track: RideTrackEntity): Long

    @Query("DELETE FROM ride_tracks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM ride_tracks")
    suspend fun count(): Int
}
