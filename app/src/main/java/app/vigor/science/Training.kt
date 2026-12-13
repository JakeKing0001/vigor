package app.vigor.science

import app.vigor.data.AppData
import app.vigor.data.DayState
import app.vigor.data.Equipment
import app.vigor.data.ExerciseProgress
import app.vigor.data.Experience
import app.vigor.data.Profile
import app.vigor.data.SetLog
import app.vigor.pose.PoseExercise
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields
import kotlin.math.roundToInt

enum class Muscle(val label: String) {
    CHEST("Petto"), BACK("Schiena"), SHOULDERS("Spalle"), QUADS("Quadricipiti"),
    POSTERIOR("Glutei e femorali"), ARMS("Braccia"), CALVES("Polpacci"), CORE("Addome"), FOREARMS("Avambracci")
}

/** Body areas the user can flag as sore; exercises that load them get swapped or dropped. */
val PAIN_AREAS = listOf("spalle", "gomiti", "polsi", "schiena", "ginocchia", "caviglie")

data class Exercise(
    val id: String,
    val name: String,
    val muscles: List<Muscle>,
    val compound: Boolean,
    val repLow: Int,
    val repHigh: Int,
    val incrementKg: Double,
    val weighted: Boolean,
    val cue: String,
    val camera: PoseExercise? = null,
    val seconds: Boolean = false,
    val perSide: Boolean = false,
    val minutes: Boolean = false,
    val mobility: Boolean = false,
    val stress: Set<String> = emptySet(),
    val needs: String = "",            // "bar", "dips", "backpack", "gripper"
    val intervals: Boolean = false     // run intervals: reps = seconds of running, sets = rounds
)

data class Prescription(val exercise: Exercise, val sets: Int, val repsTarget: Int, val weightKg: Double, val rir: String, val restSec: Int, val benchmark: Boolean = false)

data class WorkoutDay(
    val name: String,
    val items: List<Prescription>,
    val deload: Boolean,
    val type: Training.DayType = Training.DayType.FULL_BODY,
    val notes: List<String> = emptyList()
)

/**
 * Program design. The week is a plan of day types the user can edit (sport days, mobility, park
 * calisthenics, home strength…); each day's session is built from that type, the kit available,
 * recent sessions, soreness, sleep and how much time there is. Progression is double progression
 * on reps, backpack load or hold time, steered by the difficulty the user reports.
 */
object Training {
    enum class DayType(val label: String, val training: Boolean, val heavy: Boolean, val blurb: String) {
        SPORT("Sport", true, true, "Lo sport è l'allenamento del giorno: al massimo un po' di mobilità"),
        SPORT_PLUS_UPPER("Sport + upper light", true, true, "Se hai tempo prima, parte alta leggera e core; altrimenti solo sport"),
        MOBILITY("Mobilità e recupero", false, false, "Mobilità full body, 12–20 minuti"),
        MOBILITY_SPORT("Mobilità + sport", true, true, "Mobilità full body, poi sport"),
        CALISTHENICS("Calisthenics al parco", true, true, "Parte alta e core alla sbarra, poi corsa intervallata"),
        STRENGTH("Forza e ipertrofia", true, true, "Sessione completa 60–70 minuti, tutti i gruppi muscolari"),
        FULL_BODY("Full body", true, true, "Allenamento completo in rotazione"),
        ACTIVE_REST("Camminata + mobilità", false, false, "Camminata 30–45 minuti e stretching"),
        REST("Riposo", false, false, "Riposo completo")
    }

    fun label(t: DayType, p: Profile): String {
        val s = p.sport.ifBlank { "Sport" }
        return t.label.replace("Sport", s).replace("sport", s.lowercase())
    }

    /** The week, Monday first. */
    fun weekPlan(p: Profile): List<DayType> {
        if (p.weekPlan.size == 7) return p.weekPlan.map { n -> runCatching { DayType.valueOf(n) }.getOrDefault(DayType.REST) }
        if (p.sport.isNotBlank()) return listOf(
            DayType.SPORT_PLUS_UPPER, DayType.MOBILITY, DayType.MOBILITY_SPORT, DayType.CALISTHENICS,
            DayType.SPORT, DayType.STRENGTH, DayType.ACTIVE_REST
        )
        val days = schedule(p.daysPerWeek)
        return DayOfWeek.entries.map { d ->
            when {
                d in days -> DayType.FULL_BODY
                d == DayOfWeek.SUNDAY -> DayType.ACTIVE_REST
                else -> DayType.MOBILITY
            }
        }
    }

    fun planFor(data: AppData, date: LocalDate = LocalDate.now()): DayType = weekPlan(data.profile)[date.dayOfWeek.value - 1]

    fun isTrainingDay(data: AppData, date: LocalDate): Boolean = planFor(data, date).training

    fun splitBlurb(days: Int): String = when {
        days <= 3 -> "Full body alternato: ogni muscolo 2–3 volte a settimana"
        days == 4 -> "Upper/Lower: ogni muscolo 2 volte a settimana"
        days == 5 -> "Upper/Lower + Push/Pull/Legs: frequenza 2 e volume alto"
        else -> "Push/Pull/Legs ×2: per avanzati con tanto tempo"
    }

    fun schedule(days: Int): Set<DayOfWeek> = when (days.coerceIn(2, 6)) {
        2 -> setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY)
        3 -> setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        4 -> setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        5 -> setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)
        else -> setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)
    }

    // ---------------------------------------------------------------- home + park library
    private const val SH = "spalle"; private const val EL = "gomiti"; private const val WR = "polsi"
    private const val LB = "schiena"; private const val KN = "ginocchia"; private const val AN = "caviglie"

    private fun ex(id: String, name: String, m: List<Muscle>, lo: Int, hi: Int, cue: String, compound: Boolean = false, kg: Double = 0.0,
                   sec: Boolean = false, side: Boolean = false, stress: Set<String> = emptySet(), needs: String = "", cam: PoseExercise? = null,
                   mob: Boolean = false, min: Boolean = false, intervals: Boolean = false) =
        Exercise(id, name, m, compound, lo, hi, kg, kg > 0, cue, cam, sec, side, min, mob, stress, needs, intervals)

    val home: Map<String, Exercise> = listOf(
        // park
        ex("pullup", "Trazioni prone", listOf(Muscle.BACK, Muscle.ARMS), 3, 10, "Parti da braccia tese, scapole giù, petto verso la sbarra. Niente slancio.", true, stress = setOf(SH, EL), needs = "bar"),
        ex("chinup", "Chin-up (presa supina)", listOf(Muscle.BACK, Muscle.ARMS), 3, 10, "Mani alla larghezza delle spalle, tira i gomiti verso i fianchi.", true, stress = setOf(EL, SH), needs = "bar"),
        ex("neg_pullup", "Trazioni negative", listOf(Muscle.BACK, Muscle.ARMS), 3, 6, "Sali con un salto, scendi in 5 secondi fino a braccia tese.", true, stress = setOf(SH, EL), needs = "bar"),
        ex("dips", "Dip alle parallele", listOf(Muscle.CHEST, Muscle.ARMS), 5, 15, "Busto un po' avanti, scendi finché la spalla arriva all'altezza del gomito, non oltre.", true, stress = setOf(SH, EL), needs = "dips"),
        ex("dead_hang", "Dead hang", listOf(Muscle.FOREARMS, Muscle.SHOULDERS), 20, 60, "Appeso a braccia tese, spalle attive (non affondate nelle orecchie).", sec = true, stress = setOf(SH), needs = "bar"),
        ex("hang_knee", "Hanging knee raises", listOf(Muscle.CORE), 8, 15, "Porta le ginocchia al petto arrotolando il bacino, scendi lento senza dondolare.", stress = setOf(SH), needs = "bar"),
        ex("run_int", "Corsa intervallata", listOf(Muscle.CALVES), 30, 60, "Corsa a ritmo moderato (riesci a dire frasi brevi), poi 90 secondi camminando.", sec = true, stress = setOf(KN, AN), intervals = true),
        ex("stepup", "Step-up sulla panchina", listOf(Muscle.QUADS, Muscle.POSTERIOR), 8, 15, "Spingi con la gamba sopra, non rimbalzare con quella a terra.", side = true, stress = setOf(KN)),
        // push
        ex("pushup", "Push-up", listOf(Muscle.CHEST, Muscle.ARMS), 10, 30, "Corpo rigido, petto a un pugno da terra, gomiti a 45°.", true, stress = setOf(WR, SH), cam = PoseExercise.PUSHUP),
        ex("pushup_bp", "Push-up con zaino", listOf(Muscle.CHEST, Muscle.ARMS), 6, 15, "Zaino ben stretto in alto sulla schiena, stessa tecnica del push-up.", true, kg = 2.0, stress = setOf(WR, SH), needs = "backpack"),
        ex("decline_pu", "Decline push-up", listOf(Muscle.CHEST, Muscle.SHOULDERS), 8, 20, "Piedi su sedia o divano, addome contratto, non far cadere il bacino.", true, stress = setOf(WR, SH)),
        ex("diamond_pu", "Diamond push-up", listOf(Muscle.ARMS, Muscle.CHEST), 6, 20, "Mani vicine sotto lo sterno, gomiti stretti lungo i fianchi.", stress = setOf(WR, EL)),
        ex("fist_pu", "Push-up sui pugni", listOf(Muscle.CHEST, Muscle.ARMS), 8, 25, "Polsi dritti sui pugni: scarica i polsi.", true, stress = setOf(SH)),
        ex("pike", "Pike push-up", listOf(Muscle.SHOULDERS, Muscle.ARMS), 6, 15, "Anche alte, la testa scende davanti alle mani formando un triangolo.", true, stress = setOf(SH, WR)),
        ex("pike_elev", "Pike push-up piedi rialzati", listOf(Muscle.SHOULDERS, Muscle.ARMS), 5, 12, "Piedi su una sedia, busto il più verticale possibile.", true, stress = setOf(SH, WR)),
        // back at home without rows under tables
        ex("ytw", "Y-T-W a terra", listOf(Muscle.BACK, Muscle.SHOULDERS), 8, 15, "Prono, pollici in su: disegna Y, T e W stringendo le scapole, 1 s di pausa in alto."),
        ex("superman", "Superman con pausa", listOf(Muscle.BACK, Muscle.POSTERIOR), 10, 15, "Solleva braccia e gambe insieme, 2 s di pausa, sguardo a terra.", stress = setOf(LB)),
        ex("bp_curl", "Curl con zaino", listOf(Muscle.ARMS), 8, 15, "Afferra lo zaino dalle bretelle, gomiti fermi ai fianchi, scendi in 2 s.", kg = 1.0, needs = "backpack"),
        ex("bp_hammer", "Hammer curl con zaino", listOf(Muscle.ARMS, Muscle.FOREARMS), 8, 15, "Presa neutra sulle bretelle, nessuno slancio.", kg = 1.0, needs = "backpack"),
        ex("bp_hold", "Backpack hold", listOf(Muscle.FOREARMS, Muscle.BACK), 30, 60, "Zaino pesante in una mano, spalle dritte, poi cambia mano.", sec = true, side = true, kg = 2.0, needs = "backpack"),
        ex("gripper", "Hand gripper", listOf(Muscle.FOREARMS), 10, 20, "Chiusura completa, 1 s di stretta, apri lento.", side = true, stress = setOf(WR), needs = "gripper"),
        // legs
        ex("bulgarian", "Bulgarian split squat con zaino", listOf(Muscle.QUADS, Muscle.POSTERIOR), 6, 12, "Piede dietro su sedia, scendi verticale, ginocchio davanti in linea con le dita.", true, kg = 2.0, side = true, stress = setOf(KN), needs = "backpack"),
        ex("bp_rdl", "Stacco rumeno con zaino", listOf(Muscle.POSTERIOR, Muscle.BACK), 8, 15, "Ginocchia morbide, bacino indietro, schiena neutra, zaino vicino alle gambe.", true, kg = 2.0, stress = setOf(LB), needs = "backpack"),
        ex("sl_rdl", "Stacco rumeno monopodalico con zaino", listOf(Muscle.POSTERIOR), 8, 12, "Su una gamba, bacino parallelo al pavimento, scendi finché la schiena resta neutra.", true, kg = 2.0, side = true, stress = setOf(LB, AN), needs = "backpack"),
        ex("rev_lunge", "Reverse lunge con zaino", listOf(Muscle.QUADS, Muscle.POSTERIOR), 8, 12, "Passo indietro, ginocchio dietro a sfiorare terra, spingi col tallone davanti.", true, kg = 2.0, side = true, stress = setOf(KN), needs = "backpack"),
        ex("glute_bridge", "Ponte glutei monopodalico", listOf(Muscle.POSTERIOR), 10, 20, "Spingi col tallone, glutei stretti 1 s in alto.", side = true),
        ex("calf", "Calf raise con zaino", listOf(Muscle.CALVES), 12, 20, "Su un gradino, scendi in allungamento, 1 s di pausa in alto e in basso.", kg = 2.0, stress = setOf(AN), needs = "backpack"),
        ex("calf_sl", "Calf raise monopodalico", listOf(Muscle.CALVES), 10, 20, "Su un gradino, escursione completa, il muro solo per l'equilibrio.", side = true, stress = setOf(AN)),
        // core
        ex("hollow", "Hollow hold", listOf(Muscle.CORE), 20, 45, "Zona lombare incollata a terra, braccia e gambe tese e basse quanto riesci.", sec = true),
        ex("side_plank", "Side plank", listOf(Muscle.CORE), 20, 45, "Corpo in linea, bacino alto, gomito sotto la spalla.", sec = true, side = true, stress = setOf(SH)),
        ex("rev_crunch", "Reverse crunch", listOf(Muscle.CORE), 10, 20, "Arrotola il bacino verso il petto, scendi lento senza slancio."),
        ex("leg_raise", "Leg raises a terra", listOf(Muscle.CORE), 8, 15, "Gambe tese, lombare a terra: scendi solo fin dove la schiena non si stacca.", stress = setOf(LB)),
        // mobility (not progressed)
        ex("knee_wall", "Knee-to-wall", listOf(), 10, 10, "Piede a qualche cm dal muro, ginocchio a toccarlo senza alzare il tallone. Priorità caviglia.", side = true, mob = true),
        ex("tib_raise", "Tibialis raises", listOf(), 15, 15, "Schiena al muro, talloni avanti: solleva le punte dei piedi.", mob = true),
        ex("deep_squat", "Deep squat hold", listOf(), 45, 60, "Accosciata profonda, talloni a terra, gomiti che spingono le ginocchia fuori.", sec = true, mob = true),
        ex("hip_9090", "90/90 hip switches", listOf(), 8, 8, "Seduto con le gambe a 90°, ruota le ginocchia da un lato all'altro.", mob = true),
        ex("lunge_open", "Affondo con apertura dell'anca", listOf(), 30, 30, "Affondo profondo, gomito verso la caviglia, poi ruota il busto verso l'alto.", sec = true, side = true, mob = true),
        ex("cat_cow", "Cat-cow", listOf(), 10, 10, "A quattro zampe, inarca e arrotonda la colonna vertebra per vertebra.", mob = true),
        ex("thor_rot", "Rotazioni toraciche", listOf(), 8, 8, "Su un fianco, ginocchia piegate: apri il braccio e segui la mano con lo sguardo.", side = true, mob = true),
        ex("arm_circles", "Arm circles", listOf(), 15, 15, "15 avanti e 15 indietro, cerchi ampi e controllati.", mob = true),
        ex("wall_slides", "Wall slides", listOf(), 10, 10, "Schiena e avambracci al muro, sali senza staccarli.", mob = true),
        ex("wrists", "Circonduzioni dei polsi", listOf(), 30, 30, "In entrambe le direzioni, poi appoggi a terra su dorso e palmo.", sec = true, mob = true),
        ex("neck", "Mobilità del collo", listOf(), 5, 5, "Lenta, 5 per direzione, senza forzare.", mob = true),
        ex("walk", "Camminata", listOf(), 30, 45, "Passo sostenuto ma rilassato: deve rigenerare, non stancare.", min = true, mob = true),
    ).associateBy { it.id }

    /** Swaps when an area hurts or kit is missing (first that fits wins). */
    private val swaps = mapOf(
        "pullup" to listOf("ytw"), "chinup" to listOf("ytw"), "neg_pullup" to listOf("ytw"),
        "dips" to listOf("diamond_pu", "fist_pu"), "pushup" to listOf("fist_pu"), "pushup_bp" to listOf("pushup", "fist_pu"),
        "decline_pu" to listOf("fist_pu"), "diamond_pu" to listOf("fist_pu"), "pike" to listOf("ytw"), "pike_elev" to listOf("pike", "ytw"),
        "bulgarian" to listOf("glute_bridge"), "rev_lunge" to listOf("glute_bridge"), "stepup" to listOf("glute_bridge"),
        "bp_rdl" to listOf("glute_bridge"), "sl_rdl" to listOf("glute_bridge"), "superman" to listOf("ytw"),
        "run_int" to listOf("walk"), "calf" to listOf("calf_sl"), "leg_raise" to listOf("rev_crunch"),
        "hang_knee" to listOf("rev_crunch"), "side_plank" to listOf("hollow"), "dead_hang" to listOf("gripper"),
        "bp_curl" to listOf("ytw"), "bp_hammer" to listOf("ytw"), "bp_hold" to listOf("gripper")
    )

    private data class Slot(val id: String, val sets: Int, val rest: Int, val core: Boolean = false)

    private fun weekParity(d: LocalDate) = d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) % 2

    // Two variants alternate week by week: reasoned variety without losing the main lifts.
    private fun calisthenics(d: LocalDate) = if (weekParity(d) == 0) listOf(
        Slot("pullup", 4, 120), Slot("dips", 3, 90), Slot("pike", 3, 75), Slot("pushup", 2, 60),
        Slot("hang_knee", 3, 60, true), Slot("hollow", 2, 45, true), Slot("dead_hang", 2, 60), Slot("run_int", 4, 90)
    ) else listOf(
        Slot("chinup", 4, 120), Slot("neg_pullup", 2, 120), Slot("dips", 3, 90), Slot("diamond_pu", 2, 60),
        Slot("hang_knee", 3, 60, true), Slot("side_plank", 2, 45, true), Slot("stepup", 2, 60), Slot("run_int", 4, 90)
    )

    private fun strength(d: LocalDate) = if (weekParity(d) == 0) listOf(
        Slot("bulgarian", 3, 90), Slot("bp_rdl", 3, 90), Slot("pushup_bp", 3, 75), Slot("pike", 3, 75), Slot("ytw", 2, 45),
        Slot("bp_curl", 3, 60), Slot("diamond_pu", 2, 60), Slot("calf", 3, 45), Slot("rev_crunch", 3, 45, true),
        Slot("hollow", 2, 45, true), Slot("gripper", 2, 30), Slot("bp_hold", 2, 45)
    ) else listOf(
        Slot("rev_lunge", 3, 90), Slot("sl_rdl", 3, 90), Slot("decline_pu", 3, 75), Slot("pike_elev", 3, 75), Slot("superman", 2, 45),
        Slot("bp_hammer", 3, 60), Slot("pushup", 2, 60), Slot("calf_sl", 3, 45), Slot("leg_raise", 3, 45, true),
        Slot("side_plank", 2, 45, true), Slot("gripper", 2, 30), Slot("bp_hold", 2, 45)
    )

    private val upperLight = listOf(
        Slot("pushup", 3, 60), Slot("pike", 2, 60), Slot("ytw", 2, 45), Slot("gripper", 2, 30),
        Slot("hollow", 2, 45, true), Slot("side_plank", 2, 30, true), Slot("rev_crunch", 2, 45, true)
    )

    private val mobilityFull = listOf("knee_wall", "tib_raise", "deep_squat", "hip_9090", "lunge_open", "cat_cow", "thor_rot", "arm_circles", "wall_slides", "wrists", "neck")
        .map { Slot(it, if (it in setOf("knee_wall", "tib_raise", "hip_9090", "wall_slides")) 2 else 1, 15) }
    private val mobilityShort = listOf("knee_wall", "deep_squat", "hip_9090", "cat_cow", "thor_rot", "wrists").map { Slot(it, 1, 15) }

    private fun has(p: Profile, needs: String) = needs.isBlank() || needs in p.gear

    // ---------------------------------------------------------------- the day's session

    private class Context(val pain: Set<String>, val tired: Boolean, val short: Boolean, val extra: Boolean, val notes: MutableList<String>)

    private fun context(data: AppData, date: LocalDate, type: DayType): Context {
        val day = data.days[date.toString()] ?: DayState()
        val notes = mutableListOf<String>()
        // soreness: flagged today, or reported in a session of the last 2 days
        val recentPain = data.workouts.filter { runCatching { !LocalDate.parse(it.date).isBefore(date.minusDays(2)) }.getOrDefault(false) }.flatMap { it.pain }
        val pain = (day.pain + recentPain).toSet()
        if (pain.isNotEmpty()) notes += "Fastidio a ${pain.joinToString(", ")}: ho tolto o sostituito gli esercizi che caricano quella zona. Se il dolore è acuto o dura più di qualche giorno, fatti vedere."
        var tired = day.feelTired
        if (day.feelTired) notes += "Ti senti stanco: una serie in meno e più margine dal cedimento."
        if (day.sleepHours in 0.5..5.9) { tired = true; notes += "Hai dormito ${"%.1f".format(day.sleepHours)} h: versione più leggera (una serie in meno, più margine)." }
        val past = (1..14).mapNotNull { data.days[date.minusDays(it.toLong()).toString()]?.restingHr?.takeIf { hr -> hr > 0 } }
        if (day.restingHr > 0 && past.size >= 5 && day.restingHr >= past.average() + 5) { tired = true; notes += "Battito a riposo sopra la tua media: recupero incompleto, carico ridotto." }
        // never two heavy sessions in a row
        val yesterday = data.workouts.lastOrNull { it.date == date.minusDays(1).toString() && it.kind != "SPORT" }
        val yType = yesterday?.kind?.let { k -> runCatching { DayType.valueOf(k) }.getOrNull() }
        val hard = setOf(DayType.STRENGTH, DayType.CALISTHENICS, DayType.FULL_BODY)
        if (type in hard && yType in hard) {
            tired = true; notes += "Ieri hai già fatto ${yesterday!!.dayName}: oggi carico ridotto per non stressare due giorni di fila gli stessi muscoli."
        }
        // a missed session is not made up
        val yPlan = planFor(data, date.minusDays(1))
        if (yPlan in setOf(DayType.STRENGTH, DayType.CALISTHENICS) && data.workouts.none { it.date == date.minusDays(1).toString() } && data.workouts.isNotEmpty())
            notes += "Ieri hai saltato ${label(yPlan, data.profile)}: nessun problema, non si recupera accumulando volume oggi."
        if (day.shortSession) notes += "Versione breve: tengo gli esercizi principali e il core."
        return Context(pain, tired, day.shortSession, day.extraSession, notes)
    }

    fun today(data: AppData, params: CoachParams = CoachParams(), date: LocalDate = LocalDate.now()): WorkoutDay {
        val p = data.profile
        val type = planFor(data, date)
        val ctx = context(data, date, type)
        val deload = isDeloadWeek(data, params) && type in setOf(DayType.STRENGTH, DayType.CALISTHENICS, DayType.FULL_BODY)
        val homePark = p.equipment == Equipment.HOME_PARK || p.equipment == Equipment.BODYWEIGHT
        val sport = p.sport.ifBlank { "sport" }
        var light = false
        val slots: List<Slot>
        val name: String
        when (type) {
            DayType.SPORT -> { name = "${p.sport.ifBlank { "Sport" }} + mobilità"; slots = mobilityShort
                ctx.notes.add(0, "Oggi l'allenamento è il $sport: segnalo quando torni. La mobilità è facoltativa.") }
            DayType.SPORT_PLUS_UPPER -> if (ctx.extra) { name = "Upper light e core"; slots = upperLight; light = true
                ctx.notes.add(0, "Upper light prima del $sport: ripetizioni pulite, lontano dal cedimento, così arrivi fresco.")
            } else { name = "${p.sport.ifBlank { "Sport" }} + mobilità"; slots = mobilityShort
                ctx.notes.add(0, "Se torni presto e hai qualche ora prima del $sport, attiva \"Ho tempo\" per aggiungere upper light e core.") }
            DayType.MOBILITY -> { name = "Mobilità full body"; slots = mobilityFull }
            DayType.MOBILITY_SPORT -> { name = "Mobilità + ${p.sport.ifBlank { "sport" }}"; slots = mobilityFull
                ctx.notes.add(0, "Niente lavoro pesante oggi: preserva le energie per il $sport.") }
            DayType.CALISTHENICS -> { name = "Calisthenics al parco"; slots = calisthenics(date)
                ctx.notes.add(0, "Riscaldamento: il km a piedi fino al parco + 5' di spalle e polsi. Non arrivare al cedimento.") }
            DayType.STRENGTH -> if (homePark) { name = "Forza e ipertrofia"; slots = strength(date) } else return fullBody(data, params, type, ctx)
            DayType.FULL_BODY -> return fullBody(data, params, type, ctx)
            DayType.ACTIVE_REST -> { name = "Camminata + mobilità"; slots = listOf(Slot("walk", 1, 0)) + mobilityFull }
            DayType.REST -> { name = "Riposo"; slots = emptyList() }
        }
        var chosen = slots.mapNotNull { s ->
            var e = home[s.id] ?: return@mapNotNull null
            if (!has(p, e.needs) || e.id in p.avoidExercises || e.stress.any { it in ctx.pain }) {
                val alt = swaps[e.id].orEmpty().mapNotNull { home[it] }
                    .firstOrNull { a -> has(p, a.needs) && a.id !in p.avoidExercises && a.stress.none { it in ctx.pain } }
                e = alt ?: return@mapNotNull null
            }
            s to e
        }.distinctBy { it.second.id }
        if (ctx.short && chosen.size > 4) {
            val core = chosen.filter { it.first.core }.take(1)
            chosen = (chosen.filterNot { it.first.core || it.second.intervals || it.second.minutes }.take(3) + core).distinctBy { it.second.id }
        }
        val items = chosen.map { (s, e) -> prescribe(data, e, s.sets, s.rest, light || ctx.tired, deload) }
        return WorkoutDay(name, items, deload, type, ctx.notes)
    }

    /** Kept for callers that ask for "the next workout": it is today's planned session. */
    fun nextWorkout(data: AppData, params: CoachParams = CoachParams()): WorkoutDay = today(data, params)

    private fun prescribe(data: AppData, e: Exercise, baseSets: Int, rest: Int, light: Boolean, deload: Boolean): Prescription {
        val prog = data.progress[e.id] ?: ExerciseProgress()
        if (e.mobility) return Prescription(e, baseSets, e.repLow, 0.0, "—", rest)
        var sets = baseSets
        if (light) sets = (sets - 1).coerceAtLeast(1)
        if (deload) sets = (baseSets / 2.0).roundToInt().coerceAtLeast(1)
        val rir = when { deload -> "3–4"; light -> "3"; data.profile.experience == Experience.BEGINNER -> "2–3"; else -> "1–2" }
        val target = if (prog.reps > 0) prog.reps else e.repLow
        return Prescription(e, sets, target, prog.weightKg, rir, rest, benchmark = prog.reps == 0 && prog.bestReps == 0 && !e.intervals)
    }

    /** Human-readable dose: "3×8", "2×10/lato", "45s", "4× 30s corsa / 90s cammino", "30–45 min". */
    fun dose(pr: Prescription): String {
        val e = pr.exercise
        val side = if (e.perSide) "/lato" else ""
        return when {
            e.minutes -> "${e.repLow}–${e.repHigh} min"
            e.intervals -> "${pr.sets}× ${pr.repsTarget}s corsa / 90s cammino"
            e.mobility -> (if (pr.sets > 1) "${pr.sets}×" else "") + "${pr.repsTarget}${if (e.seconds) "s" else ""}$side"
            else -> "${pr.sets}×${pr.repsTarget}${if (e.seconds) "s" else ""}$side"
        }
    }

    fun exercise(id: String): Exercise? = home[id] ?: library.values.flatMap { it.values }.firstOrNull { it.id == id }

    fun weekIndex(data: AppData): Int =
        (ChronoUnit.DAYS.between(runCatching { LocalDate.parse(data.planStartDate) }.getOrDefault(LocalDate.now()), LocalDate.now()) / 7).toInt()

    fun isDeloadWeek(data: AppData, params: CoachParams = CoachParams()): Boolean {
        val w = weekIndex(data)
        return w > 0 && (w + 1) % params.deloadEveryWeeks == 0
    }

    /** Hard sets per muscle the week plan delivers (sport sessions not counted). */
    fun weeklySets(data: AppData): Map<Muscle, Int> {
        val out = mutableMapOf<Muscle, Double>()
        val monday = LocalDate.now().with(DayOfWeek.MONDAY)
        val clean = data.copy(days = emptyMap(), workouts = emptyList())
        for (i in 0 until 7) {
            val w = today(clean, CoachParams(), monday.plusDays(i.toLong()))
            w.items.filterNot { it.exercise.mobility || it.exercise.intervals }.forEach { pr ->
                pr.exercise.muscles.forEachIndexed { idx, m -> out[m] = (out[m] ?: 0.0) + if (idx == 0) pr.sets.toDouble() else pr.sets * 0.5 }
            }
        }
        return out.mapValues { it.value.roundToInt() }
    }

    /**
     * Double progression: add reps (or seconds) inside the range; at the top with reps in reserve,
     * add backpack load (or move to a harder variant). The reported session difficulty steers the
     * pace: "too easy" jumps ahead, "very hard" holds. The first time sets a benchmark.
     */
    fun progress(ex: Exercise, old: ExerciseProgress, sets: List<SetLog>, rpe: Int = 0): Pair<ExerciseProgress, String> {
        if (sets.isEmpty() || ex.mobility) return old to ""
        val minReps = sets.minOf { it.reps }
        val avgRir = sets.map { it.rir }.average()
        val weight = sets.maxOf { it.weightKg }.takeIf { it > 0 } ?: old.weightKg
        val best = maxOf(old.bestReps, sets.maxOf { it.reps })
        val unit = if (ex.seconds) "s" else " rip."
        val step = if (ex.seconds) 5 else 1
        if (old.reps == 0 && old.bestReps == 0) {
            val start = minReps.coerceIn(ex.repLow, ex.repHigh)
            return ExerciseProgress(weight, start, 0, best) to "${ex.name}: punto di partenza $start$unit"
        }
        val target = if (old.reps > 0) old.reps else ex.repLow
        val fast = rpe in 1..2
        return when {
            rpe == 5 && minReps >= target -> ExerciseProgress(weight, target, 0, best) to "${ex.name}: era durissima, stesso obiettivo la prossima volta"
            ex.weighted && minReps >= ex.repHigh && avgRir >= 1 -> {
                val next = weight + ex.incrementKg * (if (fast) 2 else 1)
                ExerciseProgress(next, ex.repLow, 0, best) to "${ex.name}: zaino a ${fmt(next)} kg"
            }
            !ex.weighted && minReps >= ex.repHigh -> ExerciseProgress(0.0, ex.repHigh, 0, best) to "${ex.name}: range completato, passa alla variante più dura"
            minReps >= target -> {
                val nextReps = (target + step * (if (fast) 2 else 1)).coerceAtMost(ex.repHigh)
                ExerciseProgress(weight, nextReps, 0, best) to "${ex.name}: prossima volta $nextReps$unit"
            }
            minReps < ex.repLow && old.misses >= 1 && ex.weighted -> {
                val next = ((weight * 0.9 / ex.incrementKg).roundToInt() * ex.incrementKg).coerceAtLeast(0.0)
                ExerciseProgress(next, ex.repLow, 0, best) to "${ex.name}: alleggerisco a ${fmt(next)} kg per ripartire meglio"
            }
            minReps < target -> ExerciseProgress(weight, target, old.misses + 1, best) to "${ex.name}: stesso obiettivo la prossima volta"
            else -> ExerciseProgress(weight, target, 0, best) to ""
        }
    }

    fun fmt(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(v)

    // ---------------------------------------------------------------- gym / dumbbell full body (rotation)

    private fun fullBody(data: AppData, params: CoachParams, type: DayType, ctx: Context): WorkoutDay {
        val p = data.profile
        val eq = if (p.equipment == Equipment.HOME_PARK) Equipment.BODYWEIGHT else p.equipment
        val split = splitFor(p.daysPerWeek)
        val done = data.workouts.count { it.kind != "SPORT" && it.kind !in setOf("MOBILITY", "ACTIVE_REST") }
        val name = split[done % split.size]
        val deload = isDeloadWeek(data, params)
        var exs = splits.getValue(name).mapNotNull { library[it]?.get(eq) }.distinctBy { it.id }.filter { it.id !in p.avoidExercises }
        if (ctx.short && exs.size > 4) exs = (exs.take(3) + exs.filter { Muscle.CORE in it.muscles }.take(1)).distinctBy { it.id }
        val items = exs.map { ex ->
            val base = when (p.experience) {
                Experience.BEGINNER -> if (ex.compound) 3 else 2
                Experience.INTERMEDIATE -> 3
                Experience.ADVANCED -> if (ex.compound) 4 else 3
            }
            prescribe(data, ex, base, if (ex.compound) 120 else 75, ctx.tired, deload)
        }
        return WorkoutDay(name, items, deload, type, ctx.notes)
    }

    private enum class Pattern { SQUAT, HINGE, LUNGE, HPUSH, VPUSH, HPULL, VPULL, BICEPS, TRICEPS, LATERAL, CALF, CORE }

    private val library: Map<Pattern, Map<Equipment, Exercise>> = mapOf(
        Pattern.SQUAT to mapOf(
            Equipment.BODYWEIGHT to Exercise("bw_squat", "Squat a corpo libero", listOf(Muscle.QUADS, Muscle.POSTERIOR), true, 15, 30, 0.0, false, "Scendi con le cosce almeno parallele, talloni a terra, petto alto", PoseExercise.SQUAT),
            Equipment.DUMBBELLS to Exercise("goblet_squat", "Goblet squat con manubrio", listOf(Muscle.QUADS, Muscle.POSTERIOR), true, 8, 12, 2.0, true, "Manubrio al petto, gomiti dentro le ginocchia in basso", PoseExercise.SQUAT),
            Equipment.GYM to Exercise("back_squat", "Squat con bilanciere", listOf(Muscle.QUADS, Muscle.POSTERIOR), true, 5, 8, 5.0, true, "Respira e blocca il core prima di scendere, ginocchia in linea con le punte", PoseExercise.SQUAT)
        ),
        Pattern.HINGE to mapOf(
            Equipment.BODYWEIGHT to Exercise("glute_bridge", "Ponte glutei monopodalico", listOf(Muscle.POSTERIOR), true, 10, 20, 0.0, false, "Spingi col tallone e stringi i glutei in alto per 1 secondo"),
            Equipment.DUMBBELLS to Exercise("db_rdl", "Stacco rumeno con manubri", listOf(Muscle.POSTERIOR), true, 8, 12, 2.0, true, "Anche indietro, schiena neutra, manubri vicini alle gambe"),
            Equipment.GYM to Exercise("rdl", "Stacco rumeno con bilanciere", listOf(Muscle.POSTERIOR), true, 6, 10, 5.0, true, "Spingi le anche indietro finché senti i femorali, schiena neutra")
        ),
        Pattern.LUNGE to mapOf(
            Equipment.BODYWEIGHT to Exercise("split_squat", "Split squat bulgaro (piede su sedia)", listOf(Muscle.QUADS, Muscle.POSTERIOR), true, 10, 20, 0.0, false, "Busto leggermente avanti, scendi controllato"),
            Equipment.DUMBBELLS to Exercise("db_lunge", "Affondi con manubri", listOf(Muscle.QUADS, Muscle.POSTERIOR), true, 8, 12, 2.0, true, "Passo lungo, ginocchio posteriore vicino a terra"),
            Equipment.GYM to Exercise("leg_press", "Leg press", listOf(Muscle.QUADS, Muscle.POSTERIOR), true, 8, 12, 10.0, true, "Scendi finché il bacino resta appoggiato")
        ),
        Pattern.HPUSH to mapOf(
            Equipment.BODYWEIGHT to Exercise("pushup", "Piegamenti", listOf(Muscle.CHEST, Muscle.ARMS), true, 8, 25, 0.0, false, "Corpo dritto come una tavola, petto quasi a terra, gomiti a 45°", PoseExercise.PUSHUP),
            Equipment.DUMBBELLS to Exercise("db_press", "Distensioni con manubri (panca o pavimento)", listOf(Muscle.CHEST, Muscle.ARMS), true, 8, 12, 2.0, true, "Scapole indietro e in basso, scendi lento"),
            Equipment.GYM to Exercise("bench", "Panca piana con bilanciere", listOf(Muscle.CHEST, Muscle.ARMS), true, 5, 8, 2.5, true, "Piedi a terra, scapole addotte, bilanciere a metà sterno")
        ),
        Pattern.VPUSH to mapOf(
            Equipment.BODYWEIGHT to Exercise("pike_pushup", "Pike push-up", listOf(Muscle.SHOULDERS, Muscle.ARMS), true, 6, 15, 0.0, false, "Anche alte, testa che scende tra le mani"),
            Equipment.DUMBBELLS to Exercise("db_ohp", "Lento avanti con manubri", listOf(Muscle.SHOULDERS, Muscle.ARMS), true, 8, 12, 2.0, true, "Glutei e addome contratti, non inarcare la schiena"),
            Equipment.GYM to Exercise("ohp", "Military press", listOf(Muscle.SHOULDERS, Muscle.ARMS), true, 6, 10, 2.5, true, "Bilanciere vicino al viso, spingi in verticale")
        ),
        Pattern.HPULL to mapOf(
            Equipment.BODYWEIGHT to Exercise("bp_row", "Rematore con zaino", listOf(Muscle.BACK, Muscle.ARMS), true, 8, 15, 0.0, false, "Busto inclinato, schiena neutra, tira lo zaino verso l'ombelico"),
            Equipment.DUMBBELLS to Exercise("db_row", "Rematore con manubrio", listOf(Muscle.BACK, Muscle.ARMS), true, 8, 12, 2.0, true, "Tira il gomito verso l'anca, non ruotare il busto"),
            Equipment.GYM to Exercise("cable_row", "Pulley basso", listOf(Muscle.BACK, Muscle.ARMS), true, 8, 12, 5.0, true, "Petto alto, porta le scapole indietro")
        ),
        Pattern.VPULL to mapOf(
            Equipment.BODYWEIGHT to Exercise("pullup", "Trazioni (o negative lente)", listOf(Muscle.BACK, Muscle.ARMS), true, 3, 12, 0.0, false, "Se non ne fai 3, salta su e scendi in 4-5 secondi"),
            Equipment.DUMBBELLS to Exercise("db_pullover", "Pullover con manubrio", listOf(Muscle.BACK, Muscle.CHEST), false, 10, 15, 2.0, true, "Braccia quasi tese, senti l'allungamento dei dorsali"),
            Equipment.GYM to Exercise("lat_pulldown", "Lat machine", listOf(Muscle.BACK, Muscle.ARMS), true, 8, 12, 5.0, true, "Tira verso il petto alto, non dondolare")
        ),
        Pattern.BICEPS to mapOf(
            Equipment.BODYWEIGHT to Exercise("towel_curl", "Curl con zaino carico", listOf(Muscle.ARMS), false, 10, 20, 0.0, false, "Gomiti fermi ai fianchi"),
            Equipment.DUMBBELLS to Exercise("db_curl", "Curl con manubri", listOf(Muscle.ARMS), false, 10, 15, 1.0, true, "Gomiti fermi, scendi lento"),
            Equipment.GYM to Exercise("ez_curl", "Curl con bilanciere EZ", listOf(Muscle.ARMS), false, 8, 12, 2.5, true, "Niente slancio con la schiena")
        ),
        Pattern.TRICEPS to mapOf(
            Equipment.BODYWEIGHT to Exercise("chair_dip", "Dip tra due sedie", listOf(Muscle.ARMS, Muscle.CHEST), false, 8, 20, 0.0, false, "Spalle basse, scendi fino a 90° di gomito"),
            Equipment.DUMBBELLS to Exercise("db_french", "French press con manubrio", listOf(Muscle.ARMS), false, 10, 15, 1.0, true, "Gomiti stretti, muovi solo l'avambraccio"),
            Equipment.GYM to Exercise("pushdown", "Pushdown al cavo", listOf(Muscle.ARMS), false, 10, 15, 2.5, true, "Gomiti incollati ai fianchi")
        ),
        Pattern.LATERAL to mapOf(
            Equipment.BODYWEIGHT to Exercise("wall_ytw", "Y-T-W a terra", listOf(Muscle.SHOULDERS, Muscle.BACK), false, 8, 15, 0.0, false, "Pollici in su, scapole che lavorano"),
            Equipment.DUMBBELLS to Exercise("lateral_raise", "Alzate laterali", listOf(Muscle.SHOULDERS), false, 12, 20, 1.0, true, "Sali fino all'altezza delle spalle, senza slancio"),
            Equipment.GYM to Exercise("cable_lateral", "Alzate laterali al cavo", listOf(Muscle.SHOULDERS), false, 12, 20, 1.25, true, "Movimento lento e controllato")
        ),
        Pattern.CALF to mapOf(
            Equipment.BODYWEIGHT to Exercise("calf_raise", "Calf raise su un gradino", listOf(Muscle.CALVES), false, 12, 25, 0.0, false, "Pausa di 1 s in basso e in alto"),
            Equipment.DUMBBELLS to Exercise("db_calf", "Calf raise con manubrio", listOf(Muscle.CALVES), false, 10, 20, 2.0, true, "Escursione completa"),
            Equipment.GYM to Exercise("machine_calf", "Calf alla macchina", listOf(Muscle.CALVES), false, 10, 15, 5.0, true, "Pausa in allungamento")
        ),
        Pattern.CORE to mapOf(
            Equipment.BODYWEIGHT to Exercise("plank", "Plank (secondi)", listOf(Muscle.CORE), false, 30, 90, 0.0, false, "Glutei stretti, non far cadere il bacino", seconds = true),
            Equipment.DUMBBELLS to Exercise("plank_d", "Plank (secondi)", listOf(Muscle.CORE), false, 30, 90, 0.0, false, "Glutei stretti, non far cadere il bacino", seconds = true),
            Equipment.GYM to Exercise("cable_crunch", "Crunch al cavo", listOf(Muscle.CORE), false, 10, 15, 2.5, true, "Arrotola la colonna, non tirare con le braccia")
        )
    )

    private val splits: Map<String, List<Pattern>> = mapOf(
        "Full body A" to listOf(Pattern.SQUAT, Pattern.HPUSH, Pattern.HPULL, Pattern.HINGE, Pattern.LATERAL, Pattern.CORE),
        "Full body B" to listOf(Pattern.LUNGE, Pattern.VPUSH, Pattern.VPULL, Pattern.HINGE, Pattern.BICEPS, Pattern.TRICEPS),
        "Upper" to listOf(Pattern.HPUSH, Pattern.HPULL, Pattern.VPUSH, Pattern.VPULL, Pattern.BICEPS, Pattern.TRICEPS),
        "Lower" to listOf(Pattern.SQUAT, Pattern.HINGE, Pattern.LUNGE, Pattern.CALF, Pattern.CORE),
        "Push" to listOf(Pattern.HPUSH, Pattern.VPUSH, Pattern.LATERAL, Pattern.TRICEPS),
        "Pull" to listOf(Pattern.VPULL, Pattern.HPULL, Pattern.BICEPS, Pattern.CORE),
        "Legs" to listOf(Pattern.SQUAT, Pattern.HINGE, Pattern.LUNGE, Pattern.CALF)
    )

    fun splitFor(days: Int): List<String> = when {
        days <= 3 -> listOf("Full body A", "Full body B")
        days == 4 -> listOf("Upper", "Lower")
        days == 5 -> listOf("Upper", "Lower", "Push", "Pull", "Legs")
        else -> listOf("Push", "Pull", "Legs")
    }

}
