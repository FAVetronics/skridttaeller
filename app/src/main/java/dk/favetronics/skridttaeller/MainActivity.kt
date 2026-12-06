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

    private val dayFormat = DateTimeFormatter.ofPattern(
        android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMMyyyy")
    )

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
        findViewById<Button>(R.id.backup_export).setOnClickListener { startExport() }
        findViewById<Button>(R.id.backup_import).setOnClickListener { startImport() }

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
                day.format(dayFormat).replaceFirstChar { it.titlecase(Locale.getDefault()) },
                getString(R.string.steps_count, StepRepository.formatSteps(daySteps)),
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
            Toast.makeText(this, getString(R.string.stride_invalid), Toast.LENGTH_SHORT).show()
            return
        }
        StepRepository.setStrideCm(this, cm)
        StepWidgetProvider.updateAll(this)
        Toast.makeText(this, getString(R.string.stride_saved, cm), Toast.LENGTH_SHORT).show()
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

    private fun startExport() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "skridttaeller-${java.time.LocalDate.now()}.json")
        }
        startActivityForResult(intent, REQUEST_EXPORT)
    }

    private fun startImport() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, REQUEST_IMPORT)
    }

    @Deprecated("Activity-API; fint til en simpel app uden AndroidX")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        val text = try {
            when (requestCode) {
                REQUEST_EXPORT -> getString(R.string.backup_saved, BackupManager.export(this, uri))
                REQUEST_IMPORT -> {
                    val count = BackupManager.import(this, uri)
                    strideInput.setText(StepRepository.strideCm(this).toString())
                    StepWidgetProvider.updateAll(this)
                    render()
                    getString(R.string.backup_loaded, count)
                }
                else -> return
            }
        } catch (e: Exception) {
            if (e is BackupManager.WrongFileException) getString(R.string.backup_wrong_file) else getString(R.string.backup_error)
        }
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }

    private fun openAppSettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }

    companion object {
        private const val REQUEST_PERMISSIONS = 1
        private const val REQUEST_EXPORT = 2
        private const val REQUEST_IMPORT = 3

        /** PayPal.me-link til "Giv en kop kaffe". Tom = knappen vises ikke. */
        private const val DONATION_URL = "https://www.paypal.me/FAVetronics"
    }
}
