package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.data.WeightEntry
import com.example.ui.components.BmiStatusCard
import com.example.ui.components.BmrStatusCard
import com.example.ui.components.WeightCheckInCard
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GoalsScreen(
    userProfile: UserProfile,
    weightEntries: List<WeightEntry>,
    remindersEnabled: Boolean,
    nextReminderLabel: String?,
    userEmail: String?,
    hasExistingProfile: Boolean,
    trackedDaysCount: Int,
    streakDays: Int,
    isSaving: Boolean,
    onSavePreferences: (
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
    ) -> Unit,
    onOpenWeightLog: () -> Unit,
    onOpenWatchSync: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var goalInput by remember(userProfile.dailyCalorieGoal) {
        mutableStateOf(userProfile.dailyCalorieGoal.toString())
    }
    var weightInput by remember(userProfile.weightKg) {
        mutableStateOf(
            if (userProfile.weightKg % 1.0 == 0.0) userProfile.weightKg.toInt().toString()
            else userProfile.weightKg.toString()
        )
    }
    var ageInput by remember(userProfile.age) {
        mutableStateOf(if (userProfile.age > 0) userProfile.age.toString() else "")
    }
    var useFeetInches by remember { mutableStateOf(false) }
    var heightCmInput by remember(userProfile.heightCm) {
        mutableStateOf(
            if (userProfile.heightCm > 0) {
                if (userProfile.heightCm % 1.0 == 0.0) userProfile.heightCm.toInt().toString()
                else String.format("%.1f", userProfile.heightCm)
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
    var countryMenuExpanded by remember { mutableStateOf(false) }
    var nameInput by remember(userProfile.displayName) {
        mutableStateOf(userProfile.displayName)
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }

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
        } else null
    }

    val liveBmiAssessment = remember(ageInput, weightInput, resolvedHeightCm, countryInput, goalInput) {
        val age = ageInput.toIntOrNull()
        val weight = weightInput.toDoubleOrNull()
        val goal = goalInput.toIntOrNull()?.coerceIn(500, 10000) ?: userProfile.dailyCalorieGoal
        if (age != null && weight != null && resolvedHeightCm != null) {
            BmiCalculator.calculate(
                weightKg = weight,
                heightCm = resolvedHeightCm,
                age = age,
                country = countryInput,
                dailyCalorieGoal = goal,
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

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column {
                Text(
                    text = "Personal Targets",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.nav_goals),
                    style = MaterialTheme.typography.headlineLarge,
                )
            }

            // Account card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userProfile.displayName.ifBlank { "Calora Member" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (!userEmail.isNullOrBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "$trackedDaysCount days logged · $streakDays-day streak",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // Live BMR & Target Preview Card
            if (liveBmrAssessment != null) {
                BmrStatusCard(
                    assessment = liveBmrAssessment,
                    currentDailyGoal = goalInput.toIntOrNull(),
                    onApplyTarget = { target ->
                        goalInput = target.toString()
                        errorMessage = null
                    },
                )
            }

            // Live BMI Preview Card
            if (liveBmiAssessment != null) {
                BmiStatusCard(
                    assessment = liveBmiAssessment,
                    showFullSuggestion = true,
                )
            }

            // Goal & Biometrics Form
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it.take(100) },
                        label = { Text("Display name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Flag,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Daily net calorie goal",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    OutlinedTextField(
                        value = goalInput,
                        onValueChange = { goalInput = it.filter { ch -> ch.isDigit() }; errorMessage = null },
                        label = { Text("Target kcal / day") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("goal_calories_input"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1600, 1800, 2000, 2400).forEach { preset ->
                            FilterChip(
                                selected = goalInput == preset.toString(),
                                onClick = { goalInput = preset.toString(); errorMessage = null },
                                label = { Text("$preset") },
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.MonitorWeight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Body metrics (BMI, BMR & workout burn)",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Sex (for BMR)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BiologicalSex.entries.forEach { sex ->
                                FilterChip(
                                    selected = selectedSex == sex,
                                    onClick = { selectedSex = sex; errorMessage = null },
                                    label = { Text(sex.label) },
                                    modifier = Modifier.testTag("goals_sex_${sex.name.lowercase(Locale.US)}"),
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = ageInput,
                            onValueChange = { value ->
                                ageInput = value.filter { ch -> ch.isDigit() }.take(3)
                                errorMessage = null
                            },
                            label = { Text("Age (yrs)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("age_input"),
                        )
                        OutlinedTextField(
                            value = weightInput,
                            onValueChange = { value ->
                                weightInput = value.filter { ch -> ch.isDigit() || ch == '.' }
                                errorMessage = null
                            },
                            label = { Text("Weight (kg)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("weight_kg_input"),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.AccessibilityNew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Height",
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !useFeetInches,
                                onClick = {
                                    if (useFeetInches && resolvedHeightCm != null) {
                                        heightCmInput = String.format("%.1f", resolvedHeightCm)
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
                            onValueChange = { value ->
                                heightCmInput = value.filter { ch -> ch.isDigit() || ch == '.' }
                                errorMessage = null
                            },
                            label = { Text("Height (cm)") },
                            placeholder = { Text("e.g., 175") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("height_cm_input"),
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = feetInput,
                                onValueChange = { value ->
                                    feetInput = value.filter { ch -> ch.isDigit() }.take(1)
                                    errorMessage = null
                                },
                                label = { Text("Feet") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("height_feet_input"),
                            )
                            OutlinedTextField(
                                value = inchesInput,
                                onValueChange = { value ->
                                    inchesInput = value.filter { ch -> ch.isDigit() }.take(2)
                                    errorMessage = null
                                },
                                label = { Text("Inches") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("height_inches_input"),
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Country (for regional BMI guideline)",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    ExposedDropdownMenuBox(
                        expanded = countryMenuExpanded,
                        onExpandedChange = { countryMenuExpanded = it },
                    ) {
                        OutlinedTextField(
                            value = countryInput,
                            onValueChange = { value ->
                                countryInput = value.take(80)
                                countryMenuExpanded = true
                                errorMessage = null
                            },
                            label = { Text("Country") },
                            placeholder = { Text("e.g., India, United States") },
                            singleLine = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = countryMenuExpanded) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryEditable)
                                .fillMaxWidth()
                                .testTag("country_input"),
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
                                            errorMessage = null
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // Activity level & weight-loss goal for BMR target
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Daily activity level",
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
                                    modifier = Modifier.testTag("goals_activity_${level.name.lowercase(Locale.US)}"),
                                )
                            }
                        }
                        Text(
                            text = selectedActivity.description,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    OutlinedTextField(
                        value = weightToLoseInput,
                        onValueChange = { raw ->
                            val filtered = raw.filter { ch -> ch.isDigit() || ch == '.' }
                            if (filtered.count { it == '.' } <= 1 && filtered.length <= 5) {
                                weightToLoseInput = filtered
                                errorMessage = null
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
                            .testTag("goals_weight_to_lose_input"),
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
                                onClick = { weightToLoseInput = textVal; errorMessage = null },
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
                                )
                            }
                        }
                    }

                    if (errorMessage != null) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    Button(
                        onClick = {
                            val goal = goalInput.toIntOrNull()
                            val weight = weightInput.toDoubleOrNull()
                            val rawAge = ageInput.trim()
                            val age = if (rawAge.isEmpty()) null else rawAge.toIntOrNull()
                            val hasHeightInput = if (useFeetInches) {
                                feetInput.isNotBlank() || inchesInput.isNotBlank()
                            } else {
                                heightCmInput.isNotBlank()
                            }
                            val countryClean = countryInput.trim().takeIf { it.isNotEmpty() }
                            val loss = weightToLoseInput.trim().ifEmpty { "0" }.toDoubleOrNull()

                            when {
                                goal == null || goal < 500 || goal > 10000 ->
                                    errorMessage = "Daily calorie goal must be between 500 and 10,000 kcal."
                                weight == null || weight < 20.0 || weight > 350.0 ->
                                    errorMessage = "Body weight must be between 20 and 350 kg."
                                rawAge.isNotEmpty() && (age == null || age !in 5..120) ->
                                    errorMessage = "Age must be between 5 and 120."
                                hasHeightInput && (resolvedHeightCm == null || resolvedHeightCm !in 50.0..260.0) ->
                                    errorMessage = "Height must be between 50 and 260 cm."
                                countryClean != null && countryClean.length > 80 ->
                                    errorMessage = "Country name must be 80 characters or fewer."
                                loss == null || loss < 0.0 || loss > 150.0 ->
                                    errorMessage = "Weight to lose must be between 0 and 150 kg."
                                loss >= weight - 19.0 ->
                                    errorMessage = "Target weight must remain at least 20 kg."
                                else -> onSavePreferences(
                                    goal,
                                    weight,
                                    age,
                                    if (hasHeightInput) resolvedHeightCm else null,
                                    countryClean,
                                    selectedSex,
                                    selectedActivity,
                                    loss,
                                    selectedPaceKg,
                                    nameInput.trim(),
                                    hasExistingProfile,
                                )
                            }
                        },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_goals_button"),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text(stringResource(R.string.save_goals))
                        }
                    }
                }
            }

            // Daily Weight & Random Nudge Card
            WeightCheckInCard(
                weightEntries = weightEntries,
                profileWeightKg = userProfile.weightKg,
                remindersEnabled = remindersEnabled,
                nextReminderLabel = nextReminderLabel,
                onOpenWeightLog = onOpenWeightLog,
            )

            // Connected Pixel Watch / Health Connect Card
            Surface(
                onClick = onOpenWatchSync,
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("goals_watch_sync_card"),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(MaterialTheme.colorScheme.secondary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Watch,
                            contentDescription = stringResource(R.string.cd_sync_watch),
                            tint = MaterialTheme.colorScheme.onSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.watch_sync_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            text = "Pull workouts & calories burned via Health Connect",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                        )
                    }
                    Text(
                        text = "Sync",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }

            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sign_out_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.sign_out))
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
