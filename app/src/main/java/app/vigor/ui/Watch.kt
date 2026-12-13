package app.vigor.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import app.vigor.AppViewModel
import app.vigor.data.AppData
import app.vigor.data.Health
import java.text.DateFormat
import java.util.Date

/** Profile card: connect Samsung Health (Galaxy Watch) through Health Connect. */
@Composable
fun HealthConnectCard(vm: AppViewModel, data: AppData, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val status by vm.healthStatus.collectAsState()
    LaunchedEffect(Unit) { vm.syncHealth(manual = false) }
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { vm.syncHealth(manual = true) }
    Glass(modifier.fillMaxWidth(), edge = if (status == Health.Status.CONNECTED) darken(V.mint, 0.3f) else V.edge) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(PixelIcon.WATCH, V.mint, 34.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Samsung Health", color = V.text, fontFamily = Px, fontSize = 15.sp)
                Text(when (status) {
                    Health.Status.CONNECTED -> "Collegato · Galaxy Watch"
                    Health.Status.NEEDS_PERMISSION -> "Da collegare"
                    Health.Status.NEEDS_UPDATE -> "Health Connect da aggiornare"
                    Health.Status.UNAVAILABLE -> "Health Connect non disponibile"
                    null -> "Controllo…"
                }, color = if (status == Health.Status.CONNECTED) V.mint else V.sub, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Passi, sonno, allenamenti, battito a riposo e peso arrivano dal tuo Galaxy Watch tramite Health Connect. " +
                "Vigor li legge soltanto: non scrive nulla e i dati restano sul telefono.",
            color = V.sub, fontSize = 12.sp, lineHeight = 17.sp
        )
        Spacer(Modifier.height(10.dp))
        when (status) {
            Health.Status.CONNECTED -> {
                if (data.settings.lastHealthSync > 0) Text("Ultima sincronizzazione: " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(data.settings.lastHealthSync)),
                    color = V.faint, fontSize = 11.sp, modifier = Modifier.padding(bottom = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Sincronizza", Modifier.weight(1f), V.mint, icon = PixelIcon.WATCH) { vm.syncHealth(true) }
                    Pill("Permessi", Modifier.weight(1f), V.mint, filled = false) { ask.launch(Health.permissions) }
                }
            }
            Health.Status.NEEDS_PERMISSION -> {
                Steps("1. In Samsung Health: Impostazioni → Health Connect → consenti a Samsung Health di condividere passi, sonno, esercizio, battito e peso.",
                    "2. Qui sotto tocca Collega e consenti a Vigor di leggerli.")
                Pill("Collega", Modifier.fillMaxWidth(), V.mint, icon = PixelIcon.WATCH) { ask.launch(Health.permissions) }
            }
            Health.Status.NEEDS_UPDATE -> Pill("Aggiorna Health Connect", Modifier.fillMaxWidth(), V.gold) {
                try { ctx.startActivity(Health.installIntent()) } catch (_: ActivityNotFoundException) {}
            }
            else -> {}
        }
        if (status == Health.Status.CONNECTED || status == Health.Status.NEEDS_PERMISSION)
            Text("> APRI HEALTH CONNECT", color = V.faint, fontSize = 10.sp, fontFamily = Px,
                modifier = Modifier.padding(top = 10.dp).clickableNoRipple { try { ctx.startActivity(Health.settingsIntent()) } catch (_: ActivityNotFoundException) {} })
    }
}

@Composable
private fun Steps(vararg lines: String) {
    Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        lines.forEach { Text(it, color = V.text, fontSize = 12.sp, lineHeight = 17.sp) }
    }
}

/** Today card: what the watch measured. Shown once Samsung Health is connected. */
@Composable
fun WatchTodayCard(data: AppData, modifier: Modifier = Modifier) {
    val day = data.day()
    if (data.settings.lastHealthSync == 0L) return
    Glass(modifier.fillMaxWidth()) {
        Overline("Dal tuo Galaxy Watch", color = V.mint)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WatchStat(PixelIcon.HEARTBEAT, V.red, if (day.restingHr > 0) "${day.restingHr}" else "--", "bpm a riposo", Modifier.weight(1f))
            WatchStat(PixelIcon.FLAME, V.ember, if (day.activeKcal > 0) "${day.activeKcal}" else "--", "kcal attive", Modifier.weight(1f))
            WatchStat(PixelIcon.SWORD, V.mint, "${day.watchExerciseMin}", "min allenamento", Modifier.weight(1f))
        }
        if (day.exercises.isNotEmpty()) Text("Oggi: " + day.exercises.joinToString(" · "), color = V.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        // Trackers overestimate burned calories, so they are shown but never added to the food budget:
        // the coach learns real expenditure from intake and weight instead.
        Text("Le kcal attive sono indicative: il tuo budget lo calcola il coach dai dati reali di peso e pasti.",
            color = V.faint, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun WatchStat(icon: PixelIcon, tint: androidx.compose.ui.graphics.Color, value: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        IconBadge(icon, tint, 36.dp)
        Spacer(Modifier.height(6.dp))
        Text(value, color = V.text, fontFamily = Px, fontSize = 18.sp)
        Text(label, color = V.sub, fontSize = 10.sp)
    }
}

@Composable
private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.then(Modifier.clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, onClick = onClick))
