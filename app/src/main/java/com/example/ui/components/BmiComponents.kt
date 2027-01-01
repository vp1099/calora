package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.BmiAssessment
import com.example.data.BmiCategory
import com.example.ui.theme.AmberBurn
import com.example.ui.theme.CoralEnergy
import com.example.ui.theme.ForestBright
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.ProteinBlue

@Composable
fun BmiStatusCard(
    assessment: BmiAssessment,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    showFullSuggestion: Boolean = true,
) {
    val accentColor = when (assessment.category) {
        BmiCategory.UNDERWEIGHT -> ProteinBlue
        BmiCategory.HEALTHY -> ForestBright
        BmiCategory.OVERWEIGHT -> AmberBurn
        BmiCategory.OBESE -> CoralEnergy
    }
    val pillBg = accentColor.copy(alpha = 0.14f)

    val clickMod = if (onClick != null) {
        Modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
    } else {
        Modifier
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .then(clickMod)
            .testTag("bmi_status_card"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(pillBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (assessment.category.isHealthy) Icons.Rounded.CheckCircle else Icons.Rounded.MonitorWeight,
                            contentDescription = "BMI status",
                            tint = accentColor,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Body Mass Index (BMI)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = assessment.verdictTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = String.format("%.1f", assessment.bmi),
                        style = MaterialTheme.typography.headlineMedium,
                        color = accentColor,
                        fontWeight = FontWeight.Bold,
                    )
                    Surface(
                        color = pillBg,
                        shape = RoundedCornerShape(50.dp),
                    ) {
                        Text(
                            text = assessment.category.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            BmiSpectrumBar(
                bmi = assessment.bmi,
                healthyMin = assessment.guideline.healthyMin,
                healthyMax = assessment.guideline.healthyMax,
                overweightMax = assessment.guideline.overweightMax,
                markerColor = accentColor,
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Under <${assessment.guideline.healthyMin}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Healthy ${assessment.guideline.healthyMin}–${assessment.guideline.healthyMax}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ForestDeep,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "High >${assessment.guideline.overweightMax}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Healthy weight range + regional guideline metadata
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Healthy weight for ${assessment.heightCm.toInt()} cm",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${formatDecimal(assessment.healthyWeightMinKg)} – ${formatDecimal(assessment.healthyWeightMaxKg)} kg",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = assessment.country.ifBlank { "Global" },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${assessment.age} yrs · ${if (assessment.guideline.healthyMax < 23.5) "Asian cutoff" else "WHO cutoff"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (showFullSuggestion) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = accentColor.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TipsAndUpdates,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = assessment.suggestion,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                if (assessment.ageNote != null) {
                    Spacer(modifier = Modifier.height(8.dp))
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
                            text = assessment.ageNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "BMI is a general screening tool based on ${assessment.guideline.displayName}. Consult a healthcare provider for personal medical advice.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
private fun BmiSpectrumBar(
    bmi: Double,
    healthyMin: Double,
    healthyMax: Double,
    overweightMax: Double,
    markerColor: Color,
) {
    val scaleMin = 13.0
    val scaleMax = 38.0
    val range = scaleMax - scaleMin

    fun toFraction(value: Double): Float =
        ((value.coerceIn(scaleMin, scaleMax) - scaleMin) / range).toFloat()

    val fHealthyStart = toFraction(healthyMin)
    val fHealthyEnd = toFraction(healthyMax)
    val fOverEnd = toFraction(overweightMax)
    val fMarker = toFraction(bmi)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp),
    ) {
        val barHeight = 9.dp.toPx()
        val barTop = (size.height - barHeight) / 2f
        val gap = 2.dp.toPx()
        val totalW = size.width
        val radius = CornerRadius(barHeight / 2f, barHeight / 2f)

        val seg1W = (totalW * fHealthyStart - gap).coerceAtLeast(0f)
        val seg2Start = totalW * fHealthyStart
        val seg2W = (totalW * (fHealthyEnd - fHealthyStart) - gap).coerceAtLeast(0f)
        val seg3Start = totalW * fHealthyEnd
        val seg3W = (totalW * (fOverEnd - fHealthyEnd) - gap).coerceAtLeast(0f)
        val seg4Start = totalW * fOverEnd
        val seg4W = (totalW - seg4Start).coerceAtLeast(0f)

        drawRoundRect(
            color = ProteinBlue.copy(alpha = 0.72f),
            topLeft = Offset(0f, barTop),
            size = Size(seg1W, barHeight),
            cornerRadius = radius,
        )
        drawRoundRect(
            color = ForestBright.copy(alpha = 0.88f),
            topLeft = Offset(seg2Start, barTop),
            size = Size(seg2W, barHeight),
            cornerRadius = radius,
        )
        drawRoundRect(
            color = AmberBurn.copy(alpha = 0.85f),
            topLeft = Offset(seg3Start, barTop),
            size = Size(seg3W, barHeight),
            cornerRadius = radius,
        )
        drawRoundRect(
            color = CoralEnergy.copy(alpha = 0.85f),
            topLeft = Offset(seg4Start, barTop),
            size = Size(seg4W, barHeight),
            cornerRadius = radius,
        )

        val markerX = (totalW * fMarker).coerceIn(8.dp.toPx(), totalW - 8.dp.toPx())
        drawCircle(
            color = Color.White,
            radius = 9.dp.toPx(),
            center = Offset(markerX, size.height / 2f),
        )
        drawCircle(
            color = markerColor,
            radius = 6.dp.toPx(),
            center = Offset(markerX, size.height / 2f),
        )
    }
}

@Composable
fun BmiSetupPromptCard(
    onSetupClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onSetupClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        modifier = modifier
            .fillMaxWidth()
            .testTag("bmi_setup_prompt_card"),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccessibilityNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Calculate your BMI & healthy range",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Add age, height, weight & country for personalized targets.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                )
            }
            Text(
                text = "Set up",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private fun formatDecimal(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else String.format("%.1f", value)
