package app.vigor.game

import app.vigor.data.AppData
import app.vigor.data.RpgState
import app.vigor.data.today
import app.vigor.science.Targets
import app.vigor.science.Training
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.IsoFields
import kotlin.math.pow
import kotlin.math.roundToInt

enum class Stat(val label: String, val short: String) {
    STRENGTH("Forza", "FOR"), ENDURANCE("Resistenza", "RES"), DISCIPLINE("Disciplina", "DIS"), VITALITY("Vitalità", "VIT")
}

data class Quest(
    val id: String,
    val title: String,
    val detail: String,
    val progress: Double, // 0..1
    val xp: Int,
    val stat: Stat,
    val bonus: Boolean = false
) { val done get() = progress >= 1.0 }

data class Rank(val letter: String, val name: String, val minLevel: Int, val color: Long)

/** The game layer: XP and levels, ranks, four stats, daily quests, a weekly raid and the companion. */
object Rpg {
    val ranks = listOf(
        Rank("E", "Recluta", 1, 0xFF9AA4B2),
        Rank("D", "Apprendista", 8, 0xFF7CF2C8),
        Rank("C", "Guerriero", 16, 0xFF5DB2FF),
        Rank("B", "Veterano", 26, 0xFFB388FF),
        Rank("A", "Campione", 38, 0xFFFFB648),
        Rank("S", "Leggenda", 52, 0xFFFF5D73)
    )

    /** Total XP needed to reach [level]. */
    fun xpFor(level: Int): Int = (60 * (level - 1).toDouble().pow(1.6)).roundToInt()

    fun level(xp: Int): Int {
        var l = 1
        while (xpFor(l + 1) <= xp) l++
        return l
    }

    fun rank(level: Int): Rank = ranks.last { level >= it.minLevel }

    fun levelProgress(xp: Int): Float {
        val l = level(xp)
        val a = xpFor(l); val b = xpFor(l + 1)
        return ((xp - a).toFloat() / (b - a)).coerceIn(0f, 1f)
    }

    fun stat(r: RpgState, s: Stat) = when (s) {
        Stat.STRENGTH -> r.strength; Stat.ENDURANCE -> r.endurance; Stat.DISCIPLINE -> r.discipline; Stat.VITALITY -> r.vitality
    }

    fun addStat(r: RpgState, s: Stat, n: Int) = when (s) {
        Stat.STRENGTH -> r.copy(strength = r.strength + n)
        Stat.ENDURANCE -> r.copy(endurance = r.endurance + n)
        Stat.DISCIPLINE -> r.copy(discipline = r.discipline + n)
        Stat.VITALITY -> r.copy(vitality = r.vitality + n)
    }

    /** Daily quests are built from the user's own plan, so completing them = following the coach. */
    fun quests(data: AppData, t: Targets): List<Quest> {
        val food = data.foodOn(today())
        val day = data.day()
        val protein = food.sumOf { it.protein }
        val kcal = food.sumOf { it.kcal }
        val meals = food.map { it.meal }.distinct().size
        val trainingDay = Training.isTrainingDay(data, LocalDate.now())
        val trained = data.workouts.any { it.date == today() }
        val q = mutableListOf<Quest>()
        if (trainingDay) {
            val w = Training.nextWorkout(data)
            q += Quest("workout", "Missione: ${w.name}", "Completa l'allenamento di oggi", if (trained) 1.0 else 0.0, 120, Stat.STRENGTH)
        } else {
            q += Quest("steps", "Esplora: ${t.steps} passi", "${day.steps} / ${t.steps}", day.steps.toDouble() / t.steps, 60, Stat.ENDURANCE)
        }
        q += Quest("protein", "Rifornimento: ${t.protein} g proteine", "${protein.roundToInt()} / ${t.protein} g", protein / t.protein, 50, Stat.STRENGTH)
        q += Quest("meals", "Diario: registra 3 pasti", "$meals / 3", meals / 3.0, 40, Stat.DISCIPLINE)
        q += Quest("water", "Idratazione: ${"%.1f".format(t.waterMl / 1000.0)} L", "${day.waterMl} / ${t.waterMl} ml", day.waterMl.toDouble() / t.waterMl, 30, Stat.VITALITY)
        val inRange = kcal in (t.kcal * 0.9)..(t.kcal * 1.08)
        val late = LocalTime.now().hour >= 20
        q += Quest("kcal", "Equilibrio: ${t.kcal} kcal ±10%", "${kcal.roundToInt()} kcal", if (inRange && late) 1.0 else (kcal / t.kcal).coerceAtMost(0.95), 50, Stat.DISCIPLINE)
        // Bonus quest rotates with the date
        val bonusPick = LocalDate.now().dayOfYear % 3
        q += when (bonusPick) {
            0 -> Quest("cam", "Bonus: 40 ripetizioni con la fotocamera", "${day.cameraReps} / 40", day.cameraReps / 40.0, 70, Stat.ENDURANCE, true)
            1 -> Quest("sleep", "Bonus: dormi almeno 7 ore", if (day.sleepHours > 0) "${"%.1f".format(day.sleepHours)} h" else "Segna il sonno", day.sleepHours / 7.0, 50, Stat.VITALITY, true)
            else -> Quest("cardio", "Bonus: 20 minuti di cardio", "${day.activeMinutes} / 20 min", day.activeMinutes / 20.0, 60, Stat.ENDURANCE, true)
        }
        return q.map { it.copy(progress = it.progress.coerceIn(0.0, 1.0)) }
    }

    fun weekId(d: LocalDate = LocalDate.now()) = "${d.get(IsoFields.WEEK_BASED_YEAR)}-W${d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}"

    /** Weekly raid: every planned workout of the week done. */
    fun raidProgress(data: AppData): Pair<Int, Int> {
        val now = LocalDate.now()
        val monday = now.minusDays((now.dayOfWeek.value - 1).toLong())
        val done = data.workouts.count { runCatching { !LocalDate.parse(it.date).isBefore(monday) }.getOrDefault(false) }
        return done to data.profile.daysPerWeek
    }

    /** Updates the daily streak when the user does something meaningful today. */
    fun touchStreak(r: RpgState): RpgState {
        val t = today()
        if (r.lastActiveDate == t) return r
        val yesterday = LocalDate.now().minusDays(1).toString()
        val streak = if (r.lastActiveDate == yesterday) r.streak + 1 else 1
        return r.copy(streak = streak, bestStreak = maxOf(r.bestStreak, streak), lastActiveDate = t)
    }

    val titlesByLevel = listOf(
        5 to "Primo sangue", 10 to "Instancabile", 15 to "Mente d'acciaio", 20 to "Forgiato nel ferro",
        30 to "Cuore di brace", 40 to "Oltre il limite", 50 to "Leggenda vivente"
    )
}

/** The companion that grows when you take care of yourself (fed by logging meals and hitting targets). */
object Companion {
    data class Stage(val name: String, val minXp: Int, val scale: Float)

    val stages = listOf(
        Stage("Scintilla", 0, 0.55f), Stage("Fiammella", 150, 0.7f), Stage("Brace", 500, 0.82f),
        Stage("Falò", 1200, 0.92f), Stage("Fenice", 2500, 1f)
    )

    fun stage(petXp: Int) = stages.last { petXp >= it.minXp }
    fun nextStage(petXp: Int) = stages.firstOrNull { it.minXp > petXp }

    enum class Mood(val line: String) {
        HAPPY("È carica! Oggi state andando alla grande."),
        HUNGRY("Ha fame… registra un pasto per nutrirla."),
        SLEEPY("Sonnecchia. Domani si riparte!"),
        PROUD("Fiera di te: missioni completate!"),
        NEUTRAL("Ti segue in ogni passo.")
    }

    fun mood(data: AppData, questsDone: Int, questsTotal: Int): Mood {
        val hour = LocalTime.now().hour
        val food = data.foodOn(today())
        return when {
            questsDone >= questsTotal - 1 && questsTotal > 0 -> Mood.PROUD
            hour >= 23 || hour < 6 -> Mood.SLEEPY
            food.isEmpty() && hour >= 10 -> Mood.HUNGRY
            questsDone >= 2 -> Mood.HAPPY
            else -> Mood.NEUTRAL
        }
    }
}
