package com.vonmi.manetteconfig

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class Curve(val label: String) {
    LINEAR("Linéaire"),
    DYNAMIC("Dynamique"),
    EXPO("Exponentielle"),
    SMOOTH("Douce"),
    AGGRESSIVE("Agressive"),
    SINUSOIDAL("Sinusoïdale"),
    LOGARITHMIC("Logarithmique"),
    STEPPED("Par paliers"),
    // Essais : formes non publiées par Coda, choisies pour tester. Ne pas considérer comme identiques.
    ENHANCED("Enhanced (parabole semi-cubique)"),
    ENHANCED_PLUS("Enhanced +"),
    ENHANCED_PRO("Enhanced Pro"),
    CODA("Coda"),
    XBOX_DELAYED("Xbox Delayed"),
    XBOX_INSTANT("Xbox Instant"),
    // Ajoutées en fin de liste : l'ordre sert de numéro enregistré, ne pas réordonner.
    QUARTIQUE("Quartique"),
    RACINE_CUBIQUE("Racine cubique"),
    SMOOTHERSTEP("Smootherstep"),
    // Essais 3.273 : quart de cercle, hyperbole et caténaire (formes d'essai, à valider sur la manette).
    QUART_CERCLE("Quart de cercle"),
    HYPERBOLE("Hyperbole"),
    CATENAIRE("Caténaire"),
    // Essais 3.276 : sigmoïde logistique, Rayleigh et Gauss cumulée, normalisées de 0 à 1.
    LOGISTIQUE("Logistique"),
    RAYLEIGH("Rayleigh"),
    GAUSS_CUMULEE("Gauss cumulée"),
    // Essais 3.374 : courbes de Bézier cubiques (0,0)-(1/3,p)-(2/3,q)-(1,1) à plateau central : départ vif, presque plat au milieu, montée vive à la fin.
    PLATEAU_NET("Plateau net"),
    PLATEAU_MOYEN("Plateau moyen"),
    PLATEAU_LEGER("Plateau léger"),
    // Essais 3.404, tirés de la liste des courbes : arcs de superellipse de Lamé (exposant 3 et 4, « squircle ») et courbe de Gompertz. Ajoutées en fin de liste, ne pas réordonner.
    LAME_PRECIS("Lamé précis (n=3)"),
    LAME_REACTIF("Lamé réactif (n=3)"),
    SQUIRCLE_PRECIS("Squircle précis (n=4)"),
    SQUIRCLE_REACTIF("Squircle réactif (n=4)"),
    GOMPERTZ("Gompertz"),
    // Essai 3.426 : cissoïde de Dioclès y = √(x³ / (2 − x)), de (0,0) à (1,1) : départ doux proche de l.Expo, fin plus raide (pente 2,5 à fond) ; moins douce que la quartique au début.
    CISSOIDE("Cissoïde"),
    // 3.464 : NBA 2K26, pack Finisseur au panier : début de course propre à la technique, fin de course (au-delà de 60 %) identique au tir infiniment précis (quartique)
    TIR_DEBUT_VIF("Attaque du Cercle — tir 2K26, début vif (finitions)"),
    TIR_DEBUT_MOYEN("Fausse Piste — tir 2K26, début moyen (feintes)"),
    TIR_DEBUT_DOUX("Main Froide — tir 2K26, début doux (tirs extérieurs)"),
    TIR_ARC_EN_CIEL("Arc-en-Ciel — tir 2K26, début très doux"),
    TIR_ARC_EN_CIEL_PLUS("Arc-en-Ciel+ — tir 2K26, début encore plus doux"),
    TIR_LOB("Lob — tir 2K26, le début le plus doux"),
    TIR_ULTRA_PRECIS("Ficelle — tir 2K26 ultra-précis : début plat, milieu du tir infini, fin plus fine"),
    // 3.467 : courbes hybrides, deux courbes de l'appli raccordées sans saut (début jusqu'à la jonction, fin ensuite)
    HYB_VISEE_RETOURNEMENT("Sniper Éclair — visée fine puis retournement (quartique → hyperbole)"),
    HYB_ARC("Œil de Faucon — arc : centre ultra-fin, bout posé (quartique → coda)"),
    HYB_CAMERA("Regard Fluide — caméra posée puis rapide (coda → Gauss cumulée)"),
    HYB_CAMERA_VIVE("Duelliste — suivi posé puis très vif (coda → racine cubique)"),
    HYB_DIRECTION("Pilote — direction douce puis directe (caténaire → racine cubique)"),
    HYB_DEPLACEMENT("Pas de Loup — marche contrôlée puis course franche (Xbox delayed → hyperbole)"),
    HYB_DRIBBLE("Crossover — dribble contrôlé puis explosif (smootherstep → Xbox instant)"),
    HYB_FREIN("Point de Corde — frein dosé puis appui fort (caténaire → racine cubique)"),
    HYB_ACCEL("Sortie de Virage — accélération douce puis franche (caténaire → hyperbole)"),
    // 3.477 : nouvelles hybrides pour les préréglages des jeux (sticks puis gâchettes)
    HYB_PAS_FEUTRE("Pas Feutré — déplacement lent et précis (Enhanced + → coda)"),
    HYB_RUEE("Ruée — course immédiate (hyperbole → racine cubique)"),
    HYB_TOUCHER("Toucher de Balle — conduite fine (smootherstep → Enhanced)"),
    HYB_PREMIER_PAS("Premier Pas — démarrage explosif (Rayleigh → Xbox instant)"),
    HYB_TRAJECTOIRE("Trajectoire — direction F1 très fine au centre (quartique → caténaire)"),
    HYB_CONTRE_BRAQUAGE("Contre-Braquage — direction F1 vive (caténaire → racine cubique)"),
    HYB_PASSE("Passe Millimétrée — stick droit sport précis (quart de cercle → Enhanced Pro)"),
    HYB_VISION("Vision du Jeu — stick droit sport équilibré (Enhanced → Rayleigh)"),
    HYB_GESTE("Geste Éclair — stick droit sport vif (Gauss cumulée → racine cubique)"),
    HYB_RAPPORT_DOUX("Rapport Doux — rapports F1 sans faux passage (cissoïde → Enhanced)"),
    HYB_RAPPORT("Rapport Net — rapports F1 équilibrés (logistique → coda)"),
    HYB_RAPPORT_SEC("Rapport Sec — rapports F1 instantanés (Xbox instant → hyperbole)"),
    HYB_REGARD_LOINTAIN("Regard Lointain — caméra et visée très posées (Enhanced + → quart de cercle)"),
    HYB_GARDE("Garde Haute — caméra et directions de combat équilibrées (caténaire → logistique)"),
    HYB_G_VISEE("Souffle Retenu — gâchette de visée progressive (quartique → Enhanced)"),
    HYB_G_PRECISION("Point Faible — gâchette de tir de précision (caténaire → Enhanced Pro)"),
    HYB_G_SPRINT("Foulée — gâchette de sprint / action (smootherstep → hyperbole)"),
    HYB_G_PROGRESSIF("Montée en Puissance — gâchette progressive (coda → Rayleigh)"),
    HYB_G_FREIN("Appui Frein — frein F1 (Enhanced → coda)"),
    HYB_G_TIR("Détente Sèche — gâchette vive (coda → racine cubique)"),
    HYB_G_FOND("Plein Gaz — gâchette à fond (Xbox instant → racine cubique)"),
    HYB_G_PLUIE("Piste Mouillée — accélérateur sous la pluie (quartique → Enhanced +)"),
    // 3.613 : ajoutée à la fin (les numéros enregistrés ne bougent pas)
    FLECHE_NETTE("Flèche Nette — tir à l'arc avec R2 : la flèche part dès que le doigt remonte"),
    // 3.615
    ARRET_NET("Arrêt Net — stick gauche lancé à fond : le joueur s'arrête plus tôt quand le pouce revient"),
    // 3.616
    CAMERA_NETTE("Caméra Nette — après un grand mouvement, la caméra se pose dès que le pouce revient"),
    // 3.619
    DEPART_NET("Départ Net — stick gauche au repos : la course part dès le début du geste"),
    CONDUITE("Conduite — stick gauche incliné : vitesse facile à doser"),
    // 3.620
    VOLANT("Volant — F1 en trois zones : ligne droite, virage, épingle"),
    // 3.622
    ARRET_NET_VIF("Arrêt Net rapide — FC 24, stick gauche lancé à fond : arrêt encore plus tôt"),
    // 3.623
    CAMERA_LARGE("Caméra Large — jeux d'aventure : zone lente élargie pour regarder autour"),
    VISEE_LARGE("Visée Large — jeux d'aventure : le viseur suit dès les petits gestes"),
    // 3.624
    FREIN_LARGE("Frein Large — F1 : freinage moyen à fort étalé, sans saut"),
    ACCEL_LARGE("Accélérateur Large — F1 : début étalé contre le patinage"),
    // 3.625
    DISCRETE_LARGE("Pas Discret — marche lente qui répond dès le début"),
    VOLANT_PLUIE("Volant Pluie — F1 mouillée : direction douce qui répond dès le début"),
    FREIN_PLUIE("Frein Pluie — F1 mouillée : freinage doux et étalé"),
    ACCEL_PLUIE("Accélérateur Pluie — F1 mouillée : puissance très progressive"),
    // 3.628
    LARGE("Large — stick gauche : départ immédiat, vitesse facile à doser, pleine vitesse au bord"),
    ARRET_LARGE("Arrêt Large — stick gauche lancé à fond : coupe entre 50 et 70 % de course"),
    // 3.629
    LACHER_IMMEDIAT("Lâcher Immédiat — stick droit tenu à fond : vu lâché dès que le pouce quitte le bord"),
    // 4.8
    DEPART_OR_NBA("Courbe d'or — NBA 2K26, stick gauche : tes départs les plus rapides"),
    DEPART_OR_FC24("Courbe d'or — FC 24, stick gauche : tes départs les plus rapides"),
    // 5.48
    QUART_NET("Quart Net — stick droit : au bord dès 55 % de course, pour les gestes tournants");

    fun apply(x: Float): Float = when (this) {
        LINEAR -> x
        DYNAMIC -> x * x * (3f - 2f * x)
        EXPO -> x * x
        SMOOTH -> x * x * x
        AGGRESSIVE -> sqrt(x)
        SINUSOIDAL -> sin(x * PI.toFloat() / 2f)
        LOGARITHMIC -> ln(1f + LOG_K * x) / ln(1f + LOG_K)
        STEPPED -> floor(x * STEPS) / STEPS
        ENHANCED -> x * sqrt(x)
        ENHANCED_PLUS -> x * x * sqrt(x)
        ENHANCED_PRO -> 0.5f * x + 0.5f * x.toDouble().pow(2.5).toFloat()
        CODA -> 0.5f * x + 0.5f * x * x * (3f - 2f * x)
        XBOX_DELAYED -> x.toDouble().pow(1.8).toFloat()
        XBOX_INSTANT -> minOf(1f, x * 1.5f)
        QUARTIQUE -> x * x * x * x
        RACINE_CUBIQUE -> x.toDouble().pow(1.0 / 3.0).toFloat()
        SMOOTHERSTEP -> x * x * x * (x * (6f * x - 15f) + 10f)
        QUART_CERCLE -> 1f - sqrt(1f - x * x)
        HYPERBOLE -> 1.5f * x / (x + 0.5f)
        CATENAIRE -> (cosh(2.0 * x.toDouble()) - 1.0).toFloat() / 2.7622f
        LOGISTIQUE -> (1f / (1f + exp(-8f * (x - 0.5f))) - 0.0179862f) / 0.9640276f
        RAYLEIGH -> (1f - exp(-2f * x * x)) / 0.8646647f
        GAUSS_CUMULEE -> erfApprox(x / (0.3f * sqrt(2f))) / erfApprox(1f / (0.3f * sqrt(2f)))
        PLATEAU_NET -> bezier(x, 1.0f, 0.10f)
        PLATEAU_MOYEN -> bezier(x, 0.8f, 0.30f)
        PLATEAU_LEGER -> bezier(x, 0.6f, 0.40f)
        LAME_PRECIS -> lame(x, 3.0)
        LAME_REACTIF -> 1f - lame(1f - x, 3.0)
        SQUIRCLE_PRECIS -> lame(x, 4.0)
        SQUIRCLE_REACTIF -> 1f - lame(1f - x, 4.0)
        GOMPERTZ -> gompertz(x)
        CISSOIDE -> sqrt(x * x * x / (2f - x))
        TIR_DEBUT_VIF -> tirHybride(x, 1.5f)
        TIR_DEBUT_MOYEN -> tirHybride(x, 2.5f)
        TIR_DEBUT_DOUX -> tirHybride(x, 6f)
        TIR_ARC_EN_CIEL -> tirHybride(x, 9f)
        TIR_ARC_EN_CIEL_PLUS -> tirHybride(x, 14f)
        FLECHE_NETTE -> flecheNette(x)
        ARRET_NET -> arretNet(x)
        ARRET_NET_VIF -> arretNet(x, 0.45f, 0.70f)
        CAMERA_NETTE -> cameraNette(x)
        DEPART_NET -> departNet(x)
        CONDUITE -> conduite(x)
        VOLANT -> if (SourisStick.volant) x.coerceIn(0f, 1f) else volantTroisZones(x)   // 30.6
        CAMERA_LARGE -> CAMERA_EXPLORATION.y(x)
        VISEE_LARGE -> CAMERA_VISEE.y(x)
        FREIN_LARGE -> PEDALE_FREIN.y(x)
        ACCEL_LARGE -> PEDALE_ACCEL.y(x)
        DISCRETE_LARGE -> MARCHE_DISCRETE.y(x)
        VOLANT_PLUIE -> PLUIE_VOLANT.y(x)
        FREIN_PLUIE -> PLUIE_FREIN.y(x)
        ACCEL_PLUIE -> PLUIE_ACCEL.y(x)
        LARGE -> COURBE_LARGE.y(x)
        DEPART_OR_NBA -> COURBE_OR_NBA.y(x)
        DEPART_OR_FC24 -> COURBE_OR_FC24.y(x)
        LACHER_IMMEDIAT -> lacherImmediat(x)
        QUART_NET -> if (x >= 0.55f) 1f else COURBE_QUART.y(x)
        ARRET_LARGE -> arretNet(x, 0.50f, 0.70f)
        TIR_LOB -> tirHybride(x, 20f)
        TIR_ULTRA_PRECIS -> tirUltraPrecis(x)
        HYB_VISEE_RETOURNEMENT -> hybride(x, QUARTIQUE, HYPERBOLE, 0.60f, 0.15f)
        HYB_ARC -> hybride(x, QUARTIQUE, CODA, 0.55f, 0.12f)
        HYB_CAMERA -> hybride(x, CODA, GAUSS_CUMULEE, 0.55f, 0.35f)
        HYB_CAMERA_VIVE -> hybride(x, CODA, RACINE_CUBIQUE, 0.30f, 0.30f)
        HYB_DIRECTION -> hybride(x, CATENAIRE, RACINE_CUBIQUE, 0.60f, 0.30f)
        HYB_DEPLACEMENT -> hybride(x, XBOX_DELAYED, HYPERBOLE, 0.50f, 0.30f)
        HYB_DRIBBLE -> hybride(x, SMOOTHERSTEP, XBOX_INSTANT, 0.50f, 0.40f)
        HYB_FREIN -> hybride(x, CATENAIRE, RACINE_CUBIQUE, 0.70f, 0.35f)
        HYB_ACCEL -> hybride(x, CATENAIRE, HYPERBOLE, 0.50f, 0.20f)
        HYB_PAS_FEUTRE -> hybride(x, ENHANCED_PLUS, CODA, 0.50f, 0.18f)
        HYB_RUEE -> hybride(x, HYPERBOLE, RACINE_CUBIQUE, 0.25f, 0.55f)
        HYB_TOUCHER -> hybride(x, SMOOTHERSTEP, ENHANCED, 0.45f, 0.22f)
        HYB_PREMIER_PAS -> hybride(x, RAYLEIGH, XBOX_INSTANT, 0.20f, 0.50f)
        HYB_TRAJECTOIRE -> hybride(x, QUARTIQUE, CATENAIRE, 0.40f, 0.08f)
        HYB_CONTRE_BRAQUAGE -> hybride(x, CATENAIRE, RACINE_CUBIQUE, 0.25f, 0.20f)
        HYB_PASSE -> hybride(x, QUART_CERCLE, ENHANCED_PRO, 0.50f, 0.10f)
        HYB_VISION -> hybride(x, ENHANCED, RAYLEIGH, 0.40f, 0.30f)
        HYB_GESTE -> hybride(x, GAUSS_CUMULEE, RACINE_CUBIQUE, 0.35f, 0.55f)
        HYB_RAPPORT_DOUX -> hybride(x, CISSOIDE, ENHANCED, 0.50f, 0.15f)
        HYB_RAPPORT -> hybride(x, LOGISTIQUE, CODA, 0.50f, 0.45f)
        HYB_RAPPORT_SEC -> hybride(x, XBOX_INSTANT, HYPERBOLE, 0.30f, 0.60f)
        HYB_REGARD_LOINTAIN -> hybride(x, ENHANCED_PLUS, QUART_CERCLE, 0.60f, 0.20f)
        HYB_GARDE -> hybride(x, CATENAIRE, LOGISTIQUE, 0.35f, 0.25f)
        HYB_G_VISEE -> hybride(x, QUARTIQUE, ENHANCED, 0.50f, 0.15f)
        HYB_G_PRECISION -> hybride(x, CATENAIRE, ENHANCED_PRO, 0.45f, 0.20f)
        HYB_G_SPRINT -> hybride(x, SMOOTHERSTEP, HYPERBOLE, 0.40f, 0.30f)
        HYB_G_PROGRESSIF -> hybride(x, CODA, RAYLEIGH, 0.40f, 0.30f)
        HYB_G_FREIN -> hybride(x, ENHANCED, CODA, 0.40f, 0.25f)
        HYB_G_TIR -> hybride(x, CODA, RACINE_CUBIQUE, 0.30f, 0.40f)
        HYB_G_FOND -> hybride(x, XBOX_INSTANT, RACINE_CUBIQUE, 0.20f, 0.70f)
        HYB_G_PLUIE -> hybride(x, QUARTIQUE, ENHANCED_PLUS, 0.60f, 0.10f)
    }

    /** Courbe hybride : la courbe a sur [0, j], ramenée pour arriver à v en j, puis la courbe b sur [j, 1], ramenée de v à 1. Continue et croissante. */
    private fun hybride(x: Float, a: Curve, b: Curve, j: Float, v: Float): Float =
        if (x < j) v * a.apply(x / j) else v + (1f - v) * b.apply((x - j) / (1f - j))

    private companion object {
        /**
         * Tir ultra-précis (3.472), trois morceaux raccordés sans saut : 0–40 % plus plat que la quartique, 40–80 % exactement la quartique,
         * 80–100 % une arrivée (Hermite cubique) qui part avec la pente de la quartique et finit avec une pente de 1,5 au lieu de 4 : plus de finesse au bout.
         */
        /** 3.619 : 20 % de sortie dès 15 % de course, puis presque droite. */
        fun departNet(x: Float): Float = when {
            x <= 0.06f -> 0.5f * x
            x <= 0.15f -> 0.03f + 0.17f * (x - 0.06f) / 0.09f
            else -> 0.20f + 0.80f * ((x - 0.15f) / 0.85f).pow(1.1f)
        }
        /** 3.619 : plus douce que le départ au milieu (un tiers de sortie à mi-course), sans zone morte. */
        fun conduite(x: Float): Float = if (x <= 0.1f) 0.3f * x else 0.03f + 0.97f * ((x - 0.1f) / 0.9f).pow(1.35f)
        /** 3.616 : fine jusqu'à la moitié de la course (18 % au plus), à fond dès 80 %. */
        fun cameraNette(x: Float): Float = when {
            x <= 0.5f -> 0.18f * (x / 0.5f).pow(1.5f)
            x >= 0.8f -> 1f
            else -> { val t = (x - 0.5f) / 0.3f; 0.18f + 0.82f * t * t * (3f - 2f * t) }
        }
        /** 3.615 : presque rien jusqu'à 35 % de course, à fond dès 60 %. */
        fun arretNet(x: Float, bas: Float = 0.35f, haut: Float = 0.60f): Float = when {
            x <= bas -> 0.05f * (x / bas).pow(2f)
            x >= haut -> 1f
            else -> { val t = (x - bas) / (haut - bas); 0.05f + 0.95f * t * t * (3f - 2f * t) }
        }
        /** 3.613 : presque rien jusqu'à 18 % de course, à fond dès 32 %. */
        fun flecheNette(x: Float): Float = when {
            x <= 0.18f -> 0.03f * (x / 0.18f).pow(3f)
            x >= 0.32f -> 1f
            else -> { val t = (x - 0.18f) / 0.14f; 0.03f + 0.97f * t * t * (3f - 2f * t) }
        }
        fun tirUltraPrecis(x: Float): Float {
            val a = 0.4f; val b = 0.8f
            return when {
                x < a -> (a * a * a * a) * (x / a).pow(6f)
                x <= b -> x * x * x * x
                else -> {
                    val h = 1f - b; val t = (x - b) / h
                    val y0 = b * b * b * b; val m0 = 4f * b * b * b; val y1 = 1f; val m1 = 1.5f
                    val t2 = t * t; val t3 = t2 * t
                    (2 * t3 - 3 * t2 + 1) * y0 + (t3 - 2 * t2 + t) * h * m0 + (-2 * t3 + 3 * t2) * y1 + (t3 - t2) * h * m1
                }
            }
        }
        /** Jonction des courbes de tir de 2K26 : au-delà, exactement la quartique du tir infiniment précis. */
        const val JONCTION_TIR = 0.6f
        /** Début de course x ↦ q(j)·(x/j)^p, qui rejoint la quartique q(x) = x⁴ en j sans saut ; p < 4 = début plus vif, p > 4 = plus doux. */
        fun tirHybride(x: Float, p: Float): Float {
            val j = JONCTION_TIR
            return if (x >= j) x * x * x * x else (j * j * j * j) * (x / j).pow(p)
        }
        /** Bézier cubique de (0,0) à (1,1) dont les points de contrôle sont (1/3, p) et (2/3, q) : y est alors un polynôme de x, croissant tant que p et q sont entre 0 et 1. */
        fun bezier(x: Float, p: Float, q: Float): Float {
            val u = 1f - x
            return 3f * u * u * x * p + 3f * u * x * x * q + x * x * x
        }

        /** Arc de superellipse de Lamé d'exposant n, de (0,0) à (1,1) : part à plat et finit à la verticale (n = 2 : le quart de cercle). Sa symétrique 1 − lame(1 − x) part à la verticale et finit à plat. */
        fun lame(x: Float, n: Double): Float = (1.0 - (1.0 - x.toDouble().pow(n)).coerceAtLeast(0.0).pow(1.0 / n)).toFloat()

        /** Courbe de Gompertz exp(−5·exp(−5x)) ramenée de 0 à 1 : montée rapide au milieu, longue saturation ensuite. */
        fun gompertz(x: Float): Float {
            fun g(t: Float) = exp(-5f * exp(-5f * t))
            return (g(x) - g(0f)) / (g(1f) - g(0f))
        }

        /** Fonction d'erreur (approximation d'Abramowitz et Stegun, précision ~1e-7). */
        fun erfApprox(z: Float): Float {
            val t = 1.0 / (1.0 + 0.3275911 * kotlin.math.abs(z))
            val poly = t * (0.254829592 + t * (-0.284496736 + t * (1.421413741 + t * (-1.453152027 + t * 1.061405429))))
            val r = (1.0 - poly * exp(-(z * z).toDouble())).toFloat()
            return if (z < 0f) -r else r
        }
        const val LOG_K = 9f
        const val STEPS = 5f
    }
}

/**
 * Courbes de l'application officielle SCUF, retirées en 3.403 : plus proposées nulle part (listes, couches, préréglages, packs).
 * Elles restent dans l'énumération seulement pour que les numéros enregistrés ne bougent pas ; LINEAR sert encore de « aucune courbe » en interne.
 */
internal val COURBES_RETIREES: Set<Curve> = setOf(Curve.LINEAR, Curve.EXPO, Curve.AGGRESSIVE)

/** Courbes proposées dans toutes les listes, dans l'ordre des numéros enregistrés. */
internal val COURBES: List<Curve> = Curve.values().filter { it !in COURBES_RETIREES }

/**
 * Courbe qui prend la place d'une courbe retirée dans les réglages déjà enregistrés : la plus proche des courbes gardées (écart moyen sur 101 points).
 * Une courbe gardée se remplace elle-même.
 */
internal fun Curve.remplacante(): Curve = when (this) {
    Curve.LINEAR -> Curve.CODA
    Curve.EXPO -> Curve.CISSOIDE   // la plus proche de x² depuis la 3.427 (avant : Xbox Delayed)
    Curve.AGGRESSIVE -> Curve.LOGARITHMIC
    else -> this
}

/** Courbe d'un numéro enregistré (numéro d'énumération) ; une courbe retirée est remplacée par la plus proche. */
internal fun courbeEnregistree(numero: Int): Curve = Curve.values()[numero.coerceIn(0, Curve.values().size - 1)].remplacante()

enum class TriggerMode(val label: String) {
    FULL("Course complète"),
    SHORT("Course courte (comme gâchette bloquée)"),
    HAIR("Déclenchement instantané");
}

/** Palettes et boutons supplémentaires de la manette. */
val PADDLES = linkedMapOf(
    "P1" to "Palette 1 (arrière gauche ext.)",
    "P2" to "Palette 2 (arrière gauche int.)",
    "P3" to "Palette 3 (arrière droite int.)",
    "P4" to "Palette 4 (arrière droite ext.)",
    "SAXL" to "SAX gauche",
    "SAXR" to "SAX droit",
    "G1" to "Touche G1",
    "G2" to "Touche G2"
)

val TARGETS = listOf(
    "Aucune", "Croix", "Rond", "Carré", "Triangle",
    "L1", "R1", "L2", "R2", "L3", "R3",
    "Haut", "Bas", "Gauche", "Droite", "Options", "Create"
)

data class Profile(
    var name: String,
    var leftDeadzone: Int = 8,
    var rightDeadzone: Int = 8,
    var leftAxial: Boolean = false,
    var rightAxial: Boolean = false,
    var leftPenta: Boolean = false,
    var rightPenta: Boolean = false,
    var leftSensitivity: Int = 100,
    var rightSensitivity: Int = 100,
    var leftCurve: Curve = Curve.LINEAR,
    var rightCurve: Curve = Curve.LINEAR,
    var invertLeftY: Boolean = false,
    var invertRightY: Boolean = false,
    var l2Mode: TriggerMode = TriggerMode.FULL,
    var r2Mode: TriggerMode = TriggerMode.FULL,
    var l2Threshold: Int = 5,
    var r2Threshold: Int = 5,
    var vibration: Int = 100,
    val paddles: MutableMap<String, String> = PADDLES.keys.associateWith { "Aucune" }.toMutableMap()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("leftDeadzone", leftDeadzone); put("rightDeadzone", rightDeadzone)
        put("leftAxial", leftAxial); put("rightAxial", rightAxial)
        put("leftPenta", leftPenta); put("rightPenta", rightPenta)
        put("leftSensitivity", leftSensitivity); put("rightSensitivity", rightSensitivity)
        put("leftCurve", leftCurve.name); put("rightCurve", rightCurve.name)
        put("invertLeftY", invertLeftY); put("invertRightY", invertRightY)
        put("l2Mode", l2Mode.name); put("r2Mode", r2Mode.name)
        put("l2Threshold", l2Threshold); put("r2Threshold", r2Threshold)
        put("vibration", vibration)
        put("paddles", JSONObject(paddles.toMap()))
    }


    companion object {
        fun fromJson(o: JSONObject): Profile {
            val p = Profile(o.optString("name", "Profil"))
            p.leftDeadzone = o.optInt("leftDeadzone", 8)
            p.rightDeadzone = o.optInt("rightDeadzone", 8)
            p.leftAxial = o.optBoolean("leftAxial", false); p.rightAxial = o.optBoolean("rightAxial", false)
            p.leftPenta = o.optBoolean("leftPenta", false); p.rightPenta = o.optBoolean("rightPenta", false)
            p.leftSensitivity = o.optInt("leftSensitivity", 100)
            p.rightSensitivity = o.optInt("rightSensitivity", 100)
            p.leftCurve = enumOr(o.optString("leftCurve"), Curve.LINEAR)
            p.rightCurve = enumOr(o.optString("rightCurve"), Curve.LINEAR)
            p.invertLeftY = o.optBoolean("invertLeftY")
            p.invertRightY = o.optBoolean("invertRightY")
            p.l2Mode = enumOr(o.optString("l2Mode"), TriggerMode.FULL)
            p.r2Mode = enumOr(o.optString("r2Mode"), TriggerMode.FULL)
            p.l2Threshold = o.optInt("l2Threshold", 5)
            p.r2Threshold = o.optInt("r2Threshold", 5)
            p.vibration = o.optInt("vibration", 100)
            o.optJSONObject("paddles")?.let { pj ->
                for (k in PADDLES.keys) {
                    val v = pj.optString(k, "Aucune")
                    p.paddles[k] = if (v in TARGETS) v else "Aucune"
                }
            }
            return p
        }

        private inline fun <reified T : Enum<T>> enumOr(name: String, def: T): T =
            enumValues<T>().firstOrNull { it.name == name } ?: def
    }
}

/** Calcul de la sortie d'un joystick selon zone morte / courbe / sensibilité. */
fun processStick(x: Float, y: Float, deadzonePct: Int, sensPct: Int, curve: Curve, invertY: Boolean): Pair<Float, Float> {
    val yy = if (invertY) -y else y
    val mag = hypot(x, yy).coerceAtMost(1f)
    val dz = deadzonePct / 100f
    if (mag <= dz || mag == 0f) return 0f to 0f
    val n = ((mag - dz) / (1f - dz)).coerceIn(0f, 1f)
    val out = (curve.apply(n) * sensPct / 100f).coerceIn(0f, 1f)
    return (x / mag * out) to (yy / mag * out)
}

/** Zone morte axiale : chaque axe est traité séparément (haut-bas, gauche-droite). Ne passe pas par la manette, seulement par le calcul de l'appli. */
fun axialDeadzone(v: Float, deadzonePct: Int): Float {
    val dz = deadzonePct / 100f
    val a = kotlin.math.abs(v)
    if (a <= dz) return 0f
    val n = ((a - dz) / (1f - dz)).coerceIn(0f, 1f)
    return if (v < 0f) -n else n
}

/** Stick avec zone morte axiale, puis courbe radiale. */
fun processStickAxial(x: Float, y: Float, deadzonePct: Int, sensPct: Int, curve: Curve, invertY: Boolean): Pair<Float, Float> {
    val yy = if (invertY) -y else y
    val ax = axialDeadzone(x, deadzonePct)
    val ay = axialDeadzone(yy, deadzonePct)
    val mag = hypot(ax, ay).coerceAtMost(1f)
    if (mag == 0f) return 0f to 0f
    val out = (curve.apply(mag) * sensPct / 100f).coerceIn(0f, 1f)
    return (ax / mag * out) to (ay / mag * out)
}

/** Zone morte en forme de pentagone (sommets à la distance de la zone morte). Calcul de l'appli seulement. */
fun processStickPenta(x: Float, y: Float, deadzonePct: Int, sensPct: Int, curve: Curve, invertY: Boolean): Pair<Float, Float> {
    val yy = if (invertY) -y else y
    val mag = hypot(x, yy).coerceAtMost(1f)
    if (mag == 0f) return 0f to 0f
    val dz = deadzonePct / 100f
    val theta = atan2(yy, x).toDouble()
    val step = 2.0 * PI / 5.0
    val tm = ((theta % step) + step) % step
    val t = tm - step / 2.0
    // Distance du bord du pentagone dans cette direction : au milieu d'un côté, plus près que le sommet
    val bord = (dz * kotlin.math.cos(PI / 5.0) / kotlin.math.cos(t)).toFloat()
    if (mag <= bord) return 0f to 0f
    val n = ((mag - bord) / (1f - bord)).coerceIn(0f, 1f)
    val out = (curve.apply(n) * sensPct / 100f).coerceIn(0f, 1f)
    return (cos(theta).toFloat() * out) to (kotlin.math.sin(theta).toFloat() * out)
}

fun curveValue(n: Float, deadzonePct: Int, sensPct: Int, curve: Curve): Float {
    val dz = deadzonePct / 100f
    if (n <= dz) return 0f
    val v = ((n - dz) / (1f - dz)).coerceIn(0f, 1f)
    return (curve.apply(v) * sensPct / 100f).coerceIn(0f, 1f)
}

fun processTrigger(v: Float, mode: TriggerMode, thresholdPct: Int): Float {
    val t = thresholdPct / 100f
    if (v <= t) return 0f
    return when (mode) {
        TriggerMode.FULL -> ((v - t) / (1f - t)).coerceIn(0f, 1f)
        TriggerMode.SHORT -> ((v - t) / (0.5f - t).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
        TriggerMode.HAIR -> 1f
    }
}

class ProfileStore(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("profiles", Context.MODE_PRIVATE)
    val profiles = mutableListOf<Profile>()
    var activeIndex = 0

    init {
        val raw = prefs.getString("list", null)
        if (raw != null) {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) profiles.add(Profile.fromJson(arr.getJSONObject(i)))
            } catch (e: Exception) { Erreurs.noter(e); prefs.edit().putString("listeIllisible", raw).apply() }   // 6.0 : l'original est gardé, il n'est plus écrasé
        }
        if (profiles.isEmpty()) profiles.add(Profile("Profil 1"))
        activeIndex = prefs.getInt("active", 0).coerceIn(0, profiles.size - 1)
    }

    val active: Profile get() = profiles[activeIndex]

    fun save() {
        val arr = JSONArray()
        profiles.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("list", arr.toString()).putInt("active", activeIndex).apply()
    }
}
