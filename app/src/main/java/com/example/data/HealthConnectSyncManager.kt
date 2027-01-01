package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

enum class HealthConnectStatus {
    AVAILABLE,
    UPDATE_REQUIRED,
    UNAVAILABLE,
}

object HealthConnectSyncManager {

    private const val TAG = "HealthConnectSync"
    const val PROVIDER_PACKAGE_NAME = "com.google.android.apps.healthdata"

    val REQUIRED_PERMISSIONS: Set<String> = setOf(
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
    )

    private val dateKeyFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    fun checkStatus(context: Context): HealthConnectStatus {
        return when (HealthConnectClient.getSdkStatus(context, PROVIDER_PACKAGE_NAME)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectStatus.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectStatus.UPDATE_REQUIRED
            else -> HealthConnectStatus.UNAVAILABLE
        }
    }

    fun getClientOrNull(context: Context): HealthConnectClient? {
        if (checkStatus(context) != HealthConnectStatus.AVAILABLE) return null
        return runCatching {
            HealthConnectClient.getOrCreate(context)
        }.onFailure { error ->
            Log.e(TAG, "Failed to create HealthConnectClient", error)
        }.getOrNull()
    }

    suspend fun hasAllPermissions(client: HealthConnectClient): Boolean {
        return runCatching {
            client.permissionController.getGrantedPermissions().containsAll(REQUIRED_PERMISSIONS)
        }.getOrDefault(false)
    }

    fun openHealthConnectSettings(context: Context) {
        val intent = Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openHealthConnectPlayStore(context: Context) {
        val uri = Uri.parse("market://details?id=$PROVIDER_PACKAGE_NAME&url=healthconnect%3A%2F%2Fonboarding")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.android.vending")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallback = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$PROVIDER_PACKAGE_NAME"),
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        runCatching { context.startActivity(intent) }
            .recoverCatching { context.startActivity(fallback) }
    }

    suspend fun readRecentWorkouts(
        context: Context,
        daysBack: Int,
        userWeightKg: Double,
        existingWorkouts: List<WorkoutEntry>,
    ): Result<List<SyncedWatchWorkout>> {
        val client = getClientOrNull(context)
            ?: return Result.failure(IllegalStateException("Health Connect is not available on this device."))

        return try {
            val now = Instant.now()
            val startInstant = now.minus(Duration.ofDays(daysBack.coerceIn(1, 30).toLong()))
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = ExerciseSessionRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(startInstant, now),
                )
            )

            val mapped = response.records
                .sortedByDescending { it.startTime }
                .mapNotNull { record ->
                    val rawMinutes = Duration.between(record.startTime, record.endTime).toMinutes()
                    if (rawMinutes < 1L) return@mapNotNull null
                    val durationMinutes = rawMinutes.toInt().coerceIn(1, 720)

                    val zone = record.startZoneOffset ?: ZoneId.systemDefault()
                    val zonedStart = record.startTime.atZone(zone)
                    val dateKey = zonedStart.format(dateKeyFormatter)
                    val startTimeLabel = zonedStart.format(timeFormatter)

                    val typeLabel = record.title?.trim()?.takeIf { it.isNotEmpty() }?.take(100)
                        ?: mapExerciseType(record.exerciseType)
                    val intensity = estimateIntensity(record.exerciseType)

                    val originPackage = record.metadata.dataOrigin.packageName
                    val (sourceLabel, isPixelWatch) = describeOrigin(originPackage)

                    val watchCalories = readSessionCalories(
                        client = client,
                        startTime = record.startTime,
                        endTime = record.endTime,
                    )
                    val finalCalories = if (watchCalories > 0) {
                        watchCalories
                    } else {
                        estimateCaloriesWithMet(
                            exerciseType = record.exerciseType,
                            durationMinutes = durationMinutes,
                            weightKg = userWeightKg.coerceIn(20.0, 350.0),
                        )
                    }

                    val alreadySynced = existingWorkouts.any { existing ->
                        existing.dateKey == dateKey &&
                            existing.workoutType.equals(typeLabel, ignoreCase = true) &&
                            existing.durationMinutes == durationMinutes &&
                            existing.notes.contains(startTimeLabel, ignoreCase = true)
                    }

                    SyncedWatchWorkout(
                        recordId = record.metadata.id,
                        dateKey = dateKey,
                        startTimeLabel = startTimeLabel,
                        workoutType = typeLabel,
                        durationMinutes = durationMinutes,
                        intensity = intensity,
                        caloriesBurned = finalCalories.coerceIn(0, 10000),
                        caloriesFromWatch = watchCalories > 0,
                        sourceLabel = sourceLabel,
                        isFromPixelWatch = isPixelWatch,
                        alreadySynced = alreadySynced,
                    )
                }

            Result.success(mapped)
        } catch (e: SecurityException) {
            Log.e(TAG, "Missing Health Connect permission", e)
            Result.failure(IllegalStateException("Health Connect permission was denied. Please grant workout access and retry."))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read workouts from Health Connect", e)
            Result.failure(e)
        }
    }

    private suspend fun readSessionCalories(
        client: HealthConnectClient,
        startTime: Instant,
        endTime: Instant,
    ): Int {
        val activeKcal = runCatching {
            val result = client.aggregate(
                AggregateRequest(
                    metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                )
            )
            result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories?.roundToInt() ?: 0
        }.getOrDefault(0)

        if (activeKcal > 0) return activeKcal

        return runCatching {
            val result = client.aggregate(
                AggregateRequest(
                    metrics = setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                )
            )
            result[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories?.roundToInt() ?: 0
        }.getOrDefault(0)
    }

    private fun describeOrigin(packageName: String): Pair<String, Boolean> {
        val pkg = packageName.lowercase(Locale.US)
        return when {
            pkg.contains("fitbit") -> "Pixel Watch (Fitbit)" to true
            pkg.contains("wear") || pkg.contains("watch") -> "Pixel Watch" to true
            pkg.contains("apps.fitness") -> "Google Fit" to false
            pkg.contains("shealth") || pkg.contains("samsung") -> "Samsung Health" to false
            pkg.contains("garmin") -> "Garmin" to false
            pkg.contains("strava") -> "Strava" to false
            else -> {
                val tail = packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
                (tail.ifBlank { "Health Connect" }) to false
            }
        }
    }

    private fun mapExerciseType(type: Int): String = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> "Running"
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Treadmill Run"
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Walking"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Hiking"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> "Cycling"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Stationary Cycling"
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING -> "Strength Training"
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Weightlifting"
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "HIIT"
        ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS -> "Calisthenics"
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
        ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> "Pilates"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Swimming"
        ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> "Elliptical"
        ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE,
        ExerciseSessionRecord.EXERCISE_TYPE_ROWING -> "Rowing"
        ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING,
        ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE -> "Stair Climbing"
        ExerciseSessionRecord.EXERCISE_TYPE_DANCING -> "Dancing"
        ExerciseSessionRecord.EXERCISE_TYPE_BADMINTON -> "Badminton"
        ExerciseSessionRecord.EXERCISE_TYPE_TENNIS -> "Tennis"
        ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL -> "Basketball"
        ExerciseSessionRecord.EXERCISE_TYPE_SOCCER -> "Soccer"
        ExerciseSessionRecord.EXERCISE_TYPE_CRICKET -> "Cricket"
        ExerciseSessionRecord.EXERCISE_TYPE_BOXING,
        ExerciseSessionRecord.EXERCISE_TYPE_MARTIAL_ARTS -> "Boxing / Martial Arts"
        ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING -> "Stretching"
        ExerciseSessionRecord.EXERCISE_TYPE_BOOT_CAMP -> "Boot Camp"
        else -> "Workout"
    }

    private fun estimateIntensity(type: Int): WorkoutIntensity = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING,
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA,
        ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING,
        ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> WorkoutIntensity.LOW

        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL,
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING,
        ExerciseSessionRecord.EXERCISE_TYPE_BOOT_CAMP,
        ExerciseSessionRecord.EXERCISE_TYPE_BOXING,
        ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING,
        ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE -> WorkoutIntensity.HIGH

        else -> WorkoutIntensity.MODERATE
    }

    private fun estimateCaloriesWithMet(
        exerciseType: Int,
        durationMinutes: Int,
        weightKg: Double,
    ): Int {
        val met = when (exerciseType) {
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> 8.5
            ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING,
            ExerciseSessionRecord.EXERCISE_TYPE_BOOT_CAMP -> 8.0
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> 7.0
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING,
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> 6.8
            ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE,
            ExerciseSessionRecord.EXERCISE_TYPE_ROWING -> 7.0
            ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> 6.0
            ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
            ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> 5.0
            ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> 5.5
            ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> 3.5
            ExerciseSessionRecord.EXERCISE_TYPE_YOGA,
            ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING -> 2.8
            else -> 5.0
        }
        return (met * 3.5 * weightKg / 200.0 * durationMinutes).roundToInt()
    }
}
