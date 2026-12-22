package com.vonmi.manetteconfig

/*
 * 3.582 : EA FC 24, un seul pack avec tous les postes (Attaquant, Milieu, Défenseur et Attaquant + Tir réunis), sur le modèle de NBA 2K26.
 * Stick droit tenu : sans gâchette = Attaquant (gestes) ; R2 = Milieu (courses, une-deux) ; L2 = Défenseur (changement de joueur, verrouillage) ;
 * L2 + R2 = les gestes qui demandent L2 et dont la place est prise par le Défenseur. Coups rapides et rotations : les gestes, comme l'Attaquant ;
 * le coup rapide avec L2 change de joueur. Aucun geste ni action des anciens packs n'est perdu.
 */
internal const val PACK_FC24 = "fc24postes"
internal val POSTES_FC24 = listOf("Attaquant", "Milieu", "Défenseur", "Attaquant avec L2 + R2")

/** Menus du stick droit qui changent par rapport aux gestes de base. */
internal val CHANGEMENTS_FC24: Map<String, String> = mapOf(
    "sTient_PR_0" to "act_changement", "sLong_PR_0" to "act_verrouillage", "sCoupL2_PR" to "act_changement", "sStable_PR" to "act_changement",
    "sTient_PR_1" to "act_coursedir", "sLong_PR_1" to "act_unedeux", "sDeux_PR" to "geste_roulette3temps")

/** Directions tenues par poste : haut, bas, gauche, droite, puis stick à fond. */
internal val ACTIONS_POSTES_FC24: Map<String, List<String>> = mapOf(
    "R2" to List(4) { "act_coursedir" } + "act_unedeux",
    "L2" to List(4) { "act_changement" } + "act_verrouillage",
    "LR" to listOf("geste_roulettefeintecrochet", "geste_rateauarrierecrochet", "geste_roulette3temps", "geste_feintetalonnade", "geste_stopgo"))
internal val REGLES_POSTES_FC24: List<Pair<String, String>> =
    ACTIONS_POSTES_FC24.flatMap { (x, l) -> l.mapIndexed { d, t -> (if (d < 4) "sDir${x}_PR_$d" else "sFond${x}_PR") to t } }
