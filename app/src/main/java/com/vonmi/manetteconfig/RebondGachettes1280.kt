package com.vonmi.manetteconfig

import android.content.Context

/**
 * 12.8 : anti-rebond de L2 et de R2, sans aucune écriture pendant le jeu et sans retarder un vrai appui.
 * Mesuré sur 26 h de ses parties : après un lâcher, L2 remonte parfois à 15 ou 16 % de course, R2 à son premier cran (33 %), pendant moins de 0,15 s.
 * Niveau 1, dans l'appli : cette petite remontée ne compte pas comme un nouvel appui ; les touches et les techniques ne basculent plus. Le lâcher, lui, reste immédiat.
 * Niveau 2, dans le jeu aussi : le début de la courbe est plat jusqu'à [PIEDS] ; plus loin, elle ne change pas. L2 n'y perd rien (0 dosage sous ce point sur 435 appuis) ; R2 y perd son appui très léger (5 % des appuis).
 */
internal class FiltreRebondG {
    /** Au-dessus, la remontée est un vrai appui, tout de suite. */
    var haut = HAUT
    private var tenu = false; private var lacheA = 0L; private var monteA = 0L; var ignores = 0; private set
    /** Vrai : une remontée est en attente, à revoir après [DUREE_MS] même si la manette n'envoie plus rien. */
    val attend: Boolean get() = monteA != 0L
    /** Position à croire (classe pure, testée). */
    fun suivre(v: Float, t: Long): Float {
        if (v < 0.10f) { if (tenu) { lacheA = t; tenu = false } else if (monteA != 0L) { lacheA = t; ignores++ }; monteA = 0L; return v }
        if (tenu) return v
        if (v >= haut || lacheA == 0L || (monteA == 0L && t - lacheA > APRES_MS)) { tenu = true; monteA = 0L; return v }
        if (monteA == 0L) monteA = t
        if (t - monteA >= DUREE_MS) { tenu = true; monteA = 0L; return v }
        return 0f }
    companion object { const val HAUT = 0.45f; const val APRES_MS = 250L; const val DUREE_MS = 150L }
}
internal object RebondG {
    val NOMS = listOf("coupé", "touches et techniques", "complet", "extrême"); val DEFAUTS = listOf(2, 1); val PIEDS = listOf(17, 38)
    /**
     * 17.0, extrême : le début plat va plus loin. Rebonds cachés dans ses parties, de « complet » à « extrême » : L2 79 → 95 % (FC 24), 82 → 88 (2K26), 74 → 79 (Dragon Age) ; R2 76 → 94, 67 → 91, 61 → 78.
     * En échange, un appui de R2 qui ne dépasse pas 46 % ne compte plus : 13 % de ses appuis dans Dragon Age, au lieu de 6.
     */
    val PIEDS_EXTREME = listOf(24, 46); const val HAUT_EXTREME = 0.52f
    /** Fin du début plat ; il s'arrête avant le maximum de la gâchette, sans jamais descendre sous « complet » (fonction pure, testée). */
    fun plat(side: Int, niveau: Int, max: Int): Int = if (niveau < 3) PIEDS[side] else maxOf(PIEDS[side], minOf(PIEDS_EXTREME[side], max - 8))
    val niveaux = java.util.concurrent.atomic.AtomicIntegerArray(intArrayOf(2, 1)); val filtres = arrayOf(FiltreRebondG(), FiltreRebondG()); val brutes = FloatArray(2)
    /** Rien jusqu'à [f] % de course ; trois points plus loin, la courbe est exactement la même qu'avant (fonction pure, testée). */
    fun pied(p: List<Pair<Int, Int>>, f: Int): List<Pair<Int, Int>> { if (p.size != 11) return p; val m = Math.round(AnglesSticks.position(p, 98)); if (m < f + 8) return p   // tout ou rien : intact
        val xs = java.util.TreeSet(listOf(0, f, f + 3, m, 100)); for ((x, _) in p) if (x > f + 3 && xs.size < 11) xs.add(x)
        while (xs.size < 11) { val (a, b) = xs.toList().zipWithNext().filter { it.first >= f + 3 }.maxByOrNull { (a, b) -> b - a } ?: return p; if (b - a < 2) return p; xs.add((a + b) / 2) }
        return CurvePoints.clean(xs.map { x -> x to if (x <= f) 0 else CurvePoints.at(p, x) }) ?: p }
    /** 18.7 : R2 change toute seule. Dans les jeux d'aventure, son début plat coûtait plus qu'il ne rapportait : Dragon Age, 37 % du temps d'appui sans aucun effet pour 2 % d'appuis suivis d'un rebond (FC 24 : 11 et 11 %). */
    const val CLE_JEU = "rebondG_jeu"; @Volatile var selonJeu = true
    /** Niveau qui agit dans ce jeu (fonction pure, testée). */
    fun niveau(side: Int, jeu: String?): Int = niveaux.get(side).let { if (side == 1 && selonJeu && jeu != null && jeu in ArretNet.AVENTURE) minOf(it, 1) else it }
    fun dansLeJeu(side: Int, jeu: String?) = niveau(side, jeu) >= 2 && jeu != null && jeu != "f1"
    fun courbe(p: List<Pair<Int, Int>>, side: Int, jeu: String?) = if (dansLeJeu(side, jeu)) pied(p, plat(side, niveaux.get(side), Math.round(AnglesSticks.position(p, 98)))) else p
    fun signature(side: Int, jeu: String?) = if (dansLeJeu(side, jeu)) (if (niveaux.get(side) == 3) "|rg3" else "|rg") else ""
}
private fun MainActivity.rgP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireRebondG() { for (s in 0..1) RebondG.niveaux.set(s, rgP().getInt("rebondG_$s", RebondG.DEFAUTS[s]).coerceIn(0, 3)); RebondG.selonJeu = rgP().getBoolean(RebondG.CLE_JEU, true) }
/** Position de la gâchette, sans ses rebonds. Course courte : le filtre de la 3.618 s'en charge déjà. F1 : rien ne change. */
internal fun MainActivity.sansRebondG(s: Int, v: Float): Float { val x = RebondG; x.brutes[s] = v
    if (x.niveaux.get(s) == 0 || !gachetteEstLongue(s) || modePrudent()) return v
    val jeu = jeuADegres(); if (jeu == null || jeu == "f1") return v
    if (s == 1) x.filtres[1].haut = if (x.niveau(1, jeu) == 3) RebondG.HAUT_EXTREME else FiltreRebondG.HAUT
    val avant = x.filtres[s].attend; val r = x.filtres[s].suivre(v, System.currentTimeMillis())
    if (!avant && x.filtres[s].attend) main.postDelayed({ if (x.filtres[s].attend) { gachetteVal[s] = x.filtres[s].suivre(x.brutes[s], System.currentTimeMillis()); suiviGachettes() } }, FiltreRebondG.DUREE_MS + 10L)
    return r }
internal fun detailRebondG(): String = "Anti-rebond L2 : ${RebondG.NOMS[RebondG.niveaux.get(0)]} · R2 : ${RebondG.NOMS[RebondG.niveaux.get(1)]}" + (if (RebondG.selonJeu && RebondG.niveaux.get(1) >= 2) ", sauf en aventure : ${RebondG.NOMS[1]}" else "")
internal fun texteRebondG(): String = detailRebondG() + " · remontées ignorées : ${RebondG.filtres[0].ignores} et ${RebondG.filtres[1].ignores}"
internal fun MainActivity.choisirRebondG(s: Int) { val x = RebondG; val nom = if (s == 0) "L2" else "R2"
    val aides = listOf("comme avant", "une petite remontée après le lâcher ne change plus rien dans l'appli", if (s == 0) "le jeu ne la voit plus non plus" else "le jeu ne la voit presque plus ; un appui très léger ne compte plus (5 % de tes appuis)", if (s == 0) "le début plat va jusqu'à 24 % de la course" else "le début plat va jusqu'à 46 % de la course : appuie franchement")
    dialogue().setTitle("$nom : anti-rebond\n" + (if (gachetteEstLongue(s)) "Rien n'est écrit pendant le jeu" else "Agit en course longue")).setSingleChoiceItems(x.NOMS.mapIndexed { i, n -> "${n.replaceFirstChar { it.uppercase() }}\n${aides[i]}" }.toTypedArray(), x.niveaux.get(s)) { d, i -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
        rgP().edit().putInt("rebondG_$s", i).apply(); x.niveaux.set(s, i); lireRebondG(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal(nom, "anti-rebond", x.NOMS[i], false); toast("$nom, anti-rebond : ${x.NOMS[i]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).also { b -> if (s == 1) b.setNeutralButton(if (x.selonJeu) "Pareil partout" else "Selon le jeu") { _, _ -> basculerRebondJeu() } }.show() }
private fun MainActivity.basculerRebondJeu() { if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    val on = !RebondG.selonJeu; rgP().edit().putBoolean(RebondG.CLE_JEU, on).apply(); lireRebondG(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
    noterJournal("R2", "anti-rebond selon le jeu", if (on) "allumé" else "éteint", false); toast(if (on) "R2 : son anti-rebond suit le jeu" else "R2 : le même anti-rebond partout"); rebuildKeepScroll() }
