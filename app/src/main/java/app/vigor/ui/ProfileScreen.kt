package app.vigor.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.vigor.AppViewModel
import app.vigor.BuildConfig
import app.vigor.Updater
import app.vigor.data.AppData
import app.vigor.game.Rpg
import app.vigor.game.Stat
import kotlin.math.roundToInt

/** Sport, kit, exercises to leave out and free notes the AI coach always reads. */
@Composable
private fun TrainingSetupCard(vm: AppViewModel, data: AppData) {
    val p = data.profile
    var sport by remember(p.sport) { mutableStateOf(p.sport) }
    var notes by remember(p.coachNotes) { mutableStateOf(p.coachNotes) }
    var showAvoid by remember { mutableStateOf(false) }
    Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { IconBadge(PixelIcon.SWORD, V.ember, 34.dp); Spacer(Modifier.width(12.dp)); Text("Il mio allenamento", color = V.text, fontFamily = Px, fontSize = 16.sp) }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(sport, { sport = it.take(24) }, Modifier.fillMaxWidth(), label = { Text("Sport (es. judo)") }, singleLine = true, shape = RoundedCornerShape(18.dp))
        Spacer(Modifier.height(10.dp))
        Text("Attrezzatura che hai", color = V.sub, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        val gear = listOf("backpack" to "Zaino caricabile", "gripper" to "Hand gripper", "bar" to "Sbarra (parco)", "dips" to "Parallele (parco)")
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            gear.forEach { (id, label) ->
                val on = id in p.gear
                Text(label.uppercase(), color = if (on) V.text else V.sub, fontFamily = Px, fontSize = 11.sp,
                    modifier = Modifier.clip(SmallShape).background(if (on) V.mint.copy(alpha = 0.22f) else Color(0x14FFFFFF))
                        .clickable { vm.updateProfile(p.copy(gear = if (on) p.gear - id else p.gear + id)) }.padding(horizontal = 10.dp, vertical = 7.dp))
            }
        }
        if ("backpack" in p.gear) {
            Spacer(Modifier.height(6.dp))
            StepRow("Peso massimo dello zaino", if (p.maxBackpackKg > 0) "${p.maxBackpackKg.fmt1()} kg" else "non impostato",
                { vm.updateProfile(p.copy(maxBackpackKg = (p.maxBackpackKg - 1).coerceAtLeast(0.0))) }, { vm.updateProfile(p.copy(maxBackpackKg = (p.maxBackpackKg + 1).coerceAtMost(60.0))) })
            Text("Arrivato qui il coach non aggiunge altri kg: quando diventa facile passa a una variante più dura.", color = V.faint, fontSize = 11.sp)
        }
        Spacer(Modifier.height(10.dp))
        Text("Esercizi esclusi: ${p.avoidExercises.size}" + if (showAvoid) "" else "  > MODIFICA", color = V.mint, fontSize = 12.sp, fontFamily = Px,
            modifier = Modifier.clickable { showAvoid = !showAvoid })
        if (showAvoid) {
            Spacer(Modifier.height(6.dp))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                app.vigor.science.Training.home.values.filterNot { it.mobility }.forEach { e ->
                    val off = e.id in p.avoidExercises
                    Text(e.name, color = if (off) V.red else V.sub, fontSize = 11.sp,
                        modifier = Modifier.clip(SmallShape).background(if (off) V.red.copy(alpha = 0.16f) else Color(0x0FFFFFFF))
                            .clickable { vm.updateProfile(p.copy(avoidExercises = if (off) p.avoidExercises - e.id else p.avoidExercises + e.id)) }.padding(horizontal = 8.dp, vertical = 6.dp))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("Note per il coach", color = V.sub, fontSize = 12.sp)
        Text("Appunti liberi, letti solo dalla chat AI opzionale. Per orari ed esami usa la scheda qui sotto.", color = V.faint, fontSize = 11.sp)
        OutlinedTextField(notes, { notes = it.take(4000) }, Modifier.fillMaxWidth().padding(top = 6.dp), minLines = 3, maxLines = 10, shape = RoundedCornerShape(18.dp),
            placeholder = { Text("Es. Preferisco allenarmi la sera. Vorrei migliorare la mobilità.") })
        Pill("Salva", Modifier.fillMaxWidth().padding(top = 10.dp), enabled = sport.trim() != p.sport || notes != p.coachNotes, icon = PixelIcon.CHECK) {
            vm.updateProfile(p.copy(sport = sport.trim(), coachNotes = notes))
        }
    }
}

@Composable
fun ProfileScreen(vm: AppViewModel, data: AppData, onEditProfile: () -> Unit) {
    val progress by vm.updateProgress.collectAsState()
    var key by remember { mutableStateOf(data.settings.apiKey) }
    var confirmReset by remember { mutableStateOf(false) }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.refreshOnOpen() }
    LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
        item { ScreenHeader("Profilo", overline = "La tua scheda da eroe") }
        item { HunterCard(data, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
        item {
            Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                Overline("Statistiche")
                Text("Il tuo profilo da eroe", color = V.text, fontFamily = Px, fontSize = 17.sp)
                val vals = Stat.entries.map { Rpg.stat(data.rpg, it) }
                val max = vals.max().coerceAtLeast(10)
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Radar(Stat.entries.map { it.label }, vals.map { it.toFloat() / max }, V.mint, size = 250.dp, valueLabels = vals.map { "$it" })
                }
                Text("Forza: allenamenti · Resistenza: passi, cardio, fotocamera · Disciplina: diario e costanza · Vitalità: sonno e acqua", color = V.sub, fontSize = 11.sp, lineHeight = 15.sp)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip("serie record", "${data.rpg.bestStreak} gg", V.ember, Modifier.weight(1f))
                    StatChip("allenamenti", "${data.workouts.size}", V.mint, Modifier.weight(1f))
                    StatChip("forzieri", "${data.rpg.chests}", V.gold, Modifier.weight(1f))
                }
                if (data.rpg.chests > 0) Pill("Apri un forziere", Modifier.fillMaxWidth().padding(top = 10.dp), V.gold, icon = PixelIcon.CHEST) { vm.openChest() }
                if (data.rpg.titles.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        data.rpg.titles.takeLast(3).forEach { tt ->
                            Row(Modifier.clip(SmallShape).background(V.gold.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                PixelSprite(PixelIcon.CROWN, V.gold, 14.dp)
                                Text(" $tt", color = V.text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
        item {
            val p = data.profile
            Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), onClick = onEditProfile) {
                Row(verticalAlignment = Alignment.CenterVertically) { IconBadge(PixelIcon.SCROLL, V.mint, 34.dp); Spacer(Modifier.width(12.dp)); Text("Il tuo piano", color = V.text, fontFamily = Px, fontSize = 16.sp) }
                Spacer(Modifier.height(8.dp))
                Text("${p.sex.label}, ${p.age} anni, ${p.heightCm.roundToInt()} cm, ${p.weightKg.fmt1()} kg → ${p.targetWeightKg.fmt1()} kg", color = V.sub, fontSize = 13.sp)
                Text("${p.goal.label} · ${p.activity.label} · ${p.experience.label} · ${p.equipment.label} · ${p.daysPerWeek} giorni", color = V.sub, fontSize = 13.sp)
                Text("Tocca per modificare", color = V.mint, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item { TrainingSetupCard(vm, data) }
        item { TimetableCard(vm, data) }
        item { CoachMessagesCard(vm, data) }
        item { BackupCard(vm, data) }
        item { HealthConnectCard(vm, data, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
        item {
            Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { IconBadge(PixelIcon.CRYSTAL, V.purple, 34.dp); Spacer(Modifier.width(12.dp)); Text("Coach AI (opzionale)", color = V.text, fontFamily = Px, fontSize = 16.sp) }
                Spacer(Modifier.height(8.dp))
                Text("Con una chiave API di Claude puoi fotografare i piatti e chattare con il coach. La chiave resta solo su questo telefono e viene inviata solo ad Anthropic.", color = V.sub, fontSize = 12.sp)
                OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth().padding(vertical = 8.dp), label = { Text("Chiave API (sk-ant-…)") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Salva chiave", Modifier.weight(1f), enabled = key != data.settings.apiKey) { vm.setApiKey(key) }
                    if (data.settings.apiKey.isNotBlank()) Pill("Rimuovi", color = V.red, filled = false) { key = ""; vm.setApiKey("") }
                }
                Spacer(Modifier.height(10.dp))
                Text("Modello", color = V.sub, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                val models = listOf("claude-opus-5-5" to "Opus (migliore)", "claude-sonnet-5-5" to "Sonnet (veloce)", "claude-haiku-5-5" to "Haiku (economico)")
                Segmented(models.map { it.second }, models.indexOfFirst { it.first == data.settings.aiModel }.coerceAtLeast(0)) { vm.setModel(models[it].first) }
            }
        }
        item {
            Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { IconBadge(PixelIcon.GEAR, V.blue, 34.dp); Spacer(Modifier.width(12.dp)); Text("Aggiornamenti automatici", color = V.text, fontFamily = Px, fontSize = 16.sp) }
                Spacer(Modifier.height(8.dp))
                Text("Versione ${BuildConfig.VERSION_NAME} · conoscenze coach v${vm.params.value.version}. Vigor controlla da sola ogni 12 ore nuove versioni dell'app e nuovi parametri del coach.", color = V.sub, fontSize = 12.sp)
                val upd = Updater.parse(data.settings.availableUpdate)
                Spacer(Modifier.height(10.dp))
                when {
                    progress != null -> {
                        Text("Download… ${((progress ?: 0f) * 100).roundToInt()}%", color = V.mint)
                        Bar(progress ?: 0f, V.mint, Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                    upd != null -> {
                        Text("Disponibile la versione ${upd.version}", color = V.mint, fontWeight = FontWeight.Bold)
                        if (upd.notes.isNotBlank()) Text(upd.notes, color = V.sub, fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp))
                        Pill("Installa aggiornamento", Modifier.fillMaxWidth()) { vm.installUpdate() }
                    }
                    else -> Pill("Controlla ora", Modifier.fillMaxWidth(), filled = false) { vm.checkUpdate() }
                }
            }
        }
        item {
            Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { IconBadge(PixelIcon.KEY, V.gold, 34.dp); Spacer(Modifier.width(12.dp)); Text("Permessi", color = V.text, fontFamily = Px, fontSize = 16.sp) }
                Spacer(Modifier.height(8.dp))
                Text("Contapassi (attività fisica) e notifiche per aggiornamenti e promemoria.", color = V.sub, fontSize = 12.sp)
                Pill("Concedi permessi", Modifier.fillMaxWidth().padding(top = 8.dp), V.blue, filled = false) {
                    val list = mutableListOf(Manifest.permission.ACTIVITY_RECOGNITION)
                    if (Build.VERSION.SDK_INT >= 33) list += Manifest.permission.POST_NOTIFICATIONS
                    perms.launch(list.toTypedArray())
                }
            }
        }
        item {
            Column(Modifier.padding(16.dp)) {
                if (!confirmReset) Pill("Cancella tutti i dati", Modifier.fillMaxWidth(), V.red, filled = false) { confirmReset = true }
                else {
                    Text("Sicuro? Diario, allenamenti, livelli e compagna verranno cancellati per sempre.", color = V.red, fontSize = 13.sp)
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Annulla", Modifier.weight(1f), V.sub, filled = false) { confirmReset = false }
                        Pill("Cancella", Modifier.weight(1f), V.red) { vm.resetAll(); confirmReset = false }
                    }
                }
                Text("Vigor non sostituisce il parere di un medico o di un dietista. In caso di patologie, gravidanza o disturbi alimentari rivolgiti a un professionista.",
                    color = V.sub, fontSize = 11.sp, modifier = Modifier.padding(top = 14.dp))
            }
        }
    }
}
