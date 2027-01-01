package app.vigor.data

import java.time.LocalDate

// Every class has defaults on every field: Gson then uses the no-arg constructor, so data saved
// by an older version (missing new fields) still loads with sensible values.

enum class Sex(val label: String) { M("Uomo"), F("Donna") }

enum class Goal(val label: String, val blurb: String) {
    LOSE("Perdere grasso", "Deficit moderato, proteine alte, forza mantenuta"),
    RECOMP("Ricomposizione", "Leggero deficit: meno grasso e più muscolo insieme"),
    MAINTAIN("Mantenimento", "Stesso peso, più forma e salute"),
    GAIN("Massa muscolare", "Surplus piccolo e controllato, per crescere senza ingrassare troppo")
}

/** Physical activity level outside planned workouts (FAO/WHO/UNU PAL ranges). */
enum class Activity(val pal: Double, val label: String, val blurb: String) {
    SEDENTARY(1.2, "Sedentario", "Lavoro alla scrivania, < 5.000 passi"),
    LIGHT(1.375, "Leggero", "In piedi a tratti, 5–7.500 passi"),
    MODERATE(1.55, "Moderato", "Spesso in movimento, 7.500–10.000 passi"),
    HIGH(1.725, "Alto", "Lavoro fisico o > 12.000 passi"),
    VERY_HIGH(1.9, "Molto alto", "Lavoro pesante + sport quotidiano")
}

enum class Experience(val label: String, val blurb: String) {
    BEGINNER("Principiante", "Meno di 1 anno di allenamento costante"),
    INTERMEDIATE("Intermedio", "1–3 anni, conosci gli esercizi base"),
    ADVANCED("Avanzato", "Più di 3 anni, progressi ormai lenti")
}

enum class Equipment(val label: String) {
    BODYWEIGHT("Corpo libero"), HOME_PARK("Casa + parco"), DUMBBELLS("Manubri"), GYM("Palestra")
}

data class Profile(
    val name: String = "",
    val sex: Sex = Sex.M,
    val birthYear: Int = 2000,
    val heightCm: Double = 175.0,
    val weightKg: Double = 75.0,
    val targetWeightKg: Double = 72.0,
    val bodyFatPct: Double = 0.0, // 0 = unknown
    val activity: Activity = Activity.LIGHT,
    val goal: Goal = Goal.LOSE,
    val experience: Experience = Experience.BEGINNER,
    val equipment: Equipment = Equipment.BODYWEIGHT,
    val daysPerWeek: Int = 3,
    /** Weekly rate of change as a fraction of body weight (0.005 = 0.5 %/week). */
    val weeklyRate: Double = 0.005,
    val fastingHours: Int = 0, // 0 = no time-restricted eating
    val onboarded: Boolean = false,
    /** Sport practised besides lifting (e.g. "Judo"); its sessions count as real training load. */
    val sport: String = "",
    /** Monday..Sunday, names of Training.DayType; empty = built from daysPerWeek and sport. */
    val weekPlan: List<String> = emptyList(),
    /** Extra kit: backpack (loadable), gripper, bar (pull-up bar), dips (parallel bars). */
    val gear: List<String> = listOf("backpack", "bar", "dips"),
    /** Free text the AI coach always reads: timetable, preferences, injuries, exercises to avoid. */
    val coachNotes: String = "",
    val avoidExercises: List<String> = emptyList(),
    /** Heaviest the backpack can get (0 = not set). Past it the coach moves to a harder variant. */
    val maxBackpackKg: Double = 0.0,
    /** Weekly timetable (lectures, work). Switched off as a whole between terms. */
    val commitments: List<Commitment> = emptyList(),
    val commitmentsActive: Boolean = true,
    val exams: List<Exam> = emptyList()
) {
    val age: Int get() = (LocalDate.now().year - birthYear).coerceIn(14, 99)
}

/** A fixed weekly commitment, travel included. Day: Monday = 0. Times are minutes from midnight. */
data class Commitment(val day: Int = 0, val startMin: Int = 9 * 60, val endMin: Int = 17 * 60, val label: String = "Università")

data class Exam(val date: String = today(), val name: String = "Esame")

data class FoodEntry(
    val id: Long = System.nanoTime(),
    val date: String = today(),
    val meal: Int = 0, // 0 colazione, 1 pranzo, 2 cena, 3 spuntini
    val name: String = "",
    val grams: Double = 100.0,
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0,
    val fiber: Double = 0.0,
    val source: String = "db" // db, web, ai, manual
)

data class WeightEntry(val date: String = today(), val kg: Double = 0.0)

data class SetLog(val exerciseId: String = "", val reps: Int = 0, val weightKg: Double = 0.0, val rir: Int = 2)

data class WorkoutSession(
    val id: Long = System.currentTimeMillis(),
    val date: String = today(),
    val dayName: String = "",
    val sets: List<SetLog> = emptyList(),
    val minutes: Int = 0,
    val xp: Int = 0,
    val kind: String = "",              // Training.DayType name, "SPORT" for a logged sport session
    val rpe: Int = 0,                   // 1 very easy … 5 very hard (session difficulty)
    val pain: List<String> = emptyList(),
    val note: String = ""
)

/** Where an exercise stands in its double progression. */
data class ExerciseProgress(
    val weightKg: Double = 0.0, val reps: Int = 0, val misses: Int = 0, val bestReps: Int = 0,
    /** Sessions in a row at the top of the range with plenty left: two of them earn a harder variant. */
    val easyTop: Int = 0
)

data class DayState(
    val waterMl: Int = 0,
    val steps: Int = 0,
    val sleepHours: Double = 0.0,
    val questsClaimed: List<String> = emptyList(),
    val cameraReps: Int = 0,
    val cardioMinutes: Int = 0,
    // from the Galaxy Watch via Samsung Health → Health Connect
    val watchExerciseMin: Int = 0,
    val exercises: List<String> = emptyList(),
    val restingHr: Int = 0,
    val activeKcal: Int = 0,
    val sleepFromWatch: Boolean = false,
    // how today should be trained (set from the Train screen)
    val shortSession: Boolean = false,
    val feelTired: Boolean = false,
    val extraSession: Boolean = false,
    val pain: List<String> = emptyList(),
    /** The planned sport session did not happen (so the coach stops asking about it). */
    val sportSkipped: Boolean = false
) {
    /** Active minutes: manual cardio or watch workouts, whichever is higher (no double counting). */
    val activeMinutes: Int get() = maxOf(cardioMinutes, watchExerciseMin)
}

data class FastState(val startMillis: Long = 0L, val targetHours: Int = 16, val history: List<Long> = emptyList())

data class RpgState(
    val xp: Int = 0,
    val strength: Int = 1,
    val endurance: Int = 1,
    val discipline: Int = 1,
    val vitality: Int = 1,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val lastActiveDate: String = "",
    val petXp: Int = 0,
    val titles: List<String> = emptyList(),
    val chests: Int = 0,
    val weeklyRaidClaimed: String = "" // ISO week id
)

data class ChatMsg(val fromUser: Boolean = true, val text: String = "")

data class Settings(
    val apiKey: String = "",
    val aiModel: String = "claude-opus-5-5",
    val lastUpdateCheck: Long = 0L,
    val availableUpdate: String = "",
    val coachParamsJson: String = "",
    val coachParamsVersion: Int = 0,
    val stepBaseline: Long = -1L,
    val stepBaselineDate: String = "",
    val lastStepReading: Long = -1L,
    val lastHealthSync: Long = 0L,
    // daily coach: morning message and Sunday report
    val coachOn: Boolean = true,
    val coachMinute: Int = 8 * 60, // minutes from midnight
    val lastMorning: String = "",
    val lastWeekly: String = ""
)

data class AppData(
    val profile: Profile = Profile(),
    val food: List<FoodEntry> = emptyList(),
    val weights: List<WeightEntry> = emptyList(),
    val workouts: List<WorkoutSession> = emptyList(),
    val progress: Map<String, ExerciseProgress> = emptyMap(),
    val days: Map<String, DayState> = emptyMap(),
    val fast: FastState = FastState(),
    val rpg: RpgState = RpgState(),
    val chat: List<ChatMsg> = emptyList(),
    val settings: Settings = Settings(),
    val planStartDate: String = today(),
    /** Exercise currently done in place of a program slot, once the coach has moved it up or down. */
    val variants: Map<String, String> = emptyMap(),
    /** One-off changes to the week plan: date -> Training.DayType name. */
    val overrides: Map<String, String> = emptyMap()
) {
    fun day(date: String = today()) = days[date] ?: DayState()
    fun foodOn(date: String) = food.filter { it.date == date }
}

fun today(): String = LocalDate.now().toString()
