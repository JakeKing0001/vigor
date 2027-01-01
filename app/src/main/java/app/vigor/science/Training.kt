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
    val needs: String = "",            // "bar", "dips", "backpack", "gripper"; "bar+backpack" = both
    val intervals: Boolean = false,    // run intervals: reps = seconds of running, sets = rounds
    val startShare: Double = 0.0       // first time: share of the heaviest backpack to start with
)

data class Prescription(val exercise: Exercise, val sets: Int, val repsTarget: Int, val weightKg: Double, val rir: String, val restSec: Int, val benchmark: Boolean = false,
    /** Program slot this fills; empty when the exercise is only a stand-in (soreness, missing kit). */
    val slot: String = "")

data class WorkoutDay(
    val name: String,
    val items: List<Prescription>,
    val deload: Boolean,
    val type: Training.DayType = Training.DayType.FULL_BODY,
    val notes: List<String> = emptyList(),
    /** Only the notes that explain a change made for today (sleep, sport, exams…). */
    val why: List<String> = emptyList(),
    /** Shortened by the timetable or an exam, not by the user. */
    val autoShort: Boolean = false,
    /** Fewer sets and more margin than the normal plan. */
    val light: Boolean = false
)

/** Result of one exercise in a session: new targets, what to tell the user, and a step on the ladder (+1/-1). */
data class Step(val next: ExerciseProgress, val message: String, val move: Int = 0)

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

    /** Sessions that need fresh muscles: never two days in a row. */
    val HARD = setOf(DayType.STRENGTH, DayType.CALISTHENICS, DayType.FULL_BODY)
    val WITH_SPORT = setOf(DayType.SPORT, DayType.SPORT_PLUS_UPPER, DayType.MOBILITY_SPORT)

    fun planFor(data: AppData, date: LocalDate = LocalDate.now()): DayType =
        data.overrides[date.toString()]?.let { n -> runCatching { DayType.valueOf(n) }.getOrNull() }
            ?: weekPlan(data.profile)[date.dayOfWeek.value - 1]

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
                   mob: Boolean = false, min: Boolean = false, intervals: Boolean = false, start: Double = 0.0) =
        Exercise(id, name, m, compound, lo, hi, kg, kg > 0, cue, cam, sec, side, min, mob, stress, needs, intervals, start)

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
        // steps of the ladders below: easier and harder versions of the lifts above
        ex("incline_pu", "Push-up con mani rialzate", listOf(Muscle.CHEST, Muscle.ARMS), 8, 20, "Mani su un appoggio stabile (gradino, muretto), corpo rigido, petto verso il bordo.", true, stress = setOf(WR, SH)),
        ex("archer_pu", "Archer push-up", listOf(Muscle.CHEST, Muscle.ARMS), 4, 10, "Mani larghe: scendi verso un braccio mentre l'altro resta quasi teso.", true, side = true, stress = setOf(WR, SH)),
        ex("pseudo_pu", "Pseudo planche push-up", listOf(Muscle.CHEST, Muscle.SHOULDERS), 5, 12, "Mani vicino alla vita, dita in fuori, spalle davanti ai polsi per tutto il movimento.", true, stress = setOf(WR, SH)),
        ex("diamond_dec", "Diamond push-up piedi rialzati", listOf(Muscle.ARMS, Muscle.CHEST), 5, 15, "Piedi su una sedia, mani vicine, gomiti stretti lungo i fianchi.", stress = setOf(WR, EL)),
        ex("pike_tempo", "Pike push-up rialzato lento", listOf(Muscle.SHOULDERS, Muscle.ARMS), 4, 10, "Piedi rialzati: 4 secondi in discesa, 1 secondo fermo in basso, poi spingi.", true, stress = setOf(SH, WR)),
        ex("pullup_bp", "Trazioni con zaino", listOf(Muscle.BACK, Muscle.ARMS), 3, 8, "Zaino ben stretto, braccia tese in basso, niente slancio. Scendi sempre controllato.", true, kg = 1.0, stress = setOf(SH, EL), needs = "bar+backpack", start = 0.2),
        ex("chinup_bp", "Chin-up con zaino", listOf(Muscle.BACK, Muscle.ARMS), 3, 8, "Zaino ben stretto, gomiti verso i fianchi, scendi controllato.", true, kg = 1.0, stress = setOf(EL, SH), needs = "bar+backpack", start = 0.2),
        ex("dips_neg", "Dip negative", listOf(Muscle.CHEST, Muscle.ARMS), 3, 8, "Parti in alto a braccia tese, scendi in 5 secondi e risali aiutandoti con i piedi.", true, stress = setOf(SH, EL), needs = "dips"),
        ex("dips_bp", "Dip con zaino", listOf(Muscle.CHEST, Muscle.ARMS), 5, 12, "Zaino ben stretto, scendi finché la spalla arriva all'altezza del gomito, non oltre.", true, kg = 1.0, stress = setOf(SH, EL), needs = "dips+backpack", start = 0.2),
        ex("hang_leg", "Hanging leg raises", listOf(Muscle.CORE), 5, 12, "Gambe quasi tese fino all'altezza delle anche, scendi lento senza dondolare.", stress = setOf(SH), needs = "bar"),
        ex("toes_bar", "Toes to bar", listOf(Muscle.CORE), 3, 10, "Porta le punte alla sbarra arrotolando il bacino, scendi in 3 secondi.", stress = setOf(SH, LB), needs = "bar"),
        ex("hollow_tuck", "Hollow hold a ginocchia raccolte", listOf(Muscle.CORE), 20, 45, "Zona lombare incollata a terra, ginocchia verso il petto, spalle staccate.", sec = true),
        ex("hollow_rock", "Hollow rock", listOf(Muscle.CORE), 10, 25, "Tieni la forma dell'hollow e dondola: si muove tutto il corpo insieme, la schiena non si apre."),
        ex("side_plank_knee", "Side plank sulle ginocchia", listOf(Muscle.CORE), 20, 45, "Ginocchia piegate a terra, bacino alto, gomito sotto la spalla.", sec = true, side = true, stress = setOf(SH)),
        ex("side_plank_leg", "Side plank con gamba alzata", listOf(Muscle.CORE), 15, 40, "Dal side plank alza la gamba sopra senza far scendere il bacino.", sec = true, side = true, stress = setOf(SH)),
        ex("v_up", "V-up", listOf(Muscle.CORE), 6, 15, "Da steso porta mani e piedi a toccarsi in alto, scendi lento senza appoggiare le gambe.", stress = setOf(LB)),
        ex("split_sq", "Split squat a corpo libero", listOf(Muscle.QUADS, Muscle.POSTERIOR), 8, 15, "Passo lungo, scendi verticale finché il ginocchio dietro sfiora terra.", true, side = true, stress = setOf(KN)),
        ex("bulgarian_tempo", "Bulgarian lento con zaino", listOf(Muscle.QUADS, Muscle.POSTERIOR), 5, 10, "4 secondi in discesa, 2 secondi fermo in basso, poi sali senza rimbalzo.", true, kg = 2.0, side = true, stress = setOf(KN), needs = "backpack", start = 1.0),
        ex("cossack", "Cossack squat con zaino", listOf(Muscle.QUADS, Muscle.POSTERIOR), 5, 10, "Gambe larghe, scendi su un lato con il tallone a terra, l'altra gamba resta tesa.", true, kg = 2.0, side = true, stress = setOf(KN), needs = "backpack", start = 0.5),
        ex("shrimp", "Shrimp squat", listOf(Muscle.QUADS, Muscle.POSTERIOR), 3, 8, "Tieni il piede dietro con la mano e scendi finché il ginocchio sfiora terra. Un dito al muro per l'equilibrio.", true, side = true, stress = setOf(KN, AN)),
        ex("slide_curl", "Leg curl scivolato", listOf(Muscle.POSTERIOR), 6, 15, "In ponte con i talloni su un asciugamano: allontana e richiama i piedi tenendo il bacino alto."),
        ex("slide_curl_sl", "Leg curl scivolato a una gamba", listOf(Muscle.POSTERIOR), 4, 10, "Come sopra con una gamba sola, l'altra sollevata. Bacino fermo.", side = true),
        ex("stepup_bp", "Step-up con zaino", listOf(Muscle.QUADS, Muscle.POSTERIOR), 8, 15, "Spingi con la gamba sopra, scendi in 3 secondi.", kg = 2.0, side = true, stress = setOf(KN), needs = "backpack", start = 0.5),
        ex("calf_sl_bp", "Calf raise monopodalico con zaino", listOf(Muscle.CALVES), 8, 20, "Su un gradino, escursione completa, 1 s di pausa in alto e in basso.", kg = 2.0, side = true, stress = setOf(AN), needs = "backpack", start = 0.5),
        ex("bp_curl_1", "Curl con zaino a un braccio", listOf(Muscle.ARMS), 6, 12, "Una mano sola sulla maniglia, gomito fermo al fianco, scendi in 3 s.", kg = 1.0, side = true, needs = "backpack", start = 0.5),
        ex("bp_curl_1t", "Curl a un braccio lento", listOf(Muscle.ARMS), 5, 10, "Come sopra, con 5 secondi in discesa e 1 secondo di pausa a metà.", kg = 1.0, side = true, needs = "backpack", start = 0.7),
        ex("gripper_hold", "Hand gripper in tenuta", listOf(Muscle.FOREARMS), 15, 40, "Chiudi del tutto e resta chiuso fino alla fine.", sec = true, side = true, stress = setOf(WR), needs = "gripper"),
        ex("bp_hold_towel", "Backpack hold con asciugamano", listOf(Muscle.FOREARMS, Muscle.BACK), 20, 45, "Passa un asciugamano nella maniglia e reggi lo zaino da lì: presa molto più dura.", sec = true, side = true, kg = 2.0, needs = "backpack", start = 1.0),
        ex("dead_hang_towel", "Dead hang con asciugamano", listOf(Muscle.FOREARMS, Muscle.SHOULDERS), 10, 40, "Asciugamano robusto sopra la sbarra, una mano per capo, spalle attive.", sec = true, stress = setOf(SH), needs = "bar"),
        ex("superman_hold", "Superman in tenuta", listOf(Muscle.BACK, Muscle.POSTERIOR), 20, 45, "Braccia e gambe sollevate, respira, sguardo a terra.", sec = true, stress = setOf(LB)),
        ex("run_long", "Corsa a intervalli lunghi", listOf(Muscle.CALVES), 120, 240, "Ritmo in cui riesci a dire frasi brevi, poi 90 secondi camminando.", sec = true, stress = setOf(KN, AN), intervals = true),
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

    /**
     * Easier → harder versions for each program slot. When an exercise gets too easy and no more
     * load can be added the slot climbs one step; when it is out of reach twice in a row it goes
     * down one. That is how the plan keeps working with a light backpack and no gym.
     */
    private val ladders: Map<String, List<String>> = buildMap {
        fun ladder(vararg slots: String, steps: List<String>) = slots.forEach { put(it, steps) }
        ladder("pushup", "decline_pu", steps = listOf("incline_pu", "pushup", "decline_pu", "archer_pu", "pseudo_pu"))
        ladder("pushup_bp", steps = listOf("pushup", "pushup_bp", "archer_pu", "pseudo_pu"))
        ladder("diamond_pu", steps = listOf("pushup", "diamond_pu", "diamond_dec"))
        ladder("pike", "pike_elev", steps = listOf("pike", "pike_elev", "pike_tempo"))
        ladder("pullup", "neg_pullup", steps = listOf("neg_pullup", "pullup", "pullup_bp"))
        ladder("chinup", steps = listOf("neg_pullup", "chinup", "chinup_bp"))
        ladder("dips", steps = listOf("dips_neg", "dips", "dips_bp"))
        ladder("hang_knee", steps = listOf("rev_crunch", "hang_knee", "hang_leg", "toes_bar"))
        ladder("rev_crunch", "leg_raise", steps = listOf("rev_crunch", "leg_raise", "v_up"))
        ladder("hollow", steps = listOf("hollow_tuck", "hollow", "hollow_rock"))
        ladder("side_plank", steps = listOf("side_plank_knee", "side_plank", "side_plank_leg"))
        ladder("bulgarian", steps = listOf("split_sq", "bulgarian", "bulgarian_tempo", "shrimp"))
        ladder("rev_lunge", steps = listOf("split_sq", "rev_lunge", "cossack", "shrimp"))
        ladder("bp_rdl", "sl_rdl", steps = listOf("glute_bridge", "bp_rdl", "sl_rdl", "slide_curl", "slide_curl_sl"))
        ladder("stepup", steps = listOf("stepup", "stepup_bp"))
        ladder("calf", "calf_sl", steps = listOf("calf", "calf_sl", "calf_sl_bp"))
        ladder("bp_curl", steps = listOf("bp_curl", "bp_curl_1", "bp_curl_1t"))
        ladder("bp_hammer", steps = listOf("bp_hammer", "bp_curl_1", "bp_curl_1t"))
        ladder("gripper", steps = listOf("gripper", "gripper_hold"))
        ladder("bp_hold", steps = listOf("bp_hold", "bp_hold_towel"))
        ladder("dead_hang", steps = listOf("dead_hang", "dead_hang_towel"))
        ladder("superman", steps = listOf("superman", "superman_hold"))
        ladder("run_int", steps = listOf("run_int", "run_long"))
    }

    fun ladder(slot: String): List<String> = ladders[slot].orEmpty()

    /** The next usable exercise above (+1) or below (-1) the current one in its slot's ladder. */
    fun neighbour(p: Profile, slot: String, current: String, dir: Int): Exercise? {
        val steps = ladder(slot)
        var i = steps.indexOf(current)
        if (i < 0) return null
        while (true) {
            i += dir
            val e = home[steps.getOrNull(i) ?: return null] ?: return null
            if (has(p, e.needs) && e.id !in p.avoidExercises) return e
        }
    }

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

    private fun has(p: Profile, needs: String) = needs.isBlank() || needs.split('+').all { it in p.gear }

    // ---------------------------------------------------------------- the day's session

    private class Context(
        val pain: Set<String> = emptySet(), val tired: Boolean = false, val short: Boolean = false, val extra: Boolean = false,
        val noRun: Boolean = false, val comebackDays: Int = 0, val why: MutableList<String> = mutableListOf()
    )

    private fun parse(d: String): LocalDate? = runCatching { LocalDate.parse(d) }.getOrNull()

    /** Hard sessions logged in the three weeks before a date. */
    private fun recentHard(data: AppData, date: LocalDate): Int = data.workouts.count { w ->
        parse(w.date)?.let { it.isBefore(date) && !it.isBefore(date.minusDays(21)) } == true && HARD.any { it.name == w.kind }
    }

    /** Starting out, or back after a long stop: the first three hard sessions stay light. */
    fun comingBack(data: AppData, date: LocalDate = LocalDate.now()): Boolean = recentHard(data, date) < COMEBACK_SESSIONS
    private const val COMEBACK_SESSIONS = 3

    /** Signs that the week before [date]'s week was too much; two of them make this week lighter. */
    fun overloadSigns(data: AppData, date: LocalDate): List<String> {
        val monday = date.with(DayOfWeek.MONDAY).minusDays(7)
        val days = (0L..6L).map { monday.plusDays(it) }
        val sessions = data.workouts.filter { w -> parse(w.date)?.let { it in days } == true }
        val sleep = days.mapNotNull { d -> data.days[d.toString()]?.sleepHours?.takeIf { it > 0 } }
        val hard = sessions.count { it.rpe >= 4 }
        val sore = sessions.count { it.pain.isNotEmpty() }
        return listOfNotNull(
            if (hard >= 3) "$hard sessioni dure" else null,
            if (sleep.size >= 3 && sleep.average() < 6.0) "sonno medio di ${fmt(sleep.average())} h" else null,
            if (sore >= 2) "fastidi in $sore sessioni" else null
        )
    }

    private fun context(data: AppData, date: LocalDate, type: DayType, load: Planner.DayLoad): Context {
        val day = data.days[date.toString()] ?: DayState()
        val p = data.profile
        val sport = p.sport.ifBlank { "sport" }.lowercase()
        val hardDay = type in HARD
        val why = mutableListOf<String>()
        // soreness: flagged today, or reported in a session of the last 2 days
        val recentPain = data.workouts.filter { parse(it.date)?.isBefore(date.minusDays(2)) == false }.flatMap { it.pain }
        val pain = (day.pain + recentPain).toSet()
        if (pain.isNotEmpty()) why += "Fastidio a ${pain.joinToString(", ")}: ho tolto o sostituito gli esercizi che caricano quella zona. Se il dolore è acuto o dura più di qualche giorno, fatti vedere."
        var tired = day.feelTired
        if (day.feelTired) why += "Ti senti stanco: una serie in meno e più margine dal cedimento."
        if (day.sleepHours in 0.5..5.9) { tired = true; why += "Hai dormito ${"%.1f".format(day.sleepHours)} h: versione più leggera (una serie in meno, più margine)." }
        val past = (1..14).mapNotNull { data.days[date.minusDays(it.toLong()).toString()]?.restingHr?.takeIf { hr -> hr > 0 } }
        if (day.restingHr > 0 && past.size >= 5 && day.restingHr >= past.average() + 5) { tired = true; why += "Battito a riposo sopra la tua media: recupero incompleto, carico ridotto." }

        val yDate = date.minusDays(1)
        val yWorkouts = data.workouts.filter { it.date == yDate.toString() }
        // never two heavy sessions in a row
        val yHard = yWorkouts.lastOrNull { w -> HARD.any { it.name == w.kind } }
        if (hardDay && yHard != null) {
            tired = true; why += "Ieri hai già fatto ${yHard.dayName}: oggi carico ridotto per non stressare due giorni di fila gli stessi muscoli."
        }
        // how hard the sport was decides how much is left for today
        var noRun = false
        val ySport = yWorkouts.lastOrNull { it.kind == "SPORT" }
        if (hardDay && ySport != null) when {
            ySport.rpe >= 4 -> { tired = true; noRun = true; why += "Ieri $sport frenetico: una serie in meno, 3 ripetizioni di margine e niente corsa." }
            ySport.rpe in 1..2 -> why += "Ieri $sport tranquillo: oggi sessione piena."
        }
        if (hardDay && sportToReport(data, yDate)) why += "Ieri c'era $sport e non so com'è andato: segnalo, così regolo la sessione."
        // a missed session is not made up
        val yPlan = planFor(data, yDate)
        if (yPlan in HARD && yWorkouts.isEmpty() && data.workouts.isNotEmpty())
            why += "Ieri hai saltato ${label(yPlan, p)}: nessun problema, non si recupera accumulando volume oggi."

        var comebackDays = 0
        if (hardDay) {
            val n = recentHard(data, date)
            val last = data.workouts.filter { w -> HARD.any { it.name == w.kind } }.mapNotNull { parse(it.date) }.filter { it.isBefore(date) }.maxOrNull()
            if (n < COMEBACK_SESSIONS) {
                tired = true
                comebackDays = last?.let { ChronoUnit.DAYS.between(it, date).toInt() } ?: 0
                why += "Rientro graduale, sessione ${n + 1} di $COMEBACK_SESSIONS: una serie in meno e 3 ripetizioni di margine, poi si torna a volume pieno." +
                    if (comebackDays >= 14) " Dopo $comebackDays giorni di pausa riparti dall'80% dei tuoi obiettivi." else ""
            } else {
                val signs = overloadSigns(data, date)
                if (signs.size >= 2) { tired = true; why += "Settimana più leggera: la scorsa hai avuto ${signs.joinToString(" e ")}." }
            }
        }
        val autoShort = hardDay && !day.extraSession && load.kind in setOf(Planner.Kind.BUSY, Planner.Kind.EXAM_SOON)
        if (autoShort) why += "${load.why}: versione breve con gli esercizi principali e il core. Se hai tempo, attiva \"Ho tempo\"."
        else if (day.shortSession) why += "Versione breve: tengo gli esercizi principali e il core."
        return Context(pain, tired, day.shortSession || autoShort, day.extraSession, noRun, comebackDays, why)
    }

    /** True when sport was planned on a past day and nothing says how it went. */
    fun sportToReport(data: AppData, date: LocalDate): Boolean =
        data.profile.sport.isNotBlank() && planFor(data, date) in WITH_SPORT &&
            parse(data.planStartDate)?.isAfter(date) != true &&
            data.days[date.toString()]?.sportSkipped != true &&
            data.workouts.none { it.date == date.toString() && it.kind == "SPORT" }

    /**
     * The session for a day. [ideal] gives the plain plan, without adapting it to how the user is
     * doing (used to show the weekly volume the program aims for).
     */
    fun today(data: AppData, params: CoachParams = CoachParams(), date: LocalDate = LocalDate.now(), ideal: Boolean = false): WorkoutDay {
        val p = data.profile
        val load = Planner.load(p, date)
        var type = planFor(data, date)
        val examDay = !ideal && load.kind == Planner.Kind.EXAM_DAY && type in HARD
        if (examDay) type = DayType.MOBILITY
        val ctx = if (ideal) Context() else context(data, date, type, load)
        if (examDay) ctx.why.add(0, "${load.why}: solo mobilità, le energie servono lì.")
        val deload = !ideal && type in HARD && isDeloadWeek(data, params, date)
        val homePark = p.equipment == Equipment.HOME_PARK || p.equipment == Equipment.BODYWEIGHT
        val sport = p.sport.ifBlank { "sport" }
        val info = mutableListOf<String>()
        var light = false
        val slots: List<Slot>
        val name: String
        when (type) {
            DayType.SPORT -> { name = "${p.sport.ifBlank { "Sport" }} + mobilità"; slots = mobilityShort
                info += "Oggi l'allenamento è il $sport: segnalo quando torni. La mobilità è facoltativa." }
            DayType.SPORT_PLUS_UPPER -> if (ctx.extra) { name = "Upper light e core"; slots = upperLight; light = true
                info += "Upper light prima del $sport: ripetizioni pulite, lontano dal cedimento, così arrivi fresco."
            } else { name = "${p.sport.ifBlank { "Sport" }} + mobilità"; slots = mobilityShort
                info += "Se torni presto e hai qualche ora prima del $sport, attiva \"Ho tempo\" per aggiungere upper light e core." }
            DayType.MOBILITY -> { name = "Mobilità full body"; slots = mobilityFull }
            DayType.MOBILITY_SPORT -> { name = "Mobilità + ${p.sport.ifBlank { "sport" }}"; slots = mobilityFull
                info += "Niente lavoro pesante oggi: preserva le energie per il $sport." }
            DayType.CALISTHENICS -> { name = "Calisthenics al parco"; slots = calisthenics(date).filterNot { ctx.noRun && it.id == "run_int" }
                info += "Riscaldamento: il km a piedi fino al parco + 5' di spalle e polsi. Non arrivare al cedimento." }
            DayType.STRENGTH -> if (homePark) { name = "Forza e ipertrofia"; slots = strength(date) } else return fullBody(data, type, ctx, deload, load)
            DayType.FULL_BODY -> return fullBody(data, type, ctx, deload, load)
            DayType.ACTIVE_REST -> { name = "Camminata + mobilità"; slots = listOf(Slot("walk", 1, 0)) + mobilityFull }
            DayType.REST -> { name = "Riposo"; slots = emptyList() }
        }
        val chosen = mutableListOf<Pick>()
        for (s in slots) {
            val pick = choose(data, s, ctx.pain) ?: continue
            val i = chosen.indexOfFirst { it.exercise.id == pick.exercise.id }
            when {
                i < 0 -> chosen += pick
                // two slots climbed to the same exercise: keep the work, as more sets of it
                pick.own && chosen[i].own -> chosen[i] = chosen[i].copy(slot = chosen[i].slot.let { it.copy(sets = (it.sets + s.sets).coerceAtMost(5)) })
            }
        }
        var picks: List<Pick> = chosen
        if (ctx.short && picks.size > 4) {
            val core = picks.filter { it.slot.core }.take(1)
            picks = picks.filterNot { it.slot.core || it.exercise.intervals || it.exercise.minutes }.take(3) + core
        }
        val items = picks.map { prescribe(data, it.exercise, it.slot.sets, it.slot.rest, light || ctx.tired, deload, if (it.own) it.slot.id else "", ctx.comebackDays) }
        return WorkoutDay(name, items, deload, type, info + ctx.why, ctx.why, autoShort(ctx, data, date, load), light || ctx.tired)
    }

    private fun autoShort(ctx: Context, data: AppData, date: LocalDate, load: Planner.DayLoad) =
        ctx.short && data.days[date.toString()]?.shortSession != true && load.kind != Planner.Kind.FREE

    /** [own] = the exercise the slot is really on, not a stand-in for today. */
    private data class Pick(val slot: Slot, val exercise: Exercise, val own: Boolean)

    private fun choose(data: AppData, s: Slot, pain: Set<String>): Pick? {
        val p = data.profile
        val current = data.variants[s.id]?.takeIf { it in home } ?: s.id
        val steps = ladder(s.id)
        val below = steps.take(steps.indexOf(current).coerceAtLeast(0)).reversed()
        fun fits(e: Exercise) = has(p, e.needs) && e.id !in p.avoidExercises && e.stress.none { it in pain }
        val id = (listOf(current) + below + swaps[current].orEmpty() + swaps[s.id].orEmpty()).firstOrNull { id -> home[id]?.let(::fits) == true } ?: return null
        return Pick(s, home.getValue(id), own = id == current)
    }

    /** Kept for callers that ask for "the next workout": it is today's planned session. */
    fun nextWorkout(data: AppData, params: CoachParams = CoachParams()): WorkoutDay = today(data, params)

    private fun prescribe(data: AppData, e: Exercise, baseSets: Int, rest: Int, light: Boolean, deload: Boolean, slot: String = "", comebackDays: Int = 0): Prescription {
        val prog = data.progress[e.id] ?: ExerciseProgress()
        if (e.mobility) return Prescription(e, baseSets, e.repLow, 0.0, "—", rest)
        var sets = baseSets
        if (light) sets = (sets - 1).coerceAtLeast(1)
        if (deload) sets = (baseSets / 2.0).roundToInt().coerceAtLeast(1)
        val rir = when { deload -> "3–4"; light -> "3"; data.profile.experience == Experience.BEGINNER -> "2–3"; else -> "1–2" }
        val benchmark = prog.reps == 0 && prog.bestReps == 0 && !e.intervals
        val target = when {
            prog.reps == 0 -> e.repLow
            comebackDays >= 14 -> (prog.reps * 0.8).roundToInt().coerceAtLeast(e.repLow)
            else -> prog.reps
        }
        val weight = if (benchmark && prog.weightKg == 0.0) startWeight(data.profile, e) else prog.weightKg
        return Prescription(e, sets, target, weight, rir, rest, benchmark, slot)
    }

    private fun cap(p: Profile, e: Exercise) = if ("backpack" in e.needs) p.maxBackpackKg else 0.0

    private fun startWeight(p: Profile, e: Exercise): Double = (cap(p, e) * e.startShare).roundToInt().toDouble()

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

    /** Time a session takes, rests included. */
    fun minutes(w: WorkoutDay): Int = w.items.sumOf { pr ->
        val e = pr.exercise
        when {
            e.minutes -> e.repLow * 60
            e.intervals -> pr.sets * (pr.repsTarget + 90)
            e.mobility -> pr.sets * (if (e.seconds) pr.repsTarget else pr.repsTarget * 3) * (if (e.perSide) 2 else 1) + 15
            else -> pr.sets * ((if (e.seconds) pr.repsTarget else 40) * (if (e.perSide) 2 else 1) + pr.restSec)
        }
    } / 60

    fun weekIndex(data: AppData, date: LocalDate = LocalDate.now()): Int =
        (ChronoUnit.DAYS.between(parse(data.planStartDate) ?: date, date) / 7).toInt()

    /** Every few weeks, unless the user has barely trained lately: then there is nothing to unload. */
    fun isDeloadWeek(data: AppData, params: CoachParams = CoachParams(), date: LocalDate = LocalDate.now()): Boolean {
        val w = weekIndex(data, date)
        return w > 0 && params.deloadEveryWeeks > 0 && (w + 1) % params.deloadEveryWeeks == 0 && !comingBack(data, date)
    }

    /** Hard sets per muscle the week plan delivers (sport sessions not counted). */
    fun weeklySets(data: AppData): Map<Muscle, Int> {
        val out = mutableMapOf<Muscle, Double>()
        val monday = LocalDate.now().with(DayOfWeek.MONDAY)
        for (i in 0 until 7) {
            val w = today(data, CoachParams(), monday.plusDays(i.toLong()), ideal = true)
            w.items.filterNot { it.exercise.mobility || it.exercise.intervals }.forEach { pr ->
                pr.exercise.muscles.forEachIndexed { idx, m -> out[m] = (out[m] ?: 0.0) + if (idx == 0) pr.sets.toDouble() else pr.sets * 0.5 }
            }
        }
        return out.mapValues { it.value.roundToInt() }
    }

    /**
     * Double progression: add reps (or seconds) inside the range; at the top, add backpack load.
     * When no more load can be added, two easy sessions in a row at the top (3+ reps left in every
     * set) — or one with 4+ left — ask for a harder variant. Three misses in a row step the target
     * back a little; falling short of the range twice asks for an easier variant.
     *
     * [target] is what was prescribed (lower than the stored goal after a long break), [cap] the
     * heaviest the backpack gets, [light] a session that was made easier on purpose.
     */
    fun progress(ex: Exercise, old: ExerciseProgress, sets: List<SetLog>, rpe: Int = 0, target: Int = 0, cap: Double = 0.0,
                 harder: String? = null, easier: String? = null, light: Boolean = false): Step {
        if (sets.isEmpty() || ex.mobility) return Step(old, "")
        val minReps = sets.minOf { it.reps }
        val minRir = sets.minOf { it.rir }
        val avgRir = sets.map { it.rir }.average()
        val weight = sets.maxOf { it.weightKg }.takeIf { it > 0 } ?: old.weightKg
        val best = maxOf(old.bestReps, sets.maxOf { it.reps })
        val unit = if (ex.seconds) "s" else " rip."
        val step = when { ex.intervals && ex.repLow >= 120 -> 15; ex.seconds -> 5; else -> 1 }
        val fast = rpe in 1..2
        val atTop = minReps >= ex.repHigh
        val canLoad = ex.weighted && !(cap > 0 && weight >= cap - 0.01)
        // intervals have no reps in reserve: the session's difficulty tells
        val easy = atTop && !canLoad && rpe != 5 && if (ex.intervals) rpe in 1..3 else minRir >= 3
        val veryEasy = easy && !ex.intervals && minRir >= 4
        fun climb() = Step(ExerciseProgress(weight, ex.repHigh, 0, best), "${ex.name}: ormai troppo facile, si passa a $harder", +1)

        if (old.reps == 0 && old.bestReps == 0) {
            if (minReps < ex.repLow && easier != null) return Step(ExerciseProgress(weight, 0, 0, 0), "${ex.name}: per ora troppo dura, si parte da $easier", -1)
            if (veryEasy && harder != null) return climb()
            val start = minReps.coerceIn(ex.repLow, ex.repHigh)
            return Step(ExerciseProgress(weight, start, 0, best, if (easy && !light) 1 else 0), "${ex.name}: punto di partenza $start$unit")
        }
        val goal = if (old.reps > 0) old.reps else ex.repLow
        val asked = if (target > 0) target else goal
        // after a long break: back to the old goal as soon as the reduced one feels fine
        if (asked < goal) return if (minReps >= asked) {
            val next = if (avgRir >= 2 && rpe != 5) goal else (asked + goal) / 2
            Step(ExerciseProgress(weight, next, 0, best), "${ex.name}: ripresa ok, prossima volta $next$unit")
        } else Step(ExerciseProgress(weight, minReps.coerceIn(ex.repLow, asked), 0, best), "${ex.name}: si riparte da ${minReps.coerceIn(ex.repLow, asked)}$unit")

        return when {
            rpe == 5 && minReps >= goal -> Step(ExerciseProgress(weight, goal, 0, best), "${ex.name}: era durissima, stesso obiettivo la prossima volta")
            atTop && canLoad && avgRir >= 1 -> {
                val next = (weight + ex.incrementKg * (if (fast) 2 else 1)).let { if (cap > 0) minOf(it, cap) else it }
                val what = if ("backpack" in ex.needs) "zaino a" else "carico a"
                Step(ExerciseProgress(next, ex.repLow, 0, best), "${ex.name}: $what ${fmt(next)} kg")
            }
            atTop && !canLoad -> {
                val n = when { !easy -> 0; light -> old.easyTop; else -> old.easyTop + 1 }
                when {
                    harder != null && !light && (veryEasy || n >= 2) -> climb()
                    harder == null && easy -> Step(ExerciseProgress(weight, ex.repHigh, 0, best, n), "${ex.name}: sei al massimo, scendi in 4 secondi e fermati 1 secondo in basso")
                    n == 1 -> Step(ExerciseProgress(weight, ex.repHigh, 0, best, n), "${ex.name}: facile. Ancora una volta così e si passa a $harder")
                    else -> Step(ExerciseProgress(weight, ex.repHigh, 0, best, n), "${ex.name}: range completato, ora cerca più margine")
                }
            }
            minReps >= goal -> {
                val nextReps = (goal + step * (if (fast) 2 else 1)).coerceAtMost(ex.repHigh)
                Step(ExerciseProgress(weight, nextReps, 0, best), "${ex.name}: prossima volta $nextReps$unit")
            }
            minReps < ex.repLow && old.misses >= 1 && ex.weighted && weight > 0 -> {
                val next = ((weight * 0.9 / ex.incrementKg).roundToInt() * ex.incrementKg).coerceAtMost(weight - ex.incrementKg).coerceAtLeast(0.0)
                Step(ExerciseProgress(next, ex.repLow, 0, best), "${ex.name}: alleggerisco a ${fmt(next)} kg per ripartire meglio")
            }
            minReps < ex.repLow && old.misses >= 1 && easier != null -> Step(ExerciseProgress(weight, ex.repLow, 0, best), "${ex.name}: per ora troppo dura, si torna a $easier", -1)
            old.misses >= 2 -> {
                val next = minOf((goal * 0.9).roundToInt(), goal - step).coerceAtLeast(ex.repLow)
                Step(ExerciseProgress(weight, next, 0, best), "${ex.name}: fermo da 3 volte, scendo a $next$unit e risaliamo")
            }
            else -> Step(ExerciseProgress(weight, goal, old.misses + 1, best), "${ex.name}: stesso obiettivo la prossima volta")
        }
    }

    /** What a finished session changes: new targets, slots that moved on their ladder, messages for the user. */
    data class Outcome(val progress: Map<String, ExerciseProgress>, val variants: Map<String, String>, val messages: List<String>)

    fun applySession(data: AppData, day: WorkoutDay, sets: List<SetLog>, rpe: Int, pain: List<String>): Outcome {
        val p = data.profile
        val progress = data.progress.toMutableMap()
        val variants = data.variants.toMutableMap()
        val moved = mutableListOf<String>()
        val rest = mutableListOf<String>()
        if (!day.deload) day.items.forEach { pr ->
            val e = pr.exercise
            val done = sets.filter { it.exerciseId == e.id && it.reps > 0 }
            if (done.isEmpty() || e.mobility) return@forEach
            val up = if (pr.slot.isNotEmpty()) neighbour(p, pr.slot, e.id, +1) else null
            val down = if (pr.slot.isNotEmpty()) neighbour(p, pr.slot, e.id, -1) else null
            val step = progress(e, data.progress[e.id] ?: ExerciseProgress(), done, if (pain.isEmpty()) rpe else 5,
                pr.repsTarget, cap(p, e), up?.name, down?.name, day.light)
            progress[e.id] = step.next
            val to = when (step.move) { 1 -> up; -1 -> down; else -> null }
            if (to != null) {
                if (to.id == pr.slot) variants.remove(pr.slot) else variants[pr.slot] = to.id
                moved += step.message
            } else if (step.message.isNotBlank()) rest += step.message
        }
        return Outcome(progress, variants, moved + rest)
    }

    fun fmt(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(v)

    // ---------------------------------------------------------------- gym / dumbbell full body (rotation)

    private fun fullBody(data: AppData, type: DayType, ctx: Context, deload: Boolean, load: Planner.DayLoad): WorkoutDay {
        val p = data.profile
        val eq = if (p.equipment == Equipment.HOME_PARK) Equipment.BODYWEIGHT else p.equipment
        val split = splitFor(p.daysPerWeek)
        val done = data.workouts.count { it.kind != "SPORT" && it.kind !in setOf("MOBILITY", "ACTIVE_REST") }
        val name = split[done % split.size]
        var exs = splits.getValue(name).mapNotNull { library[it]?.get(eq) }.distinctBy { it.id }.filter { it.id !in p.avoidExercises }
        if (ctx.short && exs.size > 4) exs = (exs.take(3) + exs.filter { Muscle.CORE in it.muscles }.take(1)).distinctBy { it.id }
        val items = exs.map { ex ->
            val base = when (p.experience) {
                Experience.BEGINNER -> if (ex.compound) 3 else 2
                Experience.INTERMEDIATE -> 3
                Experience.ADVANCED -> if (ex.compound) 4 else 3
            }
            prescribe(data, ex, base, if (ex.compound) 120 else 75, ctx.tired, deload, comebackDays = ctx.comebackDays)
        }
        return WorkoutDay(name, items, deload, type, ctx.why, ctx.why, ctx.short && load.kind != Planner.Kind.FREE, ctx.tired)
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
