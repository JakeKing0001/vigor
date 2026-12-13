package app.vigor.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DinnerDining
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FreeBreakfast
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LunchDining
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.vigor.AppViewModel
import app.vigor.data.AppData
import app.vigor.data.Food
import app.vigor.data.FoodDb
import app.vigor.data.FoodEntry
import app.vigor.science.Coach
import app.vigor.science.Targets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

val MEALS = listOf("Colazione", "Pranzo", "Cena", "Spuntini")

@Composable
fun DiaryScreen(vm: AppViewModel, data: AppData, t: Targets) {
    var date by remember { mutableStateOf(LocalDate.now()) }
    var adding by remember { mutableStateOf<Int?>(null) }
    val ds = date.toString()
    val entries = data.foodOn(ds)
    if (adding != null) {
        AddFood(vm, adding!!, ds) { adding = null }
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 120.dp)) {
        item { ScreenHeader("Diario", overline = "Cibo · peso · progressi") }
        item { WeekStrip(data, t, date) { date = it } }
        item { Reveal(0) { DaySummary(entries, t, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) } }
        MEALS.forEachIndexed { mi, meal ->
            item {
                Reveal(mi + 1) { MealCard(vm, mi, meal, entries.filter { it.meal == mi }, t) { adding = mi } }
            }
        }
        item { Reveal(5) { WeightCard(vm, data, Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) } }
    }
}

/** Seven days with a small ring each: how close that day got to the calorie target. */
@Composable
private fun WeekStrip(data: AppData, t: Targets, selected: LocalDate, onPick: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    val end = if (selected.isBefore(today.minusDays(6))) selected.plusDays(3).coerceAtMost(today) else today
    val days = (6 downTo 0).map { end.minusDays(it.toLong()) }
    val byDay = data.food.groupBy { it.date }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).clip(SmallShape).clickable { onPick(selected.minusDays(7)) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.ChevronLeft, "Settimana prima", tint = V.sub)
        }
        days.forEach { d ->
            val sel = d == selected
            val kcal = byDay[d.toString()]?.sumOf { it.kcal } ?: 0.0
            Column(
                Modifier.weight(1f).padding(horizontal = 2.dp).clip(SmallShape)
                    .background(if (sel) Brush.verticalGradient(listOf(V.mint.copy(alpha = 0.22f), V.mint.copy(alpha = 0.06f))) else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)))
                    .clickable { onPick(d) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(ChartData.dayLetter(d), color = if (sel) V.text else V.sub, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Ring((kcal / t.kcal).toFloat(), V.mint, 30.dp, 3.5.dp) {
                    Text("${d.dayOfMonth}", color = if (sel) V.text else V.sub, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DaySummary(entries: List<FoodEntry>, t: Targets, modifier: Modifier) {
    val kcal = entries.sumOf { it.kcal }
    val p = entries.sumOf { it.protein }; val c = entries.sumOf { it.carbs }; val f = entries.sumOf { it.fat }
    Glass(modifier.fillMaxWidth(), brush = V.hero, padding = 20.dp) {
        Overline("Da dove vengono le calorie")
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Donut(listOf(Slice("Proteine", p * 4, V.protein), Slice("Carboidrati", c * 4, V.carbs), Slice("Grassi", f * 9, V.fat)), 132.dp, 13.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CountUp(kcal.roundToInt(), 26.sp)
                    Text("di ${t.kcal} kcal", color = V.sub, fontSize = 11.sp)
                }
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val tot = (p * 4 + c * 4 + f * 9).coerceAtLeast(1.0)
                MacroLegend("Proteine", p, t.protein, V.protein, p * 4 / tot)
                MacroLegend("Carboidrati", c, t.carbs, V.carbs, c * 4 / tot)
                MacroLegend("Grassi", f, t.fat, V.fat, f * 9 / tot)
            }
        }
    }
}

@Composable
private fun MacroLegend(label: String, g: Double, target: Int, color: Color, share: Double) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(SmallShape).background(color))
            Spacer(Modifier.width(8.dp))
            Text(label, color = V.sub, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("${(share * 100).roundToInt()}%", color = V.faint, fontSize = 11.sp)
        }
        Row(Modifier.padding(start = 18.dp), verticalAlignment = Alignment.Bottom) {
            Text("${g.roundToInt()}", color = V.text, fontSize = 17.sp, fontFamily = Px)
            Text(" / $target g", color = V.sub, fontSize = 12.sp, modifier = Modifier.padding(bottom = 1.dp))
        }
    }
}

private val mealIcons = listOf(PixelIcon.SUN, PixelIcon.APPLE, PixelIcon.MEAT, PixelIcon.COIN)
private val mealColors = listOf(V.gold, V.mint, V.purple, V.ember)
private val mealShare = listOf(0.25, 0.35, 0.30, 0.10)

@Composable
private fun MealCard(vm: AppViewModel, mi: Int, meal: String, list: List<FoodEntry>, t: Targets, onAdd: () -> Unit) {
    val kcal = list.sumOf { it.kcal }
    val suggested = (t.kcal * mealShare[mi]).roundToInt()
    Glass(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(mealIcons[mi], mealColors[mi], 44.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(meal, color = V.text, fontFamily = Px, fontSize = 16.sp)
                Text(if (list.isEmpty()) "Consigliate circa $suggested kcal" else "${kcal.roundToInt()} kcal · P ${list.sumOf { it.protein }.roundToInt()} g", color = V.sub, fontSize = 12.sp)
            }
            Box(
                Modifier.size(42.dp).clip(SmallShape).background(Brush.verticalGradient(listOf(V.mint, V.mint.copy(alpha = 0.8f)))).clickable(onClick = onAdd),
                contentAlignment = Alignment.Center
            ) { PixelSprite(PixelIcon.PLUS, darken(V.mint, 0.6f), 22.dp) }
        }
        if (list.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Bar((kcal / suggested).toFloat(), mealColors[mi], Modifier.fillMaxWidth(), 4.dp)
        }
        list.forEach { e ->
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).clip(SmallShape).background(Color(0x0FFFFFFF)), contentAlignment = Alignment.Center) {
                    PixelSprite(if (e.source == "ai") PixelIcon.EYE else PixelIcon.APPLE, V.sub, 20.dp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.name, color = V.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("${if (e.grams > 0) "${e.grams.roundToInt()} g · " else ""}P${e.protein.roundToInt()} C${e.carbs.roundToInt()} G${e.fat.roundToInt()}", color = V.sub, fontSize = 12.sp)
                }
                Text("${e.kcal.roundToInt()}", color = V.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(" kcal", color = V.sub, fontSize = 11.sp)
                IconButton({ vm.removeFood(e.id) }, Modifier.size(34.dp)) { Icon(Icons.Rounded.Close, "Elimina", tint = V.faint, modifier = Modifier.size(16.dp)) }
            }
        }
    }
}

@Composable
fun WeightCard(vm: AppViewModel, data: AppData, modifier: Modifier = Modifier) {
    var kg by remember(data.profile.weightKg) { mutableStateOf(data.weights.lastOrNull()?.kg ?: data.profile.weightKg) }
    var range by remember { mutableIntStateOf(1) }
    val ranges = listOf(30, 90, 365)
    Glass(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(PixelIcon.KETTLEBELL, V.purple, 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Peso", color = V.text, fontFamily = Px, fontSize = 16.sp)
                Text("La linea è il peso medio: ignora acqua e sale", color = V.sub, fontSize = 12.sp)
            }
        }
        val series = ChartData.weight(data, ranges[range])
        Spacer(Modifier.height(12.dp))
        Row(Modifier.clip(SmallShape).background(Color(0x0FFFFFFF)).padding(3.dp)) {
            listOf("30 g", "90 g", "1 anno").forEachIndexed { i, l ->
                Text(l, color = if (i == range) V.text else V.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(SmallShape).background(if (i == range) Color(0x24FFFFFF) else Color.Transparent).clickable { range = i }.padding(horizontal = 14.dp, vertical = 6.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        if (series != null) {
            AreaChart(series.trend, series.labels, V.purple, raw = series.raw, goal = data.profile.targetWeightKg.takeIf { it > 0 }, goalLabel = "Obiettivo", unit = " kg")
            val tr = vm.targets().energy.trendKgPerWeek
            if (tr != null) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                PixelSprite(PixelIcon.BOLT, V.purple, 18.dp)
                Spacer(Modifier.width(6.dp))
                Text("${if (tr > 0) "+" else ""}${"%.2f".format(tr)} kg a settimana", color = V.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Box(Modifier.fillMaxWidth().height(110.dp).clip(SmallShape).background(Color(0x0AFFFFFF)), contentAlignment = Alignment.Center) {
                Text("Pesati 2 volte per vedere il grafico", color = V.sub, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundBtn("−") { kg = ((kg - 0.1) * 10).roundToInt() / 10.0 }
            Text("${"%.1f".format(kg)} kg", color = V.text, fontSize = 22.sp, fontFamily = Px, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            RoundBtn("+") { kg = ((kg + 0.1) * 10).roundToInt() / 10.0 }
            Spacer(Modifier.width(12.dp))
            Pill("Salva", color = V.purple) { vm.logWeight(kg) }
        }
    }
}

@Composable
fun AddFood(vm: AppViewModel, meal: Int, date: String, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var online by remember { mutableStateOf<List<Food>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Food?>(null) }
    var manual by remember { mutableStateOf(false) }
    val aiItems = remember { mutableStateListOf<FoodEntry>() }
    var aiNote by remember { mutableStateOf("") }
    val aiInfo = remember { mutableStateListOf<app.vigor.science.AiCoach.ItemInfo>() }
    var aiQuestions by remember { mutableStateOf(emptyList<String>()) }
    var hint by remember { mutableStateOf("") }
    val busy by vm.aiBusy.collectAsState()
    val photoFile = remember { File(ctx.cacheDir, "meal.jpg") }
    val photoUri = remember { FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", photoFile) }

    var lastBmp by remember { mutableStateOf<Bitmap?>(null) }
    fun analyze(bmp: Bitmap?) {
        if (bmp == null) return
        lastBmp = bmp
        vm.analyzePhoto(bmp, meal, hint) { r -> aiItems.clear(); aiItems.addAll(r.items.map { it.copy(date = date) }); aiInfo.clear(); aiInfo.addAll(r.info); aiNote = r.note; aiQuestions = r.questions }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) scope.launch { analyze(withContext(Dispatchers.IO) { decode(ctx, photoUri) }) }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { analyze(withContext(Dispatchers.IO) { decode(ctx, uri) }) }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = V.text) }
            Text("Aggiungi a ${MEALS[meal]}", color = V.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        when {
            picked != null -> PortionPicker(picked!!, onBack = { picked = null }) { grams ->
                vm.addFood(listOf(picked!!.entry(grams, meal, date))); onClose()
            }
            aiItems.isNotEmpty() -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
                Text("Ecco cosa vedo nel piatto", color = V.text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                if (aiNote.isNotBlank()) Text(aiNote, color = V.sub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))
                if (aiQuestions.isNotEmpty()) Glass(Modifier.fillMaxWidth().padding(vertical = 4.dp), brush = V.heroWarm, padding = 12.dp) {
                    Text("PER ESSERE PIÙ PRECISO", color = V.gold, fontFamily = Px, fontSize = 11.sp)
                    aiQuestions.forEach { q -> Text("> $q", color = V.text, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 4.dp)) }
                    OutlinedTextField(hint, { hint = it }, Modifier.fillMaxWidth().padding(top = 8.dp), placeholder = { Text("Rispondi qui (es. \"sì, un filo d'olio\")") }, maxLines = 3, shape = RoundedCornerShape(14.dp))
                    Pill(if (busy) "Analizzo…" else "Rianalizza con le risposte", Modifier.fillMaxWidth().padding(top = 8.dp), V.gold,
                        enabled = hint.isNotBlank() && lastBmp != null && !busy, icon = PixelIcon.EYE) { analyze(lastBmp) }
                    Text("Oppure correggi direttamente le quantità qui sotto.", color = V.sub, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                }
                aiItems.toList().forEachIndexed { i, e ->
                    Glass(Modifier.fillMaxWidth().padding(vertical = 4.dp), padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(e.name, color = V.text, fontWeight = FontWeight.SemiBold)
                                Text("${e.grams.roundToInt()} g · ${e.kcal.roundToInt()} kcal · P${e.protein.roundToInt()} C${e.carbs.roundToInt()} G${e.fat.roundToInt()}", color = V.sub, fontSize = 12.sp)
                                aiInfo.getOrNull(i)?.let { inf ->
                                    val c = when (inf.confidence) { "alta" -> V.mint; "bassa" -> V.red; else -> V.gold }
                                    Text("STIMA ${inf.confidence.uppercase()} · ${inf.gramsLow.roundToInt()}–${inf.gramsHigh.roundToInt()} g" + if (inf.fromDb) " · VALORI CREA" else " · VALORI AI",
                                        color = c, fontFamily = Px, fontSize = 10.sp, modifier = Modifier.padding(top = 2.dp))
                                }
                            }
                            RoundBtn("−") { aiItems[i] = scaleEntry(e, 0.85); aiInfo.getOrNull(i)?.let { aiInfo[i] = it.copy(gramsLow = it.gramsLow * 0.85, gramsHigh = it.gramsHigh * 0.85) } }
                            Spacer(Modifier.width(6.dp))
                            RoundBtn("+") { aiItems[i] = scaleEntry(e, 1.15); aiInfo.getOrNull(i)?.let { aiInfo[i] = it.copy(gramsLow = it.gramsLow * 1.15, gramsHigh = it.gramsHigh * 1.15) } }
                            IconButton({ aiItems.removeAt(i); if (i < aiInfo.size) aiInfo.removeAt(i) }) { Icon(Icons.Rounded.Close, null, tint = V.sub) }
                        }
                    }
                }
                Text("Totale: ${aiItems.sumOf { it.kcal }.roundToInt()} kcal · P ${aiItems.sumOf { it.protein }.roundToInt()} g", color = V.mint, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                if (aiInfo.size == aiItems.size) {
                    val lo = aiItems.zip(aiInfo).sumOf { (e, inf) -> if (e.grams > 0) e.kcal * inf.gramsLow / e.grams else 0.0 }
                    val hi = aiItems.zip(aiInfo).sumOf { (e, inf) -> if (e.grams > 0) e.kcal * inf.gramsHigh / e.grams else 0.0 }
                    Text("Intervallo realistico: ${lo.roundToInt()}–${hi.roundToInt()} kcal. Le stime da foto sbagliano in media del 15–30%: per i pasti che ripeti spesso, pesali una volta.",
                        color = V.sub, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(bottom = 10.dp, top = 2.dp))
                }
                Pill("Aggiungi tutto", Modifier.fillMaxWidth()) { vm.addFood(aiItems.toList()); onClose() }
            }
            manual -> ManualEntry(meal, date) { e -> vm.addFood(listOf(e)); onClose() }
            else -> {
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Foto del piatto", Modifier.weight(1f), V.ember, enabled = !busy, icon = PixelIcon.EYE) { camera.launch(photoUri) }
                    Pill("Galleria", Modifier.weight(0.8f), V.ember, filled = false, enabled = !busy, icon = PixelIcon.SCROLL) { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                }
                OutlinedTextField(hint, { hint = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), singleLine = true,
                    label = { Text("Nota per la foto (opzionale, es. \"pasta con 1 cucchiaio d'olio\")") }, shape = RoundedCornerShape(18.dp))
                if (busy) Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = V.ember, modifier = Modifier.size(22.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.width(12.dp)); Text("Il coach sta analizzando il piatto…", color = V.sub)
                }
                OutlinedTextField(query, { query = it; online = emptyList() }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    singleLine = true, label = { Text("Cerca un alimento") }, leadingIcon = { Icon(Icons.Rounded.Search, null, tint = V.sub) }, shape = RoundedCornerShape(18.dp))
                val local = FoodDb.search(query)
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp)) {
                    items(local + online) { f -> FoodRow(f) { picked = f } }
                    item {
                        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (query.length >= 3) Pill(if (searching) "Cerco…" else "Cerca online", Modifier.weight(1f), V.blue, filled = false, enabled = !searching, icon = PixelIcon.CRYSTAL) {
                                searching = true
                                scope.launch {
                                    online = withContext(Dispatchers.IO) { runCatching { FoodDb.searchOnline(query) }.getOrDefault(emptyList()) }
                                    searching = false
                                    if (online.isEmpty()) vm.toast.value = app.vigor.Toast("Nessun risultato online")
                                }
                            }
                            Pill("A mano", Modifier.weight(1f), V.sub, filled = false, icon = PixelIcon.SCROLL) { manual = true }
                        }
                    }
                }
            }
        }
    }
}

private fun scaleEntry(e: FoodEntry, k: Double) = e.copy(grams = e.grams * k, kcal = e.kcal * k, protein = e.protein * k, carbs = e.carbs * k, fat = e.fat * k, fiber = e.fiber * k)

private fun decode(ctx: android.content.Context, uri: Uri): Bitmap? = runCatching {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    var sample = 1
    while (maxOf(opts.outWidth, opts.outHeight) / (sample * 2) >= 1024) sample *= 2
    val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
    bmp?.let { rotateIfNeeded(ctx, uri, it) }
}.getOrNull()

private fun rotateIfNeeded(ctx: android.content.Context, uri: Uri, bmp: Bitmap): Bitmap {
    val deg = runCatching {
        ctx.contentResolver.openInputStream(uri)?.use {
            when (androidx.exifinterface.media.ExifInterface(it).getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, 1)) {
                6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f
            }
        } ?: 0f
    }.getOrDefault(0f)
    if (deg == 0f) return bmp
    val m = android.graphics.Matrix().apply { postRotate(deg) }
    return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
}

@Composable
fun FoodRow(f: Food, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(SmallShape).background(Color(0x12FFFFFF)).clickable(onClick = onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(f.name + (if (f.source == "web") " · online" else ""), color = V.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("${f.kcal.roundToInt()} kcal · P${f.protein.fmt1()} C${f.carbs.fmt1()} G${f.fat.fmt1()} per 100 g", color = V.sub, fontSize = 12.sp)
        }
        Box(Modifier.size(32.dp).clip(SmallShape).background(V.mint.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) { PixelSprite(PixelIcon.PLUS, V.mint, 18.dp) }
    }
}

@Composable
fun PortionPicker(f: Food, onBack: () -> Unit, onAdd: (Double) -> Unit) {
    BackHandler(onBack = onBack)
    var grams by remember { mutableStateOf(f.portion) }
    Column(Modifier.padding(16.dp)) {
        Text(f.name, color = V.text, fontSize = 22.sp, fontFamily = Px)
        Spacer(Modifier.height(12.dp))
        Glass(Modifier.fillMaxWidth(), brush = V.hero) {
            Text("${(f.kcal * grams / 100).roundToInt()} kcal", color = V.text, fontSize = 34.sp, fontFamily = Px)
            Text("P ${(f.protein * grams / 100).fmt1r()} g · C ${(f.carbs * grams / 100).fmt1r()} g · G ${(f.fat * grams / 100).fmt1r()} g · Fibre ${(f.fiber * grams / 100).fmt1r()} g", color = V.sub)
        }
        Spacer(Modifier.height(12.dp))
        Stepper("Quantità", "${grams.roundToInt()} g", { grams = (grams - 10).coerceAtLeast(5.0) }, { grams += 10 })
        Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(f.portionLabel, filled = false, color = V.blue) { grams = f.portion }
            Pill("×2", filled = false, color = V.blue) { grams = f.portion * 2 }
            Pill("½", filled = false, color = V.blue) { grams = f.portion / 2 }
        }
        Spacer(Modifier.height(8.dp))
        Pill("Aggiungi", Modifier.fillMaxWidth()) { onAdd(grams) }
    }
}

private fun Double.fmt1r() = ((this * 10).roundToInt() / 10.0).fmt1()

@Composable
fun ManualEntry(meal: Int, date: String, onAdd: (FoodEntry) -> Unit) {
    var name by remember { mutableStateOf("") }
    val fields = remember { mutableStateListOf("", "", "", "") }
    val labels = listOf("Calorie (kcal)", "Proteine (g)", "Carboidrati (g)", "Grassi (g)")
    Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Nome") }, singleLine = true, shape = RoundedCornerShape(18.dp))
        labels.forEachIndexed { i, l ->
            OutlinedTextField(fields[i], { fields[i] = it.replace(',', '.') }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text(l) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(18.dp))
        }
        Spacer(Modifier.height(14.dp))
        val kcal = fields[0].toDoubleOrNull()
        Pill("Aggiungi", Modifier.fillMaxWidth(), enabled = name.isNotBlank() && kcal != null) {
            onAdd(FoodEntry(date = date, meal = meal, name = name, grams = 0.0, kcal = kcal ?: 0.0,
                protein = fields[1].toDoubleOrNull() ?: 0.0, carbs = fields[2].toDoubleOrNull() ?: 0.0, fat = fields[3].toDoubleOrNull() ?: 0.0, source = "manual"))
        }
    }
}
