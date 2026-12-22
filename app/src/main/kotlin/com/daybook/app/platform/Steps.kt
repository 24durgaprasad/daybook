package com.daybook.app.platform

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import com.daybook.app.clock
import com.daybook.app.core
import com.daybook.app.flag

/**
 * The hardware counter keeps counting while the app is closed. We read it now and then
 * and add the difference since the last reading to today.
 */
object Steps {
    fun granted(c: Context) =
        c.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    fun sample(c: Context, done: () -> Unit = {}) {
        val manager = c.getSystemService(SensorManager::class.java)
        val sensor = manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (sensor == null || !granted(c) || !c.flag("steps_on")) return done()
        val handler = Handler(Looper.getMainLooper())
        var finished = false
        lateinit var listener: SensorEventListener
        fun finish() {
            if (finished) return
            finished = true
            manager.unregisterListener(listener)
            done()
        }
        listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (finished) return
                val total = event.values[0].toLong()
                val prefs = c.getSharedPreferences("steps", Context.MODE_PRIVATE)
                val last = prefs.getLong("total", -1)
                // A smaller number means the phone restarted and the counter began again.
                val added = if (last < 0) 0 else if (total >= last) total - last else total
                if (added > 0) c.core.addSteps(added, clock())
                prefs.edit().putLong("total", total).apply()
                finish()
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        handler.postDelayed(::finish, 4_000)
    }

    fun forget(c: Context) = c.getSharedPreferences("steps", Context.MODE_PRIVATE).edit().clear().apply()
}
