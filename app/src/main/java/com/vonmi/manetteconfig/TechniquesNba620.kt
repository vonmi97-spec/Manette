package com.vonmi.manetteconfig

/*
 * 6.2 : les techniques à plusieurs touches de NBA 2K26, au choix comme celles de FC 24. Beaucoup se font avec L2 ou R2 et un stick : rien à régler, l'appli rappelle le geste.
 * Touches relevées chez 2K, HoopsGamers, Deltia's Gaming et Magic Game World. Directions du stick droit : balle en main droite, vers le panier en haut.
 */
internal object TechniquesNba : CatalogueTechniques("nba2k26", "🏀 Techniques de NBA 2K26") {
    const val TIRS = "Tirs et dunks"; const val PASSES = "Passes et écrans"; const val DRIBBLE = "Dribbles"; const val POSTE = "Jeu au poste"; const val DEF = "Défense"
    override val GROUPES = listOf(TIRS, PASSES, DRIBBLE, POSTE, DEF)
    override val defense = DEF
    override val PACK = listOf(PackFc(PlaceFc(0), listOf("Carré", "Triangle", "Croix", "Rond")), PackFc(PlaceFc(1), listOf("Carré", "Triangle", "Croix", "Rond")))
    override val perteL2 = "L2 seule ne fait plus ni le poste ni la défense serrée"
    override fun conseilDe(t: TechniqueFc) = if ("stick droit" in t.touches) "Directions pour la balle en main droite : inverse gauche et droite si elle est en main gauche." else ""
    private val L1 = setOf("L1"); private val R1 = setOf("R1"); private val L2 = setOf("L2"); private val R2 = setOf("R2"); private val L2R2 = setOf("L2", "R2")
    override val TOUTES: List<TechniqueFc> = listOf(
        t(TIRS, "Dunk", "R2 + Carré", R2, "Carré"), t(TIRS, "Dunk à deux mains", "R2 + stick droit tenu en haut", R2), t(TIRS, "Dunk main forte ou main faible", "R2 + stick droit tenu à droite ou à gauche", R2), t(TIRS, "Dunk spectaculaire", "R2 + stick droit tenu en bas", R2),
        t(TIRS, "Eurostep", "Carré, puis Carré + stick gauche vers la main faible"), t(TIRS, "Layup en berceau", "Carré, puis Carré + stick gauche vers la main du ballon"), t(TIRS, "Petit saut ou recul avant le tir", "R2 + stick droit dans le sens du saut", R2),
        t(TIRS, "Vrille avant le tir", "R2 + Carré, puis Carré", R2, "Carré"), t(TIRS, "Changer de tir en l'air", "Carré, puis Carré en l'air"), t(TIRS, "Passer sous le défenseur", "Carré bref (feinte), puis Carré avant la fin de la feinte"),
        t(PASSES, "Passe spectaculaire ou enroulée", "Rond, puis Rond + stick gauche vers le coéquipier", doute = true), t(PASSES, "Alley-oop", "Triangle, puis Triangle + stick gauche vers le coéquipier"), t(PASSES, "Alley-oop pour soi", "Triangle, puis Triangle + stick gauche vers le panier"),
        t(PASSES, "Demander un alley-oop, sans ballon", "Triangle, puis Triangle"), t(PASSES, "Feinte de passe", "Triangle + Rond en même temps"), t(PASSES, "Passe en suspension", "Carré + Croix en même temps"),
        t(PASSES, "Passe au stick", "R1 + stick droit vers le coéquipier, puis relâche", R1), t(PASSES, "Passe par icône", "R1, puis le bouton affiché sur le coéquipier"), t(PASSES, "Écran : choisir le côté", "L1 + stick gauche du côté voulu", L1), t(PASSES, "Écran : rouler ou s'écarter", "L1 + R1", L1, "R1"),
        t(DRIBBLE, "Hésitation avec départ", "R2 + stick droit bref à droite", R2), t(DRIBBLE, "Crossover d'attaque", "R2 + stick droit bref en haut à gauche", R2), t(DRIBBLE, "Crossover d'échappée", "R2 + stick droit bref à gauche", R2), t(DRIBBLE, "Crossover avec recul", "R2 + stick droit bref en bas", R2),
        t(DRIBBLE, "Dribble dans le dos lancé", "R2 + stick droit bref en bas à gauche", R2), t(DRIBBLE, "Combo de déséquilibre", "R2 + stick droit bref en haut", R2, doute = true),
        t(DRIBBLE, "Triple menace : hésitation", "R2 + stick droit bref en haut", R2), t(DRIBBLE, "Triple menace : départ", "R2 + stick droit bref à gauche ou à droite", R2, doute = true), t(DRIBBLE, "Triple menace : recul", "R2 + stick droit bref en bas", R2),
        t(DRIBBLE, "Triple menace : sortie en vrille", "R2 + stick droit tourné comme une montre", R2), t(DRIBBLE, "Triple menace : sortie croisée", "R2 + stick droit tourné à l'envers d'une montre", R2),
        t(POSTE, "Tir fétiche", "L2 + stick droit tenu en haut", L2), t(POSTE, "Crochet", "L2 + stick droit tenu en haut à gauche ou en haut à droite", L2), t(POSTE, "Fadeaway", "L2 + stick droit tenu à l'opposé du panier", L2),
        t(POSTE, "Feinte d'épaule et crochet", "L2 + stick droit en bas, puis en haut de côté", L2), t(POSTE, "Feinte d'épaule et fadeaway", "L2 + stick droit en haut, puis en bas de côté", L2), t(POSTE, "Feinte puis passage dessous", "L2 + stick droit bref (feinte), puis lâche L2 et pousse encore", L2),
        t(POSTE, "Layup au poste", "L2 + stick gauche vers le panier, puis stick droit en haut de côté", L2), t(POSTE, "Dunk au poste", "L2 + R2 + stick gauche vers le panier, puis stick droit en haut", L2R2),
        t(POSTE, "Petit saut et tir", "L2 + stick gauche de côté ou en bas, puis Carré", L2, "Carré"), t(POSTE, "Pas croisé vers le panier", "L2 + stick gauche de côté vers le panier, puis Carré", L2, "Carré"),
        t(POSTE, "Feinte de tir", "L2 + stick droit bref", L2), t(POSTE, "Pivot", "L2 + stick gauche bref", L2), t(POSTE, "Vrille ou départ", "L2 + stick droit tourné vers une épaule", L2), t(POSTE, "Se retourner face au panier", "L2 + stick droit bref en haut", L2),
        t(POSTE, "Protéger le ballon d'un vol", "L2 + stick droit bref en bas", L2), t(POSTE, "Feinte de départ", "L2 + R2 + stick droit bref vers l'épaule intérieure", L2R2), t(POSTE, "Feinte de vrille", "L2 + R2 + stick droit bref vers l'épaule extérieure", L2R2),
        t(POSTE, "Pas de recul", "L2 + R2 + stick droit bref en bas", L2R2), t(POSTE, "Reculer en force", "L2 + R2 + stick gauche vers le défenseur", L2R2),
        t(DEF, "Déplacement rapide", "L2 + R2 + stick gauche", L2R2), t(DEF, "Coller le dribbleur", "L2 + stick gauche vers lui", L2, doute = true), t(DEF, "Contre appuyé", "R2 + Triangle", R2, "Triangle"), t(DEF, "Provoquer la faute offensive", "Rond, puis Rond", doute = true),
        t(DEF, "Changer d'adversaire", "R1, puis bouton du coéquipier tenu"), t(DEF, "Écarter au rebond", "L2 + stick gauche contre l'adversaire", L2), t(DEF, "Pousser au poste", "L2 + stick gauche vers l'attaquant", L2), t(DEF, "Retirer l'appui au poste", "L2 + stick droit dans le sens où il pousse", L2),
        t(DEF, "Lutter pour la position", "L2 + stick droit en haut ou en bas", L2), t(DEF, "Couper la passe au poste", "L2 + Carré quand la passe part", L2, "Carré"), t(DEF, "Plonger sur le ballon", "Carré plusieurs fois"))
}
