package com.vonmi.manetteconfig

import android.content.Context

/**
 * 17.7 : la PS5 ne connaît que 127 niveaux de force entre le centre et le bord. La fermeté les serre au milieu de la course : un petit tremblement du pouce en saute plusieurs.
 * Allumé, les niveaux entre le quart et le maximum prennent tous la même place ; le quart (le début ferme) et le maximum ne bougent pas.
 * Calculé sur ses parties avec « extrême + », stick gauche : 12,1 niveaux sautés par un petit tremblement, 11,1 après (FC 24) ; 8,8 et 7,8 (Dragon Age). Avec l'amplitude « extrême » en plus : 8,3 et 6,1, mais le maximum arrive plus tard.
 */
internal object NiveauxReguliers {
    const val CLE = "niveauxReguliers"; @Volatile var actif = false
    /** Quart, moitié, trois quarts, maximum en demi-degrés (fonction pure, testée). */
    fun repartir(d: Map<Int, Int>, on: Boolean, jeu: String?): Map<Int, Int> { if (!on || d.size != 4 || jeu == "f1") return d
        val q = d.getValue(25); val x = d.getValue(98); if (x - q < 9) return d
        return mapOf(25 to q, 50 to Math.round(q + (x - q) / 3f), 75 to Math.round(q + (x - q) * 2 / 3f), 98 to x) }
    fun signature() = if (actif) "|nr" else ""
}
private fun MainActivity.nrP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireNiveaux() { NiveauxReguliers.actif = nrP().getBoolean(NiveauxReguliers.CLE, false) }
internal fun detailNiveaux(): String = if (NiveauxReguliers.actif) "Réguliers : chacun la même place" else "Éteint : serrés au milieu de la course"
internal fun MainActivity.basculerNiveaux() { if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    val on = !NiveauxReguliers.actif; nrP().edit().putBoolean(NiveauxReguliers.CLE, on).apply(); NiveauxReguliers.actif = on; main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
    noterJournal("Sticks", "127 niveaux", if (on) "réguliers" else "comme avant", false); toast(if (on) "127 niveaux : réguliers" else "127 niveaux : comme avant"); rebuildKeepScroll() }
