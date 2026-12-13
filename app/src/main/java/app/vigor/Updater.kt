package app.vigor

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import app.vigor.data.Net
import app.vigor.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/** A newer version published on GitHub Releases. */
data class AppUpdate(val version: String, val notes: String, val apkUrl: String, val sizeBytes: Long) {
    fun toJson(): String = JSONObject().put("version", version).put("notes", notes).put("apk", apkUrl).put("size", sizeBytes).toString()

    companion object {
        fun fromJson(s: String): AppUpdate? = runCatching {
            JSONObject(s).let { AppUpdate(it.getString("version"), it.optString("notes"), it.getString("apk"), it.optLong("size")) }
        }.getOrNull()
    }
}

/**
 * Self-update: checks the latest GitHub release of [BuildConfig.UPDATE_REPO] and, when it is
 * newer than this build, downloads its APK and hands it to the system installer.
 * Android always asks the user to confirm the install.
 */
object Updater {
    val enabled: Boolean get() = BuildConfig.UPDATE_REPO.isNotBlank()

    fun parse(json: String): AppUpdate? = if (json.isBlank()) null else AppUpdate.fromJson(json)

    suspend fun check(store: Store): AppUpdate? = withContext(Dispatchers.IO) {
        if (!enabled) return@withContext null
        val j = JSONObject(Net.get("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest"))
        val version = j.optString("tag_name").removePrefix("v")
        val assets = j.optJSONArray("assets")
        val apk = assets?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.optString("name").endsWith(".apk") } }
        val update = if (apk != null && isNewer(version, BuildConfig.VERSION_NAME))
            AppUpdate(version, j.optString("body").trim(), apk.getString("browser_download_url"), apk.optLong("size")) else null
        store.updateSettings { it.copy(availableUpdate = update?.toJson() ?: "", lastUpdateCheck = System.currentTimeMillis()) }
        update
    }

    /** Compares dotted versions numerically: "2.10" is newer than "2.9". */
    fun isNewer(candidate: String, current: String): Boolean {
        val a = candidate.split('.').map { it.toIntOrNull() ?: 0 }
        val b = current.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Opens the system page where the user allows Vigor to install its own updates. */
    fun askInstallPermission(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Downloads the APK with the system download manager, reporting progress 0..1, then opens the installer. */
    suspend fun downloadAndInstall(context: Context, update: AppUpdate, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val file = File(dir, "Vigor-${update.version}.apk")
        if (file.exists()) file.delete()
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val id = dm.enqueue(
            DownloadManager.Request(Uri.parse(update.apkUrl))
                .setTitle("Aggiornamento di Vigor")
                .setDescription("Versione ${update.version}")
                .addRequestHeader("User-Agent", Net.USER_AGENT)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationUri(Uri.fromFile(file))
        )
        while (true) {
            val c = dm.query(DownloadManager.Query().setFilterById(id))
            if (!c.moveToFirst()) { c.close(); throw java.io.IOException("Download annullato") }
            val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)).takeIf { it > 0 } ?: update.sizeBytes
            c.close()
            if (total > 0) withContext(Dispatchers.Main) { onProgress((done.toFloat() / total).coerceIn(0f, 1f)) }
            if (status == DownloadManager.STATUS_SUCCESSFUL) break
            if (status == DownloadManager.STATUS_FAILED) throw java.io.IOException("Download non riuscito")
            delay(400)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        withContext(Dispatchers.Main) { context.startActivity(intent) }
    }
}
