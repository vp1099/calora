package com.example.data

import kotlin.math.ceil
import kotlin.math.roundToInt

enum class BiologicalSex(val label: String) {
    MALE("Male"),
    FEMALE("Female");

    companion object {
        fun fromRaw(raw: String?): BiologicalSex? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }
}

enum class ActivityLevel(
    val label: String,
    val description: String,
    val multiplier: Double,
) {
    SEDENTARY("Sedentary", "Desk job, little exercise", 1.2),
    LIGHT("Light", "Light activity 1–3 days/wk", 1.375),
    MODERATE("Moderate", "Exercise 3–5 days/wk", 1.55),
    ACTIVE("Active", "Hard training 6–7 days/wk", 1.725);

    companion object {
        fun fromRaw(raw: String?): ActivityLevel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SEDENTARY
    }
}

data class BmrAssessment(
    val sex: BiologicalSex,
    val activityLevel: ActivityLevel,
    val bmrCalories: Int,
    val tdeeCalories: Int,
    val weightKg: Double,
    val weightToLoseKg: Double,
    val targetWeightKg: Double,
    val weeklyLossPaceKg: Double,
    val requestedDailyDeficit: Int,
    val actualDailyDeficit: Int,
    val recommendedDailyTarget: Int,
    val safetyFloorApplied: Boolean,
    val estimatedWeeks: Int,
) {
    val isMaintenance: Boolean get() = weightToLoseKg <= 0.0
    val safetyFloorCalories: Int get() = if (sex == BiologicalSex.MALE) 1500 else 1200
}

object BmrCalculator {
    private const val KCAL_PER_KG = 7700.0
    val PACE_OPTIONS_KG_PER_WEEK = listOf(0.25, 0.5, 0.75, 1.0)
    val WEIGHT_LOSS_PRESETS_KG = listOf(0.0, 2.0, 5.0, 10.0)

    fun calculate(
        weightKg: Double,
        heightCm: Double,
        age: Int,
        sex: BiologicalSex,
        activityLevel: ActivityLevel = ActivityLevel.SEDENTARY,
        weightToLoseKg: Double = 0.0,
        weeklyLossPaceKg: Double = 0.5,
    ): BmrAssessment? {
        if (weightKg !in 20.0..350.0 || heightCm !in 50.0..260.0 || age !in 5..120) {
            return null
        }

        val sexOffset = if (sex == BiologicalSex.MALE) 5.0 else -161.0
        val rawBmr = (10.0 * weightKg) + (6.25 * heightCm) - (5.0 * age) + sexOffset
        val bmrCalories = rawBmr.roundToInt().coerceAtLeast(500)
        val tdeeCalories = (rawBmr * activityLevel.multiplier).roundToInt().coerceAtLeast(bmrCalories)

        val safeLossKg = weightToLoseKg.coerceIn(0.0, (weightKg - 20.0).coerceAtLeast(0.0))
        val roundedLossKg = (safeLossKg * 10.0).roundToInt() / 10.0
        val safePace = weeklyLossPaceKg.coerceIn(0.1, 1.5)
        val targetWeightKg = ((weightKg - roundedLossKg) * 10.0).roundToInt() / 10.0

        val requestedDeficit = if (roundedLossKg > 0.0) {
            ((safePace * KCAL_PER_KG) / 7.0).roundToInt()
        } else {
            0
        }

        val safetyFloor = if (sex == BiologicalSex.MALE) 1500 else 1200
        val rawTarget = tdeeCalories - requestedDeficit
        val safetyFloorApplied = roundedLossKg > 0.0 && rawTarget < safetyFloor && tdeeCalories > safetyFloor
        val recommendedTarget = when {
            roundedLossKg <= 0.0 -> tdeeCalories
            tdeeCalories <= safetyFloor -> tdeeCalories
            else -> rawTarget.coerceAtLeast(safetyFloor)
        }.coerceIn(500, 10000)

        val actualDeficit = (tdeeCalories - recommendedTarget).coerceAtLeast(0)
        val estimatedWeeks = if (roundedLossKg > 0.0 && actualDeficit > 0) {
            val totalKcal = roundedLossKg * KCAL_PER_KG
            val days = ceil(totalKcal / actualDeficit).toInt()
            ceil(days / 7.0).toInt().coerceAtLeast(1)
        } else {
            0
        }

        return BmrAssessment(
            sex = sex,
            activityLevel = activityLevel,
            bmrCalories = bmrCalories,
            tdeeCalories = tdeeCalories,
            weightKg = weightKg,
            weightToLoseKg = roundedLossKg,
            targetWeightKg = targetWeightKg,
            weeklyLossPaceKg = safePace,
            requestedDailyDeficit = requestedDeficit,
            actualDailyDeficit = actualDeficit,
            recommendedDailyTarget = recommendedTarget,
            safetyFloorApplied = safetyFloorApplied,
            estimatedWeeks = estimatedWeeks,
        )
    }
}
