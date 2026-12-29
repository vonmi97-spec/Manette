package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 25.1 : le déclic remplace les changements automatiques (sa demande). Jeux d'aventure, en demi-course : une seule courbe par stick et par gâchette, la même quoi qu'il fasse. Rien n'est écrit en jouant, donc rien n'arrive en retard.
 * Stick droit : une courbe à étages, fine au début comme la visée, puis le déclic. Stick gauche et gâchettes : le déclic. Rejoué dans Horizon :
 * 39 visées sur 100 commençaient avant que la courbe de visée soit arrivée ; caméra à 80 % en 97 ms au lieu de 75 ; grands gestes de visée 50 au lieu de 33 ; tremblement du début 1,8, comme la visée.
 * L'élan : creux du stick gauche tenu à fond, 1,1 par minute au lieu de 5 avec la courbe d'arrêt net. L'arc tenu : R2 tenue en visant, 40 creux au lieu de 433. En échange, l'arrêt vient un peu plus tard quand on lâche.
 * Pas dans 2K26 et FC 24 : le tir et les dribbles ont besoin de leurs courbes. Ni Kingdom Come 2, dont le stick droit choisit l'attaque. Les touches qui changent avec L2 et R2 ne sont pas concernées.
 */
internal object DeclicSeul { const val CLE = "declicSeul"; @Volatile var actif = true
    /** Force à la fin de l'étage fin, d'après la vitesse de visée affichée, de 1 à 10. */
    val FINESSES = listOf(40, 34, 29, 25, 21, 18, 15, 12, 9, 7)
    private fun libre(jeu: String?) = actif && jeu != null && jeu in TripleCamera.EXPLORATION && (Declic.de(jeu) > 0)
    /** Un stick : 0 gauche, 1 droit (fonction pure, testée). */
    fun stick(jeu: String?, side: Int) = libre(jeu) && DemiCourse.agit(jeu, side + 2)
    fun gachette(jeu: String?, side: Int, longue: Boolean) = libre(jeu) && longue && DemiCourse.agit(jeu, side)
    /** La courbe à étages : fine jusqu'aux trois quarts du chemin, puis toute la force d'un coup ; [part] : la vitesse de caméra (fonction pure, testée). */
    fun etages(finesse: Int, part: Float): List<Pair<Int, Int>> { val lo = FINESSES[finesse.coerceIn(1, 10) - 1]; val b = Math.round(60 * part).coerceIn(24, 88); val a = Math.round(b * 0.75f)
        val r = arrayListOf(0 to 0); for ((x, y) in listOf(minOf(8, a / 3) to 1, Math.round(a * 0.55f) to maxOf(2, Math.round(lo * 0.4f)), a to lo, (a + b) / 2 to (lo + 100) / 2, b to 100)) r.add(maxOf(x, r.last().first + 1) to y)
        val d = r.last().first; for (k in 1..5) r.add(d + (100 - d) * k / 5 to 100); return r }
    private fun finesse(jeu: String) = if (jeu in TripleCamera.VISEE) (ViseeSeule.cran(jeu).coerceAtLeast(0) + 1 + ViseeLente.de(jeu)).coerceIn(1, 10) else 6
    fun courbeStick(jeu: String, side: Int): List<Pair<Int, Int>> { val n = Vitesses.de(jeu, if (side == 0) 0 else 3)
        return if (side == 1) etages(finesse(jeu), Vitesses.part(n) / Vitesses.part(2)) else Vitesses.entiere(Acceleration.courbe(Acceleration.de(jeu, 2)) ?: Declic.courbe(Declic.de(jeu))!!, n) }
    fun courbeGachette(jeu: String, side: Int): List<Pair<Int, Int>> = Vitesses.entiere(Acceleration.courbe(Acceleration.de(jeu, side)) ?: Declic.courbe(Declic.de(jeu))!!, Vitesses.de(jeu, side + 1))
    /** Toujours la même tant que les réglages ne changent pas : l'appli voit que rien n'est à écrire. */
    fun signatureStick(jeu: String?, side: Int): String? = if (stick(jeu, side)) "seul:$jeu:$side:" + courbeStick(jeu!!, side).joinToString(",") { "${it.first}-${it.second}" } else null
    fun signatureGachette(jeu: String?, side: Int, longue: Boolean): String? = if (gachette(jeu, side, longue)) "seulg:$jeu:$side:" + courbeGachette(jeu!!, side).joinToString(",") { "${it.first}-${it.second}" } else null }
private fun MainActivity.dsP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireDeclicSeul() { DeclicSeul.actif = dsP().getBoolean(DeclicSeul.CLE, true) }
internal fun MainActivity.ligneDeclicSeul(jeu: String): View { val on = DeclicSeul.actif; val agit = DeclicSeul.stick(jeu, 0) || DeclicSeul.stick(jeu, 1)
    return ligne("🧲", "Déclic seul : ${if (on) "allumé" else "éteint"}", if (!on) "L'appli change la courbe selon ce que tu fais" else if (agit) "Une seule courbe, toujours la même : rien ne change pendant que tu joues" else "Agit en Nerveux et en Éclair") {
        if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours) { toast("Lâche L2 et R2, puis recommence"); return@ligne }; val v = !on; dsP().edit().putBoolean(DeclicSeul.CLE, v).apply(); DeclicSeul.actif = v; LacherNet.enPlace = false; LacherL2.enPlace = false
        oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L); noterJournal("Réglage", "déclic seul", if (v) "allumé" else "éteint", false); toast(if (v) "Déclic seul allumé" else "Les changements automatiques sont revenus"); rebuildKeepScroll() } }
