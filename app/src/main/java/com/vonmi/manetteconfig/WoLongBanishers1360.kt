package com.vonmi.manetteconfig

/*
 * 13.6 : techniques à plusieurs touches de Wo Long: Fallen Dynasty et de Banishers: Ghosts of New Eden, au choix comme pour les autres jeux.
 * Touches par défaut relevées le 26/12/2026 : What If Gaming, Game8 et le manuel de Koei Tecmo (Wo Long) ; DefKey, Capgame Testing, PSNProfiles et le forum Steam du jeu (Banishers). Rien n'a été essayé en jeu.
 */
private val L1 = setOf("L1"); private val R1 = setOf("R1"); private val L2 = setOf("L2"); private val R2 = setOf("R2"); private val L2R2 = setOf("L2", "R2")

internal object TechniquesWoLong : CatalogueTechniques("wolong", "🐅 Techniques de Wo Long") {
    const val SORTS = "Sorts et armes"; const val ARTS = "Arts martiaux et alliés"; const val DEFENSE = "Parade et esprit"; const val VISEE = "Tir et cible"; const val BETE = "Bête divine"
    override val GROUPES = listOf(SORTS, ARTS, DEFENSE, VISEE, BETE)
    override val defense = DEFENSE
    override val PACK = listOf(PackFc(PlaceFc(1), listOf("Carré", "Triangle", "Croix", "Rond", "Haut", "Droite")))
    override val PLACES = PLACES_BASE + mapOf("Haut" to "SAXG", "Droite" to "SAXD", "Bas" to "G1", "Gauche" to "G5")
    override val perteL2 = "L2 seule ne vise plus"; override val perteR2 = "R2 seule ne lance plus de sort et n'interagit plus"; override val gardeR2 = "R2 garde les sorts et le tir"; override val perteDeux = "pas de sort ni de tir pendant ce temps"
    override fun conseilDe(t: TechniqueFc) = when (t.groupe) { SORTS -> "Garde R2 appuyée, puis le bouton. Les sorts se rangent sur les quatre boutons dans le menu du personnage."; ARTS -> "Un art martial coûte de l'esprit : garde de quoi parer."; BETE -> "La jauge de la bête doit être pleine."; else -> "" }
    override val TOUTES: List<TechniqueFc> = listOf(
        t(SORTS, "Sort du Carré", "R2 + Carré", R2, "Carré"), t(SORTS, "Sort du Triangle", "R2 + Triangle", R2, "Triangle"), t(SORTS, "Sort de la Croix", "R2 + Croix", R2, "Croix"), t(SORTS, "Sort du Rond", "R2 + Rond", R2, "Rond"),
        t(SORTS, "Changer d'arme de mêlée", "R2 + Haut", R2, "Haut"), t(SORTS, "Changer d'arme de mêlée, l'autre sens", "R2 + Bas", R2, "Bas"), t(SORTS, "Changer d'arme à distance", "R2 + Droite", R2, "Droite"), t(SORTS, "Changer d'arme à distance, l'autre sens", "R2 + Gauche", R2, "Gauche"),
        t(ARTS, "Art martial 1", "R1 + Carré", R1, "Carré"), t(ARTS, "Art martial 2", "R1 + Triangle", R1, "Triangle"), t(ARTS, "Encourager l'allié 1", "R1 + Haut", R1, "Haut"), t(ARTS, "Encourager l'allié 2", "R1 + Bas", R1, "Bas"),
        t(DEFENSE, "Contre avec changement d'arme", "R1 + Rond", R1, "Rond"), t(DEFENSE, "Parade en gardant la garde", "L1 + Rond", L1, "Rond"), t(DEFENSE, "Parer un coup critique rouge", "Rond juste avant l'impact : il ne s'esquive pas"),
        t(DEFENSE, "Coup fatal", "Vide sa jauge d'esprit, puis Triangle"), t(DEFENSE, "Coup fatal par surprise", "Approche par derrière sans être vu, puis Triangle"), t(DEFENSE, "Vider son esprit", "Carré pour remplir ta jauge, puis Triangle"),
        t(VISEE, "Tirer", "L2 + R2", L2R2), t(VISEE, "Zoomer en visant", "L2 + R3", L2, "R3"), t(VISEE, "Changer de cible", "R3, puis stick droit bref à gauche ou à droite"),
        t(BETE, "Appeler la bête divine", "Triangle et Rond en même temps"), t(BETE, "Se renforcer avec la bête divine", "Carré et Croix en même temps"))
}

internal object TechniquesBanishers : CatalogueTechniques("banishers", "👻 Techniques de Banishers") {
    const val FUSIL = "Fusil"; const val RED = "Red"; const val ANTEA = "Antea"; const val DUO = "Passer de Red à Antea"; const val DEFENSE = "Défense et cible"
    override val GROUPES = listOf(FUSIL, RED, ANTEA, DUO, DEFENSE)
    override val defense = DEFENSE
    override val PACK = listOf(PackFc(PlaceFc(0), listOf("R1")))
    override val PLACES = PLACES_BASE + mapOf("R1" to "P3")
    override val perteL2 = "L2 seule ne vise plus au fusil"; override val perteR2 = "R2 seule ne fait plus l'attaque lourde"; override val gardeR2 = "R2 garde l'attaque lourde et le tir"; override val perteDeux = "R2 ne frappe plus et ne tire plus pendant ce temps"
    override fun conseilDe(t: TechniqueFc) = when (t.groupe) { ANTEA -> "Avec Antea seulement. Ses pouvoirs arrivent avec l'histoire et se rechargent entre deux."; DUO -> "À débloquer dans l'écran d'évolution."; else -> "" }
    override val TOUTES: List<TechniqueFc> = listOf(
        t(FUSIL, "Tirer au fusil", "L2 + R2", L2R2), t(FUSIL, "Coup avec le fusil", "L2 + R1", L2, "R1"),
        t(RED, "Attaque légère chargée", "R1 tenu"), t(RED, "Attaque lourde chargée", "R2 tenue"), t(RED, "Bannissement", "Croix quand la jauge est pleine"),
        t(ANTEA, "Bond vers l'ennemi", "L1 en visant un ennemi"), t(ANTEA, "Explosion autour d'elle", "R2, à tenir pour plus de dégâts", doute = true), t(ANTEA, "Piège", "L2, à tenir pour choisir où"),
        t(DUO, "Assaut", "Stick gauche en avant et Rond, puis Triangle tout de suite"), t(DUO, "Changement dévastateur", "R1 trois fois, puis Triangle tout de suite"),
        t(DEFENSE, "Attaque après parade", "L1 au bon moment, puis R1"), t(DEFENSE, "Esquive dirigée", "Rond + stick gauche"), t(DEFENSE, "Demi-tour rapide", "Bas"), t(DEFENSE, "Verrouiller la cible", "R3"))
}
