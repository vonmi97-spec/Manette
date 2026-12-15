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
/** Repères de couleur : un par élément (stick gauche, stick droit, L2, R2) et un par courbe (1 à 4). */
val COULEURS_COTES = intArrayOf(0xFF42A5F5.toInt(), 0xFF26C6DA.toInt(), 0xFFAB47BC.toInt(), 0xFFF06292.toInt())
/** Index : 0 stick gauche, 1 stick droit, 2 L2, 3 R2. */
fun couleurCote(stick: Boolean, side: Int): Int = COULEURS_COTES[if (stick) side else 2 + side]
val COULEURS_COURBES = intArrayOf(0xFFFF8A1F.toInt(), 0xFF66BB6A.toInt(), 0xFFFFD54F.toInt(), 0xFFFFFFFF.toInt())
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
/** Deux couleurs fixes : rouge pour la zone intérieure, bleu pour la zone extérieure. */
fun couleurZone(z: Int, preset: Boolean = false, alpha: Int = 0x99): Int = (if (preset) 0x1FA85A else 0x3DA5FF) or (alpha shl 24)
fun couleurZoneInt(z: Int, preset: Boolean = false, alpha: Int = 0x99): Int = (if (preset) 0x6EE06E else 0xFF4D4D) or (alpha shl 24)

class StickView(ctx: Context, private val label: String) : View(ctx) {
    var rawX = 0f; var rawY = 0f; var outX = 0f; var outY = 0f
    /** Affichage séparé : point gris (stick réel) et point orange (ce que reçoit le jeu). */
    var showRaw = true; var showOut = true
    var deadzone = 8
    /** Zones réglées dans la manette (en %) : intérieure en rouge, extérieure en bleu. */
    var zoneInt = 0
    var zoneExt = 0
    /** Vrai si les zones affichées viennent d'un préréglage (vert) et non des cartes de zones (rouge / bleu). */
    var preset = false
    var hauteurMax = 0
    /** 0 : cercle, 1 : carré arrondi, 2 : carré. */
    var forme = 0
        set(v) { field = v; invalidate() }
    private val ring = stroke(0xFFC9CBD0.toInt(), 3f).apply { pathEffect = android.graphics.DashPathEffect(floatArrayOf(14f, 10f), 0f) }
    private val zone = fill(0xFF55575D.toInt())
    private val dzPaint = fill(0x33FF6B3D)
    private val intPaint = fill(0x993DA5FF.toInt())
    private val extPaint = stroke(0xAA36D399.toInt(), 1f)
    private val extFill = fill(0x9936D399.toInt())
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

    private fun chemin(cx: Float, cy: Float, r: Float): android.graphics.Path = android.graphics.Path().apply {
        val rect = android.graphics.RectF(cx - r, cy - r, cx + r, cy + r)
        when (forme) {
            2 -> addRect(rect, android.graphics.Path.Direction.CW)
            1 -> addRoundRect(rect, r * 0.5f, r * 0.5f, android.graphics.Path.Direction.CW)
            else -> addCircle(cx, cy, r, android.graphics.Path.Direction.CW)
        }
    }

    override fun onDraw(c: Canvas) {
        val size = min(width, height - 50).toFloat()
        val cx = width / 2f; val cy = size / 2f; val r = size / 2f - 10f
        for (p in listOf(zone, ring)) when (forme) {
            2 -> c.drawRect(cx - r, cy - r, cx + r, cy + r, p)
            1 -> c.drawRoundRect(cx - r, cy - r, cx + r, cy + r, r * 0.5f, r * 0.5f, p)
            else -> c.drawCircle(cx, cy, r, p)
        }
        // Les zones épousent la forme du stick ; au-delà de 100 %, elles remplissent toute la forme.
        if (zoneExt > 0) {
            val e = r * minOf(zoneExt, 100) / 100f
            val bande = chemin(cx, cy, r)
            if (e < r) bande.addPath(chemin(cx, cy, r - e))
            bande.fillType = android.graphics.Path.FillType.EVEN_ODD
            extFill.color = couleurZone(zoneExt, preset)
            c.drawPath(bande, extFill)
        }
        c.drawCircle(cx, cy, r * deadzone / 100f, dzPaint)
        if (zoneInt > 0) intPaint.color = couleurZoneInt(zoneInt, preset)
        if (zoneInt > 0) c.drawPath(chemin(cx, cy, r * minOf(zoneInt, 100) / 100f), intPaint)
        c.drawLine(cx - r, cy, cx + r, cy, stroke(0x22FFFFFF, 1f))
        c.drawLine(cx, cy - r, cx, cy + r, stroke(0x22FFFFFF, 1f))
        if (showRaw) c.drawCircle(cx + rawX * r, cy + rawY * r, 14f, rawPaint)
        if (showOut) c.drawCircle(cx + outX * r, cy + outY * r, 18f, outPaint)
        val info = if (zoneInt > 100 || zoneExt > 100) "$label · zone ${maxOf(zoneInt, zoneExt)} %" else label
        c.drawText(info, cx, size + 38f, txt)
    }
}

/** Jauges de pourcentage : pour chaque enfoncement (entrée), la réponse obtenue (sortie). */
private object Jauges {
    private val fond = fill(0xFF45474D.toInt())
    private val barre = fill(ACCENT)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT; textSize = 26f }
    private val txtD = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT; textSize = 26f; textAlign = Paint.Align.RIGHT }
    const val LIGNE = 44f
    val ENTREES = listOf(1, 5, 10, 20, 30, 40, 50, 60, 70, 80, 90, 100)
    val NB = ENTREES.size
    fun hauteur() = (LIGNE * NB + 10f).toInt()

    fun dessiner(c: Canvas, largeur: Int, sortie: (Int) -> Int) {
        val gauche = 90f; val droite = largeur - 100f
        for ((k0, entree) in ENTREES.withIndex()) {
            val y = k0 * LIGNE + 6f
            val s = sortie(entree).coerceIn(0, 100)
            c.drawText("$entree %", 0f, y + 29f, txt)
            c.drawRoundRect(gauche, y + 8f, droite, y + 30f, 11f, 11f, fond)
            if (s > 0) c.drawRoundRect(gauche, y + 8f, gauche + (droite - gauche) * s / 100f, y + 30f, 11f, 11f, barre)
            c.drawText("$s %", largeur.toFloat(), y + 29f, txtD)
        }
    }
}

/** Réponse d'un joystick, en jauges de pourcentage. */
class CurveView(ctx: Context) : View(ctx) {
    var deadzone = 8; var sens = 100; var curve = Curve.LINEAR

    fun set(dz: Int, s: Int, cv: Curve) { deadzone = dz; sens = s; curve = cv; invalidate() }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), Jauges.hauteur())

    override fun onDraw(c: Canvas) {
        Jauges.dessiner(c, width) { e -> (curveValue(e / 100f, deadzone, sens, curve) * 100f).toInt() }
    }
}

/** Barre de gâchette : brute (gris) + réglée (couleur). */
class TriggerView(ctx: Context, private val label: String, private val vertical: Boolean = false) : View(ctx) {
    var raw = 0f; var out = 0f
    /** Affichage séparé : trait / barre grise (gâchette réelle) et barre orange (ce que reçoit le jeu). */
    var showRaw = true; var showOut = true
    var zoneInt = 0
    var zoneExt = 0
    var preset = false
    var hauteurMax = 0
    private val intP = fill(0x993DA5FF.toInt())
    private val extP = fill(0x9936D399.toInt())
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
            if (showOut) c.drawRect(g, bas - (bas - 4f) * out.coerceIn(0f, 1f), d, bas, outP)
            intP.color = couleurZoneInt(zoneInt, preset); extP.color = couleurZone(zoneExt, preset)
            if (zoneInt > 0) c.drawRect(g, bas - (bas - 4f) * minOf(zoneInt, 100) / 100f, d, bas, intP)
            if (zoneExt > 0) c.drawRect(g, 4f, d, 4f + (bas - 4f) * minOf(zoneExt, 100) / 100f, extP)
            val y = bas - (bas - 4f) * raw.coerceIn(0f, 1f)
            if (showRaw) c.drawRect(g - 8f, y - 3f, d + 8f, y + 3f, trait)
            c.drawText(label, width / 2f, height - 8f, txt)
            return
        }
        val left = 70f; val w = width - left - 10f
        c.drawText(label, 0f, 40f, txt)
        c.drawRect(left, 10f, left + w, 40f, bgP)
        if (showRaw) c.drawRect(left, 10f, left + w * raw, 40f, rawP)
        c.drawRect(left, 50f, left + w, 80f, bgP)
        if (showOut) c.drawRect(left, 50f, left + w * out, 80f, outP)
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

/** Courbe définie par des points (x, y) de 0 à 100, telle que stockée dans la manette, affichée en jauges de pourcentage. */
class PointsView(ctx: Context) : View(ctx) {
    private var pts: List<Pair<Int, Int>> = emptyList()

    fun set(p: List<Pair<Int, Int>>) { pts = p; invalidate() }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), Jauges.hauteur())

    /** Sortie (0 à 100) pour une entrée donnée, par interpolation entre les points. */
    private fun sortie(e: Int): Int {
        val p = pts.sortedBy { it.first }
        if (p.isEmpty()) return 0
        if (e <= p.first().first) return p.first().second
        for (i in 1 until p.size) {
            val (x0, y0) = p[i - 1]; val (x1, y1) = p[i]
            if (e <= x1) return if (x1 == x0) y1 else y0 + (y1 - y0) * (e - x0) / (x1 - x0)
        }
        return p.last().second
    }

    override fun onDraw(c: Canvas) {
        if (pts.isEmpty()) return
        Jauges.dessiner(c, width) { e -> sortie(e) }
    }
}

/** Courbe modifiable au doigt, en jauges de pourcentage : une jauge par enfoncement (10 % à 90 %), à faire glisser. */
class EditablePointsView(ctx: Context, private val freeX: Boolean = false,
                         private val onChange: (List<Pair<Int, Int>>) -> Unit) : View(ctx) {
    private var pts = CurvePoints.EVEN.map { it to it }
    private var dragged = -1
    private val fond = fill(0xFF45474D.toInt())
    private val barre = fill(ACCENT)
    private val barreFixe = fill(MUTED)
    private val poignee = fill(ACCENT2)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT; textSize = 28f }
    private val txtD = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT; textSize = 28f; textAlign = Paint.Align.RIGHT }
    private val ligne = 62f
    private val gauche = 170f
    private val droite get() = width - 120f

    fun setPoints(p: List<Pair<Int, Int>>) {
        val clean = CurvePoints.clean(p) ?: return
        pts = if (freeX) clean else CurvePoints.even(clean)
        invalidate()
    }

    fun points(): List<Pair<Int, Int>> = pts

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), (ligne * 10 + 10f).toInt())

    override fun onDraw(c: Canvas) {
        for (k in 1..10) {
            val y = (k - 1) * ligne + 6f
            val v = pts[k].second.coerceIn(0, 100)
            val fixe = k == 10
            c.drawText("Entrée ${pts[k].first} %", 0f, y + 38f, txt)
            c.drawRoundRect(gauche, y + 12f, droite, y + 38f, 13f, 13f, fond)
            val fin = gauche + (droite - gauche) * v / 100f
            if (v > 0) c.drawRoundRect(gauche, y + 12f, fin, y + 38f, 13f, 13f, if (fixe) barreFixe else barre)
            if (!fixe) c.drawCircle(fin, y + 25f, 24f, poignee)
            c.drawText("$v %", width.toFloat(), y + 38f, txtD)
        }
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        if (e.action == android.view.MotionEvent.ACTION_DOWN) {
            parent?.requestDisallowInterceptTouchEvent(true)
            val k = (e.y / ligne).toInt() + 1
            dragged = if (k in 1..9) k else -1
        }
        if (e.action == android.view.MotionEvent.ACTION_DOWN || e.action == android.view.MotionEvent.ACTION_MOVE) {
            if (dragged in 1..9) {
                val y = Math.round((e.x - gauche) / (droite - gauche) * 100f)
                pts = CurvePoints.move(pts, dragged, pts[dragged].first, y)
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


/** Aperçu d'une courbe : course du stick ou de la gâchette (horizontal) → valeur envoyée au jeu (vertical). */
class CourbeApercu(ctx: Context) : View(ctx) {
    var pts: List<Pair<Int, Int>> = (0..10).map { it * 10 to it * 10 }
    var couleur: Int = ACCENT
    var lisse: Boolean = false
    private val axe = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55FFFFFF; strokeWidth = 2f; style = Paint.Style.STROKE }
    private val diag = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FFFFFF.toInt(); strokeWidth = 2f; pathEffect = android.graphics.DashPathEffect(floatArrayOf(10f, 10f), 0f); style = Paint.Style.STROKE }
    private val trait = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT; strokeWidth = 6f; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFCCCCCC.toInt(); textSize = 30f }

    override fun onMeasure(w: Int, h: Int) {
        val largeur = MeasureSpec.getSize(w)
        setMeasuredDimension(largeur, (largeur * 0.42f).toInt().coerceAtLeast(260))
    }

    private fun sortie(x: Int): Int {
        val b = pts.indexOfFirst { it.first >= x }.coerceAtLeast(1)
        val (x0, y0) = pts[b - 1]; val (x1, y1) = pts[b]
        return if (x1 == x0) y1 else Math.round(y0 + (y1 - y0) * (x - x0).toFloat() / (x1 - x0))
    }

    override fun onDraw(c: Canvas) {
        val g = 8f; val d = width - 8f; val h0 = 44f; val bas = height - 8f
        c.drawRect(g, h0, d, bas, axe)
        c.drawLine(g, bas, d, h0, diag)
        val path = Path()
        pts.forEachIndexed { i, (x, y) ->
            val px = g + (d - g) * x / 100f; val py = bas - (bas - h0) * y / 100f
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        if (lisse) {
            val doux = Path()
            for (x in 0..100) {
                val px = g + (d - g) * x / 100f; val py = bas - (bas - h0) * CurvePoints.atLisse(pts, x) / 100f
                if (x == 0) doux.moveTo(px, py) else doux.lineTo(px, py)
            }
            c.drawPath(doux, trait.apply { color = couleur })
        } else {
            trait.color = couleur
            c.drawPath(path, trait)
        }
        if (pts.size >= 2) c.drawText("5 % de course → ${sortie(5)} % envoyé   ·   20 % → ${sortie(20)} %   ·   50 % → ${sortie(50)} %", g, 30f, txt)
    }
}
