package com.vonmi.manetteconfig

import android.content.Context

/**
 * 17.6 : les préréglages des sticks, refaits pour tout ce qui s'est ajouté depuis (hauteur, fermeté, latitude, longitude, amplitude).
 * Ces couches poussaient chaque préréglage vers le même maximum : avec « extrême + », les vifs n'étaient presque plus vifs, et « Mon pouce » de FC 24 était égal à « Tirs et passes ».
 * Le plus doux de chaque jeu sert de repère et ne change pas : il porte toutes les couches. Les autres retrouvent leurs proportions avec lui, à chaque angle ; jamais plus lents qu'avant.
 */
internal object PresetsNeufs {
    /** Jeux où les nouveaux agissent ; vide tant que les choix ne sont pas lus. */
    @Volatile var jeux: Set<String> = emptySet()
    /** Le plus doux de ce stick (fonction pure, testée). */
    fun repere(jeu: String, side: Int): DegresFoot.Prereglage? = DegresFoot.tous(jeu, side).filter { it.demis.size == 4 && !DegresFoot.estPouce(it.id) }.maxByOrNull { it.demis.values.sum() }
    /** [avant] : le préréglage avec ses couches, comme jusqu'ici ; [r] et [rc] : le repère sans et avec ses couches (fonction pure, testée). */
    fun ecarter(avant: Map<Int, Int>, p: Map<Int, Int>, r: Map<Int, Int>, rc: Map<Int, Int>): Map<Int, Int> { if (avant.size != 4 || p.size != 4 || r.size != 4 || rc.size != 4) return avant
        fun v(k: Int) = minOf(avant.getValue(k), Math.round(rc.getValue(k) * p.getValue(k) / r.getValue(k).toFloat()))
        val x = maxOf(12, v(98)); val c = minOf(v(75), x - 3); val b = minOf(v(50), c - 3); return mapOf(25 to maxOf(2, minOf(v(25), b - 3)), 50 to b, 75 to c, 98 to x) }
    fun concerne(jeu: String, side: Int, p: DegresFoot.Prereglage) = jeu in jeux && p.demis.size == 4 && DegresFoot.tous(jeu, side).any { it.id == p.id }
    fun signature(jeu: String?) = if (jeu != null && jeu in jeux) "|pn" else ""
}
private fun MainActivity.pnP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lirePresetsNeufs() { PresetsNeufs.jeux = DegresFoot.JEUX.filterNot { pnP().getBoolean("presetsAnciens_$it", false) }.toSet() }
internal fun detailPresetsNeufs(jeu: String): String = if (jeu in PresetsNeufs.jeux) "Nouveaux : faits pour ta fermeté" else "Anciens"
internal fun MainActivity.choisirPresetsNeufs(jeu: String) {
    dialogue().setTitle("Préréglages des sticks\nPour ce jeu seulement").setSingleChoiceItems(arrayOf("Nouveaux\nles vifs sont de nouveau vifs, le plus doux ne change pas", "Anciens\ncomme avant la 17.6"), if (jeu in PresetsNeufs.jeux) 0 else 1) { d, i -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
        pnP().edit().putBoolean("presetsAnciens_$jeu", i == 1).apply(); lirePresetsNeufs(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal("Sticks", "préréglages", if (i == 0) "nouveaux" else "anciens", false); toast(if (i == 0) "Nouveaux préréglages" else "Anciens préréglages"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
