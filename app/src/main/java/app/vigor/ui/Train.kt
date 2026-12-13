package app.vigor.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.EmojiPeople
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.vigor.AppViewModel
import app.vigor.data.AppData
import app.vigor.data.SetLog
import app.vigor.pose.PoseExercise
import app.vigor.science.Evidence
import app.vigor.science.Training
import app.vigor.science.WorkoutDay
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun TrainScreen(vm: AppViewModel, data: AppData, onStart: () -> Unit, onCamera: (PoseExercise) -> Unit) {
    val w = Training.today(data, vm.params.value)
    val params = vm.params.value
    val p = data.profile
    val day = data.day()
    val sportName = p.sport.ifBlank { "Sport" }
    val sportToday = w.type in setOf(Training.DayType.SPORT, Training.DayType.SPORT_PLUS_UPPER, Training.DayType.MOBILITY_SPORT)
    val sportLogged = data.workouts.any { it.date == app.vigor.data.today() && it.kind == "SPORT" }
    var logSport by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(bottom = 120.dp)) {
        item { ScreenHeader("Allenamento", w.type.blurb.replace("sport", sportName.lowercase()).replace("Sport", sportName),
            overline = java.time.LocalDate.now().dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ITALIAN) + " · " + Training.label(w.type, p)) }
        item { WeekCard(vm, data) }
        item {
            Reveal(0) {
                Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), padding = 16.dp) {
                    Overline("Come stai oggi?")
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Toggle("Poco tempo", day.shortSession, PixelIcon.HOURGLASS) { vm.setShort(it) }
                        Toggle("Stanco", day.feelTired, PixelIcon.MOON) { vm.setTired(it) }
                        if (w.type == Training.DayType.SPORT_PLUS_UPPER) Toggle("Ho tempo", day.extraSession, PixelIcon.PLUS) { vm.setExtra(it) }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Fastidio a…", color = V.sub, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        app.vigor.science.PAIN_AREAS.forEach { a -> Toggle(a, a in day.pain, null, V.red) { vm.togglePain(a) } }
                    }
                }
            }
        }
        if (sportToday) item {
            Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), brush = V.heroWarm, padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(PixelIcon.SWORD, V.ember, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (sportLogged) "$sportName registrato" else "Oggi c'è $sportName", color = V.text, fontFamily = Px, fontSize = 16.sp)
                        Text(if (sportLogged) "Conta come allenamento vero: domani il piano ne tiene conto." else "Quando torni segna com'è andata: durata e fatica.", color = V.sub, fontSize = 12.sp)
                    }
                }
                if (!sportLogged) {
                    Spacer(Modifier.height(10.dp))
                    if (!logSport) Pill("Segna $sportName", Modifier.fillMaxWidth(), color = V.ember, icon = PixelIcon.CHECK) { logSport = true }
                    else SportLogger(onCancel = { logSport = false }) { min, rpe, note -> vm.logSport(min, rpe, note); logSport = false }
                }
            }
        }
        if (w.items.isNotEmpty()) item {
            Reveal(1) {
                Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), brush = V.hero, padding = 20.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Overline("Missione di oggi", color = V.mint)
                            Text(w.name, color = V.text, fontSize = 24.sp, fontFamily = Px, letterSpacing = (-0.5).sp)
                        }
                        if (w.deload) Text("SCARICO", color = V.gold, fontFamily = Px, fontSize = 11.sp, letterSpacing = 1.sp,
                            modifier = Modifier.clip(SmallShape).background(V.gold.copy(alpha = 0.15f)).padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    val mobilityOnly = w.items.all { it.exercise.mobility }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Fact(PixelIcon.DUMBBELL, "${w.items.size} esercizi")
                        if (!mobilityOnly) Fact(PixelIcon.SWORD, "${w.items.filterNot { it.exercise.mobility }.sumOf { it.sets }} serie")
                        Fact(PixelIcon.HOURGLASS, "~${estimateMinutes(w)} min")
                    }
                    w.notes.forEach { n ->
                        Row(Modifier.padding(top = 10.dp)) {
                            PixelSprite(PixelIcon.SCROLL, V.gold, 14.dp, Modifier.padding(top = 2.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(n, color = V.text, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    w.items.forEachIndexed { i, pr ->
                        if (i > 0) Box(Modifier.padding(start = 52.dp).fillMaxWidth().height(1.dp).background(Color(0x12FFFFFF)))
                        Row(Modifier.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(38.dp).clip(SmallShape).background(Color(0x1AFFFFFF)), contentAlignment = Alignment.Center) {
                                Text("${i + 1}", color = V.text, fontFamily = Px)
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(pr.exercise.name, color = V.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                                    if (pr.exercise.camera != null) PixelSprite(PixelIcon.EYE, V.purple, 16.dp, Modifier.padding(start = 6.dp))
                                }
                                Text(
                                    if (pr.exercise.mobility) pr.exercise.cue else
                                    (if (pr.benchmark) "Benchmark: fai quante ne riesci pulite · " else "") +
                                    (if (pr.exercise.weighted) (if (pr.weightKg > 0) "zaino ${Training.fmt(pr.weightKg)} kg · " else "zaino da tarare · ") else "") +
                                    (if (pr.exercise.intervals) "" else "RIR ${pr.rir} · ") + "recupero ${restText(pr.restSec)}",
                                    color = V.sub, fontSize = 12.sp, lineHeight = 15.sp, maxLines = if (pr.exercise.mobility) 2 else 3
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(Training.dose(pr), color = V.text, fontFamily = Px, fontSize = 13.sp)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Pill(if (mobilityOnly) "Inizia la mobilità" else "Inizia allenamento", Modifier.fillMaxWidth(), icon = PixelIcon.SWORD, onClick = onStart)
                }
            }
        }
        if (w.items.isEmpty()) item {
            Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                Text("Giorno di riposo", color = V.text, fontFamily = Px, fontSize = 17.sp)
                Text("Il recupero fa parte del programma: i muscoli crescono mentre riposi.", color = V.sub, fontSize = 12.sp)
            }
        }
        item {
            Reveal(2) {
                Column {
                    Title("Duello con la fotocamera", Modifier.padding(horizontal = 22.dp), "Il telefono riconosce il corpo e conta le ripetizioni. Batti il record: XP doppio.")
                    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PoseExercise.entries.forEach { ex ->
                            val best = data.progress["cam_${ex.name}"]?.bestReps ?: 0
                            val (icon, tint) = when (ex) {
                                PoseExercise.PUSHUP -> PixelIcon.DUMBBELL to V.ember
                                PoseExercise.SQUAT -> PixelIcon.BOOT to V.mint
                                PoseExercise.JACKS -> PixelIcon.STAR to V.purple
                            }
                            Glass(Modifier.weight(1f), padding = 14.dp, onClick = { onCamera(ex) }) {
                                IconBadge(icon, tint, 40.dp)
                                Spacer(Modifier.height(12.dp))
                                Text(ex.label, color = V.text, fontFamily = Px, fontSize = 14.sp)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    PixelSprite(PixelIcon.TROPHY, if (best > 0) V.gold else V.faint, 14.dp)
                                    Text(if (best > 0) " $best rip." else " nessuno", color = V.sub, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Reveal(2) {
                val sets = Training.weeklySets(data)
                val target = params.weeklySetsPerMuscle[data.profile.experience.name] ?: 12
                Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Overline("Il tuo programma")
                    Text("Serie a settimana per muscolo", color = V.text, fontFamily = Px, fontSize = 17.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(width = 14.dp, height = 8.dp).clip(SmallShape).background(V.mint.copy(alpha = 0.16f)))
                        Text("  zona utile 10–20 serie", color = V.sub, fontSize = 11.sp)
                        Spacer(Modifier.width(12.dp))
                        Box(Modifier.size(width = 2.dp, height = 10.dp).background(Color(0xFFB8C0DA)))
                        Text("  obiettivo $target", color = V.sub, fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    sets.entries.sortedByDescending { it.value }.forEach { (m, n) -> VolumeRow(m.label, n, target) }
                    Evidence.get("volume")?.let { Text(it.citation, color = V.faint, fontSize = 10.sp, lineHeight = 14.sp, modifier = Modifier.padding(top = 10.dp)) }
                }
            }
        }
        item {
            Reveal(3) {
                Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Overline("Costanza · ultime 15 settimane")
                    Text("Ogni quadrato è un giorno", color = V.text, fontFamily = Px, fontSize = 17.sp)
                    Text("Più è acceso, più cose hai fatto: pasti, allenamento, missioni, movimento", color = V.sub, fontSize = 12.sp)
                    Spacer(Modifier.height(12.dp))
                    Heatmap(ChartData.activityLevels(data, 15 * 7 - (6 - (java.time.LocalDate.now().dayOfWeek.value - 1))), V.mint)
                }
            }
        }
        if (data.workouts.size >= 2) item {
            Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                val (labels, values) = ChartData.workoutVolume(data)
                Overline("Ultimi allenamenti")
                Text("Serie completate", color = V.text, fontFamily = Px, fontSize = 17.sp)
                Spacer(Modifier.height(10.dp))
                ColumnChart(labels, values, V.ember, unit = " serie", height = 130.dp)
            }
        }
        item { Title("Storico", Modifier.padding(horizontal = 22.dp)) }
        val hist = data.workouts.takeLast(10).reversed()
        items(hist.size) { i ->
            val s = hist[i]
            Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(PixelIcon.CHECK, V.mint, 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.dayName, color = V.text, fontWeight = FontWeight.Bold)
                        val vol = s.sets.sumOf { it.reps * it.weightKg }
                        Text("${s.date} · ${s.sets.size} serie · ${s.minutes} min" + if (vol > 0) " · ${vol.roundToInt()} kg sollevati" else "", color = V.sub, fontSize = 12.sp)
                    }
                    Text("+${s.xp} XP", color = V.text, fontFamily = Px, fontSize = 13.sp)
                }
            }
        }
        if (hist.isEmpty()) item {
            Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text("Il primo allenamento ti aspetta.", color = V.text, fontWeight = FontWeight.Bold)
                Text("Qui vedrai ogni sessione, il volume sollevato e i tuoi record.", color = V.sub, fontSize = 12.sp)
            }
        }
    }
}

private fun restText(sec: Int) = if (sec >= 60) "${sec / 60}'${(sec % 60).toString().padStart(2, '0')}" else "${sec}s"

private fun estimateMinutes(w: WorkoutDay): Int = w.items.sumOf { pr ->
    val e = pr.exercise
    when {
        e.minutes -> e.repLow * 60
        e.intervals -> pr.sets * (pr.repsTarget + 90)
        e.mobility -> pr.sets * (if (e.seconds) pr.repsTarget else pr.repsTarget * 3) * (if (e.perSide) 2 else 1) + 15
        else -> pr.sets * ((if (e.seconds) pr.repsTarget else 40) * (if (e.perSide) 2 else 1) + pr.restSec)
    }
} / 60

@Composable
private fun Toggle(text: String, on: Boolean, icon: PixelIcon?, tint: Color = V.mint, onChange: (Boolean) -> Unit) {
    Row(Modifier.clip(SmallShape).background(if (on) tint.copy(alpha = 0.22f) else Color(0x14FFFFFF))
        .clickable { onChange(!on) }.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { PixelSprite(icon, if (on) tint else V.sub, 14.dp); Spacer(Modifier.width(6.dp)) }
        Text(text.uppercase(), color = if (on) V.text else V.sub, fontFamily = Px, fontSize = 11.sp)
    }
}

/** The week at a glance; tap a day to change what it is. */
@Composable
private fun WeekCard(vm: AppViewModel, data: AppData) {
    val plan = Training.weekPlan(data.profile)
    val todayIdx = java.time.LocalDate.now().dayOfWeek.value - 1
    var editing by remember { mutableIntStateOf(-1) }
    val letters = listOf("LUN", "MAR", "MER", "GIO", "VEN", "SAB", "DOM")
    Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), padding = 14.dp) {
        Overline("La tua settimana · tocca un giorno per cambiarlo")
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            plan.forEachIndexed { i, t ->
                val (icon, tint) = dayIcon(t)
                Column(Modifier.weight(1f).clip(SmallShape).background(if (i == todayIdx) tint.copy(alpha = 0.2f) else Color(0x0FFFFFFF))
                    .clickable { editing = if (editing == i) -1 else i }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(letters[i], color = if (i == todayIdx) V.text else V.sub, fontFamily = Px, fontSize = 10.sp)
                    Spacer(Modifier.height(6.dp))
                    PixelSprite(icon, tint, 22.dp)
                }
            }
        }
        if (editing >= 0) {
            Spacer(Modifier.height(10.dp))
            Text("${letters[editing]}: scegli cosa fare", color = V.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Training.DayType.entries.forEach { t ->
                    val (icon, tint) = dayIcon(t)
                    Toggle(Training.label(t, data.profile), plan[editing] == t, icon, tint) { vm.setWeekDay(editing, t); editing = -1 }
                }
            }
        } else {
            Spacer(Modifier.height(8.dp))
            Text(plan.mapIndexed { i, t -> "${letters[i].lowercase().replaceFirstChar { it.uppercase() }} ${Training.label(t, data.profile)}" }.joinToString(" · "),
                color = V.sub, fontSize = 11.sp, lineHeight = 15.sp)
        }
    }
}

private fun dayIcon(t: Training.DayType): Pair<PixelIcon, Color> = when (t) {
    Training.DayType.SPORT -> PixelIcon.SWORD to V.ember
    Training.DayType.SPORT_PLUS_UPPER -> PixelIcon.SHIELD to V.ember
    Training.DayType.MOBILITY -> PixelIcon.CRYSTAL to V.purple
    Training.DayType.MOBILITY_SPORT -> PixelIcon.SWORD to V.purple
    Training.DayType.CALISTHENICS -> PixelIcon.BOLT to V.gold
    Training.DayType.STRENGTH -> PixelIcon.KETTLEBELL to V.mint
    Training.DayType.FULL_BODY -> PixelIcon.DUMBBELL to V.mint
    Training.DayType.ACTIVE_REST -> PixelIcon.BOOT to V.blue
    Training.DayType.REST -> PixelIcon.MOON to V.faint
}

/** Session difficulty 1–5, written as words so it is quick and unambiguous. */
private val RPE = listOf("Facile", "Giusto", "Impegnativo", "Duro", "Durissimo")

@Composable
private fun SportLogger(onCancel: () -> Unit, onSave: (Int, Int, String) -> Unit) {
    var minutes by remember { mutableIntStateOf(90) }
    var rpe by remember { mutableIntStateOf(3) }
    var note by remember { mutableStateOf("") }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Durata", color = V.sub, fontSize = 12.sp, modifier = Modifier.weight(1f))
            MiniStepper("$minutes min", { minutes = (minutes - 15).coerceAtLeast(15) }, { minutes += 15 })
        }
        Spacer(Modifier.height(8.dp))
        Text("Com'è stato?", color = V.sub, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            RPE.forEachIndexed { i, l -> Toggle(l, rpe == i + 1, null, V.ember) { rpe = i + 1 } }
        }
        androidx.compose.material3.OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth().padding(top = 8.dp), placeholder = { Text("Note (randori, tecnica, botte…)") }, maxLines = 3, shape = SmallShape)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Annulla", Modifier.weight(1f), color = V.sub, filled = false, onClick = onCancel)
            Pill("Salva", Modifier.weight(1f), color = V.ember, icon = PixelIcon.CHECK) { onSave(minutes, rpe, note.trim()) }
        }
    }
}

@Composable
private fun Fact(icon: PixelIcon, text: String) {
    Row(Modifier.clip(SmallShape).background(Color(0x1AFFFFFF)).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        PixelSprite(icon, V.sub, 14.dp)
        Spacer(Modifier.width(5.dp))
        Text(text, color = V.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** One muscle: bar on a 0–24 scale, the useful 10–20 zone shaded, the target as a tick. */
@Composable
private fun VolumeRow(label: String, n: Int, target: Int) {
    val grow = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(n) { grow.animateTo(1f, androidx.compose.animation.core.tween(900)) }
    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = V.sub, fontSize = 12.sp, modifier = Modifier.width(112.dp))
        androidx.compose.foundation.Canvas(Modifier.weight(1f).height(14.dp)) {
            val max = 24f
            val h = size.height
            drawRect(V.mint.copy(alpha = 0.10f), androidx.compose.ui.geometry.Offset(size.width * 10 / max, 0f), androidx.compose.ui.geometry.Size(size.width * 10 / max, h))
            val w = size.width * (n.coerceAtMost(24) / max) * grow.value
            if (w > 0) drawRoundRect(if (n in 10..20) V.mint else V.gold, size = androidx.compose.ui.geometry.Size(w, h * 0.6f),
                topLeft = androidx.compose.ui.geometry.Offset(0f, h * 0.2f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * 0.3f))
            val tx = size.width * target / max
            drawLine(Color(0xFFB8C0DA), androidx.compose.ui.geometry.Offset(tx, 0f), androidx.compose.ui.geometry.Offset(tx, h), 2f)
        }
        Text("$n", color = V.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(30.dp).padding(start = 8.dp))
    }
}

private class SetState(val exerciseId: String, reps: Int, weight: Double) {
    var reps by mutableIntStateOf(reps)
    var weight by mutableStateOf(weight)
    var rir by mutableIntStateOf(2)
    var done by mutableStateOf(false)
}

@Composable
fun WorkoutRun(vm: AppViewModel, day: WorkoutDay, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val start = remember { System.currentTimeMillis() }
    val sets = remember {
        mutableStateListOf<SetState>().apply {
            day.items.forEach { pr -> repeat(pr.sets) { add(SetState(pr.exercise.id, pr.repsTarget, pr.weightKg)) } }
        }
    }
    var restEnd by remember { mutableLongStateOf(0L) }
    var asking by remember { mutableStateOf(false) }
    var rpe by remember { mutableIntStateOf(0) }
    val pain = remember { mutableStateListOf<String>() }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(500) } }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = V.text) }
            Column(Modifier.weight(1f)) {
                Text(day.name, color = V.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("${sets.count { it.done }}/${sets.size} serie · ${((now - start) / 60000)} min", color = V.sub, fontSize = 12.sp)
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 16.dp)) {
            day.items.forEach { pr ->
                item {
                    Glass(Modifier.fillMaxWidth().padding(vertical = 6.dp), padding = 16.dp) {
                        Text(pr.exercise.name, color = V.text, fontFamily = Px, fontSize = 17.sp)
                        Text(pr.exercise.cue, color = V.sub, fontSize = 12.sp, lineHeight = 16.sp)
                        Text(when {
                                pr.exercise.mobility -> "Dose: ${Training.dose(pr)}"
                                pr.exercise.intervals -> "${Training.dose(pr)}: segna ogni giro fatto"
                                pr.benchmark -> "Prima volta: fai quante ripetizioni pulite riesci, lasciando 2 di margine. Diventa il tuo punto di partenza."
                                else -> "Obiettivo: ${Training.dose(pr)} a RIR ${pr.rir} (range ${pr.exercise.repLow}–${pr.exercise.repHigh})" +
                                    if (pr.exercise.weighted && pr.weightKg == 0.0) " · carica lo zaino in modo da fare ~${pr.exercise.repHigh} ripetizioni" else ""
                            }, color = V.mint, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(vertical = 6.dp))
                        sets.filter { it.exerciseId == pr.exercise.id }.forEachIndexed { i, s ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(SmallShape).background(if (s.done) V.mint.copy(alpha = 0.12f) else Color(0x0FFFFFFF)).padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text("${i + 1}", color = V.sub, fontWeight = FontWeight.Bold, modifier = Modifier.width(18.dp))
                                if (pr.exercise.mobility || pr.exercise.intervals) Text(if (pr.exercise.intervals) "Giro ${i + 1}" else Training.dose(pr).substringAfter("×"), color = V.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                else MiniStepper("${s.reps}${if (pr.exercise.seconds) "s" else ""}", { s.reps = (s.reps - if (pr.exercise.seconds) 5 else 1).coerceAtLeast(0) }, { s.reps += if (pr.exercise.seconds) 5 else 1 })
                                if (pr.exercise.weighted) {
                                    Spacer(Modifier.width(6.dp))
                                    MiniStepper("${Training.fmt(s.weight)}kg", { s.weight = (s.weight - pr.exercise.incrementKg).coerceAtLeast(0.0) }, { s.weight += pr.exercise.incrementKg })
                                }
                                Spacer(Modifier.weight(1f))
                                if (!pr.exercise.mobility && !pr.exercise.intervals) Box(Modifier.clip(SmallShape).background(Color(0x14FFFFFF)).clickable { s.rir = (s.rir + 1) % 5 }.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                    Text("RIR ${s.rir}", color = V.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.width(6.dp))
                                Box(Modifier.size(36.dp).clip(SmallShape).background(if (s.done) V.mint else Color(0x1AFFFFFF)).clickable {
                                    s.done = !s.done
                                    if (s.done) restEnd = System.currentTimeMillis() + pr.restSec * 1000L
                                }, contentAlignment = Alignment.Center) { PixelSprite(PixelIcon.CHECK, if (s.done) darken(V.mint, 0.6f) else V.sub, 22.dp) }
                            }
                        }
                    }
                }
            }
        }
        val left = ((restEnd - now) / 1000).toInt()
        if (left > 0) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(SmallShape).background(V.heroWarm).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Recupero", color = V.sub, modifier = Modifier.weight(1f))
            Text("${left / 60}:${(left % 60).toString().padStart(2, '0')}", color = V.gold, fontSize = 26.sp, fontFamily = Px)
            Spacer(Modifier.width(12.dp))
            Pill("Salta", color = V.gold, filled = false) { restEnd = 0 }
        }
        if (!asking) Pill("Termina (${sets.count { it.done }} serie)", Modifier.fillMaxWidth().padding(16.dp), enabled = sets.any { it.done }) { asking = true }
        else Glass(Modifier.fillMaxWidth().padding(16.dp), padding = 16.dp) {
            Text("Com'è andata?", color = V.text, fontFamily = Px, fontSize = 16.sp)
            Text("Serve a calibrare la prossima volta: troppo facile accelera, troppo duro rallenta.", color = V.sub, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Troppo facile", "Giusto", "Impegnativo", "Duro", "Durissimo").forEachIndexed { i, l -> Toggle(l, rpe == i + 1, null, V.gold) { rpe = i + 1 } }
            }
            Spacer(Modifier.height(8.dp))
            Text("Dolori o fastidi?", color = V.sub, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                app.vigor.science.PAIN_AREAS.forEach { a -> Toggle(a, a in pain, null, V.red) { if (it) pain.add(a) else pain.remove(a) } }
            }
            Pill("Salva allenamento", Modifier.fillMaxWidth().padding(top = 12.dp), enabled = rpe > 0, icon = PixelIcon.CHECK) {
                vm.finishWorkout(day, sets.filter { it.done }.map { SetLog(it.exerciseId, it.reps, it.weight, it.rir) }, ((System.currentTimeMillis() - start) / 60000).toInt(), rpe, pain.toList())
                onClose()
            }
        }
    }
}

@Composable
private fun MiniStepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.clip(SmallShape).background(Color(0x14FFFFFF)), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).clickable(onClick = onMinus), contentAlignment = Alignment.Center) { Text("−", color = V.mint, fontWeight = FontWeight.Bold) }
        Text(value, color = V.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Box(Modifier.size(32.dp).clickable(onClick = onPlus), contentAlignment = Alignment.Center) { Text("+", color = V.mint, fontWeight = FontWeight.Bold) }
    }
}
