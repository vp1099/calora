package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DailySummary
import com.example.data.DateKeys
import com.example.data.WeightEntry
import com.example.ui.components.WeightTrendCard
import com.example.ui.components.formatNumber

@Composable
fun HistoryScreen(
    allHistory: List<DailySummary>,
    weightEntries: List<WeightEntry>,
    healthyRangeKg: Pair<Double, Double>?,
    goalCalories: Int,
    trackedDaysCount: Int,
    streakDays: Int,
    rangeDays: Int,
    onRangeChange: (Int) -> Unit,
    onOpenDay: (String) -> Unit,
    onOpenWeightLog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val historyMap = remember(allHistory) { allHistory.associateBy { it.dateKey } }
    val chartKeys = remember(rangeDays) { DateKeys.recentKeys(rangeDays) }
    val chartDays = remember(chartKeys, historyMap, goalCalories) {
        chartKeys.map { key ->
            historyMap[key] ?: DailySummary(
                dateKey = key,
                foodEntries = emptyList(),
                workouts = emptyList(),
                totalIntake = 0,
                totalBurned = 0,
                netCalories = 0,
                totalProtein = 0,
                totalCarbs = 0,
                totalFat = 0,
                totalWorkoutMinutes = 0,
                goalCalories = goalCalories,
            )
        }
    }

    val activeChartDays = remember(chartDays) { chartDays.filter { it.hasActivity } }
    val avgNet = if (activeChartDays.isNotEmpty()) activeChartDays.sumOf { it.netCalories } / activeChartDays.size else 0
    val avgBurned = if (activeChartDays.isNotEmpty()) activeChartDays.sumOf { it.totalBurned } / activeChartDays.size else 0

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "history_title") {
                Column {
                    Text(
                        text = "Calorie Archive",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.nav_history),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }

            // Summary KPI Row
            item(key = "history_kpis") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HistoryStatTile(
                        label = "Avg Net",
                        value = "${formatNumber(avgNet)}",
                        unit = "kcal/day",
                        modifier = Modifier.weight(1f),
                    )
                    HistoryStatTile(
                        label = "Avg Burn",
                        value = "${formatNumber(avgBurned)}",
                        unit = "kcal/day",
                        modifier = Modifier.weight(1f),
                    )
                    HistoryStatTile(
                        label = "Streak",
                        value = "$streakDays",
                        unit = "day${if (streakDays == 1) "" else "s"}",
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Range Filter Chips + Chart
            item(key = "history_chart") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Timeline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Net Calories vs Goal",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            Text(
                                text = "Goal ${formatNumber(goalCalories)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(7, 14, 30).forEach { days ->
                                FilterChip(
                                    selected = rangeDays == days,
                                    onClick = { onRangeChange(days) },
                                    label = { Text("${days}D") },
                                    modifier = Modifier.testTag("history_range_${days}d"),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        NetCalorieBarChart(
                            days = chartDays,
                            goalCalories = goalCalories,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = DateKeys.fullDateLabel(chartKeys.first()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = DateKeys.friendlyTitle(chartKeys.last()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Weight Trend Graph (Daily / Weekly / Monthly / Yearly)
            item(key = "weight_trend") {
                WeightTrendCard(
                    entries = weightEntries,
                    healthyRangeKg = healthyRangeKg,
                    onLogWeight = onOpenWeightLog,
                )
            }

            item(key = "history_list_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Daily Log Archive",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = "$trackedDaysCount day${if (trackedDaysCount == 1) "" else "s"} stored",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (allHistory.isEmpty()) {
                item(key = "history_empty") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(34.dp),
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.empty_history_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.empty_history_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(allHistory, key = { it.dateKey }) { day ->
                    HistoryDayRow(
                        summary = day,
                        onClick = { onOpenDay(day.dateKey) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryStatTile(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NetCalorieBarChart(
    days: List<DailySummary>,
    goalCalories: Int,
    modifier: Modifier = Modifier,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val overColor = MaterialTheme.colorScheme.secondary
    val emptyColor = MaterialTheme.colorScheme.surfaceVariant
    val goalLineColor = MaterialTheme.colorScheme.outline

    Canvas(modifier = modifier) {
        if (days.isEmpty()) return@Canvas
        val maxVal = maxOf(goalCalories, days.maxOfOrNull { it.netCalories } ?: 0, 1000).toFloat() * 1.12f
        val chartHeight = size.height
        val barSlot = size.width / days.size.toFloat()
        val barWidth = (barSlot * 0.56f).coerceIn(4.dp.toPx(), 26.dp.toPx())

        // Goal dashed reference line
        val goalY = chartHeight - (goalCalories.toFloat() / maxVal) * chartHeight
        drawLine(
            color = goalLineColor,
            start = Offset(0f, goalY),
            end = Offset(size.width, goalY),
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
        )

        days.forEachIndexed { index, summary ->
            val centerX = barSlot * index + barSlot / 2f
            val x = centerX - barWidth / 2f
            val value = summary.netCalories.coerceAtLeast(0).toFloat()
            val barHeight = if (summary.hasActivity && value > 0f) {
                ((value / maxVal) * chartHeight).coerceAtLeast(6.dp.toPx())
            } else {
                4.dp.toPx()
            }
            val color = when {
                !summary.hasActivity -> emptyColor
                summary.isOverGoal -> overColor
                else -> primaryColor
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x, chartHeight - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
private fun HistoryDayRow(
    summary: DailySummary,
    onClick: () -> Unit,
) {
    val isOver = summary.isOverGoal
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("history_day_row_${summary.dateKey}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = DateKeys.friendlyTitle(summary.dateKey),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = DateKeys.fullDateLabel(summary.dateKey),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "In ${formatNumber(summary.totalIntake)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "Burn ${formatNumber(summary.totalBurned)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    Text(
                        text = "${summary.foodEntries.size} meal${if (summary.foodEntries.size == 1) "" else "s"} · ${summary.workouts.size} workout${if (summary.workouts.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatNumber(summary.netCalories),
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (isOver) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "net kcal",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
