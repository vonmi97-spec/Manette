package com.vonmi.manetteconfig

// Données et règles des jeux : préréglages de chaque jeu, actions et réglages de gâchettes et de sticks, règles « Quand je… passe à ».
// Aucune de ces déclarations n'utilise l'écran ni la manette : elles se lisent et se modifient ici sans toucher à MainActivity.

/**
 * Réglage de base d'un jeu écrit à l'activation, refait à partir des objectifs et des profils (courbes) du jeu :
 * courbes = intensité de courbe de chaque stick puis de chaque gâchette, toujours 0 (la forme vient des profils, une intensité en plus la doublerait) ;
 * zones = zone morte en % du stick gauche, du stick droit, de L2 et de R2 : plus la courbe est vive au centre, plus la zone est large (sticks : précis 4, équilibré 5, vif 6 ;
 * gâchettes : précis 1, équilibré 2, vif 3) ; sens = sensibilité des sticks (1 Normale 100 %, 2 Réactive 120 % si le stick est vif) ;
 * course = course de L2 et de R2 (numéro dans la liste des courses), celle du profil de leur action de base.
 * Exception : le stick droit de F1 (les rapports) garde sa zone large (10 %) et sa sensibilité maximale (4), pour que le geste de bascule reste net sans bascule par erreur.
 */
internal class JeuReglage(val id: String, val nom: String, val emoji: String, val courbes: IntArray, val zones: IntArray, val sens: IntArray, val course: IntArray)

internal val JEUX_REGLAGE = listOf(
    // EA FC 24 sur PS5 : dribble précis, feintes au stick droit, sprint avec R2, défense réactive
    JeuReglage("fc24", "EA FC 24", "⚽", intArrayOf(0, 0, 0, 0), intArrayOf(6, 5, 2, 2), intArrayOf(2, 1), intArrayOf(4, 4)),
    // F1 25 (EA Sports) sur PS5 : direction précise et progressive au stick gauche, accélérateur R2 et frein L2 progressifs et bien modulables, passage des rapports au stick droit (haut = rapport supérieur, bas = rétrogradation)
    JeuReglage("f1", "F1 2025", "🏎️", intArrayOf(0, 0, 0, 0), intArrayOf(4, 10, 2, 2), intArrayOf(1, 4), intArrayOf(4, 5)),
    // Dragon Age The Veilguard sur PS5 : jeu d'action-RPG, déplacement fluide, caméra souple au stick droit, combats et compétences avec L2 et R2
    JeuReglage("dav", "Dragon Age: The Veilguard", "🐉", intArrayOf(0, 0, 0, 0), intArrayOf(5, 4, 2, 2), intArrayOf(1, 1), intArrayOf(4, 4)),
    // The Witcher 3 Wild Hunt sur PS5 : déplacement et esquives précis, caméra souple, signes et arbalète avec L2 et R2
    JeuReglage("w3", "The Witcher 3: Wild Hunt", "🐺", intArrayOf(0, 0, 0, 0), intArrayOf(5, 4, 2, 2), intArrayOf(1, 1), intArrayOf(4, 4)),
    // NBA 2K26 sur PS5 : dribble réactif au stick gauche, tir précis au stick droit (Shot Stick), sprint avec R2, défense avec L2
    JeuReglage("nba2k26", "NBA 2K26", "🏀", intArrayOf(0, 0, 0, 0), intArrayOf(6, 4, 2, 2), intArrayOf(2, 1), intArrayOf(4, 4)),
    // Star Wars Outlaws sur PS5 : déplacement et couvertures précis, visée fine au stick droit, tir avec R2, visée avec L2
    JeuReglage("swo", "Star Wars Outlaws", "🚀", intArrayOf(0, 0, 0, 0), intArrayOf(5, 4, 1, 2), intArrayOf(1, 1), intArrayOf(7, 4)),
    // Horizon Forbidden West sur PS5 : visée à l'arc au stick droit précis, L2 pour viser (arc qui se lève dès l'appui), R2 pour tirer en course courte
    JeuReglage("horizon", "Horizon Forbidden West", "🏹", intArrayOf(0, 0, 0, 0), intArrayOf(5, 4, 1, 2), intArrayOf(1, 1), intArrayOf(7, 5)),
    // Cyberpunk 2077 sur PS5 : déplacement vif au stick gauche, visée précise au stick droit, L2 pour viser (ou freiner en voiture), R2 pour tirer (ou accélérer)
    JeuReglage("cp2077", "Cyberpunk 2077", "🌃", intArrayOf(0, 0, 0, 0), intArrayOf(5, 4, 1, 2), intArrayOf(1, 1), intArrayOf(7, 4)),
    // Kingdom Come: Deliverance 2 sur PS5 : déplacement et cheval au stick gauche, caméra et direction d'attaque au stick droit, L2 parer (ou bander l'arc), R2 attaquer (ou décocher)
    JeuReglage("kcd2", "Kingdom Come: Deliverance 2", "⚔️", intArrayOf(0, 0, 0, 0), intArrayOf(5, 4, 1, 2), intArrayOf(1, 1), intArrayOf(7, 4)),
    // Ghost of Tsushima sur PS5 : déplacement et cheval au stick gauche, caméra et arc au stick droit, L2 viser, R2 tirer (maintenir R2 + touche = changer de posture)
    JeuReglage("got", "Ghost of Tsushima", "🏯", intArrayOf(0, 0, 0, 0), intArrayOf(5, 4, 1, 2), intArrayOf(1, 1), intArrayOf(7, 4)),
    // 13.6, Wo Long: Fallen Dynasty sur PS5 : Rond parade, L1 garde, L2 viser à distance, R2 tenue + bouton = les quatre sorts, R1 + bouton = arts martiaux ; stick droit = caméra et cible verrouillée
    JeuReglage("wolong", "Wo Long: Fallen Dynasty", "🐅", intArrayOf(0, 0, 0, 0), intArrayOf(5, 4, 1, 2), intArrayOf(1, 1), intArrayOf(7, 4)),
    // 13.6, Banishers: Ghosts of New Eden sur PS5 : R1 attaque légère, R2 attaque lourde ou tir au fusil, L2 viser, L1 parer, Triangle passe de Red à Antea
    JeuReglage("banishers", "Banishers: Ghosts of New Eden", "👻", intArrayOf(0, 0, 0, 0), intArrayOf(5, 4, 1, 2), intArrayOf(1, 1), intArrayOf(7, 4))
)

/** Objectif de la courbe pour (stick gauche, stick droit) selon le jeu : précis, équilibré ou réactif. */
internal val OBJECTIFS_JEU = mapOf(
    "fc24" to ("reactif" to "equilibre"), "f1" to ("precis" to "reactif"),
    "dav" to ("equilibre" to "precis"), "w3" to ("equilibre" to "precis"),
    "nba2k26" to ("reactif" to "precis"), "swo" to ("equilibre" to "precis"), "horizon" to ("equilibre" to "precis"), "cp2077" to ("equilibre" to "precis"), "kcd2" to ("equilibre" to "precis"), "got" to ("equilibre" to "precis"),
    "wolong" to ("equilibre" to "precis"), "banishers" to ("equilibre" to "precis"))

/** Action prédéfinie d'une gâchette : un objectif de courbe (précis, équilibré, réactif) dont découlent les couches de courbe et la course. */
internal class ActionGachette(val id: String, val emoji: String, val nom: String, val objectif: String)

internal val ACTIONS_GACHETTE = listOf(
    ActionGachette("tir", "🔫", "Tir", "reactif"),
    ActionGachette("visee", "🎯", "Visée / zoom", "precis"),
    ActionGachette("accel", "🏎️", "Accélérateur", "equilibre"),
    ActionGachette("frein", "🛑", "Frein", "equilibre"),
    ActionGachette("sprint", "🏃", "Sprint / action", "equilibre"),
    ActionGachette("accelfin", "🏎️", "Accélérateur fin", "precis"),
    ActionGachette("freinfin", "🛑", "Freinage précis", "precis"),
    ActionGachette("accelmax", "🚀", "Accélération à fond", "fond")
)

/** Action d'un stick : son id est l'objectif de la courbe (précis, équilibré, vif) dont découlent les couches de courbe et la forme. */
internal class ActionStick(val id: String, val emoji: String, val nom: String)

internal val ACTIONS_STICK = listOf(ActionStick("precis", "🎯", "Précis"), ActionStick("equilibre", "⚖️", "Équilibré"), ActionStick("reactif", "⚡", "Vif"))

/** Types de capuchon de stick (concave, dôme, creux) : leurs réglages sont dans REGLAGES_STICKS, avec le type à la place du jeu. */
internal val TYPES_STICK = listOf(
    JeuReglage("concave", "Stick concave", "🕹️", intArrayOf(), intArrayOf(), intArrayOf(), intArrayOf()),
    JeuReglage("dome", "Stick dôme", "🕹️", intArrayOf(), intArrayOf(), intArrayOf(), intArrayOf()),
    JeuReglage("creux", "Stick creux", "🕹️", intArrayOf(), intArrayOf(), intArrayOf(), intArrayOf())
)

/** Autre réglage de stick propre à un jeu ; variante prise quand « declencheur » (0 = L2 tenue, 1 = R2 tenue, 2 = l'autre stick poussé) est vrai, base sinon. */
internal class ReglageStick(
    val jeu: String, val side: Int, val id: String, val nom: String, val base: String, val declencheur: Int? = null, val variante: String? = null, val ajuste: Int = 0, val regles: List<String>? = null,
    /** Courbes propres au réglage (packs créés, PresetsCrees) ; null = celles du jeu pour l'objectif (profilStick). */
    val formes: List<Curve>? = null,
    /** Vrai pour un réglage créé de zéro : « regles » donne les clés « jeu:réglage » visées par L2, R2 et l'autre stick (vide = rien), aucune règle du jeu n'est ajoutée. */
    val explicite: Boolean = false,
    /** Forme du stick dans la manette (0 cercle, 1 carré arrondi, 2 carré) imposée par ce réglage, sans passer par l'objectif ni par la courbe ; null = celle qui découle de l'objectif. */
    val forme: Int? = null
)

/** Sticks qui ne changent jamais d'action tout seuls (le stick droit de F1 25 sert aux rapports) : aucune règle « Quand je… passe à » n'y est écrite. */
internal val STICKS_SANS_REGLES = setOf("f1|1")

/** Réglage de stick pris d'office à l'activation d'un jeu quand aucun pack ni type de capuchon ne le fixe (« jeu|stick » → réglage) : le tir infiniment précis de 2K26. */
internal val STICK_DEFAUT_JEU = mapOf("nba2k26|1" to TirInfiniPrecis.REGLAGE)

/**
 * Tir « infiniment précis » de 2K26 (stick droit) : la courbe la plus douce que l'appli sait faire tout en atteignant 100 % au bord du stick. Courbe quartique (x puissance 4)
 * avec la place tout en bas (−20 %), forme ronde, rien ne change pendant le tir. Pris d'office à la sélection du jeu : c'est le stick droit des trois packs de 2K26 et le réglage par défaut du jeu.
 */
internal object TirInfiniPrecis {
    val FORMES = listOf(Curve.QUARTIQUE)
    const val AJUSTE = -20
    const val FORME = 0
    /** Identifiant de son réglage de stick (carte « Action de chaque stick ») : le stick droit des packs de 2K26 le désigne directement. */
    const val REGLAGE = "tirmax"
    /** Menus « Quand je… passe à » (L2, R2, autre stick) d'un réglage du stick droit de 2K26 qui ne change jamais : tous remplis, chacun vise le réglage lui-même (aucun changement). */
    fun reglesDe(id: String): List<String> = List(3) { "nba2k26:$id" }
    /** 3.464 : familles de tir et courbe hybride de chacune (début propre, fin identique au tir infiniment précis). */
    val FINITIONS = setOf("tir_layup", "tir_berceau", "tir_dunk", "tir_eurostep", "tir_hopstep", "tir_spin", "tir_reverse", "tir_mainfaible", "tir_dunkcontact",
        "tir_alleyoop", "tir_claquette", "tir_flotteur", "tir_planche", "tir_crochet",
        "tir_eurostepdiag", "tir_hopstepdiag", "tir_layupdiag", "tir_scoop", "tir_stepthrough", "tir_dunkelabore", "tir_arceau",
        "tir_doublepas", "tir_dunk2mains", "tir_dunkmain", "tir_pardessous", "tir_doublepasposte", "tir_dunkposte")
    val FEINTES = setOf("tir_pumpfake", "tir_jabstep", "tir_hesitation", "tir_feintepasse", "tir_doublefeinte", "tir_feintebras", "tir_feintefade", "tir_feinteposte",
        "tir_prephop", "tir_prepspin", "tir_prepdemispin")
    fun courbeDebut(id: String): Curve = when (id) { "tir_ultraprecis" -> Curve.TIR_ULTRA_PRECIS; "tir_lob" -> Curve.TIR_LOB; "tir_arcencielplus" -> Curve.TIR_ARC_EN_CIEL_PLUS; "tir_arcenciel", "tir_flotteurarc", "tir_layuparc" -> Curve.TIR_ARC_EN_CIEL; in FINITIONS -> Curve.TIR_DEBUT_VIF; in FEINTES -> Curve.TIR_DEBUT_MOYEN; else -> Curve.TIR_DEBUT_DOUX }
    fun nomDebut(id: String): String = when (id) { "tir_ultraprecis" -> "Ficelle"; "tir_lob" -> "Lob"; "tir_arcencielplus" -> "Arc-en-Ciel+"; "tir_arcenciel", "tir_flotteurarc", "tir_layuparc" -> "Arc-en-Ciel"; in FINITIONS -> "Attaque du Cercle"; in FEINTES -> "Fausse Piste"; else -> "Main Froide" }
    /** Packs dont le stick droit prend ces variantes : le Finisseur au panier (3.464), puis tous les packs de 2K26 (3.465). */
    val PACKS_HYBRIDES = setOf("nbapostes")

    /** Texte affiché sous le pack de 2K26 : le stick droit est le même dans les trois packs. */
    const val RESUME = "Stick droit (tous les tirs : suspension, lancer franc, layup, flotteur, dunk, tir après passe, crochet, pull-up, step-back, fadeaway, euro step, spin, reverse, alley-oop…) : tir infiniment précis dans tous les packs, la courbe la plus douce, rien ne change pendant le tir. Chaque technique de tir a aussi son préréglage nommé dans la carte « Action de chaque stick »."

    /** Techniques de tir de 2K26 (identifiant, nom) : toutes passent par le stick droit, la manette ne sait pas laquelle arrive, elles ont donc toutes les mêmes réglages infiniment précis. */
    val TECHNIQUES = listOf(
        "tir_suspension" to "Tir en suspension",
        "tir_planche" to "Tir sur planche",
        "tir_lancerfranc" to "Lancer franc",
        "tir_flotteur" to "Flotteur",
        "tir_layup" to "Layup",
        "tir_berceau" to "Layup en berceau",
        "tir_dunk" to "Dunk",
        "tir_apresspasse" to "Tir après passe (catch and shoot)",
        "tir_crochet" to "Crochet dos au panier",
        // Types de tir (pack Shooteur)
        "tir_pullup" to "Pull-up en dribble",
        "tir_stepback" to "Step-back",
        "tir_fadeaway" to "Fadeaway (tir en reculant)",
        "tir_coindecoupe" to "Tir en sortie d'écran (catch and shoot en mouvement)",
        "tir_hopshot" to "Hop shot (tir après pas sauté)",
        "tir_logo" to "Tir de loin (deep three)",
        // Finitions au panier (pack Finisseur)
        "tir_eurostep" to "Euro step",
        "tir_hopstep" to "Hop step au panier",
        "tir_spin" to "Layup en spin (tourné)",
        "tir_reverse" to "Layup inversé (reverse)",
        "tir_mainfaible" to "Layup main faible",
        "tir_dunkcontact" to "Dunk avec contact",
        "tir_alleyoop" to "Alley-oop",
        "tir_claquette" to "Claquette (putback)",
        // Feintes (pack Shooteur + feintes, 3.449)
        "tir_pumpfake" to "Feinte de tir (pump fake)",
        "tir_jabstep" to "Jab step (feinte d'appui en triple menace)",
        "tir_hesitation" to "Hésitation en dribble",
        "tir_feintepasse" to "Feinte de passe",
        "tir_doublefeinte" to "Double feinte de tir (up and under)",
        // Stick penché en diagonale (3.465)
        "tir_eurostepdiag" to "Euro step en diagonale (stick penché ↖)",
        "tir_hopstepdiag" to "Hop step en diagonale (stick penché ↗)",
        "tir_layupdiag" to "Layup en diagonale (stick penché)",
        "tir_stepbackdiag" to "Step-back en diagonale (stick penché ↙)",
        "tir_fadeawaydiag" to "Fadeaway en diagonale (stick penché ↘)",
        // Rotation du stick (3.466)
        "tir_spinfade" to "Spin fadeaway (demi-tour du stick)",
        // 3.469 : tir en cloche, geste lent et posé (la hauteur de l'arc reste celle de l'animation du joueur)
        "tir_arcenciel" to "Tir arc-en-ciel (tir en cloche, geste lent)",
        // 3.470 : version encore plus douce, flotteur et layup arc-en-ciel
        "tir_arcencielplus" to "Tir arc-en-ciel+ (geste encore plus lent)",
        "tir_flotteurarc" to "Flotteur arc-en-ciel",
        "tir_layuparc" to "Layup arc-en-ciel",
        // 3.471 : lob, le plus haut
        "tir_lob" to "Tir lobé (geste très lent)",
        // 3.472 : tir ultra-précis, courbe en trois morceaux
        "tir_ultraprecis" to "Tir ultra-précis (fin de course plus fine)",
        // 3.485 : d'après les commandes du jeu (L2 = poste, stick droit = tirs et mouvements au poste)
        "tir_poste" to "Tir signature au poste (L2 tenue, stick droit ↑)",
        "tir_fadeposte" to "Fadeaway au poste (L2 tenue)",
        "tir_rapide" to "Tir rapide (nouveau dans 2K26)",
        "tir_petitspas" to "Petits pas d'ajustement",
        "tir_scoop" to "Double-pas en Scoop rapide",
        "tir_stepthrough" to "Step Through (après une feinte de tir)",
        "tir_dunkelabore" to "Dunk élaboré",
        "tir_arceau" to "Suspension à l'arceau contrôlable",
        // 3.487 : tous les tirs de la liste du jeu
        "tir_timing" to "Timing de tir",
        "tir_signature" to "Tir signature",
        "tir_rythme" to "Tirs en rythme",
        "tir_apresdribble" to "Tir en suspension après dribble",
        "tir_doublepas" to "Double-pas normal",
        "tir_dunk2mains" to "Dunk à deux mains",
        "tir_dunkmain" to "Dunk main faible ou dominante",
        "tir_prephop" to "Préparation de Hop Step / Step Back",
        "tir_prepspin" to "Préparation d'un dribble renversé",
        "tir_prepdemispin" to "Préparation d'un dribble semi-renversé",
        // Tirs au poste (L2 tenue)
        "tir_brasroule" to "Bras roulé au poste",
        "tir_feintebras" to "Feinte et bras roulé au poste",
        "tir_feintefade" to "Feinte et Fadeaway au poste",
        "tir_pardessous" to "Par-dessous au poste",
        "tir_doublepasposte" to "Double-pas au poste",
        "tir_dunkposte" to "Tentative de dunk au poste",
        "tir_hopposte" to "Hop Shot au poste",
        "tir_feinteposte" to "Feinte de tir au poste"
    )
}

/** Un préréglage du stick droit par technique de tir de 2K26, nommé d'après elle : même courbe, même place et même forme que le tir infiniment précis, menus « Quand je… passe à » tous remplis (ils visent le préréglage lui-même). */
internal fun reglagesTirTechniques(): List<ReglageStick> = TirInfiniPrecis.TECHNIQUES.map { (id, nom) ->
    ReglageStick("nba2k26", 1, id, "$nom : tir infiniment précis", "precis", ajuste = TirInfiniPrecis.AJUSTE, regles = TirInfiniPrecis.reglesDe(id),
        formes = TirInfiniPrecis.FORMES, explicite = true, forme = TirInfiniPrecis.FORME)
} + TirInfiniPrecis.TECHNIQUES.map { (id, nom) ->
    // 3.464 : variante du pack Finisseur au panier : même place et même forme, début de course selon la famille de tir, fin de course du tir infiniment précis
    ReglageStick("nba2k26", 1, "${id}__fin", "$nom : courbe ${TirInfiniPrecis.nomDebut(id)}", "precis", ajuste = TirInfiniPrecis.AJUSTE,
        regles = List(3) { "nba2k26:${id}__fin" }, formes = listOf(TirInfiniPrecis.courbeDebut(id)), explicite = true, forme = TirInfiniPrecis.FORME)
}

/** Une technique de tir de FC 24 : identifiant, nom, courbe de visée du stick gauche et décalage de place (s'ajoute à la place de l'objectif précis, −10 %). */
internal class TechniqueTirFc24(val id: String, val nom: String, val courbe: Curve, val ajuste: Int)

/**
 * Tirs de FC 24 : le stick gauche vise, les boutons (Rond, R1, L1) choisissent la technique et la manette ne les lit pas ; chaque technique a donc son préréglage de visée précise,
 * tous de forme ronde (même précision dans toutes les directions). Hypothèses d'après les commandes du jeu, à vérifier en jeu. Le pack « Tirs » est retiré (3.478, packs par poste).
 */
internal object TirsFc24 {
    const val PACK = "tirs"
    const val FORME = 0
    /** Menus « Quand je… passe à » (L2, R2, autre stick) d'une technique : tous remplis, chacun vise le préréglage lui-même (aucun changement pendant le tir). */
    fun reglesDe(id: String): List<String> = List(3) { "fc24:$id" }

    val TECHNIQUES = listOf(
        TechniqueTirFc24("tir_normal", "Tir normal (Rond)", Curve.CATENAIRE, 0),
        TechniqueTirFc24("tir_place", "Tir placé (finesse, R1 + Rond)", Curve.CATENAIRE, -5),
        TechniqueTirFc24("tir_pique", "Tir piqué (L1 + Rond)", Curve.ENHANCED_PLUS, 0),
        TechniqueTirFc24("tir_puissant", "Tir puissant (L1 + R1 + Rond, sans aide)", Curve.QUARTIQUE, -10),
        TechniqueTirFc24("tir_exterieur", "Tir de l'extérieur du pied (trivela)", Curve.QUART_CERCLE, -5),
        TechniqueTirFc24("tir_bas", "Tir bas (sous 40 % de puissance)", Curve.XBOX_DELAYED, 0),
        TechniqueTirFc24("tir_precision", "Tir de précision (aide Précision)", Curve.QUARTIQUE, -5),
        TechniqueTirFc24("tir_cadre", "Tir cadré (Rond, Rond)", Curve.ENHANCED_PLUS, -5)
    )
}

/** Un préréglage du stick gauche par technique de tir de FC 24, nommé d'après elle, de forme ronde, menus « Quand je… passe à » tous remplis (ils visent le préréglage lui-même). */
internal fun reglagesTirsFc24(): List<ReglageStick> = TirsFc24.TECHNIQUES.map { t ->
    ReglageStick("fc24", 0, t.id, "${t.nom} : visée précise", "precis", ajuste = t.ajuste, regles = TirsFc24.reglesDe(t.id),
        formes = listOf(t.courbe), explicite = true, forme = TirsFc24.FORME)
}

/**
 * Changements automatiques complets d'un jeu pour un stick : l'action quand L2 est tenue, quand R2 est tenue, quand l'autre stick est poussé (relâché : retour à la base du jeu).
 * Ils remplissent tous les menus « Quand je… passe à » à l'activation du jeu. Hypothèses d'après les commandes des jeux, à vérifier en jeu.
 * Déclaré avant REGLAGES_STICKS, qui s'en sert à sa création.
 */
internal val REGLES_DEFAUT: Map<String, List<String>> = mapOf(
    "fc24|0" to listOf("precis", "equilibre", "equilibre"), "fc24|1" to listOf("precis", "reactif", "reactif"),
    "f1|0" to listOf("equilibre", "equilibre", "equilibre"), "f1|1" to listOf("reactif", "reactif", "reactif"),
    "dav|0" to listOf("precis", "reactif", "reactif"), "dav|1" to listOf("precis", "reactif", "equilibre"),
    "w3|0" to listOf("precis", "reactif", "reactif"), "w3|1" to listOf("precis", "reactif", "equilibre"),
    "nba2k26|0" to listOf("equilibre", "reactif", "equilibre"), "nba2k26|1" to listOf("equilibre", "precis", "reactif"),
    "swo|0" to listOf("precis", "equilibre", "reactif"), "swo|1" to listOf("precis", "precis", "equilibre"),
    "horizon|0" to listOf("precis", "equilibre", "reactif"), "horizon|1" to listOf("precis", "precis", "equilibre"),
    "cp2077|0" to listOf("precis", "equilibre", "reactif"), "cp2077|1" to listOf("precis", "precis", "equilibre"),
    "kcd2|0" to listOf("precis", "equilibre", "reactif"), "kcd2|1" to listOf("precis", "precis", "equilibre"),
    "got|0" to listOf("precis", "equilibre", "reactif"), "got|1" to listOf("precis", "precis", "equilibre"),
    "wolong|0" to listOf("precis", "equilibre", "reactif"), "wolong|1" to listOf("precis", "precis", "equilibre"),
    "banishers|0" to listOf("precis", "equilibre", "reactif"), "banishers|1" to listOf("precis", "precis", "equilibre")
)

internal fun reglesDefaut(jeu: String, side: Int): List<String> = REGLES_DEFAUT["$jeu|$side"] ?: listOf("equilibre", "equilibre", "equilibre")

/** Ce qu'une règle de stick applique : l'action de base de l'entrée, avec le décalage de courbe de son réglage ; nom = ce qui s'affiche dans « Dernier changement ». */
internal class RegleStick(val action: String, val jeu: JeuReglage?, val reglage: ReglageStick?, val nom: String)

internal fun baseStickDuJeu(jeuId: String, side: Int): String? = OBJECTIFS_JEU[jeuId]?.let { if (side == 0) it.first else it.second }

/** Ce qu'une règle de gâchette applique : l'action de base de l'entrée 🎮 (ou l'action seule). */
internal class RegleGachette(val action: String, val jeu: JeuReglage?, val reglage: ReglageGachette?, val nom: String)

/** Entrée 🎮 du jeu qui correspond à une action de gâchette : un réglage créé du jeu de même base (sans variante d'abord) ; à défaut le préréglage du jeu si c'est sa base, sinon l'action seule. */
internal fun cleGachettePourAction(jeu: JeuReglage, cible: Int, action: String?): String? {
    if (action == null) return null
    val candidats = REGLAGES_GACHETTES.filter { it.jeu == jeu.id && it.side == cible && it.base == action && !it.explicite }
    (candidats.firstOrNull { it.variante == null } ?: candidats.firstOrNull())?.let { return "${jeu.id}:${it.id}" }
    // Aucun réglage créé pour cette action : le préréglage du jeu si c'est sa base, sinon l'action seule
    return if (reglagesOrigine(jeu)["act$cible"] == action) "${jeu.id}:base" else action
}

/**
 * Vitesse conseillée par jeu (0 prudent, 1 normal, 2 rapide, 3 maximum), d'après le rythme de ses actions : course et sport enchaînent très vite
 * les changements (freinage et accélération, sprint et jockey, dribble et défense) ; les jeux d'action et d'aventure un peu moins. Hypothèses à vérifier en jeu.
 */
internal val VITESSE_JEU = mapOf("f1" to 3, "fc24" to 3, "nba2k26" to 3, "dav" to 2, "w3" to 2, "swo" to 2, "horizon" to 2, "cp2077" to 2, "kcd2" to 2, "got" to 2, "wolong" to 2, "banishers" to 2)

internal val NOMS_VITESSE = listOf("Prudent", "Normal", "Rapide", "Maximum")

/**
 * Nom de chaque action de gâchette dans chaque jeu, « jeu|côté|action » (côté 0 = L2, 1 = R2), d'après les commandes par défaut sur PlayStation :
 * EA FC : L2 bouclier / jockey, R2 sprint. F1 : L2 frein, R2 accélérateur. Dragon Age : L2 compétences, R2 tir / lancer. Witcher 3 : L2 parade, R2 signes.
 * NBA 2K : L2 protection / défense, R2 sprint. Outlaws et Horizon : L2 viser, R2 tirer.
 */
internal val NOMS_ACTIONS_JEU = mapOf(
    "fc24|0|sprint" to "Bouclier / jockey", "fc24|1|tir" to "Sprint vif", "fc24|1|sprint" to "Sprint contrôlé",
    "f1|0|frein" to "Frein", "f1|0|freinfin" to "Freinage précis (sous accélération)", "f1|1|accel" to "Accélérateur", "f1|1|accelfin" to "Accélérateur fin (sous freinage)",
    "dav|0|sprint" to "Roue de capacités", "dav|1|tir" to "Attaque lourde vive", "dav|1|sprint" to "Attaque lourde contrôlée",
    "w3|0|sprint" to "Parade / contre", "w3|1|tir" to "Signe vif", "w3|1|sprint" to "Signe contrôlé",
    "nba2k26|0|sprint" to "Poste / intensité défensive", "nba2k26|1|tir" to "Sprint vif", "nba2k26|1|sprint" to "Sprint contrôlé",
    "swo|0|visee" to "Visée", "swo|1|sprint" to "Tir", "swo|1|visee" to "Tir ajusté (en visée)",
    "horizon|0|visee" to "Visée à l'arc", "horizon|1|sprint" to "Tir / attaque", "horizon|1|visee" to "Tir ajusté (arc tendu)",
    // Noms des autres réglages de chaque jeu (REGLAGES_GACHETTES)
    "fc24|0|visee" to "Jockey précis", "fc24|0|tir" to "Pression vive", "fc24|1|accel" to "Sprint progressif",
    "fc24|1|visee" to "Sprint fin (en jockey)", "fc24|1|accelfin" to "Dribble fin (sprint dosé)",
    "f1|0|visee" to "Frein précis (continu)", "f1|0|tir" to "Frein vif", "f1|1|visee" to "Accélérateur doux (pluie)", "f1|1|tir" to "Accélérateur vif",
    "dav|0|tir" to "Roue de capacités rapide", "dav|0|visee" to "Roue de capacités sans faux départ", "dav|0|accelmax" to "Roue de capacités au moindre appui", "dav|1|visee" to "Attaque lourde dosée", "dav|1|accel" to "Attaque lourde progressive",
    "w3|0|tir" to "Parade vive", "w3|0|visee" to "Sens de sorceleur (tenue longue)", "w3|1|visee" to "Signe dosé", "w3|1|accel" to "Signe progressif",
    "nba2k26|0|tir" to "Intensité défensive vive", "nba2k26|0|visee" to "Poste dosé (repousser les défenseurs)", "nba2k26|1|accel" to "Sprint progressif", "nba2k26|1|visee" to "Sprint dosé (dribble)",
    "swo|0|tir" to "Visée vive", "swo|0|accel" to "Visée progressive", "swo|1|tir" to "Tir vif", "swo|1|accelfin" to "Tir de précision",
    "horizon|0|tir" to "Visée vive (machines proches)", "horizon|0|accel" to "Visée progressive", "horizon|1|tir" to "Tir rapide / attaque légère", "horizon|1|accelfin" to "Tir de précision (points faibles)",
    // R2 à fond : 100 % dès 2 % de course
    "fc24|1|accelmax" to "Sprint à fond", "f1|1|accelmax" to "Accélérateur à fond", "dav|1|accelmax" to "Attaque lourde au moindre appui",
    "w3|1|accelmax" to "Signe instantané", "nba2k26|1|accelmax" to "Sprint à fond", "swo|1|accelmax" to "Tir instantané",
    "horizon|1|accelmax" to "Tir instantané",
    // Cyberpunk 2077 : L2 viser (blocage au corps à corps, frein en voiture), R2 tirer ou attaquer (accélérateur en voiture)
    "cp2077|0|visee" to "Visée / blocage", "cp2077|0|tir" to "Visée vive (combat rapproché)", "cp2077|0|accel" to "Visée progressive / frein progressif (véhicule)",
    "cp2077|1|tir" to "Tir / attaque rapide", "cp2077|1|sprint" to "Tir ajusté", "cp2077|1|visee" to "Tir précis (snipers, armes tech chargées)",
    "cp2077|1|accel" to "Accélérateur progressif (véhicule)", "cp2077|1|accelfin" to "Tir de précision (snipers)", "cp2077|1|accelmax" to "Tir instantané",
    // Kingdom Come: Deliverance 2 : L2 parer (ou bander l'arc), R2 attaquer (ou décocher)
    "kcd2|0|visee" to "Parade / bander l'arc", "kcd2|0|tir" to "Parade vive (parade parfaite)", "kcd2|0|accel" to "Parade progressive",
    "kcd2|1|tir" to "Attaque rapide", "kcd2|1|sprint" to "Attaque ajustée", "kcd2|1|visee" to "Décocher (arc tendu)",
    "kcd2|1|accelfin" to "Attaque dosée", "kcd2|1|accelmax" to "Attaque instantanée",
    // Ghost of Tsushima : L2 viser à l'arc, R2 tirer (maintenu : choisir la posture ou l'arme rapide)
    "got|0|visee" to "Visée à l'arc", "got|0|tir" to "Visée vive", "got|0|accel" to "Visée progressive",
    "got|1|tir" to "Tir / interaction rapide", "got|1|sprint" to "Tir ajusté", "got|1|visee" to "Tir à l'arc tendu",
    "got|1|accelfin" to "Tir dosé", "got|1|accelmax" to "Tir instantané",
    // Wo Long : L2 viser, R2 sorts (tenue + bouton), tir pendant la visée, interagir
    "wolong|0|visee" to "Visée à distance", "wolong|0|tir" to "Visée vive", "wolong|0|accel" to "Visée progressive",
    "wolong|1|tir" to "Sorts et tir rapides", "wolong|1|sprint" to "Tir ajusté", "wolong|1|visee" to "Tir en visée", "wolong|1|accelfin" to "Tir dosé", "wolong|1|accelmax" to "Sorts au moindre appui",
    // Banishers : L2 viser au fusil (piège avec Antea), R2 attaque lourde, tir en visée (explosion avec Antea)
    "banishers|0|visee" to "Visée au fusil", "banishers|0|tir" to "Visée vive", "banishers|0|accel" to "Visée progressive",
    "banishers|1|tir" to "Attaque lourde vive", "banishers|1|sprint" to "Attaque lourde contrôlée", "banishers|1|visee" to "Tir au fusil ajusté", "banishers|1|accelfin" to "Attaque lourde dosée", "banishers|1|accelmax" to "Attaque lourde au moindre appui"
)

/** Autre réglage de gâchette propre à un jeu : action de base, et variante prise quand l'autre gâchette est tenue (L2 tenue pour R2, R2 tenue pour L2). */
internal class ReglageGachette(
    val jeu: String, val side: Int, val id: String, val nom: String, val base: String, val variante: String? = null,
    /** Course et courbes propres au réglage (packs créés, PresetsCrees) ; null = le profil du jeu pour l'action (profilGachette). */
    val profil: ProfilGachette? = null,
    /** Vrai pour un réglage créé de zéro : les trois clés « jeu:réglage » ci-dessous donnent ses règles, aucune règle du jeu n'est ajoutée. */
    val explicite: Boolean = false,
    /** Réglage pris quand l'autre gâchette est tenue, quand le stick gauche est poussé, quand le stick droit est poussé (null = rien). */
    val cleAutre: String? = null, val cleStickG: String? = null, val cleStickD: String? = null
)

/** Les réglages « de base » de chaque jeu viennent de son préréglage (reglagesOrigine) ; ceux-ci sont d'autres façons de jouer, chacun avec un objectif de courbe différent. */
internal val REGLAGES_GACHETTES_BASE = listOf(
    ReglageGachette("fc24", 0, "jockey", "Jockey précis", "visee"),
    ReglageGachette("fc24", 0, "pression", "Pression vive", "tir"),
    ReglageGachette("fc24", 1, "progressif", "Sprint progressif + fin en jockey", "accel", "visee"),
    ReglageGachette("fc24", 1, "dribble", "Dribble fin (sprint dosé)", "accelfin"),
    ReglageGachette("f1", 0, "continu", "Frein précis en continu (pluie)", "visee"),
    ReglageGachette("f1", 0, "vif", "Frein vif (qualification)", "tir"),
    ReglageGachette("f1", 1, "pluie", "Accélérateur doux (pluie)", "visee"),
    ReglageGachette("f1", 1, "quali", "Accélérateur vif + fin sous freinage", "tir", "accelfin"),
    ReglageGachette("dav", 0, "rapide", "Roue de capacités rapide", "tir"),
    ReglageGachette("dav", 0, "sansfaux", "Roue de capacités sans faux départ", "visee"),
    ReglageGachette("dav", 1, "tendu", "Attaque lourde dosée", "visee"),
    ReglageGachette("dav", 1, "progressif", "Attaque lourde progressive", "accel"),
    ReglageGachette("w3", 0, "vive", "Parade vive", "tir"),
    ReglageGachette("w3", 0, "sens", "Sens de sorceleur (tenue longue)", "visee"),
    ReglageGachette("w3", 1, "dose", "Signe dosé", "visee"),
    ReglageGachette("w3", 1, "progressif", "Signe progressif", "accel"),
    ReglageGachette("nba2k26", 0, "vive", "Intensité défensive vive", "tir"),
    ReglageGachette("nba2k26", 0, "dos", "Poste dosé (repousser les défenseurs)", "visee"),
    ReglageGachette("nba2k26", 1, "progressif", "Sprint progressif", "accel"),
    ReglageGachette("nba2k26", 1, "dribble", "Sprint dosé (dribble)", "visee"),
    ReglageGachette("swo", 0, "vive", "Visée vive", "tir"),
    ReglageGachette("swo", 0, "progressive", "Visée progressive", "accel"),
    ReglageGachette("swo", 1, "vif", "Tir vif (corps à corps)", "tir", "sprint"),
    ReglageGachette("swo", 1, "precision", "Tir de précision", "accelfin"),
    ReglageGachette("horizon", 0, "vive", "Visée vive (machines proches)", "tir"),
    ReglageGachette("horizon", 0, "progressive", "Visée progressive", "accel"),
    ReglageGachette("horizon", 1, "rapide", "Tir rapide / attaque légère", "tir", "sprint"),
    ReglageGachette("horizon", 1, "precision", "Tir de précision (points faibles)", "accelfin"),
    // R2 à fond (100 % dès 2 % de course), avec la variante habituelle du jeu quand L2 est tenue
    ReglageGachette("fc24", 1, "fond", "Sprint à fond + contrôlé en jockey", "accelmax", "sprint"),
    ReglageGachette("f1", 1, "fond", "Accélérateur à fond + fin sous freinage", "accelmax", "accelfin"),
    ReglageGachette("dav", 1, "fond", "Attaque lourde au moindre appui + contrôlée", "accelmax", "sprint"),
    ReglageGachette("w3", 1, "fond", "Signe instantané + contrôlé en parade", "accelmax", "sprint"),
    ReglageGachette("nba2k26", 1, "fond", "Sprint à fond + contrôlé au poste", "accelmax", "sprint"),
    ReglageGachette("swo", 1, "fond", "Tir instantané + ajusté en visée", "accelmax", "visee"),
    ReglageGachette("horizon", 1, "fond", "Tir instantané + ajusté à l'arc tendu", "accelmax", "visee"),
    // Cyberpunk 2077
    ReglageGachette("cp2077", 0, "vive", "Visée vive (combat rapproché)", "tir"),
    ReglageGachette("cp2077", 0, "progressive", "Visée progressive / frein progressif (véhicule)", "accel"),
    ReglageGachette("cp2077", 1, "rapide", "Tir rapide / attaque légère", "tir", "sprint"),
    ReglageGachette("cp2077", 1, "precision", "Tir de précision (snipers)", "accelfin"),
    ReglageGachette("cp2077", 1, "vehicule", "Accélérateur progressif (véhicule)", "accel"),
    ReglageGachette("cp2077", 1, "fond", "Tir instantané + ajusté en visée", "accelmax", "visee"),
    ReglageGachette("kcd2", 0, "vive", "Parade vive (parade parfaite)", "tir"),
    ReglageGachette("kcd2", 0, "progressive", "Parade progressive / arc", "accel"),
    ReglageGachette("kcd2", 1, "rapide", "Attaque rapide", "tir", "sprint"),
    ReglageGachette("kcd2", 1, "precision", "Attaque dosée", "accelfin"),
    ReglageGachette("kcd2", 1, "fond", "Attaque instantanée + décocher à l'arc tendu", "accelmax", "visee"),
    ReglageGachette("got", 0, "vive", "Visée vive (arc court)", "tir"),
    ReglageGachette("got", 0, "progressive", "Visée progressive (arc long)", "accel"),
    ReglageGachette("got", 1, "rapide", "Tir rapide", "tir", "sprint"),
    ReglageGachette("got", 1, "precision", "Tir dosé", "accelfin"),
    ReglageGachette("got", 1, "fond", "Tir instantané + arc tendu", "accelmax", "visee"),
    ReglageGachette("wolong", 0, "vive", "Visée vive (tir rapide)", "tir"),
    ReglageGachette("wolong", 0, "progressive", "Visée progressive (tir lointain)", "accel"),
    ReglageGachette("wolong", 1, "rapide", "Sorts et tir rapides", "tir", "sprint"),
    ReglageGachette("wolong", 1, "precision", "Tir dosé", "accelfin"),
    ReglageGachette("wolong", 1, "fond", "Sorts au moindre appui + tir ajusté en visée", "accelmax", "visee"),
    ReglageGachette("banishers", 0, "vive", "Visée vive (tir rapide)", "tir"),
    ReglageGachette("banishers", 0, "progressive", "Visée progressive (points faibles)", "accel"),
    ReglageGachette("banishers", 1, "rapide", "Attaque lourde rapide", "tir", "sprint"),
    ReglageGachette("banishers", 1, "precision", "Attaque lourde dosée", "accelfin"),
    ReglageGachette("banishers", 1, "fond", "Attaque lourde au moindre appui + tir ajusté au fusil", "accelmax", "visee")
)

/** Tous les réglages de gâchette : ceux écrits à la main, puis ceux créés à partir des données de chaque jeu (reglagesGachettesPlus), calculés au premier usage. */
internal val REGLAGES_GACHETTES: List<ReglageGachette> by lazy { REGLAGES_GACHETTES_BASE + reglagesGachettesPlus() + reglagesGachettesCrees() + reglagesGachettesCombines() + reglagesGachettesTechniques() + reglagesGachettesTechniquesPacks() + reglagesFlecheNette() + reglagesLacherL2() + reglagesArcTenu() + reglagesPedalesF1() }

/**
 * Réglages de gâchette créés à partir des données déjà là (actions nommées dans chaque jeu, préréglage et règles du jeu) : hypothèses à vérifier en jeu.
 * 1. chaque action que le jeu nomme pour une gâchette et qui n'avait pas de réglage devient un réglage, avec la variante du jeu quand l'autre gâchette est tenue ;
 * 2. chaque réglage sans variante en reçoit une, celle du préréglage du jeu.
 */
internal fun reglagesGachettesPlus(): List<ReglageGachette> {
    val plus = ArrayList<ReglageGachette>()
    for (g in JEUX_REGLAGE) {
        if (OBJECTIFS_GACHETTES[g.id] == null) continue
        val o = reglagesOrigine(g)
        for (side in 0..1) {
            val vJeu = o["tient${1 - side}"]
            val autre = if (side == 0) "R2" else "L2"
            fun nomDe(id: String) = ACTIONS_GACHETTE.firstOrNull { it.id == id }?.let { nomActionJeu(g.id, side, it) } ?: id
            val propres = REGLAGES_GACHETTES_BASE.filter { it.jeu == g.id && it.side == side }
            val bases = HashSet<String>()
            o["act$side"]?.let { bases.add(it) }
            propres.forEach { bases.add(it.base) }
            for (a in ACTIONS_GACHETTE) {
                if (a.id in bases || NOMS_ACTIONS_JEU["${g.id}|$side|${a.id}"] == null) continue
                val v = vJeu?.takeIf { it != a.id }
                plus.add(ReglageGachette(g.id, side, "n_${a.id}", nomDe(a.id) + (v?.let { " + ${nomDe(it)} quand $autre est tenue" } ?: ""), a.id, v))
            }
            for (r in propres) if (r.variante == null && vJeu != null && vJeu != r.base)
                plus.add(ReglageGachette(g.id, side, r.id + "_v", "${r.nom} + ${nomDe(vJeu)} quand $autre est tenue", r.base, vJeu))
        }
    }
    return plus
}

/** Nom d'une action pour une gâchette dans un jeu donné ; le nom général si le jeu n'en prévoit pas. */
internal fun nomActionJeu(jeuId: String?, side: Int, a: ActionGachette): String =
    if (jeuId == null) a.nom else NOMS_ACTIONS_JEU["$jeuId|$side|${a.id}"] ?: a.nom

/**
 * Gâchette qui change quand le stick gauche est poussé (déplacement, braquage) ; stick relâché, elle revient à son réglage. Valeur = nombre de crans pris stick poussé
 * sur l'échelle précis, équilibré, vif (positif = plus vif, négatif = plus fin). La règle s'applique à tous les réglages et packs du jeu, chacun partant de son propre cran.
 * Sports : R2 plus vive en déplacement (2K26 : de précis à vif). Jeux d'action et de tir : R2 plus vive qu'à l'arrêt, où elle est précise. F1 : R2 plus fine quand on braque.
 * Hypothèses d'après les commandes des jeux, à vérifier en jeu.
 */
internal val GACHETTE_STICK_JEU = mapOf(
    "fc24|1" to 1, "nba2k26|1" to 2, "f1|1" to -2,
    "dav|1" to 1, "w3|1" to 1, "swo|1" to 1, "horizon|1" to 1, "cp2077|1" to 1, "kcd2|1" to 1, "got|1" to 1, "wolong|1" to 1, "banishers|1" to 1
)

/**
 * Gâchette qui passe à un réglage précis du jeu quand le stick DROIT est poussé (les gestes techniques) ; stick relâché, elle revient à son réglage.
 * Valeur = identifiant du réglage de gâchette. EA FC 24 : R2 passe à « Dribble fin (sprint dosé) » pendant un geste, sans lâcher R2 (essayé en jeu).
 */
internal val GACHETTE_STICK_DROIT_JEU = mapOf("fc24|1" to "dribble")

/**
 * Règle d'un jeu pour une gâchette quand un stick est poussé ([src] : 0 = gauche, 1 = droit) : (valeur stick poussé, valeur stick relâché).
 * Pour le stick gauche, null si le jeu n'en prévoit pas ou si le réglage est déjà au bout de l'échelle (ou à fond) ; pour le droit, le réglage choisi par jeu.
 */
internal fun stickGachetteJeu(jeu: JeuReglage, side: Int, reglage: ReglageGachette?, src: Int = 0): Pair<String, String>? {
    // Réglage créé de zéro : ses propres règles, poussé = son réglage de rechange, relâché = lui-même
    if (reglage != null && reglage.explicite) return (if (src == 1) reglage.cleStickD else reglage.cleStickG)?.let { it to "${jeu.id}:${reglage.id}" }
    if (src == 1) return stickDroitGachetteJeu(jeu, side, reglage)
    val pas = GACHETTE_STICK_JEU["${jeu.id}|$side"] ?: return null
    val base = reglage?.base ?: reglagesOrigine(jeu)["act$side"] ?: return null
    val obj = ACTIONS_GACHETTE.firstOrNull { it.id == base }?.objectif ?: return null
    if (obj == "fond") return null
    val echelle = listOf("precis", "equilibre", "reactif")
    val nouveau = echelle[(echelle.indexOf(obj) + pas).coerceIn(0, 2)]
    if (nouveau == obj) return null
    val pousse = cleGachettePourAction(jeu, side, actionPourJeu(jeu.id, side, nouveau)) ?: return null
    val repos = if (reglage != null) "${jeu.id}:${reglage.id}" else cleGachettePourAction(jeu, side, base) ?: return null
    return if (pousse == repos) null else pousse to repos
}

/** Règle « stick droit poussé » d'une gâchette : le réglage prévu pour les gestes quand il est poussé, le réglage de la gâchette quand il est relâché ; null si le jeu n'en prévoit pas. */
internal fun stickDroitGachetteJeu(jeu: JeuReglage, side: Int, reglage: ReglageGachette?): Pair<String, String>? {
    val rid = GACHETTE_STICK_DROIT_JEU["${jeu.id}|$side"] ?: return null
    if (REGLAGES_GACHETTES.none { it.jeu == jeu.id && it.side == side && it.id == rid }) return null
    val base = reglage?.base ?: reglagesOrigine(jeu)["act$side"] ?: return null
    val pousse = "${jeu.id}:$rid"
    val repos = if (reglage != null) "${jeu.id}:${reglage.id}" else cleGachettePourAction(jeu, side, base) ?: return null
    return if (pousse == repos) null else pousse to repos
}

/**
 * Réglage de chaque gâchette dans un jeu, créé à partir de son préréglage : action de L2 (act0) et de R2 (act1), et l'action prise par l'autre gâchette
 * quand on tient (tient0, tient1) ou lâche (relache0, relache1) L2 (0) ou R2 (1). Valeur absente = rien.
 */
internal fun reglagesOrigine(g: JeuReglage): Map<String, String?> {
    val o = OBJECTIFS_GACHETTES[g.id] ?: return emptyMap()
    val base = o.second
    val tient = actionPourJeu(g.id, 1, if (base == "reactif") "equilibre" else "precis")
    val relache = actionPourJeu(g.id, 1, base)
    val r = mutableMapOf<String, String?>("act0" to actionPourJeu(g.id, 0, o.first), "act1" to actionPourJeu(g.id, 1, o.second))
    // L2 tenue (visée, garde, frein : le jeu demande du contrôle) rend R2 plus précise ; L2 lâchée rend R2 à son action de base
    r["tient0"] = tient; r["relache0"] = relache
    // R2 tenue (on accélère, on tire, on sprinte) rend L2 plus précise (équilibrée si sa base est déjà réactive) ; R2 lâchée rend L2 à son action de base
    r["tient1"] = actionPourJeu(g.id, 0, if (o.first == "reactif") "equilibre" else "precis"); r["relache1"] = actionPourJeu(g.id, 0, o.first)
    // F1 : R2 tenue (on accélère) rend L2 précise ; R2 lâchée rend L2 à son frein de base
    if (g.id == "f1") { r["tient1"] = actionPourJeu(g.id, 0, "precis"); r["relache1"] = actionPourJeu(g.id, 0, o.first) }
    return r
}

/** Course de la gâchette selon l'objectif : réactif court (100 % à 10 %), précis progressif (course complète), équilibré au quart. */
internal fun courseObjectif(objectif: String): Int = when (objectif) { "fond" -> 2; "reactif" -> 10; "precis" -> 100; else -> 25 }

internal fun objectifTexte(objectif: String): String = when (objectif) { "fond" -> "100 % dès 2 % de course"; "reactif" -> "réactif"; "precis" -> "précis"; else -> "équilibré" }

/** Action associée à une gâchette dans un jeu : frein et accélérateur pour F1, sinon selon l'objectif. */
internal fun actionPourJeu(jeuId: String, side: Int, objectif: String): String = when {
    jeuId == "f1" && side == 0 -> if (objectif == "precis") "freinfin" else "frein"
    jeuId == "f1" -> when (objectif) { "precis" -> "accelfin"; "reactif" -> "tir"; else -> "accel" }
    objectif == "reactif" -> "tir"
    objectif == "precis" -> "visee"
    else -> "sprint"
}

/** Objectif des gâchettes (L2, R2) selon le jeu. */
internal val OBJECTIFS_GACHETTES = mapOf(
    // Jockey L2 équilibré ; sprint R2 équilibré au repos, vif dès que le stick gauche est poussé (GACHETTE_STICK_JEU)
    "fc24" to ("equilibre" to "equilibre"),
    // Frein L2 direct (précis seulement quand R2 est tenue), accélérateur R2 plus souple
    "f1" to ("equilibre" to "equilibre"),
    // Garde L2 posée ; R2 (tir, lancer) équilibré au repos, vif dès que le stick gauche est poussé
    "dav" to ("equilibre" to "equilibre"),
    // Maniement de l'épée L2 équilibré ; R2 (signes) équilibré au repos, vif dès que le stick gauche est poussé
    "w3" to ("equilibre" to "equilibre"),
    // Protection L2 équilibrée ; sprint R2 équilibré au repos, vif dès que le stick gauche est poussé
    "nba2k26" to ("equilibre" to "equilibre"), "swo" to ("precis" to "equilibre"),
    // Visée L2 fine, tir R2 équilibré
    "horizon" to ("precis" to "equilibre"),
    // Visée L2 fine (blocage au corps à corps, frein en voiture) ; tir R2 équilibré au repos, vif dès que le stick gauche est poussé
    "cp2077" to ("precis" to "equilibre"),
    // Parade L2 fine (et arc), attaque R2 équilibrée
    "kcd2" to ("precis" to "equilibre"),
    // Visée L2 fine, tir R2 équilibré
    "got" to ("precis" to "equilibre"),
    "wolong" to ("precis" to "equilibre"), "banishers" to ("precis" to "equilibre"))

/** Pack d'un jeu : le réglage de chaque stick (sg, sd) et de chaque gâchette (l2, r2), par identifiant ; vide = celui du préréglage du jeu. */
/**
 * Zone morte d'un stick selon l'objectif de sa courbe : plus la courbe est vive au centre, plus la zone est large (TMR : pas de dérive à compenser).
 * Même règle que le réglage de base des jeux, appliquée à l'objectif que le pack donne à chaque stick.
 */
internal fun zoneStickObjectif(objectif: String): Int = when (objectif) { "precis" -> 4; "reactif" -> 6; else -> 5 }

/** Zone morte d'une gâchette selon l'objectif de son action (précis, équilibré, vif, à fond). */
internal fun zoneGachetteObjectif(objectif: String): Int = when (objectif) { "precis" -> 1; "equilibre" -> 2; else -> 3 }

/** Préréglage de sensibilité d'un stick (numéro dans la liste des sensibilités) : 2 « Réactive — 120 % » pour un stick vif, 1 « Normale — 100 % » sinon. */
internal fun sensStickObjectif(objectif: String): Int = if (objectif == "reactif") 2 else 1

internal class PackJeu(val jeu: String, val id: String, val nom: String, val sg: String, val sd: String, val l2: String, val r2: String)

/**
 * Réglage fin d'une gâchette pour une action, pris dans les courbes ajoutées à l'appli (pas les cinq courbes de base gardées, Dynamique à Par paliers) : course (en % de la
 * course, ou CurvePoints.LONGUE / ULTRA_LONGUE comme dans la liste des courses) et une ou deux formes appliquées l'une après l'autre, comme les couches de courbe.
 * Valeurs choisies d'après l'usage de l'action, à vérifier en jeu.
 */
internal class ProfilGachette(val course: Int, val formes: List<Curve>)

private fun profil(course: Int, vararg formes: Curve) = ProfilGachette(course, formes.toList())

/**
 * Profil de chaque action de gâchette hors jeu (liste « Action de chaque gâchette » sans jeu) : précis = course complète et départ doux, équilibré = course
 * partielle, vif = course très courte, à fond = 100 % dès 2 % de course. Chaque jeu a ses propres profils (PROFILS_JEU).
 */
internal val PROFILS_ACTION = mapOf(
    "accelmax" to profil(2, Curve.XBOX_INSTANT),
    "tir" to profil(5, Curve.HYPERBOLE),
    "sprint" to profil(25, Curve.LOGISTIQUE),
    "frein" to profil(25, Curve.CODA),
    "accel" to profil(50, Curve.SMOOTHERSTEP),
    "visee" to profil(100, Curve.ENHANCED_PLUS),
    "accelfin" to profil(75, Curve.ENHANCED),
    "freinfin" to profil(100, Curve.XBOX_DELAYED)
)

/**
 * Profil de chaque action de chaque jeu, « jeu|côté|action » comme NOMS_ACTIONS_JEU (une entrée par action nommée). Dans un même jeu et côté, un réglage précis
 * reste moins vif qu'un équilibré, celui-ci moins qu'un vif, et le « à fond » est le plus vif (test). Ces profils servent aussi aux changements automatiques :
 * quand une gâchette passe à une autre action (autre gâchette tenue, stick poussé), elle prend le profil de cette action dans ce jeu.
 */
internal val PROFILS_JEU = mapOf(
    // EA FC 24 : jockey et pressions sur L2, sprint sur R2 : sprint vif très court, sprint contrôlé au quart de course, dribble fin à trois quarts
    "fc24|0|sprint" to profil(25, Curve.HYB_G_SPRINT), "fc24|0|visee" to profil(100, Curve.HYB_G_VISEE), "fc24|0|tir" to profil(5, Curve.HYB_G_TIR),
    "fc24|1|tir" to profil(5, Curve.HYB_G_TIR), "fc24|1|sprint" to profil(25, Curve.HYB_G_SPRINT), "fc24|1|accel" to profil(50, Curve.HYB_G_PROGRESSIF),
    "fc24|1|visee" to profil(100, Curve.HYB_G_VISEE), "fc24|1|accelfin" to profil(75, Curve.HYB_G_PRECISION), "fc24|1|accelmax" to profil(2, Curve.HYB_G_FOND),
    // F1 2025 : frein sur L2 et accélérateur sur R2 : frein et accélérateur progressifs, pluie très douce (quartique), frein précis en continu (caténaire)
    "f1|0|frein" to profil(25, Curve.HYB_G_FREIN), "f1|0|freinfin" to profil(100, Curve.HYB_FREIN), "f1|0|visee" to profil(100, Curve.HYB_FREIN),
    "f1|0|tir" to profil(5, Curve.HYB_G_TIR), "f1|1|accel" to profil(50, Curve.HYB_G_PROGRESSIF), "f1|1|accelfin" to profil(75, Curve.HYB_ACCEL),
    "f1|1|visee" to profil(100, Curve.HYB_G_PLUIE), "f1|1|tir" to profil(5, Curve.HYB_G_TIR), "f1|1|accelmax" to profil(2, Curve.HYB_G_FOND),
    // Dragon Age: The Veilguard : compétences sur L2, tir et lancer sur R2 : arc ou sort tendu en quart de cercle (doux puis ferme), progressif en gaussienne
    "dav|0|sprint" to profil(25, Curve.HYB_G_SPRINT), "dav|0|tir" to profil(10, Curve.HYB_G_TIR), "dav|0|visee" to profil(100, Curve.HYB_G_VISEE),
    "dav|1|tir" to profil(5, Curve.HYB_G_TIR), "dav|1|sprint" to profil(25, Curve.HYB_G_SPRINT), "dav|1|visee" to profil(100, Curve.HYB_G_VISEE),
    "dav|1|accel" to profil(50, Curve.HYB_G_PROGRESSIF), "dav|1|accelmax" to profil(2, Curve.HYB_G_FOND), "dav|0|accelmax" to profil(2, Curve.HYB_G_FOND),
    // The Witcher 3 : parade et sens de sorceleur sur L2, signes sur R2 : signe dosé en Rayleigh, signes vifs en Xbox instantané
    "w3|0|sprint" to profil(25, Curve.HYB_G_SPRINT), "w3|0|tir" to profil(5, Curve.HYB_G_TIR), "w3|0|visee" to profil(100, Curve.HYB_G_VISEE),
    "w3|1|tir" to profil(5, Curve.HYB_G_TIR), "w3|1|sprint" to profil(25, Curve.HYB_G_SPRINT), "w3|1|visee" to profil(100, Curve.HYB_G_VISEE),
    "w3|1|accel" to profil(50, Curve.HYB_G_PROGRESSIF), "w3|1|accelmax" to profil(2, Curve.HYB_G_FOND),
    // NBA 2K26 : défense et protection sur L2, sprint sur R2 : sprint contrôlé en Coda, sprint dosé (dribble) en Rayleigh
    "nba2k26|0|sprint" to profil(25, Curve.HYB_G_SPRINT), "nba2k26|0|tir" to profil(5, Curve.HYB_G_TIR), "nba2k26|0|visee" to profil(100, Curve.HYB_G_VISEE),
    "nba2k26|1|tir" to profil(5, Curve.HYB_G_TIR), "nba2k26|1|sprint" to profil(25, Curve.HYB_G_SPRINT), "nba2k26|1|accel" to profil(50, Curve.HYB_G_PROGRESSIF),
    "nba2k26|1|visee" to profil(100, Curve.HYB_G_VISEE), "nba2k26|1|accelmax" to profil(2, Curve.HYB_G_FOND),
    // Star Wars Outlaws : visée sur L2, tir sur R2 : tir ajusté en visée (Enhanced +), tir de précision (Enhanced), visée en caténaire
    "swo|0|visee" to profil(100, Curve.HYB_G_VISEE), "swo|0|tir" to profil(5, Curve.HYB_G_TIR), "swo|0|accel" to profil(50, Curve.HYB_G_PROGRESSIF),
    "swo|1|sprint" to profil(25, Curve.HYB_G_SPRINT), "swo|1|visee" to profil(100, Curve.HYB_G_VISEE), "swo|1|tir" to profil(5, Curve.HYB_G_TIR),
    "swo|1|accelfin" to profil(75, Curve.HYB_G_PRECISION), "swo|1|accelmax" to profil(2, Curve.HYB_G_FOND),
    // Horizon Forbidden West : arc sur L2 et R2 : arc levé en Enhanced, arc tendu en quart de cercle, points faibles en Enhanced Pro
    "horizon|0|visee" to profil(100, Curve.HYB_G_VISEE), "horizon|0|tir" to profil(5, Curve.HYB_G_TIR), "horizon|0|accel" to profil(50, Curve.HYB_G_PROGRESSIF),
    "horizon|1|sprint" to profil(50, Curve.HYB_G_SPRINT), "horizon|1|visee" to profil(100, Curve.HYB_G_VISEE), "horizon|1|tir" to profil(5, Curve.HYB_G_TIR),
    "horizon|1|accelfin" to profil(75, Curve.HYB_G_PRECISION), "horizon|1|accelmax" to profil(2, Curve.HYB_G_FOND),
    // Cyberpunk 2077 : visée ou frein sur L2, tir ou accélérateur sur R2 : accélérateur de véhicule en racine cubique, snipers en caténaire
    "cp2077|0|visee" to profil(100, Curve.HYB_G_VISEE), "cp2077|0|tir" to profil(5, Curve.HYB_G_TIR), "cp2077|0|accel" to profil(50, Curve.HYB_G_PROGRESSIF),
    "cp2077|1|tir" to profil(5, Curve.HYB_G_TIR), "cp2077|1|sprint" to profil(25, Curve.HYB_G_SPRINT), "cp2077|1|visee" to profil(100, Curve.HYB_G_VISEE),
    "cp2077|1|accel" to profil(100, Curve.HYB_G_SPRINT), "cp2077|1|accelfin" to profil(75, Curve.HYB_ACCEL), "cp2077|1|accelmax" to profil(2, Curve.HYB_G_FOND),
    // Kingdom Come: Deliverance 2 : parade progressive, arc en caténaire, attaque en hyperbole
    "kcd2|0|visee" to profil(100, Curve.HYB_G_VISEE), "kcd2|0|tir" to profil(5, Curve.HYB_G_TIR), "kcd2|0|accel" to profil(50, Curve.HYB_G_PROGRESSIF),
    "kcd2|1|tir" to profil(5, Curve.HYB_G_TIR), "kcd2|1|sprint" to profil(25, Curve.HYB_G_SPRINT), "kcd2|1|visee" to profil(100, Curve.HYB_G_VISEE),
    "kcd2|1|accelfin" to profil(75, Curve.HYB_G_PRECISION), "kcd2|1|accelmax" to profil(2, Curve.HYB_G_FOND),
    // Ghost of Tsushima : visée à l'arc progressive, tir en caténaire tendu
    "got|0|visee" to profil(100, Curve.HYB_G_VISEE), "got|0|tir" to profil(5, Curve.HYB_G_TIR), "got|0|accel" to profil(50, Curve.HYB_G_PROGRESSIF),
    "got|1|tir" to profil(5, Curve.HYB_G_TIR), "got|1|sprint" to profil(25, Curve.HYB_G_SPRINT), "got|1|visee" to profil(100, Curve.HYB_G_VISEE),
    "got|1|accelfin" to profil(75, Curve.HYB_G_PRECISION), "got|1|accelmax" to profil(2, Curve.HYB_G_FOND),
    "wolong|0|visee" to profil(100, Curve.HYB_G_VISEE), "wolong|0|tir" to profil(5, Curve.HYB_G_TIR), "wolong|0|accel" to profil(50, Curve.HYB_G_PROGRESSIF),
    "wolong|1|tir" to profil(5, Curve.HYB_G_TIR), "wolong|1|sprint" to profil(25, Curve.HYB_G_SPRINT), "wolong|1|visee" to profil(100, Curve.HYB_G_VISEE),
    "wolong|1|accelfin" to profil(75, Curve.HYB_G_PRECISION), "wolong|1|accelmax" to profil(2, Curve.HYB_G_FOND),
    "banishers|0|visee" to profil(100, Curve.HYB_G_VISEE), "banishers|0|tir" to profil(5, Curve.HYB_G_TIR), "banishers|0|accel" to profil(50, Curve.HYB_G_PROGRESSIF),
    "banishers|1|tir" to profil(5, Curve.HYB_G_TIR), "banishers|1|sprint" to profil(25, Curve.HYB_G_SPRINT), "banishers|1|visee" to profil(100, Curve.HYB_G_VISEE),
    "banishers|1|accelfin" to profil(75, Curve.HYB_G_PRECISION), "banishers|1|accelmax" to profil(2, Curve.HYB_G_FOND)
)

/** Profil d'une action de gâchette dans un jeu : celui du jeu, sinon celui de l'action (liste hors jeu). */
internal fun profilGachette(jeuId: String, side: Int, action: String): ProfilGachette? = PROFILS_JEU["$jeuId|$side|$action"] ?: PROFILS_ACTION[action]

/** Points (tous les 10 %) de une ou deux formes de courbe appliquées l'une après l'autre ; sans forme, la droite. */
internal fun pointsDeFormes(formes: List<Curve>): List<Pair<Int, Int>> {
    if (formes.isEmpty()) return pointsDeForme(Curve.LINEAR)
    var p = pointsDeForme(formes[0])
    for (c in formes.drop(1)) p = CurvePoints.even(CurvePoints.compose(p, pointsDeForme(c)))
    // Placement automatique : points resserrés là où la courbe se plie, si la manette s'approche mieux de la vraie courbe
    return CurvePoints.adapter({ x -> formesDouble(formes, x) }, p)
}

/**
 * Les 11 points d'une forme, un tous les 10 % (sorties tronquées). Toutes les formes finissent à 100 % :
 * le dernier point l'est donc aussi (la Caténaire sortait à 99 par arrondi et n'était alors jamais placée au mieux).
 */
internal fun pointsDeForme(c: Curve): List<Pair<Int, Int>> =
    (0..10).map { it * 10 to (if (it == 10) 100 else (c.apply(it / 10f) * 100).toInt().coerceIn(0, 100)) }

/** Sortie (0 à 100) de formes de courbe appliquées l'une après l'autre à une entrée [x] (0 à 100), sans arrondi. */
internal fun formesDouble(formes: List<Curve>, x: Double): Double {
    var y = (x / 100.0).coerceIn(0.0, 1.0)
    for (c in formes) y = c.apply(y.toFloat()).toDouble().coerceIn(0.0, 1.0)
    return y * 100.0
}

/** Courbe continue de couches (forme, place) appliquées l'une après l'autre, comme à l'écran des couches : la place monte ou baisse le milieu sans toucher aux extrémités. */
internal fun couchesContinues(couches: List<Pair<Curve, Int>>): (Double) -> Double = { x ->
    var v = x
    for ((c, d) in couches) v = (c.apply((v / 100.0).coerceIn(0.0, 1.0).toFloat()) * 100.0 + d * Math.sin(Math.PI * v / 100.0)).coerceIn(0.0, 100.0)
    v
}

/** Place d'une couche de courbe (−20 à +20 %) : monte (+) ou baisse (−) la courbe au milieu, sans toucher aux extrémités (0 et 100). Même calcul que le curseur « Place de la courbe ». */
internal fun decalerPoints(p: List<Pair<Int, Int>>, d: Int): List<Pair<Int, Int>> =
    if (d == 0) p else p.map { (x, y) -> x to Math.round(y + d * Math.sin(Math.PI * x / 100.0)).toInt().coerceIn(0, 100) }

/** Place automatique (−20 à +20 %) d'un objectif : réactif monte la courbe, précis la baisse, équilibré la laisse. */
internal fun placeObjectif(objectif: String): Int = when (objectif) {
    "reactif" -> 10
    "precis" -> -10
    else -> 0
}

/** Partage une place totale (limitée à −20 / +20 %) entre [couches] couches : la somme reste égale au total, un écart d'un point au plus entre deux couches. */
internal fun repartirPlace(total: Int, couches: Int): List<Int> {
    if (couches <= 0) return emptyList()
    val t = total.coerceIn(-20, 20)
    val base = t / couches
    val reste = t - base * couches
    val sens = if (reste >= 0) 1 else -1
    return List(couches) { i -> base + (if (i < Math.abs(reste)) sens else 0) }
}

/** Sorties jamais décroissantes : une place négative ne doit pas faire reculer la sortie quand on pousse plus loin. */
internal fun croissant(p: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
    var haut = 0
    return p.map { (x, y) -> haut = maxOf(haut, y); x to haut }
}

/** La plus haute valeur atteinte jusque-là par [f] (échantillonnée tous les 0,25 %) : la courbe continue que la manette peut suivre. */
internal fun enveloppeCroissante(f: (Double) -> Double): (Double) -> Double {
    val pas = 0.25
    var haut = 0.0
    val valeurs = DoubleArray(401) { i -> haut = maxOf(haut, f(i * pas)); haut }
    return { x ->
        val k = (x.coerceIn(0.0, 100.0) / pas)
        val i = minOf(k.toInt(), 399)
        valeurs[i] + (valeurs[i + 1] - valeurs[i]) * (k - i)
    }
}

/**
 * Les 11 points de une ou deux formes appliquées l'une après l'autre, chacune avec sa place (−20 à +20 %), comme à l'écran des couches ; sorties jamais décroissantes.
 * Toutes les places à 0 : exactement pointsDeFormes. Placement automatique des points comme pour les courbes sans place.
 */
internal fun pointsDeFormesPlacees(formes: List<Curve>, places: List<Int>): List<Pair<Int, Int>> {
    if (formes.isEmpty() || places.all { it == 0 }) return pointsDeFormes(formes)
    fun place(i: Int) = places.getOrElse(i) { 0 }
    var p = croissant(decalerPoints(pointsDeForme(formes[0]), place(0)))
    for (i in 1 until formes.size) p = croissant(CurvePoints.even(CurvePoints.compose(p, croissant(decalerPoints(pointsDeForme(formes[i]), place(i))))))
    return CurvePoints.adapter(enveloppeCroissante(couchesContinues(formes.mapIndexed { i, c -> c to place(i) })), p)
}

/** Les 11 points de [formes] avec la place totale [total] (−20 à +20 %) répartie entre les couches ; total 0 : exactement pointsDeFormes. */
internal fun pointsPlaces(formes: List<Curve>, total: Int): List<Pair<Int, Int>> = pointsDeFormesPlacees(formes, repartirPlace(total, formes.size))

/** Préréglage de courbe de gâchette à enregistrer : son nom, et l'action dont il reprend la courbe (dans le jeu, ou hors jeu si jeuId est null). */
internal class EntreePreset(val nom: String, val jeuId: String?, val side: Int, val action: ActionGachette, val formes: List<Curve>? = null)

/**
 * Nom de l'entrée de base d'un jeu dans la carte « Action de chaque gâchette » (action de base, plus la variante quand l'autre gâchette est tenue)
 * ou « Action de chaque stick » (préréglage du jeu et son cran), sans l'emoji. Le préréglage de courbe porte ce même nom, suivi du côté (nomPresetJeu).
 */
internal fun nomEntreeJeu(g: JeuReglage, side: Int, stick: Boolean): String {
    if (stick) {
        val cran = baseStickDuJeu(g.id, side)?.let { o -> ACTIONS_STICK.firstOrNull { it.id == o }?.nom } ?: return g.nom
        return "${g.nom} — préréglage du jeu ($cran)"
    }
    val origine = reglagesOrigine(g)
    val base = ACTIONS_GACHETTE.firstOrNull { it.id == origine["act$side"] } ?: return g.nom
    val variante = ACTIONS_GACHETTE.firstOrNull { it.id == origine["tient${1 - side}"] }?.takeIf { it.id != base.id }
    return "${g.nom} — ${nomActionJeu(g.id, side, base)}" + (variante?.let { " + " + nomActionJeu(g.id, side, it) } ?: "")
}

/** Nom du préréglage de courbe de l'entrée de base d'un jeu : le nom de l'entrée, puis le côté (L2 / R2, Gauche / Droit). */
internal fun nomPresetJeu(g: JeuReglage, side: Int, stick: Boolean): String =
    nomEntreeJeu(g, side, stick) + " · " + (if (stick) (if (side == 0) "Gauche" else "Droit") else (if (side == 0) "L2" else "R2"))

/**
 * Tous les préréglages de courbe de gâchette de la carte « Action de chaque gâchette » : celui de chaque jeu, un par réglage de jeu (REGLAGES_GACHETTES, variantes comprises)
 * et un par action hors jeu. Chaque nom est celui que la carte donne au préréglage quand on choisit l'entrée, donc choisir l'entrée remet le même préréglage.
 */
internal fun entreesPresetsGachettes(): List<EntreePreset> {
    val liste = ArrayList<EntreePreset>()
    for (g in JEUX_REGLAGE) {
        if (OBJECTIFS_GACHETTES[g.id] == null) continue
        val origine = reglagesOrigine(g)
        for (side in 0..1) {
            val cote = if (side == 0) "L2" else "R2"
            ACTIONS_GACHETTE.firstOrNull { it.id == origine["act$side"] }?.let { liste.add(EntreePreset(nomPresetJeu(g, side, false), g.id, side, it)) }
            for (r in REGLAGES_GACHETTES) {
                if (r.jeu != g.id || r.side != side) continue
                ACTIONS_GACHETTE.firstOrNull { it.id == r.base }?.let { liste.add(EntreePreset("${g.nom} — ${r.nom} · $cote", g.id, side, it, r.profil?.formes)) }
            }
        }
    }
    for (side in 0..1) for (a in ACTIONS_GACHETTE) liste.add(EntreePreset("${a.nom} · ${if (side == 0) "L2" else "R2"}", null, side, a))
    return liste
}

/**
 * Courbe de chaque stick, comme pour les gâchettes : prise dans les quinze courbes ajoutées à l'appli, une par jeu, stick et objectif (« jeu|stick|objectif »).
 * Précis : courbe douce au départ (moyenne sous 38 %, le stick reste rond) ; équilibré : entre les deux (stick droit sous 60 %, il reste carré arrondi) ;
 * vif : monte vite. Dans un même jeu et stick, chaque cran est plus vif que le précédent (test). Ces courbes servent aussi aux changements automatiques :
 * un stick qui passe à un autre cran prend la courbe de ce cran dans ce jeu. Valeurs choisies d'après l'usage de chaque stick, à vérifier en jeu.
 */
internal val PROFILS_STICK_JEU = mapOf(
    // 3.476 : préréglages actualisés avec les courbes créées (Sniper Éclair, Œil de Faucon, Regard Fluide, Duelliste, Pilote, Pas de Loup, Crossover)
    // EA FC 24 : dribble en déplacement au stick gauche (courbe en S pour les feintes au droit)
    "fc24|0|precis" to listOf(Curve.HYB_TOUCHER), "fc24|0|equilibre" to listOf(Curve.HYB_DRIBBLE), "fc24|0|reactif" to listOf(Curve.HYB_PREMIER_PAS),
    "fc24|1|precis" to listOf(Curve.HYB_PASSE), "fc24|1|equilibre" to listOf(Curve.HYB_VISION), "fc24|1|reactif" to listOf(Curve.HYB_GESTE),
    // F1 2025 : direction du stick gauche proche de la ligne droite, rapports du droit en quartique (précis) ou racine cubique (vif)
    "f1|0|precis" to listOf(Curve.HYB_TRAJECTOIRE), "f1|0|equilibre" to listOf(Curve.HYB_DIRECTION), "f1|0|reactif" to listOf(Curve.HYB_CONTRE_BRAQUAGE),
    "f1|1|precis" to listOf(Curve.HYB_RAPPORT_DOUX), "f1|1|equilibre" to listOf(Curve.HYB_RAPPORT), "f1|1|reactif" to listOf(Curve.HYB_RAPPORT_SEC),
    // Dragon Age: The Veilguard : déplacement doux au gauche, caméra en quart de cercle (précis) ou gaussienne (vif)
    "dav|0|precis" to listOf(Curve.HYB_PAS_FEUTRE), "dav|0|equilibre" to listOf(Curve.HYB_DEPLACEMENT), "dav|0|reactif" to listOf(Curve.HYB_RUEE),
    "dav|1|precis" to listOf(Curve.HYB_REGARD_LOINTAIN), "dav|1|equilibre" to listOf(Curve.HYB_GARDE), "dav|1|reactif" to listOf(Curve.HYB_CAMERA_VIVE),
    // The Witcher 3 : déplacement en caténaire (précis), caméra en Enhanced + (précis) ou Rayleigh (équilibré)
    "w3|0|precis" to listOf(Curve.HYB_PAS_FEUTRE), "w3|0|equilibre" to listOf(Curve.HYB_DEPLACEMENT), "w3|0|reactif" to listOf(Curve.HYB_RUEE),
    "w3|1|precis" to listOf(Curve.HYB_REGARD_LOINTAIN), "w3|1|equilibre" to listOf(Curve.HYB_GARDE), "w3|1|reactif" to listOf(Curve.HYB_CAMERA_VIVE),
    // NBA 2K26 : dribble et défense au gauche, Shot Stick du droit en Enhanced + (tir ultra précis)
    "nba2k26|0|precis" to listOf(Curve.HYB_TOUCHER), "nba2k26|0|equilibre" to listOf(Curve.HYB_DRIBBLE), "nba2k26|0|reactif" to listOf(Curve.HYB_PREMIER_PAS),
    "nba2k26|1|precis" to listOf(Curve.HYB_PASSE), "nba2k26|1|equilibre" to listOf(Curve.HYB_VISION), "nba2k26|1|reactif" to listOf(Curve.HYB_GESTE),
    // Star Wars Outlaws : déplacement en caténaire, visée du droit en Enhanced + (précis) ou Enhanced (équilibré)
    "swo|0|precis" to listOf(Curve.HYB_PAS_FEUTRE), "swo|0|equilibre" to listOf(Curve.HYB_DEPLACEMENT), "swo|0|reactif" to listOf(Curve.HYB_RUEE),
    "swo|1|precis" to listOf(Curve.HYB_VISEE_RETOURNEMENT), "swo|1|equilibre" to listOf(Curve.HYB_CAMERA), "swo|1|reactif" to listOf(Curve.HYB_CAMERA_VIVE),
    // Horizon Forbidden West : déplacement en Xbox Delayed, visée à l'arc du droit en quart de cercle (précis)
    "horizon|0|precis" to listOf(Curve.HYB_PAS_FEUTRE), "horizon|0|equilibre" to listOf(Curve.HYB_DEPLACEMENT), "horizon|0|reactif" to listOf(Curve.HYB_RUEE),
    "horizon|1|precis" to listOf(Curve.HYB_ARC), "horizon|1|equilibre" to listOf(Curve.HYB_CAMERA), "horizon|1|reactif" to listOf(Curve.HYB_CAMERA_VIVE),
    // Cyberpunk 2077 : déplacement et conduite en S, visée du droit en caténaire (précis) ou Rayleigh (équilibré)
    "cp2077|0|precis" to listOf(Curve.HYB_PAS_FEUTRE), "cp2077|0|equilibre" to listOf(Curve.HYB_DEPLACEMENT), "cp2077|0|reactif" to listOf(Curve.HYB_RUEE),
    "cp2077|1|precis" to listOf(Curve.HYB_VISEE_RETOURNEMENT), "cp2077|1|equilibre" to listOf(Curve.HYB_CAMERA), "cp2077|1|reactif" to listOf(Curve.HYB_CAMERA_VIVE),
    // Kingdom Come: Deliverance 2 : déplacement en smootherstep, direction d'attaque en caténaire (précis) ou hyperbole (vif)
    "kcd2|0|precis" to listOf(Curve.HYB_PAS_FEUTRE), "kcd2|0|equilibre" to listOf(Curve.HYB_DEPLACEMENT), "kcd2|0|reactif" to listOf(Curve.HYB_RUEE),
    "kcd2|1|precis" to listOf(Curve.HYB_ARC), "kcd2|1|equilibre" to listOf(Curve.HYB_GARDE), "kcd2|1|reactif" to listOf(Curve.HYB_CAMERA_VIVE),
    // Ghost of Tsushima : déplacement en smootherstep, caméra et arc en caténaire (précis) ou hyperbole (vif)
    "got|0|precis" to listOf(Curve.HYB_PAS_FEUTRE), "got|0|equilibre" to listOf(Curve.HYB_DEPLACEMENT), "got|0|reactif" to listOf(Curve.HYB_RUEE),
    "got|1|precis" to listOf(Curve.HYB_ARC), "got|1|equilibre" to listOf(Curve.HYB_CAMERA), "got|1|reactif" to listOf(Curve.HYB_CAMERA_VIVE),
    "wolong|0|precis" to listOf(Curve.HYB_PAS_FEUTRE), "wolong|0|equilibre" to listOf(Curve.HYB_DEPLACEMENT), "wolong|0|reactif" to listOf(Curve.HYB_RUEE),
    "wolong|1|precis" to listOf(Curve.HYB_ARC), "wolong|1|equilibre" to listOf(Curve.HYB_CAMERA), "wolong|1|reactif" to listOf(Curve.HYB_CAMERA_VIVE),
    "banishers|0|precis" to listOf(Curve.HYB_PAS_FEUTRE), "banishers|0|equilibre" to listOf(Curve.HYB_DEPLACEMENT), "banishers|0|reactif" to listOf(Curve.HYB_RUEE),
    "banishers|1|precis" to listOf(Curve.HYB_VISEE_RETOURNEMENT), "banishers|1|equilibre" to listOf(Curve.HYB_CAMERA), "banishers|1|reactif" to listOf(Curve.HYB_CAMERA_VIVE)
)

/** Courbe de chaque cran d'un stick hors jeu (liste « Action de chaque stick » sans jeu, types de capuchon). */
internal val PROFILS_STICK_ACTION = mapOf(
    "precis" to listOf(Curve.ENHANCED_PLUS), "equilibre" to listOf(Curve.ENHANCED_PRO), "reactif" to listOf(Curve.XBOX_INSTANT)
)

/** Courbes d'un stick pour un objectif dans un jeu : celles du jeu, sinon celles du cran hors jeu. */
internal fun profilStick(jeuId: String, side: Int, objectif: String): List<Curve>? = PROFILS_STICK_JEU["$jeuId|$side|$objectif"] ?: PROFILS_STICK_ACTION[objectif]

/** Résumé du réglage d'un jeu, calculé à partir de ses données (objectifs, courbes, zones, courses) : il ne peut pas se démentir d'une version à l'autre. */
internal fun resumeDuJeu(g: JeuReglage): String {
    fun nomObjectif(o: String) = when (o) { "precis" -> "précis"; "reactif" -> "vif"; else -> "équilibré" }
    fun courbes(formes: List<Curve>?) = formes?.joinToString(" + ") { it.label } ?: "—"
    val sticks = OBJECTIFS_JEU[g.id]?.let { o ->
        (0..1).joinToString(" ; ") { sd ->
            val obj = if (sd == 0) o.first else o.second
            "stick ${if (sd == 0) "gauche" else "droit"} ${nomObjectif(obj)} (${courbes(profilStick(g.id, sd, obj))}, zone ${g.zones[sd]} %)"
        }
    } ?: ""
    val origine = reglagesOrigine(g)
    val gachettes = (0..1).joinToString(" ; ") { sd ->
        val a = ACTIONS_GACHETTE.firstOrNull { it.id == origine["act$sd"] }
        val p = a?.let { profilGachette(g.id, sd, it.id) }
        "${if (sd == 0) "L2" else "R2"} ${a?.let { nomActionJeu(g.id, sd, it) } ?: "—"} (${courbes(p?.formes)}, course ${p?.course ?: "—"} %, zone ${g.zones[2 + sd]} %)"
    }
    return "$sticks. $gachettes."
}


/**
 * Gestes techniques de FC 24 faits au stick droit (noms français du jeu, commandes d'après les guides) : un préréglage par geste pour le stick droit,
 * tous vifs (le geste part d'un coup sec, pleine amplitude) et de forme carrée (les feintes partent dans les huit directions à fond). La manette ne sait pas quel geste arrive :
 * tous ont la même courbe. Ils remplissent, à la sélection du jeu, chaque menu de changement automatique du stick droit (GESTES_PAR_DECLENCHEUR).
 */
internal object GestesFc24 {
    val FORMES = listOf(Curve.HYPERBOLE)
    const val FORME = 2
    val GESTES = listOf(
        // Sens du stick droit (↑ haut, ↓ bas, ← gauche, → droite) d'après les guides FC 24 / FC 26 ; L1, L2, R1 = boutons à maintenir
        // 3.502 : noms et commandes relus sur les fiches « Gestes techniques » du jeu (1 à 5 étoiles, jongles). Les anciens identifiants sont gardés.
        "geste_feintecorps" to "Feinte de corps : stick droit ← ou → (coup bref)",
        "geste_feinteavant" to "Feinte vers l'avant et crochet : stick droit ↓ ↓",
        "geste_rateau" to "Râteau : L1 + stick droit ↑ puis ← ou →",
        "geste_passement" to "Passement de jambes : quart de tour du stick droit",
        "geste_passementinv" to "Passement de jambes inversé : quart de tour dans l'autre sens",
        "geste_roulette" to "Roulette : rotation du stick droit (presque un tour)",
        "geste_talonnade" to "Talonnade : stick droit ↑ puis ↓",
        "geste_arcenciel" to "Arc-en-ciel avancé : stick droit ↓, maintenir ↑, puis ↑",
        "geste_elastico" to "Flip flap : demi-tour du stick droit par le bas",
        "geste_elasticoinv" to "Flip flap inversé : demi-tour dans l'autre sens",
        "geste_stopgo" to "Stop and go : L2 + stick droit ↓ puis ↑",
        "geste_croqueta" to "Changement de voie : L1 + maintenir stick droit ← ou →",
        "geste_rateauroulette" to "Talonnade et roulette : L1 + stick droit ↑ puis ↓",
        "geste_hocuspocus" to "Hocus pocus : demi-tour puis demi-tour dans l'autre sens",
        "geste_rateauarriere" to "Râteau arrière : stick droit ↓ puis ← ou →",
        "geste_pivot" to "Arrêt et pivot en courant : stick droit ↑ puis ← ou →",
        "geste_rateauxrapides" to "Roulettes rapides : maintenir stick droit ↓",
        "geste_sombrero" to "Coup du sombrero à l'arrêt : stick droit ↑ ↑ puis ↓",
        "geste_pichenette" to "Pichenette : maintenir stick droit ↑",
        // 3.502 : gestes ajoutés depuis les fiches du jeu
        "geste_petitpont" to "Petit pont directionnel : L1 + R1 + stick droit (direction)",
        "geste_arcencielsimple" to "Arc-en-ciel simple : stick droit ↓ puis ↑",
        "geste_doubletalonnade" to "Double talonnade : stick droit ↑ puis ↓, enchaîné",
        "geste_petitspontsintuitifs" to "Petits ponts intuitifs : L1 + R1 + coup bref du stick droit",
        "geste_rateauarrierecrochet" to "Râteau arrière et crochet : L2 + maintenir stick droit ↓",
        "geste_pivotgauche" to "Pivot à gauche : L2 + R1 + rotation du stick droit",
        "geste_feintedepart" to "Feinte d'un côté et départ de l'autre : demi-tour du stick droit par le bas",
        "geste_roulette3temps" to "Roulette en trois temps : L2 + stick droit ↓ puis ← ou →",
        "geste_roulettetalon" to "Roulette vers talon : L1 + stick droit ↓ puis ← ou →",
        "geste_arcencielintuitif" to "Arc-en-ciel intuitif : L1 + stick droit ↓ puis ↑",
        "geste_roulettecrochetsticks" to "Roulette crochet : maintenir stick droit d'un côté, stick gauche de l'autre",
        "geste_elasticol2" to "Elastico : L2 + R1 + demi-tour du stick droit",
        "geste_pichenetterotation" to "Pichenette et rotation : L2 + R1 + stick droit ↑ puis →",
        "geste_toupie" to "Toupie : L2 + R1 + stick droit ↑ puis ←",
        "geste_feintetalonnade" to "Feinte de talonnade : L2 + stick droit ← → ou → ←",
        "geste_feinterateau" to "Feinte de râteau à l'arrêt : maintenir stick droit d'un côté puis coup bref de l'autre",
        "geste_roulettefeintecrochet" to "Roulette feinte de crochet : L2 + stick droit ↑ puis ← ou →",
        "geste_rateautalonnade" to "Râteau et talonnade en courant : maintenir stick droit ← ou → puis ↑",
        "geste_talonnaderotation" to "Talonnade en rotation : L2 + R1 + stick droit ↑ puis ↓",
        "geste_changementdirection" to "Changement de direction : stick droit ↑ puis ← ou →",
        "geste_tripleflipflap" to "Triple flip flap : quart de tour puis demi-tour du stick droit",
        "geste_tourdumonde" to "Tour du monde (jongle) : L2 + tour complet du stick droit",
        "geste_flipflapair" to "Flip flap en l'air (jongle) : L2 + stick droit → puis ←",
        "geste_flipflapairinv" to "Flip flap en l'air inversé (jongle) : L2 + stick droit ← puis →",
        "geste_tautourmonde" to "T. autour du monde (jongle) : L2 + tour complet puis ↑"
    )
    fun reglesDe(id: String): List<String> = List(3) { "fc24:$id" }

    /*
     * 3.507 : une courbe par famille de geste, pour que chaque changement compte en main (coup anticipé, armement, correction en vol) :
     * coups brefs vifs (hyperbole), gestes tenus posés (HYB_RAPPORT), rotations posées au centre et vives au bord (HYB_GESTE),
     * gestes avec L1, L2 ou R1 tenus entre les deux (HYB_CONTRE_BRAQUAGE). Choix de l'appli : le jeu ne l'impose pas.
     */
    val TENUS = setOf("geste_rateauxrapides", "geste_pichenette", "geste_croqueta", "geste_rateautalonnade", "geste_feinterateau", "geste_rateauarrierecrochet", "geste_roulettecrochetsticks")
    val ROTATIONS = setOf("geste_passement", "geste_passementinv", "geste_roulette", "geste_elastico", "geste_elasticoinv", "geste_hocuspocus", "geste_tripleflipflap",
        "geste_elasticol2", "geste_pivotgauche", "geste_feintedepart", "geste_tourdumonde", "geste_tautourmonde")
    val AVEC_TOUCHE = setOf("geste_rateau", "geste_roulettetalon", "geste_arcencielintuitif", "geste_rateauroulette", "geste_roulette3temps", "geste_roulettefeintecrochet",
        "geste_feintetalonnade", "geste_pichenetterotation", "geste_toupie", "geste_talonnaderotation", "geste_flipflapair", "geste_flipflapairinv", "geste_stopgo",
        "geste_petitpont", "geste_petitspontsintuitifs")
    fun courbeDe(id: String): Curve = when (id) {
        in TENUS -> Curve.HYB_RAPPORT
        in ROTATIONS -> Curve.HYB_GESTE
        in AVEC_TOUCHE -> Curve.HYB_CONTRE_BRAQUAGE
        else -> Curve.HYPERBOLE
    }
    fun objectifDe(id: String): String = if (id in TENUS) "equilibre" else "reactif"
}

/**
 * NBA 2K26 (3.487) : toutes les techniques des fiches « Commandes » du jeu qui passent par un stick, hors tirs (TirInfiniPrecis).
 * Chaque famille a sa courbe créée (hybride) et sa forme : déplacement, course, placement, défense ; au stick droit, dribbles, triple menace, poste, défense.
 * Un préréglage nommé par technique, dans « Action de chaque stick » ; ses trois menus visent le préréglage lui-même (rien ne change pendant le geste).
 */
internal class Famille2K26(val objectif: String, val courbe: Curve, val forme: Int)

internal object Techniques2K26 {
    val FAMILLES = mapOf(
        "deplacement" to Famille2K26("equilibre", Curve.HYB_DRIBBLE, 1),
        "course" to Famille2K26("reactif", Curve.HYB_PREMIER_PAS, 2),
        "placement" to Famille2K26("precis", Curve.HYB_TOUCHER, 1),
        "defense" to Famille2K26("equilibre", Curve.HYB_DEPLACEMENT, 1),
        "defensevive" to Famille2K26("reactif", Curve.HYB_RUEE, 2),
        "dribble" to Famille2K26("reactif", Curve.HYB_GESTE, 0),
        "triple" to Famille2K26("equilibre", Curve.HYB_VISION, 0),
        "poste" to Famille2K26("equilibre", Curve.HYB_CAMERA, 0),
        "contre" to Famille2K26("reactif", Curve.HYB_CAMERA_VIVE, 0)
    )

    /** Stick gauche : (identifiant, nom, famille). */
    val GAUCHE = listOf(
        // Dribbles
        Triple("nba_deplacer", "Déplacer (avec le ballon)", "deplacement"),
        Triple("nba_sprint", "Sprint (R2)", "course"),
        Triple("nba_protectionrapide", "Protection rapide", "placement"),
        Triple("nba_repousser", "Repousser les défenseurs (L2 tenue)", "placement"),
        Triple("nba_petitspas", "Petits pas d'ajustement", "placement"),
        Triple("nba_eurostepdir", "Direction de l'Eurostep / du Hop Step", "deplacement"),
        // Passes
        Triple("nba_destinataire", "Contrôle total du destinataire de la passe", "placement"),
        Triple("nba_passeetva", "Passe et va", "course"),
        // Défense
        Triple("nba_defdeplacer", "Déplacer (en défense)", "defense"),
        Triple("nba_deplacementrapide", "Déplacement rapide", "defensevive"),
        Triple("nba_pressing", "Pressing sur le porteur de balle", "defense"),
        Triple("nba_changeradversaire", "Changer d'adversaire direct", "defense"),
        Triple("nba_enleverchaise", "Enlever la chaise au poste", "defensevive"),
        // Attaque au poste
        Triple("nba_entrerposte", "Entrer et sortir du poste", "placement"),
        Triple("nba_pivoter", "Pivoter au poste", "placement"),
        Triple("nba_sortirposte", "Sortir du poste (stick gauche à l'opposé)", "deplacement"),
        // Attaque sans ballon
        Triple("nba_demarquer", "Se démarquer", "course"),
        Triple("nba_feintecorps", "Feinte de corps sans ballon", "course"),
        Triple("nba_spinsansballon", "Spin sans ballon", "course"),
        Triple("nba_ecran", "Poser un écran", "placement"),
        Triple("nba_directionecran", "Ajuster la direction de l'écran", "placement"),
        Triple("nba_positionposte", "Positionnement au poste", "placement"),
        Triple("nba_pousseeposte", "Poussée au poste", "defense"),
        Triple("nba_transitionposte", "Transition au poste", "deplacement"),
        Triple("nba_lutteposte", "Lutte pour la position au poste", "placement"),
        // Défense loin du ballon
        Triple("nba_protegerrebond", "Protéger le rebond", "placement"),
        Triple("nba_rebond", "Rebond (placement)", "defense"),
        Triple("nba_empecherpasse", "Empêcher la passe", "defense"),
        Triple("nba_generengagement", "Gêner l'engagement", "defense"),
        Triple("nba_choc", "Choc", "defensevive"),
        Triple("nba_plonger", "Plonger sur le ballon perdu", "defensevive")
    )

    /** Stick droit (hors tirs) : (identifiant, nom, famille). */
    val DROIT = listOf(
        // Dribbles
        Triple("nba_sizeup", "Sizeup personnalisé", "dribble"),
        Triple("nba_inandout", "In-and-out", "dribble"),
        Triple("nba_hesitation", "Hésitation", "dribble"),
        Triple("nba_hesitationdeg", "Hésitation (dégagement)", "dribble"),
        Triple("nba_crossover", "Crossover", "dribble"),
        Triple("nba_combopenetration", "Combo en pénétration personnalisé", "dribble"),
        Triple("nba_combobreakdown", "Combo Breakdown", "dribble"),
        Triple("nba_crossjambes", "Crossover entre les jambes", "dribble"),
        Triple("nba_crossseparation", "Crossover de séparation", "dribble"),
        Triple("nba_dansledos", "Dribble dans le dos", "dribble"),
        Triple("nba_stepback", "Step Back (dribble)", "dribble"),
        Triple("nba_stepbackcross", "Step Back crossover", "dribble"),
        Triple("nba_renverse", "Dribble renversé", "dribble"),
        Triple("nba_semirenverse", "Dribble semi-renversé", "dribble"),
        // Triple menace
        Triple("nba_tmreaction", "Réaction Triple menace", "triple"),
        Triple("nba_tmjablateral", "Jab Step latéral Triple menace", "triple"),
        Triple("nba_tmgrandjab", "Grand jab en Triple menace", "triple"),
        Triple("nba_tmstepoverpartiel", "Step Over partiel Triple menace", "triple"),
        Triple("nba_tmstepovercomplet", "Step Over complet Triple menace", "triple"),
        Triple("nba_tmstepoverdos", "Step Over dos au panier Triple menace", "triple"),
        Triple("nba_tmfeinte", "Feinte de tir Triple menace", "triple"),
        Triple("nba_tmhesitationdeg", "Hésitation (dégagement) Triple menace", "triple"),
        Triple("nba_tmhesitation", "Hésitation Triple menace", "triple"),
        Triple("nba_tmstepback", "Step Back Triple menace", "triple"),
        Triple("nba_tmrenverse", "Dribble renversé Triple menace", "triple"),
        Triple("nba_tmspinout", "Crossover & Spin Out Triple menace", "triple"),
        // Attaque au poste
        Triple("nba_dropstep", "Drop Step", "poste"),
        Triple("nba_renverseposte", "Dribble renversé ou pénétration (poste)", "poste"),
        Triple("nba_retourner", "Se retourner au poste", "poste"),
        Triple("nba_feintepenetration", "Feinte de pénétration", "poste"),
        Triple("nba_feinterenverse", "Feinte de dribble renversé", "poste"),
        Triple("nba_stepaway", "Step-Away au poste", "poste"),
        Triple("nba_degagement", "Dégagement", "poste"),
        Triple("nba_arrieredos", "Mouvement arrière dos au panier", "poste"),
        Triple("nba_eviterinterception", "Éviter l'interception (L2 tenue, stick droit ↓)", "poste"),
        Triple("nba_renverseposte2", "Dribble renversé au poste", "poste"),
        // Défense
        Triple("nba_interception", "Interception avec le stick droit", "contre"),
        Triple("nba_contre", "Contre", "contre"),
        Triple("nba_brasenlair", "Bras en l'air", "contre"),
        Triple("nba_contester", "Contester le tir", "contre"),
        Triple("nba_contestationverticale", "Contestation verticale", "contre"),
        Triple("nba_contreincisif", "Contre incisif", "contre"),
        Triple("nba_passerbras", "Passer les bras", "contre"),
        Triple("nba_interceptionposte", "Interception sur passe au poste", "contre"),
        // Sans ballon
        Triple("nba_entredeux", "Entre-deux (stick droit dans une direction)", "contre")
    )

    fun reglesDe(id: String): List<String> = List(3) { "nba2k26:$id" }
}

internal fun reglagesTechniques2K26(): List<ReglageStick> =
    listOf(0 to Techniques2K26.GAUCHE, 1 to Techniques2K26.DROIT).flatMap { (side, liste) ->
        liste.map { (id, nom, fam) ->
            val f = Techniques2K26.FAMILLES.getValue(fam)
            ReglageStick("nba2k26", side, id, "Technique — $nom", f.objectif, regles = Techniques2K26.reglesDe(id), formes = listOf(f.courbe), explicite = true, forme = f.forme)
        }
    }

internal fun reglagesGestesFc24(): List<ReglageStick> = GestesFc24.GESTES.map { (id, nom) ->
    ReglageStick("fc24", 1, id, "Geste — $nom", GestesFc24.objectifDe(id), regles = GestesFc24.reglesDe(id), formes = listOf(GestesFc24.courbeDe(id)), explicite = true, forme = GestesFc24.FORME)
} + ActionsFc24.ACTIONS.map { a ->
    ReglageStick("fc24", 1, a.id, "Action — ${a.nom}", a.objectif, regles = List(3) { "fc24:${a.id}" }, formes = listOf(a.courbe), explicite = true, forme = TirsFc24.FORME)
}

/**
 * Actions du stick droit de FC 24 qui ne sont pas des gestes (3.504) : changement de joueur, verrouillage, courses directionnelles, une-deux dirigé.
 * Chacune a sa courbe hybride (précise pour viser un joueur, équilibrée pour orienter une course), de forme ronde. Elles servent aux packs Milieu et Défenseur.
 */
internal class ActionFc24(val id: String, val nom: String, val objectif: String, val courbe: Curve)
internal object ActionsFc24 {
    val ACTIONS = listOf(
        ActionFc24("act_changement", "Changement de joueur : orienter le stick droit vers le joueur", "precis", Curve.HYB_PASSE),
        ActionFc24("act_verrouillage", "Verrouillage joueur (L3 + R3), puis changement au stick droit", "precis", Curve.HYB_TRAJECTOIRE),
        ActionFc24("act_coursedir", "Courses directionnelles : L1 ou R1 + stick droit orienté", "equilibre", Curve.HYB_VISION),
        ActionFc24("act_unedeux", "Une-deux dirigé : passe + stick droit maintenu dans la direction", "equilibre", Curve.HYB_GARDE)
    )
}

/** Stick droit de FC 24 par pack (3.504, un seul pack depuis la 3.582) : ce qui change par rapport à GESTES_PAR_DECLENCHEUR. */
internal val GESTES_PAR_PACK_FC24: Map<String, Map<String, String>> get() = mapOf(PACK_FC24 to CHANGEMENTS_FC24)

/** Gestes du stick droit de FC 24 pour un pack : la liste de base, modifiée par le pack. */
internal fun gestesFc24Pack(pack: String?): List<Pair<String, String>> {
    val m = GESTES_PAR_PACK_FC24[pack].orEmpty()
    return GESTES_PAR_DECLENCHEUR.map { (k, g) -> k to (m[k] ?: g) }
}


/** Technique d'un jeu pour un élément de la manette (0 stick gauche, 1 stick droit, 2 L2, 3 R2) : base = objectif du stick ou action de la gâchette. */
internal class TechniqueJeu(val jeu: String, val element: Int, val id: String, val nom: String, val base: String)

/**
 * Techniques de pilotage, de combat et de déplacement par jeu (commandes PS5 par défaut, d'après les guides des jeux) : chacune est un préréglage
 * nommé dans la carte « Action » de son stick ou de sa gâchette. La manette ne sait pas quelle technique arrive : le préréglage règle la sensibilité
 * qui lui convient (précis, équilibré, vif ; ou l'action de la gâchette) et ses menus de changement automatique visent le préréglage lui-même.
 */
internal val TECHNIQUES_JEUX = listOf(
    // Ghost of Tsushima (PS5) : L1 parer, L2 viser, R2 tirer (maintenir R2 + Croix / Rond / Triangle / Carré = postures Pierre / Eau / Vent / Lune)
    TechniqueJeu("got", 0, "tq_deplacement", "Déplacement en combat (tourner autour des ennemis)", "equilibre"),
    TechniqueJeu("got", 0, "tq_esquive", "Esquive (Rond)", "reactif"),
    TechniqueJeu("got", 0, "tq_roulade", "Roulade (Rond maintenu)", "reactif"),
    TechniqueJeu("got", 0, "tq_sprint", "Course (L3)", "reactif"),
    TechniqueJeu("got", 0, "tq_furtif", "Infiltration accroupi, hautes herbes (R3)", "precis"),
    TechniqueJeu("got", 0, "tq_cheval", "Galop à cheval (L3)", "equilibre"),
    TechniqueJeu("got", 0, "tq_grappin", "Grappin et escalade", "precis"),
    TechniqueJeu("got", 1, "tq_pierre", "Posture de la Pierre (R2 + Croix) : contre les épéistes", "equilibre"),
    TechniqueJeu("got", 1, "tq_eau", "Posture de l'Eau (R2 + Rond) : contre les porteurs de bouclier", "reactif"),
    TechniqueJeu("got", 1, "tq_vent", "Posture du Vent (R2 + Triangle) : contre les lanciers", "reactif"),
    TechniqueJeu("got", 1, "tq_lune", "Posture de la Lune (R2 + Carré) : contre les brutes", "equilibre"),
    TechniqueJeu("got", 1, "tq_fantome", "Posture du Fantôme : enchaîner les éliminations", "reactif"),
    TechniqueJeu("got", 1, "tq_duel", "Duel et face-à-face", "precis"),
    TechniqueJeu("got", 1, "tq_arc", "Visée à l'arc court (L2)", "precis"),
    TechniqueJeu("got", 1, "tq_arclong", "Visée à l'arc long, tir à la tête (L2)", "precis"),
    TechniqueJeu("got", 1, "tq_camera", "Caméra en exploration", "equilibre"),
    // EA FC 24 (3.503) : gâchettes d'après les fiches « Aide touches » du jeu (L2 jockey / protection / gestes, R2 sprint)
    TechniqueJeu("fc24", 2, "tq_jockey", "Jockey, défense contenue (maintenir L2)", "visee"),
    TechniqueJeu("fc24", 2, "tq_protection", "Protection du ballon (maintenir L2)", "visee"),
    TechniqueJeu("fc24", 2, "tq_intuitif", "Passes, tirs et lobs intuitifs (L2 + Croix, Rond, Carré, Triangle)", "tir"),
    TechniqueJeu("fc24", 2, "tq_gestesl2", "Gestes et jongles avec L2 (maintenir L2 + stick droit)", "sprint"),
    TechniqueJeu("fc24", 2, "tq_annuler", "Annuler l'avantage (L2 + R2)", "tir"),
    TechniqueJeu("fc24", 3, "tq_sprint", "Sprint (maintenir R2)", "accel"),
    TechniqueJeu("fc24", 3, "tq_sprintdose", "Sprint dosé, conduite rapide (R2 à mi-course)", "accelfin"),
    TechniqueJeu("fc24", 3, "tq_explosif", "Sprint explosif (écraser R2)", "accelmax"),
    TechniqueJeu("fc24", 3, "tq_dribblesprint", "Dribble au sprint, gestes en course (R2 + stick droit)", "sprint"),
    TechniqueJeu("fc24", 3, "tq_feintepasse", "Feinte de passe à l'arrêt (maintenir R2 + Carré ou Rond, puis Croix)", "tir"),
    TechniqueJeu("got", 2, "tq_viser", "Viser à l'arc / arme à distance (maintenir L2)", "visee"),
    TechniqueJeu("got", 2, "tq_selection", "Choisir l'arme à distance ou les flèches (L2 maintenu)", "visee"),
    TechniqueJeu("got", 3, "tq_tirer", "Tirer la flèche (R2 pendant la visée)", "tir"),
    TechniqueJeu("got", 3, "tq_posture", "Changer de posture (maintenir R2 + touche)", "visee"),
    TechniqueJeu("got", 3, "tq_interagir", "Interagir / monter à cheval (R2)", "tir"),
    // Dragon Age: The Veilguard, classe Voleur
    TechniqueJeu("dav", 0, "tq_esquiveparfaite", "Esquive parfaite (Rond au dernier moment)", "reactif"),
    TechniqueJeu("dav", 0, "tq_pasvoile", "Saut de Voile / déplacement éclair (Sauteur de Voile)", "reactif"),
    TechniqueJeu("dav", 1, "tq_duel", "Duel aux dagues : suivre la cible pendant les enchaînements", "reactif"),
    TechniqueJeu("dav", 1, "tq_arcvoleur", "Arc du voleur : tir chargé (pendant R2 maintenu)", "precis"),
    TechniqueJeu("dav", 3, "tq_tircharge", "Attaque lourde à distance chargée (maintenir puis relâcher R2)", "tir"),
    // Kingdom Come: Deliverance 2 (PS5) : L2 parer / bander l'arc, R2 attaquer / décocher, stick droit = caméra et direction d'attaque, R3 accroupi / verrouillage
    TechniqueJeu("kcd2", 0, "tq_deplacement", "Déplacement en combat (garder la distance)", "equilibre"),
    TechniqueJeu("kcd2", 0, "tq_esquive", "Esquive / pas de côté (stick gauche + Rond)", "reactif"),
    TechniqueJeu("kcd2", 0, "tq_sprint", "Sprint (L3)", "reactif"),
    TechniqueJeu("kcd2", 0, "tq_furtif", "Déplacement furtif accroupi (R3)", "precis"),
    TechniqueJeu("kcd2", 0, "tq_cheval", "Monter à cheval (Pebbles)", "equilibre"),
    TechniqueJeu("kcd2", 0, "tq_crochetage", "Crochetage et pickpocket (mini-jeux)", "precis"),
    TechniqueJeu("kcd2", 1, "tq_direction", "Direction d'attaque (stick droit vers la zone voulue)", "reactif"),
    TechniqueJeu("kcd2", 1, "tq_feinte", "Feinte / changer de direction d'attaque", "reactif"),
    TechniqueJeu("kcd2", 1, "tq_estoc", "Estoc (attaque d'estoc au centre)", "precis"),
    // Étoile de combat : les quatre attaques en diagonale (3.439, coup rapide en diagonale au stick droit)
    TechniqueJeu("kcd2", 1, "tq_hautegauche", "Attaque haute gauche (stick droit ↖)", "reactif"),
    TechniqueJeu("kcd2", 1, "tq_hautedroite", "Attaque haute droite (stick droit ↗)", "reactif"),
    TechniqueJeu("kcd2", 1, "tq_bassegauche", "Attaque basse gauche (stick droit ↙)", "reactif"),
    TechniqueJeu("kcd2", 1, "tq_bassedroite", "Attaque basse droite (stick droit ↘)", "reactif"),
    TechniqueJeu("kcd2", 1, "tq_camera", "Caméra hors combat", "equilibre"),
    TechniqueJeu("kcd2", 1, "tq_arc", "Visée à l'arc sans réticule (L2 maintenu)", "precis"),
    TechniqueJeu("kcd2", 1, "tq_arbalete", "Visée à l'arbalète", "precis"),
    TechniqueJeu("kcd2", 2, "tq_parade", "Parer / bloquer (maintenir L2)", "visee"),
    TechniqueJeu("kcd2", 2, "tq_paradeparfaite", "Parade parfaite / riposte (L2 au bon moment)", "tir"),
    TechniqueJeu("kcd2", 2, "tq_bander", "Bander l'arc (maintenir L2)", "visee"),
    TechniqueJeu("kcd2", 3, "tq_attaque", "Attaquer (R2)", "tir"),
    TechniqueJeu("kcd2", 3, "tq_combo", "Combo / attaque maîtresse", "accelmax"),
    TechniqueJeu("kcd2", 3, "tq_decocher", "Décocher la flèche (R2 pendant L2)", "tir"),
    TechniqueJeu("f1", 0, "tq_epingle", "Virage lent / épingle : braquage précis et ample", "precis"),
    TechniqueJeu("f1", 0, "tq_rapide", "Virage rapide : petits gestes fins à haute vitesse", "precis"),
    TechniqueJeu("f1", 0, "tq_chicane", "Chicane : changement de direction vif gauche-droite", "reactif"),
    TechniqueJeu("f1", 0, "tq_trail", "Freinage dégressif en courbe (trail braking) : braquage progressif", "precis"),
    TechniqueJeu("f1", 0, "tq_contre", "Contre-braquage : rattraper une glisse", "reactif"),
    TechniqueJeu("f1", 0, "tq_droite", "Ligne droite / DRS : volant stable", "equilibre"),
    TechniqueJeu("f1", 0, "tq_vibreurs", "Attaque des vibreurs : trajectoire serrée", "equilibre"),
    TechniqueJeu("f1", 0, "tq_depasse", "Dépassement / défense de position : écart rapide", "reactif"),
    TechniqueJeu("f1", 0, "tq_depart", "Départ et sortie des stands", "equilibre"),
    TechniqueJeu("f1", 0, "tq_pluie", "Piste mouillée : direction douce", "precis"),
    TechniqueJeu("f1", 1, "tq_rapport_haut", "Monter un rapport (stick droit ↑, si « monter » y est assigné dans le jeu)", "reactif"),
    TechniqueJeu("f1", 1, "tq_rapport_bas", "Rétrograder (stick droit ↓, si « descendre » y est assigné dans le jeu)", "reactif"),
    TechniqueJeu("f1", 1, "tq_regard", "Regarder autour (caméra libre)", "equilibre"),
    TechniqueJeu("f1", 2, "tq_frein_fort", "Freinage fort en ligne droite", "frein"),
    TechniqueJeu("f1", 2, "tq_frein_degressif", "Freinage dégressif en courbe (trail braking)", "freinfin"),
    TechniqueJeu("f1", 2, "tq_frein_pluie", "Freinage sous la pluie", "freinfin"),
    TechniqueJeu("f1", 3, "tq_accel_sortie", "Sortie de virage : accélération progressive", "accelfin"),
    TechniqueJeu("f1", 3, "tq_accel_pleine", "Pleine accélération en ligne droite", "accelmax"),
    TechniqueJeu("f1", 3, "tq_accel_depart", "Départ : éviter le patinage", "accelfin"),
    TechniqueJeu("f1", 3, "tq_accel_pluie", "Accélération sous la pluie", "accelfin"),
    TechniqueJeu("swo", 2, "tq_viser", "Viser (maintenir L2)", "visee"),
    TechniqueJeu("swo", 2, "tq_freinspeeder", "Freiner le speeder (L2)", "frein"),
    TechniqueJeu("swo", 3, "tq_tirer", "Tirer au blaster (R2)", "tir"),
    TechniqueJeu("swo", 3, "tq_accelspeeder", "Accélérer le speeder (R2)", "accel"),
    TechniqueJeu("horizon", 2, "tq_arc", "Viser à l'arc (maintenir L2)", "visee"),
    TechniqueJeu("horizon", 3, "tq_tir", "Tirer / décocher (R2)", "tir"),
    TechniqueJeu("horizon", 3, "tq_lourde", "Attaque lourde de mêlée (R2)", "tir"),
    TechniqueJeu("w3", 0, "tq_esquive", "Esquive (Rond + direction du stick gauche)", "reactif"),
    TechniqueJeu("w3", 0, "tq_roulade", "Roulade (Croix + direction du stick gauche)", "reactif"),
    TechniqueJeu("w3", 0, "tq_sprint", "Sprint (maintenir Croix)", "equilibre"),
    TechniqueJeu("w3", 0, "tq_tourner", "Tourner autour de l'ennemi en combat", "equilibre"),
    TechniqueJeu("w3", 0, "tq_escalade", "Saut, escalade et corniches (Rond)", "precis"),
    TechniqueJeu("w3", 0, "tq_ablette", "Galop d'Ablette", "equilibre"),
    TechniqueJeu("w3", 0, "tq_nage", "Nage (maintenir Croix pour nager vite)", "equilibre"),
    TechniqueJeu("w3", 1, "tq_camcombat", "Caméra de combat : suivre la cible", "reactif"),
    TechniqueJeu("w3", 1, "tq_cible", "Verrouiller / changer de cible (R3)", "equilibre"),
    TechniqueJeu("w3", 1, "tq_arbalete", "Visée à l'arbalète", "precis"),
    TechniqueJeu("w3", 1, "tq_sens", "Sens de sorceleur : regarder les indices", "precis"),
    TechniqueJeu("w3", 1, "tq_camcheval", "Caméra à cheval", "equilibre"),
    TechniqueJeu("w3", 2, "tq_parade", "Parade (maintenir L2)", "visee"),
    TechniqueJeu("w3", 2, "tq_contre", "Contre-attaque (L2 au bon moment)", "tir"),
    TechniqueJeu("w3", 2, "tq_sens", "Sens de sorceleur (maintenir L2 hors combat)", "visee"),
    TechniqueJeu("w3", 3, "tq_signe", "Lancer un signe (R2)", "tir"),
    TechniqueJeu("w3", 3, "tq_signealt", "Signe en mode alternatif (maintenir R2)", "visee"),
    TechniqueJeu("cp2077", 0, "tq_sprint", "Sprint (L3)", "reactif"),
    TechniqueJeu("cp2077", 0, "tq_glissade", "Glissade (Rond pendant le sprint)", "reactif"),
    TechniqueJeu("cp2077", 0, "tq_dash", "Esquive / dash (Rond 2 fois + direction)", "reactif"),
    TechniqueJeu("cp2077", 0, "tq_furtif", "Accroupi, déplacement furtif", "precis"),
    TechniqueJeu("cp2077", 0, "tq_voiture", "Conduite en voiture : direction", "equilibre"),
    TechniqueJeu("cp2077", 0, "tq_moto", "Conduite à moto : direction fine", "precis"),
    TechniqueJeu("cp2077", 1, "tq_pistolet", "Visée au pistolet / fusil", "precis"),
    TechniqueJeu("cp2077", 1, "tq_sniper", "Visée au fusil de précision", "precis"),
    TechniqueJeu("cp2077", 1, "tq_melee", "Combat au corps à corps : caméra vive", "reactif"),
    TechniqueJeu("cp2077", 1, "tq_scan", "Scan et piratage rapide (L1)", "precis"),
    TechniqueJeu("cp2077", 1, "tq_camconduite", "Caméra en conduite", "equilibre"),
    TechniqueJeu("cp2077", 2, "tq_viser", "Viser (maintenir L2)", "visee"),
    TechniqueJeu("cp2077", 2, "tq_bloquer", "Bloquer au corps à corps (maintenir L2)", "visee"),
    TechniqueJeu("cp2077", 2, "tq_frein", "Freiner / marche arrière (conduite)", "frein"),
    TechniqueJeu("cp2077", 3, "tq_tirer", "Tirer (R2)", "tir"),
    TechniqueJeu("cp2077", 3, "tq_forte", "Attaque forte au corps à corps (maintenir R2)", "tir"),
    TechniqueJeu("cp2077", 3, "tq_accel", "Accélérer (conduite)", "accel"),
    TechniqueJeu("dav", 0, "tq_esquive", "Esquive / roulade (Rond + direction)", "reactif"),
    TechniqueJeu("dav", 0, "tq_sprint", "Sprint (maintenir L3)", "equilibre"),
    TechniqueJeu("dav", 0, "tq_combat", "Déplacement en combat autour des ennemis", "equilibre"),
    TechniqueJeu("dav", 0, "tq_saut", "Saut, escalade et passages étroits (Croix)", "precis"),
    TechniqueJeu("dav", 1, "tq_camera", "Caméra et verrouillage (R3)", "equilibre"),
    TechniqueJeu("dav", 1, "tq_cible", "Changer de cible (stick droit ← ou →)", "reactif"),
    TechniqueJeu("dav", 1, "tq_esquivesd", "Passer à la cible suivante (coup rapide au stick droit : bord à 100 % plus tôt)", "reactif"),
    // 3.468 : techniques du coup rapide en 8 directions au stick droit (↑ ↓ ← → ↖ ↗ ↙ ↘)
    TechniqueJeu("cp2077", 1, "tq_dirtete", "Visée tête (coup rapide ↑)", "precis"),
    TechniqueJeu("cp2077", 1, "tq_dirretour", "Retournement vers l'ennemi derrière (coup rapide ↓)", "reactif"),
    TechniqueJeu("cp2077", 1, "tq_dirhautg", "Cible en hauteur à gauche (coup rapide ↖)", "precis"),
    TechniqueJeu("cp2077", 1, "tq_dirhautd", "Cible en hauteur à droite (coup rapide ↗)", "precis"),
    TechniqueJeu("cp2077", 1, "tq_dirreplig", "Repli à couvert à gauche (coup rapide ↙)", "reactif"),
    TechniqueJeu("cp2077", 1, "tq_dirreplid", "Repli à couvert à droite (coup rapide ↘)", "equilibre"),
    TechniqueJeu("swo", 1, "tq_dirtete", "Visée tête (coup rapide ↑)", "precis"),
    TechniqueJeu("swo", 1, "tq_dirretour", "Retournement vers l'ennemi derrière (coup rapide ↓)", "reactif"),
    TechniqueJeu("swo", 1, "tq_dirhautg", "Cible en hauteur à gauche (coup rapide ↖)", "precis"),
    TechniqueJeu("swo", 1, "tq_dirhautd", "Cible en hauteur à droite (coup rapide ↗)", "precis"),
    TechniqueJeu("swo", 1, "tq_dirreplig", "Repli à couvert à gauche (coup rapide ↙)", "reactif"),
    TechniqueJeu("swo", 1, "tq_dirreplid", "Repli à couvert à droite (coup rapide ↘)", "equilibre"),
    TechniqueJeu("horizon", 1, "tq_dirtete", "Visée tête (coup rapide ↑)", "precis"),
    TechniqueJeu("horizon", 1, "tq_dirretour", "Retournement vers l'ennemi derrière (coup rapide ↓)", "reactif"),
    TechniqueJeu("horizon", 1, "tq_dirhautg", "Cible en hauteur à gauche (coup rapide ↖)", "precis"),
    TechniqueJeu("horizon", 1, "tq_dirhautd", "Cible en hauteur à droite (coup rapide ↗)", "precis"),
    TechniqueJeu("horizon", 1, "tq_dirreplig", "Repli à couvert à gauche (coup rapide ↙)", "reactif"),
    TechniqueJeu("horizon", 1, "tq_dirreplid", "Repli à couvert à droite (coup rapide ↘)", "equilibre"),
    TechniqueJeu("w3", 1, "tq_dirdevant", "Cible devant (coup rapide ↑)", "precis"),
    TechniqueJeu("w3", 1, "tq_dirretour", "Retournement vers l'ennemi derrière (coup rapide ↓)", "reactif"),
    TechniqueJeu("w3", 1, "tq_dircibleg", "Cible à gauche (coup rapide ←)", "equilibre"),
    TechniqueJeu("w3", 1, "tq_dircibled", "Cible à droite (coup rapide →)", "equilibre"),
    TechniqueJeu("w3", 1, "tq_dirhautg", "Ennemi en hauteur à gauche (coup rapide ↖)", "precis"),
    TechniqueJeu("w3", 1, "tq_dirhautd", "Ennemi en hauteur à droite (coup rapide ↗)", "precis"),
    TechniqueJeu("w3", 1, "tq_dirflancg", "Ennemi sur le flanc gauche (coup rapide ↙)", "reactif"),
    TechniqueJeu("w3", 1, "tq_dirflancd", "Ennemi sur le flanc droit (coup rapide ↘)", "equilibre"),
    TechniqueJeu("got", 1, "tq_dirdevant", "Cible devant (coup rapide ↑)", "precis"),
    TechniqueJeu("got", 1, "tq_dirretour", "Retournement vers l'ennemi derrière (coup rapide ↓)", "reactif"),
    TechniqueJeu("got", 1, "tq_dircibleg", "Cible à gauche (coup rapide ←)", "equilibre"),
    TechniqueJeu("got", 1, "tq_dircibled", "Cible à droite (coup rapide →)", "equilibre"),
    TechniqueJeu("got", 1, "tq_dirhautg", "Ennemi en hauteur à gauche (coup rapide ↖)", "precis"),
    TechniqueJeu("got", 1, "tq_dirhautd", "Ennemi en hauteur à droite (coup rapide ↗)", "precis"),
    TechniqueJeu("got", 1, "tq_dirflancg", "Ennemi sur le flanc gauche (coup rapide ↙)", "reactif"),
    TechniqueJeu("got", 1, "tq_dirflancd", "Ennemi sur le flanc droit (coup rapide ↘)", "equilibre"),
    TechniqueJeu("dav", 1, "tq_dirhautg", "Ennemi en hauteur à gauche (coup rapide ↖)", "precis"),
    TechniqueJeu("dav", 1, "tq_dirhautd", "Ennemi en hauteur à droite (coup rapide ↗)", "precis"),
    TechniqueJeu("dav", 1, "tq_dirflancg", "Ennemi sur le flanc gauche (coup rapide ↙)", "reactif"),
    TechniqueJeu("dav", 1, "tq_dirflancd", "Ennemi sur le flanc droit (coup rapide ↘)", "equilibre"),
    // Visée stabilisée (3.456) : L2 tenue et stick droit immobile, réglage ultra-fin pour l'ajustement final
    TechniqueJeu("cp2077", 1, "tq_stabilisee", "Visée stabilisée (ajustement final, ultra-fin)", "precis"),
    TechniqueJeu("swo", 1, "tq_stabilisee", "Visée stabilisée (ajustement final, ultra-fin)", "precis"),
    TechniqueJeu("horizon", 1, "tq_stabilisee", "Visée stabilisée (ajustement final, ultra-fin)", "precis"),
    TechniqueJeu("kcd2", 1, "tq_stabilisee", "Visée stabilisée à l'arc (ajustement final, ultra-fin)", "precis"),
    TechniqueJeu("got", 1, "tq_stabilisee", "Visée stabilisée à l'arc (ajustement final, ultra-fin)", "precis"),
    TechniqueJeu("dav", 1, "tq_visee", "Visée à distance (pendant R2 maintenu)", "precis"),
    TechniqueJeu("dav", 2, "tq_competences", "Roue de capacités au moindre appui (L2)", "accelmax"),
    TechniqueJeu("dav", 3, "tq_visertirer", "Attaque lourde chargée (maintenir R2)", "tir"),
    TechniqueJeu("dav", 3, "tq_hanche", "Attaque lourde éclair (R2 au moindre appui)", "accelmax"),
    TechniqueJeu("swo", 0, "tq_sprint", "Course / sprint (L3)", "equilibre"),
    TechniqueJeu("swo", 0, "tq_furtif", "Couverture et déplacement furtif", "precis"),
    TechniqueJeu("swo", 0, "tq_roulade", "Roulade de combat", "reactif"),
    TechniqueJeu("swo", 0, "tq_speeder", "Pilotage du speeder (L1 / R1 pour esquiver)", "equilibre"),
    TechniqueJeu("swo", 0, "tq_escalade", "Escalade et grappin", "precis"),
    TechniqueJeu("swo", 1, "tq_blaster", "Visée au blaster (maintenir L2)", "precis"),
    TechniqueJeu("swo", 1, "tq_hanche", "Tir à la hanche (R2 sans viser)", "equilibre"),
    TechniqueJeu("swo", 1, "tq_adrenaline", "Montée d'adrénaline (L3 + R3) : marquer les cibles", "precis"),
    TechniqueJeu("swo", 1, "tq_camspeeder", "Caméra du speeder", "equilibre"),
    TechniqueJeu("swo", 1, "tq_vaisseau", "Vaisseau : visée en combat spatial", "reactif"),
    TechniqueJeu("horizon", 0, "tq_sprint", "Sprint (L3)", "reactif"),
    TechniqueJeu("horizon", 0, "tq_esquive", "Esquive / roulade (Rond)", "reactif"),
    TechniqueJeu("horizon", 0, "tq_herbes", "Discrétion dans les hautes herbes", "precis"),
    TechniqueJeu("horizon", 0, "tq_escalade", "Escalade et grappin (Croix)", "precis"),
    TechniqueJeu("horizon", 0, "tq_monture", "Monture", "equilibre"),
    TechniqueJeu("horizon", 0, "tq_planeur", "Planeur (Ailebouclier)", "equilibre"),
    TechniqueJeu("horizon", 1, "tq_arc", "Visée à l'arc (maintenir L2)", "precis"),
    TechniqueJeu("horizon", 1, "tq_concentration", "Concentration (R3, ralenti pendant la visée)", "precis"),
    TechniqueJeu("horizon", 1, "tq_focus", "Focus : cibler les parties des machines", "precis"),
    TechniqueJeu("horizon", 1, "tq_melee", "Caméra en combat de mêlée", "reactif"),
    TechniqueJeu("horizon", 1, "tq_outils", "Visée lance-pièges, lance-corde et outils", "precis"),
    // 3.484 : Veilguard, L2 = roue de capacités ; tant qu'elle est tenue, le stick droit choisit la capacité, net et rapide
    TechniqueJeu("dav", 1, "tq_roue", "Roue de capacités : choix net au stick droit (L2 tenue)", "reactif"),
    TechniqueJeu("wolong", 0, "tq_deplacement", "Déplacement en combat, autour de l'ennemi", "equilibre"),
    TechniqueJeu("wolong", 0, "tq_sprint", "Course (L3)", "reactif"),
    TechniqueJeu("wolong", 0, "tq_furtif", "Approche discrète et marche en visant (L2)", "precis"),
    TechniqueJeu("wolong", 0, "tq_saut", "Saut et passages étroits (Croix)", "precis"),
    TechniqueJeu("wolong", 1, "tq_combat", "Caméra en combat (parade au Rond, attaques)", "reactif"),
    TechniqueJeu("wolong", 1, "tq_camera", "Caméra d'exploration", "equilibre"),
    TechniqueJeu("wolong", 1, "tq_ciblesd", "Passer à la cible suivante (R3, puis coup rapide au stick droit)", "reactif"),
    TechniqueJeu("wolong", 1, "tq_arc", "Visée à distance (maintenir L2)", "precis"),
    TechniqueJeu("wolong", 1, "tq_zoom", "Visée de loin (R3 pendant L2)", "precis"),
    TechniqueJeu("wolong", 1, "tq_stabilisee", "Visée stabilisée (ajustement final, ultra-fin)", "precis"),
    TechniqueJeu("wolong", 2, "tq_viser", "Viser avec l'arme à distance (maintenir L2)", "visee"),
    TechniqueJeu("wolong", 2, "tq_visevive", "Viser vite, tir rapide (L2)", "tir"),
    TechniqueJeu("wolong", 3, "tq_sorts", "Lancer un sort (maintenir R2, puis un des quatre boutons)", "tir"),
    TechniqueJeu("wolong", 3, "tq_tirer", "Tirer (R2 pendant la visée)", "tir"),
    TechniqueJeu("wolong", 3, "tq_sortsvite", "Sorts au moindre appui (R2)", "accelmax"),
    TechniqueJeu("banishers", 0, "tq_deplacement", "Déplacement en combat, autour des spectres", "equilibre"),
    TechniqueJeu("banishers", 0, "tq_sprint", "Course (L3)", "reactif"),
    TechniqueJeu("banishers", 0, "tq_furtif", "Marcher en visant au fusil (L2)", "precis"),
    TechniqueJeu("banishers", 0, "tq_escalade", "Escalade et passages étroits (Croix)", "precis"),
    TechniqueJeu("banishers", 1, "tq_combat", "Caméra en combat (Red et Antea)", "reactif"),
    TechniqueJeu("banishers", 1, "tq_camera", "Caméra d'exploration", "equilibre"),
    TechniqueJeu("banishers", 1, "tq_ciblesd", "Passer à la cible suivante (R3, puis coup rapide au stick droit)", "reactif"),
    TechniqueJeu("banishers", 1, "tq_fusil", "Visée au fusil (maintenir L2)", "precis"),
    TechniqueJeu("banishers", 1, "tq_enquete", "Chercher les indices d'une affaire", "precis"),
    TechniqueJeu("banishers", 1, "tq_stabilisee", "Visée des points faibles (ajustement final, ultra-fin)", "precis"),
    TechniqueJeu("banishers", 2, "tq_viser", "Viser au fusil (maintenir L2)", "visee"),
    TechniqueJeu("banishers", 2, "tq_piege", "Piège d'Antea (L2 avec Antea)", "tir"),
    TechniqueJeu("banishers", 3, "tq_lourde", "Attaque lourde (R2)", "tir"),
    TechniqueJeu("banishers", 3, "tq_lourdechargee", "Attaque lourde chargée (maintenir R2)", "visee"),
    TechniqueJeu("banishers", 3, "tq_tirer", "Tirer au fusil (R2 pendant la visée)", "tir"),
    TechniqueJeu("banishers", 3, "tq_explosion", "Explosion d'Antea (R2 avec Antea)", "accelmax")
)

/** Techniques de visée très fine : la courbe la plus douce de l'appli (quartique). */
private val TECHNIQUES_ULTRA_FINES = setOf("tq_stabilisee", "tq_sniper", "tq_arc", "tq_concentration", "tq_arbalete", "tq_blaster", "tq_epingle", "tq_crochetage", "tq_arcvoleur", "tq_arclong")

/** Nouvelles courbes de l'appli par objectif : précis = caténaire (quartique pour la visée très fine), équilibré = smootherstep, vif = hyperbole. */
internal fun formesTechniqueStick(t: TechniqueJeu): List<Curve> =
    COURBES_UNIQUES[Triple(t.jeu, t.element, t.id)]?.let { listOf(it) } ?: formesTechniqueStickFamille(t)

/** Courbe de la famille de la technique (avant 3.461 : plusieurs techniques d'un même stick pouvaient avoir la même). */
internal fun formesTechniqueStickFamille(t: TechniqueJeu): List<Curve> = when {
    t.id in TECHNIQUES_ULTRA_FINES -> listOf(Curve.QUARTIQUE)
    else -> courbeParFamille(t)?.let { listOf(it) } ?: when (t.base) {
        "precis" -> listOf(Curve.CATENAIRE)
        "reactif" -> listOf(Curve.HYPERBOLE)
        else -> listOf(Curve.SMOOTHERSTEP)
    }
}

/**
 * Courbe propre à la famille de la technique (3.457), toujours dans la classe de son objectif :
 * vif — esquives instantanées (Xbox instant), feintes, duels et cibles (Gauss cumulée, vif mais contrôlé au départ), directions d'attaque (racine cubique) ;
 * équilibré — caméras (coda, arrivée douce), déplacements montés et conduite (logistique) ;
 * précis — visées (Enhanced+), furtivité, sauts et escalade (Xbox delayed, sans faux départ).
 */
internal fun courbeParFamille(t: TechniqueJeu): Curve? {
    val id = t.id.removePrefix("tq_")
    fun a(vararg mots: String) = mots.any { id.contains(it) }
    return when (t.base) {
        "reactif" -> when {
            a("esquive", "roulade", "dash", "pasvoile") -> Curve.XBOX_INSTANT
            a("feinte", "duel", "cible", "melee", "contre") -> Curve.GAUSS_CUMULEE
            a("direction", "hautegauche", "hautedroite", "bassegauche", "bassedroite") -> Curve.RACINE_CUBIQUE
            else -> null
        }
        "equilibre" -> when {
            a("cam") -> Curve.CODA
            a("sprint", "speeder", "voiture", "moto", "monture", "ablette", "galop") -> Curve.LOGISTIQUE
            else -> null
        }
        "precis" -> when {
            a("pistolet", "viser", "visee") -> Curve.ENHANCED_PLUS
            a("furtif", "saut", "escalade", "herbes") -> Curve.XBOX_DELAYED
            else -> null
        }
        else -> null
    }
}

/** Nouvelles courbes par action de gâchette : tir = hyperbole, visée = Gauss cumulée, frein = logistique, accélération progressive = smootherstep, pleine = racine cubique. */
internal fun formesTechniqueGachette(action: String): List<Curve> = when (action) {
    "tir" -> listOf(Curve.HYPERBOLE)
    "visee" -> listOf(Curve.GAUSS_CUMULEE)
    "frein", "freinfin" -> listOf(Curve.LOGISTIQUE)
    "accelmax" -> listOf(Curve.RACINE_CUBIQUE)
    else -> listOf(Curve.SMOOTHERSTEP)
}

internal fun reglagesSticksTechniques(): List<ReglageStick> = TECHNIQUES_JEUX.filter { it.element < 2 }.map { t ->
    ReglageStick(t.jeu, t.element, t.id, "Technique — ${t.nom}", t.base, regles = List(3) { "${t.jeu}:${t.id}" }, formes = formesTechniqueStick(t), explicite = true)
}

internal fun reglagesGachettesTechniques(): List<ReglageGachette> = TECHNIQUES_JEUX.filter { it.element >= 2 }.map { t ->
    val soi = "${t.jeu}:${t.id}"
    val course = profilGachette(t.jeu, t.element - 2, t.base)?.course ?: 100
    ReglageGachette(t.jeu, t.element - 2, t.id, "Technique — ${t.nom}", t.base, null, ProfilGachette(course, COURBES_UNIQUES[Triple(t.jeu, t.element, t.id)]?.let { listOf(it) } ?: formesTechniqueGachette(t.base)), true, soi, soi, soi)
}


/** Changements automatiques remplis à la sélection du jeu avec ses techniques (stick) : L2 tenue, L2 lâchée, R2 tenue, R2 lâchée, L2 + R2, autre stick poussé, autre stick relâché, ce stick à fond, deux sticks. */
internal val TECHNIQUES_AUTO_STICK: Map<Pair<String, Int>, List<String>> = mapOf(
    ("f1" to 0) to "trail rapide rapide rapide depart droite rapide epingle rapide".split(" "),
    ("f1" to 1) to "regard regard rapport_haut rapport_bas regard regard regard rapport_haut regard".split(" "),
    ("w3" to 0) to "tourner tourner esquive tourner roulade tourner tourner sprint esquive".split(" "),
    ("w3" to 1) to "cible camcombat arbalete camcombat sens camcombat camcombat cible camcombat".split(" "),
    ("cp2077" to 0) to "furtif sprint dash sprint glissade sprint sprint glissade dash".split(" "),
    ("kcd2" to 0) to "deplacement deplacement deplacement deplacement esquive deplacement deplacement sprint esquive".split(" "),
    ("kcd2" to 1) to "arc direction direction direction estoc direction camera feinte direction".split(" "),
    ("got" to 0) to "furtif deplacement deplacement deplacement esquive deplacement deplacement sprint roulade".split(" "),
    ("got" to 1) to "arc pierre eau pierre arclong vent duel lune fantome".split(" "),
    ("cp2077" to 1) to "pistolet melee pistolet melee sniper melee scan melee pistolet".split(" "),
    ("dav" to 0) to "combat combat combat combat esquive combat combat sprint esquive".split(" "),
    ("dav" to 1) to "roue camera visee camera visee camera camera cible cible".split(" "),
    ("swo" to 0) to "furtif sprint furtif sprint roulade sprint sprint sprint roulade".split(" "),
    ("swo" to 1) to "blaster hanche hanche hanche adrenaline hanche blaster hanche hanche".split(" "),
    ("horizon" to 0) to "herbes sprint esquive sprint esquive sprint sprint sprint esquive".split(" "),
    ("horizon" to 1) to "arc melee melee melee concentration melee focus melee arc".split(" "),
    ("wolong" to 0) to "furtif deplacement deplacement deplacement furtif deplacement deplacement sprint deplacement".split(" "),
    ("wolong" to 1) to "arc combat combat combat arc combat combat ciblesd combat".split(" "),
    ("banishers" to 0) to "furtif deplacement deplacement deplacement furtif deplacement deplacement sprint deplacement".split(" "),
    ("banishers" to 1) to "fusil combat combat combat fusil combat combat ciblesd combat".split(" ")
)

/** Idem pour une gâchette : autre gâchette tenue, autre lâchée, stick gauche poussé, relâché, stick droit poussé, relâché, stick gauche à fond, stick droit à fond, deux sticks. */
internal val TECHNIQUES_AUTO_GACHETTE: Map<Pair<String, Int>, List<String>> = mapOf(
    // FC 24 (3.503) : L2 = jockey de base, protection en dribble, gestes quand le stick droit est poussé ; R2 = sprint, dosé pendant les gestes, explosif stick à fond
    ("fc24" to 0) to "annuler jockey protection jockey gestesl2 jockey protection gestesl2 gestesl2".split(" "),
    ("fc24" to 1) to "sprintdose sprint sprint feintepasse dribblesprint sprint explosif dribblesprint dribblesprint".split(" "),
    ("f1" to 0) to "frein_degressif frein_degressif frein_degressif frein_fort frein_degressif frein_degressif frein_degressif frein_degressif frein_degressif".split(" "),
    ("f1" to 1) to "accel_sortie accel_sortie accel_sortie accel_pleine accel_sortie accel_sortie accel_sortie accel_sortie accel_sortie".split(" "),
    ("swo" to 0) to "viser viser viser viser viser viser freinspeeder viser viser".split(" "),
    ("swo" to 1) to "tirer tirer tirer tirer tirer tirer accelspeeder tirer tirer".split(" "),
    ("horizon" to 0) to "arc arc arc arc arc arc arc arc arc".split(" "),
    ("horizon" to 1) to "tir tir lourde tir tir tir lourde tir tir".split(" "),
    ("w3" to 0) to "parade parade parade parade contre parade contre contre parade".split(" "),
    ("w3" to 1) to "signealt signe signe signe signe signe signe signealt signealt".split(" "),
    ("cp2077" to 0) to "viser viser bloquer viser viser viser frein viser bloquer".split(" "),
    ("kcd2" to 0) to "bander parade paradeparfaite parade paradeparfaite parade paradeparfaite paradeparfaite parade".split(" "),
    ("kcd2" to 1) to "decocher attaque attaque attaque attaque attaque combo combo combo".split(" "),
    ("got" to 0) to "viser viser viser viser viser viser selection viser viser".split(" "),
    ("got" to 1) to "tirer posture posture posture posture posture interagir posture posture".split(" "),
    ("cp2077" to 1) to "tirer tirer forte tirer tirer tirer accel tirer forte".split(" "),
    ("dav" to 0) to "competences competences competences competences competences competences competences competences competences".split(" "),
    ("dav" to 1) to "visertirer hanche hanche visertirer visertirer visertirer hanche visertirer hanche".split(" "),
    ("wolong" to 0) to "viser viser viser viser viser viser viser viser viser".split(" "), ("wolong" to 1) to "tirer sorts sorts sorts sorts sorts sorts sorts sorts".split(" "),
    ("banishers" to 0) to "viser viser viser viser viser viser viser viser viser".split(" "), ("banishers" to 1) to "tirer lourde lourde lourde lourde lourde lourde lourde lourde".split(" ")
)

/** Écrit les techniques du jeu dans tous les menus de changement automatique d'un stick (rien si le jeu n'en a pas pour ce stick). */
internal fun ecrireTechniquesStick(ed: android.content.SharedPreferences.Editor, pr: Int, side: Int, jeuId: String, pack: String? = null) {
    // Règles ajoutées (3.434) : direction du stick, coup rapide, gâchette tenue longtemps
    TECHNIQUES_DIRECTION[jeuId to side]?.forEachIndexed { d, x -> ed.putString("sDir_${pr}_${d}_$side", cleTechnique(jeuId, "tq_$x", pack)) }
    (pack?.let { TECHNIQUES_COUP_PACK[Triple(jeuId, side, it)] } ?: TECHNIQUES_COUP[jeuId to side])?.let { ed.putString("sCoup_${pr}_$side", cleTechnique(jeuId, "tq_$it", pack)) }
    TECHNIQUES_STABLE[jeuId to side]?.let { ed.putString("sStable_${pr}_$side", cleTechnique(jeuId, "tq_$it", pack)) }
    TECHNIQUES_APRES_TIR[jeuId to side]?.let { ed.putString("sApresTir_${pr}_$side", cleTechnique(jeuId, "tq_$it", pack)) }
    TECHNIQUES_COUP_L2[jeuId to side]?.let { ed.putString("sCoupL2_${pr}_$side", cleTechnique(jeuId, "tq_$it", pack)) }
    TECHNIQUES_DOUBLE_COUP[jeuId to side]?.let { ed.putString("sCoup2_${pr}_$side", cleTechnique(jeuId, "tq_$it", pack)) }
    (pack?.let { TECHNIQUES_COUP_DIRECTION_PACK[Triple(jeuId, side, it)] } ?: TECHNIQUES_COUP_DIRECTION[jeuId to side])?.forEachIndexed { d, x -> if (x != "-") ed.putString("sCoupDir_${pr}_${d}_$side", cleTechnique(jeuId, "tq_$x", pack)) }
    TECHNIQUES_LONGUE_STICK[jeuId to side]?.forEachIndexed { src, x -> ed.putString("sLong_${pr}_${src}_$side", cleTechnique(jeuId, "tq_$x", pack)) }
    val t = (pack?.let { TECHNIQUES_AUTO_STICK_PACK[Triple(jeuId, side, variantePack(jeuId, it) ?: it)] } ?: TECHNIQUES_AUTO_STICK[jeuId to side] ?: return)
        .map { if (side == 0) sansEsquiveGauche(jeuId, it) else it }
    val cles = listOf("sTient_${pr}_0_$side", "sRelache_${pr}_0_$side", "sTient_${pr}_1_$side", "sRelache_${pr}_1_$side", "sDeux_${pr}_$side",
        "sPousse_${pr}_$side", "sRepos_${pr}_$side", "sFond_${pr}_$side", "sDeuxSticks_${pr}_$side")
    for (i in cles.indices) ed.putString(cles[i], cleTechnique(jeuId, "tq_${t[i]}", pack))
}

/** Écrit les techniques du jeu dans tous les menus de changement automatique d'une gâchette. */
internal fun ecrireTechniquesGachette(ed: android.content.SharedPreferences.Editor, pr: Int, side: Int, jeuId: String, pack: String? = null) {
    val extra = pack?.let { TECHNIQUES_EXTRA_GACHETTE_PACK[Triple(jeuId, side, it)] }
    (extra?.get(0) ?: TECHNIQUES_LONGUE_GACHETTE[jeuId to side])?.let { ed.putString("gLong_${pr}_$side", cleTechnique(jeuId, "tq_$it", pack)) }
    (extra?.get(1) ?: TECHNIQUES_DOUBLE_GACHETTE[jeuId to side])?.let { ed.putString("gDouble_${pr}_$side", cleTechnique(jeuId, "tq_$it", pack)) }
    (extra?.get(2) ?: TECHNIQUES_VITE_GACHETTE[jeuId to side])?.let { ed.putString("gVite_${pr}_$side", cleTechnique(jeuId, "tq_$it", pack)) }
    (extra?.get(3) ?: TECHNIQUES_MI_GACHETTE[jeuId to side])?.let { ed.putString("gMi_${pr}_$side", cleTechnique(jeuId, "tq_$it", pack)) }
    val t = pack?.let { TECHNIQUES_AUTO_GACHETTE_PACK[Triple(jeuId, side, variantePack(jeuId, it) ?: it)] } ?: TECHNIQUES_AUTO_GACHETTE[jeuId to side] ?: return
    val autre = 1 - side
    val cles = listOf("tient_${pr}_$autre", "relache_${pr}_$autre", "gPousse_${pr}_0_$side", "gRepos_${pr}_0_$side", "gPousse_${pr}_1_$side", "gRepos_${pr}_1_$side",
        "gFond_${pr}_0_$side", "gFond_${pr}_1_$side", "gDeuxSticks_${pr}_$side")
    for (i in cles.indices) ed.putString(cles[i], cleTechnique(jeuId, "tq_${t[i]}", pack))
    // 3.614 : lâcher net quand R2 est tenue (préparé avec les autres réglages du pack)
    if (side == 1 && FlecheNette.active(jeuId)) ed.putString("gNet_${pr}_1", FlecheNette.cle(jeuId))
}


/**
 * Technique prise d'office à la sélection du jeu pour chaque élément (0 stick gauche, 1 stick droit, 2 L2, 3 R2) : l'action de base du jeu,
 * ses menus de changement automatique étant remplis avec les autres techniques. Sans entrée, l'élément garde l'action du pack.
 */
internal val TECHNIQUE_DEFAUT: Map<Pair<String, Int>, String> = mapOf(
    ("f1" to 0) to "tq_rapide", ("f1" to 1) to "tq_regard", ("f1" to 2) to "tq_frein_degressif", ("f1" to 3) to "tq_accel_sortie",
    ("w3" to 0) to "tq_tourner", ("w3" to 1) to "tq_camcombat", ("w3" to 2) to "tq_parade", ("w3" to 3) to "tq_signe",
    ("cp2077" to 0) to "tq_sprint", ("cp2077" to 1) to "tq_melee", ("cp2077" to 2) to "tq_viser", ("cp2077" to 3) to "tq_tirer",
    ("dav" to 0) to "tq_combat", ("dav" to 1) to "tq_camera", ("dav" to 2) to "tq_competences", ("dav" to 3) to "tq_visertirer",
    ("swo" to 0) to "tq_sprint", ("swo" to 1) to "tq_hanche", ("swo" to 2) to "tq_viser", ("swo" to 3) to "tq_tirer",
    ("horizon" to 0) to "tq_sprint", ("horizon" to 1) to "tq_melee", ("horizon" to 2) to "tq_arc", ("horizon" to 3) to "tq_tir",
    ("fc24" to 1) to "geste_feintecorps",
    ("kcd2" to 0) to "tq_deplacement", ("kcd2" to 1) to "tq_direction", ("kcd2" to 2) to "tq_parade", ("kcd2" to 3) to "tq_attaque",
    ("got" to 0) to "tq_deplacement", ("got" to 1) to "tq_pierre", ("got" to 2) to "tq_viser", ("got" to 3) to "tq_posture",
    ("wolong" to 0) to "tq_deplacement", ("wolong" to 1) to "tq_combat", ("wolong" to 2) to "tq_viser", ("wolong" to 3) to "tq_sorts",
    ("banishers" to 0) to "tq_deplacement", ("banishers" to 1) to "tq_combat", ("banishers" to 2) to "tq_viser", ("banishers" to 3) to "tq_lourde"
)


/**
 * Chaque technique associée à chaque pack de son jeu (« tq_technique__pack ») : la courbe vient du pack quand il a un état du même objectif
 * (ou de la même action pour une gâchette, avec sa course), sinon de la nouvelle courbe de la technique. La visée très fine garde la quartique.
 */
internal fun reglagesSticksTechniquesPacks(): List<ReglageStick> = TECHNIQUES_JEUX.filter { it.element < 2 }.flatMap { t ->
    PACKS_CREES.filter { it.jeu == t.jeu }.map { p ->
        val c = if (t.element == 0) p.sg else p.sd
        // Courbes créées pour les techniques (pas celles du pack) : précis caténaire, visée très fine quartique, équilibré smootherstep, vif hyperbole
        val formes = formesTechniqueStick(t)
        val id = "${t.id}__${p.id}"
        val discrete = "${t.jeu}:${t.id}" in TECHNIQUES_DISCRETES   // 3.625
        ReglageStick(t.jeu, t.element, id, "Technique — ${t.nom} · pack ${p.nom}", t.base, ajuste = if (discrete) -placeObjectif(t.base) else 0,
            regles = List(3) { "${t.jeu}:$id" }, formes = if (discrete) listOf(Curve.DISCRETE_LARGE) else formes, explicite = true)
    }
}

internal fun reglagesGachettesTechniquesPacks(): List<ReglageGachette> = TECHNIQUES_JEUX.filter { it.element >= 2 }.flatMap { t ->
    PACKS_CREES.filter { it.jeu == t.jeu }.map { p ->
        val side = t.element - 2
        val c = if (side == 0) p.l2 else p.r2
        val etat = listOfNotNull(c.base, c.autre, c.stickG, c.stickD).firstOrNull { it.action == t.base }
        val id = "${t.id}__${p.id}"
        val soi = "${t.jeu}:$id"
        if ("${t.jeu}:${t.id}" in TECHNIQUES_R2_TENUE) ReglageGachette(t.jeu, side, id, "Technique — ${t.nom} · pack ${p.nom}", "tir", null, ProfilGachette(COURSE_R2_TENUE, listOf(Curve.HYPERBOLE)), true, soi, soi, soi)   // 3.625
        else ReglageGachette(t.jeu, side, id, "Technique — ${t.nom} · pack ${p.nom}", t.base, null,
            // Course du pack, courbe créée pour la technique
            ProfilGachette(if (t.id == "tq_accel_pluie") 100 else etat?.course ?: c.base.course, COURBES_UNIQUES[Triple(t.jeu, t.element, t.id)]?.let { listOf(it) } ?: formesTechniqueGachette(t.base)), true, soi, soi, soi)
    }
}

/** Pack d'un réglage : « c_pack » ou « tq_technique__pack » ; null sinon. */
internal fun packDeReglage(jeuId: String, rid: String?): String? {
    if (rid == null) return null
    if (rid.contains("__") && rid.startsWith("tq_")) return rid.substringAfter("__")
    return PACKS_CREES.firstOrNull { it.jeu == jeuId && rid == "c_${it.id}" }?.id
}

/** Clé d'une technique pour un pack : la variante du pack si elle existe, sinon la technique seule. */
internal fun cleTechnique(jeuId: String, tech: String, pack: String?): String =
    if (pack != null && tech.startsWith("tq_") && PACKS_CREES.any { it.jeu == jeuId && it.id == pack }) "$jeuId:${tech}__$pack" else "$jeuId:$tech"

/** Une technique est proposée dans les listes : la variante du pack en cours (ou la technique seule si le jeu n'a pas de pack). */
internal fun techniqueVisible(jeuId: String, rid: String, packEnCours: String?): Boolean {
    if (!rid.startsWith("tq_")) return true
    return if (rid.contains("__")) rid.substringAfter("__") == packEnCours else PACKS_CREES.none { it.jeu == jeuId }
}


/** Pack spécial : technique de base propre au pack (passe avant TECHNIQUE_DEFAUT), clé (jeu, élément, pack). */
internal val TECHNIQUE_DEFAUT_PACK: Map<Triple<String, Int, String>, String> = mapOf(
    // FC 24 (3.505) : stick droit de base du Milieu (courses directionnelles) et du Défenseur (changement de joueur)
    // Packs par usage (3.433) : technique de base de chaque pack
    Triple("f1", 0, "pluie") to "tq_pluie",
    Triple("f1", 2, "pluie") to "tq_frein_pluie",
    Triple("f1", 3, "pluie") to "tq_accel_pluie",
)

/** Pack spécial : techniques de ses menus de changement automatique (même ordre que TECHNIQUES_AUTO_STICK). */
internal val TECHNIQUES_AUTO_STICK_PACK: Map<Triple<String, Int, String>, List<String>> = mapOf(
    // 3.584 : pack unique « Tout en un » : R2 seule = véhicule ou monture là où le jeu en a, L2 = visée ou infiltration ; les techniques des anciens packs y sont toutes
    Triple("cp2077", 0, "complet") to "furtif sprint voiture sprint furtif sprint sprint glissade dash".split(" "),
    Triple("cp2077", 1, "complet") to "pistolet melee camconduite melee sniper melee scan melee pistolet".split(" "),
    Triple("swo", 0, "complet") to "furtif sprint speeder sprint roulade sprint sprint sprint roulade".split(" "),
    Triple("swo", 1, "complet") to "blaster hanche camspeeder hanche adrenaline hanche blaster hanche hanche".split(" "),
    Triple("w3", 0, "complet") to "tourner tourner ablette tourner roulade tourner tourner sprint esquive".split(" "),
    Triple("horizon", 0, "complet") to "herbes sprint esquive sprint planeur sprint sprint monture esquive".split(" "),
    Triple("horizon", 1, "complet") to "arc melee melee melee concentration melee focus melee outils".split(" "),
    Triple("kcd2", 0, "complet") to "furtif deplacement deplacement deplacement esquive deplacement deplacement sprint esquive".split(" "),
    // Packs par usage (3.433)
    Triple("f1", 0, "pluie") to "pluie pluie pluie pluie pluie pluie pluie contre pluie".split(" "),
    Triple("f1", 0, "complet") to "trail rapide rapide chicane depart droite rapide epingle depasse".split(" "),   // 3.585
)

/** Technique de base d'un élément pour un pack : celle du pack spécial s'il en a une, sinon celle du jeu. */
internal fun techniqueDefaut(jeuId: String, element: Int, pack: String?): String? =
    pack?.let { VolantF1.technique(jeuId, element, EtatF1.pluie) ?: PedalesF1.technique(jeuId, element, EtatF1.pluie) } ?: (pack?.let { TECHNIQUE_DEFAUT_PACK[Triple(jeuId, element, variantePack(jeuId, it) ?: it)] } ?: TECHNIQUE_DEFAUT[jeuId to element])?.let { if (element == 0) sansEsquiveGauche(jeuId, it) else it }

/** 3.459 : aucune esquive au stick gauche (il déplace le personnage) ; une technique d'esquive y est remplacée par le déplacement du jeu. */
internal val FAMILLE_ESQUIVE = listOf("esquive", "roulade", "dash", "pasvoile")
internal fun estEsquive(tech: String): Boolean = FAMILLE_ESQUIVE.any { tech.removePrefix("tq_").contains(it) }

internal fun sansEsquiveGauche(jeuId: String, tech: String): String {
    if (!estEsquive(tech)) return tech
    val remplacant = TECHNIQUE_DEFAUT[jeuId to 0]?.takeIf { !estEsquive(it) }
        ?: TECHNIQUES_JEUX.firstOrNull { it.jeu == jeuId && it.element == 0 && !estEsquive(it.id) }?.id ?: return tech
    return if (tech.startsWith("tq_")) remplacant else remplacant.removePrefix("tq_")
}


/** Pack spécial : techniques des menus de changement automatique d'une gâchette (même ordre que TECHNIQUES_AUTO_GACHETTE). */
internal val TECHNIQUES_AUTO_GACHETTE_PACK: Map<Triple<String, Int, String>, List<String>> = mapOf(
    Triple("w3", 0, "complet") to "parade parade parade parade contre parade sens contre parade".split(" "),   // 3.584
    // FC 24 par poste (3.504) : autre gâchette tenue, lâchée, stick gauche poussé, relâché, stick droit poussé, relâché, stick gauche à fond, stick droit à fond, deux sticks
    // 3.615 : le stick gauche ne change plus L2 ni R2 (une écriture à chaque départ, arrêt et course à fond) : R2 garde le sprint explosif, L2 le jockey ; la protection reste sur L2 tenue longtemps
    // 3.618 : L2 ne suit plus R2 non plus (match du 22/12 : 148 écritures en 15 min ; 0 sur 130 et 5 sur 120 ont servi)
    Triple("fc24", 1, "fc24postes") to "sprintdose explosif explosif explosif dribblesprint explosif explosif dribblesprint dribblesprint".split(" "),
    Triple("fc24", 0, "fc24postes") to "jockey jockey jockey jockey gestesl2 jockey jockey gestesl2 gestesl2".split(" "),
    // Voleur de Veilguard : R2 garde le tir chargé à l'arc, tir à la hanche quand L2 est tenue, quand le stick gauche est poussé à fond ou avec les deux sticks (combat rapproché)
    // Packs par usage (3.433)
    Triple("f1", 0, "pluie") to "frein_pluie frein_pluie frein_pluie frein_pluie frein_pluie frein_pluie frein_pluie frein_pluie frein_pluie".split(" "),
    Triple("f1", 1, "pluie") to "accel_pluie accel_pluie accel_pluie accel_pluie accel_pluie accel_pluie accel_pluie accel_pluie accel_pluie".split(" "),
)


/*
 * Techniques des règles ajoutées en 3.434. La manette ne sait pas ce que fait le jeu : chaque règle suit un geste (direction, coup rapide, appui long, double appui)
 * qui accompagne souvent la technique dans le jeu. Choix faits d'après les commandes des jeux, à vérifier en jeu.
 */

/** Stick poussé vers le haut, le bas, la gauche, la droite. */
internal val TECHNIQUES_DIRECTION: Map<Pair<String, Int>, List<String>> = mapOf(
    // 3.455 : seulement là où la direction choisit vraiment la technique ; ailleurs elle se déclenchait à chaque mouvement de caméra
    ("kcd2" to 1) to "direction estoc feinte feinte".split(" ")          // direction d'attaque, estoc, feinte en changeant de côté
)

/** Coup rapide (aller-retour) sur le stick droit seulement : le stick gauche sert à déplacer le personnage, il n'a jamais de coup rapide (3.437). */
internal val TECHNIQUES_COUP: Map<Pair<String, Int>, String> = mapOf(
    ("kcd2" to 1) to "feinte", ("w3" to 1) to "cible", ("dav" to 1) to "esquivesd", ("cp2077" to 1) to "melee", ("got" to 1) to "duel",
    ("horizon" to 1) to "focus", ("swo" to 1) to "adrenaline", ("wolong" to 1) to "ciblesd", ("banishers" to 1) to "ciblesd"   // 3.435 : stick droit d'Horizon et d'Outlaws
)

/** L2 tenue longtemps, R2 tenue longtemps : ce stick passe à (visée longue, tir chargé). */
internal val TECHNIQUES_LONGUE_STICK: Map<Pair<String, Int>, List<String>> = mapOf(
    ("dav" to 1) to "visee arcvoleur".split(" "),           // R2 maintenue : tir chargé à l'arc
    ("horizon" to 1) to "concentration arc".split(" "),     // L2 longue : concentration (ralenti)
    ("kcd2" to 1) to "arbalete direction".split(" "),
    ("got" to 1) to "arclong duel".split(" "),              // L2 longue : arc long, tir à la tête
    ("cp2077" to 1) to "sniper camconduite".split(" "),
    ("swo" to 1) to "blaster camspeeder".split(" "),
    ("w3" to 1) to "arbalete camcheval".split(" ")
)

/** Gâchette tenue longtemps : elle-même passe à. */
internal val TECHNIQUES_LONGUE_GACHETTE: Map<Pair<String, Int>, String> = mapOf(
    ("fc24" to 0) to "protection", ("fc24" to 1) to "sprint",
    ("dav" to 1) to "tircharge", ("w3" to 1) to "signealt", ("w3" to 0) to "parade", ("kcd2" to 1) to "combo", ("kcd2" to 0) to "parade",
    ("got" to 1) to "posture", ("cp2077" to 1) to "forte", ("horizon" to 1) to "tir", ("horizon" to 0) to "arc"
)

/** Gâchette tapée deux fois : elle-même passe à (parades au bon moment, tir bref). */
internal val TECHNIQUES_DOUBLE_GACHETTE: Map<Pair<String, Int>, String> = mapOf(
    ("fc24" to 0) to "intuitif", ("fc24" to 1) to "feintepasse",
    ("w3" to 0) to "contre", ("kcd2" to 0) to "paradeparfaite", ("dav" to 1) to "hanche", ("horizon" to 1) to "lourde", ("cp2077" to 0) to "bloquer"
)

/** Coup rapide selon sa direction (haut, bas, gauche, droite), stick droit seulement (3.438) : KCD2 ici, FC 24 et NBA 2K26 dans GESTES_ et TIRS_PAR_DECLENCHEUR. */
internal val TECHNIQUES_COUP_DIRECTION: Map<Pair<String, Int>, List<String>> = mapOf(
    // KCD2 : haut, bas, gauche, droite, puis les diagonales haut-gauche, haut-droite, bas-gauche, bas-droite (étoile de combat, 3.439)
    ("kcd2" to 1) to "estoc direction feinte feinte hautegauche hautedroite bassegauche bassedroite".split(" "),
    // Tireurs (3.443) : coup rapide ← ou → = retournement vers un ennemi, puis visée précise ; haut et bas (« - ») gardent le coup rapide simple
    // 3.468 : 8 directions ; ← et → gardent le retournement puis visée précise (3.443)
    ("cp2077" to 1) to "dirtete dirretour pistolet pistolet dirhautg dirhautd dirreplig dirreplid".split(" "),
    ("swo" to 1) to "dirtete dirretour blaster blaster dirhautg dirhautd dirreplig dirreplid".split(" "),
    ("horizon" to 1) to "dirtete dirretour arc arc dirhautg dirhautd dirreplig dirreplid".split(" "),
    // Veilguard (3.453, 3.484) : ↑ ↓ ← → = passer à la cible suivante dans tous les packs (dans le jeu, un coup au stick droit change de cible) ; diagonales (3.468) = ennemi en hauteur ou sur le flanc
    ("dav" to 1) to "esquivesd esquivesd esquivesd esquivesd dirhautg dirhautd dirflancg dirflancd".split(" "),
    ("w3" to 1) to "dirdevant dirretour dircibleg dircibled dirhautg dirhautd dirflancg dirflancd".split(" "),
    ("got" to 1) to "dirdevant dirretour dircibleg dircibled dirhautg dirhautd dirflancg dirflancd".split(" ")
)

/** Double coup rapide au stick droit (3.440, essai) : KCD2 ici, FC 24 et NBA 2K26 dans GESTES_ et TIRS_PAR_DECLENCHEUR. */
internal val TECHNIQUES_DOUBLE_COUP: Map<Pair<String, Int>, String> = mapOf(
    ("kcd2" to 1) to "feinte",   // double feinte : changer deux fois de côté
    ("cp2077" to 1) to "sniper", ("swo" to 1) to "adrenaline", ("horizon" to 1) to "concentration",   // tireurs (3.443)
    ("dav" to 1) to "duel"   // Veilguard (3.451) : double coup rapide = duel aux dagues, suivre la cible pendant l'enchaînement
)

/** Coup rapide en tenant L2 (3.444) : en visée, le stick reste précis quel que soit le sens du geste (changer de cible sans perdre la visée). */
internal val TECHNIQUES_COUP_L2: Map<Pair<String, Int>, String> = mapOf(
    ("cp2077" to 1) to "pistolet", ("swo" to 1) to "blaster", ("horizon" to 1) to "arc",
    ("kcd2" to 1) to "arc", ("got" to 1) to "arc", ("w3" to 1) to "cible",
    ("wolong" to 1) to "arc", ("banishers" to 1) to "fusil",
    ("dav" to 1) to "camera"   // Veilguard (3.451) : L2 = roue des compétences, la caméra reste posée pendant le choix
)

/**
 * Coup rapide propre à un pack (3.453) : Veilguard, pack Esquive parfaite. Tout se passe au stick droit : un coup rapide, dans n'importe quel sens,
 * le met en réglage Esquive parfaite ; le stick gauche n'a aucune esquive.
 */
internal val TECHNIQUES_COUP_PACK: Map<Triple<String, Int, String>, String> = mapOf(
)
internal val TECHNIQUES_COUP_DIRECTION_PACK: Map<Triple<String, Int, String>, List<String>> = mapOf(
)

/** Visée stabilisée, stick droit (3.456). */
internal val TECHNIQUES_STABLE: Map<Pair<String, Int>, String> = mapOf(
    ("cp2077" to 1) to "stabilisee", ("swo" to 1) to "stabilisee", ("horizon" to 1) to "stabilisee", ("kcd2" to 1) to "stabilisee", ("got" to 1) to "stabilisee", ("wolong" to 1) to "stabilisee", ("banishers" to 1) to "stabilisee"
)

/** Après un tir (R2), stick droit précis 0,5 s pour le recul (3.456). */
internal val TECHNIQUES_APRES_TIR: Map<Pair<String, Int>, String> = mapOf(
    ("cp2077" to 1) to "pistolet", ("swo" to 1) to "blaster", ("horizon" to 1) to "arc", ("kcd2" to 1) to "arc", ("got" to 1) to "arc", ("wolong" to 1) to "arc", ("banishers" to 1) to "fusil"
)

/** Gâchette écrasée d'un coup (3.456) : freinage d'urgence et accélération pleine dans F1, parade parfaite et contre au bon moment, tir sec. */
internal val TECHNIQUES_VITE_GACHETTE: Map<Pair<String, Int>, String> = mapOf(
    ("fc24" to 0) to "intuitif", ("fc24" to 1) to "explosif",
    ("f1" to 0) to "frein_fort", ("f1" to 1) to "accel_pleine", ("kcd2" to 0) to "paradeparfaite", ("w3" to 0) to "contre",
    ("cp2077" to 1) to "tirer", ("swo" to 1) to "tirer"
)

/** Par pack (3.504) : appui long, double appui, gâchette écrasée, mi-course. */
internal val TECHNIQUES_EXTRA_GACHETTE_PACK: Map<Triple<String, Int, String>, List<String>> = mapOf(
    // 3.582 : le pack unique de FC 24 prend les techniques de base du jeu
)

/** Gâchette tenue à mi-course (3.456) : trail braking et sortie de virage dans F1, arc à moitié bandé. */
internal val TECHNIQUES_MI_GACHETTE: Map<Pair<String, Int>, String> = mapOf(
    ("fc24" to 0) to "jockey", ("fc24" to 1) to "sprintdose",
    ("f1" to 0) to "frein_degressif", ("f1" to 1) to "accel_sortie", ("kcd2" to 0) to "bander", ("horizon" to 0) to "arc", ("got" to 0) to "viser"
)


/* ------------------------------------------------------------------ 3.461 : une courbe par technique ------------------------------------------------------------------ */

/** Courbes de base de la manette (celles de l'appli officielle) : jamais attribuées aux techniques. */
internal val COURBES_TIR_2K26 = setOf(Curve.TIR_DEBUT_VIF, Curve.TIR_DEBUT_MOYEN, Curve.TIR_DEBUT_DOUX, Curve.TIR_ARC_EN_CIEL, Curve.TIR_ARC_EN_CIEL_PLUS, Curve.TIR_LOB)
/** Courbes hybrides (3.467) : attribuées seulement aux techniques de base prévues pour elles (HYBRIDES_TECHNIQUES). */
internal val COURBES_HYBRIDES = setOf(Curve.HYB_VISEE_RETOURNEMENT, Curve.HYB_ARC, Curve.HYB_CAMERA, Curve.HYB_CAMERA_VIVE, Curve.HYB_DIRECTION,
    Curve.HYB_DEPLACEMENT, Curve.HYB_DRIBBLE, Curve.HYB_FREIN, Curve.HYB_ACCEL,
    Curve.HYB_PAS_FEUTRE, Curve.HYB_RUEE, Curve.HYB_TOUCHER, Curve.HYB_PREMIER_PAS, Curve.HYB_TRAJECTOIRE, Curve.HYB_CONTRE_BRAQUAGE, Curve.HYB_PASSE, Curve.HYB_VISION, Curve.HYB_GESTE, Curve.HYB_RAPPORT_DOUX, Curve.HYB_RAPPORT, Curve.HYB_RAPPORT_SEC, Curve.HYB_REGARD_LOINTAIN, Curve.HYB_GARDE, Curve.HYB_G_VISEE, Curve.HYB_G_PRECISION, Curve.HYB_G_SPRINT, Curve.HYB_G_PROGRESSIF, Curve.HYB_G_FREIN, Curve.HYB_G_TIR, Curve.HYB_G_FOND, Curve.HYB_G_PLUIE)

/**
 * Techniques de base qui prennent une courbe hybride (3.467) : la courbe fait à elle seule les deux comportements du moment
 * (viser fin et se retourner, suivre un ennemi et se retourner, marcher et courir, doser et freiner fort…), sans changement automatique.
 */
internal val HYBRIDES_TECHNIQUES: Map<Triple<String, Int, String>, Curve> = mapOf(
    // FC 24, gâchettes (3.503) : une courbe hybride par technique
    Triple("fc24", 2, "tq_jockey") to Curve.HYB_G_VISEE, Triple("fc24", 2, "tq_protection") to Curve.HYB_G_PRECISION, Triple("fc24", 2, "tq_intuitif") to Curve.HYB_G_TIR,
    Triple("fc24", 2, "tq_gestesl2") to Curve.HYB_G_SPRINT, Triple("fc24", 2, "tq_annuler") to Curve.HYB_G_FOND,
    Triple("fc24", 3, "tq_sprint") to Curve.HYB_G_PROGRESSIF, Triple("fc24", 3, "tq_sprintdose") to Curve.HYB_G_PRECISION, Triple("fc24", 3, "tq_explosif") to Curve.HYB_G_FOND,
    Triple("fc24", 3, "tq_dribblesprint") to Curve.HYB_G_SPRINT, Triple("fc24", 3, "tq_feintepasse") to Curve.HYB_G_TIR,
    // Tireurs : visée fine au centre, retournement rapide au bout
    Triple("cp2077", 1, "tq_pistolet") to Curve.HYB_VISEE_RETOURNEMENT, Triple("swo", 1, "tq_blaster") to Curve.HYB_VISEE_RETOURNEMENT,
    // Arcs : centre ultra-fin pour la tête, bout posé pour suivre la cible
    Triple("horizon", 1, "tq_arc") to Curve.HYB_ARC, Triple("kcd2", 1, "tq_arc") to Curve.HYB_ARC, Triple("got", 1, "tq_arc") to Curve.HYB_ARC,
    // Caméras : posée au centre, rapide au bout
    Triple("dav", 1, "tq_camera") to Curve.HYB_CAMERA, Triple("dav", 1, "tq_roue") to Curve.HYB_GESTE, Triple("swo", 1, "tq_hanche") to Curve.HYB_CAMERA, Triple("got", 1, "tq_pierre") to Curve.HYB_CAMERA,
    Triple("w3", 1, "tq_camcombat") to Curve.HYB_CAMERA_VIVE, Triple("dav", 1, "tq_duel") to Curve.HYB_CAMERA_VIVE, Triple("kcd2", 1, "tq_direction") to Curve.HYB_CAMERA_VIVE,
    Triple("cp2077", 1, "tq_melee") to Curve.HYB_CAMERA_VIVE, Triple("horizon", 1, "tq_melee") to Curve.HYB_CAMERA_VIVE, Triple("got", 1, "tq_eau") to Curve.HYB_CAMERA_VIVE,
    // Déplacement : marche contrôlée puis course franche
    Triple("w3", 0, "tq_tourner") to Curve.HYB_DEPLACEMENT, Triple("dav", 0, "tq_combat") to Curve.HYB_DEPLACEMENT, Triple("got", 0, "tq_deplacement") to Curve.HYB_DEPLACEMENT,
    Triple("kcd2", 0, "tq_deplacement") to Curve.HYB_DEPLACEMENT, Triple("swo", 0, "tq_sprint") to Curve.HYB_DEPLACEMENT,
    // 13.6 : Wo Long et Banishers
    Triple("wolong", 0, "tq_deplacement") to Curve.HYB_DEPLACEMENT, Triple("wolong", 1, "tq_combat") to Curve.HYB_CAMERA_VIVE, Triple("wolong", 1, "tq_camera") to Curve.HYB_CAMERA, Triple("wolong", 1, "tq_arc") to Curve.HYB_ARC,
    Triple("banishers", 0, "tq_deplacement") to Curve.HYB_DEPLACEMENT, Triple("banishers", 1, "tq_combat") to Curve.HYB_CAMERA_VIVE, Triple("banishers", 1, "tq_camera") to Curve.HYB_CAMERA, Triple("banishers", 1, "tq_fusil") to Curve.HYB_VISEE_RETOURNEMENT,
    // F1 : direction douce puis directe, frein dosé puis fort, accélération douce puis franche
    Triple("f1", 0, "tq_rapide") to Curve.HYB_DIRECTION, Triple("f1", 2, "tq_frein_degressif") to Curve.HYB_FREIN, Triple("f1", 3, "tq_accel_sortie") to Curve.HYB_ACCEL
)
internal val COURBES_DE_BASE = setOf(Curve.LINEAR, Curve.DYNAMIC, Curve.EXPO, Curve.SMOOTH, Curve.AGGRESSIVE, Curve.SINUSOIDAL, Curve.LOGARITHMIC, Curve.STEPPED)

/** Vivacité d'une courbe : sa sortie moyenne sur la course (0,1 à 0,9). Précis = basse, vif = haute. */
internal fun vivaciteCourbe(c: Curve): Double = (1..9).map { c.apply(it / 10f).toDouble() }.average()

/** Courbes utilisables par classe, avec une marge entre les classes : précis (≤ 0,38, de la plus fine), équilibré (0,40 à 0,58), vif (≥ 0,62, de la plus vive). */
internal val COURBES_PAR_CLASSE: Map<String, List<Curve>> by lazy {
    // 3.462 : jamais les courbes de base de la manette (Linéaire à Par paliers), seulement les courbes créées pour l'appli
    val utiles = Curve.values().filter { it.remplacante() == it && it !in COURBES_DE_BASE && it !in COURBES_TIR_2K26 && it !in COURBES_HYBRIDES && it != Curve.TIR_ULTRA_PRECIS && it !in COURBES_DE_REGLE }
    mapOf(
        "precis" to utiles.filter { vivaciteCourbe(it) <= 0.38 }.sortedBy { vivaciteCourbe(it) },
        "equilibre" to utiles.filter { vivaciteCourbe(it) in 0.40..0.58 }.sortedBy { kotlin.math.abs(vivaciteCourbe(it) - 0.5) },
        "reactif" to utiles.filter { vivaciteCourbe(it) >= 0.62 }.sortedByDescending { vivaciteCourbe(it) }
    )
}

/** Classe d'une technique : son objectif (stick) ou celui de son action (gâchette). */
internal fun classeTechnique(t: TechniqueJeu): String =
    if (t.element < 2) t.base.let { if (it == "precis" || it == "reactif") it else "equilibre" }
    else ACTIONS_GACHETTE.firstOrNull { it.id == t.base }?.objectif?.let { if (it == "precis" || it == "reactif") it else if (it == "fond") "reactif" else "equilibre" } ?: "equilibre"

/**
 * Une courbe par technique (3.461) : sur chaque stick et chaque gâchette de chaque jeu, deux techniques n'ont jamais la même courbe.
 * Chacune garde d'abord la courbe de sa famille (esquive, visée, caméra…) si elle est libre, sinon la suivante de sa classe ; chaque changement de
 * technique change donc vraiment quelque chose en main. Si une classe n'a plus de courbe libre, la technique garde celle de sa famille.
 */
internal val COURBES_UNIQUES: Map<Triple<String, Int, String>, Curve> by lazy {
    val m = HashMap<Triple<String, Int, String>, Curve>()
    for ((cle, techs) in TECHNIQUES_JEUX.groupBy { it.jeu to it.element }) {
        val prises = HashSet<Curve>()
        // Les hybrides prévues passent en premier
        for (t in techs) HYBRIDES_TECHNIQUES[Triple(t.jeu, t.element, t.id)]?.let { prises.add(it); m[Triple(t.jeu, t.element, t.id)] = it }
        // Les techniques de base du jeu d'abord (elles gardent leur courbe de famille), puis les autres dans l'ordre
        val base = TECHNIQUE_DEFAUT[cle]
        for (t in techs.sortedBy { if (it.id == base) 0 else 1 }) {
            if (m.containsKey(Triple(t.jeu, t.element, t.id))) continue
            val prefere = if (t.element < 2) formesTechniqueStickFamille(t).first() else formesTechniqueGachette(t.base).first()
            val classe = classeTechnique(t)
            val v = vivaciteCourbe(prefere)
            val dansSaClasse = when (classe) { "precis" -> v <= 0.40; "reactif" -> v >= 0.60; else -> v in 0.36..0.60 }
            val choix = if (prefere !in prises && dansSaClasse) prefere else COURBES_PAR_CLASSE[classe].orEmpty().firstOrNull { it !in prises } ?: prefere
            prises.add(choix)
            m[Triple(t.jeu, t.element, t.id)] = choix
        }
    }
    m
}
