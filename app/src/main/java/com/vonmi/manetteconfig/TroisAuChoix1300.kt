package com.vonmi.manetteconfig

import android.content.Context

/**
 * 13.0 : un appui, trois boutons (essai), en tenant L2, R2, ou l'une des deux au choix du moment ; remplace l'essai à deux boutons de la 12.9, à la demande du joueur.
 * Une palette ne sort qu'un bouton. Deux façons : deux palettes pressées ensemble, et la gâchette tenue fait le premier bouton ; ou trois palettes ensemble, et la gâchette reste elle-même.
 */
internal object TroisAuChoix {
    val PRETS = listOf("R1", "L1").flatMap { a -> listOf("Carré" to "Rond", "Triangle" to "Rond", "Triangle" to "Carré", "Croix" to "Carré", "Croix" to "Rond", "Croix" to "Triangle").map { listOf(a, it.first, it.second) } }
    /** 0 : L2, 1 : R2, 2 : l'une ou l'autre (fonction pure, testée). */
    fun gachettes(choix: Int): List<Int> = if (choix == 2) listOf(0, 1) else listOf(choix)
    fun nom(choix: Int) = listOf("L2", "R2", "L2 ou R2")[choix]
    fun valide(b: List<Int>) = b.size == 3 && b.toSet().size == 3 && b.all { ToucheL2.permise(it) }
    /** Le bouton que fait la gâchette : le premier avec deux palettes, aucun avec trois (fonction pure, testée). */
    fun role(b: List<Int>, touches: List<Int>) = if (touches.size == 2) b[0] else 0
    /** Les touches de cette gâchette avec ce geste en plus ; null : plus de place, ou deux fois la même palette (fonction pure, testée). */
    fun regles(l: List<RegleL2>, b: List<Int>, touches: List<Int>): List<RegleL2>? { if (touches.size !in 2..3 || touches.toSet().size != touches.size) return null
        return touches.zip(b.takeLast(touches.size)).fold(l as List<RegleL2>?) { n, (t, a) -> n?.let { TroisBoutons.regles(it, t, a) } } }
}

internal fun MainActivity.choisirTroisAuChoix(jeu: String) {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    val lues = entreesBoutons(Miroir.remapLu[scufProfile]); if (lues == null) { toast("Je lis les touches : réessaie dans 3 secondes"); lireBoutonsDesProfils(); return }
    val la = lues.filter { it.entree >= 0x11 && it.etat in 0..1 }.map { it.entree }.toSet(); val m = physMap().filterValues { it in la }
    if (m.size < 2) { toast("Identifie d'abord tes palettes sur cet écran"); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val x = TroisAuChoix
    fun nom(id: String) = ScufLayout.SLOTS.values.flatten().firstOrNull { it.id == id }?.label ?: "Palette $id"
    fun nomCode(t: Int) = m.entries.firstOrNull { it.value == t }?.let { nom(it.key) } ?: inName(t)
    fun installer(choix: Int, t: List<String>, ids: List<String>) { val b = t.map { stdCode(it) ?: return }; val touches = ids.map { m.getValue(it) }
        val prets = x.gachettes(choix).map { g -> g to (x.regles(reglesDuJeu(g, jeu), b, touches) ?: run { toast("${nomG(g)} : ${ToucheL2.MAX} touches au plus, retires-en d'abord"); return }) }
        val role = x.role(b, touches); val qui = x.nom(choix); val faits = ids.zip(t.takeLast(ids.size)).joinToString("\n") { "• ${nom(it.first)} : ${it.second}" }
        val autres = x.gachettes(choix).flatMap { g -> val avant = p.getInt(cleTenu(g, jeu), 0); PremierBouton.touchees(reglesDuJeu(g, jeu), avant, role, touches).map { r -> val o = outName(r.action)
            "• ${nomG(g)}, ${nomCode(r.palette)} : ${if (avant > 0) "${outName(avant)} + $o" else o} devient ${if (role > 0) "${t[0]} + $o" else o}" } }
        dialogue().setTitle("$qui tenue : ${t.joinToString(" + ")}").setMessage("Tiens $qui, puis presse ensemble :\n$faits\n\n" + (if (role > 0) "La gâchette tenue fait ${t[0]} dans le jeu, et plus son action normale." else "La gâchette garde son action normale.") +
            "\nLâche tout : tout redevient normal." + (if (autres.isEmpty()) "" else "\n\nCes touches changent aussi :\n" + autres.joinToString("\n")))
            .setPositiveButton("Installer") { _, _ -> for ((g, n) in prets) { p.edit().apply { if (role == 0) remove(cleTenu(g, jeu)) else putInt(cleTenu(g, jeu), role) }.apply(); garderReglesL2(g, jeu, n) }
                noterJournal("Boutons", "un appui, trois boutons", "$jeu, $qui : ${ids.joinToString(", ") { nom(it) }} = ${t.joinToString(" + ")}", false); toast("$qui : c'est prêt ✔") }
            .setNegativeButton("Annuler", null).show() }
    fun touches(choix: Int, t: List<String>, trois: Boolean) { val paires = QuatreBoutons.paires(m.keys.toList())
        dialogue().setTitle(if (trois) "${t[0]} + ${t[1]} : quelles deux touches ?" else "${t[1]} + ${t[2]} : quelles deux touches ?").setItems(paires.map { "${nom(it.first)} + ${nom(it.second)}" }.toTypedArray()) { _, i -> val deux = listOf(paires[i].first, paires[i].second)
            if (!trois) installer(choix, t, deux) else { val reste = m.keys.toList() - deux.toSet(); dialogue().setTitle("${t[2]} : sur quelle touche ?").setItems(reste.map { nom(it) }.toTypedArray()) { _, j -> installer(choix, t, deux + reste[j]) }.setNegativeButton("Annuler", null).show() } }.setNegativeButton("Annuler", null).show() }
    fun facon(choix: Int, t: List<String>) { if (!x.valide(t.map { stdCode(it) ?: return })) { toast("Choisis trois boutons différents"); return }
        dialogue().setTitle("${t.joinToString(" + ")} : comment ?").setItems(arrayOf("Deux palettes ensemble\nla gâchette tenue fait ${t[0]}", "Trois palettes ensemble\nla gâchette garde son action normale")) { _, i -> if (i == 1 && m.size < 3) toast("Identifie d'abord une troisième palette") else touches(choix, t, i == 1) }.setNegativeButton("Annuler", null).show() }
    fun libre(choix: Int, t: List<String>) { if (t.size == 3) { facon(choix, t); return }; val reste = TroisBoutons.BOUTONS.filter { it !in t && stdCode(it) != null }
        dialogue().setTitle("Bouton ${t.size + 1}" + (if (t.isEmpty()) "" else " (avec ${t.joinToString(" + ")})")).setItems(reste.toTypedArray()) { _, i -> libre(choix, t + reste[i]) }.setNegativeButton("Annuler", null).show() }
    fun boutons(choix: Int) { val prets = x.PRETS.filter { t -> t.all { stdCode(it) != null } }
        dialogue().setTitle("${x.nom(choix)} tenue : quels trois boutons ?").setItems((prets.map { it.joinToString(" + ") } + "Je choisis les trois").toTypedArray()) { _, k -> if (k < prets.size) facon(choix, prets[k]) else libre(choix, emptyList()) }.setNegativeButton("Annuler", null).show() }
    dialogue().setTitle("Un appui, trois boutons : en tenant quoi ?").setItems(arrayOf("L2", "R2", "L2 ou R2 : pareil avec les deux")) { _, i -> boutons(i) }.setNegativeButton("Annuler", null).show()
}
