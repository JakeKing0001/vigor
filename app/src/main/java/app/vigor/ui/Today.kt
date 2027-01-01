package app.vigor.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Egg
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.vigor.AppViewModel
import app.vigor.data.AppData
import app.vigor.data.today
import app.vigor.game.Companion
import app.vigor.game.Quest
import app.vigor.game.Rpg
import app.vigor.science.Advisor
import app.vigor.science.Targets
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun TodayScreen(vm: AppViewModel, data: AppData, t: Targets, onOpenTrain: () -> Unit, onOpenDiary: () -> Unit) {
    val quests = Rpg.quests(data, t)
    val claimed = data.day().questsClaimed
    val advice = Advisor.advise(data, t, vm.params.value)
    val mood = Companion.mood(data, quests.count { it.done }, quests.size)
    val pad = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
    LazyColumn(contentPadding = PaddingValues(bottom = 120.dp)) {
        item {
            val date = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN))
            ScreenHeader("Ciao ${data.profile.name.ifBlank { "campione" }}", overline = date)
        }
        item { MorningCard(vm, data, onOpenTrain) }
        item { SportYesterdayCard(vm, data) }
        item { Reveal(0) { EnergyHero(data, t, pad, onOpenDiary) } }
        item { Reveal(1) { HunterCard(data, pad) } }
        item {
            Reveal(2) {
                Row(pad, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val w = data.weights.lastOrNull()?.kg ?: data.profile.weightKg
                    StatTile("Peso medio", "${w.fmt1()} kg", PixelIcon.KETTLEBELL, V.purple, Modifier.weight(1f), ChartData.weightSpark(data))
                    StatTile("Passi", "%,d".format(data.day().steps).replace(',', '.'), PixelIcon.BOOT, V.mint, Modifier.weight(1f),
                        sub = "di ${t.steps}")
                    StatTile("Serie", "${data.rpg.streak} gg", PixelIcon.FLAME, V.ember, Modifier.weight(1f),
                        sub = "record ${data.rpg.bestStreak}")
                }
            }
        }
        item { Reveal(3) { CompanionCard(data, mood, pad) } }
        item {
            Reveal(4) {
                Glass(pad.fillMaxWidth()) {
                    val (labels, values) = ChartData.kcalLastDays(data)
                    val logged = values.filter { it > 0 }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) {
                            Overline("Ultimi 7 giorni")
                            Text("Calorie", color = V.text, fontSize = 18.sp, fontFamily = Px)
                        }
                        if (logged.isNotEmpty()) Column(horizontalAlignment = Alignment.End) {
                            Text("${logged.average().roundToInt()}", color = V.text, fontSize = 20.sp, fontFamily = Px)
                            Text("media kcal", color = V.sub, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    ColumnChart(labels, values, V.mint, target = t.kcal.toDouble(), unit = " kcal")
                }
            }
        }
        item { Reveal(5) { QuestLog(vm, quests, claimed, pad, onOpenTrain) } }
        item { Reveal(6) { RaidCard(vm, data, pad) } }
        item { Reveal(7) { BodyCard(vm, data, t, pad) } }
        item { WatchTodayCard(data, pad) }
        if (data.profile.fastingHours > 0 || data.fast.startMillis > 0) item { FastingCard(vm, data, pad) }
        item { Title("Il coach dice", Modifier.padding(horizontal = 22.dp), "Ragionamenti dagli studi: tocca per la fonte") }
        items(minOf(4, advice.size)) { i -> AdviceCard(advice[i], Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) }
    }
}

@Composable
private fun EnergyHero(data: AppData, t: Targets, modifier: Modifier, onClick: () -> Unit) {
    val food = data.foodOn(today())
    val kcal = food.sumOf { it.kcal }
    val left = (t.kcal - kcal).roundToInt()
    Glass(modifier.fillMaxWidth(), brush = V.hero, padding = 20.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring((kcal / t.kcal).toFloat(), V.mint, 148.dp, 14.dp, brush = Brush.sweepGradient(listOf(V.blue, V.mint, V.blue))) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CountUp(kotlin.math.abs(left), 32.sp)
                    Text(if (left >= 0) "kcal rimaste" else "kcal in più", color = V.sub, fontSize = 11.sp)
                }
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MacroBar("Proteine", food.sumOf { it.protein }, t.protein, V.protein)
                MacroBar("Carboidrati", food.sumOf { it.carbs }, t.carbs, V.carbs)
                MacroBar("Grassi", food.sumOf { it.fat }, t.fat, V.fat)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeroFact("Mangiate", "${kcal.roundToInt()}", Modifier.weight(1f))
            HeroFact("Obiettivo", "${t.kcal}", Modifier.weight(1f))
            HeroFact("Fibre", "${food.sumOf { it.fiber }.roundToInt()}/${t.fiber} g", Modifier.weight(1f))
        }
    }
}

@Composable
private fun HeroFact(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(SmallShape).background(Color(0x14FFFFFF)).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(value, color = V.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(label, color = V.sub, fontSize = 11.sp)
    }
}

/** Rank crest: a pixel shield in the rank colour with the rank letter on it. */
@Composable
fun RankEmblem(letter: String, color: Color, size: Dp = 62.dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val crest = listOf(
                "..oooooooooooo..", ".obbbbbbbbbbbao.", "obbaaaaaaaaaaaco", "obaaaaaaaaaaaaco", "obaaaaaaaaaaaaco",
                "oaaaaaaaaaaaaaco", "oaaaaaaaaaaaaaco", "oaaaaaaaaaaaaaco", "oaaaaaaaaaaaaaco", ".oaaaaaaaaaaaco.",
                ".oaaaaaaaaaaaco.", "..oaaaaaaaaaco..", "...oaaaaaaaco...", "....oaaaaaco....", ".....oacco......", "......oooo......"
            )
            val (px, o) = pixelFit(16, 16)
            sprite(crest, darken(color, 0.35f), o, px)
        }
        Text(letter, color = V.text, fontFamily = Px, fontSize = (size.value * 0.4f).sp, modifier = Modifier.padding(bottom = (size.value * 0.08f).dp))
    }
}

@Composable
fun HunterCard(data: AppData, modifier: Modifier = Modifier) {
    val level = Rpg.level(data.rpg.xp)
    val rank = Rpg.rank(level)
    val rc = Color(rank.color)
    Glass(modifier.fillMaxWidth(), padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RankEmblem(rank.letter, rc)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Overline("Rango ${rank.letter} · ${data.rpg.titles.lastOrNull() ?: rank.name}")
                Text("Livello $level", color = V.text, fontFamily = Px, fontSize = 22.sp)
                Spacer(Modifier.height(8.dp))
                Bar(Rpg.levelProgress(data.rpg.xp), rc, Modifier.fillMaxWidth(), 8.dp, Brush.horizontalGradient(listOf(rc.copy(alpha = 0.6f), rc, Color.White.copy(alpha = 0.9f))))
                Text("${data.rpg.xp - Rpg.xpFor(level)} / ${Rpg.xpFor(level + 1) - Rpg.xpFor(level)} XP al livello ${level + 1}", color = V.sub, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp))
            }
        }
    }
}

@Composable
private fun CompanionCard(data: AppData, mood: Companion.Mood, modifier: Modifier) {
    val st = Companion.stage(data.rpg.petXp)
    val next = Companion.nextStage(data.rpg.petXp)
    Glass(modifier.fillMaxWidth(), brush = V.heroWarm, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EmberPet(data.rpg.petXp, mood, 116.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Overline("La tua compagna", color = V.gold)
                Text("Ember · ${st.name}", color = V.text, fontFamily = Px, fontSize = 18.sp)
                Spacer(Modifier.height(6.dp))
                Text(mood.line, color = V.text, fontSize = 13.sp, lineHeight = 18.sp,
                    modifier = Modifier.clip(SmallShape).background(Color(0x1FFFFFFF)).padding(horizontal = 12.dp, vertical = 8.dp))
                if (next != null) {
                    Spacer(Modifier.height(10.dp))
                    Bar(((data.rpg.petXp - st.minXp).toFloat() / (next.minXp - st.minXp)), V.gold, Modifier.fillMaxWidth(), 6.dp, V.emberGrad)
                    Text("${data.rpg.petXp - st.minXp}/${next.minXp - st.minXp} verso ${next.name}", color = V.sub, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

private fun questIcon(id: String): Pair<PixelIcon, Color> = when (id) {
    "workout" -> PixelIcon.DUMBBELL to V.ember
    "steps" -> PixelIcon.BOOT to V.mint
    "protein" -> PixelIcon.MEAT to V.protein
    "meals" -> PixelIcon.APPLE to V.gold
    "water" -> PixelIcon.POTION to V.blue
    "kcal" -> PixelIcon.FLAME to V.ember
    "cam" -> PixelIcon.EYE to V.purple
    "sleep" -> PixelIcon.MOON to V.purple
    else -> PixelIcon.BOOT to V.purple
}

@Composable
private fun QuestLog(vm: AppViewModel, quests: List<Quest>, claimed: List<String>, modifier: Modifier, onOpenTrain: () -> Unit) {
    Glass(modifier.fillMaxWidth(), padding = 0.dp) {
        Row(Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Overline("Missioni giornaliere")
                Text("Quest log", color = V.text, fontSize = 18.sp, fontFamily = Px)
            }
            Text("${claimed.size}/${quests.size}", color = V.text, fontFamily = Px, fontSize = 18.sp)
        }
        quests.forEachIndexed { i, q ->
            if (i > 0) Box(Modifier.padding(start = 70.dp).fillMaxWidth().height(1.dp).background(Color(0x0FFFFFFF)))
            QuestRow(q, q.id in claimed, if (q.id == "workout") onOpenTrain else null) { vm.claimQuest(q.id) }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun QuestRow(q: Quest, claimed: Boolean, onAction: (() -> Unit)?, onClaim: () -> Unit) {
    val (icon, color) = questIcon(q.id)
    val glow by animateFloatAsState(if (q.done && !claimed) 1.06f else 1f, spring(Spring.DampingRatioHighBouncy), label = "q")
    Row(
        Modifier.fillMaxWidth().then(if (!q.done && onAction != null) Modifier.clickable(onClick = onAction) else Modifier).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon, if (claimed) V.faint else color, 40.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(q.title, color = if (claimed) V.sub else V.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f, fill = false))
                if (q.bonus) Text("BONUS", color = V.purple, fontSize = 9.sp, fontFamily = Px, letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 6.dp).clip(SmallShape).background(V.purple.copy(alpha = 0.15f)).padding(horizontal = 6.dp, vertical = 2.dp))
            }
            Text("${q.detail} · +${q.xp} XP", color = V.sub, fontSize = 12.sp)
            if (!claimed) {
                Spacer(Modifier.height(6.dp))
                Bar(q.progress.toFloat(), color, Modifier.fillMaxWidth(), 5.dp)
            }
        }
        Spacer(Modifier.width(10.dp))
        when {
            claimed -> Box(Modifier.size(30.dp).clip(SmallShape).background(Color(0x14FFFFFF)), contentAlignment = Alignment.Center) {
                PixelSprite(PixelIcon.CHECK, V.sub, 18.dp)
            }
            q.done -> Pill("Riscuoti", Modifier.scale(glow), color = color, onClick = onClaim)
        }
    }
}

@Composable
private fun RaidCard(vm: AppViewModel, data: AppData, modifier: Modifier) {
    val (done, total) = Rpg.raidProgress(data)
    val claimedRaid = data.rpg.weeklyRaidClaimed == Rpg.weekId()
    Glass(modifier.fillMaxWidth(), brush = V.heroWarm) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(PixelIcon.SHIELD, V.gold, 46.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Overline("Raid settimanale", color = V.gold)
                Text("$total allenamenti in una settimana", color = V.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("Ricompensa: 2 forzieri e 300 XP", color = V.sub, fontSize = 12.sp)
            }
            if (done >= total && !claimedRaid) Pill("Riscuoti", color = V.gold) { vm.claimRaid() }
        }
        Spacer(Modifier.height(14.dp))
        // one segment per planned workout
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(total) { i ->
                Box(Modifier.weight(1f).height(10.dp).clip(SmallShape).background(if (i < done || claimedRaid) V.emberGrad else Brush.linearGradient(listOf(Color(0x1AFFFFFF), Color(0x1AFFFFFF)))))
            }
        }
        Text(if (claimedRaid) "Raid completato questa settimana" else "$done di $total completati", color = V.sub, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun BodyCard(vm: AppViewModel, data: AppData, t: Targets, modifier: Modifier) {
    val day = data.day()
    val glasses = (t.waterMl / 250).coerceIn(4, 16)
    val filled = day.waterMl / 250
    Glass(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(PixelIcon.POTION, V.blue, 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Acqua", color = V.text, fontWeight = FontWeight.Bold)
                Text("${"%.2f".format(day.waterMl / 1000.0)} di ${"%.1f".format(t.waterMl / 1000.0)} L · tocca un bicchiere", color = V.sub, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        // one potion per glass (250 ml): tap to drink, tap the last full one to undo
        val perRow = 8
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            (0 until glasses).chunked(perRow).forEach { rowIdx ->
                Row(Modifier.fillMaxWidth()) {
                    rowIdx.forEach { i ->
                        val on = i < filled
                        val s by animateFloatAsState(if (on) 1f else 0.85f, spring(Spring.DampingRatioHighBouncy), label = "g")
                        Box(Modifier.weight(1f).height(36.dp).clickable { vm.addWater(if (on && i == filled - 1) -250 else (i + 1 - filled) * 250) }, contentAlignment = Alignment.Center) {
                            PixelSprite(PixelIcon.POTION, if (on) V.blue else Color(0xFF39406A), 34.dp, Modifier.scale(s))
                        }
                    }
                    repeat(perRow - rowIdx.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().height(2.dp).background(Color(0xFF262D4A)))
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(PixelIcon.MOON, V.purple, 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Sonno", color = V.text, fontWeight = FontWeight.Bold)
                Text(if (day.sleepHours > 0) "${day.sleepHours.fmt1()} ore stanotte" + (if (day.sleepFromWatch) " · dal Watch" else "") else "Quante ore hai dormito?", color = V.sub, fontSize = 12.sp)
            }
            RoundBtn("−") { vm.setSleep((day.sleepHours.takeIf { it > 0 } ?: 7.5) - 0.5) }
            Spacer(Modifier.width(8.dp))
            RoundBtn("+") { vm.setSleep((day.sleepHours.takeIf { it > 0 } ?: 6.5) + 0.5) }
        }
        Spacer(Modifier.height(10.dp))
        // sleep as a 0–10 h scale with the 7–9 h recommended band
        Box(Modifier.fillMaxWidth().height(10.dp).clip(SmallShape).background(Color(0x14FFFFFF))) {
            Box(Modifier.fillMaxWidth(0.9f).height(10.dp).padding(start = 0.dp)) {}
            Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                drawRect(V.purple.copy(alpha = 0.22f), Offset(size.width * 0.7f, 0f), androidx.compose.ui.geometry.Size(size.width * 0.2f, size.height))
                if (day.sleepHours > 0) drawRoundRect(V.purple, size = androidx.compose.ui.geometry.Size(size.width * (day.sleepHours / 10).toFloat().coerceAtMost(1f), size.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text("0 h", color = V.faint, fontSize = 10.sp, modifier = Modifier.weight(1f))
            Text("consigliato 7–9 h", color = V.sub, fontSize = 10.sp)
            Spacer(Modifier.weight(0.15f))
            Text("10 h", color = V.faint, fontSize = 10.sp)
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("+20' cardio", Modifier.weight(1f), V.mint, filled = false, icon = PixelIcon.BOOT) { vm.addCardio(20) }
        }
    }
}

@Composable
fun FastingCard(vm: AppViewModel, data: AppData, modifier: Modifier = Modifier) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(data.fast.startMillis) { while (true) { now = System.currentTimeMillis(); delay(30_000) } }
    val f = data.fast
    val hours = data.profile.fastingHours.takeIf { it > 0 } ?: 16
    Glass(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val elapsed = if (f.startMillis > 0) (now - f.startMillis) / 3600_000.0 else 0.0
            Ring((elapsed / f.targetHours).toFloat(), V.ember, 78.dp, 9.dp, brush = Brush.sweepGradient(listOf(V.gold, V.ember, V.gold))) {
                if (f.startMillis > 0) Text("${elapsed.toInt()}:${((elapsed % 1) * 60).toInt().toString().padStart(2, '0')}", color = V.text, fontFamily = Px, fontSize = 15.sp)
                else PixelSprite(PixelIcon.HOURGLASS, V.ember, 28.dp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Overline("Digiuno $hours:${24 - hours}")
                Text(if (f.startMillis > 0) (if (elapsed >= f.targetHours) "Obiettivo raggiunto!" else "Mancano ${(f.targetHours - elapsed).roundToInt()} ore")
                else "Avvia dopo l'ultimo pasto", color = V.text, fontWeight = FontWeight.Bold)
            }
            if (f.startMillis > 0) Pill("Termina", color = V.ember) { vm.stopFast() } else Pill("Inizia", color = V.ember, filled = false) { vm.startFast(hours) }
        }
    }
}
