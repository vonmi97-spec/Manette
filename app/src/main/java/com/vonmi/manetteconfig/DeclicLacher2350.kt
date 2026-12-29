package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 23.5 : le deuxième déclic, au lâcher. La demi-course resserrait aussi la coupe du lâcher (lourd, net) : la force ne tombait qu'au milieu, donc plus tard qu'en course entière.
 * Ici, l'aller claque toujours au milieu, mais une fois tenu à fond, la force tombe plus haut, dès que le pouce ou le doigt revient. Aucune écriture de plus : c'est la courbe déjà posée pendant la tenue qui change.
 * Rejoué sur ses gestes tenus, coupe 56-69 : stick gauche FC 24 86 ms au lieu de 116, 2K26 77 au lieu de 106, Horizon 84 au lieu de 110, caméra d'Horizon 47 au lieu de 74.
 * 23.6 : sticks seulement. Un doigt tient une gâchette moins à fond qu'un pouce : au cran 4, 24 appuis de L2 sur 100 et 17 de R2 étaient coupés sans lâcher dans Horizon, 34 pour L2 dans 2K26.
 * En échange, un pouce qui mollit sans lâcher est coupé : 5 à 8 gestes sur 100 au stick gauche, moins de 1 au stick droit. 1 : comme avant. Le tir à part, l'arc tenu, la visée, l'élan et le volant de F1 n'y sont pas.
 */
internal object DeclicLacher { const val AVANT = 0; val niveaux = java.util.concurrent.ConcurrentHashMap<String, Int>()
    val TITRES = listOf("au milieu", "un peu plus tôt", "tôt", "très tôt", "tout de suite")
    val AIDES = listOf("la force tombe au milieu, comme maintenant", "gagne environ 0,01 s", "gagne environ 0,02 s", "gagne environ 0,03 s, garde ton pouce bien au bord", "gagne environ 0,04 s, coupe si ton pouce mollit")
    private val COUPES = listOf(null, 44 to 56, 50 to 62, 56 to 69, 62 to 76)
    fun cle(jeu: String) = "declicLacher_$jeu"
    fun de(jeu: String?) = jeu?.let { niveaux[it] } ?: AVANT
    fun courbe(n: Int, largeur: Float = 1f): List<Pair<Int, Int>>? = COUPES.getOrNull(n)?.let { DeclicsEnsemble.resserrer(it, largeur) }?.let { LacherLourd.coupe(it.first, it.second) }
    /** Seulement les réglages de tenue qui coupent déjà la force (fonction pure, testée). */
    fun stick(side: Int, regle: String?): Boolean = regle != null && DegresFoot.jeuDe(regle) != "f1" && regle != TirAPart.REGLE && !Centrifuge.est(regle) && (CourseSticks.nette(regle) || LacherLourd.courbe(side, regle, 2) != null)
    fun signature(jeu: String?, side: Int) = if (de(jeu) != AVANT && DemiCourse.agit(jeu, side)) "|dl${if (side == 2) ArretAuto.cran(jeu) else de(jeu)}" else "" }
private fun MainActivity.dlP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireDeclicLacher() { val x = DeclicLacher; x.niveaux.clear(); for (g in JEUX_REGLAGE) if (dlP().contains(x.cle(g.id))) x.niveaux[g.id] = dlP().getInt(x.cle(g.id), x.AVANT).coerceIn(0, 4) }
internal fun MainActivity.ligneDeclicLacher(jeu: String): View { val x = DeclicLacher; val n = x.de(jeu)
    return ligne("💨", "Déclic du lâcher : ${n + 1} sur 5, ${x.TITRES[n]}", "Sticks tenus à fond puis relâchés : ${x.AIDES[n]}") { choisirDeclicLacher(jeu) } }
private fun MainActivity.choisirDeclicLacher(jeu: String) { val x = DeclicLacher
    dialogue().setTitle("💨 Déclic du lâcher, sticks").setSingleChoiceItems(Array(5) { "${it + 1} · ${x.TITRES[it]}\n${x.AIDES[it]}" }, x.de(jeu)) { d, n -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }; if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2, puis recommence"); return@setSingleChoiceItems }
        x.niveaux[jeu] = n; oublierArretAuto(jeu, n); dlP().edit().putInt(x.cle(jeu), n).apply(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal("Demi-course", "déclic du lâcher, choisi", "${n + 1} sur 5", false); toast("Déclic du lâcher : ${n + 1}, ${x.TITRES[n]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
