package app.vigor.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.vigor.Toast
import app.vigor.science.Advice
import app.vigor.science.Evidence
import app.vigor.science.Tone
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

val PanelShape = PixelShape(3.dp)
val SmallShape = PixelShape(2.dp)

/**
 * RPG dialog box: flat banded fill, 2 dp outline, a light bevel on top,
 * a hard drop shadow and a press that sinks the box onto its shadow.
 */
@Composable
fun Glass(modifier: Modifier = Modifier, brush: Brush = V.panel, padding: Dp = 18.dp, onClick: (() -> Unit)? = null, edge: Color = V.edge, content: @Composable ColumnScope.() -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val shadow = with(LocalDensity.current) { 4.dp.toPx() }
    Column(
        modifier
            .graphicsLayer { translationY = if (pressed) shadow / 2 else 0f }
            .drawBehind {
                val o = PanelShape.createOutline(size, layoutDirection, this)
                translate(0f, if (pressed) shadow / 2 else shadow) { drawOutline(o, Color(0x99000000)) }
            }
            .clip(PanelShape)
            .background(brush)
            .drawWithContent {
                drawContent()
                val s = 3.dp.toPx(); val b = 2.dp.toPx()
                drawRect(Color(0x22FFFFFF), Offset(2 * s, b), Size(size.width - 4 * s, b))
                drawRect(Color(0x33000000), Offset(2 * s, size.height - 2 * b), Size(size.width - 4 * s, b))
            }
            .border(2.dp, edge, PanelShape)
            .then(if (onClick != null) Modifier.clickable(src, null, onClick = onClick) else Modifier)
            .padding(padding),
        content = content
    )
}

/** Cards pop in one after another with a stepped slide. */
@Composable
fun Reveal(index: Int, content: @Composable () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(40L * index.coerceAtMost(8)); a.animateTo(1f, tween(260)) }
    Box(Modifier.graphicsLayer {
        val stepped = floor(a.value * 4) / 4f
        alpha = if (stepped > 0f) 1f else 0f
        translationY = (1 - stepped) * 40f
    }) { content() }
}

@Composable
fun Overline(text: String, modifier: Modifier = Modifier, color: Color = V.sub) {
    Text(text.uppercase(), color = color, fontSize = 10.sp, fontFamily = Px, letterSpacing = 1.sp, modifier = modifier)
}

/** Pixel icon in a framed slot, like an inventory cell. */
@Composable
fun IconBadge(icon: PixelIcon, tint: Color, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(SmallShape).background(darken(tint, 0.72f)).border(2.dp, darken(tint, 0.35f), SmallShape),
        contentAlignment = Alignment.Center
    ) { PixelSprite(icon, tint, size * 0.7f) }
}

/** A number that counts up, in the pixel font. */
@Composable
fun CountUp(value: Int, fontSize: TextUnit, modifier: Modifier = Modifier, color: Color = V.text, suffix: String = "") {
    val v by animateIntAsState(value, tween(700), label = "count")
    Text("$v$suffix", color = color, fontSize = fontSize, fontFamily = Px, modifier = modifier)
}

@Composable
fun Title(text: String, modifier: Modifier = Modifier, sub: String? = null) {
    Column(modifier.padding(top = 16.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(V.gold))
            Spacer(Modifier.width(8.dp))
            Text(text, color = V.text, fontSize = 17.sp, fontFamily = Px)
        }
        if (sub != null) Text(sub, color = V.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
fun ScreenHeader(title: String, sub: String? = null, overline: String? = null) {
    Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp)) {
        if (overline != null) Overline(overline, color = V.mint)
        Spacer(Modifier.height(4.dp))
        Box {
            Text(title, color = Color(0xFF000000), fontSize = 30.sp, fontFamily = Px, modifier = Modifier.offset(3.dp, 3.dp))
            Text(title, color = V.text, fontSize = 30.sp, fontFamily = Px)
        }
        if (sub != null) Text(sub, color = V.sub, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Chunky pixel button on a darker ledge; pressing pushes it down onto the ledge. */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = V.mint, filled: Boolean = true, enabled: Boolean = true, icon: PixelIcon? = null, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val ledge = 4.dp
    val face = if (!enabled) Color(0xFF2A3050) else if (filled) color else darken(color, 0.72f)
    val fg = if (!enabled) V.faint else if (filled) Color(0xFF0A0C16) else lighten(color, 0.25f)
    Box(modifier.clickable(src, null, enabled = enabled, onClick = onClick), propagateMinConstraints = true) {
        Box(Modifier.matchParentSize().padding(top = ledge).clip(SmallShape).background(darken(face, 0.5f)))
        Row(
            Modifier.padding(bottom = if (pressed) 0.dp else ledge).offset(y = if (pressed) ledge else 0.dp)
                .clip(SmallShape).background(face)
                .drawWithContent {
                    drawContent()
                    drawRect(Color(0x40FFFFFF), Offset(4.dp.toPx(), 2.dp.toPx()), Size(size.width - 8.dp.toPx(), 2.dp.toPx()))
                }
                .border(2.dp, if (filled && enabled) darken(face, 0.5f) else darken(color, 0.25f), SmallShape)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) { PixelSprite(icon, if (filled) darken(color, 0.55f) else color, 18.dp); Spacer(Modifier.width(8.dp)) }
            Text(text.uppercase(), color = fg, fontFamily = Px, fontSize = 12.sp, textAlign = TextAlign.Center, letterSpacing = 0.5.sp)
        }
    }
}

/** Ring made of separate pixel blocks that light up as progress grows. */
@Composable
fun Ring(progress: Float, color: Color, size: Dp, stroke: Dp = 12.dp, track: Color = Color(0x1FFFFFFF), brush: Brush? = null, content: @Composable () -> Unit = {}) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1.25f), tween(900), label = "ring")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = stroke.toPx()
            val n = when { size.value >= 120 -> 36; size.value >= 60 -> 24; else -> 12 }
            val r = this.size.minDimension / 2 - sw / 2
            val c = Offset(this.size.width / 2, this.size.height / 2)
            val block = (sw * 0.95f).coerceAtLeast(2f)
            val lit = p.coerceAtMost(1f) * n
            val over = (p - 1f).coerceAtLeast(0f) * n
            for (i in 0 until n) {
                val a = -Math.PI / 2 + 2 * Math.PI * (i + 0.5) / n
                val x = floor(c.x + r * cos(a).toFloat() - block / 2); val y = floor(c.y + r * sin(a).toFloat() - block / 2)
                val col = when {
                    i < over -> V.red
                    i < lit -> if (i == lit.toInt() - 1 || (i == n - 1)) lighten(color, 0.35f) else color
                    else -> track
                }
                if (i < lit) drawRect(Color(0x66000000), Offset(x, y + 2f), Size(block, block))
                drawRect(col, Offset(x, y), Size(block, block))
            }
        }
        content()
    }
}

/** Segmented gauge, like HP/MP in an RPG: outlined track with square blocks. */
@Composable
fun Bar(progress: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp, brush: Brush? = null) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(700), label = "bar")
    Canvas(modifier.height(height + 4.dp)) {
        val b = 2.dp.toPx()
        drawRect(Color(0xFF0A0C16), size = size)
        drawRect(Color(0xFF1C2238), Offset(b, b), Size(size.width - 2 * b, size.height - 2 * b))
        val inner = size.width - 2 * b
        val seg = (6.dp.toPx()).coerceAtLeast(3f); val gap = 2.dp.toPx()
        val n = floor((inner + gap) / (seg + gap)).toInt().coerceAtLeast(1)
        val segW = (inner - gap * (n - 1)) / n
        val lit = p * n
        val h = size.height - 2 * b
        for (i in 0 until n) {
            if (i >= lit) break
            val x = b + i * (segW + gap)
            val partial = (lit - i).coerceAtMost(1f)
            drawRect(color, Offset(x, b), Size(segW * partial, h))
            drawRect(lighten(color, 0.4f), Offset(x, b), Size(segW * partial, (h / 3).coerceAtLeast(1f)))
        }
    }
}

/** Macro row: coloured key + text in text colours + gauge. */
@Composable
fun MacroBar(label: String, value: Double, target: Int, color: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(color))
            Spacer(Modifier.width(6.dp))
            Text(label, color = V.sub, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1)
            Text("${value.toInt()}", color = V.text, fontSize = 13.sp, fontFamily = Px)
            Text("/$target", color = V.sub, fontSize = 11.sp, fontFamily = Px)
        }
        Spacer(Modifier.height(4.dp))
        Bar((value / target.coerceAtLeast(1)).toFloat(), color, Modifier.fillMaxWidth(), 6.dp)
    }
}

@Composable
fun AdviceCard(a: Advice, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val color = when (a.tone) { Tone.GOOD -> V.mint; Tone.WARN -> V.ember; Tone.INFO -> V.blue }
    val icon = when (a.tone) { Tone.GOOD -> PixelIcon.CHECK; Tone.WARN -> PixelIcon.BOLT; Tone.INFO -> PixelIcon.CRYSTAL }
    Glass(modifier.fillMaxWidth(), padding = 16.dp, onClick = { open = !open }) {
        Row(verticalAlignment = Alignment.Top) {
            IconBadge(icon, color, 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(a.title, color = V.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.height(3.dp))
                Text(a.body, color = V.sub, fontSize = 13.sp, lineHeight = 18.sp)
                AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    val s = Evidence.get(a.sourceId)
                    Row(Modifier.padding(top = 10.dp).clip(SmallShape).background(Color(0xFF0F1424)).border(2.dp, Color(0xFF2A3152), SmallShape).padding(12.dp)) {
                        PixelSprite(PixelIcon.BOOK, V.gold, 18.dp)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(s?.claim ?: a.sourceId, color = V.text, fontSize = 12.sp, lineHeight = 17.sp)
                            if (s != null) Text(s.citation, color = V.sub, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                if (!open) Text("> PERCHÉ? TOCCA PER LA FONTE", color = V.faint, fontSize = 9.sp, fontFamily = Px, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

/** Stat tile: icon, value, label, optional sparkline. */
@Composable
fun StatTile(label: String, value: String, icon: PixelIcon, tint: Color, modifier: Modifier = Modifier, trend: List<Double> = emptyList(), sub: String? = null) {
    Glass(modifier, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, tint, 30.dp)
            Spacer(Modifier.weight(1f))
            if (trend.size >= 2) Sparkline(trend, tint, Modifier.width(44.dp).height(22.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(value, color = V.text, fontSize = 16.sp, fontFamily = Px, maxLines = 1)
        Text(label, color = V.sub, fontSize = 11.sp)
        if (sub != null) Text(sub, color = V.faint, fontSize = 10.sp)
    }
}

@Composable
fun StatChip(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.clip(SmallShape).background(Color(0xFF0F1424)).border(2.dp, Color(0xFF262D4A), SmallShape).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Box(Modifier.width(16.dp).height(4.dp).background(color))
        Spacer(Modifier.height(6.dp))
        Text(value, color = V.text, fontFamily = Px, fontSize = 15.sp, maxLines = 1)
        Text(label, color = V.sub, fontSize = 11.sp)
    }
}

@Composable
fun ToastHost(toast: Toast?, onDone: () -> Unit) {
    var shown by remember { mutableStateOf<Toast?>(null) }
    LaunchedEffect(toast) {
        if (toast != null) {
            shown = toast
            delay(if (toast.big) 3200 else 2200)
            shown = null
            onDone()
        }
    }
    val t = shown
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(t != null && !t.big, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(16.dp),
            enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
            val last = remember(t) { t }
            if (last != null) Glass(Modifier.fillMaxWidth(), brush = V.panelDark, padding = 14.dp, edge = V.gold) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(PixelIcon.STAR, V.gold, 34.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(last.title, color = V.text, fontFamily = Px, fontSize = 13.sp)
                        if (last.body.isNotBlank()) Text(last.body, color = V.sub, fontSize = 13.sp)
                    }
                }
            }
        }
        AnimatedVisibility(t != null && t.big, Modifier.align(Alignment.Center),
            enter = scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) + fadeIn(), exit = scaleOut() + fadeOut()) {
            val last = remember(t) { t }
            if (last != null) Box(Modifier.fillMaxSize().background(Color(0xB3060812)), contentAlignment = Alignment.Center) {
                Glass(Modifier.padding(28.dp), brush = V.hero, padding = 26.dp, edge = V.gold) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LevelBurst()
                        Text(last.title.uppercase(), color = V.gold, fontFamily = Px, fontSize = 22.sp, textAlign = TextAlign.Center)
                        if (last.body.isNotBlank()) Text(last.body, color = V.text, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 20.sp)
                    }
                }
            }
        }
    }
}

/** A crown that hops while pixel sparks orbit it. */
@Composable
private fun LevelBurst() {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(1400)) }
    Canvas(Modifier.size(96.dp)) {
        val (px, o) = pixelFit(16, 16)
        val hop = floor(sin(a.value * Math.PI * 3).toFloat().coerceAtLeast(0f) * 2) * px
        sprite(PixelIcon.CROWN.rows, V.gold, Offset(o.x + 2 * px, o.y + 2 * px - hop), px)
        val c = Offset(size.width / 2, size.height / 2)
        for (i in 0 until 8) {
            val ang = i * Math.PI / 4 + a.value * 2
            val r = size.minDimension * (0.3f + 0.18f * a.value)
            val x = floor(c.x + r * cos(ang).toFloat()); val y = floor(c.y + r * sin(ang).toFloat())
            drawRect(if (i % 2 == 0) V.gold else V.text, Offset(x, y), Size(px, px))
        }
    }
}

fun Double.fmt1() = if (this % 1.0 == 0.0) this.toInt().toString() else "%.1f".format(this)
