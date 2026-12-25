package com.vonmi.manetteconfig

import android.app.AlertDialog
import android.content.Context

/**
 * 8.2 : course de L2 et R2 rallongée, dans tous les jeux. Beaucoup de techniques donnent 100 % dès le premier appui (le sprint explosif : à 1 ou 2 % de course).
 * La courbe finale garde sa forme, étirée pour atteindre son maximum plus loin. Une courbe déjà plus longue n'est pas touchée, ni celle du lâcher net.
 */
internal object CourseGachettes {
    const val CLE = "courseGachettes"; const val DEFAUT = 50
    /** 88 et pas 100 : R2 enfoncée à fond n'envoie que 244 sur 255 (journal du 25/12/2026), 100 % ne serait jamais atteint. */
    val CHOIX = listOf(0 to "Normale", 50 to "Longue", 70 to "Très longue", 88 to "Au fond")
    fun nom(v: Int): String = CHOIX.firstOrNull { it.first == v }?.second ?: "Normale"
    fun detail(v: Int): String = if (v == 0) "Chaque technique garde sa propre course" else "Le maximum arrive à $v % de la course, jamais avant"

    /** Étire [p] pour que 98 % ou plus arrive à [fin] % de course (fonction pure, testée). */
    fun rallonger(p: List<Pair<Int, Int>>, fin: Int): List<Pair<Int, Int>> {
        if (fin <= 0 || p.size != 11) return p
        val i = p.indexOfFirst { it.second >= 98 }
        if (i !in 1..9 || p[i].first >= fin) return p
        val t0 = p[i].first; val reste = p.size - 1 - i
        val r = p.mapIndexed { k, (x, y) -> (if (k <= i) Math.round(x * fin / t0.toFloat()) else fin + (100 - fin) * (k - i) / reste) to y }
        return CurvePoints.clean(r) ?: p
    }
}

internal fun MainActivity.courseGachettes(): Int = getSharedPreferences("etat", Context.MODE_PRIVATE).getInt(CourseGachettes.CLE, CourseGachettes.DEFAUT)

/** Fin de course à appliquer à cette gâchette ; 0 : rien (lâcher net posé). */
internal fun MainActivity.finCourseGachette(pr: Int, side: Int): Int =
    if (getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurGachette_${pr}_$side", null)?.endsWith(":" + FlecheNette.REGLAGE) == true) 0 else courseGachettes()

internal fun MainActivity.choisirCourseGachettes() {
    val l = CourseGachettes.CHOIX
    AlertDialog.Builder(this).setTitle("Course de L2 et R2")
        .setSingleChoiceItems(l.map { (v, n) -> "$n\n${CourseGachettes.detail(v)}" }.toTypedArray(), l.indexOfFirst { it.first == courseGachettes() }) { d, i -> d.dismiss(); changerCourseGachettes(l[i].first) }
        .setNegativeButton("Fermer", null).show()
}

internal fun MainActivity.changerCourseGachettes(v: Int) {
    if (v == courseGachettes()) return
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putInt(CourseGachettes.CLE, v).apply()
    noterJournal("Gâchettes", "course de L2 et R2", CourseGachettes.nom(v), false)
    oublierTramesPretes()
    if (scuf.ready) {
        restaurerMiroir("course des gâchettes changée")
        if (layersReady(false)) applyLayers()
        reecrireRepos("course des gâchettes")
        planifierPrechauffe(6000L); planifierMiroir(12_000L)
        toast("Course de L2 et R2 : ${CourseGachettes.nom(v)}")
    } else toast("Course ${CourseGachettes.nom(v)} : écrite dès que la manette est connectée")
    rebuildKeepScroll()
}
