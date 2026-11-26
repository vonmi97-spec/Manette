package com.vonmi.manetteconfig

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import kotlin.math.min

const val ACCENT = 0xFF00C2FF.toInt()
const val ACCENT2 = 0xFFFF6B3D.toInt()
const val BG = 0xFF121418.toInt()
const val CARD = 0xFF1E222A.toInt()
const val TEXT = 0xFFECEFF4.toInt()
const val MUTED = 0xFF8A93A6.toInt()

private fun stroke(color: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color; style = Paint.Style.STROKE; strokeWidth = w
}
private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }

/** Affiche un joystick : position brute (gris) et position après réglages (bleu). */
class StickView(ctx: Context, private val label: String) : View(ctx) {
    var rawX = 0f; var rawY = 0f; var outX = 0f; var outY = 0f
    var deadzone = 8
    private val ring = stroke(MUTED, 3f)
    private val dzPaint = fill(0x33FF6B3D)
    private val rawPaint = fill(0xFF5A6273.toInt())
    private val outPaint = fill(ACCENT)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT; textSize = 32f; textAlign = Paint.Align.CENTER }

    fun set(rx: Float, ry: Float, ox: Float, oy: Float, dz: Int) {
        rawX = rx; rawY = ry; outX = ox; outY = oy; deadzone = dz; invalidate()
    }

    override fun onMeasure(w: Int, h: Int) {
        val s = MeasureSpec.getSize(w)
        setMeasuredDimension(s, s + 50)
    }

    override fun onDraw(c: Canvas) {
        val size = min(width, height - 50).toFloat()
        val cx = width / 2f; val cy = size / 2f; val r = size / 2f - 10f
        c.drawCircle(cx, cy, r, ring)
        c.drawCircle(cx, cy, r * deadzone / 100f, dzPaint)
        c.drawLine(cx - r, cy, cx + r, cy, stroke(0x22FFFFFF, 1f))
        c.drawLine(cx, cy - r, cx, cy + r, stroke(0x22FFFFFF, 1f))
        c.drawCircle(cx + rawX * r, cy + rawY * r, 14f, rawPaint)
        c.drawCircle(cx + outX * r, cy + outY * r, 18f, outPaint)
        c.drawText(label, cx, size + 38f, txt)
    }
}

/** Courbe de réponse d'un joystick. */
class CurveView(ctx: Context) : View(ctx) {
    var deadzone = 8; var sens = 100; var curve = Curve.LINEAR
    private val axis = stroke(MUTED, 2f)
    private val ref = stroke(0x44FFFFFF, 2f)
    private val line = stroke(ACCENT, 6f)

    fun set(dz: Int, s: Int, cv: Curve) { deadzone = dz; sens = s; curve = cv; invalidate() }

    override fun onMeasure(w: Int, h: Int) {
        val s = MeasureSpec.getSize(w)
        setMeasuredDimension(s, (s * 0.55f).toInt())
    }

    override fun onDraw(c: Canvas) {
        val pad = 20f
        val w = width - 2 * pad; val h = height - 2 * pad
        c.drawRect(pad, pad, pad + w, pad + h, axis)
        c.drawLine(pad, pad + h, pad + w, pad, ref)
        val path = Path()
        for (i in 0..100) {
            val n = i / 100f
            val v = curveValue(n, deadzone, sens, curve)
            val x = pad + n * w; val y = pad + h - v * h
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        c.drawPath(path, line)
    }
}

/** Barre de gâchette : brute (gris) + réglée (couleur). */
class TriggerView(ctx: Context, private val label: String) : View(ctx) {
    var raw = 0f; var out = 0f
    private val bgP = fill(CARD)
    private val rawP = fill(0xFF5A6273.toInt())
    private val outP = fill(ACCENT2)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT; textSize = 30f }

    fun set(r: Float, o: Float) { raw = r; out = o; invalidate() }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), 90)

    override fun onDraw(c: Canvas) {
        val left = 70f; val w = width - left - 10f
        c.drawText(label, 0f, 40f, txt)
        c.drawRect(left, 10f, left + w, 40f, bgP)
        c.drawRect(left, 10f, left + w * raw, 40f, rawP)
        c.drawRect(left, 50f, left + w, 80f, bgP)
        c.drawRect(left, 50f, left + w * out, 80f, outP)
    }
}

/** Petit voyant pour un bouton. */
class ButtonLamp(ctx: Context, val label: String) : View(ctx) {
    var on = false
        set(v) { field = v; invalidate() }
    private val offP = fill(CARD)
    private val onP = fill(ACCENT)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 26f; textAlign = Paint.Align.CENTER }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), 70)

    override fun onDraw(c: Canvas) {
        c.drawRoundRect(4f, 4f, width - 4f, height - 4f, 16f, 16f, if (on) onP else offP)
        txt.color = if (on) Color.BLACK else TEXT
        c.drawText(label, width / 2f, height / 2f + 9f, txt)
    }
}
