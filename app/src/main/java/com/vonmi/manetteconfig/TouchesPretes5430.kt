package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 5.43 : touches L2 / R2 toutes prêtes. Pour un jeu, l'appli propose quoi mettre sur les palettes pendant que L2 (0) ou R2 (1) est tenue, d'après les commandes par défaut du jeu.
 * Rien ne s'installe sans confirmation, et les touches d'avant se remettent d'un appui.
 */
internal class TouchePrete(val touche: String, val action: String, val sens: String)
internal class Preparation(val regles: List<RegleL2>, val manque: List<TouchePrete>, val deja: List<TouchePrete>)

internal object TouchesPretes {
    /** Dragon Age : L2 + flèches = capacités des compagnons. Palettes de gauche : premier compagnon ; de droite : second. */
    val JEUX: Map<String, Map<Int, List<TouchePrete>>> = mapOf("dav" to mapOf(0 to listOf(
        TouchePrete("P2", "Haut", "compagnon 1, capacité 1"), TouchePrete("P1", "Gauche", "compagnon 1, capacité 2"),
        TouchePrete("P3", "Bas", "compagnon 2, capacité 1"), TouchePrete("P4", "Droite", "compagnon 2, capacité 2"))))
    fun de(jeu: String, g: Int): List<TouchePrete> = JEUX[jeu]?.get(g).orEmpty()
    fun sens(jeu: String, g: Int, action: String): String? = de(jeu, g).firstOrNull { it.action == action }?.sens
    /** [codes] : touche du dessin → code ; [actions] : nom → code ; [base] : ce que chaque code fait sans gâchette. Une palette qui fait déjà l'action n'a pas besoin de règle (fonction pure, testée). */
    fun preparer(l: List<TouchePrete>, codes: Map<String, Int>, actions: Map<String, Int>, base: Map<Int, Int?>): Preparation {
        val r = ArrayList<RegleL2>(); val manque = ArrayList<TouchePrete>(); val deja = ArrayList<TouchePrete>()
        for (t in l) { val c = codes[t.touche]; val a = actions[t.action]; if (c == null || a == null || c !in base) manque.add(t) else if (base[c] == a) deja.add(t) else r.add(RegleL2(c, a)) }
        return Preparation(r, manque, deja) }
}
private fun MainActivity.tpP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun cleAvant(g: Int, jeu: String) = "touchesAvant${g}_$jeu"

/** Boutons à ajouter à la carte de L2 ou de R2. */
internal fun MainActivity.boutonsTouchesPretes(g: Int, jeu: JeuReglage): List<View> { val l = TouchesPretes.de(jeu.id, g); if (l.isEmpty()) return emptyList()
    val v = arrayListOf<View>(button("✨ Touches toutes prêtes") { installerTouchesPretes(g, jeu, l) }); val avant = tpP().getString(cleAvant(g, jeu.id), null)
    if (avant != null) v.add(button("Remettre mes touches d'avant") { tpP().edit().remove(cleAvant(g, jeu.id)).apply(); garderReglesL2(g, jeu.id, ToucheL2.lireTout(avant)) })
    return v }

private fun MainActivity.installerTouchesPretes(g: Int, jeu: JeuReglage, l: List<TouchePrete>) { val nom = if (g == 0) "L2" else "R2"
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (ToucheL2.enPlace || tpP().contains("toucheL2Sale")) { toast("Lâche L2 et R2, attends 2 secondes et recommence"); return }
    val t = entreesBoutons(Miroir.remapLu[scufProfile]); if (t == null) { lireBoutonsDesProfils(); toast("Je lis les touches : réessaie dans 3 secondes"); return }
    val x = TouchesPretes.preparer(l, physMap(), l.mapNotNull { p -> stdCode(p.action)?.let { p.action to it } }.toMap(), t.associate { it.entree to (if (it.etat == 1) it.sortie else null) })
    if (x.regles.isEmpty()) { dialogue().setTitle(jeu.nom).setMessage(if (x.manque.isEmpty()) "Tes palettes font déjà tout ça." else "Je ne connais pas encore tes palettes : identifie-les d'abord sur cet écran.").setPositiveButton("OK", null).show(); return }
    val lignes = l.filter { it !in x.manque }.joinToString("\n") { "• ${nomSlot(it.touche)} : ${it.sens} (${it.action})" }
    val actuelles = reglesT2(g)
    dialogue().setTitle("${jeu.emoji} $nom tenue").setMessage(lignes + (if (x.manque.isEmpty()) "" else "\n\nPas identifiées, laissées de côté : ${x.manque.joinToString(", ") { nomSlot(it.touche) }}.") + (if (actuelles.isEmpty()) "" else "\n\nÇa remplace tes ${actuelles.size} réglages de $nom pour ce jeu. Tu pourras les remettre.") + "\n\nD'après les commandes par défaut du jeu. Sans $nom, rien ne change.")
        .setPositiveButton("Installer") { _, _ -> if (actuelles.isNotEmpty() && !tpP().contains(cleAvant(g, jeu.id))) tpP().edit().putString(cleAvant(g, jeu.id), ToucheL2.ecrireTout(actuelles)).apply()
            garderReglesL2(g, jeu.id, x.regles); noterJournal("Boutons", "$nom et touches", "${jeu.id} : touches toutes prêtes installées", false); toast("C'est prêt ✔") }.setNegativeButton("Annuler", null).show() }
