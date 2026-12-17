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

internal val TITRES = listOf("Manette Config", "Boutons", "Joysticks", "Gâchettes", "Modes", "Paramètres", "Configurer")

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

/** Réglages précis qui ne changent jamais d'action tout seuls (« jeu|stick|réglage ») : le tir ultra précis du stick droit de 2K26. */
internal val REGLAGES_SANS_REGLES = setOf("nba2k26|1|tirultra", "nba2k26|1|cap_concave", "nba2k26|1|cap_dome", "nba2k26|1|cap_creux")

/** Rôle de chaque stick dans chaque jeu (d'après les noms des réglages), pour nommer les réglages créés. */
internal val ROLES_STICK = mapOf(
    "fc24|0" to "Dribble / déplacement", "fc24|1" to "Feintes", "f1|0" to "Direction", "f1|1" to "Rapports",
    "dav|0" to "Déplacement", "dav|1" to "Caméra", "w3|0" to "Déplacement", "w3|1" to "Caméra",
    "nba2k26|0" to "Dribble / défense", "nba2k26|1" to "Tir / feinte", "swo|0" to "Déplacement", "swo|1" to "Caméra",
    "horizon|0" to "Déplacement", "horizon|1" to "Caméra",
    "cp2077|0" to "Déplacement / conduite", "cp2077|1" to "Visée / caméra"
)

internal val COUCHES_DEFAUT = intArrayOf(Curve.AGGRESSIVE.ordinal, Curve.SMOOTH.ordinal, Curve.LINEAR.ordinal, Curve.LINEAR.ordinal)

/** Poids (23 formes dans l'ordre de Curve, STEPPED à 0) : moyenne pondérée qui se rapproche de chaque objectif. Calculés par simulation, à vérifier sur la manette. */
internal val MELANGE_POIDS: Map<String, DoubleArray> = mapOf(
    "precis" to doubleArrayOf(0.0, 0.1002, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.8842, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0157, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
    "equilibre" to doubleArrayOf(0.0, 0.0747, 0.0278, 0.0054, 0.0917, 0.0, 0.1468, 0.0, 0.0009, 0.0247, 0.0113, 0.0363, 0.0201, 0.0, 0.0272, 0.0225, 0.3321, 0.0455, 0.0, 0.017, 0.0, 0.116, 0.0),
    "reactif" to doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.6145, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.1143, 0.0, 0.0, 0.1501, 0.0, 0.0706, 0.0, 0.0504)
)

internal val RESUMES_PACKS = mapOf(
    "jeu" to "tout vient du préréglage du jeu : chaque stick avec le réglage de son type de capuchon quand il est choisi, sinon avec les changements automatiques du jeu (sauf le stick droit de 2K26 : tir ultra précis, fixe) ; L2 et R2 avec leurs règles (cartes « Action de chaque stick » et « Action de chaque gâchette »).",
    "competitif" to "réponses vives : sticks vifs, L2 et R2 réactives (carré, course courte).",
    "precision" to "réponses fines : sticks en cercle, courbes douces, gâchettes à course longue.",
    "tournoi" to "le meilleur des autres packs : sticks vifs qui passent en précis quand L2 ou R2 est tenue (visée, freinage, parade) et, pour le stick gauche, quand l'autre stick est poussé (changements automatiques) ; L2 réactive, R2 instantanée avec sa variante contrôlée ; zones et sensibilité de sticks vifs."
)

/** Trois packs par jeu (compétitif, précision, tournoi), construits avec les réglages de REGLAGES_STICKS et REGLAGES_GACHETTES : aucun emplacement vide, donc jamais le préréglage du jeu (voir JeuxTest). */
internal val PACKS_JEU = listOf(
    PackJeu("fc24", "competitif", "Compétitif", "vifjockey", "feintes", "pression", "n_tir"),
    PackJeu("fc24", "precision", "Précision", "dribble", "fines", "jockey", "dribble"),
    PackJeu("f1", "competitif", "Compétitif", "vive", "vive", "vif", "quali"),
    PackJeu("f1", "precision", "Précision (pluie)", "precisaccel", "douce", "continu", "pluie"),
    PackJeu("dav", "competitif", "Compétitif", "vif", "vive", "rapide", "n_tir"),
    PackJeu("dav", "precision", "Précision", "furtif", "precisecomp", "sansfaux", "tendu"),
    PackJeu("w3", "competitif", "Compétitif", "vif", "vive", "vive", "n_tir"),
    PackJeu("w3", "precision", "Précision", "precis", "enmarcheprec", "sens", "dose"),
    PackJeu("nba2k26", "competitif", "Compétitif", "vifprotec", "vif", "vive", "n_tir"),
    PackJeu("nba2k26", "precision", "Précision", "defense", "tirultra", "dos", "dribble"),
    PackJeu("swo", "competitif", "Compétitif", "vif", "vive", "vive", "vif"),
    PackJeu("swo", "precision", "Précision", "furtif", "precistir", "fine", "precision"),
    PackJeu("horizon", "competitif", "Compétitif", "vif", "vive", "vive", "rapide"),
    PackJeu("horizon", "precision", "Précision", "furtif", "precistir", "fine", "precision"),
    PackJeu("cp2077", "competitif", "Compétitif", "vif", "vive", "vive", "rapide"),
    PackJeu("cp2077", "precision", "Précision", "furtif", "fine", "fine", "precision"),
    // Tournoi : le meilleur des autres packs. Stick gauche = réglage « tournoi » (vif, précis quand L2, R2 ou l'autre stick est tenu : voir reglagesTournoi) ; stick droit et F1 : vif, précis quand L2 ou R2 est tenue (visée, freinage, parade, protection),
    // L2 réactive, R2 instantanée avec sa variante contrôlée (F1 : accélérateur vif + fin sous freinage, pour garder la modulation)
    PackJeu("fc24", "tournoi", "Tournoi", "tournoi", "vifjockey", "pression", "fond"),
    PackJeu("f1", "tournoi", "Tournoi", "vifbrake", "vive", "vif", "quali"),
    PackJeu("dav", "tournoi", "Tournoi", "tournoi", "vifvisee", "rapide", "fond"),
    PackJeu("w3", "tournoi", "Tournoi", "tournoi", "vifparade", "vive", "fond"),
    PackJeu("nba2k26", "tournoi", "Tournoi", "tournoi", "vifprotec", "vive", "fond"),
    PackJeu("swo", "tournoi", "Tournoi", "tournoi", "vifvisee", "vive", "fond"),
    PackJeu("horizon", "tournoi", "Tournoi", "tournoi", "vifarc", "vive", "fond"),
    PackJeu("cp2077", "tournoi", "Tournoi", "tournoi", "vifvisee", "vive", "fond")
)
