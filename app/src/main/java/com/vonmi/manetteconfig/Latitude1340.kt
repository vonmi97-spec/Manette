package com.vonmi.manetteconfig

import android.content.Context

/**
 * 13.4 : latitude d'un stick, la course qui reste après son maximum. Plus elle est grande, plus le pouce peut se relâcher sans perdre la vitesse maximale, et plus le maximum arrive tôt ; en échange la fin de la courbe monte plus vite.
 * Mesuré sur 283 min de stick gauche poussé : maximum à 13,5°, 2,97 relâchements par minute et 106 ms pour y arriver ; à 11,5°, 2,06 et 76 ms ; à 14,5°, 3,43 et 130 ms.
 * Dans la courbe seulement : aucune écriture en jeu. Le quart et la moitié ne bougent que s'il n'y a plus la place.
 */
internal object Latitude {
    val NOMS = listOf("petite", "normale", "grande", "très grande", "maximum"); const val NORMALE = 1
    /** Déplacement du maximum, en demi-degrés. */
    val PAS = listOf(2, 0, -2, -4, -6); const val MAX_MIN = 14; const val MAX_MAX = 43
    val niveaux = java.util.concurrent.atomic.AtomicIntegerArray(intArrayOf(NORMALE, NORMALE))
    /** Quart, moitié, trois quarts, maximum en demi-degrés, toujours dans l'ordre (fonction pure, testée). */
    fun adapter(d: Map<Int, Int>, niveau: Int, jeu: String?): Map<Int, Int> { val pas = PAS.getOrElse(niveau) { 0 }; if (pas == 0 || d.size != 4 || jeu == "f1") return d
        val m = d.getValue(98); val x = if (pas > 0) maxOf(m, minOf(MAX_MAX, m + pas)) else minOf(m, maxOf(MAX_MIN, m + pas)); if (x == m) return d
        val c = if (pas > 0) d.getValue(75) else minOf(d.getValue(75), x - 3); val b = minOf(d.getValue(50), c - 3).let { if (pas > 0) d.getValue(50) else it }; val a = if (pas > 0) d.getValue(25) else minOf(d.getValue(25), b - 3)
        return mapOf(25 to a, 50 to b, 75 to c, 98 to x) }
    /** Course qui reste après le maximum, en demi-degrés (fonction pure, testée). */
    fun reste(d: Map<Int, Int>): Int = maxOf(0, (CourseSticks.ANGLE_MAX * 2).toInt() - d.getValue(98))
    fun signature(side: Int) = if (niveaux.get(side) == NORMALE) "" else "|lt${niveaux.get(side)}"
}
private fun MainActivity.laP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireLatitude() { for (s in 0..1) Latitude.niveaux.set(s, laP().getInt("latitude_$s", Latitude.NORMALE).coerceIn(0, Latitude.NOMS.size - 1)) }
internal fun MainActivity.detailLatitude(): String = listOf(0 to "Gauche", 1 to "Droit").joinToString("\n") { (s, n) -> "$n : ${Latitude.NOMS[Latitude.niveaux.get(s)]}" + (degresActif(s)?.demis?.takeIf { it.size == 4 }?.let { ", ${CourseSticks.texteDegres(Latitude.reste(it))} après le maximum" } ?: "") }
internal fun MainActivity.choisirLatitude() { val x = Latitude
    dialogue().setTitle("Latitude des sticks\nLa marge après le maximum").setItems(arrayOf("Stick gauche : ${x.NOMS[x.niveaux.get(0)]}", "Stick droit : ${x.NOMS[x.niveaux.get(1)]}")) { _, s -> niveauLatitude(s) }.setNegativeButton("Fermer", null).show() }
private fun MainActivity.niveauLatitude(s: Int) { val x = Latitude; val jeu = jeuADegres(); val cote = if (s == 0) "gauche" else "droit"
    if (jeu == "f1") { toast("En F1, la direction garde ses degrés"); return }
    val ex = jeu?.let { j -> (degresBrut(j, s)?.takeIf { it.demis.isNotEmpty() } ?: DegresFoot.tous(j, s).firstOrNull { it.demis.isNotEmpty() })?.let { p -> p.nom to Fermete.adapter(HauteurSticks.selonHauteur(p, j, s).demis, Fermete.niveaux[s]) } }
    val aides = if (s == 0) listOf("plus de place pour doser, le maximum arrive plus tard", "comme maintenant", "maximum environ 15 ms plus tôt, 15 % de relâchements en moins", "environ 30 ms plus tôt, 30 % en moins", "environ 40 ms plus tôt, 40 % en moins ; la fin monte très vite")
        else listOf("plus de place pour doser, le maximum arrive plus tard", "comme maintenant", "maximum environ 5 ms plus tôt", "environ 15 ms plus tôt", "environ 20 ms plus tôt ; la fin monte très vite")
    dialogue().setTitle("Stick $cote : latitude" + (ex?.let { "\n${it.first}" } ?: "")).setSingleChoiceItems(x.NOMS.mapIndexed { i, n -> "${n.replaceFirstChar { it.uppercase() }}\n${aides[i]}" + (ex?.let { (_, d) -> val r = x.adapter(d, i, jeu); "\nmaximum à ${CourseSticks.texteDegres(r.getValue(98))}, reste ${CourseSticks.texteDegres(x.reste(r))}" } ?: "") }.toTypedArray(), x.niveaux.get(s)) { d, i -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
        laP().edit().putInt("latitude_$s", i).apply(); x.niveaux.set(s, i); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal("Stick $cote", "latitude", x.NOMS[i], false); toast("Stick $cote, latitude : ${x.NOMS[i]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
