package com.vonmi.manetteconfig

import android.content.Context

/**
 * 12.9 : un appui, deux boutons (essai), en tenant L2, R2, ou l'une des deux au choix du moment. Deux façons :
 * une palette : la gâchette tenue fait le premier bouton, la palette le second ; deux palettes pressées ensemble : une par bouton, et la gâchette reste elle-même.
 */
internal object DeuxBoutons {
    val PRETS = listOf("R1", "L1").flatMap { a -> listOf("Triangle", "Rond", "Carré", "Croix").map { a to it } } + listOf("Carré" to "Rond", "Triangle" to "Rond", "Triangle" to "Carré", "Croix" to "Carré", "Croix" to "Rond", "Croix" to "Triangle")
    /** 0 : L2, 1 : R2, 2 : l'une ou l'autre (fonction pure, testée). */
    fun gachettes(choix: Int): List<Int> = if (choix == 2) listOf(0, 1) else listOf(choix)
    fun nom(choix: Int) = listOf("L2", "R2", "L2 ou R2")[choix]
    fun valide(a: Int, b: Int) = a != b && ToucheL2.permise(a) && ToucheL2.permise(b)
    /** Le bouton que fait la gâchette : le premier avec une palette, aucun avec deux (fonction pure, testée). */
    fun role(a: Int, t2: Int?) = if (t2 == null) a else 0
    /** Les touches de cette gâchette avec ce geste en plus ; [t2] null : une seule palette ; null : plus de place (fonction pure, testée). */
    fun regles(l: List<RegleL2>, a: Int, b: Int, t1: Int, t2: Int?): List<RegleL2>? = if (t2 == null) TroisBoutons.regles(l, t1, b) else QuatreBoutons.regles(l, t1, a, t2, b)
}

internal fun MainActivity.choisirDeuxBoutonsGachette(jeu: String) {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    val lues = entreesBoutons(Miroir.remapLu[scufProfile]); if (lues == null) { toast("Je lis les touches : réessaie dans 3 secondes"); lireBoutonsDesProfils(); return }
    val la = lues.filter { it.entree >= 0x11 && it.etat in 0..1 }.map { it.entree }.toSet(); val m = physMap().filterValues { it in la }
    if (m.isEmpty()) { toast("Identifie d'abord tes palettes sur cet écran"); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val x = DeuxBoutons
    fun nom(id: String) = ScufLayout.SLOTS.values.flatten().firstOrNull { it.id == id }?.label ?: "Palette $id"
    fun nomCode(t: Int) = m.entries.firstOrNull { it.value == t }?.let { nom(it.key) } ?: inName(t)
    fun installer(choix: Int, d: Pair<String, String>, i1: String, i2: String?) { val a = stdCode(d.first) ?: return; val b = stdCode(d.second) ?: return; val t1 = m.getValue(i1); val t2 = i2?.let { m.getValue(it) }
        val prets = x.gachettes(choix).map { g -> g to (x.regles(reglesDuJeu(g, jeu), a, b, t1, t2) ?: run { toast("${nomG(g)} : ${ToucheL2.MAX} touches au plus, retires-en d'abord"); return }) }
        val role = x.role(a, t2); val qui = x.nom(choix)
        val autres = x.gachettes(choix).flatMap { g -> val avant = p.getInt(cleTenu(g, jeu), 0); PremierBouton.touchees(reglesDuJeu(g, jeu), avant, role, listOfNotNull(t1, t2)).map { r -> val o = outName(r.action)
            "• ${nomG(g)}, ${nomCode(r.palette)} : ${if (avant > 0) "${outName(avant)} + $o" else o} devient ${if (role > 0) "${d.first} + $o" else o}" } }
        dialogue().setTitle("$qui tenue : ${d.first} + ${d.second}").setMessage((if (t2 == null) "Tiens $qui, puis appuie sur ${nom(i1)} : le jeu reçoit ${d.first} et ${d.second}.\n\nPendant ce temps, la gâchette tenue fait ${d.first} dans le jeu, et plus son action normale."
            else "Tiens $qui, puis presse ensemble ${nom(i1)} et ${nom(i2!!)} : le jeu reçoit ${d.first} et ${d.second}.\n\nLa gâchette garde son action normale.") + "\nLâche tout : tout redevient normal." + (if (autres.isEmpty()) "" else "\n\nCes touches changent aussi :\n" + autres.joinToString("\n")))
            .setPositiveButton("Installer") { _, _ -> for ((g, n) in prets) { p.edit().apply { if (role == 0) remove(cleTenu(g, jeu)) else putInt(cleTenu(g, jeu), role) }.apply(); garderReglesL2(g, jeu, n) }
                noterJournal("Boutons", "un appui, deux boutons", "$jeu, $qui : ${listOfNotNull(i1, i2).joinToString(" et ") { nom(it) }} = ${d.first} + ${d.second}", false); toast("$qui : c'est prêt ✔") }
            .setNegativeButton("Annuler", null).show() }
    fun touches(choix: Int, d: Pair<String, String>, deux: Boolean) { val t = "${d.first} + ${d.second}"
        if (!deux) { val ids = m.keys.toList(); dialogue().setTitle("$t : sur quelle touche ?").setItems(ids.map { nom(it) }.toTypedArray()) { _, i -> installer(choix, d, ids[i], null) }.setNegativeButton("Annuler", null).show(); return }
        val paires = QuatreBoutons.paires(m.keys.toList()); if (paires.isEmpty()) { toast("Identifie d'abord une deuxième palette"); return }
        dialogue().setTitle("$t : quelles deux touches ?").setItems(paires.map { "${nom(it.first)} + ${nom(it.second)}" }.toTypedArray()) { _, i -> installer(choix, d, paires[i].first, paires[i].second) }.setNegativeButton("Annuler", null).show() }
    fun facon(choix: Int, d: Pair<String, String>) { val a = stdCode(d.first) ?: return; val b = stdCode(d.second) ?: return; if (!x.valide(a, b)) { toast("Choisis deux boutons différents"); return }
        dialogue().setTitle("${d.first} + ${d.second} : comment ?").setItems(arrayOf("Une seule palette\nla gâchette tenue fait ${d.first}", "Deux palettes ensemble\nla gâchette garde son action normale")) { _, i -> touches(choix, d, i == 1) }.setNegativeButton("Annuler", null).show() }
    fun boutons(choix: Int) { val prets = x.PRETS.filter { stdCode(it.first) != null && stdCode(it.second) != null }; val tous = TroisBoutons.BOUTONS.filter { stdCode(it) != null }
        dialogue().setTitle("${x.nom(choix)} tenue : quels deux boutons ?").setItems((prets.map { "${it.first} + ${it.second}" } + "Je choisis les deux").toTypedArray()) { _, k -> if (k < prets.size) facon(choix, prets[k])
            else dialogue().setTitle("Premier bouton").setItems(tous.toTypedArray()) { _, i -> val reste = tous - tous[i]; dialogue().setTitle("${tous[i]} + quel bouton ?").setItems(reste.toTypedArray()) { _, j -> facon(choix, tous[i] to reste[j]) }.setNegativeButton("Annuler", null).show() }.setNegativeButton("Annuler", null).show() }.setNegativeButton("Annuler", null).show() }
    dialogue().setTitle("Un appui, deux boutons : en tenant quoi ?").setItems(arrayOf("L2", "R2", "L2 ou R2 : pareil avec les deux")) { _, i -> boutons(i) }.setNegativeButton("Annuler", null).show()
}
