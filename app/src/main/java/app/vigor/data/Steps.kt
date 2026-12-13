package app.vigor.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/**
 * Reads the phone's hardware step counter (counts since boot, even with the app closed) and turns
 * it into today's steps: the first reading of a day starts from the last reading of the day before.
 */
object Steps {
    fun available(context: Context) =
        (context.getSystemService(Context.SENSOR_SERVICE) as SensorManager).getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

    fun readOnce(context: Context, store: Store) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return
        sm.registerListener(object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                sm.unregisterListener(this)
                record(store, e.values[0].toLong())
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    }

    private fun record(store: Store, total: Long) {
        val s = store.current.settings
        val t = today()
        var baseline = s.stepBaseline
        if (s.stepBaselineDate != t || baseline < 0 || total < baseline) {
            // New day (or phone rebooted): start from the last reading we saw, if it's still valid
            baseline = if (s.lastStepReading in 0..total && s.stepBaselineDate != t) s.lastStepReading else if (total < baseline) 0 else total
        }
        val steps = (total - baseline).coerceAtLeast(0).toInt()
        store.update { d ->
            d.copy(
                settings = d.settings.copy(stepBaseline = baseline, stepBaselineDate = t, lastStepReading = total),
                days = d.days + (t to d.day(t).copy(steps = maxOf(steps, if (d.settings.stepBaselineDate == t) d.day(t).steps else 0)))
            )
        }
    }
}
