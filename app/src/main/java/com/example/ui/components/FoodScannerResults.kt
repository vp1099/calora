package com.example.ui.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.EstimatedFoodItem
import com.example.data.MealType
import com.example.data.ScannedLabelResult
import com.example.data.ScannedPlateItem
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabelScanResultSection(
    result: ScannedLabelResult,
    selectedMealType: MealType,
    isSaving: Boolean,
    onSave: (EstimatedFoodItem) -> Unit,
) {
    val defaultGrams = remember(result) {
        if (result.servingSizeGrams % 1.0 == 0.0) result.servingSizeGrams.toInt().toString()
        else String.format(Locale.US, "%.1f", result.servingSizeGrams)
    }
    var gramsInput by remember(result) { mutableStateOf(defaultGrams) }
    var productNameInput by remember(result) { mutableStateOf(result.productName) }
    var gramsError by remember { mutableStateOf<String?>(null) }

    val parsedGrams = gramsInput.toDoubleOrNull()?.takeIf { it > 0.0 && it <= 5000.0 }
    val scaledPreview = remember(result, parsedGrams, selectedMealType, productNameInput) {
        parsedGrams?.let { g ->
            result.copy(productName = productNameInput.trim().ifBlank { result.productName })
                .toEstimatedFoodItem(gramsConsumed = g, mealType = selectedMealType)
        }
    }

    val isDrink = selectedMealType == MealType.DRINK
    val unitSuffix = if (isDrink) "ml" else "g"
    val serving = result.servingSizeGrams.takeIf { it > 0 } ?: 100.0
    val presetOptions = remember(serving, isDrink) {
        if (isDrink) {
            listOf(
                "1 srv" to serving,
                "200ml" to 200.0,
                "250ml" to 250.0,
                "330ml" to 330.0,
                "500ml" to 500.0,
            ).distinctBy { it.second.toInt() }.take(5)
        } else {
            listOf(
                "½ srv" to (serving * 0.5),
                "1 srv" to serving,
                "2 srv" to (serving * 2.0),
                "50g" to 50.0,
                "100g" to 100.0,
                "150g" to 150.0,
            ).distinctBy { it.second.toInt() }.take(5)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Extracted product header + per-100g reference card
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ReceiptLong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Nutrition Label Extracted",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }

                OutlinedTextField(
                    value = productNameInput,
                    onValueChange = { productNameInput = it.take(120) },
                    label = { Text("Product name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scanned_product_name_input"),
                )

                Text(
                    text = "Per 100$unitSuffix · ${result.basisNote}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MiniNutrientPill("Calories", "${formatNutrient(result.caloriesPer100g)} kcal")
                    MiniNutrientPill("Protein", "${formatNutrient(result.proteinPer100g)}g")
                    MiniNutrientPill("Carbs", "${formatNutrient(result.carbsPer100g)}g")
                    MiniNutrientPill("Fat", "${formatNutrient(result.fatPer100g)}g")
                }

                if (result.fiberPer100g > 0 || result.sugarPer100g > 0 || result.sodiumMgPer100g > 0) {
                    val extras = buildList {
                        if (result.fiberPer100g > 0) add("Fiber ${formatNutrient(result.fiberPer100g)}g")
                        if (result.sugarPer100g > 0) add("Sugar ${formatNutrient(result.sugarPer100g)}g")
                        if (result.sodiumMgPer100g > 0) add("Sodium ${result.sodiumMgPer100g.toInt()}mg")
                    }.joinToString(" · ")
                    Text(
                        text = extras,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (result.ingredientsSummary.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Ingredients",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = result.ingredientsSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (result.notes.isNotBlank()) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = result.notes,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Grams eaten prompt
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Scale,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = if (isDrink) "How many ml did you drink?" else "How many grams did you eat?",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }

                OutlinedTextField(
                    value = gramsInput,
                    onValueChange = { value ->
                        gramsInput = value.filter { ch -> ch.isDigit() || ch == '.' }.take(6)
                        gramsError = null
                    },
                    label = { Text(if (isDrink) "Volume drunk (ml)" else "Amount eaten (grams)") },
                    suffix = { Text(unitSuffix) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("grams_eaten_input"),
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    presetOptions.forEach { (label, grams) ->
                        val gText = if (grams % 1.0 == 0.0) grams.toInt().toString() else String.format(Locale.US, "%.1f", grams)
                        FilterChip(
                            selected = gramsInput == gText,
                            onClick = {
                                gramsInput = gText
                                gramsError = null
                            },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }

                if (gramsError != null) {
                    Text(
                        text = gramsError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (scaledPreview != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "Your portion (${scaledPreview.servingDescription})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "P ${scaledPreview.proteinGrams}g · C ${scaledPreview.carbsGrams}g · F ${scaledPreview.fatGrams}g",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            Text(
                                text = "+${formatNumber(scaledPreview.calories)} kcal",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                val g = parsedGrams
                if (g == null) {
                    gramsError = if (isDrink) {
                        "Enter a valid volume between 1 and 5,000 ml."
                    } else {
                        "Enter a valid weight between 1 and 5,000 grams."
                    }
                } else {
                    val item = result.copy(productName = productNameInput.trim().ifBlank { result.productName })
                        .toEstimatedFoodItem(gramsConsumed = g, mealType = selectedMealType)
                    onSave(item)
                }
            },
            enabled = !isSaving,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("save_scanned_label_button"),
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                )
            } else {
                val kcalLabel = scaledPreview?.let { " (+${formatNumber(it.calories)} kcal)" }.orEmpty()
                Text("${stringResource(R.string.save_entries)}$kcalLabel")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlateScanResultSection(
    mealSummary: String,
    portionNote: String,
    items: List<ScannedPlateItem>,
    selectedMealType: MealType,
    isSaving: Boolean,
    onUpdateMultiplier: (index: Int, multiplier: Double) -> Unit,
    onRemoveItem: (index: Int) -> Unit,
    onSave: (List<EstimatedFoodItem>) -> Unit,
) {
    val totalCalories = items.sumOf { it.scaledCalories }
    val totalProtein = items.sumOf { it.scaledProtein }
    val totalCarbs = items.sumOf { it.scaledCarbs }
    val totalFat = items.sumOf { it.scaledFat }
    val multipliers = listOf(0.5, 1.0, 1.5, 2.0)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = mealSummary,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "P ${totalProtein}g · C ${totalCarbs}g · F ${totalFat}g",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (portionNote.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = portionNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "+${formatNumber(totalCalories)}\nkcal",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Text(
            text = "Adjust portion size or remove items",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        items.forEachIndexed { index, item ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "~${item.scaledGrams}g (${item.servingDescription})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "P ${item.scaledProtein}g · C ${item.scaledCarbs}g · F ${item.scaledFat}g" +
                                    if (item.confidenceNote.isNotBlank()) " · ${item.confidenceNote}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = "${item.scaledCalories} kcal",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        IconButton(onClick = { onRemoveItem(index) }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete_entry),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(end = 10.dp, top = 4.dp),
                    ) {
                        multipliers.forEach { mult ->
                            val label = if (mult % 1.0 == 0.0) "${mult.toInt()}×" else "${mult}×"
                            FilterChip(
                                selected = item.quantityMultiplier == mult,
                                onClick = { onUpdateMultiplier(index, mult) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Button(
            onClick = { onSave(items.map { it.toEstimatedFoodItem(selectedMealType) }) },
            enabled = !isSaving && items.isNotEmpty(),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("save_scanned_plate_button"),
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                )
            } else {
                Text("${stringResource(R.string.save_entries)} (+${formatNumber(totalCalories)} kcal)")
            }
        }
    }
}

@Composable
private fun MiniNutrientPill(label: String, value: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatNutrient(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.US, "%.1f", value)
