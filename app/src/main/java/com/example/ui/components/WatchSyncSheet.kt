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
import com.example.viewmodel.WatchSyncUiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WatchSyncSheet(
    userWeightKg: Double,
    syncState: WatchSyncUiState,
    autoSyncEnabled: Boolean,
    lastSyncedMs: Long,
    isSaving: Boolean,
    onToggleAutoSync: (Boolean) -> Unit,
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
            val granted = client != null && HealthConnectSyncManager.hasAllPermissions(client)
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
                syncState.workouts
                    .filter { !it.alreadySynced }
                    .map { it.recordId }
            )
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        val allGranted = granted.containsAll(HealthConnectSyncManager.REQUIRED_PERMISSIONS)
        hasPermissions = allGranted
        if (allGranted) {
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
                                text = "Calora reads your exercise sessions and active calories burned from Health Connect (where Pixel Watch / Fitbit saves workouts).",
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
                            if (syncState.workouts.isEmpty()) {
                                StatusCard(
                                    title = "No workouts found in the last ${syncState.daysBack} day${if (syncState.daysBack == 1) "" else "s"}",
                                    message = "Record a workout on your Pixel Watch, wait for Fitbit to sync, and ensure Fitbit → Health Connect sync is enabled.",
                                )
                            } else {
                                val selectable = syncState.workouts.filter { !it.alreadySynced }
                                val chosen = selectable.filter { it.recordId in selectedIds }

                                Text(
                                    text = "${syncState.workouts.size} workout${if (syncState.workouts.size == 1) "" else "s"} found · ${chosen.size} selected",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                syncState.workouts.forEach { workout ->
                                    val isChecked = !workout.alreadySynced && workout.recordId in selectedIds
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
                                                enabled = !workout.alreadySynced,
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
                                                Text(
                                                    text = "${DateKeys.friendlyTitle(workout.dateKey)} · ${workout.startTimeLabel} · ${workout.durationMinutes} min",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Text(
                                                    text = buildString {
                                                        append(workout.sourceLabel)
                                                        if (workout.alreadySynced) append(" · Already synced")
                                                        else if (workout.caloriesFromWatch) append(" · Watch kcal")
                                                        else append(" · MET est. (${userWeightKg.toInt()} kg)")
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (workout.alreadySynced) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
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
                                        val totalKcal = chosen.sumOf { it.caloriesBurned }
                                        Text(
                                            if (chosen.isEmpty()) "All workouts already synced"
                                            else "Import ${chosen.size} Workout${if (chosen.size == 1) "" else "s"} (−$totalKcal kcal)"
                                        )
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
