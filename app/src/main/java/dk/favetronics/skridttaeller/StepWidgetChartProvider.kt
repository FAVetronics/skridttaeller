package dk.favetronics.skridttaeller

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.widget.RemoteViews
import kotlin.math.roundToInt

/** 4×3-widget: dagens skridt og km øverst, søjler for de sidste 7 døgn nedenunder. */
class StepWidgetChartProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { update(context, manager, it) }
        StepCounterService.start(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        update(context, manager, appWidgetId)
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(ComponentName(context, StepWidgetChartProvider::class.java))
                .forEach { update(context, manager, it) }
        }

        private fun update(context: Context, manager: AppWidgetManager, id: Int) {
            val steps = StepRepository.todaySteps(context)
            val views = RemoteViews(context.packageName, R.layout.widget_chart).apply {
                setTextViewText(R.id.widget_chart_steps, StepRepository.formatSteps(steps))
                setTextViewText(R.id.widget_chart_km, StepRepository.formatKm(StepRepository.km(context, steps)))
                setOnClickPendingIntent(R.id.widget_chart_root, StepWidgetProvider.openAppIntent(context))
                chartBitmap(context, manager, id)?.let { setImageViewBitmap(R.id.widget_chart_image, it) }
            }
            manager.updateAppWidget(id, views)
        }

        /** Tegner søjlerne i widgettens størrelse (begrænset, så billedet ikke bliver for stort). */
        private fun chartBitmap(context: Context, manager: AppWidgetManager, id: Int) = try {
            val options = manager.getAppWidgetOptions(id)
            val widthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 300).takeIf { it > 0 } ?: 300
            val heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 200).takeIf { it > 0 } ?: 200
            val density = context.resources.displayMetrics.density
            // Plads til padding og tallene øverst.
            val chartWDp = (widthDp - 24).coerceAtLeast(100)
            val chartHDp = (heightDp - 24 - 64).coerceAtLeast(60)
            val scale = minOf(density, 900f / chartWDp)
            val chart = StepBarChart(context).apply {
                setData(StepRepository.allDays(context), StepRepository.strideCm(context))
                setFixedDays(7)
            }
            chart.renderBitmap((chartWDp * scale).roundToInt(), (chartHDp * scale).roundToInt())
        } catch (e: Exception) {
            android.util.Log.w("StepWidgetChart", "Kunne ikke tegne diagram", e)
            null
        }
    }
}
