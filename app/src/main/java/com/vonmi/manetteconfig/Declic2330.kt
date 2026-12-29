package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 23.3 : le déclic, pour améliorer « fermeté + demi-course » (sa trouvaille). La demi-course arrivait plus tôt, mais elle s'arrêtait plus tard et laissait passer plus de rebonds : la force montait trop tôt.
 * Ici, le début reste muet plus longtemps, puis tout arrive d'un coup, toujours au milieu. Rejoué au stick droit dans Horizon (caméra) : pleine force à 60 ms au lieu de 57, arrêt 74 au lieu de 98, rebonds qui passent 6 sur 76 au lieu de 19.
 * En échange, moins de vitesses intermédiaires. Un seul choix par jeu, pour toutes ses demi-courses ; 1 : la demi-course d'avant, inchangée.
 */
internal object Declic { const val AVANT = 0; val niveaux = java.util.concurrent.ConcurrentHashMap<String, Int>()
    val TITRES = listOf("souple", "net", "ferme", "sec", "très sec"); val AIDES = listOf("la demi-course comme maintenant", "un peu plus muet au début", "ferme au début, franc ensuite", "s'arrête bien plus vite, presque plus de rebonds", "tout ou rien, ou presque : on ne dose plus")
    private val FORMES = listOf(null, listOf(0 to 0, 14 to 1, 27 to 12, 36 to 40, 43 to 72, 50 to 100), listOf(0 to 0, 18 to 1, 30 to 8, 38 to 35, 44 to 70, 50 to 100), listOf(0 to 0, 24 to 1, 36 to 5, 42 to 40, 46 to 72, 50 to 100), listOf(0 to 0, 30 to 1, 42 to 3, 46 to 50, 48 to 78, 50 to 100))
    fun cle(jeu: String) = "declic_$jeu"
    fun de(jeu: String?) = jeu?.let { niveaux[it] } ?: AVANT
    /** Onze points, toute la force au milieu ; null : la demi-course d'avant (fonction pure, testée). */
    fun courbe(n: Int): List<Pair<Int, Int>>? = FORMES.getOrNull(n)?.let { f -> f + (1..5).map { DemiCourse.MILIEU + 10 * it to 100 } }
    fun signature(jeu: String?, side: Int) = if (de(jeu) != AVANT && DemiCourse.agit(jeu, side)) "|cl${de(jeu)}" else "" }
private fun MainActivity.dkP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireDeclic() { val x = Declic; x.niveaux.clear(); for (g in JEUX_REGLAGE) if (dkP().contains(x.cle(g.id))) x.niveaux[g.id] = dkP().getInt(x.cle(g.id), x.AVANT).coerceIn(0, 4) }
internal fun MainActivity.ligneDeclic(jeu: String): View { val x = Declic; val n = x.de(jeu); val sur = (0..3).filter { DemiCourse.agit(jeu, it) }
    return ligne("💥", "Déclic : ${n + 1} sur 5, ${x.TITRES[n]}", if (sur.isEmpty()) "Allume d'abord une demi-course, dans Mes vitesses" else x.AIDES[n].replaceFirstChar { it.uppercase() } + "\nSur : " + sur.joinToString(", ") { DemiCourse.NOMS[it] }) { if (sur.isEmpty()) toast("Allume d'abord une demi-course, dans Mes vitesses") else choisirDeclic(jeu) } }
private fun MainActivity.choisirDeclic(jeu: String) { val x = Declic
    dialogue().setTitle("💥 Déclic de la demi-course").setSingleChoiceItems(Array(5) { "${it + 1} · ${x.TITRES[it]}\n${x.AIDES[it]}" }, x.de(jeu)) { d, n -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }; if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2, puis recommence"); return@setSingleChoiceItems }
        x.niveaux[jeu] = n; dkP().edit().putInt(x.cle(jeu), n).apply(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal("Demi-course", "déclic, choisi", "${n + 1} sur 5", false); toast("Déclic : ${n + 1}, ${x.TITRES[n]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
