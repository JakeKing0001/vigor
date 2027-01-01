package app.vigor.science

import app.vigor.data.AppData
import app.vigor.data.WorkoutSession
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The coach that speaks first: what to do today, every morning, and how the week went, on Sunday.
 * Everything is worked out on the phone from what the user logged. Missing data is said to be
 * missing, never guessed.
 */
object DailyCoach {
    data class Brief(val title: String, val lines: List<String>)

    fun morning(data: AppData, params: CoachParams = CoachParams(), date: LocalDate = LocalDate.now()): Brief {
        val p = data.profile
        val w = Training.today(data, params, date)
        val lines = mutableListOf<String>()
        val main = w.items.filterNot { it.exercise.mobility }
        if (main.isNotEmpty()) {
            val first = main.take(3).joinToString(", ") { "${it.exercise.name} ${Training.dose(it)}" }
            lines += "$first${if (main.size > 3) " e altri ${main.size - 3}" else ""}. Circa ${Training.minutes(w)} minuti."
        } else if (w.items.isNotEmpty()) {
            val walk = w.items.any { it.exercise.minutes }
            lines += (if (w.type in Training.WITH_SPORT) "Mobilità facoltativa" else if (walk) "Camminata e mobilità" else "Mobilità") + ", circa ${Training.minutes(w)} minuti."
        } else lines += "Il recupero fa parte del programma."

        val yesterday = date.minusDays(1)
        val sport = p.sport.lowercase()
        val asksSport = Training.sportToReport(data, yesterday)
        if (asksSport) lines += "Com'è andato $sport ieri? Segnalo in Allena: tranquillo, medio o frenetico."
        lines += w.why.filterNot { asksSport && "non so com'è andato" in it }.take(2)
        if (w.deload) lines += "Settimana di scarico: metà serie, stesso carico."
        val exam = Planner.nextExam(p, date)
        if (exam != null && exam.first in 4..14) lines += "${exam.second} tra ${exam.first} giorni."
        val food = data.foodOn(yesterday.toString())
        if (food.isNotEmpty()) {
            val protein = food.sumOf { it.protein }.roundToInt()
            val goal = Coach.targets(data, params).protein
            if (protein < goal * 0.8) lines += "Ieri $protein g di proteine su $goal: mettine una porzione già a colazione."
        }
        return Brief("Oggi: ${w.name}", lines.take(5))
    }

    data class WeekReport(
        val from: LocalDate, val to: LocalDate, val title: String,
        val facts: List<Pair<String, String>>, val wins: List<String>, val next: List<String>, val empty: Boolean
    )

    /** The week that contains [day], Monday to Sunday. */
    fun weekly(data: AppData, params: CoachParams = CoachParams(), day: LocalDate = LocalDate.now()): WeekReport {
        val p = data.profile
        val monday = day.with(DayOfWeek.MONDAY)
        val sunday = monday.plusDays(6)
        val start = runCatching { LocalDate.parse(data.planStartDate) }.getOrDefault(monday)
        val days = (0L..6L).map { monday.plusDays(it) }.filterNot { it.isBefore(start) }
        val ids = days.map { it.toString() }.toSet()
        val sessions = data.workouts.filter { it.date in ids }
        val hard = sessions.filter { s -> Training.HARD.any { it.name == s.kind } }
        val sport = sessions.filter { it.kind == "SPORT" }
        // an exam day asks for no hard session, so it does not count as missed
        val planned = days.count { Training.planFor(data, it) in Training.HARD && Planner.load(p, it).kind != Planner.Kind.EXAM_DAY }

        val facts = mutableListOf<Pair<String, String>>()
        facts += "Allenamenti" to if (planned == 0 && hard.isEmpty()) "nessuno previsto" else "${hard.size} su $planned" + if (hard.isNotEmpty()) " · ${hard.sumOf { it.sets.size }} serie" else ""
        if (p.sport.isNotBlank()) facts += p.sport to if (sport.isEmpty()) "non segnato" else
            "${sport.size} ${if (sport.size == 1) "lezione" else "lezioni"} · " + sport.groupingBy { sportWord(it.rpe) }.eachCount().entries.joinToString(", ") { "${it.value} ${it.key}" }
        val foodDays = days.map { data.foodOn(it.toString()) }.filter { it.isNotEmpty() }
        val goal = Coach.targets(data, params).protein
        val protein = if (foodDays.isEmpty()) null else foodDays.map { f -> f.sumOf { it.protein } }.average().roundToInt()
        facts += "Proteine" to if (protein == null) "nessun pasto registrato" else "$protein g al giorno su $goal (${foodDays.size} giorni registrati)"
        val sleepDays = days.mapNotNull { d -> data.days[d.toString()]?.sleepHours?.takeIf { it > 0 } }
        facts += "Sonno" to if (sleepDays.isEmpty()) "non registrato" else "${"%.1f".format(sleepDays.average())} h a notte (${sleepDays.size} notti)"
        val steps = days.mapNotNull { d -> data.days[d.toString()]?.steps?.takeIf { it > 0 } }
        if (steps.isNotEmpty()) facts += "Passi" to "${steps.average().roundToInt()} al giorno"
        facts += "Peso" to weight(data, monday)

        val wins = records(data, hard, monday)

        val next = mutableListOf<String>()
        val nextMonday = monday.plusDays(7)
        val signs = Training.overloadSigns(data, nextMonday)
        when {
            Training.comingBack(data, nextMonday) -> next += "Ancora rientro graduale: serie ridotte finché non hai fatto 3 sessioni in tre settimane."
            Training.isDeloadWeek(data, params, nextMonday) -> next += "Settimana di scarico: metà serie, stesso carico."
            signs.size >= 2 -> next += "Settimana più leggera, perché hai avuto ${signs.joinToString(" e ")}."
            hard.isNotEmpty() -> next += "Volume normale, con gli obiettivi aggiornati per ogni esercizio."
        }
        if (hard.size < planned) next += "Le sessioni saltate non si recuperano: riparti dal piano."
        p.exams.mapNotNull { e -> runCatching { LocalDate.parse(e.date) }.getOrNull()?.let { it to e.name } }
            .filter { it.first in nextMonday..nextMonday.plusDays(6) }.sortedBy { it.first }
            .forEach { (d, n) -> next += "$n ${Planner.dayName(d)}: nei giorni prima sessioni brevi." }
        if (protein != null && protein < goal * 0.85) next += "Aggiungi circa ${((goal - protein) / 5.0).roundToInt() * 5} g di proteine al giorno, a colazione o a merenda."
        if (sleepDays.size >= 3 && sleepDays.average() < 7) next += "Sonno: anticipa di 30 minuti, è il recupero che ti manca di più."
        val pain = sessions.flatMap { it.pain }.groupingBy { it }.eachCount().filterValues { it >= 2 }.keys
        if (pain.isNotEmpty()) next += "Fastidio ripetuto a ${pain.joinToString(", ")}: se non passa in qualche giorno fatti vedere."

        val empty = sessions.isEmpty() && foodDays.isEmpty() && sleepDays.isEmpty()
        val title = when {
            empty -> "Nessun dato questa settimana"
            hard.size >= planned && planned > 0 -> "Settimana completata"
            hard.isNotEmpty() || sport.isNotEmpty() -> "Settimana a metà, e va bene"
            else -> "Settimana di pausa"
        }
        return WeekReport(monday, sunday, title, facts, wins, next, empty)
    }

    fun sportWord(rpe: Int) = when { rpe <= 0 -> "non valutata"; rpe <= 2 -> "tranquilla"; rpe == 3 -> "media"; else -> "frenetica" }

    /** Exercises done better than ever before: more load, or more reps at the same load. */
    private fun records(data: AppData, week: List<WorkoutSession>, monday: LocalDate): List<String> {
        val before = data.workouts.filter { it.date < monday.toString() }.flatMap { it.sets }.groupBy { it.exerciseId }
        return week.flatMap { it.sets }.groupBy { it.exerciseId }.mapNotNull { (id, sets) ->
            val e = Training.exercise(id) ?: return@mapNotNull null
            val old = before[id]?.maxWithOrNull(compareBy({ it.weightKg }, { it.reps })) ?: return@mapNotNull null
            val new = sets.maxWith(compareBy({ it.weightKg }, { it.reps }))
            if (e.mobility) return@mapNotNull null
            val u = if (e.seconds) " s" else ""
            when {
                new.weightKg > old.weightKg -> "${e.name}: da ${Training.fmt(old.weightKg)} a ${Training.fmt(new.weightKg)} kg"
                new.weightKg == old.weightKg && new.reps > old.reps -> "${e.name}: da ${old.reps} a ${new.reps}$u"
                else -> null
            }
        }
    }

    private fun weight(data: AppData, monday: LocalDate): String {
        fun avg(from: LocalDate) = data.weights.filter { it.date >= from.toString() && it.date < from.plusDays(7).toString() }.map { it.kg }.takeIf { it.isNotEmpty() }?.average()
        val now = avg(monday) ?: return "non misurato"
        val prev = avg(monday.minusDays(7)) ?: return "${"%.1f".format(now)} kg di media"
        val diff = now - prev
        return "${"%.1f".format(now)} kg di media, " + if (abs(diff) < 0.1) "stabile" else "${if (diff > 0) "+" else "−"}${"%.1f".format(abs(diff))} kg sulla settimana prima"
    }
}
