package app.vigor.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** All app data lives in one JSON file on the phone; nothing leaves the device unless the user uses the AI features. */
class Store private constructor(private val file: File) {
    private val gson: Gson = GsonBuilder().create()
    private val _data = MutableStateFlow(load())
    val data: StateFlow<AppData> = _data
    val current: AppData get() = _data.value

    private fun load(): AppData = runCatching {
        if (file.exists()) gson.fromJson(file.readText(), AppData::class.java) ?: AppData() else AppData()
    }.getOrElse { AppData() }

    @Synchronized
    fun update(change: (AppData) -> AppData) {
        val next = change(_data.value)
        _data.value = next
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(gson.toJson(next))
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    fun updateDay(date: String = today(), change: (DayState) -> DayState) =
        update { d -> d.copy(days = d.days + (date to change(d.day(date)))) }

    fun updateSettings(change: (Settings) -> Settings) = update { it.copy(settings = change(it.settings)) }

    fun exportJson(): String = gson.toJson(current)

    companion object {
        @Volatile private var instance: Store? = null
        fun get(context: Context): Store = instance ?: synchronized(this) {
            instance ?: Store(File(context.applicationContext.filesDir, "vigor.json")).also { instance = it }
        }
    }
}
