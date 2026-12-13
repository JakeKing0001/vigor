package app.vigor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.vigor.R
import kotlin.math.floor
import kotlin.math.max

/** Vigor Pixel: the app's own 5×7 pixel font (built by tools/make_font.py). */
val Px = FontFamily(Font(R.font.vigor_pixel))

/** Rectangle with two-step "staircase" corners, like an old RPG dialog box. */
class PixelShape(private val step: Dp = 3.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val s = with(density) { step.toPx() }
        val w = size.width; val h = size.height
        val p = Path().apply {
            moveTo(2 * s, 0f); lineTo(w - 2 * s, 0f); lineTo(w - 2 * s, s); lineTo(w - s, s); lineTo(w - s, 2 * s); lineTo(w, 2 * s)
            lineTo(w, h - 2 * s); lineTo(w - s, h - 2 * s); lineTo(w - s, h - s); lineTo(w - 2 * s, h - s); lineTo(w - 2 * s, h)
            lineTo(2 * s, h); lineTo(2 * s, h - s); lineTo(s, h - s); lineTo(s, h - 2 * s); lineTo(0f, h - 2 * s)
            lineTo(0f, 2 * s); lineTo(s, 2 * s); lineTo(s, s); lineTo(2 * s, s); close()
        }
        return Outline.Generic(p)
    }
}

private val OUTLINE = Color(0xFF0A0C16)
private val fixed = mapOf(
    'o' to OUTLINE, 'w' to Color(0xFFF4F1E8), 'y' to Color(0xFFFFD34D), 'n' to Color(0xFF8A5A3B),
    'g' to Color(0xFF9AA3B5), 'r' to Color(0xFFE8444A), 'l' to Color(0xFF4CC26B), 'k' to Color(0xFFFF8FB1)
)

fun lighten(c: Color, k: Float) = lerp(c, Color.White, k)
fun darken(c: Color, k: Float) = lerp(c, Color.Black, k)

/** Draws a sprite given as rows of characters: a = tint, b = light tint, c = dark tint, '.' = empty. */
fun DrawScope.sprite(rows: List<String>, tint: Color, topLeft: Offset, px: Float, extra: Map<Char, Color> = emptyMap(), alpha: Float = 1f) {
    val light = lighten(tint, 0.45f); val dark = darken(tint, 0.35f)
    rows.forEachIndexed { r, line ->
        line.forEachIndexed { c, ch ->
            val col = extra[ch] ?: when (ch) { 'a' -> tint; 'b' -> light; 'c' -> dark; '.', ' ' -> null; else -> fixed[ch] }
            if (col != null) drawRect(col.copy(alpha = col.alpha * alpha), Offset(topLeft.x + c * px, topLeft.y + r * px), Size(px + 0.5f, px + 0.5f))
        }
    }
}

/** Integer pixel size that fits [cols]×[rows] into the box, so every pixel is the same size. */
fun DrawScope.pixelFit(cols: Int, rows: Int): Pair<Float, Offset> {
    val px = max(1f, floor(minOf(size.width / cols, size.height / rows)))
    return px to Offset(floor((size.width - px * cols) / 2), floor((size.height - px * rows) / 2))
}

@Composable
fun PixelSprite(icon: PixelIcon, tint: Color, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val rows = icon.rows
        val (px, o) = pixelFit(12, 12)
        sprite(rows, tint, o, px)
    }
}

/** Original 12×12 icons. o outline · a/b/c tint · w white · y gold · n brown · g grey · r red · l leaf. */
enum class PixelIcon(vararg r: String) {
    HEART("............", ".oooo..oooo.", "oabbaooaaaao", "oabaaaaaaaco", "oaaaaaaaaaco", "oaaaaaaaacco",
        ".oaaaaaaaco.", "..oaaaaaco..", "...oaaaco...", "....oaco....", ".....oo.....", "............"),
    POTION("....oooo....", "....onno....", "....oooo....", ".....oo.....", "....owwo....", "...owaaao...",
        "..owbaaaao..", "..oabaaaco..", "..oaaaaaco..", "..oaaaacco..", "...occcco...", "....oooo...."),
    MEAT("............", "......oooo..", ".....oaaaao.", "....oabaaaco", "....oaaaaaco", "...oaaaaacco",
        "...oaaaacco.", "..owocccoo..", ".owwo.oo....", "owwo........", ".oo.........", "............"),
    BOOT("............", "...oooo.....", "...oabo.....", "...oaao.....", "...oaao.....", "...oaaoooo..",
        "..oaaaaaaao.", "..oabaaaaaao", "..oaaaaaaaao", "..oooooooooo", "..onnnnnnnno", "..oooooooooo"),
    MOON("............", "....oooo....", "...oaaao....", "..oabao.....", "..oaao......", ".oaaao...w..",
        ".oaaao..www.", ".oaaaao..w..", "..oaaaaoooo.", "..ocaaaaaco.", "...occcccoo.", "....oooo...."),
    STAR(".....oo.....", "....obbo....", "....oaao....", "ooooobaaoooo", "obaaaaaaaaco", ".oaaaaaaaco.",
        "..oaaaaaco..", "..oaaaaaco..", ".oaaacaaaco.", ".oaco..ocao.", ".oco....oco.", ".oo......oo."),
    FLAME(".....o......", "....oao.....", "....oaao....", "...oaaao.o..", "..oaayaaoao.", "..oayyaaaao.",
        ".oayyyyaaaao", ".oayywyyaaao", ".oaywwwyyaao", ".oaywwwwyao.", "..oaywwyao..", "...oooooo..."),
    SWORD("..........oo", ".........owo", "........owgo", ".......owgo.", "......owgo..", "..o..owgo...",
        "..oyowgo....", "...oyoo.....", "..onoyo.....", ".ono.oo.....", "ono.........", "oo.........."),
    SHIELD("............", ".oooooooooo.", ".oabbaaaaao.", ".oabaaaaaco.", ".oaaaoaaaco.", ".oaaowoaaco.",
        ".oaaaoaaaco.", "..oaaaaaco..", "..oaaaaaco..", "...oaaaco...", "....oaco....", ".....oo....."),
    CHEST("............", "..oooooooo..", ".onnnnnnnno.", ".onaaaaaano.", "oooooooooooo", "onnnnoyonnno",
        "onnnnoyonnno", "onnnnnonnnno", "onnnnnnnnnno", "oaaaaaaaaaao", "oooooooooooo", "............"),
    COIN("....oooo....", "..oobbaaoo..", ".obbaaaaaco.", ".obaaooaaco.", "obaaoaaoaaco", "oaaaoaaaaaco",
        "oaaaoaaaaaco", "oaaaoaaoaaco", ".oaaaooaacco", ".ocaaaaacco.", "..oocccooo..", "....oooo...."),
    BOOK(".oooooooooo.", ".onaaaaaaao.", ".onaowwwoao.", ".onaaaaaaao.", ".onaowwoaao.", ".onaaaaaaao.",
        ".onaaaaaaao.", ".onaaaaaaao.", ".onoooooooo.", ".onwwwwwwwo.", ".ooooooooo..", "............"),
    KETTLEBELL("....oooo....", "...oo..oo...", "...o....o...", "..oooooooo..", ".oaaaaaaaao.", ".oabaaaaaco.",
        "oaaaaaaaaaco", "oabaaaaaaaco", "oaaaaaaaaaco", "oaaaaaaaacco", ".occcccccco.", "..oooooooo.."),
    DUMBBELL("............", "............", ".oo......oo.", "oaao....oaao", "oabooooooaao", "oaaonnnnoaao",
        "oaaonnnnoaao", "oaaooooooaco", "oaao....oaco", ".oo......oo.", "............", "............"),
    APPLE(".....oo.....", "......onoll.", "...ooo.oool.", "..oabaoaaao.", ".oabaaaaaaco", ".oaaaaaaaaco",
        ".oaaaaaaaaco", ".oaaaaaaacco", "..oaaaaacco.", "..oaaaaaaco.", "...occoocco.", "....oo..oo.."),
    BOLT("......oooo..", ".....oaao...", "....oaao....", "...oaao.....", "..oaaoooo...", ".oaaaaaao...",
        ".ooooaao....", "....oao.....", "...oao......", "..oao.......", "..oo........", "............"),
    CROWN("............", "............", "o....oo....o", "oo..oaao..oo", "oao.oaao.oao", "oaaoaaaaoaao",
        "oaaaaaaaaaao", "oaayaaaayaao", "oaaaaaaaaaao", "occcccccccco", "oooooooooooo", "............"),
    HOURGLASS("oooooooooooo", ".oaaaaaaaao.", "..oaaaaaao..", "...oaaaao...", "....oaao....", ".....oo.....",
        "....o..o....", "...o.aa.o...", "..o.aaaa.o..", ".oaaaaaaaao.", "oooooooooooo", "............"),
    CRYSTAL("....oooo....", "..oowbaaoo..", ".owbaaaaaao.", ".obaaaaaaao.", "oaaaaaaaaaco", "oaaaaaaaaaco",
        ".oaaaaaaaco.", ".ocaaaaacco.", "..oooooooo..", "..onnnnnno..", ".onnnnnnnno.", ".oooooooooo."),
    HELMET("....oooo....", "..ooaaaaoo..", ".oabaaaaaao.", ".obaaaaaaco.", "oaaaaaaaaaco", "oaoooooooaco",
        "oaoooooooaco", "oaaaaoaaaaco", "oaaaaoaaaaco", "oaaaaoaaacco", ".occcoccco..", "..ooooooo..."),
    SUN(".....aa.....", ".a...aa...a.", "..a.oooo.a..", "...obbaao...", "..obaaaaco..", "aaoaaaaacoaa",
        "aaoaaaaacoaa", "..oaaaacco..", "...occcco...", "..a.oooo.a..", ".a...aa...a.", ".....aa....."),
    CHECK("............", "..........oo", ".........oao", "........oao.", "oo.....oao..", "oaoo..oao...",
        ".oaaooao....", "..oaaaao....", "...oaao.....", "....oo......", "............", "............"),
    PLUS("....oooo....", "....oaao....", "....oaao....", "oooooaaooooo", "oaaaaaaaaaao", "oaaaaaaaaaao",
        "oooooaaooooo", "....oaao....", "....oaao....", "....oooo....", "............", "............"),
    EYE("............", "............", "....oooo....", "..oowwwwoo..", ".owwwoowwwo.", "owwwoaaowwwo",
        "owwwoaaowwwo", ".owwwoowwwo.", "..oowwwwoo..", "....oooo....", "............", "............"),
    KEY("............", "............", ".oooo.......", "oaaaao......", "oaooaoooooo.", "oaooaaaaaaao",
        "oaaaaooaoao.", ".oooo..o.o..", "............", "............", "............", "............"),
    GEAR("....oooo....", ".oo.oaao.oo.", ".oaooaaooao.", "..oaaaaaao..", "ooaaaooaaaoo", "oaaao..oaaao",
        "oaaao..oaaao", "ooaaaooaaaoo", "..oaaaaaao..", ".oaooaaooao.", ".oo.oaao.oo.", "....oooo...."),
    SCROLL("............", ".oooooooooo.", "owwwwwwwwwwo", ".oaaaaaaaao.", ".oaoooooaao.", ".oaaaaaaaao.",
        ".oaooooaaao.", ".oaaaaaaaao.", ".oaoooooaao.", ".oaaaaaaaao.", "owwwwwwwwwwo", ".oooooooooo."),
    TROPHY("oooooooooooo", "oaabaaaaaaao", "oaabaaaaacao", ".oaaaaaaaco.", "..oaaaaaco..", "...oaaaco...",
        "....oaco....", ".....oo.....", "....oaao....", "...oaaaao...", "..oooooooo..", "............"),
    CLOCK("....oooo....", "..oowwwwoo..", ".owwwwowwwo.", ".owwwwowwwo.", "owwwwwowwwwo", "owwwwwowwwwo",
        "owwwwwoooowo", "owwwwwwwwwwo", ".owwwwwwwwo.", ".owwwwwwwwo.", "..oowwwwoo..", "....oooo...."),
    WATCH("...oooooo...", "...oaaaao...", "..oooooooo..", ".oowwwwwwoo.", ".owwwowwwwo.", ".owwwowwwwoo",
        ".owwwoooowoo", ".owwwwwwwwo.", ".oowwwwwwoo.", "..oooooooo..", "...oaaaao...", "...oooooo..."),
    HEARTBEAT("............", ".oooo..oooo.", "oaaaaooaaaao", "oaaaaaaaaaao", "oooooaooaooo", "....oaooao..",
        "oooooaooaooo", ".oaaaoaoaco.", "..oaaaoaco..", "...oaaaco...", "....oaco....", ".....oo.....");

    val rows: List<String> = r.map { it.padEnd(12, '.').take(12) }
}
