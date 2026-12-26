package com.vonmi.manetteconfig

import android.content.Context

/**
 * 12.8 : anti-rebond de L2 et de R2, sans aucune écriture pendant le jeu et sans retarder un vrai appui.
 * Mesuré sur 26 h de ses parties : après un lâcher, L2 remonte parfois à 15 ou 16 % de course, R2 à son premier cran (33 %), pendant moins de 0,15 s.
 * Niveau 1, dans l'appli : cette petite remontée ne compte pas comme un nouvel appui ; les touches et les techniques ne basculent plus. Le lâcher, lui, reste immédiat.
 * Niveau 2, dans le jeu aussi : le début de la courbe est plat jusqu'à [PIEDS] ; plus loin, elle ne change pas. L2 n'y perd rien (0 dosage sous ce point sur 435 appuis) ; R2 y perd son appui très léger (5 % des appuis).
 */
internal class FiltreRebondG {
    private var tenu = false; private var lacheA = 0L; private var monteA = 0L; var ignores = 0; private set
    /** Vrai : une remontée est en attente, à revoir après [DUREE_MS] même si la manette n'envoie plus rien. */
    val attend: Boolean get() = monteA != 0L
    /** Position à croire (classe pure, testée). */
    fun suivre(v: Float, t: Long): Float {
        if (v < 0.10f) { if (tenu) { lacheA = t; tenu = false } else if (monteA != 0L) { lacheA = t; ignores++ }; monteA = 0L; return v }
        if (tenu) return v
        if (v >= HAUT || lacheA == 0L || (monteA == 0L && t - lacheA > APRES_MS)) { tenu = true; monteA = 0L; return v }
        if (monteA == 0L) monteA = t
        if (t - monteA >= DUREE_MS) { tenu = true; monteA = 0L; return v }
        return 0f }
    companion object { const val HAUT = 0.45f; const val APRES_MS = 250L; const val DUREE_MS = 150L }
}
internal object RebondG {
    val NOMS = listOf("coupé", "touches et techniques", "complet"); val DEFAUTS = listOf(2, 1); val PIEDS = listOf(17, 38)
    val niveaux = java.util.concurrent.atomic.AtomicIntegerArray(intArrayOf(2, 1)); val filtres = arrayOf(FiltreRebondG(), FiltreRebondG()); val brutes = FloatArray(2)
    /** Rien jusqu'à [f] % de course ; trois points plus loin, la courbe est exactement la même qu'avant (fonction pure, testée). */
    fun pied(p: List<Pair<Int, Int>>, f: Int): List<Pair<Int, Int>> { if (p.size != 11) return p; val m = Math.round(AnglesSticks.position(p, 98)); if (m < f + 8) return p   // tout ou rien : intact
        val xs = java.util.TreeSet(listOf(0, f, f + 3, m, 100)); for ((x, _) in p) if (x > f + 3 && xs.size < 11) xs.add(x)
        while (xs.size < 11) { val (a, b) = xs.toList().zipWithNext().filter { it.first >= f + 3 }.maxByOrNull { (a, b) -> b - a } ?: return p; if (b - a < 2) return p; xs.add((a + b) / 2) }
        return CurvePoints.clean(xs.map { x -> x to if (x <= f) 0 else CurvePoints.at(p, x) }) ?: p }
    fun dansLeJeu(side: Int, jeu: String?) = niveaux.get(side) == 2 && jeu != null && jeu != "f1"
    fun courbe(p: List<Pair<Int, Int>>, side: Int, jeu: String?) = if (dansLeJeu(side, jeu)) pied(p, PIEDS[side]) else p
    fun signature(side: Int, jeu: String?) = if (dansLeJeu(side, jeu)) "|rg" else ""
}
private fun MainActivity.rgP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireRebondG() { for (s in 0..1) RebondG.niveaux.set(s, rgP().getInt("rebondG_$s", RebondG.DEFAUTS[s]).coerceIn(0, 2)) }
/** Position de la gâchette, sans ses rebonds. Course courte : le filtre de la 3.618 s'en charge déjà. F1 : rien ne change. */
internal fun MainActivity.sansRebondG(s: Int, v: Float): Float { val x = RebondG; x.brutes[s] = v
    if (x.niveaux.get(s) == 0 || !gachetteEstLongue(s) || modePrudent() || jeuADegres().let { it == null || it == "f1" }) return v
    val avant = x.filtres[s].attend; val r = x.filtres[s].suivre(v, System.currentTimeMillis())
    if (!avant && x.filtres[s].attend) main.postDelayed({ if (x.filtres[s].attend) { gachetteVal[s] = x.filtres[s].suivre(x.brutes[s], System.currentTimeMillis()); suiviGachettes() } }, FiltreRebondG.DUREE_MS + 10L)
    return r }
internal fun detailRebondG(): String = "Anti-rebond L2 : ${RebondG.NOMS[RebondG.niveaux.get(0)]} · R2 : ${RebondG.NOMS[RebondG.niveaux.get(1)]}"
internal fun texteRebondG(): String = detailRebondG() + " · remontées ignorées : ${RebondG.filtres[0].ignores} et ${RebondG.filtres[1].ignores}"
internal fun MainActivity.choisirRebondG(s: Int) { val x = RebondG; val nom = if (s == 0) "L2" else "R2"
    val aides = listOf("comme avant", "une petite remontée après le lâcher ne change plus rien dans l'appli", if (s == 0) "le jeu ne la voit plus non plus" else "le jeu ne la voit presque plus ; un appui très léger ne compte plus (5 % de tes appuis)")
    dialogue().setTitle("$nom : anti-rebond\n" + (if (gachetteEstLongue(s)) "Rien n'est écrit pendant le jeu" else "Agit en course longue")).setSingleChoiceItems(x.NOMS.mapIndexed { i, n -> "${n.replaceFirstChar { it.uppercase() }}\n${aides[i]}" }.toTypedArray(), x.niveaux.get(s)) { d, i -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
        rgP().edit().putInt("rebondG_$s", i).apply(); x.niveaux.set(s, i); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal(nom, "anti-rebond", x.NOMS[i], false); toast("$nom, anti-rebond : ${x.NOMS[i]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
