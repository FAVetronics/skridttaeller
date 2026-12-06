package dk.favetronics.skridttaeller

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var todaySteps: TextView
    private lateinit var todayKm: TextView
    private lateinit var historyList: LinearLayout
    private lateinit var warning: TextView
    private lateinit var strideInput: EditText
    private lateinit var updateButton: Button
    private var tipManager: TipManager? = null

    private val dayFormat = DateTimeFormatter.ofPattern("EEE d. MMM yyyy", Locale.forLanguageTag("da-DK"))

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        todaySteps = findViewById(R.id.today_steps)
        todayKm = findViewById(R.id.today_km)
        historyList = findViewById(R.id.history_list)
        warning = findViewById(R.id.warning)
        strideInput = findViewById(R.id.stride_input)

        strideInput.setText(StepRepository.strideCm(this).toString())
        findViewById<Button>(R.id.stride_save).setOnClickListener { saveStride() }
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
        if (!BuildConfig.SELF_UPDATE) return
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

        historyList.removeAllViews()
        val history = StepRepository.history(this)
        if (history.isEmpty()) {
            historyList.addView(TextView(this).apply {
                text = getString(R.string.no_history)
                setTextColor(getColor(R.color.text_secondary))
            })
        }
        history.forEach { (day, daySteps) ->
            historyList.addView(historyRow(
                day.format(dayFormat).replaceFirstChar { it.uppercase() },
                "${StepRepository.formatSteps(daySteps)} skridt",
                StepRepository.formatKm(StepRepository.km(this, daySteps))
            ))
        }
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

    private fun historyRow(date: String, steps: String, km: String): View {
        val pad = (8 * resources.displayMetrics.density).toInt()
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, pad, 0, pad)
            addView(TextView(context).apply {
                text = date
                setTextColor(getColor(R.color.text_primary))
                textSize = 15f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(context).apply {
                text = "$steps\n$km"
                gravity = Gravity.END
                setTextColor(getColor(R.color.text_secondary))
                textSize = 14f
            })
        }
    }

    private fun saveStride() {
        val cm = strideInput.text.toString().toIntOrNull()
        if (cm == null || cm !in 30..150) {
            Toast.makeText(this, "Skriv en skridtlængde mellem 30 og 150 cm", Toast.LENGTH_SHORT).show()
            return
        }
        StepRepository.setStrideCm(this, cm)
        StepWidgetProvider.updateAll(this)
        Toast.makeText(this, "Skridtlængde gemt: $cm cm", Toast.LENGTH_SHORT).show()
    }

    /** "Giv en kop kaffe": åbner PayPal i browseren. Skjules, hvis der ikke er sat et link. */
    private fun setupCoffeeButton() {
        val button = findViewById<Button>(R.id.coffee_button)
        val note = findViewById<TextView>(R.id.coffee_note)
        if (DONATION_URL.isBlank()) {
            button.visibility = View.GONE
            note.visibility = View.GONE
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
