package com.vonmi.manetteconfig

/*
 * Préréglages créés pour chaque jeu, écrits à la main et indépendants du préréglage du jeu : aucun objectif, aucune règle ni aucune action n'est repris
 * d'OBJECTIFS_JEU, de REGLES_DEFAUT, de reglagesOrigine ou de GACHETTE_STICK_JEU. Chaque pack (compétitif, précision, tournoi) donne à chaque stick et à chaque
 * gâchette ses propres courbes, prises dans les dix-huit courbes ajoutées à l'appli (dont trois courbes à plateau central, essayées dans quelques états d'équilibre), et ses propres changements automatiques. Valeurs choisies d'après l'usage
 * de chaque jeu, à vérifier en jeu.
 *
 * Packs refaits avec les courbes hybrides (3.468) : l'état de base de chaque stick et gâchette prend l'hybride de son rôle.
 * Packs par usage (3.433) : les packs Compétitif, Précision et Tournoi sont retirés ; chaque jeu a ses packs nommés selon leur usage, un par profil (PACKS_PAR_PROFIL).
 *
 * Un stick ou une gâchette a un état de base et, au plus, un état de rechange par déclencheur ; les états de rechange sont aussi des réglages (ids « c_pack_… »).
 */

/** État d'un stick : objectif (zone morte, sensibilité, forme du stick) et une ou deux courbes. */
internal class EtatStick(val objectif: String, val formes: List<Curve>)

/** Stick d'un préréglage créé : état de base, puis état pris quand L2 est tenue, quand R2 est tenue, quand l'autre stick est poussé (null = rien ne change). */
internal class StickCree(val base: EtatStick, val l2: EtatStick? = null, val r2: EtatStick? = null, val autre: EtatStick? = null)

/** État d'une gâchette : action (son nom dans le jeu et sa zone morte), course en pour cent et une ou deux courbes. */
internal class EtatGachette(val action: String, val course: Int, val formes: List<Curve>)

/** Gâchette d'un préréglage créé : état de base, puis état pris quand l'autre gâchette est tenue, quand le stick gauche est poussé, quand le stick droit est poussé. */
internal class GachetteCree(val base: EtatGachette, val autre: EtatGachette? = null, val stickG: EtatGachette? = null, val stickD: EtatGachette? = null)

/** Pack d'un jeu : stick gauche, stick droit, L2 et R2. */
internal class PackCree(val jeu: String, val id: String, val nom: String, val sg: StickCree, val sd: StickCree, val l2: GachetteCree, val r2: GachetteCree)

private const val PRECIS = "precis"
private const val EQUI = "equilibre"
private const val VIF = "reactif"

private fun st(objectif: String, vararg formes: Curve) = EtatStick(objectif, formes.toList())

private fun ga(action: String, course: Int, vararg formes: Curve) = EtatGachette(action, course, formes.toList())

/** État du stick droit de NBA 2K26 dans les packs : le tir infiniment précis (courbe quartique, forme ronde). Le pack désigne le réglage « tirmax » (PACKS_JEU), qui porte la place. */
private val TIR_INFINI = EtatStick(PRECIS, TirInfiniPrecis.FORMES)

internal val PACKS_CREES: List<PackCree> = listOf(
    // ----- EA FC 24 (3.478) : un pack par poste, attaquant, milieu, défenseur ; stick gauche déplacement / dribble, stick droit gestes (ou changement de joueur en défense), L2 jockey, R2 sprint -----
    // Attaquant : dribble explosif, départ vif dès le sprint, stick gauche fin pendant un geste ; stick droit instantané pour les gestes ; R2 vive, dribble fin pendant un geste
    // 3.582 : un seul pack, tous les postes (voir Fc24Postes582.kt). Stick gauche : visée des tirs, précis en jockey (L2) et pendant un geste, départ vif au sprint (R2)
    PackCree("fc24", "fc24postes", "Tous les postes",
        sg = StickCree(st(PRECIS, Curve.HYB_VISEE_RETOURNEMENT), l2 = st(PRECIS, Curve.HYB_TOUCHER), r2 = st(VIF, Curve.HYB_PREMIER_PAS), autre = st(PRECIS, Curve.HYB_TOUCHER)),
        sd = StickCree(st(VIF, Curve.HYB_GESTE), l2 = st(PRECIS, Curve.HYB_PASSE), r2 = st(EQUI, Curve.HYB_VISION)),
        l2 = GachetteCree(ga("tir", 5, Curve.HYB_G_TIR), autre = ga("sprint", 25, Curve.HYB_G_SPRINT), stickG = ga("visee", 100, Curve.HYB_G_VISEE)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYB_G_TIR), autre = ga("accelmax", 2, Curve.HYB_G_FOND), stickG = ga("accel", 50, Curve.HYB_G_PROGRESSIF), stickD = ga("accelfin", 75, Curve.HYB_G_PRECISION))),

    // ----- F1 25 : direction au stick gauche, rapports au stick droit (aucun changement automatique), frein L2, accélérateur R2 -----
    // 3.585 : un seul pack ; pluie et sans aides sont des interrupteurs (voir F1Unique585.kt)
    PackCree("f1", "complet", "Tout en un",
        sg = StickCree(st(PRECIS, Curve.HYB_DIRECTION), l2 = st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(st(VIF, Curve.RACINE_CUBIQUE)),
        l2 = GachetteCree(ga("freinfin", 100, Curve.HYB_FREIN), autre = ga("frein", 50, Curve.CODA)),
        r2 = GachetteCree(ga("accelfin", 75, Curve.HYB_ACCEL), autre = ga("accel", 50, Curve.SMOOTHERSTEP), stickG = ga("accelfin", 100, Curve.ENHANCED_PLUS))),

    PackCree("dav", "complet", "Tout en un",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.CATENAIRE), r2 = st(EQUI, Curve.ENHANCED), autre = st(PRECIS, Curve.ENHANCED_PLUS)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.QUART_CERCLE), r2 = st(EQUI, Curve.ENHANCED_PRO)),
        l2 = GachetteCree(ga("accelmax", 2, Curve.HYB_G_FOND), autre = ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PLUS), stickG = ga("accel", 50, Curve.SMOOTHERSTEP))),

    // ----- The Witcher 3 : épée et parade L2, signes R2 -----
    PackCree("w3", "complet", "Tout en un",
        sg = StickCree(st(VIF, Curve.XBOX_INSTANT), l2 = st(PRECIS, Curve.CATENAIRE), r2 = st(EQUI, Curve.SMOOTHERSTEP), autre = st(EQUI, Curve.LOGISTIQUE)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.ENHANCED_PLUS), r2 = st(EQUI, Curve.PLATEAU_NET)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED))),

    // ----- NBA 2K26 : dribble et défense au stick gauche, mouvements et tir au stick droit, protection L2, sprint R2 -----
    // NBA 2K26 refait (3.449) : trois packs neufs, le stick droit garde le tir infiniment précis dans les trois ; stick gauche et gâchettes propres à chaque rôle
    PackCree("nba2k26", "nbapostes", "Tous les postes",
        sg = StickCree(st(EQUI, Curve.HYB_DRIBBLE), autre = st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(TIR_INFINI),
        l2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE)),
        r2 = GachetteCree(ga("sprint", 25, Curve.LOGISTIQUE))),
    PackCree("swo", "complet", "Tout en un",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.CATENAIRE), autre = st(EQUI, Curve.CODA)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.ENHANCED_PLUS), r2 = st(EQUI, Curve.PLATEAU_LEGER)),
        l2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE)),
        r2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT), autre = ga("visee", 100, Curve.ENHANCED_PRO))),

    // ----- Horizon Forbidden West : déplacement et visée à l'arc, arc tendu L2, tir R2 -----
    PackCree("horizon", "complet", "Tout en un",
        sg = StickCree(st(VIF, Curve.GAUSS_CUMULEE), l2 = st(PRECIS, Curve.XBOX_DELAYED), autre = st(EQUI, Curve.SMOOTHERSTEP)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.HYB_ARC), r2 = st(EQUI, Curve.RAYLEIGH)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PLUS))),

    // ----- Cyberpunk 2077 : déplacement et conduite, visée et caméra, visée L2 (ou frein), tir R2 (ou accélérateur) -----
    PackCree("cp2077", "complet", "Tout en un",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.ENHANCED_PLUS), r2 = st(EQUI, Curve.HYB_DEPLACEMENT), autre = st(EQUI, Curve.PLATEAU_MOYEN)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.HYB_VISEE_RETOURNEMENT), r2 = st(EQUI, Curve.CODA)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PRO))),

    // ----- Kingdom Come: Deliverance 2 : déplacement et cheval, caméra et direction d'attaque, parade L2 (ou arc), attaque R2 (ou décocher) -----
    PackCree("kcd2", "complet", "Tout en un",
        sg = StickCree(st(EQUI, Curve.HYB_DEPLACEMENT), l2 = st(PRECIS, Curve.CATENAIRE), autre = st(VIF, Curve.HYPERBOLE)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.HYB_ARC)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PRO))),

    // ----- Ghost of Tsushima : déplacement et cheval, caméra, postures et arc, visée L2, tir R2 -----
    PackCree("got", "complet", "Tout en un",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.CATENAIRE), r2 = st(EQUI, Curve.CODA)),
        sd = StickCree(st(EQUI, Curve.HYB_CAMERA), l2 = st(PRECIS, Curve.QUARTIQUE), r2 = st(VIF, Curve.HYB_CAMERA_VIVE)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PRO))),

    // ----- 13.6, Wo Long : déplacement posé, caméra vive en combat, visée fine L2, sorts R2 -----
    PackCree("wolong", "complet", "Tout en un",
        sg = StickCree(st(EQUI, Curve.HYB_DEPLACEMENT), l2 = st(PRECIS, Curve.CATENAIRE), autre = st(VIF, Curve.HYPERBOLE)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.HYB_ARC)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PRO))),

    // ----- 13.6, Banishers : déplacement posé, caméra vive en combat, visée au fusil L2, attaque lourde ou tir R2 -----
    PackCree("banishers", "complet", "Tout en un",
        sg = StickCree(st(EQUI, Curve.HYB_DEPLACEMENT), l2 = st(PRECIS, Curve.CATENAIRE), autre = st(VIF, Curve.HYPERBOLE)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.HYB_VISEE_RETOURNEMENT)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PLUS)))
)

/**
 * Forme de stick (0 cercle, 1 carré arrondi, 2 carré) de chaque pack, écrite à la main pour chaque jeu et chaque stick : trois valeurs, pour un état précis, équilibré et vif.
 * Le stick de déplacement est carré (la diagonale garde toute sa force), celui de visée est rond (même vitesse dans toutes les directions), et la précision arrondit.
 * Les trois seules formes que la manette connaît (code 0x13, premier octet).
 */
internal val FORMES_CREES: Map<String, IntArray> = mapOf(
    // 3.584 : packs uniques « Tout en un »
    "dav|0|complet" to intArrayOf(1, 2, 2), "dav|1|complet" to intArrayOf(0, 1, 2),
    "w3|0|complet" to intArrayOf(1, 2, 2), "w3|1|complet" to intArrayOf(0, 1, 2),
    "swo|0|complet" to intArrayOf(1, 2, 2), "swo|1|complet" to intArrayOf(0, 1, 1),
    "horizon|0|complet" to intArrayOf(1, 2, 2), "horizon|1|complet" to intArrayOf(0, 1, 1),
    "cp2077|0|complet" to intArrayOf(1, 2, 2), "cp2077|1|complet" to intArrayOf(0, 1, 1),
    "kcd2|0|complet" to intArrayOf(1, 2, 2), "kcd2|1|complet" to intArrayOf(0, 1, 2),
    "got|0|complet" to intArrayOf(1, 2, 2), "got|1|complet" to intArrayOf(0, 1, 2),
    "wolong|0|complet" to intArrayOf(1, 2, 2), "wolong|1|complet" to intArrayOf(0, 1, 2), "banishers|0|complet" to intArrayOf(1, 2, 2), "banishers|1|complet" to intArrayOf(0, 1, 2),
    "fc24|0|fc24postes" to intArrayOf(0, 1, 2), "fc24|1|fc24postes" to intArrayOf(1, 2, 2),
    "f1|0|complet" to intArrayOf(0, 1, 1), "f1|1|complet" to intArrayOf(0, 1, 2),
    "nba2k26|0|nbapostes" to intArrayOf(0, 1, 2),
    "nba2k26|1|nbapostes" to intArrayOf(TirInfiniPrecis.FORME, TirInfiniPrecis.FORME, TirInfiniPrecis.FORME),
)

/** Packs dont aucun menu « Quand je… passe à » ne reste vide : un état non prévu vise le réglage lui-même (aucun changement). */
internal fun menusRemplis(p: PackCree): Boolean = true   // tous les packs : aucun menu vide

/** Forme du stick d'un état, d'après son objectif : précis, équilibré ou vif. */
internal fun formeCree(jeu: String, side: Int, pack: String, objectif: String): Int =
    FORMES_CREES.getValue("$jeu|$side|$pack")[when (objectif) { "precis" -> 0; "equilibre" -> 1; else -> 2 }]

private fun nomObjectifCree(objectif: String) = when (objectif) { "precis" -> "précis"; "equilibre" -> "équilibré"; else -> "vif" }

private fun nomActionCree(jeu: String, side: Int, action: String): String =
    ACTIONS_GACHETTE.firstOrNull { it.id == action }?.let { nomActionJeu(jeu, side, it) } ?: action

/**
 * Réglages de stick des packs créés : pour chaque pack et chaque stick, le réglage « c_pack » (état de base, ses règles visent les états de rechange)
 * et un réglage par état de rechange (« c_pack_l2 », « c_pack_r2 », « c_pack_au »), sans règle. Chacun porte ses propres courbes.
 */
internal fun reglagesSticksCrees(): List<ReglageStick> {
    val liste = ArrayList<ReglageStick>()
    for (p in PACKS_CREES) for (side in 0..1) {
        // Le stick droit de 2K26 est le réglage « tir infiniment précis » (TirInfiniPrecis.REGLAGE), pas un réglage du pack
        if (p.jeu == "nba2k26" && side == 1) continue
        val c = if (side == 0) p.sg else p.sd
        val etats = listOf(Triple("_l2", c.l2, "quand L2 est tenue"), Triple("_r2", c.r2, "quand R2 est tenue"), Triple("_au", c.autre, "quand l'autre stick est poussé"))
        // Un état que le pack ne prévoit pas vise le réglage lui-même quand les menus doivent tous être remplis (menusRemplis)
        // État absent du pack : emprunté au premier autre pack du même jeu qui en a un (packs combinés), sinon le réglage lui-même
        val cles = etats.mapIndexed { k, (suffixe, e, _) ->
            if (e != null) "${p.jeu}:c_${p.id}$suffixe"
            else "${p.jeu}:c_${p.id}" }
        val resume = etats.mapNotNull { (_, e, quand) -> e?.let { ", ${nomObjectifCree(it.objectif)} $quand" } }.joinToString("")
        liste.add(ReglageStick(p.jeu, side, "c_${p.id}", "Pack ${p.nom} : ${nomObjectifCree(c.base.objectif)}$resume", c.base.objectif, null, null, 0, cles, c.base.formes, true, formeCree(p.jeu, side, p.id, c.base.objectif)))
        for ((suffixe, e, quand) in etats) if (e != null)
            liste.add(ReglageStick(p.jeu, side, "c_${p.id}$suffixe", "Pack ${p.nom} : ${nomObjectifCree(e.objectif)} $quand", e.objectif, null, null, 0, listOf("", "", ""), e.formes, true, formeCree(p.jeu, side, p.id, e.objectif)))
    }
    return liste
}

/**
 * Réglages de gâchette des packs créés : « c_pack » (état de base, ses règles visent les états de rechange) et un réglage par état de rechange
 * (« c_pack_au » quand l'autre gâchette est tenue, « c_pack_sg » et « c_pack_sd » quand le stick gauche ou droit est poussé). Chacun porte sa course et ses courbes.
 */
internal fun reglagesGachettesCrees(): List<ReglageGachette> {
    val liste = ArrayList<ReglageGachette>()
    for (p in PACKS_CREES) for (side in 0..1) {
        val c = if (side == 0) p.l2 else p.r2
        val autreCote = if (side == 0) "R2" else "L2"
        val etats = listOf(Triple("_au", c.autre, "quand $autreCote est tenue"), Triple("_sg", c.stickG, "quand le stick gauche est poussé"), Triple("_sd", c.stickD, "quand le stick droit est poussé"))
        // Un état que le pack ne prévoit pas vise le réglage lui-même quand les menus doivent tous être remplis (menusRemplis)
        // État absent du pack : emprunté au premier autre pack du même jeu qui en a un (packs combinés), sinon le réglage lui-même
        fun cle(suffixe: String, e: EtatGachette?): String? = if (e != null) "${p.jeu}:c_${p.id}$suffixe"
            else "${p.jeu}:c_${p.id}"
        val resume = etats.mapNotNull { (_, e, quand) -> e?.let { ", ${nomActionCree(p.jeu, side, it.action)} $quand" } }.joinToString("")
        liste.add(ReglageGachette(p.jeu, side, "c_${p.id}", "Pack ${p.nom} : ${nomActionCree(p.jeu, side, c.base.action)}$resume", c.base.action, null,
            ProfilGachette(c.base.course, c.base.formes), true, cle("_au", c.autre), cle("_sg", c.stickG), cle("_sd", c.stickD)))
        for ((suffixe, e, quand) in etats) if (e != null)
            liste.add(ReglageGachette(p.jeu, side, "c_${p.id}$suffixe", "Pack ${p.nom} : ${nomActionCree(p.jeu, side, e.action)} $quand", e.action, null,
                ProfilGachette(e.course, e.formes), true))
    }
    return liste
}


/** Packs d'un réglage créé : « c_a » → [a], « m_a__b » (pack a combiné avec b) → [a, b]. */
internal fun packsDuReglage(jeu: String, rid: String?): List<PackCree> {
    if (rid == null) return emptyList()
    val ids = when { rid.startsWith("m_") -> rid.removePrefix("m_").split("__"); rid.startsWith("c_") -> listOf(rid.removePrefix("c_")); else -> return emptyList() }
    return ids.mapNotNull { id -> PACKS_CREES.firstOrNull { it.jeu == jeu && it.id == id } }
}

/**
 * Packs combinés (ex. Défense + Tournoi) : base du premier pack ; chaque changement automatique vient du premier pack s'il le prévoit, sinon du second,
 * sinon le réglage garde sa base. Les états de rechange restent ceux de leur pack (« c_pack_l2 »…).
 */
internal fun reglagesSticksCombines(): List<ReglageStick> {
    val liste = ArrayList<ReglageStick>()
    for (a in PACKS_CREES) for (b in PACKS_CREES) if (a.jeu == b.jeu && a.id != b.id) for (side in 0..1) {
        if (a.jeu == "nba2k26" && side == 1) continue
        val ca = if (side == 0) a.sg else a.sd; val cb = if (side == 0) b.sg else b.sd
        val rid = "m_${a.id}__${b.id}"
        val cles = listOf("_l2", "_r2", "_au").mapIndexed { k, suffixe ->
            val ea = listOf(ca.l2, ca.r2, ca.autre)[k]; val eb = listOf(cb.l2, cb.r2, cb.autre)[k]
            if (ea != null) "${a.jeu}:c_${a.id}$suffixe" else if (eb != null) "${a.jeu}:c_${b.id}$suffixe" else "${a.jeu}:$rid"
        }
        liste.add(ReglageStick(a.jeu, side, rid, "Packs ${a.nom} + ${b.nom}", ca.base.objectif, null, null, 0, cles, ca.base.formes, true, formeCree(a.jeu, side, a.id, ca.base.objectif)))
    }
    return liste
}

internal fun reglagesGachettesCombines(): List<ReglageGachette> {
    val liste = ArrayList<ReglageGachette>()
    for (a in PACKS_CREES) for (b in PACKS_CREES) if (a.jeu == b.jeu && a.id != b.id) for (side in 0..1) {
        val ca = if (side == 0) a.l2 else a.r2; val cb = if (side == 0) b.l2 else b.r2
        val rid = "m_${a.id}__${b.id}"
        fun cle(suffixe: String, ea: EtatGachette?, eb: EtatGachette?): String =
            if (ea != null) "${a.jeu}:c_${a.id}$suffixe" else if (eb != null) "${a.jeu}:c_${b.id}$suffixe" else "${a.jeu}:$rid"
        liste.add(ReglageGachette(a.jeu, side, rid, "Packs ${a.nom} + ${b.nom}", ca.base.action, null, ProfilGachette(ca.base.course, ca.base.formes), true,
            cle("_au", ca.autre, cb.autre), cle("_sg", ca.stickG, cb.stickG), cle("_sd", ca.stickD, cb.stickD)))
    }
    return liste
}

/** Pack de chaque profil (profil 1, 2, 3) à la sélection du jeu ; les autres packs du jeu (ex. Sans aides, Lune, Fantôme) se choisissent à la main. */
internal val PACKS_PAR_PROFIL: Map<String, List<String>> = mapOf(
    "fc24" to listOf("fc24postes", "fc24postes", "fc24postes"),
    "f1" to listOf("complet", "complet", "complet"),
    "dav" to listOf("complet", "complet", "complet"),
    "w3" to listOf("complet", "complet", "complet"),
    // 3.573 : un seul pack sur les 3 profils : les deux profils que vous ne jouez pas servent de cache pour les tirs (Cache573.kt)
    "nba2k26" to listOf("nbapostes", "nbapostes", "nbapostes"),
    "swo" to listOf("complet", "complet", "complet"),
    "horizon" to listOf("complet", "complet", "complet"),
    "cp2077" to listOf("complet", "complet", "complet"),
    "kcd2" to listOf("complet", "complet", "complet"),
    "got" to listOf("complet", "complet", "complet"),
    "wolong" to listOf("complet", "complet", "complet"), "banishers" to listOf("complet", "complet", "complet")
)
