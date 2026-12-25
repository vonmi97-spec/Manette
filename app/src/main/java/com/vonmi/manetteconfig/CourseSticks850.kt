package com.vonmi.manetteconfig

import android.content.Context

/**
 * 8.5 : même réglage que L2 et R2 pour les sticks, chacun de son côté : la courbe finale est étirée pour que son maximum n'arrive pas avant le pourcentage choisi.
 * Pas touchées : les courbes déjà plus longues, et celles posées stick à fond (arrêt net, geste net, tirs tenus) : étirées, elles couperaient un mouvement en cours.
 */
internal object CourseSticks {
    const val CLE = "courseStick"; const val DEFAUT = 91
    /** 8.7 : inclinaison maximale prise pour 100 %. SCUF ne publie pas celle de l'Omega : 23° est celle des modules Alps RKJXV, du même type. Les degrés affichés sont donc approchés. */
    const val ANGLE_MAX = 23f
    /** De 16° à 22°, par demi-degré (en demi-degrés). */
    val DEMIS = 32..44
    fun pourcent(demi: Int): Int = Math.round(demi / 2f * 100f / ANGLE_MAX)
    fun texteDegres(demi: Int): String = if (demi % 2 == 0) "${demi / 2}°" else "${demi / 2},5°"
    /** Demi-degré le plus proche de ce pourcentage (fonction pure, testée). */
    fun demiDe(v: Int): Int = DEMIS.minByOrNull { Math.abs(pourcent(it) - v) } ?: DEMIS.first
    fun texte(v: Int): String = "${texteDegres(demiDe(v))} (${pourcent(demiDe(v))} %)"
    val CHOIX: List<Int> = listOf(0) + DEMIS.map { pourcent(it) }
    fun nom(v: Int): String = if (v == 0) "normale" else "maximum à " + texte(v)
    private val NETTES = listOf(ArretNet.REGLAGE, ArretNet.REGLAGE_VIF, ArretNet.REGLAGE_CAMERA, ArretNet.REGLAGE_GESTE, "tq_arretlarge")
    /** Vrai si cette technique se pose stick à fond : elle garde sa course (fonction pure, testée). */
    fun aFond(regle: String?, posees: Collection<String>): Boolean = regle != null && (regle in posees || regle.substringAfter(":").substringBefore("__") in NETTES)
}

internal fun MainActivity.courseStick(side: Int): Int = getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("${CourseSticks.CLE}_$side", CourseSticks.DEFAUT).let { if (it == 0) 0 else CourseSticks.pourcent(CourseSticks.demiDe(it)) }

internal fun MainActivity.finCourseStick(pr: Int, side: Int): Int {
    val v = courseStick(side); if (v == 0) return 0
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val posees = (listOf("") + SUFFIXES_POSTES).mapNotNull { p.getString("sFond${it}_${pr}_$side", null) }
    return if (CourseSticks.aFond(p.getString("valeurStick_${pr}_$side", null), posees)) 0 else v
}

/** Première connexion après la 8.5 : les courbes déjà préparées sont oubliées, elles n'ont pas la nouvelle course. */
internal fun MainActivity.courseSticksConnexion() {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (p.contains("courseSticks850")) return
    oublierTramesPretes(); p.edit().putBoolean("courseSticks850", true).apply()
}

/** 8.6 : une ligne par élément, dans Jouer (0 L2, 1 R2, 2 stick gauche, 3 stick droit) : nom, course choisie, et ce qui l'empêche d'agir. */
internal val NOMS_COURSES = listOf("L2", "R2", "Stick gauche", "Stick droit")
internal fun titreCourse(i: Int, v: Int): String = "${NOMS_COURSES[i]} : " + if (v == 0) "course normale" else if (i < 2) "maximum à $v %" else "maximum à ${CourseSticks.texte(v)}"
internal fun MainActivity.courseDe(i: Int): Int = if (i < 2) courseGachettes(i) else courseStick(i - 2)
internal fun MainActivity.detailCourse(i: Int): String = when {
    i < 2 && courseDe(i) > 0 && !gachetteEstLongue(i) -> "En attente : interrupteur au dos sur course courte, ou pas encore vu"
    else -> "Touche pour régler ${if (i < 2) "cette gâchette" else "ce stick"} seulement"
}
internal fun MainActivity.choisirCourse(i: Int) { if (i < 2) choisirCourseGachettes(i) else choisirCourseStick(i - 2) }

private fun MainActivity.choisirCourseStick(side: Int) {
    val l = CourseSticks.CHOIX
    dialogue().setTitle("Stick ${if (side == 0) "gauche" else "droit"} : inclinaison pour le maximum")
        .setSingleChoiceItems(l.map { v -> if (v == 0) "Normale : comme la technique" else CourseSticks.texte(v) }.toTypedArray(), l.indexOf(courseStick(side))) { d, i -> d.dismiss(); changerCourseStick(side, l[i]) }
        .setNegativeButton("Fermer", null).show()
}

private fun MainActivity.changerCourseStick(side: Int, v: Int) {
    if (v == courseStick(side)) return
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    val nom = "stick ${if (side == 0) "gauche" else "droit"}"
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putInt("${CourseSticks.CLE}_$side", v).apply()
    noterJournal(nom.replaceFirstChar { it.uppercase() }, "course", CourseSticks.nom(v), false)
    ecrireCourseGachettes()
    toast(if (!scuf.ready) "Course du $nom : écrite dès que la manette est connectée" else "Course du $nom : ${CourseSticks.nom(v)}")
    rebuildKeepScroll()
}
