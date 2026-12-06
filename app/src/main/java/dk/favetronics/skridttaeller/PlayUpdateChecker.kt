package dk.favetronics.skridttaeller

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.install.model.UpdateAvailability

/**
 * Play Butik-versionen: spørger Google Play, om der findes en nyere version.
 * Selve opdateringen sker i Play Butik (Googles regler).
 */
object PlayUpdateChecker {

    fun check(context: Context, onResult: (Boolean) -> Unit) {
        try {
            AppUpdateManagerFactory.create(context).appUpdateInfo
                .addOnSuccessListener { info ->
                    onResult(info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE)
                }
                .addOnFailureListener { onResult(false) }
        } catch (e: Exception) {
            Log.i("PlayUpdateChecker", "Kunne ikke tjekke Play for opdatering", e)
            onResult(false)
        }
    }

    fun openStore(context: Context) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${context.packageName}"))
        try {
            context.startActivity(market)
        } catch (e: Exception) {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${context.packageName}"))
            )
        }
    }
}
