package com.vonmi.manetteconfig

import android.content.Context

/**
 * 10.5 : trois boutons avec une seule gâchette tenue (essai), réglés à part pour L2 (0) et pour R2 (1). La gâchette fait le premier, ou reste elle-même ; deux palettes pressées ensemble font les deux autres.
 */
internal object TroisParGachette {
    private val DEUX = listOf("Carré" to "Rond", "Triangle" to "Rond", "Triangle" to "Carré")
    fun soi(g: Int) = if (g == 1) "R2" else "L2"
    fun prets(g: Int): List<List<String>> = listOf(soi(g), "R1", "L1").flatMap { a -> DEUX.map { listOf(a, it.first, it.second) } }
    /** [premier] : 0 si la gâchette reste elle-même. Trois boutons différents, jamais une gâchette sur une palette (fonction pure, testée). */
    fun valide(premier: Int, b: Int, c: Int) = b != c && premier != b && premier != c && ToucheL2.permise(b) && ToucheL2.permise(c) && (premier == 0 || ToucheL2.permise(premier))
}

internal fun MainActivity.choisirTroisParGachette(g: Int, jeu: String) {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    val lues = entreesBoutons(Miroir.remapLu[scufProfile]); if (lues == null) { toast("Je lis les touches : réessaie dans 3 secondes"); lireBoutonsDesProfils(); return }
    val la = lues.filter { it.entree >= 0x11 && it.etat in 0..1 }.map { it.entree }.toSet(); val m = physMap().filterValues { it in la }
    if (m.size < 2) { toast("Identifie d'abord tes palettes sur cet écran"); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val x = TroisParGachette; val soi = x.soi(g)
    fun nom(id: String) = ScufLayout.SLOTS.values.flatten().firstOrNull { it.id == id }?.label ?: "Palette $id"
    fun nomCode(t: Int) = m.entries.firstOrNull { it.value == t }?.let { nom(it.key) } ?: inName(t)
    fun palettes(t: List<String>) { val a = if (t[0] == soi) 0 else stdCode(t[0]) ?: return; val b = stdCode(t[1]) ?: return; val c = stdCode(t[2]) ?: return; if (!x.valide(a, b, c)) { toast("Choisis trois boutons différents"); return }
        val paires = QuatreBoutons.paires(m.keys.toList())
        dialogue().setTitle("${t.joinToString(" + ")} : quelles deux touches ?").setItems(paires.map { "${nom(it.first)} + ${nom(it.second)}" }.toTypedArray()) { _, i -> val (i1, i2) = paires[i]; val t1 = m.getValue(i1); val t2 = m.getValue(i2); val deja = reglesDuJeu(g, jeu)
            val n = QuatreBoutons.regles(deja, t1, b, t2, c); if (n == null) { toast("${ToucheL2.MAX} touches au plus : retires-en d'abord"); return@setItems }
            val autres = PremierBouton.touchees(deja, p.getInt(cleTenu(g, jeu), 0), a, listOf(t1, t2))
            dialogue().setTitle("$soi tenue : ${t.joinToString(" + ")}").setMessage((if (a == 0) "Tiens $soi : elle reste $soi dans le jeu." else "Tiens $soi : le jeu reçoit ${t[0]}, et plus $soi.") + " Presse les deux touches ensemble : ${nom(i1)} fait ${t[1]}, ${nom(i2)} fait ${t[2]}. Lâche tout : tout redevient normal." +
                (if (autres.isEmpty()) "" else "\n\nCes touches de $soi changent aussi :\n" + autres.joinToString("\n") { r -> "• ${nomCode(r.palette)} : ${t[0]} + ${outName(r.action)}" }))
                .setPositiveButton("Installer") { _, _ -> p.edit().apply { if (a == 0) remove(cleTenu(g, jeu)) else putInt(cleTenu(g, jeu), a) }.apply(); garderReglesL2(g, jeu, n); noterJournal("Boutons", "trois boutons avec une gâchette", "$jeu, $soi : ${nom(i1)} et ${nom(i2)} ensemble = ${t.joinToString(" + ")}", false) }
                .setNegativeButton("Annuler", null).show() }.setNegativeButton("Annuler", null).show() }
    fun libre(choisis: List<String>) { if (choisis.size == 3) { palettes(choisis); return }
        val reste = (if (choisis.isEmpty()) listOf(soi) else emptyList()) + TroisBoutons.BOUTONS.filter { it !in choisis && stdCode(it) != null }
        dialogue().setTitle(listOf("Bouton 1 : fait par $soi", "Bouton 2 : fait par la première palette", "Bouton 3 : fait par la deuxième palette")[choisis.size]).setItems(reste.map { if (it == soi) "$soi (elle reste elle-même)" else it }.toTypedArray()) { _, i -> libre(choisis + reste[i]) }.setNegativeButton("Annuler", null).show() }
    val prets = x.prets(g).filter { t -> t.all { it == soi || stdCode(it) != null } }
    dialogue().setTitle("$soi tenue : quels trois boutons ?").setItems((prets.map { it.joinToString(" + ") } + "Je choisis les trois").toTypedArray()) { _, k -> if (k < prets.size) palettes(prets[k]) else libre(emptyList()) }.setNegativeButton("Annuler", null).show()
}
