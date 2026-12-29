package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 23.7 : l'accélération de L2 (sa demande) : toute la force arrive à 40, 30, 22 ou 15 % de la course, avec la forme du déclic 4. Jeu par jeu, en course longue, avec ou sans demi-course.
 * Rejoué sur ses vrais appuis, force à 80 % (moyenne) : Horizon 68 ms au déclic 4, puis 63, 55, 43, 29 ; 2K26 81, puis 75, 61, 41, 25 ; FC 24 72, puis 69, 62, 41, 26. Appuis effleurés qui passent, 2K26 : 2 sur 441, puis 5, 13, 20, 47.
 * R2 n'y est pas : elle remonte toute seule à 30 % de course environ, 1 415 fois dans FC 24 et 2 943 dans 2K26, presque toujours sous 46 %. Plus bas que la moitié, chaque remontée deviendrait un appui. L2 en a presque pas.
 * F1 non plus : le frein se dose.
 */
internal object Acceleration { const val AVANT = 0; val niveaux = java.util.concurrent.ConcurrentHashMap<String, Int>()
    val TITRES = listOf("éteinte", "vive", "très vive", "explosive", "au contact"); val AIDES = listOf("L2 comme maintenant", "toute la force à 40 % de la course", "toute la force à 30 % de la course", "toute la force à 22 % de la course", "toute la force à 15 % : un doigt posé suffit")
    val COURSES = listOf(100, 40, 30, 22, 15)
    fun cle(jeu: String) = "accelL2_$jeu"
    fun possible(jeu: String?) = jeu != null && jeu != "f1"
    fun de(jeu: String?) = if (!possible(jeu)) AVANT else niveaux[jeu!!] ?: AVANT
    /** Onze points, toute la force à la course choisie ; null : éteinte (fonction pure, testée). */
    fun courbe(n: Int): List<Pair<Int, Int>>? { if (n !in 1..4) return null; val c = COURSES[n]; val r = arrayListOf(0 to 0)
        for ((x, y) in listOf(48 to 1, 72 to 5, 84 to 40, 92 to 72, 100 to 100)) r.add(maxOf(Math.round(c * x / 100f), r.last().first + 1) to y)
        val d = r.last().first; for (k in 1..5) r.add(d + (100 - d) * k / 5 to 100); return r }
    fun signature(jeu: String?, side: Int) = if (side == 0 && de(jeu) != AVANT) "|ac${de(jeu)}" else "" }
private fun MainActivity.acP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireAcceleration() { val x = Acceleration; x.niveaux.clear(); for (g in JEUX_REGLAGE) if (acP().contains(x.cle(g.id))) x.niveaux[g.id] = acP().getInt(x.cle(g.id), x.AVANT).coerceIn(0, 4) }
internal fun MainActivity.ligneAcceleration(jeu: String): View { val x = Acceleration; val n = x.de(jeu)
    return ligne("⚡", "Accélération de L2 : ${n + 1} sur 5, ${x.TITRES[n]}", if (!gachetteEstLongue(0)) "⚠ Mets l'interrupteur de L2 au dos sur longue : en course courte, elle ne fait rien" else x.AIDES[n].replaceFirstChar { it.uppercase() }) { choisirAcceleration(jeu) } }
private fun MainActivity.choisirAcceleration(jeu: String) { val x = Acceleration
    dialogue().setTitle("⚡ Accélération de L2").setSingleChoiceItems(Array(5) { "${it + 1} · ${x.TITRES[it]}\n${x.AIDES[it]}" }, x.de(jeu)) { d, n -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }; if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2, puis recommence"); return@setSingleChoiceItems }
        x.niveaux[jeu] = n; acP().edit().putInt(x.cle(jeu), n).apply(); LacherL2.enPlace = false; oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal("L2", "accélération, choisie", "${n + 1} sur 5", false); toast("Accélération de L2 : ${n + 1}, ${x.TITRES[n]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
