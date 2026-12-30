package com.vonmi.manetteconfig

import android.content.Context

/**
 * 9.7 : les repères de l'appli suivent les degrés du préréglage en place (symbiose comprise). Avant, ils étaient fixes : un geste arrivé au maximum pour le jeu
 * pouvait ne pas exister pour l'appli.
 * Geste rapide : 3 points après le maximum du stick droit. Sur ses 3206 gestes brefs de FC 24, 1815 arrivent à 83 % de course et 1985 à 78 %.
 * Stick à fond : seulement pour l'arrêt net et les courbes de retour ; les tirs tenus de 2K26 gardent 95 % (plus tôt, leur courbe baisserait la sortie en plein tir),
 * et le geste immédiat de FC 24 garde son seuil, calculé avec sa courbe.
 * Mi-course : autour de la moitié de force choisie, en course longue seulement.
 */
internal object Reperes {
    const val MARGE_COUP = 3; const val COUP_MIN = 65; const val MARGE_FOND = 4; const val FOND_MIN = 84
    /** Jamais plus tard que le seuil du joueur (fonction pure, testée). */
    fun coup(max: Int?, joueur: Int): Int = if (max == null) joueur else minOf(joueur, maxOf(COUP_MIN, max + MARGE_COUP))
    fun fond(max: Int?, habituel: Float): Float = if (max == null) habituel else minOf(habituel, maxOf(FOND_MIN, max + MARGE_FOND) / 100f)
    /** Bande de mi-course : du milieu entre quart et moitié au milieu entre trois quarts et maximum. */
    fun mi(p: Map<Int, Int>): Pair<Int, Int> = (p.getValue(25) + p.getValue(50)) / 2 to (p.getValue(75) + p.getValue(98)) / 2
}

private val repereCle = arrayOfNulls<String>(2)
internal val repereMax = arrayOfNulls<Int>(2)

/** Stick au centre : le maximum du préréglage en place est relu ; il ne change plus pendant le geste. */
internal fun MainActivity.suiviReperes(s: Int) {
    val regle = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurStick_${scufProfile}_$s", null); val jeu = DegresFoot.jeuDe(regle)
    val cle = "$regle|${jeu?.let { degresJeu(it, s)?.let { p -> "${p.id}${p.demis.values}${baisseDe(p, s)}" } }}|${modePrudent()}${Visee.signature(s)}"
    if (cle == repereCle[s]) return
    if (DegresFoot.gardeSaCourbe(regle)) return   // le repère du préréglage reste celui du geste
    repereCle[s] = cle
    repereMax[s] = if (jeu == null || regle == null || modePrudent()) null else degresPourRegle(jeu, s, regle)?.let { p -> p.demis[98]?.let { CourseSticks.pourcent(it - baisseDe(p, s)) } }
}

/** Seuil du stick à fond : lié au préréglage si ce qui se pose à fond est une courbe de retour. */
internal fun MainActivity.seuilFond(s: Int, habituel: Float): Float =
    if (CourseSticks.nette(getSharedPreferences("etat", Context.MODE_PRIVATE).getString("sFond_${scufProfile}_$s", null))) Reperes.fond(repereMax[s], habituel).let { if (s == 0) AnneauGauche.seuil(it) else it } else habituel   // 26.6

/** Bande de mi-course de cette gâchette, en %, et la marge pour en sortir. */
internal fun MainActivity.bandeMi(s: Int): Triple<Float, Float, Float> {
    val a = if (gachetteEstLongue(s) && !modePrudent()) accordG(jeuADegres(), s) else null
    if (a == null) return Triple(seuilRegle(2) / 100f, seuilRegle(3) / 100f, 0.10f)
    val (bas, haut) = Reperes.mi(Symbiose.enPourcent(a.gachette(s)))
    return Triple(bas / 100f, haut / 100f, 0.05f)
}

internal fun MainActivity.texteReperes(): String {
    val c = Reperes.coup(repereMax[1], tempoCoup(3)); val f = (seuilFond(0, 0.90f) * 100).toInt()
    return "Repères liés aux degrés : geste rapide dès $c % · stick gauche à fond dès $f % · mi-course " + (0..1).joinToString(", ") { s -> bandeMi(s).let { "${if (s == 0) "L2" else "R2"} ${(it.first * 100).toInt()} à ${(it.second * 100).toInt()} %" } }
}
