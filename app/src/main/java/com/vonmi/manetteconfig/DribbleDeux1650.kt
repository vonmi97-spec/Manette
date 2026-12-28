package com.vonmi.manetteconfig

import android.content.Context

/**
 * 16.5, NBA 2K26 : les dribbles en deux temps, le palier du tir (16.4) sur les dribbles. Temps 1 : à fond dès 55 % de course, le dribble part. Temps 2 : dès que le pouce revient un peu, la force tombe sur un palier à 30 % :
 * le stick compte comme relâché, le dribble suivant peut partir sans repasser par le centre.
 * Sur ses 397 gestes brefs : 97 n'atteignent pas 80 % de force, 98 avec « Tir lointain » ; départ 4 ms plus tard. Sur ses 27 retours partiels entre deux poussées, 17 passent sous 40 % au lieu de 9.
 */
internal object DribbleDeux {
    const val CLE = "dribbleDeux"
    val COURBE = listOf(0 to 0, 7 to 12, 14 to 25, 22 to 26, 30 to 27, 38 to 28, 45 to 30, 48 to 51, 52 to 79, 55 to 100, 100 to 100)
    /** 19.1 : avec la fermeté « au maximum » : les mêmes deux temps, plus loin : le dribble part à fond à 75 % de course au lieu de 55. */
    val COURBE_DURE = listOf(0 to 0, 9 to 8, 19 to 20, 30 to 24, 41 to 26, 52 to 28, 61 to 30, 65 to 51, 70 to 79, 75 to 100, 100 to 100)
    fun courbe() = if (Fermete.niveaux[1] == Fermete.MAX) COURBE_DURE else COURBE
    @Volatile var actif = false
    /** La base du pack (le stick au repos) et les dribbles ; pas les autres tirs, ni le tir à part, ni ce qui garde sa courbe (fonction pure, testée). */
    fun pour(regle: String?, base: String?, tir: Boolean): Boolean = actif && regle != null && regle.substringBefore(":") == TirAPart.JEU && regle != TirAPart.REGLE && (regle == base || !tir)
    fun signature(side: Int) = if (side == 1 && actif) "|dd" else ""
}
private fun MainActivity.ddP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireDribbleDeux() { DribbleDeux.actif = ddP().getBoolean(DribbleDeux.CLE, false) }
internal fun MainActivity.pointsDribble(pr: Int, regle: String?): List<Pair<Int, Int>>? { if (!DribbleDeux.actif || DegresFoot.gardeSaCourbe(regle)) return null
    val p = ddP(); val base = p.getString("sRetour_${pr}_1", null) ?: p.getString("sRepos_${pr}_1", null)
    return if (DribbleDeux.pour(regle, base, regle != null && courbeDuTir(regle) != null)) DribbleDeux.courbe() else null }
internal fun detailDribbleDeux(): String = if (DribbleDeux.actif) "En deux temps : pousse, reviens un peu, repousse" else "Éteint : tes dribbles gardent leur courbe actuelle"
internal fun MainActivity.choisirDribbleDeux() {
    dialogue().setTitle("Stick droit : les dribbles").setSingleChoiceItems(arrayOf("Comme avant", "En deux temps\nLe dribble suivant part sans repasser par le centre"), if (DribbleDeux.actif) 1 else 0) { d, i -> d.dismiss()
        if (jeuTousEnCours) toast("Patiente : un jeu est en train de se régler") else {
            ddP().edit().putBoolean(DribbleDeux.CLE, i == 1).apply(); DribbleDeux.actif = i == 1; main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
            noterJournal("Stick droit", "dribbles", if (i == 1) "en deux temps" else "comme avant", false); toast(if (i == 1) "Dribbles en deux temps" else "Dribbles comme avant"); rebuildKeepScroll() }
    }.setNegativeButton("Fermer", null).show()
}
