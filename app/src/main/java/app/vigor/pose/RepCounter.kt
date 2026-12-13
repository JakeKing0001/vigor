package app.vigor.pose

import android.graphics.PointF
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseLandmark
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

enum class PoseExercise(val label: String, val setup: String) {
    PUSHUP("Piegamenti", "Appoggia il telefono a terra di lato, a 1,5–2 m: devono vedersi spalle, gomiti, anche e caviglie."),
    SQUAT("Squat", "Metti il telefono di lato all'altezza del bacino, a 2–3 m: corpo intero nell'inquadratura."),
    JACKS("Jumping jack", "Telefono davanti a te a 2–3 m, in verticale: braccia e piedi devono vedersi.")
}

/**
 * Counts repetitions from body landmarks with hysteresis on joint angles (a rep counts only after
 * a full range of motion), and gives one form cue at a time.
 */
class RepCounter(val exercise: PoseExercise) {
    var reps = 0; private set
    var cue: String = "Mettiti in posizione"; private set
    var visible = false; private set
    var angle = 0.0; private set
    private var down = false
    private var smoothed: Double? = null

    fun reset() { reps = 0; down = false; smoothed = null }

    /** Returns true when a new rep was counted. */
    fun onPose(pose: Pose): Boolean {
        val lm = { t: Int -> pose.getPoseLandmark(t)?.takeIf { it.inFrameLikelihood > 0.5f }?.position }
        return when (exercise) {
            PoseExercise.PUSHUP -> {
                val side = bestSide(pose)
                val s = lm(if (side) PoseLandmark.LEFT_SHOULDER else PoseLandmark.RIGHT_SHOULDER)
                val e = lm(if (side) PoseLandmark.LEFT_ELBOW else PoseLandmark.RIGHT_ELBOW)
                val w = lm(if (side) PoseLandmark.LEFT_WRIST else PoseLandmark.RIGHT_WRIST)
                val h = lm(if (side) PoseLandmark.LEFT_HIP else PoseLandmark.RIGHT_HIP)
                val a = lm(if (side) PoseLandmark.LEFT_ANKLE else PoseLandmark.RIGHT_ANKLE)
                    ?: lm(if (side) PoseLandmark.LEFT_KNEE else PoseLandmark.RIGHT_KNEE)
                if (s == null || e == null || w == null) { visible = false; cue = "Non vedo braccio e spalla"; return false }
                visible = true
                val elbow = smooth(angle(s, e, w))
                val body = if (h != null && a != null) angle(s, h, a) else 180.0
                cue = when {
                    body < 150 -> "Tieni il bacino in linea con spalle e caviglie"
                    down -> "Ora spingi su!"
                    else -> "Scendi con il petto vicino a terra"
                }
                step(elbow, downBelow = 95.0, upAbove = 150.0)
            }
            PoseExercise.SQUAT -> {
                val side = bestSide(pose)
                val h = lm(if (side) PoseLandmark.LEFT_HIP else PoseLandmark.RIGHT_HIP)
                val k = lm(if (side) PoseLandmark.LEFT_KNEE else PoseLandmark.RIGHT_KNEE)
                val a = lm(if (side) PoseLandmark.LEFT_ANKLE else PoseLandmark.RIGHT_ANKLE)
                if (h == null || k == null || a == null) { visible = false; cue = "Non vedo anca, ginocchio e caviglia"; return false }
                visible = true
                val knee = smooth(angle(h, k, a))
                cue = when {
                    down -> "Spingi con i talloni e risali"
                    knee < 125 -> "Ancora un po' più giù"
                    else -> "Scendi, cosce parallele al pavimento"
                }
                step(knee, downBelow = 105.0, upAbove = 160.0)
            }
            PoseExercise.JACKS -> {
                val ls = lm(PoseLandmark.LEFT_SHOULDER); val rs = lm(PoseLandmark.RIGHT_SHOULDER)
                val lw = lm(PoseLandmark.LEFT_WRIST); val rw = lm(PoseLandmark.RIGHT_WRIST)
                val la = lm(PoseLandmark.LEFT_ANKLE); val ra = lm(PoseLandmark.RIGHT_ANKLE)
                if (ls == null || rs == null || lw == null || rw == null || la == null || ra == null) {
                    visible = false; cue = "Allontanati: devo vedere mani e piedi"; return false
                }
                visible = true
                val shoulderW = hypot(ls.x - rs.x, ls.y - rs.y).toDouble().coerceAtLeast(1.0)
                val armsUp = lw.y < ls.y && rw.y < rs.y
                val feetApart = abs(la.x - ra.x) > shoulderW * 1.3
                val open = armsUp && feetApart
                val closed = lw.y > ls.y && rw.y > rs.y
                angle = if (open) 180.0 else 0.0
                cue = if (down) "Chiudi braccia e gambe" else "Apri braccia e gambe!"
                when {
                    open && !down -> { down = true; false }
                    closed && down -> { down = false; reps++; true }
                    else -> false
                }
            }
        }
    }

    private fun step(value: Double, downBelow: Double, upAbove: Double): Boolean {
        angle = value
        if (!down && value < downBelow) down = true
        else if (down && value > upAbove) { down = false; reps++; return true }
        return false
    }

    private fun smooth(v: Double): Double {
        val s = smoothed?.let { it + 0.5 * (v - it) } ?: v
        smoothed = s
        return s
    }

    private fun bestSide(pose: Pose): Boolean {
        fun score(vararg t: Int) = t.sumOf { (pose.getPoseLandmark(it)?.inFrameLikelihood ?: 0f).toDouble() }
        return score(PoseLandmark.LEFT_SHOULDER, PoseLandmark.LEFT_ELBOW, PoseLandmark.LEFT_HIP, PoseLandmark.LEFT_KNEE) >=
            score(PoseLandmark.RIGHT_SHOULDER, PoseLandmark.RIGHT_ELBOW, PoseLandmark.RIGHT_HIP, PoseLandmark.RIGHT_KNEE)
    }

    companion object {
        /** Angle at b (degrees) formed by a-b-c. */
        fun angle(a: PointF, b: PointF, c: PointF): Double {
            val r = Math.toDegrees((atan2(c.y - b.y, c.x - b.x) - atan2(a.y - b.y, a.x - b.x)).toDouble())
            val d = abs(r)
            return if (d > 180) 360 - d else d
        }
    }
}
