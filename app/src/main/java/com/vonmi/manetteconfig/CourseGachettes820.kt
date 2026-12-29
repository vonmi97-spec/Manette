package com.vonmi.manetteconfig

import android.content.Context

/**
 * 8.2 : course de L2 et R2 rallongée, dans tous les jeux. Beaucoup de techniques donnent 100 % dès le premier appui (le sprint explosif : à 1 ou 2 % de course).
 * La courbe finale garde sa forme, étirée pour atteindre son maximum plus loin. Une courbe déjà plus longue n'est pas touchée, ni celle du lâcher net.
 */
internal object CourseGachettes {
    const val CLE = "courseGachettes"; const val DEFAUT = 50
    /** 88 et pas 100 : R2 enfoncée à fond n'envoie que 244 sur 255 (journal du 25/12/2026), 100 % ne serait jamais atteint. */
    val CHOIX = listOf(0 to "Normale", 30 to "Un peu longue", 40 to "Moyenne", 50 to "Longue", 60 to "Plus longue", 70 to "Très longue", 80 to "Presque au fond", 88 to "Au fond")
    fun nom(v: Int): String = CHOIX.firstOrNull { it.first == v }?.second ?: "Normale"
    fun detail(v: Int): String = if (v == 0) "Chaque technique garde sa propre course" else "Le maximum arrive à $v % de la course, jamais avant"

    /** Étire [p] pour que 98 % ou plus arrive à [fin] % de course (fonction pure, testée). */
    fun rallonger(p: List<Pair<Int, Int>>, fin: Int): List<Pair<Int, Int>> {
        if (fin <= 0 || p.size != 11) return p
        val i = p.indexOfFirst { it.second >= 98 }
        if (i !in 1..9 || p[i].first >= fin) return p
        val t0 = p[i].first; val n = minOf(p.size - 1 - i, 100 - fin)
        val r = ArrayList<Pair<Int, Int>>(); for (k in 0..i) r.add(Math.round(p[k].first * fin / t0.toFloat()) to p[k].second)
        // 8.7 : trop peu de place après le maximum pour tous les points : ceux en trop servent à mieux suivre la montée
        while (r.size + n < p.size) {
            val g = (0 until r.size - 1).maxByOrNull { r[it + 1].first - r[it].first } ?: return p
            val (a, b) = r[g] to r[g + 1]; val x = (a.first + b.first) / 2
            r.add(g + 1, x to a.second + (b.second - a.second) * (x - a.first) / maxOf(1, b.first - a.first))
        }
        for (k in 1..n) r.add(fin + (100 - fin) * k / n to p[i + (p.size - 1 - i) * k / n].second)
        return CurvePoints.clean(r) ?: p
    }
}

/**
 * 8.3 : interrupteur au dos sur course courte, une gâchette à fond n'envoie que 8 à 22 sur 255 (journaux du 22 au 25/12/2026) : étirer la courbe la rendrait presque muette.
 * Longue dès qu'un appui dépasse 150 ; courte après deux appuis tenus 0,25 s sans dépasser 40, cinq de suite si elle était longue (12.8 : deux petits appuis en plein match la faisaient passer pour courte ; pur, testé). Tant que rien n'est sûr, rien n'est étiré.
 * 23.9 : trois appuis de 0,1 s au lieu de cinq de 0,25. Ses appuis courts sont brefs : il fallait 25 s (médiane), jusqu'à 150, pour voir l'interrupteur changé en plein jeu, et pendant ce temps la gâchette restait presque muette ; 4 s et 34 maintenant.
 * Fausses alertes en course longue : 3 sur 2 310 appuis de R2, 0 sur 1 653 de L2, au lieu de 1 et 0 ; un appui normal remet tout de suite longue.
 */
internal class DetecteurCourse(var longue: Boolean) {
    private var pic = 0; private var debut = 0L; private var courts = 0
    /** Vrai dès que l'interrupteur a vraiment été vu, sur long ou sur court. */
    var vue = false; private set
    /** Vrai si la course vient de changer. */
    fun noter(b: Int, t: Long): Boolean {
        if (b > GACHETTE_LACHEE_MAX) {
            if (pic == 0) debut = t
            if (b > pic) pic = b
            if (b > 150) vue = true
            if (!longue && b > 150) { longue = true; courts = 0; return true }
            return false
        }
        if (pic >= COURSE_COURTE_MAX) courts = 0 else if (pic >= GACHETTE_APPUI_MIN && t - debut >= APPUI_MS) courts++
        pic = 0
        if (courts >= 2) vue = true
        if (longue && courts >= COURTS) { longue = false; courts = 0; return true }
        return false
    }
    companion object { const val APPUI_MS = 100L; const val COURTS = 3 }
}
private var detecteurs: Array<DetecteurCourse>? = null
private fun MainActivity.detecteursCourse(): Array<DetecteurCourse> = detecteurs ?: getSharedPreferences("etat", Context.MODE_PRIVATE).let { p -> Array(2) { DetecteurCourse(p.getBoolean("courseLongueVue_$it", false)) } }.also { detecteurs = it }
internal fun MainActivity.gachetteEstLongue(side: Int): Boolean = detecteursCourse()[side].longue

/** À chaque position reçue : la courbe suit l'interrupteur au dos, une fois les gâchettes lâchées. */
internal fun MainActivity.suiviCourseGachette(side: Int, b: Int) {
    val d = detecteursCourse()[side]
    val change = d.noter(b, System.currentTimeMillis())
    if (!change) { if (d.vue && !interrupteurVu(side)) getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putBoolean("courseLongueVue_$side", d.longue).apply(); return }
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putBoolean("courseLongueVue_$side", d.longue).apply()
    noterJournal(if (side == 0) "L2" else "R2", "interrupteur au dos", if (d.longue) "course longue" else "course courte : rien n'est étiré", false)
    main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 400L)
    main.postDelayed({ suivreInterrupteur() }, 600L)   // 24.9
}

/** Renvoie les courbes des gâchettes à la manette. */
internal fun MainActivity.ecrireCourseGachettes() {
    oublierTramesPretes()
    if (!scuf.ready) { if (Attente.jeu() == null) noterAttente(Attente.COURSES); return }   // 13.2
    if (EnLigne.actif) { refaireEnLigne(); return }   // 13.5
    restaurerMiroir("course des gâchettes changée")
    if (layersReady(false)) applyLayers()
    reecrireRepos("course des gâchettes")
    planifierPrechauffe(6000L); planifierMiroir(12_000L)
}

/** Choix du joueur pour cette gâchette ; à défaut, celui de la 8.2, commun aux deux. */
internal fun MainActivity.courseGachettes(side: Int): Int = getSharedPreferences("etat", Context.MODE_PRIVATE).let { p -> p.getInt("${CourseGachettes.CLE}_$side", p.getInt(CourseGachettes.CLE, CourseGachettes.DEFAUT)) }

/** 9.6 : l'interrupteur au dos a déjà été reconnu au moins une fois. */
internal fun MainActivity.interrupteurVu(side: Int): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).contains("courseLongueVue_$side")
internal fun MainActivity.texteInterrupteur(side: Int): String = if (!interrupteurVu(side)) "pas encore vue" else if (gachetteEstLongue(side)) "longue" else "courte"
