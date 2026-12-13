package app.vigor.ui

import app.vigor.data.AppData
import app.vigor.science.Coach
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Turns the diary into series for the charts. */
object ChartData {
    private val dm = DateTimeFormatter.ofPattern("d/M")

    fun dayLetter(d: LocalDate) = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ITALIAN).take(3).replaceFirstChar { it.uppercase() }

    fun kcalLastDays(data: AppData, days: Int = 7): Pair<List<String>, List<Double>> {
        val today = LocalDate.now()
        val ds = (days - 1 downTo 0).map { today.minusDays(it.toLong()) }
        val byDay = data.food.groupBy { it.date }
        return ds.map { if (it == today) "Oggi" else dayLetter(it) } to ds.map { d -> byDay[d.toString()]?.sumOf { it.kcal } ?: 0.0 }
    }

    data class WeightSeries(val labels: List<String>, val trend: List<Double>, val raw: List<Double>)

    fun weight(data: AppData, days: Int): WeightSeries? {
        val from = LocalDate.now().minusDays(days.toLong())
        val tr = Coach.trend(data.weights)
        val raw = data.weights.sortedBy { it.date }
        val idx = raw.indices.filter { LocalDate.parse(raw[it].date).isAfter(from) }
        if (idx.size < 2) return null
        return WeightSeries(idx.map { LocalDate.parse(raw[it].date).format(dm) }, idx.map { tr[it].second }, idx.map { raw[it].kg })
    }

    /** 0..4 per day: food logged, trained, quests done, moved/hydrated. Oldest first, ends today. */
    fun activityLevels(data: AppData, days: Int): List<Int> {
        val today = LocalDate.now()
        val food = data.food.groupBy { it.date }
        val trained = data.workouts.map { it.date }.toSet()
        return (days - 1 downTo 0).map { back ->
            val d = today.minusDays(back.toLong()).toString()
            val day = data.days[d]
            var lv = 0
            if ((food[d]?.size ?: 0) >= 2) lv++
            if (d in trained) lv++
            if ((day?.questsClaimed?.size ?: 0) >= 3) lv++
            if ((day?.steps ?: 0) >= 7000 || (day?.waterMl ?: 0) >= 2000 || (day?.activeMinutes ?: 0) >= 20) lv++
            lv
        }
    }

    fun workoutVolume(data: AppData, last: Int = 10): Pair<List<String>, List<Double>> {
        val w = data.workouts.takeLast(last)
        return w.map { LocalDate.parse(it.date).format(dm) } to w.map { s -> s.sets.size.toDouble() }
    }

    fun weightSpark(data: AppData): List<Double> = Coach.trend(data.weights).takeLast(14).map { it.second }
}
