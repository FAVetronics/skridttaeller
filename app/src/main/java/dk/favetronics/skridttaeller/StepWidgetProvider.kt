package dk.favetronics.skridttaeller

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Hjemmeskærms-widget med dagens skridt og km. */
class StepWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { manager.updateAppWidget(it, buildViews(context)) }
        // Hvis tællingen er stoppet (fx dræbt af systemet), prøv at starte den igen.
        StepCounterService.start(context)
    }

    companion object {
        /** Opdaterer både den store og den lille widget. */
        fun updateAll(context: Context) {
            updateLarge(context)
            StepWidgetSmallProvider.updateAll(context)
            StepWidgetChartProvider.updateAll(context)
        }

        fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        private fun updateLarge(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, StepWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val views = buildViews(context)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        private fun buildViews(context: Context): RemoteViews {
            val steps = StepRepository.todaySteps(context)
            return RemoteViews(context.packageName, R.layout.widget_steps).apply {
                setTextViewText(R.id.widget_steps, StepRepository.formatSteps(steps))
                setTextViewText(R.id.widget_km, StepRepository.formatKm(StepRepository.km(context, steps)))
                setOnClickPendingIntent(R.id.widget_root, openAppIntent(context))
            }
        }
    }
}
