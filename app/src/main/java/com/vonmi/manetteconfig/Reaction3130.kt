package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 31.3 : « qu'est-ce qu'on peut ajouter à la manette qu'une souris fait », puis « pour tous ». Une souris réagit au moindre mouvement ; beaucoup de jeux ignorent le tout début du stick.
 * La courbe saute ce début. Calculé sur ses visées d'Horizon, courbe « Souris » : si le jeu ignore 5, 10 ou 15 %, la caméra attend 31, 56 ou 74 ms ; la vraie valeur des jeux n'est pas connue.
 * Le saut se fait à 6 % de course et pas à 1 : au repos, ses sticks dépassent 1 % jusqu'à 26 % du temps, et 6 % moins de 1 % du temps ; après un lâcher, 1 % est encore dépassé 302 ms, 6 % 15 ms (stick droit).
 * Stick par stick et jeu par jeu, éteint au départ. Cyberpunk garde son réglage d'avant (15 % dès 1 %) tant qu'il ne choisit rien ici. Aucune écriture en jouant.
 */
internal object Reaction { const val DEPART = 6; val NOMS = listOf("Éteinte", "Légère", "Moyenne", "Forte"); val ZONES = listOf(0, 5, 10, 15)
    fun cle(jeu: String, side: Int) = "reaction3130_${jeu}_$side"
    /** Le stick droit de la F1 passe les rapports : pas lui. */
    fun sticks(jeu: String) = (0..1).filter { zoneJeuPossible(jeu, it) }
    /** Rien avant 6 % de course, [zone] à 6 %, puis la même courbe ramenée entre [zone] et 100 (fonction pure, testée). */
    fun sauter(p: List<Pair<Int, Int>>, zone: Int): List<Pair<Int, Int>> { if (zone <= 0 || p.size != 11 || p.first().first != 0 || p.last().first != 100) return p
        fun y(x: Int) = if (x < DEPART) 0.0 else NeutreJeu.sortie(p, zone, x.toDouble())
        val xs = (p.map { it.first }.filter { it == 0 || it > DEPART } + listOf(DEPART - 1, DEPART)).distinct().sorted().toMutableList()
        while (xs.size > 11) { val i = (1 until xs.size - 1).filter { xs[it] > DEPART }.minByOrNull { k -> Math.abs(y(xs[k]) - (y(xs[k - 1]) + (y(xs[k + 1]) - y(xs[k - 1])) * (xs[k] - xs[k - 1]) / (xs[k + 1] - xs[k - 1]))) } ?: return p; xs.removeAt(i) }
        while (xs.size < 11) { val i = (1 until xs.size).filter { xs[it - 1] >= DEPART }.maxByOrNull { xs[it] - xs[it - 1] } ?: return p; if (xs[i] - xs[i - 1] < 2) return p; xs.add(i, (xs[i] + xs[i - 1]) / 2) }
        var d = 0; return xs.map { x -> d = maxOf(d, Math.round(y(x)).toInt().coerceIn(0, 100)); x to d } } }
private fun MainActivity.reP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.niveauReaction(jeu: String, side: Int) = reP().getInt(Reaction.cle(jeu, side), 0).let { if (it in Reaction.ZONES.indices) it else 0 }
private fun MainActivity.choisirReaction(g: JeuReglage, side: Int, n: Int) { if (n == niveauReaction(g.id, side)) return; if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours) { toast("Lâche L2 et R2, puis recommence"); rebuildKeepScroll(); return }
    reP().edit().putInt(Reaction.cle(g.id, side), n).apply(); noterJournal("Réglage", "réaction immédiate, stick ${if (side == 0) "gauche" else "droit"}", Reaction.NOMS[n], false); oublierTramesPretes(); appliquerNeutreJeu(g, true) }
/** Dans Jouer, pour tous les jeux. */
internal fun MainActivity.carteReaction(g: JeuReglage): View { val x = Reaction; val v = arrayListOf<View>(title("⚡ Réaction immédiate"), body("Comme une souris : le jeu répond dès que ton pouce bouge. Commence par Légère et monte d'un cran si tu ne sens rien. Si ça bouge tout seul ou si les petits gestes sont trop brusques, baisse d'un cran"))
    for (s in x.sticks(g.id)) { v.add(body(if (s == 0) (if (g.id == "f1") "Volant" else "Stick gauche") else "Stick droit")); v.add(chipRow(x.NOMS, niveauReaction(g.id, s), ACCENT) { choisirReaction(g, s, it) }) }
    if (g.id == "f1") v.add(body("⚠ La F1 n'ignore pas le début du stick : le volant peut devenir nerveux au milieu"))
    if (g.id == "cp2077") v.add(body("Éteinte : Cyberpunk garde son réglage d'avant, déjà fort"))
    return card(*v.toTypedArray()) }
