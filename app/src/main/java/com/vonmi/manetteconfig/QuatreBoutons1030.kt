package com.vonmi.manetteconfig

import android.content.Context

/**
 * 10.3 : quatre boutons (essai). L2 et R2 tenues font les deux premiers, comme avec trois boutons (10.2). Une palette ne sort qu'un bouton : les deux derniers viennent de deux palettes pressées ensemble.
 */
internal object QuatreBoutons {
    val PRETS = listOf("Carré" to "Rond", "Triangle" to "Rond", "Triangle" to "Carré", "Croix" to "Carré", "Croix" to "Rond", "Croix" to "Triangle").map { listOf("L1", "R1", it.first, it.second) }
    /** Les paires les plus simples d'abord : le même doigt à droite, à gauche, puis un doigt de chaque main. */
    private val FACILES = listOf("P1" to "P3", "P2" to "P4", "P2" to "P1", "P4" to "P3", "SAXG" to "SAXD")
    /** Quatre boutons différents, jamais L2 ni R2 (fonction pure, testée). */
    fun valide(l: List<Int>) = l.size == 4 && l.toSet().size == 4 && l.all { ToucheL2.permise(it) }
    /** Toutes les paires de touches présentes, les faciles d'abord (fonction pure, testée). */
    fun paires(ids: List<String>): List<Pair<String, String>> { val toutes = ids.indices.flatMap { i -> (i + 1 until ids.size).map { ids[i] to ids[it] } }
        val f = FACILES.filter { it.first in ids && it.second in ids }; return f + toutes.filter { p -> f.none { setOf(it.first, it.second) == setOf(p.first, p.second) } } }
    /** Les touches de L2 + R2 avec ces deux-là en plus ; null : plus de place (fonction pure, testée). */
    fun regles(l: List<RegleL2>, t1: Int, b1: Int, t2: Int, b2: Int): List<RegleL2>? = if (t1 == t2) null else TroisBoutons.regles(l, t1, b1)?.let { TroisBoutons.regles(it, t2, b2) }
}

internal fun MainActivity.choisirQuatreBoutons(jeu: String) {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    val lues = entreesBoutons(Miroir.remapLu[scufProfile]); if (lues == null) { toast("Je lis les touches : réessaie dans 3 secondes"); lireBoutonsDesProfils(); return }
    val la = lues.filter { it.entree >= 0x11 && it.etat in 0..1 }.map { it.entree }.toSet(); val m = physMap().filterValues { it in la }
    if (m.size < 2) { toast("Identifie d'abord tes palettes sur cet écran"); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    fun nom(id: String) = ScufLayout.SLOTS.values.flatten().firstOrNull { it.id == id }?.label ?: "Palette $id"
    fun nomCode(t: Int) = m.entries.firstOrNull { it.value == t }?.let { nom(it.key) } ?: inName(t)
    fun palettes(t: List<String>) { val c = t.map { stdCode(it) ?: return }; if (!QuatreBoutons.valide(c)) { toast("Choisis quatre boutons différents"); return }
        val paires = QuatreBoutons.paires(m.keys.toList())
        dialogue().setTitle("${t.joinToString(" + ")} : quelles deux touches ?").setItems(paires.map { "${nom(it.first)} + ${nom(it.second)}" }.toTypedArray()) { _, i -> val (i1, i2) = paires[i]; val t1 = m.getValue(i1); val t2 = m.getValue(i2); val deja = reglesDuJeu(2, jeu)
            val n = QuatreBoutons.regles(deja, t1, c[2], t2, c[3]); if (n == null) { toast("${ToucheL2.MAX} touches au plus : retires-en d'abord"); return@setItems }
            val autres = TroisBoutons.autres(deja, t1, p.getInt(cleTenu(2, jeu), 0) to p.getInt(cleTenu2(jeu), 0), c[0] to c[1]).filter { it.palette != t2 }
            dialogue().setTitle(t.joinToString(" + ")).setMessage("Tiens L2 et R2 : le jeu reçoit ${t[0]} et ${t[1]}, plus L2 ni R2. Presse les deux touches ensemble : ${nom(i1)} fait ${t[2]}, ${nom(i2)} fait ${t[3]}. Une seule des deux : trois boutons. Lâche tout : L2 et R2 redeviennent normales." +
                (if (autres.isEmpty()) "" else "\n\nCes touches de L2 + R2 changent aussi :\n" + autres.joinToString("\n") { r -> "• ${nomCode(r.palette)} : ${t[0]} + ${t[1]} + ${outName(r.action)}" }))
                .setPositiveButton("Installer") { _, _ -> p.edit().putInt(cleTenu(2, jeu), c[0]).putInt(cleTenu2(jeu), c[1]).apply(); garderReglesL2(2, jeu, n); noterJournal("Boutons", "quatre boutons", "$jeu, L2 + R2 : ${nom(i1)} et ${nom(i2)} ensemble = ${t.joinToString(" + ")}", false) }
                .setNegativeButton("Annuler", null).show() }.setNegativeButton("Annuler", null).show() }
    fun libre(choisis: List<String>) { if (choisis.size == 4) { palettes(choisis); return }
        val reste = TroisBoutons.BOUTONS.filter { it !in choisis && stdCode(it) != null }
        dialogue().setTitle(listOf("Bouton 1 : fait par L2", "Bouton 2 : fait par R2", "Bouton 3 : fait par la première palette", "Bouton 4 : fait par la deuxième palette")[choisis.size]).setItems(reste.toTypedArray()) { _, i -> libre(choisis + reste[i]) }.setNegativeButton("Annuler", null).show() }
    val prets = QuatreBoutons.PRETS.filter { t -> t.all { stdCode(it) != null } }
    dialogue().setTitle("Quels quatre boutons ?").setItems((prets.map { it.joinToString(" + ") } + "Je choisis les quatre").toTypedArray()) { _, k -> if (k < prets.size) palettes(prets[k]) else libre(emptyList()) }.setNegativeButton("Annuler", null).show()
}
