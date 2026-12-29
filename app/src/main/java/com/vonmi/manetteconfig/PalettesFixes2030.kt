package com.vonmi.manetteconfig

import android.content.Context

/**
 * 20.3 : le mode stable coupe les palettes qui changent avec L2 et R2, et l'appli laissait en régler une sans rien dire (28/12/2026 : R3 avec R2 sur la palette droite haute, sans effet).
 * Une palette vide au repos peut garder sa technique tout le temps : même résultat avec R2 tenue, sans aucune touche réécrite en jeu.
 * Et les profils sans jeu reprennent les touches du profil joué : différentes, elles empêchaient les profils prêts de L2 et R2.
 */
internal object PalettesFixes { var alignements = 0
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
/** Après une relecture, rien de tenu : les profils sans jeu reprennent les touches du profil joué. */
internal fun MainActivity.alignerProfils() { val x = PalettesFixes; if (!scuf.ready || x.alignements >= 4 || !auReposMiroir() || miroirActif() || miroirEnConstruction() || miroirs.any { it.slot != null } || ToucheL2.enPlace || ToucheL2.luPendant || PalettesJeu.enCours || jeuTousEnCours || bancActif || ReparerTouches.enCours || pfP().contains("toucheL2Sale") || pfP().contains("identTouches") || PalettesPretes.note.isNotEmpty() || scufActive != scufProfile) return
    if (JEUX_REGLAGE.none { jeuReglageActif(it, scufProfile) }) return; val src = tableJouee() ?: return; val fait = ArrayList<String>()
    for (p in 0..2) { if (p == scufProfile || JEUX_REGLAGE.any { jeuReglageActif(it, p) }) continue; val e = x.ecarts(src, Miroir.remapLu[p]?.let { entreesBoutons(it) } ?: continue)?.takeIf { it.isNotEmpty() } ?: continue
        for ((c, a) in e) scuf.send(if (a == 0) ScufProtocol.writeRemapOff(p, c) else ScufProtocol.writeRemap(p, c, a)); fait.add("profil ${p + 1} : ${e.size} touches") }
    if (fait.isEmpty()) return; x.alignements++; noterJournal("Boutons", "touches recopiées du profil ${scufProfile + 1}", fait.joinToString(", "), true); main.postDelayed({ if (!ToucheL2.enPlace) lireBoutonsDesProfils() }, 1_500L) }
