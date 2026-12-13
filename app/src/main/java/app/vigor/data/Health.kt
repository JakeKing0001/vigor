package app.vigor.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Reads Samsung Health (Galaxy Watch) data through Health Connect, Android's shared health store.
 * Samsung Health writes steps, sleep, workouts, heart rate and weight there once the user allows it
 * in Samsung Health → Settings → Health Connect. Vigor only reads.
 */
object Health {
    val permissions = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(RestingHeartRateRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
    )

    enum class Status { UNAVAILABLE, NEEDS_UPDATE, NEEDS_PERMISSION, CONNECTED }

    fun sdk(ctx: Context): Int = HealthConnectClient.getSdkStatus(ctx)

    suspend fun status(ctx: Context): Status = when (sdk(ctx)) {
        HealthConnectClient.SDK_AVAILABLE -> {
            val granted = runCatching { HealthConnectClient.getOrCreate(ctx).permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
            if (granted.isEmpty()) Status.NEEDS_PERMISSION else Status.CONNECTED
        }
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Status.NEEDS_UPDATE
        else -> Status.UNAVAILABLE
    }

    /** Play Store page for Health Connect (only needed on Android 13 and older). */
    fun installIntent(): Intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.healthdata&url=healthconnect%3A%2F%2Fonboarding"))
        .setPackage("com.android.vending").putExtra("overlay", true).putExtra("callerId", "app.vigor")

    fun settingsIntent(): Intent = Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)

    data class Snapshot(
        val steps: Int? = null,
        val sleepHours: Double? = null,
        val exerciseMinutes: Int? = null,
        val exercises: List<String> = emptyList(),
        val restingHr: Int? = null,
        val activeKcal: Int? = null,
        val weights: List<WeightEntry> = emptyList()
    )

    /** Everything Vigor uses for today, read only where permission was granted. */
    suspend fun read(ctx: Context): Snapshot {
        val client = HealthConnectClient.getOrCreate(ctx)
        val granted = client.permissionController.getGrantedPermissions()
        fun has(c: kotlin.reflect.KClass<out androidx.health.connect.client.records.Record>) = HealthPermission.getReadPermission(c) in granted
        val zone = ZoneId.systemDefault()
        val start = LocalDate.now().atStartOfDay(zone).toInstant()
        val now = Instant.now()
        val today = TimeRangeFilter.between(start, now)

        val steps = if (has(StepsRecord::class)) runCatching {
            client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), today))[StepsRecord.COUNT_TOTAL]?.toInt()
        }.getOrNull() else null

        // last night: sessions that ended today (from 18:00 yesterday), minus time marked awake
        val sleep = if (has(SleepSessionRecord::class)) runCatching {
            val from = LocalDate.now().minusDays(1).atTime(18, 0).atZone(zone).toInstant()
            val sessions = client.readRecords(ReadRecordsRequest(SleepSessionRecord::class, TimeRangeFilter.between(from, now))).records
                .filter { it.endTime.isAfter(start) }
            if (sessions.isEmpty()) null else sessions.sumOf { s ->
                val awake = s.stages.filter { it.stage == SleepSessionRecord.STAGE_TYPE_AWAKE || it.stage == SleepSessionRecord.STAGE_TYPE_OUT_OF_BED }
                    .sumOf { Duration.between(it.startTime, it.endTime).toMinutes() }
                Duration.between(s.startTime, s.endTime).toMinutes() - awake
            } / 60.0
        }.getOrNull() else null

        var exerciseMin: Int? = null
        var exercises = emptyList<String>()
        if (has(ExerciseSessionRecord::class)) runCatching {
            val sessions = client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, today)).records
            exerciseMin = sessions.sumOf { Duration.between(it.startTime, it.endTime).toMinutes() }.toInt()
            exercises = sessions.map { it.title ?: exerciseName(it.exerciseType) }
        }

        val rhr = if (has(RestingHeartRateRecord::class)) runCatching {
            client.readRecords(ReadRecordsRequest(RestingHeartRateRecord::class, TimeRangeFilter.between(now.minus(Duration.ofDays(3)), now)))
                .records.maxByOrNull { it.time }?.beatsPerMinute?.toInt()
        }.getOrNull() else null

        val active = if (has(ActiveCaloriesBurnedRecord::class)) runCatching {
            client.aggregate(AggregateRequest(setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL), today))[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]
                ?.inKilocalories?.toInt()
        }.getOrNull() else null

        val weights = if (has(WeightRecord::class)) runCatching {
            client.readRecords(ReadRecordsRequest(WeightRecord::class, TimeRangeFilter.between(now.minus(Duration.ofDays(90)), now))).records
                .map { WeightEntry(it.time.atZone(zone).toLocalDate().toString(), Math.round(it.weight.inKilograms * 10) / 10.0) }
                .groupBy { it.date }.map { (_, l) -> l.last() }
        }.getOrDefault(emptyList()) else emptyList()

        return Snapshot(steps, sleep, exerciseMin, exercises, rhr, active, weights)
    }

    private fun exerciseName(type: Int) = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Camminata"
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> "Corsa"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> "Bici"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Nuoto"
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Pesi"
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "HIIT"
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
        else -> "Allenamento"
    }
}
