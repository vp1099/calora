package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import android.content.Context
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.auth.signOut
import com.example.data.CaloraRepository
import com.example.data.CalorieAiRepository
import com.example.data.FoodEntry
import com.example.data.ScanMode
import com.example.data.WatchCalorieMode
import com.example.data.WorkoutEntry
import com.example.notifications.WeightReminderScheduler
import com.example.ui.components.BodyMetricsSheet
import com.example.ui.components.FoodScannerSheet
import com.example.ui.components.LogFoodSheet
import com.example.ui.components.LogWeightSheet
import com.example.ui.components.LogWorkoutSheet
import com.example.ui.components.WatchSyncSheet
import com.example.ui.screens.GoalsScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.TodayScreen
import com.example.viewmodel.CaloraViewModel
import com.example.viewmodel.DataUiState
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_TODAY = "today"
const val ROUTE_HISTORY = "history"
const val ROUTE_GOALS = "goals"

private data class CaloraDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val DESTINATIONS = listOf(
    CaloraDestination(
        route = ROUTE_TODAY,
        labelRes = R.string.nav_today,
        selectedIcon = Icons.Rounded.Today,
        unselectedIcon = Icons.Outlined.Today,
        testTag = "nav_today",
    ),
    CaloraDestination(
        route = ROUTE_HISTORY,
        labelRes = R.string.nav_history,
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History,
        testTag = "nav_history",
    ),
    CaloraDestination(
        route = ROUTE_GOALS,
        labelRes = R.string.nav_goals,
        selectedIcon = Icons.Rounded.Flag,
        unselectedIcon = Icons.Outlined.Flag,
        testTag = "nav_goals",
    ),
)

@Composable
fun CaloraApp(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String?,
    openWeightLogOnLaunch: Boolean = false,
    onWeightLogLaunchConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: CaloraViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                CaloraViewModel(
                    repository = CaloraRepository(db),
                    aiRepository = CalorieAiRepository(),
                    currentUserId = currentUserId,
                    defaultDisplayName = userDisplayName,
                )
            }
        },
    )

    val dashboardState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val foodEstimateState by viewModel.foodEstimateState.collectAsStateWithLifecycle()
    val workoutEstimateState by viewModel.workoutEstimateState.collectAsStateWithLifecycle()
    val foodScanState by viewModel.foodScanState.collectAsStateWithLifecycle()
    val watchSyncState by viewModel.watchSyncState.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val historyRangeDays by viewModel.historyRangeDays.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_TODAY

    var showFoodSheet by remember { mutableStateOf(false) }
    var editingFood by remember { mutableStateOf<FoodEntry?>(null) }
    var showWorkoutSheet by remember { mutableStateOf(false) }
    var editingWorkout by remember { mutableStateOf<WorkoutEntry?>(null) }
    var showBodyMetricsSheet by remember { mutableStateOf(false) }
    var dismissedAutoPrompt by remember { mutableStateOf(false) }
    var showScannerSheet by remember { mutableStateOf(false) }
    var scannerInitialMode by remember { mutableStateOf(ScanMode.LABEL) }
    var showWatchSyncSheet by remember { mutableStateOf(false) }
    var showWeightSheet by remember { mutableStateOf(false) }
    var reminderState by remember(context) { mutableStateOf(WeightReminderScheduler.readState(context)) }

    val watchPrefs = remember(context) {
        context.getSharedPreferences("calora_watch_prefs", Context.MODE_PRIVATE)
    }
    var autoSyncEnabled by remember(watchPrefs) {
        mutableStateOf(watchPrefs.getBoolean("auto_sync_enabled", true))
    }
    var watchCalorieMode by remember(watchPrefs) {
        mutableStateOf(WatchCalorieMode.fromId(watchPrefs.getString("calorie_mode", WatchCalorieMode.TOTAL.id)))
    }
    var lastAutoSyncMs by remember(watchPrefs) {
        mutableLongStateOf(watchPrefs.getLong("last_auto_sync_ms", 0L))
    }
    var hasAttemptedInitialAutoSync by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(openWeightLogOnLaunch) {
        if (openWeightLogOnLaunch) {
            showWeightSheet = true
            reminderState = WeightReminderScheduler.readState(context)
            onWeightLogLaunchConsumed()
        }
    }

    LaunchedEffect(actionMessage) {
        val message = actionMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearActionMessage()
        }
    }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        DESTINATIONS.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        DESTINATIONS.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }

                when (val state = dashboardState) {
                    is DataUiState.Loading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }

                    is DataUiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }

                    is DataUiState.Success -> {
                        val data = state.data
                        val activeDates = remember(data.allHistory) {
                            data.allHistory.map { it.dateKey }.toSet()
                        }
                        val allExistingWorkouts = remember(data.allHistory) {
                            data.allHistory.flatMap { it.workouts }
                        }
                        val latestWeightKg by rememberUpdatedState(data.userProfile.weightKg)
                        val latestHeightCm by rememberUpdatedState(data.userProfile.heightCm)
                        val latestBmrCalories by rememberUpdatedState(data.bmrAssessment?.bmrCalories)
                        val latestWorkouts by rememberUpdatedState(allExistingWorkouts)
                        val latestAutoSyncEnabled by rememberUpdatedState(autoSyncEnabled)
                        val latestCalorieMode by rememberUpdatedState(watchCalorieMode)
                        val latestLastSyncMs by rememberUpdatedState(lastAutoSyncMs)

                        fun triggerAutoSync(force: Boolean) {
                            if (!latestAutoSyncEnabled) return
                            val now = System.currentTimeMillis()
                            if (!force && now - latestLastSyncMs < 120_000L) return
                            viewModel.autoSyncWatchWorkouts(
                                context = context,
                                userWeightKg = latestWeightKg,
                                existingWorkouts = latestWorkouts,
                                calorieMode = latestCalorieMode,
                                dailyBmrCalories = latestBmrCalories,
                                userHeightCm = latestHeightCm,
                                onSyncedTimestamp = { ts ->
                                    lastAutoSyncMs = ts
                                    watchPrefs.edit().putLong("last_auto_sync_ms", ts).apply()
                                },
                            )
                        }

                        LaunchedEffect(autoSyncEnabled) {
                            if (autoSyncEnabled && !hasAttemptedInitialAutoSync) {
                                hasAttemptedInitialAutoSync = true
                                triggerAutoSync(force = false)
                            }
                        }

                        DisposableEffect(lifecycleOwner) {
                            val observer = LifecycleEventObserver { _, event ->
                                if (event == Lifecycle.Event.ON_RESUME) {
                                    triggerAutoSync(force = false)
                                    reminderState = WeightReminderScheduler.readState(context)
                                }
                            }
                            lifecycleOwner.lifecycle.addObserver(observer)
                            onDispose {
                                lifecycleOwner.lifecycle.removeObserver(observer)
                            }
                        }

                        val nextReminderLabel = remember(reminderState) {
                            if (reminderState.enabled) {
                                WeightReminderScheduler.formatNextReminderLabel(reminderState.nextTriggerMs)
                            } else null
                        }
                        val healthyWeightRange = data.bmiAssessment?.let {
                            it.healthyWeightMinKg to it.healthyWeightMaxKg
                        }

                        LaunchedEffect(data.userProfile.hasCompleteBodyMetrics, dismissedAutoPrompt) {
                            if (!data.userProfile.hasCompleteBodyMetrics && !dismissedAutoPrompt) {
                                showBodyMetricsSheet = true
                                dismissedAutoPrompt = true
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_TODAY,
                            modifier = Modifier.weight(1f),
                        ) {
                            composable(ROUTE_TODAY) {
                                TodayScreen(
                                    summary = data.selectedSummary,
                                    displayName = data.userProfile.displayName,
                                    profileWeightKg = data.userProfile.weightKg,
                                    weightEntries = data.weightEntries,
                                    remindersEnabled = reminderState.enabled,
                                    nextReminderLabel = nextReminderLabel,
                                    bmiAssessment = data.bmiAssessment,
                                    bmrAssessment = data.bmrAssessment,
                                    activeDates = activeDates,
                                    onSelectDate = viewModel::selectDate,
                                    onShiftDay = viewModel::shiftSelectedDay,
                                    onOpenBodyMetrics = { showBodyMetricsSheet = true },
                                    onOpenWeightLog = {
                                        reminderState = WeightReminderScheduler.readState(context)
                                        showWeightSheet = true
                                    },
                                    onOpenScanner = { mode ->
                                        scannerInitialMode = mode
                                        viewModel.resetFoodScan()
                                        showScannerSheet = true
                                    },
                                    onOpenWatchSync = {
                                        viewModel.resetWatchSyncState()
                                        showWatchSyncSheet = true
                                    },
                                    onOpenLogFood = {
                                        editingFood = null
                                        viewModel.resetFoodEstimate()
                                        showFoodSheet = true
                                    },
                                    onOpenLogWorkout = {
                                        editingWorkout = null
                                        viewModel.resetWorkoutEstimate()
                                        showWorkoutSheet = true
                                    },
                                    onEditFood = { entry ->
                                        editingFood = entry
                                        viewModel.resetFoodEstimate()
                                        showFoodSheet = true
                                    },
                                    onDeleteFood = viewModel::deleteFoodEntry,
                                    onEditWorkout = { workout ->
                                        editingWorkout = workout
                                        viewModel.resetWorkoutEstimate()
                                        showWorkoutSheet = true
                                    },
                                    onDeleteWorkout = viewModel::deleteWorkout,
                                )
                            }

                            composable(ROUTE_HISTORY) {
                                HistoryScreen(
                                    allHistory = data.allHistory,
                                    weightEntries = data.weightEntries,
                                    healthyRangeKg = healthyWeightRange,
                                    goalCalories = data.userProfile.dailyCalorieGoal,
                                    trackedDaysCount = data.trackedDaysCount,
                                    streakDays = data.currentStreakDays,
                                    rangeDays = historyRangeDays,
                                    onRangeChange = viewModel::setHistoryRangeDays,
                                    onOpenDay = { dateKey ->
                                        viewModel.selectDate(dateKey)
                                        navigateTo(ROUTE_TODAY)
                                    },
                                    onOpenWeightLog = {
                                        reminderState = WeightReminderScheduler.readState(context)
                                        showWeightSheet = true
                                    },
                                )
                            }

                            composable(ROUTE_GOALS) {
                                GoalsScreen(
                                    userProfile = data.userProfile,
                                    weightEntries = data.weightEntries,
                                    remindersEnabled = reminderState.enabled,
                                    nextReminderLabel = nextReminderLabel,
                                    userEmail = userEmail,
                                    hasExistingProfile = data.hasExistingProfile,
                                    trackedDaysCount = data.trackedDaysCount,
                                    streakDays = data.currentStreakDays,
                                    isSaving = isSaving,
                                    onSavePreferences = { goal, weight, age, heightCm, country, sex, activityLevel, weightToLoseKg, weeklyLossPaceKg, displayName, hasExisting ->
                                        viewModel.savePreferences(
                                            dailyCalorieGoal = goal,
                                            weightKg = weight,
                                            age = age,
                                            heightCm = heightCm,
                                            country = country,
                                            sex = sex,
                                            activityLevel = activityLevel,
                                            weightToLoseKg = weightToLoseKg,
                                            weeklyLossPaceKg = weeklyLossPaceKg,
                                            displayName = displayName,
                                            hasExistingProfile = hasExisting,
                                        )
                                    },
                                    onOpenWeightLog = {
                                        reminderState = WeightReminderScheduler.readState(context)
                                        showWeightSheet = true
                                    },
                                    onOpenWatchSync = {
                                        viewModel.resetWatchSyncState()
                                        showWatchSyncSheet = true
                                    },
                                    onSignOut = {
                                        signOut(
                                            credentialManager = credentialManager,
                                            scope = scope,
                                        )
                                    },
                                )
                            }
                        }

                        if (showFoodSheet) {
                            LogFoodSheet(
                                dateKey = data.selectedDateKey,
                                existingEntry = editingFood,
                                estimateState = foodEstimateState,
                                isSaving = isSaving,
                                onCalculate = viewModel::calculateFoodCalories,
                                onResetEstimate = viewModel::resetFoodEstimate,
                                onSaveNew = { mealType, items ->
                                    viewModel.saveFoodEntries(
                                        dateKey = data.selectedDateKey,
                                        mealType = mealType,
                                        items = items,
                                    ) {
                                        showFoodSheet = false
                                        editingFood = null
                                    }
                                },
                                onSaveEdit = { entryId, name, serving, mealType, calories, protein, carbs, fat, aiEstimated ->
                                    viewModel.updateFoodEntry(
                                        entryId = entryId,
                                        dateKey = data.selectedDateKey,
                                        name = name,
                                        servingDescription = serving,
                                        mealType = mealType,
                                        calories = calories,
                                        proteinGrams = protein,
                                        carbsGrams = carbs,
                                        fatGrams = fat,
                                        aiEstimated = aiEstimated,
                                    ) {
                                        showFoodSheet = false
                                        editingFood = null
                                    }
                                },
                                onOpenScanner = { mode ->
                                    showFoodSheet = false
                                    editingFood = null
                                    scannerInitialMode = mode
                                    viewModel.resetFoodScan()
                                    showScannerSheet = true
                                },
                                onDismiss = {
                                    showFoodSheet = false
                                    editingFood = null
                                },
                            )
                        }

                        if (showWorkoutSheet) {
                            LogWorkoutSheet(
                                dateKey = data.selectedDateKey,
                                userWeightKg = data.userProfile.weightKg,
                                existingWorkout = editingWorkout,
                                estimateState = workoutEstimateState,
                                isSaving = isSaving,
                                onCalculateBurn = viewModel::calculateWorkoutBurn,
                                onResetEstimate = viewModel::resetWorkoutEstimate,
                                onSaveWorkout = { existingId, type, duration, intensity, burned, notes, aiEstimated ->
                                    if (existingId != null) {
                                        viewModel.updateWorkout(
                                            workoutId = existingId,
                                            dateKey = data.selectedDateKey,
                                            workoutType = type,
                                            durationMinutes = duration,
                                            intensity = intensity,
                                            caloriesBurned = burned,
                                            notes = notes,
                                            aiEstimated = aiEstimated,
                                        ) {
                                            showWorkoutSheet = false
                                            editingWorkout = null
                                        }
                                    } else {
                                        viewModel.saveWorkout(
                                            dateKey = data.selectedDateKey,
                                            workoutType = type,
                                            durationMinutes = duration,
                                            intensity = intensity,
                                            caloriesBurned = burned,
                                            notes = notes,
                                            aiEstimated = aiEstimated,
                                        ) {
                                            showWorkoutSheet = false
                                            editingWorkout = null
                                        }
                                    }
                                },
                                onOpenWatchSync = {
                                    showWorkoutSheet = false
                                    editingWorkout = null
                                    viewModel.resetWatchSyncState()
                                    showWatchSyncSheet = true
                                },
                                onDismiss = {
                                    showWorkoutSheet = false
                                    editingWorkout = null
                                },
                            )
                        }

                        if (showBodyMetricsSheet) {
                            BodyMetricsSheet(
                                userProfile = data.userProfile,
                                isSaving = isSaving,
                                onSave = { age, heightCm, weightKg, country, sex, activityLevel, weightToLoseKg, weeklyLossPaceKg, updatedDailyGoal ->
                                    viewModel.savePreferences(
                                        dailyCalorieGoal = updatedDailyGoal,
                                        weightKg = weightKg,
                                        age = age,
                                        heightCm = heightCm,
                                        country = country,
                                        sex = sex,
                                        activityLevel = activityLevel,
                                        weightToLoseKg = weightToLoseKg,
                                        weeklyLossPaceKg = weeklyLossPaceKg,
                                        displayName = data.userProfile.displayName,
                                        hasExistingProfile = data.hasExistingProfile,
                                        onComplete = {
                                            dismissedAutoPrompt = true
                                            showBodyMetricsSheet = false
                                        },
                                    )
                                },
                                onDismiss = {
                                    dismissedAutoPrompt = true
                                    showBodyMetricsSheet = false
                                },
                            )
                        }

                        if (showScannerSheet) {
                            FoodScannerSheet(
                                dateKey = data.selectedDateKey,
                                initialMode = scannerInitialMode,
                                scanState = foodScanState,
                                isSaving = isSaving,
                                onScanLabel = viewModel::scanNutritionLabel,
                                onScanPlate = viewModel::scanFoodPlate,
                                onResetScan = viewModel::resetFoodScan,
                                onSaveItems = { mealType, items ->
                                    viewModel.saveFoodEntries(
                                        dateKey = data.selectedDateKey,
                                        mealType = mealType,
                                        items = items,
                                    ) {
                                        viewModel.resetFoodScan()
                                        showScannerSheet = false
                                    }
                                },
                                onDismiss = {
                                    viewModel.resetFoodScan()
                                    showScannerSheet = false
                                },
                            )
                        }

                        if (showWatchSyncSheet) {
                            WatchSyncSheet(
                                userWeightKg = data.userProfile.weightKg,
                                syncState = watchSyncState,
                                autoSyncEnabled = autoSyncEnabled,
                                calorieMode = watchCalorieMode,
                                lastSyncedMs = lastAutoSyncMs,
                                isSaving = isSaving,
                                onToggleAutoSync = { enabled ->
                                    autoSyncEnabled = enabled
                                    watchPrefs.edit().putBoolean("auto_sync_enabled", enabled).apply()
                                    if (enabled) {
                                        triggerAutoSync(force = true)
                                    }
                                },
                                onChangeCalorieMode = { mode ->
                                    watchCalorieMode = mode
                                    watchPrefs.edit().putString("calorie_mode", mode.id).apply()
                                },
                                onLoadWorkouts = { daysBack ->
                                    viewModel.loadWatchWorkouts(
                                        context = context,
                                        daysBack = daysBack,
                                        userWeightKg = data.userProfile.weightKg,
                                        existingWorkouts = allExistingWorkouts,
                                        calorieMode = watchCalorieMode,
                                        dailyBmrCalories = data.bmrAssessment?.bmrCalories,
                                        userHeightCm = data.userProfile.heightCm,
                                    )
                                },
                                onImportWorkouts = { chosen ->
                                    viewModel.importWatchWorkouts(chosen) {
                                        val now = System.currentTimeMillis()
                                        lastAutoSyncMs = now
                                        watchPrefs.edit().putLong("last_auto_sync_ms", now).apply()
                                        showWatchSyncSheet = false
                                    }
                                },
                                onResetSync = viewModel::resetWatchSyncState,
                                onDismiss = {
                                    viewModel.resetWatchSyncState()
                                    showWatchSyncSheet = false
                                },
                            )
                        }

                        if (showWeightSheet) {
                            LogWeightSheet(
                                initialDateKey = data.selectedDateKey,
                                currentWeightKg = data.weightEntries.firstOrNull()?.weightKg ?: data.userProfile.weightKg,
                                recentEntries = data.weightEntries,
                                reminderState = reminderState,
                                isSaving = isSaving,
                                onSaveWeight = { dateKey, weightKg, note ->
                                    viewModel.saveWeightEntry(
                                        dateKey = dateKey,
                                        weightKg = weightKg,
                                        note = note,
                                        latestExistingDateKey = data.weightEntries.firstOrNull()?.dateKey,
                                        hasExistingProfile = data.hasExistingProfile,
                                        dailyCalorieGoal = data.userProfile.dailyCalorieGoal,
                                        displayName = data.userProfile.displayName,
                                        onComplete = {
                                            WeightReminderScheduler.markWeightLoggedToday(context, dateKey)
                                            reminderState = WeightReminderScheduler.readState(context)
                                            showWeightSheet = false
                                        },
                                    )
                                },
                                onDeleteEntry = viewModel::deleteWeightEntry,
                                onReminderStateChanged = { updated ->
                                    reminderState = updated
                                },
                                onDismiss = {
                                    showWeightSheet = false
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
