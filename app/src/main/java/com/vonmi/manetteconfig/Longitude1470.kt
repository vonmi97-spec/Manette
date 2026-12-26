package com.vonmi.manetteconfig

import android.content.Context

/**
 * 14.7 : longitude d'un stick, la partie de la course où l'on dose, entre le premier mouvement et le maximum. Le maximum ne bouge jamais (c'est la latitude).
 * Courte : le quart et la moitié arrivent plus tôt, la fin est moins raide. Longue : ils arrivent plus tard, s'il reste de la place avant le maximum.
 * Simulé sur ses parties avec ses réglages, stick gauche : moitié de la force 16 à 25 ms plus tôt en « courte », passage le plus raide de 9,1 à 6 % de force par demi-degré (6,8 en NBA). Dans la courbe seulement : aucune écriture en jeu.
 */
internal object Longitude {
    val NOMS = listOf("très courte", "courte", "normale", "longue", "très longue"); const val NORMALE = 2; const val QUART_MIN = 4
    val niveaux = java.util.concurrent.atomic.AtomicIntegerArray(intArrayOf(NORMALE, NORMALE))
    private fun arrondi(v: Double) = Math.round(v).toInt()
    /** Quart, moitié, trois quarts, maximum en demi-degrés, toujours dans l'ordre ; le maximum reste le même (fonction pure, testée). */
    fun adapter(d: Map<Int, Int>, niveau: Int, jeu: String?): Map<Int, Int> { if (niveau == NORMALE || niveau !in NOMS.indices || d.size != 4 || jeu == "f1") return d
        val q = d.getValue(25); val m = d.getValue(50); val t = d.getValue(75); val x = d.getValue(98)
        if (niveau < NORMALE) { val f = if (niveau == 0) 0.70 else 0.85
            val a = minOf(q, maxOf(QUART_MIN, arrondi(q * f))); val b = minOf(m, maxOf(a + 3, arrondi(m * f))); val c = minOf(t, maxOf(b + 3, arrondi(t * (1 + f) / 2))); return mapOf(25 to a, 50 to b, 75 to c, 98 to x) }
        val f = if (niveau == 3) 0.25 else 0.5; fun vers(v: Int, limite: Int): Int { return if (v >= limite) v else arrondi(v + (limite - v) * f) }
        val c = vers(t, x - 3); val b = maxOf(m, minOf(vers(m, x - 6), c - 3)); val a = maxOf(q, minOf(vers(q, x - 9), b - 3)); return mapOf(25 to a, 50 to b, 75 to c, 98 to x) }
    fun signature(side: Int) = if (niveaux.get(side) == NORMALE) "" else "|lg${niveaux.get(side)}"
}
private fun MainActivity.lgP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireLongitude() { for (s in 0..1) Longitude.niveaux.set(s, lgP().getInt("longitude_$s", Longitude.NORMALE).coerceIn(0, Longitude.NOMS.size - 1)) }
internal fun MainActivity.detailLongitude(): String = listOf(0 to "Gauche", 1 to "Droit").joinToString("\n") { (s, n) -> "$n : ${Longitude.NOMS[Longitude.niveaux.get(s)]}" + (degresActif(s)?.demis?.takeIf { it.size == 4 }?.let { ", moitié de la force à ${CourseSticks.texteDegres(it.getValue(50))}" } ?: "") }
internal fun MainActivity.choisirLongitude() { val x = Longitude
    dialogue().setTitle("Longitude des sticks\nLa place pour doser avant le maximum").setItems(arrayOf("Stick gauche : ${x.NOMS[x.niveaux.get(0)]}", "Stick droit : ${x.NOMS[x.niveaux.get(1)]}")) { _, s -> niveauLongitude(s) }.setNegativeButton("Fermer", null).show() }
private fun MainActivity.niveauLongitude(s: Int) { val x = Longitude; val jeu = jeuADegres(); val cote = if (s == 0) "gauche" else "droit"
    if (jeu == "f1") { toast("En F1, la direction garde ses degrés"); return }
    val ex = jeu?.let { j -> (degresBrut(j, s)?.takeIf { it.demis.isNotEmpty() } ?: DegresFoot.tous(j, s).firstOrNull { it.demis.isNotEmpty() })?.let { p -> p.nom to Latitude.adapter(Fermete.adapter(HauteurSticks.selonHauteur(p, j, s).demis, Fermete.niveaux[s]), Latitude.niveaux.get(s), j) } }
    val aides = listOf("la force arrive très tôt, moins de finesse au début", "la force arrive plus tôt, la fin est moins raide", "comme maintenant", "plus fin au début, la fin monte plus vite", "le plus fin au début, la fin monte très vite")
    dialogue().setTitle("Stick $cote : longitude" + (ex?.let { "\n${it.first}" } ?: "")).setSingleChoiceItems(x.NOMS.mapIndexed { i, n -> "${n.replaceFirstChar { it.uppercase() }}\n${aides[i]}" + (ex?.let { (_, d) -> val r = x.adapter(d, i, jeu)
        "\n" + r.values.joinToString(" · ") { CourseSticks.texteDegres(it) } + (if (i > x.NORMALE && r.getValue(50) == d.getValue(50)) "\npresque pas de place : baisse la latitude pour la sentir" else "") } ?: "") }.toTypedArray(), x.niveaux.get(s)) { d, i -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
        lgP().edit().putInt("longitude_$s", i).apply(); x.niveaux.set(s, i); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal("Stick $cote", "longitude", x.NOMS[i], false); toast("Stick $cote, longitude : ${x.NOMS[i]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
