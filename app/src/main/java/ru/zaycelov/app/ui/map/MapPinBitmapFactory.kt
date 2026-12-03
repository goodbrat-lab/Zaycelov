package ru.zaycelov.app.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface

/**
 * Generates crisp, high-contrast teardrop map pin bitmaps + built-in Russian label pills
 * for MapLibre `SymbolLayer` (100% offline — zero remote font PBF dependency!).
 */
object MapPinBitmapFactory {

    const val ICON_CAR = "zaycelov_pin_car"
    const val ICON_HARVESTED = "zaycelov_pin_harvested"
    const val ICON_SIGHTED = "zaycelov_pin_sighted"
    const val ICON_TRACKS = "zaycelov_pin_tracks"
    const val ICON_PREDATOR = "zaycelov_pin_predator"
    const val ICON_NOTE = "zaycelov_pin_note"

    fun buildAllPinBitmaps(): Map<String, Bitmap> = mapOf(
        ICON_CAR to createLabeledPin(
            bgColor = Color.parseColor("#1565C0"),
            label = "АВТО",
            symbolDrawer = ::drawCarSymbol,
        ),
        ICON_HARVESTED to createLabeledPin(
            bgColor = Color.parseColor("#E65100"),
            label = "ДОБЫЛ",
            symbolDrawer = ::drawCrosshairTrophySymbol,
        ),
        ICON_SIGHTED to createLabeledPin(
            bgColor = Color.parseColor("#2E7D32"),
            label = "ВИДЕЛ",
            symbolDrawer = ::drawHareSymbol,
        ),
        ICON_TRACKS to createLabeledPin(
            bgColor = Color.parseColor("#F9A825"),
            fgColor = Color.parseColor("#1B1B1B"),
            label = "СЛЕДЫ",
            symbolDrawer = ::drawPawSymbol,
        ),
        ICON_PREDATOR to createLabeledPin(
            bgColor = Color.parseColor("#C62828"),
            label = "ХИЩНИК",
            symbolDrawer = ::drawWarningSymbol,
        ),
        ICON_NOTE to createLabeledPin(
            bgColor = Color.parseColor("#00838F"),
            label = "ПОЛЕ",
            symbolDrawer = ::drawFlagNoteSymbol,
        ),
    )

    private fun createLabeledPin(
        bgColor: Int,
        fgColor: Int = Color.WHITE,
        label: String,
        symbolDrawer: (Canvas, Float, Float, Float, Paint) -> Unit,
    ): Bitmap {
        // Total bitmap: top pill label + teardrop pin whose sharp tip sits at bottom center (anchor = BOTTOM)
        val w = 148
        val h = 142
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val cx = w / 2f
        val headCy = 72f
        val radius = 34f
        val tipY = 134f

        // 1. Top readable label pill ("ДОБЫЛ", "АВТО", "ВИДЕЛ"...)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 20f
        }
        val pillW = (textPaint.measureText(label) + 24f).coerceAtMost(w - 6f)
        val pillRect = RectF(cx - pillW / 2f, 4f, cx + pillW / 2f, 32f)
        val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(225, 18, 26, 20)
            style = Paint.Style.FILL
        }
        val pillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        canvas.drawRoundRect(pillRect, 12f, 12f, pillBg)
        canvas.drawRoundRect(pillRect, 12f, 12f, pillStroke)
        canvas.drawText(label, cx, 25f, textPaint)

        // 2. Ground shadow at pin tip
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(105, 0, 0, 0)
            style = Paint.Style.FILL
        }
        canvas.drawOval(RectF(cx - 15f, tipY - 5f, cx + 15f, tipY + 5f), shadowPaint)

        // 3. Teardrop pin body
        val pinPath = Path().apply {
            addCircle(cx, headCy, radius, Path.Direction.CW)
            moveTo(cx - radius * 0.72f, headCy + radius * 0.62f)
            lineTo(cx, tipY)
            lineTo(cx + radius * 0.72f, headCy + radius * 0.62f)
            close()
        }

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 6.5f
            strokeJoin = Paint.Join.ROUND
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColor
            style = Paint.Style.FILL
        }
        canvas.drawPath(pinPath, borderPaint)
        canvas.drawPath(pinPath, fillPaint)

        val innerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(38, 0, 0, 0)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, headCy, radius * 0.74f, innerBgPaint)

        val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgColor
            style = Paint.Style.FILL
            strokeWidth = 4.2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        symbolDrawer(canvas, cx, headCy, radius * 0.58f, fgPaint)

        return bmp
    }

    private fun drawCarSymbol(c: Canvas, cx: Float, cy: Float, r: Float, p: Paint) {
        c.drawRoundRect(RectF(cx - r * 0.92f, cy - r * 0.10f, cx + r * 0.92f, cy + r * 0.42f), 6f, 6f, p)
        val cabin = Path().apply {
            moveTo(cx - r * 0.62f, cy - r * 0.10f)
            lineTo(cx - r * 0.40f, cy - r * 0.58f)
            lineTo(cx + r * 0.42f, cy - r * 0.58f)
            lineTo(cx + r * 0.66f, cy - r * 0.10f)
            close()
        }
        c.drawPath(cabin, p)
        val cut = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1565C0"); style = Paint.Style.FILL }
        c.drawRoundRect(RectF(cx - r * 0.34f, cy - r * 0.46f, cx + r * 0.34f, cy - r * 0.14f), 3f, 3f, cut)
        c.drawCircle(cx - r * 0.54f, cy + r * 0.48f, r * 0.24f, p)
        c.drawCircle(cx + r * 0.54f, cy + r * 0.48f, r * 0.24f, p)
    }

    private fun drawCrosshairTrophySymbol(c: Canvas, cx: Float, cy: Float, r: Float, p: Paint) {
        val strokeP = Paint(p).apply { style = Paint.Style.STROKE; strokeWidth = 4.4f }
        c.drawCircle(cx, cy, r * 0.72f, strokeP)
        c.drawLine(cx - r, cy, cx - r * 0.32f, cy, strokeP)
        c.drawLine(cx + r * 0.32f, cy, cx + r, cy, strokeP)
        c.drawLine(cx, cy - r, cx, cy - r * 0.32f, strokeP)
        c.drawLine(cx, cy + r * 0.32f, cx, cy + r, strokeP)
        c.drawCircle(cx, cy, r * 0.16f, p)
    }

    private fun drawHareSymbol(c: Canvas, cx: Float, cy: Float, r: Float, p: Paint) {
        c.drawOval(RectF(cx - r * 0.65f, cy - r * 0.12f, cx + r * 0.42f, cy + r * 0.48f), p)
        c.drawCircle(cx + r * 0.48f, cy - r * 0.16f, r * 0.28f, p)
        val ear1 = Path().apply {
            moveTo(cx + r * 0.36f, cy - r * 0.32f)
            lineTo(cx + r * 0.18f, cy - r * 0.96f)
            lineTo(cx + r * 0.44f, cy - r * 0.88f)
            close()
        }
        val ear2 = Path().apply {
            moveTo(cx + r * 0.52f, cy - r * 0.32f)
            lineTo(cx + r * 0.56f, cy - r * 0.94f)
            lineTo(cx + r * 0.76f, cy - r * 0.80f)
            close()
        }
        c.drawPath(ear1, p)
        c.drawPath(ear2, p)
        c.drawCircle(cx - r * 0.74f, cy + r * 0.08f, r * 0.16f, p)
        c.drawLine(cx - r * 0.42f, cy + r * 0.38f, cx - r * 0.72f, cy + r * 0.76f, p)
        c.drawLine(cx + r * 0.32f, cy + r * 0.36f, cx + r * 0.68f, cy + r * 0.72f, p)
    }

    private fun drawPawSymbol(c: Canvas, cx: Float, cy: Float, r: Float, p: Paint) {
        c.drawOval(RectF(cx - r * 0.46f, cy - r * 0.02f, cx + r * 0.46f, cy + r * 0.68f), p)
        c.drawOval(RectF(cx - r * 0.76f, cy - r * 0.48f, cx - r * 0.40f, cy - r * 0.04f), p)
        c.drawOval(RectF(cx - r * 0.34f, cy - r * 0.76f, cx - r * 0.02f, cy - r * 0.26f), p)
        c.drawOval(RectF(cx + r * 0.02f, cy - r * 0.76f, cx + r * 0.34f, cy - r * 0.26f), p)
        c.drawOval(RectF(cx + r * 0.40f, cy - r * 0.48f, cx + r * 0.76f, cy - r * 0.04f), p)
    }

    private fun drawWarningSymbol(c: Canvas, cx: Float, cy: Float, r: Float, p: Paint) {
        val tri = Path().apply {
            moveTo(cx, cy - r * 0.85f)
            lineTo(cx - r * 0.88f, cy + r * 0.68f)
            lineTo(cx + r * 0.88f, cy + r * 0.68f)
            close()
        }
        c.drawPath(tri, p)
        val cut = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C62828")
            style = Paint.Style.FILL
            strokeWidth = 4.5f
            strokeCap = Paint.Cap.ROUND
        }
        c.drawLine(cx, cy - r * 0.32f, cx, cy + r * 0.18f, cut)
        c.drawCircle(cx, cy + r * 0.44f, r * 0.11f, cut)
    }

    private fun drawFlagNoteSymbol(c: Canvas, cx: Float, cy: Float, r: Float, p: Paint) {
        c.drawLine(cx - r * 0.52f, cy - r * 0.78f, cx - r * 0.52f, cy + r * 0.82f, p)
        val flag = Path().apply {
            moveTo(cx - r * 0.52f, cy - r * 0.76f)
            lineTo(cx + r * 0.74f, cy - r * 0.42f)
            lineTo(cx - r * 0.52f, cy - r * 0.04f)
            close()
        }
        c.drawPath(flag, p)
    }
}
