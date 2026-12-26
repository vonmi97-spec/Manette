package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

// F1, frein (L2) : palier du pack « Sans ABS ni antipatinage » (le frein ne bloque pas les roues quand l'ABS du jeu est coupé) et interrupteur qui annule la linéarité du frein du jeu.

/**
 * Plafond du frein. La courbe d'une gâchette finit toujours à 100 % (la manette n'accepte pas autre chose dans l'appli) : on ne peut donc pas limiter le frein
 * à une valeur. On fait un palier : la courbe du pack monte jusqu'au plafond à [DEBUT] % de course, reste à plat jusqu'à [SAUT] %, et n'atteint 100 % que sur
 * les derniers pour cent (la butée). Appuyer fort sans écraser la gâchette donne le plafond, jamais plus. Fonctions pures, sans Android : elles servent aux tests.
 */
object AntiBlocage {
    const val PLAFOND_DEFAUT = 90
    const val PLAFOND_MIN = 60
    const val PLAFOND_MAX = 99

    /** Course (en %) où la courbe atteint le plafond, puis course où elle repart vers 100 %. */
    const val DEBUT = 80
    const val SAUT = 97

    /** Linéarité du frein du jeu à annuler : 25 est la valeur d'origine du menu de F1 ; la manette ne peut pas la mettre à 0 dans le jeu. */
    const val LINEARITE_DEFAUT = 25
    const val LINEARITE_MAX = 100

    /** Entrées (en %) des 11 points : huit avant le palier (0 à 70, puis le début du palier), la fin du palier et la butée. */
    private val ENTREES = listOf(0, 10, 20, 30, 40, 50, 60, 70, DEBUT, SAUT, 100)

    /**
     * Les 11 points de la courbe [p] avec le plafond [plafond] : la courbe [p] étirée sur 0 à [DEBUT] % de course et ramenée à [plafond] % de sortie,
     * un palier à plat jusqu'à [SAUT] %, puis 100 % à la butée. [p] est rendue telle quelle si elle n'a pas 11 points qui vont de 0 à 100.
     */
    fun plafonner(p: List<Pair<Int, Int>>, plafond: Int): List<Pair<Int, Int>> {
        if (p.size != 11 || p.first().first != 0 || p.last().first != 100) return p
        val haut = plafond.coerceIn(PLAFOND_MIN, PLAFOND_MAX)
        var dernier = 0
        return ENTREES.map { x ->
            val y = when {
                x == 0 -> 0
                x >= 100 -> 100
                x >= SAUT -> haut
                else -> Math.round(haut * CurvePoints.atD(p, minOf(100.0, x * 100.0 / DEBUT)) / 100.0).toInt().coerceIn(0, haut)
            }
            dernier = maxOf(dernier, y)
            x to dernier
        }
    }

    /**
     * Annule la linéarité du frein du jeu : on suppose que le jeu élève la pédale à la puissance 1 + linéarité / 100 (modèle approximatif, la formule d'EA n'est pas
     * publiée : elle dit seulement qu'une valeur plus haute rend le début de course moins sensible). La courbe envoyée est donc élevée à la puissance inverse, pour que le
     * jeu rende la courbe voulue. Les entrées et les extrémités ne bougent pas, les sorties ne descendent jamais. [p] est rendue telle quelle à 0 ou sans 11 points de 0 à 100.
     */
    fun annulerLinearite(p: List<Pair<Int, Int>>, linearite: Int): List<Pair<Int, Int>> {
        val l = linearite.coerceIn(0, LINEARITE_MAX)
        if (l == 0 || p.size != 11 || p.first().first != 0 || p.last().first != 100) return p
        val e = 1.0 / (1.0 + l / 100.0)
        var dernier = 0
        return p.mapIndexed { i, (x, y) ->
            val s = if (i == 0) 0 else if (i == 10) 100 else Math.round(100.0 * Math.pow(y.coerceIn(0, 100) / 100.0, e)).toInt().coerceIn(0, 100)
            dernier = maxOf(dernier, s)
            x to dernier
        }
    }
}

/** Plafond du frein choisi (en %), gardé dans les préférences. */
internal fun MainActivity.plafondFrein(): Int =
    getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("plafondFrein", AntiBlocage.PLAFOND_DEFAUT).coerceIn(AntiBlocage.PLAFOND_MIN, AntiBlocage.PLAFOND_MAX)

/** Vrai quand l'interrupteur « Annuler la linéarité du frein du jeu » est allumé (éteint par défaut : le modèle est approximatif). */
internal fun MainActivity.lineariteFreinActive(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("linFreinOn", false)

/** Linéarité du frein du jeu à annuler (en %), 25 par défaut comme dans le menu de F1. */
internal fun MainActivity.lineariteFrein(): Int =
    getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("linFreinJeu", AntiBlocage.LINEARITE_DEFAUT).coerceIn(0, AntiBlocage.LINEARITE_MAX)

/**
 * Courbe de L2 à envoyer quand F1 est le jeu réglé : celle des couches (ou une droite) avec le plafond du frein si le pack « Sans ABS ni antipatinage » est choisi,
 * puis avec la linéarité du jeu annulée si l'interrupteur est allumé (en dernier, car le jeu l'applique après la manette). [curve] telle quelle sinon (R2 et les autres jeux jamais touchés).
 */
internal fun MainActivity.freinDeF1(pr: Int, side: Int, curve: List<Pair<Int, Int>>?): List<Pair<Int, Int>>? {
    if (side != 0) return curve
    if (jeuDeNeutre(pr)?.id != "f1") return curve
    if (!gachetteEstLongue(0) && accordG("f1", 0) != null) return curve   // 9.5 : en course courte, le palier à 80 % de course ne serait jamais atteint
    val plafond = sansAidesF1()
    val linearite = lineariteFreinActive() && lineariteFrein() > 0
    if (!plafond && !linearite) return curve
    var c = curve ?: CurvePoints.EVEN.map { it to it }
    if (plafond) c = AntiBlocage.plafonner(c, plafondFrein())
    if (linearite) c = AntiBlocage.annulerLinearite(c, lineariteFrein())
    return c
}

/** Renvoie la courbe de L2 à la manette après un changement du plafond ou de la linéarité ; sinon le réglage attend l'activation du jeu. */
internal fun MainActivity.appliquerFreinF1(g: JeuReglage) {
    // 3.589 : les réglages déjà calculés et le cache de L2 / R2 portaient l'ancienne courbe du frein
    if (jeuReglageActif(g, scufProfile)) {
        oublierTramesPretes(); restaurerUn(MiroirL2, "courbe du frein changée"); restaurerUn(MiroirR2, "courbe du frein changée")
        planifierPrechauffe(6000L); planifierMiroir(12_000L)
    }
    if (jeuReglageActif(g, scufProfile) && layersReady(false)) {
        applyLayers()
        toast("${g.nom} : courbe du frein renvoyée à la manette")
    } else if (!scuf.ready && jeuReglageActif(g, scufProfile)) noterAttente(Attente.COUCHES)   // 13.3
    else toast("${g.nom} : réglé, appliqué à l'activation du jeu")
}

/** Curseur du plafond du frein, sous le choix du pack F1 « Sans ABS ni antipatinage ». */
internal fun MainActivity.plafondFreinVues(g: JeuReglage): List<View> = listOf(
    liveSlider("Plafond du frein (L2)", AntiBlocage.PLAFOND_MIN, AntiBlocage.PLAFOND_MAX, plafondFrein(), "%") { x ->
        getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putInt("plafondFrein", x).apply()
        appliquerFreinF1(g)
    },
    body("Le frein atteint ce niveau à 80 % de course, y reste jusqu'à 97 %, et ne monte à 100 % que sur les derniers pour cent, contre la butée : évite de t'écraser dessus. Si les roues bloquent encore, baisse le plafond ; si le freinage est trop mou, monte-le.")
)

/** Interrupteur (et curseur) qui annule la linéarité du frein du jeu, dans « Neutraliser les options du jeu » de F1. */
internal fun MainActivity.lineariteFreinVues(g: JeuReglage): List<View> {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val on = lineariteFreinActive()
    val v = mutableListOf<View>(
        switchRow("Annuler la linéarité du frein du jeu (approximatif)", on) { c ->
            prefs.edit().putBoolean("linFreinOn", c).apply()
            appliquerFreinF1(g)
            rebuildKeepScroll()
        }
    )
    if (on) v.add(liveSlider("Linéarité du frein du jeu", 0, AntiBlocage.LINEARITE_MAX, lineariteFrein(), "%") { x ->
        prefs.edit().putInt("linFreinJeu", x).apply()
        appliquerFreinF1(g)
    })
    v.add(body("F1 applique sa « Brake Linearity » (25 d'origine) au frein : plus elle est haute, moins le début de course est sensible. La manette ne peut pas la mettre à 0 dans le jeu ; cet interrupteur envoie à L2 la courbe inverse. La formule du jeu n'est pas publiée : j'ai supposé une puissance de 1 + valeur / 100, à vérifier en jeu (si le frein est trop vif au début, baisse la valeur du curseur ; trop mou, monte-la). Si tu mets « Brake Linearity » à 0 dans le menu de F1, éteins cet interrupteur : sinon la courbe serait corrigée deux fois."))
    return v
}
