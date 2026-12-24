package com.vonmi.manetteconfig

/*
 * 6.3 : techniques à plusieurs touches de Dragon Age: The Veilguard, The Witcher 3 et Horizon Forbidden West, au choix comme pour FC 24 et 2K26.
 * Touches par défaut relevées chez GINX, le relevé des arbres de compétences de Veilguard, witcher3.sbs, Game8, PowerPyx, StrategyWiki et Outsider Gaming.
 */
private val L1 = setOf("L1"); private val R1 = setOf("R1"); private val L2 = setOf("L2"); private val R2 = setOf("R2"); private val L2R2 = setOf("L2", "R2")

internal object TechniquesDav : CatalogueTechniques("dav", "🐉 Techniques de Dragon Age") {
    const val CAPACITES = "Capacités et compagnons"; const val VOLEUR = "Voleur"; const val GUERRIER = "Guerrier"; const val MAGE = "Mage"; const val COMMUN = "Pour toutes les classes"
    override val GROUPES = listOf(CAPACITES, VOLEUR, GUERRIER, MAGE, COMMUN)
    override val defense = COMMUN; override val CLASSES = listOf(VOLEUR, GUERRIER, MAGE)
    override val PACK = listOf(PackFc(PlaceFc(0), listOf("Haut", "Gauche", "Bas", "Droite", "Carré", "Croix", "Rond", "Triangle")), PackFc(PlaceFc(1), listOf("Carré", "Croix"), VOLEUR), PackFc(PlaceFc(1), listOf("Triangle", "Carré"), MAGE))
    override val PLACES = PLACES_BASE + mapOf("Haut" to "P2", "Gauche" to "P1", "Bas" to "P3", "Droite" to "P4")
    override val perteL2 = "L2 seule n'ouvre plus les raccourcis de capacités"; override val perteR2 = "R2 seule ne tire plus"; override val gardeR2 = "R2 tire toujours"; override val perteDeux = "R2 ne tire plus pendant ce temps"
    override fun conseilDe(t: TechniqueFc) = if (t.groupe in listOf(VOLEUR, GUERRIER, MAGE)) "À débloquer dans ton arbre de compétences. Certaines demandent une arme ou une spécialisation." else ""
    override val TOUTES: List<TechniqueFc> = listOf(
        t(CAPACITES, "Ta capacité 1", "L2 + Carré", L2, "Carré"), t(CAPACITES, "Ta capacité 2", "L2 + Croix", L2, "Croix"), t(CAPACITES, "Ta capacité 3", "L2 + Rond", L2, "Rond"), t(CAPACITES, "Rune choisie", "L2 + Triangle", L2, "Triangle"), t(CAPACITES, "Capacité ultime", "L3 + R3 en même temps"),
        t(CAPACITES, "Compagnon 1, capacité 1", "L2 + Haut", L2, "Haut"), t(CAPACITES, "Compagnon 1, capacité 2", "L2 + Gauche", L2, "Gauche"), t(CAPACITES, "Compagnon 1, capacité 3", "L2 + R2", L2R2),
        t(CAPACITES, "Compagnon 2, capacité 1", "L2 + Bas", L2, "Bas"), t(CAPACITES, "Compagnon 2, capacité 2", "L2 + Droite", L2, "Droite"), t(CAPACITES, "Compagnon 2, capacité 3", "L2 + R1", L2, "R1"),
        t(VOLEUR, "Flèche explosive", "R2 + Carré", R2, "Carré"), t(VOLEUR, "Tir bondissant", "R2 + Croix", R2, "Croix"), t(VOLEUR, "Attaque après double esquive", "Rond, puis Rond, puis Carré ou Triangle"), t(VOLEUR, "Riposte", "L1 au bon moment, puis Carré ou Triangle"),
        t(VOLEUR, "Final décisif", "Carré quatre fois, puis Triangle"), t(VOLEUR, "Pas de danse du duelliste", "Carré, un court temps, puis Carré"),
        t(GUERRIER, "Renvoi du bouclier", "R2, puis Triangle quand il revient"), t(GUERRIER, "Lames après double esquive", "Rond, puis Rond, puis Carré ou Triangle"), t(GUERRIER, "Contrecoup", "L1 au bon moment, puis Carré ou Triangle"),
        t(GUERRIER, "Tonnerre roulant", "Carré tenu, puis Carré ou Triangle"), t(GUERRIER, "Arc de destruction", "L3 en courant, puis Carré, puis Carré ou Triangle"),
        t(MAGE, "Explosion mentale", "L1 + Triangle", L1, "Triangle"), t(MAGE, "Pensées canalisées", "L1 + Carré", L1, "Carré"), t(MAGE, "Âme brûlée", "R2 + Triangle", R2, "Triangle"), t(MAGE, "Déferlante de mort", "R2 + Carré", R2, "Carré"),
        t(MAGE, "Frappe après double esquive", "Rond, puis Rond, puis Carré ou Triangle"), t(MAGE, "Lame spirituelle", "Carré trois fois, puis Triangle"), t(MAGE, "Tir de retour", "L1 au bon moment, puis Carré ou Triangle"), t(MAGE, "Rafale du Voile", "Carré quatre fois, puis Carré tenu"),
        t(MAGE, "Assaut au bâton", "Carré, puis Carré, puis Carré tenu"), t(MAGE, "Chevalier des bâtons", "Carré, puis Carré, puis Triangle"),
        t(COMMUN, "Attaque en courant", "L3 en marchant, puis Carré ou Triangle"), t(COMMUN, "Attaque sautée", "Croix, puis Carré ou Triangle en l'air"), t(COMMUN, "Changer de cible", "R3, puis stick droit bref à gauche ou à droite"))
}

internal object TechniquesW3 : CatalogueTechniques("w3", "🐺 Techniques de The Witcher 3") {
    const val SIGNES = "Signes"; const val RENFORCES = "Signes renforcés"; const val DEFENSE = "Défense"; const val AUTRES = "Cheval et autres"
    override val GROUPES = listOf(SIGNES, RENFORCES, DEFENSE, AUTRES)
    override val defense = DEFENSE; override val aPart = RENFORCES
    override val PACK = listOf(PackFc(PlaceFc(1), listOf("Croix", "Triangle", "Rond", "Carré", "L2"))); override val PLACES = PLACES_BASE + ("L2" to "SAXG")
    override val notePack = "À activer d'abord dans le jeu : Options, Jouabilité, lancement rapide des signes."
    override val perteL2 = "L2 seule ne pare plus et n'active plus les sens de sorceleur"; override val perteR2 = "R2 seule ne lance plus de signe"; override val gardeR2 = "R2 garde les signes"; override val perteDeux = "pas de signe pendant ce temps"
    private const val RAPIDE = "À activer d'abord dans le jeu : Options, Jouabilité, lancement rapide des signes."
    override fun conseilDe(t: TechniqueFc) = when (t.groupe) { SIGNES -> RAPIDE; RENFORCES -> "$RAPIDE La version renforcée doit être apprise et équipée. Garde R2 et le bouton appuyés."; else -> "" }
    override val TOUTES: List<TechniqueFc> = listOf(
        t(SIGNES, "Aard, repousser", "R2 + Croix", R2, "Croix"), t(SIGNES, "Yrden, piège", "R2 + Triangle", R2, "Triangle"), t(SIGNES, "Igni, feu", "R2 + L2", R2, "L2"), t(SIGNES, "Quen, bouclier", "R2 + Rond", R2, "Rond"), t(SIGNES, "Axii, esprit", "R2 + Carré", R2, "Carré"),
        t(RENFORCES, "Aard renforcé", "R2 + Croix tenu", R2, "Croix"), t(RENFORCES, "Yrden renforcé", "R2 + Triangle tenu", R2, "Triangle"), t(RENFORCES, "Igni renforcé", "R2 + L2 tenue", R2, "L2"), t(RENFORCES, "Quen renforcé", "R2 + Rond tenu", R2, "Rond"), t(RENFORCES, "Axii renforcé", "R2 + Carré tenu", R2, "Carré"),
        t(DEFENSE, "Contre-attaque et frappe", "L2 au moment du coup, puis Carré ou Triangle"), t(DEFENSE, "Esquive courte dirigée", "Rond + stick gauche"), t(DEFENSE, "Roulade dirigée", "Croix + stick gauche"),
        t(AUTRES, "Galoper", "Croix, puis Croix tenu"), t(AUTRES, "Viser avec l'arbalète ou une bombe", "R1 + stick droit pour viser, puis relâche", R1), t(AUTRES, "Méditer sans passer par le menu", "L1 + Carré", L1, "Carré", doute = true))
}

internal object TechniquesHorizon : CatalogueTechniques("horizon", "🏹 Techniques de Horizon") {
    const val VISEE = "En visant"; const val LANCE = "Combos à la lance"; const val DEPLACE = "Déplacements"; const val FOCUS = "Focus et bravoure"
    override val GROUPES = listOf(VISEE, LANCE, DEPLACE, FOCUS)
    override val defense = DEPLACE
    override val PACK = listOf(PackFc(PlaceFc(0), listOf("R3", "R1", "Triangle", "Gauche", "Droite")))
    override val PLACES = PLACES_BASE + mapOf("R3" to "P3", "R1" to "P2", "Gauche" to "SAXG", "Droite" to "SAXD")
    override val perteL2 = "L2 seule ne vise plus"; override val perteR2 = "R2 seule ne tire plus et ne frappe plus fort"; override val gardeR2 = "R2 garde son rôle"; override val perteDeux = "R2 ne tire plus pendant ce temps"
    override fun conseilDe(t: TechniqueFc) = if (t.groupe == LANCE) "À débloquer dans l'arbre Guerrier. « Un temps » : une courte pause entre deux appuis." else ""
    override val TOUTES: List<TechniqueFc> = listOf(
        t(VISEE, "Tirer", "L2 + R2", L2R2), t(VISEE, "Technique d'arme", "L2 + R1", L2, "R1"), t(VISEE, "Concentration, le temps ralentit", "L2 + R3", L2, "R3"), t(VISEE, "Grappin de traction", "L2 + Triangle", L2, "Triangle"),
        t(VISEE, "Technique d'arme précédente", "L2 + Gauche", L2, "Gauche"), t(VISEE, "Technique d'arme suivante", "L2 + Droite", L2, "Droite"),
        t(LANCE, "Brise-garde", "R1, puis R1, puis R2"), t(LANCE, "Guerrière nora", "R1 trois fois, puis R2"), t(LANCE, "Entaille aérienne", "R1, puis R2"), t(LANCE, "Bond en arrière", "R1, puis R2 tenue"), t(LANCE, "Bond par-dessus", "R1, puis R2 tenue + stick gauche en avant"),
        t(LANCE, "Destructrice", "R1, un temps, puis R1 quatre fois"), t(LANCE, "Faux tournoyante", "R1, puis R1, un temps, puis R1, puis R1"), t(LANCE, "Décharge d'énergie", "R1 trois fois, un temps, puis R1"), t(LANCE, "Explosion résonante", "R2 quand la lance brille, puis L2 + R2 à l'arc"),
        t(DEPLACE, "Glissade", "L3 pour courir, puis Carré"), t(DEPLACE, "S'accrocher au grappin", "Croix, puis Croix en l'air"), t(DEPLACE, "Se propulser au grappin", "Croix en l'air, puis Rond pendant la traction"), t(DEPLACE, "Planer", "Croix, puis Carré en l'air"),
        t(FOCUS, "Marquer une machine", "R3, puis R2"), t(FOCUS, "Marquer une pièce de la machine", "R3, puis Triangle"), t(FOCUS, "Suivre une trajectoire", "R3, puis R1"), t(FOCUS, "Sursaut de bravoure", "L1 + R1", L1, "R1"))
}
