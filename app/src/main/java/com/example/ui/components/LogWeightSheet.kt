package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DateKeys
import com.example.data.WeightEntry
import com.example.notifications.WeightReminderScheduler
import com.example.notifications.WeightReminderState
import com.example.notifications.WeightReminderWindow
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogWeightSheet(
    initialDateKey: String,
    currentWeightKg: Double,
    recentEntries: List<WeightEntry>,
    reminderState: WeightReminderState,
    isSaving: Boolean,
    onSaveWeight: (dateKey: String, weightKg: Double, note: String?) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onReminderStateChanged: (WeightReminderState) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val todayKey = remember { DateKeys.todayKey() }

    var selectedDateKey by remember(initialDateKey) {
        mutableStateOf(if (initialDateKey <= todayKey) initialDateKey else todayKey)
    }
    var weightInput by remember(currentWeightKg) {
        mutableStateOf(String.format(Locale.US, "%.1f", currentWeightKg.coerceIn(20.0, 350.0)))
    }
    var noteInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var permissionMessage by remember { mutableStateOf<String?>(null) }
    var pendingTestNudge by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            permissionMessage = null
            if (pendingTestNudge) {
                pendingTestNudge = false
                WeightReminderScheduler.showNudgeNotification(context)
            } else {
                val updated = WeightReminderScheduler.setEnabled(context, true, reminderState.window)
                onReminderStateChanged(updated)
            }
        } else {
            pendingTestNudge = false
            permissionMessage = "Allow notifications in Android settings to receive daily weight nudges."
            val updated = WeightReminderScheduler.setEnabled(context, false, reminderState.window)
            onReminderStateChanged(updated)
        }
    }

    val parsedWeight = weightInput.toDoubleOrNull()
    val previousEntry = remember(recentEntries, selectedDateKey) {
        recentEntries.firstOrNull { it.dateKey < selectedDateKey } ?: recentEntries.firstOrNull()
    }
    val deltaFromPrev = if (parsedWeight != null && previousEntry != null && parsedWeight in 20.0..350.0) {
        ((parsedWeight - previousEntry.weightKg) * 10.0).roundToInt() / 10.0
    } else null

    fun adjustWeight(step: Double) {
        val base = weightInput.toDoubleOrNull() ?: currentWeightKg
        val next = ((base + step).coerceIn(20.0, 350.0) * 10.0).roundToInt() / 10.0
        weightInput = String.format(Locale.US, "%.1f", next)
        errorMessage = null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MonitorWeight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.weight_log_action),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = DateKeys.fullDateLabel(selectedDateKey),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Date selector
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = { selectedDateKey = DateKeys.addDays(selectedDateKey, -1) },
                        modifier = Modifier.testTag("weight_prev_day_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.cd_previous_day),
                        )
                    }
                    Text(
                        text = DateKeys.friendlyTitle(selectedDateKey),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    IconButton(
                        onClick = {
                            val next = DateKeys.addDays(selectedDateKey, 1)
                            if (next <= todayKey) selectedDateKey = next
                        },
                        enabled = selectedDateKey < todayKey,
                        modifier = Modifier.testTag("weight_next_day_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.cd_next_day),
                        )
                    }
                }
            }

            // Weight input & steppers
            OutlinedTextField(
                value = weightInput,
                onValueChange = { raw ->
                    val filtered = raw.filter { it.isDigit() || it == '.' }
                    if (filtered.count { it == '.' } <= 1 && filtered.length <= 6) {
                        weightInput = filtered
                        errorMessage = null
                    }
                },
                label = { Text("Weight (kg)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("weight_log_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(-0.5, -0.1, 0.1, 0.5).forEach { step ->
                    val label = if (step > 0) String.format(Locale.US, "+%.1f", step)
                    else String.format(Locale.US, "%.1f", step)
                    OutlinedButton(
                        onClick = { adjustWeight(step) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Text(label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            if (deltaFromPrev != null && previousEntry != null) {
                val deltaText = when {
                    deltaFromPrev > 0 -> String.format(Locale.US, "+%.1f kg", deltaFromPrev)
                    else -> String.format(Locale.US, "%.1f kg", deltaFromPrev)
                }
                Text(
                    text = "$deltaText compared to ${DateKeys.friendlyTitle(previousEntry.dateKey)} (${String.format(Locale.US, "%.1f kg", previousEntry.weightKg)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = noteInput,
                onValueChange = { noteInput = it.take(160) },
                label = { Text("Optional note") },
                placeholder = { Text("e.g., Morning, before breakfast") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("weight_log_note_input"),
            )

            if (errorMessage != null) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Button(
                onClick = {
                    val value = weightInput.toDoubleOrNull()
                    if (value == null || value !in 20.0..350.0) {
                        errorMessage = "Enter a valid weight between 20 and 350 kg."
                    } else {
                        onSaveWeight(
                            selectedDateKey,
                            value,
                            noteInput.trim().takeIf { it.isNotEmpty() },
                        )
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_weight_button"),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text("Save Weight")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Random Daily Reminder Nudge Settings
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = if (reminderState.enabled) Icons.Rounded.NotificationsActive
                                else Icons.Rounded.NotificationsNone,
                                contentDescription = null,
                                tint = if (reminderState.enabled) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.weight_reminder_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = if (reminderState.enabled) {
                                        "Next: ${WeightReminderScheduler.formatNextReminderLabel(reminderState.nextTriggerMs)}"
                                    } else {
                                        "Get nudged once a day at a random time"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(
                            checked = reminderState.enabled,
                            onCheckedChange = { enable ->
                                permissionMessage = null
                                if (enable) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !WeightReminderScheduler.canPostNotifications(context)
                                    ) {
                                        pendingTestNudge = false
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        val updated = WeightReminderScheduler.setEnabled(context, true, reminderState.window)
                                        onReminderStateChanged(updated)
                                    }
                                } else {
                                    val updated = WeightReminderScheduler.setEnabled(context, false, reminderState.window)
                                    onReminderStateChanged(updated)
                                }
                            },
                            modifier = Modifier.testTag("weight_nudge_switch"),
                        )
                    }

                    if (permissionMessage != null) {
                        Text(
                            text = permissionMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    if (reminderState.enabled) {
                        Text(
                            text = "Random time window",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(WeightReminderWindow.entries) { window ->
                                FilterChip(
                                    selected = reminderState.window == window,
                                    onClick = {
                                        val updated = WeightReminderScheduler.setWindow(context, window)
                                        onReminderStateChanged(updated)
                                    },
                                    label = { Text(window.label) },
                                    modifier = Modifier.testTag("weight_window_${window.id}"),
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !WeightReminderScheduler.canPostNotifications(context)
                                ) {
                                    pendingTestNudge = true
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    WeightReminderScheduler.showNudgeNotification(context)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("test_weight_nudge_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Send test nudge")
                        }
                    }
                }
            }

            // Recent entries
            if (recentEntries.isNotEmpty()) {
                Text(
                    text = "Recent Check-Ins",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    recentEntries.take(7).forEach { entry ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${DateKeys.friendlyTitle(entry.dateKey)} · ${String.format(Locale.US, "%.1f kg", entry.weightKg)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    val sub = buildString {
                                        append(DateKeys.fullDateLabel(entry.dateKey))
                                        if (entry.note.isNotBlank()) {
                                            append(" · ")
                                            append(entry.note)
                                        }
                                    }
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteEntry(entry.id) },
                                    modifier = Modifier.testTag("delete_weight_entry_${entry.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.cd_delete_entry),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
