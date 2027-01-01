package app.vigor.science

import app.vigor.data.AppData
import app.vigor.data.Goal
import app.vigor.data.today
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt

enum class Tone { GOOD, INFO, WARN }

data class Advice(val id: String, val title: String, val body: String, val sourceId: String, val tone: Tone, val priority: Int)

/**
 * The coach's daily reasoning: looks at today's log, the last weeks' trend and the plan, and turns
 * them into a few concrete, evidence-backed suggestions (most important first).
 */
object Advisor {
    fun advise(data: AppData, t: Targets, params: CoachParams = CoachParams(), now: LocalTime = LocalTime.now()): List<Advice> {
        val out = mutableListOf<Advice>()
        val p = data.profile
        val todayFood = data.foodOn(today())
        val day = data.day()
        val kcal = todayFood.sumOf { it.kcal }
        val protein = todayFood.sumOf { it.protein }
        val fiber = todayFood.sumOf { it.fiber }
        val hour = now.hour

        // 1. Weight trend vs goal (the most important lever)
        val trendWeek = t.energy.trendKgPerWeek
        if (trendWeek != null) {
            val pct = trendWeek / p.weightKg
            when (p.goal) {
                Goal.LOSE -> when {
                    pct < -0.011 -> out += Advice("too_fast", "Stai perdendo peso troppo in fretta",
                        "Calo medio di ${"%.2f".format(-trendWeek)} kg/settimana (oltre l'1%). Rischi di perdere muscolo: ho alzato le calorie con il fabbisogno che ho imparato dai tuoi dati.", "rate_loss", Tone.WARN, 95)
                    pct > -0.001 && t.energy.loggedDays >= 18 -> out += Advice("plateau", "Peso fermo da qualche settimana",
                        "Il peso medio non scende. Il coach ha già ricalcolato il tuo mantenimento reale; controlla di registrare tutto (olio, bevande, assaggi) e aggiungi 2.000 passi al giorno.", "plateau", Tone.WARN, 90)
                    else -> out += Advice("on_track", "Sei sulla buona strada",
                        "Perdi ${"%.2f".format(-trendWeek)} kg/settimana: ritmo ideale per tenere il muscolo.", "rate_loss", Tone.GOOD, 40)
                }
                Goal.GAIN -> if (pct > 0.008) out += Advice("gain_fast", "Stai salendo troppo veloce",
                    "+${"%.2f".format(trendWeek)} kg/settimana: oltre lo 0,5% è soprattutto grasso. Le calorie si stanno adattando.", "rate_gain", Tone.WARN, 85)
                else if (pct < 0.0005 && t.energy.loggedDays >= 18) out += Advice("gain_stall", "Il peso non sale",
                    "Per costruire muscolo serve un piccolo surplus: aggiungi uno spuntino da 200 kcal (es. yogurt greco + frutta secca).", "rate_gain", Tone.INFO, 80)
                else -> if (abs(pct) > 0.006) out += Advice("drift", "Il peso si sta spostando",
                    "Variazione di ${"%.2f".format(trendWeek)} kg/settimana: le calorie di mantenimento vengono riallineate ai tuoi dati.", "adaptive", Tone.INFO, 60)
            }
        } else if (data.weights.size < 3) {
            out += Advice("weigh", "Pesati 3–4 volte a settimana",
                "Al mattino, dopo il bagno, prima di mangiare. Con il peso medio il coach impara il tuo vero metabolismo e regola le calorie da solo.", "adaptive", Tone.INFO, 70)
        }

        // 2. Protein
        if (hour >= 17 && protein < t.protein * 0.6) {
            val missing = (t.protein - protein).roundToInt()
            out += Advice("protein_low", "Mancano $missing g di proteine",
                "Ti servono ${t.protein} g oggi. Facili da aggiungere: yogurt greco (17 g), tonno (19 g), 2 uova + albumi (20 g), fiocchi di latte (18 g).", "protein", Tone.WARN, 85)
        } else if (protein >= t.protein * 0.95) {
            out += Advice("protein_ok", "Proteine centrate", "${protein.roundToInt()} g su ${t.protein}: i tuoi muscoli hanno ciò che serve per crescere e recuperare.", "protein", Tone.GOOD, 30)
        } else if (todayFood.isNotEmpty() && todayFood.groupBy { it.meal }.size < 3 && hour in 9..15) {
            out += Advice("protein_split", "Distribuisci le proteine",
                "Punta a ~${t.proteinPerMeal} g in ogni pasto, 4 volte al giorno: stimola di più la sintesi muscolare.", "protein_meals", Tone.INFO, 45)
        }

        // 3. Calories today
        if (kcal > t.kcal * 1.15 && p.goal != Goal.GAIN) {
            out += Advice("kcal_over", "Oggi sei sopra di ${(kcal - t.kcal).roundToInt()} kcal",
                "Nessun dramma: conta la media settimanale. Domani torna al piano normale, senza compensare digiunando.", "adaptive", Tone.INFO, 65)
        } else if (hour >= 20 && kcal < t.kcal * 0.6 && todayFood.isNotEmpty()) {
            out += Advice("kcal_under", "Hai mangiato poco oggi",
                "Un deficit troppo grande peggiora fame, allenamento e massa magra. Una cena completa con proteine ti rimette in linea.", "rate_loss", Tone.WARN, 70)
        }
        if (hour >= 19 && todayFood.isNotEmpty() && fiber < t.fiber * 0.5) {
            out += Advice("fiber", "Poche fibre oggi", "${fiber.roundToInt()} g su ${t.fiber}. Aggiungi verdura, legumi o frutta: più sazietà con poche calorie.", "fiber", Tone.INFO, 40)
        }
        if (todayFood.isEmpty() && hour >= 11) {
            out += Advice("log", "Registra il primo pasto", "Chi registra con costanza ottiene risultati migliori. Basta una foto o la ricerca rapida.", "habits", Tone.INFO, 75)
        }

        // 4. Training
        val trainingDay = Training.isTrainingDay(data, LocalDate.now())
        val trainedToday = data.workouts.any { it.date == today() }
        if (Training.isDeloadWeek(data, params)) {
            out += Advice("deload", "Settimana di scarico", "Volume dimezzato e carichi uguali: recuperi tendini e sistema nervoso e riparti più forte.", "deload", Tone.INFO, 80)
        }
        if (trainingDay && !trainedToday) {
            val w = Training.nextWorkout(data, params)
            out += Advice("train", "Oggi: ${w.name}", "${w.items.size} esercizi, ~${w.items.sumOf { it.sets }} serie. Fermati a ${w.items.firstOrNull()?.rir ?: "1–2"} ripetizioni dal cedimento.", "rir", Tone.INFO, 78)
        }
        // the last 14 finished days, counted from when the plan started
        val past = (1L..14L).map { LocalDate.now().minusDays(it) }.filter { it.toString() >= data.planStartDate }
        val planned = past.count { Training.planFor(data, it) in Training.HARD }
        val doneHard = past.count { d -> data.workouts.any { w -> w.date == d.toString() && Training.HARD.any { it.name == w.kind } } }
        if (planned >= 2 && doneHard * 2 < planned) {
            out += Advice("consistency", "Riprendi il ritmo", "Nelle ultime due settimane hai fatto $doneHard sessioni di forza su $planned previste. Non si recuperano: riparti dalla prossima. Anche una sessione breve mantiene i progressi.", "frequency", Tone.WARN, 72)
        }

        // 5. Recovery & activity
        if (day.sleepHours in 0.5..6.5) {
            out += Advice("sleep", "Hai dormito ${"%.1f".format(day.sleepHours)} ore",
                if (p.goal == Goal.LOSE) "In deficit, dormire poco fa perdere più muscolo e meno grasso. Stasera punta a 7–9 ore." else "Sotto le 7 ore recuperi peggio. Oggi allenati senza arrivare al cedimento.", "sleep", Tone.WARN, 77)
        }
        if (hour >= 18 && day.steps in 1 until (t.steps * 0.6).roundToInt()) {
            out += Advice("steps", "${day.steps} passi finora", "Una camminata di 20 minuti aggiunge ~2.500 passi e brucia 100–150 kcal senza pesare sul recupero.", "steps", Tone.INFO, 50)
        }
        if (hour >= 15 && day.waterMl < t.waterMl * 0.4) {
            out += Advice("water", "Bevi un po' d'acqua", "Sei a ${day.waterMl} ml su ${t.waterMl}. Anche una lieve disidratazione riduce la performance.", "water", Tone.INFO, 45)
        }
        if (p.fastingHours > 0 && data.fast.startMillis == 0L && hour >= 20) {
            out += Advice("fast", "Vuoi iniziare il digiuno ${p.fastingHours}:${24 - p.fastingHours}?", "Il digiuno aiuta se ti rende più facile mangiare meno; le calorie totali restano ciò che conta.", "fasting", Tone.INFO, 35)
        }

        // 6. Tips delivered by the remote knowledge update
        params.extraTips.filter { it.goal.isBlank() || it.goal == p.goal.name }.filter { tipApplies(it.condition, data, t) }.forEach {
            out += Advice("remote_${it.id}", it.title, it.body, it.source, Tone.INFO, 38)
        }
        // Resting heart rate from the watch: a jump over the personal baseline signals poor recovery
        if (day.restingHr > 0) {
            val past = (1..14).mapNotNull { data.days[java.time.LocalDate.now().minusDays(it.toLong()).toString()]?.restingHr?.takeIf { hr -> hr > 0 } }
            if (past.size >= 5) {
                val base = past.average()
                if (day.restingHr >= base + 5) out += Advice("rhr", "Battito a riposo alto: ${day.restingHr} bpm",
                    "È ${(day.restingHr - base).toInt()} bpm sopra la tua media (${base.toInt()}). Può voler dire stanchezza, poco sonno o un inizio di malanno: oggi allenati leggero o fai solo una camminata.",
                    "rhr", Tone.WARN, 80)
                else if (day.restingHr <= base - 3 && past.size >= 10) out += Advice("rhr_good", "Battito a riposo in calo",
                    "${day.restingHr} bpm, sotto la tua media di ${base.toInt()}: segno che la forma aerobica migliora e stai recuperando bene.",
                    "rhr", Tone.GOOD, 30)
            }
        }
        return out.sortedByDescending { it.priority }.distinctBy { it.id }
    }

    private fun tipApplies(cond: String, data: AppData, t: Targets): Boolean = when (cond) {
        "", "always" -> true
        "training_day" -> Training.isTrainingDay(data, LocalDate.now())
        "rest_day" -> !Training.isTrainingDay(data, LocalDate.now())
        "beginner" -> data.profile.experience.name == "BEGINNER"
        "weekend" -> LocalDate.now().dayOfWeek.value >= 6
        else -> false
    }
}
