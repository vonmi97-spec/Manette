package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.537 : « courbes sur mesure », étape 1 (mesure seulement, rien ne change en jeu). Pour chaque pack, chaque stick et chaque situation
 * (libre, L2 tenue, R2 tenue, tir maintenu au stick droit), l'appli compte le temps passé à chaque amplitude (tranches de 5 %) et la vitesse
 * moyenne du pouce dans chaque tranche. Le journal en tire la zone où vous passez la moitié de votre temps et la zone où votre pouce est le plus posé.
 */
internal const val CARTE_TRANCHES = 20
private class Carte(val n: LongArray = LongArray(CARTE_TRANCHES), val vit: DoubleArray = DoubleArray(CARTE_TRANCHES), var aEnregistrer: Int = 0)
private val cartes = HashMap<String, Carte>()
private val dernierA = FloatArray(2)

private fun MainActivity.carteDe(k: String): Carte = cartes.getOrPut(k) {
    val c = Carte()
    getSharedPreferences("etat", Context.MODE_PRIVATE).getString(k, null)?.split("|")?.let { parts ->
        parts.getOrNull(0)?.split(",")?.forEachIndexed { i, v -> if (i < CARTE_TRANCHES) c.n[i] = v.toLongOrNull() ?: 0L }
        parts.getOrNull(1)?.split(",")?.forEachIndexed { i, v -> if (i < CARTE_TRANCHES) c.vit[i] = v.toDoubleOrNull() ?: 0.0 }
    }
    c
}

/** Une mesure du stick : amplitude 0..1. Le repos (sous 5 %) n'est pas compté. */
internal fun MainActivity.noterPosition(st: Int, a: Float) {
    val d = kotlin.math.abs(a - dernierA[st]); dernierA[st] = a
    val maintenant = System.currentTimeMillis()
    if (st == 1) noterForme(a, maintenant)   // 3.538 : indice de forme
    if (a > 0.2f) { noterActiviteJeu(maintenant); iaFigeeReprise() }   // 3.539 : sessions ; 3.561 : fin de l'IA figée
    if (a < 0.05f || !reglageAutoActif()) return
    val ctx = when { st == 1 && stickAFond[1] -> "tir"; gachetteTenue[0] -> "L2"; gachetteTenue[1] -> "R2"; else -> "libre" }
    val k = "carte_${jeuAnticipation()}_${st}_$ctx"
    val c = carteDe(k); val i = (a * CARTE_TRANCHES).toInt().coerceIn(0, CARTE_TRANCHES - 1)
    c.n[i]++; c.vit[i] += d.toDouble()
    if (++c.aEnregistrer >= 1500) {
        c.aEnregistrer = 0
        getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString(k, c.n.joinToString(",") + "|" + c.vit.joinToString(",") { "%.3f".format(java.util.Locale.US, it) }).apply()
    }
}

/** Plus petite bande de tranches contiguës qui contient au moins la moitié du temps (fonction pure, testée) : (première, dernière). */
internal fun bandePrincipale(n: LongArray, part: Double = 0.5): Pair<Int, Int>? {
    val total = n.sum(); if (total == 0L) return null
    var best: Pair<Int, Int>? = null
    for (i in n.indices) { var s = 0L; for (j in i until n.size) { s += n[j]; if (s >= total * part) { if (best == null || j - i < best.second - best.first) best = i to j; break } } }
    return best
}

/** Tranche où le pouce bouge le moins (au moins 3 % du temps) : fonction pure, testée. */
internal fun trancheLaPlusPosee(n: LongArray, vit: DoubleArray): Int? {
    val total = n.sum(); if (total == 0L) return null
    return n.indices.filter { n[it] * 100 >= total * 3 }.minByOrNull { vit[it] / n[it] }
}

private fun pct(i: Int) = i * 100 / CARTE_TRANCHES

internal fun MainActivity.texteCartes(): String {
    val j = jeuAnticipation()
    val l = ArrayList<String>()
    for (st in 0..1) for (ctx in listOf("libre", "L2", "R2", "tir")) {
        val c = carteDe("carte_${j}_${st}_$ctx"); val total = c.n.sum()
        if (total < 1000) continue
        val b = bandePrincipale(c.n); val pose = trancheLaPlusPosee(c.n, c.vit)
        val nomCtx = mapOf("libre" to "libre", "L2" to "L2 tenue", "R2" to "R2 tenue", "tir" to "tir maintenu")[ctx]
        val repartition = (0 until CARTE_TRANCHES step 2).joinToString(" ") { i -> val v = (c.n[i] + c.n.getOrElse(i + 1) { 0L }) * 100 / total; "${pct(i)}:$v" }
        l.add("${if (st == 0) "Stick gauche" else "Stick droit"} · $nomCtx (${total} mesures, environ ${total * 17 / 1000} s) : la moitié du temps entre ${b?.let { "${pct(it.first)} et ${pct(it.second + 1)} %" } ?: "?"}" +
            (pose?.let { " · pouce le plus posé vers ${pct(it)}–${pct(it + 1)} %" } ?: "") + "\n    temps par zone (% d'amplitude : % du temps) : $repartition")
    }
    return if (l.isEmpty()) "Carte de vos positions ($j) : pas encore assez de mesures" else "Carte de vos positions ($j) :\n" + l.joinToString("\n")
}
internal fun viderCartes() = cartes.clear()
