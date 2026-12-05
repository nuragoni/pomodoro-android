package com.pomodorostudy.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import com.pomodorostudy.app.core.Analytics
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable fun H1(t: String) = Text(t, fontSize = 26.sp, fontWeight = FontWeight.Bold)
@Composable fun H2(t: String) = Text(t, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
@Composable fun Sub(t: String, modifier: Modifier = Modifier) = Text(t, modifier, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    val pad = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
    if (selected) FilledTonalButton(onClick, contentPadding = pad, modifier = Modifier.height(36.dp)) { Text(text, fontSize = 13.sp) }
    else OutlinedButton(onClick, contentPadding = pad, modifier = Modifier.height(36.dp)) { Text(text, fontSize = 13.sp) }
}

@Composable
fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        OutlinedButton(onMinus, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(38.dp)) { Text("−", fontSize = 18.sp) }
        Text(value, Modifier.widthIn(min = 76.dp), fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        OutlinedButton(onPlus, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(38.dp)) { Text("+", fontSize = 18.sp) }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, hint: String? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(label); if (hint != null) Sub(hint) }
        Switch(checked, onChange)
    }
}

private fun niceCeil(v: Double): Double {
    if (v <= 0) return 1.0
    val e = 10.0.pow(floor(log10(v)))
    for (m in listOf(1.0, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0)) if (m * e >= v) return m * e
    return 10 * e
}

private fun android.graphics.Canvas.label(text: String, x: Float, y: Float, color: Int, sizePx: Float, align: android.graphics.Paint.Align = android.graphics.Paint.Align.CENTER) {
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { this.color = color; textSize = sizePx; textAlign = align }
    drawText(text, x, y, p)
}

/** Bar chart; tap a bar for details. Bars in [marks] (goal met) are green; optional dashed goal line. */
@Composable
fun BarChartView(labels: List<String>, values: List<Double>, tips: List<String>, marks: List<Boolean>, goalLine: Double? = null,
                 labelEvery: Int = 1, height: Dp = 190.dp, accent: Color = MaterialTheme.colorScheme.primary) {
    var sel by remember(labels, values) { mutableStateOf(-1) }
    val grid = MaterialTheme.colorScheme.outline; val sub = MaterialTheme.colorScheme.onSurfaceVariant
    val density = LocalDensity.current.density
    Column {
        Canvas(Modifier.fillMaxWidth().height(height).pointerInput(values) {
            detectTapGestures { o ->
                val left = 40f * density; val w = size.width - left - 6f * density
                val i = floor((o.x - left) / (w / max(1, values.size))).toInt(); sel = if (i in values.indices && sel != i) i else -1
            }
        }) {
            val left = 40f * density; val bottom = 22f * density; val top = 6f * density
            val plotW = size.width - left - 6f * density; val plotH = size.height - bottom - top
            val mx = max(values.maxOrNull() ?: 0.0, goalLine ?: 0.0)
            val unit = if (mx >= 7200) 3600.0 else 60.0; val suffix = if (unit == 3600.0) "h" else "m"
            val topV = if (mx > 0) niceCeil(mx / unit) else 1.0
            for (i in 0..4) {
                val y = top + plotH - plotH * i / 4f
                drawLine(grid, Offset(left, y), Offset(left + plotW, y), 1f)
                drawContext.canvas.nativeCanvas.label("${"%.2f".format(topV * i / 4).trimEnd('0').trimEnd('.')}$suffix", left - 6f * density, y + 4f * density, sub.toArgb(), 10f * density, android.graphics.Paint.Align.RIGHT)
            }
            val n = values.size; if (n == 0) return@Canvas
            val slot = plotW / n; val bw = min(34f * density, slot * 0.62f)
            for (i in 0 until n) {
                val x = left + slot * i + (slot - bw) / 2
                val h = if (topV > 0) (plotH * (values[i] / unit) / topV).toFloat() else 0f
                if (values[i] > 0) drawRoundRect(if (marks.getOrNull(i) == true) GoodColor.copy(alpha = if (i == sel) 1f else 0.8f) else accent.copy(alpha = if (i == sel) 1f else 0.7f),
                    Offset(x, top + plotH - max(h, 3f)), Size(bw, max(h, 3f)), CornerRadius(4f * density))
                else if (i == sel) drawRoundRect(grid, Offset(x, top + plotH - 3f), Size(bw, 3f), CornerRadius(2f))
                if (i % labelEvery == 0) drawContext.canvas.nativeCanvas.label(labels[i], left + slot * i + slot / 2, size.height - 5f * density, sub.toArgb(), 10f * density)
            }
            if (goalLine != null && goalLine > 0) { val y = top + plotH - (plotH * (goalLine / unit) / topV).toFloat()
                drawLine(GoodColor, Offset(left, y), Offset(left + plotW, y), 2f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(14f, 10f))) }
        }
        Text(if (sel >= 0) tips[sel] else if (values.none { it > 0 }) "No study time recorded" else "Tap a bar for details",
            fontSize = 12.sp, color = sub, modifier = Modifier.padding(start = 40.dp))
    }
}

/** GitHub-style activity heatmap (last ~53 weeks). Tap a cell for details. */
@Composable
fun HeatmapView(data: Map<LocalDate, Double>, end: LocalDate, goalSeconds: Double, accent: Color = MaterialTheme.colorScheme.primary) {
    var sel by remember(data) { mutableStateOf<LocalDate?>(null) }
    val track = MaterialTheme.colorScheme.surfaceVariant; val sub = MaterialTheme.colorScheme.onSurfaceVariant
    val weeks = 53; val density = LocalDensity.current.density
    var start = end.minusDays(weeks * 7L - 1); start = start.minusDays((start.dayOfWeek.value - 1).toLong())
    val cols = ((end.toEpochDay() - start.toEpochDay()) / 7).toInt() + 1
    val goal = if (goalSeconds > 0) goalSeconds else 3600.0
    fun level(s: Double) = if (s <= 0) 0 else { val f = s / goal; if (f < .34) 1 else if (f < .67) 2 else if (f < 1) 3 else 4 }
    fun mix(f: Float) = androidx.compose.ui.graphics.lerp(track, accent, f)
    val shades = listOf(0f, .3f, .5f, .75f, 1f)
    Column {
        Canvas(Modifier.fillMaxWidth().height(138.dp).pointerInput(data) {
            detectTapGestures { o ->
                val left = 26f * density; val cell = min(17f * density, (size.width - left) / cols)
                val c = floor((o.x - left) / cell).toInt(); val r = floor((o.y - 16f * density) / cell).toInt()
                val d = if (c >= 0 && r in 0..6) start.plusDays(c * 7L + r) else null
                sel = if (d != null && !d.isAfter(end)) d else null
            }
        }) {
            val left = 26f * density; val cell = min(17f * density, (size.width - left) / cols); val topPad = 16f * density
            var d = start; var lastLabel = -10
            while (!d.isAfter(end)) {
                val n = (d.toEpochDay() - start.toEpochDay()).toInt(); val c = n / 7; val r = n % 7
                if (r == 0 && d.dayOfMonth <= 7 && c - lastLabel >= 3) {
                    drawContext.canvas.nativeCanvas.label(d.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }, left + c * cell, 11f * density, sub.toArgb(), 9f * density, android.graphics.Paint.Align.LEFT); lastLabel = c }
                drawRoundRect(mix(shades[level(data[d] ?: 0.0)]), Offset(left + c * cell, topPad + r * cell), Size(cell - 2.5f * density, cell - 2.5f * density), CornerRadius(3f * density))
                d = d.plusDays(1)
            }
            for ((r, nm) in listOf(0 to "M", 2 to "W", 4 to "F")) drawContext.canvas.nativeCanvas.label(nm, 8f * density, topPad + r * cell + cell * 0.75f, sub.toArgb(), 9f * density)
        }
        Text(sel?.let { "${it}  ·  ${Analytics.fmtHm(data[it] ?: 0.0)} studied" } ?: "Darker = more study time · tap a day", fontSize = 12.sp, color = sub)
    }
}

@Composable
fun DonutView(study: Double, brk: Double, accent: Color = MaterialTheme.colorScheme.primary) {
    val track = MaterialTheme.colorScheme.surfaceVariant; val tot = study + brk
    val textColor = MaterialTheme.colorScheme.onSurface
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val sw = 16.dp.toPx(); val s = Size(size.width - sw, size.height - sw); val tl = Offset(sw / 2, sw / 2)
                drawArc(track, 0f, 360f, false, tl, s, style = Stroke(sw))
                if (tot > 0) { val a = (360 * study / tot).toFloat()
                    drawArc(accent, -90f, a, false, tl, s, style = Stroke(sw)); drawArc(ShortColor, -90f + a, 360f - a, false, tl, s, style = Stroke(sw)) }
            }
            Text(if (tot > 0) "${Math.round(100 * study / tot)}%" else "—", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = textColor)
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(10.dp).background(accent, CircleShape)); Spacer(Modifier.width(8.dp))
                Column { Text("Studying"); Sub("${Analytics.fmtHm(study)} · ${if (tot > 0) Math.round(100 * study / tot) else 0}%") } }
            Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(10.dp).background(ShortColor, CircleShape)); Spacer(Modifier.width(8.dp))
                Column { Text("Breaks"); Sub("${Analytics.fmtHm(brk)} · ${if (tot > 0) Math.round(100 * brk / tot) else 0}%") } }
        }
    }
}
