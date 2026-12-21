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
    PackCree("fc24", "attaquant", "Attaquant",
        sg = StickCree(st(EQUI, Curve.HYB_DRIBBLE), r2 = st(VIF, Curve.HYB_PREMIER_PAS), autre = st(PRECIS, Curve.HYB_TOUCHER)),
        sd = StickCree(st(VIF, Curve.HYB_GESTE), l2 = st(EQUI, Curve.HYB_VISION)),
        l2 = GachetteCree(ga("tir", 5, Curve.HYB_G_TIR), autre = ga("sprint", 25, Curve.HYB_G_SPRINT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYB_G_TIR), autre = ga("accelmax", 2, Curve.HYB_G_FOND), stickD = ga("accelfin", 75, Curve.HYB_G_PRECISION))),
    // Milieu : conduite fine pour orienter passes et contrôles, dribble équilibré au sprint ; stick droit équilibré, vif en mouvement ; sprint contrôlé qui se dose
    PackCree("fc24", "milieu", "Milieu",
        sg = StickCree(st(PRECIS, Curve.HYB_TOUCHER), r2 = st(EQUI, Curve.HYB_DRIBBLE), autre = st(EQUI, Curve.HYB_DEPLACEMENT)),
        sd = StickCree(st(EQUI, Curve.HYB_VISION), autre = st(VIF, Curve.HYB_GESTE)),
        l2 = GachetteCree(ga("visee", 100, Curve.HYB_G_VISEE), autre = ga("sprint", 25, Curve.HYB_G_SPRINT)),
        r2 = GachetteCree(ga("sprint", 25, Curve.HYB_G_SPRINT), stickG = ga("accel", 50, Curve.HYB_G_PROGRESSIF), stickD = ga("accelfin", 75, Curve.HYB_G_PRECISION))),
    // Défenseur : placement contrôlé, jockey précis (L2), course vive pour revenir (R2) ; changement de joueur précis au stick droit ; L2 jockey dosable, pression vive au sprint
    PackCree("fc24", "defenseur", "Défenseur",
        sg = StickCree(st(EQUI, Curve.HYB_DEPLACEMENT), l2 = st(PRECIS, Curve.HYB_TOUCHER), r2 = st(VIF, Curve.HYB_RUEE)),
        sd = StickCree(st(PRECIS, Curve.HYB_PASSE), autre = st(EQUI, Curve.HYB_VISION)),
        l2 = GachetteCree(ga("sprint", 25, Curve.HYB_G_SPRINT), autre = ga("tir", 5, Curve.HYB_G_TIR), stickG = ga("visee", 100, Curve.HYB_G_VISEE)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYB_G_TIR), autre = ga("visee", 100, Curve.HYB_G_VISEE), stickG = ga("accel", 50, Curve.HYB_G_PROGRESSIF))),
    // Attaquant + Tir (3.479), sous-pack de l'Attaquant : même stick droit et même L2, mais le stick gauche vise les tirs (précis et rond, fin au centre, vif au bord),
    // redevient le dribble explosif dès le sprint (R2) et le dribble contrôlé quand L2 est tenue ; R2 progressive quand tu inclines le stick gauche pour viser en courant
    PackCree("fc24", "attaquanttir", "Attaquant + Tir",
        sg = StickCree(st(PRECIS, Curve.HYB_VISEE_RETOURNEMENT), l2 = st(EQUI, Curve.HYB_DRIBBLE), r2 = st(VIF, Curve.HYB_PREMIER_PAS), autre = st(PRECIS, Curve.HYB_TOUCHER)),
        sd = StickCree(st(VIF, Curve.HYB_GESTE), l2 = st(EQUI, Curve.HYB_VISION)),
        l2 = GachetteCree(ga("tir", 5, Curve.HYB_G_TIR), autre = ga("sprint", 25, Curve.HYB_G_SPRINT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYB_G_TIR), autre = ga("accelmax", 2, Curve.HYB_G_FOND), stickG = ga("accel", 50, Curve.HYB_G_PROGRESSIF), stickD = ga("accelfin", 75, Curve.HYB_G_PRECISION))),

    // ----- F1 25 : direction au stick gauche, rapports au stick droit (aucun changement automatique), frein L2, accélérateur R2 -----
    PackCree("f1", "attaque", "Attaque / qualifications",
        sg = StickCree(st(PRECIS, Curve.HYB_DIRECTION), l2 = st(PRECIS, Curve.ENHANCED_PLUS)),
        sd = StickCree(st(VIF, Curve.RACINE_CUBIQUE)),
        l2 = GachetteCree(ga("frein", 50, Curve.CODA), autre = ga("freinfin", 100, Curve.ENHANCED_PRO)),
        r2 = GachetteCree(ga("accel", 50, Curve.SMOOTHERSTEP), stickG = ga("accelfin", 75, Curve.ENHANCED_PRO))),
    PackCree("f1", "sec", "Course sur le sec",
        sg = StickCree(st(PRECIS, Curve.HYB_DIRECTION), l2 = st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(st(VIF, Curve.RACINE_CUBIQUE)),
        l2 = GachetteCree(ga("freinfin", 100, Curve.HYB_FREIN)),
        r2 = GachetteCree(ga("accelfin", 75, Curve.HYB_ACCEL), stickG = ga("accelfin", 100, Curve.ENHANCED_PLUS))),
    PackCree("f1", "pluie", "Pluie",
        sg = StickCree(st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(st(PRECIS, Curve.QUARTIQUE)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("visee", 100, Curve.QUARTIQUE))),
    PackCree("f1", AntiBlocage.PACK, "Sans aides (ABS, antipatinage)",
        sg = StickCree(st(PRECIS, Curve.HYB_DIRECTION), l2 = st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(st(VIF, Curve.RACINE_CUBIQUE)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS), autre = ga("freinfin", 100, Curve.QUARTIQUE)),
        r2 = GachetteCree(ga("visee", 50, Curve.QUARTIQUE), autre = ga("accelfin", 50, Curve.QUARTIQUE))),

    PackCree("dav", "guerrier", "Guerrier",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), autre = st(PRECIS, Curve.ENHANCED_PLUS)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.QUART_CERCLE)),
        l2 = GachetteCree(ga("accelmax", 2, Curve.HYB_G_FOND), autre = ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PLUS))),
    PackCree("dav", "voleur", "Voleur",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), r2 = st(EQUI, Curve.ENHANCED)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), r2 = st(PRECIS, Curve.QUART_CERCLE)),
        l2 = GachetteCree(ga("accelmax", 2, Curve.HYB_G_FOND), autre = ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("accelmax", 2, Curve.HYB_G_FOND), autre = ga("tir", 5, Curve.HYPERBOLE), stickD = ga("visee", 100, Curve.ENHANCED_PLUS))),
    PackCree("dav", "mage", "Mage",
        sg = StickCree(st(PRECIS, Curve.XBOX_DELAYED), r2 = st(EQUI, Curve.ENHANCED)),
        sd = StickCree(st(PRECIS, Curve.QUART_CERCLE), l2 = st(EQUI, Curve.ENHANCED_PRO)),
        l2 = GachetteCree(ga("accelmax", 2, Curve.HYB_G_FOND), autre = ga("visee", 100, Curve.CATENAIRE)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYB_G_TIR), autre = ga("visee", 100, Curve.ENHANCED_PLUS), stickG = ga("accel", 50, Curve.SMOOTHERSTEP))),
    // Cible rapide (3.453, renommé en 3.484) : tout au stick droit, un coup rapide dans n'importe quel sens passe à la cible suivante, bord du stick à 100 % plus tôt
    PackCree("dav", "esquive", "Cible rapide",
        sg = StickCree(st(EQUI, Curve.HYB_DEPLACEMENT), l2 = st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.QUART_CERCLE)),
        l2 = GachetteCree(ga("accelmax", 2, Curve.HYB_G_FOND), autre = ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PLUS))),

    // ----- The Witcher 3 : épée et parade L2, signes R2 -----
    PackCree("w3", "epee", "Épée",
        sg = StickCree(st(VIF, Curve.XBOX_INSTANT), autre = st(EQUI, Curve.LOGISTIQUE)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.ENHANCED_PLUS)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED))),
    PackCree("w3", "signes", "Signes",
        sg = StickCree(st(PRECIS, Curve.CATENAIRE), autre = st(EQUI, Curve.CODA)),
        sd = StickCree(st(PRECIS, Curve.ENHANCED_PLUS), l2 = st(EQUI, Curve.PLATEAU_NET)),
        l2 = GachetteCree(ga("visee", 100, Curve.XBOX_DELAYED)),
        r2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PRO), stickG = ga("accel", 50, Curve.PLATEAU_NET))),
    PackCree("w3", "cheval", "Cheval et exploration",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.CATENAIRE), r2 = st(EQUI, Curve.SMOOTHERSTEP), autre = st(PRECIS, Curve.ENHANCED_PLUS)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.QUART_CERCLE)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("accelmax", 2, Curve.XBOX_INSTANT), autre = ga("sprint", 25, Curve.LOGISTIQUE))),

    // ----- NBA 2K26 : dribble et défense au stick gauche, mouvements et tir au stick droit, protection L2, sprint R2 -----
    // NBA 2K26 refait (3.449) : trois packs neufs, le stick droit garde le tir infiniment précis dans les trois ; stick gauche et gâchettes propres à chaque rôle
    PackCree("nba2k26", "nbameneur", "Meneur (dribble)",
        sg = StickCree(st(EQUI, Curve.HYB_DRIBBLE), l2 = st(EQUI, Curve.LOGISTIQUE), autre = st(PRECIS, Curve.CATENAIRE)),   // 3.467 : dribble contrôlé puis explosif
        sd = StickCree(TIR_INFINI),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PRO), autre = ga("accelmax", 2, Curve.XBOX_INSTANT))),
    PackCree("nba2k26", "nbashooteur", "Shooteur complet",
        sg = StickCree(st(EQUI, Curve.HYB_DRIBBLE), autre = st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(TIR_INFINI),
        l2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE)),
        r2 = GachetteCree(ga("sprint", 25, Curve.LOGISTIQUE))),
    PackCree("nba2k26", "nbafinisseur", "Finisseur au panier",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), autre = st(EQUI, Curve.SMOOTHERSTEP)),
        sd = StickCree(TIR_INFINI),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("accel", 50, Curve.SMOOTHERSTEP), stickG = ga("accelmax", 2, Curve.XBOX_INSTANT))),
    // Shooteur + feintes (3.449) : feinte de tir, jab step, hésitation, puis départ explosif ; stick gauche vif quand R2 (sprint) part après la feinte,
    // R2 instantanée quand le stick droit bouge (feinte) pour passer le défenseur
    PackCree("nba2k26", "nbashooteurfeinte", "Shooteur + feintes",
        sg = StickCree(st(EQUI, Curve.HYB_DRIBBLE), r2 = st(VIF, Curve.HYPERBOLE), autre = st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(TIR_INFINI),
        l2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE)),
        r2 = GachetteCree(ga("sprint", 25, Curve.LOGISTIQUE), stickD = ga("tir", 5, Curve.XBOX_INSTANT))),
    PackCree("swo", "blaster", "Blaster",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.CATENAIRE), autre = st(EQUI, Curve.CODA)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.ENHANCED_PLUS)),
        l2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE)),
        r2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT), autre = ga("visee", 100, Curve.ENHANCED_PRO))),
    PackCree("swo", "infiltration", "Infiltration",
        sg = StickCree(st(PRECIS, Curve.CATENAIRE), autre = st(EQUI, Curve.CODA)),
        sd = StickCree(st(PRECIS, Curve.HYB_VISEE_RETOURNEMENT), r2 = st(EQUI, Curve.PLATEAU_LEGER)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("accelfin", 75, Curve.HYB_ACCEL), autre = ga("visee", 100, Curve.QUART_CERCLE))),
    PackCree("swo", "speeder", "Speeder",
        sg = StickCree(st(VIF, Curve.XBOX_INSTANT), l2 = st(PRECIS, Curve.CATENAIRE), autre = st(PRECIS, Curve.XBOX_DELAYED)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.ENHANCED_PLUS)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("accelmax", 2, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PRO))),

    // ----- Horizon Forbidden West : déplacement et visée à l'arc, arc tendu L2, tir R2 -----
    PackCree("horizon", "archer", "Archer",
        sg = StickCree(st(PRECIS, Curve.XBOX_DELAYED), autre = st(EQUI, Curve.LOGISTIQUE)),
        sd = StickCree(st(PRECIS, Curve.HYB_ARC), r2 = st(EQUI, Curve.RAYLEIGH)),
        l2 = GachetteCree(ga("visee", 100, Curve.CATENAIRE)),
        r2 = GachetteCree(ga("accelfin", 75, Curve.HYB_ACCEL), autre = ga("visee", 100, Curve.ENHANCED_PLUS))),
    PackCree("horizon", "melee", "Mêlée",
        sg = StickCree(st(VIF, Curve.GAUSS_CUMULEE), l2 = st(PRECIS, Curve.XBOX_DELAYED), autre = st(EQUI, Curve.SMOOTHERSTEP)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.QUART_CERCLE)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PLUS))),
    PackCree("horizon", "exploration", "Exploration",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.CATENAIRE), autre = st(PRECIS, Curve.ENHANCED_PLUS)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.QUART_CERCLE)),
        l2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE)),
        r2 = GachetteCree(ga("accelmax", 2, Curve.XBOX_INSTANT), autre = ga("visee", 100, Curve.ENHANCED_PRO))),

    // ----- Cyberpunk 2077 : déplacement et conduite, visée et caméra, visée L2 (ou frein), tir R2 (ou accélérateur) -----
    PackCree("cp2077", "fusillade", "Fusillade",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.ENHANCED_PLUS), autre = st(EQUI, Curve.PLATEAU_MOYEN)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.CATENAIRE)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PRO))),
    PackCree("cp2077", "piratage", "Piratage",
        sg = StickCree(st(PRECIS, Curve.ENHANCED_PLUS), r2 = st(EQUI, Curve.CODA), autre = st(VIF, Curve.HYPERBOLE)),
        sd = StickCree(st(PRECIS, Curve.HYB_VISEE_RETOURNEMENT), r2 = st(EQUI, Curve.PLATEAU_MOYEN)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("accelfin", 75, Curve.HYB_ACCEL), autre = ga("visee", 100, Curve.ENHANCED_PRO))),
    PackCree("cp2077", "conduite", "Conduite",
        sg = StickCree(st(EQUI, Curve.HYB_DEPLACEMENT), l2 = st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(st(PRECIS, Curve.CATENAIRE), r2 = st(EQUI, Curve.CODA)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("accelfin", 75, Curve.HYB_ACCEL), stickG = ga("accel", 50, Curve.SMOOTHERSTEP))),

    // ----- Kingdom Come: Deliverance 2 : déplacement et cheval, caméra et direction d'attaque, parade L2 (ou arc), attaque R2 (ou décocher) -----
    PackCree("kcd2", "epee", "Épée",
        sg = StickCree(st(EQUI, Curve.HYB_DEPLACEMENT), l2 = st(PRECIS, Curve.CATENAIRE), autre = st(VIF, Curve.HYPERBOLE)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.CATENAIRE)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PRO))),
    PackCree("kcd2", "archer", "Archer",
        sg = StickCree(st(PRECIS, Curve.CATENAIRE), r2 = st(EQUI, Curve.SMOOTHERSTEP)),
        sd = StickCree(st(PRECIS, Curve.HYB_ARC), l2 = st(PRECIS, Curve.QUARTIQUE)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("accelfin", 75, Curve.HYB_ACCEL))),
    PackCree("kcd2", "infiltration", "Infiltration",
        sg = StickCree(st(PRECIS, Curve.CATENAIRE), r2 = st(EQUI, Curve.SMOOTHERSTEP), autre = st(VIF, Curve.HYPERBOLE)),
        sd = StickCree(st(EQUI, Curve.HYB_CAMERA), l2 = st(PRECIS, Curve.QUARTIQUE)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE))),

    // ----- Ghost of Tsushima : déplacement et cheval, caméra, postures et arc, visée L2, tir R2 -----
    PackCree("got", "pierre", "Pierre",
        sg = StickCree(st(EQUI, Curve.HYB_DEPLACEMENT), l2 = st(PRECIS, Curve.CATENAIRE), autre = st(VIF, Curve.HYPERBOLE)),
        sd = StickCree(st(EQUI, Curve.HYB_CAMERA), l2 = st(PRECIS, Curve.CATENAIRE)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PRO))),
    PackCree("got", "eau", "Eau",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.CATENAIRE)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PRO))),
    PackCree("got", "vent", "Vent",
        sg = StickCree(st(VIF, Curve.XBOX_INSTANT), autre = st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.QUARTIQUE)),
        l2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE)),
        r2 = GachetteCree(ga("accelmax", 2, Curve.XBOX_INSTANT), autre = ga("visee", 100, Curve.ENHANCED_PRO))),
    PackCree("got", "lune", "Lune",
        sg = StickCree(st(PRECIS, Curve.ENHANCED_PLUS), r2 = st(EQUI, Curve.CODA)),
        sd = StickCree(st(EQUI, Curve.HYB_CAMERA), l2 = st(PRECIS, Curve.CATENAIRE)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("accelfin", 75, Curve.HYB_ACCEL))),
    PackCree("got", "fantome", "Fantôme",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), autre = st(EQUI, Curve.PLATEAU_MOYEN)),
        sd = StickCree(st(VIF, Curve.HYB_CAMERA_VIVE), l2 = st(PRECIS, Curve.QUART_CERCLE)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("accelmax", 2, Curve.RACINE_CUBIQUE), autre = ga("sprint", 25, Curve.CODA)))
)

/**
 * Forme de stick (0 cercle, 1 carré arrondi, 2 carré) de chaque pack, écrite à la main pour chaque jeu et chaque stick : trois valeurs, pour un état précis, équilibré et vif.
 * Le stick de déplacement est carré (la diagonale garde toute sa force), celui de visée est rond (même vitesse dans toutes les directions), et la précision arrondit.
 * Les trois seules formes que la manette connaît (code 0x13, premier octet).
 */
internal val FORMES_CREES: Map<String, IntArray> = mapOf(
    "fc24|0|attaquant" to intArrayOf(1, 2, 2), "fc24|0|milieu" to intArrayOf(0, 1, 2), "fc24|0|defenseur" to intArrayOf(1, 2, 2),
    "fc24|1|attaquant" to intArrayOf(1, 2, 2), "fc24|1|milieu" to intArrayOf(0, 1, 2), "fc24|1|defenseur" to intArrayOf(0, 1, 2), "fc24|0|attaquanttir" to intArrayOf(0, 1, 2), "fc24|1|attaquanttir" to intArrayOf(1, 2, 2),
    "f1|0|attaque" to intArrayOf(0, 1, 1), "f1|0|sec" to intArrayOf(0, 1, 1), "f1|0|pluie" to intArrayOf(0, 0, 1), "f1|0|${AntiBlocage.PACK}" to intArrayOf(0, 1, 1),
    "f1|1|attaque" to intArrayOf(0, 1, 2), "f1|1|sec" to intArrayOf(0, 1, 2), "f1|1|pluie" to intArrayOf(0, 1, 2), "f1|1|${AntiBlocage.PACK}" to intArrayOf(0, 1, 2),
    "dav|0|guerrier" to intArrayOf(1, 2, 2), "dav|0|voleur" to intArrayOf(1, 2, 2), "dav|0|mage" to intArrayOf(0, 1, 2), "dav|0|esquive" to intArrayOf(1, 2, 2),
    "dav|1|guerrier" to intArrayOf(0, 1, 2), "dav|1|voleur" to intArrayOf(0, 1, 2), "dav|1|mage" to intArrayOf(0, 1, 1), "dav|1|esquive" to intArrayOf(0, 1, 2),
    "w3|0|epee" to intArrayOf(1, 2, 2), "w3|0|signes" to intArrayOf(0, 1, 2), "w3|0|cheval" to intArrayOf(1, 2, 2),
    "w3|1|epee" to intArrayOf(0, 1, 2), "w3|1|signes" to intArrayOf(0, 1, 1), "w3|1|cheval" to intArrayOf(0, 1, 2),
    "nba2k26|0|nbameneur" to intArrayOf(1, 2, 2), "nba2k26|0|nbashooteur" to intArrayOf(0, 1, 2), "nba2k26|0|nbashooteurfeinte" to intArrayOf(0, 1, 2), "nba2k26|0|nbafinisseur" to intArrayOf(1, 2, 2),
    "nba2k26|1|nbameneur" to intArrayOf(TirInfiniPrecis.FORME, TirInfiniPrecis.FORME, TirInfiniPrecis.FORME), "nba2k26|1|nbashooteur" to intArrayOf(TirInfiniPrecis.FORME, TirInfiniPrecis.FORME, TirInfiniPrecis.FORME), "nba2k26|1|nbafinisseur" to intArrayOf(TirInfiniPrecis.FORME, TirInfiniPrecis.FORME, TirInfiniPrecis.FORME), "nba2k26|1|nbashooteurfeinte" to intArrayOf(TirInfiniPrecis.FORME, TirInfiniPrecis.FORME, TirInfiniPrecis.FORME),
    "swo|0|blaster" to intArrayOf(1, 2, 2), "swo|0|infiltration" to intArrayOf(0, 1, 2), "swo|0|speeder" to intArrayOf(1, 2, 2),
    "swo|1|blaster" to intArrayOf(0, 0, 1), "swo|1|infiltration" to intArrayOf(0, 0, 0), "swo|1|speeder" to intArrayOf(0, 0, 1),
    "horizon|0|archer" to intArrayOf(0, 1, 2), "horizon|0|melee" to intArrayOf(1, 2, 2), "horizon|0|exploration" to intArrayOf(1, 2, 2),
    "horizon|1|archer" to intArrayOf(0, 0, 0), "horizon|1|melee" to intArrayOf(0, 0, 1), "horizon|1|exploration" to intArrayOf(0, 0, 1),
    "cp2077|0|fusillade" to intArrayOf(1, 2, 2), "cp2077|0|piratage" to intArrayOf(0, 1, 2), "cp2077|0|conduite" to intArrayOf(0, 1, 1),
    "cp2077|1|fusillade" to intArrayOf(0, 0, 1), "cp2077|1|piratage" to intArrayOf(0, 0, 0), "cp2077|1|conduite" to intArrayOf(0, 0, 0),
    "kcd2|0|epee" to intArrayOf(1, 2, 2), "kcd2|0|archer" to intArrayOf(0, 1, 2), "kcd2|0|infiltration" to intArrayOf(0, 1, 2),
    "kcd2|1|epee" to intArrayOf(0, 0, 1), "kcd2|1|archer" to intArrayOf(0, 0, 0), "kcd2|1|infiltration" to intArrayOf(0, 0, 1),
    "got|0|pierre" to intArrayOf(1, 2, 2), "got|0|eau" to intArrayOf(1, 2, 2), "got|0|vent" to intArrayOf(1, 2, 2), "got|0|lune" to intArrayOf(1, 2, 2), "got|0|fantome" to intArrayOf(1, 2, 2),
    "got|1|pierre" to intArrayOf(0, 0, 1), "got|1|eau" to intArrayOf(0, 0, 1), "got|1|vent" to intArrayOf(0, 0, 1), "got|1|lune" to intArrayOf(0, 0, 1), "got|1|fantome" to intArrayOf(0, 0, 1)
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
    "fc24" to listOf("attaquant", "milieu", "defenseur"),
    "f1" to listOf("attaque", "sec", "pluie"),
    "dav" to listOf("guerrier", "voleur", "mage"),
    "w3" to listOf("epee", "signes", "cheval"),
    "nba2k26" to listOf("nbameneur", "nbashooteur", "nbafinisseur"),
    "swo" to listOf("blaster", "infiltration", "speeder"),
    "horizon" to listOf("archer", "melee", "exploration"),
    "cp2077" to listOf("fusillade", "piratage", "conduite"),
    "kcd2" to listOf("epee", "archer", "infiltration"),
    "got" to listOf("pierre", "eau", "vent")
)
