package com.vonmi.manetteconfig

import android.content.Context

/**
 * 10.9 : les degrés des sticks aussi en millimètres : le chemin du haut du stick, d'après sa hauteur (16, 19, 20 ou 22 mm, données par le joueur). Affichage seulement : rien n'est écrit dans la manette.
 * 11.0 : un préréglage par hauteur, au choix du joueur. Les degrés de tous ses préréglages partent de sa hauteur d'habitude et s'adaptent à celle qu'il monte : degrés gardés, même chemin du pouce, ou entre les deux.
 * Approximatif : le stick pivote un peu sous la coque, donc le vrai chemin est un peu plus long.
 */
internal object HauteurSticks {
    val CHOIX = listOf(16, 19, 20, 22)
    /** Hauteur du stick gauche et du droit, 0 : pas choisie. */
    @Volatile var gauche = 0; @Volatile var droit = 0
    fun de(side: Int) = if (side == 0) gauche else droit
    /** Hauteur avec laquelle les degrés ont été faits, et façon de les adapter, par stick. */
    val habitude = IntArray(2); val mode = IntArray(2)
    /** « Mon pouce » accepté sur ce téléphone : la hauteur montée à ce moment-là, par jeu. */
    val pouce = java.util.concurrent.ConcurrentHashMap<String, Int>()
    const val DEGRES = 0; const val MILIEU = 1; const val GESTE = 2
    private const val FIN = 21.5
    private fun sin(d: Double) = Math.sin(Math.toRadians(d))
    /** Part du chemin gardée. Un stick plus court ne peut pas demander plus que sa course ([max] en demi-degrés). */
    private fun facteur(avant: Int, monte: Int, mode: Int, max: Int): Double { if (avant <= 0 || monte <= 0 || mode == DEGRES) return 1.0; val r = avant.toDouble() / monte; val f = if (mode == GESTE) r else (1 + r) / 2
        return if (f <= 1.0) f else maxOf(1.0, minOf(f, sin(FIN) / sin(max / 2.0))) }
    private fun un(demi: Int, f: Double) = Math.round(Math.toDegrees(Math.asin(minOf(1.0, sin(demi / 2.0) * f))) * 2).toInt()
    /** Quart, moitié, trois quarts, maximum pour la hauteur montée, toujours dans l'ordre et séparés d'au moins 1° (fonction pure, testée). */
    fun adapter(d: Map<Int, Int>, avant: Int, monte: Int, mode: Int): Map<Int, Int> { if (d.size != 4 || avant == monte) return d; val f = facteur(avant, monte, mode, d.getValue(98)); if (f == 1.0) return d
        val cles = listOf(25, 50, 75, 98); val v = cles.map { un(d.getValue(it), f) }.toMutableList()
        for (i in 2 downTo 0) v[i] = minOf(v[i], v[i + 1] - 2); v[0] = maxOf(v[0], 3); for (i in 1..3) v[i] = maxOf(v[i], v[i - 1] + 2)
        return cles.zip(v).toMap() }
    /** L'angle de retour de l'arrêt net suit le maximum : sinon il couperait la force d'un stick poussé à fond (fonction pure, testée). */
    fun adapterRetour(demi: Int, avant: Int, monte: Int, mode: Int): Int = if (demi <= 0 || avant == monte) demi else un(demi, minOf(1.0, facteur(avant, monte, mode, 42)))
    fun retour(side: Int, demi: Int) = adapterRetour(demi, habitude[side], de(side), mode[side])
    fun regler(p: DegresFoot.Prereglage, jeu: String, side: Int): DegresFoot.Prereglage { val avant = (if (side == 0 && p.id == "pouce" && MonPouce.sticks[jeu] != null) pouce[jeu] else null) ?: habitude[side]
        val d = adapter(p.demis, avant, de(side), mode[side]); return if (d === p.demis || d == p.demis) p else DegresFoot.Prereglage(p.id, p.nom, p.aide, d) }
    fun nomMode(h: Int, avant: Int, mode: Int): String = if (h == avant) "ta hauteur d'habitude" else when (mode) { DEGRES -> if (h > avant) "plus précis (mêmes degrés)" else "plus rapide (mêmes degrés)"; MILIEU -> "entre les deux"; else -> "même geste du pouce" }
    /** Tous les préréglages de hauteur : la hauteur et la façon (fonction pure, testée). */
    fun liste(avant: Int): List<Pair<Int, Int>> = CHOIX.flatMap { h -> if (h == avant) listOf(h to DEGRES) else listOf(h to DEGRES, h to MILIEU, h to GESTE) }
    /** Chemin du haut du stick pour cet angle (fonction pure, testée). */
    fun chemin(hauteur: Int, degres: Float): Double = hauteur * Math.sin(Math.toRadians(degres.toDouble()))
    fun texte(hauteur: Int, degres: Float): String = java.lang.String.format(java.util.Locale.FRANCE, "%.1f", chemin(hauteur, degres)).removeSuffix(",0") + " mm"
    /** « , 2,4 mm » après un angle, vide sans hauteur. */
    fun apres(side: Int, demi: Int): String = if (de(side) == 0 || demi <= 0) "" else ", ${texte(de(side), demi / 2f)}"
}
private fun MainActivity.haP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireHauteurs() { val p = haP(); val x = HauteurSticks
    fun h(cle: String): Int { val v = p.getInt(cle, 0); return if (v in x.CHOIX) v else 0 }
    x.gauche = h("hauteurStick_0"); x.droit = h("hauteurStick_1")
    for (s in 0..1) { x.habitude[s] = h("hauteurHabitude_$s").let { if (it > 0) it else x.de(s) }; x.mode[s] = p.getInt("hauteurMode_$s", x.DEGRES).coerceIn(0, 2) }
    x.pouce.clear(); for (j in DegresFoot.JEUX) h("pouceMoiH_$j").let { if (it > 0) x.pouce[j] = it } }
private fun nomCote(side: Int) = if (side == 0) "gauche" else "droit"
private fun detailCote(side: Int) = HauteurSticks.let { x -> "${nomCote(side)} ${x.de(side)} mm" + (if (x.de(side) == x.habitude[side]) "" else ", " + x.nomMode(x.de(side), x.habitude[side], x.mode[side])) }
internal fun detailHauteurs(): String = HauteurSticks.let { if (it.gauche == 0 || it.droit == 0) "Choisis-les : un préréglage pour chaque hauteur, et tes degrés en millimètres" else "${detailCote(0)} · ${detailCote(1)}" }

/** La première fois, les hauteurs d'aujourd'hui ; ensuite, un préréglage par hauteur. */
internal fun MainActivity.choisirHauteurs() { val x = HauteurSticks
    if (x.gauche == 0) { choisirHabitude(0); return }; if (x.droit == 0) { choisirHabitude(1); return }
    dialogue().setTitle("Hauteur des sticks").setItems(arrayOf("Stick ${detailCote(0)}", "Stick ${detailCote(1)}", "Corriger ma hauteur d'habitude (gauche ${x.habitude[0]} mm, droit ${x.habitude[1]} mm)")) { _, i -> if (i < 2) choisirPreHauteur(i) else choisirHabitude(0, true) }.setNegativeButton("Fermer", null).show() }

/** Hauteur avec laquelle il joue depuis toujours : les degrés actuels lui correspondent. */
private fun MainActivity.choisirHabitude(side: Int, corriger: Boolean = false) { val x = HauteurSticks; val l = x.CHOIX
    dialogue().setTitle("Stick ${nomCote(side)} : avec quelle hauteur joues-tu d'habitude ?").setSingleChoiceItems(l.map { "$it mm" }.toTypedArray(), l.indexOf(x.habitude[side])) { d, i -> d.dismiss()
        val e = haP().edit().putInt("hauteurHabitude_$side", l[i]); if (x.de(side) == 0 || x.de(side) == x.habitude[side]) e.putInt("hauteurStick_$side", l[i]).putInt("hauteurMode_$side", x.DEGRES); e.apply()
        lireHauteurs(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L); rebuildKeepScroll(); if (side == 0 && (corriger || x.droit == 0)) choisirHabitude(1) }.setNegativeButton("Fermer", null).show() }

private fun MainActivity.choisirPreHauteur(side: Int) { val x = HauteurSticks; val avant = x.habitude[side]; val l = x.liste(avant); val jeu = jeuADegres()
    val ex = jeu?.let { j -> degresBrut(j, side)?.takeIf { it.demis.isNotEmpty() } ?: DegresFoot.tous(j, side).firstOrNull { it.demis.isNotEmpty() } }
    dialogue().setTitle("Stick ${nomCote(side)}" + (ex?.let { " · ${it.nom}" } ?: "")).setSingleChoiceItems(l.map { (h, m) -> "$h mm · ${x.nomMode(h, avant, m)}" + (ex?.let { p -> "\n" + x.adapter(p.demis, avant, h, m).values.joinToString(" · ") { CourseSticks.texteDegres(it) } } ?: "") }.toTypedArray(), l.indexOf(x.de(side) to (if (x.de(side) == avant) x.DEGRES else x.mode[side]))) { d, i -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
        val (h, m) = l[i]; val change = h != x.de(side); haP().edit().putInt("hauteurHabitude_$side", avant).putInt("hauteurStick_$side", h).putInt("hauteurMode_$side", m).apply(); lireHauteurs()
        if (change && side == 0) oublierMesuresPouce()   // les mesures de « Mon pouce » venaient de l'autre hauteur
        main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal("Stick ${nomCote(side)}", "préréglage de hauteur", "$h mm, ${x.nomMode(h, avant, m)} (habitude : $avant mm)", false); toast("Stick ${nomCote(side)} : $h mm, ${x.nomMode(h, avant, m)}"); rebuildKeepScroll() }
        .setNegativeButton("Fermer", null).show() }
