package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.583 : NBA 2K26, courbe « Retardement » pour tous les tirs du stick droit.
 * Une courbe ne peut pas attendre : elle relie une position du pouce à ce que le jeu reçoit. Le retard vient donc de la forme : 100 % est tenu dès 80 % de course,
 * et quand le pouce relâche, le jeu continue de voir le tir tenu jusque vers 70 %. Mesuré sur 385 tirs enregistrés, par rapport à Main Froide (seuil du jeu supposé à 50 %) :
 * relâchement vu 14 ms plus tard (1 tir sur 10 : 35 ms ou plus), début du tir vu 20 ms plus tôt. Un pouce qui mollit un instant ne coupe plus le tir.
 * Tous les tirs ont la même courbe : rien à écrire ni à basculer entre deux tirs, avec ou sans gâchette. Les dribbles (nba_…) gardent les leurs.
 */
internal const val SUFFIXE_RETARDEMENT = "__ret"

internal fun MainActivity.retardementActif(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("retardement", true)

/** Un préréglage par technique de tir. La place +10 annule celle de l'objectif « précis » (−10) : la courbe est appliquée telle quelle. */
internal fun reglagesRetardement(): List<ReglageStick> = TirInfiniPrecis.TECHNIQUES.map { (id, nom) ->
    ReglageStick("nba2k26", 1, "$id$SUFFIXE_RETARDEMENT", "$nom : courbe Retardement", "precis", ajuste = 10,
        regles = List(3) { "nba2k26:$id$SUFFIXE_RETARDEMENT" }, formes = listOf(Curve.TIR_RETARDEMENT), explicite = true, forme = TirInfiniPrecis.FORME)
}

/** Le stick droit porte déjà la courbe Retardement et ce tir la demande aussi : changer de profil ne servirait à rien. */
internal fun MainActivity.dejaRetardement(regle: String): Boolean = regle.endsWith(SUFFIXE_RETARDEMENT) &&
    getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurStick_${scufProfile}_1", null)?.endsWith(SUFFIXE_RETARDEMENT) == true

/** Ce que l'appli a appris parle de règles « __fin » ou « __ret » : même tir, autre courbe (fonction pure, testée). */
internal fun convertirSuffixe(s: String, versRetardement: Boolean): String =
    if (versRetardement) s.replace("__fin", SUFFIXE_RETARDEMENT) else s.replace(SUFFIXE_RETARDEMENT, "__fin")

internal fun MainActivity.convertirAppris(on: Boolean) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val ed = p.edit()
    for ((k, v) in p.all) {
        if (v !is String || !k.contains("nba2k26.$PACK_COMPLET")) continue
        val nk = convertirSuffixe(k, on); val nv = convertirSuffixe(v, on)
        if (nk == k && nv == v) continue
        if (nk != k) ed.remove(k)
        ed.putString(nk, nv)
    }
    ed.apply()
    reglesFondEcrites.clear(); Oracle.jeuCharge = null
}

/** 3.604 : Retardement doux. Même courbe pour tous les tirs, mais qui monte moins vite ; copie de la préférence « retardementDoux », lue au démarrage. */
internal object Retardement { @Volatile var doux = false; @Volatile var ultra = false; @Volatile var melange = true }

/*
 * 3.605 : les deux courbes dans le même match : Retardement doux pour tirer (profil 1, et cache de L2), Retardement net pour les finitions avec R2 tenue
 * (cache de R2). Les règles du pack ne changent pas : au moment de demander un tir, « __ret » devient « __net » si R2 est tenue.
 * Pendant un tir, c'est la gâchette tenue au départ du geste qui compte : lâcher ou prendre R2 en plein tir ne change rien.
 */
internal const val SUFFIXE_NET = "__net"

/** Règle à écrire selon R2 (fonction pure, testée). */
internal fun regleMelange(regle: String, melange: Boolean, r2: Boolean): String =
    if (melange && r2 && regle.endsWith(SUFFIXE_RETARDEMENT)) regle.removeSuffix(SUFFIXE_RETARDEMENT) + SUFFIXE_NET else regle

internal fun MainActivity.melangeTirs(): Boolean = Retardement.doux && Retardement.melange && retardementActif()

/** Vrai pendant un geste du stick droit dans NBA 2K26 (le même seuil que le choix du poste). */
internal fun MainActivity.tirEnCours2k(): Boolean = kotlin.math.hypot(stickX[1], stickY[1]) >= 0.3f && jeuAnticipation().startsWith("nba2k26")

internal fun MainActivity.regleSelonR2(regle: String): String =
    if (!regle.endsWith(SUFFIXE_RETARDEMENT) || !melangeTirs()) regle
    else regleMelange(regle, true, if (kotlin.math.hypot(stickX[1], stickY[1]) >= 0.3f) (Finition.poste and 1) == 1 else gachetteTenue[1])

/** Version nette d'un tir Retardement ; mélange coupé : la version ordinaire. */
internal val REGLAGES_NETS: Map<String, ReglageStick> by lazy { TirInfiniPrecis.TECHNIQUES.associate { (id, nom) ->
    "$id$SUFFIXE_NET" to ReglageStick("nba2k26", 1, "$id$SUFFIXE_NET", "$nom : courbe Retardement net", "precis", ajuste = 10,
        regles = List(3) { "nba2k26:$id$SUFFIXE_NET" }, formes = listOf(Curve.TIR_RETARDEMENT_NET), explicite = true, forme = TirInfiniPrecis.FORME) } }

internal fun MainActivity.changerMelange(on: Boolean) {
    val g = JEUX_REGLAGE.firstOrNull { it.id == "nba2k26" } ?: return
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); rebuildKeepScroll(); return }
    val actif = (0..2).any { jeuReglageActif(g, it) } && retardementActif()
    if (actif && !scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return }
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putBoolean("retardementMelange", on).apply()
    Retardement.melange = on
    oublierTramesPretes()
    noterJournal("Stick droit", "courbe des tirs", if (on) "Retardement doux, et net avec R2 tenue" else "Retardement doux partout", false)
    if (actif) jeuSurTousProfils(g, true) else rebuildKeepScroll()
}

internal fun MainActivity.changerRetardementDoux(on: Boolean) {
    val g = JEUX_REGLAGE.firstOrNull { it.id == "nba2k26" } ?: return
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); rebuildKeepScroll(); return }
    val actif = (0..2).any { jeuReglageActif(g, it) } && retardementActif()
    if (actif && !scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return }
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putBoolean("retardementDoux", on).putBoolean("tirUltraRapide", false).apply()
    Retardement.doux = on; Retardement.ultra = false
    oublierTramesPretes()
    noterJournal("Stick droit", "courbe des tirs", if (on) "Retardement doux" else "Retardement", false)
    if (actif) jeuSurTousProfils(g, true) else { toast(if (on) "Retardement doux : prêt" else "Retardement normal : prêt"); rebuildKeepScroll() }
}

/**
 * 3.608 : tir ultra rapide. Prend la place de la courbe Retardement pour tous les tirs (mêmes règles, mêmes caches).
 * Coupé, l'appli revient à ce qu'il y avait avant : Retardement allumé ou non.
 */
internal fun MainActivity.changerUltraRapide(on: Boolean) {
    val g = JEUX_REGLAGE.firstOrNull { it.id == "nba2k26" } ?: return
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); rebuildKeepScroll(); return }
    val actif = (0..2).any { jeuReglageActif(g, it) }
    if (actif && !scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val avant = retardementActif()
    val apres = if (on) true else p.getBoolean("ultraAvant", true)
    val ed = p.edit().putBoolean("tirUltraRapide", on).putBoolean("retardementDoux", false).putBoolean("retardement", apres)
    if (on) ed.putBoolean("ultraAvant", avant)
    ed.apply()
    Retardement.ultra = on; Retardement.doux = false
    if (apres != avant) convertirAppris(apres)
    oublierTramesPretes()
    noterJournal("Stick droit", "courbe des tirs", if (on) "Tir ultra rapide" else if (apres) "Retardement" else "chaque tir reprend sa courbe d'avant", false)
    if (actif) jeuSurTousProfils(g, true) else { toast(if (on) "Tir ultra rapide : prêt" else "Tir ultra rapide coupé"); rebuildKeepScroll() }
}

internal fun MainActivity.changerRetardement(on: Boolean) {
    val g = JEUX_REGLAGE.firstOrNull { it.id == "nba2k26" } ?: return
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); rebuildKeepScroll(); return }
    val actif = (0..2).any { jeuReglageActif(g, it) }
    if (actif && !scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return }
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putBoolean("retardement", on).apply()
    convertirAppris(on)
    noterJournal("Stick droit", "courbe Retardement", if (on) "allumée pour tous les tirs" else "coupée : chaque tir reprend sa courbe d'avant", false)
    if (actif) jeuSurTousProfils(g, true) else toast(if (on) "Retardement : prêt pour NBA 2K26" else "Retardement coupé")
}

/** Une fois : si NBA 2K26 est actif, ses 3 profils sont refaits avec la courbe. Attend la fin d'un réglage en cours. */
internal fun MainActivity.retardementUneFois(essai: Int = 0) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (p.getBoolean("regles587", false)) return
    val g = JEUX_REGLAGE.firstOrNull { it.id == "nba2k26" } ?: return
    val actif = (0..2).any { jeuReglageActif(g, it) }
    if (actif && (jeuTousEnCours || !layersReady(avertir = false))) { if (essai < 60) main.postDelayed({ retardementUneFois(essai + 1) }, 3000L); return }
    p.edit().putBoolean("regles587", true).apply()
    convertirAppris(retardementActif())
    if (!actif) return
    toast("NBA 2K26 : règles de tir remises…")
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
