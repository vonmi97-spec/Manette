package com.vonmi.manetteconfig

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import kotlin.math.min

const val ACCENT = 0xFFFF8A1F.toInt()
const val ACCENT2 = 0xFFFFC07A.toInt()
const val BG = 0xFF222326.toInt()
const val CARD = 0xFF2E2F33.toInt()
const val CHIP = 0xFF45474D.toInt()
const val TEXT = 0xFFECEFF4.toInt()
const val MUTED = 0xFF9A9CA3.toInt()

private fun stroke(color: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color; style = Paint.Style.STROKE; strokeWidth = w
}
private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }

/** Affiche un joystick : position brute (gris) et position après réglages (bleu). */
class StickView(ctx: Context, private val label: String) : View(ctx) {
    var rawX = 0f; var rawY = 0f; var outX = 0f; var outY = 0f
    var deadzone = 8
    var hauteurMax = 0
    /** 0 : cercle, 1 : carré arrondi, 2 : carré. */
    var forme = 0
        set(v) { field = v; invalidate() }
    private val ring = stroke(0xFFC9CBD0.toInt(), 3f).apply { pathEffect = android.graphics.DashPathEffect(floatArrayOf(14f, 10f), 0f) }
    private val zone = fill(0xFF55575D.toInt())
    private val dzPaint = fill(0x33FF6B3D)
    private val rawPaint = fill(0xFF5A6273.toInt())
    private val outPaint = fill(ACCENT)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT; textSize = 32f; textAlign = Paint.Align.CENTER }

    fun set(rx: Float, ry: Float, ox: Float, oy: Float, dz: Int) {
        rawX = rx; rawY = ry; outX = ox; outY = oy; deadzone = dz; invalidate()
    }

    override fun onMeasure(w: Int, h: Int) {
        val part = if (resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) 0.46f else 0.38f
        var s = minOf(MeasureSpec.getSize(w), (resources.displayMetrics.heightPixels * part).toInt())
        if (hauteurMax > 0) s = minOf(MeasureSpec.getSize(w), (hauteurMax - 50).coerceAtLeast(100))
        setMeasuredDimension(MeasureSpec.getSize(w), s + 50)
    }

    override fun onDraw(c: Canvas) {
        val size = min(width, height - 50).toFloat()
        val cx = width / 2f; val cy = size / 2f; val r = size / 2f - 10f
        for (p in listOf(zone, ring)) when (forme) {
            2 -> c.drawRect(cx - r, cy - r, cx + r, cy + r, p)
            1 -> c.drawRoundRect(cx - r, cy - r, cx + r, cy + r, r * 0.5f, r * 0.5f, p)
            else -> c.drawCircle(cx, cy, r, p)
        }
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
        if (resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
            val haut = (resources.displayMetrics.heightPixels * 0.4f).toInt()
            setMeasuredDimension(minOf(MeasureSpec.getSize(w), (haut * 1.9f).toInt()), haut)
        } else mesureVerticale(w, h)
    }

    private fun mesureVerticale(w: Int, h: Int) {
        val s = MeasureSpec.getSize(w)
        setMeasuredDimension(s, minOf((s * 0.55f).toInt(), (resources.displayMetrics.heightPixels * 0.45f).toInt()))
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
class TriggerView(ctx: Context, private val label: String, private val vertical: Boolean = false) : View(ctx) {
    var raw = 0f; var out = 0f
    var hauteurMax = 0
    private val bgP = fill(if (vertical) 0xFF55575D.toInt() else CARD)
    private val rawP = fill(0xFF5A6273.toInt())
    private val outP = fill(if (vertical) ACCENT else ACCENT2)
    private val trait = fill(Color.WHITE)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT; textSize = 30f; if (vertical) textAlign = Paint.Align.CENTER }

    fun set(r: Float, o: Float) { raw = r; out = o; invalidate() }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w),
        if (!vertical) 90 else if (hauteurMax > 0) hauteurMax else (resources.displayMetrics.heightPixels * 0.45f).toInt())

    override fun onDraw(c: Canvas) {
        if (vertical) {
            val bas = height - 45f
            val g = width * 0.2f; val d = width * 0.8f
            c.drawRoundRect(g, 4f, d, bas, 30f, 30f, bgP)
            c.drawRect(g, bas - (bas - 4f) * out.coerceIn(0f, 1f), d, bas, outP)
            val y = bas - (bas - 4f) * raw.coerceIn(0f, 1f)
            c.drawRect(g - 8f, y - 3f, d + 8f, y + 3f, trait)
            c.drawText(label, width / 2f, height - 8f, txt)
            return
        }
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

/** Courbe définie par des points (x, y) de 0 à 100, telle que stockée dans la manette. */
class PointsView(ctx: Context) : View(ctx) {
    private var pts: List<Pair<Int, Int>> = emptyList()
    private val axis = stroke(MUTED, 2f)
    private val ref = stroke(0x44FFFFFF, 2f)
    private val line = stroke(ACCENT, 6f)
    private val dot = fill(ACCENT2)

    fun set(p: List<Pair<Int, Int>>) { pts = p; invalidate() }

    override fun onMeasure(w: Int, h: Int) {
        if (resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
            val haut = (resources.displayMetrics.heightPixels * 0.34f).toInt()
            setMeasuredDimension(minOf(MeasureSpec.getSize(w), (haut * 1.9f).toInt()), haut)
        } else mesureVerticale(w, h)
    }

    private fun mesureVerticale(w: Int, h: Int) {
        val s = MeasureSpec.getSize(w)
        setMeasuredDimension(s, minOf((s * 0.5f).toInt(), (resources.displayMetrics.heightPixels * 0.45f).toInt()))
    }

    override fun onDraw(c: Canvas) {
        val pad = 20f
        val w = width - 2 * pad; val h = height - 2 * pad
        c.drawRect(pad, pad, pad + w, pad + h, axis)
        c.drawLine(pad, pad + h, pad + w, pad, ref)
        if (pts.isEmpty()) return
        val path = Path()
        pts.forEachIndexed { i, (x, y) ->
            val px = pad + x / 100f * w; val py = pad + h - y / 100f * h
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        c.drawPath(path, line)
        pts.forEach { (x, y) -> c.drawCircle(pad + x / 100f * w, pad + h - y / 100f * h, 7f, dot) }
    }
}

/** Courbe modifiable au doigt : 11 points. Avec [freeX], les points 2 à 10 se déplacent aussi horizontalement. */
class EditablePointsView(ctx: Context, private val freeX: Boolean = false,
                         private val onChange: (List<Pair<Int, Int>>) -> Unit) : View(ctx) {
    private var pts = CurvePoints.EVEN.map { it to it }
    private var dragged = -1
    private val grid = stroke(0x22FFFFFF, 1f)
    private val axis = stroke(MUTED, 2f)
    private val ref = stroke(0x44FFFFFF, 2f)
    private val line = stroke(ACCENT, 6f)
    private val dot = fill(ACCENT2)
    private val dotFixed = fill(MUTED)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT; textAlign = Paint.Align.CENTER }

    fun setPoints(p: List<Pair<Int, Int>>) {
        val clean = CurvePoints.clean(p) ?: return
        pts = if (freeX) clean else CurvePoints.even(clean)
        invalidate()
    }

    fun points(): List<Pair<Int, Int>> = pts

    override fun onMeasure(w: Int, h: Int) {
        if (resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
            val haut = (resources.displayMetrics.heightPixels * 0.52f).toInt()
            setMeasuredDimension(minOf(MeasureSpec.getSize(w), (haut * 1.9f).toInt()), haut)
        } else mesureVerticale(w, h)
    }

    private fun mesureVerticale(w: Int, h: Int) {
        val s = MeasureSpec.getSize(w)
        setMeasuredDimension(s, minOf((s * 0.75f).toInt(), (resources.displayMetrics.heightPixels * 0.6f).toInt()))
    }

    private val pad get() = width * 0.06f

    override fun onDraw(c: Canvas) {
        val p = pad
        val w = width - 2 * p; val h = height - 2 * p
        for (i in 1..9) {
            c.drawLine(p + w * i / 10f, p, p + w * i / 10f, p + h, grid)
            c.drawLine(p, p + h * i / 10f, p + w, p + h * i / 10f, grid)
        }
        c.drawRect(p, p, p + w, p + h, axis)
        c.drawLine(p, p + h, p + w, p, ref)
        val path = Path()
        for (i in 0..10) {
            val x = p + w * pts[i].first / 100f; val y = p + h - pts[i].second / 100f * h
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        c.drawPath(path, line)
        txt.textSize = width * 0.028f
        for (i in 0..10) {
            val x = p + w * pts[i].first / 100f; val y = p + h - pts[i].second / 100f * h
            c.drawCircle(x, y, if (i in 1..9) width * 0.022f else width * 0.012f, if (i in 1..9) dot else dotFixed)
            if (i in 1..9) c.drawText("${pts[i].second}", x, (y - width * 0.03f).coerceAtLeast(txt.textSize), txt)
        }
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        val p = pad
        val w = width - 2 * p; val h = height - 2 * p
        val x = Math.round((e.x - p) / w * 100)
        val y = (((p + h - e.y) / h) * 100).toInt()
        if (e.action == android.view.MotionEvent.ACTION_DOWN) {
            parent?.requestDisallowInterceptTouchEvent(true)
            // Point le plus proche du doigt (distance à l'écran), ou la colonne touchée si l'entrée est fixe
            dragged = (1..9).minByOrNull { i ->
                val dx = p + w * pts[i].first / 100f - e.x
                val dy = if (freeX) p + h - h * pts[i].second / 100f - e.y else 0f
                dx * dx + dy * dy
            } ?: -1
        }
        if (e.action == android.view.MotionEvent.ACTION_DOWN || e.action == android.view.MotionEvent.ACTION_MOVE) {
            if (dragged in 1..9) {
                pts = CurvePoints.move(pts, dragged, if (freeX) x else pts[dragged].first, y)
                invalidate()
                onChange(points())
            }
        } else if (e.action == android.view.MotionEvent.ACTION_UP || e.action == android.view.MotionEvent.ACTION_CANCEL) {
            dragged = -1
            parent?.requestDisallowInterceptTouchEvent(false)
        }
        return true
    }
}
