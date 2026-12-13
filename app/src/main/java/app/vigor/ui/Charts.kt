package app.vigor.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// Chart rules (dataviz method): thin marks, bars ≤ 24dp with 4dp rounded data-end and square base,
// 2dp lines, 10% area wash, hairline recessive grid, dashed reference lines named with their value,
// text always in text colours, one y-axis, tap for the exact value.

private val axisText = TextStyle(color = Color(0xFF9AA3C2), fontSize = 10.sp, fontFamily = Px)
private val tipText = TextStyle(color = Color(0xFFF4F1E8), fontSize = 12.sp, fontFamily = Px)
private val dash = PathEffect.dashPathEffect(floatArrayOf(18f, 12f))

@Composable
private fun rememberGrow(key: Any?): Float {
    val a = remember { Animatable(0f) }
    LaunchedEffect(key) { a.snapTo(0f); a.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    return a.value
}

private fun niceMax(v: Double): Double {
    if (v <= 0) return 1.0
    val mag = Math.pow(10.0, kotlin.math.floor(kotlin.math.log10(v)))
    val n = v / mag
    val step = when { n <= 1 -> 1.0; n <= 2 -> 2.0; n <= 2.5 -> 2.5; n <= 5 -> 5.0; else -> 10.0 }
    return step * mag
}

private fun DrawScope.tooltip(m: androidx.compose.ui.text.TextMeasurer, text: String, anchor: Offset) {
    val layout = m.measure(text, tipText)
    val pad = 8.dp.toPx()
    val w = layout.size.width + pad * 2; val h = layout.size.height + pad * 1.4f
    val x = (anchor.x - w / 2).coerceIn(0f, size.width - w)
    val y = (anchor.y - h - 8.dp.toPx()).coerceAtLeast(0f)
    drawRect(Color(0xFF0A0C16), Offset(x - 2.dp.toPx(), y - 2.dp.toPx()), Size(w + 4.dp.toPx(), h + 4.dp.toPx())); drawRect(Color(0xFF242C47), Offset(x, y), Size(w, h))
    drawText(layout, topLeft = Offset(x + pad, y + pad * 0.7f))
}

/** Daily columns against a dashed target line (e.g. kcal of the last 7 days). Tap a column for its value. */
@Composable
fun ColumnChart(
    labels: List<String>,
    values: List<Double>,
    color: Color,
    modifier: Modifier = Modifier,
    target: Double? = null,
    targetLabel: String = "Obiettivo",
    unit: String = "",
    highlightLast: Boolean = true,
    height: Dp = 150.dp
) {
    val m = rememberTextMeasurer()
    val grow = rememberGrow(values)
    var selected by remember(values) { mutableStateOf<Int?>(null) }
    val top = niceMax(max(values.maxOrNull() ?: 0.0, target ?: 0.0) * 1.08)
    Canvas(
        modifier.fillMaxWidth().height(height).pointerInput(values) {
            detectTapGestures { p ->
                val leftAxis = 34.dp.toPx()
                val slot = (size.width - leftAxis) / values.size
                val i = ((p.x - leftAxis) / slot).toInt()
                selected = if (i in values.indices && selected != i) i else null
            }
        }
    ) {
        val leftAxis = 34.dp.toPx(); val bottom = 18.dp.toPx()
        val plotH = size.height - bottom - 8.dp.toPx(); val y0 = 8.dp.toPx()
        val plotW = size.width - leftAxis
        fun y(v: Double) = (y0 + plotH * (1 - v / top)).toFloat()
        // hairline grid + ticks
        listOf(0.0, top / 2, top).forEach { v ->
            drawLine(Color(0x14FFFFFF), Offset(leftAxis, y(v)), Offset(size.width, y(v)), 1f)
            val t = m.measure(compact(v), axisText)
            drawText(t, topLeft = Offset(0f, y(v) - t.size.height / 2))
        }
        val slot = plotW / values.size
        val barW = min(24.dp.toPx(), slot * 0.56f)
        val r = 4.dp.toPx()
        values.forEachIndexed { i, v ->
            val cx = leftAxis + slot * i + slot / 2
            val h = (plotH * (v / top) * grow).toFloat()
            val alpha = if (!highlightLast || i == values.lastIndex || selected == i) 1f else 0.55f
            if (h > 0.5f) {
                val c0 = color.copy(alpha = alpha)
                drawRect(c0, Offset(cx - barW / 2, y0 + plotH - h), Size(barW, h))
                drawRect(lighten(color, 0.4f).copy(alpha = alpha), Offset(cx - barW / 2, y0 + plotH - h), Size(barW, min(h, 3.dp.toPx())))
                drawRect(darken(color, 0.3f).copy(alpha = alpha), Offset(cx + barW / 2 - 3.dp.toPx(), y0 + plotH - h), Size(3.dp.toPx(), h))
            }
            val lt = m.measure(labels[i], axisText.copy(color = if (i == values.lastIndex) Color(0xFFF2F5FF) else Color(0xFF8E98B8)))
            drawText(lt, topLeft = Offset(cx - lt.size.width / 2, size.height - lt.size.height))
        }
        if (target != null) {
            drawLine(Color(0xFFB8C0DA), Offset(leftAxis, y(target)), Offset(size.width, y(target)), 1.5.dp.toPx(), pathEffect = dash)
            val t = m.measure("$targetLabel ${compact(target)}", axisText.copy(color = Color(0xFFB8C0DA)))
            drawText(t, topLeft = Offset(size.width - t.size.width, y(target) - t.size.height - 2.dp.toPx()))
        }
        selected?.let { i ->
            val cx = leftAxis + slot * i + slot / 2
            tooltip(m, "${labels[i]} · ${values[i].roundToInt()}$unit", Offset(cx, y(values[i])))
        }
    }
}

/** A line with a 10% area wash, raw points as small dots, an optional dashed goal and a drag crosshair. */
@Composable
fun AreaChart(
    values: List<Double>,
    labels: List<String>,
    color: Color,
    modifier: Modifier = Modifier,
    raw: List<Double>? = null,
    goal: Double? = null,
    goalLabel: String = "Obiettivo",
    unit: String = "",
    height: Dp = 170.dp,
    decimals: Int = 1
) {
    if (values.size < 2) return
    val m = rememberTextMeasurer()
    val grow = rememberGrow(values)
    var scrub by remember(values) { mutableStateOf<Int?>(null) }
    val all = values + (raw ?: emptyList()) + listOfNotNull(goal)
    val lo0 = all.min(); val hi0 = all.max()
    val span = max(hi0 - lo0, 1.0)
    val lo = lo0 - span * 0.15; val hi = hi0 + span * 0.15
    fun f(v: Double) = if (decimals == 0) v.roundToInt().toString() else "%.${decimals}f".format(v)
    Canvas(
        modifier.fillMaxWidth().height(height).pointerInput(values) {
            val leftAxis = 40.dp.toPx()
            fun idx(x: Float) = (((x - leftAxis) / (size.width - leftAxis - 8.dp.toPx())) * (values.size - 1)).roundToInt().coerceIn(0, values.lastIndex)
            detectDragGestures(onDragEnd = { scrub = null }, onDragCancel = { scrub = null }, onDragStart = { scrub = idx(it.x) }) { c, _ -> scrub = idx(c.position.x) }
        }.pointerInput(values) { detectTapGestures { p -> scrub = if (scrub == null) (((p.x - 40.dp.toPx()) / (size.width - 48.dp.toPx())) * (values.size - 1)).roundToInt().coerceIn(0, values.lastIndex) else null } }
    ) {
        val leftAxis = 40.dp.toPx(); val right = 8.dp.toPx(); val bottom = 18.dp.toPx(); val y0 = 10.dp.toPx()
        val plotW = size.width - leftAxis - right; val plotH = size.height - bottom - y0
        fun x(i: Int) = leftAxis + plotW * i / (values.size - 1)
        fun y(v: Double) = (y0 + plotH * (1 - (v - lo) / (hi - lo))).toFloat()
        listOf(lo + (hi - lo) * 0.1, (lo + hi) / 2, hi - (hi - lo) * 0.1).forEach { v ->
            drawLine(Color(0x14FFFFFF), Offset(leftAxis, y(v)), Offset(size.width - right, y(v)), 1f)
            val t = m.measure(f(v), axisText); drawText(t, topLeft = Offset(0f, y(v) - t.size.height / 2))
        }
        // x labels: first, middle, last
        listOf(0, values.lastIndex / 2, values.lastIndex).distinct().forEach { i ->
            val t = m.measure(labels[i], axisText)
            drawText(t, topLeft = Offset((x(i) - t.size.width / 2).coerceIn(leftAxis, size.width - t.size.width), size.height - t.size.height))
        }
        if (goal != null) {
            drawLine(Color(0xFFB8C0DA), Offset(leftAxis, y(goal)), Offset(size.width - right, y(goal)), 1.5.dp.toPx(), pathEffect = dash)
            val t = m.measure("$goalLabel ${f(goal)}$unit", axisText.copy(color = Color(0xFFB8C0DA)))
            drawText(t, topLeft = Offset(leftAxis + 4.dp.toPx(), y(goal) - t.size.height - 2.dp.toPx()))
        }
        val n = max(2, ceil(values.size * grow).toInt())
        val line = Path()
        for (i in 0 until n) {
            val px = x(i); val py = y(values[i])
            if (i == 0) line.moveTo(px, py) else {
                line.lineTo(px, py)
            }
        }
        val area = Path().apply { addPath(line); lineTo(x(n - 1), y0 + plotH); lineTo(x(0), y0 + plotH); close() }
        drawPath(area, color.copy(alpha = 0.12f))
        raw?.take(n)?.forEachIndexed { i, v -> drawRect(Color(0x669AA3C2), Offset(x(i) - 2.dp.toPx(), y(v) - 2.dp.toPx()), Size(4.dp.toPx(), 4.dp.toPx())) }
        drawPath(line, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Square, join = StrokeJoin.Miter))
        val end = Offset(x(n - 1), y(values[n - 1]))
        drawRect(Color(0xFF0A0C16), Offset(end.x - 6.dp.toPx(), end.y - 6.dp.toPx()), Size(12.dp.toPx(), 12.dp.toPx()))
        drawRect(color, Offset(end.x - 4.dp.toPx(), end.y - 4.dp.toPx()), Size(8.dp.toPx(), 8.dp.toPx()))
        if (scrub == null && grow >= 1f) {
            val t = m.measure("${f(values.last())}$unit", tipText)
            drawText(t, topLeft = Offset((end.x - t.size.width - 8.dp.toPx()).coerceAtLeast(leftAxis), end.y - t.size.height - 8.dp.toPx()))
        }
        scrub?.let { i ->
            drawLine(Color(0x55FFFFFF), Offset(x(i), y0), Offset(x(i), y0 + plotH), 1f)
            drawRect(Color(0xFF0A0C16), Offset(x(i) - 6.dp.toPx(), y(values[i]) - 6.dp.toPx()), Size(12.dp.toPx(), 12.dp.toPx()))
            drawRect(color, Offset(x(i) - 4.dp.toPx(), y(values[i]) - 4.dp.toPx()), Size(8.dp.toPx(), 8.dp.toPx()))
            tooltip(m, "${labels[i]} · ${f(values[i])}$unit", Offset(x(i), y(values[i])))
        }
    }
}

data class Slice(val label: String, val value: Double, val color: Color)

/** Ring split into parts with 2dp surface gaps (e.g. where today's calories came from). */
@Composable
fun Donut(slices: List<Slice>, size: Dp, stroke: Dp = 14.dp, modifier: Modifier = Modifier, center: @Composable () -> Unit = {}) {
    val grow = rememberGrow(slices.map { it.value })
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val sw = stroke.toPx()
            val tl = Offset(sw / 2, sw / 2); val sz = Size(this.size.width - sw, this.size.height - sw)
            drawArc(Color(0x14FFFFFF), 0f, 360f, false, tl, sz, style = Stroke(sw))
            val total = slices.sumOf { it.value }
            if (total <= 0) return@Canvas
            val gapDeg = Math.toDegrees((2.dp.toPx() + sw) / (sz.width / 2.0)).toFloat()
            var start = -90f
            slices.filter { it.value > 0 }.forEach { s ->
                val sweep = (360f * (s.value / total).toFloat()) * grow
                val visible = (sweep - gapDeg).coerceAtLeast(0.5f)
                drawArc(s.color, start + gapDeg / 2, visible, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Butt))
                start += sweep
            }
        }
        center()
    }
}

/** Legend row: a coloured key beside text in text colours. */
@Composable
fun LegendItem(color: Color, label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color))
        Spacer(Modifier.width(8.dp))
        Text(label, color = V.sub, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(value, color = V.text, fontSize = 13.sp, fontFamily = Px)
    }
}

/** Radar (spider) chart: one series, values 0..1 per axis. */
@Composable
fun Radar(axes: List<String>, values: List<Float>, color: Color, modifier: Modifier = Modifier, size: Dp = 220.dp, valueLabels: List<String>? = null) {
    val m = rememberTextMeasurer()
    val grow = rememberGrow(values)
    Canvas(modifier.size(size)) {
        val c = Offset(this.size.width / 2, this.size.height / 2)
        val r = this.size.minDimension / 2 - 30.dp.toPx()
        val n = axes.size
        fun pt(i: Int, k: Float): Offset {
            val a = -PI / 2 + 2 * PI * i / n
            return Offset(c.x + (r * k * cos(a)).toFloat(), c.y + (r * k * sin(a)).toFloat())
        }
        listOf(0.25f, 0.5f, 0.75f, 1f).forEach { k ->
            val p = Path(); for (i in 0 until n) { val q = pt(i, k); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close()
            drawPath(p, Color(0x1AFFFFFF), style = Stroke(1f))
        }
        for (i in 0 until n) drawLine(Color(0x14FFFFFF), c, pt(i, 1f), 1f)
        val shape = Path()
        for (i in 0 until n) { val q = pt(i, values[i].coerceIn(0.04f, 1f) * grow); if (i == 0) shape.moveTo(q.x, q.y) else shape.lineTo(q.x, q.y) }
        shape.close()
        drawPath(shape, color.copy(alpha = 0.18f))
        drawPath(shape, color, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
        for (i in 0 until n) {
            val q = pt(i, values[i].coerceIn(0.04f, 1f) * grow)
            drawRect(Color(0xFF0A0C16), Offset(q.x - 5.dp.toPx(), q.y - 5.dp.toPx()), Size(10.dp.toPx(), 10.dp.toPx())); drawRect(color, Offset(q.x - 3.dp.toPx(), q.y - 3.dp.toPx()), Size(6.dp.toPx(), 6.dp.toPx()))
            val label = axes[i] + (valueLabels?.getOrNull(i)?.let { " $it" } ?: "")
            val t = m.measure(label, axisText.copy(color = Color(0xFFDDE1F0), fontSize = 10.sp))
            val o = pt(i, 1.18f)
            drawText(t, topLeft = Offset((o.x - t.size.width / 2).coerceIn(0f, this.size.width - t.size.width), (o.y - t.size.height / 2).coerceIn(0f, this.size.height - t.size.height)))
        }
    }
}

/** Consistency calendar: one cell per day (columns = weeks), one hue from surface to full. */
@Composable
fun Heatmap(levels: List<Int>, color: Color, modifier: Modifier = Modifier, weeks: Int = 15, onTap: ((Int) -> Unit)? = null) {
    // levels: oldest → today, 0..4. The first level must be a Monday: rows are Mon..Sun, columns weeks; days after today stay empty.
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(((7 * 16) - 4).dp).pointerInput(levels) {
            detectTapGestures { p ->
                val cell = size.width / weeks.toFloat()
                val col = (p.x / cell).toInt(); val row = (p.y / (size.height / 7f)).toInt()
                onTap?.invoke(col * 7 + row)
            }
        }) {
            val gap = 4.dp.toPx()
            val cell = min((size.width - gap * (weeks - 1)) / weeks, (size.height - gap * 6) / 7)
            for (k in 0 until weeks * 7) {
                val col = k / 7; val row = k % 7
                val li = k
                val lv = if (li in levels.indices) levels[li] else -1
                val fill = when (lv) {
                    -1 -> Color.Transparent
                    0 -> Color(0x12FFFFFF)
                    else -> color.copy(alpha = 0.22f + 0.78f * (lv / 4f))
                }
                drawRect(fill, Offset(col * (cell + gap), row * (cell + gap)), Size(cell, cell))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text("meno", color = V.sub, fontSize = 10.sp)
            (0..4).forEach { lv ->
                Box(Modifier.padding(start = 4.dp).size(10.dp).background(if (lv == 0) Color(0x12FFFFFF) else color.copy(alpha = 0.22f + 0.78f * (lv / 4f))))
            }
            Text("più", color = V.sub, fontSize = 10.sp, modifier = Modifier.padding(start = 4.dp))
        }
    }
}

/** Tiny trend line for stat tiles: de-emphasised line, accent end dot. */
@Composable
fun Sparkline(values: List<Double>, color: Color, modifier: Modifier = Modifier) {
    if (values.size < 2) { Box(modifier); return }
    Canvas(modifier) {
        val lo = values.min(); val hi = values.max(); val span = (hi - lo).takeIf { it > 0 } ?: 1.0
        fun x(i: Int) = size.width * i / (values.size - 1)
        fun y(v: Double) = (size.height * 0.85f - size.height * 0.7f * ((v - lo) / span)).toFloat()
        val p = Path(); values.forEachIndexed { i, v -> if (i == 0) p.moveTo(x(i), y(v)) else p.lineTo(x(i), y(v)) }
        drawPath(p, Color(0x99B8C0DA), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawRect(color, Offset(x(values.lastIndex) - 3.dp.toPx(), y(values.last()) - 3.dp.toPx()), Size(6.dp.toPx(), 6.dp.toPx()))
    }
}

/** Thin segmented bar: one whole split into parts (no text, rounded ends, 2dp gaps). */
@Composable
fun SegmentedBar(slices: List<Slice>, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val grow = rememberGrow(slices.map { it.value })
    Canvas(modifier.fillMaxWidth().height(height)) {
        val total = slices.sumOf { it.value }
        drawRect(Color(0xFF0A0C16))
        if (total <= 0) return@Canvas
        val gap = 2.dp.toPx()
        var x = 0f
        val parts = slices.filter { it.value > 0 }
        parts.forEachIndexed { i, s ->
            val w = (size.width * (s.value / total).toFloat() * grow - if (i < parts.lastIndex) gap else 0f).coerceAtLeast(0f)
            drawRect(s.color, Offset(x, 0f), Size(w, size.height))
            x += w + gap
        }
    }
}

/** Axis numbers: in full under 10,000, compact above (one style per axis). */
fun compact(v: Double): String = if (v >= 10_000) "${(v / 1000).roundToInt()}K" else v.roundToInt().toString()
