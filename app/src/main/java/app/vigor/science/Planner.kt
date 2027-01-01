package app.vigor.science

import app.vigor.data.AppData
import app.vigor.data.Commitment
import app.vigor.data.Profile
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Fits training around the rest of life: lectures and exams. Full days and the run-up to an exam
 * shorten the session by themselves; moving it to a better day is proposed and applied with one tap.
 */
object Planner {
    enum class Kind { FREE, BUSY, EXAM_SOON, EXAM_DAY }

    data class DayLoad(val kind: Kind, val why: String = "")

    /** A hard session that would fit better on another day; the two days swap. */
    data class Move(val from: LocalDate, val to: LocalDate, val type: Training.DayType, val why: String)

    private const val BUSY_MINUTES = 6 * 60
    private const val LATE_RETURN = 18 * 60
    private const val EXAM_RUNUP_DAYS = 3

    fun commitmentsOn(p: Profile, date: LocalDate): List<Commitment> =
        if (p.commitmentsActive) p.commitments.filter { it.day == date.dayOfWeek.value - 1 } else emptyList()

    /** Days to the next exam and its name; today counts as 0. */
    fun nextExam(p: Profile, date: LocalDate): Pair<Int, String>? = p.exams.mapNotNull { e ->
        runCatching { LocalDate.parse(e.date) }.getOrNull()?.let { ChronoUnit.DAYS.between(date, it).toInt() to e.name }
    }.filter { it.first >= 0 }.minByOrNull { it.first }

    fun load(p: Profile, date: LocalDate): DayLoad {
        val exam = nextExam(p, date)
        if (exam != null && exam.first == 0) return DayLoad(Kind.EXAM_DAY, "Oggi hai ${exam.second}")
        if (exam != null && exam.first <= EXAM_RUNUP_DAYS)
            return DayLoad(Kind.EXAM_SOON, if (exam.first == 1) "Domani hai ${exam.second}" else "Tra ${exam.first} giorni hai ${exam.second}")
        val day = commitmentsOn(p, date)
        val total = day.sumOf { (it.endMin - it.startMin).coerceAtLeast(0) }
        val back = day.maxOfOrNull { it.endMin } ?: 0
        return when {
            back >= LATE_RETURN -> DayLoad(Kind.BUSY, "Torni alle ${clock(back)}")
            total >= BUSY_MINUTES -> DayLoad(Kind.BUSY, "Giornata piena (${total / 60} ore fuori)")
            else -> DayLoad(Kind.FREE)
        }
    }

    /** Better days, within a week, for hard sessions that land on a full day or near an exam. */
    fun suggestions(data: AppData, from: LocalDate = LocalDate.now()): List<Move> {
        val p = data.profile
        val window = (0L..6L).map { from.plusDays(it) }
        val quiet = setOf(Training.DayType.MOBILITY, Training.DayType.ACTIVE_REST, Training.DayType.REST)
        val taken = mutableSetOf<LocalDate>()
        fun trained(d: LocalDate) = data.workouts.any { it.date == d.toString() && it.kind != "SPORT" }
        return window.mapNotNull { d ->
            val type = Training.planFor(data, d)
            val load = load(p, d)
            if (type !in Training.HARD || load.kind == Kind.FREE || trained(d)) return@mapNotNull null
            val to = window.filter { t ->
                t != d && t !in taken && Training.planFor(data, t) in quiet && load(p, t).kind == Kind.FREE && !trained(t) &&
                    // the new day must not touch another hard session
                    listOf(t.minusDays(1), t.plusDays(1)).none { n -> n != d && (Training.planFor(data, n) in Training.HARD || n in taken) }
            }.minByOrNull { ChronoUnit.DAYS.between(d, it).let { k -> if (k < 0) -2 * k - 1 else 2 * k } } ?: return@mapNotNull null
            taken += to
            Move(d, to, type, load.why.replace("Oggi hai", "Quel giorno hai").replace("Domani hai", "Il giorno dopo hai").replace(Regex("^Tra (\\d+) giorni hai"), "$1 giorni dopo hai"))
        }
    }

    /** The one-off plan after accepting a move (old entries are dropped after two months). */
    fun apply(data: AppData, m: Move): AppData {
        val keepFrom = m.from.minusDays(60).toString()
        return data.copy(overrides = data.overrides.filterKeys { it >= keepFrom } +
            (m.to.toString() to m.type.name) + (m.from.toString() to Training.planFor(data, m.to).name))
    }

    fun clock(min: Int) = "${min / 60}:${(min % 60).toString().padStart(2, '0')}"
    fun dayName(d: LocalDate): String = d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ITALIAN)
}
