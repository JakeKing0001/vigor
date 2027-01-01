package app.vigor

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.vigor.data.Net
import app.vigor.data.Store
import app.vigor.science.CoachParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Keeps Vigor up to date by itself:
 * - coach knowledge (coach.json in the update repository): new parameters and tips, applied at once
 * - the app itself (GitHub Releases): downloaded and installed with one tap
 */
object Sync {
    const val CHANNEL = "vigor_updates"
    const val CHANNEL_COACH = "vigor_coach"

    suspend fun refreshKnowledge(store: Store): Boolean = withContext(Dispatchers.IO) {
        if (BuildConfig.UPDATE_REPO.isBlank()) return@withContext false
        val text = runCatching { Net.get("https://raw.githubusercontent.com/${BuildConfig.UPDATE_REPO}/main/coach.json") }.getOrNull()
            ?: return@withContext false
        val params = runCatching { com.google.gson.Gson().fromJson(text, CoachParams::class.java) }.getOrNull() ?: return@withContext false
        if (params.version <= store.current.settings.coachParamsVersion) return@withContext false
        store.updateSettings { it.copy(coachParamsJson = text, coachParamsVersion = params.version) }
        true
    }

    fun schedule(context: Context) {
        val req = PeriodicWorkRequestBuilder<SyncWorker>(12, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("vigor_sync", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun createChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Aggiornamenti", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CHANNEL_COACH, "Coach del giorno", NotificationManager.IMPORTANCE_DEFAULT))
    }

    fun notify(context: Context, id: Int, title: String, text: String, channel: String = CHANNEL, tab: Int = -1) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= 33) return
        val open = PendingIntent.getActivity(context, id, Intent(context, MainActivity::class.java).putExtra(Reminders.EXTRA_TAB, tab), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true).build()
        runCatching { NotificationManagerCompat.from(context).notify(id, n) }
    }
}

class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val store = Store.get(applicationContext)
        runCatching { Reminders.tick(applicationContext) } // safety net if the alarm was lost
        if (Sync.refreshKnowledge(store)) {
            Sync.notify(applicationContext, 2, "Il coach ha nuove conoscenze", "Parametri e consigli aggiornati agli studi più recenti.")
        }
        val update = runCatching { Updater.check(store) }.getOrNull()
        if (update != null) Sync.notify(applicationContext, 1, "Vigor ${update.version} è pronta", "Apri l'app per installare l'aggiornamento.")
        return Result.success()
    }
}
