package app.vigor

import app.vigor.data.AppData
import app.vigor.data.Backup
import app.vigor.data.Commitment
import app.vigor.data.DayState
import app.vigor.data.Equipment
import app.vigor.data.Exam
import app.vigor.data.Experience
import app.vigor.data.ExerciseProgress
import app.vigor.data.Profile
import app.vigor.data.SetLog
import app.vigor.data.Settings
import app.vigor.data.WorkoutSession
import app.vigor.science.DailyCoach
import app.vigor.science.Planner
import app.vigor.science.Training
import app.vigor.science.Training.DayType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate

/** Made-up profile: sport Mon/Wed/Fri, park on Thursday, strength on Saturday. */
class CoachRulesTest {
    private val sat = LocalDate.parse("2027-03-06")
    private val thu = LocalDate.parse("2027-03-04")
    private val wed = LocalDate.parse("2027-03-03")
    private val profile = Profile(
        onboarded = true, sport = "Judo", equipment = Equipment.HOME_PARK, experience = Experience.INTERMEDIATE,
        gear = listOf("backpack", "gripper", "bar", "dips"), maxBackpackKg = 10.0
    )

    private fun hard(date: LocalDate, type: DayType = DayType.STRENGTH, rpe: Int = 3, sets: List<SetLog> = listOf(SetLog("ytw", 10, 0.0, 2))) =
        WorkoutSession(date = date.toString(), dayName = type.label, sets = sets, minutes = 50, xp = 0, kind = type.name, rpe = rpe)
    private fun sport(date: LocalDate, rpe: Int) =
        WorkoutSession(date = date.toString(), dayName = "Judo", sets = emptyList(), minutes = 120, xp = 0, kind = "SPORT", rpe = rpe)

    /** Regular training: Thursday and Saturday for four weeks before [until]. */
    private fun regular(until: LocalDate): List<WorkoutSession> = (1L..28L).map { until.minusDays(it) }.reversed()
        .filter { it.dayOfWeek.value in setOf(4, 6) }.map { hard(it, if (it.dayOfWeek.value == 4) DayType.CALISTHENICS else DayType.STRENGTH) }
    private fun data(workouts: List<WorkoutSession>, p: Profile = profile) =
        AppData(profile = p, workouts = workouts, planStartDate = "2027-02-22")

    private fun setsOf(id: String, n: Int, reps: Int, kg: Double, rir: Int) = List(n) { SetLog(id, reps, kg, rir) }

    // ---- ladder

    /** Does the day's prescription of one exercise with the given result. */
    private fun run(d: AppData, slot: String, reps: Int, rir: Int, date: LocalDate): Training.Outcome {
        val w = Training.today(d, date = date).copy(deload = false, light = false)
        val pr = w.items.first { it.slot == slot }
        return Training.applySession(d, w, setsOf(pr.exercise.id, pr.sets, reps, pr.weightKg, rir), 3, emptyList())
    }

    @Test fun climbsOnlyAfterTwoEasySessionsInARow() {
        val slot = Training.today(data(regular(sat)), date = sat).items.first { Training.ladder(it.slot).size > 2 && !it.exercise.weighted && !it.exercise.intervals }
        val top = slot.exercise.repHigh
        var d = data(regular(sat)).let { it.copy(progress = mapOf(slot.exercise.id to ExerciseProgress(0.0, top, 0, top))) }
        val one = run(d, slot.slot, top, 4, sat)
        assertTrue("one easy session must not change the variant", one.variants.isEmpty())
        assertEquals(1, one.progress.getValue(slot.exercise.id).easyTop)
        // an ordinary session in between resets the count
        val normal = run(d.copy(progress = one.progress), slot.slot, top, 1, sat)
        assertEquals(0, normal.progress.getValue(slot.exercise.id).easyTop)
        d = d.copy(progress = one.progress)
        val two = run(d, slot.slot, top, 3, sat)
        assertEquals(Training.neighbour(profile, slot.slot, slot.exercise.id, 1)!!.id, two.variants[slot.slot])
        // and the new variant is what gets prescribed next
        val next = Training.today(d.copy(progress = two.progress, variants = two.variants), date = sat).items
        assertTrue(next.any { it.exercise.id == two.variants[slot.slot] })
    }

    @Test fun backpackNeverGoesPastItsMaximum() {
        val e = Training.exercise("bp_rdl")!!
        val sets = setsOf(e.id, 3, e.repHigh, 9.0, 2)
        val s = Training.progress(e, ExerciseProgress(9.0, e.repHigh, 0, e.repHigh), sets, 1, cap = 10.0)
        assertEquals(10.0, s.next.weightKg, 0.001)
        val full = Training.progress(e, s.next.copy(reps = e.repHigh), setsOf(e.id, 3, e.repHigh, 10.0, 2), 3, cap = 10.0, harder = "X")
        assertEquals(10.0, full.next.weightKg, 0.001)
        assertEquals(0, full.move)
    }

    @Test fun goesBackDownWhenOutOfReachTwice() {
        val e = Training.exercise("archer_pu")!!
        val few = setsOf(e.id, 3, e.repLow - 2, 0.0, 0)
        val a = Training.progress(e, ExerciseProgress(0.0, e.repLow, 0, e.repLow), few, 4, easier = "Y")
        assertEquals(0, a.move)
        assertEquals(-1, Training.progress(e, a.next, few, 4, easier = "Y").move)
    }

    @Test fun painHoldsTheGoal() {
        val d = data(regular(sat))
        val w = Training.today(d, date = sat)
        val pr = w.items.first { !it.exercise.weighted }
        val goal = pr.exercise.repLow + 2
        val out = Training.applySession(d.copy(progress = mapOf(pr.exercise.id to ExerciseProgress(0.0, goal, 0, goal))),
            w.copy(items = listOf(pr.copy(repsTarget = goal)), light = false), setsOf(pr.exercise.id, 3, goal, 0.0, 2), 1, listOf("polsi"))
        assertEquals(goal, out.progress.getValue(pr.exercise.id).reps)
    }

    @Test fun everyLadderStepExists() {
        Training.home.keys.forEach { slot -> Training.ladder(slot).forEach { assertNotNull("$slot -> $it", Training.exercise(it)) } }
    }

    // ---- sport

    @Test fun franticSportMakesTheNextDayLighter() {
        val base = data(regular(thu))
        val calm = Training.today(base.copy(workouts = base.workouts + sport(wed, 1)), date = thu)
        val wild = Training.today(base.copy(workouts = base.workouts + sport(wed, 5)), date = thu)
        assertFalse(calm.light); assertTrue(wild.light)
        assertTrue(calm.items.any { it.exercise.intervals }); assertFalse(wild.items.any { it.exercise.intervals })
        assertTrue(wild.items.sumOf { it.sets } < calm.items.sumOf { it.sets })
    }

    @Test fun asksAboutSportOnlyWhenUnknown() {
        val d = data(regular(thu))
        assertTrue(Training.sportToReport(d, wed))
        assertFalse(Training.sportToReport(d.copy(workouts = d.workouts + sport(wed, 3)), wed))
        assertFalse(Training.sportToReport(d.copy(days = mapOf(wed.toString() to DayState(sportSkipped = true))), wed))
        assertFalse("before the plan started", Training.sportToReport(d, LocalDate.parse("2027-02-17")))
    }

    // ---- coming back

    @Test fun firstThreeSessionsAreLight() {
        assertTrue(Training.today(data(emptyList()), date = sat).light)
        assertFalse(Training.today(data(regular(sat)), date = sat).light)
    }

    @Test fun fifteenDayBreakRestartsEveryExerciseAt80Percent() {
        val old = regular(thu.minusDays(14))
        val goal = 20
        val prog = Training.home.keys.associateWith { ExerciseProgress(0.0, goal, 0, goal) }
        val d = data(old).copy(progress = prog)
        val first = Training.today(d, date = thu)
        assertTrue(first.light)
        val pr = first.items.first { it.exercise.id == "pushup" || it.exercise.id == "diamond_pu" }
        assertEquals(maxOf(16, pr.exercise.repLow), pr.repsTarget)
        // second session of the comeback: other exercises restart too, those already done do not
        val w = d.workouts + hard(thu, DayType.CALISTHENICS, sets = listOf(SetLog("hollow", 20, 0.0, 3), SetLog("side_plank", 20, 0.0, 3)))
        val second = Training.today(d.copy(workouts = w), date = sat)
        assertTrue(second.light)
        assertEquals(goal, second.items.first { it.exercise.id == "hollow" || it.exercise.id == "side_plank" }.repsTarget)
        val rdl = second.items.first { it.exercise.id == "bp_rdl" || it.exercise.id == "sl_rdl" }
        assertEquals(16, rdl.repsTarget)
    }

    @Test fun nineDaysOffIsNotABreak() {
        val d = data(regular(sat).filter { it.date < sat.minusDays(8).toString() })
        assertFalse(Training.comingBack(d, sat))
    }

    // ---- timetable and exams

    @Test fun fullDayShortensTheSession() {
        val p = profile.copy(commitments = listOf(Commitment(3, 8 * 60, 18 * 60 + 30)))
        val d = data(regular(thu), p)
        assertTrue(Training.today(d, date = thu).autoShort)
        assertTrue(Training.today(d, date = thu).items.size <= 4)
        assertFalse(Training.today(d.copy(days = mapOf(thu.toString() to DayState(extraSession = true))), date = thu).autoShort)
        assertFalse(Training.today(d.copy(profile = p.copy(commitmentsActive = false)), date = thu).autoShort)
    }

    @Test fun examDayIsMobilityOnly() {
        val d = data(regular(sat), profile.copy(exams = listOf(Exam(sat.toString(), "Esame"))))
        assertEquals(DayType.MOBILITY, Training.today(d, date = sat).type)
        assertTrue(Training.today(d.copy(profile = profile.copy(exams = listOf(Exam(sat.plusDays(2).toString(), "Esame")))), date = sat).autoShort)
    }

    @Test fun movingASessionSwapsTheTwoDays() {
        val p = profile.copy(sport = "", daysPerWeek = 3, weekPlan = listOf("STRENGTH", "MOBILITY", "REST", "REST", "CALISTHENICS", "REST", "REST"),
            commitments = listOf(Commitment(0, 8 * 60, 19 * 60)))
        val monday = LocalDate.parse("2027-03-01")
        val d = data(emptyList(), p)
        val m = Planner.suggestions(d, monday).first()
        assertEquals(monday, m.from)
        val after = Planner.apply(d, m)
        assertEquals(DayType.STRENGTH, Training.planFor(after, m.to))
        assertFalse(Training.planFor(after, monday) in Training.HARD)
        assertTrue(Planner.suggestions(after, monday).none { it.from == monday })
        val hardDays = (0L..7L).map { monday.plusDays(it) }.filter { Training.planFor(after, it) in Training.HARD }
        assertTrue("no two hard days in a row: $hardDays", hardDays.zipWithNext().none { (a, b) -> a.plusDays(1) == b })
    }

    // ---- what the coach says, for every day of eight weeks

    @Test fun alwaysHasSomethingSensibleToSay() {
        for (i in 0L..56L) {
            val day = LocalDate.parse("2027-01-01").plusDays(i)
            val d = data(regular(day)).copy(planStartDate = "2027-01-01")
            val b = DailyCoach.morning(d, date = day)
            assertTrue(b.title.startsWith("Oggi: ") && b.lines.isNotEmpty())
            val w = Training.today(d, date = day)
            assertEquals("no exercise twice", w.items.size, w.items.map { it.exercise.id }.distinct().size)
            assertTrue(w.items.all { it.sets in 1..5 })
            val r = DailyCoach.weekly(d, day = day)
            assertTrue(r.title.isNotBlank() && r.facts.isNotEmpty())
        }
    }

    @Test fun missingDataIsCalledMissing() {
        val facts = DailyCoach.weekly(data(emptyList()), day = sat).facts.toMap()
        assertEquals("non registrato", facts["Sonno"]); assertEquals("nessun pasto registrato", facts["Proteine"]); assertEquals("non misurato", facts["Peso"])
    }

    // ---- notification times

    @Test fun remindersFireOnceAndInTheirWindow() {
        val s = Settings(coachMinute = 8 * 60)
        fun at(t: String) = java.time.LocalDateTime.parse(t)
        assertEquals(emptyList<Reminders.Kind>(), Reminders.due(s, at("2027-03-04T07:59")))
        assertEquals(listOf(Reminders.Kind.MORNING), Reminders.due(s, at("2027-03-04T08:00")))
        assertEquals(emptyList<Reminders.Kind>(), Reminders.due(s.copy(lastMorning = "2027-03-04"), at("2027-03-04T08:01")))
        assertEquals("too late to be a morning message", emptyList<Reminders.Kind>(), Reminders.due(s, at("2027-03-04T15:00")))
        assertEquals(listOf(Reminders.Kind.WEEKLY), Reminders.due(s, at("2027-03-07T20:05")))
        assertEquals(emptyList<Reminders.Kind>(), Reminders.due(s.copy(coachOn = false), at("2027-03-04T08:00")))
        assertEquals(at("2027-03-04T08:00"), Reminders.next(s, at("2027-03-04T07:00")))
        assertEquals(at("2027-03-05T08:00"), Reminders.next(s.copy(lastMorning = "2027-03-04"), at("2027-03-04T08:00")))
        assertEquals(at("2027-03-07T20:00"), Reminders.next(s.copy(lastMorning = "2027-03-07"), at("2027-03-07T09:00")))
        assertNull(Reminders.next(s.copy(coachOn = false), at("2027-03-04T07:00")))
    }

    // ---- backup

    @Test fun backupRoundTripWithoutTheKey() {
        val d = data(regular(sat)).copy(settings = Settings(apiKey = "secret"), variants = mapOf("pushup" to "decline_pu"))
        val text = Backup.export(d)
        assertFalse("secret" in text)
        val back = Backup.parse(text)
        assertEquals(d.workouts, back.workouts); assertEquals(d.variants, back.variants); assertEquals(d.profile, back.profile)
        assertEquals("phone", Backup.merge(back, AppData(settings = Settings(apiKey = "phone"))).settings.apiKey)
    }

    @Test fun badFilesAreRefused() {
        val good = Backup.export(data(regular(sat)))
        listOf("", "ciao", "[]", "{}", """{"app":"vigor","format":"x","data":{}}""", """{"app":"vigor","format":1,"data":{}}""",
            good.replace("\"format\":1", "\"format\":99"), good.take(good.length / 2)).forEach { bad ->
            try { Backup.parse(bad); fail("accepted: ${bad.take(60)}") } catch (_: Backup.BadBackup) { }
        }
    }
}
