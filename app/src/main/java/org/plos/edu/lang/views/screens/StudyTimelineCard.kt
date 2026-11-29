package org.plos.edu.lang.views.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt
import org.plos.edu.lang.engine.ForecastDayBar
import org.plos.edu.lang.engine.HistoryDayBar
import org.plos.edu.lang.engine.ReviewGrade
import org.plos.edu.lang.engine.TimelineMode
import org.plos.edu.lang.views.theme.studyColors

internal data class BarSlice(
    val count: Int,
    val color: Color,
)

internal data class BarColumnSpec(
    val dayLabel: String,
    val showAxisLabel: Boolean,
    val slices: List<BarSlice>,
) {
    val totalCount: Int
        get() = slices.sumOf { it.count }
}

internal data class MetricChartSpec(
    val columns: List<BarColumnSpec>,
    val axisColor: Color,
    val textStyle: TextStyle,
)

private data class LegendItem(
    val label: String,
    val color: Color,
    val hint: String = "",
)

private data class BarFrameGeometry(
    val left: Float,
    val width: Float,
    val top: Float,
    val bottom: Float,
) {
    val height: Float
        get() = bottom - top

    fun toRoundRect(corner: CornerRadius): RoundRect = RoundRect(
        left = left,
        top = top,
        right = left + width,
        bottom = bottom,
        cornerRadius = corner,
    )
}

@Composable
fun StudyTimelineCard(
    historyBars: List<HistoryDayBar>,
    forecastBars: List<ForecastDayBar>,
) {
    val scheme = MaterialTheme.colorScheme
    val study = MaterialTheme.studyColors
    var modeName by rememberSaveable {
        mutableStateOf(TimelineMode.REVIEW_HISTORY.name)
    }
    val mode = TimelineMode.entries
        .firstOrNull { it.name == modeName }
        ?: TimelineMode.REVIEW_HISTORY
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        color = scheme.onSurfaceVariant,
    )
    val isForecast = mode == TimelineMode.LOAD_FORECAST
    val legend = if (isForecast) {
        listOf(
            LegendItem("较熟", study.green.mastered, "≥7天"),
            LegendItem("浅记", study.green.pale, "<7天"),
            LegendItem("新学", study.green.pending),
        )
    } else {
        listOf(
            LegendItem("认识", study.gradeColor(ReviewGrade.GOOD)),
            LegendItem("模糊", study.gradeColor(ReviewGrade.HARD)),
            LegendItem("忘记", study.gradeColor(ReviewGrade.AGAIN)),
        )
    }
    val colors = legend.map { it.color }
    val columns = if (isForecast) {
        buildForecastColumns(forecastBars, colors)
    } else {
        buildHistoryColumns(historyBars, colors)
    }
    val summary = if (isForecast) {
        val sum = forecastBars.sumOf { it.totalCount }.toDouble()
        val avg = if (forecastBars.isEmpty()) {
            0
        } else {
            (sum / forecastBars.size).roundToInt()
        }
        "日均 $avg 词"
    } else {
        val sum = historyBars.sumOf { it.totalCount }
        "共 $sum 词"
    }
    val chartSpec = MetricChartSpec(
        columns = columns,
        axisColor = scheme.outlineVariant,
        textStyle = labelStyle,
    )
    val innerMod = Modifier
        .fillMaxWidth()
        .padding(16.dp)
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = innerMod,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TimelineHeaderRow(
                title = mode.cardTitle,
                activeMode = mode,
                onSelectMode = { modeName = it.name },
            )
            TimelineLegendRow(legend, summary)
            MetricBarChart(chartSpec)
        }
    }
}

private fun buildForecastColumns(
    bars: List<ForecastDayBar>,
    colors: List<Color>,
): List<BarColumnSpec> = bars.mapIndexed { idx, bar ->
    val showAxis = idx == 0 || idx == 1 || (idx >= 3 && idx % 2 == 1)
    val slices = listOf(
        BarSlice(bar.matureCount, colors[0]),
        BarSlice(bar.youngCount, colors[1]),
        BarSlice(bar.newCount, colors[2]),
    )
    BarColumnSpec(bar.dayLabel, showAxis, slices)
}

private fun buildHistoryColumns(
    bars: List<HistoryDayBar>,
    colors: List<Color>,
): List<BarColumnSpec> = bars.mapIndexed { idx, bar ->
    val showAxis = (idx <= 9 && idx % 2 == 1) || idx >= 11
    val slices = listOf(
        BarSlice(bar.goodCount, colors[0]),
        BarSlice(bar.hardCount, colors[1]),
        BarSlice(bar.againCount, colors[2]),
    )
    BarColumnSpec(bar.dayLabel, showAxis, slices)
}

@Composable
private fun TimelineHeaderRow(
    title: String,
    activeMode: TimelineMode,
    onSelectMode: (TimelineMode) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        TimelineModeSwitch(activeMode, onSelectMode)
    }
}

@Composable
private fun TimelineModeSwitch(
    activeMode: TimelineMode,
    onSelectMode: (TimelineMode) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val trackMod = Modifier
        .clip(CircleShape)
        .background(scheme.surfaceContainerHigh)
        .padding(2.dp)
    Row(
        modifier = trackMod,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (option in TimelineMode.entries) {
            val selected = option == activeMode
            val bg = if (selected) scheme.primary else Color.Transparent
            val fg = if (selected) scheme.onPrimary else scheme.onSurfaceVariant
            val weight = if (selected) {
                FontWeight.SemiBold
            } else {
                FontWeight.Normal
            }
            val tabMod = Modifier
                .clip(CircleShape)
                .background(bg)
                .clickable { onSelectMode(option) }
                .padding(horizontal = 10.dp, vertical = 3.dp)
            Text(
                text = option.tabLabel,
                modifier = tabMod,
                color = fg,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = weight,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimelineLegendRow(
    items: List<LegendItem>,
    summary: String,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val flowMod = Modifier
            .weight(1f)
            .padding(end = 8.dp)
        FlowRow(
            modifier = flowMod,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (item in items) {
                LegendDotLabel(item, scheme.onSurfaceVariant, scheme.outline)
            }
        }
        Text(
            text = summary,
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun LegendDotLabel(
    item: LegendItem,
    textColor: Color,
    hintColor: Color,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val dotMod = Modifier
            .size(7.dp)
            .clip(CircleShape)
            .background(item.color)
        Box(modifier = dotMod)
        Text(
            text = item.label,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
        )
        if (item.hint.isNotEmpty()) {
            Text(
                text = item.hint,
                style = MaterialTheme.typography.labelSmall,
                color = hintColor,
            )
        }
    }
}

@Composable
internal fun MetricBarChart(spec: MetricChartSpec) {
    val measurer = rememberTextMeasurer()
    val canvasMod = Modifier
        .fillMaxWidth()
        .height(148.dp)
    Canvas(modifier = canvasMod) {
        val count = spec.columns.size
        if (count == 0) return@Canvas
        val topReserve = 20.dp.toPx()
        val bottomReserve = 24.dp.toPx()
        val baselineY = size.height - bottomReserve
        val maxBarArea = max(1f, baselineY - topReserve)
        val peak = max(1, spec.columns.maxOf { it.totalCount })
        drawLine(
            color = spec.axisColor.copy(alpha = 0.55f),
            start = Offset(0f, baselineY),
            end = Offset(size.width, baselineY),
            strokeWidth = 1.dp.toPx(),
        )
        val slotWidth = size.width / count
        val barWidth = (slotWidth * 0.58f).coerceAtMost(28.dp.toPx())
        val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        val stubHeight = 2.dp.toPx()
        val gapPx = 2.dp.toPx()
        val clipShapePath = Path()
        for ((idx, col) in spec.columns.withIndex()) {
            val centerX = idx * slotWidth + slotWidth / 2f
            val barLeft = centerX - barWidth / 2f
            val total = col.totalCount
            if (total <= 0) {
                drawRoundRect(
                    color = spec.axisColor.copy(alpha = 0.35f),
                    topLeft = Offset(barLeft, baselineY - stubHeight),
                    size = Size(barWidth, stubHeight),
                    cornerRadius = corner,
                )
            } else {
                val rawH = (total.toFloat() / peak) * maxBarArea
                val barH = max(6.dp.toPx(), rawH)
                val barTop = baselineY - barH
                val frame = BarFrameGeometry(
                    left = barLeft,
                    width = barWidth,
                    top = barTop,
                    bottom = baselineY,
                )
                clipShapePath.reset()
                clipShapePath.addRoundRect(frame.toRoundRect(corner))
                drawStackedSlices(clipShapePath, frame, col.slices)
                val valLayout = measurer.measure("$total", spec.textStyle)
                val valX = (centerX - valLayout.size.width / 2f)
                    .coerceIn(0f, max(0f, size.width - valLayout.size.width))
                val valY = max(0f, barTop - valLayout.size.height - gapPx)
                drawText(valLayout, topLeft = Offset(valX, valY))
            }
            if (col.showAxisLabel) {
                val lblLayout = measurer.measure(col.dayLabel, spec.textStyle)
                val lblX = (centerX - lblLayout.size.width / 2f)
                    .coerceIn(0f, max(0f, size.width - lblLayout.size.width))
                val lblY = baselineY + 5.dp.toPx()
                drawText(lblLayout, topLeft = Offset(lblX, lblY))
            }
        }
    }
}

private fun DrawScope.drawStackedSlices(
    clipTarget: Path,
    frame: BarFrameGeometry,
    slices: List<BarSlice>,
) {
    val total = slices.sumOf { it.count }.coerceAtLeast(1)
    val lastNonZero = slices.indexOfLast { it.count > 0 }
    clipPath(clipTarget) {
        var cursorBottom = frame.bottom
        for ((sIdx, slice) in slices.withIndex()) {
            if (slice.count <= 0) continue
            val segTop = if (sIdx == lastNonZero) {
                frame.top
            } else {
                (cursorBottom - frame.height * (slice.count.toFloat() / total))
                    .coerceAtLeast(frame.top)
            }
            drawRect(
                color = slice.color,
                topLeft = Offset(frame.left, segTop),
                size = Size(frame.width, cursorBottom - segTop),
            )
            cursorBottom = segTop
        }
    }
}
