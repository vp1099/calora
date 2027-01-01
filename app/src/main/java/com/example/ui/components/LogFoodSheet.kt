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
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import com.example.data.EstimatedFoodItem
import com.example.data.FoodEntry
import com.example.data.MealType
import com.example.data.ScanMode
import com.example.viewmodel.FoodEstimateState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LogFoodSheet(
    dateKey: String,
    existingEntry: FoodEntry? = null,
    estimateState: FoodEstimateState,
    isSaving: Boolean,
    onCalculate: (description: String, mealType: MealType) -> Unit,
    onResetEstimate: () -> Unit,
    onSaveNew: (mealType: MealType, items: List<EstimatedFoodItem>) -> Unit,
    onSaveEdit: (
        entryId: String,
        name: String,
        serving: String,
        mealType: MealType,
        calories: Int,
        protein: Int,
        carbs: Int,
        fat: Int,
        aiEstimated: Boolean,
    ) -> Unit,
    onOpenScanner: ((ScanMode) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val isEditMode = existingEntry != null
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedMealType by remember(existingEntry) {
        mutableStateOf(existingEntry?.mealTypeEnum ?: DateKeys.suggestedMealForNow())
    }
    var descriptionInput by remember(existingEntry) {
        mutableStateOf("")
    }
    var showManualForm by remember(existingEntry) {
        mutableStateOf(isEditMode)
    }

    // Manual / edit fields
    var manualName by remember(existingEntry) { mutableStateOf(existingEntry?.name.orEmpty()) }
    var manualServing by remember(existingEntry) { mutableStateOf(existingEntry?.servingDescription.orEmpty()) }
    var manualCalories by remember(existingEntry) { mutableStateOf(existingEntry?.calories?.toString().orEmpty()) }
    var manualProtein by remember(existingEntry) { mutableStateOf(existingEntry?.proteinGrams?.toString().orEmpty()) }
    var manualCarbs by remember(existingEntry) { mutableStateOf(existingEntry?.carbsGrams?.toString().orEmpty()) }
    var manualFat by remember(existingEntry) { mutableStateOf(existingEntry?.fatGrams?.toString().orEmpty()) }
    var manualError by remember { mutableStateOf<String?>(null) }

    val editableResults = remember { mutableStateListOf<EstimatedFoodItem>() }

    LaunchedEffect(estimateState) {
        if (estimateState is FoodEstimateState.Ready) {
            editableResults.clear()
            editableResults.addAll(estimateState.items)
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
                        text = if (isEditMode) "Edit Food Entry" else "Log Food",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = DateKeys.friendlyTitle(dateKey),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = {
                        onResetEstimate()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("close_food_sheet_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_sheet),
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Meal / Beverage category selector
            Text(
                text = "Category",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MealType.entries.forEach { meal ->
                    FilterChip(
                        selected = selectedMealType == meal,
                        onClick = { selectedMealType = meal },
                        label = { Text(meal.label) },
                        leadingIcon = if (meal == MealType.DRINK) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.LocalCafe,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.testTag("meal_chip_${meal.name.lowercase()}"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (!showManualForm) {
                if (onOpenScanner != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onOpenScanner(ScanMode.LABEL) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("log_food_scan_label_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCodeScanner,
                                contentDescription = stringResource(R.string.cd_scan_food),
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Scan Label", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onOpenScanner(ScanMode.PLATE) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("log_food_scan_plate_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = stringResource(R.string.cd_scan_food),
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Scan Plate", maxLines = 1)
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                OutlinedTextField(
                    value = descriptionInput,
                    onValueChange = { descriptionInput = it },
                    label = {
                        Text(if (selectedMealType == MealType.DRINK) "What did you drink?" else "What did you eat?")
                    },
                    placeholder = {
                        Text(
                            if (selectedMealType == MealType.DRINK) {
                                "e.g., 1 large iced oat latte or 330ml orange juice"
                            } else {
                                "e.g., 2 boiled eggs, sourdough toast, and oat latte"
                            }
                        )
                    },
                    minLines = 2,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("food_description_input"),
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Quick example prompt chips
                val samplePrompts = if (selectedMealType == MealType.DRINK) {
                    listOf(
                        "Iced oat latte",
                        "Masala chai",
                        "Fresh orange juice",
                        "Protein shake",
                    )
                } else {
                    listOf(
                        "2 eggs & toast",
                        "Chicken salad bowl",
                        "Protein smoothie",
                        "Rice, dal & paneer",
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    samplePrompts.forEach { sample ->
                        Surface(
                            onClick = { descriptionInput = sample },
                            shape = RoundedCornerShape(50.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = sample,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = { onCalculate(descriptionInput, selectedMealType) },
                    enabled = descriptionInput.isNotBlank() && estimateState !is FoodEstimateState.Calculating && !isSaving,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("calculate_food_button"),
                ) {
                    if (estimateState is FoodEstimateState.Calculating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Calculating nutrition...")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.calculate_calories))
                    }
                }

                if (estimateState is FoodEstimateState.Error) {
                    Spacer(modifier = Modifier.height(12.dp))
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

                if (editableResults.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(18.dp))
                    val totalCals = editableResults.sumOf { it.calories }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Calculated Items",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "+${formatNumber(totalCals)} kcal",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    editableResults.forEachIndexed { idx, item ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "${item.servingDescription} · P ${item.proteinGrams}g · C ${item.carbsGrams}g · F ${item.fatGrams}g",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = "${item.calories} kcal",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                                IconButton(
                                    onClick = {
                                        if (idx in editableResults.indices) {
                                            editableResults.removeAt(idx)
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.cd_delete_entry),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = { onSaveNew(selectedMealType, editableResults.toList()) },
                        enabled = !isSaving && editableResults.isNotEmpty(),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_calculated_food_button"),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text("${stringResource(R.string.save_entries)} (+${formatNumber(totalCals)} kcal)")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = { showManualForm = true },
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .testTag("switch_manual_food_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Enter calories manually instead")
                }
            } else {
                // Manual add or Edit mode
                OutlinedTextField(
                    value = manualName,
                    onValueChange = { manualName = it; manualError = null },
                    label = {
                        Text(if (selectedMealType == MealType.DRINK) "Beverage name" else "Food name")
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_food_name_input"),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = manualServing,
                        onValueChange = { manualServing = it },
                        label = { Text("Serving size") },
                        placeholder = {
                            Text(if (selectedMealType == MealType.DRINK) "e.g., 350ml" else "e.g., 1 cup")
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = manualCalories,
                        onValueChange = { manualCalories = it.filter { ch -> ch.isDigit() }; manualError = null },
                        label = { Text("Calories (kcal)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_food_calories_input"),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = manualProtein,
                        onValueChange = { manualProtein = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Protein (g)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = manualCarbs,
                        onValueChange = { manualCarbs = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Carbs (g)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = manualFat,
                        onValueChange = { manualFat = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Fat (g)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                }

                if (manualError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = manualError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        val nameClean = manualName.trim()
                        val cals = manualCalories.toIntOrNull()
                        when {
                            nameClean.isEmpty() -> manualError = "Please enter a food name."
                            cals == null || cals < 0 || cals > 15000 -> manualError = "Enter calories between 0 and 15,000."
                            else -> {
                                val protein = manualProtein.toIntOrNull()?.coerceIn(0, 1000) ?: 0
                                val carbs = manualCarbs.toIntOrNull()?.coerceIn(0, 2000) ?: 0
                                val fat = manualFat.toIntOrNull()?.coerceIn(0, 1000) ?: 0
                                val serving = manualServing.trim().ifBlank { "1 serving" }
                                if (existingEntry != null) {
                                    onSaveEdit(
                                        existingEntry.id,
                                        nameClean,
                                        serving,
                                        selectedMealType,
                                        cals,
                                        protein,
                                        carbs,
                                        fat,
                                        false,
                                    )
                                } else {
                                    onSaveNew(
                                        selectedMealType,
                                        listOf(
                                            EstimatedFoodItem(
                                                name = nameClean,
                                                servingDescription = serving,
                                                calories = cals,
                                                proteinGrams = protein,
                                                carbsGrams = carbs,
                                                fatGrams = fat,
                                                suggestedMealType = selectedMealType,
                                                aiEstimated = false,
                                            )
                                        ),
                                    )
                                }
                            }
                        }
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("save_manual_food_button"),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text(if (isEditMode) stringResource(R.string.save_changes) else stringResource(R.string.save_entries))
                    }
                }

                if (!isEditMode) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { showManualForm = false },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Back to auto-calculate")
                    }
                }
            }
        }
    }
}
