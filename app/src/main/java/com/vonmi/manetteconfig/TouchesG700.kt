package com.vonmi.manetteconfig

/*
 * 7.0 : G1 et G5 servent aussi sans gâchette tenue. G5 tombe sous le pouce droit : elle prend l'action la plus urgente (soin, potion), le pouce gauche garde le déplacement ; G1, sous le pouce gauche, prend le reste.
 * Une action déjà faite par une palette ou un bouton des côtés n'est pas répétée : la suivante de la liste est prise. Une touche G déjà réglée à la main n'est pas remplacée.
 * Touches par défaut relevées chez Magic Game World, USgamer, vulkk, Prima Games, Outsider Gaming, GINX et EA.
 */
internal object TouchesG {
    val TOUCHES = listOf("G5", "G1")
    private fun g5(vararg l: Pair<String, String>) = "G5" to l.toList()
    private fun g1(vararg l: Pair<String, String>) = "G1" to l.toList()
    /** Jeu → touche → actions possibles, la meilleure d'abord. F1 : rien sur G1, le pouce gauche tient le volant. */
    val JEUX: Map<String, Map<String, List<Pair<String, String>>>> = mapOf(
        "dav" to mapOf(g5("Droite" to "potion", "Bas" to "changer d'arme", "Gauche" to "rune suivante"), g1("Bas" to "changer d'arme", "Gauche" to "rune suivante", "Carré" to "attaque légère")),
        "got" to mapOf(g5("Bas" to "se soigner", "Haut" to "face-à-face"), g1("Gauche" to "appeler le cheval", "Haut" to "face-à-face")),
        "w3" to mapOf(g5("Haut" to "consommable 1", "Droite" to "épée d'argent"), g1("Bas" to "consommable 2", "Gauche" to "épée d'acier")),
        "horizon" to mapOf(g5("Haut" to "se soigner", "Droite" to "outil suivant"), g1("Bas" to "utiliser l'outil", "Gauche" to "outil précédent")),
        "cp2077" to mapOf(g5("Haut" to "se soigner", "Droite" to "appeler le véhicule"), g1("Droite" to "appeler le véhicule", "Gauche" to "ouvrir la notification")),
        "swo" to mapOf(g5("Bas" to "se soigner", "Haut" to "sens de Nix"), g1("Droite" to "appeler le speeder", "Gauche" to "équipement")),
        "kcd2" to mapOf(g5("Droite" to "consommables rapides", "Haut" to "carte"), g1("Bas" to "inventaire, tenu : torche", "Gauche" to "armes rapides")),
        "wolong" to mapOf(g5("Haut" to "utiliser l'objet", "Droite" to "objet suivant"), g1("Gauche" to "objet précédent", "Droite" to "objet suivant")),
        "banishers" to mapOf(g5("Bas" to "demi-tour rapide", "Droite" to "suivre la quête"), g1("Droite" to "suivre la quête", "Gauche" to "carte")),
        "nba2k26" to mapOf(g5("Gauche" to "systèmes favoris"), g1("Droite" to "plan offensif")),
        "fc24" to mapOf(g5("Droite" to "plan de jeu, vers la droite"), g1("Gauche" to "plan de jeu, vers la gauche")),
        "f1" to mapOf(g5("Haut" to "écran d'infos")))
    /** Ce que G1 et G5 prennent dans ce jeu ; [prises] : actions déjà faites ailleurs (fonction pure, testée). */
    fun choisir(jeu: String, prises: Set<Int>, actions: Map<String, Int>, libres: Collection<String> = TOUCHES): List<TouchePrete> { val p = prises.toMutableSet(); val r = ArrayList<TouchePrete>()
        for (k in TOUCHES) if (k in libres) JEUX[jeu]?.get(k)?.firstOrNull { (a, _) -> actions[a]?.let { it !in p } == true }?.let { (a, s) -> p.add(actions.getValue(a)); r.add(TouchePrete(k, a, s)) }
        return r }
    fun sens(jeu: String, touche: String, action: String): String? = JEUX[jeu]?.get(touche)?.firstOrNull { it.first == action }?.second
}
