package com.vonmi.manetteconfig

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

/** Un bouton physique de la manette. [std] = nom du bouton standard (même code en entrée et en sortie). */
data class Slot(val id: String, val label: String, val std: String?, val left: Boolean, val ax: Float, val ay: Float)

object ScufLayout {

    val SLOTS: Map<Int, List<Slot>> = mapOf(
        0 to listOf(
            // 6.9 : comme dans l'appli SCUF, P2 (intérieure) est en haut et P1 (extérieure) en bas, à l'image de P3 et P4
            Slot("P2", "Palette gauche haute", null, true, 0.43f, 0.42f),
            Slot("P1", "Palette gauche basse", null, true, 0.39f, 0.60f),
            Slot("P3", "Palette droite haute", null, false, 0.57f, 0.42f),
            Slot("P4", "Palette droite basse", null, false, 0.61f, 0.60f)
        ),
        1 to listOf(
            Slot("L2", "L2", "L2", true, 0.36f, 0.30f),
            Slot("SAXG", "SAX gauche", null, true, 0.30f, 0.47f),
            Slot("L1", "L1", "L1", true, 0.37f, 0.62f),
            Slot("R2", "R2", "R2", false, 0.64f, 0.30f),
            Slot("SAXD", "SAX droit", null, false, 0.70f, 0.47f),
            Slot("R1", "R1", "R1", false, 0.63f, 0.62f)
        ),
        2 to listOf(
            Slot("G1", "Touche G1", null, true, 0.38f, 0.78f),
            Slot("VOLM", "Volume −", null, true, 0.44f, 0.78f),
            Slot("MUTE", "Muet", null, true, 0.50f, 0.78f),
            Slot("VOLP", "Volume +", null, false, 0.56f, 0.78f),
            Slot("G5", "Touche G5", null, false, 0.62f, 0.78f)
        ),
        3 to listOf(
            Slot("CREATE", "Create", "Create", true, 0.40f, 0.20f),
            Slot("HAUT", "Haut", "Haut", true, 0.33f, 0.31f),
            Slot("GAUCHE", "Gauche", "Gauche", true, 0.29f, 0.40f),
            Slot("DROITE", "Droite", "Droite", true, 0.37f, 0.40f),
            Slot("BAS", "Bas", "Bas", true, 0.33f, 0.49f),
            Slot("L3", "L3", "L3", true, 0.41f, 0.62f),
            Slot("OPTIONS", "Options", "Options", false, 0.60f, 0.20f),
            Slot("TRIANGLE", "Triangle", "Triangle", false, 0.67f, 0.31f),
            Slot("CARRE", "Carré", "Carré", false, 0.63f, 0.40f),
            Slot("ROND", "Rond", "Rond", false, 0.71f, 0.40f),
            Slot("CROIX", "Croix", "Croix", false, 0.67f, 0.49f),
            Slot("R3", "R3", "R3", false, 0.59f, 0.62f)
        )
    )
}

/** Schéma de manette avec étiquettes reliées aux boutons, comme dans l'appli officielle. */
class ControllerView(ctx: Context, private val slots: List<Slot>, private val back: Boolean,
                     private val onTap: (Slot) -> Unit) : View(ctx) {
    var texts: Map<String, String> = emptyMap()
    var modified: Set<String> = emptySet()
    var unknown: Set<String> = emptySet()
    /** Changées en ce moment par L2 ou R2 tenue. */
    var tenues: Set<String> = emptySet()
    /** Hauteur à ne pas dépasser en horizontal (0 : pas de limite). */
    var hauteurMax = 0
    private val boxes = mutableMapOf<String, RectF>()

    private val bodyP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2A2F38.toInt() }
    private val bodyLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3C4350.toInt(); style = Paint.Style.STROKE; strokeWidth = 3f }
    private val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9AA3B5.toInt(); strokeWidth = 3f }
    private val dotP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFC9D1E0.toInt() }
    private val boxOff = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2F3440.toInt() }
    private val boxOn = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val boxTenue = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT }
    private val boxUnk = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2F3440.toInt(); style = Paint.Style.STROKE; strokeWidth = 3f
        pathEffect = android.graphics.DashPathEffect(floatArrayOf(10f, 8f), 0f) }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; color = MUTED }

    override fun onMeasure(w: Int, h: Int) {
        val s = MeasureSpec.getSize(w)
        val ecran = resources.displayMetrics.heightPixels
        if (hauteurMax > 0) setMeasuredDimension(minOf(s, (hauteurMax * 2.8f).toInt()), hauteurMax)
        else setMeasuredDimension(s, minOf((s * 0.78f).toInt(), (ecran * 0.72f).toInt()))
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        // Silhouette simple de manette
        val body = RectF(w * 0.24f, h * 0.12f, w * 0.76f, h * 0.70f)
        c.drawRoundRect(body, w * 0.08f, w * 0.08f, bodyP)
        c.drawOval(RectF(w * 0.22f, h * 0.45f, w * 0.42f, h * 0.95f), bodyP)
        c.drawOval(RectF(w * 0.58f, h * 0.45f, w * 0.78f, h * 0.95f), bodyP)
        c.drawRoundRect(body, w * 0.08f, w * 0.08f, bodyLine)
        if (!back) {
            c.drawCircle(w * 0.42f, h * 0.60f, w * 0.045f, bodyLine)
            c.drawCircle(w * 0.58f, h * 0.60f, w * 0.045f, bodyLine)
            // 18.5 : le pavé tactile est dessiné, mais il n'est pas dans la table des touches de la manette (codes 01 à 10 et 12 à 1d) : rien à y régler
            val pave = RectF(w * 0.435f, h * 0.17f, w * 0.565f, h * 0.40f); c.drawRoundRect(pave, w * 0.015f, w * 0.015f, bodyLine)
            small.color = MUTED; small.textSize = (w * 0.022f).coerceAtMost(h * 0.04f); c.drawText("Pavé tactile", pave.centerX(), pave.centerY() - small.textSize * 0.2f, small); c.drawText("pas réglable", pave.centerX(), pave.centerY() + small.textSize * 1.1f, small)
        } else {
            small.textSize = w * 0.028f
            c.drawText("gauche = ta main gauche", w * 0.5f, h * 0.2f, small)
        }

        // Consigne au centre, en haut du schéma
        small.textSize = (h * 0.045f).coerceAtMost(w * 0.028f); small.color = MUTED
        c.drawText("Touche un bouton pour changer son action", w * 0.5f, h * 0.08f, small)

        boxes.clear()
        val bw = w * 0.21f
        for (left in listOf(true, false)) {
            val col = slots.filter { it.left == left }
            if (col.isEmpty()) continue
            val gap = h * 0.025f
            val bh = ((h * 0.92f - gap * (col.size - 1)) / col.size).coerceAtMost(h * 0.17f)
            val total = bh * col.size + gap * (col.size - 1)
            var y = (h - total) / 2f
            for (s in col) {
                val x0 = if (left) w * 0.01f else w * 0.99f - bw
                val r = RectF(x0, y, x0 + bw, y + bh)
                boxes[s.id] = r
                val ax = s.ax * w; val ay = s.ay * h
                val ex = if (left) r.right else r.left
                c.drawLine(ex, r.centerY(), ax, ay, lineP)
                c.drawCircle(ax, ay, w * 0.012f, dotP)
                val tenue = s.id in tenues; val on = s.id in modified || tenue
                c.drawRoundRect(r, 18f, 18f, if (tenue) boxTenue else if (on) boxOn else boxOff)
                if (s.id in unknown) c.drawRoundRect(r, 18f, 18f, boxUnk)
                txt.color = if (on) 0xFF000000.toInt() else TEXT
                val label = texts[s.id] ?: "?"
                txt.textSize = (bh * 0.36f).coerceAtMost(w * 0.04f)
                while (txt.measureText(label) > bw * 0.9f && txt.textSize > 14f) txt.textSize -= 1f
                c.drawText(label, r.centerX(), r.centerY() + txt.textSize * 0.15f, txt)
                small.textSize = (bh * 0.22f).coerceAtMost(w * 0.026f)
                small.color = if (on) 0xFF444444.toInt() else MUTED
                val sub = if (s.std != null && texts[s.id] == s.std) "" else s.label
                if (sub.isNotEmpty()) c.drawText(sub, r.centerX(), r.bottom - small.textSize * 0.4f, small)
                y += bh + gap
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP) {
            val hit = boxes.entries.firstOrNull { it.value.contains(e.x, e.y) }?.key
            slots.firstOrNull { it.id == hit }?.let { onTap(it) }
        }
        return true
    }
}
