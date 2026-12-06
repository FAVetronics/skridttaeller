package dk.favetronics.skridttaeller

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Søjlediagram over skridt pr. døgn.
 * - I dag står altid yderst til højre.
 * - Knib med to fingre for at vise flere eller færre døgn.
 * - Tryk eller træk en finger hen over søjlerne for at aflæse præcise tal.
 */
class StepBarChart @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private var days: List<Pair<LocalDate, Int>> = emptyList()
    private var strideCm = StepRepository.DEFAULT_STRIDE_CM
    private var visibleDays = 14f
    private var selected: Int? = null

    private val density = resources.displayMetrics.density
    private val scaled = resources.displayMetrics.scaledDensity

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF8CC7A8.toInt() }
    private val todayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.accent) }
    private val selectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF145A39.toInt() }
    private val gridPaint = Paint().apply { color = 0x22000000; strokeWidth = density }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.text_secondary); textSize = 11 * scaled
    }
    private val tipBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xF0202124.toInt() }
    private val tipText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = 13 * scaled }
    private val tipBold = Paint(tipText).apply { isFakeBoldText = true }

    /** Dato kun med tal og uden årstal: dag/måned, fx 4/12. */
    private val shortDate = DateTimeFormatter.ofPattern("d/M")

    private val hideTooltip = Runnable { clearSelection() }

    fun clearSelection() {
        removeCallbacks(hideTooltip)
        if (selected != null) {
            selected = null
            invalidate()
        }
    }

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            visibleDays = (visibleDays / detector.scaleFactor).coerceIn(MIN_DAYS, maxDays())
            selected = null
            invalidate()
            return true
        }
    })

    /** [history] er alle døgn med skridt; manglende døgn vises som 0. */
    fun setData(history: Map<LocalDate, Int>, strideCm: Int) {
        val today = LocalDate.now()
        val first = history.keys.minOrNull()?.takeIf { it.isBefore(today) } ?: today
        val start = minOf(first, today.minusDays(MIN_DAYS.toLong() - 1))
        val count = ChronoUnit.DAYS.between(start, today).toInt() + 1
        days = (0 until count).map { i -> start.plusDays(i.toLong()).let { it to (history[it] ?: 0) } }
        this.strideCm = strideCm
        if (!fixedDays) visibleDays = visibleDays.coerceIn(MIN_DAYS, maxDays())
        selected = selected?.takeIf { it < days.size }
        invalidate()
    }

    private fun maxDays() = max(MIN_DAYS, minOf(MAX_DAYS, days.size.toFloat()))

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(heightMeasureSpec)
        } else {
            (220 * density).roundToInt()
        }
        setMeasuredDimension(w, h)
    }

    /** Fast antal døgn (bruges af widgetten). */
    fun setFixedDays(count: Int) {
        visibleDays = count.toFloat()
        fixedDays = true
        invalidate()
    }

    private var fixedDays = false

    /** Tegner diagrammet som et billede, fx til en widget. */
    fun renderBitmap(widthPx: Int, heightPx: Int): android.graphics.Bitmap {
        measure(
            MeasureSpec.makeMeasureSpec(widthPx, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(heightPx, MeasureSpec.EXACTLY)
        )
        layout(0, 0, widthPx, heightPx)
        val bitmap = android.graphics.Bitmap.createBitmap(widthPx, heightPx, android.graphics.Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap))
        return bitmap
    }

    // Geometri
    private val leftAxis get() = 40 * density
    private val bottomAxis get() = 22 * density
    private val topPad get() = 20 * density
    private fun plotRight() = width - 4 * density
    private fun slot() = (plotRight() - leftAxis) / visibleDays

    /** Index i [days] for søjlen ved x, eller null. */
    private fun indexAt(x: Float): Int? {
        if (days.isEmpty() || x < leftAxis) return null
        val fromRight = ((plotRight() - x) / slot()).toInt()
        val i = days.lastIndex - fromRight
        return i.takeIf { it in days.indices }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                removeCallbacks(hideTooltip)
                parent?.requestDisallowInterceptTouchEvent(true)
                selected = indexAt(event.x); invalidate()
            }
            MotionEvent.ACTION_MOVE -> if (!scaleDetector.isInProgress && event.pointerCount == 1) {
                selected = indexAt(event.x); invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                // Aflæsningen forsvinder af sig selv efter 10 sekunder.
                if (selected != null) postDelayed(hideTooltip, 10_000)
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        if (days.isEmpty()) return
        val bottom = height - bottomAxis
        val plotH = bottom - topPad
        val slot = slot()
        val firstVisible = max(0, days.size - ceil(visibleDays).toInt())
        val visible = days.subList(firstVisible, days.size)
        val maxY = niceMax(visible.maxOf { it.second })

        // Gitterlinjer og y-akse
        for (k in 0..2) {
            val v = maxY * k / 2
            val y = bottom - plotH * k / 2
            canvas.drawLine(leftAxis, y, plotRight(), y, gridPaint)
            canvas.drawText(shortNumber(v), 2 * density, y - 4 * density, labelPaint)
        }

        // Søjler fra højre (i dag) mod venstre
        val gap = if (slot > 6 * density) slot * 0.2f else 0f
        // Alle datoer skrives fuldt (d/M); vis så mange, der er plads til.
        val labelWidth = labelPaint.measureText("30/12") + 6 * density
        val labelEvery = ceil(labelWidth / slot).toInt().coerceAtLeast(1)
        for (i in days.indices.reversed()) {
            val pos = days.lastIndex - i
            val right = plotRight() - pos * slot
            val left = right - slot
            if (right < leftAxis) break
            val (day, steps) = days[i]
            val h = if (maxY == 0) 0f else plotH * steps / maxY
            val paint = when {
                i == selected -> selectedPaint
                i == days.lastIndex -> todayPaint
                else -> barPaint
            }
            canvas.drawRect(max(left + gap / 2, leftAxis), bottom - h, right - gap / 2, bottom, paint)
            if (i == selected) selectedTop = bottom - h

            if (pos % labelEvery == 0) {
                val label = day.format(shortDate)
                val tw = labelPaint.measureText(label)
                val cx = (left + right) / 2
                if (cx - tw / 2 >= leftAxis) canvas.drawText(label, cx - tw / 2, height - 6 * density, labelPaint)
            }
        }

        selected?.let { drawTooltip(canvas, it, slot, selectedTop) }
    }

    private var selectedTop = 0f

    private fun drawTooltip(canvas: Canvas, i: Int, slot: Float, barTop: Float) {
        val (day, steps) = days[i]
        val line1 = day.format(shortDate)
        val line2 = context.getString(R.string.steps_count, StepRepository.formatSteps(steps))
        val line3 = StepRepository.formatKm(steps * strideCm / 100_000.0)
        val pad = 8 * density
        val lineH = tipText.textSize * 1.3f
        val w = maxOf(tipText.measureText(line1), tipBold.measureText(line2), tipText.measureText(line3)) + 2 * pad
        val h = 3 * lineH + 2 * pad - (lineH - tipText.textSize)
        val cx = plotRight() - (days.lastIndex - i) * slot - slot / 2
        val left = (cx - w / 2).coerceIn(leftAxis, plotRight() - w)
        val rect = RectF(left, topPad, left + w, topPad + h)
        if (barTop > rect.bottom) canvas.drawLine(cx, rect.bottom, cx, barTop, gridPaint)
        canvas.drawRoundRect(rect, 6 * density, 6 * density, tipBg)
        val base = rect.top + pad + tipText.textSize * 0.85f
        canvas.drawText(line1, left + pad, base, tipText)
        canvas.drawText(line2, left + pad, base + lineH, tipBold)
        canvas.drawText(line3, left + pad, base + 2 * lineH, tipText)
    }

    private fun niceMax(v: Int): Int {
        if (v <= 0) return 1000
        val mag = 10.0.pow(ceil(log10(v.toDouble())) - 1)
        val steps = listOf(1.0, 2.0, 2.5, 5.0, 10.0)
        return (steps.first { it * mag >= v } * mag).toInt()
    }

    private fun shortNumber(v: Int): String =
        if (v >= 1000) String.format(Locale.getDefault(), "%.1fk", v / 1000.0).replace(Regex("[.,]0k$"), "k") else v.toString()

    companion object {
        private const val MIN_DAYS = 7f
        private const val MAX_DAYS = 365f
    }
}
