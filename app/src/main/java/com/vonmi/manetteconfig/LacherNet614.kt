package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 3.614 : double courbe sur R2 (Horizon, FC 24, Dragon Age). À l'appui, R2 garde son réglage vif. Tenue depuis 0,35 s et assez enfoncée, elle passe à une courbe
 * qui donne aussi 100 % à cet endroit, mais qui retombe dès que le doigt remonte sous un quart de course : rien ne change en jeu, sauf le lâcher, vu plus tôt.
 * Au lâcher, le réglage vif revient pour l'appui suivant.
 * Calculé sur 170 appuis longs de R2 dans NBA 2K26 (aucun enregistrement de ces jeux) : lâcher vu à environ 50 ms au lieu de 96 (médianes).
 * 3.613 (flèche nette d'Horizon, une seule courbe avec L2 tenue) est remplacée : elle retardait le début de l'appui.
 */
internal const val NET_APRES_MS = 350L
/** Course (en %) au-dessous de laquelle la courbe nette n'est pas posée : elle couperait l'appui en cours. */
internal const val NET_COURSE_MIN = 45

internal object FlecheNette {
    val JEUX = setOf("horizon", "fc24", "dav")
    const val REGLAGE = "tq_flechenette"
    @Volatile private var allumes: Set<String> = JEUX
    fun lire(pref: (String) -> Boolean) { allumes = JEUX.filter(pref).toSet() }
    fun active(jeu: String): Boolean = jeu in allumes
    fun cle(jeu: String): String = "$jeu:$REGLAGE"
}

internal object LacherNet {
    @Volatile var enPlace = false
    @Volatile var course = 0   // position brute de R2, en %
    var poses = 0
    /** Réglages de R2 que la courbe nette remplace pendant la tenue. FC 24 : seulement le sprint et le sprint explosif ; les dribbles et le sprint dosé gardent les leurs (fonction pure, testée). */
    fun remplace(id: String): Boolean = when (id.substringBefore(":")) {
        "fc24" -> id.substringAfter(":").substringBefore("__") in setOf("tq_sprint", "tq_explosif", "c_fc24postes")
        "horizon", "dav" -> !id.endsWith(FlecheNette.REGLAGE)
        else -> false
    }
}

internal fun reglagesFlecheNette(): List<ReglageGachette> = FlecheNette.JEUX.map { j ->
    val soi = FlecheNette.cle(j)
    ReglageGachette(j, 1, FlecheNette.REGLAGE, "Technique — Lâcher net (R2 tenue)", "tir", null, ProfilGachette(100, listOf(Curve.FLECHE_NETTE)), true, soi, soi, soi)
}

/** R2 vient d'être appuyée : la courbe nette est posée si elle est encore tenue 0,35 s plus tard, assez enfoncée. */
internal fun MainActivity.planifierLacherNet(appui: Long, delai: Long = NET_APRES_MS) {
    LacherNet.enPlace = false
    if (modePrudent()) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (p.getString("gNet_${scufProfile}_1", null) == null) return
    main.postDelayed({ poserLacherNet(appui) }, delai)
}

private fun MainActivity.poserLacherNet(appui: Long) {
    if (!gachetteTenue[1] || gachetteAppui[1] != appui || LacherNet.enPlace || !scuf.ready) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val net = p.getString("gNet_${scufProfile}_1", null) ?: return
    val voulue = gachetteGardee(1) ?: p.getString("gRetour_${scufProfile}_1", null)
    if (LacherNet.course < netDes(voulue) || miroirActif() || voulue == null || !LacherNet.remplace(voulue)) { main.postDelayed({ poserLacherNet(appui) }, 100L); return }
    LacherNet.enPlace = true; LacherNet.poses++
    fileAuto.ajouter(DemandeAuto(false, 1, net, "R2 tenue : lâcher net"))
    appliquerVoulues()
}

/**
 * 9.9 : course de R2 à partir de laquelle le lâcher net se pose. Avec une symbiose, son maximum : avant, il se posait dès 45 % et donnait 100 % alors que le joueur dosait
 * (37 fois en 7 minutes avec « Jeu de passes », journal du 25/12/2026).
 */
internal fun netMinimum(maximum: Int?): Int = maxOf(NET_COURSE_MIN, minOf(maximum ?: 0, 90))
internal fun MainActivity.netDes(regle: String?): Int = if (!gachetteEstLongue(1)) netDesBase(regle) else Vitesses.seuil(DegresFoot.jeuDe(regle), 2, netDesBase(regle))   // 24.0
private fun MainActivity.netDesBase(regle: String?): Int = if (gachetteEstLongue(1) && DemiCourse.agit(DegresFoot.jeuDe(regle), 1)) DemiCourse.MINIMUM else
    maxOf(LacherLourd.minimumR2(LacherLourd.r2), netMinimum(if (regle == null || !gachetteEstLongue(1)) null else Amplitude.maximum(1, DegresFoot.jeuDe(regle)) ?: accordG(DegresFoot.jeuDe(regle), 1)?.let { Symbiose.enPourcent(degresGachette(it, 1, regle))[98] }))   // 17.9

/** R2 lâchée : son réglage vif revient. */
internal fun MainActivity.finLacherNet() {
    if (!LacherNet.enPlace) return
    LacherNet.enPlace = false
    retourGachette(1)?.let { fileAuto.ajouter(DemandeAuto(false, 1, it, "R2 lâchée : départ vif")); appliquerVoulues() }
}

internal fun MainActivity.flecheNetteVues(g: JeuReglage): List<View> = listOfNotNull<View>(
    if (echellesGachettes[1].courte) body("⚠ R2 est en course courte : le lâcher net est inactif. Passe-la en course longue sur la manette.") else null,
    switchRow(when (g.id) { "horizon" -> "🏹 Lâcher net : la flèche part dès que le doigt remonte"; "fc24" -> "🏃 Lâcher net : le sprint s'arrête dès que le doigt remonte"; else -> "✨ Lâcher net : l'attaque chargée part dès que le doigt remonte" },
        FlecheNette.active(g.id)) { c -> changerFlecheNette(g, c) },
    body("R2 réagit toujours tout de suite à l'appui. Tenue plus de 0,35 s et bien enfoncée (la moitié de la course), elle passe au lâcher net. Garde R2 en course longue sur la manette : en course courte, cette option ne fait rien. Posé ${LacherNet.poses} fois depuis l'ouverture.")
)

internal fun MainActivity.changerFlecheNette(g: JeuReglage, on: Boolean) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); rebuildKeepScroll(); return }
    val actif = jeuReglageActif(g, scufProfile)
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    p.edit().putBoolean("flecheNette_${g.id}", on).apply()
    FlecheNette.lire { p.getBoolean("flecheNette_$it", true) }
    LacherNet.enPlace = false
    noterJournal("Gâchettes", "lâcher net", "${g.nom} : ${if (on) "allumé" else "coupé"}", false)
    if (actif) jeuReglageAvecPack(g, packChoisi(g))
    rebuildKeepScroll()
}
