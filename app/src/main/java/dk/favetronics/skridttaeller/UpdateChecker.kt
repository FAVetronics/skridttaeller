package dk.favetronics.skridttaeller

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Tjekker om GitHub har en nyere bygning end den installerede.
 * Hver bygning lægges i releasen "seneste" med teksten "versionCode: N".
 */
object UpdateChecker {

    private const val TAG = "UpdateChecker"
    private const val RELEASE_API =
        "https://api.github.com/repos/FAVetronics/skridttaeller/releases/tags/seneste"
    private val VERSION_REGEX = Regex("""versionCode:\s*(\d+)""")

    data class Update(val versionCode: Long, val downloadUrl: String)

    /** Kalder [onResult] på hovedtråden med en ny version, eller null hvis der ingen er. */
    fun check(context: Context, onResult: (Update?) -> Unit) {
        val installed = installedVersionCode(context)
        Thread {
            val update = try {
                fetchLatest()?.takeIf { it.versionCode > installed }
            } catch (e: Exception) {
                Log.i(TAG, "Kunne ikke tjekke for opdatering", e)
                null
            }
            Handler(Looper.getMainLooper()).post { onResult(update) }
        }.start()
    }

    private fun fetchLatest(): Update? {
        val conn = URL(RELEASE_API).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            if (conn.responseCode != 200) return null
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val version = VERSION_REGEX.find(json.optString("body"))?.groupValues?.get(1)?.toLongOrNull()
                ?: return null
            val assets = json.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (asset.optString("name").endsWith(".apk")) {
                    return Update(version, asset.getString("browser_download_url"))
                }
            }
            return null
        } finally {
            conn.disconnect()
        }
    }

    @Suppress("DEPRECATION")
    private fun installedVersionCode(context: Context): Long {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
    }
}
