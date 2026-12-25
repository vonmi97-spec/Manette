package com.vonmi.manetteconfig

import android.content.Context

/**
 * 10.2 : trois boutons d'un seul appui (essai). L2 et R2 tenues font les deux premiers, la palette fait le troisième. C'est la même astuce que « Deux boutons » (5.50), avec les rôles de L2 et de R2 (5.59).
 * Les deux premiers partent dès que L2 et R2 sont tenues, le troisième à l'appui de la palette. L2 et R2 redeviennent normales au lâcher.
 */
internal object TroisBoutons {
    val BOUTONS = listOf("L1", "R1", "Triangle", "Rond", "Carré", "Croix", "L3", "R3")
    val PRETS = listOf("Triangle", "Rond", "Carré", "Croix").map { listOf("L1", "R1", it) }
    /** Trois boutons différents, jamais L2 ni R2 (fonction pure, testée). */
    fun valide(a: Int, b: Int, c: Int) = setOf(a, b, c).size == 3 && listOf(a, b, c).all { ToucheL2.permise(it) }
    /** Les touches de L2 + R2 avec celle-ci en plus ; null : plus de place (fonction pure, testée). */
    fun regles(l: List<RegleL2>, touche: Int, c: Int): List<RegleL2>? = ToucheL2.ajouter(l, RegleL2(touche, c)).takeIf { n -> n.any { it.palette == touche && it.action == c } }
    /** Les autres touches de L2 + R2 : elles changent aussi quand les deux premiers boutons changent (fonction pure, testée). */
    fun autres(l: List<RegleL2>, touche: Int, avant: Pair<Int, Int>, apres: Pair<Int, Int>): List<RegleL2> = if (avant == apres) emptyList() else l.filter { it.palette != touche }
}

internal fun MainActivity.choisirTroisBoutons(jeu: String) {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    val lues = entreesBoutons(Miroir.remapLu[scufProfile]); if (lues == null) { toast("Je lis les touches : réessaie dans 3 secondes"); lireBoutonsDesProfils(); return }
    val l = lues.filter { it.entree >= 0x11 && it.etat in 0..1 && it.entree in physMap().values }; if (l.isEmpty()) { toast("Identifie d'abord tes palettes sur cet écran"); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    fun nom(t: Int): String { val id = physMap().entries.firstOrNull { it.value == t }?.key ?: return inName(t); return ScufLayout.SLOTS.values.flatten().firstOrNull { it.id == id }?.label ?: "Palette $id" }
    fun palette(t: List<String>) { val (a, b, c) = t.map { stdCode(it) ?: return }; if (!TroisBoutons.valide(a, b, c)) { toast("Choisis trois boutons différents"); return }
        dialogue().setTitle("${t.joinToString(" + ")} : sur quelle touche ?").setItems(l.map { nom(it.entree) }.toTypedArray()) { _, i -> val touche = l[i].entree; val deja = reglesDuJeu(2, jeu)
            val n = TroisBoutons.regles(deja, touche, c); if (n == null) { toast("${ToucheL2.MAX} touches au plus : retires-en d'abord"); return@setItems }
            val autres = TroisBoutons.autres(deja, touche, p.getInt(cleTenu(2, jeu), 0) to p.getInt(cleTenu2(jeu), 0), a to b)
            dialogue().setTitle("${nom(touche)} : ${t.joinToString(" + ")}").setMessage("Tiens L2 et R2 : le jeu reçoit ${t[0]} et ${t[1]}, plus L2 ni R2. Appuie sur la touche : ${t[2]} s'ajoute. Lâche tout : L2 et R2 redeviennent normales." +
                (if (autres.isEmpty()) "" else "\n\nCes touches de L2 + R2 changent aussi :\n" + autres.joinToString("\n") { r -> "• ${nom(r.palette)} : ${t[0]} + ${t[1]} + ${outName(r.action)}" }))
                .setPositiveButton("Installer") { _, _ -> p.edit().putInt(cleTenu(2, jeu), a).putInt(cleTenu2(jeu), b).apply(); garderReglesL2(2, jeu, n); noterJournal("Boutons", "trois boutons d'un appui", "$jeu, L2 + R2 : ${nom(touche)} = ${t.joinToString(" + ")}", false) }
                .setNegativeButton("Annuler", null).show() }.setNegativeButton("Annuler", null).show() }
    fun libre(choisis: List<String>) { if (choisis.size == 3) { palette(choisis); return }
        val reste = TroisBoutons.BOUTONS.filter { it !in choisis && stdCode(it) != null }
        dialogue().setTitle(listOf("Bouton 1 : fait par L2", "Bouton 2 : fait par R2", "Bouton 3 : fait par la palette")[choisis.size]).setItems(reste.toTypedArray()) { _, i -> libre(choisis + reste[i]) }.setNegativeButton("Annuler", null).show() }
    val prets = TroisBoutons.PRETS.filter { t -> t.all { stdCode(it) != null } }
    dialogue().setTitle("Quels trois boutons d'un coup ?").setItems((prets.map { it.joinToString(" + ") } + "Je choisis les trois").toTypedArray()) { _, k -> if (k < prets.size) palette(prets[k]) else libre(emptyList()) }.setNegativeButton("Annuler", null).show()
}
