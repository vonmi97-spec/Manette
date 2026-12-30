package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 23.4 : NBA 2K26, une vitesse pour le tir (sa demande). Il tient le stick droit en bas, puis le lâche : ce qui compte, c'est l'instant où le jeu voit le lâcher.
 * Sept endroits où la force tombe, du bord vers le centre. Rejoué sur ses 229 tirs : lâcher vu 15, 17, 30, 33, 45, 50 et 65 ms après le départ du pouce ; un tir coupé par erreur en tenant : 4 sur 229 au plus, comme aujourd'hui (3).
 * La 3 est exactement son lâcher « très lourd ». Rien ne tire à sa place : le moment reste celui de son pouce, seulement plus tôt ou plus tard, toujours pareil.
 */
internal object VitesseTir { const val CLE = "vitesseTir2340"; @Volatile var niveau: Int? = null
    private val COUPES = listOf(84 to 93, 76 to 87, 68 to 80, 56 to 69, 44 to 57, 31 to 44, 18 to 31); val MS = listOf(15, 17, 30, 33, 45, 50, 65)
    val TITRES = listOf("la plus rapide", "très rapide", "rapide", "normale", "douce", "très douce", "la plus lente")
    fun courbe(n: Int? = niveau): List<Pair<Int, Int>>? = n?.let { if (it in 0..6) coupe(it) else null }?.let { LacherLourd.coupe(it.first, it.second) }
    fun coupe(n: Int): Pair<Int, Int> = COUPES[n.coerceIn(0, 6)].let { (a, b) -> val r = MonTir.recul; if (r == 0) a to b else maxOf(8, a - r) to maxOf(20, b - r) }   // 26.8
    fun milieux(): List<Float> = List(7) { coupe(it).let { (a, b) -> (a + b) / 200f } }
    /** La vitesse en place : la sienne, ou celle du lâcher très lourd ; null : un autre réglage de tir (fonction pure, testée). */
    fun enPlace(choisie: Int?, lourd: Int): Int? = choisie ?: if (lourd == 2) 2 else null
    fun signature() = niveau?.let { "|tv$it" + (if (MonTir.recul > 0) "r${MonTir.recul}" else "") } ?: "" }
private fun MainActivity.viP2340() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireVitesseTir() { VitesseTir.niveau = viP2340().getInt(VitesseTir.CLE, -1).takeIf { it in 0..6 } }
internal fun titreVitesseTir(): String = VitesseTir.enPlace(VitesseTir.niveau, LacherLourd.nba).let { if (it == null) "réglage d'avant" else "${it + 1} sur 7" }
internal fun MainActivity.ligneVitesseTir(): View = ligne("🏀", "Vitesse du tir : ${titreVitesseTir()}", "Stick tenu vers le bas, puis lâché. 1 : le tir part le plus tôt, 7 : le plus tard") { choisirVitesseTir() }
internal fun MainActivity.choisirVitesseTir() { val x = VitesseTir
    dialogue().setTitle("🏀 Vitesse du tir").setSingleChoiceItems((List(7) { "${it + 1} · ${x.TITRES[it]}\n" + (MonTir.mesure(MonTir.tirs, it)?.let { (m, e) -> "tes tirs : ${MonTir.secondes(m)}, à ${MonTir.secondes(e)} près" } ?: "le jeu voit ton lâcher après 0,0${x.MS[it]} s") + (if (it == 2) ", comme le lâcher très lourd" else "") } + "Réglage d'avant\ntir à part ${TirAPart.NOMS[TirAPart.niveau]}, lâcher ${LacherLourd.NOMS[LacherLourd.nba]}").toTypedArray(), x.niveau ?: 7) { d, i -> d.dismiss(); poserVitesseTir(i) }.setNegativeButton("Fermer", null).show() }
internal fun MainActivity.poserVitesseTir(i: Int) { val x = VitesseTir
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }; if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2, puis recommence"); return }
        val e = viP2340().edit(); if (i == 7) e.remove(x.CLE) else { e.putInt(x.CLE, i); if (TirAPart.niveau == TirAPart.ETEINT) e.putInt("tirAPart", TirAPart.NORMAL) }; e.apply(); lireTirAPart()
        oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L); val dit = if (i == 7) "réglage d'avant" else "${i + 1} sur 7"
        noterJournal("Stick droit", "vitesse du tir, choisie", dit, false); toast("Tir : $dit"); rebuildKeepScroll() }
