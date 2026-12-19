package com.vonmi.manetteconfig

/*
 * Préréglages créés pour chaque jeu, écrits à la main et indépendants du préréglage du jeu : aucun objectif, aucune règle ni aucune action n'est repris
 * d'OBJECTIFS_JEU, de REGLES_DEFAUT, de reglagesOrigine ou de GACHETTE_STICK_JEU. Chaque pack (compétitif, précision, tournoi) donne à chaque stick et à chaque
 * gâchette ses propres courbes, prises dans les dix-huit courbes ajoutées à l'appli (dont trois courbes à plateau central, essayées dans quelques états d'équilibre), et ses propres changements automatiques. Valeurs choisies d'après l'usage
 * de chaque jeu, à vérifier en jeu.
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
    // ----- EA FC 24 : dribble au stick gauche, feintes au droit, jockey L2, sprint R2 (le dribble fin de R2 pendant un geste a été essayé en jeu) -----
    PackCree("fc24", "competitif", "Compétitif",
        sg = StickCree(st(VIF, Curve.GAUSS_CUMULEE), l2 = st(EQUI, Curve.CODA), autre = st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(st(VIF, Curve.HYPERBOLE)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT), autre = ga("sprint", 25, Curve.LOGISTIQUE)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PLUS), stickD = ga("accelfin", 75, Curve.ENHANCED_PRO))),
    PackCree("fc24", "precision", "Précision",
        sg = StickCree(st(PRECIS, Curve.CATENAIRE), r2 = st(EQUI, Curve.LOGISTIQUE)),
        sd = StickCree(st(PRECIS, Curve.QUART_CERCLE), autre = st(EQUI, Curve.RAYLEIGH)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("accelfin", 75, Curve.ENHANCED_PRO), autre = ga("visee", 100, Curve.QUARTIQUE), stickG = ga("accel", 50, Curve.SMOOTHERSTEP))),
    PackCree("fc24", "tournoi", "Tournoi",
        sg = StickCree(st(VIF, Curve.XBOX_INSTANT), l2 = st(PRECIS, Curve.XBOX_DELAYED), autre = st(PRECIS, Curve.ENHANCED_PLUS)),
        sd = StickCree(st(VIF, Curve.RACINE_CUBIQUE), l2 = st(EQUI, Curve.ENHANCED)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT), autre = ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("accelmax", 2, Curve.XBOX_INSTANT), autre = ga("sprint", 25, Curve.LOGISTIQUE), stickD = ga("accelfin", 75, Curve.ENHANCED_PRO))),
    // Tirs (pack de FC 24 pris d'office à la sélection du jeu) : tous les tirs se visent au stick gauche, donc visée précise de base ; les changements suivent l'inclinaison des sticks :
    // stick gauche vif quand le droit est poussé, droit vif quand le gauche est poussé, sprint de R2 progressif quand le stick gauche est incliné, dribble fin quand le droit l'est
    PackCree("fc24", "tirs", "Tirs",
        sg = StickCree(st(PRECIS, Curve.CATENAIRE), l2 = st(PRECIS, Curve.ENHANCED_PLUS), r2 = st(EQUI, Curve.LOGISTIQUE), autre = st(VIF, Curve.XBOX_INSTANT)),
        sd = StickCree(st(PRECIS, Curve.QUART_CERCLE), autre = st(VIF, Curve.HYPERBOLE)),
        l2 = GachetteCree(ga("sprint", 25, Curve.CODA), autre = ga("tir", 5, Curve.XBOX_INSTANT), stickG = ga("visee", 100, Curve.ENHANCED_PRO)),
        r2 = GachetteCree(ga("sprint", 25, Curve.LOGISTIQUE), autre = ga("visee", 100, Curve.QUARTIQUE), stickG = ga("accel", 50, Curve.SMOOTHERSTEP), stickD = ga("accelfin", 75, Curve.ENHANCED_PRO))),

    // ----- F1 25 : direction au stick gauche, rapports au stick droit (aucun changement automatique), frein L2, accélérateur R2 -----
    // F1 2025 (3.430) : direction progressive (départ doux au centre, braquage complet régulier), frein et accélérateur sur une course longue et dosable.
    PackCree("f1", "competitif", "Course sur le sec",
        sg = StickCree(st(EQUI, Curve.SMOOTHERSTEP), l2 = st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(st(VIF, Curve.RACINE_CUBIQUE)),
        l2 = GachetteCree(ga("freinfin", 100, Curve.ENHANCED_PRO)),
        r2 = GachetteCree(ga("accelfin", 75, Curve.ENHANCED_PRO), stickG = ga("accelfin", 100, Curve.ENHANCED_PLUS))),
    PackCree("f1", "precision", "Pluie",
        sg = StickCree(st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(st(PRECIS, Curve.QUARTIQUE)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("visee", 100, Curve.QUARTIQUE))),
    PackCree("f1", "tournoi", "Attaque / qualifications",
        sg = StickCree(st(EQUI, Curve.CODA), l2 = st(PRECIS, Curve.ENHANCED_PLUS)),
        sd = StickCree(st(VIF, Curve.RACINE_CUBIQUE)),
        l2 = GachetteCree(ga("frein", 50, Curve.CODA), autre = ga("freinfin", 100, Curve.ENHANCED_PRO)),
        r2 = GachetteCree(ga("accel", 50, Curve.SMOOTHERSTEP), stickG = ga("accelfin", 75, Curve.ENHANCED_PRO))),
    PackCree("f1", AntiBlocage.PACK, "Sans aides (ABS, antipatinage)",
        sg = StickCree(st(EQUI, Curve.SMOOTHERSTEP), l2 = st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(st(VIF, Curve.RACINE_CUBIQUE)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS), autre = ga("freinfin", 100, Curve.QUARTIQUE)),
        r2 = GachetteCree(ga("visee", 50, Curve.QUARTIQUE), autre = ga("accelfin", 50, Curve.QUARTIQUE))),
    PackCree("dav", "competitif", "Compétitif",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), autre = st(PRECIS, Curve.ENHANCED_PLUS)),
        sd = StickCree(st(VIF, Curve.GAUSS_CUMULEE), l2 = st(PRECIS, Curve.QUART_CERCLE)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PLUS))),
    PackCree("dav", "precision", "Précision",
        sg = StickCree(st(PRECIS, Curve.XBOX_DELAYED), r2 = st(EQUI, Curve.ENHANCED)),
        sd = StickCree(st(PRECIS, Curve.QUART_CERCLE), l2 = st(EQUI, Curve.ENHANCED_PRO)),
        l2 = GachetteCree(ga("visee", 100, Curve.CATENAIRE)),
        r2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS), stickG = ga("accel", 50, Curve.SMOOTHERSTEP))),
    PackCree("dav", "tournoi", "Tournoi",
        sg = StickCree(st(VIF, Curve.XBOX_INSTANT), l2 = st(PRECIS, Curve.XBOX_DELAYED), autre = st(PRECIS, Curve.ENHANCED_PLUS)),
        sd = StickCree(st(VIF, Curve.RACINE_CUBIQUE), l2 = st(PRECIS, Curve.CATENAIRE)),
        l2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE)),
        r2 = GachetteCree(ga("accelmax", 2, Curve.RACINE_CUBIQUE), autre = ga("sprint", 25, Curve.CODA))),
    // Voleur (pack spécial, classe Voleur / Rogue : Duelliste, Saboteur, Sauteur de Voile) : déplacement vif pour esquiver, caméra vive pour suivre le duel,
    // visée précise à l'arc tant que R2 est tenue (tir chargé), compétences L2 instantanées
    PackCree("dav", "voleur", "Voleur",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), r2 = st(EQUI, Curve.ENHANCED)),
        sd = StickCree(st(VIF, Curve.GAUSS_CUMULEE), r2 = st(PRECIS, Curve.QUART_CERCLE)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS), autre = ga("tir", 5, Curve.HYPERBOLE))),

    // ----- The Witcher 3 : épée et parade L2, signes R2 -----
    PackCree("w3", "competitif", "Compétitif",
        sg = StickCree(st(VIF, Curve.XBOX_INSTANT), autre = st(EQUI, Curve.LOGISTIQUE)),
        sd = StickCree(st(VIF, Curve.RACINE_CUBIQUE), l2 = st(PRECIS, Curve.ENHANCED_PLUS)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED))),
    PackCree("w3", "precision", "Précision",
        sg = StickCree(st(PRECIS, Curve.CATENAIRE), autre = st(EQUI, Curve.CODA)),
        sd = StickCree(st(PRECIS, Curve.ENHANCED_PLUS), l2 = st(EQUI, Curve.PLATEAU_NET)),
        l2 = GachetteCree(ga("visee", 100, Curve.XBOX_DELAYED)),
        r2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PRO), stickG = ga("accel", 50, Curve.PLATEAU_NET))),
    PackCree("w3", "tournoi", "Tournoi",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.CATENAIRE), r2 = st(EQUI, Curve.SMOOTHERSTEP), autre = st(PRECIS, Curve.ENHANCED_PLUS)),
        sd = StickCree(st(VIF, Curve.GAUSS_CUMULEE), l2 = st(PRECIS, Curve.QUART_CERCLE)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("accelmax", 2, Curve.XBOX_INSTANT), autre = ga("sprint", 25, Curve.LOGISTIQUE))),

    // ----- NBA 2K26 : dribble et défense au stick gauche, mouvements et tir au stick droit, protection L2, sprint R2 -----
    // Stick droit des trois packs : le tir infiniment précis (TirInfiniPrecis), un seul état, jamais de changement automatique : tous les tirs (suspension, lancer franc,
    // layup, flotteur, dunk avec R2, tir après passe avec L2, crochet) passent par ce stick et la manette ne sait pas lequel arrive
    PackCree("nba2k26", "competitif", "Compétitif",
        sg = StickCree(st(VIF, Curve.GAUSS_CUMULEE), l2 = st(EQUI, Curve.LOGISTIQUE), autre = st(PRECIS, Curve.XBOX_DELAYED)),
        sd = StickCree(TIR_INFINI),
        l2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE)),
        r2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT), autre = ga("sprint", 25, Curve.CODA))),
    PackCree("nba2k26", "precision", "Précision",
        sg = StickCree(st(PRECIS, Curve.XBOX_DELAYED), autre = st(EQUI, Curve.CODA)),
        sd = StickCree(TIR_INFINI),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PRO)),
        r2 = GachetteCree(ga("visee", 100, Curve.CATENAIRE), stickG = ga("sprint", 25, Curve.PLATEAU_MOYEN))),
    PackCree("nba2k26", "tournoi", "Tournoi",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(EQUI, Curve.SMOOTHERSTEP), autre = st(PRECIS, Curve.XBOX_DELAYED)),
        sd = StickCree(TIR_INFINI),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("accelmax", 2, Curve.XBOX_INSTANT), autre = ga("sprint", 25, Curve.LOGISTIQUE))),
    // Shooteur : stick gauche posé pour se placer et déclencher les step-back, précis quand le stick droit tire (appuis stables) ; tir infiniment précis
    PackCree("nba2k26", "shooteur", "Shooteur",
        sg = StickCree(st(EQUI, Curve.SMOOTHERSTEP), autre = st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(TIR_INFINI),
        l2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE)),
        r2 = GachetteCree(ga("sprint", 25, Curve.LOGISTIQUE))),
    // Finisseur : stick gauche vif pour attaquer le cercle, équilibré pendant le geste de finition (stick droit) ; turbo R2 dosable ; tir infiniment précis
    PackCree("nba2k26", "finisseur", "Finisseur au panier",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), autre = st(EQUI, Curve.SMOOTHERSTEP)),
        sd = StickCree(TIR_INFINI),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("sprint", 25, Curve.CODA))),

    // ----- Star Wars Outlaws : déplacement et caméra, visée L2, tir R2 -----
    PackCree("swo", "competitif", "Compétitif",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.CATENAIRE), autre = st(EQUI, Curve.CODA)),
        sd = StickCree(st(VIF, Curve.GAUSS_CUMULEE), l2 = st(PRECIS, Curve.ENHANCED_PLUS)),
        l2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE)),
        r2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT), autre = ga("visee", 100, Curve.ENHANCED_PRO))),
    PackCree("swo", "precision", "Précision",
        sg = StickCree(st(PRECIS, Curve.CATENAIRE), autre = st(EQUI, Curve.CODA)),
        sd = StickCree(st(PRECIS, Curve.ENHANCED_PLUS), r2 = st(EQUI, Curve.PLATEAU_LEGER)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("accelfin", 75, Curve.ENHANCED_PRO), autre = ga("visee", 100, Curve.QUART_CERCLE))),
    PackCree("swo", "tournoi", "Tournoi",
        sg = StickCree(st(VIF, Curve.XBOX_INSTANT), l2 = st(PRECIS, Curve.CATENAIRE), autre = st(PRECIS, Curve.XBOX_DELAYED)),
        sd = StickCree(st(VIF, Curve.RACINE_CUBIQUE), l2 = st(PRECIS, Curve.ENHANCED_PLUS)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("accelmax", 2, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PRO))),

    // ----- Horizon Forbidden West : déplacement et visée à l'arc, arc tendu L2, tir R2 -----
    PackCree("horizon", "competitif", "Compétitif",
        sg = StickCree(st(VIF, Curve.GAUSS_CUMULEE), l2 = st(PRECIS, Curve.XBOX_DELAYED), autre = st(EQUI, Curve.SMOOTHERSTEP)),
        sd = StickCree(st(VIF, Curve.XBOX_INSTANT), l2 = st(PRECIS, Curve.QUART_CERCLE)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PLUS))),
    PackCree("horizon", "precision", "Précision",
        sg = StickCree(st(PRECIS, Curve.XBOX_DELAYED), autre = st(EQUI, Curve.LOGISTIQUE)),
        sd = StickCree(st(PRECIS, Curve.QUART_CERCLE), r2 = st(EQUI, Curve.RAYLEIGH)),
        l2 = GachetteCree(ga("visee", 100, Curve.CATENAIRE)),
        r2 = GachetteCree(ga("accelfin", 75, Curve.ENHANCED_PRO), autre = ga("visee", 100, Curve.ENHANCED_PLUS))),
    PackCree("horizon", "tournoi", "Tournoi",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.CATENAIRE), autre = st(PRECIS, Curve.ENHANCED_PLUS)),
        sd = StickCree(st(VIF, Curve.XBOX_INSTANT), l2 = st(PRECIS, Curve.QUART_CERCLE)),
        l2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE)),
        r2 = GachetteCree(ga("accelmax", 2, Curve.XBOX_INSTANT), autre = ga("visee", 100, Curve.ENHANCED_PRO))),

    // ----- Cyberpunk 2077 : déplacement et conduite, visée et caméra, visée L2 (ou frein), tir R2 (ou accélérateur) -----
    PackCree("cp2077", "competitif", "Compétitif",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.ENHANCED_PLUS), autre = st(EQUI, Curve.PLATEAU_MOYEN)),
        sd = StickCree(st(VIF, Curve.GAUSS_CUMULEE), l2 = st(PRECIS, Curve.CATENAIRE)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PRO))),
    PackCree("cp2077", "precision", "Précision",
        sg = StickCree(st(PRECIS, Curve.ENHANCED_PLUS), r2 = st(EQUI, Curve.CODA)),
        sd = StickCree(st(PRECIS, Curve.CATENAIRE)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("accelfin", 75, Curve.ENHANCED_PRO))),
    PackCree("cp2077", "tournoi", "Tournoi",
        sg = StickCree(st(VIF, Curve.XBOX_INSTANT), l2 = st(PRECIS, Curve.XBOX_DELAYED), autre = st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(st(VIF, Curve.RACINE_CUBIQUE), l2 = st(PRECIS, Curve.ENHANCED_PLUS)),
        l2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE)),
        r2 = GachetteCree(ga("accelmax", 2, Curve.XBOX_INSTANT), autre = ga("visee", 100, Curve.ENHANCED_PRO))),
    // Piratage (pack spécial) : déplacement furtif, visée fine des cibles à pirater en mode scan (L1), tir dosé ; vif seulement quand il faut fuir (stick gauche quand le droit est poussé)
    PackCree("cp2077", "piratage", "Piratage",
        sg = StickCree(st(PRECIS, Curve.ENHANCED_PLUS), r2 = st(EQUI, Curve.CODA), autre = st(VIF, Curve.HYPERBOLE)),
        sd = StickCree(st(PRECIS, Curve.CATENAIRE), r2 = st(EQUI, Curve.PLATEAU_MOYEN)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("accelfin", 75, Curve.ENHANCED_PRO), autre = ga("visee", 100, Curve.ENHANCED_PRO))),

    // ----- Kingdom Come: Deliverance 2 : déplacement et cheval, caméra et direction d'attaque, parade L2 (ou arc), attaque R2 (ou décocher) -----
    PackCree("kcd2", "competitif", "Compétitif",
        sg = StickCree(st(EQUI, Curve.SMOOTHERSTEP), l2 = st(PRECIS, Curve.CATENAIRE), autre = st(VIF, Curve.HYPERBOLE)),
        sd = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.CATENAIRE)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PRO))),
    PackCree("kcd2", "precision", "Précision",
        sg = StickCree(st(PRECIS, Curve.CATENAIRE), r2 = st(EQUI, Curve.SMOOTHERSTEP)),
        sd = StickCree(st(PRECIS, Curve.CATENAIRE), l2 = st(PRECIS, Curve.QUARTIQUE)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("accelfin", 75, Curve.ENHANCED_PRO))),
    PackCree("kcd2", "tournoi", "Tournoi",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.CATENAIRE), autre = st(EQUI, Curve.SMOOTHERSTEP)),
        sd = StickCree(st(VIF, Curve.RACINE_CUBIQUE), l2 = st(PRECIS, Curve.QUARTIQUE)),
        l2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE)),
        r2 = GachetteCree(ga("accelmax", 2, Curve.XBOX_INSTANT), autre = ga("visee", 100, Curve.ENHANCED_PRO))),

    // ----- Ghost of Tsushima : déplacement et cheval, caméra, postures et arc, visée L2, tir R2 -----
    PackCree("got", "competitif", "Compétitif",
        sg = StickCree(st(EQUI, Curve.SMOOTHERSTEP), l2 = st(PRECIS, Curve.CATENAIRE), autre = st(VIF, Curve.HYPERBOLE)),
        sd = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.CATENAIRE)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PRO))),
    PackCree("got", "precision", "Précision",
        sg = StickCree(st(PRECIS, Curve.CATENAIRE), r2 = st(EQUI, Curve.SMOOTHERSTEP)),
        sd = StickCree(st(PRECIS, Curve.CATENAIRE), l2 = st(PRECIS, Curve.QUARTIQUE)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("accelfin", 75, Curve.ENHANCED_PRO))),
    PackCree("got", "tournoi", "Tournoi",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.CATENAIRE), autre = st(EQUI, Curve.SMOOTHERSTEP)),
        sd = StickCree(st(VIF, Curve.RACINE_CUBIQUE), l2 = st(PRECIS, Curve.QUARTIQUE)),
        l2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE)),
        r2 = GachetteCree(ga("accelmax", 2, Curve.XBOX_INSTANT), autre = ga("visee", 100, Curve.ENHANCED_PRO))),
    // Postures de Ghost of Tsushima : un pack par style de combat (Pierre, Eau, Vent, Lune, Fantôme)
    PackCree("got", "pierre", "Pierre",
        sg = StickCree(st(EQUI, Curve.SMOOTHERSTEP), l2 = st(PRECIS, Curve.CATENAIRE), autre = st(VIF, Curve.HYPERBOLE)),
        sd = StickCree(st(EQUI, Curve.ENHANCED_PRO), l2 = st(PRECIS, Curve.CATENAIRE)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PRO))),
    PackCree("got", "eau", "Eau",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(st(VIF, Curve.HYPERBOLE), l2 = st(PRECIS, Curve.CATENAIRE)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE), autre = ga("visee", 100, Curve.ENHANCED_PRO))),
    PackCree("got", "vent", "Vent",
        sg = StickCree(st(VIF, Curve.XBOX_INSTANT), autre = st(PRECIS, Curve.CATENAIRE)),
        sd = StickCree(st(VIF, Curve.RACINE_CUBIQUE), l2 = st(PRECIS, Curve.QUARTIQUE)),
        l2 = GachetteCree(ga("tir", 5, Curve.HYPERBOLE)),
        r2 = GachetteCree(ga("accelmax", 2, Curve.XBOX_INSTANT), autre = ga("visee", 100, Curve.ENHANCED_PRO))),
    PackCree("got", "lune", "Lune",
        sg = StickCree(st(PRECIS, Curve.ENHANCED_PLUS), r2 = st(EQUI, Curve.CODA)),
        sd = StickCree(st(EQUI, Curve.PLATEAU_MOYEN), l2 = st(PRECIS, Curve.CATENAIRE)),
        l2 = GachetteCree(ga("visee", 100, Curve.ENHANCED_PLUS)),
        r2 = GachetteCree(ga("accelfin", 75, Curve.ENHANCED_PRO))),
    PackCree("got", "fantome", "Fantôme",
        sg = StickCree(st(VIF, Curve.HYPERBOLE), autre = st(EQUI, Curve.PLATEAU_MOYEN)),
        sd = StickCree(st(VIF, Curve.GAUSS_CUMULEE), l2 = st(PRECIS, Curve.QUART_CERCLE)),
        l2 = GachetteCree(ga("tir", 5, Curve.XBOX_INSTANT)),
        r2 = GachetteCree(ga("accelmax", 2, Curve.RACINE_CUBIQUE), autre = ga("sprint", 25, Curve.CODA)))
)

/**
 * Forme de stick (0 cercle, 1 carré arrondi, 2 carré) de chaque pack, écrite à la main pour chaque jeu et chaque stick : trois valeurs, pour un état précis, équilibré et vif.
 * Le stick de déplacement est carré (la diagonale garde toute sa force), celui de visée est rond (même vitesse dans toutes les directions), et la précision arrondit.
 * Les trois seules formes que la manette connaît (code 0x13, premier octet).
 */
internal val FORMES_CREES: Map<String, IntArray> = mapOf(
    "fc24|0|competitif" to intArrayOf(1, 2, 2), "fc24|0|precision" to intArrayOf(0, 1, 2), "fc24|0|tournoi" to intArrayOf(1, 2, 2),   // dribble et déplacement : carré pour garder la vitesse en diagonale, rond seulement en précision
    "fc24|1|competitif" to intArrayOf(1, 2, 2), "fc24|1|precision" to intArrayOf(0, 1, 2), "fc24|1|tournoi" to intArrayOf(1, 2, 2),   // gestes techniques : carré, les feintes partent dans les huit directions à pleine amplitude
    "fc24|0|tirs" to intArrayOf(0, 1, 2), "fc24|1|tirs" to intArrayOf(0, 1, 2),   // tirs : visée ronde (même précision dans toutes les directions), le carré n'arrive que quand le stick est vif
    "f1|0|competitif" to intArrayOf(0, 1, 1), "f1|0|precision" to intArrayOf(0, 0, 1), "f1|0|tournoi" to intArrayOf(0, 1, 1),   // direction : rond ou carré arrondi, un seul axe sert vraiment
    "f1|0|${AntiBlocage.PACK}" to intArrayOf(0, 1, 1), "f1|1|${AntiBlocage.PACK}" to intArrayOf(0, 1, 2),   // pack sans ABS ni antipatinage : mêmes formes que le Compétitif
    "f1|1|competitif" to intArrayOf(0, 1, 2), "f1|1|precision" to intArrayOf(0, 1, 2), "f1|1|tournoi" to intArrayOf(0, 1, 2),   // rapports : comme avant (rond en précis, carré en vif), la zone et la sensibilité ne bougent pas
    "dav|0|competitif" to intArrayOf(1, 2, 2), "dav|0|precision" to intArrayOf(0, 1, 2), "dav|0|tournoi" to intArrayOf(1, 2, 2),   // déplacement : carré
    "dav|1|competitif" to intArrayOf(0, 1, 2), "dav|1|precision" to intArrayOf(0, 1, 1), "dav|1|tournoi" to intArrayOf(0, 1, 2),   // caméra : rond, carré arrondi puis carré selon la vivacité
    "dav|0|voleur" to intArrayOf(1, 2, 2), "dav|1|voleur" to intArrayOf(0, 1, 2),   // voleur : déplacement carré pour les esquives, visée à l'arc ronde
    "w3|0|competitif" to intArrayOf(1, 2, 2), "w3|0|precision" to intArrayOf(0, 1, 2), "w3|0|tournoi" to intArrayOf(1, 2, 2),   // déplacement : carré
    "w3|1|competitif" to intArrayOf(0, 1, 2), "w3|1|precision" to intArrayOf(0, 1, 1), "w3|1|tournoi" to intArrayOf(0, 1, 2),   // caméra et visée des signes : rond, carré arrondi puis carré
    "nba2k26|0|competitif" to intArrayOf(1, 2, 2), "nba2k26|0|precision" to intArrayOf(0, 1, 2), "nba2k26|0|tournoi" to intArrayOf(1, 2, 2),   // dribble et défense : carré
    "nba2k26|0|shooteur" to intArrayOf(0, 1, 2), "nba2k26|0|finisseur" to intArrayOf(1, 2, 2),
    "nba2k26|1|shooteur" to intArrayOf(TirInfiniPrecis.FORME, TirInfiniPrecis.FORME, TirInfiniPrecis.FORME), "nba2k26|1|finisseur" to intArrayOf(TirInfiniPrecis.FORME, TirInfiniPrecis.FORME, TirInfiniPrecis.FORME),
    "nba2k26|1|competitif" to intArrayOf(TirInfiniPrecis.FORME, TirInfiniPrecis.FORME, TirInfiniPrecis.FORME), "nba2k26|1|precision" to intArrayOf(TirInfiniPrecis.FORME, TirInfiniPrecis.FORME, TirInfiniPrecis.FORME), "nba2k26|1|tournoi" to intArrayOf(TirInfiniPrecis.FORME, TirInfiniPrecis.FORME, TirInfiniPrecis.FORME),
    "swo|0|competitif" to intArrayOf(1, 2, 2), "swo|0|precision" to intArrayOf(0, 1, 2), "swo|0|tournoi" to intArrayOf(1, 2, 2),   // déplacement : carré
    "swo|1|competitif" to intArrayOf(0, 0, 1), "swo|1|precision" to intArrayOf(0, 0, 0), "swo|1|tournoi" to intArrayOf(0, 0, 1),   // visée : rond (même vitesse dans toutes les directions), carré arrondi en vif seulement
    "horizon|0|competitif" to intArrayOf(1, 2, 2), "horizon|0|precision" to intArrayOf(0, 1, 2), "horizon|0|tournoi" to intArrayOf(1, 2, 2),   // déplacement : carré
    "horizon|1|competitif" to intArrayOf(0, 0, 1), "horizon|1|precision" to intArrayOf(0, 0, 0), "horizon|1|tournoi" to intArrayOf(0, 0, 1),   // visée à l'arc : rond, carré arrondi en vif seulement
    "cp2077|0|competitif" to intArrayOf(1, 2, 2), "cp2077|0|precision" to intArrayOf(0, 1, 2), "cp2077|0|tournoi" to intArrayOf(1, 2, 2),   // déplacement et conduite : carré
    "cp2077|1|competitif" to intArrayOf(0, 0, 1), "cp2077|1|precision" to intArrayOf(0, 0, 0), "cp2077|1|tournoi" to intArrayOf(0, 0, 1),   // visée et caméra : rond, carré arrondi en vif seulement
    "cp2077|0|piratage" to intArrayOf(0, 1, 2), "cp2077|1|piratage" to intArrayOf(0, 0, 0),   // piratage : déplacement rond en furtif, visée des cibles toujours ronde
    "kcd2|0|competitif" to intArrayOf(1, 2, 2), "kcd2|0|precision" to intArrayOf(0, 1, 2), "kcd2|0|tournoi" to intArrayOf(1, 2, 2),   // déplacement : carré
    "kcd2|1|competitif" to intArrayOf(0, 0, 1), "kcd2|1|precision" to intArrayOf(0, 0, 0), "kcd2|1|tournoi" to intArrayOf(0, 0, 1),   // direction d'attaque et arc : rond, carré arrondi en vif seulement
    "got|0|competitif" to intArrayOf(1, 2, 2), "got|0|precision" to intArrayOf(0, 1, 2), "got|0|tournoi" to intArrayOf(1, 2, 2),   // déplacement : carré
    "got|1|competitif" to intArrayOf(0, 0, 1), "got|1|precision" to intArrayOf(0, 0, 0), "got|1|tournoi" to intArrayOf(0, 0, 1),   // caméra et arc : rond, carré arrondi en vif seulement
    "got|0|pierre" to intArrayOf(1, 2, 2), "got|1|pierre" to intArrayOf(0, 0, 1),
    "got|0|eau" to intArrayOf(1, 2, 2), "got|1|eau" to intArrayOf(0, 0, 1),
    "got|0|vent" to intArrayOf(1, 2, 2), "got|1|vent" to intArrayOf(0, 0, 1),
    "got|0|lune" to intArrayOf(1, 2, 2), "got|1|lune" to intArrayOf(0, 0, 1),
    "got|0|fantome" to intArrayOf(1, 2, 2), "got|1|fantome" to intArrayOf(0, 0, 1)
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
