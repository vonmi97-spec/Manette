package com.vonmi.manetteconfig

import android.app.Activity
import android.app.AlertDialog
import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.input.InputManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject

// Tables de réglages (sticks, packs, sensibilités, courses…).

internal val TITRES = listOf("Jouer", "Touches", "Joysticks", "Gâchettes", "Mes jeux", "Connexion et sauvegardes", "Avancé", "Automatismes", "Bilan", "Courbes", "Bilan", "Avancé", "Modes et zones du jeu", "Santé des sticks", "L'œil", "Chrono télé", "Labo", "Le jeu vous parle", "Arbitre des tirs", "Il regarde le jeu", "Votre double", "Duel d'amis", "Ce que l'adversaire sait", "Livre des techniques", "Mes trophées", "La session du soir", "Mon compte PlayStation", "Confidentialité", "Quêtes secondaires", "Ce soir")

internal val LAYER_CODES = listOf(0x63, 0x65, 0x11, 0x13, 0x15)

internal val ULTRA_RAIDE = listOf(0 to 60, 1 to 100, 2 to 100, 3 to 100, 5 to 100, 8 to 100, 12 to 100, 20 to 100, 40 to 100, 70 to 100, 100 to 100)

internal val TRES_RAIDE = listOf(0 to 25, 1 to 100, 2 to 100, 3 to 100, 5 to 100, 8 to 100, 12 to 100, 20 to 100, 40 to 100, 70 to 100, 100 to 100)

internal val NEUTRE_CATS = listOf("zones", "courbe", "anti")

internal val FORMES = arrayOf("Cercle", "Carré arrondi", "Carré")

internal val COURSES = listOf(
    "💥 Instantanée — 100 % à 1 %" to 1,
    "⚡ Gâchette ultra courte — 100 % à 2 %" to 2,
    "Ultra-courte — 100 % à 5 %" to 5,
    "Très courte — 100 % à 10 %" to 10,
    "Quart de course — 100 % à 25 %" to 25,
    "Demi-course — 100 % à 50 %" to 50,
    "Trois quarts — 100 % à 75 %" to 75,
    "Course complète — progressive" to 100,
    "🎯 Gâchette longue — réagit au toucher, 100 % à 90 %" to CurvePoints.LONGUE,
    "🏔️ Gâchette ultra longue — réagit au toucher, 100 % au fond" to CurvePoints.ULTRA_LONGUE
)

internal val ORIENTATIONS = listOf("Automatique", "Portrait", "Paysage")

internal val BOUTONS_STANDARD = listOf("Croix", "Rond", "Carré", "Triangle", "Haut", "Bas", "Gauche", "Droite",
    "L1", "R1", "L2", "R2", "L3", "R3", "Options", "Create")

internal val MODIFS = listOf("Ctrl" to 0xE0, "Shift" to 0xE1, "Alt" to 0xE2, "Win" to 0xE3)

internal val TOUCHES_CLAVIER: List<Pair<String, Int>> =
    ('A'..'Z').mapIndexed { i, c -> c.toString() to 0x04 + i } +
    ('1'..'9').mapIndexed { i, c -> c.toString() to 0x1E + i } + listOf("0" to 0x27) +
    (1..12).map { "F$it" to 0x3A + it - 1 } +
    listOf("Entrée" to 0x28, "Échap" to 0x29, "Retour arrière" to 0x2A, "Tab" to 0x2B, "Espace" to 0x2C,
        "Flèche droite" to 0x4F, "Flèche gauche" to 0x50, "Flèche bas" to 0x51, "Flèche haut" to 0x52)

internal val BLOCS_ZONES = listOf(0x11 to 0, 0x11 to 1, 0x15 to 0, 0x15 to 1)

internal val OUT_CHOICES = arrayOf("Croix", "Rond", "Carré", "Triangle", "L1", "R1", "L2", "R2", "L3", "R3",
    "Haut", "Bas", "Gauche", "Droite", "Options", "Create", "PS", "Pavé tactile", "Muet", "Désactivé")

internal val IN_CHOICES = arrayOf("Palette P1 (gauche ext.)", "Palette P2 (gauche int.)", "Palette P3 (droite int.)",
    "Palette P4 (droite ext.)", "SAX gauche", "SAX droit", "Touche G1", "Touche G2", "Touche G3", "Touche G4", "Touche G5",
    "Bouton de profil", "Autre")

internal val TRIG_MODES = arrayOf("Linéaire", "Course courte (100 % à mi-course)", "Instantanée (hair trigger)", "Progressive (précise au début)")

/** Réglages précis qui ne changent jamais d'action tout seuls (« jeu|stick|réglage ») et dont les menus restent vides : les capuchons du stick droit de 2K26 (le tir ultra et infiniment précis ont leurs menus remplis, voir TirInfiniPrecis.reglesDe). */
internal val REGLAGES_SANS_REGLES = setOf("nba2k26|1|cap_concave", "nba2k26|1|cap_dome", "nba2k26|1|cap_creux", "f1|0|${VolantF1.REGLAGE}", "f1|0|${VolantF1.REGLAGE_PLUIE}")   // 3.620 : le volant garde une seule courbe

/** Rôle de chaque stick dans chaque jeu (d'après les noms des réglages), pour nommer les réglages créés. */
internal val ROLES_STICK = mapOf(
    "fc24|0" to "Dribble / déplacement", "fc24|1" to "Feintes", "f1|0" to "Direction", "f1|1" to "Rapports",
    "dav|0" to "Déplacement", "dav|1" to "Caméra", "w3|0" to "Déplacement", "w3|1" to "Caméra",
    "nba2k26|0" to "Dribble / défense", "nba2k26|1" to "Tir / feinte", "swo|0" to "Déplacement", "swo|1" to "Caméra",
    "horizon|0" to "Déplacement", "horizon|1" to "Caméra",
    "cp2077|0" to "Déplacement / conduite", "cp2077|1" to "Visée / caméra",
    "kcd2|0" to "Déplacement / cheval", "kcd2|1" to "Caméra / direction d'attaque",
    "got|0" to "Déplacement / cheval", "got|1" to "Caméra / posture / arc",
    "wolong|0" to "Déplacement", "wolong|1" to "Caméra / cible / visée", "banishers|0" to "Déplacement", "banishers|1" to "Caméra / fusil"
)

/** Courbes des quatre couches tant que rien n'est enregistré : les remplaçantes des anciennes Agressive, Douce, Linéaire, Linéaire (les deux dernières couches sont coupées par défaut). */
internal val COUCHES_DEFAUT = intArrayOf(Curve.AGGRESSIVE.remplacante().ordinal, Curve.SMOOTH.ordinal, Curve.LINEAR.remplacante().ordinal, Curve.LINEAR.remplacante().ordinal)

/** Nombre de courbes de l'énumération en 3.402 et avant : la liste des préréglages les comptait toutes. Fixe, même quand des courbes sont ajoutées à la fin. */
internal const val NB_COURBES_AVANT_RETRAIT = 26

/** Nombre de courbes proposées en 3.403, quand la position de la liste a été enregistrée sans en noter le nombre. */
internal const val NB_COURBES_PROPOSEES_403 = 23

/**
 * Position d'une ligne de la liste des préréglages telle qu'elle était enregistrée avant la 3.403 (toutes les courbes, puis « Personnalisé », puis les ★)
 * dans la liste d'aujourd'hui (seulement les courbes proposées, puis la ligne cachée « courbe modifiée », puis les ★).
 * Une courbe retirée passe à sa remplaçante ; les modes de gâchette qui précèdent les formes ne bougent pas.
 */
internal fun positionApresRetrait(stick: Boolean, ancienne: Int): Int {
    val debut = if (stick) 0 else TRIG_MODES.size
    val finAnciennes = debut + NB_COURBES_AVANT_RETRAIT
    return when {
        ancienne < debut -> ancienne
        ancienne < finAnciennes -> debut + COURBES.indexOf(Curve.values()[ancienne - debut].remplacante())
        else -> debut + COURBES.size + (ancienne - finAnciennes)
    }
}

/**
 * Position enregistrée quand la liste proposait [nbEnregistre] courbes, dans la liste d'aujourd'hui : les courbes sont ajoutées à la fin, donc seules la ligne cachée
 * et les ★ qui suivent les courbes se décalent (des courbes ajoutées depuis).
 */
internal fun positionApresAjout(stick: Boolean, position: Int, nbEnregistre: Int): Int {
    val debut = if (stick) 0 else TRIG_MODES.size
    // 3.609 : des courbes ont aussi été retirées de la fin de la liste : leur place devient la ligne cachée « courbe modifiée »
    return if (position >= debut + nbEnregistre) position + (COURBES.size - nbEnregistre) else minOf(position, debut + COURBES.size)
}

/** Poids (23 formes dans l'ordre de Curve, STEPPED à 0) : moyenne pondérée qui se rapproche de chaque objectif. Calculés par simulation, à vérifier sur la manette. Les courbes retirées ont un poids nul (celui d'Exponentielle est passé à Xbox Delayed, celui d'Agressive à Logarithmique). */
internal val MELANGE_POIDS: Map<String, DoubleArray> = mapOf(
    "precis" to doubleArrayOf(0.0, 0.1002, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.8842, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0157, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
    "equilibre" to doubleArrayOf(0.0, 0.0747, 0.0, 0.0054, 0.0, 0.0, 0.2385, 0.0, 0.0009, 0.0247, 0.0113, 0.0363, 0.0479, 0.0, 0.0272, 0.0225, 0.3321, 0.0455, 0.0, 0.017, 0.0, 0.116, 0.0),
    "reactif" to doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.6145, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.1143, 0.0, 0.0, 0.1501, 0.0, 0.0706, 0.0, 0.0504)
)

internal val RESUMES_PACKS = mapOf(
    "dav|complet" to "pack unique pour Dragon Age: The Veilguard : Guerrier, Voleur, Mage et changement de cible réunis. Caméra vive ; L2 ouvre la roue au moindre appui avec une caméra précise ; R2 attaque ou tire, avec une visée équilibrée ; coup rapide au stick droit = cible suivante. L'appli règle seulement les courbes : c'est le jeu qui choisit l'action.",
    "w3|complet" to "pack unique pour The Witcher 3 : épée, signes et cheval réunis. Déplacement et caméra vifs ; L2 (parade) rend tout précis ; R2 (signes) équilibre ; R2 tenue longtemps = caméra à cheval. L'appli règle seulement les courbes : c'est le jeu qui choisit l'action.",
    "swo|complet" to "pack unique pour Star Wars Outlaws : blaster, infiltration et speeder réunis. Vif par défaut ; L2 = visée et infiltration, précis ; R2 seule = speeder ; L2 + R2 = tir en visant. L'appli règle seulement les courbes : c'est le jeu qui choisit l'action.",
    "horizon|complet" to "pack unique pour Horizon Forbidden West : arc, mêlée et exploration réunis. Vif par défaut ; L2 = arc, précis ; R2 = attaque ; stick gauche à fond = monture, relâché = escalade. L'appli règle seulement les courbes : c'est le jeu qui choisit l'action.",
    "cp2077|complet" to "pack unique pour Cyberpunk 2077 : fusillade, piratage et conduite réunis. Vif par défaut ; L2 = visée précise ; R2 seule = conduite ; L2 + R2 = tir en visant. L'appli règle seulement les courbes : c'est le jeu qui choisit l'action.",
    "kcd2|complet" to "pack unique pour Kingdom Come: Deliverance 2 : épée, arc et infiltration réunis. Déplacement posé, caméra vive pour choisir la direction d'attaque ; L2 = parade, arc ou infiltration, précis. L'appli règle seulement les courbes : c'est le jeu qui choisit l'action.",
    "got|complet" to "pack unique pour Ghost of Tsushima : toutes les postures réunies. Déplacement vif, caméra équilibrée ; L2 = arc, précis ; chaque posture a sa place dans les changements automatiques. L'appli règle seulement les courbes : c'est le jeu qui choisit l'action.",
    "wolong|complet" to "pack unique pour Wo Long: Fallen Dynasty : armes, sorts et tir réunis. Déplacement posé, caméra vive en combat ; L2 = visée, précis ; R2 = sorts et tir, réponse rapide. L'appli règle seulement les courbes : c'est le jeu qui choisit l'action.",
    "banishers|complet" to "pack unique pour Banishers: Ghosts of New Eden : Red, Antea et le fusil réunis. Déplacement posé, caméra vive en combat ; L2 = fusil, précis ; R2 = attaque lourde ou tir, réponse rapide. L'appli règle seulement les courbes : c'est le jeu qui choisit l'action.",
    "fc24|fc24postes" to "pack unique pour EA FC 24, avec tous les postes : le stick droit prend les techniques du poste selon tes gâchettes. Sans gâchette : Attaquant (tous les gestes tenus). R2 tenue : Milieu (courses dirigées, une-deux). L2 tenue : Défenseur (changement de joueur, verrouillage). L2 + R2 : les gestes avec L2 (roulettes, râteau arrière, stop and go). Les coups rapides et les rotations restent des gestes, sauf le coup rapide avec L2 (changement de joueur). Stick gauche précis pour viser, vif au sprint. L'appli règle seulement les courbes : c'est le jeu qui choisit l'action.",
    "f1|complet" to "pack unique pour F1 25 : attaque, course, pluie et sans aides réunis. Direction progressive, précise au freinage ; frein sur toute la course ; accélérateur dosable. Allume « Piste mouillée » quand il pleut et « Sans ABS ni antipatinage » si ces aides sont coupées dans le jeu.",
    "nba2k26|nbapostes" to "pack unique pour NBA 2K26, avec les 5 postes du basket : le stick droit prend les techniques du poste selon tes gâchettes. Sans gâchette : Arrière (suspension, hop shot, step-back, fadeaway, tir de loin). R2 tenue : Ailier (dunk, layup, euro step, reverse, dunk avec contact). L2 tenue : Pivot (crochet, fadeaway au poste, bras roulé, dunk au poste). L2 + R2 : Ailier fort (dunk à deux mains, hop shot au poste, double-pas, par-dessous, claquette). Rotations et double coup rapide : Meneur (dribbles). L'appli règle seulement les courbes du stick : c'est le jeu qui choisit l'animation.",
)

/**
 * Packs par usage, un par profil (PACKS_PAR_PROFIL), plus Sans aides pour F1 et Lune, Fantôme pour Ghost of Tsushima, créés de zéro dans PresetsCrees (PACKS_CREES) : chaque stick et chaque gâchette a son réglage « c_pack »,
 * aucun emplacement n'est vide, donc jamais le préréglage du jeu (voir PresetsCreesTest).
 */
/** Le stick droit des packs de 2K26 est le réglage « tir infiniment précis » lui-même : c'est lui que la carte « Action de chaque stick » affiche et applique. */
internal val PACKS_JEU: List<PackJeu> = PACKS_CREES.map { PackJeu(it.jeu, it.id, it.nom, "c_${it.id}", if (it.jeu == "nba2k26") TirInfiniPrecis.REGLAGE else "c_${it.id}", "c_${it.id}", "c_${it.id}") }
