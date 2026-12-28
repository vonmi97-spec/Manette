package com.vonmi.manetteconfig

import android.content.Context

/**
 * 17.5 : amplitude de L2 et de R2 : la distance entre le premier effet et le maximum. La courbe garde sa forme (fermeté, deux étages) ; elle est seulement étirée ou resserrée sur cette distance.
 * Le début ne bouge pas : l'anti-rebond décide de lui. Le maximum ne dépasse jamais 88 % : R2 enfoncée à fond n'envoie que 244 sur 255.
 * Les sticks ont la leur ([AmplitudeS]). F1, la course courte et le lâcher net ne changent pas.
 */
internal object Amplitude {
    val NOMS = listOf("comme maintenant", "courte", "moyenne", "grande", "extrême"); private val PARTS = listOf(0.0, 0.4, 0.6, 0.8, 1.0); const val BUTEE = 88
    val niveaux = IntArray(2)
    /** Fin de la distance, en % de course, pour un premier effet à [debut] (fonction pure, testée). */
    fun fin(debut: Int, niveau: Int): Int = Math.round(debut + (BUTEE - debut) * PARTS.getOrElse(niveau) { 0.0 }).toInt()
    /** (fonction pure, testée) */
    fun etirer(p: List<Pair<Int, Int>>, niveau: Int): List<Pair<Int, Int>> { if (niveau !in 1..4 || p.size != 11) return p
        val debut = p.last { it.second == 0 }.first; val max = Math.round(AnglesSticks.position(p, 100)); if (max - debut < 6) return p   // tout ou rien : intact
        val f = fin(debut, niveau); val m = java.util.TreeMap<Int, Int>(); m[0] = 0; m[debut] = 0
        for ((x, y) in p) if (x > debut && x < max) { val nx = Math.round(debut + (x - debut) * (f - debut) / (max - debut).toFloat()); if (nx in debut + 1 until f && m.size < 9) m[nx] = y }
        m[f] = 100; m[100] = 100
        while (m.size < 11) { val (a, b) = m.entries.map { it.key to it.value }.zipWithNext().maxByOrNull { (a, b) -> b.first - a.first } ?: return p; if (b.first - a.first < 2) return p
            m[(a.first + b.first) / 2] = Math.round((a.second + b.second) / 2f) }
        return CurvePoints.clean(m.entries.map { it.key to it.value }) ?: p }
    fun agit(side: Int, jeu: String?) = niveaux[side] > 0 && jeu != null && jeu != "f1"
    fun signature(side: Int, jeu: String?) = if (agit(side, jeu)) "|am${niveaux[side]}" else ""
    /** Où arrive vraiment le maximum quand les étages ou l'amplitude agissent ; null : comme avant. Le lâcher net attend ce point (fonction pure, testée). */
    fun maximum(side: Int, jeu: String?): Int? { val pied = DeuxEtages.pied(side, jeu)
        return if (agit(side, jeu)) fin(pied, niveaux[side]) else if (DeuxEtages.agit(side, jeu)) DeuxEtages.plein(side, pied, FermeteG.niveaux[side]) else null }
}
/**
 * 17.5 : amplitude des sticks, la dernière couche : quart, moitié, trois quarts et maximum gardent leurs proportions (fermeté, latitude, longitude), seule leur distance change.
 * Mesuré sur ses parties, temps pour arriver au maximum à 14, 17, 19,5 et 21,5° : stick gauche de 2K26 146, 193, 255 et 345 ms ; stick droit 61, 77, 90 et 105 ms.
 */
internal object AmplitudeS {
    /** Où arrive le maximum, en demi-degrés. */
    val FINS = listOf(0, 28, 34, 39, 43); val niveaux = java.util.concurrent.atomic.AtomicIntegerArray(2)
    /** Quart, moitié, trois quarts, maximum en demi-degrés, toujours dans l'ordre (fonction pure, testée). */
    fun adapter(d: Map<Int, Int>, niveau: Int, jeu: String?): Map<Int, Int> { val f = FINS.getOrElse(niveau) { 0 }; if (f == 0 || d.size != 4 || jeu == "f1") return d
        val k = f / d.getValue(98).toFloat(); val c = minOf(Math.round(d.getValue(75) * k), f - 3); val b = minOf(Math.round(d.getValue(50) * k), c - 3); val a = maxOf(2, minOf(Math.round(d.getValue(25) * k), b - 3)); return mapOf(25 to a, 50 to b, 75 to c, 98 to f) }
    fun signature(side: Int) = if (niveaux.get(side) == 0) "" else "|as${niveaux.get(side)}"
}
internal fun detailAmplitudeS(): String = "Gauche : ${Amplitude.NOMS[AmplitudeS.niveaux.get(0)]}\nDroit : ${Amplitude.NOMS[AmplitudeS.niveaux.get(1)]}"
internal fun MainActivity.choisirAmplitudeS() { val x = AmplitudeS
    dialogue().setTitle("Amplitude des sticks\nLa distance jusqu'au maximum").setItems(arrayOf("Stick gauche : ${Amplitude.NOMS[x.niveaux.get(0)]}", "Stick droit : ${Amplitude.NOMS[x.niveaux.get(1)]}")) { _, s -> niveauAmplitudeS(s) }.setNegativeButton("Fermer", null).show() }
private fun MainActivity.niveauAmplitudeS(s: Int) { val x = AmplitudeS; val cote = if (s == 0) "gauche" else "droit"
    if (jeuADegres() == "f1") { toast("En F1, la direction garde ses degrés"); return }
    val temps = if (s == 0) listOf(146, 193, 255, 345) else listOf(61, 77, 90, 105)
    val aides = listOf("le réglage actuel", "le plus rapide, le moins facile à doser", "un peu plus de place", "facile à doser", "presque jusqu'à la butée")
    dialogue().setTitle("Stick $cote : amplitude").setSingleChoiceItems(Amplitude.NOMS.mapIndexed { i, n -> "${n.replaceFirstChar { it.uppercase() }}\n${aides[i]}" + (if (i == 0) "" else "\nmaximum à ${CourseSticks.texteDegres(x.FINS[i])}, atteint en ${temps[i - 1]} ms environ dans 2K26") }.toTypedArray(), x.niveaux.get(s)) { d, i -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
        amP().edit().putInt("amplitudeStick_$s", i).apply(); x.niveaux.set(s, i); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal("Stick $cote", "amplitude", Amplitude.NOMS[i], false); toast("Stick $cote, amplitude : ${Amplitude.NOMS[i]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
private fun MainActivity.amP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireAmplitude() { for (s in 0..1) Amplitude.niveaux[s] = amP().getInt("amplitude_$s", 0).coerceIn(0, 4)
    for (s in 0..1) AmplitudeS.niveaux.set(s, amP().getInt("amplitudeStick_$s", 0).coerceIn(0, 4)) }
internal fun detailAmplitude(): String = "L2 : ${Amplitude.NOMS[Amplitude.niveaux[0]]} · R2 : ${Amplitude.NOMS[Amplitude.niveaux[1]]}"
internal fun MainActivity.choisirAmplitude() {
    dialogue().setTitle("Amplitude\nLa distance entre le premier effet et le maximum").setItems(Array(2) { s -> "${if (s == 0) "L2" else "R2"} : ${Amplitude.NOMS[Amplitude.niveaux[s]]}" }) { _, s -> choisirAmplitude(s) }.setNegativeButton("Fermer", null).show() }
private fun MainActivity.choisirAmplitude(s: Int) { val x = Amplitude; val nom = if (s == 0) "L2" else "R2"; val d = DeuxEtages.pied(s, jeuADegres()); fun deg(v: Int) = CourseSticks.texteDegres(Math.round(v / 2.5f))
    val aides = listOf("le réglage actuel", "le plus rapide, le moins facile à doser", "un peu plus de place", "facile à doser, appuie plus loin", "toute la course : il faut presque aller au bout")
    dialogue().setTitle("$nom : amplitude\n" + (if (gachetteEstLongue(s)) "Commence à environ ${deg(d)}" else "Agit en course longue")).setSingleChoiceItems(x.NOMS.mapIndexed { i, n -> "${n.replaceFirstChar { it.uppercase() }}\n${aides[i]}" + (if (i == 0) "" else "\ndistance ${deg(x.fin(d, i) - d)}, maximum à ${deg(x.fin(d, i))}") }.toTypedArray(), x.niveaux[s]) { dlg, i -> dlg.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
        amP().edit().putInt("amplitude_$s", i).apply(); x.niveaux[s] = i; main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal(nom, "amplitude", x.NOMS[i], false); toast("$nom, amplitude : ${x.NOMS[i]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
