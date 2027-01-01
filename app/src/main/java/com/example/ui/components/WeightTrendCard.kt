package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingFlat
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DateKeys
import com.example.data.WeightEntry
import com.example.data.WeightTrendPoint
import com.example.data.WeightTrendRange
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

fun buildWeightTrendPoints(
    entries: List<WeightEntry>,
    range: WeightTrendRange,
): List<WeightTrendPoint> {
    val valid = entries
        .filter { it.dateKey.isNotBlank() && it.weightKg in 20.0..350.0 }
        .sortedBy { it.dateKey }
    if (valid.isEmpty()) return emptyList()

    val shortDateFmt = SimpleDateFormat("MMM d", Locale.getDefault())
    val monthFmt = SimpleDateFormat("MMM", Locale.getDefault())
    val monthYearFmt = SimpleDateFormat("MMM yyyy", Locale.getDefault())

    return when (range) {
        WeightTrendRange.DAILY -> {
            val cutoffKey = DateKeys.addDays(DateKeys.todayKey(), -29)
            val grouped = valid.groupBy { it.dateKey }
            val recentKeys = grouped.keys.filter { it >= cutoffKey }.sorted()
            val chosenKeys = if (recentKeys.isNotEmpty()) recentKeys else grouped.keys.sorted().takeLast(14)
            chosenKeys.map { key ->
                val dayEntries = grouped[key].orEmpty()
                val avg = dayEntries.map { it.weightKg }.average()
                val parsed = DateKeys.parseKey(key)
                WeightTrendPoint(
                    key = key,
                    label = parsed?.let { shortDateFmt.format(it) } ?: key,
                    detailLabel = "${parsed?.let { shortDateFmt.format(it) } ?: key} · ${dayEntries.size} log${if (dayEntries.size == 1) "" else "s"}",
                    weightKg = (avg * 10.0).roundToInt() / 10.0,
                    entryCount = dayEntries.size,
                )
            }
        }

        WeightTrendRange.WEEKLY -> {
            val grouped = linkedMapOf<String, MutableList<WeightEntry>>()
            val weekStarts = mutableMapOf<String, Calendar>()
            valid.forEach { entry ->
                val date = DateKeys.parseKey(entry.dateKey) ?: return@forEach
                val cal = Calendar.getInstance().apply {
                    firstDayOfWeek = Calendar.MONDAY
                    time = date
                    val diffFromMonday = (get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
                    add(Calendar.DAY_OF_YEAR, -diffFromMonday)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val weekKey = String.format(
                    Locale.US,
                    "%04d-%02d-%02d",
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH) + 1,
                    cal.get(Calendar.DAY_OF_MONTH),
                )
                grouped.getOrPut(weekKey) { mutableListOf() }.add(entry)
                weekStarts[weekKey] = cal
            }
            grouped.entries
                .sortedBy { it.key }
                .takeLast(12)
                .map { (weekKey, list) ->
                    val startLabel = weekStarts[weekKey]?.let { shortDateFmt.format(it.time) } ?: weekKey
                    val avg = list.map { it.weightKg }.average()
                    WeightTrendPoint(
                        key = weekKey,
                        label = startLabel,
                        detailLabel = "Week of $startLabel · ${list.size} log${if (list.size == 1) "" else "s"}",
                        weightKg = (avg * 10.0).roundToInt() / 10.0,
                        entryCount = list.size,
                    )
                }
        }

        WeightTrendRange.MONTHLY -> {
            val grouped = valid.groupBy { it.dateKey.take(7) }
            grouped.entries
                .sortedBy { it.key }
                .takeLast(12)
                .map { (monthKey, list) ->
                    val parsed = DateKeys.parseKey("$monthKey-01")
                    val avg = list.map { it.weightKg }.average()
                    WeightTrendPoint(
                        key = monthKey,
                        label = parsed?.let { monthFmt.format(it) } ?: monthKey,
                        detailLabel = "${parsed?.let { monthYearFmt.format(it) } ?: monthKey} · ${list.size} log${if (list.size == 1) "" else "s"}",
                        weightKg = (avg * 10.0).roundToInt() / 10.0,
                        entryCount = list.size,
                    )
                }
        }

        WeightTrendRange.YEARLY -> {
            val grouped = valid.groupBy { it.dateKey.take(4) }
            grouped.entries
                .sortedBy { it.key }
                .takeLast(6)
                .map { (yearKey, list) ->
                    val avg = list.map { it.weightKg }.average()
                    WeightTrendPoint(
                        key = yearKey,
                        label = yearKey,
                        detailLabel = "$yearKey · ${list.size} log${if (list.size == 1) "" else "s"}",
                        weightKg = (avg * 10.0).roundToInt() / 10.0,
                        entryCount = list.size,
                    )
                }
        }
    }
}

@Composable
fun WeightCheckInCard(
    weightEntries: List<WeightEntry>,
    profileWeightKg: Double,
    remindersEnabled: Boolean,
    nextReminderLabel: String?,
    onOpenWeightLog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val todayKey = remember { DateKeys.todayKey() }
    val latest = weightEntries.firstOrNull()
    val loggedToday = latest?.dateKey == todayKey
    val previous = remember(weightEntries) {
        if (weightEntries.size >= 2) weightEntries[1] else null
    }
    val displayWeight = latest?.weightKg ?: profileWeightKg
    val deltaKg = if (latest != null && previous != null) {
        ((latest.weightKg - previous.weightKg) * 10.0).roundToInt() / 10.0
    } else null

    Surface(
        onClick = onOpenWeightLog,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("weight_check_in_card"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MonitorWeight,
                    contentDescription = stringResource(R.string.cd_log_weight),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1f kg", displayWeight),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (deltaKg != null) {
                        DeltaBadge(deltaKg = deltaKg)
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                val subtitle = when {
                    loggedToday -> "Logged today · tap to view trend or add"
                    latest != null -> "Last logged ${DateKeys.friendlyTitle(latest.dateKey)} · tap to log"
                    else -> "Track daily weight & enable random nudges"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (remindersEnabled && !nextReminderLabel.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "Nudge: $nextReminderLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(50.dp),
                color = if (loggedToday) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primary,
            ) {
                Text(
                    text = if (loggedToday) "Update" else "Log",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (loggedToday) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
fun WeightTrendCard(
    entries: List<WeightEntry>,
    healthyRangeKg: Pair<Double, Double>?,
    onLogWeight: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedRange by remember { mutableStateOf(WeightTrendRange.DAILY) }
    val points = remember(entries, selectedRange) { buildWeightTrendPoints(entries, selectedRange) }
    var selectedIndex by remember(selectedRange, points.size) {
        mutableStateOf(if (points.isNotEmpty()) points.lastIndex else -1)
    }

    val currentWeight = points.lastOrNull()?.weightKg
    val firstWeight = points.firstOrNull()?.weightKg
    val periodDelta = if (currentWeight != null && firstWeight != null && points.size >= 2) {
        ((currentWeight - firstWeight) * 10.0).roundToInt() / 10.0
    } else null
    val minWeight = points.minOfOrNull { it.weightKg }
    val maxWeight = points.maxOfOrNull { it.weightKg }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("weight_trend_card"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.MonitorWeight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.weight_tracker_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                FilledTonalButton(
                    onClick = onLogWeight,
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier.testTag("weight_trend_log_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.cd_log_weight),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Log")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(WeightTrendRange.entries) { range ->
                    FilterChip(
                        selected = selectedRange == range,
                        onClick = { selectedRange = range },
                        label = { Text(range.label) },
                        modifier = Modifier.testTag("weight_range_${range.name.lowercase(Locale.US)}"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (points.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MonitorWeight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(30.dp),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No weight logs yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Log your weight daily to unlock your daily, weekly, monthly, and yearly trend graph.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                // KPI Summary Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TrendMetricTile(
                        label = "Latest",
                        value = String.format(Locale.US, "%.1f", currentWeight ?: 0.0),
                        unit = "kg",
                        modifier = Modifier.weight(1f),
                    )
                    TrendMetricTile(
                        label = "Change",
                        value = when {
                            periodDelta == null -> "—"
                            periodDelta > 0.0 -> String.format(Locale.US, "+%.1f", periodDelta)
                            else -> String.format(Locale.US, "%.1f", periodDelta)
                        },
                        unit = if (periodDelta != null) "kg (${selectedRange.label.lowercase(Locale.US)})" else "need 2+ logs",
                        modifier = Modifier.weight(1f),
                    )
                    TrendMetricTile(
                        label = "Min – Max",
                        value = if (minWeight != null && maxWeight != null) {
                            if (minWeight == maxWeight) String.format(Locale.US, "%.1f", minWeight)
                            else String.format(Locale.US, "%.1f–%.1f", minWeight, maxWeight)
                        } else "—",
                        unit = "kg",
                        modifier = Modifier.weight(1.15f),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Selected point readout
                val activePoint = points.getOrNull(selectedIndex) ?: points.last()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = activePoint.detailLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = String.format(Locale.US, "%.1f kg", activePoint.weightKg),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                WeightLineChart(
                    points = points,
                    selectedIndex = selectedIndex.coerceIn(0, points.lastIndex),
                    healthyRangeKg = healthyRangeKg,
                    onSelectPoint = { selectedIndex = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp),
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = points.first().label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (points.size >= 3) {
                        Text(
                            text = points[points.size / 2].label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = points.last().label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (healthyRangeKg != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 12.dp, height = 6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "Healthy BMI band: %.1f–%.1f kg",
                                healthyRangeKg.first,
                                healthyRangeKg.second,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (points.size == 1) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tip: log again on another day to draw your trend line. Tap any point to inspect.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun WeightLineChart(
    points: List<WeightTrendPoint>,
    selectedIndex: Int,
    healthyRangeKg: Pair<Double, Double>?,
    onSelectPoint: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val areaTopColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
    val areaBottomColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.02f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val bandColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.40f)
    val pointSurface = MaterialTheme.colorScheme.surface
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    val rawMin = points.minOf { it.weightKg }
    val rawMax = points.maxOf { it.weightKg }
    val span = (rawMax - rawMin).coerceAtLeast(1.0)
    val chartMin = (rawMin - span * 0.25).coerceAtLeast(20.0)
    val chartMax = rawMax + span * 0.25
    val range = (chartMax - chartMin).coerceAtLeast(1.0)

    Box(modifier = modifier) {
        // Y-axis reference labels
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .height(176.dp)
                .padding(vertical = 2.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = String.format(Locale.US, "%.1f", chartMax),
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = String.format(Locale.US, "%.1f", (chartMin + chartMax) / 2.0),
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = String.format(Locale.US, "%.1f", chartMin),
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .padding(start = 42.dp, top = 8.dp, bottom = 8.dp, end = 8.dp)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        if (points.size == 1) {
                            onSelectPoint(0)
                        } else {
                            val stepX = size.width.toFloat() / (points.size - 1).coerceAtLeast(1)
                            val index = (offset.x / stepX).roundToInt().coerceIn(0, points.lastIndex)
                            onSelectPoint(index)
                        }
                    }
                },
        ) {
            fun yFor(weight: Double): Float {
                val fraction = ((weight - chartMin) / range).toFloat().coerceIn(0f, 1f)
                return size.height - fraction * size.height
            }

            // Healthy BMI shaded band if visible in the current vertical range
            if (healthyRangeKg != null) {
                val bandTopKg = healthyRangeKg.second.coerceIn(chartMin, chartMax)
                val bandBottomKg = healthyRangeKg.first.coerceIn(chartMin, chartMax)
                if (bandTopKg > bandBottomKg) {
                    val topY = yFor(bandTopKg)
                    val bottomY = yFor(bandBottomKg)
                    drawRect(
                        color = bandColor,
                        topLeft = Offset(0f, topY),
                        size = androidx.compose.ui.geometry.Size(size.width, bottomY - topY),
                    )
                }
            }

            // Dashed gridlines
            listOf(0f, 0.5f, 1f).forEach { frac ->
                val y = size.height * frac
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                )
            }

            val offsets = points.mapIndexed { idx, pt ->
                val x = if (points.size == 1) size.width / 2f
                else (idx.toFloat() / (points.size - 1).toFloat()) * size.width
                Offset(x, yFor(pt.weightKg))
            }

            if (offsets.size >= 2) {
                val linePath = Path().apply {
                    moveTo(offsets.first().x, offsets.first().y)
                    for (i in 1 until offsets.size) {
                        val prev = offsets[i - 1]
                        val curr = offsets[i]
                        val midX = (prev.x + curr.x) / 2f
                        cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                    }
                }
                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(offsets.last().x, size.height)
                    lineTo(offsets.first().x, size.height)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(listOf(areaTopColor, areaBottomColor)),
                )
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(
                        width = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }

            offsets.forEachIndexed { idx, pt ->
                val isSelected = idx == selectedIndex
                if (isSelected) {
                    drawLine(
                        color = lineColor.copy(alpha = 0.35f),
                        start = Offset(pt.x, 0f),
                        end = Offset(pt.x, size.height),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                    )
                    drawCircle(
                        color = lineColor.copy(alpha = 0.22f),
                        radius = 10.dp.toPx(),
                        center = pt,
                    )
                }
                drawCircle(
                    color = pointSurface,
                    radius = if (isSelected) 6.dp.toPx() else 4.dp.toPx(),
                    center = pt,
                )
                drawCircle(
                    color = lineColor,
                    radius = if (isSelected) 4.dp.toPx() else 2.5.dp.toPx(),
                    center = pt,
                )
            }
        }
    }
}

@Composable
private fun TrendMetricTile(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DeltaBadge(deltaKg: Double) {
    val (icon, tint, container) = when {
        deltaKg < -0.05 -> Triple(
            Icons.Rounded.TrendingDown,
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer,
        )
        deltaKg > 0.05 -> Triple(
            Icons.Rounded.TrendingUp,
            MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.secondaryContainer,
        )
        else -> Triple(
            Icons.Rounded.TrendingFlat,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceVariant,
        )
    }
    val text = when {
        abs(deltaKg) < 0.05 -> "0.0"
        deltaKg > 0 -> String.format(Locale.US, "+%.1f", deltaKg)
        else -> String.format(Locale.US, "%.1f", deltaKg)
    }
    Surface(
        shape = RoundedCornerShape(50.dp),
        color = container,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = "$text kg",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = tint,
            )
        }
    }
}
