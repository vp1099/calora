package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import android.text.format.DateUtils
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.example.R
import com.example.data.DateKeys
import com.example.data.HealthConnectStatus
import com.example.data.HealthConnectSyncManager
import com.example.data.SyncedWatchWorkout
import com.example.data.WatchCalorieMode
import com.example.viewmodel.WatchSyncUiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WatchSyncSheet(
    userWeightKg: Double,
    syncState: WatchSyncUiState,
    autoSyncEnabled: Boolean,
    calorieMode: WatchCalorieMode,
    lastSyncedMs: Long,
    isSaving: Boolean,
    onToggleAutoSync: (Boolean) -> Unit,
    onChangeCalorieMode: (WatchCalorieMode) -> Unit,
    onLoadWorkouts: (daysBack: Int) -> Unit,
    onImportWorkouts: (List<SyncedWatchWorkout>) -> Unit,
    onResetSync: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var sdkStatus by remember { mutableStateOf(HealthConnectSyncManager.checkStatus(context)) }
    var hasPermissions by remember { mutableStateOf(false) }
    var checkingPermission by remember { mutableStateOf(true) }
    var selectedDaysBack by remember { mutableIntStateOf(7) }
    val selectedIds = remember { mutableStateListOf<String>() }

    suspend fun refreshConnectionAndOptionallySync(autoSync: Boolean) {
        checkingPermission = true
        val status = HealthConnectSyncManager.checkStatus(context)
        sdkStatus = status
        if (status == HealthConnectStatus.AVAILABLE) {
            val client = HealthConnectSyncManager.getClientOrNull(context)
            val granted = client != null && HealthConnectSyncManager.hasWorkoutPermissions(client)
            hasPermissions = granted
            if (granted && autoSync) {
                onLoadWorkouts(selectedDaysBack)
            }
        } else {
            hasPermissions = false
        }
        checkingPermission = false
    }

    LaunchedEffect(Unit) {
        refreshConnectionAndOptionallySync(autoSync = true)
    }

    LaunchedEffect(syncState) {
        if (syncState is WatchSyncUiState.Ready) {
            selectedIds.clear()
            selectedIds.addAll(
                (syncState.workouts + syncState.extraSteps)
                    .filter { !it.alreadySynced || it.hasUpdate }
                    .map { it.recordId }
            )
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        val workoutsGranted = granted.containsAll(HealthConnectSyncManager.WORKOUT_PERMISSIONS)
        hasPermissions = workoutsGranted
        if (workoutsGranted) {
            onLoadWorkouts(selectedDaysBack)
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            onResetSync()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Watch,
                            contentDescription = stringResource(R.string.cd_sync_watch),
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.watch_sync_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.watch_sync_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = {
                        onResetSync()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("close_watch_sync_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_sheet),
                    )
                }
            }

            when {
                checkingPermission -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Checking Health Connect...")
                    }
                }

                sdkStatus == HealthConnectStatus.UNAVAILABLE -> {
                    StatusCard(
                        title = "Health Connect isn't available",
                        message = "Pixel Watch sync requires Health Connect (built into Android 14+ or installable on Android 9+).",
                    )
                    OutlinedButton(
                        onClick = { HealthConnectSyncManager.openHealthConnectPlayStore(context) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Health Connect in Play Store")
                    }
                }

                sdkStatus == HealthConnectStatus.UPDATE_REQUIRED -> {
                    StatusCard(
                        title = "Health Connect update needed",
                        message = "Update Health Connect from Google Play to sync workouts from your Pixel Watch.",
                    )
                    Button(
                        onClick = { HealthConnectSyncManager.openHealthConnectPlayStore(context) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Update Health Connect")
                    }
                }

                !hasPermissions -> {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Connect to your Pixel Watch",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Calora reads your exercise sessions, calories burned, and step counts from Health Connect (where Pixel Watch / Fitbit saves workouts).",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                text = "Tip: Make sure Fitbit on your phone has \"Sync with Health Connect\" turned on.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Button(
                        onClick = {
                            permissionLauncher.launch(HealthConnectSyncManager.REQUIRED_PERMISSIONS)
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("connect_health_connect_button"),
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Allow Workout Access")
                    }
                }

                else -> {
                    // Connected header + range chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Connected to Health Connect",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        TextButton(
                            onClick = { HealthConnectSyncManager.openHealthConnectSettings(context) },
                        ) {
                            Text("Settings")
                        }
                    }

                    // Auto-sync preference card
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-sync on app open",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                val subtitle = if (lastSyncedMs > 0L) {
                                    "Last synced ${DateUtils.getRelativeTimeSpanString(lastSyncedMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)}"
                                } else {
                                    "Automatically imports new workouts when you open Calora"
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = autoSyncEnabled,
                                onCheckedChange = onToggleAutoSync,
                                modifier = Modifier.testTag("watch_auto_sync_switch"),
                            )
                        }
                    }

                    // Calorie calculation mode (Watch total vs Active only)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Calorie mode",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (calorieMode == WatchCalorieMode.TOTAL) {
                                    "Matches the total workout calories shown on your Pixel Watch / Fitbit summary."
                                } else {
                                    "Uses active exercise calories above your resting BMR only."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                WatchCalorieMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = calorieMode == mode,
                                        onClick = {
                                            if (calorieMode != mode) {
                                                onChangeCalorieMode(mode)
                                                onLoadWorkouts(selectedDaysBack)
                                            }
                                        },
                                        label = { Text(mode.label) },
                                        modifier = Modifier.testTag("watch_calorie_mode_${mode.id}"),
                                    )
                                }
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(1 to "Today", 7 to "7 days", 14 to "14 days", 30 to "30 days").forEach { (days, label) ->
                            FilterChip(
                                selected = selectedDaysBack == days,
                                onClick = {
                                    selectedDaysBack = days
                                    onLoadWorkouts(days)
                                },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                ),
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            scope.launch { refreshConnectionAndOptionallySync(autoSync = true) }
                        },
                        enabled = syncState !is WatchSyncUiState.Loading && !isSaving,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("refresh_watch_workouts_button"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Refresh Workouts")
                    }

                    when (syncState) {
                        is WatchSyncUiState.Loading -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Text("Reading workouts from Pixel Watch...")
                            }
                        }

                        is WatchSyncUiState.Error -> {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = syncState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }

                        is WatchSyncUiState.Ready -> {
                            if (!syncState.hasStepsPermission) {
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.DirectionsWalk,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.size(22.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Enable steps sync",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                text = "Allow step access to import workout steps and extra non-workout steps.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                permissionLauncher.launch(HealthConnectSyncManager.REQUIRED_PERMISSIONS)
                                            },
                                            modifier = Modifier.testTag("grant_steps_permission_button"),
                                        ) {
                                            Text("Allow")
                                        }
                                    }
                                }
                            }

                            val allEntries = syncState.workouts + syncState.extraSteps
                            if (allEntries.isEmpty()) {
                                StatusCard(
                                    title = "No workouts or extra steps in the last ${syncState.daysBack} day${if (syncState.daysBack == 1) "" else "s"}",
                                    message = "Record a workout or walk with your Pixel Watch, wait for Fitbit to sync, and ensure Fitbit → Health Connect sync is enabled.",
                                )
                            } else {
                                val selectable = allEntries.filter { !it.alreadySynced || it.hasUpdate }
                                val chosen = selectable.filter { it.recordId in selectedIds }

                                if (syncState.workouts.isNotEmpty()) {
                                    Text(
                                        text = "Workouts (${syncState.workouts.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )

                                    syncState.workouts.forEach { workout ->
                                        val canSelect = !workout.alreadySynced || workout.hasUpdate
                                        val isChecked = canSelect && workout.recordId in selectedIds
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Checkbox(
                                                    checked = isChecked,
                                                    enabled = canSelect,
                                                    onCheckedChange = { checked ->
                                                        if (checked) {
                                                            if (workout.recordId !in selectedIds) selectedIds.add(workout.recordId)
                                                        } else {
                                                            selectedIds.remove(workout.recordId)
                                                        }
                                                    },
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = workout.workoutType,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    val stepsPart = if (workout.stepsCount > 0L) {
                                                        " · ${SyncedWatchWorkout.formatStepCount(workout.stepsCount)} steps"
                                                    } else {
                                                        ""
                                                    }
                                                    Text(
                                                        text = "${DateKeys.friendlyTitle(workout.dateKey)} · ${workout.startTimeLabel} · ${workout.durationMinutes} min$stepsPart",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                    Text(
                                                        text = buildString {
                                                            append(workout.sourceLabel)
                                                            when {
                                                                workout.hasCalorieUpdate ->
                                                                    append(" · Update ${workout.existingCaloriesBurned} → ${workout.caloriesBurned} kcal")
                                                                workout.hasStepsNoteUpdate ->
                                                                    append(" · Add ${SyncedWatchWorkout.formatStepCount(workout.stepsCount)} steps")
                                                                workout.alreadySynced ->
                                                                    append(" · Already synced")
                                                                workout.caloriesFromWatch ->
                                                                    append(" · ${workout.caloriesSource.label}")
                                                                workout.endedRecently ->
                                                                    append(" · Waiting for watch kcal (MET est.)")
                                                                else ->
                                                                    append(" · MET est. (${userWeightKg.toInt()} kg)")
                                                            }
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = when {
                                                            workout.hasUpdate -> MaterialTheme.colorScheme.tertiary
                                                            workout.alreadySynced -> MaterialTheme.colorScheme.primary
                                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                    )
                                                    if (workout.totalCalories > 0 && workout.activeCalories > 0) {
                                                        Text(
                                                            text = "Total: ${workout.totalCalories} kcal · Active: ${workout.activeCalories} kcal",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = "−${workout.caloriesBurned}\nkcal",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.secondary,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                        }
                                    }
                                }

                                if (syncState.extraSteps.isNotEmpty()) {
                                    Text(
                                        text = "Extra steps (non-workout only)",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )

                                    syncState.extraSteps.forEach { extra ->
                                        val canSelect = !extra.alreadySynced || extra.hasUpdate
                                        val isChecked = canSelect && extra.recordId in selectedIds
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Checkbox(
                                                    checked = isChecked,
                                                    enabled = canSelect,
                                                    onCheckedChange = { checked ->
                                                        if (checked) {
                                                            if (extra.recordId !in selectedIds) selectedIds.add(extra.recordId)
                                                        } else {
                                                            selectedIds.remove(extra.recordId)
                                                        }
                                                    },
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "${extra.workoutType} · ${DateKeys.friendlyTitle(extra.dateKey)}",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    val extraText = SyncedWatchWorkout.formatStepCount(extra.stepsCount)
                                                    val totalText = SyncedWatchWorkout.formatStepCount(extra.totalDaySteps)
                                                    val workoutText = SyncedWatchWorkout.formatStepCount(extra.workoutDaySteps)
                                                    Text(
                                                        text = "$extraText extra steps · ~${extra.durationMinutes} min walking",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                    Text(
                                                        text = if (extra.workoutDaySteps > 0L) {
                                                            "$totalText total − $workoutText in workouts"
                                                        } else {
                                                            "$totalText total steps · No workouts logged"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                    Text(
                                                        text = when {
                                                            extra.hasCalorieUpdate ->
                                                                "${extra.sourceLabel} · Update ${extra.existingCaloriesBurned} → ${extra.caloriesBurned} kcal"
                                                            extra.hasStepsNoteUpdate ->
                                                                "${extra.sourceLabel} · Update step count"
                                                            extra.alreadySynced ->
                                                                "${extra.sourceLabel} · Already synced"
                                                            else ->
                                                                "${extra.sourceLabel} · Net step burn (${userWeightKg.toInt()} kg)"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = when {
                                                            extra.hasUpdate -> MaterialTheme.colorScheme.tertiary
                                                            extra.alreadySynced -> MaterialTheme.colorScheme.primary
                                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                    )
                                                }
                                                Text(
                                                    text = "−${extra.caloriesBurned}\nkcal",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.secondary,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                        }
                                    }
                                }

                                Button(
                                    onClick = { onImportWorkouts(chosen) },
                                    enabled = chosen.isNotEmpty() && !isSaving,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("import_watch_workouts_button"),
                                ) {
                                    if (isSaving) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        val newCount = chosen.count { !it.alreadySynced }
                                        val updateCount = chosen.count { it.hasUpdate }
                                        val totalKcal = chosen.sumOf { it.caloriesBurned }
                                        val buttonLabel = when {
                                            chosen.isEmpty() -> "All workouts & steps up to date"
                                            newCount > 0 && updateCount > 0 ->
                                                "Import $newCount & Update $updateCount (−$totalKcal kcal)"
                                            updateCount > 0 ->
                                                "Update $updateCount Entr${if (updateCount == 1) "y" else "ies"} (−$totalKcal kcal)"
                                            else ->
                                                "Import $newCount Entr${if (newCount == 1) "y" else "ies"} (−$totalKcal kcal)"
                                        }
                                        Text(buttonLabel)
                                    }
                                }
                            }
                        }

                        WatchSyncUiState.Idle -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusCard(title: String, message: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
