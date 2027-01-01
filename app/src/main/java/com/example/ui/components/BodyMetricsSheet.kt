package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BmiCalculator
import com.example.data.UserProfile

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyMetricsSheet(
    userProfile: UserProfile,
    isSaving: Boolean,
    onSave: (age: Int, heightCm: Double, weightKg: Double, country: String) -> Unit,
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
    var countryMenuExpanded by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val resolvedHeightCm = if (useFeetInches) {
        val ft = feetInput.toIntOrNull()
        val inch = inchesInput.toIntOrNull() ?: 0
        if (ft != null && ft in 1..8 && inch in 0..11) BmiCalculator.feetInchesToCm(ft, inch) else null
    } else {
        heightCmInput.toDoubleOrNull()
    }

    val liveAssessment = remember(ageInput, weightInput, resolvedHeightCm, countryInput, userProfile.dailyCalorieGoal) {
        val age = ageInput.toIntOrNull()
        val weight = weightInput.toDoubleOrNull()
        if (age != null && weight != null && resolvedHeightCm != null) {
            BmiCalculator.calculate(
                weightKg = weight,
                heightCm = resolvedHeightCm,
                age = age,
                country = countryInput,
                dailyCalorieGoal = userProfile.dailyCalorieGoal,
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
                        text = "Your Body Profile & BMI",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = "We use your country to pick the right healthy BMI range.",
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
                    when {
                        age == null || age !in 5..120 -> validationError = "Enter a valid age between 5 and 120."
                        resolvedHeightCm == null || resolvedHeightCm !in 50.0..260.0 ->
                            validationError = "Enter a valid height (50–260 cm)."
                        weight == null || weight !in 20.0..350.0 ->
                            validationError = "Enter a valid weight (20–350 kg)."
                        countryClean.isEmpty() -> validationError = "Please enter or select your country."
                        else -> onSave(age, resolvedHeightCm, weight, countryClean)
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
                    Text("Save & Track BMI")
                }
            }
        }
    }
}
