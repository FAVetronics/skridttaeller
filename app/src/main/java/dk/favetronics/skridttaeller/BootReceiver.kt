package dk.favetronics.skridttaeller

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Starter skridttællingen igen efter genstart eller opdatering af appen. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> StepCounterService.start(context)
        }
    }
}
