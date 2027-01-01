package com.vonmi.manetteconfig

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/*
 * 29.3 : la carte d'Horizon n'écrit aucun nom. L'appli lit donc les icônes : leurs places entre elles disent quelle partie de la carte c'est et à quel zoom, la flèche jaune dit où est le joueur, le vert dit ce qui est fini.
 * Places mesurées le 01/01/2027 sur les cartes du joueur (assets/lieux/horizon_carte.txt : x|y|type|clé|nom). Seules des positions sont gardées, aucune image du jeu.
 */
internal class TacheCarte(val couleur: Char, val x: Float, val y: Float, val l: Int, val h: Int, val aire: Int)
internal class Repere(val x: Float, val y: Float, val type: Char, val cle: String, val nom: String)
/** image = echelle × monde + (dx, dy). */
internal class Calage(val echelle: Float, val dx: Float, val dy: Float, val accords: Int)
internal class Autour(val repere: Repere, val distance: Float, val direction: Int, val vert: Boolean, val bleu: Boolean)
internal class LectureCarte(val calage: Calage?, val surImage: Boolean, val village: Autour?, val autour: List<Autour>, val finis: Set<String>) { val sure get() = calage != null && surImage }

internal object CarteIcones { const val LARGEUR = 1288; private const val TOL = 4.5f; const val PRES = 24f; const val MOYEN = 60f; const val LOIN = 95f
    private val TYPES = mapOf('f' to "un feu de camp", 'm' to "des machines", 'a' to "un abri", 'q' to "un endroit à découvrir", 'h' to "un village", 'p' to "un point de vue", 'b' to "une boîte noire", 'l' to "une lentille", 'A' to "un avant-poste rebelle", 'U' to "une course")
    val lectures = java.util.concurrent.ConcurrentHashMap<String, LectureCarte>(); const val JEU = "horizon"
    private val GRANDS = "GRZCKSAUx"
    fun monde(t: String): List<Repere> = t.lines().map { it.split("|") }.filter { it.size == 5 }.mapNotNull { Repere(it[0].toFloatOrNull() ?: return@mapNotNull null, it[1].toFloatOrNull() ?: return@mapNotNull null, it[2][0], it[3], it[4]) }

    private fun couleur(c: Int): Char { val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255; val max = maxOf(r, g, b); val min = minOf(r, g, b)
        return if (min > 195 && max - min < 22) 'b' else if (g > 150 && g - r > 50 && g - b > 50) 'v' else if (b > 150 && b - r > 70 && g - r > 40) 'c' else if (r > 190 && g > 165 && b < 135 && r - g < 50 && g - b > 55) 'j' else ' ' }
    /** Les icônes : des taches blanches, vertes, bleues (c) ou jaunes de la bonne taille, hors des menus du haut et du bas (fonction pure, testée). */
    fun taches(px: IntArray, w: Int, h: Int): List<TacheCarte> { val k = CharArray(w * h) { ' ' }; for (y in (h * 0.085).toInt() until (h * 0.93).toInt()) for (x in 0 until w) k[y * w + x] = couleur(px[y * w + x]); val r = ArrayList<TacheCarte>()
        for (c in "bvcj") { var m = BooleanArray(w * h) { k[it] == c }; repeat(if (c == 'j') 1 else 2) { val n = m.copyOf(); for (y in 0 until h) for (x in 0 until w) if (m[y * w + x]) { val i = y * w + x; if (x > 0) n[i - 1] = true; if (x < w - 1) n[i + 1] = true; if (y > 0) n[i - w] = true; if (y < h - 1) n[i + w] = true }; m = n }
            val pile = IntArray(w * h); for (d in 0 until w * h) if (m[d]) { var n = 0; pile[n++] = d; m[d] = false; var x0 = w; var x1 = 0; var y0 = h; var y1 = 0; var aire = 0
                while (n > 0) { val i = pile[--n]; val x = i % w; val y = i / w; if (k[i] == c) aire++; if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
                    if (x > 0 && m[i - 1]) { m[i - 1] = false; pile[n++] = i - 1 }; if (x < w - 1 && m[i + 1]) { m[i + 1] = false; pile[n++] = i + 1 }; if (y > 0 && m[i - w]) { m[i - w] = false; pile[n++] = i - w }; if (y < h - 1 && m[i + w]) { m[i + w] = false; pile[n++] = i + w } }
                val l = x1 - x0 + 1; val t = y1 - y0 + 1; if (aire >= 28 && l in 8..75 && t in 8..75) r.add(TacheCarte(c, (x0 + x1 + 1) / 2f, (y0 + y1 + 1) / 2f, l, t, aire)) } }
        return r }

    /** Cherche le zoom et la place qui font tomber le plus d'icônes sur des repères. Sans assez d'accords : rien, plutôt qu'un faux endroit (fonction pure, testée). */
    fun caler(p: List<TacheCarte>, monde: List<Repere>): Calage? { val n = p.size; val q = monde.size; if (n < 6 || q < 6) return null
        val cases = HashMap<Long, IntArray>(); fun cle(i: Int, j: Int) = i.toLong() * 100003L + j
        val cote = 10f
        for (i in 0 until q) { val k = cle(Math.floor(monde[i].x / cote.toDouble()).toInt(), Math.floor(monde[i].y / cote.toDouble()).toInt()); cases[k] = (cases[k] ?: IntArray(0)) + i }
        fun proche(x: Float, y: Float, tol: Float): Int { val a = Math.floor(x / cote.toDouble()).toInt(); val b = Math.floor(y / cote.toDouble()).toInt(); var m = tol; var r = -1; for (i in a - 1..a + 1) for (j in b - 1..b + 1) cases[cle(i, j)]?.forEach { v -> val d = hypot(monde[v].x - x, monde[v].y - y); if (d < m) { m = d; r = v } }; return r }
        class Paire(val i: Int, val j: Int, val d: Float, val a: Float)
        fun paire(i: Int, j: Int, ax: Float, ay: Float, bx: Float, by: Float) = Paire(i, j, hypot(bx - ax, by - ay), atan2(by - ay, bx - ax))
        val usage = IntArray(n); val essais = ArrayList<Paire>(); for (e in (0 until n).flatMap { i -> (i + 1 until n).map { j -> paire(i, j, p[i].x, p[i].y, p[j].x, p[j].y) } }.sortedByDescending { it.d }) { if (e.d < 150f || essais.size >= 90) break; if (usage[e.i] < 4 && usage[e.j] < 4) { essais.add(e); usage[e.i]++; usage[e.j]++ } }
        val w = (0 until q).flatMap { i -> (0 until q).mapNotNull { j -> if (i == j) null else paire(i, j, monde[i].x, monde[i].y, monde[j].x, monde[j].y) } }.sortedBy { it.a }; val angles = FloatArray(w.size) { w[it].a }
        var mieux = 0; var s = 1f; var tx = 0f; var ty = 0f; val tour = (2 * PI).toFloat()
        for (e in essais) { val marge = 2 * TOL / e.d; for (t in intArrayOf(-1, 0, 1)) { val bas = e.a - marge + t * tour; val haut = e.a + marge + t * tour; var i = angles.binarySearch(bas).let { if (it < 0) -it - 1 else it }
            while (i < w.size && angles[i] <= haut) { val v = w[i++]; if (v.d <= 0f) continue; val z = e.d / v.d; if (z < 0.8f || z > 7f) continue; val dx = p[e.i].x - z * monde[v.i].x; val dy = p[e.i].y - z * monde[v.i].y; val tol = minOf(TOL / z, cote); var c = 0
                for (m in 0 until n) { if (c + n - m <= mieux) break; if (proche((p[m].x - dx) / z, (p[m].y - dy) / z, tol) >= 0) c++ }
                if (c > mieux) { mieux = c; s = z; tx = dx; ty = dy } } } }
        if (mieux < 6 || mieux < 0.28f * n) return null
        var c = 0; repeat(4) { var sx = 0.0; var sy = 0.0; var su = 0.0; var sv = 0.0; var sxx = 0.0; var sxu = 0.0; c = 0; val l = ArrayList<FloatArray>(); for (m in p) { val v = proche((m.x - tx) / s, (m.y - ty) / s, minOf(TOL / s, cote)); if (v >= 0) l.add(floatArrayOf(monde[v].x, monde[v].y, m.x, m.y)) }
            if (l.size < 4) return null; for (v in l) { sx += v[0]; sy += v[1]; su += v[2]; sv += v[3] }; val k = l.size; for (v in l) { val a = v[0] - sx / k; val b = v[1] - sy / k; sxx += a * a + b * b; sxu += a * (v[2] - su / k) + b * (v[3] - sv / k) }; if (sxx < 1.0) return null; s = (sxu / sxx).toFloat(); tx = (su / k - s * sx / k).toFloat(); ty = (sv / k - s * sy / k).toFloat(); c = k }
        return if (c < 6) null else Calage(s, tx, ty, c) }

    private fun dir(dx: Float, dy: Float) = Math.floorMod(Math.round(atan2(dy, dx) / (PI / 4)).toInt(), 8)
    /** Tout ce que la capture dit ; null si ce n'est pas la carte (fonction pure, testée). */
    fun lire(t: List<TacheCarte>, w: Int, h: Int, monde: List<Repere>): LectureCarte? { val moi = t.filter { it.couleur == 'j' && it.aire >= 90 && it.l in 14..30 && it.h in 14..30 }.maxByOrNull { it.aire } ?: return null; val icones = t.filter { it.couleur != 'j' }; val dedans = moi.x in w * 0.045f..w * 0.955f && moi.y in h * 0.13f..h * 0.9f
        val c = caler(icones, monde) ?: return LectureCarte(null, dedans, null, emptyList(), emptySet()); val vus = HashMap<Repere, Char>()
        for (i in icones) if (i.couleur != 'b') { val x = (i.x - c.dx) / c.echelle; val y = (i.y - c.dy) / c.echelle; val m = monde.filter { it.type in GRANDS }.minByOrNull { hypot(it.x - x, it.y - y) } ?: continue; if (hypot(m.x - x, m.y - y) * c.echelle < 14f) vus[m] = i.couleur }
        val finis = vus.filter { it.value == 'v' && it.key.cle.isNotEmpty() }.keys.map { it.cle }.toSet(); if (!dedans) return LectureCarte(c, false, null, emptyList(), finis)
        val x = (moi.x - c.dx) / c.echelle; val y = (moi.y - c.dy) / c.echelle; val a = monde.map { Autour(it, hypot(it.x - x, it.y - y), dir(it.x - x, it.y - y), vus[it] == 'v', vus[it] == 'c') }.sortedBy { it.distance }
        return LectureCarte(c, true, a.firstOrNull { it.repere.type == 'v' }, a, finis) }

    private fun quoi(r: Repere) = r.nom.ifEmpty { TYPES[r.type].orEmpty() }
    private fun loin(d: Float) = if (d < PRES) "tout près, " else if (d < MOYEN) "" else "plus loin, "
    private fun cote(d: Int) = Localiser.cote(d)
    /** Les choses autour, la plus proche de chaque sorte ; jamais ce qui est vert ou déjà coché (fonction pure, testée). */
    fun proches(l: LectureCarte, faits: Set<String>): List<Autour> = l.autour.filter { it.distance < LOIN && it.repere.type != 'v' && quoi(it.repere).isNotEmpty() && !it.vert && (it.repere.cle.isEmpty() || it.repere.cle !in faits) }.distinctBy { quoi(it.repere) }
    /** La chose à faire la plus proche, parmi celles qui restent pour les trophées. */
    fun prochain(l: LectureCarte, restent: Set<String>): Autour? = l.autour.firstOrNull { it.repere.cle in restent && !it.vert }
    fun phrase(l: LectureCarte, faits: Set<String>, restent: Set<String>, max: Int = 6): String { if (!l.surImage) return "Tu n'es pas sur cette image. Appuie sur triangle pour centrer la carte sur toi, puis refais la capture."
        if (l.calage == null) return "Je vois ta flèche, mais je ne reconnais pas cet endroit. Dézoome un peu et refais la capture."
        val v = l.village; val debut = if (v == null) "" else if (v.distance < PRES / 2) "Tu es à ${v.repere.nom.replaceFirst(Regex("^le "), "")}. " else "Tu es ${cote((v.direction + 4) % 8)} ${deNom(v.repere.nom)}${if (v.distance > 150f) ", assez loin" else ""}. "
        val p = proches(l, faits).take(max); val r = prochain(l, restent)?.takeIf { x -> p.none { it.repere === x.repere } }
        return debut + (if (p.isEmpty()) "Rien de marqué autour de toi." else "Autour de toi : " + p.joinToString(" ; ") { "${quoi(it.repere)}, ${loin(it.distance)}${cote(it.direction)}" } + ".") + (if (r == null) "" else " Pour tes trophées, le plus proche : ${r.repere.nom}, ${cote(r.direction)}.") }
    private fun deNom(n: String) = if (n.startsWith("le ")) "du ${n.substring(3)}" else Localiser.de(n) }
