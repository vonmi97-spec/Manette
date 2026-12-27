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
        // 5.55 : les mêmes combinaisons avec R1 sur L2 seule, R2 seule et les deux (demande de l'utilisateur). Les deux tenues : L2 fait R1 et R2 garde le sprint.
        "fc24" to (0..2).associateWith { quatre("longue passe précise", "passe en profondeur précise", "passe au sol appuyée", "tir enroulé") },
        "cp2077" to mapOf(0 to quatre("recharger", "changer d'arme", "sauter", "s'accroupir, deux fois pour esquiver")),
        "swo" to mapOf(0 to listOf(TouchePrete("P4", "Triangle", "changer le tir du blaster"), TouchePrete("P1", "Rond", "s'accroupir"), TouchePrete("P2", "Bas", "se soigner"))),
        "horizon" to mapOf(0 to listOf(TouchePrete("P3", "R3", "concentration, le temps ralentit"), TouchePrete("P2", "R1", "technique d'arme"), TouchePrete("P4", "Triangle", "grappin"))),
        "got" to mapOf(0 to quatre("munition de Carré", "munition de Triangle", "munition de Croix", "munition de Rond"),
            1 to quatre("posture de la Lune, brutes", "posture du Vent, lanciers", "posture de la Pierre, épéistes", "posture de l'Eau, boucliers")),
        "w3" to mapOf(1 to quatre("Axii, esprit", "Yrden, piège", "Aard, repousser", "Quen, bouclier")),
        "wolong" to mapOf(1 to quatre("sort du Carré", "sort du Triangle", "sort de la Croix", "sort du Rond")),
        "banishers" to mapOf(0 to listOf(TouchePrete("P3", "R1", "coup avec le fusil"))))
    private fun quatre(carre: String, triangle: String, croix: String, rond: String) = listOf(TouchePrete("P3", "Carré", carre), TouchePrete("P4", "Triangle", triangle), TouchePrete("P2", "Croix", croix), TouchePrete("P1", "Rond", rond))
    /** Jeu et gâchettes où la gâchette tenue devient aussi un bouton. */
    val TENUS = (0..2).associate { ("fc24" to it) to "R1" }
    /** Jeux dont le réglage tout prêt remplace les trois cartes, pour que rien ne se contredise. */
    val COMPLETS = setOf("fc24")
    /** Ce qu'il faut régler dans le jeu avant. */
    val NOTES = mapOf("w3" to "À activer d'abord dans le jeu : Options, Jouabilité, lancement rapide des signes. Sans ça, R2 lance le signe tout de suite.")
    /** 5.56, stick droit poussé : les 4 boutons d'action passent sous les palettes, aux mêmes places que partout. */
    val STICK_DROIT = quatre("", "", "", "")
    fun de(jeu: String, g: Int): List<TouchePrete> = if (ToucheL2.estStick(g)) (if (jeu == "f1") emptyList() else STICK_DROIT) else JEUX[jeu]?.get(g).orEmpty()
    fun sens(jeu: String, g: Int, action: String): String? = de(jeu, g).firstOrNull { it.action == action }?.sens?.ifEmpty { null }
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

internal fun cleTout(jeu: String) = "touchesAvantTout_$jeu"
/** Les trois cartes d'un jeu, avec leurs gâchettes devenues boutons : « règles|bouton » trois fois ; 5.59 : « |bouton de R2 » en plus pour les deux tenues. */
internal fun MainActivity.toutesLesCartes(jeu: String): String = (0..2).joinToString("§") { ToucheL2.ecrireTout(reglesDuJeu(it, jeu)) + "|" + tpP().getInt(cleTenu(it, jeu), 0) + (if (it == 2) "|" + tpP().getInt(cleTenu2(jeu), 0) else "") }
internal fun MainActivity.remettreCartes(jeu: String, s: String) { val e = tpP().edit(); for ((g, c) in s.split("§").withIndex()) { if (g > 2) break; val l = ToucheL2.lireTout(c.substringBefore("|")); val b = c.split("|"); val t = b.getOrNull(1)?.toIntOrNull() ?: 0; val t2 = b.getOrNull(2)?.toIntOrNull() ?: 0; if (g == 2) { if (t2 > 0) e.putInt(cleTenu2(jeu), t2) else e.remove(cleTenu2(jeu)) }
        if (l.isEmpty()) e.remove(cleRegles(g, jeu)) else e.putString(cleRegles(g, jeu), ToucheL2.ecrireTout(l)); if (t > 0) e.putInt(cleTenu(g, jeu), t) else e.remove(cleTenu(g, jeu)) }
    e.remove(cleTout(jeu)).apply(); garderReglesL2(2, jeu, reglesDuJeu(2, jeu), garderRole = true) }

/** Boutons à ajouter à la carte de L2 ou de R2. */
internal fun MainActivity.boutonsTouchesPretes(g: Int, jeu: JeuReglage): List<View> { val l = TouchesPretes.de(jeu.id, g); if (l.isEmpty()) return emptyList()
    val v = arrayListOf<View>(); if (ToucheL2.estStick(g) || jeu.id in TouchesPretes.COMPLETS || catalogueDe(jeu.id) == null) v.add(button(if (ToucheL2.estStick(g)) "✨ Les 4 boutons d'action sur les palettes" else "✨ Touches toutes prêtes") { installerTouchesPretes(g, jeu, l) })
    if (!ToucheL2.estStick(g) && jeu.id in TouchesPretes.COMPLETS) { tpP().getString(cleTout(jeu.id), null)?.let { a -> v.add(button("Remettre mes touches d'avant") { remettreCartes(jeu.id, a) }) }; return v }
    val avant = tpP().getString(cleAvant(g, jeu.id), null)
    if (avant != null) v.add(button("Remettre mes touches d'avant") { tpP().edit().remove(cleAvant(g, jeu.id)).apply(); garderReglesL2(g, jeu.id, ToucheL2.lireTout(avant)) })
    return v }

private fun MainActivity.installerTouchesPretes(g: Int, jeu: JeuReglage, l: List<TouchePrete>) { val nom = nomG(g); val stick = ToucheL2.estStick(g); val tenu = TouchesPretes.TENUS[jeu.id to g]; val complet = !stick && jeu.id in TouchesPretes.COMPLETS
    if (ToucheL2.enPlace || tpP().contains("toucheL2Sale")) { toast("Lâche L2 et R2, attends 2 secondes et recommence"); return }
    val t = entreesBoutons(Miroir.remapLu[scufProfile]); if (t == null) { lireBoutonsDesProfils(); toast(texteLecture()); return }
    val x = TouchesPretes.preparer(l, placesPalettes(jeu.id), l.mapNotNull { p -> stdCode(p.action)?.let { p.action to it } }.toMap(), t.associate { it.entree to (if (it.etat == 1) it.sortie else null) })
    if (x.regles.isEmpty()) { dialogue().setTitle(jeu.nom).setMessage(if (x.manque.isEmpty()) "Tes palettes font déjà tout ça." else "Je ne connais pas encore tes palettes : identifie-les d'abord sur cet écran.").setPositiveButton("OK", null).show(); return }
    val lignes = x.pose.joinToString("\n") { "• ${nomSlot(InverserPalettes.autre(it.touche, sensPalettes(jeu.id)))} : ${if (tenu != null) "$tenu + " else ""}${it.action}${if (it.sens.isEmpty()) "" else " (${it.sens})"}" } + (if (x.deja.isEmpty()) "" else "\n\nDéjà en place, je n'y touche pas :\n" + x.deja.joinToString("\n") { "• ${nomSlot(InverserPalettes.autre(it.touche, sensPalettes(jeu.id)))} : ${it.action}" })
    val actuelles = reglesT2(g)
    dialogue().setTitle(if (complet) "${jeu.emoji} Combinaisons" else "${jeu.emoji} ${nomTenu(g).replaceFirstChar { it.uppercase() }}").setMessage(lignes + (if (x.manque.isEmpty()) "" else "\n\nSans palette identifiée, laissé de côté : ${x.manque.joinToString(", ") { it.action }}.") + (if (tenu != null) "\n\nPareil avec L2 seule, R2 seule ou les deux :\n• L2 seule : L2 fait $tenu, plus de défense avec L2\n• R2 seule : R2 fait $tenu, plus de sprint\n• Les deux : L2 fait $tenu et R2 sprinte" else "") + (if (complet) "\n\nTes réglages de L2 seule, de R2 seule et des deux ensemble pour ce jeu sont remplacés. Tu pourras les remettre." else if (actuelles.isEmpty()) "" else "\n\nÇa remplace tes ${actuelles.size} réglages « ${nomTenu(g)} » pour ce jeu. Tu pourras les remettre.") + (TouchesPretes.NOTES[jeu.id]?.takeIf { !stick }?.let { "\n\n⚠ $it" } ?: "") + (if (stick) "\n\n${nomG(g)} au repos, rien ne change." else "\n\nD'après les commandes par défaut du jeu. Sans $nom, rien ne change."))
        .setPositiveButton("Installer") { _, _ ->
            if (complet) { val e = tpP().edit(); if (!tpP().contains(cleTout(jeu.id))) e.putString(cleTout(jeu.id), toutesLesCartes(jeu.id)); e.remove(cleTenu2(jeu.id)); for (k in 0..2) { e.remove(cleRegles(k, jeu.id)).remove(cleTenu(k, jeu.id)); val lk = TouchesPretes.de(jeu.id, k); if (lk.isEmpty()) continue
                val n = TouchesPretes.preparer(lk, placesPalettes(jeu.id), lk.mapNotNull { p -> stdCode(p.action)?.let { p.action to it } }.toMap(), t.associate { it.entree to (if (it.etat == 1) it.sortie else null) }).regles; if (n.isEmpty()) continue
                e.putString(cleRegles(k, jeu.id), ToucheL2.ecrireTout(n)); TouchesPretes.TENUS[jeu.id to k]?.let { stdCode(it) }?.let { e.putInt(cleTenu(k, jeu.id), it) } }; e.apply() }
            else if (actuelles.isNotEmpty() && !tpP().contains(cleAvant(g, jeu.id))) tpP().edit().putString(cleAvant(g, jeu.id), ToucheL2.ecrireTout(actuelles)).apply()
            garderReglesL2(g, jeu.id, x.regles); noterJournal("Boutons", "$nom et touches", "${jeu.id} : touches toutes prêtes installées", false); toast("C'est prêt ✔") }.setNegativeButton("Annuler", null).show() }
