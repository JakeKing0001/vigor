package app.vigor.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.vigor.data.Activity
import app.vigor.data.AppData
import app.vigor.data.Equipment
import app.vigor.data.Experience
import app.vigor.data.Goal
import app.vigor.data.Profile
import app.vigor.data.Sex
import app.vigor.game.Companion
import app.vigor.science.Coach
import app.vigor.science.Evidence
import app.vigor.science.Training
import kotlin.math.roundToInt

@Composable
fun Onboarding(initial: Profile, editing: Boolean = false, onDone: (Profile) -> Unit) {
    var step by remember { mutableIntStateOf(if (editing) 1 else 0) }
    var p by remember { mutableStateOf(initial) }
    val last = 6
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(last + 1) { i -> Box(Modifier.weight(1f).height(5.dp).clip(CircleShape).background(if (i <= step) V.mint else V.line)) }
        }
        AnimatedContent(step, Modifier.weight(1f), transitionSpec = {
            (slideInHorizontally { if (targetState > initialState) it / 3 else -it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { if (targetState > initialState) -it / 3 else it / 3 } + fadeOut())
        }, label = "step") { s ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
                when (s) {
                    0 -> Welcome(p.name) { p = p.copy(name = it) }
                    1 -> Body(p) { p = it }
                    2 -> GoalStep(p) { p = it }
                    3 -> Choice("Quanto ti muovi fuori dagli allenamenti?", "Serve a stimare quante calorie consumi. Il coach poi la corregge da solo con i tuoi dati reali.",
                        Activity.entries.map { it.label to it.blurb }, p.activity.ordinal) { p = p.copy(activity = Activity.entries[it]) }
                    4 -> TrainingStep(p) { p = it }
                    5 -> Choice("Vuoi provare il digiuno intermittente?", Evidence.get("fasting")!!.claim,
                        listOf("No, grazie" to "Mangio in modo normale", "14:10" to "Finestra di 10 ore per mangiare", "16:8" to "Finestra di 8 ore, la più usata"),
                        when (p.fastingHours) { 14 -> 1; 16 -> 2; else -> 0 }) { p = p.copy(fastingHours = listOf(0, 14, 16)[it]) }
                    else -> Summary(p)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (step > 0) Pill("Indietro", Modifier.weight(1f), V.sub, filled = false) { step-- }
            Pill(if (step == last) (if (editing) "Salva" else "Inizia l'avventura") else "Avanti", Modifier.weight(2f), enabled = step != 0 || p.name.isNotBlank()) {
                if (step == last) onDone(p) else step++
            }
        }
    }
}

@Composable
private fun Welcome(name: String, onName: (String) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(20.dp))
        EmberPet(400, Companion.Mood.HAPPY, 170.dp)
        Text("Benvenuto in Vigor", color = V.text, fontSize = 30.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(8.dp))
        Text("Il tuo coach di nutrizione e allenamento basato sugli studi scientifici, trasformato in un gioco di ruolo: missioni ogni giorno, livelli, ranghi e una compagna che cresce con te.",
            color = V.sub, fontSize = 15.sp, lineHeight = 21.sp)
        Spacer(Modifier.height(28.dp))
        OutlinedTextField(name, onName, label = { Text("Come ti chiami?") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp))
    }
}

@Composable
private fun Body(p: Profile, on: (Profile) -> Unit) {
    StepTitle("Parlami di te", "Questi dati servono a calcolare il tuo metabolismo (formula di Mifflin-St Jeor).")
    Segmented(Sex.entries.map { it.label }, p.sex.ordinal) { on(p.copy(sex = Sex.entries[it])) }
    Spacer(Modifier.height(14.dp))
    Stepper("Età", "${p.age} anni", { on(p.copy(birthYear = p.birthYear + 1)) }, { on(p.copy(birthYear = p.birthYear - 1)) })
    Stepper("Altezza", "${p.heightCm.roundToInt()} cm", { on(p.copy(heightCm = p.heightCm - 1)) }, { on(p.copy(heightCm = p.heightCm + 1)) })
    Stepper("Peso", "${p.weightKg.fmt1()} kg", { on(p.copy(weightKg = p.weightKg - 0.5)) }, { on(p.copy(weightKg = p.weightKg + 0.5)) })
    Stepper("Grasso corporeo (se lo sai)", if (p.bodyFatPct > 0) "${p.bodyFatPct.roundToInt()} %" else "Non so",
        { on(p.copy(bodyFatPct = if (p.bodyFatPct <= 5) 0.0 else p.bodyFatPct - 1)) },
        { on(p.copy(bodyFatPct = if (p.bodyFatPct == 0.0) (if (p.sex == Sex.M) 18.0 else 26.0) else (p.bodyFatPct + 1).coerceAtMost(55.0))) })
}

@Composable
private fun GoalStep(p: Profile, on: (Profile) -> Unit) {
    StepTitle("Qual è il tuo obiettivo?", null)
    Goal.entries.forEach { g ->
        OptionCard(g.label, g.blurb, p.goal == g) {
            val rate = when (g) { Goal.LOSE -> 0.005; Goal.GAIN -> 0.0035; else -> 0.0 }
            val target = when (g) { Goal.LOSE -> p.weightKg * 0.93; Goal.GAIN -> p.weightKg * 1.05; else -> p.weightKg }
            on(p.copy(goal = g, weeklyRate = rate, targetWeightKg = (target * 2).roundToInt() / 2.0))
        }
    }
    if (p.goal == Goal.LOSE || p.goal == Goal.GAIN) {
        Spacer(Modifier.height(10.dp))
        Stepper("Peso obiettivo", "${p.targetWeightKg.fmt1()} kg", { on(p.copy(targetWeightKg = p.targetWeightKg - 0.5)) }, { on(p.copy(targetWeightKg = p.targetWeightKg + 0.5)) })
        if (p.goal == Goal.LOSE) {
            Glass(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("Ritmo: ${"%.2f".format(p.weeklyRate * 100)}% del peso a settimana (${"%.2f".format(p.weeklyRate * p.weightKg)} kg)", color = V.text, fontWeight = FontWeight.SemiBold)
                Slider(p.weeklyRate.toFloat(), { on(p.copy(weeklyRate = (it * 400).roundToInt() / 400.0)) }, valueRange = 0.0025f..0.01f, steps = 2)
                val weeks = Coach.weeksToGoal(p)
                Text(
                    (if (weeks != null) "Obiettivo in circa $weeks settimane. " else "") +
                        if (p.weeklyRate > 0.0075) "Ritmo aggressivo: va bene solo con molto grasso da perdere." else "Ritmo consigliato dagli studi per mantenere il muscolo.",
                    color = V.sub, fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
private fun TrainingStep(p: Profile, on: (Profile) -> Unit) {
    StepTitle("Come ti alleni?", "Il programma si adatta a livello, attrezzatura e giorni disponibili.")
    Text("Esperienza", color = V.sub, fontSize = 13.sp)
    Spacer(Modifier.height(6.dp))
    Experience.entries.forEach { e -> OptionCard(e.label, e.blurb, p.experience == e) { on(p.copy(experience = e)) } }
    Spacer(Modifier.height(10.dp))
    Text("Attrezzatura", color = V.sub, fontSize = 13.sp)
    Spacer(Modifier.height(6.dp))
    Segmented(Equipment.entries.map { it.label }, p.equipment.ordinal) { on(p.copy(equipment = Equipment.entries[it])) }
    Spacer(Modifier.height(12.dp))
    OutlinedTextField(p.sport, { on(p.copy(sport = it.take(24))) }, label = { Text("Pratichi uno sport? (es. judo, calcio)") }, singleLine = true,
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp))
    if (p.sport.isNotBlank()) Text("Lo conto come allenamento vero: la settimana parte da sport lun/mer/ven, calisthenics il giovedì, forza il sabato. La cambi quando vuoi da Allena.",
        color = V.mint, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    Spacer(Modifier.height(14.dp))
    Stepper("Allenamenti a settimana", "${p.daysPerWeek}", { on(p.copy(daysPerWeek = (p.daysPerWeek - 1).coerceAtLeast(2))) }, { on(p.copy(daysPerWeek = (p.daysPerWeek + 1).coerceAtMost(6))) })
    Text(Training.splitBlurb(p.daysPerWeek), color = V.mint, fontSize = 13.sp)
}

@Composable
private fun Summary(p: Profile) {
    val data = AppData(profile = p)
    val t = Coach.targets(data)
    StepTitle("Il tuo piano", "Ecco cosa ha calcolato il coach e perché.")
    Glass(Modifier.fillMaxWidth(), brush = V.hero) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${t.kcal}", color = V.text, fontSize = 40.sp, fontWeight = FontWeight.Black)
                Text("kcal al giorno", color = V.sub)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("P ${t.protein} g", color = V.protein, fontWeight = FontWeight.Bold)
                Text("C ${t.carbs} g", color = V.carbs, fontWeight = FontWeight.Bold)
                Text("G ${t.fat} g", color = V.fat, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("Fibre ${t.fiber} g · Acqua ${"%.1f".format(t.waterMl / 1000.0)} L · ${t.steps} passi · Sonno 7–9 h", color = V.sub, fontSize = 13.sp)
    }
    Spacer(Modifier.height(12.dp))
    Glass(Modifier.fillMaxWidth()) {
        Text("Il ragionamento", color = V.mint, fontWeight = FontWeight.Bold)
        t.why.forEach { (line, src) ->
            Spacer(Modifier.height(8.dp))
            Text("• $line", color = V.text, fontSize = 14.sp)
            Evidence.get(src)?.let { Text(it.citation, color = V.sub, fontSize = 11.sp) }
        }
        Spacer(Modifier.height(8.dp))
        Text("• Dopo 2 settimane di dati, il coach impara il tuo vero fabbisogno dal peso e dal diario e ricalcola tutto da solo.", color = V.text, fontSize = 14.sp)
    }
    Spacer(Modifier.height(12.dp))
    Glass(Modifier.fillMaxWidth()) {
        Text("Allenamento: ${p.daysPerWeek} giorni · ${p.equipment.label}", color = V.mint, fontWeight = FontWeight.Bold)
        Text(Training.splitBlurb(p.daysPerWeek), color = V.text, fontSize = 14.sp)
        Text("Progressione doppia, 1–3 ripetizioni dal cedimento, scarico ogni 6 settimane.", color = V.sub, fontSize = 13.sp)
    }
}

@Composable
fun StepTitle(title: String, sub: String?) {
    Text(title, color = V.text, fontSize = 26.sp, fontWeight = FontWeight.Black, lineHeight = 31.sp)
    if (sub != null) Text(sub, color = V.sub, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp))
    Spacer(Modifier.height(18.dp))
}

@Composable
fun Choice(title: String, sub: String, options: List<Pair<String, String>>, selected: Int, onPick: (Int) -> Unit) {
    StepTitle(title, sub)
    options.forEachIndexed { i, (t, b) -> OptionCard(t, b, i == selected) { onPick(i) } }
}

@Composable
fun OptionCard(title: String, blurb: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(22.dp))
            .background(if (selected) V.mint.copy(alpha = 0.14f) else androidx.compose.ui.graphics.Color(0x12FFFFFF))
            .border(1.5.dp, if (selected) V.mint else V.line, RoundedCornerShape(22.dp))
            .clickable(onClick = onClick).padding(16.dp)
    ) {
        Text(title, color = if (selected) V.mint else V.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(blurb, color = V.sub, fontSize = 13.sp)
    }
}

@Composable
fun Segmented(options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(androidx.compose.ui.graphics.Color(0x12FFFFFF)).padding(4.dp)) {
        options.forEachIndexed { i, o ->
            Box(
                Modifier.weight(1f).clip(CircleShape).background(if (i == selected) V.mint else Color.Transparent).clickable { onPick(i) }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) { Text(o, color = if (i == selected) Color(0xFF07131A) else V.text, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
        }
    }
}

@Composable
fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(22.dp)).background(androidx.compose.ui.graphics.Color(0x12FFFFFF)).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = V.sub, fontSize = 12.sp)
            Text(value, color = V.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        RoundBtn("−", onMinus)
        Spacer(Modifier.width(10.dp))
        RoundBtn("+", onPlus)
    }
}

@Composable
fun RoundBtn(label: String, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color(0x1FFFFFFF)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = V.mint, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}
