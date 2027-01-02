package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class HealthConnectStatus {
    AVAILABLE,
    UPDATE_REQUIRED,
    UNAVAILABLE,
}

data class CalorieInterval(
    val startMs: Long,
    val endMs: Long,
    val kcal: Double,
    val lastModifiedMs: Long = 0L,
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

data class StepInterval(
    val startMs: Long,
    val endMs: Long,
    val count: Long,
    val lastModifiedMs: Long = 0L,
    val originPackage: String = "",
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

data class TimeWindow(
    val startMs: Long,
    val endMs: Long,
)

data class ExtraStepsBreakdown(
    val totalSteps: Long,
    val workoutSteps: Long,
    val extraSteps: Long,
)

data class SessionCalorieResolution(
    val selectedCalories: Int,
    val activeCalories: Int,
    val totalCalories: Int,
    val source: WatchCalorieSource,
    val fromWatch: Boolean,
)

object HealthConnectSyncManager {

    private const val TAG = "HealthConnectSync"
    const val PROVIDER_PACKAGE_NAME = "com.google.android.apps.healthdata"
    private const val EXACT_MATCH_TOLERANCE_MS = 2 * 60 * 1000L
    private const val RECENT_END_WAIT_MINUTES = 15L
    private const val MIN_EXTRA_STEPS_TO_LOG = 100L
    private const val NET_WALKING_KCAL_PER_KG_KM = 0.72
    private const val DEFAULT_STRIDE_METERS = 0.76
    private const val HEIGHT_TO_STRIDE_FACTOR = 0.414
    private const val WALKING_STEPS_PER_MINUTE = 100.0

    val STEPS_PERMISSION: String = HealthPermission.getReadPermission(StepsRecord::class)

    val WORKOUT_PERMISSIONS: Set<String> = setOf(
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
    )

    val REQUIRED_PERMISSIONS: Set<String> = WORKOUT_PERMISSIONS + STEPS_PERMISSION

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

    suspend fun hasWorkoutPermissions(client: HealthConnectClient): Boolean {
        return runCatching {
            client.permissionController.getGrantedPermissions().containsAll(WORKOUT_PERMISSIONS)
        }.getOrDefault(false)
    }

    suspend fun hasStepsPermission(client: HealthConnectClient): Boolean {
        return runCatching {
            client.permissionController.getGrantedPermissions().contains(STEPS_PERMISSION)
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
        calorieMode: WatchCalorieMode = WatchCalorieMode.TOTAL,
        dailyBmrCalories: Int? = null,
        userHeightCm: Double = 0.0,
    ): Result<WatchSyncResult> {
        val client = getClientOrNull(context)
            ?: return Result.failure(IllegalStateException("Health Connect is not available on this device."))

        return try {
            val safeDays = daysBack.coerceIn(1, 30)
            val now = Instant.now()
            val zone = ZoneId.systemDefault()
            val today = now.atZone(zone).toLocalDate()
            val startOfWindow = today.minusDays((safeDays - 1).toLong()).atStartOfDay(zone).toInstant()
            val stepsGranted = hasStepsPermission(client)

            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = ExerciseSessionRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(startOfWindow, now),
                )
            )
            val sessionRecords = response.records.sortedByDescending { it.startTime }

            val mapped = sessionRecords
                .mapNotNull { record ->
                    val rawMinutes = Duration.between(record.startTime, record.endTime).toMinutes()
                    if (rawMinutes < 1L) return@mapNotNull null
                    val durationMinutes = rawMinutes.toInt().coerceIn(1, 720)

                    val recordZone = record.startZoneOffset ?: zone
                    val zonedStart = record.startTime.atZone(recordZone)
                    val dateKey = zonedStart.format(dateKeyFormatter)
                    val startTimeLabel = zonedStart.format(timeFormatter)

                    val typeLabel = record.title?.trim()?.takeIf { it.isNotEmpty() }?.take(100)
                        ?: mapExerciseType(record.exerciseType)
                    val intensity = estimateIntensity(record.exerciseType)

                    val sessionOrigin = record.metadata.dataOrigin
                    val (sourceLabel, isPixelWatch) = describeOrigin(sessionOrigin.packageName)

                    val totalKcal = readTotalCaloriesForSession(
                        client = client,
                        startTime = record.startTime,
                        endTime = record.endTime,
                        sessionOrigin = sessionOrigin,
                    )
                    val activeKcal = readActiveCaloriesForSession(
                        client = client,
                        startTime = record.startTime,
                        endTime = record.endTime,
                        sessionOrigin = sessionOrigin,
                    )
                    val workoutSteps = if (stepsGranted) {
                        readStepsForSession(
                            client = client,
                            startTime = record.startTime,
                            endTime = record.endTime,
                            sessionOrigin = sessionOrigin,
                        )
                    } else {
                        0L
                    }

                    val fallbackMetKcal = estimateCaloriesWithMet(
                        exerciseType = record.exerciseType,
                        durationMinutes = durationMinutes,
                        weightKg = userWeightKg.coerceIn(20.0, 350.0),
                    )
                    val resolution = resolveSessionCalories(
                        totalCalories = totalKcal,
                        activeCalories = activeKcal,
                        durationMinutes = durationMinutes,
                        dailyBmrCalories = dailyBmrCalories,
                        calorieMode = calorieMode,
                        fallbackMetCalories = fallbackMetKcal,
                    )

                    val matchedExisting = findMatchingExistingWorkout(
                        existingWorkouts = existingWorkouts,
                        dateKey = dateKey,
                        typeLabel = typeLabel,
                        durationMinutes = durationMinutes,
                        startTimeLabel = startTimeLabel,
                    )
                    val endedRecently = Duration.between(record.endTime, now).toMinutes() < RECENT_END_WAIT_MINUTES

                    Log.d(
                        TAG,
                        "Workout '$typeLabel' ($durationMinutes min, origin=${sessionOrigin.packageName}): " +
                            "total=$totalKcal, active=$activeKcal, steps=$workoutSteps, mode=${calorieMode.id} -> " +
                            "${resolution.selectedCalories} (${resolution.source.label})"
                    )

                    SyncedWatchWorkout(
                        recordId = record.metadata.id,
                        dateKey = dateKey,
                        startTimeLabel = startTimeLabel,
                        workoutType = typeLabel,
                        durationMinutes = durationMinutes,
                        intensity = intensity,
                        caloriesBurned = resolution.selectedCalories.coerceIn(0, 10000),
                        caloriesFromWatch = resolution.fromWatch,
                        sourceLabel = sourceLabel,
                        isFromPixelWatch = isPixelWatch,
                        alreadySynced = matchedExisting != null,
                        activeCalories = resolution.activeCalories,
                        totalCalories = resolution.totalCalories,
                        caloriesSource = resolution.source,
                        existingWorkoutId = matchedExisting?.id?.takeIf { it.isNotBlank() },
                        existingCaloriesBurned = matchedExisting?.caloriesBurned,
                        existingAiEstimated = matchedExisting?.aiEstimated ?: false,
                        existingNotes = matchedExisting?.notes.orEmpty(),
                        endedRecently = endedRecently,
                        stepsCount = workoutSteps,
                    )
                }

            val extraStepsEntries = if (stepsGranted) {
                readExtraDailySteps(
                    client = client,
                    today = today,
                    daysBack = safeDays,
                    zone = zone,
                    now = now,
                    sessionRecords = sessionRecords,
                    userWeightKg = userWeightKg.coerceIn(20.0, 350.0),
                    userHeightCm = userHeightCm,
                    existingWorkouts = existingWorkouts,
                )
            } else {
                emptyList()
            }

            Result.success(
                WatchSyncResult(
                    workouts = mapped,
                    extraSteps = extraStepsEntries,
                    hasStepsPermission = stepsGranted,
                )
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "Missing Health Connect permission", e)
            Result.failure(IllegalStateException("Health Connect permission was denied. Please grant workout access and retry."))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read workouts from Health Connect", e)
            Result.failure(e)
        }
    }

    private suspend fun readExtraDailySteps(
        client: HealthConnectClient,
        today: LocalDate,
        daysBack: Int,
        zone: ZoneId,
        now: Instant,
        sessionRecords: List<ExerciseSessionRecord>,
        userWeightKg: Double,
        userHeightCm: Double,
        existingWorkouts: List<WorkoutEntry>,
    ): List<SyncedWatchWorkout> {
        val preferredWatchOrigin = sessionRecords
            .firstOrNull { describeOrigin(it.metadata.dataOrigin.packageName).second }
            ?.metadata?.dataOrigin
            ?: sessionRecords.firstOrNull()?.metadata?.dataOrigin

        val results = mutableListOf<SyncedWatchWorkout>()
        for (offset in 0 until daysBack) {
            val date = today.minusDays(offset.toLong())
            val dateKey = date.format(dateKeyFormatter)
            val dayStart = date.atStartOfDay(zone).toInstant()
            val rawDayEnd = date.plusDays(1).atStartOfDay(zone).toInstant()
            val dayEnd = if (rawDayEnd.isAfter(now)) now else rawDayEnd
            if (!dayEnd.isAfter(dayStart)) continue

            val dayStartMs = dayStart.toEpochMilli()
            val dayEndMs = dayEnd.toEpochMilli()

            // Find workout windows overlapping this day
            val dayWorkoutWindows = sessionRecords.mapNotNull { session ->
                val s = session.startTime.toEpochMilli().coerceAtLeast(dayStartMs)
                val e = session.endTime.toEpochMilli().coerceAtMost(dayEndMs)
                if (e > s) TimeWindow(s, e) else null
            }

            // Pick preferred origin for this day (day's watch session origin -> global watch origin -> any)
            val dayPreferredOrigin = sessionRecords
                .firstOrNull {
                    it.endTime.toEpochMilli() > dayStartMs && it.startTime.toEpochMilli() < dayEndMs
                }?.metadata?.dataOrigin ?: preferredWatchOrigin

            val dayStepsRecords = readDayStepIntervals(client, dayStart, dayEnd, dayPreferredOrigin)
            val resolvedOriginPkg = dayStepsRecords.firstOrNull { it.originPackage.isNotBlank() }?.originPackage
                ?: dayPreferredOrigin?.packageName.orEmpty()
            val (sourceLabel, isPixelWatch) = describeOrigin(resolvedOriginPkg)

            val breakdown = if (dayStepsRecords.isNotEmpty()) {
                computeExtraDaySteps(
                    dayIntervals = dayStepsRecords,
                    dayStartMs = dayStartMs,
                    dayEndMs = dayEndMs,
                    workoutWindows = dayWorkoutWindows,
                )
            } else {
                // Fallback to aggregate total if raw step records aren't exposed
                val aggTotal = readAggregateSteps(client, dayStart, dayEnd, dayPreferredOrigin)
                if (aggTotal <= 0L) continue
                val workoutSteps = mergeTimeWindows(dayWorkoutWindows).sumOf { window ->
                    readAggregateSteps(
                        client,
                        Instant.ofEpochMilli(window.startMs),
                        Instant.ofEpochMilli(window.endMs),
                        dayPreferredOrigin,
                    )
                }.coerceAtMost(aggTotal)
                ExtraStepsBreakdown(
                    totalSteps = aggTotal,
                    workoutSteps = workoutSteps,
                    extraSteps = (aggTotal - workoutSteps).coerceAtLeast(0L),
                )
            }

            if (breakdown.extraSteps < MIN_EXTRA_STEPS_TO_LOG) continue

            val calories = estimateExtraStepCalories(
                extraSteps = breakdown.extraSteps,
                weightKg = userWeightKg,
                heightCm = userHeightCm,
            )
            if (calories < 1) continue

            val durationMinutes = estimateExtraStepDurationMinutes(breakdown.extraSteps)
            val existingExtra = existingWorkouts.firstOrNull { existing ->
                existing.dateKey == dateKey &&
                    existing.workoutType.equals(SyncedWatchWorkout.EXTRA_STEPS_WORKOUT_TYPE, ignoreCase = true)
            }

            Log.d(
                TAG,
                "Extra steps $dateKey (origin=$resolvedOriginPkg): total=${breakdown.totalSteps}, " +
                    "workout=${breakdown.workoutSteps}, extra=${breakdown.extraSteps} -> $calories kcal ($durationMinutes min)"
            )

            results.add(
                SyncedWatchWorkout(
                    recordId = "extra_steps_$dateKey",
                    dateKey = dateKey,
                    startTimeLabel = "All day",
                    workoutType = SyncedWatchWorkout.EXTRA_STEPS_WORKOUT_TYPE,
                    durationMinutes = durationMinutes,
                    intensity = WorkoutIntensity.LOW,
                    caloriesBurned = calories.coerceIn(1, 10000),
                    caloriesFromWatch = false,
                    sourceLabel = sourceLabel,
                    isFromPixelWatch = isPixelWatch,
                    alreadySynced = existingExtra != null,
                    caloriesSource = WatchCalorieSource.ACTIVE_RECORD,
                    existingWorkoutId = existingExtra?.id?.takeIf { it.isNotBlank() },
                    existingCaloriesBurned = existingExtra?.caloriesBurned,
                    existingAiEstimated = existingExtra?.aiEstimated ?: true,
                    existingNotes = existingExtra?.notes.orEmpty(),
                    endedRecently = false,
                    stepsCount = breakdown.extraSteps,
                    isExtraSteps = true,
                    totalDaySteps = breakdown.totalSteps,
                    workoutDaySteps = breakdown.workoutSteps,
                )
            )
        }
        return results
    }

    internal fun mergeTimeWindows(windows: List<TimeWindow>): List<TimeWindow> {
        val valid = windows.filter { it.endMs > it.startMs }.sortedBy { it.startMs }
        if (valid.isEmpty()) return emptyList()
        val merged = mutableListOf(valid.first())
        for (i in 1 until valid.size) {
            val current = valid[i]
            val last = merged.last()
            if (current.startMs <= last.endMs) {
                merged[merged.lastIndex] = TimeWindow(last.startMs, maxOf(last.endMs, current.endMs))
            } else {
                merged.add(current)
            }
        }
        return merged
    }

    internal fun subtractWindows(
        windowStartMs: Long,
        windowEndMs: Long,
        excluded: List<TimeWindow>,
    ): List<TimeWindow> {
        if (windowEndMs <= windowStartMs) return emptyList()
        val mergedExcluded = mergeTimeWindows(
            excluded.mapNotNull { w ->
                val s = w.startMs.coerceAtLeast(windowStartMs)
                val e = w.endMs.coerceAtMost(windowEndMs)
                if (e > s) TimeWindow(s, e) else null
            }
        )
        if (mergedExcluded.isEmpty()) return listOf(TimeWindow(windowStartMs, windowEndMs))

        val result = mutableListOf<TimeWindow>()
        var cursor = windowStartMs
        for (ex in mergedExcluded) {
            if (ex.startMs > cursor) {
                result.add(TimeWindow(cursor, ex.startMs))
            }
            cursor = maxOf(cursor, ex.endMs)
        }
        if (cursor < windowEndMs) {
            result.add(TimeWindow(cursor, windowEndMs))
        }
        return result
    }

    internal fun computeWindowSteps(
        intervals: List<StepInterval>,
        windowStartMs: Long,
        windowEndMs: Long,
    ): Long {
        if (windowEndMs <= windowStartMs) return 0L
        val overlapping = intervals.filter {
            it.count > 0L &&
                it.endMs > it.startMs &&
                it.endMs > windowStartMs &&
                it.startMs < windowEndMs
        }
        if (overlapping.isEmpty()) return 0L

        val hasFinerSlice = overlapping.any { interval ->
            interval.durationMs + EXACT_MATCH_TOLERANCE_MS < (windowEndMs - windowStartMs)
        }
        if (!hasFinerSlice) {
            val exactMatches = overlapping.filter {
                abs(it.startMs - windowStartMs) <= EXACT_MATCH_TOLERANCE_MS &&
                    abs(it.endMs - windowEndMs) <= EXACT_MATCH_TOLERANCE_MS
            }
            if (exactMatches.isNotEmpty()) {
                val bestExact = exactMatches.maxWithOrNull(
                    compareBy<StepInterval> { it.lastModifiedMs }
                        .thenBy { -abs(it.startMs - windowStartMs) - abs(it.endMs - windowEndMs) }
                )
                if (bestExact != null) return bestExact.count
            }
        }

        val boundaries = sortedSetOf<Long>()
        boundaries.add(windowStartMs)
        boundaries.add(windowEndMs)
        overlapping.forEach { interval ->
            boundaries.add(interval.startMs.coerceIn(windowStartMs, windowEndMs))
            boundaries.add(interval.endMs.coerceIn(windowStartMs, windowEndMs))
        }

        val sortedPoints = boundaries.toList()
        var total = 0.0
        for (i in 0 until sortedPoints.lastIndex) {
            val segStart = sortedPoints[i]
            val segEnd = sortedPoints[i + 1]
            if (segEnd <= segStart) continue

            val covering = overlapping
                .filter { it.startMs <= segStart && it.endMs >= segEnd }
                .minWithOrNull(
                    compareBy<StepInterval> { it.durationMs }
                        .thenByDescending { it.lastModifiedMs }
                ) ?: continue

            val fraction = (segEnd - segStart).toDouble() / covering.durationMs.toDouble()
            total += covering.count.toDouble() * fraction
        }

        return total.roundToLong().coerceAtLeast(0L)
    }

    internal fun computeExtraDaySteps(
        dayIntervals: List<StepInterval>,
        dayStartMs: Long,
        dayEndMs: Long,
        workoutWindows: List<TimeWindow>,
    ): ExtraStepsBreakdown {
        val mergedWorkouts = mergeTimeWindows(
            workoutWindows.mapNotNull { w ->
                val s = w.startMs.coerceAtLeast(dayStartMs)
                val e = w.endMs.coerceAtMost(dayEndMs)
                if (e > s) TimeWindow(s, e) else null
            }
        )
        val nonWorkoutWindows = subtractWindows(dayStartMs, dayEndMs, mergedWorkouts)
        val workoutSteps = mergedWorkouts.sumOf { computeWindowSteps(dayIntervals, it.startMs, it.endMs) }
        val extraSteps = nonWorkoutWindows.sumOf { computeWindowSteps(dayIntervals, it.startMs, it.endMs) }
        val totalSteps = workoutSteps + extraSteps
        return ExtraStepsBreakdown(
            totalSteps = totalSteps,
            workoutSteps = workoutSteps,
            extraSteps = extraSteps,
        )
    }

    internal fun estimateExtraStepCalories(
        extraSteps: Long,
        weightKg: Double,
        heightCm: Double = 0.0,
    ): Int {
        if (extraSteps <= 0L) return 0
        val safeWeight = weightKg.coerceIn(20.0, 350.0)
        val strideMeters = if (heightCm in 100.0..240.0) {
            (heightCm * HEIGHT_TO_STRIDE_FACTOR) / 100.0
        } else {
            DEFAULT_STRIDE_METERS
        }
        val distanceKm = (extraSteps.toDouble() * strideMeters) / 1000.0
        return (NET_WALKING_KCAL_PER_KG_KM * safeWeight * distanceKm).roundToInt().coerceAtLeast(0)
    }

    internal fun estimateExtraStepDurationMinutes(extraSteps: Long): Int =
        (extraSteps.toDouble() / WALKING_STEPS_PER_MINUTE).roundToInt().coerceIn(1, 720)

    private suspend fun readStepsForSession(
        client: HealthConnectClient,
        startTime: Instant,
        endTime: Instant,
        sessionOrigin: DataOrigin,
    ): Long {
        val windowStartMs = startTime.toEpochMilli()
        val windowEndMs = endTime.toEpochMilli()

        val originIntervals = readStepIntervals(client, startTime, endTime, setOf(sessionOrigin))
        val originSteps = computeWindowSteps(originIntervals, windowStartMs, windowEndMs)
        if (originSteps > 0L) return originSteps

        val originAgg = readAggregateSteps(client, startTime, endTime, sessionOrigin)
        if (originAgg > 0L) return originAgg

        val anyIntervals = readStepIntervals(client, startTime, endTime, emptySet())
        val anySteps = computeWindowSteps(anyIntervals, windowStartMs, windowEndMs)
        if (anySteps > 0L) return anySteps

        return readAggregateSteps(client, startTime, endTime, null)
    }

    private suspend fun readDayStepIntervals(
        client: HealthConnectClient,
        startTime: Instant,
        endTime: Instant,
        preferredOrigin: DataOrigin?,
    ): List<StepInterval> {
        if (preferredOrigin != null) {
            val preferred = readStepIntervals(client, startTime, endTime, setOf(preferredOrigin))
            if (preferred.isNotEmpty()) return preferred
        }
        return readStepIntervals(client, startTime, endTime, emptySet())
    }

    private suspend fun readStepIntervals(
        client: HealthConnectClient,
        startTime: Instant,
        endTime: Instant,
        origins: Set<DataOrigin>,
    ): List<StepInterval> = runCatching {
        val response = client.readRecords(
            ReadRecordsRequest(
                recordType = StepsRecord::class,
                timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                dataOriginFilter = origins,
            )
        )
        response.records.map {
            StepInterval(
                startMs = it.startTime.toEpochMilli(),
                endMs = it.endTime.toEpochMilli(),
                count = it.count,
                lastModifiedMs = it.metadata.lastModifiedTime.toEpochMilli(),
                originPackage = it.metadata.dataOrigin.packageName,
            )
        }
    }.getOrDefault(emptyList())

    private suspend fun readAggregateSteps(
        client: HealthConnectClient,
        startTime: Instant,
        endTime: Instant,
        preferredOrigin: DataOrigin?,
    ): Long {
        if (preferredOrigin != null) {
            val originCount = runCatching {
                val result = client.aggregate(
                    AggregateRequest(
                        metrics = setOf(StepsRecord.COUNT_TOTAL),
                        timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                        dataOriginFilter = setOf(preferredOrigin),
                    )
                )
                result[StepsRecord.COUNT_TOTAL] ?: 0L
            }.getOrDefault(0L)
            if (originCount > 0L) return originCount
        }
        return runCatching {
            val result = client.aggregate(
                AggregateRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                )
            )
            result[StepsRecord.COUNT_TOTAL] ?: 0L
        }.getOrDefault(0L)
    }

    internal fun findMatchingExistingWorkout(
        existingWorkouts: List<WorkoutEntry>,
        dateKey: String,
        typeLabel: String,
        durationMinutes: Int,
        startTimeLabel: String,
    ): WorkoutEntry? {
        val taggedToken = "· $startTimeLabel"
        return existingWorkouts.firstOrNull { existing ->
            existing.dateKey == dateKey &&
                existing.workoutType.equals(typeLabel, ignoreCase = true) &&
                existing.durationMinutes == durationMinutes &&
                (existing.notes.contains("$taggedToken ·", ignoreCase = true) ||
                    existing.notes.trim().endsWith(taggedToken, ignoreCase = true) ||
                    existing.notes.contains(startTimeLabel, ignoreCase = true))
        }
    }

    internal fun resolveSessionCalories(
        totalCalories: Int,
        activeCalories: Int,
        durationMinutes: Int,
        dailyBmrCalories: Int?,
        calorieMode: WatchCalorieMode,
        fallbackMetCalories: Int,
    ): SessionCalorieResolution {
        val safeTotal = totalCalories.coerceAtLeast(0)
        val safeActive = activeCalories.coerceAtLeast(0)

        return when (calorieMode) {
            WatchCalorieMode.TOTAL -> when {
                safeTotal > 0 -> SessionCalorieResolution(
                    selectedCalories = safeTotal,
                    activeCalories = safeActive,
                    totalCalories = safeTotal,
                    source = WatchCalorieSource.TOTAL_RECORD,
                    fromWatch = true,
                )

                safeActive > 0 -> SessionCalorieResolution(
                    selectedCalories = safeActive,
                    activeCalories = safeActive,
                    totalCalories = safeTotal,
                    source = WatchCalorieSource.ACTIVE_RECORD,
                    fromWatch = true,
                )

                else -> SessionCalorieResolution(
                    selectedCalories = fallbackMetCalories,
                    activeCalories = 0,
                    totalCalories = 0,
                    source = WatchCalorieSource.MET_ESTIMATE,
                    fromWatch = false,
                )
            }

            WatchCalorieMode.ACTIVE -> when {
                safeActive > 0 -> SessionCalorieResolution(
                    selectedCalories = safeActive,
                    activeCalories = safeActive,
                    totalCalories = safeTotal,
                    source = WatchCalorieSource.ACTIVE_RECORD,
                    fromWatch = true,
                )

                safeTotal > 0 && dailyBmrCalories != null && dailyBmrCalories > 0 -> {
                    val sessionBmr = (dailyBmrCalories * (durationMinutes.coerceAtLeast(1) / 1440.0))
                    val derivedActive = (safeTotal - sessionBmr).roundToInt().coerceAtLeast(0)
                    SessionCalorieResolution(
                        selectedCalories = if (derivedActive > 0) derivedActive else safeTotal,
                        activeCalories = derivedActive,
                        totalCalories = safeTotal,
                        source = WatchCalorieSource.TOTAL_MINUS_BMR,
                        fromWatch = true,
                    )
                }

                safeTotal > 0 -> SessionCalorieResolution(
                    selectedCalories = safeTotal,
                    activeCalories = 0,
                    totalCalories = safeTotal,
                    source = WatchCalorieSource.TOTAL_RECORD,
                    fromWatch = true,
                )

                else -> SessionCalorieResolution(
                    selectedCalories = fallbackMetCalories,
                    activeCalories = 0,
                    totalCalories = 0,
                    source = WatchCalorieSource.MET_ESTIMATE,
                    fromWatch = false,
                )
            }
        }
    }

    /**
     * Computes exact calories inside [windowStartMs, windowEndMs] without double-counting:
     * 1. If a record matches the workout window within ±2 min, returns the newest exact record.
     * 2. Otherwise sweeps unique timeline segments across [windowStartMs, windowEndMs], picking
     *    the most granular (shortest-duration) covering interval per segment and linearly
     *    prorating any record that extends outside the workout bounds.
     */
    internal fun computeWindowCalories(
        intervals: List<CalorieInterval>,
        windowStartMs: Long,
        windowEndMs: Long,
    ): Int {
        if (windowEndMs <= windowStartMs) return 0
        val overlapping = intervals.filter {
            it.kcal > 0.0 &&
                it.endMs > it.startMs &&
                it.endMs > windowStartMs &&
                it.startMs < windowEndMs
        }
        if (overlapping.isEmpty()) return 0

        val hasFinerSlice = overlapping.any { interval ->
            interval.durationMs + EXACT_MATCH_TOLERANCE_MS < (windowEndMs - windowStartMs)
        }
        if (!hasFinerSlice) {
            val exactMatches = overlapping.filter {
                abs(it.startMs - windowStartMs) <= EXACT_MATCH_TOLERANCE_MS &&
                    abs(it.endMs - windowEndMs) <= EXACT_MATCH_TOLERANCE_MS
            }
            if (exactMatches.isNotEmpty()) {
                val bestExact = exactMatches.maxWithOrNull(
                    compareBy<CalorieInterval> { it.lastModifiedMs }
                        .thenBy { -abs(it.startMs - windowStartMs) - abs(it.endMs - windowEndMs) }
                )
                if (bestExact != null) return bestExact.kcal.roundToInt()
            }
        }

        val boundaries = sortedSetOf<Long>()
        boundaries.add(windowStartMs)
        boundaries.add(windowEndMs)
        overlapping.forEach { interval ->
            boundaries.add(interval.startMs.coerceIn(windowStartMs, windowEndMs))
            boundaries.add(interval.endMs.coerceIn(windowStartMs, windowEndMs))
        }

        val sortedPoints = boundaries.toList()
        var totalKcal = 0.0
        for (i in 0 until sortedPoints.lastIndex) {
            val segStart = sortedPoints[i]
            val segEnd = sortedPoints[i + 1]
            if (segEnd <= segStart) continue

            val covering = overlapping
                .filter { it.startMs <= segStart && it.endMs >= segEnd }
                .minWithOrNull(
                    compareBy<CalorieInterval> { it.durationMs }
                        .thenByDescending { it.lastModifiedMs }
                ) ?: continue

            val fraction = (segEnd - segStart).toDouble() / covering.durationMs.toDouble()
            totalKcal += covering.kcal * fraction
        }

        return totalKcal.roundToInt()
    }

    private suspend fun readTotalCaloriesForSession(
        client: HealthConnectClient,
        startTime: Instant,
        endTime: Instant,
        sessionOrigin: DataOrigin,
    ): Int {
        val windowStartMs = startTime.toEpochMilli()
        val windowEndMs = endTime.toEpochMilli()

        // 1. Prefer raw records scoped strictly to the workout's own origin (no cross-app pollution)
        val originRecords = readTotalIntervals(client, startTime, endTime, setOf(sessionOrigin))
        val originProrated = computeWindowCalories(originRecords, windowStartMs, windowEndMs)
        if (originProrated > 0) return originProrated

        // 2. Fallback to origin-filtered aggregate in case Health Connect exposes only aggregate data
        val originAggregate = runCatching {
            val result = client.aggregate(
                AggregateRequest(
                    metrics = setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                    dataOriginFilter = setOf(sessionOrigin),
                )
            )
            result[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories?.roundToInt() ?: 0
        }.getOrDefault(0)
        if (originAggregate > 0) return originAggregate

        // 3. Last-resort unfiltered read if another companion app wrote calories for the session
        val anyRecords = readTotalIntervals(client, startTime, endTime, emptySet())
        val anyProrated = computeWindowCalories(anyRecords, windowStartMs, windowEndMs)
        if (anyProrated > 0) return anyProrated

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

    private suspend fun readActiveCaloriesForSession(
        client: HealthConnectClient,
        startTime: Instant,
        endTime: Instant,
        sessionOrigin: DataOrigin,
    ): Int {
        val windowStartMs = startTime.toEpochMilli()
        val windowEndMs = endTime.toEpochMilli()

        val originRecords = readActiveIntervals(client, startTime, endTime, setOf(sessionOrigin))
        val originProrated = computeWindowCalories(originRecords, windowStartMs, windowEndMs)
        if (originProrated > 0) return originProrated

        val originAggregate = runCatching {
            val result = client.aggregate(
                AggregateRequest(
                    metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                    dataOriginFilter = setOf(sessionOrigin),
                )
            )
            result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories?.roundToInt() ?: 0
        }.getOrDefault(0)
        if (originAggregate > 0) return originAggregate

        val anyRecords = readActiveIntervals(client, startTime, endTime, emptySet())
        val anyProrated = computeWindowCalories(anyRecords, windowStartMs, windowEndMs)
        if (anyProrated > 0) return anyProrated

        return runCatching {
            val result = client.aggregate(
                AggregateRequest(
                    metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                )
            )
            result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories?.roundToInt() ?: 0
        }.getOrDefault(0)
    }

    private suspend fun readTotalIntervals(
        client: HealthConnectClient,
        startTime: Instant,
        endTime: Instant,
        origins: Set<DataOrigin>,
    ): List<CalorieInterval> = runCatching {
        val response = client.readRecords(
            ReadRecordsRequest(
                recordType = TotalCaloriesBurnedRecord::class,
                timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                dataOriginFilter = origins,
            )
        )
        response.records.map {
            CalorieInterval(
                startMs = it.startTime.toEpochMilli(),
                endMs = it.endTime.toEpochMilli(),
                kcal = it.energy.inKilocalories,
                lastModifiedMs = it.metadata.lastModifiedTime.toEpochMilli(),
            )
        }
    }.getOrDefault(emptyList())

    private suspend fun readActiveIntervals(
        client: HealthConnectClient,
        startTime: Instant,
        endTime: Instant,
        origins: Set<DataOrigin>,
    ): List<CalorieInterval> = runCatching {
        val response = client.readRecords(
            ReadRecordsRequest(
                recordType = ActiveCaloriesBurnedRecord::class,
                timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                dataOriginFilter = origins,
            )
        )
        response.records.map {
            CalorieInterval(
                startMs = it.startTime.toEpochMilli(),
                endMs = it.endTime.toEpochMilli(),
                kcal = it.energy.inKilocalories,
                lastModifiedMs = it.metadata.lastModifiedTime.toEpochMilli(),
            )
        }
    }.getOrDefault(emptyList())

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
