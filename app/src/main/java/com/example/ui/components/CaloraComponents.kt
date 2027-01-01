package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.DailySummary
import com.example.ui.theme.CoralEnergy
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.ForestTint

@Composable
fun NetCalorieHeroCard(
    summary: DailySummary,
    modifier: Modifier = Modifier,
) {
    val goal = summary.goalCalories.coerceAtLeast(1)
    val rawRatio = (summary.netCalories.coerceAtLeast(0).toFloat() / goal.toFloat()).coerceIn(0f, 1.15f)
    val animatedSweep by animateFloatAsState(
        targetValue = rawRatio.coerceIn(0f, 1f) * 260f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "net_calorie_arc",
    )
    val isOver = summary.isOverGoal
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_summary_accent_1798783356067)
    } else {
        null
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = ForestDeep,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            AsyncImage(
                model = R.drawable.img_summary_accent_1798783356067,
                contentDescription = null,
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                alpha = 0.36f,
                modifier = Modifier.matchParentSize(),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ForestDeep.copy(alpha = 0.72f),
                                ForestDeep.copy(alpha = 0.90f),
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier.size(210.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeWidth = 14.dp.toPx()
                        val inset = strokeWidth / 2f + 6.dp.toPx()
                        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                        val topLeft = Offset(inset, inset)

                        // Track arc
                        drawArc(
                            color = Color.White.copy(alpha = 0.16f),
                            startAngle = 140f,
                            sweepAngle = 260f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                        )

                        // Active progress arc
                        val activeColor = if (isOver) CoralEnergy else Color(0xFF8BE0B5)
                        if (animatedSweep > 0.5f) {
                            drawArc(
                                color = activeColor,
                                startAngle = 140f,
                                sweepAngle = animatedSweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.net_calories).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = formatNumber(summary.netCalories),
                            style = MaterialTheme.typography.displayLarge,
                            color = Color.White,
                        )
                        Text(
                            text = "kcal",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val badgeColor = if (isOver) CoralEnergy else Color(0xFF8BE0B5)
                        val statusText = if (isOver) {
                            "${formatNumber(summary.netCalories - goal)} ${stringResource(R.string.over_goal)}"
                        } else {
                            "${formatNumber(summary.remainingCalories)} ${stringResource(R.string.remaining)}"
                        }
                        Surface(
                            color = badgeColor.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(50.dp),
                        ) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isOver) Color(0xFFFFC1B3) else Color(0xFFD6FAEA),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Breakdown Equation: Intake - Burned = Net (vs Goal)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HeroMetricColumn(
                        label = stringResource(R.string.food_intake),
                        value = formatNumber(summary.totalIntake),
                        dotColor = Color(0xFF8BE0B5),
                    )
                    Text(
                        text = "−",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White.copy(alpha = 0.5f),
                    )
                    HeroMetricColumn(
                        label = stringResource(R.string.workout_burn),
                        value = formatNumber(summary.totalBurned),
                        dotColor = CoralEnergy,
                    )
                    Text(
                        text = "|",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.25f),
                    )
                    HeroMetricColumn(
                        label = stringResource(R.string.daily_goal),
                        value = formatNumber(summary.goalCalories),
                        dotColor = Color.White.copy(alpha = 0.7f),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMetricColumn(
    label: String,
    value: String,
    dotColor: Color,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.76f),
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
        )
    }
}

@Composable
fun MacroProgressStrip(
    proteinGrams: Int,
    carbsGrams: Int,
    fatGrams: Int,
    goalCalories: Int,
    modifier: Modifier = Modifier,
) {
    // Practical balanced macro targets derived from daily calorie goal (25% P / 45% C / 30% F)
    val proteinTarget = ((goalCalories * 0.25f) / 4f).toInt().coerceAtLeast(50)
    val carbsTarget = ((goalCalories * 0.45f) / 4f).toInt().coerceAtLeast(100)
    val fatTarget = ((goalCalories * 0.30f) / 9f).toInt().coerceAtLeast(35)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            MacroBarItem(
                label = "Protein",
                grams = proteinGrams,
                target = proteinTarget,
                color = com.example.ui.theme.ProteinBlue,
                modifier = Modifier.weight(1f),
            )
            MacroBarItem(
                label = "Carbs",
                grams = carbsGrams,
                target = carbsTarget,
                color = com.example.ui.theme.CarbsAmber,
                modifier = Modifier.weight(1f),
            )
            MacroBarItem(
                label = "Fat",
                grams = fatGrams,
                target = fatTarget,
                color = com.example.ui.theme.FatPlum,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MacroBarItem(
    label: String,
    grams: Int,
    target: Int,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val progress by animateFloatAsState(
        targetValue = (grams.toFloat() / target.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(450),
        label = "macro_$label",
    )
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "${grams}g",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(50.dp))
                .background(color.copy(alpha = 0.16f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(7.dp)
                    .clip(RoundedCornerShape(50.dp))
                    .background(color)
            )
        }
    }
}

@Composable
fun AutoCalcPill(
    isAiEstimated: Boolean,
    modifier: Modifier = Modifier,
) {
    val container = if (isAiEstimated) ForestTint else MaterialTheme.colorScheme.surfaceVariant
    val content = if (isAiEstimated) ForestDeep else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier,
        color = container,
        shape = RoundedCornerShape(50.dp),
    ) {
        Text(
            text = if (isAiEstimated) stringResource(R.string.ai_badge) else stringResource(R.string.manual_badge),
            style = MaterialTheme.typography.labelSmall,
            color = content,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

fun formatNumber(value: Int): String = String.format("%,d", value)
