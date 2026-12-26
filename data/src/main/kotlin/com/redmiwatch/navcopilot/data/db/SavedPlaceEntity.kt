package com.redmiwatch.navcopilot.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.TypeConverter
import com.redmiwatch.navcopilot.core.model.TravelMode
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "saved_places")
data class SavedPlaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val iconEmoji: String,
    val rawQueryOrAddress: String,
    val latitude: Double?,
    val longitude: Double?,
    val preferredMode: TravelMode = TravelMode.TWO_WHEELER,
    val avoidTolls: Boolean = false,
    val avoidHighways: Boolean = false,
    val sortOrder: Int = 0,
    val lastUsedEpochMs: Long = 0L
)

@Dao
interface SavedPlaceDao {
    @Query("SELECT * FROM saved_places ORDER BY sortOrder ASC, lastUsedEpochMs DESC")
    fun observeAll(): Flow<List<SavedPlaceEntity>>

    @Query("SELECT COUNT(*) FROM saved_places")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(place: SavedPlaceEntity): Long

    @Query("DELETE FROM saved_places WHERE id = :id")
    suspend fun deleteById(id: Long)
}

class TravelModeConverters {
    @TypeConverter
    fun fromTravelMode(mode: TravelMode): String = mode.name

    @TypeConverter
    fun toTravelMode(value: String): TravelMode =
        TravelMode.entries.firstOrNull { it.name == value } ?: TravelMode.TWO_WHEELER
}
