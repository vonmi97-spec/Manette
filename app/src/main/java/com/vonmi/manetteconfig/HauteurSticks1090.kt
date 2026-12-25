package com.vonmi.manetteconfig

import android.content.Context

/**
 * 10.9 : les degrés des sticks aussi en millimètres : le chemin du haut du stick, d'après sa hauteur (16, 19, 20 ou 22 mm, données par le joueur). Affichage seulement : rien n'est écrit dans la manette.
 * Approximatif : le stick pivote un peu sous la coque, donc le vrai chemin est un peu plus long.
 */
internal object HauteurSticks {
    val CHOIX = listOf(16, 19, 20, 22)
    /** Hauteur du stick gauche et du droit, 0 : pas choisie. */
    @Volatile var gauche = 0; @Volatile var droit = 0
    fun de(side: Int) = if (side == 0) gauche else droit
    /** Chemin du haut du stick pour cet angle (fonction pure, testée). */
    fun chemin(hauteur: Int, degres: Float): Double = hauteur * Math.sin(Math.toRadians(degres.toDouble()))
    fun texte(hauteur: Int, degres: Float): String = java.lang.String.format(java.util.Locale.FRANCE, "%.1f", chemin(hauteur, degres)).removeSuffix(",0") + " mm"
    /** « , 2,4 mm » après un angle, vide sans hauteur. */
    fun apres(side: Int, demi: Int): String = if (de(side) == 0 || demi <= 0) "" else ", ${texte(de(side), demi / 2f)}"
}
internal fun MainActivity.lireHauteurs() { val p = getSharedPreferences("etat", Context.MODE_PRIVATE); fun h(s: Int): Int { val v = p.getInt("hauteurStick_$s", 0); return if (v in HauteurSticks.CHOIX) v else 0 }
    HauteurSticks.gauche = h(0); HauteurSticks.droit = h(1) }
internal fun detailHauteurs(): String = HauteurSticks.let { if (it.gauche == 0 && it.droit == 0) "Choisis-les : tes degrés s'affichent aussi en millimètres" else listOf("gauche" to it.gauche, "droit" to it.droit).joinToString(" · ") { (n, h) -> "$n " + if (h == 0) "à choisir" else "$h mm" } }
internal fun MainActivity.choisirHauteurs(side: Int = 0) { val l = HauteurSticks.CHOIX
    dialogue().setTitle("Stick ${if (side == 0) "gauche" else "droit"} : sa hauteur").setSingleChoiceItems(l.map { "$it mm" }.toTypedArray(), l.indexOf(HauteurSticks.de(side))) { d, i -> d.dismiss()
        getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putInt("hauteurStick_$side", l[i]).apply(); lireHauteurs(); rebuildKeepScroll(); if (side == 0) choisirHauteurs(1) }
        .setNegativeButton("Fermer", null).show() }
