package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class MealType(val label: String) {
    BREAKFAST("Breakfast"),
    LUNCH("Lunch"),
    DINNER("Dinner"),
    SNACK("Snack"),
    DRINK("Beverage / Drink");

    companion object {
        fun fromRaw(raw: String?): MealType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SNACK
    }
}

enum class WorkoutIntensity(val label: String) {
    LOW("Low"),
    MODERATE("Moderate"),
    HIGH("High");

    companion object {
        fun fromRaw(raw: String?): WorkoutIntensity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MODERATE
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dailyCalorieGoal: Int = 2000,
    val weightKg: Double = 70.0,
    val age: Int = 0,
    val heightCm: Double = 0.0,
    val country: String = "",
    val sex: String = "",
    val activityLevel: String = ActivityLevel.SEDENTARY.name,
    val weightToLoseKg: Double = 0.0,
    val weeklyLossPaceKg: Double = 0.5,
    val displayName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val sexEnum: BiologicalSex?
        get() = BiologicalSex.fromRaw(sex)

    val activityLevelEnum: ActivityLevel
        get() = ActivityLevel.fromRaw(activityLevel)

    val hasCompleteBodyMetrics: Boolean
        get() = age in 5..120 &&
            heightCm in 50.0..260.0 &&
            weightKg in 20.0..350.0 &&
            country.isNotBlank() &&
            sexEnum != null
}

@Keep
@IgnoreExtraProperties
data class FoodEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateKey: String = "",
    val name: String = "",
    val servingDescription: String = "",
    val mealType: String = MealType.SNACK.name,
    val calories: Int = 0,
    val proteinGrams: Int = 0,
    val carbsGrams: Int = 0,
    val fatGrams: Int = 0,
    val aiEstimated: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val mealTypeEnum: MealType
        get() = MealType.fromRaw(mealType)
}

@Keep
@IgnoreExtraProperties
data class WorkoutEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateKey: String = "",
    val workoutType: String = "",
    val durationMinutes: Int = 30,
    val intensity: String = WorkoutIntensity.MODERATE.name,
    val caloriesBurned: Int = 0,
    val notes: String = "",
    val aiEstimated: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val intensityEnum: WorkoutIntensity
        get() = WorkoutIntensity.fromRaw(intensity)
}

@Keep
@IgnoreExtraProperties
data class WeightEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateKey: String = "",
    val weightKg: Double = 70.0,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

enum class WeightTrendRange(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
}

data class WeightTrendPoint(
    val key: String,
    val label: String,
    val detailLabel: String,
    val weightKg: Double,
    val entryCount: Int,
)

data class EstimatedFoodItem(
    val name: String,
    val servingDescription: String,
    val calories: Int,
    val proteinGrams: Int,
    val carbsGrams: Int,
    val fatGrams: Int,
    val suggestedMealType: MealType,
    val aiEstimated: Boolean = true,
)

data class EstimatedWorkoutBurn(
    val workoutType: String,
    val durationMinutes: Int,
    val intensity: WorkoutIntensity,
    val caloriesBurned: Int,
    val summaryNote: String,
    val aiEstimated: Boolean = true,
)

enum class ScanMode(val label: String) {
    LABEL("Packet / Label"),
    PLATE("Plate / Meal"),
}

data class ScannedLabelResult(
    val productName: String,
    val servingSizeGrams: Double,
    val basisNote: String,
    val caloriesPer100g: Double,
    val proteinPer100g: Double,
    val carbsPer100g: Double,
    val fatPer100g: Double,
    val fiberPer100g: Double = 0.0,
    val sugarPer100g: Double = 0.0,
    val sodiumMgPer100g: Double = 0.0,
    val ingredientsSummary: String = "",
    val notes: String = "",
    val suggestedMealType: MealType = MealType.SNACK,
) {
    fun toEstimatedFoodItem(
        gramsConsumed: Double,
        mealType: MealType,
        unit: String = if (mealType == MealType.DRINK) "ml" else "g",
    ): EstimatedFoodItem {
        val factor = (gramsConsumed.coerceIn(1.0, 5000.0)) / 100.0
        val cleanAmount = if (gramsConsumed % 1.0 == 0.0) {
            "${gramsConsumed.toInt()}$unit"
        } else {
            String.format(Locale.US, "%.1f%s", gramsConsumed, unit)
        }
        return EstimatedFoodItem(
            name = productName.ifBlank { if (mealType == MealType.DRINK) "Beverage" else "Packaged Food" },
            servingDescription = "$cleanAmount (label scan)",
            calories = (caloriesPer100g * factor).toInt().coerceIn(0, 15000),
            proteinGrams = (proteinPer100g * factor).toInt().coerceIn(0, 1000),
            carbsGrams = (carbsPer100g * factor).toInt().coerceIn(0, 2000),
            fatGrams = (fatPer100g * factor).toInt().coerceIn(0, 1000),
            suggestedMealType = mealType,
            aiEstimated = true,
        )
    }
}

data class ScannedPlateItem(
    val name: String,
    val servingDescription: String,
    val estimatedGrams: Int,
    val calories: Int,
    val proteinGrams: Int,
    val carbsGrams: Int,
    val fatGrams: Int,
    val confidenceNote: String,
    val suggestedMealType: MealType,
    val quantityMultiplier: Double = 1.0,
) {
    val scaledGrams: Int get() = (estimatedGrams * quantityMultiplier).toInt().coerceAtLeast(1)
    val scaledCalories: Int get() = (calories * quantityMultiplier).toInt().coerceIn(0, 15000)
    val scaledProtein: Int get() = (proteinGrams * quantityMultiplier).toInt().coerceIn(0, 1000)
    val scaledCarbs: Int get() = (carbsGrams * quantityMultiplier).toInt().coerceIn(0, 2000)
    val scaledFat: Int get() = (fatGrams * quantityMultiplier).toInt().coerceIn(0, 1000)

    fun toEstimatedFoodItem(mealType: MealType): EstimatedFoodItem {
        val qtyLabel = when {
            quantityMultiplier == 1.0 -> servingDescription
            quantityMultiplier % 1.0 == 0.0 -> "${quantityMultiplier.toInt()}× $servingDescription"
            else -> "${String.format(Locale.US, "%.1f", quantityMultiplier)}× $servingDescription"
        }
        return EstimatedFoodItem(
            name = name,
            servingDescription = qtyLabel.take(120),
            calories = scaledCalories,
            proteinGrams = scaledProtein,
            carbsGrams = scaledCarbs,
            fatGrams = scaledFat,
            suggestedMealType = mealType,
            aiEstimated = true,
        )
    }
}

data class ScannedPlateResult(
    val mealSummary: String,
    val items: List<ScannedPlateItem>,
    val portionNote: String = "",
)

enum class WatchCalorieMode(val id: String, val label: String, val shortLabel: String) {
    TOTAL("total", "Watch total", "Total"),
    ACTIVE("active", "Active only", "Active");

    companion object {
        fun fromId(id: String?): WatchCalorieMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: TOTAL
    }
}

enum class WatchCalorieSource(val label: String) {
    TOTAL_RECORD("Watch total"),
    ACTIVE_RECORD("Watch active"),
    TOTAL_MINUS_BMR("Total − BMR"),
    MET_ESTIMATE("MET estimate"),
}

data class WatchSyncResult(
    val workouts: List<SyncedWatchWorkout>,
    val extraSteps: List<SyncedWatchWorkout>,
    val hasStepsPermission: Boolean,
)

data class SyncedWatchWorkout(
    val recordId: String,
    val dateKey: String,
    val startTimeLabel: String,
    val workoutType: String,
    val durationMinutes: Int,
    val intensity: WorkoutIntensity,
    val caloriesBurned: Int,
    val caloriesFromWatch: Boolean,
    val sourceLabel: String,
    val isFromPixelWatch: Boolean,
    val alreadySynced: Boolean = false,
    val activeCalories: Int = 0,
    val totalCalories: Int = 0,
    val caloriesSource: WatchCalorieSource = if (caloriesFromWatch) WatchCalorieSource.TOTAL_RECORD else WatchCalorieSource.MET_ESTIMATE,
    val existingWorkoutId: String? = null,
    val existingCaloriesBurned: Int? = null,
    val existingAiEstimated: Boolean = false,
    val existingNotes: String = "",
    val endedRecently: Boolean = false,
    val stepsCount: Long = 0L,
    val isExtraSteps: Boolean = false,
    val totalDaySteps: Long = 0L,
    val workoutDaySteps: Long = 0L,
) {
    val hasCalorieUpdate: Boolean
        get() = alreadySynced &&
            existingWorkoutId != null &&
            existingCaloriesBurned != null &&
            existingCaloriesBurned != caloriesBurned &&
            (caloriesFromWatch || isExtraSteps)

    val hasStepsNoteUpdate: Boolean
        get() {
            if (!alreadySynced || existingWorkoutId == null || stepsCount <= 0L) return false
            val formatted = formatStepCount(stepsCount)
            return if (isExtraSteps) {
                !existingNotes.startsWith("$formatted extra steps", ignoreCase = true)
            } else {
                !existingNotes.startsWith("$formatted steps", ignoreCase = true) &&
                    !existingNotes.contains("· $formatted steps", ignoreCase = true)
            }
        }

    val hasUpdate: Boolean
        get() = hasCalorieUpdate || hasStepsNoteUpdate

    val syncNotes: String
        get() = if (isExtraSteps) {
            val extraText = formatStepCount(stepsCount)
            val totalText = formatStepCount(totalDaySteps)
            val workoutText = formatStepCount(workoutDaySteps)
            if (workoutDaySteps > 0L) {
                "$extraText extra steps · $totalText total − $workoutText workout · $sourceLabel"
            } else {
                "$extraText extra steps · Non-workout · $sourceLabel"
            }.take(240)
        } else {
            buildString {
                if (stepsCount > 0L) append("${formatStepCount(stepsCount)} steps · ")
                append("Synced from $sourceLabel · $startTimeLabel · ${caloriesSource.label}")
            }.take(240)
        }

    companion object {
        const val EXTRA_STEPS_WORKOUT_TYPE = "Extra Daily Steps"

        fun formatStepCount(steps: Long): String =
            String.format(Locale.US, "%,d", steps.coerceAtLeast(0L))
    }
}

data class DailySummary(
    val dateKey: String,
    val foodEntries: List<FoodEntry>,
    val workouts: List<WorkoutEntry>,
    val totalIntake: Int,
    val totalBurned: Int,
    val netCalories: Int,
    val totalProtein: Int,
    val totalCarbs: Int,
    val totalFat: Int,
    val totalWorkoutMinutes: Int,
    val goalCalories: Int,
) {
    val remainingCalories: Int get() = goalCalories - netCalories
    val isOverGoal: Boolean get() = netCalories > goalCalories
    val hasActivity: Boolean get() = foodEntries.isNotEmpty() || workouts.isNotEmpty()
}

object DateKeys {
    private val keyFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }
    private val shortLabelFormat = ThreadLocal.withInitial {
        SimpleDateFormat("EEE", Locale.getDefault())
    }
    private val dayNumFormat = ThreadLocal.withInitial {
        SimpleDateFormat("d", Locale.getDefault())
    }
    private val readableFormat = ThreadLocal.withInitial {
        SimpleDateFormat("EEE, MMM d", Locale.getDefault())
    }
    private val fullReadableFormat = ThreadLocal.withInitial {
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
    }

    fun todayKey(): String = keyFormat.get()!!.format(Date())

    fun parseKey(dateKey: String): Date? = runCatching {
        keyFormat.get()!!.parse(dateKey)
    }.getOrNull()

    fun addDays(dateKey: String, days: Int): String {
        val cal = Calendar.getInstance()
        cal.time = parseKey(dateKey) ?: Date()
        cal.add(Calendar.DAY_OF_YEAR, days)
        return keyFormat.get()!!.format(cal.time)
    }

    fun recentKeys(count: Int, endDateKey: String = todayKey()): List<String> =
        (count - 1 downTo 0).map { offset -> addDays(endDateKey, -offset) }

    fun shortDayName(dateKey: String): String {
        val date = parseKey(dateKey) ?: return dateKey
        return shortLabelFormat.get()!!.format(date)
    }

    fun dayNumber(dateKey: String): String {
        val date = parseKey(dateKey) ?: return ""
        return dayNumFormat.get()!!.format(date)
    }

    fun friendlyTitle(dateKey: String): String {
        val today = todayKey()
        return when (dateKey) {
            today -> "Today"
            addDays(today, -1) -> "Yesterday"
            addDays(today, 1) -> "Tomorrow"
            else -> parseKey(dateKey)?.let { readableFormat.get()!!.format(it) } ?: dateKey
        }
    }

    fun fullDateLabel(dateKey: String): String =
        parseKey(dateKey)?.let { fullReadableFormat.get()!!.format(it) } ?: dateKey

    fun suggestedMealForNow(): MealType {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 4..10 -> MealType.BREAKFAST
            in 11..15 -> MealType.LUNCH
            in 16..22 -> MealType.DINNER
            else -> MealType.SNACK
        }
    }
}
