package cz.stanislav.pocasigraf

import android.graphics.*
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Full edge-to-edge 24-hour temperature + rain/snow forecast graph
 * rendered at 1.5x (534 x 288 px) for the 356 x 192 lower semicircle slot.
 */
object WeatherGraphRenderer {

    const val WIDTH = 534
    const val HEIGHT = 288

    fun render(snapshot: WeatherSnapshot, theme: GraphTheme): Bitmap {
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        val points = snapshot.points
        if (points.size < 2) return bmp

        val mono = theme.isMono
        val accent = if (mono) Color.WHITE else theme.accentColor
        val freezeColor = if (mono) Color.argb(200, 255, 255, 255) else Color.parseColor("#38BDF8")
        val freezeLabelColor = if (mono) Color.WHITE else Color.parseColor("#7DD3FC")

        // Tier 1: Full-width Temperature Curve (fills upper semicircle cleanly!)
        val x1L = 32f
        val x1R = 502f
        val tTopY = 52f
        val tBotY = 142f

        val temps = points.map { it.tempC }
        val minT = temps.minOrNull() ?: 0.0
        val maxT = temps.maxOrNull() ?: 5.0
        val span = max(maxT - minT, 5.0)
        val maxPrecip = max(2.5, points.maxOf { max(it.rainMm, it.snowCm) })

        val xs = FloatArray(points.size) { i ->
            x1L + (i.toFloat() / (points.size - 1)) * (x1R - x1L)
        }
        val ys = FloatArray(points.size) { i ->
            (tBotY - ((points[i].tempC - minT) / span) * (tBotY - tTopY)).toFloat()
        }

        // Subtle midnight vertical dotted line
        snapshot.midnightFraction?.let { mf ->
            val midX = x1L + mf.coerceIn(0.05f, 0.95f) * (x1R - x1L)
            val midPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (mono) Color.argb(65, 255, 255, 255) else Color.parseColor("#333B48")
                strokeWidth = 2f
                style = Paint.Style.STROKE
                pathEffect = DashPathEffect(floatArrayOf(4f, 5f), 0f)
            }
            canvas.drawLine(midX, 26f, midX, 218f, midPaint)
        }

        // Dashed 0°C freezing line
        if (minT <= 0.0 && maxT >= 0.0) {
            val y0 = (tBotY - ((0.0 - minT) / span) * (tBotY - tTopY)).toFloat()
            val zeroPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (mono) Color.argb(145, 255, 255, 255) else Color.parseColor("#B038BDF8")
                strokeWidth = 2.2f
                style = Paint.Style.STROKE
                pathEffect = DashPathEffect(floatArrayOf(7f, 5f), 0f)
            }
            canvas.drawLine(x1L - 8f, y0, x1R + 8f, y0, zeroPaint)
        }

        // Smooth cubic path + soft vertical gradient fill
        val fullPath = Path().apply {
            moveTo(xs[0], ys[0])
            for (i in 0 until points.size - 1) {
                val mx = (xs[i] + xs[i + 1]) / 2f
                cubicTo(mx, ys[i], mx, ys[i + 1], xs[i + 1], ys[i + 1])
            }
        }
        val areaPath = Path(fullPath).apply {
            lineTo(xs.last(), tBotY + 14f)
            lineTo(xs.first(), tBotY + 14f)
            close()
        }
        val topAlphaAccent = Color.argb(85, Color.red(accent), Color.green(accent), Color.blue(accent))
        val areaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(0f, tTopY, 0f, tBotY + 14f, topAlphaAccent, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        }
        canvas.drawPath(areaPath, areaPaint)

        // Bold segment-colored temperature curve (7.5px stroke)
        val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 7.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (i in 0 until points.size - 1) {
            val seg = Path().apply {
                moveTo(xs[i], ys[i])
                val mx = (xs[i] + xs[i + 1]) / 2f
                cubicTo(mx, ys[i], mx, ys[i + 1], xs[i + 1], ys[i + 1])
            }
            val avgT = (points[i].tempC + points[i + 1].tempC) / 2.0
            curvePaint.color = if (avgT <= 0.0) freezeColor else accent
            canvas.drawPath(seg, curvePaint)
        }

        // Key points: Now (0), Min, Max (large 31px bold labels!)
        val minIdx = temps.indices.minByOrNull { temps[it] } ?: 0
        val maxIdx = temps.indices.reversed().maxByOrNull { temps[it] } ?: 0
        val keyIndices = linkedSetOf(0, minIdx, maxIdx).toList()

        val dotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val dotClearHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        val dotStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.BLACK
            strokeWidth = 3.2f
        }
        val tempTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val tempHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            style = Paint.Style.STROKE
            strokeWidth = 7f
            strokeJoin = Paint.Join.ROUND
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }

        var lastLabelX = -999f
        for (idx in keyIndices.sorted()) {
            val px = xs[idx]
            val py = ys[idx]
            val isFreeze = points[idx].tempC <= 0.0
            val r = if (idx == 0) 8.8f else 7.6f
            dotFill.color = if (isFreeze) freezeLabelColor else Color.WHITE
            if (mono) {
                canvas.drawCircle(px, py, r + 3.2f, dotClearHalo)
                canvas.drawCircle(px, py, r, dotFill)
            } else {
                canvas.drawCircle(px, py, r, dotFill)
                canvas.drawCircle(px, py, r, dotStroke)
            }

            if (idx != 0 && abs(px - lastLabelX) < 74f) continue
            lastLabelX = px

            tempTextPaint.color = if (isFreeze) freezeLabelColor else Color.WHITE
            val align = when (idx) {
                0 -> Paint.Align.LEFT
                points.lastIndex -> Paint.Align.RIGHT
                else -> Paint.Align.CENTER
            }
            tempTextPaint.textAlign = align
            tempHaloPaint.textAlign = align
            val txt = "${points[idx].tempC.roundToInt()}°C"
            val offsetY = if (idx == minIdx && idx != 0) 23f else 18f
            val ty = (py - offsetY).coerceAtLeast(30f)
            canvas.drawText(txt, px, ty, tempHaloPaint)
            canvas.drawText(txt, px, ty, tempTextPaint)
        }

        // Tier 2: Dedicated Rain & Snow Bars cleanly tapered inside lower semicircle
        val x2L = 94f
        val x2R = 440f
        val barBaseY = 216f
        val maxBarH = 52f
        val barW = 20f

        val baseLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (mono) Color.argb(65, 255, 255, 255) else Color.parseColor("#2E3542")
            strokeWidth = 2.0f
        }
        canvas.drawLine(x2L - 10f, barBaseY, x2R + 10f, barBaseY, baseLinePaint)

        val rainFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (mono) Color.argb(115, 255, 255, 255) else Color.argb(180, 59, 130, 246)
        }
        val rainStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.8f
            color = if (mono) Color.argb(230, 255, 255, 255) else Color.parseColor("#60A5FA")
        }
        val snowFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (mono) Color.argb(55, 255, 255, 255) else Color.argb(95, 186, 230, 253)
        }
        val snowHatch = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            color = Color.argb(215, 255, 255, 255)
        }
        val snowStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.0f
            color = Color.WHITE
        }
        val dryDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (mono) Color.argb(75, 255, 255, 255) else Color.parseColor("#3C4454")
        }

        for (i in points.indices) {
            val bx = x2L + (i.toFloat() / (points.size - 1)) * (x2R - x2L)
            val p = points[i]
            val isSnow = p.snowCm > 0.05 && p.snowCm >= p.rainMm
            val v = if (isSnow) p.snowCm else p.rainMm
            if (v > 0.05) {
                val h = max(11f, ((v / maxPrecip) * maxBarH).toFloat()).coerceAtMost(maxBarH)
                val rect = RectF(bx - barW / 2f, barBaseY - h, bx + barW / 2f, barBaseY)
                if (isSnow) {
                    canvas.drawRoundRect(rect, 4.5f, 4.5f, snowFill)
                    canvas.save()
                    val clip = Path().apply { addRoundRect(rect, 4.5f, 4.5f, Path.Direction.CW) }
                    canvas.clipPath(clip)
                    var d = -h
                    while (d < barW + h) {
                        canvas.drawLine(rect.left + d, rect.bottom, rect.left + d + h, rect.top, snowHatch)
                        d += 8.0f
                    }
                    canvas.restore()
                    canvas.drawRoundRect(rect, 4.5f, 4.5f, snowStroke)
                } else {
                    canvas.drawRoundRect(rect, 4.5f, 4.5f, rainFill)
                    canvas.drawRoundRect(rect, 4.5f, 4.5f, rainStroke)
                }
            } else {
                canvas.drawCircle(bx, barBaseY - 5f, 2.5f, dryDotPaint)
            }
        }

        // Tier 3: Clean clock hour labels without leading zeros (e.g. 23h, 5h, 11h, 17h, 23h; 0h at midnight)
        val x3L = 122f
        val x3R = 412f
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 25f
            textAlign = Paint.Align.CENTER
        }
        for (idx in listOf(0, 3, 6, 9, 12)) {
            if (idx >= points.size) continue
            val tx = x3L + (idx.toFloat() / (points.size - 1)) * (x3R - x3L)
            axisPaint.color = if (idx == 0) accent else (if (mono) Color.argb(165, 255, 255, 255) else Color.parseColor("#B4BCC8"))
            axisPaint.typeface = Typeface.create(Typeface.SANS_SERIF, if (idx == 0) Typeface.BOLD else Typeface.NORMAL)
            canvas.drawText("${points[idx].hourOfDay}h", tx, 246f, axisPaint)
        }

        // Bottom 6 o'clock summary line (auto-sized so even mixed snow+rain never touches bottom rims!)
        val summaryText = buildSummary(snapshot)
        val summaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = if (summaryText.length > 20) 18.5f else 22f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            color = when {
                mono -> Color.argb(225, 255, 255, 255)
                snapshot.totalSnowCm >= 0.2 -> Color.parseColor("#BAE6FD")
                snapshot.totalRainMm >= 0.2 -> Color.parseColor("#60A5FA")
                else -> Color.parseColor("#CBD5E1")
            }
        }
        canvas.drawText(summaryText, WIDTH / 2f, 275f, summaryPaint)

        return bmp
    }

    private fun buildSummary(s: WeatherSnapshot): String {
        val snow = s.totalSnowCm
        val rain = s.totalRainMm
        val fmt1: (Double) -> String = { v -> String.format(Locale("cs", "CZ"), "%.1f", v) }

        return when {
            snow >= 0.2 && rain >= 0.2 -> "Sníh ${fmt1(snow)}cm · Déšť ${fmt1(rain)}mm"
            snow >= 0.2 -> "Sníh ${fmt1(snow)} cm (${s.maxPrecipProb} %)"
            rain >= 0.2 -> "Déšť ${fmt1(rain)} mm (${s.maxPrecipProb} %)"
            s.isFallback -> "Klepněte pro načtení"
            else -> "Bez srážek"
        }
    }
}
