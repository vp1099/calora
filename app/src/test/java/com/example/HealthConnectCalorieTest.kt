package com.example

import com.example.data.CalorieInterval
import com.example.data.HealthConnectSyncManager
import com.example.data.StepInterval
import com.example.data.TimeWindow
import com.example.data.WatchCalorieMode
import com.example.data.WatchCalorieSource
import com.example.data.WorkoutEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthConnectCalorieTest {

    private val minMs = 60_000L

    @Test
    fun exactSessionMatchPrefersNewestDuplicate() {
        val start = 1_000_000L
        val end = start + 30 * minMs
        val intervals = listOf(
            CalorieInterval(start, end, kcal = 210.0, lastModifiedMs = 100L),
            CalorieInterval(start + 15_000L, end - 10_000L, kcal = 248.0, lastModifiedMs = 500L),
        )
        assertEquals(248, HealthConnectSyncManager.computeWindowCalories(intervals, start, end))
    }

    @Test
    fun partialOverlapIsProratedLinearly() {
        val windowStart = 1_000_000L
        val windowEnd = windowStart + 30 * minMs
        val intervals = listOf(
            CalorieInterval(windowStart, windowStart + 60 * minMs, kcal = 400.0),
        )
        assertEquals(200, HealthConnectSyncManager.computeWindowCalories(intervals, windowStart, windowEnd))
    }

    @Test
    fun granularRecordsOverrideWiderSummaryWithoutDoubleCounting() {
        val windowStart = 1_000_000L
        val windowEnd = windowStart + 30 * minMs
        val intervals = listOf(
            CalorieInterval(windowStart - 15 * minMs, windowEnd + 15 * minMs, kcal = 600.0),
            CalorieInterval(windowStart, windowStart + 15 * minMs, kcal = 140.0),
            CalorieInterval(windowStart + 15 * minMs, windowEnd, kcal = 150.0),
        )
        assertEquals(290, HealthConnectSyncManager.computeWindowCalories(intervals, windowStart, windowEnd))
    }

    @Test
    fun totalModePrefersWatchTotalRecord() {
        val resolved = HealthConnectSyncManager.resolveSessionCalories(
            totalCalories = 320,
            activeCalories = 250,
            durationMinutes = 40,
            dailyBmrCalories = 1800,
            calorieMode = WatchCalorieMode.TOTAL,
            fallbackMetCalories = 290,
        )
        assertEquals(320, resolved.selectedCalories)
        assertEquals(WatchCalorieSource.TOTAL_RECORD, resolved.source)
        assertTrue(resolved.fromWatch)
    }

    @Test
    fun activeModeUsesActiveOrSubtractsBmrWhenFitbitOmitsActive() {
        val directActive = HealthConnectSyncManager.resolveSessionCalories(
            totalCalories = 320,
            activeCalories = 250,
            durationMinutes = 40,
            dailyBmrCalories = 1800,
            calorieMode = WatchCalorieMode.ACTIVE,
            fallbackMetCalories = 290,
        )
        assertEquals(250, directActive.selectedCalories)
        assertEquals(WatchCalorieSource.ACTIVE_RECORD, directActive.source)

        val derivedActive = HealthConnectSyncManager.resolveSessionCalories(
            totalCalories = 320,
            activeCalories = 0,
            durationMinutes = 40,
            dailyBmrCalories = 1800,
            calorieMode = WatchCalorieMode.ACTIVE,
            fallbackMetCalories = 290,
        )
        assertEquals(270, derivedActive.selectedCalories)
        assertEquals(WatchCalorieSource.TOTAL_MINUS_BMR, derivedActive.source)
        assertTrue(derivedActive.fromWatch)
    }

    @Test
    fun zeroWatchCaloriesFallsBackToMetEstimate() {
        val resolved = HealthConnectSyncManager.resolveSessionCalories(
            totalCalories = 0,
            activeCalories = 0,
            durationMinutes = 30,
            dailyBmrCalories = 1800,
            calorieMode = WatchCalorieMode.TOTAL,
            fallbackMetCalories = 225,
        )
        assertEquals(225, resolved.selectedCalories)
        assertEquals(WatchCalorieSource.MET_ESTIMATE, resolved.source)
        assertFalse(resolved.fromWatch)
    }

    @Test
    fun existingWorkoutMatchFindsLegacyAndTaggedNotes() {
        val legacy = WorkoutEntry(
            id = "w1",
            dateKey = "2027-01-01",
            workoutType = "Running",
            durationMinutes = 30,
            caloriesBurned = 450,
            notes = "Synced from Pixel Watch (Fitbit) · 7:05 AM",
        )
        val matched = HealthConnectSyncManager.findMatchingExistingWorkout(
            existingWorkouts = listOf(legacy),
            dateKey = "2027-01-01",
            typeLabel = "Running",
            durationMinutes = 30,
            startTimeLabel = "7:05 AM",
        )
        assertNotNull(matched)
        assertEquals("w1", matched?.id)
    }

    @Test
    fun extraDayStepsExcludesMergedOverlappingWorkoutWindows() {
        val dayStart = 0L
        val dayEnd = 120 * minMs
        val stepIntervals = listOf(
            // 0–30 min: 1,000 casual steps
            StepInterval(0L, 30 * minMs, count = 1_000L),
            // 30–60 min: 3,000 run steps (covered by workout)
            StepInterval(30 * minMs, 60 * minMs, count = 3_000L),
            // 60–120 min: 2,000 steps; workout overlaps 50–70 min (10 min of 60 = ~333 steps)
            StepInterval(60 * minMs, 120 * minMs, count = 2_000L),
        )
        val workouts = listOf(
            TimeWindow(30 * minMs, 60 * minMs),
            TimeWindow(50 * minMs, 70 * minMs), // overlaps first workout
        )
        val breakdown = HealthConnectSyncManager.computeExtraDaySteps(
            dayIntervals = stepIntervals,
            dayStartMs = dayStart,
            dayEndMs = dayEnd,
            workoutWindows = workouts,
        )
        assertEquals(6_000L, breakdown.totalSteps)
        assertEquals(3_333L, breakdown.workoutSteps)
        assertEquals(2_667L, breakdown.extraSteps)
    }

    @Test
    fun extraStepCaloriesScaleWithWeightAndHeight() {
        // 70 kg, 170 cm -> stride = 0.7038 m -> 5,000 steps = 3.519 km -> 0.72 * 70 * 3.519 ≈ 177 kcal
        val kcal = HealthConnectSyncManager.estimateExtraStepCalories(
            extraSteps = 5_000L,
            weightKg = 70.0,
            heightCm = 170.0,
        )
        assertEquals(177, kcal)
        assertEquals(50, HealthConnectSyncManager.estimateExtraStepDurationMinutes(5_000L))
    }

    @Test
    fun nestedStepIntervalsDoNotDoubleCount() {
        val start = 0L
        val end = 60 * minMs
        val intervals = listOf(
            StepInterval(start, end, count = 4_000L), // coarse hourly block
            StepInterval(start, 30 * minMs, count = 2_200L),
            StepInterval(30 * minMs, end, count = 1_600L),
        )
        assertEquals(3_800L, HealthConnectSyncManager.computeWindowSteps(intervals, start, end))
    }
}
