package dk.favetronics.skridttaeller

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.time.LocalDate

/**
 * Eksport og import af historik og indstillinger som en JSON-fil,
 * så intet går tabt ved skift af telefon eller fra GitHub- til Play-versionen.
 */
object BackupManager {

    class WrongFileException : Exception()

    private const val FORMAT = "skridttaeller-backup"
    private const val VERSION = 1

    fun export(context: Context, uri: Uri): Int {
        val days = StepRepository.allDays(context)
        val json = JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("exported", LocalDate.now().toString())
            .put("stride_cm", StepRepository.strideCm(context))
            .put("days", JSONObject().apply { days.forEach { (day, steps) -> put(day.toString(), steps) } })
        context.contentResolver.openOutputStream(uri, "wt").use { out ->
            requireNotNull(out) { "Kunne ikke åbne filen" }.write(json.toString(2).toByteArray())
        }
        return days.size
    }

    /** Fletter filen ind: for hvert døgn beholdes det højeste antal skridt. Returnerer antal døgn i filen. */
    fun import(context: Context, uri: Uri): Int {
        val text = context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Kunne ikke åbne filen" }.bufferedReader().readText()
        }
        val json = JSONObject(text)
        if (json.optString("format") != FORMAT) throw WrongFileException()
        val daysJson = json.getJSONObject("days")
        val days = mutableMapOf<LocalDate, Int>()
        daysJson.keys().forEach { key ->
            val day = runCatching { LocalDate.parse(key) }.getOrNull() ?: return@forEach
            days[day] = daysJson.getInt(key)
        }
        StepRepository.mergeDays(context, days)
        json.optInt("stride_cm", 0).takeIf { it in 30..150 }?.let { StepRepository.setStrideCm(context, it) }
        return days.size
    }
}
