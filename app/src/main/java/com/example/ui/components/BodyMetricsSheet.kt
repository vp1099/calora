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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ActivityLevel
import com.example.data.BiologicalSex
import com.example.data.BmiCalculator
import com.example.data.BmrCalculator
import com.example.data.UserProfile
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BodyMetricsSheet(
    userProfile: UserProfile,
    isSaving: Boolean,
    onSave: (
        age: Int,
        heightCm: Double,
        weightKg: Double,
        country: String,
        sex: BiologicalSex,
        activityLevel: ActivityLevel,
        weightToLoseKg: Double,
        weeklyLossPaceKg: Double,
        updatedDailyGoal: Int,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var ageInput by remember(userProfile.age) {
        mutableStateOf(if (userProfile.age > 0) userProfile.age.toString() else "")
    }
    var weightInput by remember(userProfile.weightKg) {
        mutableStateOf(
            if (userProfile.weightKg % 1.0 == 0.0) userProfile.weightKg.toInt().toString()
            else userProfile.weightKg.toString()
        )
    }
    var selectedSex by remember(userProfile.sex) {
        mutableStateOf(userProfile.sexEnum)
    }
    var selectedActivity by remember(userProfile.activityLevel) {
        mutableStateOf(userProfile.activityLevelEnum)
    }
    var weightToLoseInput by remember(userProfile.weightToLoseKg) {
        mutableStateOf(
            if (userProfile.weightToLoseKg <= 0.0) "0"
            else if (userProfile.weightToLoseKg % 1.0 == 0.0) userProfile.weightToLoseKg.toInt().toString()
            else String.format(Locale.US, "%.1f", userProfile.weightToLoseKg)
        )
    }
    var selectedPaceKg by remember(userProfile.weeklyLossPaceKg) {
        mutableDoubleStateOf(userProfile.weeklyLossPaceKg.coerceIn(0.25, 1.0))
    }
    var applyCalculatedGoal by remember { mutableStateOf(true) }

    var useFeetInches by remember { mutableStateOf(false) }
    var heightCmInput by remember(userProfile.heightCm) {
        mutableStateOf(
            if (userProfile.heightCm > 0) {
                if (userProfile.heightCm % 1.0 == 0.0) userProfile.heightCm.toInt().toString()
                else String.format(Locale.US, "%.1f", userProfile.heightCm)
            } else ""
        )
    }
    var feetInput by remember(userProfile.heightCm) {
        mutableStateOf(
            if (userProfile.heightCm > 0) BmiCalculator.cmToFeetInches(userProfile.heightCm).first.toString() else ""
        )
    }
    var inchesInput by remember(userProfile.heightCm) {
        mutableStateOf(
            if (userProfile.heightCm > 0) BmiCalculator.cmToFeetInches(userProfile.heightCm).second.toString() else ""
        )
    }
    var countryInput by remember(userProfile.country) {
        mutableStateOf(userProfile.country)
    }
    var countryMenuExpanded by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val resolvedHeightCm = if (useFeetInches) {
        val ft = feetInput.toIntOrNull()
        val inch = inchesInput.toIntOrNull() ?: 0
        if (ft != null && ft in 1..8 && inch in 0..11) BmiCalculator.feetInchesToCm(ft, inch) else null
    } else {
        heightCmInput.toDoubleOrNull()
    }

    val parsedLossKg = weightToLoseInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    val liveBmrAssessment = remember(
        ageInput,
        weightInput,
        resolvedHeightCm,
        selectedSex,
        selectedActivity,
        parsedLossKg,
        selectedPaceKg,
    ) {
        val age = ageInput.toIntOrNull()
        val weight = weightInput.toDoubleOrNull()
        val sex = selectedSex
        if (age != null && weight != null && resolvedHeightCm != null && sex != null) {
            BmrCalculator.calculate(
                weightKg = weight,
                heightCm = resolvedHeightCm,
                age = age,
                sex = sex,
                activityLevel = selectedActivity,
                weightToLoseKg = parsedLossKg,
                weeklyLossPaceKg = selectedPaceKg,
            )
        } else {
            null
        }
    }

    val liveAssessment = remember(
        ageInput,
        weightInput,
        resolvedHeightCm,
        countryInput,
        liveBmrAssessment,
        applyCalculatedGoal,
        userProfile.dailyCalorieGoal,
    ) {
        val age = ageInput.toIntOrNull()
        val weight = weightInput.toDoubleOrNull()
        val targetGoal = if (applyCalculatedGoal && liveBmrAssessment != null) {
            liveBmrAssessment.recommendedDailyTarget
        } else {
            userProfile.dailyCalorieGoal
        }
        if (age != null && weight != null && resolvedHeightCm != null) {
            BmiCalculator.calculate(
                weightKg = weight,
                heightCm = resolvedHeightCm,
                age = age,
                country = countryInput,
                dailyCalorieGoal = targetGoal,
            )
        } else {
            null
        }
    }

    val filteredCountries = remember(countryInput) {
        val query = countryInput.trim().lowercase()
        if (query.isEmpty()) BmiCalculator.COMMON_COUNTRIES
        else BmiCalculator.COMMON_COUNTRIES.filter { it.lowercase().contains(query) }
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
                .navigationBarsPadding()
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Body Profile, BMI & BMR",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = "Calculate your daily base burn, BMI range, and weight-loss target.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_sheet),
                    )
                }
            }

            // Biological Sex selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Sex (for BMR calculation)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BiologicalSex.entries.forEach { sex ->
                        FilterChip(
                            selected = selectedSex == sex,
                            onClick = {
                                selectedSex = sex
                                validationError = null
                            },
                            label = { Text(sex.label) },
                            modifier = Modifier.testTag("sheet_sex_${sex.name.lowercase(Locale.US)}"),
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = ageInput,
                    onValueChange = { ageInput = it.filter { ch -> ch.isDigit() }.take(3); validationError = null },
                    label = { Text("Age (yrs)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sheet_age_input"),
                )
                OutlinedTextField(
                    value = weightInput,
                    onValueChange = { weightInput = it.filter { ch -> ch.isDigit() || ch == '.' }; validationError = null },
                    label = { Text("Weight (kg)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sheet_weight_input"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Height",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !useFeetInches,
                        onClick = {
                            if (useFeetInches && resolvedHeightCm != null) {
                                heightCmInput = String.format(Locale.US, "%.1f", resolvedHeightCm)
                            }
                            useFeetInches = false
                        },
                        label = { Text("cm") },
                    )
                    FilterChip(
                        selected = useFeetInches,
                        onClick = {
                            if (!useFeetInches) {
                                heightCmInput.toDoubleOrNull()?.let { cm ->
                                    val (f, i) = BmiCalculator.cmToFeetInches(cm)
                                    feetInput = f.toString()
                                    inchesInput = i.toString()
                                }
                            }
                            useFeetInches = true
                        },
                        label = { Text("ft / in") },
                    )
                }
            }

            if (!useFeetInches) {
                OutlinedTextField(
                    value = heightCmInput,
                    onValueChange = { heightCmInput = it.filter { ch -> ch.isDigit() || ch == '.' }; validationError = null },
                    label = { Text("Height (cm)") },
                    placeholder = { Text("e.g., 175") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sheet_height_cm_input"),
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = feetInput,
                        onValueChange = { feetInput = it.filter { ch -> ch.isDigit() }.take(1); validationError = null },
                        label = { Text("Feet") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = inchesInput,
                        onValueChange = { inchesInput = it.filter { ch -> ch.isDigit() }.take(2); validationError = null },
                        label = { Text("Inches") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            ExposedDropdownMenuBox(
                expanded = countryMenuExpanded,
                onExpandedChange = { countryMenuExpanded = it },
            ) {
                OutlinedTextField(
                    value = countryInput,
                    onValueChange = {
                        countryInput = it.take(80)
                        countryMenuExpanded = true
                        validationError = null
                    },
                    label = { Text("Country") },
                    placeholder = { Text("e.g., India, United States") },
                    singleLine = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = countryMenuExpanded) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryEditable)
                        .fillMaxWidth()
                        .testTag("sheet_country_input"),
                )
                if (filteredCountries.isNotEmpty()) {
                    ExposedDropdownMenu(
                        expanded = countryMenuExpanded,
                        onDismissRequest = { countryMenuExpanded = false },
                    ) {
                        filteredCountries.take(8).forEach { country ->
                            DropdownMenuItem(
                                text = { Text(country) },
                                onClick = {
                                    countryInput = country
                                    countryMenuExpanded = false
                                    validationError = null
                                },
                            )
                        }
                    }
                }
            }

            // Activity level selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Daily activity level (for base burn)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ActivityLevel.entries.forEach { level ->
                        FilterChip(
                            selected = selectedActivity == level,
                            onClick = { selectedActivity = level },
                            label = { Text(level.label) },
                            modifier = Modifier.testTag("sheet_activity_${level.name.lowercase(Locale.US)}"),
                        )
                    }
                }
                Text(
                    text = selectedActivity.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Weight to lose input + pace
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "How much weight do you want to lose?",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = weightToLoseInput,
                    onValueChange = { raw ->
                        val filtered = raw.filter { ch -> ch.isDigit() || ch == '.' }
                        if (filtered.count { it == '.' } <= 1 && filtered.length <= 5) {
                            weightToLoseInput = filtered
                            validationError = null
                        }
                    },
                    label = { Text("Weight to lose (kg)") },
                    placeholder = { Text("0 to maintain") },
                    suffix = { Text("kg") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sheet_weight_to_lose_input"),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BmrCalculator.WEIGHT_LOSS_PRESETS_KG.forEach { preset ->
                        val label = if (preset == 0.0) "Maintain" else "−${preset.toInt()} kg"
                        val textVal = if (preset == 0.0) "0" else preset.toInt().toString()
                        FilterChip(
                            selected = parsedLossKg == preset,
                            onClick = { weightToLoseInput = textVal; validationError = null },
                            label = { Text(label) },
                        )
                    }
                }

                if (parsedLossKg > 0.0) {
                    Text(
                        text = "Weekly loss pace",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        BmrCalculator.PACE_OPTIONS_KG_PER_WEEK.forEach { pace ->
                            FilterChip(
                                selected = selectedPaceKg == pace,
                                onClick = { selectedPaceKg = pace },
                                label = { Text("$pace kg/wk") },
                                modifier = Modifier.testTag("sheet_pace_${(pace * 100).toInt()}"),
                            )
                        }
                    }
                }
            }

            if (liveBmrAssessment != null) {
                BmrStatusCard(assessment = liveBmrAssessment)

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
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
                                text = "Apply as daily calorie goal",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Set target to ${formatNumber(liveBmrAssessment.recommendedDailyTarget)} kcal/day",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = applyCalculatedGoal,
                            onCheckedChange = { applyCalculatedGoal = it },
                            modifier = Modifier.testTag("sheet_apply_bmr_goal_switch"),
                        )
                    }
                }
            }

            if (liveAssessment != null) {
                BmiStatusCard(
                    assessment = liveAssessment,
                    showFullSuggestion = true,
                )
            }

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Button(
                onClick = {
                    val age = ageInput.toIntOrNull()
                    val weight = weightInput.toDoubleOrNull()
                    val countryClean = countryInput.trim()
                    val sex = selectedSex
                    val loss = weightToLoseInput.trim().ifEmpty { "0" }.toDoubleOrNull()
                    when {
                        sex == null -> validationError = "Please select Male or Female to calculate BMR."
                        age == null || age !in 5..120 -> validationError = "Enter a valid age between 5 and 120."
                        resolvedHeightCm == null || resolvedHeightCm !in 50.0..260.0 ->
                            validationError = "Enter a valid height (50–260 cm)."
                        weight == null || weight !in 20.0..350.0 ->
                            validationError = "Enter a valid weight (20–350 kg)."
                        countryClean.isEmpty() -> validationError = "Please enter or select your country."
                        loss == null || loss < 0.0 || loss > 150.0 ->
                            validationError = "Enter a weight-loss amount between 0 and 150 kg."
                        loss >= weight - 19.0 ->
                            validationError = "Target weight must remain at least 20 kg."
                        else -> {
                            val calculated = BmrCalculator.calculate(
                                weightKg = weight,
                                heightCm = resolvedHeightCm,
                                age = age,
                                sex = sex,
                                activityLevel = selectedActivity,
                                weightToLoseKg = loss,
                                weeklyLossPaceKg = selectedPaceKg,
                            )
                            val updatedGoal = if (applyCalculatedGoal && calculated != null) {
                                calculated.recommendedDailyTarget
                            } else {
                                userProfile.dailyCalorieGoal
                            }
                            onSave(
                                age,
                                resolvedHeightCm,
                                weight,
                                countryClean,
                                sex,
                                selectedActivity,
                                loss,
                                selectedPaceKg,
                                updatedGoal,
                            )
                        }
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_body_metrics_button"),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    val label = if (applyCalculatedGoal && liveBmrAssessment != null) {
                        "Save & Set ${formatNumber(liveBmrAssessment.recommendedDailyTarget)} kcal/day"
                    } else {
                        "Save Body Profile"
                    }
                    Text(label)
                }
            }
        }
    }
}
