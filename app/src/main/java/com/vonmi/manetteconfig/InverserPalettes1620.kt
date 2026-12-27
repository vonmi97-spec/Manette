package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 16.2 : un bouton pour inverser les palettes d'un jeu : ce qu'elles font sans rien tenir, et avec L2, R2 ou les deux. Les techniques installées ensuite suivent le même sens.
 * Rien ne se perd : choisir « À l'endroit » remet chaque action à sa place.
 */
internal object InverserPalettes {
    const val COTES = 1; const val HAUTEURS = 2
    val NOMS = listOf("À l'endroit", "Gauche et droite inversées", "Haut et bas inversés", "Les deux inversés")
    /** La palette qui prend la place de [id] (P1 gauche bas, P2 gauche haut, P3 droite haut, P4 droite bas) (fonction pure, testée). */
    fun autre(id: String, sens: Int): String { val gauche = id == "P1" || id == "P2"; val haut = id == "P2" || id == "P3"; if (id !in PalettesJeu.TOUCHES) return id
        val g = if (sens and COTES != 0) !gauche else gauche; val h = if (sens and HAUTEURS != 0) !haut else haut; return if (g) (if (h) "P2" else "P1") else (if (h) "P3" else "P4") }
    /** Code d'une palette → code de celle qui reçoit son action (fonction pure, testée). */
    fun vers(phys: Map<String, Int>, sens: Int): Map<Int, Int> = if (PalettesJeu.TOUCHES.any { it !in phys }) emptyMap() else PalettesJeu.TOUCHES.associate { phys.getValue(it) to phys.getValue(autre(it, sens)) }
    /** Où poser une action prévue pour chaque palette (fonction pure, testée). */
    fun places(phys: Map<String, Int>, sens: Int): Map<String, Int> = if (sens == 0) phys else phys.mapValues { (k, c) -> phys[autre(k, sens)] ?: c }
    fun regles(l: List<RegleL2>, vers: Map<Int, Int>): List<RegleL2> = l.map { RegleL2(vers[it.palette] ?: it.palette, it.action) }
    fun normales(m: Map<Int, Int>, vers: Map<Int, Int>): Map<Int, Int> = m.entries.associate { (vers[it.key] ?: it.key) to it.value }
}
private fun MainActivity.ivP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun cleSens(jeu: String) = "palettesSens_$jeu"
internal fun MainActivity.sensPalettes(jeu: String?): Int = jeu?.let { ivP().getInt(cleSens(it), 0).coerceIn(0, 3) } ?: 0
/** Les touches du dessin, palettes inversées si le joueur l'a choisi : pour poser une technique. */
internal fun MainActivity.placesPalettes(jeu: String?): Map<String, Int> = InverserPalettes.places(physMap(), sensPalettes(jeu))

internal fun MainActivity.carteInverserPalettes(): View? { val g = jeuT2() ?: return null; val phys = physMap(); if (PalettesJeu.TOUCHES.any { it !in phys }) return null
    val s = sensPalettes(g.id); return card(title("↔ Inverser les palettes").apply { tag = "fixe" }, body("${g.nom} : ${InverserPalettes.NOMS[s].lowercase()}").apply { maxLines = 2 }, button("Inverser les palettes") { choisirSensPalettes(g) }) }
private fun MainActivity.choisirSensPalettes(g: JeuReglage) { val s = sensPalettes(g.id)
    dialogue().setTitle("↔ Palettes de ${g.nom}").setSingleChoiceItems(InverserPalettes.NOMS.toTypedArray(), s) { d, i -> d.dismiss(); if (i != s) poserSensPalettes(g, i) }.setNegativeButton("Fermer", null).show() }
private fun MainActivity.poserSensPalettes(g: JeuReglage, sens: Int) { val x = InverserPalettes
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (touchesOccupees() || PalettesJeu.enCours) { toast("Lâche L2 et R2, attends 2 secondes et recommence"); return }
    val vers = x.vers(physMap(), sensPalettes(g.id) xor sens); if (vers.isEmpty()) return
    if (!inverserNormales(g.id, vers)) { lireBoutonsDesProfils(); toast(texteLecture()); return }
    val e = ivP().edit().putInt(cleSens(g.id), sens); for (n in ToucheL2.TOUS) { val r = reglesDuJeu(n, g.id); if (r.isNotEmpty()) e.putString(cleRegles(n, g.id), ToucheL2.ecrireTout(x.regles(r, vers))) }; e.apply()
    ToucheL2.connues.clear(); for (s in ToucheL2.suivis) s.vider()
    noterJournal("Boutons", "inverser les palettes", "${g.id} : ${x.NOMS[sens].lowercase()}", false); toast("Palettes : ${x.NOMS[sens].lowercase()} ✔"); rebuildKeepScroll() }
