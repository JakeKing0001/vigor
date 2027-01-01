package app.vigor

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.vigor.data.AppData
import app.vigor.data.ChatMsg
import app.vigor.data.FoodEntry
import app.vigor.data.Profile
import app.vigor.data.SetLog
import app.vigor.data.Steps
import app.vigor.data.Store
import app.vigor.data.WeightEntry
import app.vigor.data.WorkoutSession
import app.vigor.data.today
import app.vigor.game.Companion
import app.vigor.game.Rpg
import app.vigor.game.Stat
import app.vigor.science.AiCoach
import app.vigor.science.AiException
import app.vigor.science.CoachParams
import app.vigor.science.Coach
import app.vigor.science.Targets
import app.vigor.science.Training
import app.vigor.science.WorkoutDay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** A short celebration or message shown over the UI (level up, rewards, errors). */
data class Toast(val title: String, val body: String = "", val big: Boolean = false, val id: Long = System.nanoTime())

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val store = Store.get(app)
    val data: StateFlow<AppData> = store.data

    val params: StateFlow<CoachParams> = data.map { CoachParams.from(it.settings.coachParamsJson) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, CoachParams.from(store.current.settings.coachParamsJson))

    val toast = MutableStateFlow<Toast?>(null)
    val aiBusy = MutableStateFlow(false)
    val requestedTab = MutableStateFlow<Int?>(null)
    val updateProgress = MutableStateFlow<Float?>(null)

    fun targets(d: AppData = data.value): Targets = Coach.targets(d, params.value)

    fun refreshOnOpen() {
        Reminders.seen(getApplication())
        viewModelScope.launch {
            runCatching { Steps.readOnce(getApplication(), store) }
            syncHealthNow(false)
            if (Sync.refreshKnowledge(store)) toast.value = Toast("🧠 Coach aggiornato", "Ho scaricato nuove conoscenze e parametri.")
            if (System.currentTimeMillis() - store.current.settings.lastUpdateCheck > 6 * 3600_000L) runCatching { Updater.check(store) }
        }
    }

    // ---------- Samsung Health (Galaxy Watch) via Health Connect ----------
    val healthStatus = MutableStateFlow<app.vigor.data.Health.Status?>(null)

    fun syncHealth(manual: Boolean = true) { viewModelScope.launch { syncHealthNow(manual) } }

    private suspend fun syncHealthNow(manual: Boolean) {
        val ctx = getApplication<android.app.Application>()
        val st = runCatching { app.vigor.data.Health.status(ctx) }.getOrDefault(app.vigor.data.Health.Status.UNAVAILABLE)
        healthStatus.value = st
        if (st != app.vigor.data.Health.Status.CONNECTED) return
        val s = runCatching { app.vigor.data.Health.read(ctx) }.getOrNull() ?: return
        store.update { d ->
            val day = d.day()
            val sleepOk = s.sleepHours != null && s.sleepHours > 0.5 && (day.sleepHours == 0.0 || day.sleepFromWatch)
            val newDay = day.copy(
                steps = maxOf(day.steps, s.steps ?: 0),
                sleepHours = if (sleepOk) Math.round(s.sleepHours!! * 10) / 10.0 else day.sleepHours,
                sleepFromWatch = if (sleepOk) true else day.sleepFromWatch,
                watchExerciseMin = s.exerciseMinutes ?: day.watchExerciseMin,
                exercises = s.exercises.ifEmpty { day.exercises },
                restingHr = s.restingHr ?: day.restingHr,
                activeKcal = s.activeKcal ?: day.activeKcal
            )
            val known = d.weights.map { it.date }.toSet()
            val imported = s.weights.filter { it.date !in known && it.kg in 30.0..300.0 }
            val weights = (d.weights + imported).sortedBy { it.date }
            d.copy(
                days = d.days + (app.vigor.data.today() to newDay),
                weights = weights,
                profile = if (imported.isNotEmpty()) d.profile.copy(weightKg = weights.last().kg) else d.profile,
                settings = d.settings.copy(lastHealthSync = System.currentTimeMillis())
            )
        }
        if (manual) toast.value = Toast("Galaxy Watch sincronizzato", listOfNotNull(
            s.steps?.let { "$it passi" }, s.sleepHours?.let { "sonno ${"%.1f".format(it)} h" }, s.restingHr?.let { "$it bpm a riposo" }
        ).joinToString(" · ").ifBlank { "Nessun dato nuovo per oggi" })
    }

    // ---------- Profile ----------
    fun finishOnboarding(p: Profile) {
        store.update { d ->
            d.copy(
                profile = p.copy(onboarded = true),
                weights = d.weights.filterNot { it.date == today() } + WeightEntry(today(), p.weightKg),
                planStartDate = today()
            )
        }
        Reminders.seen(getApplication())
        toast.value = Toast("Il tuo viaggio inizia ora", "Rango E · Recluta. Completa le missioni per salire di livello.", big = true)
    }

    fun updateProfile(p: Profile) = store.update { it.copy(profile = p) }

    fun logWeight(kg: Double) {
        store.update { d ->
            d.copy(
                weights = (d.weights.filterNot { it.date == today() } + WeightEntry(today(), kg)).sortedBy { it.date },
                profile = d.profile.copy(weightKg = kg)
            )
        }
        reward(10, Stat.DISCIPLINE, 1, 5, "Peso registrato")
    }

    // ---------- Food ----------
    fun addFood(entries: List<FoodEntry>) {
        if (entries.isEmpty()) return
        store.update { it.copy(food = it.food + entries) }
        reward(5 * entries.size.coerceAtMost(3), Stat.DISCIPLINE, 0, 10 * entries.size, null)
    }

    fun removeFood(id: Long) = store.update { d -> d.copy(food = d.food.filterNot { it.id == id }) }

    fun analyzePhoto(photo: Bitmap, meal: Int, hint: String, onResult: (AiCoach.MealEstimate) -> Unit) {
        val s = store.current.settings
        if (s.apiKey.isBlank()) { toast.value = Toast("Serve una chiave API", "Aggiungila in Profilo → Coach AI per analizzare le foto."); return }
        aiBusy.value = true
        viewModelScope.launch {
            try { onResult(AiCoach.analyzeMeal(s.apiKey, s.aiModel, photo, meal, hint)) }
            catch (e: AiException) { toast.value = Toast("Analisi non riuscita", e.message ?: "") }
            finally { aiBusy.value = false }
        }
    }

    // ---------- Day ----------
    fun addWater(ml: Int) {
        val before = data.value.day().waterMl
        store.updateDay { it.copy(waterMl = (it.waterMl + ml).coerceAtLeast(0)) }
        if (before == 0 && ml > 0) reward(2, Stat.VITALITY, 0, 2, null)
    }

    fun setSleep(h: Double) = store.updateDay { it.copy(sleepHours = h, sleepFromWatch = false) }

    // ---------- How today goes (feeds the session builder) ----------
    fun setShort(on: Boolean) = store.updateDay { it.copy(shortSession = on) }
    fun setTired(on: Boolean) = store.updateDay { it.copy(feelTired = on) }
    fun setExtra(on: Boolean) = store.updateDay { it.copy(extraSession = on) }
    fun togglePain(area: String) = store.updateDay { d -> d.copy(pain = if (area in d.pain) d.pain - area else d.pain + area) }

    /** Week plan: Monday = 0. */
    fun setWeekDay(index: Int, type: app.vigor.science.Training.DayType) = store.update { d ->
        val plan = app.vigor.science.Training.weekPlan(d.profile).map { it.name }.toMutableList()
        plan[index] = type.name
        // a new week plan replaces the one-off moves still to come
        d.copy(profile = d.profile.copy(weekPlan = plan), overrides = d.overrides.filterKeys { it < today() })
    }

    /** A sport session (e.g. judo) counts as real training: logged with how hard it was. */
    fun logSport(minutes: Int, rpe: Int, note: String, date: java.time.LocalDate = java.time.LocalDate.now()) {
        val name = data.value.profile.sport.ifBlank { "Sport" }
        val key = date.toString()
        if (data.value.workouts.any { it.date == key && it.kind == "SPORT" }) return
        store.update { d ->
            d.copy(
                workouts = (d.workouts + WorkoutSession(date = key, dayName = name, sets = emptyList(), minutes = minutes, xp = 80, kind = "SPORT", rpe = rpe, note = note)).sortedBy { it.date },
                days = d.days + (key to d.day(key).copy(cardioMinutes = d.day(key).cardioMinutes + minutes))
            )
        }
        reward(80, Stat.ENDURANCE, 2, 30, null)
        toast.value = Toast("$name registrato! +80 XP", if (key == today()) "Domani il piano ne tiene conto." else "Il piano di oggi ne tiene conto.", big = true)
    }

    fun skipSport(date: java.time.LocalDate) = store.updateDay(date.toString()) { it.copy(sportSkipped = true) }

    fun moveSession(m: app.vigor.science.Planner.Move) {
        store.update { app.vigor.science.Planner.apply(it, m) }
        toast.value = Toast("Sessione spostata a ${app.vigor.science.Planner.dayName(m.to)}")
    }
    fun setSteps(n: Int) = store.updateDay { it.copy(steps = n) }
    fun addCardio(min: Int) {
        store.updateDay { it.copy(cardioMinutes = it.cardioMinutes + min) }
        reward(min, Stat.ENDURANCE, (min / 15).coerceAtLeast(1), 0, "Cardio: +$min min")
    }

    // ---------- Quests & rewards ----------
    fun claimQuest(id: String) {
        val t = targets()
        val q = Rpg.quests(data.value, t).firstOrNull { it.id == id && it.done } ?: return
        if (id in data.value.day().questsClaimed) return
        store.updateDay { it.copy(questsClaimed = it.questsClaimed + id) }
        reward(q.xp, q.stat, 1, 25, "Missione completata · +${q.xp} XP")
        val all = Rpg.quests(data.value, t)
        if (all.all { it.id in data.value.day().questsClaimed || it.bonus }) {
            store.update { it.copy(rpg = it.rpg.copy(chests = it.rpg.chests + 1)) }
            toast.value = Toast("🎁 Forziere giornaliero!", "Tutte le missioni principali completate. Aprilo in Profilo.", big = true)
        }
    }

    fun claimRaid() {
        val (done, total) = Rpg.raidProgress(data.value)
        val week = Rpg.weekId()
        if (done < total || data.value.rpg.weeklyRaidClaimed == week) return
        store.update { it.copy(rpg = it.rpg.copy(weeklyRaidClaimed = week, chests = it.rpg.chests + 2)) }
        reward(300, Stat.STRENGTH, 3, 100, "⚔️ Raid settimanale superato!")
    }

    fun openChest() {
        val r = data.value.rpg
        if (r.chests <= 0) return
        val roll = (0..99).random()
        val (xp, label) = when {
            roll < 55 -> 80 to "+80 XP"
            roll < 85 -> 150 to "+150 XP e punti a tutte le statistiche"
            else -> 300 to "Bottino raro: +300 XP!"
        }
        store.update { d ->
            var rp = d.rpg.copy(chests = d.rpg.chests - 1)
            if (roll in 55..84) Stat.entries.forEach { rp = Rpg.addStat(rp, it, 1) }
            d.copy(rpg = rp)
        }
        reward(xp, Stat.VITALITY, 0, 40, "Forziere aperto: $label")
    }

    private fun reward(xp: Int, stat: Stat, statPoints: Int, petXp: Int, message: String?) {
        val before = data.value.rpg
        val oldLevel = Rpg.level(before.xp)
        val oldStage = Companion.stage(before.petXp)
        store.update { d ->
            var r = Rpg.touchStreak(d.rpg).copy(xp = d.rpg.xp + xp, petXp = d.rpg.petXp + petXp)
            if (statPoints > 0) r = Rpg.addStat(r, stat, statPoints)
            val lvl = Rpg.level(r.xp)
            val newTitles = Rpg.titlesByLevel.filter { lvl >= it.first && it.second !in r.titles }.map { it.second }
            d.copy(rpg = r.copy(titles = r.titles + newTitles))
        }
        val after = data.value.rpg
        val newLevel = Rpg.level(after.xp)
        val newStage = Companion.stage(after.petXp)
        toast.value = when {
            newLevel > oldLevel -> {
                val rank = Rpg.rank(newLevel)
                val rankUp = Rpg.rank(oldLevel).letter != rank.letter
                Toast(if (rankUp) "RANGO ${rank.letter} · ${rank.name}" else "LIVELLO $newLevel", if (rankUp) "Sei salito di rango!" else "Sei diventato più forte.", big = true)
            }
            newStage != oldStage -> Toast("La tua compagna si è evoluta!", "Ora è: ${newStage.name}", big = true)
            message != null -> Toast(message)
            else -> toast.value
        }
    }

    // ---------- Training ----------
    fun finishWorkout(day: WorkoutDay, sets: List<SetLog>, minutes: Int, rpe: Int = 0, pain: List<String> = emptyList(), note: String = "") {
        if (sets.isEmpty()) return
        var notes = emptyList<String>()
        store.update { d ->
            val out = Training.applySession(d, day, sets, rpe, pain)
            notes = out.messages
            val xp = 60 + sets.size * 6
            d.copy(progress = out.progress, variants = out.variants, workouts = d.workouts + WorkoutSession(date = today(), dayName = day.name, sets = sets, minutes = minutes, xp = xp,
                kind = day.type.name, rpe = rpe, pain = pain, note = note))
        }
        reward(60 + sets.size * 6, Stat.STRENGTH, 2, 30, null)
        toast.value = Toast("Allenamento completato! +${60 + sets.size * 6} XP", notes.take(3).joinToString("\n"), big = true)
    }

    /** A set counted by the camera: beating your own record (the "ghost duel") doubles the XP. */
    fun saveCameraSet(ex: app.vigor.pose.PoseExercise, n: Int) {
        if (n <= 0) return
        val key = "cam_${ex.name}"
        val best = data.value.progress[key]?.bestReps ?: 0
        val record = n > best
        store.update { d ->
            d.copy(
                days = d.days + (today() to d.day().copy(cameraReps = d.day().cameraReps + n)),
                progress = if (record) d.progress + (key to app.vigor.data.ExerciseProgress(bestReps = n)) else d.progress
            )
        }
        val xp = if (record && best > 0) n * 2 else n
        reward(xp, Stat.ENDURANCE, (n / 20).coerceAtLeast(1), n / 2,
            if (record && best > 0) "🏆 Duello vinto! Nuovo record: $n (+$xp XP)" else "+$n ripetizioni contate (+$xp XP)")
    }

    // ---------- Fasting ----------
    fun startFast(hours: Int) = store.update { it.copy(fast = it.fast.copy(startMillis = System.currentTimeMillis(), targetHours = hours)) }
    fun stopFast() {
        val f = data.value.fast
        if (f.startMillis == 0L) return
        val hours = (System.currentTimeMillis() - f.startMillis) / 3600_000.0
        store.update { it.copy(fast = f.copy(startMillis = 0L, history = (f.history + (hours * 60).toLong()).takeLast(60))) }
        if (hours >= f.targetHours) reward(40, Stat.DISCIPLINE, 1, 10, "Digiuno completato: ${hours.roundToInt()} h")
    }

    // ---------- AI chat ----------
    fun sendChat(text: String) {
        val s = store.current.settings
        if (text.isBlank()) return
        store.update { it.copy(chat = it.chat + ChatMsg(true, text.trim())) }
        if (s.apiKey.isBlank()) {
            store.update { it.copy(chat = it.chat + ChatMsg(false, "Per parlare con me serve una chiave API di Claude (Profilo → Coach AI). Intanto i consigli qui sopra sono calcolati offline dagli studi.")) }
            return
        }
        aiBusy.value = true
        viewModelScope.launch {
            val reply = try { AiCoach.chat(s.apiKey, s.aiModel, data.value, targets(), data.value.chat) }
            catch (e: AiException) { "⚠️ ${e.message}" }
            store.update { it.copy(chat = (it.chat + ChatMsg(false, reply)).takeLast(80)) }
            aiBusy.value = false
        }
    }

    fun clearChat() = store.update { it.copy(chat = emptyList()) }

    // ---------- Settings / updates ----------
    fun setApiKey(k: String) = store.updateSettings { it.copy(apiKey = k.trim()) }
    fun setModel(m: String) = store.updateSettings { it.copy(aiModel = m) }

    fun checkUpdate() {
        viewModelScope.launch {
            val u = runCatching { Updater.check(store) }.getOrNull()
            val k = Sync.refreshKnowledge(store)
            toast.value = Toast(if (u != null) "Nuova versione ${u.version}" else "Sei aggiornato", if (k) "Il coach ha anche nuove conoscenze." else "")
        }
    }

    fun installUpdate() {
        val u = Updater.parse(store.current.settings.availableUpdate) ?: return
        val ctx = getApplication<Application>()
        if (!Updater.canInstall(ctx)) { Updater.askInstallPermission(ctx); return }
        updateProgress.value = 0f
        viewModelScope.launch {
            try { Updater.downloadAndInstall(ctx, u) { updateProgress.value = it } }
            catch (e: Exception) { toast.value = Toast("Download non riuscito", e.message ?: "") }
            finally { updateProgress.value = null }
        }
    }

    fun setCoachMessages(on: Boolean, minute: Int) {
        store.updateSettings { it.copy(coachOn = on, coachMinute = minute) }
        Reminders.seen(getApplication())
    }

    // ---------- Backup ----------
    fun exportBackup(uri: android.net.Uri) = backupJob("Backup non riuscito") {
        val text = app.vigor.data.Backup.export(store.current)
        getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
        toast.value = Toast("Backup salvato", "${store.current.workouts.size} allenamenti e tutti i progressi.")
    }

    /** Reads and checks the file; nothing changes until the user confirms. */
    fun readBackup(uri: android.net.Uri, onRead: (AppData) -> Unit) = backupJob("File non leggibile") {
        val text = getApplication<Application>().contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
        val read = app.vigor.data.Backup.parse(text)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { onRead(read) }
    }

    fun restoreBackup(b: AppData) {
        if (runCatching { store.keepCopy() }.isFailure) { toast.value = Toast("Ripristino annullato", "Non sono riuscito a salvare una copia dei dati di adesso."); return }
        store.update { app.vigor.data.Backup.merge(b, it) }
        Reminders.seen(getApplication())
        toast.value = Toast("Dati ripristinati", "${b.workouts.size} allenamenti.")
    }

    fun hasPreviousData() = store.hasCopy()
    fun undoRestore() {
        toast.value = if (store.restoreCopy()) Toast("Sei tornato ai dati di prima") else Toast("Copia non leggibile")
        Reminders.seen(getApplication())
    }

    private fun backupJob(failure: String, job: suspend () -> Unit) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try { job() } catch (e: Exception) { toast.value = Toast(failure, if (e is app.vigor.data.Backup.BadBackup) e.message ?: "" else "Riprova o scegli un'altra cartella.") }
        }
    }

    fun resetAll() = store.update { AppData() }
}
