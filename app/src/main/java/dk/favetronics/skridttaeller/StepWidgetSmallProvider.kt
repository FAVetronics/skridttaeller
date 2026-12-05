package dk.favetronics.skridttaeller

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews

/** Lille 1×1-widget: logo foroven, dagens skridt forneden. */
class StepWidgetSmallProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = buildViews(context)
        appWidgetIds.forEach { manager.updateAppWidget(it, views) }
        StepCounterService.start(context)
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, StepWidgetSmallProvider::class.java))
            if (ids.isEmpty()) return
            val views = buildViews(context)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        private fun buildViews(context: Context): RemoteViews =
            RemoteViews(context.packageName, R.layout.widget_small).apply {
                setTextViewText(R.id.widget_small_steps, StepRepository.formatSteps(StepRepository.todaySteps(context)))
                setOnClickPendingIntent(R.id.widget_small_root, StepWidgetProvider.openAppIntent(context))
            }
    }
}
