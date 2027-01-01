package app.vigor.data

import app.vigor.science.Coach
import app.vigor.science.DailyCoach
import app.vigor.science.Training
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** Everything the user logged, in one file they keep. The Claude API key never goes in it. */
object Backup {
    private const val FORMAT = 1
    private val gson = Gson()

    class BadBackup(message: String) : Exception(message)

    fun export(data: AppData): String {
        val clean = data.copy(settings = data.settings.copy(apiKey = "", availableUpdate = "", coachParamsJson = "", coachParamsVersion = 0))
        return JsonObject().apply {
            addProperty("app", "vigor")
            addProperty("format", FORMAT)
            addProperty("date", today())
            add("data", gson.toJsonTree(clean))
        }.toString()
    }

    /** Reads a backup and proves the app can run on it, so a damaged file never replaces good data. */
    fun parse(text: String): AppData {
        val root = runCatching { JsonParser.parseString(text).asJsonObject }.getOrElse { throw BadBackup("Il file non è un backup di Vigor") }
        if (root.get("app")?.takeIf { it.isJsonPrimitive }?.asString != "vigor" || root.get("data")?.isJsonObject != true) throw BadBackup("Il file non è un backup di Vigor")
        val format = runCatching { root.get("format").asInt }.getOrElse { throw BadBackup("Il file è danneggiato") }
        if (format > FORMAT) throw BadBackup("Il backup viene da una versione più nuova: prima aggiorna Vigor")
        if (hasNull(root.get("data"))) throw BadBackup("Il file è danneggiato")
        val data = runCatching {
            gson.fromJson(root.get("data"), AppData::class.java).also {
                Coach.targets(it); Training.today(it); DailyCoach.morning(it); DailyCoach.weekly(it)
            }
        }.getOrElse { throw BadBackup("Il file è danneggiato") }
        if (!data.profile.onboarded) throw BadBackup("Il backup è vuoto")
        return data
    }

    /** The backup's data with this phone's own key, step counter and update state. */
    fun merge(backup: AppData, phone: AppData): AppData = backup.copy(
        settings = phone.settings.copy(coachOn = backup.settings.coachOn, coachMinute = backup.settings.coachMinute, aiModel = backup.settings.aiModel)
    )

    private fun hasNull(e: JsonElement): Boolean = when {
        e.isJsonNull -> true
        e.isJsonArray -> e.asJsonArray.any(::hasNull)
        e.isJsonObject -> e.asJsonObject.entrySet().any { hasNull(it.value) }
        else -> false
    }
}
