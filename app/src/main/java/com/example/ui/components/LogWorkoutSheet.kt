package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DateKeys
import com.example.data.WorkoutEntry
import com.example.data.WorkoutIntensity
import com.example.viewmodel.WorkoutEstimateState

private val POPULAR_WORKOUTS = listOf(
    "Running",
    "Walking",
    "Strength Training",
    "Cycling",
    "HIIT",
    "Yoga",
    "Swimming",
    "Sports",
)

private val QUICK_DURATIONS = listOf(15, 30, 45, 60, 90)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LogWorkoutSheet(
    dateKey: String,
    userWeightKg: Double,
    existingWorkout: WorkoutEntry? = null,
    estimateState: WorkoutEstimateState,
    isSaving: Boolean,
    onCalculateBurn: (workoutType: String, durationMinutes: Int, intensity: WorkoutIntensity, weightKg: Double) -> Unit,
    onResetEstimate: () -> Unit,
    onSaveWorkout: (
        existingId: String?,
        workoutType: String,
        durationMinutes: Int,
        intensity: WorkoutIntensity,
        caloriesBurned: Int,
        notes: String?,
        aiEstimated: Boolean,
    ) -> Unit,
    onOpenWatchSync: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditMode = existingWorkout != null

    var workoutType by remember(existingWorkout) { mutableStateOf(existingWorkout?.workoutType.orEmpty()) }
    var durationInput by remember(existingWorkout) { mutableStateOf(existingWorkout?.durationMinutes?.toString() ?: "30") }
    var intensity by remember(existingWorkout) { mutableStateOf(existingWorkout?.intensityEnum ?: WorkoutIntensity.MODERATE) }
    var caloriesInput by remember(existingWorkout) { mutableStateOf(existingWorkout?.caloriesBurned?.toString().orEmpty()) }
    var notesInput by remember(existingWorkout) { mutableStateOf(existingWorkout?.notes.orEmpty()) }
    var isAiCalculated by remember(existingWorkout) { mutableStateOf(existingWorkout?.aiEstimated ?: false) }
    var summaryNote by remember { mutableStateOf<String?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(estimateState) {
        if (estimateState is WorkoutEstimateState.Ready) {
            caloriesInput = estimateState.estimate.caloriesBurned.toString()
            summaryNote = estimateState.estimate.summaryNote
            isAiCalculated = true
            validationError = null
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            onResetEstimate()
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
                .padding(bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = if (isEditMode) "Edit Workout" else "Log Workout",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = "${DateKeys.friendlyTitle(dateKey)} · Using ${userWeightKg.toInt()} kg body weight",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = {
                        onResetEstimate()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("close_workout_sheet_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_sheet),
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (!isEditMode && onOpenWatchSync != null) {
                OutlinedButton(
                    onClick = onOpenWatchSync,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("workout_sheet_sync_watch_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Watch,
                        contentDescription = stringResource(R.string.cd_sync_watch),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sync from Pixel Watch")
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            Text(
                text = "Workout type",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                POPULAR_WORKOUTS.forEach { preset ->
                    FilterChip(
                        selected = workoutType.equals(preset, ignoreCase = true),
                        onClick = {
                            workoutType = preset
                            validationError = null
                        },
                        label = { Text(preset) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = workoutType,
                onValueChange = { workoutType = it; validationError = null },
                label = { Text("Workout name or activity") },
                placeholder = { Text("e.g., Treadmill incline walk, Badminton") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("workout_type_input"),
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Workout time (minutes)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = durationInput,
                    onValueChange = { durationInput = it.filter { ch -> ch.isDigit() }; validationError = null },
                    label = { Text("Minutes") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .width(116.dp)
                        .testTag("workout_duration_input"),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    QUICK_DURATIONS.forEach { mins ->
                        FilterChip(
                            selected = durationInput == mins.toString(),
                            onClick = { durationInput = mins.toString(); validationError = null },
                            label = { Text("${mins}m") },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Intensity",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WorkoutIntensity.entries.forEach { level ->
                    FilterChip(
                        selected = intensity == level,
                        onClick = { intensity = level },
                        label = { Text(level.label) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = {
                    val duration = durationInput.toIntOrNull()
                    when {
                        workoutType.isBlank() -> validationError = "Enter or select your workout type."
                        duration == null || duration < 1 || duration > 720 -> validationError = "Enter workout time between 1 and 720 minutes."
                        else -> onCalculateBurn(workoutType, duration, intensity, userWeightKg)
                    }
                },
                enabled = estimateState !is WorkoutEstimateState.Calculating && !isSaving,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("calculate_workout_button"),
            ) {
                if (estimateState is WorkoutEstimateState.Calculating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onSecondary,
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Calculating burn...")
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.calculate_burn))
                }
            }

            if (estimateState is WorkoutEstimateState.Error) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = estimateState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            if (!summaryNote.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = summaryNote.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = caloriesInput,
                onValueChange = {
                    caloriesInput = it.filter { ch -> ch.isDigit() }
                    isAiCalculated = false
                    validationError = null
                },
                label = { Text("Calories burned (kcal)") },
                placeholder = { Text("Auto-calculated or enter manually") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("workout_calories_input"),
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = notesInput,
                onValueChange = { notesInput = it.take(240) },
                label = { Text("Notes (optional)") },
                placeholder = { Text("e.g., 5 km pace, PR sets") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            if (validationError != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    val cleanType = workoutType.trim()
                    val duration = durationInput.toIntOrNull()
                    val burned = caloriesInput.toIntOrNull()
                    when {
                        cleanType.isEmpty() -> validationError = "Enter a workout type."
                        duration == null || duration < 1 || duration > 720 -> validationError = "Duration must be 1–720 min."
                        burned == null || burned < 0 || burned > 10000 -> validationError = "Calculate or enter calories burned (0–10,000)."
                        else -> onSaveWorkout(
                            existingWorkout?.id,
                            cleanType,
                            duration,
                            intensity,
                            burned,
                            notesInput.trim().takeIf { it.isNotEmpty() },
                            isAiCalculated,
                        )
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_workout_button"),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    val labelBurn = caloriesInput.toIntOrNull()?.let { " (-${formatNumber(it)} kcal)" }.orEmpty()
                    Text(
                        text = if (isEditMode) stringResource(R.string.save_changes)
                        else "${stringResource(R.string.save_entries)}$labelBurn",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
