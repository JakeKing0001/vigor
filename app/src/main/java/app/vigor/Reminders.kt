package app.vigor

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.vigor.data.Settings
import app.vigor.data.Store
import app.vigor.science.CoachParams
import app.vigor.science.DailyCoach
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * The coach speaks first: what to do today, every morning, and how the week went on Sunday evening.
 * One inexact alarm at a time, which needs no special permission and also rings while the phone sleeps.
 */
object Reminders {
    enum class Kind(val tab: Int) { MORNING(2), WEEKLY(3) }

    private const val WEEKLY_MINUTE = 20 * 60
    /** A message that could not go out on time (phone off) is still worth sending for this long. */
    private const val LATE_MINUTES = 4 * 60L
    const val EXTRA_TAB = "tab"

    /** When each message belongs on a given day, if it is still to be sent. */
    private fun slots(s: Settings, day: LocalDate): List<Pair<Kind, LocalDateTime>> = if (!s.coachOn) emptyList() else buildList {
        if (s.lastMorning != day.toString()) add(Kind.MORNING to day.atTime(time(s.coachMinute)))
        if (day.dayOfWeek == DayOfWeek.SUNDAY && s.lastWeekly != day.toString()) add(Kind.WEEKLY to day.atTime(time(WEEKLY_MINUTE)))
    }

    private fun time(minute: Int): LocalTime = LocalTime.of(minute.coerceIn(0, 1439) / 60, minute.coerceIn(0, 1439) % 60)

    fun due(s: Settings, now: LocalDateTime): List<Kind> =
        slots(s, now.toLocalDate()).filter { (_, at) -> !now.isBefore(at) && now.isBefore(at.plusMinutes(LATE_MINUTES)) }.map { it.first }

    fun next(s: Settings, now: LocalDateTime): LocalDateTime? =
        (0L..1L).flatMap { slots(s, now.toLocalDate().plusDays(it)) }.map { it.second }.filter { it.isAfter(now) }.minOrNull()

    fun schedule(context: Context, store: Store = Store.get(context)) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(context, 10, Intent(context, CoachReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val at = if (store.current.profile.onboarded) next(store.current.settings, LocalDateTime.now()) else null
        if (at == null) alarms.cancel(pi)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi)
    }

    /** Sends what is due, then sets the next alarm. */
    fun tick(context: Context) {
        val store = Store.get(context)
        if (store.current.profile.onboarded) due(store.current.settings, LocalDateTime.now()).forEach { send(context, store, it) }
        schedule(context, store)
    }

    private fun send(context: Context, store: Store, kind: Kind) {
        val data = store.current
        val params = CoachParams.from(data.settings.coachParamsJson)
        val day = LocalDate.now().toString()
        when (kind) {
            Kind.MORNING -> {
                val b = DailyCoach.morning(data, params)
                Sync.notify(context, 10, b.title, b.lines.joinToString("\n"), Sync.CHANNEL_COACH, kind.tab)
                store.updateSettings { it.copy(lastMorning = day) }
            }
            Kind.WEEKLY -> {
                val r = DailyCoach.weekly(data, params)
                val text = (r.facts.take(3).map { "${it.first}: ${it.second}" } + r.wins.take(2) + r.next.take(2)).joinToString("\n")
                Sync.notify(context, 11, "La tua settimana: ${r.title.replaceFirstChar { it.lowercase() }}", text, Sync.CHANNEL_COACH, kind.tab)
                store.updateSettings { it.copy(lastWeekly = day) }
            }
        }
    }

    /** The app is open, so today's message is already on screen: do not send it again. */
    fun seen(context: Context) {
        val store = Store.get(context)
        val due = due(store.current.settings, LocalDateTime.now())
        val day = LocalDate.now().toString()
        if (Kind.MORNING in due) store.updateSettings { it.copy(lastMorning = day) }
        if (Kind.WEEKLY in due) store.updateSettings { it.copy(lastWeekly = day) }
        schedule(context, store)
    }
}

/** Alarm, phone restart, app update and clock changes all end here. */
class CoachReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runCatching { Reminders.tick(context.applicationContext) }
    }
}
