package app.vigor.science

import android.graphics.Bitmap
import android.util.Base64
import app.vigor.data.AppData
import app.vigor.data.ChatMsg
import app.vigor.data.FoodEntry
import app.vigor.data.today
import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.errors.PaymentRequiredException
import com.anthropic.errors.RateLimitException
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaBase64ImageSource
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaImageBlockParam
import com.anthropic.models.beta.messages.BetaMessage
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaJsonOutputFormat
import com.anthropic.core.JsonValue
import app.vigor.data.Food
import app.vigor.data.FoodDb
import com.anthropic.models.beta.messages.BetaTextBlockParam
import com.anthropic.models.beta.messages.MessageCreateParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.time.Duration
import kotlin.math.roundToInt

class AiException(message: String) : Exception(message)

/**
 * Optional AI features with the user's own Claude API key: estimating a meal from a photo and a
 * coach chat. The system prompt carries the same evidence base as the offline coach, plus the
 * user's real numbers, so answers stay consistent with the app's plan.
 */
object AiCoach {
    private var cached: Pair<String, AnthropicClient>? = null

    private fun client(key: String): AnthropicClient {
        cached?.let { if (it.first == key) return it.second }
        val c = AnthropicOkHttpClient.builder().apiKey(key).timeout(Duration.ofSeconds(120)).build()
        cached = key to c
        return c
    }

    private fun base(model: String, effort: BetaOutputConfig.Effort, maxTokens: Long, format: BetaJsonOutputFormat? = null) = MessageCreateParams.builder()
        .model(model)
        .maxTokens(maxTokens)
        .outputConfig(BetaOutputConfig.builder().effort(effort).apply { if (format != null) format(format) }.build())
        // If the model declines a request, the API retries it on a fallback model by itself.
        .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
        .fallbacksDefault()

    private fun send(key: String, params: MessageCreateParams): String {
        val msg: BetaMessage = try {
            client(key).beta().messages().create(params)
        } catch (e: UnauthorizedException) {
            throw AiException("Chiave API non valida: controllala in Profilo → Coach AI")
        } catch (e: PaymentRequiredException) {
            throw AiException("Credito API esaurito: ricaricalo su console.anthropic.com")
        } catch (e: RateLimitException) {
            throw AiException("Troppe richieste ravvicinate, riprova tra poco")
        } catch (e: AnthropicServiceException) {
            throw AiException("Errore del servizio AI (${e.statusCode()})")
        } catch (e: Exception) {
            throw AiException("Connessione non riuscita: ${e.message ?: "controlla internet"}")
        }
        if (msg.stopReason().map { it.toString() }.orElse("") == "refusal") throw AiException("La richiesta è stata rifiutata dal modello")
        return msg.content().mapNotNull { b -> b.text().map { it.text() }.orElse(null) }.joinToString("\n").trim()
    }

    /** One recognised food, with how sure the estimate is and where the nutrient values come from. */
    data class ItemInfo(val confidence: String, val gramsLow: Double, val gramsHigh: Double, val fromDb: Boolean)

    data class MealEstimate(val items: List<FoodEntry>, val info: List<ItemInfo>, val note: String, val questions: List<String>) {
        val kcalLow get() = items.zip(info).sumOf { (e, i) -> if (e.grams > 0) e.kcal * i.gramsLow / e.grams else 0.0 }
        val kcalHigh get() = items.zip(info).sumOf { (e, i) -> if (e.grams > 0) e.kcal * i.gramsHigh / e.grams else 0.0 }
    }

    private fun schemaOf(map: Map<String, Any>): BetaJsonOutputFormat = BetaJsonOutputFormat.builder()
        .type(JsonValue.from("json_schema"))
        .schema(BetaJsonOutputFormat.Schema.builder().putAllAdditionalProperties(map.mapValues { JsonValue.from(it.value) }).build())
        .build()

    private val mealSchema: Map<String, Any> = mapOf(
        "type" to "object",
        "additionalProperties" to false,
        "required" to listOf("items", "note", "questions"),
        "properties" to mapOf(
            "items" to mapOf(
                "type" to "array",
                "items" to mapOf(
                    "type" to "object",
                    "additionalProperties" to false,
                    "required" to listOf("name", "db_name", "grams", "grams_low", "grams_high", "confidence", "kcal_100g", "protein_100g", "carbs_100g", "fat_100g", "fiber_100g"),
                    "properties" to mapOf(
                        "name" to mapOf("type" to "string"),
                        "db_name" to mapOf("type" to "string"),
                        "grams" to mapOf("type" to "number"),
                        "grams_low" to mapOf("type" to "number"),
                        "grams_high" to mapOf("type" to "number"),
                        "confidence" to mapOf("type" to "string", "enum" to listOf("alta", "media", "bassa")),
                        "kcal_100g" to mapOf("type" to "number"),
                        "protein_100g" to mapOf("type" to "number"),
                        "carbs_100g" to mapOf("type" to "number"),
                        "fat_100g" to mapOf("type" to "number"),
                        "fiber_100g" to mapOf("type" to "number")
                    )
                )
            ),
            "note" to mapOf("type" to "string"),
            "questions" to mapOf("type" to "array", "items" to mapOf("type" to "string"))
        )
    )

    /**
     * Photo of a plate → foods with grams and nutrients. The model only has to recognise foods and
     * judge portions; the nutrient values per 100 g come from the app's CREA/USDA table whenever the
     * food is in it, and totals are computed here, so the arithmetic can't drift. Every item carries
     * a portion range and a confidence, and hidden fats (oil, butter, sauces) are asked about.
     */
    suspend fun analyzeMeal(key: String, model: String, photo: Bitmap, meal: Int, hint: String): MealEstimate = withContext(Dispatchers.IO) {
        val scaled = scale(photo, 1568)
        val bytes = ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val prompt = """
            Sei un nutrizionista che stima un pasto da una foto per il diario alimentare di un utente italiano. L'obiettivo è una stima onesta e utile, non una precisione finta.

            Metodo:
            1. Elenca ogni alimento visibile, come è servito (crudo, cotto, fritto, condito). Separa le componenti: pasta e sugo, carne e contorno.
            2. Stima i grammi del cibo così com'è nel piatto (peso cotto se è cotto). Usa riferimenti visibili: piatto piano ~26 cm, fondo ~22 cm, forchetta ~19 cm, cucchiaio da tavola, mano, bicchiere, confezioni. Pensa all'altezza del cibo, non solo all'area.
            3. Indica un intervallo realistico (grams_low–grams_high) e la tua sicurezza: alta solo se porzione e alimento sono chiari.
            4. Grassi nascosti: olio, burro, maionese, condimenti e fritture sono la prima fonte d'errore. Se sono probabili aggiungili come voce separata con una quantità prudente (es. 1 cucchiaio d'olio = 10 g) e chiedi conferma nelle domande.
            5. Valori nutrizionali per 100 g del cibo così come servito. Se l'alimento corrisponde esattamente (stesso stato: crudo/cotto) a uno di questa tabella, scrivi il nome identico in db_name; altrimenti db_name = "" e usa valori da tabelle CREA o USDA.
            TABELLA: ${FoodDb.names().joinToString(" | ")}
            6. Se qualcosa non si capisce dalla foto (ripieni, salse, bevande, quantità sotto altri cibi) non inventare: stima prudente, sicurezza bassa, e una domanda breve.
            Se nella foto non c'è cibo, items = [] e spiegalo nella nota.
            ${if (hint.isNotBlank()) "Indicazione dell'utente (ha la precedenza su quello che vedi): $hint" else ""}
            note: 1–2 frasi in italiano su cosa hai visto e dove sta l'incertezza principale. questions: massimo 3 domande brevi, solo se cambiano davvero il totale.
        """.trimIndent()
        val params = base(model, BetaOutputConfig.Effort.MEDIUM, 6000, schemaOf(mealSchema))
            .addUserMessageOfContentBlockParams(listOf(
                BetaContentBlockParam.ofImage(BetaImageBlockParam.builder()
                    .source(BetaBase64ImageSource.builder().data(b64).mediaType(BetaBase64ImageSource.MediaType.IMAGE_JPEG).build())
                    .build()),
                BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(prompt).build())
            ))
            .build()
        val text = send(key, params)
        val json = runCatching { JSONObject(text.substring(text.indexOf('{'), text.lastIndexOf('}') + 1)) }
            .getOrElse { throw AiException("Risposta non leggibile, riprova con una foto più chiara") }
        val arr = json.optJSONArray("items") ?: throw AiException("Nessun alimento riconosciuto")
        if (arr.length() == 0) throw AiException(json.optString("note").ifBlank { "Non vedo cibo nella foto" })
        val items = mutableListOf<FoodEntry>()
        val info = mutableListOf<ItemInfo>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val grams = o.optDouble("grams", 100.0).takeIf { it.isFinite() && it > 0 } ?: continue
            val db = FoodDb.byName(o.optString("db_name"))
            val per = db ?: Food(
                name = o.optString("name", "Alimento"),
                kcal = o.optDouble("kcal_100g", 0.0).coerceIn(0.0, 900.0),
                protein = o.optDouble("protein_100g", 0.0).coerceIn(0.0, 100.0),
                carbs = o.optDouble("carbs_100g", 0.0).coerceIn(0.0, 100.0),
                fat = o.optDouble("fat_100g", 0.0).coerceIn(0.0, 100.0),
                fiber = o.optDouble("fiber_100g", 0.0).coerceIn(0.0, 100.0),
                source = "ai"
            )
            // kcal from macros when the model's figure disagrees by >15% (Atwater 4/4/9 + 2 for fibre)
            val atwater = per.protein * 4 + per.carbs * 4 + per.fat * 9 + per.fiber * 2
            val kcal100 = if (db == null && atwater > 0 && kotlin.math.abs(per.kcal - atwater) / atwater > 0.15) atwater else per.kcal
            items += FoodEntry(
                date = today(), meal = meal, name = o.optString("name", per.name), grams = grams,
                kcal = kcal100 * grams / 100, protein = per.protein * grams / 100, carbs = per.carbs * grams / 100,
                fat = per.fat * grams / 100, fiber = per.fiber * grams / 100, source = if (db != null) "ai+db" else "ai"
            )
            val lo = o.optDouble("grams_low", grams * 0.8).takeIf { it.isFinite() && it in 0.0..grams } ?: (grams * 0.8)
            val hi = o.optDouble("grams_high", grams * 1.2).takeIf { it.isFinite() && it >= grams } ?: (grams * 1.2)
            info += ItemInfo(o.optString("confidence", "media"), lo, hi, db != null)
        }
        val qs = json.optJSONArray("questions")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty().take(3)
        MealEstimate(items, info, json.optString("note"), qs)
    }

    /** Coach chat: grounded in the evidence base and the user's live numbers. */
    suspend fun chat(key: String, model: String, data: AppData, t: Targets, history: List<ChatMsg>): String = withContext(Dispatchers.IO) {
        val b = base(model, BetaOutputConfig.Effort.MEDIUM, 16000).system(systemPrompt(data, t))
        history.takeLast(20).forEach { if (it.fromUser) b.addUserMessage(it.text) else b.addAssistantMessage(it.text) }
        send(key, b.build())
    }

    fun systemPrompt(data: AppData, t: Targets): String {
        val p = data.profile
        val food = data.foodOn(today())
        val w = Training.today(data)
        val evidence = Evidence.sources.joinToString("\n") { "- [${it.topic}] ${it.claim} (${it.citation})" }
        val plan = Training.weekPlan(p)
        val days = listOf("Lun", "Mar", "Mer", "Gio", "Ven", "Sab", "Dom")
        val week = plan.mapIndexed { i, d -> "${days[i]} ${Training.label(d, p)}" }.joinToString(", ")
        val rpeWords = listOf("", "facile", "giusto", "impegnativo", "duro", "durissimo")
        val recent = data.workouts.takeLast(10).joinToString("\n") { s ->
            val detail = if (s.kind == "SPORT") "${s.minutes} min" else s.sets.groupBy { it.exerciseId }.entries.joinToString(", ") { (id, sets) ->
                val ex = Training.exercise(id)
                "${ex?.name ?: id} " + sets.joinToString("/") { "${it.reps}${if (ex?.seconds == true) "s" else ""}${if (it.weightKg > 0) "@${Training.fmt(it.weightKg)}kg" else ""}" }
            }
            "- ${s.date} ${s.dayName}: $detail" +
                (if (s.rpe > 0) "; fatica ${rpeWords[s.rpe.coerceIn(0, 5)]}" else "") +
                (if (s.pain.isNotEmpty()) "; fastidio a ${s.pain.joinToString()}" else "") +
                (if (s.note.isNotBlank()) "; nota: ${s.note}" else "")
        }
        val progress = data.progress.filterKeys { !it.startsWith("cam_") }.entries.mapNotNull { (id, pr) ->
            Training.exercise(id)?.let { "${it.name}: obiettivo ${pr.reps}${if (it.seconds) "s" else ""}${if (pr.weightKg > 0) " con ${Training.fmt(pr.weightKg)} kg" else ""}, record ${pr.bestReps}" }
        }.joinToString("; ")
        val d = data.day()
        val gear = p.gear.joinToString { mapOf("backpack" to "zaino caricabile", "gripper" to "hand gripper", "bar" to "sbarra al parco", "dips" to "parallele al parco")[it] ?: it }
        return """
            Sei il coach di Vigor: un preparatore atletico e nutrizionista sportivo di alto livello. Segui l'utente giorno per giorno. Rispondi in italiano, chiaro e concreto.

            COME RAGIONI
            - Parti dai dati reali qui sotto (piano, sessioni registrate, fatica, dolori, sonno, battito) e dalle evidenze elencate. Quando dai un numero spiega in una riga da dove viene e cita la fonte tra parentesi.
            - Non inventare mai prestazioni, progressi o dati che non sono qui o che l'utente non ti ha detto. Se un dato manca, dillo e chiedilo, oppure proponi un test (benchmark) per misurarlo.
            - Se le evidenze sono deboli o contrastanti dillo. Distingui ciò che è dimostrato da ciò che è prassi o tua opinione.
            - Se una proposta dell'utente non ha senso per l'allenamento o il recupero, diglielo chiaramente e spiega perché.
            - Lo sport praticato è un allenamento vero: non programmare lavoro pesante che comprometta la prestazione nello sport il giorno stesso o il giorno dopo.
            - Non allenare pesantemente gli stessi muscoli in giorni consecutivi. Una sessione saltata non è un fallimento e non si recupera accumulando volume nei giorni dopo.
            - Progressioni graduali (ripetizioni, serie, carico, tempo sotto tensione), di norma lontano dal cedimento (RIR 1–3). Se c'è poco tempo, versione breve che tiene le priorità e il core.
            - Proponi solo esercizi fattibili con l'attrezzatura indicata ed evita quelli esclusi. Varia con criterio, senza cambiare tutto ogni volta.
            - Quando proponi una sessione, per ogni esercizio indica serie, ripetizioni o durata, recupero e 1–2 indicazioni tecniche essenziali.
            - Rispetta il tempo per studio e riposo: non riempire ogni finestra libera.
            - Niente diagnosi: per dolore acuto, gonfiore, formicolii o dolore che dura più di qualche giorno consiglia un medico o un fisioterapista. Per disturbi alimentari, gravidanza, farmaci o patologie consiglia un medico o un dietista.
            - Non proporre diete sotto 1200 kcal (donne) o 1500 kcal (uomini) né perdite oltre l'1% del peso a settimana.

            EVIDENZE:
            $evidence

            UTENTE:
            - ${p.name.ifBlank { "Utente" }}, ${p.sex.label}, ${p.age} anni, ${p.heightCm.roundToInt()} cm, ${"%.1f".format(p.weightKg)} kg, obiettivo ${p.goal.label} (peso obiettivo ${"%.1f".format(p.targetWeightKg)} kg)
            - Esperienza: ${p.experience.label}; attrezzatura: ${p.equipment.label}${if (gear.isNotBlank()) " ($gear)" else ""}${if (p.sport.isNotBlank()) "; sport: ${p.sport}" else ""}
            - Settimana tipo: $week
            ${if (p.avoidExercises.isNotEmpty()) "- Esercizi da NON proporre: ${p.avoidExercises.mapNotNull { Training.exercise(it)?.name }.joinToString()}" else ""}
            - Mantenimento stimato ${t.energy.tdee.roundToInt()} kcal (affidabilità ${(t.energy.confidence * 100).roundToInt()}%), trend peso ${t.energy.trendKgPerWeek?.let { "%.2f kg/sett".format(it) } ?: "non ancora disponibile"}
            - Obiettivi giornalieri: ${t.kcal} kcal, ${t.protein} g proteine, ${t.carbs} g carboidrati, ${t.fat} g grassi, ${t.fiber} g fibre, ${t.waterMl} ml acqua
            - Oggi (${java.time.LocalDate.now().dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ITALIAN)} ${today()}): ${food.sumOf { it.kcal }.roundToInt()} kcal e ${food.sumOf { it.protein }.roundToInt()} g proteine mangiati (${food.joinToString(", ") { it.name }.ifBlank { "niente ancora" }})
            - Oggi: sonno ${if (d.sleepHours > 0) "%.1f h".format(d.sleepHours) else "non segnato"}, passi ${d.steps}, battito a riposo ${if (d.restingHr > 0) "${d.restingHr} bpm" else "n.d."}${if (d.feelTired) ", si sente stanco" else ""}${if (d.shortSession) ", ha poco tempo" else ""}${if (d.pain.isNotEmpty()) ", fastidio a ${d.pain.joinToString()}" else ""}
            - Sessione che l'app propone oggi: ${w.name}${if (w.deload) " (settimana di scarico)" else ""}: ${w.items.joinToString(", ") { "${it.exercise.name} ${Training.dose(it)}" }.ifBlank { "riposo" }}
            - Obiettivi attuali per esercizio: ${progress.ifBlank { "nessuno ancora (servono i benchmark)" }}
            - Ultime sessioni registrate:
            @@RECENT@@
            @@NOTES@@
        """.trimIndent()
            .replace("@@RECENT@@", recent.ifBlank { "nessuna" })
            .replace("@@NOTES@@", if (p.coachNotes.isNotBlank()) "NOTE DELL'UTENTE (orari, preferenze, vincoli; valgono sempre):\n${p.coachNotes}" else "")
    }

    private fun scale(b: Bitmap, max: Int): Bitmap {
        val s = max.toFloat() / maxOf(b.width, b.height)
        return if (s >= 1f) b else Bitmap.createScaledBitmap(b, (b.width * s).toInt(), (b.height * s).toInt(), true)
    }
}
