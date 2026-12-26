package com.vonmi.manetteconfig

import android.content.Context

/**
 * 14.8 : altitude d'un stick, la force dès qu'il quitte le centre, avant le quart de la force. Le quart, la moitié, les trois quarts et le maximum gardent leurs degrés
 * (la longitude et la latitude s'en occupent). Basse : départ doux. Haute : la force saute tout de suite, utile si le jeu ignore les petits mouvements ; il reste moins de vitesses lentes.
 * Dans la courbe seulement : aucune écriture en jeu. Les courbes d'or (départ rapide de NBA et FC) et les quarts de cercle gardent la leur.
 */
internal object Altitude {
    val NOMS = listOf("très basse", "basse", "normale", "haute", "très haute"); const val NORMALE = 2
    val niveaux = java.util.concurrent.atomic.AtomicIntegerArray(intArrayOf(NORMALE, NORMALE))
    /**
     * Points à ajouter avant le quart, placé à [quart] % de la course ; [normale] est la force de la courbe à mi-chemin du quart. Basse : 65 ou 35 % de cette force.
     * Haute : 30 ou 60 % du chemin qui reste jusqu'au quart de la force, avec un saut au premier mouvement (fonction pure, testée).
     */
    fun points(quart: Int, niveau: Int, normale: Double): List<Pair<Int, Int>> { val m = quart / 2; if (niveau == NORMALE || niveau !in NOMS.indices || m < 2) return emptyList()
        if (niveau < NORMALE) return listOf(m to Math.round(normale * (if (niveau == 0) 0.35 else 0.65)).toInt())
        val y = Math.round(normale + (25 - normale) * (if (niveau == 3) 0.3 else 0.6)).toInt(); return listOf(1 to maxOf(1, minOf(if (niveau == 3) 6 else 14, y - 1)), m to y) }
    /** Niveau qui agit : la F1 garde le sien (fonction pure, testée). */
    fun pour(side: Int, jeu: String?): Int = if (jeu == null || jeu == "f1") NORMALE else niveaux.get(side)
    fun signature(side: Int) = if (niveaux.get(side) == NORMALE) "" else "|al${niveaux.get(side)}"
}
private fun MainActivity.alP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireAltitude() { for (s in 0..1) Altitude.niveaux.set(s, alP().getInt("altitude_$s", Altitude.NORMALE).coerceIn(0, Altitude.NOMS.size - 1)) }
internal fun detailAltitude(): String = listOf(0 to "Gauche", 1 to "Droit").joinToString("\n") { (s, n) -> "$n : ${Altitude.NOMS[Altitude.niveaux.get(s)]}" }
internal fun MainActivity.choisirAltitude() { val x = Altitude
    dialogue().setTitle("Altitude des sticks\nLa force au départ").setItems(arrayOf("Stick gauche : ${x.NOMS[x.niveaux.get(0)]}", "Stick droit : ${x.NOMS[x.niveaux.get(1)]}")) { _, s -> niveauAltitude(s) }.setNegativeButton("Fermer", null).show() }
private fun MainActivity.niveauAltitude(s: Int) { val x = Altitude; val jeu = jeuADegres(); val cote = if (s == 0) "gauche" else "droit"
    if (jeu == "f1") { toast("En F1, la direction garde ses degrés"); return }
    val ex = jeu?.let { j -> (degresBrut(j, s)?.takeIf { it.demis.isNotEmpty() } ?: DegresFoot.tous(j, s).firstOrNull { it.demis.isNotEmpty() })?.let { p -> HauteurSticks.regler(p, j, s) } }
    val aides = listOf("départ très doux, puis la force monte vite", "départ doux, pour marcher ou viser lentement", "comme maintenant", "part plus franchement, moins de vitesses lentes", "part tout de suite, presque plus de vitesses lentes")
    dialogue().setTitle("Stick $cote : altitude" + (ex?.let { "\n${it.nom}" } ?: "")).setSingleChoiceItems(x.NOMS.mapIndexed { i, n -> "${n.replaceFirstChar { it.uppercase() }}\n${aides[i]}" + (ex?.let { p -> val c = DegresFoot.appliquer(p, 0, i); "\nforce à 2° : ${CurvePoints.atLisse(c, CourseSticks.pourcent(4))} %, à 3° : ${CurvePoints.atLisse(c, CourseSticks.pourcent(6))} %" } ?: "") }.toTypedArray(), x.niveaux.get(s)) { d, i -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
        alP().edit().putInt("altitude_$s", i).apply(); x.niveaux.set(s, i); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal("Stick $cote", "altitude", x.NOMS[i], false); toast("Stick $cote, altitude : ${x.NOMS[i]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
