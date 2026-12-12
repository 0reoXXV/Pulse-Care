package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BloodPressureReading
import com.example.model.BpStatus
import com.example.model.HouseholdProfile
import com.example.model.classifyBloodPressure
import com.example.ui.components.BpStatusBadge
import com.example.ui.theme.TabularReadingStyle
import com.example.ui.theme.VitalCoral
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private data class DayBucket(
    val dayStartMillis: Long,
    val shortLabel: String,
    val fullDateLabel: String,
    val readings: List<BloodPressureReading>,
) {
    val avgSys: Float? = if (readings.isNotEmpty()) readings.map { it.systolic }.average().toFloat() else null
    val avgDia: Float? = if (readings.isNotEmpty()) readings.map { it.diastolic }.average().toFloat() else null
    val avgPulse: Int? = readings.mapNotNull { if (it.pulse > 0L) it.pulse else null }
        .takeIf { it.isNotEmpty() }?.average()?.roundToInt()
}

@Composable
fun TrendsScreen(
    activeProfile: HouseholdProfile?,
    profileReadings: List<BloodPressureReading>,
    modifier: Modifier = Modifier,
) {
    var weekOffset by remember { mutableIntStateOf(0) } // 0 = current 7-day window
    var showThirtyDayWindow by remember { mutableStateOf(false) }
    var selectedBucketIndex by remember(weekOffset, showThirtyDayWindow, activeProfile?.id) {
        mutableStateOf<Int?>(null)
    }

    val buckets = remember(profileReadings, weekOffset, showThirtyDayWindow) {
        buildDayBuckets(
            readings = profileReadings,
            daysCount = if (showThirtyDayWindow) 30 else 7,
            offsetPeriods = weekOffset
        )
    }

    val windowStart = buckets.firstOrNull()?.dayStartMillis ?: System.currentTimeMillis()
    val windowEnd = (buckets.lastOrNull()?.dayStartMillis ?: System.currentTimeMillis()) + 24L * 3600L * 1000L - 1L
    val windowReadings = remember(profileReadings, windowStart, windowEnd) {
        profileReadings.filter { it.effectiveTimestampMillis in windowStart..windowEnd }
    }

    val periodRangeLabel = remember(buckets) {
        if (buckets.isEmpty()) ""
        else {
            val fmt = SimpleDateFormat("MMM d", Locale.getDefault())
            "${fmt.format(Date(buckets.first().dayStartMillis))} – ${fmt.format(Date(buckets.last().dayStartMillis))}"
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (showThirtyDayWindow) "30-Day Trend" else "Weekly Summary",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = activeProfile?.let { "${it.name} · $periodRangeLabel" } ?: periodRangeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = !showThirtyDayWindow,
                        onClick = { showThirtyDayWindow = false; weekOffset = 0 },
                        label = { Text("7D") }
                    )
                    FilterChip(
                        selected = showThirtyDayWindow,
                        onClick = { showThirtyDayWindow = true; weekOffset = 0 },
                        label = { Text("30D") }
                    )
                }
            }
        }

        // Weekly / Period Navigation & Trend Chart Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(24.dp),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { weekOffset -= 1 }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Previous period"
                            )
                        }
                        Text(
                            text = when {
                                weekOffset == 0 && !showThirtyDayWindow -> "This Week ($periodRangeLabel)"
                                weekOffset == -1 && !showThirtyDayWindow -> "Last Week ($periodRangeLabel)"
                                else -> periodRangeLabel
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        IconButton(
                            onClick = { if (weekOffset < 0) weekOffset += 1 },
                            enabled = weekOffset < 0
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Next period"
                            )
                        }
                    }

                    if (windowReadings.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "No readings logged in this period",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Use the Log BP button or tap < to view an earlier week.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        BpWeeklyCanvasChart(
                            buckets = buckets,
                            selectedIndex = selectedBucketIndex,
                            onSelectBucket = { idx ->
                                selectedBucketIndex = if (selectedBucketIndex == idx) null else idx
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(225.dp)
                        )

                        // Chart Legend
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LegendDot(color = VitalCoral, label = "Systolic")
                            Spacer(Modifier.width(16.dp))
                            LegendDot(color = MaterialTheme.colorScheme.primary, label = "Diastolic")
                            Spacer(Modifier.width(16.dp))
                            LegendDot(color = BpStatus.NORMAL.accentColor.copy(alpha = 0.35f), label = "Normal Band")
                        }

                        // Tapped Day Details
                        val pickedBucket = selectedBucketIndex?.let { buckets.getOrNull(it) }
                        if (pickedBucket != null && pickedBucket.avgSys != null && pickedBucket.avgDia != null) {
                            val avgSys = pickedBucket.avgSys.roundToInt()
                            val avgDia = pickedBucket.avgDia.roundToInt()
                            val dayStatus = classifyBloodPressure(avgSys, avgDia)
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                color = dayStatus.containerColor.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "${pickedBucket.fullDateLabel} (${pickedBucket.readings.size} logs)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = dayStatus.onContainerColor
                                        )
                                        Text(
                                            text = "Avg $avgSys/$avgDia mmHg" + (pickedBucket.avgPulse?.let { " · $it bpm" } ?: ""),
                                            style = TabularReadingStyle.copy(fontSize = 16.sp),
                                            color = dayStatus.onContainerColor
                                        )
                                    }
                                    BpStatusBadge(status = dayStatus, compact = true)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Weekly Summary Averages Card
        if (windowReadings.isNotEmpty()) {
            item {
                val avgSys = windowReadings.map { it.systolic }.average().roundToInt()
                val avgDia = windowReadings.map { it.diastolic }.average().roundToInt()
                val avgStatus = classifyBloodPressure(avgSys, avgDia)
                val minSys = windowReadings.minOf { it.systolic }
                val maxSys = windowReadings.maxOf { it.systolic }
                val minDia = windowReadings.minOf { it.diastolic }
                val maxDia = windowReadings.maxOf { it.diastolic }
                val pulseAvg = windowReadings.mapNotNull { if (it.pulse > 0L) it.pulse else null }
                    .takeIf { it.isNotEmpty() }?.average()?.roundToInt()

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Period Averages",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            BpStatusBadge(status = avgStatus)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetricTile(
                                title = "MEAN BP",
                                value = "$avgSys/$avgDia",
                                subtitle = "mmHg",
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                title = "SYS RANGE",
                                value = "$minSys–$maxSys",
                                subtitle = "DIA $minDia–$maxDia",
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                title = "MEAN PULSE",
                                value = pulseAvg?.toString() ?: "—",
                                subtitle = if (pulseAvg != null) "bpm" else "no pulse",
                                modifier = Modifier.weight(0.9f)
                            )
                        }
                    }
                }
            }

            // 6-Tier Status Distribution Breakdown
            item {
                val orderedStatuses = listOf(
                    BpStatus.LOW,
                    BpStatus.LOWER_THAN_NORMAL,
                    BpStatus.NORMAL,
                    BpStatus.HIGHER_THAN_NORMAL,
                    BpStatus.HIGH,
                    BpStatus.VERY_HIGH
                )
                val total = windowReadings.size.coerceAtLeast(1)

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "6-Level Status Breakdown",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        orderedStatuses.forEach { st ->
                            val count = windowReadings.count { it.bpStatus == st }
                            val fraction = count.toFloat() / total.toFloat()
                            val pct = (fraction * 100f).roundToInt()
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(st.accentColor)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = st.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        text = "$count ($pct%)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    if (fraction > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(fraction.coerceIn(0.03f, 1f))
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(st.accentColor)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BpWeeklyCanvasChart(
    buckets: List<DayBucket>,
    selectedIndex: Int?,
    onSelectBucket: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val textMeasurer: TextMeasurer = rememberTextMeasurer()
    val primaryColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val normalBandColor = BpStatus.NORMAL.accentColor.copy(alpha = 0.11f)
    val surfaceColor = MaterialTheme.colorScheme.surface

    val minVal = 40f
    val maxVal = 200f
    val labelStyle = TextStyle(fontSize = 10.sp, color = labelColor)

    Canvas(
        modifier = modifier.pointerInput(buckets) {
            detectTapGestures { offset ->
                if (buckets.isEmpty()) return@detectTapGestures
                val leftPad = 36.dp.toPx()
                val rightPad = 12.dp.toPx()
                val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                val stepX = if (buckets.size > 1) plotW / (buckets.size - 1) else plotW
                val tappedIdx = if (buckets.size == 1) 0 else {
                    ((offset.x - leftPad) / stepX).roundToInt().coerceIn(0, buckets.lastIndex)
                }
                if (buckets[tappedIdx].readings.isNotEmpty()) {
                    onSelectBucket(tappedIdx)
                }
            }
        }
    ) {
        val leftPad = 36.dp.toPx()
        val rightPad = 12.dp.toPx()
        val topPad = 14.dp.toPx()
        val bottomPad = 26.dp.toPx()

        val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
        val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

        fun yFor(mmHg: Float): Float {
            val clamped = mmHg.coerceIn(minVal, maxVal)
            return topPad + plotH - ((clamped - minVal) / (maxVal - minVal)) * plotH
        }

        // Normal reference zone (65–80 and 100–120)
        val bandTop = yFor(120f)
        val bandBottom = yFor(65f)
        drawRect(
            color = normalBandColor,
            topLeft = Offset(leftPad, bandTop),
            size = Size(plotW, bandBottom - bandTop)
        )

        // Horizontal Y-axis gridlines
        listOf(60, 80, 100, 120, 140, 180).forEach { tick ->
            val y = yFor(tick.toFloat())
            drawLine(
                color = gridColor,
                start = Offset(leftPad, y),
                end = Offset(leftPad + plotW, y),
                strokeWidth = 1.dp.toPx()
            )
            val measured = textMeasurer.measure(tick.toString(), style = labelStyle)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(leftPad - measured.size.width - 6.dp.toPx(), y - measured.size.height / 2f)
            )
        }

        val count = buckets.size
        if (count == 0) return@Canvas
        val stepX = if (count > 1) plotW / (count - 1) else 0f

        // Selected column highlight
        if (selectedIndex != null && selectedIndex in buckets.indices) {
            val sx = if (count == 1) leftPad + plotW / 2f else leftPad + selectedIndex * stepX
            drawLine(
                color = primaryColor.copy(alpha = 0.25f),
                start = Offset(sx, topPad),
                end = Offset(sx, topPad + plotH),
                strokeWidth = 14.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Trend lines connecting non-empty days
        val sysPath = Path()
        val diaPath = Path()
        var started = false

        buckets.forEachIndexed { idx, bucket ->
            val x = if (count == 1) leftPad + plotW / 2f else leftPad + idx * stepX
            val sAvg = bucket.avgSys
            val dAvg = bucket.avgDia
            if (sAvg != null && dAvg != null) {
                val sy = yFor(sAvg)
                val dy = yFor(dAvg)
                if (!started) {
                    sysPath.moveTo(x, sy)
                    diaPath.moveTo(x, dy)
                    started = true
                } else {
                    sysPath.lineTo(x, sy)
                    diaPath.lineTo(x, dy)
                }
                // Vertical connector between systolic and diastolic
                drawLine(
                    color = primaryColor.copy(alpha = 0.22f),
                    start = Offset(x, sy),
                    end = Offset(x, dy),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        if (started) {
            drawPath(
                path = sysPath,
                color = VitalCoral,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(
                path = diaPath,
                color = primaryColor,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // Draw point markers & X-axis labels
        val labelInterval = if (count <= 8) 1 else 5
        buckets.forEachIndexed { idx, bucket ->
            val x = if (count == 1) leftPad + plotW / 2f else leftPad + idx * stepX
            val sAvg = bucket.avgSys
            val dAvg = bucket.avgDia
            if (sAvg != null && dAvg != null) {
                val sy = yFor(sAvg)
                val dy = yFor(dAvg)
                val isSelected = selectedIndex == idx
                val outerRadius = if (isSelected) 6.5.dp.toPx() else 4.5.dp.toPx()
                drawCircle(color = surfaceColor, radius = outerRadius + 1.5.dp.toPx(), center = Offset(x, sy))
                drawCircle(color = VitalCoral, radius = outerRadius, center = Offset(x, sy))

                drawCircle(color = surfaceColor, radius = outerRadius + 1.5.dp.toPx(), center = Offset(x, dy))
                drawCircle(color = primaryColor, radius = outerRadius, center = Offset(x, dy))
            }

            if (idx % labelInterval == 0 || idx == count - 1) {
                val measured = textMeasurer.measure(bucket.shortLabel, style = labelStyle)
                val tx = (x - measured.size.width / 2f).coerceIn(leftPad - 8f, size.width - measured.size.width)
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(tx, topPad + plotH + 6.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MetricTile(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = TabularReadingStyle.copy(fontSize = 19.sp),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun buildDayBuckets(
    readings: List<BloodPressureReading>,
    daysCount: Int,
    offsetPeriods: Int,
): List<DayBucket> {
    val todayCal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, offsetPeriods * daysCount)
    }
    val shortFmt = SimpleDateFormat(if (daysCount <= 7) "EEE" else "d", Locale.getDefault())
    val fullFmt = SimpleDateFormat("EEE, MMM d", Locale.getDefault())

    return (daysCount - 1 downTo 0).map { daysBack ->
        val dayCal = (todayCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -daysBack)
        }
        val startMs = dayCal.timeInMillis
        val endMs = startMs + 24L * 3600L * 1000L - 1L
        val dayReadings = readings.filter { it.effectiveTimestampMillis in startMs..endMs }
        DayBucket(
            dayStartMillis = startMs,
            shortLabel = shortFmt.format(Date(startMs)),
            fullDateLabel = fullFmt.format(Date(startMs)),
            readings = dayReadings
        )
    }
}
