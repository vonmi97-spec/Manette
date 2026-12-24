package com.vonmi.manetteconfig

/*
 * 3.627 : le pack de courbes de l'appli, rangé par usage. C'est la seule liste proposée quand on choisit une courbe à la main.
 * Les autres (courbes de la manette, anciens essais, hybrides) ne sont plus proposées. Leur calcul reste dans l'appli : des gestes de FC 24 et des dribbles de NBA 2K26
 * s'en servent encore, et une courbe déjà en place doit continuer à marcher.
 */
internal val PACK_COURBES: List<Curve> = listOf(
    // Stick gauche
    Curve.LARGE, Curve.DEPART_OR_NBA, Curve.DEPART_OR_FC24, Curve.ARRET_LARGE, Curve.DEPART_NET, Curve.CONDUITE, Curve.DISCRETE_LARGE, Curve.ARRET_NET, Curve.ARRET_NET_VIF,
    // Stick droit : caméra et visée
    Curve.CAMERA_LARGE, Curve.VISEE_LARGE, Curve.CAMERA_NETTE, Curve.LACHER_IMMEDIAT, Curve.QUART_NET,
    // F1
    Curve.VOLANT, Curve.FREIN_LARGE, Curve.ACCEL_LARGE, Curve.VOLANT_PLUIE, Curve.FREIN_PLUIE, Curve.ACCEL_PLUIE,
    // Gâchette R2
    Curve.FLECHE_NETTE,
    // Tirs de NBA 2K26
    Curve.TIR_DEBUT_VIF, Curve.TIR_DEBUT_MOYEN, Curve.TIR_DEBUT_DOUX, Curve.TIR_ARC_EN_CIEL, Curve.TIR_ARC_EN_CIEL_PLUS, Curve.TIR_LOB, Curve.TIR_ULTRA_PRECIS)

/** Courbes à proposer pour une couche : le pack, précédé de la courbe en place si elle n'en fait pas partie (sinon la liste afficherait une autre courbe que la vraie). */
internal fun choixCourbes(enPlace: Curve): List<Curve> = if (enPlace in PACK_COURBES) PACK_COURBES else listOf(enPlace) + PACK_COURBES
