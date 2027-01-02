package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

// Neutraliser les options d'un jeu : sa zone morte de stick est annulée par un départ relevé de la courbe, posé en dernier (après le pack).

/**
 * Annulation de la zone morte d'un jeu. Le jeu ignore ce qui est sous sa zone puis étale le reste de la course ; la courbe envoyée saute donc
 * à la valeur de cette zone dès le premier pour cent, puis suit la courbe du pack sur le reste. Fonctions pures, sans Android : elles servent aux tests.
 */
object NeutreJeu {
    /** Zone morte de jeu qu'on peut annuler, en % de la course du stick. */
    const val ZONE_MAX = 30

    /** Interrupteur d'un jeu jamais réglé : allumé, donc la sélection du jeu l'active ; il agit dès lors que la zone du jeu est connue ou réglée (0 % = rien). */
    const val PAR_DEFAUT = true

    /** Sortie (en %) de la courbe [p] une fois la zone [zone] annulée, pour une entrée [x] en %. */
    fun sortie(p: List<Pair<Int, Int>>, zone: Int, x: Double): Double {
        val z = zone.coerceIn(0, ZONE_MAX)
        val v = CurvePoints.atD(p, x)
        return if (z == 0 || x <= 0.0) v else z + (100 - z) * v / 100.0
    }

    /**
     * Les 11 points de la courbe [p] avec la zone [zone] annulée : les entrées de [p] plus 1 % (le saut). Si cela fait 12 entrées, on retire celle
     * (ni 0, ni 1, ni 100) dont la sortie s'écarte le moins de la droite entre ses voisines. [p] est rendue telle quelle si la zone est 0 ou si [p]
     * n'a pas 11 points qui vont de 0 à 100.
     */
    fun compenser(p: List<Pair<Int, Int>>, zone: Int): List<Pair<Int, Int>> {
        val z = zone.coerceIn(0, ZONE_MAX)
        if (z == 0 || p.size != 11 || p.first().first != 0 || p.last().first != 100) return p
        val xs = (p.map { it.first } + 1).distinct().sorted().toMutableList()
        while (xs.size > 11) {
            var retire = -1
            var ecart = Double.MAX_VALUE
            for (i in 1 until xs.size - 1) {
                if (xs[i] == 1) continue
                val a = xs[i - 1]
                val b = xs[i + 1]
                val ya = sortie(p, z, a.toDouble())
                val yb = sortie(p, z, b.toDouble())
                val e = Math.abs(sortie(p, z, xs[i].toDouble()) - (ya + (yb - ya) * (xs[i] - a) / (b - a)))
                if (e < ecart) { ecart = e; retire = i }
            }
            if (retire < 0) return p
            xs.removeAt(retire)
        }
        if (xs.size != 11) return p
        var dernier = 0
        return xs.mapIndexed { i, x ->
            val y = if (i == 0) 0 else if (i == 10) 100 else Math.round(sortie(p, z, x.toDouble())).toInt().coerceIn(0, 100)
            dernier = maxOf(dernier, y)
            x to dernier
        }
    }
}

/**
 * Ce qu'un jeu applique de son côté, d'après des guides (noms de menus à vérifier dans le jeu). [zoneDefaut] est la zone morte de stick du jeu à ses
 * réglages d'origine, en % de la course, quand une source la donne (0 = aucune ou inconnue) : l'interrupteur l'annule dès la sélection du jeu, sans rien régler.
 * [zone], [courbe] et [sensibilite] disent ce que fait le jeu et ce qu'il faut y laisser.
 */
internal class OptionsJeu(val jeu: String, val zoneDefaut: Int, val zone: String, val courbe: String, val sensibilite: String) {
    val resume: String get() = "Zone morte : $zone\nCourbe : $courbe\nSensibilité : $sensibilite"
}

internal val OPTIONS_JEUX = listOf(
    OptionsJeu("fc24", 0,
        "aucun réglage dans le jeu (des joueurs en demandent un sur le forum d'EA) : rien à annuler.",
        "aucune courbe de stick réglable trouvée.",
        "pas de sensibilité de stick réglable trouvée ; laisse par défaut celle du changement au stick droit, de la passe de précision et la résistance des gâchettes."),
    OptionsJeu("f1", 0,
        "Réglages > Commandes > Étalonnage, à 0 par défaut pour la direction, l'accélérateur et le frein : rien à annuler. Le stick droit (les rapports) garde la zone du jeu.",
        "linéarité à 0 par défaut, sauf celle du frein à 25 : l'app ne peut pas l'annuler, mets-la à 0 une fois.",
        "taux de direction à 100 % et saturation à 0 par défaut : laisse-les."),
    OptionsJeu("dav", 0,
        "curseurs des sticks et des gâchettes dans les options de commandes ; la valeur d'origine n'est publiée nulle part : lis-la dans le jeu et mets la même dans le curseur de l'app.",
        "aucune courbe réglable trouvée.",
        "sensibilités horizontale et verticale (valeur d'origine non publiée) : laisse-les par défaut."),
    OptionsJeu("w3", 0,
        "aucun réglage trouvé dans le jeu.",
        "Options > Gameplay > Réponse du mouvement : Alternative, sans délai au changement de direction (Standard en ajoute un).",
        "un réglage de sensibilité de stick existe d'après une base d'accessibilité, mais ni son nom ni son échelle ne sont publiés : laisse-le par défaut."),
    OptionsJeu("nba2k26", 0,
        "aucun réglage trouvé dans le jeu.",
        "aucune courbe de stick trouvée.",
        "pas de sensibilité de stick trouvée ; fonction et orientation du stick droit (Pro Stick) : garde-les comme tu les joues."),
    OptionsJeu("swo", 0,
        "Réglages > Commandes > Commandes avancées, zones intérieure et extérieure pour chaque stick. Valeur d'origine non confirmée : un guide dit que le jeu les met trop hautes, deux autres citent 24 pour l'intérieure sans dire si c'est l'origine. Lis-la dans le jeu et mets la même dans le curseur de l'app.",
        "aucune courbe réglable trouvée.",
        "visée, tir à la hanche et caméra de 1 à 10 (la visée vaut 7 à l'origine d'après un guide), speeder de 1 à 5 : laisse-les par défaut."),
    OptionsJeu("horizon", 0,
        "Réglages > Accessibilité, un curseur pour chaque stick ; la valeur d'origine n'est publiée nulle part : lis-la dans le jeu et mets la même dans le curseur de l'app.",
        "aucune courbe réglable trouvée.",
        "sensibilité de déplacement et de caméra (axes X et Y) en curseurs : laisse-les par défaut."),
    OptionsJeu("cp2077", 15,
        "Réglages > Commandes, zone intérieure de 0,15 à l'origine sur PS5 depuis la mise à jour 2.1 (de 0 à 0,49) : l'app l'annule dès la sélection du jeu. Garde-la à l'origine (« Restaurer les valeurs par défaut » si tu l'as changée) ; la zone extérieure ne s'annule pas.",
        "Options avancées, courbe de réponse « Recommandée » à l'origine ; la forme la plus linéaire est la plus neutre si tu veux la réponse brute (nom exact à vérifier dans le jeu).",
        "sensibilités horizontale et verticale à 10 à l'origine d'après un guide, bonus de rotation : laisse-les par défaut."),
    OptionsJeu("kcd2", 0,
        "Options > Commandes : zone morte des sticks du jeu (valeur d'origine non trouvée) ; laisse-la par défaut, l'appli règle la sienne dans la manette.",
        "pas de choix de courbe connu dans le jeu : la réponse vient de la manette.",
        "sensibilité de la caméra et de la visée à l'arc : laisse-les par défaut, puis ajuste à ta main."),
    OptionsJeu("got", 0,
        "Options > Commandes : zone morte du jeu (valeur d'origine non trouvée) ; laisse-la par défaut, l'appli règle la sienne dans la manette.",
        "pas de choix de courbe connu dans le jeu : la réponse vient de la manette.",
        "sensibilité de la caméra et de la visée : laisse-les par défaut, puis ajuste à ta main."),
    OptionsJeu("wolong", 0,
        "zone morte du jeu non trouvée ; laisse ses options par défaut, l'appli règle la sienne dans la manette.",
        "pas de choix de courbe trouvé dans le jeu : la réponse vient de la manette.",
        "vitesse de la caméra et de la visée : laisse-les par défaut, puis ajuste à ta main."),
    OptionsJeu("banishers", 0,
        "zone morte du jeu non trouvée ; laisse ses options par défaut, l'appli règle la sienne dans la manette.",
        "pas de choix de courbe trouvé dans le jeu : la réponse vient de la manette.",
        "le jeu a une aide à la visée et un ralenti du viseur près des ennemis (50 % d'après un guide) : laisse-les par défaut.")
)

/** Zone du jeu annulée tant que rien n'est réglé : celle des réglages d'origine du jeu (0 si elle est inconnue, ou pour le stick de F1 qui garde la sienne). */
internal fun zoneDefautJeu(jeuId: String, side: Int): Int =
    if (!zoneJeuPossible(jeuId, side)) 0 else (OPTIONS_JEUX.firstOrNull { it.jeu == jeuId }?.zoneDefaut ?: 0).coerceIn(0, NeutreJeu.ZONE_MAX)

/** Clé de l'interrupteur « Annuler la zone morte du jeu » d'un jeu (valable sur les trois profils). */
internal fun cleNeutreJeu(jeuId: String) = "neutreJeu_$jeuId"

/** Clé de la zone du jeu à annuler pour un stick (0 = gauche, 1 = droit). */
internal fun cleZoneJeu(jeuId: String, side: Int) = "zoneJeu_${jeuId}_$side"

/** Faux pour le stick droit de F1 : il sert aux rapports et garde la zone du jeu. */
internal fun zoneJeuPossible(jeuId: String, side: Int) = !(jeuId == "f1" && side == 1)

/** Vrai si l'interrupteur est allumé mais qu'aucune zone n'est réglée sur un stick où elle peut l'être : il n'a alors encore aucun effet. */
internal fun neutreSansEffet(jeuId: String, allume: Boolean, zones: List<Int>): Boolean =
    allume && (0..1).none { zoneJeuPossible(jeuId, it) && zones.getOrElse(it) { 0 } > 0 }

internal fun MainActivity.neutreJeuActif(jeuId: String): Boolean =
    getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean(cleNeutreJeu(jeuId), NeutreJeu.PAR_DEFAUT)

internal fun MainActivity.zoneJeu(jeuId: String, side: Int): Int =
    getSharedPreferences("etat", Context.MODE_PRIVATE).getInt(cleZoneJeu(jeuId, side), zoneDefautJeu(jeuId, side)).coerceIn(0, NeutreJeu.ZONE_MAX)

/** Jeu dont la zone s'annule sur ce profil : le dernier utilisé parmi ceux qui sont réglés. Null si aucun jeu n'est réglé. */
internal fun MainActivity.jeuDeNeutre(pr: Int): JeuReglage? {
    val actifs = JEUX_REGLAGE.filter { jeuReglageActif(it, pr) }
    if (actifs.isEmpty()) return null
    val recents = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("jeuxRecents", "")!!.split(",")
    return actifs.minByOrNull { g -> recents.indexOf(g.id).let { if (it < 0) 99 else it } }
}

/**
 * Courbe de stick à envoyer : celle des couches (ou une droite s'il n'y en a pas) avec la zone du jeu annulée quand l'interrupteur du jeu est allumé
 * et que sa zone est réglée ; [curve] telle quelle sinon. Appelée en dernier, donc après le pack et tous les états des sticks.
 */
internal fun MainActivity.compenseZoneJeu(pr: Int, side: Int, curve: List<Pair<Int, Int>>?): List<Pair<Int, Int>>? {
    val g = jeuDeNeutre(pr) ?: return curve
    if (zoneJeuPossible(g.id, side)) niveauReaction(g.id, side).let { if (it > 0) return Reaction.sauter(curve ?: CurvePoints.EVEN.map { e -> e to e }, Reaction.ZONES[it]) }   // 31.3
    if (!neutreJeuActif(g.id) || !zoneJeuPossible(g.id, side)) return curve
    val zone = zoneJeu(g.id, side)
    if (zone <= 0) return curve
    return NeutreJeu.compenser(curve ?: CurvePoints.EVEN.map { it to it }, zone)
}

/** Renvoie les courbes des sticks à la manette après un changement de l'interrupteur ou d'une zone ; sinon le réglage attend l'activation du jeu. */
internal fun MainActivity.appliquerNeutreJeu(g: JeuReglage, reconstruire: Boolean) {
    if (jeuReglageActif(g, scufProfile) && layersReady(false)) {
        applyLayers()
        toast("${g.nom} : courbes des sticks renvoyées à la manette")
    } else if (!scuf.ready && jeuReglageActif(g, scufProfile)) noterAttente(Attente.COUCHES)   // 13.3
    else toast("${g.nom} : réglé, appliqué à l'activation du jeu")
    if (reconstruire) rebuildKeepScroll()
}

/**
 * Carte de l'onglet Préréglages : une section repliable par jeu (ouverte pour le jeu activé, état gardé), avec l'interrupteur qui annule la zone morte du jeu
 * sur les sticks, les curseurs de zone et, derrière un « ℹ️ », la fiche de ce que le jeu applique d'autre.
 */
internal fun MainActivity.neutreJeuCard(): View {
    val pr = scufProfile
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val v = mutableListOf<View>(
        title("🛡️ Neutraliser les options du jeu"),
        body("Annule la zone morte du jeu : la courbe des sticks saute à la zone du jeu dès 1 %, puis suit ton pack. S'allume tout seul à la sélection d'un jeu."),
        repliable("ℹ️ Comment ça marche", listOf(
            body("Un jeu applique ses propres options (zone morte, courbe, sensibilité) à ce que la manette envoie, et rien ne peut les couper depuis la manette. Cet interrupteur en annule la zone morte : la courbe des sticks saute à la valeur de la zone du jeu dès le premier pour cent, puis suit ton pack. Il passe en dernier, après le pack, sur tous les états des sticks. Il s'allume tout seul à la sélection d'un jeu et agit tout de suite quand la zone d'origine du jeu est connue (Cyberpunk 2077 : 15 %) ; sinon il attend que tu règles la zone (0 % = rien)."),
            body("La zone d'origine n'est publiée que pour Cyberpunk 2077. Pour les autres, règle le curseur en jouant, sans ouvrir les menus du jeu : pousse le stick très doucement et monte la valeur jusqu'à ce que le personnage réagisse tout de suite. S'il avance seul ou au moindre effleurement, baisse. Si tu as changé la zone dans le jeu, mets la même valeur dans le curseur. Un seul réglage par jeu, valable sur les trois profils. Coupe l'interrupteur et tout revient.")
        ), ouvert = false, couleur = MUTED, cle = "neutre_aide")
    )
    for (g in JEUX_REGLAGE) {
        val o = OPTIONS_JEUX.firstOrNull { it.jeu == g.id } ?: continue
        val on = neutreJeuActif(g.id)
        val actif = jeuReglageActif(g, pr)
        val bloc = mutableListOf<View>()
        bloc.add(switchRow("Annuler la zone morte du jeu sur les sticks", on) { c ->
            prefs.edit().putBoolean(cleNeutreJeu(g.id), c).apply()
            appliquerNeutreJeu(g, true)
        })
        if (on) for (side in 0..1) {
            if (!zoneJeuPossible(g.id, side)) {
                bloc.add(body("Stick droit : il garde la zone du jeu (passage des rapports)."))
                continue
            }
            bloc.add(liveSlider("Zone du jeu · stick ${if (side == 0) "gauche" else "droit"}", 0, NeutreJeu.ZONE_MAX, zoneJeu(g.id, side), "%") { x ->
                prefs.edit().putInt(cleZoneJeu(g.id, side), x).apply()
                appliquerNeutreJeu(g, false)
            })
        }
        if (g.id == "f1") bloc.addAll(lineariteFreinVues(g))
        bloc.add(repliable("ℹ️ Ce que fait le jeu", listOf(body(o.resume)), ouvert = false, couleur = MUTED, cle = "fiche_${g.id}"))
        v.add(repliable("${g.emoji} ${g.nom}" + (if (actif) " · activé" else "") + (if (on) "" else " · coupé"), bloc, ouvert = actif, couleur = CouleursSections.JEUX, cle = "neutre_${g.id}"))
    }
    v.add(body("Les courbes de réponse et les sensibilités d'un jeu ne s'annulent pas depuis la manette : chaque fiche dit ce qui a été trouvé et ce qu'il faut y laisser. Les noms de menus et les valeurs d'origine viennent de guides et ne sont pas vérifiés dans les jeux."))
    return card(*v.toTypedArray())
}
