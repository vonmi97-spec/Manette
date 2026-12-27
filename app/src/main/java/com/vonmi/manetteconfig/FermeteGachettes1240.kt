package com.vonmi.manetteconfig

import android.content.Context

/**
 * 12.4 : la fermeté des sticks (12.1) pour L2 et R2, chacune la sienne. Le même effet demande plus de course, surtout au début ; l'endroit du maximum ne bouge pas, il reste donc toujours atteint.
 * Course courte : la manette n'envoie que 3 à 5 pas entre rien et tout ; ce sont les forces de ces pas qui baissent, le dernier reste à 100 %.
 */
internal object FermeteG {
    val niveaux = IntArray(2); private val GAMMA = doubleArrayOf(1.0, 1.2, 1.4, 1.7, 2.1, 2.6, 3.2)   // 16.9 : extrême et extrême +
    private fun g(n: Int) = GAMMA.getOrElse(n) { 1.0 }
    /** 17.4 : part de l'effet déjà donnée à [part] de la montée, de 0 à 1 (fonction pure, testée). */
    fun force(part: Double, n: Int): Double = Math.pow(part, g(n))
    /** Où il faut appuyer, en %, pour ce qui se faisait à [x], quand le maximum est à [max] (fonction pure, testée). */
    fun course(x: Double, max: Double, n: Int): Double = if (x <= 0.0 || x >= max) x else max * Math.pow(x / max, 1 / g(n))
    /** Course longue : la courbe entière (fonction pure, testée). */
    fun longue(p: List<Pair<Int, Int>>, n: Int): List<Pair<Int, Int>> { if (g(n) == 1.0 || p.size < 2) return p
        val max = p.firstOrNull { it.second >= 98 }?.first ?: 100; if (max < 6) return p   // tout ou rien : il n'y a rien à durcir
        fun y(x: Int): Int = if (x >= max) CurvePoints.at(p, x) else { val v = max * Math.pow(x / max.toDouble(), g(n)); val a = Math.floor(v).toInt(); val ya = CurvePoints.at(p, a); val yb = CurvePoints.at(p, minOf(100, a + 1)); Math.round(ya + (yb - ya) * (v - a)).toInt() }
        val xs = java.util.TreeSet(listOf(0, max, 100)); for ((x, _) in p) if (xs.size < 11) xs.add(Math.round(course(x.toDouble(), max.toDouble(), n)).toInt().coerceIn(0, 100))
        while (xs.size < 11) { val (a, b) = xs.toList().zipWithNext().maxByOrNull { (a, b) -> b - a } ?: return p; if (b - a < 2) return p; xs.add((a + b) / 2) }
        var avant = 0; return CurvePoints.clean(xs.map { x -> avant = maxOf(avant, y(x)); x to avant }) ?: p }
    /** Course courte : la force de chaque pas (fonction pure, testée). */
    fun courte(p: List<Pair<Int, Int>>, n: Int): List<Pair<Int, Int>> = if (n !in 1..6) p else p.map { (x, y) -> x to if (y in 1..99) maxOf(1, Math.round(100 * Math.pow(y / 100.0, 1 + n * 0.5)).toInt()) else y }
    fun signature(side: Int) = if (niveaux[side] == 0) "" else "|fm${niveaux[side]}"
}
private fun MainActivity.fgP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireFermeteG() { for (s in 0..1) FermeteG.niveaux[s] = fgP().getInt("fermeteG_$s", 0).coerceIn(0, Fermete.NOMS_G.size - 1) }
private fun nomG1240(s: Int) = if (s == 0) "L2" else "R2"
internal fun detailFermeteG(): String = "L2 : ${Fermete.NOMS_G[FermeteG.niveaux[0]]} · R2 : ${Fermete.NOMS_G[FermeteG.niveaux[1]]}"
internal fun MainActivity.choisirFermeteG(s: Int) { val longue = gachetteEstLongue(s); val accord = accordG(jeuADegres(), s); val m = accord?.gachette(s); val x = AnglesGachettes
    val aides = listOf("comme maintenant", "un peu plus d'appui pour le même effet", "nettement plus d'appui, surtout au début", "le début est dur, la fin monte vite", "presque tout l'effet arrive à la fin", "il faut presque appuyer à fond pour avoir de la force", "le plus dur : rien ou presque avant le bout")
    fun exemple(n: Int): String = if (m == null) "" else if (longue) { val q = Symbiose.enPourcent(m); val max = q.getValue(98).toDouble(); "\n" + q.values.joinToString(" · ") { v -> CourseSticks.texteDegres(Math.round(FermeteG.course(v.toDouble(), max, n) / 2.5).toInt()) } }
        else "\nforce : " + FermeteG.courte(Symbiose.courbeCourte(s, m, null), n).drop(1).takeWhile { it.second < 100 }.joinToString(" · ") { "${it.second}" } + " · 100 %"
    dialogue().setTitle("${nomG1240(s)} : fermeté\n" + (if (longue) "Course longue" else "Course courte : peu de pas, l'effet est plus petit")).setSingleChoiceItems(Fermete.NOMS_G.mapIndexed { i, n -> "${n.replaceFirstChar { it.uppercase() }}\n${aides[i]}${exemple(i)}" }.toTypedArray(), FermeteG.niveaux[s]) { d, i -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
        fgP().edit().putInt("fermeteG_$s", i).apply(); FermeteG.niveaux[s] = i; main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal(nomG1240(s), "fermeté", Fermete.NOMS_G[i], false); toast("${nomG1240(s)} : ${Fermete.NOMS_G[i]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
