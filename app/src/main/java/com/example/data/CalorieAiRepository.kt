package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "CalorieAiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class CalorieAiRepository {

    private val foodResponseSchema = Schema.obj(
        properties = mapOf(
            "items" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Clean short name of the food item"),
                        "servingDescription" to Schema.string(description = "Estimated portion size such as 1 cup, 2 eggs, or 200g"),
                        "calories" to Schema.integer(description = "Estimated calories (kcal) as a non-negative integer"),
                        "proteinGrams" to Schema.integer(description = "Estimated protein in grams"),
                        "carbsGrams" to Schema.integer(description = "Estimated total carbohydrates in grams"),
                        "fatGrams" to Schema.integer(description = "Estimated fat in grams"),
                        "suggestedMealType" to Schema.enumeration(
                            values = listOf("BREAKFAST", "LUNCH", "DINNER", "SNACK", "DRINK"),
                            description = "Best matching meal or beverage category (use DRINK for beverages, coffee, tea, juice, smoothies, shakes, soda, milk, alcohol, etc.)",
                        ),
                    ),
                ),
                description = "Individual food items identified from the user's description",
            ),
        ),
    )

    private val workoutResponseSchema = Schema.obj(
        properties = mapOf(
            "workoutType" to Schema.string(description = "Normalized concise workout type name"),
            "caloriesBurned" to Schema.integer(description = "Estimated active calories burned in kcal"),
            "summaryNote" to Schema.string(description = "Short 1-sentence note explaining the burn estimate"),
        ),
    )

    private val labelScanSchema = Schema.obj(
        properties = mapOf(
            "productName" to Schema.string(description = "Product or food name shown on the wrapper or packet"),
            "servingSizeGrams" to Schema.double(description = "Serving size in grams if shown, otherwise 100"),
            "basisNote" to Schema.string(description = "Short note e.g. 'Values read per 100g' or 'Converted from 30g serving'"),
            "caloriesPer100g" to Schema.double(description = "Calories (kcal) normalized per 100g"),
            "proteinPer100g" to Schema.double(description = "Protein (g) normalized per 100g"),
            "carbsPer100g" to Schema.double(description = "Total carbohydrates (g) normalized per 100g"),
            "fatPer100g" to Schema.double(description = "Total fat (g) normalized per 100g"),
            "fiberPer100g" to Schema.double(description = "Dietary fiber (g) normalized per 100g if listed, else 0"),
            "sugarPer100g" to Schema.double(description = "Total sugars (g) normalized per 100g if listed, else 0"),
            "sodiumMgPer100g" to Schema.double(description = "Sodium (mg) normalized per 100g if listed, else 0"),
            "ingredientsSummary" to Schema.string(description = "Concise summary of visible ingredients list, or empty if not visible"),
            "notes" to Schema.string(description = "Short note about any unreadable fields, added sugars, or conversion"),
            "suggestedMealType" to Schema.enumeration(
                values = listOf("BREAKFAST", "LUNCH", "DINNER", "SNACK", "DRINK"),
                description = "Best matching meal or beverage category (use DRINK for bottled/carton/canned drinks and beverages)",
            ),
        ),
        optionalProperties = listOf("fiberPer100g", "sugarPer100g", "sodiumMgPer100g", "ingredientsSummary", "notes"),
    )

    private val plateScanSchema = Schema.obj(
        properties = mapOf(
            "mealSummary" to Schema.string(description = "Short 2-5 word summary of the photographed meal or plate"),
            "portionNote" to Schema.string(description = "Brief note explaining how portion sizes were visually estimated"),
            "items" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Clear name of each visible food item"),
                        "servingDescription" to Schema.string(description = "Visual portion estimate e.g. '1 medium bowl (~220g)' or '2 rotis (~80g)'"),
                        "estimatedGrams" to Schema.integer(description = "Estimated weight in grams as a positive integer"),
                        "calories" to Schema.integer(description = "Estimated calories (kcal) for this visible portion"),
                        "proteinGrams" to Schema.integer(description = "Estimated protein in grams"),
                        "carbsGrams" to Schema.integer(description = "Estimated total carbs in grams"),
                        "fatGrams" to Schema.integer(description = "Estimated fat in grams"),
                        "confidenceNote" to Schema.string(description = "Short note e.g. 'clear portion', 'oil/ghee estimated'"),
                        "suggestedMealType" to Schema.enumeration(
                            values = listOf("BREAKFAST", "LUNCH", "DINNER", "SNACK", "DRINK"),
                            description = "Best matching meal or beverage category (use DRINK for beverages and liquid items)",
                        ),
                    ),
                ),
                description = "Every distinct food item visible on the plate, bowl, or table",
            ),
        ),
        optionalProperties = listOf("portionNote"),
    )

    private fun foodConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = foodResponseSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun workoutConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = workoutResponseSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun labelScanConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = labelScanSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun plateScanConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = plateScanSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val foodSystemInstruction = content {
        text(
            "You are a precise registered nutritionist calculator. Given any natural-language food or beverage description " +
                "(single food, drink, coffee, smoothie, branded item, home-cooked dish, regional cuisine, or multi-item meal), split it into " +
                "clear individual items with realistic portion sizes, calories (kcal), protein (g), carbs (g), and fat (g). " +
                "Set suggestedMealType to DRINK for standalone beverages/drinks. " +
                "If quantities are omitted, assume one standard adult serving. Never omit calories for any item; " +
                "round macros and calories to realistic non-negative whole integers."
        )
    }

    private val workoutSystemInstruction = content {
        text(
            "You are an exercise physiology calculator using standard Compendium of Physical Activities MET values. " +
                "Estimate realistic active calories burned for the given workout type, duration in minutes, intensity " +
                "(LOW, MODERATE, or HIGH), and body weight in kg using kcal = MET * 3.5 * weightKg / 200 * minutes. " +
                "Return the rounded whole integer caloriesBurned and one concise sentence explaining the estimate."
        )
    }

    private val labelScanSystemInstruction = content {
        text(
            "You are a precision nutrition-label OCR and ingredients analyst. Read the food wrapper, packet, or " +
                "Nutrition Facts / Nutrition Information panel in the image carefully. " +
                "Extract energy in kcal (convert kJ to kcal by dividing by 4.184 if only kJ is listed), protein, " +
                "total carbohydrates, total fat, and if visible fiber, sugars, and sodium (mg). " +
                "CRITICAL: Always normalize ALL nutrition values to per 100g (if the label only shows per serving, " +
                "divide by servingSizeGrams and multiply by 100, and explain that in basisNote). " +
                "If the packet is in ml for a drink, treat 100ml as 100g and mention that in notes. " +
                "Also read the visible ingredients list and summarize key ingredients concisely. " +
                "If no nutrition label is visible, estimate from the front-of-pack product name and clearly note that in notes."
        )
    }

    private val plateScanSystemInstruction = content {
        text(
            "You are a registered dietitian and visual portion estimator. Inspect the food plate, bowl, tray, " +
                "or loose food items in the image. Use visual cues such as plate diameter, bowl depth, spoons, cups, " +
                "and item count to estimate realistic weight in grams, calories (kcal), protein (g), carbs (g), and fat (g) " +
                "for every distinct visible item. Be mindful of regional dishes (Indian, East Asian, Western, Middle Eastern, etc.) " +
                "and account modestly for visible oils, sauces, ghee, or dressings. Return realistic non-negative whole integers."
        )
    }

    private val primaryFoodModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = foodConfig(ThinkingLevel.LOW),
            systemInstruction = foodSystemInstruction,
        )
    }

    private val fallbackFoodModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = foodConfig(ThinkingLevel.MINIMAL),
            systemInstruction = foodSystemInstruction,
        )
    }

    private val primaryWorkoutModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = workoutConfig(ThinkingLevel.LOW),
            systemInstruction = workoutSystemInstruction,
        )
    }

    private val fallbackWorkoutModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = workoutConfig(ThinkingLevel.MINIMAL),
            systemInstruction = workoutSystemInstruction,
        )
    }

    private val primaryLabelScanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = labelScanConfig(ThinkingLevel.LOW),
            systemInstruction = labelScanSystemInstruction,
        )
    }

    private val fallbackLabelScanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = labelScanConfig(ThinkingLevel.MINIMAL),
            systemInstruction = labelScanSystemInstruction,
        )
    }

    private val primaryPlateScanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = plateScanConfig(ThinkingLevel.LOW),
            systemInstruction = plateScanSystemInstruction,
        )
    }

    private val fallbackPlateScanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = plateScanConfig(ThinkingLevel.MINIMAL),
            systemInstruction = plateScanSystemInstruction,
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun estimateFoodCalories(
        foodDescription: String,
        preferredMealType: MealType,
    ): Result<List<EstimatedFoodItem>> {
        val cleaned = foodDescription.trim()
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("Please enter a food or meal description."))
        }
        return try {
            val prompt = "Calculate calories and macros for: $cleaned. Default meal context: ${preferredMealType.name}."
            val rawJson = runWithFallback(primaryFoodModel, fallbackFoodModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("Received an empty calorie estimate. Please try again."))
            }
            val root = JSONObject(rawJson)
            val itemsArray = root.getJSONArray("items")
            val parsed = (0 until itemsArray.length()).mapNotNull { index ->
                val obj = itemsArray.optJSONObject(index) ?: return@mapNotNull null
                val name = obj.optString("name", "").trim().take(140)
                if (name.isBlank()) return@mapNotNull null
                val serving = obj.optString("servingDescription", "1 serving").trim().take(120)
                val calories = obj.optInt("calories", 0).coerceIn(0, 15000)
                val protein = obj.optInt("proteinGrams", 0).coerceIn(0, 1000)
                val carbs = obj.optInt("carbsGrams", 0).coerceIn(0, 2000)
                val fat = obj.optInt("fatGrams", 0).coerceIn(0, 1000)
                val suggested = MealType.fromRaw(obj.optString("suggestedMealType", preferredMealType.name))
                EstimatedFoodItem(
                    name = name,
                    servingDescription = serving.ifBlank { "1 serving" },
                    calories = calories,
                    proteinGrams = protein,
                    carbsGrams = carbs,
                    fatGrams = fat,
                    suggestedMealType = suggested,
                    aiEstimated = true,
                )
            }
            if (parsed.isEmpty()) {
                Result.failure(IllegalStateException("Could not identify food items. Try describing portion sizes."))
            } else {
                Result.success(parsed)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Food estimation timed out after fallback", e)
            Result.failure(IllegalStateException("Calorie calculation timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Food calorie estimation failed", e)
            Result.failure(e)
        }
    }

    suspend fun estimateWorkoutBurn(
        workoutType: String,
        durationMinutes: Int,
        intensity: WorkoutIntensity,
        weightKg: Double,
    ): Result<EstimatedWorkoutBurn> {
        val cleanedType = workoutType.trim()
        if (cleanedType.isBlank()) {
            return Result.failure(IllegalArgumentException("Please enter your workout type."))
        }
        val clampedDuration = durationMinutes.coerceIn(1, 720)
        val clampedWeight = weightKg.coerceIn(20.0, 350.0)
        return try {
            val prompt = "Workout: $cleanedType, Duration: $clampedDuration minutes, " +
                "Intensity: ${intensity.name}, Body weight: $clampedWeight kg."
            val rawJson = runWithFallback(primaryWorkoutModel, fallbackWorkoutModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("Received an empty workout estimate. Please try again."))
            }
            val root = JSONObject(rawJson)
            val resolvedType = root.optString("workoutType", cleanedType).trim().take(100).ifBlank { cleanedType }
            val burned = root.optInt("caloriesBurned", 0).coerceIn(0, 10000)
            val note = root.optString("summaryNote", "").trim().take(240)
            Result.success(
                EstimatedWorkoutBurn(
                    workoutType = resolvedType,
                    durationMinutes = clampedDuration,
                    intensity = intensity,
                    caloriesBurned = burned,
                    summaryNote = note,
                    aiEstimated = true,
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Workout estimation timed out after fallback", e)
            Result.failure(IllegalStateException("Workout calculation timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Workout burn estimation failed", e)
            Result.failure(e)
        }
    }

    suspend fun scanNutritionLabel(
        bitmap: Bitmap,
        preferredMealType: MealType,
    ): Result<ScannedLabelResult> {
        return try {
            val prompt = content {
                image(bitmap)
                text(
                    "Read the product name, ingredients, serving size in grams, and nutrition table from this " +
                        "food wrapper/packet. Normalize all macros and calories to per 100g. " +
                        "Default meal context: ${preferredMealType.name}."
                )
            }
            val rawJson = runWithFallback(primaryLabelScanModel, fallbackLabelScanModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("Could not read the nutrition label. Try taking a sharper, closer photo."))
            }
            val root = JSONObject(rawJson)
            val productName = root.optString("productName", "Packaged Food").trim().take(120).ifBlank { "Packaged Food" }
            val servingSize = root.optDouble("servingSizeGrams", 100.0).takeIf { !it.isNaN() && it > 0 }?.coerceIn(1.0, 2000.0) ?: 100.0
            val basisNote = root.optString("basisNote", "Values per 100g").trim().take(140)
            val cal100 = root.optDouble("caloriesPer100g", 0.0).takeIf { !it.isNaN() }?.coerceIn(0.0, 1000.0) ?: 0.0
            val protein100 = root.optDouble("proteinPer100g", 0.0).takeIf { !it.isNaN() }?.coerceIn(0.0, 100.0) ?: 0.0
            val carbs100 = root.optDouble("carbsPer100g", 0.0).takeIf { !it.isNaN() }?.coerceIn(0.0, 100.0) ?: 0.0
            val fat100 = root.optDouble("fatPer100g", 0.0).takeIf { !it.isNaN() }?.coerceIn(0.0, 100.0) ?: 0.0
            val fiber100 = root.optDouble("fiberPer100g", 0.0).takeIf { !it.isNaN() }?.coerceIn(0.0, 100.0) ?: 0.0
            val sugar100 = root.optDouble("sugarPer100g", 0.0).takeIf { !it.isNaN() }?.coerceIn(0.0, 100.0) ?: 0.0
            val sodium100 = root.optDouble("sodiumMgPer100g", 0.0).takeIf { !it.isNaN() }?.coerceIn(0.0, 50000.0) ?: 0.0
            val ingredients = root.optString("ingredientsSummary", "").trim().take(400)
            val notes = root.optString("notes", "").trim().take(240)
            val suggested = MealType.fromRaw(root.optString("suggestedMealType", preferredMealType.name))

            Result.success(
                ScannedLabelResult(
                    productName = productName,
                    servingSizeGrams = servingSize,
                    basisNote = basisNote.ifBlank { "Values per 100g" },
                    caloriesPer100g = cal100,
                    proteinPer100g = protein100,
                    carbsPer100g = carbs100,
                    fatPer100g = fat100,
                    fiberPer100g = fiber100,
                    sugarPer100g = sugar100,
                    sodiumMgPer100g = sodium100,
                    ingredientsSummary = ingredients,
                    notes = notes,
                    suggestedMealType = suggested,
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Label scan timed out after fallback", e)
            Result.failure(IllegalStateException("Label scan timed out. Please try again with a clearer photo."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Nutrition label scan failed", e)
            Result.failure(e)
        }
    }

    suspend fun scanFoodPlate(
        bitmap: Bitmap,
        preferredMealType: MealType,
        contextHint: String = "",
    ): Result<ScannedPlateResult> {
        return try {
            val hintClean = contextHint.trim()
            val promptText = buildString {
                append("Identify every food item visible on this plate, bowl, or surface. ")
                append("Estimate portion size, weight in grams, calories (kcal), protein, carbs, and fat for each item. ")
                append("Default meal context: ${preferredMealType.name}.")
                if (hintClean.isNotEmpty()) {
                    append(" User hint about size/quantity: $hintClean.")
                }
            }
            val prompt = content {
                image(bitmap)
                text(promptText)
            }
            val rawJson = runWithFallback(primaryPlateScanModel, fallbackPlateScanModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("Could not analyze this meal photo. Please try a clearer angle."))
            }
            val root = JSONObject(rawJson)
            val mealSummary = root.optString("mealSummary", "Scanned meal").trim().take(120).ifBlank { "Scanned meal" }
            val portionNote = root.optString("portionNote", "").trim().take(240)
            val itemsArray = root.getJSONArray("items")
            val parsed = (0 until itemsArray.length()).mapNotNull { index ->
                val obj = itemsArray.optJSONObject(index) ?: return@mapNotNull null
                val name = obj.optString("name", "").trim().take(140)
                if (name.isBlank()) return@mapNotNull null
                val serving = obj.optString("servingDescription", "1 serving").trim().take(120)
                val grams = obj.optInt("estimatedGrams", 100).coerceIn(1, 5000)
                val calories = obj.optInt("calories", 0).coerceIn(0, 15000)
                val protein = obj.optInt("proteinGrams", 0).coerceIn(0, 1000)
                val carbs = obj.optInt("carbsGrams", 0).coerceIn(0, 2000)
                val fat = obj.optInt("fatGrams", 0).coerceIn(0, 1000)
                val confidence = obj.optString("confidenceNote", "").trim().take(100)
                val suggested = MealType.fromRaw(obj.optString("suggestedMealType", preferredMealType.name))
                ScannedPlateItem(
                    name = name,
                    servingDescription = serving.ifBlank { "~${grams}g" },
                    estimatedGrams = grams,
                    calories = calories,
                    proteinGrams = protein,
                    carbsGrams = carbs,
                    fatGrams = fat,
                    confidenceNote = confidence,
                    suggestedMealType = suggested,
                )
            }
            if (parsed.isEmpty()) {
                Result.failure(IllegalStateException("No food items detected in this photo. Try moving closer with better lighting."))
            } else {
                Result.success(
                    ScannedPlateResult(
                        mealSummary = mealSummary,
                        items = parsed,
                        portionNote = portionNote,
                    )
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Plate scan timed out after fallback", e)
            Result.failure(IllegalStateException("Meal scan timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Food plate scan failed", e)
            Result.failure(e)
        }
    }
}
