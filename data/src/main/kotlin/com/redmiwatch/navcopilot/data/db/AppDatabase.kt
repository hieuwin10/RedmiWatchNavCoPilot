package com.redmiwatch.navcopilot.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.redmiwatch.navcopilot.core.model.TravelMode

@Database(
    entities = [SavedPlaceEntity::class, RideTrackEntity::class],
    version = 2,
    exportSchema = false
)
@TypeConverters(TravelModeConverters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun savedPlaceDao(): SavedPlaceDao
    abstract fun rideTrackDao(): RideTrackDao

    suspend fun seedDefaultVietnamPlacesIfEmpty() {
        val dao = savedPlaceDao()
        if (dao.count() > 0) return
        val starters = listOf(
            SavedPlaceEntity(
                title = "Nhà riêng",
                iconEmoji = "🏠",
                rawQueryOrAddress = "Quận 1, TP. Hồ Chí Minh",
                latitude = 10.7769,
                longitude = 106.7009,
                preferredMode = TravelMode.TWO_WHEELER,
                sortOrder = 0
            ),
            SavedPlaceEntity(
                title = "Chợ Bến Thành",
                iconEmoji = "🏛️",
                rawQueryOrAddress = "10.7725,106.6980",
                latitude = 10.7725,
                longitude = 106.6980,
                preferredMode = TravelMode.TWO_WHEELER,
                sortOrder = 1
            ),
            SavedPlaceEntity(
                title = "Đại lộ Võ Văn Kiệt",
                iconEmoji = "🛣️",
                rawQueryOrAddress = "10.7505,106.6664",
                latitude = 10.7505,
                longitude = 106.6664,
                preferredMode = TravelMode.TWO_WHEELER,
                sortOrder = 2
            )
        )
        starters.forEach { dao.upsert(it) }
    }

    companion object {
        private const val DB_NAME = "redmiwatch_nav_copilot.db"

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                ).fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
