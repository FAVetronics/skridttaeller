package dk.favetronics.skridttaeller

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import java.time.LocalDate

/** Indstillinger: skridtlængde og sikkerhedskopi. */
class SettingsActivity : Activity() {

    private lateinit var strideInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        strideInput = findViewById(R.id.stride_input)
        strideInput.setText(StepRepository.strideCm(this).toString())
        findViewById<Button>(R.id.stride_save).setOnClickListener { saveStride() }
        findViewById<Button>(R.id.calib_open).setOnClickListener {
            startActivity(Intent(this, CalibrationActivity::class.java))
        }
        findViewById<Button>(R.id.backup_export).setOnClickListener { startExport() }
        findViewById<Button>(R.id.backup_import).setOnClickListener { startImport() }
    }

    override fun onResume() {
        super.onResume()
        // Vis ny værdi efter kalibrering.
        strideInput.setText(StepRepository.strideCm(this).toString())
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

    private fun startExport() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "skridttaeller-${LocalDate.now()}.json")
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
                    getString(R.string.backup_loaded, count)
                }
                else -> return
            }
        } catch (e: Exception) {
            if (e is BackupManager.WrongFileException) getString(R.string.backup_wrong_file) else getString(R.string.backup_error)
        }
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }

    companion object {
        private const val REQUEST_EXPORT = 2
        private const val REQUEST_IMPORT = 3
    }
}
