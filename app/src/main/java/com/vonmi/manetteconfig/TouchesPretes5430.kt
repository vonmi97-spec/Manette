package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 5.43 : touches L2 / R2 toutes prêtes. Pour un jeu, l'appli propose quoi mettre sur les palettes pendant que L2 (0) ou R2 (1) est tenue, d'après les commandes par défaut du jeu.
 * Rien ne s'installe sans confirmation, et les touches d'avant se remettent d'un appui.
 */
internal class TouchePrete(val touche: String, val action: String, val sens: String)
internal class Preparation(val regles: List<RegleL2>, val pose: List<TouchePrete>, val manque: List<TouchePrete>, val deja: List<TouchePrete>)

internal object TouchesPretes {
    /** Dragon Age : L2 + flèches = capacités des compagnons. Palettes de gauche : premier compagnon ; de droite : second. */
    val JEUX: Map<String, Map<Int, List<TouchePrete>>> = mapOf("dav" to mapOf(0 to listOf(
        TouchePrete("P2", "Haut", "compagnon 1, capacité 1"), TouchePrete("P1", "Gauche", "compagnon 1, capacité 2"),
        TouchePrete("P3", "Bas", "compagnon 2, capacité 1"), TouchePrete("P4", "Droite", "compagnon 2, capacité 2"))),
        // 5.44, NBA 2K26 : L2 = défense serrée ou poste ; les 4 boutons d'action passent sous les doigts, le pouce reste sur le stick droit
        "nba2k26" to mapOf(0 to listOf(
            TouchePrete("P3", "Carré", "vol, ou tir en attaque"), TouchePrete("P4", "Triangle", "contre et rebond, ou lob en attaque"),
            TouchePrete("P2", "Croix", "changer de joueur, ou passe en attaque"), TouchePrete("P1", "Rond", "provoquer le passage en force, ou passe à terre en attaque"))),
        // 5.45 : mêmes places partout pour les 4 boutons d'action (P3 Carré, P4 Triangle, P2 Croix, P1 Rond). F1 (pouce droit déjà libre) et Kingdom Come 2 (rien de prévu avec L2 ou R2 tenue) : rien à préparer.
        "fc24" to mapOf(0 to quatre("tacle glissé, ou centre en attaque", "sortie du gardien, ou passe en profondeur", "contenir, ou passe en attaque", "tacle debout, ou tir en attaque")),
        "cp2077" to mapOf(0 to quatre("recharger", "changer d'arme", "sauter", "s'accroupir, deux fois pour esquiver")),
        "swo" to mapOf(0 to listOf(TouchePrete("P4", "Triangle", "changer le tir du blaster"), TouchePrete("P1", "Rond", "s'accroupir"), TouchePrete("P2", "Bas", "se soigner"))),
        "horizon" to mapOf(0 to listOf(TouchePrete("P3", "R3", "concentration, le temps ralentit"), TouchePrete("P2", "R1", "technique d'arme"), TouchePrete("P4", "Triangle", "grappin"))),
        "got" to mapOf(0 to quatre("munition de Carré", "munition de Triangle", "munition de Croix", "munition de Rond"),
            1 to quatre("posture de la Lune, brutes", "posture du Vent, lanciers", "posture de la Pierre, épéistes", "posture de l'Eau, boucliers")),
        "w3" to mapOf(1 to quatre("signe de Carré", "signe de Triangle", "signe de Croix", "signe de Rond")))
    private fun quatre(carre: String, triangle: String, croix: String, rond: String) = listOf(TouchePrete("P3", "Carré", carre), TouchePrete("P4", "Triangle", triangle), TouchePrete("P2", "Croix", croix), TouchePrete("P1", "Rond", rond))
    /** Ce qu'il faut régler dans le jeu avant. */
    val NOTES = mapOf("w3" to "À activer d'abord dans le jeu : Options, Jouabilité, lancement rapide des signes. Sans ça, R2 lance le signe tout de suite.")
    fun de(jeu: String, g: Int): List<TouchePrete> = JEUX[jeu]?.get(g).orEmpty()
    fun sens(jeu: String, g: Int, action: String): String? = de(jeu, g).firstOrNull { it.action == action }?.sens
    /**
     * [codes] : touche du dessin → code ; [actions] : nom → code ; [base] : ce que chaque code fait sans gâchette.
     * 5.44 : une palette qui fait déjà une des actions voulues la garde (pas de règle, l'habitude reste) ; les autres actions vont à leur palette, ou à une palette libre si la leur est prise (fonction pure, testée).
     */
    fun preparer(l: List<TouchePrete>, codes: Map<String, Int>, actions: Map<String, Int>, base: Map<Int, Int?>): Preparation {
        val libres = l.map { it.touche }.filter { codes[it] in base }.toMutableList(); val deja = ArrayList<TouchePrete>(); val pose = ArrayList<TouchePrete>()
        for (t in l) { val a = actions[t.action] ?: continue; val p = (listOf(t.touche) + libres).firstOrNull { it in libres && base[codes[it]] == a } ?: continue; libres.remove(p); deja.add(TouchePrete(p, t.action, t.sens)) }
        val reste = l.filter { t -> t.action in actions && deja.none { it.action == t.action } }; val attente = ArrayList<TouchePrete>()
        for (t in reste) if (libres.remove(t.touche)) pose.add(t) else attente.add(t)
        val manque = ArrayList(l.filter { it.action !in actions })
        for (t in attente) { val p = libres.removeFirstOrNull(); if (p == null) manque.add(t) else pose.add(TouchePrete(p, t.action, t.sens)) }
        return Preparation(pose.map { RegleL2(codes.getValue(it.touche), actions.getValue(it.action)) }, pose, manque, deja) }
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
    val lignes = x.pose.joinToString("\n") { "• ${nomSlot(it.touche)} : ${it.action} (${it.sens})" } + (if (x.deja.isEmpty()) "" else "\n\nDéjà en place, je n'y touche pas :\n" + x.deja.joinToString("\n") { "• ${nomSlot(it.touche)} : ${it.action}" })
    val actuelles = reglesT2(g)
    dialogue().setTitle("${jeu.emoji} $nom tenue").setMessage(lignes + (if (x.manque.isEmpty()) "" else "\n\nSans palette identifiée, laissé de côté : ${x.manque.joinToString(", ") { it.action }}.") + (if (actuelles.isEmpty()) "" else "\n\nÇa remplace tes ${actuelles.size} réglages de $nom pour ce jeu. Tu pourras les remettre.") + (TouchesPretes.NOTES[jeu.id]?.let { "\n\n⚠ $it" } ?: "") + "\n\nD'après les commandes par défaut du jeu. Sans $nom, rien ne change.")
        .setPositiveButton("Installer") { _, _ -> if (actuelles.isNotEmpty() && !tpP().contains(cleAvant(g, jeu.id))) tpP().edit().putString(cleAvant(g, jeu.id), ToucheL2.ecrireTout(actuelles)).apply()
            garderReglesL2(g, jeu.id, x.regles); noterJournal("Boutons", "$nom et touches", "${jeu.id} : touches toutes prêtes installées", false); toast("C'est prêt ✔") }.setNegativeButton("Annuler", null).show() }
