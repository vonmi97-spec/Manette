package com.vonmi.manetteconfig

import android.content.Context

/*
 * 6.4 : « Tout régler en un appui » : les techniques les plus utiles du jeu, sur L2, R2 et les deux ensemble. Palettes d'abord, puis boutons des côtés (SAX), puis touches G : jusqu'à 8 par gâchette.
 */
internal class PackFc(val place: PlaceFc, val boutons: List<String>, val classe: String? = null)
internal class PosePack(val regles: List<RegleL2>, val manque: List<String>)

internal object PackTechniques {
    /** Dans l'ordre où elles se remplissent. */
    val TOUCHES = PalettesJeu.TOUCHES + listOf("SAXG", "SAXD", "G1")   // 6.6 : sans G5, qui ne répond pas sur sa manette
    /** Chaque bouton à sa place, sinon sur la première touche libre ; rien n'est remplacé, ce qui ne tient pas est dit (fonction pure, testée). */
    fun poser(x: CatalogueTechniques, boutons: List<String>, base: Map<Int, Int?>, codes: Map<String, Int>, actions: Map<String, Int>): PosePack { var l = emptyList<RegleL2>(); val manque = ArrayList<String>()
        // Les places habituelles servent d'abord ; les autres boutons prennent ensuite ce qui reste
        val prevus = HashSet<String>(); val (chezEux, ailleurs) = boutons.partition { b -> x.PLACES[b]?.let { it in codes && prevus.add(it) } == true }
        for (b in chezEux + ailleurs) { val n = if (l.size >= minOf(codes.size, ToucheL2.MAX)) null else x.poser(listOf(b), l, base, codes, actions); if (n == null) manque.add(b) else l = n }
        return PosePack(l, manque) }
    /** Ordre d'envoi : palettes, puis la gâchette qui devient un bouton, puis le reste (fonction pure, testée). */
    fun parImportance(l: List<RegleL2>, palettes: Collection<Int>): List<RegleL2> = l.sortedBy { if (it.palette in palettes) 0 else if (it.palette == 0x0a || it.palette == 0x0d) 1 else 2 }
}
private fun MainActivity.pkP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.classeFc(x: CatalogueTechniques): String? = pkP().getString("classeFc_${x.jeu}", null)?.takeIf { it in x.CLASSES }
internal fun MainActivity.choisirClasseFc(x: CatalogueTechniques, suite: () -> Unit) { val l = x.CLASSES
    dialogue().setTitle("Ta classe ?").setItems((l + "Toutes les classes").toTypedArray()) { _, i -> pkP().edit().putString("classeFc_${x.jeu}", l.getOrNull(i) ?: "toutes").apply(); suite() }.setNegativeButton("Annuler", null).show() }

/** Touches utilisables pour une technique, dans l'ordre ; null : pas prêt, et l'écran dit pourquoi. */
internal fun MainActivity.touchesPourFc(): Pair<Map<String, Int>, Map<Int, Int?>>? {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return null }
    if (ToucheL2.enPlace || pkP().contains("toucheL2Sale")) { toast("Lâche L2, R2 et le stick droit, attends 2 secondes et recommence"); return null }
    val table = entreesBoutons(Miroir.remapLu[scufProfile])?.filter { it.etat in 0..1 }; if (table == null) { lireBoutonsDesProfils(); toast("Je lis les touches : réessaie dans 3 secondes"); return null }
    val base = table.associate { it.entree to (if (it.etat == 1) it.sortie else null) }; val m = physMap(); val codes = LinkedHashMap<String, Int>(); for (k in PackTechniques.TOUCHES) m[k]?.takeIf { it in base }?.let { codes[k] = it }
    return codes to base }
internal fun MainActivity.nomsBoutons(): Map<String, Int> = BOUTONS_STANDARD.mapNotNull { n -> stdCode(n)?.let { n to it } }.toMap()

internal fun MainActivity.toutReglerFc(x: CatalogueTechniques) { if (x.CLASSES.isNotEmpty() && !pkP().contains("classeFc_${x.jeu}")) { choisirClasseFc(x) { toutReglerFc(x) }; return }
    val (codes, base) = touchesPourFc() ?: return; if (PalettesJeu.TOUCHES.none { it in codes }) { toast("Identifie d'abord tes palettes sur cet écran"); return }
    val classe = classeFc(x); val packs = x.PACK.filter { it.classe == null || it.classe == classe }.map { it to PackTechniques.poser(x, it.boutons, base, codes, nomsBoutons()) }; val noms = codes.entries.associate { it.value to nomSlot(it.key) }
    val texte = packs.joinToString("\n\n") { (p, r) -> val fait = listOfNotNull(p.place.l2?.let { "L2 fait $it" }, p.place.r2?.let { "R2 fait $it" }).joinToString(", "); "${nomPlaceFc(p.place.g)}${if (fait.isEmpty()) "" else " ($fait)"} :\n" + r.regles.joinToString("\n") { a -> val b = outName(a.action); "• ${noms[a.palette]} : ${x.sens(p.place.tenir, b, classe) ?: b}" } + (if (r.manque.isEmpty()) "" else "\nSans touche libre : ${r.manque.joinToString(", ") { b -> x.sens(p.place.tenir, b, classe) ?: b }}") }
    val prix = packs.map { x.prix(it.first.place) }.filter { it.isNotEmpty() }.distinct()
    dialogue().setTitle("✨ Tout régler").setMessage(texte + (if (prix.isEmpty()) "" else "\n\nPendant que tu tiens : ${prix.joinToString(" ; ")}.") + (if (x.notePack.isEmpty()) "" else "\n\n⚠ ${x.notePack}") + "\n\nÇa remplace tes réglages de L2 et R2 pour ce jeu. « Remettre mes touches d'avant » les fait revenir.")
        .setPositiveButton("Installer") { _, _ -> val j = x.jeu; val e = pkP().edit(); if (!pkP().contains(cleTout(j))) e.putString(cleTout(j), toutesLesCartes(j)); for (g in 0..2) e.remove(cleRegles(g, j)).remove(cleTenu(g, j)); e.remove(cleTenu2(j))
            for ((p, r) in packs) { val g = p.place.g; if (r.regles.isNotEmpty()) e.putString(cleRegles(g, j), ToucheL2.ecrireTout(r.regles)); val l2 = p.place.l2?.let { stdCode(it) }; val r2 = p.place.r2?.let { stdCode(it) }; if (g == 1) { if (r2 != null) e.putInt(cleTenu(1, j), r2) } else { if (l2 != null) e.putInt(cleTenu(g, j), l2); if (g == 2 && r2 != null) e.putInt(cleTenu2(j), r2) } }
            e.apply(); ToucheL2.clignotements.fill(0); for (s in ToucheL2.suivis) s.vider(); garderReglesL2(2, j, reglesDuJeu(2, j), garderRole = true); noterJournal("Boutons", "techniques", "$j : tout réglé en un appui", false); toast("C'est prêt ✔") }.setNegativeButton("Annuler", null).show() }
