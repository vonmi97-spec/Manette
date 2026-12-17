package com.vonmi.manetteconfig

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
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


/** Dégradé horizontal orange pour les barres : recréé seulement quand la largeur change. */
private class DegradeH(private val c0: Int, private val c1: Int) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var g = Float.NaN
    private var d = Float.NaN
    fun pour(g: Float, d: Float): Paint {
        if (g != this.g || d != this.d) {
            paint.shader = LinearGradient(g, 0f, d, 0f, c0, c1, Shader.TileMode.CLAMP)
            this.g = g; this.d = d
        }
        return paint
    }
}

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
    private val zone = fill(0xFF3A3C42.toInt())
    private val dzPaint = fill(0x33FF6B3D)
    private val intPaint = fill(0x993DA5FF.toInt())
    private val extFill = fill(0x9936D399.toInt())
    private val rawPaint = fill(0x555A6273)
    private val rawAnneau = stroke(0xFF8A93A6.toInt(), 3f)
    private val outPaint = fill(ACCENT)
    private val halo = fill(0x44FF8A1F)
    private val anneauOut = stroke(0xCCFFFFFF.toInt(), 2.5f)
    private val lien = stroke(0x66FF8A1F, 5f).apply { strokeCap = Paint.Cap.ROUND }
    private val croix = stroke(0x22FFFFFF, 1f)
    private val demi = stroke(0x22FFFFFF, 1.5f)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT; textSize = 32f; textAlign = Paint.Align.CENTER }
    private var fondCx = -1f; private var fondCy = -1f; private var fondR = -1f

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

    private fun dessinerForme(c: Canvas, cx: Float, cy: Float, r: Float, p: Paint) = when (forme) {
        2 -> c.drawRect(cx - r, cy - r, cx + r, cy + r, p)
        1 -> c.drawRoundRect(cx - r, cy - r, cx + r, cy + r, r * 0.5f, r * 0.5f, p)
        else -> c.drawCircle(cx, cy, r, p)
    }

    override fun onDraw(c: Canvas) {
        val size = min(width, height - 50).toFloat()
        val cx = width / 2f; val cy = size / 2f; val r = size / 2f - 10f
        // Fond en relief : un peu plus clair au centre
        if (cx != fondCx || cy != fondCy || r != fondR) {
            zone.shader = RadialGradient(cx, cy, r.coerceAtLeast(1f), 0xFF4A4C53.toInt(), 0xFF2D2E33.toInt(), Shader.TileMode.CLAMP)
            fondCx = cx; fondCy = cy; fondR = r
        }
        dessinerForme(c, cx, cy, r, zone)
        dessinerForme(c, cx, cy, r, ring)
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
        // Repères : croix et anneau à mi-course
        c.drawCircle(cx, cy, r * 0.5f, demi)
        c.drawLine(cx - r, cy, cx + r, cy, croix)
        c.drawLine(cx, cy - r, cx, cy + r, croix)
        if (showRaw) {
            val rx = cx + rawX * r; val ry = cy + rawY * r
            c.drawCircle(rx, ry, 14f, rawPaint)
            c.drawCircle(rx, ry, 14f, rawAnneau)
        }
        if (showOut) {
            val ox = cx + outX * r; val oy = cy + outY * r
            if (Math.hypot((ox - cx).toDouble(), (oy - cy).toDouble()) > 4.0) c.drawLine(cx, cy, ox, oy, lien)
            c.drawCircle(ox, oy, 28f, halo)
            c.drawCircle(ox, oy, 18f, outPaint)
            c.drawCircle(ox, oy, 18f, anneauOut)
        }
        val info = if (zoneInt > 100 || zoneExt > 100) "$label · zone ${maxOf(zoneInt, zoneExt)} %" else label
        c.drawText(info, cx, size + 38f, txt)
    }
}

/** Jauges de pourcentage : pour chaque enfoncement (entrée), la réponse obtenue (sortie). */
private object Jauges {
    private val fond = fill(0xFF3A3C42.toInt())
    private val degrade = DegradeH(ACCENT, ACCENT2)
    private val repere = stroke(0x40FFFFFF, 2f)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MUTED; textSize = 26f }
    private val txtD = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT; textSize = 26f; textAlign = Paint.Align.RIGHT; typeface = Typeface.DEFAULT_BOLD }
    const val LIGNE = 44f
    val ENTREES = listOf(1, 5, 10, 20, 30, 40, 50, 60, 70, 80, 90, 100)
    val NB = ENTREES.size
    fun hauteur() = (LIGNE * NB + 10f).toInt()

    fun dessiner(c: Canvas, largeur: Int, sortie: (Int) -> Int) {
        val gauche = 90f; val droite = largeur - 100f
        val remplissage = degrade.pour(gauche, droite)
        for ((k0, entree) in ENTREES.withIndex()) {
            val y = k0 * LIGNE + 6f
            val s = sortie(entree).coerceIn(0, 100)
            c.drawText("$entree %", 0f, y + 29f, txt)
            c.drawRoundRect(gauche, y + 8f, droite, y + 30f, 11f, 11f, fond)
            if (s > 0) c.drawRoundRect(gauche, y + 8f, gauche + (droite - gauche) * s / 100f, y + 30f, 11f, 11f, remplissage)
            // Repères à 25, 50 et 75 %
            for (q in 1..3) { val x = gauche + (droite - gauche) * q / 4f; c.drawLine(x, y + 13f, x, y + 25f, repere) }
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
    private val bgP = fill(if (vertical) 0xFF4A4C53.toInt() else 0xFF3A3C42.toInt())
    private val rawP = fill(0xFF5A6273.toInt())
    private val outP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trait = fill(Color.WHITE)
    private val repere = stroke(0x40FFFFFF, 2f)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT; textSize = 30f; if (vertical) textAlign = Paint.Align.CENTER }
    private val rect = RectF()
    private val clip = Path()
    private var cleA = Float.NaN
    private var cleB = Float.NaN

    fun set(r: Float, o: Float) { raw = r; out = o; invalidate() }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w),
        if (!vertical) 90 else if (hauteurMax > 0) hauteurMax else (resources.displayMetrics.heightPixels * 0.45f).toInt())

    /** Barre horizontale à bouts arrondis, remplie sur [fraction] (0 à 1) avec les repères à 25, 50 et 75 %. */
    private fun barreH(c: Canvas, l: Float, h: Float, w: Float, b: Float, fraction: Float, peinture: Paint?) {
        val r = (b - h) / 2f
        rect.set(l, h, l + w, b)
        c.drawRoundRect(rect, r, r, bgP)
        clip.reset(); clip.addRoundRect(rect, r, r, Path.Direction.CW)
        c.save(); c.clipPath(clip)
        if (peinture != null && fraction > 0f) c.drawRect(l, h, l + w * fraction.coerceIn(0f, 1f), b, peinture)
        for (q in 1..3) c.drawLine(l + w * q / 4f, h, l + w * q / 4f, b, repere)
        c.restore()
    }

    override fun onDraw(c: Canvas) {
        if (vertical) {
            val bas = height - 45f
            val g = width * 0.2f; val d = width * 0.8f
            if (cleA != bas || cleB != 1f) {
                outP.shader = LinearGradient(0f, bas, 0f, 4f, ACCENT, ACCENT2, Shader.TileMode.CLAMP)
                cleA = bas; cleB = 1f
            }
            rect.set(g, 4f, d, bas)
            c.drawRoundRect(rect, 30f, 30f, bgP)
            // Tout ce qui remplit la piste est coupé à ses bords arrondis
            clip.reset(); clip.addRoundRect(rect, 30f, 30f, Path.Direction.CW)
            c.save(); c.clipPath(clip)
            if (showOut) c.drawRect(g, bas - (bas - 4f) * out.coerceIn(0f, 1f), d, bas, outP)
            intP.color = couleurZoneInt(zoneInt, preset); extP.color = couleurZone(zoneExt, preset)
            if (zoneInt > 0) c.drawRect(g, bas - (bas - 4f) * minOf(zoneInt, 100) / 100f, d, bas, intP)
            if (zoneExt > 0) c.drawRect(g, 4f, d, 4f + (bas - 4f) * minOf(zoneExt, 100) / 100f, extP)
            for (q in 1..3) { val yq = bas - (bas - 4f) * q / 4f; c.drawLine(g, yq, d, yq, repere) }
            c.restore()
            val y = bas - (bas - 4f) * raw.coerceIn(0f, 1f)
            if (showRaw) c.drawRoundRect(g - 8f, y - 3f, d + 8f, y + 3f, 3f, 3f, trait)
            c.drawText(label, width / 2f, height - 8f, txt)
            return
        }
        val left = 70f; val w = width - left - 10f
        if (cleA != left || cleB != w) {
            outP.shader = LinearGradient(left, 0f, left + w, 0f, ACCENT, ACCENT2, Shader.TileMode.CLAMP)
            cleA = left; cleB = w
        }
        c.drawText(label, 0f, 40f, txt)
        barreH(c, left, 10f, w, 40f, if (showRaw) raw else 0f, rawP)
        barreH(c, left, 50f, w, 80f, if (showOut) out else 0f, outP)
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
    private val fond = fill(0xFF3A3C42.toInt())
    private val degrade = DegradeH(ACCENT, ACCENT2)
    private val barreFixe = fill(MUTED)
    private val poignee = fill(ACCENT2)
    private val halo = fill(0x44FFC07A)
    private val anneau = stroke(0xCCFFFFFF.toInt(), 3f)
    private val repere = stroke(0x40FFFFFF, 2f)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MUTED; textSize = 28f }
    private val txtD = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT; textSize = 28f; textAlign = Paint.Align.RIGHT; typeface = Typeface.DEFAULT_BOLD }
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
        val remplissage = degrade.pour(gauche, droite)
        for (k in 1..10) {
            val y = (k - 1) * ligne + 6f
            val v = pts[k].second.coerceIn(0, 100)
            val fixe = k == 10
            c.drawText("Entrée ${pts[k].first} %", 0f, y + 38f, txt)
            c.drawRoundRect(gauche, y + 12f, droite, y + 38f, 13f, 13f, fond)
            val fin = gauche + (droite - gauche) * v / 100f
            if (v > 0) c.drawRoundRect(gauche, y + 12f, fin, y + 38f, 13f, 13f, if (fixe) barreFixe else remplissage)
            // Repères à 25, 50 et 75 %
            for (q in 1..3) { val x = gauche + (droite - gauche) * q / 4f; c.drawLine(x, y + 17f, x, y + 33f, repere) }
            if (!fixe) {
                val gros = k == dragged
                c.drawCircle(fin, y + 25f, if (gros) 30f else 25f, halo)
                c.drawCircle(fin, y + 25f, if (gros) 22f else 18f, poignee)
                c.drawCircle(fin, y + 25f, if (gros) 22f else 18f, anneau)
            }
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
            invalidate()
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
    private val cadre = fill(0x14FFFFFF)
    private val bord = stroke(0x40FFFFFF, 2f)
    private val grille = stroke(0x22FFFFFF, 1.5f)
    private val diag = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FFFFFF; strokeWidth = 2f; pathEffect = android.graphics.DashPathEffect(floatArrayOf(10f, 10f), 0f); style = Paint.Style.STROKE }
    private val trait = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT; strokeWidth = 6f; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
    private val aire = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val point = fill(ACCENT)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFCCCCCC.toInt(); textSize = 30f }
    private val ligne = Path()
    private val surface = Path()
    private val rect = RectF()
    private var cleCouleur = 0
    private var cleH0 = -1f
    private var cleBas = -1f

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
        rect.set(g, h0, d, bas)
        c.drawRoundRect(rect, 12f, 12f, cadre)
        // Grille à 25, 50 et 75 %
        for (q in 1..3) {
            val x = g + (d - g) * q / 4f; val y = bas - (bas - h0) * q / 4f
            c.drawLine(x, h0, x, bas, grille); c.drawLine(g, y, d, y, grille)
        }
        c.drawLine(g, bas, d, h0, diag)
        // La courbe suit exactement les points envoyés à la manette (droites entre les points), ou la courbe adoucie si « lisse »
        ligne.reset()
        if (lisse) {
            for (x in 0..100) {
                val px = g + (d - g) * x / 100f; val py = bas - (bas - h0) * CurvePoints.atLisse(pts, x) / 100f
                if (x == 0) ligne.moveTo(px, py) else ligne.lineTo(px, py)
            }
        } else {
            pts.forEachIndexed { i, (x, y) ->
                val px = g + (d - g) * x / 100f; val py = bas - (bas - h0) * y / 100f
                if (i == 0) ligne.moveTo(px, py) else ligne.lineTo(px, py)
            }
        }
        // Zone colorée sous la courbe, en dégradé
        if (couleur != cleCouleur || h0 != cleH0 || bas != cleBas) {
            aire.shader = LinearGradient(0f, h0, 0f, bas, (couleur and 0x00FFFFFF) or 0x77000000, (couleur and 0x00FFFFFF) or 0x08000000, Shader.TileMode.CLAMP)
            cleCouleur = couleur; cleH0 = h0; cleBas = bas
        }
        surface.set(ligne)
        surface.lineTo(d, bas); surface.lineTo(g, bas); surface.close()
        c.drawPath(surface, aire)
        trait.color = couleur
        c.drawPath(ligne, trait)
        if (!lisse) {
            point.color = couleur
            for ((x, y) in pts) c.drawCircle(g + (d - g) * x / 100f, bas - (bas - h0) * y / 100f, 6f, point)
        }
        c.drawRoundRect(rect, 12f, 12f, bord)
        if (pts.size >= 2) c.drawText("5 % de course → ${sortie(5)} % envoyé   ·   20 % → ${sortie(20)} %   ·   50 % → ${sortie(50)} %", g, 30f, txt)
    }
}
