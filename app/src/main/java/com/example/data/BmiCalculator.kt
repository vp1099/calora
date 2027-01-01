package com.example.data

import kotlin.math.pow
import kotlin.math.roundToInt

enum class BmiCategory(val label: String, val isHealthy: Boolean) {
    UNDERWEIGHT("Underweight", false),
    HEALTHY("Healthy", true),
    OVERWEIGHT("Overweight", false),
    OBESE("Obese", false),
}

enum class BmiGuideline(
    val displayName: String,
    val healthyMin: Double,
    val healthyMax: Double,
    val overweightMax: Double,
) {
    WHO_GLOBAL(
        displayName = "WHO Global Standard",
        healthyMin = 18.5,
        healthyMax = 24.9,
        overweightMax = 29.9,
    ),
    ASIAN_PACIFIC(
        displayName = "WHO Asian / Indian Guideline",
        healthyMin = 18.5,
        healthyMax = 22.9,
        overweightMax = 24.9,
    ),
}

data class BmiAssessment(
    val bmi: Double,
    val category: BmiCategory,
    val guideline: BmiGuideline,
    val country: String,
    val age: Int,
    val heightCm: Double,
    val weightKg: Double,
    val healthyWeightMinKg: Double,
    val healthyWeightMaxKg: Double,
    val weightDeltaKg: Double, // negative = kg below healthy range, positive = kg above healthy range, 0 = within range
    val ageNote: String?,
    val verdictTitle: String,
    val suggestion: String,
)

object BmiCalculator {

    val COMMON_COUNTRIES = listOf(
        "India",
        "United States",
        "United Kingdom",
        "Canada",
        "Australia",
        "Singapore",
        "Japan",
        "South Korea",
        "China",
        "Germany",
        "France",
        "United Arab Emirates",
        "Malaysia",
        "Indonesia",
        "Philippines",
        "Thailand",
        "Vietnam",
        "Pakistan",
        "Bangladesh",
        "Sri Lanka",
        "Nepal",
        "Brazil",
        "Mexico",
        "South Africa",
        "New Zealand",
        "Netherlands",
        "Spain",
        "Italy",
        "Saudi Arabia",
        "Other",
    )

    private val ASIAN_CUTOFF_COUNTRIES = setOf(
        "india", "china", "japan", "south korea", "korea", "singapore", "malaysia",
        "thailand", "indonesia", "philippines", "vietnam", "pakistan", "bangladesh",
        "sri lanka", "nepal", "myanmar", "cambodia", "laos", "taiwan", "hong kong",
        "bhutan", "maldives",
    )

    fun guidelineForCountry(country: String): BmiGuideline {
        val normalized = country.trim().lowercase()
        return if (ASIAN_CUTOFF_COUNTRIES.any { normalized == it || normalized.contains(it) }) {
            BmiGuideline.ASIAN_PACIFIC
        } else {
            BmiGuideline.WHO_GLOBAL
        }
    }

    fun calculate(
        weightKg: Double,
        heightCm: Double,
        age: Int,
        country: String,
        dailyCalorieGoal: Int = 2000,
    ): BmiAssessment? {
        if (weightKg !in 20.0..350.0 || heightCm !in 50.0..260.0 || age !in 5..120) {
            return null
        }

        val heightM = heightCm / 100.0
        val rawBmi = weightKg / heightM.pow(2.0)
        val roundedBmi = (rawBmi * 10.0).roundToInt() / 10.0
        val guideline = guidelineForCountry(country)

        val category = when {
            roundedBmi < guideline.healthyMin -> BmiCategory.UNDERWEIGHT
            roundedBmi <= guideline.healthyMax -> BmiCategory.HEALTHY
            roundedBmi <= guideline.overweightMax -> BmiCategory.OVERWEIGHT
            else -> BmiCategory.OBESE
        }

        val minHealthyWeight = ((guideline.healthyMin * heightM.pow(2.0)) * 10.0).roundToInt() / 10.0
        val maxHealthyWeight = ((guideline.healthyMax * heightM.pow(2.0)) * 10.0).roundToInt() / 10.0

        val weightDelta = when {
            weightKg < minHealthyWeight -> ((weightKg - minHealthyWeight) * 10.0).roundToInt() / 10.0
            weightKg > maxHealthyWeight -> ((weightKg - maxHealthyWeight) * 10.0).roundToInt() / 10.0
            else -> 0.0
        }

        val ageNote = when {
            age < 20 -> "Under age 20, doctors typically interpret BMI using age- and sex-specific growth percentiles rather than adult cutoffs."
            age >= 65 -> "For adults 65+, a slightly higher BMI can help preserve muscle and bone health—discuss your ideal range with your doctor."
            else -> null
        }

        val verdictTitle = when (category) {
            BmiCategory.UNDERWEIGHT -> "Below your healthy range"
            BmiCategory.HEALTHY -> "You are in a healthy range"
            BmiCategory.OVERWEIGHT -> "Above your healthy range"
            BmiCategory.OBESE -> "Well above your healthy range"
        }

        val absDelta = kotlin.math.abs(weightDelta)
        val formattedDelta = if (absDelta % 1.0 == 0.0) "${absDelta.toInt()}" else String.format("%.1f", absDelta)
        val suggestion = when (category) {
            BmiCategory.UNDERWEIGHT ->
                "Aim to gain about $formattedDelta kg gradually with a modest +300 to +500 kcal daily surplus (around ${dailyCalorieGoal + 350} kcal net if maintaining). Focus on nutrient-dense meals—eggs, nuts, dairy, legumes, rice—and 2–3 strength training sessions per week."

            BmiCategory.HEALTHY ->
                "Great work—keep your net calories near your maintenance target (~$dailyCalorieGoal kcal/day), prioritize protein and whole foods, and aim for 150 minutes of weekly activity to preserve muscle and energy."

            BmiCategory.OVERWEIGHT ->
                "A steady reduction of about $formattedDelta kg puts you inside your healthy range. Target a gentle 300–500 kcal daily net deficit through high-protein, high-fiber meals and 30–45 min brisk walks, cycling, or strength training 4–5 days a week."

            BmiCategory.OBESE ->
                "Gradually losing about $formattedDelta kg will bring you to your healthy range. Focus on sustainable steps first: a consistent 400–500 kcal daily net deficit, whole foods, daily 30-minute walking, and tracking progress weekly. Consider checking in with a doctor or registered dietitian for a personalized plan."
        }

        return BmiAssessment(
            bmi = roundedBmi,
            category = category,
            guideline = guideline,
            country = country.trim(),
            age = age,
            heightCm = heightCm,
            weightKg = weightKg,
            healthyWeightMinKg = minHealthyWeight,
            healthyWeightMaxKg = maxHealthyWeight,
            weightDeltaKg = weightDelta,
            ageNote = ageNote,
            verdictTitle = verdictTitle,
            suggestion = suggestion,
        )
    }

    fun feetInchesToCm(feet: Int, inches: Int): Double =
        ((feet * 12 + inches) * 2.54 * 10.0).roundToInt() / 10.0

    fun cmToFeetInches(cm: Double): Pair<Int, Int> {
        val totalInches = (cm / 2.54).roundToInt().coerceAtLeast(0)
        return (totalInches / 12) to (totalInches % 12)
    }
}
