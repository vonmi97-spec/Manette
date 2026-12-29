package com.vonmi.manetteconfig

/**
 * 24.5 : sans la gâchette de visée, le stick droit garde ses réglages de caméra (« Oui c'est horrible »).
 * Dans les jeux d'aventure, un coup rapide de caméra posait la règle d'une technique (visée à l'arc, Concentration, cible en hauteur...) jusqu'à 3 s. Sur 47 s de caméra sans L2, 49 % se jouaient avec la courbe de visée et 21 % avec celle d'un geste :
 * la vitesse de visée freinait donc la caméra par à-coups, et sa vitesse, son accélération et sa demi-course ne comptaient pas. Les coups rapides, doubles coups et rotations n'y posent plus rien ; la visée vient de sa gâchette, et d'elle seule.
 * NBA 2K26 et FC 24 gardent leurs coups rapides : là, ce sont des dribbles, des feintes et des tirs.
 */
internal object CameraSeule {
    /** Le réglage de retour du stick droit est-il la caméra d'exploration ? (fonction pure, testée) */
    fun est(retour: String?): Boolean { val jeu = retour?.substringBefore(":", "") ?: return false; return jeu in TripleCamera.EXPLORATION && retour.substringAfter(":").substringBefore("__") == "tq_camexploration" }
    fun actif(prefs: android.content.SharedPreferences, pr: Int, st: Int) = st == 1 && est(prefs.getString("sRetour_${pr}_1", null))
    /** Après un tir : la règle de visée ne vaut que gâchette de visée tenue ; sans elle, R2 est un coup de lance (fonction pure, testée). */
    fun apresTir(retour: String?, l2: Boolean): Boolean = !est(retour) || l2 || TripleCamera.VISEE[retour!!.substringBefore(":")] != 0 }
