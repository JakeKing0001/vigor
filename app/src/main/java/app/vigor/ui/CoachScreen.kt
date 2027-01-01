package app.vigor.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.vigor.AppViewModel
import app.vigor.data.AppData
import app.vigor.science.Advisor
import app.vigor.science.Evidence
import app.vigor.science.Targets
import kotlin.math.roundToInt

@Composable
fun CoachScreen(vm: AppViewModel, data: AppData, t: Targets) {
    var tab by remember { mutableStateOf(0) }
    val busy by vm.aiBusy.collectAsState()
    var input by remember { mutableStateOf("") }
    LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
        item { ScreenHeader("Coach", "Nutrizionista e personal trainer, basato sugli studi", overline = "Conoscenze v${vm.params.value.version}") }
        item { Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { Segmented(listOf("Consigli", "Chiedi", "Le basi"), tab) { tab = it } } }
        when (tab) {
            0 -> {
                item { WeekReportCard(vm, data) }
                item { MetabolismCard(data, t, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
                val advice = Advisor.advise(data, t, vm.params.value)
                items(advice.size) { i -> AdviceCard(advice[i], Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
            }
            1 -> {
                if (data.settings.apiKey.isBlank()) item {
                    Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                        IconBadge(PixelIcon.KEY, V.gold, 36.dp)
                        Spacer(Modifier.height(10.dp))
                        Text("Chat con il coach AI", color = V.text, fontWeight = FontWeight.Bold)
                        Text("Per le risposte libere e l'analisi delle foto serve una chiave API di Claude (console.anthropic.com). Inseriscila in Profilo → Coach AI. Tutto il resto dell'app funziona offline.", color = V.sub, fontSize = 13.sp)
                    }
                }
                if (data.chat.isEmpty()) item {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Prova a chiedere:", color = V.sub, fontSize = 13.sp)
                        listOf(
                            "Cosa mangio stasera per chiudere le proteine?",
                            "Perché le mie calorie sono queste?",
                            "Ho poco tempo oggi: come accorcio l'allenamento?",
                            "Il peso è fermo, cosa cambio?"
                        ).forEach { q ->
                            Row(Modifier.fillMaxWidth().clip(SmallShape).background(Color(0x12FFFFFF)).clickable { vm.sendChat(q) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                PixelSprite(PixelIcon.SCROLL, V.blue, 20.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(q, color = V.text, fontSize = 14.sp)
                            }
                        }
                    }
                }
                items(data.chat.size) { i ->
                    val m = data.chat[i]
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Bottom) {
                        if (!m.fromUser) { IconBadge(PixelIcon.CRYSTAL, V.mint, 30.dp); Spacer(Modifier.width(8.dp)) }
                        Text(m.text, color = if (m.fromUser) Color(0xFF07131A) else V.text, fontSize = 14.sp, lineHeight = 20.sp,
                            modifier = Modifier.widthIn(max = 300.dp)
                                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = if (m.fromUser) 22.dp else 6.dp, bottomEnd = if (m.fromUser) 6.dp else 22.dp))
                                .background(if (m.fromUser) Brush.verticalGradient(listOf(V.mint, V.mint.copy(alpha = 0.85f))) else Brush.verticalGradient(listOf(Color(0x1FFFFFFF), Color(0x12FFFFFF)))).padding(14.dp))
                    }
                }
                if (busy) item {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = V.mint, strokeWidth = 3.dp)
                        Spacer(Modifier.width(10.dp)); Text("Il coach sta ragionando…", color = V.sub)
                    }
                }
                item {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(input, { input = it }, Modifier.weight(1f), placeholder = { Text("Scrivi al coach…") }, shape = RoundedCornerShape(22.dp), maxLines = 4)
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.size(50.dp).clip(SmallShape).background(if (input.isNotBlank() && !busy) V.mint else Color(0x1AFFFFFF))
                            .clickable(enabled = input.isNotBlank() && !busy) { vm.sendChat(input); input = "" }, contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Rounded.Send, "Invia", tint = if (input.isNotBlank() && !busy) Color(0xFF07131A) else V.faint)
                        }
                    }
                    if (data.chat.isNotEmpty()) Pill("Nuova conversazione", Modifier.padding(horizontal = 16.dp), V.sub, filled = false) { vm.clearChat() }
                }
            }
            else -> {
                item {
                    Text("Ogni numero e consiglio dell'app nasce da queste fonti. Le conoscenze del coach si aggiornano da sole (versione ${vm.params.value.version}).",
                        color = V.sub, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
                }
                Evidence.sources.groupBy { it.topic }.forEach { (topic, list) ->
                    item { Title(topic, Modifier.padding(horizontal = 22.dp)) }
                    items(list.size) { i ->
                        val s = list[i]
                        Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), padding = 14.dp) {
                            Row {
                                PixelSprite(PixelIcon.BOOK, V.gold, 18.dp)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(s.claim, color = V.text, fontSize = 14.sp, lineHeight = 19.sp)
                                    Text(s.citation, color = V.sub, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 6.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MetabolismCard(data: AppData, t: Targets, modifier: Modifier = Modifier) {
    val e = t.energy
    Glass(modifier.fillMaxWidth(), brush = V.hero, padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Overline("Il tuo metabolismo", color = V.mint)
                Text("${e.tdee.roundToInt()} kcal", color = V.text, fontSize = 30.sp, fontFamily = Px, letterSpacing = (-0.5).sp)
                Text("bruciate in un giorno tipo", color = V.sub, fontSize = 12.sp)
            }
            Ring(e.confidence.toFloat(), V.mint, 74.dp, 8.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${(e.confidence * 100).roundToInt()}%", color = V.text, fontFamily = Px, fontSize = 15.sp)
                    Text("appreso", color = V.sub, fontSize = 9.sp)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        // One scale for all three: what the body burns at rest, in total, and what you eat
        val top = maxOf(e.tdee, e.formulaTdee, t.kcal.toDouble())
        EnergyBar("A riposo (basale)", e.bmr, top, V.blue)
        EnergyBar(if (e.observedTdee != null) "Totale, dai tuoi dati" else "Totale, da formula", e.tdee, top, V.purple)
        EnergyBar("Il tuo obiettivo", t.kcal.toDouble(), top, V.mint)
        Spacer(Modifier.height(10.dp))
        val diff = t.kcal - e.tdee
        Text(
            (if (diff < -20) "Deficit di ${(-diff).roundToInt()} kcal al giorno. " else if (diff > 20) "Surplus di ${diff.roundToInt()} kcal al giorno. " else "Mantenimento. ") +
            if (e.observedTdee == null) "Registra pasti e peso per 2 settimane (${e.loggedDays}/14): poi il coach misura il tuo vero fabbisogno."
            else "Il fabbisogno si aggiorna ogni giorno dai tuoi dati.",
            color = V.text, fontSize = 13.sp, lineHeight = 18.sp
        )
    }
}

@Composable
private fun EnergyBar(label: String, kcal: Double, top: Double, color: Color) {
    Column(Modifier.padding(vertical = 5.dp)) {
        Row {
            Text(label, color = V.sub, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("${kcal.roundToInt()}", color = V.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(4.dp))
        Bar((kcal / top).toFloat(), color, Modifier.fillMaxWidth(), 10.dp)
    }
}
