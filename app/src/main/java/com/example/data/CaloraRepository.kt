package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CaloraRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireMatchingUserId(expectedUid: String): String {
        val currentUid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access your calorie history.")
        check(currentUid == expectedUid) { "Account changed; please retry." }
        return currentUid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun foodCollection(uid: String) = userDoc(uid).collection("food_entries")

    private fun workoutCollection(uid: String) = userDoc(uid).collection("workouts")

    private fun weightCollection(uid: String) = userDoc(uid).collection("weight_entries")

    fun observeUserProfile(userId: String): Flow<UserProfile?> {
        val path = "users/$userId"
        return userDoc(userId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                }
                throw error
            }
    }

    suspend fun saveUserProfile(
        userId: String,
        dailyCalorieGoal: Int,
        weightKg: Double,
        age: Int?,
        heightCm: Double?,
        country: String?,
        sex: BiologicalSex?,
        activityLevel: ActivityLevel?,
        weightToLoseKg: Double?,
        weeklyLossPaceKg: Double?,
        displayName: String,
        hasExistingProfile: Boolean,
    ): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireMatchingUserId(userId)
            val safeGoal = dailyCalorieGoal.coerceIn(500, 10000)
            val safeWeight = weightKg.coerceIn(20.0, 350.0)
            val safeName = displayName.trim().take(100)
            val safeAge = age?.takeIf { it in 5..120 }
            val safeHeight = heightCm?.takeIf { it in 50.0..260.0 }
            val safeCountry = country?.trim()?.take(80)?.takeIf { it.isNotEmpty() }
            val safeWeightToLose = weightToLoseKg?.coerceIn(0.0, 150.0)?.let {
                kotlin.math.round(it * 10.0) / 10.0
            }
            val safeWeeklyPace = weeklyLossPaceKg?.coerceIn(0.1, 1.5)?.let {
                kotlin.math.round(it * 100.0) / 100.0
            }

            fun applyOptionalFields(target: MutableMap<String, Any>) {
                if (safeName.isNotEmpty()) target["displayName"] = safeName
                if (safeAge != null) target["age"] = safeAge
                if (safeHeight != null) target["heightCm"] = safeHeight
                if (safeCountry != null) target["country"] = safeCountry
                if (sex != null) target["sex"] = sex.name
                if (activityLevel != null) target["activityLevel"] = activityLevel.name
                if (safeWeightToLose != null) target["weightToLoseKg"] = safeWeightToLose
                if (safeWeeklyPace != null) target["weeklyLossPaceKg"] = safeWeeklyPace
            }

            if (hasExistingProfile) {
                val updates = mutableMapOf<String, Any>(
                    "dailyCalorieGoal" to safeGoal,
                    "weightKg" to safeWeight,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                applyOptionalFields(updates)
                userDoc(uid).update(updates).await()
            } else {
                val existingSnapshot = userDoc(uid).get().await()
                if (existingSnapshot.exists()) {
                    val updates = mutableMapOf<String, Any>(
                        "dailyCalorieGoal" to safeGoal,
                        "weightKg" to safeWeight,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    applyOptionalFields(updates)
                    userDoc(uid).update(updates).await()
                } else {
                    val payload = mutableMapOf<String, Any>(
                        "userId" to uid,
                        "dailyCalorieGoal" to safeGoal,
                        "weightKg" to safeWeight,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    applyOptionalFields(payload)
                    userDoc(uid).set(payload).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeFoodEntries(userId: String): Flow<List<FoodEntry>> {
        val path = "users/$userId/food_entries"
        return foodCollection(userId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(FoodEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun addFoodEntries(
        userId: String,
        dateKey: String,
        mealType: MealType,
        items: List<EstimatedFoodItem>,
    ): Result<Unit> {
        val path = "users/$userId/food_entries"
        return try {
            val uid = requireMatchingUserId(userId)
            require(DATE_KEY_REGEX.matches(dateKey)) { "Invalid date format." }
            require(items.isNotEmpty()) { "Add at least one food item." }

            val batch = db.batch()
            items.forEach { item ->
                val name = item.name.trim().take(140)
                require(name.isNotEmpty()) { "Food name cannot be blank." }
                val docRef = foodCollection(uid).document()
                val payload = mapOf(
                    "userId" to uid,
                    "dateKey" to dateKey,
                    "name" to name,
                    "servingDescription" to item.servingDescription.trim().take(120),
                    "mealType" to mealType.name,
                    "calories" to item.calories.coerceIn(0, 15000),
                    "proteinGrams" to item.proteinGrams.coerceIn(0, 1000),
                    "carbsGrams" to item.carbsGrams.coerceIn(0, 2000),
                    "fatGrams" to item.fatGrams.coerceIn(0, 1000),
                    "aiEstimated" to item.aiEstimated,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                batch.set(docRef, payload)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateFoodEntry(
        userId: String,
        entryId: String,
        dateKey: String,
        name: String,
        servingDescription: String,
        mealType: MealType,
        calories: Int,
        proteinGrams: Int,
        carbsGrams: Int,
        fatGrams: Int,
        aiEstimated: Boolean,
    ): Result<Unit> {
        val docPath = "users/$userId/food_entries/$entryId"
        return try {
            val uid = requireMatchingUserId(userId)
            require(entryId.isNotBlank()) { "Entry ID is required." }
            require(DATE_KEY_REGEX.matches(dateKey)) { "Invalid date format." }
            val cleanName = name.trim().take(140)
            require(cleanName.isNotEmpty()) { "Food name cannot be blank." }

            foodCollection(uid).document(entryId).update(
                mapOf(
                    "dateKey" to dateKey,
                    "name" to cleanName,
                    "servingDescription" to servingDescription.trim().take(120),
                    "mealType" to mealType.name,
                    "calories" to calories.coerceIn(0, 15000),
                    "proteinGrams" to proteinGrams.coerceIn(0, 1000),
                    "carbsGrams" to carbsGrams.coerceIn(0, 2000),
                    "fatGrams" to fatGrams.coerceIn(0, 1000),
                    "aiEstimated" to aiEstimated,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteFoodEntry(userId: String, entryId: String): Result<Unit> {
        val docPath = "users/$userId/food_entries/$entryId"
        return try {
            val uid = requireMatchingUserId(userId)
            require(entryId.isNotBlank()) { "Entry ID is required." }
            foodCollection(uid).document(entryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeWorkouts(userId: String): Flow<List<WorkoutEntry>> {
        val path = "users/$userId/workouts"
        return workoutCollection(userId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(WorkoutEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun addWorkout(
        userId: String,
        dateKey: String,
        workoutType: String,
        durationMinutes: Int,
        intensity: WorkoutIntensity,
        caloriesBurned: Int,
        notes: String?,
        aiEstimated: Boolean,
    ): Result<Unit> {
        val path = "users/$userId/workouts"
        return try {
            val uid = requireMatchingUserId(userId)
            require(DATE_KEY_REGEX.matches(dateKey)) { "Invalid date format." }
            val cleanType = workoutType.trim().take(100)
            require(cleanType.isNotEmpty()) { "Workout type cannot be blank." }
            val cleanNotes = notes?.trim()?.take(240)?.takeIf { it.isNotEmpty() }

            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "dateKey" to dateKey,
                "workoutType" to cleanType,
                "durationMinutes" to durationMinutes.coerceIn(1, 720),
                "intensity" to intensity.name,
                "caloriesBurned" to caloriesBurned.coerceIn(0, 10000),
                "aiEstimated" to aiEstimated,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (cleanNotes != null) {
                payload["notes"] = cleanNotes
            }
            workoutCollection(uid).document().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addWorkouts(
        userId: String,
        workouts: List<SyncedWatchWorkout>,
    ): Result<Unit> {
        val path = "users/$userId/workouts"
        return try {
            val uid = requireMatchingUserId(userId)
            require(workouts.isNotEmpty()) { "Select at least one workout to import." }

            val batch = db.batch()
            workouts.forEach { workout ->
                require(DATE_KEY_REGEX.matches(workout.dateKey)) { "Invalid date format." }
                val cleanType = workout.workoutType.trim().take(100)
                require(cleanType.isNotEmpty()) { "Workout type cannot be blank." }
                val existingId = workout.existingWorkoutId?.takeIf { it.isNotBlank() }
                if (workout.alreadySynced && existingId != null) {
                    val docRef = workoutCollection(uid).document(existingId)
                    val updatePayload = mapOf(
                        "durationMinutes" to workout.durationMinutes.coerceIn(1, 720),
                        "caloriesBurned" to workout.caloriesBurned.coerceIn(0, 10000),
                        "notes" to workout.syncNotes,
                        "aiEstimated" to !workout.caloriesFromWatch,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    batch.update(docRef, updatePayload)
                } else {
                    val docRef = workoutCollection(uid).document()
                    val payload = mapOf(
                        "userId" to uid,
                        "dateKey" to workout.dateKey,
                        "workoutType" to cleanType,
                        "durationMinutes" to workout.durationMinutes.coerceIn(1, 720),
                        "intensity" to workout.intensity.name,
                        "caloriesBurned" to workout.caloriesBurned.coerceIn(0, 10000),
                        "notes" to workout.syncNotes,
                        "aiEstimated" to !workout.caloriesFromWatch,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    batch.set(docRef, payload)
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateWorkout(
        userId: String,
        workoutId: String,
        dateKey: String,
        workoutType: String,
        durationMinutes: Int,
        intensity: WorkoutIntensity,
        caloriesBurned: Int,
        notes: String?,
        aiEstimated: Boolean,
    ): Result<Unit> {
        val docPath = "users/$userId/workouts/$workoutId"
        return try {
            val uid = requireMatchingUserId(userId)
            require(workoutId.isNotBlank()) { "Workout ID is required." }
            require(DATE_KEY_REGEX.matches(dateKey)) { "Invalid date format." }
            val cleanType = workoutType.trim().take(100)
            require(cleanType.isNotEmpty()) { "Workout type cannot be blank." }
            val cleanNotes = notes?.trim()?.take(240)?.takeIf { it.isNotEmpty() }

            val updates = mutableMapOf<String, Any>(
                "dateKey" to dateKey,
                "workoutType" to cleanType,
                "durationMinutes" to durationMinutes.coerceIn(1, 720),
                "intensity" to intensity.name,
                "caloriesBurned" to caloriesBurned.coerceIn(0, 10000),
                "aiEstimated" to aiEstimated,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (cleanNotes != null) {
                updates["notes"] = cleanNotes
            } else {
                updates["notes"] = FieldValue.delete()
            }
            workoutCollection(uid).document(workoutId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteWorkout(userId: String, workoutId: String): Result<Unit> {
        val docPath = "users/$userId/workouts/$workoutId"
        return try {
            val uid = requireMatchingUserId(userId)
            require(workoutId.isNotBlank()) { "Workout ID is required." }
            workoutCollection(uid).document(workoutId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeWeightEntries(userId: String): Flow<List<WeightEntry>> {
        val path = "users/$userId/weight_entries"
        return weightCollection(userId)
            .orderBy("dateKey", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(WeightEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun addWeightEntry(
        userId: String,
        dateKey: String,
        weightKg: Double,
        note: String?,
        updateProfileWeight: Boolean,
        hasExistingProfile: Boolean,
        defaultDailyCalorieGoal: Int,
        displayName: String,
    ): Result<Unit> {
        val path = "users/$userId/weight_entries"
        return try {
            val uid = requireMatchingUserId(userId)
            require(DATE_KEY_REGEX.matches(dateKey)) { "Invalid date format." }
            val safeWeight = kotlin.math.round(weightKg.coerceIn(20.0, 350.0) * 10.0) / 10.0
            val cleanNote = note?.trim()?.take(160)?.takeIf { it.isNotEmpty() }

            val batch = db.batch()
            val entryRef = weightCollection(uid).document()
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "dateKey" to dateKey,
                "weightKg" to safeWeight,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (cleanNote != null) {
                payload["note"] = cleanNote
            }
            batch.set(entryRef, payload)

            if (updateProfileWeight) {
                if (hasExistingProfile) {
                    batch.update(
                        userDoc(uid),
                        mapOf(
                            "weightKg" to safeWeight,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                } else {
                    val existingProfile = userDoc(uid).get().await()
                    if (existingProfile.exists()) {
                        batch.update(
                            userDoc(uid),
                            mapOf(
                                "weightKg" to safeWeight,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    } else {
                        val profilePayload = mutableMapOf<String, Any>(
                            "userId" to uid,
                            "dailyCalorieGoal" to defaultDailyCalorieGoal.coerceIn(500, 10000),
                            "weightKg" to safeWeight,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                        val safeName = displayName.trim().take(100)
                        if (safeName.isNotEmpty()) {
                            profilePayload["displayName"] = safeName
                        }
                        batch.set(userDoc(uid), profilePayload)
                    }
                }
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteWeightEntry(userId: String, entryId: String): Result<Unit> {
        val docPath = "users/$userId/weight_entries/$entryId"
        return try {
            val uid = requireMatchingUserId(userId)
            require(entryId.isNotBlank()) { "Weight entry ID is required." }
            weightCollection(uid).document(entryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        private val DATE_KEY_REGEX = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")
    }
}
