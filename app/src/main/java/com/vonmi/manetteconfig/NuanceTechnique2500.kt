package com.vonmi.manetteconfig

/**
 * 25.0 : en demi-course, le déclic donnait la même courbe à toutes les techniques : sprint, discrétion, tir ou frappe se ressemblaient. Chacune a maintenant sa nuance, un cran de vitesse au plus :
 * une technique précise (discrétion, visée à R2) un cran plus lente, une technique vive (sprint, attaque) un cran plus rapide, les autres la vitesse choisie. La caméra d'exploration garde la sienne, mesurée.
 * Les dribbles en deux temps de 2K26 reviennent aussi, à mi-course : même palier, même double poussée, deux fois moins loin.
 */
internal object NuanceTechnique {
    fun de(objectif: String?): Int = when (objectif) { "precis" -> 1; "reactif", "fond" -> -1; else -> 0 }
    /** La vitesse de cette technique, toujours dans les dix (fonction pure, testée). */
    fun vitesse(n: Int, objectif: String?): Int = (n + de(objectif)).coerceIn(Vitesses.MIN, Vitesses.MAX)
    /** La caméra garde sa vitesse : elle est la base, pas une technique (fonction pure, testée). */
    fun camera(regle: String?): Boolean = regle?.substringAfter(":")?.substringBefore("__") == "tq_camexploration" }
/** La vitesse du stick pour la technique en place ; seulement en demi-course, où la courbe est la même pour toutes. */
internal fun MainActivity.vitesseStick(jeu: String?, side: Int, regle: String): Int { val n = Vitesses.de(jeu, if (side == 0) 0 else 3)
    return if (jeu == null || jeu == "f1" || !DemiCourse.agit(jeu, side + 2) || Acceleration.de(jeu, side + 2) > 0 || NuanceTechnique.camera(regle)) n else NuanceTechnique.vitesse(n, regleStickDe(regle, side)?.action) }
internal fun MainActivity.vitesseGachette(jeu: String?, side: Int, regle: String): Int { val n = Vitesses.de(jeu, side + 1)
    return if (jeu == null || jeu == "f1" || !gachetteEstLongue(side) || !DemiCourse.agit(jeu, side) || Acceleration.de(jeu, side) > 0) n else NuanceTechnique.vitesse(n, regleGachetteDe(regle, side)?.let { r -> ACTIONS_GACHETTE.firstOrNull { it.id == r.action }?.objectif }) }
/** Les dribbles en deux temps à mi-course ; null : pas un dribble, ou pas en demi-course. */
internal fun MainActivity.dribbleDemi(pr: Int, side: Int, regle: String, p: List<Pair<Int, Int>>): List<Pair<Int, Int>>? = if (side == 1 && DemiCourse.agit(DegresFoot.jeuDe(regle), 3) && !stickAFond(pr, 1) && pointsDribble(pr, regle) != null) DemiCourse.courbe(p) else null
