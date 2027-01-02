package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActivityLevel
import com.example.data.BiologicalSex
import com.example.data.BmiAssessment
import com.example.data.BmiCalculator
import com.example.data.BmrAssessment
import com.example.data.BmrCalculator
import com.example.data.CaloraRepository
import com.example.data.CalorieAiRepository
import com.example.data.DailySummary
import com.example.data.DateKeys
import com.example.data.EstimatedFoodItem
import com.example.data.EstimatedWorkoutBurn
import com.example.data.FoodEntry
import com.example.data.HealthConnectSyncManager
import com.example.data.MealType
import com.example.data.ScannedLabelResult
import com.example.data.ScannedPlateResult
import com.example.data.SyncedWatchWorkout
import com.example.data.UserProfile
import com.example.data.WatchCalorieMode
import com.example.data.WeightEntry
import com.example.data.WorkoutEntry
import com.example.data.WorkoutIntensity
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

sealed interface FoodEstimateState {
    data object Idle : FoodEstimateState
    data object Calculating : FoodEstimateState
    data class Ready(val items: List<EstimatedFoodItem>) : FoodEstimateState
    data class Error(val message: String) : FoodEstimateState
}

sealed interface WorkoutEstimateState {
    data object Idle : WorkoutEstimateState
    data object Calculating : WorkoutEstimateState
    data class Ready(val estimate: EstimatedWorkoutBurn) : WorkoutEstimateState
    data class Error(val message: String) : WorkoutEstimateState
}

sealed interface FoodScanState {
    data object Idle : FoodScanState
    data object Scanning : FoodScanState
    data class LabelReady(val result: ScannedLabelResult) : FoodScanState
    data class PlateReady(val result: ScannedPlateResult) : FoodScanState
    data class Error(val message: String) : FoodScanState
}

sealed interface WatchSyncUiState {
    data object Idle : WatchSyncUiState
    data object Loading : WatchSyncUiState
    data class Ready(
        val workouts: List<SyncedWatchWorkout>,
        val extraSteps: List<SyncedWatchWorkout> = emptyList(),
        val hasStepsPermission: Boolean = true,
        val daysBack: Int,
    ) : WatchSyncUiState
    data class Error(val message: String) : WatchSyncUiState
}

data class CaloraDashboardData(
    val selectedDateKey: String,
    val selectedSummary: DailySummary,
    val allHistory: List<DailySummary>,
    val weightEntries: List<WeightEntry>,
    val userProfile: UserProfile,
    val bmiAssessment: BmiAssessment?,
    val bmrAssessment: BmrAssessment?,
    val hasExistingProfile: Boolean,
    val trackedDaysCount: Int,
    val currentStreakDays: Int,
)

class CaloraViewModel(
    private val repository: CaloraRepository,
    private val aiRepository: CalorieAiRepository,
    private val currentUserId: String,
    private val defaultDisplayName: String,
) : ViewModel() {

    private val _selectedDateKey = MutableStateFlow(DateKeys.todayKey())
    val selectedDateKey: StateFlow<String> = _selectedDateKey.asStateFlow()

    private val _foodEstimateState = MutableStateFlow<FoodEstimateState>(FoodEstimateState.Idle)
    val foodEstimateState: StateFlow<FoodEstimateState> = _foodEstimateState.asStateFlow()

    private val _workoutEstimateState = MutableStateFlow<WorkoutEstimateState>(WorkoutEstimateState.Idle)
    val workoutEstimateState: StateFlow<WorkoutEstimateState> = _workoutEstimateState.asStateFlow()

    private val _foodScanState = MutableStateFlow<FoodScanState>(FoodScanState.Idle)
    val foodScanState: StateFlow<FoodScanState> = _foodScanState.asStateFlow()

    private val _watchSyncState = MutableStateFlow<WatchSyncUiState>(WatchSyncUiState.Idle)
    val watchSyncState: StateFlow<WatchSyncUiState> = _watchSyncState.asStateFlow()

    private var autoSyncInFlight = false
    private val recentlyImportedRecordIds = mutableSetOf<String>()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _historyRangeDays = MutableStateFlow(7)
    val historyRangeDays: StateFlow<Int> = _historyRangeDays.asStateFlow()

    private val profileFlow: StateFlow<DataUiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .map<UserProfile?, DataUiState<UserProfile?>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing user profile", rootError)
                emit(DataUiState.Error(rootError.message ?: "Failed to load profile"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = DataUiState.Loading,
            )

    private val foodEntriesFlow: StateFlow<DataUiState<List<FoodEntry>>> =
        repository.observeFoodEntries(currentUserId)
            .map<List<FoodEntry>, DataUiState<List<FoodEntry>>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing food entries", rootError)
                emit(DataUiState.Error(rootError.message ?: "Failed to load food entries"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = DataUiState.Loading,
            )

    private val workoutsFlow: StateFlow<DataUiState<List<WorkoutEntry>>> =
        repository.observeWorkouts(currentUserId)
            .map<List<WorkoutEntry>, DataUiState<List<WorkoutEntry>>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing workouts", rootError)
                emit(DataUiState.Error(rootError.message ?: "Failed to load workouts"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = DataUiState.Loading,
            )

    private val weightEntriesFlow: StateFlow<DataUiState<List<WeightEntry>>> =
        repository.observeWeightEntries(currentUserId)
            .map<List<WeightEntry>, DataUiState<List<WeightEntry>>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing weight entries", rootError)
                emit(DataUiState.Error(rootError.message ?: "Failed to load weight history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = DataUiState.Loading,
            )

    val dashboardState: StateFlow<DataUiState<CaloraDashboardData>> = combine(
        _selectedDateKey,
        profileFlow,
        foodEntriesFlow,
        workoutsFlow,
        weightEntriesFlow,
    ) { dateKey, profileState, foodsState, workoutsState, weightsState ->
        if (foodsState is DataUiState.Error) {
            return@combine DataUiState.Error(foodsState.message)
        }
        if (workoutsState is DataUiState.Error) {
            return@combine DataUiState.Error(workoutsState.message)
        }
        if (profileState is DataUiState.Error) {
            return@combine DataUiState.Error(profileState.message)
        }
        if (weightsState is DataUiState.Error) {
            return@combine DataUiState.Error(weightsState.message)
        }
        if (
            foodsState !is DataUiState.Success ||
            workoutsState !is DataUiState.Success ||
            profileState !is DataUiState.Success ||
            weightsState !is DataUiState.Success
        ) {
            return@combine DataUiState.Loading
        }

        val rawProfile = profileState.data
        val resolvedProfile = rawProfile ?: UserProfile(
            userId = currentUserId,
            dailyCalorieGoal = 2000,
            weightKg = 70.0,
            displayName = defaultDisplayName,
        )
        val goal = resolvedProfile.dailyCalorieGoal.coerceIn(500, 10000)

        val foodsByDate = foodsState.data.groupBy { it.dateKey }
        val workoutsByDate = workoutsState.data.groupBy { it.dateKey }

        fun buildSummary(key: String): DailySummary {
            val dayFoods = foodsByDate[key].orEmpty()
            val dayWorkouts = workoutsByDate[key].orEmpty()
            val intake = dayFoods.sumOf { it.calories }
            val burned = dayWorkouts.sumOf { it.caloriesBurned }
            return DailySummary(
                dateKey = key,
                foodEntries = dayFoods,
                workouts = dayWorkouts,
                totalIntake = intake,
                totalBurned = burned,
                netCalories = intake - burned,
                totalProtein = dayFoods.sumOf { it.proteinGrams },
                totalCarbs = dayFoods.sumOf { it.carbsGrams },
                totalFat = dayFoods.sumOf { it.fatGrams },
                totalWorkoutMinutes = dayWorkouts.sumOf { it.durationMinutes },
                goalCalories = goal,
            )
        }

        val sortedWeights = weightsState.data.sortedWith(
            compareByDescending<WeightEntry> { it.dateKey }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
                .thenByDescending { it.createdAt?.nanoseconds ?: 0 }
        )
        val activeDates = (foodsByDate.keys + workoutsByDate.keys).filter { it.isNotBlank() }.toSortedSet(reverseOrder())
        val allHistory = activeDates.map { buildSummary(it) }
        val streak = calculateStreak(activeDates)
        val bmiAssessment = if (resolvedProfile.age in 5..120 && resolvedProfile.heightCm in 50.0..260.0) {
            BmiCalculator.calculate(
                weightKg = resolvedProfile.weightKg,
                heightCm = resolvedProfile.heightCm,
                age = resolvedProfile.age,
                country = resolvedProfile.country,
                dailyCalorieGoal = goal,
            )
        } else {
            null
        }
        val bmrAssessment = resolvedProfile.sexEnum?.let { sex ->
            if (resolvedProfile.age in 5..120 && resolvedProfile.heightCm in 50.0..260.0) {
                BmrCalculator.calculate(
                    weightKg = resolvedProfile.weightKg,
                    heightCm = resolvedProfile.heightCm,
                    age = resolvedProfile.age,
                    sex = sex,
                    activityLevel = resolvedProfile.activityLevelEnum,
                    weightToLoseKg = resolvedProfile.weightToLoseKg,
                    weeklyLossPaceKg = resolvedProfile.weeklyLossPaceKg,
                )
            } else null
        }

        DataUiState.Success(
            CaloraDashboardData(
                selectedDateKey = dateKey,
                selectedSummary = buildSummary(dateKey),
                allHistory = allHistory,
                weightEntries = sortedWeights,
                userProfile = resolvedProfile,
                bmiAssessment = bmiAssessment,
                bmrAssessment = bmrAssessment,
                hasExistingProfile = rawProfile != null,
                trackedDaysCount = activeDates.size,
                currentStreakDays = streak,
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = DataUiState.Loading,
    )

    private fun calculateStreak(activeDates: Set<String>): Int {
        if (activeDates.isEmpty()) return 0
        val today = DateKeys.todayKey()
        var cursor = if (today in activeDates) today else DateKeys.addDays(today, -1)
        var streak = 0
        while (cursor in activeDates) {
            streak++
            cursor = DateKeys.addDays(cursor, -1)
        }
        return streak
    }

    fun selectDate(dateKey: String) {
        _selectedDateKey.value = dateKey
    }

    fun shiftSelectedDay(deltaDays: Int) {
        _selectedDateKey.value = DateKeys.addDays(_selectedDateKey.value, deltaDays)
    }

    fun setHistoryRangeDays(days: Int) {
        _historyRangeDays.value = days
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun resetFoodEstimate() {
        _foodEstimateState.value = FoodEstimateState.Idle
    }

    fun resetWorkoutEstimate() {
        _workoutEstimateState.value = WorkoutEstimateState.Idle
    }

    fun resetFoodScan() {
        _foodScanState.value = FoodScanState.Idle
    }

    fun resetWatchSyncState() {
        _watchSyncState.value = WatchSyncUiState.Idle
    }

    fun loadWatchWorkouts(
        context: Context,
        daysBack: Int,
        userWeightKg: Double,
        existingWorkouts: List<WorkoutEntry>,
        calorieMode: WatchCalorieMode = WatchCalorieMode.TOTAL,
        dailyBmrCalories: Int? = null,
        userHeightCm: Double = 0.0,
    ) {
        viewModelScope.launch {
            _watchSyncState.value = WatchSyncUiState.Loading
            val result = HealthConnectSyncManager.readRecentWorkouts(
                context = context,
                daysBack = daysBack,
                userWeightKg = userWeightKg,
                existingWorkouts = existingWorkouts,
                calorieMode = calorieMode,
                dailyBmrCalories = dailyBmrCalories,
                userHeightCm = userHeightCm,
            )
            result.fold(
                onSuccess = { syncResult ->
                    _watchSyncState.value = WatchSyncUiState.Ready(
                        workouts = syncResult.workouts,
                        extraSteps = syncResult.extraSteps,
                        hasStepsPermission = syncResult.hasStepsPermission,
                        daysBack = daysBack,
                    )
                },
                onFailure = { error ->
                    _watchSyncState.value = WatchSyncUiState.Error(
                        error.localizedMessage ?: "Failed to read workouts from Health Connect."
                    )
                },
            )
        }
    }

    fun importWatchWorkouts(
        workouts: List<SyncedWatchWorkout>,
        onComplete: () -> Unit,
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addWorkouts(currentUserId, workouts)
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    val newCount = workouts.count { !it.alreadySynced }
                    val updatedCount = workouts.count { it.hasUpdate }
                    val extraCount = workouts.count { it.isExtraSteps }
                    val totalBurn = workouts.sumOf { it.caloriesBurned }
                    recentlyImportedRecordIds.addAll(workouts.filter { !it.isExtraSteps }.map { it.recordId })
                    _actionMessage.value = when {
                        newCount > 0 && updatedCount > 0 ->
                            "Synced $newCount new & updated $updatedCount entr${if (updatedCount == 1) "y" else "ies"} (−$totalBurn kcal)"
                        updatedCount > 0 ->
                            "Updated $updatedCount synced entr${if (updatedCount == 1) "y" else "ies"} (−$totalBurn kcal)"
                        extraCount == workouts.size ->
                            "Synced $extraCount extra steps log${if (extraCount == 1) "" else "s"} (−$totalBurn kcal)"
                        else ->
                            "Synced $newCount watch entr${if (newCount == 1) "y" else "ies"} (−$totalBurn kcal)"
                    }
                    _watchSyncState.value = WatchSyncUiState.Idle
                    onComplete()
                },
                onFailure = { error ->
                    _actionMessage.value = error.localizedMessage ?: "Failed to import watch workouts."
                },
            )
        }
    }

    fun autoSyncWatchWorkouts(
        context: Context,
        userWeightKg: Double,
        existingWorkouts: List<WorkoutEntry>,
        calorieMode: WatchCalorieMode = WatchCalorieMode.TOTAL,
        dailyBmrCalories: Int? = null,
        userHeightCm: Double = 0.0,
        onSyncedTimestamp: (Long) -> Unit,
    ) {
        if (autoSyncInFlight) return
        viewModelScope.launch {
            autoSyncInFlight = true
            try {
                val client = HealthConnectSyncManager.getClientOrNull(context) ?: return@launch
                if (!HealthConnectSyncManager.hasWorkoutPermissions(client)) return@launch

                val result = HealthConnectSyncManager.readRecentWorkouts(
                    context = context,
                    daysBack = 7,
                    userWeightKg = userWeightKg,
                    existingWorkouts = existingWorkouts,
                    calorieMode = calorieMode,
                    dailyBmrCalories = dailyBmrCalories,
                    userHeightCm = userHeightCm,
                )
                result.onSuccess { syncResult ->
                    val nowMs = System.currentTimeMillis()
                    onSyncedTimestamp(nowMs)
                    val workoutsToSave = syncResult.workouts.filter { workout ->
                        val isNewReady = !workout.alreadySynced &&
                            workout.recordId !in recentlyImportedRecordIds &&
                            (workout.caloriesFromWatch || !workout.endedRecently)
                        val isEstimateUpgrade = workout.hasCalorieUpdate &&
                            workout.existingAiEstimated
                        val isStepsBackfill = workout.hasStepsNoteUpdate && !workout.hasCalorieUpdate
                        isNewReady || isEstimateUpgrade || isStepsBackfill
                    }
                    val extraStepsToSave = syncResult.extraSteps.filter { entry ->
                        !entry.alreadySynced || entry.hasCalorieUpdate || entry.hasStepsNoteUpdate
                    }
                    val toSave = workoutsToSave + extraStepsToSave
                    if (toSave.isNotEmpty()) {
                        val saveResult = repository.addWorkouts(currentUserId, toSave)
                        saveResult.onSuccess {
                            recentlyImportedRecordIds.addAll(workoutsToSave.map { it.recordId })
                            val newCount = toSave.count { !it.alreadySynced }
                            val updatedCount = toSave.count { it.hasUpdate }
                            val totalBurn = toSave.sumOf { it.caloriesBurned }
                            _actionMessage.value = when {
                                newCount > 0 && updatedCount > 0 ->
                                    "Auto-synced $newCount & updated $updatedCount entr${if (updatedCount == 1) "y" else "ies"} (−$totalBurn kcal)"
                                updatedCount > 0 ->
                                    "Updated $updatedCount synced entr${if (updatedCount == 1) "y" else "ies"} with exact steps/kcal"
                                else ->
                                    "Auto-synced $newCount watch entr${if (newCount == 1) "y" else "ies"} (−$totalBurn kcal)"
                            }
                        }
                    }
                }.onFailure { error ->
                    Log.w(TAG, "Auto-sync skipped due to error", error)
                }
            } finally {
                autoSyncInFlight = false
            }
        }
    }

    fun scanNutritionLabel(bitmap: Bitmap, mealType: MealType) {
        viewModelScope.launch {
            _foodScanState.value = FoodScanState.Scanning
            val result = aiRepository.scanNutritionLabel(bitmap, mealType)
            result.fold(
                onSuccess = { label -> _foodScanState.value = FoodScanState.LabelReady(label) },
                onFailure = { error ->
                    _foodScanState.value = FoodScanState.Error(
                        error.localizedMessage ?: "Could not scan the nutrition label. Please try again."
                    )
                },
            )
        }
    }

    fun scanFoodPlate(bitmap: Bitmap, mealType: MealType, contextHint: String) {
        viewModelScope.launch {
            _foodScanState.value = FoodScanState.Scanning
            val result = aiRepository.scanFoodPlate(bitmap, mealType, contextHint)
            result.fold(
                onSuccess = { plate -> _foodScanState.value = FoodScanState.PlateReady(plate) },
                onFailure = { error ->
                    _foodScanState.value = FoodScanState.Error(
                        error.localizedMessage ?: "Could not analyze the food photo. Please try again."
                    )
                },
            )
        }
    }

    fun calculateFoodCalories(description: String, mealType: MealType) {
        viewModelScope.launch {
            _foodEstimateState.value = FoodEstimateState.Calculating
            val result = aiRepository.estimateFoodCalories(description, mealType)
            result.fold(
                onSuccess = { items ->
                    _foodEstimateState.value = FoodEstimateState.Ready(items)
                },
                onFailure = { error ->
                    _foodEstimateState.value = FoodEstimateState.Error(
                        error.localizedMessage ?: "Could not calculate calories. Please try again."
                    )
                },
            )
        }
    }

    fun calculateWorkoutBurn(
        workoutType: String,
        durationMinutes: Int,
        intensity: WorkoutIntensity,
        weightKg: Double,
    ) {
        viewModelScope.launch {
            _workoutEstimateState.value = WorkoutEstimateState.Calculating
            val result = aiRepository.estimateWorkoutBurn(
                workoutType = workoutType,
                durationMinutes = durationMinutes,
                intensity = intensity,
                weightKg = weightKg,
            )
            result.fold(
                onSuccess = { estimate ->
                    _workoutEstimateState.value = WorkoutEstimateState.Ready(estimate)
                },
                onFailure = { error ->
                    _workoutEstimateState.value = WorkoutEstimateState.Error(
                        error.localizedMessage ?: "Could not estimate calories burned. Please try again."
                    )
                },
            )
        }
    }

    fun saveFoodEntries(
        dateKey: String,
        mealType: MealType,
        items: List<EstimatedFoodItem>,
        onComplete: () -> Unit,
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addFoodEntries(currentUserId, dateKey, mealType, items)
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    val total = items.sumOf { it.calories }
                    _actionMessage.value = "Logged ${items.size} item${if (items.size == 1) "" else "s"} (+$total kcal)"
                    _foodEstimateState.value = FoodEstimateState.Idle
                    onComplete()
                },
                onFailure = { error ->
                    _actionMessage.value = error.localizedMessage ?: "Failed to save food entry."
                },
            )
        }
    }

    fun updateFoodEntry(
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
        onComplete: () -> Unit,
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.updateFoodEntry(
                userId = currentUserId,
                entryId = entryId,
                dateKey = dateKey,
                name = name,
                servingDescription = servingDescription,
                mealType = mealType,
                calories = calories,
                proteinGrams = proteinGrams,
                carbsGrams = carbsGrams,
                fatGrams = fatGrams,
                aiEstimated = aiEstimated,
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _actionMessage.value = "Updated meal entry"
                    onComplete()
                },
                onFailure = { error ->
                    _actionMessage.value = error.localizedMessage ?: "Failed to update food entry."
                },
            )
        }
    }

    fun deleteFoodEntry(entryId: String) {
        viewModelScope.launch {
            val result = repository.deleteFoodEntry(currentUserId, entryId)
            result.fold(
                onSuccess = { _actionMessage.value = "Removed food entry" },
                onFailure = { error -> _actionMessage.value = error.localizedMessage ?: "Failed to remove entry." },
            )
        }
    }

    fun saveWorkout(
        dateKey: String,
        workoutType: String,
        durationMinutes: Int,
        intensity: WorkoutIntensity,
        caloriesBurned: Int,
        notes: String?,
        aiEstimated: Boolean,
        onComplete: () -> Unit,
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addWorkout(
                userId = currentUserId,
                dateKey = dateKey,
                workoutType = workoutType,
                durationMinutes = durationMinutes,
                intensity = intensity,
                caloriesBurned = caloriesBurned,
                notes = notes,
                aiEstimated = aiEstimated,
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _actionMessage.value = "Logged $workoutType (-$caloriesBurned kcal)"
                    _workoutEstimateState.value = WorkoutEstimateState.Idle
                    onComplete()
                },
                onFailure = { error ->
                    _actionMessage.value = error.localizedMessage ?: "Failed to save workout."
                },
            )
        }
    }

    fun updateWorkout(
        workoutId: String,
        dateKey: String,
        workoutType: String,
        durationMinutes: Int,
        intensity: WorkoutIntensity,
        caloriesBurned: Int,
        notes: String?,
        aiEstimated: Boolean,
        onComplete: () -> Unit,
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.updateWorkout(
                userId = currentUserId,
                workoutId = workoutId,
                dateKey = dateKey,
                workoutType = workoutType,
                durationMinutes = durationMinutes,
                intensity = intensity,
                caloriesBurned = caloriesBurned,
                notes = notes,
                aiEstimated = aiEstimated,
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _actionMessage.value = "Updated workout"
                    onComplete()
                },
                onFailure = { error ->
                    _actionMessage.value = error.localizedMessage ?: "Failed to update workout."
                },
            )
        }
    }

    fun deleteWorkout(workoutId: String) {
        viewModelScope.launch {
            val result = repository.deleteWorkout(currentUserId, workoutId)
            result.fold(
                onSuccess = { _actionMessage.value = "Removed workout" },
                onFailure = { error -> _actionMessage.value = error.localizedMessage ?: "Failed to remove workout." },
            )
        }
    }

    fun savePreferences(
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
        onComplete: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.saveUserProfile(
                userId = currentUserId,
                dailyCalorieGoal = dailyCalorieGoal,
                weightKg = weightKg,
                age = age,
                heightCm = heightCm,
                country = country,
                sex = sex,
                activityLevel = activityLevel,
                weightToLoseKg = weightToLoseKg,
                weeklyLossPaceKg = weeklyLossPaceKg,
                displayName = displayName,
                hasExistingProfile = hasExistingProfile,
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _actionMessage.value = "Profile, BMI & BMR updated"
                    onComplete()
                },
                onFailure = { error -> _actionMessage.value = error.localizedMessage ?: "Failed to save preferences." },
            )
        }
    }

    fun saveWeightEntry(
        dateKey: String,
        weightKg: Double,
        note: String?,
        latestExistingDateKey: String?,
        hasExistingProfile: Boolean,
        dailyCalorieGoal: Int,
        displayName: String,
        onComplete: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val shouldUpdateProfileWeight = latestExistingDateKey == null || dateKey >= latestExistingDateKey
            val result = repository.addWeightEntry(
                userId = currentUserId,
                dateKey = dateKey,
                weightKg = weightKg,
                note = note,
                updateProfileWeight = shouldUpdateProfileWeight,
                hasExistingProfile = hasExistingProfile,
                defaultDailyCalorieGoal = dailyCalorieGoal,
                displayName = displayName,
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    val formatted = String.format(java.util.Locale.US, "%.1f kg", weightKg)
                    _actionMessage.value = if (shouldUpdateProfileWeight) {
                        "Logged $formatted & updated BMI"
                    } else {
                        "Logged $formatted for ${DateKeys.friendlyTitle(dateKey)}"
                    }
                    onComplete()
                },
                onFailure = { error ->
                    _actionMessage.value = error.localizedMessage ?: "Failed to save weight entry."
                },
            )
        }
    }

    fun deleteWeightEntry(entryId: String) {
        viewModelScope.launch {
            val result = repository.deleteWeightEntry(currentUserId, entryId)
            result.fold(
                onSuccess = { _actionMessage.value = "Removed weight entry" },
                onFailure = { error -> _actionMessage.value = error.localizedMessage ?: "Failed to remove weight entry." },
            )
        }
    }

    private companion object {
        const val TAG = "CaloraVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
