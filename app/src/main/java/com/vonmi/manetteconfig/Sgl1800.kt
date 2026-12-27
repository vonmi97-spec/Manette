package com.vonmi.manetteconfig

import android.content.Context

/**
 * 18.0 : SGL, le stick à glissement limité (son idée et son nom). Deux paliers sur le stick gauche, vers 35 et 65 % de force : le pouce peut glisser un peu sans que la vitesse change.
 * Les paliers se placent sur ses degrés en place (fermeté, latitude, amplitude…) ; le premier appui, le maximum et l'arrêt net ne changent pas.
 * Simulé sur ses parties, moments de dosage où la force bouge de moins de 3 % : FC 24 10 → 44 %, NBA 2K26 17 → 45, Dragon Age 20 → 57 ; maximum 4 à 10 ms plus tard. Il dose rarement : 0,4 % du temps dans FC 24, 1,7 % dans Dragon Age.
 * Pas dans F1 ni sur le volant à part : une direction par paliers sauterait d'un angle à l'autre.
 */
internal object Sgl {
    const val CLE = "sglGauche"; @Volatile var actif = false
    /** [d] : quart, moitié, trois quarts, maximum en demi-degrés ; null : pas la place, la courbe reste (fonction pure, testée). */
    fun courbe(d: Map<Int, Int>): List<Pair<Int, Int>>? { if (d.size != 4) return null
        val q = CourseSticks.pourcent(d.getValue(25)); val c = CourseSticks.pourcent(d.getValue(75)); val x = CourseSticks.pourcent(d.getValue(98)); if (q < 14 || c - q < 10 || x > 95) return null
        val r1 = Math.round(q * 0.73f); val p1 = Math.round(q * 0.83f); val e1 = q + 1; val p2 = e1 + maxOf(3, Math.round((c - q) * 0.22f)); val e2 = c + 1; val m = maxOf(e2 + 2, x + 2)
        return CurvePoints.clean(listOf(0 to 0, r1 to 4, p1 to 33, (p1 + e1) / 2 to 35, e1 to 37, p2 to 63, (p2 + e2) / 2 to 65, e2 to 67, m to 98, (m + 100) / 2 to 99, 100 to 100)) }
    fun agit(side: Int, jeu: String?, regle: String?) = actif && side == 0 && jeu != null && jeu != "f1" && !VolantAPart.est(regle)
    fun signature(side: Int) = if (actif && side == 0) "|sgl" else ""
}
private fun MainActivity.sgP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireSgl() { Sgl.actif = sgP().getBoolean(Sgl.CLE, false) }
internal fun detailSgl(): String = if (Sgl.actif) "Allumé : deux paliers, la vitesse tient quand le pouce glisse" else "Éteint"
internal fun MainActivity.basculerSgl() { if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    val on = !Sgl.actif; sgP().edit().putBoolean(Sgl.CLE, on).apply(); Sgl.actif = on; oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
    noterJournal("Stick gauche", "SGL", if (on) "allumé" else "éteint", false); toast(if (on) "SGL allumé" else "SGL éteint"); rebuildKeepScroll() }
