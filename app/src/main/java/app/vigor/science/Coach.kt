package app.vigor.science

import app.vigor.data.AppData
import app.vigor.data.Goal
import app.vigor.data.Profile
import app.vigor.data.Sex
import app.vigor.data.WeightEntry
import com.google.gson.Gson
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Numbers the coach reasons with. Defaults come from the studies in [Evidence]; a newer set can
 * arrive from the update repository (coach.json), so the coach improves without a new app version.
 */
data class CoachParams(
    val version: Int = 1,
    val kcalPerKg: Double = 7700.0,
    val maxDeficitFraction: Double = 0.25,
    val minKcalFemale: Double = 1200.0,
    val minKcalMale: Double = 1500.0,
    val gainSurplusPerWeek: Map<String, Double> = mapOf("BEGINNER" to 0.005, "INTERMEDIATE" to 0.0035, "ADVANCED" to 0.0025),
    val recompDeficitFraction: Double = 0.08,
    val proteinPerKg: Map<String, Double> = mapOf("LOSE" to 2.2, "RECOMP" to 2.2, "MAINTAIN" to 1.8, "GAIN" to 1.8),
    val fatPerKgMin: Double = 0.7,
    val fatFraction: Double = 0.28,
    val carbsMinGrams: Double = 100.0,
    val fiberPer1000: Double = 14.0,
    val waterMlPerKg: Double = 35.0,
    val trainingWaterMl: Int = 500,
    val stepsTarget: Int = 8000,
    val sleepHoursMin: Double = 7.0,
    val weeklySetsPerMuscle: Map<String, Int> = mapOf("BEGINNER" to 10, "INTERMEDIATE" to 14, "ADVANCED" to 18),
    val deloadEveryWeeks: Int = 6,
    val adaptiveMinDays: Int = 14,
    val adaptiveFullDays: Int = 28,
    val extraTips: List<RemoteTip> = emptyList()
) {
    companion object {
        fun from(json: String): CoachParams =
            if (json.isBlank()) CoachParams() else runCatching { Gson().fromJson(json, CoachParams::class.java) }.getOrNull() ?: CoachParams()
    }
}

/** A tip delivered with coach.json: shown when its simple condition holds. */
data class RemoteTip(val id: String = "", val title: String = "", val body: String = "", val source: String = "", val goal: String = "", val condition: String = "")

data class EnergyEstimate(
    val bmr: Double,
    val formulaTdee: Double,
    val observedTdee: Double?,
    val tdee: Double,
    val confidence: Double, // 0 = only formula, 1 = fully learned from the user's data
    val loggedDays: Int,
    val trendKgPerWeek: Double?
)

data class Targets(
    val kcal: Int,
    val protein: Int,
    val fat: Int,
    val carbs: Int,
    val fiber: Int,
    val waterMl: Int,
    val steps: Int,
    val sleepHours: Double,
    val proteinPerMeal: Int,
    val energy: EnergyEstimate,
    val why: List<Pair<String, String>> // explanation line + source id
)

object Coach {
    fun bmr(p: Profile): Double =
        if (p.bodyFatPct in 4.0..60.0) 370 + 21.6 * p.weightKg * (1 - p.bodyFatPct / 100)
        else 10 * p.weightKg + 6.25 * p.heightCm - 5 * p.age + if (p.sex == Sex.M) 5 else -161

    /** Weight to base protein on: for BMI > 30 use the weight at BMI 27, so targets stay realistic. */
    fun proteinReferenceKg(p: Profile): Double {
        val h = p.heightCm / 100
        val bmi = p.weightKg / (h * h)
        return if (bmi > 30) 27 * h * h else p.weightKg
    }

    /** Smoothed weight trend (exponential moving average, like a scale's "true" weight). */
    fun trend(weights: List<WeightEntry>): List<Pair<LocalDate, Double>> {
        val sorted = weights.sortedBy { it.date }
        var ema: Double? = null
        return sorted.map { w ->
            ema = ema?.let { it + 0.15 * (w.kg - it) } ?: w.kg
            LocalDate.parse(w.date) to ema!!
        }
    }

    /** Learns the user's real maintenance calories from logged intake and the weight trend. */
    fun energy(data: AppData, params: CoachParams = CoachParams()): EnergyEstimate {
        val p = data.profile
        val b = bmr(p)
        val formula = b * p.activity.pal
        val today = LocalDate.now()
        val windowStart = today.minusDays(28)
        val intakeByDay = data.food.filter { LocalDate.parse(it.date).let { d -> d.isAfter(windowStart) && d.isBefore(today) } }
            .groupBy { it.date }.mapValues { e -> e.value.sumOf { it.kcal } }
            .filterValues { it > 0.45 * formula } // a day with very little logged is probably incomplete
        val tr = trend(data.weights).filter { it.first.isAfter(windowStart.minusDays(1)) }
        var slopePerDay: Double? = null
        if (tr.size >= 4) {
            val x0 = tr.first().first
            val xs = tr.map { ChronoUnit.DAYS.between(x0, it.first).toDouble() }
            val ys = tr.map { it.second }
            val mx = xs.average(); val my = ys.average()
            val den = xs.sumOf { (it - mx) * (it - mx) }
            if (den > 0 && xs.last() - xs.first() >= 10) slopePerDay = xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) } / den
        }
        val logged = intakeByDay.size
        var observed: Double? = null
        var confidence = 0.0
        if (slopePerDay != null && logged >= params.adaptiveMinDays) {
            observed = intakeByDay.values.average() - slopePerDay * params.kcalPerKg
            confidence = ((logged - params.adaptiveMinDays + 7).toDouble() / (params.adaptiveFullDays - params.adaptiveMinDays + 7)).coerceIn(0.3, 1.0)
        }
        val tdee = observed?.let { o ->
            val clamped = o.coerceIn(0.7 * formula, 1.4 * formula)
            (1 - confidence) * formula + confidence * clamped
        } ?: formula
        return EnergyEstimate(b, formula, observed, tdee, confidence, logged, slopePerDay?.times(7))
    }

    fun targets(data: AppData, params: CoachParams = CoachParams()): Targets {
        val p = data.profile
        val e = energy(data, params)
        val why = mutableListOf<Pair<String, String>>()
        why += "Metabolismo basale stimato: ${e.bmr.roundToInt()} kcal" to (if (p.bodyFatPct > 0) "katch" else "mifflin")
        why += "Con il tuo livello di attività (${p.activity.label}) consumi circa ${e.formulaTdee.roundToInt()} kcal" to "pal"
        if (e.observedTdee != null) {
            why += "Dai tuoi ${e.loggedDays} giorni registrati il tuo mantenimento reale è ~${e.observedTdee.roundToInt()} kcal: lo uso al ${(e.confidence * 100).roundToInt()}%" to "adaptive"
        }
        val floor = if (p.sex == Sex.F) params.minKcalFemale else params.minKcalMale
        val kcal = when (p.goal) {
            Goal.LOSE -> {
                val deficit = p.weeklyRate * p.weightKg * params.kcalPerKg / 7
                val capped = min(deficit, params.maxDeficitFraction * e.tdee)
                why += "Per perdere ${"%.1f".format(p.weeklyRate * 100)}% del peso a settimana serve un deficit di ~${capped.roundToInt()} kcal/giorno" to "rate_loss"
                max(e.tdee - capped, max(floor, e.bmr * 0.95))
            }
            Goal.RECOMP -> {
                why += "Ricomposizione: deficit leggero (${(params.recompDeficitFraction * 100).roundToInt()}%) con proteine alte e allenamento di forza" to "protein_cut"
                e.tdee * (1 - params.recompDeficitFraction)
            }
            Goal.MAINTAIN -> e.tdee
            Goal.GAIN -> {
                val rate = params.gainSurplusPerWeek[p.experience.name] ?: 0.0035
                val surplus = rate * p.weightKg * params.kcalPerKg / 7
                why += "Per crescere: surplus di ~${surplus.roundToInt()} kcal (+${"%.2f".format(rate * 100)}% peso/settimana)" to "rate_gain"
                e.tdee + surplus
            }
        }
        val refKg = proteinReferenceKg(p)
        val gPerKg = params.proteinPerKg[p.goal.name] ?: 1.8
        val protein = gPerKg * refKg
        why += "Proteine: ${"%.1f".format(gPerKg)} g per kg ${if (refKg < p.weightKg) "(su peso di riferimento ${refKg.roundToInt()} kg)" else ""}" to
            (if (p.goal == Goal.LOSE || p.goal == Goal.RECOMP) "protein_cut" else "protein")
        val fat = max(params.fatPerKgMin * p.weightKg, params.fatFraction * kcal / 9)
        var carbs = (kcal - protein * 4 - fat * 9) / 4
        var fatFinal = fat
        if (carbs < params.carbsMinGrams) { // keep some carbs for training: take it from fat, never below 20% of kcal
            val need = (params.carbsMinGrams - carbs) * 4
            fatFinal = max(0.2 * kcal / 9, fat - need / 9)
            carbs = (kcal - protein * 4 - fatFinal * 9) / 4
        }
        why += "Grassi almeno al 20–30% delle calorie, il resto in carboidrati per allenarti bene" to "fat"
        val trainingToday = Training.isTrainingDay(data, LocalDate.now())
        val water = (params.waterMlPerKg * p.weightKg).roundToInt() + if (trainingToday) params.trainingWaterMl else 0
        return Targets(
            kcal = (kcal / 10).roundToInt() * 10,
            protein = protein.roundToInt(),
            fat = fatFinal.roundToInt(),
            carbs = max(0.0, carbs).roundToInt(),
            fiber = (params.fiberPer1000 * kcal / 1000).roundToInt(),
            waterMl = (water / 250.0).roundToInt() * 250,
            steps = if (p.age >= 60) min(params.stepsTarget, 7000) else params.stepsTarget,
            sleepHours = params.sleepHoursMin,
            proteinPerMeal = (0.4 * refKg).roundToInt(),
            energy = e,
            why = why
        )
    }

    /** Estimated weeks to reach the target weight at the chosen rate. */
    fun weeksToGoal(p: Profile): Int? {
        val diff = p.targetWeightKg - p.weightKg
        if (kotlin.math.abs(diff) < 0.3 || p.weeklyRate <= 0) return null
        if (p.goal == Goal.LOSE && diff > 0) return null
        if (p.goal == Goal.GAIN && diff < 0) return null
        return (kotlin.math.abs(diff) / (p.weeklyRate * p.weightKg)).roundToInt().coerceAtLeast(1)
    }
}
