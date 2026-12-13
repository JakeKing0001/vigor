package app.vigor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.floor
import kotlin.random.Random

/** Hard-edged vertical bands between colours, the way old consoles faked gradients. */
fun bands(c1: Color, c2: Color, c3: Color? = null, c4: Color? = null, steps: Int = 6): Brush {
    val colors = listOfNotNull(c1, c2, c3, c4)
    val stops = mutableListOf<Pair<Float, Color>>()
    val segs = colors.size - 1
    val n = steps * segs
    for (i in 0 until n) {
        val seg = i / steps; val k = (i % steps) / (steps - 1f).coerceAtLeast(1f)
        val c = androidx.compose.ui.graphics.lerp(colors[seg], colors[seg + 1], k)
        stops += i.toFloat() / n to c
        stops += ((i + 1).toFloat() / n - 0.0001f) to c
    }
    return Brush.verticalGradient(*stops.toTypedArray())
}

object V {
    val bg = Color(0xFF0B0E1F)
    val card = Color(0xFF151A2B)   // chart surface (rings and gaps use this)
    val card2 = Color(0xFF1E2540)
    val line = Color(0x1AFFFFFF)
    val text = Color(0xFFF4F1E8)
    val sub = Color(0xFF9AA3C2)
    val faint = Color(0xFF5E6890)

    val mint = Color(0xFF5EF0C0)
    val ember = Color(0xFFFF8A4C)
    val gold = Color(0xFFFFC857)
    val blue = Color(0xFF5DA8FF)
    val purple = Color(0xFF9887EF)
    val red = Color(0xFFFF5D73)

    // Macro palette, validated for colour-blind separation and contrast on the dark surface
    val protein = Color(0xFFE24D8B)
    val carbs = Color(0xFF338CED)
    val fat = Color(0xFFD28E05)

    val edge = Color(0xFF3A4370)
    val panel = bands(Color(0xF01A2040), Color(0xF0121730), steps = 4)
    val panelDark = bands(Color(0xF7141932), Color(0xF70D1124), steps = 3)
    val hero = bands(Color(0xFF2E2470), Color(0xFF1A2A5E), Color(0xFF123A4A), steps = 4)
    val heroWarm = bands(Color(0xFF4A2040), Color(0xFF30204E), Color(0xFF1A2046), steps = 4)
    val glass = panel
    val glassEdge = Brush.verticalGradient(listOf(edge, edge))
    val mintGrad = Brush.horizontalGradient(listOf(mint, blue))
    val emberGrad = Brush.horizontalGradient(listOf(gold, ember, red))
    val backdrop = bands(Color(0xFF101530), bg)
}

/** Night sky: banded colours, twinkling pixel stars, a pixel moon and mountains on the horizon. */
@Composable
fun PixelSky(modifier: Modifier = Modifier) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(600); tick++ } }
    val stars = remember { val r = Random(7); List(70) { Triple(r.nextFloat(), r.nextFloat() * 0.75f, r.nextInt(4)) } }
    val sky = remember { bands(Color(0xFF0A0D1E), Color(0xFF151034), Color(0xFF26163F), Color(0xFF3A1C40), steps = 5) }
    Canvas(modifier.fillMaxSize()) {
        drawRect(sky)
        val px = floor(3.dp.toPx())
        fun snap(v: Float) = floor(v / px) * px
        stars.forEachIndexed { i, (x, y, kind) ->
            if ((i + tick) % 7 == 0) return@forEachIndexed
            val col = if (kind == 0) Color(0xFFFFE9A8) else Color(0xCCDDE3FF)
            val sx = snap(x * size.width); val sy = snap(y * size.height)
            drawRect(col.copy(alpha = if (kind == 3) 0.5f else 0.9f), Offset(sx, sy), Size(px, px))
            if (kind == 0 && (tick + i) % 3 == 0) {
                val c = col.copy(alpha = 0.5f)
                drawRect(c, Offset(sx - px, sy), Size(px, px)); drawRect(c, Offset(sx + px, sy), Size(px, px))
                drawRect(c, Offset(sx, sy - px), Size(px, px)); drawRect(c, Offset(sx, sy + px), Size(px, px))
            }
        }
        val moon = listOf("..aaaa..", ".aaaaaa.", "aabaaaaa", "aaaaaaaa", "aaaaacaa", "aaaaaaaa", ".aaaaaa.", "..aaaa..")
        sprite(moon, Color(0xFFFFF1C9), Offset(snap(size.width * 0.78f), snap(size.height * 0.07f)), px * 2,
            mapOf('b' to Color(0xFFFFFBEA), 'c' to Color(0xFFE8D9A8)), alpha = 0.85f)
        val base = size.height
        fun ridge(seed: Int, height: Float, col: Color) {
            val r = Random(seed)
            var y = base - height
            var x = 0f
            while (x < size.width) {
                y = (y + (r.nextInt(3) - 1) * px).coerceIn(base - height * 1.5f, base - height * 0.6f)
                drawRect(col, Offset(x, snap(y)), Size(px * 2, base - snap(y)))
                x += px * 2
            }
        }
        ridge(3, size.height * 0.16f, Color(0xFF2A1A3E))
        ridge(9, size.height * 0.09f, Color(0xFF1A1230))
    }
}

@Composable
fun VigorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = V.mint, onPrimary = Color(0xFF052A20), secondary = V.ember, tertiary = V.gold,
            background = V.bg, surface = V.card, onSurface = V.text, onBackground = V.text,
            surfaceVariant = V.card2, onSurfaceVariant = V.sub, outline = V.edge, error = V.red
        ),
        content = content
    )
}
