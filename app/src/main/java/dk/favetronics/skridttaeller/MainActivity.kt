package dk.favetronics.skridttaeller

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var todaySteps: TextView
    private lateinit var todayKm: TextView
    private lateinit var historyChart: StepBarChart
    private lateinit var warning: TextView
    private lateinit var updateButton: Button
    private var tipManager: TipManager? = null


    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        todaySteps = findViewById(R.id.today_steps)
        todayKm = findViewById(R.id.today_km)
        historyChart = findViewById(R.id.history_chart)
        warning = findViewById(R.id.warning)
        findViewById<View>(R.id.settings_button).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        updateButton = findViewById(R.id.update_button)
        setupGoogleTips()
        setupCoffeeButton()

        val missing = Permissions.missingRuntimePermissions(this)
        if (missing.isNotEmpty()) requestPermissions(missing, REQUEST_PERMISSIONS)
    }

    override fun onResume() {
        super.onResume()
        StepRepository.prefs(this).registerOnSharedPreferenceChangeListener(prefsListener)
        StepCounterService.start(this)
        render()
        checkForUpdate()
    }

    /** Viser en download-knap, hvis der findes en nyere version på GitHub. */
    private fun checkForUpdate() {
        if (!BuildConfig.SELF_UPDATE) {
            // Play Butik-versionen: Google Play fortæller, om der er en ny version.
            PlayUpdateChecker.check(this) { available ->
                if (isFinishing || isDestroyed) return@check
                updateButton.visibility = if (available) View.VISIBLE else View.GONE
                updateButton.text = getString(R.string.update_play)
                updateButton.setOnClickListener { PlayUpdateChecker.openStore(this) }
            }
            return
        }
        UpdateChecker.check(this) { update ->
            if (isFinishing || isDestroyed) return@check
            if (update == null) {
                updateButton.visibility = View.GONE
            } else {
                updateButton.visibility = View.VISIBLE
                updateButton.setOnClickListener {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.downloadUrl)))
                }
            }
        }
    }

    override fun onPause() {
        StepRepository.prefs(this).unregisterOnSharedPreferenceChangeListener(prefsListener)
        super.onPause()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        StepCounterService.start(this)
        render()
    }

    private fun render() {
        renderWarning()

        val steps = StepRepository.todaySteps(this)
        todaySteps.text = StepRepository.formatSteps(steps)
        todayKm.text = StepRepository.formatKm(StepRepository.km(this, steps))

        historyChart.setData(StepRepository.allDays(this), StepRepository.strideCm(this))
    }

    /** Tryk uden for grafen skjuler aflæsningen. */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN && ::historyChart.isInitialized) {
            val r = android.graphics.Rect()
            if (!historyChart.getGlobalVisibleRect(r) || !r.contains(ev.rawX.toInt(), ev.rawY.toInt())) {
                historyChart.clearSelection()
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun renderWarning() {
        when {
            !Permissions.hasStepSensor(this) -> {
                warning.text = getString(R.string.no_sensor)
                warning.setOnClickListener(null)
                warning.visibility = View.VISIBLE
            }
            !Permissions.hasActivityRecognition(this) -> {
                warning.text = getString(R.string.permission_missing)
                warning.setOnClickListener { openAppSettings() }
                warning.visibility = View.VISIBLE
            }
            else -> warning.visibility = View.GONE
        }
    }

    /** "Giv en kop kaffe": åbner PayPal i browseren. Skjules, hvis der ikke er sat et link. */
    private fun setupCoffeeButton() {
        val button = findViewById<Button>(R.id.coffee_button)
        if (DONATION_URL.isBlank()) {
            button.visibility = View.GONE
            return
        }
        button.setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(DONATION_URL)))
        }
    }

    /** Knapper til kaffe via Google Play, øverst. Vises kun, hvis produkterne findes i Play Butik. */
    private fun setupGoogleTips() {
        val container = findViewById<LinearLayout>(R.id.tip_buttons)
        val manager = TipManager(
            this,
            onProducts = products@{ products ->
                if (isFinishing || isDestroyed) return@products
                container.removeAllViews()
                products.forEach { product ->
                    val price = product.oneTimePurchaseOfferDetails?.formattedPrice ?: return@forEach
                    container.addView(Button(this).apply {
                        text = "☕ ${product.name}  ·  $price"
                        setOnClickListener { tipManager?.buy(product) }
                    })
                }
            },
            onMessage = { Toast.makeText(this, it, Toast.LENGTH_LONG).show() },
        )
        tipManager = manager
        manager.connect()
    }

    override fun onDestroy() {
        tipManager?.disconnect()
        super.onDestroy()
    }

    private fun openAppSettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }

    companion object {
        private const val REQUEST_PERMISSIONS = 1

        /** PayPal.me-link til "Giv en kop kaffe". Tom = knappen vises ikke. */
        private const val DONATION_URL = "https://www.paypal.me/FAVetronics"
    }
}
