package app.vigor.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import app.vigor.AppViewModel
import app.vigor.data.AppData
import app.vigor.data.Commitment
import app.vigor.data.Exam
import app.vigor.science.DailyCoach
import app.vigor.science.Planner
import app.vigor.science.Training
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val card = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
private val DAYS = listOf("Lun", "Mar", "Mer", "Gio", "Ven", "Sab", "Dom")
private fun String.nice(): String = runCatching { LocalDate.parse(this).format(DateTimeFormatter.ofPattern("EEE d MMMM", Locale.ITALIAN)) }.getOrDefault(this)

@Composable
private fun CardTitle(icon: PixelIcon, tint: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, tint, 34.dp); Spacer(Modifier.width(12.dp))
        Text(text, color = V.text, fontFamily = Px, fontSize = 16.sp)
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Line(text: String, icon: PixelIcon = PixelIcon.SCROLL, tint: Color = V.gold) {
    Row(Modifier.padding(top = 8.dp)) {
        PixelSprite(icon, tint, 14.dp, Modifier.padding(top = 2.dp)); Spacer(Modifier.width(8.dp))
        Text(text, color = V.text, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun Chip(text: String, on: Boolean, tint: Color = V.mint, onClick: () -> Unit) {
    Text(text.uppercase(), color = if (on) V.text else V.sub, fontFamily = Px, fontSize = 11.sp,
        modifier = Modifier.clip(SmallShape).background(if (on) tint.copy(alpha = 0.22f) else Color(0x14FFFFFF)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 9.dp))
}

/** A value with − and + around it. */
@Composable
fun StepRow(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = V.sub, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Row(Modifier.clip(SmallShape).background(Color(0x14FFFFFF)), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clickable(onClick = onMinus), contentAlignment = Alignment.Center) { Text("−", color = V.mint, fontWeight = FontWeight.Bold) }
            Text(value, color = V.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Box(Modifier.size(40.dp).clickable(onClick = onPlus), contentAlignment = Alignment.Center) { Text("+", color = V.mint, fontWeight = FontWeight.Bold) }
        }
    }
}

// ---------------------------------------------------------------- Oggi

/** The same message as the morning notification. */
@Composable
fun MorningCard(vm: AppViewModel, data: AppData, onOpenTrain: () -> Unit) {
    val b = DailyCoach.morning(data, vm.params.value)
    Glass(card, brush = V.heroWarm, padding = 18.dp, onClick = onOpenTrain) {
        Overline("Il coach", color = V.gold)
        Text(b.title, color = V.text, fontFamily = Px, fontSize = 18.sp)
        b.lines.forEach { Line(it) }
    }
}

/** Yesterday's sport, one tap: it decides how hard today is. */
@Composable
fun SportYesterdayCard(vm: AppViewModel, data: AppData) {
    val yesterday = LocalDate.now().minusDays(1)
    if (!Training.sportToReport(data, yesterday)) return
    Glass(card, padding = 16.dp) {
        CardTitle(PixelIcon.SWORD, V.ember, "${data.profile.sport} di ieri: com'è andato?")
        SportLogger(onCancel = { vm.skipSport(yesterday) }, cancelLabel = "Non c'ero") { min, rpe, note -> vm.logSport(min, rpe, note, yesterday) }
    }
}

// ---------------------------------------------------------------- Allena

@Composable
fun MoveSuggestions(vm: AppViewModel, data: AppData) {
    val moves = Planner.suggestions(data)
    if (moves.isEmpty()) return
    Glass(card, padding = 16.dp) {
        CardTitle(PixelIcon.CLOCK, V.blue, "Meglio un altro giorno?")
        moves.forEach { m ->
            Text("${Training.label(m.type, data.profile)}: da ${Planner.dayName(m.from)} ${m.from.dayOfMonth} a ${Planner.dayName(m.to)} ${m.to.dayOfMonth}", color = V.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("${m.why}. Se non sposti, quel giorno fai la versione breve.", color = V.sub, fontSize = 12.sp)
            Pill("Sposta", Modifier.fillMaxWidth().padding(vertical = 8.dp), V.blue, icon = PixelIcon.CHECK) { vm.moveSession(m) }
        }
    }
}

// ---------------------------------------------------------------- Coach

/** This week on Sunday, otherwise the last finished one. */
@Composable
fun WeekReportCard(vm: AppViewModel, data: AppData) {
    val now = LocalDate.now()
    val day = if (now.dayOfWeek == DayOfWeek.SUNDAY) now else now.with(DayOfWeek.MONDAY).minusDays(1)
    val started = runCatching { !LocalDate.parse(data.planStartDate).isAfter(day) }.getOrDefault(true)
    val fmt = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)
    Glass(card, padding = 18.dp) {
        if (!started) {
            CardTitle(PixelIcon.TROPHY, V.gold, "Riepilogo della settimana")
            Text("Il primo arriva domenica sera: allenamenti, ${data.profile.sport.ifBlank { "sport" }.lowercase()}, proteine, sonno e cosa cambia la settimana dopo.", color = V.sub, fontSize = 13.sp)
            return@Glass
        }
        val r = DailyCoach.weekly(data, vm.params.value, day)
        Overline("Settimana ${r.from.format(fmt)} – ${r.to.format(fmt)}", color = V.gold)
        Text(r.title, color = V.text, fontFamily = Px, fontSize = 18.sp)
        Spacer(Modifier.height(8.dp))
        r.facts.forEach { (k, v) ->
            Row(Modifier.padding(vertical = 3.dp)) {
                Text(k, color = V.sub, fontSize = 12.sp, modifier = Modifier.width(92.dp))
                Text(v, color = V.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
            }
        }
        if (r.wins.isNotEmpty()) { Spacer(Modifier.height(10.dp)); Overline("Migliorato"); r.wins.forEach { Line(it, PixelIcon.TROPHY) } }
        if (r.next.isNotEmpty()) { Spacer(Modifier.height(10.dp)); Overline("Prossima settimana"); r.next.forEach { Line(it, PixelIcon.SCROLL, V.mint) } }
    }
}

// ---------------------------------------------------------------- Eroe

@Composable
fun CoachMessagesCard(vm: AppViewModel, data: AppData) {
    val s = data.settings
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = NotificationManagerCompat.from(context).areNotificationsEnabled() }
    Glass(card) {
        CardTitle(PixelIcon.SUN, V.gold, "Messaggi del coach")
        Text("Ogni mattina cosa fare oggi, la domenica alle 20 com'è andata la settimana. Tutto calcolato sul telefono, senza internet.", color = V.sub, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("Attivi", s.coachOn) { vm.setCoachMessages(true, s.coachMinute) }
            Chip("Spenti", !s.coachOn, V.red) { vm.setCoachMessages(false, s.coachMinute) }
        }
        if (s.coachOn) {
            StepRow("Ora del mattino", Planner.clock(s.coachMinute), { vm.setCoachMessages(true, (s.coachMinute - 15).coerceAtLeast(5 * 60)) }, { vm.setCoachMessages(true, (s.coachMinute + 15).coerceAtMost(12 * 60)) })
            Text("L'orario è indicativo: per risparmiare batteria Android può ritardare di qualche minuto.", color = V.faint, fontSize = 11.sp)
            if (!allowed) {
                Text("Le notifiche di Vigor sono bloccate: senza, i messaggi non arrivano.", color = V.red, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                if (Build.VERSION.SDK_INT >= 33) Pill("Consenti notifiche", Modifier.fillMaxWidth().padding(top = 8.dp), V.gold) { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimetableCard(vm: AppViewModel, data: AppData) {
    val p = data.profile
    var adding by remember { mutableStateOf(false) }
    var day by remember { mutableIntStateOf(0) }
    var from by remember { mutableIntStateOf(9 * 60) }
    var to by remember { mutableIntStateOf(17 * 60) }
    var examName by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    Glass(card) {
        CardTitle(PixelIcon.BOOK, V.blue, "Università ed esami")
        Text("Nei giorni pieni e nei 3 giorni prima di un esame la sessione si accorcia. Il giorno dell'esame resta solo la mobilità.", color = V.sub, fontSize = 12.sp)
        Spacer(Modifier.height(12.dp))
        Overline("Orario settimanale, viaggio compreso")
        if (p.commitments.isNotEmpty()) Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("Lezioni in corso", p.commitmentsActive) { vm.updateProfile(p.copy(commitmentsActive = true)) }
            Chip("In pausa", !p.commitmentsActive, V.gold) { vm.updateProfile(p.copy(commitmentsActive = false)) }
        }
        p.commitments.sortedWith(compareBy({ it.day }, { it.startMin })).forEach { c ->
            Entry("${DAYS[c.day.coerceIn(0, 6)]} ${Planner.clock(c.startMin)}–${Planner.clock(c.endMin)}") { vm.updateProfile(p.copy(commitments = p.commitments - c)) }
        }
        if (!adding) Pill("Aggiungi un giorno", Modifier.fillMaxWidth().padding(top = 8.dp), V.blue, filled = false, icon = PixelIcon.PLUS) { adding = true }
        else {
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                DAYS.forEachIndexed { i, l -> Chip(l, day == i, V.blue) { day = i } }
            }
            StepRow("Esci di casa", Planner.clock(from), { from = (from - 15).coerceAtLeast(5 * 60) }, { from = (from + 15).coerceAtMost(to - 15) })
            StepRow("Rientri a casa", Planner.clock(to), { to = (to - 15).coerceAtLeast(from + 15) }, { to = (to + 15).coerceAtMost(23 * 60 + 45) })
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Chiudi", Modifier.weight(1f), V.sub, filled = false) { adding = false }
                Pill("Aggiungi", Modifier.weight(1f), V.blue, icon = PixelIcon.CHECK) {
                    vm.updateProfile(p.copy(commitments = (p.commitments + Commitment(day, from, to)).distinct())); day = (day + 1) % 7
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Overline("Esami")
        val today = LocalDate.now().toString()
        p.exams.filter { it.date >= today }.sortedBy { it.date }.forEach { e -> Entry("${e.date.nice()} · ${e.name}") { vm.updateProfile(p.copy(exams = p.exams - e)) } }
        OutlinedTextField(examName, { examName = it.take(40) }, Modifier.fillMaxWidth().padding(top = 6.dp), label = { Text("Nome dell'esame") }, singleLine = true, shape = SmallShape)
        Pill("Scegli la data", Modifier.fillMaxWidth().padding(top = 8.dp), V.blue, filled = false, enabled = examName.isNotBlank(), icon = PixelIcon.PLUS) { picking = true }
    }
    if (picking) {
        val state = rememberDatePickerState(selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = !utcDate(utcTimeMillis).isBefore(LocalDate.now())
        })
        DatePickerDialog({ picking = false }, confirmButton = {
            Pill("Salva esame", enabled = state.selectedDateMillis != null) {
                state.selectedDateMillis?.let { vm.updateProfile(p.copy(exams = p.exams + Exam(utcDate(it).toString(), examName.trim()))) }
                examName = ""; picking = false
            }
        }, dismissButton = { Pill("Annulla", color = V.sub, filled = false) { picking = false } }) { DatePicker(state) }
    }
}

private fun utcDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()

@Composable
private fun Entry(text: String, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(SmallShape).background(Color(0x0FFFFFFF)).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = V.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text("TOGLI", color = V.red, fontFamily = Px, fontSize = 10.sp, modifier = Modifier.clickable(onClick = onRemove).padding(14.dp))
    }
}

@Composable
fun BackupCard(vm: AppViewModel, data: AppData) {
    var pending by remember { mutableStateOf<AppData?>(null) }
    var canUndo by remember { mutableStateOf(vm.hasPreviousData()) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> if (uri != null) vm.exportBackup(uri) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.readBackup(uri) { pending = it } }
    Glass(card) {
        CardTitle(PixelIcon.CHEST, V.gold, "Backup")
        Text("Salva tutto in un file: allenamenti, progressi, pasti, peso e impostazioni. Così non perdi nulla se cambi telefono. Contiene dati personali: tienilo in un posto tuo.", color = V.sub, fontSize = 12.sp)
        val b = pending
        if (b == null) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Salva", Modifier.weight(1f), V.gold, icon = PixelIcon.CHECK) { save.launch("vigor-${LocalDate.now()}.json") }
            Pill("Ripristina", Modifier.weight(1f), V.gold, filled = false) { open.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
        } else {
            Text("Nel file: ${b.workouts.size} allenamenti, ${b.food.size} alimenti, ${b.weights.size} pesate. Adesso hai: ${data.workouts.size}, ${data.food.size}, ${data.weights.size}.", color = V.text, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
            Text("I dati di adesso verranno sostituiti. Ne tengo una copia, così puoi tornare indietro.", color = V.red, fontSize = 12.sp)
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Annulla", Modifier.weight(1f), V.sub, filled = false) { pending = null }
                Pill("Sostituisci", Modifier.weight(1f), V.red) { vm.restoreBackup(b); pending = null; canUndo = vm.hasPreviousData() }
            }
        }
        if (b == null && canUndo) Pill("Torna ai dati di prima del ripristino", Modifier.fillMaxWidth().padding(top = 8.dp), V.sub, filled = false) { vm.undoRestore(); canUndo = vm.hasPreviousData() }
    }
}
