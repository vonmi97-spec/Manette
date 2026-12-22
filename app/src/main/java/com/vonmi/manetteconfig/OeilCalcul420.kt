package com.vonmi.manetteconfig

import kotlin.math.abs
import kotlin.math.sqrt

/*
 * 4.2 : calculs de « L'œil » et du « Chrono télé » (fonctions pures, testées). Une image filmée est ramenée à une grille de 320 × 240 gris.
 * Vitesse de la caméra du jeu : quatre bandes dans le haut de l'image, quatre morceaux par bande hors du centre (le personnage n'y bouge pas), et le décalage
 * qui les superpose d'une image à l'autre. Simulé le 23/12/2026 (30 images par seconde, bruit, personnage et affichages fixes) : juste à 15 % près
 * jusqu'à 100 degrés par seconde ; au-delà, l'image est refusée au lieu de donner une valeur fausse.
 */
internal const val OEIL_L = 320
internal const val OEIL_H = 240
internal const val CADRE_G = 0.15f; internal const val CADRE_D = 0.85f; internal const val CADRE_HAUT = 0.27f; internal const val CADRE_BAS = 0.60f

internal class VitesseImage {
    private class Vue(val t: Double, val p: Array<FloatArray>)
    private val vues = ArrayDeque<Vue>()
    /** Vitesse en points de grille par seconde (positive ou négative), ou null si l'image ne permet pas de conclure. */
    fun ajouter(t: Double, g: FloatArray): Float? {
        val v = Vue(t, profils(g)); var r: Float? = null
        vues.lastOrNull()?.let { a ->
            if (t <= a.t) return null
            if (t - a.t > 0.2) vues.clear()
            else mediane(a.p, v.p, 90)?.let { d ->
                r = (d / (t - a.t)).toFloat()
                // Mouvement lent : comparé à une image plus ancienne, plus précis
                if (abs(d) < 2f && vues.size >= 8) { val b = vues[vues.size - 8]; mediane(b.p, v.p, 30)?.let { e -> r = (e / (t - b.t)).toFloat() } }
            }
        }
        vues.addLast(v); while (vues.size > 9) vues.removeFirst()
        return r
    }

    private fun profils(g: FloatArray): Array<FloatArray> {
        val x0 = (OEIL_L * CADRE_G).toInt(); val x1 = (OEIL_L * CADRE_D).toInt(); val y0 = (OEIL_H * CADRE_HAUT).toInt(); val n = ((OEIL_H * CADRE_BAS).toInt() - y0) / 4
        return Array(4) { b -> val p = FloatArray(x1 - x0)
            for (y in y0 + b * n until y0 + (b + 1) * n) for (x in p.indices) p[x] += g[y * OEIL_L + x0 + x]
            FloatArray(p.size - 1) { (p[it + 1] - p[it]) / n } }
    }

    private fun cherche(a: FloatArray, b: FloatArray, x0: Int, rayon: Int): Float? {
        var na = 0f; for (i in 0 until MORCEAU) na += a[x0 + i] * a[x0 + i]
        if (na < MORCEAU * 0.15f) return null
        val bas = maxOf(-rayon, -x0); val haut = minOf(rayon, b.size - MORCEAU - x0); val c = FloatArray(haut - bas + 1); var k = 0
        for (s in bas..haut) { var ab = 0f; var bb = 0f; for (i in 0 until MORCEAU) { val y = b[x0 + s + i]; ab += a[x0 + i] * y; bb += y * y }
            c[s - bas] = ab / sqrt(na * bb + 1e-9f); if (c[s - bas] > c[k]) k = s - bas }
        if (c[k] < 0.6f || k == 0 || k == c.size - 1) return null
        val d = c[k - 1] - 2 * c[k] + c[k + 1]
        return -(k + bas + (if (d != 0f) 0.5f * (c[k - 1] - c[k + 1]) / d else 0f))
    }

    private fun mediane(a: Array<FloatArray>, b: Array<FloatArray>, rayon: Int): Float? {
        val l = ArrayList<Float>(); val n = a[0].size
        for (i in a.indices) for (x0 in intArrayOf(8, n / 2 - MORCEAU - 26, n / 2 + 26, n - MORCEAU - 8)) cherche(a[i], b[i], x0, rayon)?.let { l.add(it) }
        if (l.size < 4) return null
        l.sort(); val m = if (l.size % 2 == 1) l[l.size / 2] else (l[l.size / 2 - 1] + l[l.size / 2]) / 2
        return m.takeIf { l.count { z -> abs(z - m) <= maxOf(2f, abs(m) * 0.25f) } >= 0.55f * l.size }
    }
    private companion object { const val MORCEAU = 44 }
}

/** Réponse du jeu : vitesse mesurée pour chaque tranche de 5 % envoyée au jeu. */
internal class ReponseJeu {
    val tranches = Array(21) { ArrayList<Float>() }
    fun noter(sortie: Float, vitesse: Float) { val i = Math.round(sortie * 20f).coerceIn(0, 20); if (tranches[i].size < 400) tranches[i].add(abs(vitesse)) }
    fun remplies() = tranches.count { it.size >= MIN }
    fun haut() = (18..20).any { tranches[it].size >= MIN }
    fun complete() = remplies() >= 15 && haut()

    /** Points (sortie en %, vitesse en part de la vitesse maximale mesurée), croissants ; vide si trop peu. */
    fun points(): List<Pair<Int, Float>> {
        val m = tranches.indices.filter { tranches[it].size >= MIN }.map { i -> i * 5 to tranches[i].sorted().let { it[it.size / 2] } }
        val haut = m.maxOfOrNull { it.second } ?: return emptyList()
        if (m.size < 6 || haut < 5f) return emptyList()
        // Régression croissante : un creux est moyenné avec ses voisins
        val b = ArrayList<FloatArray>(); for ((_, v) in m) { b.add(floatArrayOf(v, 1f)); while (b.size > 1 && b[b.size - 2][0] > b.last()[0]) { val z = b.removeAt(b.size - 1); val y = b.last(); y[0] = (y[0] * y[1] + z[0] * z[1]) / (y[1] + z[1]); y[1] += z[1] } }
        val lisse = b.flatMap { x -> List(x[1].toInt()) { x[0] } }; val max = lisse.last()
        return m.mapIndexed { i, (x, _) -> x to lisse[i] / max }
    }
    private companion object { const val MIN = 3 }
}

internal object CalculOeil {
    /** Sous 0,6 % de la vitesse maximale, la caméra est considérée immobile. */
    private const val IMMOBILE = 0.006f
    /** Zone morte du jeu en % : null si aucune position immobile n'a été vue (fonction pure, testée). */
    fun zone(p: List<Pair<Int, Float>>): Int? {
        val i = p.indexOfFirst { it.second > IMMOBILE }; if (i <= 0 || i + 1 >= p.size) return null
        if (p[i - 1].first == 0) return 0   // rien d'immobile à part le centre
        val (x0, s0) = p[i]; val (x1, s1) = p[i + 1]
        val z = if (s1 > s0) x0 - s0 * (x1 - x0) / (s1 - s0) else x0.toFloat()
        return Math.round(z.coerceIn(p[i - 1].first.toFloat(), x0.toFloat()))
    }
    /** Réponse après la zone : part de la vitesse pour une part u de la course restante. */
    private fun apres(p: List<Pair<Int, Float>>, z: Int): List<Pair<Float, Float>> = listOf(0f to 0f) + p.filter { it.first > z && it.second > IMMOBILE }.map { (it.first - z) / (100f - z) to it.second } + (1f to 1f)
    fun inverse(p: List<Pair<Int, Float>>, z: Int, vitesse: Float): Float {
        val r = apres(p, z); if (vitesse <= 0f) return 0f; if (vitesse >= 1f) return 1f
        val i = r.indexOfFirst { it.second >= vitesse }; if (i <= 0) return vitesse
        val (u0, v0) = r[i - 1]; val (u1, v1) = r[i]; return if (v1 <= v0) u1 else u0 + (u1 - u0) * (vitesse - v0) / (v1 - v0)
    }
    /** Écart maximal à une réponse droite, en points (0 = le jeu répond droit). */
    fun ecart(p: List<Pair<Int, Float>>, z: Int): Int = Math.round(apres(p, z).maxOf { abs(it.first - it.second) } * 100f)
    /** Courbe à envoyer pour que le jeu suive vraiment [voulue] ; la zone du jeu est annulée ensuite par NeutreJeu (fonction pure, testée). */
    fun courbe(p: List<Pair<Int, Float>>, z: Int, voulue: List<Pair<Int, Int>>): List<Pair<Int, Int>>? {
        var avant = 0
        val r = voulue.map { (x, y) -> val s = if (x <= 0) 0 else if (x >= 100) 100 else Math.round(inverse(p, z, y / 100f) * 100f).coerceIn(if (y > 0) 1 else 0, 99); avant = maxOf(avant, s); x to avant }
        return CurvePoints.clean(r)
    }
}

/** Chrono télé : du geste du pouce au premier changement de l'image. Temps en secondes. */
internal class ChronoTele {
    private var avant: FloatArray? = null; private var tAvant = 0.0
    private val fond = ArrayDeque<Float>(); private var geste = 0.0
    val mesures = ArrayList<Int>(); var pas = 0.033; var agite = false; var pretA = 0.0
    /** Vrai si l'image est calme : le joueur peut faire son geste. */
    fun pret(t: Double) = geste == 0.0 && fond.size >= 12 && !agite && t > pretA
    fun geste(t: Double) { if (pret(t)) geste = t }
    fun image(t: Double, g: FloatArray) {
        // Moyennes de blocs de 8 × 8 dans le cadre
        val c = 28; val l = 20; val x0 = 48; val y0 = 40; val m = FloatArray(c * l)
        for (y in 0 until l * 8) for (x in 0 until c * 8) m[(y / 8) * c + x / 8] += g[(y0 + y) * OEIL_L + x0 + x] / 64f
        val a = avant; val ta = tAvant; avant = m; tAvant = t; if (a == null) return
        if (t - ta in 0.005..0.1) pas += (t - ta - pas) * 0.1
        val d = FloatArray(m.size) { abs(m[it] - a[it]) }.also { it.sort() }; val e = d.takeLast(d.size / 20).average().toFloat()
        val moy = if (fond.isEmpty()) 0f else fond.average().toFloat(); val ec = if (fond.isEmpty()) 0f else sqrt(fond.map { (it - moy) * (it - moy) }.average().toFloat())
        val change = e > moy + 6f * ec + 1.5f
        if (geste > 0.0) {
            if (t > geste && change) { val ms = Math.round((t - geste - pas / 2) * 1000).toInt(); if (ms in 10..600) mesures.add(ms); fini(t) }
            else if (t - geste > 0.7) fini(t)
            return
        }
        if (t < pretA) return
        fond.addLast(e); while (fond.size > 20) fond.removeFirst()
        agite = moy > 6f
    }
    private fun fini(t: Double) { geste = 0.0; pretA = t + 0.8; fond.clear() }
    /** Retard médian et écart habituel, en ms ; null avant 8 mesures. */
    fun resultat(): Pair<Int, Int>? { if (mesures.size < 8) return null; val s = mesures.sorted(); return s[s.size / 2] to (s[s.size * 3 / 4] - s[s.size / 4]) / 2 }
}
