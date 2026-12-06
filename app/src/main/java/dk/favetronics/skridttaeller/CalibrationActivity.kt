package dk.favetronics.skridttaeller

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import kotlin.math.roundToInt

/**
 * Kalibrering af skridtlængde: indtast en distance og gå den.
 * GPS måler den faktiske strækning, og skridtsensoren tæller skridtene.
 * Skridtlængde = målt distance / skridt. Uden brugbar GPS bruges den indtastede distance.
 * Positioner gemmes ikke og forlader aldrig telefonen.
 */
class CalibrationActivity : Activity(), SensorEventListener, LocationListener {

    private lateinit var distanceInput: EditText
    private lateinit var status: TextView
    private lateinit var startButton: Button
    private lateinit var stopButton: Button
    private lateinit var saveButton: Button

    private lateinit var sensorManager: SensorManager
    private lateinit var locationManager: LocationManager

    private var running = false
    private var targetMeters = 0
    private var startSteps = -1f
    private var steps = 0
    private var gpsMeters = 0f
    private var lastFix: Location? = null
    private var gpsFixes = 0
    private var resultCm: Int? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_calibration)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager

        distanceInput = findViewById(R.id.calib_distance)
        status = findViewById(R.id.calib_status)
        startButton = findViewById(R.id.calib_start)
        stopButton = findViewById(R.id.calib_stop)
        saveButton = findViewById(R.id.calib_save)

        startButton.setOnClickListener { requestGpsThenStart() }
        stopButton.setOnClickListener { finishMeasurement() }
        saveButton.setOnClickListener { saveResult() }
        showIdle()
    }

    override fun onPause() {
        // Kalibreringen kører kun, mens skærmen er åben.
        if (running) finishMeasurement()
        super.onPause()
    }

    private fun requestGpsThenStart() {
        val target = distanceInput.text.toString().toIntOrNull()
        if (target == null || target !in 20..5000) {
            Toast.makeText(this, getString(R.string.calib_distance_invalid), Toast.LENGTH_SHORT).show()
            return
        }
        targetMeters = target
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                REQUEST_LOCATION
            )
        } else {
            start()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        // Uden GPS-tilladelse kalibreres der ud fra den indtastede distance.
        if (requestCode == REQUEST_LOCATION) start()
    }

    @SuppressLint("MissingPermission")
    private fun start() {
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (sensor == null) {
            Toast.makeText(this, getString(R.string.no_sensor), Toast.LENGTH_LONG).show()
            return
        }
        running = true
        startSteps = -1f
        steps = 0
        gpsMeters = 0f
        lastFix = null
        gpsFixes = 0
        resultCm = null
        sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_FASTEST)
        if (hasGps()) {
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        startButton.visibility = View.GONE
        stopButton.visibility = View.VISIBLE
        saveButton.visibility = View.GONE
        distanceInput.isEnabled = false
        updateStatus()
    }

    private fun hasGps(): Boolean =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED &&
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)

    private fun stopListening() {
        sensorManager.unregisterListener(this)
        locationManager.removeUpdates(this)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        running = false
    }

    private fun finishMeasurement() {
        if (!running) return
        stopListening()
        // GPS bruges, hvis den har målt mindst halvdelen af strækningen; ellers den indtastede distance.
        val meters = if (gpsFixes >= 5 && gpsMeters >= targetMeters * 0.5f) gpsMeters else targetMeters.toFloat()
        resultCm = if (steps >= 20) (meters * 100 / steps).roundToInt().takeIf { it in 30..150 } else null
        startButton.visibility = View.VISIBLE
        stopButton.visibility = View.GONE
        distanceInput.isEnabled = true
        val cm = resultCm
        if (cm == null) {
            status.text = getString(R.string.calib_too_few)
            saveButton.visibility = View.GONE
        } else {
            status.text = getString(R.string.calib_result, steps, meters.roundToInt(), cm)
            saveButton.visibility = View.VISIBLE
            saveButton.text = getString(R.string.calib_save, cm)
        }
    }

    private fun saveResult() {
        val cm = resultCm ?: return
        StepRepository.setStrideCm(this, cm)
        StepWidgetProvider.updateAll(this)
        Toast.makeText(this, getString(R.string.stride_saved, cm), Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun showIdle() {
        status.text = getString(R.string.calib_intro)
        stopButton.visibility = View.GONE
        saveButton.visibility = View.GONE
    }

    private fun updateStatus() {
        val gps = when {
            !hasGps() -> getString(R.string.calib_no_gps)
            lastFix == null -> getString(R.string.calib_waiting_gps)
            else -> getString(R.string.calib_gps, gpsMeters.roundToInt(), targetMeters, lastFix!!.accuracy.roundToInt())
        }
        status.text = getString(R.string.calib_running, steps) + "\n" + gps
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!running) return
        val total = event.values[0]
        if (startSteps < 0) startSteps = total
        steps = (total - startSteps).toInt()
        updateStatus()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onLocationChanged(location: Location) {
        if (!running || location.accuracy > MAX_ACCURACY_M) return
        val previous = lastFix
        if (previous != null) {
            val d = previous.distanceTo(location)
            // Små hop er GPS-støj; kun bevægelse større end nøjagtigheden tælles med.
            if (d < maxOf(3f, location.accuracy * 0.5f)) return
            gpsMeters += d
        }
        lastFix = location
        gpsFixes++
        updateStatus()
        if (gpsMeters >= targetMeters) finishMeasurement()
    }

    @Deprecated("Kræves af ældre Android-versioner")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    override fun onProviderEnabled(provider: String) = Unit
    override fun onProviderDisabled(provider: String) = Unit

    companion object {
        private const val REQUEST_LOCATION = 10
        private const val MAX_ACCURACY_M = 25f
    }
}
