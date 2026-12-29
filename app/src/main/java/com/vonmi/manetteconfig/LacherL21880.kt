package com.vonmi.manetteconfig

import android.content.Context

/**
 * 18.8 : lâcher lourd de L2, sur le modèle du lâcher net de R2. Tenue 0,35 s et enfoncée à fond, elle prend une courbe qui donne la même force, mais qui tombe dès que le doigt remonte ; au lâcher, son réglage revient.
 * Calculé sur ses lâchers de L2 tenue, force sous 25 % : FC 24, 93 ms au lieu de 135 ; NBA 2K26, 103 au lieu de 134 ; Dragon Age, 90 au lieu de 120. « Très lourd » ne gagnait rien de plus : un seul poids.
 * Pas en F1 : L2 y dose le frein. Rien non plus quand la manette reste sur le profil prêt de L2 (palettes prêtes) : écrire obligerait à le quitter.
 */
internal object LacherL2 {
    const val CLE = "lacherLourdL2"; const val REGLAGE = "tq_l2lourd"
    val JEUX = JEUX_REGLAGE.map { it.id }.filter { it != "f1" }
    @Volatile var actif = false; @Volatile var enPlace = false; @Volatile var course = 0; var poses = 0
    fun regle(jeu: String) = "$jeu:$REGLAGE"
    fun est(regle: String?) = regle?.endsWith(":$REGLAGE") == true
    val COURBE: List<Pair<Int, Int>> get() = LacherLourd.gachette(1)!!
    /** Course à partir de laquelle la courbe ne coupe pas l'appui : son maximum, jamais sous celui de la courbe (fonction pure, testée). */
    fun minimum(maximum: Int?): Int = maxOf(LacherLourd.minimumR2(1), netMinimum(maximum))
    fun signature(side: Int) = if (side == 0 && actif) "|l2l" else ""
}
internal fun reglagesLacherL2(): List<ReglageGachette> = LacherL2.JEUX.map { j -> val soi = LacherL2.regle(j)
    ReglageGachette(j, 0, LacherL2.REGLAGE, "Technique — Lâcher lourd (L2 tenue)", "tir", null, ProfilGachette(100, listOf(Curve.FLECHE_NETTE)), true, soi, soi, soi) }
private fun MainActivity.l2P() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireLacherL2() { LacherL2.actif = l2P().getBoolean(LacherL2.CLE, false) }
private fun MainActivity.jeuL2(): String? = jeuAnticipation().substringBefore(".").takeIf { it in LacherL2.JEUX }

/** L2 vient d'être appuyée : la courbe est posée si elle est encore tenue 0,35 s plus tard, à fond. */
internal fun MainActivity.planifierLacherL2(appui: Long) { LacherL2.enPlace = false
    if (LacherL2.actif && !modePrudent() && jeuL2() != null) main.postDelayed({ poserLacherL2(appui) }, NET_APRES_MS) }
private fun MainActivity.poserLacherL2(appui: Long) { val x = LacherL2
    if (!x.actif || !gachetteTenue[0] || gachetteAppui[0] != appui || x.enPlace || !scuf.ready || !gachetteEstLongue(0)) return
    val jeu = jeuL2() ?: return; val voulue = gachetteGardee(0) ?: l2P().getString("gRetour_${scufProfile}_0", null)
    val fin = if (voulue == null) null else Amplitude.maximum(0, jeu) ?: accordG(jeu, 0)?.let { Symbiose.enPourcent(degresGachette(it, 0, voulue))[98] }
    if (voulue == null || x.course < (if (DemiCourse.agit(jeu, 0)) DeclicLacher.minimum(DeclicLacher.de(jeu)) else x.minimum(fin)) || miroirActif()) { main.postDelayed({ poserLacherL2(appui) }, 100L); return }
    x.enPlace = true; x.poses++
    fileAuto.ajouter(DemandeAuto(false, 0, x.regle(jeu), "L2 tenue : lâcher lourd")); appliquerVoulues() }
/** L2 lâchée : son réglage revient. */
internal fun MainActivity.finLacherL2() { if (!LacherL2.enPlace) return; LacherL2.enPlace = false
    retourGachette(0)?.let { fileAuto.ajouter(DemandeAuto(false, 0, it, "L2 lâchée : réglage d'avant")); appliquerVoulues() } }

internal fun MainActivity.detailLacherL2(): String = (if (LacherL2.actif) "Lourd : la force tombe dès que ton doigt remonte" else "Éteint : comme maintenant") + (if (LacherL2.actif && !gachetteEstLongue(0)) "\nL2 est en course courte : il n'agit pas" else "")
internal fun MainActivity.basculerLacherL2() { if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    if (gachetteTenue[0]) { toast("Lâche L2 d'abord"); return }
    val on = !LacherL2.actif; l2P().edit().putBoolean(LacherL2.CLE, on).apply(); lireLacherL2(); LacherL2.enPlace = false; oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
    noterJournal("L2", "lâcher lourd", if (on) "allumé" else "éteint", false); toast(if (on) "L2 : lâcher lourd allumé" else "L2 : lâcher lourd éteint"); rebuildKeepScroll() }
