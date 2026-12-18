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

    /** Interrupteur d'un jeu jamais réglé : allumé, donc la sélection du jeu l'active ; il n'agit qu'une fois la zone du jeu réglée (0 % = rien). */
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

/** Ce qu'un jeu applique de son côté, d'après des guides (noms de menus à vérifier dans le jeu) : [resume] dit ce qui est à laisser neutre dans ce jeu. */
internal class OptionsJeu(val jeu: String, val resume: String)

internal val OPTIONS_JEUX = listOf(
    OptionsJeu("fc24", "Pas de zone morte ni de courbe de stick trouvée dans ce jeu : rien à annuler. À garder par défaut : sensibilité de changement au stick droit, sensibilité de la passe de précision, résistance des gâchettes."),
    OptionsJeu("f1", "Réglages > Commandes > Étalonnage : zone morte, linéarité et saturation de la direction, de l'accélérateur et du frein (à 0 par défaut, sauf la linéarité du frein à 25 : à mettre à 0). Taux de direction à 100 %. Le stick droit (les rapports) garde la zone du jeu."),
    OptionsJeu("dav", "Zones mortes des sticks et des gâchettes : au minimum. Sensibilités horizontale et verticale : au réglage par défaut du jeu."),
    OptionsJeu("w3", "Pas de zone morte trouvée dans ce jeu. Options > Gameplay > Réponse du mouvement : Alternative, sans délai au changement de direction (Standard en ajoute un). Une sensibilité de stick existe d'après une base d'accessibilité, mais je n'ai pas trouvé son échelle : laisse-la par défaut."),
    OptionsJeu("nba2k26", "Pas de zone morte ni de courbe de stick trouvée dans ce jeu. Fonction et orientation du stick droit (Pro Stick) : à garder comme tu les joues."),
    OptionsJeu("swo", "Zones mortes de la manette : au minimum. Sensibilités de visée, de tir à la hanche et de caméra (1 à 10) : au réglage par défaut du jeu."),
    OptionsJeu("horizon", "Accessibilité : zone morte des sticks gauche et droit au minimum. Sensibilités : au réglage par défaut du jeu."),
    OptionsJeu("cp2077", "Options avancées : zone morte intérieure et extérieure à 0, courbe de réponse sur la forme linéaire, bonus de rotation à 0 (noms exacts à vérifier dans le jeu).")
)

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
    getSharedPreferences("etat", Context.MODE_PRIVATE).getInt(cleZoneJeu(jeuId, side), 0).coerceIn(0, NeutreJeu.ZONE_MAX)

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
    } else toast("${g.nom} : réglé, appliqué à l'activation du jeu")
    if (reconstruire) rebuildKeepScroll()
}

/** Carte de l'onglet Préréglages : par jeu, un interrupteur qui annule la zone morte du jeu sur les sticks, et la fiche de ce que le jeu applique d'autre. */
internal fun MainActivity.neutreJeuCard(): View {
    val pr = scufProfile
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val v = mutableListOf<View>(
        title("🛡️ Neutraliser les options du jeu"),
        body("Un jeu applique ses propres options (zone morte, courbe, sensibilité) à ce que la manette envoie, et rien ne peut les couper depuis la manette. Cet interrupteur en annule la zone morte : la courbe des sticks saute à la valeur de la zone du jeu dès le premier pour cent, puis suit ton pack. Il passe en dernier, après le pack, sur tous les états des sticks. Il s'allume tout seul à la sélection d'un jeu, mais n'agit qu'une fois la zone du jeu réglée (0 % = rien)."),
        body("Règle le curseur en jouant, sans ouvrir les menus du jeu : pousse le stick très doucement et monte la valeur jusqu'à ce que le personnage réagisse tout de suite. S'il avance seul ou au moindre effleurement, baisse. Un seul réglage par jeu, valable sur les trois profils. Coupe l'interrupteur et tout revient.")
    )
    for (g in JEUX_REGLAGE) {
        val o = OPTIONS_JEUX.firstOrNull { it.jeu == g.id } ?: continue
        val on = neutreJeuActif(g.id)
        v.add(label("${g.emoji} ${g.nom}" + if (jeuReglageActif(g, pr)) " · activé" else ""))
        v.add(switchRow("Annuler la zone morte du jeu sur les sticks", on) { c ->
            prefs.edit().putBoolean(cleNeutreJeu(g.id), c).apply()
            appliquerNeutreJeu(g, true)
        })
        if (on) for (side in 0..1) {
            if (!zoneJeuPossible(g.id, side)) {
                v.add(body("Stick droit : il garde la zone du jeu (passage des rapports)."))
                continue
            }
            v.add(liveSlider("Zone du jeu · stick ${if (side == 0) "gauche" else "droit"}", 0, NeutreJeu.ZONE_MAX, zoneJeu(g.id, side), "%") { x ->
                prefs.edit().putInt(cleZoneJeu(g.id, side), x).apply()
                appliquerNeutreJeu(g, false)
            })
        }
        v.add(body(o.resume))
    }
    v.add(body("Les courbes de réponse et les sensibilités d'un jeu ne s'annulent pas depuis la manette : la fiche de chaque jeu dit ce qu'il faut y laisser neutre, une seule fois. Les noms de menus viennent de guides et ne sont pas vérifiés dans les jeux."))
    return card(*v.toTypedArray())
}
