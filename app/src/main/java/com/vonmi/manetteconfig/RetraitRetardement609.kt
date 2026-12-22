package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.609 : NBA 2K26, les courbes communes à tous les tirs (Retardement, sa version douce, le mélange avec R2 et Tir ultra rapide) sont retirées : trop de tirs ratés en match.
 * Chaque tir a de nouveau sa propre courbe (« __fin »), et les deux profils libres préparent de nouveau les tirs (miroir « à fond » et Oracle).
 */

/** « __ret » et « __net » désignaient le même tir avec la courbe commune (fonction pure, testée). */
internal fun sansCourbeUnique(s: String): String = s.replace("__ret", "__fin").replace("__net", "__fin")

/** Réglages enregistrés, avant leur lecture : les règles et ce que l'appli a appris gardent le même tir avec sa propre courbe. Les sauvegardes de jeu ne sont pas touchées. */
internal fun MainActivity.oublierCourbeUnique() {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val ed = p.edit()
    for (k in listOf("retardement", "retardementDoux", "retardementMelange", "tirUltraRapide", "ultraAvant", "regles587")) if (p.contains(k)) ed.remove(k)
    for ((k, v) in p.all) {
        if (k.startsWith("jeuSauve_")) continue
        val nk = sansCourbeUnique(k)
        if (v is String) {
            val nv = sansCourbeUnique(v)
            if (nk == k && nv == v) continue
            // Trames déjà calculées et « ce que la manette porte » : la manette a encore l'ancienne courbe, rien ne doit la croire à jour
            if (k.startsWith("trames_") || k.startsWith("valeurStick_")) { ed.remove(k); continue }
            if (nk != k) ed.remove(k)
            ed.putString(nk, nv)
        } else if (nk != k) {
            ed.remove(k)
            when (v) { is Int -> ed.putInt(nk, v); is Long -> ed.putLong(nk, v); is Float -> ed.putFloat(nk, v); is Boolean -> ed.putBoolean(nk, v) }
        } else if (v is Int && v >= Curve.values().size && Regex("stickcurve[A-D]_\\d_\\d|curve[A-D]_\\d_\\d").matches(k)) ed.putInt(k, Curve.TIR_DEBUT_DOUX.ordinal)
    }
    ed.apply()
}

/** Une fois : si NBA 2K26 est actif, il est refait avec les courbes de chaque tir. Attend la manette ; sinon ce sera au prochain démarrage. */
internal fun MainActivity.tirsSansCourbeUniqueUneFois(essai: Int = 0) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (p.getBoolean("regles609", false)) return
    val g = JEUX_REGLAGE.firstOrNull { it.id == "nba2k26" } ?: return
    val actif = (0..2).any { jeuReglageActif(g, it) }
    if (actif && (jeuTousEnCours || !layersReady(avertir = false))) { if (essai < 200) main.postDelayed({ tirsSansCourbeUniqueUneFois(essai + 1) }, 3000L); return }
    p.edit().putBoolean("regles609", true).apply()
    if (!actif) return
    oublierTramesPretes()
    noterJournal("Stick droit", "courbe des tirs", "Retardement et Ultra rapide retirés : chaque tir reprend sa propre courbe", false)
    toast("NBA 2K26 : chaque tir reprend sa courbe…")
    jeuSurTousProfils(g, true)
}

/** 3.597 : le filtre de la 3.596 est supprimé. Si elle a été installée, le jeu actif est refait une fois sans le « bord stable », puis ses préférences sont effacées. */
internal fun MainActivity.effacerFiltreUneFois(essai: Int = 0) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (!p.contains("filtre596") && !p.contains("filtreBord") && !p.contains("filtreEnvois")) return
    val g = JEUX_REGLAGE.firstOrNull { j -> (0..2).any { jeuReglageActif(j, it) } }
    if (g != null && (jeuTousEnCours || !layersReady(avertir = false))) { if (essai < 60) main.postDelayed({ effacerFiltreUneFois(essai + 1) }, 3000L); return }
    p.edit().remove("filtre596").remove("filtreBord").remove("filtreEnvois").apply()
    if (g == null) return
    toast("${g.nom} : filtre retiré…")
    jeuSurTousProfils(g, true)
}
