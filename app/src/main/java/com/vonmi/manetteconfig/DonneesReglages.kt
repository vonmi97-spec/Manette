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

internal val TITRES = listOf("Manette Config", "Boutons", "Joysticks", "Gâchettes", "Jeux et packs", "Paramètres", "Configurer", "IA et automatismes", "Journal")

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
internal val REGLAGES_SANS_REGLES = setOf("nba2k26|1|cap_concave", "nba2k26|1|cap_dome", "nba2k26|1|cap_creux")

/** Rôle de chaque stick dans chaque jeu (d'après les noms des réglages), pour nommer les réglages créés. */
internal val ROLES_STICK = mapOf(
    "fc24|0" to "Dribble / déplacement", "fc24|1" to "Feintes", "f1|0" to "Direction", "f1|1" to "Rapports",
    "dav|0" to "Déplacement", "dav|1" to "Caméra", "w3|0" to "Déplacement", "w3|1" to "Caméra",
    "nba2k26|0" to "Dribble / défense", "nba2k26|1" to "Tir / feinte", "swo|0" to "Déplacement", "swo|1" to "Caméra",
    "horizon|0" to "Déplacement", "horizon|1" to "Caméra",
    "cp2077|0" to "Déplacement / conduite", "cp2077|1" to "Visée / caméra",
    "kcd2|0" to "Déplacement / cheval", "kcd2|1" to "Caméra / direction d'attaque",
    "got|0" to "Déplacement / cheval", "got|1" to "Caméra / posture / arc"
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
    return if (position >= debut + nbEnregistre) position + (COURBES.size - nbEnregistre) else position
}

/** Poids (23 formes dans l'ordre de Curve, STEPPED à 0) : moyenne pondérée qui se rapproche de chaque objectif. Calculés par simulation, à vérifier sur la manette. Les courbes retirées ont un poids nul (celui d'Exponentielle est passé à Xbox Delayed, celui d'Agressive à Logarithmique). */
internal val MELANGE_POIDS: Map<String, DoubleArray> = mapOf(
    "precis" to doubleArrayOf(0.0, 0.1002, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.8842, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0157, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
    "equilibre" to doubleArrayOf(0.0, 0.0747, 0.0, 0.0054, 0.0, 0.0, 0.2385, 0.0, 0.0009, 0.0247, 0.0113, 0.0363, 0.0479, 0.0, 0.0272, 0.0225, 0.3321, 0.0455, 0.0, 0.017, 0.0, 0.116, 0.0),
    "reactif" to doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.6145, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.1143, 0.0, 0.0, 0.1501, 0.0, 0.0706, 0.0, 0.0504)
)

internal val RESUMES_PACKS = mapOf(
    "f1|attaque" to "pour F1 25, le tour rapide (qualifications, dépassements) : direction posée qui devient précise au freinage, frein vif qui se dose en fin de course quand tu accélères en même temps, accélérateur dosable qui devient fin quand tu tournes.",
    "f1|sec" to "pour F1 25, la course sur piste sèche : direction progressive, précise au freinage, frein et accélérateur sur une course longue et dosable, accélération encore plus fine quand tu tournes.",
    "f1|pluie" to "pour F1 25, la pluie : direction précise, frein et accélérateur sur toute la course avec des courbes douces pour ne jamais bloquer ni patiner.",
    "fc24|attaquant" to "pour EA FC 24, le poste d'attaquant : dribble explosif (Crossover), départ vif au sprint (Premier Pas), conduite fine pendant un geste ; stick droit instantané pour les gestes (Geste Éclair) ; tirs et sprint vifs, dribble fin de R2 pendant un geste.",
    "fc24|attaquanttir" to "pour EA FC 24, l'attaquant au moment de tirer (sous-pack de l'Attaquant) : stick gauche précis et rond pour viser le tir (Sniper Éclair : fin au centre, vif au bord), dribble explosif dès le sprint, dribble contrôlé quand L2 est tenue ; stick droit et gâchettes de l'Attaquant, sprint progressif quand tu vises en courant.",
    "fc24|milieu" to "pour EA FC 24, le poste de milieu : conduite fine pour orienter passes et contrôles (Toucher de Balle), dribble équilibré au sprint ; stick droit équilibré (Vision du Jeu), vif en mouvement ; jockey précis, sprint contrôlé qui se dose.",
    "fc24|defenseur" to "pour EA FC 24, le poste de défenseur : placement contrôlé (Pas de Loup), précis en jockey (L2), course vive pour revenir (Ruée) ; changement de joueur précis au stick droit (Passe Millimétrée) ; jockey dosable et pression vive.",
    "nba2k26|nbameneur" to "pour NBA 2K26, le meneur : stick gauche vif pour le dribble, équilibré quand L2 est tenue (protection), précis quand le stick droit tire ; L2 et R2 dosables pour protéger et doser le sprint en dribble, R2 à fond tout de suite quand L2 est tenue ; stick droit en tir infiniment précis.",
    "cp2077|fusillade" to "pour Cyberpunk 2077, les fusillades : déplacement vif, précis quand tu vises (L2), caméra vive qui devient précise en visée, tir instantané.",
    "cp2077|conduite" to "pour Cyberpunk 2077, la conduite : direction progressive, précise quand tu freines (L2), accélérateur dosable qui devient progressif quand tu tournes.",
    "dav|guerrier" to "pour Dragon Age: The Veilguard, la classe Guerrier : déplacement et caméra vifs ; L2 ouvre la roue de capacités au moindre appui, stick droit net pour choisir ; R2 attaque lourde chargée qui part tout de suite ; coup rapide au stick droit pour passer à la cible suivante.",
    "dav|mage" to "pour Dragon Age: The Veilguard, la classe Mage : déplacement et visée précis pour placer les sorts ; L2 ouvre la roue de capacités au moindre appui ; R2 attaque lourde à distance, chargée en maintenant ; coup rapide au stick droit pour passer à la cible suivante.",
    "w3|epee" to "pour The Witcher 3, le combat à l'épée : déplacement et caméra vifs, caméra précise quand tu tiens L2 (parade), attaques instantanées.",
    "w3|signes" to "pour The Witcher 3, les signes : déplacement et caméra précis pour viser les signes, L2 et R2 dosables sur une course longue.",
    "w3|cheval" to "pour The Witcher 3, le cheval et l'exploration : déplacement vif, précis quand tu tiens L2, galop (R2) instantané.",
    "swo|blaster" to "pour Star Wars Outlaws, les combats au blaster : déplacement vif, précis quand tu vises (L2), caméra vive qui devient précise en visée, tir instantané.",
    "swo|infiltration" to "pour Star Wars Outlaws, l'infiltration : déplacement et caméra précis, visée et tir dosables sur une course longue.",
    "swo|speeder" to "pour Star Wars Outlaws, le speeder : direction et caméra vives, précises quand tu tiens L2, accélération à fond immédiate.",
    "horizon|archer" to "pour Horizon Forbidden West, l'arc : déplacement et visée précis pour toucher les points faibles, arc tendu (L2) dosable, tir précis sur une course longue.",
    "horizon|melee" to "pour Horizon Forbidden West, la mêlée à la lance : déplacement et caméra vifs, précis quand tu tiens L2, attaques instantanées.",
    "horizon|exploration" to "pour Horizon Forbidden West, l'exploration : déplacement et caméra vifs, précis quand tu tiens L2, R2 à fond immédiate.",
    "kcd2|epee" to "pour Kingdom Come: Deliverance 2, le combat à l'épée : déplacement posé, caméra vive pour choisir la direction d'attaque et précise quand tu tiens L2 (parade), attaques instantanées.",
    "kcd2|archer" to "pour Kingdom Come: Deliverance 2, l'arc : déplacement et visée précis, encore plus fins quand tu tiens L2 (arc bandé), décocher dosable.",
    "kcd2|infiltration" to "pour Kingdom Come: Deliverance 2, l'infiltration : déplacement précis et lent, vif seulement quand tu pousses le stick droit pour fuir, caméra posée, précise quand tu tiens L2.",
    AntiBlocage.PACK to "pour F1 quand l'ABS et l'antipatinage du jeu sont coupés : sticks vifs comme le Compétitif, L2 qui monte progressivement sur toute la course (jamais 100 % dès le départ), R2 en course courte (100 % atteint à mi-course) avec une courbe très douce pour que l'accélération ne fasse pas partir la voiture en tête-à-queue, et un plafond sur le frein pour que les roues ne bloquent pas. À essayer en jeu.",
    "pierre" to "pack de posture pour Ghost of Tsushima, contre les épéistes : déplacement et caméra équilibrés pour lire les attaques et parer (L1), visée précise à l'arc. À la sélection du jeu, le stick droit prend la posture Pierre et tous les changements automatiques sont remplis avec elle (arc quand L2 est tenue).",
    "eau" to "pack de posture pour Ghost of Tsushima, contre les porteurs de bouclier : sticks vifs pour les enchaînements rapides qui brisent la garde. À la sélection du jeu, le stick droit prend la posture Eau et tous les changements automatiques sont remplis avec elle (arc quand L2 est tenue).",
    "vent" to "pack de posture pour Ghost of Tsushima, contre les lanciers : déplacement très vif pour entrer dans leur allonge, coups de pied et attaques qui traversent la garde. À la sélection du jeu, le stick droit prend la posture Vent et tous les changements automatiques sont remplis avec elle (arc quand L2 est tenue).",
    "lune" to "pack de posture pour Ghost of Tsushima, contre les brutes : déplacement posé et caméra équilibrée pour placer les coups lourds sans se faire déborder. À la sélection du jeu, le stick droit prend la posture Lune et tous les changements automatiques sont remplis avec elle (arc quand L2 est tenue).",
    "fantome" to "pack de posture pour Ghost of Tsushima, posture du Fantôme : tout est vif pour enchaîner les éliminations d'un ennemi à l'autre. À la sélection du jeu, le stick droit prend la posture Fantôme et tous les changements automatiques sont remplis avec elle (arc quand L2 est tenue).",
    "nba2k26|nbashooteur" to "pack complet pour NBA 2K26 : le Shooteur avec les techniques du Meneur et du Finisseur. Sans R2, le stick droit tenu donne les tirs du Shooteur (suspension, step-back, fadeaway, tir de loin) ; R2 tenue sans L2, les finitions du Finisseur (dunk, layup, euro step, reverse, dunk avec contact) ; avec L2, les tirs au poste du Shooteur. Double coup rapide et rotations : les dribbles du Meneur. L'appli règle seulement les courbes du stick : c'est le jeu qui choisit l'animation.",
    "dav|esquive" to "pour Dragon Age: The Veilguard, le changement de cible au stick droit : un coup rapide dans n'importe quel sens passe à la cible suivante (bord du stick à 100 % plus tôt pour que le jeu le reconnaisse), puis la caméra reprend sa courbe ; L2 ouvre la roue de capacités au moindre appui, stick droit net pour choisir.",
    "nba2k26|nbashooteurfeinte" to "pack pour NBA 2K26, le shooteur qui feinte : stick gauche posé, vif dès que R2 (sprint) part après une feinte pour passer le défenseur, précis quand tu tires ; R2 instantanée quand le stick droit bouge (feinte) ; stick droit en tir infiniment précis, avec les feintes (pump fake, jab step, hésitation, feinte de passe, double feinte) dans ses changements automatiques.",
    "nba2k26|nbafinisseur" to "pack spécial pour NBA 2K26, construit pour finir au panier : stick gauche vif pour attaquer le cercle, équilibré pendant le geste de finition, turbo R2 dosable. Stick droit en tir infiniment précis avec une finition par changement automatique : crochet (L2), dunk (R2), alley-oop (L2 + R2), euro step (stick gauche poussé), claquette (stick gauche relâché), dunk avec contact (stick droit à fond), layup en spin (deux sticks), layup sinon.",
    "voleur" to "pack spécial pour Dragon Age: The Veilguard, construit pour la classe Voleur (Duelliste, Saboteur, Sauteur de Voile) : stick gauche vif pour les esquives, stick droit vif pour suivre la cible ; L2 ouvre la roue de capacités au moindre appui, stick droit net pour choisir ; R2 attaque lourde éclair dès le premier millimètre ; coup rapide au stick droit pour passer à la cible suivante.",
    "piratage" to "pack spécial pour Cyberpunk 2077, construit pour le piratage (netrunner) : stick droit en visée fine pour choisir les cibles en mode scan (L1), stick gauche furtif, vif seulement quand tu pousses le stick droit pour fuir ; L2 en visée précise, R2 en tir dosé. À la sélection du jeu, le stick droit prend la technique « Scan et piratage rapide » et le stick gauche « Accroupi, déplacement furtif », et tous les changements automatiques sont remplis avec les techniques de piratage.",
)

/**
 * Packs par usage, un par profil (PACKS_PAR_PROFIL), plus Sans aides pour F1 et Lune, Fantôme pour Ghost of Tsushima, créés de zéro dans PresetsCrees (PACKS_CREES) : chaque stick et chaque gâchette a son réglage « c_pack »,
 * aucun emplacement n'est vide, donc jamais le préréglage du jeu (voir PresetsCreesTest).
 */
/** Le stick droit des packs de 2K26 est le réglage « tir infiniment précis » lui-même : c'est lui que la carte « Action de chaque stick » affiche et applique. */
internal val PACKS_JEU: List<PackJeu> = PACKS_CREES.map { PackJeu(it.jeu, it.id, it.nom, "c_${it.id}", if (it.jeu == "nba2k26") TirInfiniPrecis.REGLAGE else "c_${it.id}", "c_${it.id}", "c_${it.id}") }
