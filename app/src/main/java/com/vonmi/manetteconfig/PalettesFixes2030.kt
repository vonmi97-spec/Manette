package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 20.3 : le mode stable coupe les palettes qui changent avec L2 et R2, et l'appli laissait en régler une sans rien dire (28/12/2026 : R3 avec R2 sur la palette droite haute, sans effet).
 * Une palette vide au repos peut garder sa technique tout le temps : même résultat avec R2 tenue, sans aucune touche réécrite en jeu.
 * Et les profils sans jeu reprennent les touches du profil joué : différentes, elles empêchaient les profils prêts de L2 et R2.
 */
internal object PalettesFixes { const val LAISSE = "stableCoupeesLaissees2030"; var alignements = 0
    /** Palettes éteintes au repos dont les règles demandent toutes la même action → cette action (fonction pure, testée). */
    fun possibles(table: List<EntreeBouton>, regles: List<RegleL2>): Map<Int, Int> = regles.groupBy { it.palette }.filter { (p, l) -> p >= 0x12 && l.map { it.action }.distinct().size == 1 && l[0].action in 1..0x10 && table.any { it.entree == p && it.etat == 0 } }.mapValues { it.value[0].action }
    /** Règles qui ne servent plus : la touche ne fait pas déjà l'action au repos (fonction pure, testée). */
    fun coupees(table: List<EntreeBouton>, regles: List<RegleL2>): List<RegleL2> = regles.filter { r -> table.none { it.entree == r.palette && it.etat == 1 && it.sortie == r.action } }
    /** Ce qui manque à [autre] pour faire comme [joue] ; 0 : éteinte ; null : une touche de clavier, on ne touche à rien (fonction pure, testée). */
    fun ecarts(joue: List<EntreeBouton>, autre: List<EntreeBouton>): Map<Int, Int>? { if ((joue + autre).any { it.etat !in 0..1 }) return null; val a = autre.associateBy { it.entree }
        return joue.filter { e -> a[e.entree].let { it != null && (it.etat != e.etat || it.sortie != e.sortie) } }.associate { it.entree to (if (it.etat == 0) 0 else it.sortie ?: 0) } }
}
private fun MainActivity.pfP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun MainActivity.tableJouee() = Miroir.remapLu[scufProfile]?.let { entreesBoutons(it) }
private fun MainActivity.toutesRegles() = (0..2).flatMap { g -> reglesT2(g).map { g to it } }
private fun MainActivity.texteCoupees(t: List<EntreeBouton>): String = toutesRegles().filter { (_, r) -> PalettesFixes.coupees(t, listOf(r)).isNotEmpty() }.joinToString("\n") { (g, r) -> "${nomTouche(r.palette)} = ${outName(r.action)} avec ${nomG(g)}" }
/** Pose les techniques sur les palettes vides, pour tout le temps. */
private fun MainActivity.fixerPalettes(m: Map<Int, Int>) { if (!scuf.ready) { toast("Connecte d'abord la manette"); return }; if (gachetteTenue[0] || gachetteTenue[1] || ToucheL2.enPlace || PalettesJeu.enCours || jeuTousEnCours) { toast("Lâche L2 et R2, puis recommence"); return }
    for ((p, a) in m) { choisirTouche(scufProfile, p, a); noterPaletteChoisie(p, a) }; toast("J'écris tes palettes…"); main.postDelayed({ rebuildKeepScroll() }, 3500L) }
/** Mode stable allumé et des techniques coupées : une carte le dit et propose les deux solutions. */
internal fun MainActivity.carteStable(toujours: Boolean = false): View? { val x = PalettesFixes; if (!ModeStable.actif || toutesRegles().isEmpty()) return null; val t = tableJouee() ?: return null
    val dit = texteCoupees(t); if (dit.isEmpty() || (!toujours && pfP().getString(x.LAISSE, null) == dit)) return null; val fixes = x.possibles(t, toutesRegles().map { it.second }); val v = arrayListOf<View>(title("🛡️ Mode stable : palettes coupées").apply { tag = "fixe" }, body("Elles ne marchent pas en ce moment :\n$dit").apply { maxLines = 12 })
    if (fixes.isNotEmpty()) v.add(button("Mettre tout le temps : " + fixes.entries.joinToString(", ") { (p, a) -> "${nomTouche(p)} = ${outName(a)}" }) { fixerPalettes(fixes) })
    v.add(button("Éteindre le mode stable") { basculerModeStable() }); if (!toujours) v.add(button("Laisser comme ça") { pfP().edit().putString(x.LAISSE, dit).apply(); rebuildKeepScroll() })
    return card(*v.toTypedArray()) }
/** Une technique vient d'être réglée alors que le mode stable la coupe. */
internal fun MainActivity.prevenirStable(g: Int, l: List<RegleL2>) { if (!ModeStable.actif || l.isEmpty()) return; val t = tableJouee() ?: return; if (PalettesFixes.coupees(t, l).isEmpty()) return; val fixes = PalettesFixes.possibles(t, toutesRegles().map { it.second })
    dialogue().setTitle("Mode stable allumé").setMessage("${nomG(g)} ne change aucune touche tant qu'il est allumé." + (if (fixes.isEmpty()) "" else "\n\nJe peux mettre tout le temps :\n" + fixes.entries.joinToString("\n") { (p, a) -> "${nomTouche(p)} = ${outName(a)}" }))
        .also { d -> if (fixes.isNotEmpty()) d.setPositiveButton("Tout le temps") { _, _ -> fixerPalettes(fixes) } }.setNeutralButton("Éteindre le mode stable") { _, _ -> basculerModeStable() }.setNegativeButton("Plus tard", null).show() }
/** Après une relecture, rien de tenu : les profils sans jeu reprennent les touches du profil joué. */
internal fun MainActivity.alignerProfils() { val x = PalettesFixes; if (!scuf.ready || x.alignements >= 4 || !auReposMiroir() || miroirActif() || miroirEnConstruction() || miroirs.any { it.slot != null } || ToucheL2.enPlace || ToucheL2.luPendant || PalettesJeu.enCours || jeuTousEnCours || bancActif || ReparerTouches.enCours || pfP().contains("toucheL2Sale") || pfP().contains("identTouches") || PalettesPretes.note.isNotEmpty() || scufActive != scufProfile) return
    if (JEUX_REGLAGE.none { jeuReglageActif(it, scufProfile) }) return; val src = tableJouee() ?: return; val fait = ArrayList<String>()
    for (p in 0..2) { if (p == scufProfile || JEUX_REGLAGE.any { jeuReglageActif(it, p) }) continue; val e = x.ecarts(src, Miroir.remapLu[p]?.let { entreesBoutons(it) } ?: continue)?.takeIf { it.isNotEmpty() } ?: continue
        for ((c, a) in e) scuf.send(if (a == 0) ScufProtocol.writeRemapOff(p, c) else ScufProtocol.writeRemap(p, c, a)); fait.add("profil ${p + 1} : ${e.size} touches") }
    if (fait.isEmpty()) return; x.alignements++; noterJournal("Boutons", "touches recopiées du profil ${scufProfile + 1}", fait.joinToString(", "), true); main.postDelayed({ if (!ToucheL2.enPlace) lireBoutonsDesProfils() }, 1_500L) }
