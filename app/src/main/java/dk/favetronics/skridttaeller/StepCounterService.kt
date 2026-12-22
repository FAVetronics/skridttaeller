package dk.favetronics.skridttaeller

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Forgrundstjeneste der lytter på skridtsensoren, så tællingen fortsætter når appen er lukket.
 * Android kræver en fast notifikation for den slags tjenester.
 */
class StepCounterService : Service(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private val handler = Handler(Looper.getMainLooper())
    private var lastUiUpdate = 0L

    private val midnightTick = object : Runnable {
        override fun run() {
            refreshUi(force = true)
            scheduleMidnight()
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        try {
            startForeground(NOTIFICATION_ID, buildNotification())
        } catch (e: Exception) {
            // Fx hvis tilladelsen er trukket tilbage, mens tjenesten var planlagt til genstart.
            Log.w(TAG, "Kunne ikke starte som forgrundstjeneste", e)
            stopSelf()
            return
        }

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (sensor == null) {
            Log.w(TAG, "Ingen skridtsensor på denne telefon")
            stopSelf()
            return
        }
        sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        scheduleMidnight()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        if (::sensorManager.isInitialized) sensorManager.unregisterListener(this)
        handler.removeCallbacks(midnightTick)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_STEP_COUNTER) return
        StepRepository.onSensorValue(this, event.values[0], event.timestamp / 1_000_000)
        refreshUi(force = false)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    /** Opdaterer notifikation og widget, højst hvert 3. sekund for at spare strøm. */
    private fun refreshUi(force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastUiUpdate < 3_000) return
        lastUiUpdate = now
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
        StepWidgetProvider.updateAll(this)
    }

    /** Sørger for at widget og notifikation skifter til 0 ved midnat, også uden nye skridt. */
    private fun scheduleMidnight() {
        handler.removeCallbacks(midnightTick)
        val nextMidnight = LocalDate.now().plusDays(1).atStartOfDay()
        val delay = Duration.between(LocalDateTime.now(), nextMidnight).toMillis() + 1_000
        handler.postDelayed(midnightTick, delay)
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW
        ).apply { setShowBadge(false) }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val steps = StepRepository.todaySteps(this)
        val text = getString(R.string.steps_count, StepRepository.formatSteps(steps)) + "  ·  " +
            StepRepository.formatKm(StepRepository.km(this, steps))
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_steps)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(text)
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    companion object {
        private const val TAG = "StepCounterService"
        private const val CHANNEL_ID = "step_counter"
        private const val NOTIFICATION_ID = 1

        /** Starter tjenesten, hvis tilladelsen er givet. Fejler stille, hvis Android ikke tillader det lige nu. */
        fun start(context: Context) {
            if (!Permissions.hasActivityRecognition(context) || !Permissions.hasStepSensor(context)) return
            try {
                context.startForegroundService(Intent(context, StepCounterService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Kunne ikke starte skridttælling", e)
            }
        }
    }
}
