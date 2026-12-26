package com.redmiwatch.navcopilot.data.health

import android.content.Context
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseRoute
import androidx.health.connect.client.records.ExerciseRouteResult
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * Reads standalone Redmi Watch 5 Lite SiFli 5-GNSS workouts synced by Mi Fitness
 * into Android Health Connect, and supports Storage Access Framework `.gpx` imports.
 */
class WatchGnssSyncRepository(private val context: Context) {

    companion object {
        const val PERMISSION_READ_EXERCISE_ROUTES =
            "android.permission.health.READ_EXERCISE_ROUTES"

        val REQUIRED_HEALTH_PERMISSIONS: Set<String> = setOf(
            HealthPermission.getReadPermission(ExerciseSessionRecord::class),
            PERMISSION_READ_EXERCISE_ROUTES
        )
    }

    fun isHealthConnectAvailable(): Boolean = runCatching {
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    }.getOrDefault(false)

    suspend fun hasAllPermissions(): Boolean = withContext(Dispatchers.IO) {
        if (!isHealthConnectAvailable()) return@withContext false
        runCatching {
            val client = HealthConnectClient.getOrCreate(context)
            val granted = client.permissionController.getGrantedPermissions()
            granted.containsAll(REQUIRED_HEALTH_PERMISSIONS)
        }.getOrDefault(false)
    }

    suspend fun syncRecentWatchGnssWorkouts(since: Instant): List<ImportedWatchWorkoutTrack> =
        withContext(Dispatchers.IO) {
            if (!isHealthConnectAvailable()) return@withContext emptyList()
            val client = runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull()
                ?: return@withContext emptyList()

            val response = runCatching {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = ExerciseSessionRecord::class,
                        timeRangeFilter = TimeRangeFilter.after(since)
                    )
                )
            }.getOrNull() ?: return@withContext emptyList()

            response.records.map { record ->
                when (val routeResult = record.exerciseRouteResult) {
                    is ExerciseRouteResult.Data -> {
                        buildTrackFromHealthRoute(
                            sessionId = record.metadata.id,
                            title = record.title ?: "Hành trình GNSS Redmi Watch 5 Lite",
                            sourcePkg = record.metadata.dataOrigin.packageName,
                            startMs = record.startTime.toEpochMilli(),
                            endMs = record.endTime.toEpochMilli(),
                            locations = routeResult.exerciseRoute.route
                        )
                    }
                    is ExerciseRouteResult.ConsentRequired -> {
                        ImportedWatchWorkoutTrack(
                            sessionId = record.metadata.id,
                            title = record.title ?: "Hành trình chờ cấp quyền lộ trình",
                            sourcePackage = record.metadata.dataOrigin.packageName,
                            startTimeEpochMs = record.startTime.toEpochMilli(),
                            endTimeEpochMs = record.endTime.toEpochMilli(),
                            totalDistanceMeters = 0f,
                            maxSpeedKmh = 0f,
                            avgSpeedKmh = 0f,
                            points = emptyList(),
                            needsRouteConsentSessionId = record.metadata.id
                        )
                    }
                    else -> {
                        ImportedWatchWorkoutTrack(
                            sessionId = record.metadata.id,
                            title = record.title ?: "Buổi tập không bật GNSS",
                            sourcePackage = record.metadata.dataOrigin.packageName,
                            startTimeEpochMs = record.startTime.toEpochMilli(),
                            endTimeEpochMs = record.endTime.toEpochMilli(),
                            totalDistanceMeters = 0f,
                            maxSpeedKmh = 0f,
                            avgSpeedKmh = 0f,
                            points = emptyList()
                        )
                    }
                }
            }
        }

    suspend fun importGpxUri(uri: Uri): Result<ImportedWatchWorkoutTrack> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                GpxTrackParser.parseGpxStream(
                    inputStream = stream,
                    defaultTitle = uri.lastPathSegment ?: "watch_track.gpx"
                )
            } ?: error("Không thể mở luồng đọc tệp GPX: $uri")
        }
    }

    private fun buildTrackFromHealthRoute(
        sessionId: String,
        title: String,
        sourcePkg: String,
        startMs: Long,
        endMs: Long,
        locations: List<ExerciseRoute.Location>
    ): ImportedWatchWorkoutTrack {
        val rawNodes = locations.map { loc ->
            Triple(
                loc.latitude,
                loc.longitude,
                loc.altitude?.inMeters to loc.time.toEpochMilli()
            )
        }
        return GpxTrackParser.computeMetricsFromRawNodes(
            sessionId = sessionId,
            title = title,
            sourcePackage = sourcePkg,
            nodes = rawNodes,
            fallbackStartMs = startMs,
            fallbackEndMs = endMs
        )
    }
}
