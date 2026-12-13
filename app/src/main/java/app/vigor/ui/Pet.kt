package app.vigor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.vigor.game.Companion
import kotlinx.coroutines.delay
import kotlin.math.floor

// Ember, drawn as a 16×16 pixel sprite. Two flicker frames, a 1-pixel bob and a blink.
private val topA = listOf(
    "......o.........", ".....oao........", ".....oaao...o...", "....oaaao..oao..", "...oaabaao.oao.."
)
private val topB = listOf(
    ".........o......", "........oao.....", "...o...oaao.....", "..oao..oaaao....", "..oao.oaabaao..."
)
private val body = listOf(
    "..oaabbbbaaaao..", "..oabbbbbbbbao..", ".oabbbcccbbbbao.", ".oabbcccccccbao.", "oabbccccccccbbao",
    "oabcccccccccccbo", "oabcccccccccccbo", "oabbcccccccccbao", ".oabbcccccccbao.", "..oaabbbbbbaao..", "....oooooooo...."
)

private data class Palette(val a: Color, val b: Color, val c: Color)
private val palettes = listOf(
    Palette(Color(0xFFFFB627), Color(0xFFFFE066), Color(0xFFFFF7C2)),
    Palette(Color(0xFFFF7A2F), Color(0xFFFFB547), Color(0xFFFFE7A3)),
    Palette(Color(0xFFE8432E), Color(0xFFFF8A3D), Color(0xFFFFD08A)),
    Palette(Color(0xFFD6336C), Color(0xFFFF6B3D), Color(0xFFFFC56E)),
    Palette(Color(0xFF7B5CFF), Color(0xFFFF6BB5), Color(0xFFFFD9F2))
)

@Composable
fun EmberPet(petXp: Int, mood: Companion.Mood, size: Dp = 120.dp, modifier: Modifier = Modifier) {
    val stage = Companion.stage(petXp)
    val idx = Companion.stages.indexOf(stage)
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(220); tick++ } }
    val frameB = (tick / 2) % 2 == 1
    val bob = if ((tick / 4) % 2 == 0) 0 else 1
    val blinking = tick % 18 == 0
    val pal = palettes[idx]

    Canvas(modifier.size(size)) {
        val wings = idx == 4
        val cols = if (wings) 22 else 16
        val rows = 20
        val px = floor(minOf(this.size.width / cols, this.size.height / rows) * (0.62f + 0.38f * stage.scale)).coerceAtLeast(1f)
        val ox = floor((this.size.width - px * cols) / 2)
        val oy = floor(this.size.height - px * 19)
        val grid = ((if (frameB) topB else topA) + body).toMutableList()
        val pad = if (wings) 3 else 0
        val sprites = grid.map { ".".repeat(pad) + it + ".".repeat(pad) }.toMutableList()
        if (wings) {
            val wl = listOf("", "", "", "", "", "yy.", "oyy", "oyy", ".oy", "..o")
            for (i in wl.indices) if (wl[i].isNotEmpty()) {
                val r = i + 3
                val row = sprites[r].toCharArray()
                wl[i].forEachIndexed { k, ch -> if (ch != '.') { row[k] = ch; row[cols - 1 - k] = ch } }
                sprites[r] = String(row)
            }
        }
        val top = Offset(ox, oy - bob * px)
        // soft pixel shadow
        val sw = 10
        drawRect(Color(0x55000000), Offset(ox + floor((cols - sw) / 2f) * px, oy + px * 18), Size(sw * px, px))
        sprite(sprites, pal.a, top, px, mapOf('a' to pal.a, 'b' to pal.b, 'c' to pal.c))
        if (idx == 3) { // logs under the bonfire
            sprite(listOf("..onnnnnnnnnno..", "...oooooooooo..."), pal.a, Offset(top.x, top.y + 16 * px), px)
        }
        // face, in sprite coordinates (core area rows 9–13)
        val face = Color(0xFF2A1430)
        fun dot(c: Int, r: Int, col: Color = face) =
            drawRect(col, Offset(top.x + (c + pad) * px, top.y + r * px), Size(px + 0.5f, px + 0.5f))
        val closed = blinking || mood == Companion.Mood.SLEEPY
        when {
            mood == Companion.Mood.HAPPY || mood == Companion.Mood.PROUD -> {
                dot(4, 10); dot(5, 9); dot(6, 10); dot(9, 10); dot(10, 9); dot(11, 10)
                dot(3, 12, Color(0xFFFF8FB1)); dot(12, 12, Color(0xFFFF8FB1))
                dot(6, 12); dot(9, 12); dot(7, 13); dot(8, 13)
            }
            closed -> { dot(4, 10); dot(5, 10); dot(6, 10); dot(9, 10); dot(10, 10); dot(11, 10); dot(7, 12); dot(8, 12) }
            else -> {
                dot(5, 9); dot(5, 10); dot(10, 9); dot(10, 10)
                if (mood == Companion.Mood.HUNGRY) { dot(7, 12); dot(8, 12); dot(7, 13); dot(8, 13) }
                else { dot(7, 12); dot(8, 12) }
            }
        }
        if (mood == Companion.Mood.SLEEPY) {
            val z = (tick / 3) % 3
            sprite(listOf("ooo", "..o", ".o.", "o..", "ooo").map { it.replace('o', 'w') }, pal.a,
                Offset(top.x + (cols - 2) * px, top.y + (1 - z) * px), px * 0.8f, alpha = 0.8f)
        }
        if (mood == Companion.Mood.PROUD && frameB) {
            sprite(PixelIcon.STAR.rows, Color(0xFFFFD34D), Offset(top.x + (cols - 3) * px, top.y - px), px * 0.45f)
        }
    }
}
