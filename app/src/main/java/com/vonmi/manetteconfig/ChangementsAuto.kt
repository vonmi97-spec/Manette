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

// Changements automatiques de réglage (gâchette tenue, autre stick poussé) et combinaison des formes.

internal fun MainActivity.heure(): String = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.FRANCE).format(java.util.Date())

/** Ligne d'état de la carte « Action de chaque gâchette » : valeurs en direct et dernier changement automatique. */
internal fun MainActivity.majInfoSuivi(force: Boolean = false) {
    val t = suiviInfo ?: return
    val now = System.currentTimeMillis()
    if (!force && now - infoMaj < 150) return
    infoMaj = now
    val etat = if (now - dernierSignal < 3000) "signal des gâchettes reçu"
        else "aucun signal des gâchettes : la manette n'est pas connectée à l'appli (Bluetooth)"
    t.text = "L2 ${(gachetteVal[0] * 100).toInt()} % · R2 ${(gachetteVal[1] * 100).toInt()} % — $etat\nDernier changement : $dernierChangementGachette"
}

/**
 * Suit L2 et R2 par le flux Bluetooth de l'appli avec la manette (celui des barres de la page Gâchettes).
 * Tenue : l'autre gâchette passe à l'action « quand je tiens » ; lâchée : à l'action « quand je lâche ».
 * Seuils 35 % (tenue) et 10 % (lâchée) pour éviter les rebonds.
 */
/**
 * Lissage exponentiel simple de la lecture des gâchettes et des sticks qui décide des changements automatiques (pas de la réponse de la manette) :
 * valeur lissée = α × nouvelle + (1 − α) × précédente. Évite qu'une gâchette ou un stick tenu juste à la limite fasse basculer un réglage en boucle.
 * Niveaux : 0 aucun (α = 1), 1 léger (α = 0,5, recommandé), 2 fort (α = 0,25).
 */
internal val NIVEAUX_LISSAGE = listOf("Aucun (réaction immédiate)", "Léger (recommandé)", "Fort (anti-bascule maximal)")
internal val ALPHAS_LISSAGE = floatArrayOf(1f, 0.5f, 0.25f)
private val gachetteLissee = FloatArray(2)
private val stickLisse = FloatArray(2)

/** Filtre médian sur les 3 dernières mesures (gâchettes 0-1, sticks 2-3) : une mesure isolée fausse (pic Bluetooth) est écartée, au prix d'une mesure de retard. */
private val dernieresMesures = Array(4) { FloatArray(3) }

/** Médiane des 3 dernières mesures de l'entrée [i], après y avoir ajouté [v]. */
internal fun mediane3(i: Int, v: Float): Float {
    val m = dernieresMesures[i]
    m[0] = m[1]; m[1] = m[2]; m[2] = v
    return medianeDe3(m[0], m[1], m[2])
}

internal fun medianeDe3(a: Float, b: Float, c: Float): Float = maxOf(minOf(a, b), minOf(maxOf(a, b), c))

/** Applique le lissage exponentiel simple : α = 1 rend la valeur brute. */
internal fun lisser(precedente: Float, nouvelle: Float, alpha: Float): Float = alpha * nouvelle + (1f - alpha) * precedente

private fun MainActivity.alphaLissage(): Float =
    ALPHAS_LISSAGE[getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("lissageAuto", 1).coerceIn(0, ALPHAS_LISSAGE.size - 1)]

/** Vrai tant que L2 et R2 sont tenues ensemble (déclencheur « L2 + R2 »). */
internal var deuxGachettesTenues = false

/** Stick poussé à fond (plus de 95 %, relâché sous 85 %) et les deux sticks poussés ensemble : déclencheurs « à fond » et « deux sticks ». */
internal val stickAFond = BooleanArray(2)
private val fondDepuis = LongArray(2)
internal const val FOND_GAUCHE_MS = 400L
/** 3.483 : sortie de « à fond » seulement sous 80 % tenu FOND_SORTIE_MS (la direction de F1 basculait 4 fois par seconde au braquage maximal). */
internal const val FOND_SORTIE = 0.80f
internal const val FOND_SORTIE_MS = 300L
private val sousFondDepuis = LongArray(2)

/** Faut-il quitter « à fond » ? Le stick doit rester sous FOND_SORTIE pendant FOND_SORTIE_MS (fonction pure, testée). */
internal fun sortieFond(amplitude: Float, sousDepuis: Long, maintenant: Long): Boolean =
    amplitude < FOND_SORTIE && sousDepuis != 0L && maintenant - sousDepuis >= FOND_SORTIE_MS
internal var deuxSticksPousses = false

/** 3.493 : un coup rapide, un coup anticipé ou une rotation est en cours au stick droit ; les autres règles de ce stick (à fond, direction, autre stick poussé,
 *  deux sticks) attendent qu'il soit fini : une seule écriture par geste. */
internal fun coupEnCours(): Boolean = coupActif[1] || anticipe[1] || rotAnticipee[1] >= 0

/** 3.493 : NBA 2K26, le stick droit ne suit le stick gauche (poussé, relâché) qu'après 0,5 s de déplacement continu. */
internal const val NBA_SUIVI_GAUCHE_MS = 500L

/*
 * Règles ajoutées en 3.434 (d'après les données que la manette envoie déjà : position des sticks et des gâchettes, aucun bouton) :
 * direction du stick (sDir_{pr}_{d}_{st}, d = haut, bas, gauche, droite), coup rapide sur un stick (sCoup_{pr}_{st}, ce stick pendant 0,7 s),
 * gâchette tenue longtemps (gLong_{pr}_{c} pour elle, sLong_{pr}_{src}_{st} pour un stick) et gâchette tapée deux fois (gDouble_{pr}_{c}).
 */
internal val DIRECTIONS = listOf("vers le haut", "vers le bas", "vers la gauche", "vers la droite", "en haut à gauche", "en haut à droite", "en bas à gauche", "en bas à droite")
internal val stickDirection = intArrayOf(-1, -1)
private val directionCandidate = intArrayOf(-1, -1)
private val directionDepuis = LongArray(2)
internal val coupActif = BooleanArray(2)
private val coupPic = BooleanArray(2)
private val coupDepart = LongArray(2)
/** Direction du coup rapide (secteur au plus loin du geste) et dernière position brute de chaque stick (3.438 : coup rapide selon la direction). */
internal val coupSecteur = intArrayOf(-1, -1)
/** Diagonale du coup rapide (4 haut-gauche, 5 haut-droite, 6 bas-gauche, 7 bas-droite), -1 hors diagonale : chaque direction couvre alors 45°. */
internal val coupDiagonale = intArrayOf(-1, -1)

internal fun diagonaleStick(x: Float, y: Float): Int {
    val ang = Math.toDegrees(kotlin.math.atan2(y.toDouble(), x.toDouble()))
    return when {
        ang >= 22.5 && ang < 67.5 -> 5
        ang >= 112.5 && ang < 157.5 -> 4
        ang >= -67.5 && ang < -22.5 -> 7
        ang >= -157.5 && ang < -112.5 -> 6
        else -> -1
    }
}
internal val stickX = FloatArray(2)
internal val stickY = FloatArray(2)

/** Règle du coup rapide d'un stick : celle de sa direction (sCoupDir_), sinon le coup rapide simple (sCoup_). */
internal fun MainActivity.regleCoup(prefs: android.content.SharedPreferences, pr: Int, st: Int): String? =
    (if (rotationCourante[st] >= 0) regleRotation(prefs, pr, rotationCourante[st], st) else null)
        ?: (if (coupDouble[st]) prefs.getString("sCoup2_${pr}_$st", null) else null)
        ?: (if (gachetteTenue[0]) prefs.getString("sCoupL2_${pr}_$st", null) else null) ?: coupDiagonale[st].takeIf { it >= 4 }?.let { prefs.getString("sCoupDir_${pr}_${it}_$st", null) }
        ?: coupSecteur[st].takeIf { it >= 0 }?.let { prefs.getString("sCoupDir_${pr}_${it}_$st", null) } ?: prefs.getString("sCoup_${pr}_$st", null)

/** 3.502 : rotation avec L2 tenue (jongles de FC 24) : sa règle propre si elle existe, sinon la rotation simple. */
internal fun MainActivity.regleRotation(prefs: android.content.SharedPreferences, pr: Int, k: Int, st: Int): String? =
    (if (gachetteTenue[0]) prefs.getString("sRotL2_${pr}_${k}_$st", null) else null) ?: prefs.getString("sRot_${pr}_${k}_$st", null)

internal fun aUnCoupRapide(prefs: android.content.SharedPreferences, pr: Int, st: Int): Boolean =
    prefs.contains("sCoup_${pr}_$st") || prefs.contains("sCoup2_${pr}_$st") || (0..3).any { prefs.contains("sRot_${pr}_${it}_$st") || prefs.contains("sRotL2_${pr}_${it}_$st") } || prefs.contains("sCoupL2_${pr}_$st") || (0..7).any { prefs.contains("sCoupDir_${pr}_${it}_$st") }
internal val gachetteLongue = BooleanArray(2)
internal val gachetteDouble = BooleanArray(2)
private val gachetteAppui = LongArray(2)
private val gachetteLacheeA = LongArray(2)
private val gachetteAppuiCourt = BooleanArray(2)
internal const val LONGUE_MS = 600L
internal const val DOUBLE_MS = 350L
internal const val COUP_MS = 300L
internal const val COUP_DUREE_MS = 700L

/** Tempo du coup rapide, un seul réglage pour tous les jeux (3.441) : durée du geste, durée du réglage, écart du double coup, seuil du geste. */
internal val TEMPO_COUP = listOf(
    TempoCoup("coupGesteMs", "Durée du geste (aller-retour)", 150, 500, 300, "ms"),
    TempoCoup("coupDureeMs", "Durée maximale du réglage après le coup (il revient plus tôt dès que le stick reste calme)", 500, 5000, 3000, "ms"),
    TempoCoup("coupDoubleMs", "Écart maximum du double coup", 200, 800, 400, "ms"),
    TempoCoup("coupSeuil", "Seuil du geste (le stick doit aller jusqu'à)", 70, 100, 90, "%"),
    // 3.473 : le réglage du coup rapide reste actif au moins ce temps, même si le stick revient tout de suite au centre (le temps de tirer)
    TempoCoup("coupMinMs", "Durée minimale du réglage après le coup (même stick revenu au centre)", 300, 3000, 1500, "ms")
)
internal class TempoCoup(val cle: String, val nom: String, val min: Int, val max: Int, val defaut: Int, val unite: String)

internal fun MainActivity.tempoCoup(i: Int): Int {
    val t = TEMPO_COUP[i]
    return getSharedPreferences("etat", Context.MODE_PRIVATE).getInt(t.cle, t.defaut).coerceIn(t.min, t.max)
}
private fun MainActivity.coupGesteMs() = tempoCoup(0).toLong()
private fun MainActivity.coupDureeMs() = maxOf(tempoCoup(1), tempoCoup(4)).toLong()
private fun MainActivity.coupDoubleMs() = tempoCoup(2).toLong()
private fun MainActivity.coupSeuil() = tempoCoup(3) / 100f

/** Curseurs du tempo du coup rapide (onglet Joysticks, sous la vitesse des changements automatiques). */
internal fun MainActivity.tempoCoupViews(): List<View> {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val v = ArrayList<View>()
    v.add(switchRow("🛟 Mode prudent : coupe tout ce qui a été ajouté depuis la 3.513 (courbe mixte, coup couvert, bord de la gâchette, écriture directe partout, relectures espacées, fil séparé, préchauffe, réglages qui s'ajustent) : l'appli se comporte comme la 3.512", modePrudent()) { c -> basculerModePrudent(c) })
    v.add(Button(this).apply { text = "🧪 Session d'essai (sauvegarde, banc d'essai, 15 min de jeu, journal)"; setOnClickListener { lancerSessionEssai(); rebuildKeepScroll() } })
    texteSessionEssai()?.let { v.add(body(it)) }
    v.add(Button(this).apply { text = "↩️ Remettre la sauvegarde de la session d'essai"; setOnClickListener { restaurerSauvegardeEssai() } })
    v.add(label("📊 Bilan"))
    v.add(body(bilanAppliTexte()))
    v.add(Button(this).apply { text = "💾 Sauvegarder réglages et apprentissages"; setOnClickListener { demanderSauvegarde() } })
    v.add(Button(this).apply { text = "📂 Importer une sauvegarde"; setOnClickListener { demanderImport() } })
    v.add(label("⏱️ Tempo du coup rapide (tous les jeux)"))
    v.add(switchRow("Coup anticipé : le réglage du coup rapide arrive pendant le geste, dès que le stick droit part vite (sinon il arrive après)", anticipationActive()) { c -> prefs.edit().putBoolean("coupAnticipe", c).apply() })
    v.add(switchRow("Armement : quand les 8 coups rapides mènent à la même technique, elle est en place d'avance au repos (aucune attente au moment du coup)", armementActif()) { c -> prefs.edit().putBoolean("armement", c).apply() })
    v.add(switchRow("Courbe mixte : au repos, la règle du stick gauche garde son centre et prend le bord du coup armé (au lieu d'être remplacée par lui)", courbeMixteActive()) { c -> prefs.edit().putBoolean("courbeMixte", c).apply() })
    v.add(switchRow("Coup couvert par le bord : avec la courbe mixte, rien n'est écrit au moment d'un coup simple quand le stick porte déjà son bord", coupParBordActif()) { c -> prefs.edit().putBoolean("coupParBord", c).apply() })
    v.add(switchRow("Écriture directe pour tous les changements : les blocs déjà calculés d'un réglage partent tout de suite, avant le calcul", ecritureDirecteToutActive()) { c -> prefs.edit().putBoolean("directeTout", c).apply() })
    v.add(switchRow("Bord de la gâchette : la base de L2 et R2 porte la courbe « mi-course » au milieu et « écrasée » en fin de course (même objectif et même course)", bordGachetteActif()) { c -> prefs.edit().putBoolean("bordGachette", c).apply() })
    v.add(switchRow("Armement aussi par-dessus les règles du stick gauche (poussé, relâché) quand elles ont le même objectif : le coup est prêt même en dribble", armementSurContexteActif()) { c -> prefs.edit().putBoolean("armementContexte", c).apply() })
    v.add(switchRow("Écriture sans réponse : les gestes anticipés partent sans attendre l'accusé de la manette (relus ensuite, coupé tout seul après 3 pertes)", ecritureSansReponseActive()) { c -> prefs.edit().putBoolean("sansReponse", c).apply(); if (c) pertesSansReponse = 0 })
    v.add(switchRow("Bord du coup : au-delà de 80 %, la base du stick droit prend la sensibilité du coup rapide le plus joué (le pic du geste est juste même sans écriture)", bordCoupActif()) { c -> prefs.edit().putBoolean("bordCoup", c).apply() })
    v.add(switchRow("Miroir tournant : un profil que vous ne jouez pas reçoit une copie du profil joué avec la courbe du coup ; au coup, la manette bascule dessus (au lieu d'écrire). Son contenu d'origine est toujours remis", prefs.getBoolean("miroir", true)) { c -> prefs.edit().putBoolean("miroir", c).apply(); if (c) planifierMiroir(1000L) else restaurerMiroir("miroir coupé") })
    v.add(switchRow("Miroir « à fond » : le second profil libre reçoit la règle « à fond » du stick droit et celles des gâchettes ; au tir maintenu, la manette bascule dessus au lieu d'écrire", prefs.getBoolean("miroirFond", true)) { c -> prefs.edit().putBoolean("miroirFond", c).apply(); if (c) planifierMiroir(1000L) else restaurerUn(MiroirFond, "miroir « à fond » coupé") })
    v.add(body(texteMiroir()))
    v.add(Button(this).apply { text = "🏀 Pourcentage au tir du match (feuille de match de 2K)"; setOnClickListener { demanderPourcentageMatch() } })   // 3.547
    v.add(Button(this).apply { text = "🎯 Lâcher du tir : ${if (modeLacher() == "auto") "automatique" else nomVariante(modeLacher())} (toucher pour changer)"; setOnClickListener { changerModeLacher(); text = "🎯 Lâcher du tir : ${if (modeLacher() == "auto") "automatique" else nomVariante(modeLacher())} (toucher pour changer)" } })   // 3.548
    v.add(body(texteLacher()))
    v.add(switchRow("IA figée : à la fin de chaque session (2 min sans toucher un stick), ce que l'IA a appris est écrit dans la manette pour jouer sans le téléphone ; les profils prêtés reprennent leurs packs", prefs.getBoolean("iaFigee", true)) { c -> prefs.edit().putBoolean("iaFigee", c).apply() })   // 3.561
    v.add(Button(this).apply { text = "🧊 Figer l'IA dans la manette maintenant"; setOnClickListener { figerIa("à la demande"); toast("IA figée écrite dans la manette") } })
    v.add(body(texteIaFigee()))
    v.add(switchRow("IA réunie (niveau 19) : un seul réseau reconnaît le tir et sa direction à 120 ms ; si un profil prêt porte déjà ce tir, la manette bascule dessus dès la décision", prefs.getBoolean("cerveau", true)) { c -> prefs.edit().putBoolean("cerveau", c).apply() })   // 3.560
    v.add(body(texteCerveau()))
    v.add(switchRow("Réseau du tir en mode actif : il reconnaît plus de tirs maintenus tôt (seuil 90 %, environ 4 tirs sur 10, environ 4 % d'erreurs) ; coupé : mode prudent (95 %, environ 2,5 tirs sur 10, environ 2 % d'erreurs)", prefs.getBoolean("tirTotActif", true)) { c -> prefs.edit().putBoolean("tirTotActif", c).apply() })   // 3.554
    v.add(switchRow("Oracle : le dernier profil libre prépare d'avance le tir le plus probable après ceux que portent déjà le profil joué et le miroir « à fond » ; au tir, la manette bascule dessus au lieu d'écrire", prefs.getBoolean("oracle", true)) { c -> prefs.edit().putBoolean("oracle", c).apply(); if (c) planifierMiroir(1000L) else restaurerUn(MiroirOracle, "Oracle coupé") })   // 3.555
    v.add(switchRow("Correction des sticks en temps réel : la direction du tir reste celle du départ tant que le stick droit est à fond, et une direction ne change qu'à 10° au-delà de la diagonale", prefs.getBoolean("correctionSticks", true)) { c -> prefs.edit().putBoolean("correctionSticks", c).apply() })   // 3.555
    v.add(body(texteCorrection()))
    v.add(switchRow("Tir maintenu prioritaire : pendant un tir, la règle « deux sticks poussés » du stick droit attend la fin du tir (le tir garde la courbe de sa direction)", prefs.getBoolean("tirPrioritaire", true)) { c -> prefs.edit().putBoolean("tirPrioritaire", c).apply() })   // 3.557
    v.add(body(texteTirPrioritaire()))
    v.add(switchRow("Le pack évolue tout seul : une mutation à la fois (un déclencheur du stick droit qui n'est plus écrit), gardée seulement si elle fait mieux, annulée sinon", prefs.getBoolean("evoActive_${jeuAnticipation()}", false)) { c -> prefs.edit().putBoolean("evoActive_${jeuAnticipation()}", c).apply() })   // 3.549
    v.add(Button(this).apply { text = "↩ Revenir à la version précédente du pack"; setOnClickListener { revenirVersionPrecedente() } })
    v.add(body(texteEvolution()))
    v.add(switchRow("Le pack qui suit votre jeu : la manette passe d'elle-même d'un pack entier à l'autre (seulement si les boutons des profils sont identiques ; le miroir est alors coupé)", prefs.getBoolean("situationPack", true)) { c -> prefs.edit().putBoolean("situationPack", c).apply(); if (c) restaurerMiroir("pack qui suit votre jeu") })
    v.add(switchRow("… Finisseur quand L2 est tenue longtemps (jeu au poste)", prefs.getBoolean("situationL2", true)) { c -> prefs.edit().putBoolean("situationL2", c).apply() })
    v.add(switchRow("… Finisseur en course (stick gauche à fond depuis 0,7 s ; coupé par défaut, on court trop souvent)", prefs.getBoolean("situationCourse", false)) { c -> prefs.edit().putBoolean("situationCourse", c).apply() })
    v.add(switchRow("… Meneur pendant une série de dribbles (2 coups rapides en moins de 1,5 s)", prefs.getBoolean("situationDribble", true)) { c -> prefs.edit().putBoolean("situationDribble", c).apply() })
    v.add(body(texteSituation()))
    for (pAl in 0..2) v.add(Button(this).apply { text = "🎮 Mêmes boutons que le profil ${pAl + 1} sur les autres profils"; setOnClickListener { alignerBoutons(pAl) } })
    v.add(switchRow("Tir maintenu : la direction tenue (Tir en suspension, Step-back, Hop shot, Fadeaway) passe avant la règle « à fond »", directionDabord()) { c -> prefs.edit().putBoolean("tirDirectionDabord", c).apply() })
    v.add(liveSlider("Timing du tir (stick droit à fond) : − plus tôt, + plus tard (3 = neutre)", 0, 6, decalageTir() + 3, "") { x -> prefs.edit().putInt("decalageTir", (x - 3).coerceIn(-3, 3)).apply(); oublierTramesPretes() })
    v.add(switchRow("Fil d'envoi séparé : les envois Bluetooth ne passent plus par le fil principal de l'appli (pris en compte au prochain lancement)", prefs.getBoolean("filDedie", true)) { c -> prefs.edit().putBoolean("filDedie", c).apply() })
    v.add(Button(this).apply { text = if (bancActif) "Banc d'essai en cours…" else "🔬 Banc d'essai de la liaison (environ 30 s, manette posée)"; setOnClickListener { lancerBanc(); rebuildKeepScroll() } })
    v.add(Button(this).apply { text = if (prechauffeEnCours) "Préchauffe en cours…" else "🔥 Préchauffer le pack (manette posée)"; setOnClickListener { prechauffer(manuel = true) } })
    prefs.getString("bancTexte", null)?.let { v.add(body(it)) }
    for (i in TEMPO_COUP.indices) {
        val t = TEMPO_COUP[i]
        v.add(if (t.unite == "ms") sliderSecondes(t.nom, t.min, t.max, tempoCoup(i)) { x -> prefs.edit().putInt(t.cle, x.coerceIn(t.min, t.max)).apply() }
              else liveSlider(t.nom, t.min, t.max, tempoCoup(i), t.unite) { x -> prefs.edit().putInt(t.cle, x.coerceIn(t.min, t.max)).apply() })
    }
    v.add(body("Durée du geste : plus courte = seulement les pichenettes très sèches, plus longue = plus facile mais plus d'erreurs. " +
        "Seuil : plus bas = le geste compte même sans aller au bout. Le réglage reste actif au moins la durée minimale, puis revient dès que le stick reste calme près du centre 0,3 s (au plus tard à la durée maximale). Valeurs d'origine : 0,3 s, 3 s, 0,4 s, 90 %, 1,5 s."))
    v.add(Button(this).apply {
        text = if (calibrageCoup) "Calibrage en cours : ${calibrageDurees.size} / $CALIBRAGE_NB (touche pour annuler)" else "🎯 Calibrer sur mon geste (10 coups rapides au stick droit)"
        setOnClickListener { if (calibrageCoup) { calibrageCoup = false; setStreams(modeFor(currentTab)); rebuildKeepScroll() } else { commencerCalibrage(); rebuildKeepScroll() } }
    })
    if (prefs.getBoolean("coupCalibre", false)) v.add(body("Durée du geste et seuil calibrés sur ton geste : la sélection d'un jeu ne change plus le seuil."))
    v.add(switchRow("Remettre le réglage de base après 3 s sans toucher la manette (pause, menu)", remiseInactiviteActive()) { c -> prefs.edit().putBoolean("remiseInactivite", c).apply() })
    v.add(switchRow("Réglage automatique : le coup rapide et le coup anticipé apprennent ton geste en jouant (jeu par jeu), et les seuils d'une règle qui s'emballe se resserrent seuls", reglageAutoActif()) { c -> prefs.edit().putBoolean("reglageAuto", c).apply() })
    v.add(Button(this).apply {
        text = "Remettre les valeurs d'origine"
        setOnClickListener { prefs.edit().apply { TEMPO_COUP.forEach { remove(it.cle) } }.remove("coupCalibre").apply(); rebuildKeepScroll() }
    })
    return v
}

/** Secteur d'un stick : 0 haut, 1 bas, 2 gauche, 3 droite (l'axe le plus poussé l'emporte). */
internal fun secteurStick(x: Float, y: Float): Int = if (kotlin.math.abs(x) > kotlin.math.abs(y)) (if (x < 0f) 2 else 3) else (if (y > 0f) 0 else 1)

/** Direction de chaque stick (plus de 50 %, gardée le temps du délai des sticks) : le stick passe à sa règle « vers le haut… », puis reprend la sienne au centre. */
internal fun MainActivity.suiviDirections(x: FloatArray, y: FloatArray) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val pr = scufProfile
    val maintenant = System.currentTimeMillis()
    for (st in 0..1) {
        if ((0..3).none { prefs.contains("sDir_${pr}_${it}_$st") }) { stickDirection[st] = -1; continue }
        val a = kotlin.math.hypot(x[st], y[st])
        val brut = when { a < 0.15f -> -1; a < 0.5f -> continue; else -> secteurStick(x[st], y[st]) }
        val d = corrigerSecteur(st, brut, x[st], y[st]) ?: continue   // 3.555 : correction des sticks en temps réel
        secteurCourant[st] = d   // 3.532
        // Le coup rapide passe avant la direction : sur un stick qui en a un, la direction attend que le stick soit sorti du repos depuis 0,3 s
        if (d >= 0 && aUnCoupRapide(prefs, pr, st) && maintenant - coupDepart[st] < coupGesteMs()) continue
        if (d >= 0 && st == 1 && coupEnCours()) continue
        if (d == stickDirection[st]) { directionCandidate[st] = d; continue }
        if (d != directionCandidate[st]) { directionCandidate[st] = d; directionDepuis[st] = maintenant; continue }
        val delais = delaisSticksMs()
        if (maintenant - directionDepuis[st] < (if (d < 0) delais.second else delais.first)) continue
        val avant = stickDirection[st]
        stickDirection[st] = d
        val nom = if (st == 0) "gauche" else "droit"
        val regle = if (d >= 0) prefs.getString("sDir_${pr}_${d}_$st", null) else null
        val avaitRegle = avant >= 0 && prefs.contains("sDir_${pr}_${avant}_$st")
        if (regle != null) demanderStick(st, regle, "stick $nom ${DIRECTIONS[d]}")
        else if (avaitRegle) retourStick(st)?.let { demanderStick(st, it, if (d < 0) "stick $nom revenu au centre" else "stick $nom ${DIRECTIONS[d]}") }
    }
}

/** Coup rapide sur un stick (du repos à plus de 90 % et retour en moins de 0,3 s) : ce stick passe à sa règle pendant 0,7 s. */
/** Amplitude brute de chaque stick et moment où il est devenu calme (moins de 10 %), pour la fin intelligente du coup rapide (3.444). */
internal val stickAmplitude = FloatArray(2)
private val calmeDepuis = LongArray(2)
private val coupMax = FloatArray(2)

/** Calibrage du coup rapide sur le geste du joueur (3.444) : dix coups rapides au stick droit, mesurés sans rien changer dans la manette. */
internal var calibrageCoup = false
internal val calibrageDurees = ArrayList<Long>()
internal val calibragePics = ArrayList<Float>()
internal const val CALIBRAGE_NB = 10

/** Résultat du calibrage : durée du geste (plus long des gestes sans le plus lent, + 25 %) et seuil (pic le plus faible sans le plus faible, - 5 points). */
internal fun resultatCalibrage(durees: List<Long>, pics: List<Float>): Pair<Int, Int> {
    val d = durees.sorted(); val p = pics.sorted()
    val duree = ((d.getOrElse(d.size - 2) { d.last() }) * 1.25).toInt().coerceIn(TEMPO_COUP[0].min, TEMPO_COUP[0].max)
    val seuil = (Math.round((p.getOrElse(1) { p.first() }) * 100f) - 5).coerceIn(TEMPO_COUP[3].min, TEMPO_COUP[3].max)
    return duree to seuil
}

private fun MainActivity.suiviCalibrage(a: Float, maintenant: Long) {
    if (a < 0.2f) {
        if (coupPic[1]) {
            calibrageDurees.add(maintenant - coupDepart[1]); calibragePics.add(coupMax[1])
            if (calibrageDurees.size >= CALIBRAGE_NB) finirCalibrage()
            else toast("Coup rapide ${calibrageDurees.size} / $CALIBRAGE_NB")
        }
        coupPic[1] = false; coupDepart[1] = maintenant; coupMax[1] = 0f
    } else {
        if (a > coupMax[1]) coupMax[1] = a
        if (a > 0.6f && maintenant - coupDepart[1] < 800L) coupPic[1] = true
    }
}

internal fun MainActivity.commencerCalibrage() {
    calibrageDurees.clear(); calibragePics.clear(); calibrageCoup = true
    coupPic[1] = false
    setStreams(modeFor(currentTab))
    toast("Calibrage : donne $CALIBRAGE_NB coups rapides au stick droit, comme en jeu")
}

private fun MainActivity.finirCalibrage() {
    calibrageCoup = false
    val (duree, seuil) = resultatCalibrage(calibrageDurees, calibragePics)
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putInt("coupGesteMs", duree).putInt("coupSeuil", seuil).putBoolean("coupCalibre", true).apply()
    toast("Calibrage fini : geste ${enSecondes(duree)}, seuil $seuil %")
    setStreams(modeFor(currentTab))
    rebuildKeepScroll()
}

private fun MainActivity.suiviCoups(brute: FloatArray) {
    val maintenant = System.currentTimeMillis()
    for (s in 0..1) {
        stickAmplitude[s] = brute[s]
        if (brute[s] >= 0.1f) calmeDepuis[s] = 0L else if (calmeDepuis[s] == 0L) calmeDepuis[s] = maintenant
    }
    if (brute[0] > 0.1f || brute[1] > 0.1f) activite()
    suiviStable(brute[1], maintenant)
    if (calibrageCoup) { suiviCalibrage(brute[1], maintenant); return }
    for (s in 0..1) {
        val a = brute[s]
        val chute = derniereA[s] - a; derniereA[s] = a
        suiviRotation(s, a, maintenant)
        if (s == 1) { suiviAnticipation(s, a, maintenant); anticiperRotation(s, maintenant) }
        // 3.502 : fin anticipée : le coup est traité dès que le stick revient vite vers le centre ; le reste du retour ne compte plus
        if (gesteTraite[s]) {
            if (a < 0.2f) {
                gesteTraite[s] = false
                if (s == 1 && traiteDepart[s] > 0L) apprendreCoup(maintenant - traiteDepart[s], traiteMax[s])
                traiteDepart[s] = 0L; coupMax[s] = 0f; coupPic[s] = false; coupDepart[s] = maintenant; continue
            }
            if (a >= 0.6f) { gesteTraite[s] = false; traiteDepart[s] = 0L }   // le stick repart : nouveau geste
        }
        val finTot = s == 1 && !gesteTraite[s] && a >= 0.2f && rotAnticipee[s] < 0 && kotlin.math.abs(rotationAngle[s]) < 25f &&
            finAnticipee(a, chute, coupPic[s], maintenant - coupDepart[s], coupGesteMs())
        if (finTot) { gesteTraite[s] = true; traiteDepart[s] = coupDepart[s]; traiteMax[s] = coupMax[s] }
        if (a < 0.2f || finTot) {
            // Rotation (quart de tour, demi-tour) : elle passe avant le coup rapide quand le stick a tourné
            if (rotationFinie(s, maintenant)) { rotAnticipee[s] = -1; anticipe[s] = false; coupPic[s] = false; coupDepart[s] = maintenant; coupMax[s] = 0f; continue }
            if (rotAnticipee[s] >= 0) { rotAnticipee[s] = -1; if (!(coupPic[s] && maintenant - coupDepart[s] < coupGesteMs())) { noterBilan(false); annulerAnticipation(s, "rotation anticipée annulée : pas de rotation") } }
            val confirme = coupPic[s] && maintenant - coupDepart[s] < coupGesteMs()
            if (anticipe[s] && !confirme) { noterBilan(false); annulerAnticipation(s, "coup anticipé annulé : pas de coup rapide") }
            // 3.489 : la direction finale corrige tout de suite une direction mal devinée (le coup rapide passe avant toute autre écriture)
            val course = stickAmplitude[0] >= COURSE_SEUIL
            if (confirme && s == 1 && !anticipe[s]) coupDansDirectionGlobale(coupDiagonale[s].takeIf { it >= 4 } ?: coupSecteur[s])
            if (confirme && s == 1 && !anticipe[s]) coupDansDirection(coupDiagonale[s].takeIf { it >= 4 } ?: coupSecteur[s], gachetteTenue[0], gachetteTenue[1], course)
            if (confirme && s == 1) compterCoupDirection(coupDiagonale[s].takeIf { it >= 4 } ?: coupSecteur[s], contexteDirection(gachetteTenue[0], gachetteTenue[1], course))
            // 3.508 : arrivée réelle de l'écriture du coup anticipé par rapport au pic du geste
            // 3.510 : coup sans anticipation dont le réglage était déjà sur le stick au départ du geste : armé d'avance
            if (confirme && s == 1 && !anticipe[s]) { val rc = regleCoup(getSharedPreferences("etat", Context.MODE_PRIVATE), scufProfile, 1)
                if (rc != null && (valeurAuDepart == rc || bordAuDepart == rc)) noterArme() }
            if (confirme && s == 1 && anticipe[s] && picA[s] != 0L) noterArrivee(if (!ecritureCoupDemandee) null else if (arriveeCoup == 0L) Long.MIN_VALUE else picA[s] - arriveeCoup)
            val etaitAnticipe = anticipe[s]
            val etatC = if (confirme && s == 1) etatConfirmation(s) else 0
            // 3.507 : le départ vif et la direction habituelle sont jugés sur chaque geste, qu'ils aient servi ou non
            if (s == 1) {
                if (vifVu[s]) noterAppris("antVif", confirme)
                if (habVu[s] >= 0 && confirme) noterAppris("antHab", habVu[s] == (coupDiagonale[s].takeIf { it >= 4 } ?: coupSecteur[s]))
                if (preDirGeste[s] >= 0 && confirme) noterAppris("antPre", preDirGeste[s] == coupSecteur[s])
                vifVu[s] = false; habVu[s] = -1; preDirGeste[s] = -1
            }
            // 3.514 : geste lent du stick droit (pas un coup : plus long que le geste, sans atteindre le seuil) : il sert à placer le bord du coup
            if (!confirme && s == 1 && !anticipe[s] && coupMax[s] in 0.3f..0.97f && maintenant - coupDepart[s] >= coupGesteMs()) noterGesteLent(coupMax[s])
            // 3.506 : geste presque arrivé au seuil (anticipé, retour rapide) : il compte pour apprendre le seuil du geste, qui peut ainsi baisser
            if (!confirme && s == 1 && anticipe[s] && gestePresqueArrive(coupMax[s], coupSeuil(), maintenant - coupDepart[s], coupGesteMs())) apprendreCoup(maintenant - coupDepart[s], coupMax[s])
            anticipe[s] = false
            if (confirme) {
                if (s == 1 && !finTot) apprendreCoup(maintenant - coupDepart[s], coupMax[s])
                if (s == 1) noterCoupPourLien()
                if (s == 1) noterSejourCoup()   // 3.528
                if (s == 1) noterCoupSituation()   // 3.533
                if (s == 1) noterEvenement("COUP")   // 3.535
                if (s == 1) { val rc = regleCoup(getSharedPreferences("etat", Context.MODE_PRIVATE), scufProfile, 1)
                    noterGeste(if (coupDouble[s]) "double" else "coup", when { rc != null && (valeurAuDepart == rc || bordAuDepart == rc) -> "A"; etaitAnticipe -> "T"; else -> "R" })
                    if (coupDouble[s]) noterDoublePrepare(true) }
                if (s == 1) main.post { noterRythme(regleCoup(getSharedPreferences("etat", Context.MODE_PRIVATE), scufProfile, 1)) }
                coupDeStick(s, when (etatC) { 1 -> " (direction corrigée)"; 2 -> " (gâchette changée pendant le geste)"; else -> "" })
                if (s == 1) retenirCoup(regleCoup(getSharedPreferences("etat", Context.MODE_PRIVATE), scufProfile, s), gachetteTenue[0], gachetteTenue[1], coupDouble[s], coupJetonPublic[s], coupDoubleMs())
            }
            coupMax[s] = 0f
            coupPic[s] = false; coupDepart[s] = maintenant
        } else if (a > coupMax[s]) coupMax[s] = a
        if (a >= 0.2f && a > coupSeuil() - 0.001f) {
            if (!coupPic[s]) {
                coupSecteur[s] = secteurStick(stickX[s], stickY[s]); coupDiagonale[s] = diagonaleStick(stickX[s], stickY[s])
                // 3.506 : avance du coup anticipé sur le pic du geste
                if (s == 1 && anticipe[s] && !gainMesure[s]) { gainMesure[s] = true; noterGain(maintenant - anticipeA[s]); picA[s] = maintenant }
            }
            coupPic[s] = true
        }
    }
}

/*
 * Coup anticipé (3.486) : le réglage du coup rapide arrivait après le geste (l'appli attendait le retour du stick au centre, puis l'écriture prend
 * 0,25 à 0,3 s), il ne servait donc qu'au geste suivant. Maintenant, dès que le stick droit part vite du centre (plus de 40 % en moins de 0,12 s),
 * la direction est déjà connue : le réglage de cette direction est écrit tout de suite, pendant le geste. Si ce n'était pas un coup rapide
 * (le stick reste loin du centre plus longtemps que le geste, ou revient sans aller jusqu'au seuil), le stick reprend son réglage.
 */
internal const val ANTICIPATION_SEUIL = 0.40f
internal const val ANTICIPATION_MS = 120L
/** 3.489 : bornes de l'apprentissage, par jeu */
internal const val ANTICIP_SEUIL_MIN = 0.30f
internal const val ANTICIP_SEUIL_MAX = 0.65f
internal const val ANTICIP_MS_MIN = 80L
internal const val ANTICIP_MS_MAX = 200L
internal const val ANTICIP_FENETRE = 12
internal val anticipe = BooleanArray(2)
private val departRepos = LongArray(2)
private val anticipeA = LongArray(2)
private val anticipeRegle = arrayOfNulls<String>(2)
internal val anticipeDir = intArrayOf(-1, -1)
private val passe40 = LongArray(2)
private val dernierMontee = longArrayOf(-1L, -1L)
private val prevX = FloatArray(2)
private val prevY = FloatArray(2)
/** Derniers coups anticipés du jeu : vrai = confirmé, faux = annulé (pour le réglage automatique du seuil). */
private val bilanAnticipation = ArrayDeque<Boolean>()
/** 3.502 : bilan récent par direction, pour un seuil appris par direction. */
private val bilanParDirection = HashMap<Int, ArrayDeque<Boolean>>()
private val anticipeMax = FloatArray(2)
private val anticipeCroit = LongArray(2)
private val derniereA = FloatArray(2)
private val gesteTraite = BooleanArray(2)
/** Geste traité tôt : sa durée complète et son pic sont appris au vrai retour au centre (sinon la durée apprise raccourcirait). */
private val traiteDepart = LongArray(2)
private val traiteMax = FloatArray(2)
/** 3.506 : vitesse du stick (amplitude et instant de la mesure précédente), correction en vol, gain mesuré, gâchettes au moment de l'anticipation. */
private val prevAmp = FloatArray(2)
private val vitessePrec = FloatArray(2)
/** 3.509 : packs où les tirs se font en tenant le stick : départ vif plus exigeant, et un geste qui ralentit n'est pas annoncé. */
internal val PACKS_TIR_TENU = setOf("nba2k26.nbashooteur", "nba2k26.nbafinisseur", "nba2k26.nbashooteurfeinte")
/** Le geste ralentit nettement avant 70 % : c'est un stick qu'on pousse pour le tenir, pas un coup rapide (fonction pure, testée). */
internal fun gesteQuiRalentit(a: Float, vitesse: Float, vitesseAvant: Float): Boolean = a < 0.7f && vitesseAvant > 0f && vitesse < 0.7f * vitesseAvant
private val prevTemps = LongArray(2)
private val volCandidat = intArrayOf(-1, -1)
private val volFois = IntArray(2)
private val corrigeEnVol = BooleanArray(2)
private val gainMesure = BooleanArray(2)
private val gachettesAnticipe = BooleanArray(2)
/** 3.507 : ce geste aurait été annoncé par sa vitesse ; direction proposée par l'habitude (-1 sinon). Jugés à la fin du geste. */
private val vifVu = BooleanArray(2)
private val habVu = intArrayOf(-1, -1)
/** 3.508 : écriture du coup anticipé demandée / partie, et instant du pic du geste. */
internal var arriveeCoup = 0L
internal var ecritureCoupDemandee = false
private val picA = LongArray(2)
/** 3.508 : pré-départ : direction du petit mouvement du pouce avant le geste (-1 sinon), et mesures de suite dans cette direction. */
private val preDir = intArrayOf(-1, -1)
private val preCand = intArrayOf(-1, -1)
private val preFois = IntArray(2)
private val preDirGeste = intArrayOf(-1, -1)
/** 3.512 : instant du dernier départ du stick droit (pour juger le double coup au départ). */
internal var dernierDepart = 0L
/** 3.510 : réglage du stick droit au départ du geste (pour compter les coups déjà armés). */
private var valeurAuDepart: String? = null
private var bordAuDepart: String? = null
private val tempsMontee = ArrayList<Long>()

/** Le stick part-il assez vite du centre pour annoncer un coup rapide ? (fonction pure, testée) */
internal fun departRapide(amplitude: Float, depuis: Long, maintenant: Long, seuil: Float = ANTICIPATION_SEUIL, delai: Long = ANTICIPATION_MS): Boolean =
    depuis != 0L && amplitude >= seuil && maintenant - depuis <= delai

/** Direction de l'élan (3.489) : la position plus deux fois le dernier déplacement, plus juste en début de geste (fonction pure, testée). */
internal fun directionElan(x: Float, y: Float, px: Float, py: Float): Pair<Float, Float> = (x + 2f * (x - px)) to (y + 2f * (y - py))

/** Nouveau seuil d'après le bilan récent : plus haut si plus d'un coup anticipé sur trois est annulé, plus bas s'il n'y en a presque aucun (fonction pure, testée). */
internal fun seuilApprisAnticipation(seuil: Float, annules: Int, total: Int): Float = when {
    total < ANTICIP_FENETRE -> seuil
    annules * 3 > total -> (seuil + 0.05f).coerceAtMost(ANTICIP_SEUIL_MAX)
    annules * 10 < total -> (seuil - 0.02f).coerceAtLeast(ANTICIP_SEUIL_MIN)
    else -> seuil
}

/** Délai appris : une fois et demie le temps que met ton geste pour passer le seuil (fonction pure, testée). */
internal fun delaiAppris(temps: List<Long>): Long = if (temps.isEmpty()) ANTICIPATION_MS else (temps.sorted()[temps.size / 2] * 3 / 2).coerceIn(ANTICIP_MS_MIN, ANTICIP_MS_MAX)

internal fun MainActivity.anticipationActive(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("coupAnticipe", true)

/** 3.492 : l'apprentissage se fait par pack (« jeu.pack ») : le Meneur et le Shooteur n'ont pas les mêmes habitudes. */
internal fun MainActivity.jeuAnticipation(): String = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, scufProfile) }?.let { g -> g.id + (packChoisi(g)?.id?.let { ".$it" } ?: "") } ?: "aucun"
internal fun MainActivity.seuilAnticipation(): Float = getSharedPreferences("etat", Context.MODE_PRIVATE).getFloat("anticipSeuil_${jeuAnticipation()}", ANTICIPATION_SEUIL)
/** 3.502 : seuil appris pour une direction, sinon celui du pack. */
internal fun MainActivity.seuilDirection(d: Int): Float =
    if (d < 0) seuilAnticipation() else getSharedPreferences("etat", Context.MODE_PRIVATE).getFloat("anticipSeuil_${jeuAnticipation()}_d$d", seuilAnticipation())
internal fun MainActivity.delaiAnticipation(): Long = getSharedPreferences("etat", Context.MODE_PRIVATE).getLong("anticipMs_${jeuAnticipation()}", ANTICIPATION_MS).coerceIn(ANTICIP_MS_MIN, ANTICIP_MS_MAX)

/** 3.503 : prudence de visée (visée stabilisée, après un tir) ; pas dans FC 24, où L2 et R2 tenues accompagnent les gestes au lieu de viser. */
internal val JEUX_SANS_PRUDENCE = setOf("fc24")
private fun MainActivity.prudenceVisee(st: Int): Boolean = (stableActif[st] || apresTirActif[st]) && jeuAnticipation().substringBefore(".") !in JEUX_SANS_PRUDENCE

private fun MainActivity.suiviAnticipation(st: Int, a: Float, maintenant: Long) {
    val x = stickX[st]; val y = stickY[st]
    val px = prevX[st]; val py = prevY[st]
    prevX[st] = x; prevY[st] = y
    // 3.506 : vitesse du stick en amplitude par milliseconde depuis la mesure précédente
    val vitesse = if (prevTemps[st] > 0L && maintenant > prevTemps[st]) (a - prevAmp[st]) / (maintenant - prevTemps[st]) else 0f
    prevAmp[st] = a; prevTemps[st] = maintenant
    val vitesseAvant = vitessePrec[st]; vitessePrec[st] = if (a < 0.2f) 0f else vitesse
    if (a < 0.2f) {
        if (departRepos[st] != 0L) { dernierMontee[st] = if (passe40[st] != 0L) passe40[st] - departRepos[st] else -1L; planifierArmement() }
        departRepos[st] = 0L; passe40[st] = 0L
        // 3.508 : pré-départ : le pouce bouge un peu (8 à 20 %) dans une direction, deux mesures de suite : lien rapide demandé, direction retenue
        if (a < 0.05f) { preDir[st] = -1; preCand[st] = -1; preFois[st] = 0 }
        else if (a >= 0.08f) {
            val d = secteurStick(x, y)
            if (d == preCand[st]) { if (++preFois[st] == 2) { preDir[st] = d; preparerLienRapide() } } else { preCand[st] = d; preFois[st] = 1 }
        }
        return
    }
    if (departRepos[st] == 0L) { departRepos[st] = maintenant; dernierDepart = maintenant; bordAuDepart = bordActuel; valeurAuDepart = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurStick_${scufProfile}_1", null); preparerLienRapide(); preDirGeste[st] = preDir[st]; preDir[st] = -1; preCand[st] = -1; preFois[st] = 0 }
    if (passe40[st] == 0L && a >= seuilAnticipation()) passe40[st] = maintenant   // 3.494 : temps mesuré jusqu'au seuil réel
    if (anticipe[st]) {
        if (a > anticipeMax[st] + 0.01f) { anticipeMax[st] = a; anticipeCroit[st] = maintenant }
        // Le stick reste loin du centre : c'était un mouvement de caméra, pas un coup rapide
        if (maintenant - anticipeA[st] > coupGesteMs()) { anticipe[st] = false; noterBilan(false); annulerAnticipation(st, "coup anticipé annulé : simple mouvement") }
        // 3.502 : le stick s'arrête avant le seuil du coup rapide (hors rotation) : annulé tout de suite
        else if (kotlin.math.abs(rotationAngle[st]) < 25f && fauxDepart(anticipeMax[st], coupSeuil(), maintenant - anticipeA[st], maintenant - anticipeCroit[st])) {
            anticipe[st] = false; noterBilan(false); annulerAnticipation(st, "coup anticipé annulé tôt : le stick s'arrête avant le bout")
        }
        // 3.506 : correction en vol : le stick part franchement dans une autre direction avant le pic (deux mesures de suite) : la bonne règle est écrite tout de suite
        else if (a >= 0.6f && kotlin.math.abs(rotationAngle[st]) < 25f) corrigerEnVol(st, x, y)
        return
    }
    // 3.489 : prudence pendant la visée stabilisée et juste après un tir (le stick corrige la visée)
    // 3.511 : pendant la règle du premier coup, seul un second coup dans l'écart du double coup peut être anticipé
    val doubleEnVue = coupActif[st] && maintenant - coupFinA[st] < coupDoubleMs() && getSharedPreferences("etat", Context.MODE_PRIVATE).contains("sCoup2_${scufProfile}_$st")
    if ((coupActif[st] && !doubleEnVue) || !anticipationActive() || prudenceVisee(st)) return
    if (!doubleEnVue && armementSuffitIci()) return   // 3.525 : l'armement suffit dans ce pack
    // 3.502 : seuil par direction : on regarde d'abord si le départ est assez rapide pour le plus bas des seuils possibles
    // 3.506 : ou si le stick part si vite qu'il passera ce seuil dans la moitié du délai (annoncé dès 25 %)
    val dansDelai = departRepos[st] != 0L && maintenant - departRepos[st] <= delaiAnticipation()
    val jeuPack = jeuAnticipation()
    // 3.509 : en 2K26, un geste qui ralentit avant 70 % est un tir tenu : pas d'annonce (on attend la mesure suivante)
    if (jeuPack.startsWith("nba2k26") && gesteQuiRalentit(a, vitesse, vitesseAvant)) return
    val facteurVif = if (jeuPack in PACKS_TIR_TENU) 3f else 2f
    val vifPossible = dansDelai && departParVitesse(a, vitesse, ANTICIP_SEUIL_MIN, delaiAnticipation(), facteurVif)
    if (vifPossible && !departRapide(a, departRepos[st], maintenant, ANTICIP_SEUIL_MIN, delaiAnticipation())) vifVu[st] = true
    val vifPermis = vifPossible && reglageAppris("antVif", 6)
    if (!departRapide(a, departRepos[st], maintenant, ANTICIP_SEUIL_MIN, delaiAnticipation()) && !vifPermis) return
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val pr = scufProfile
    if (!aUnCoupRapide(prefs, pr, st)) return
    val (dx, dy) = directionElan(x, y, px, py)
    // 3.502 : contexte « en course » (stick gauche poussé) et direction habituelle quand l'élan hésite entre deux directions
    val ctxA = contexteDirection(gachetteTenue[0], gachetteTenue[1], stickAmplitude[0] >= COURSE_SEUIL)
    val diagonales = (4..7).any { prefs.contains("sCoupDir_${pr}_${it}_$st") }
    val (secteurE, diagE) = secteurStick(dx, dy) to diagonaleStick(dx, dy)
    val (secteurH, diagH) = directionHabituelle(dx, dy, ctxA, diagonales, secteurE, diagE)
    // 3.508 : élan hésitant entre deux directions dont l'une est celle du pré-départ : le pré-départ l'emporte (s'il est souvent juste)
    val voisines = directionsVoisines(dx, dy, diagonales)
    val habituelle = secteurH != secteurE || diagH != diagE
    if (habituelle) habVu[st] = diagH.takeIf { it >= 4 } ?: secteurH
    val parPre = voisines != null && preDirGeste[st] in 0..3 && reglageAppris("antPre") && (voisines.first == preDirGeste[st] || voisines.second == preDirGeste[st])
    val (secteurA, diagA) = if (parPre) preDirGeste[st] to -1 else if (habituelle && !reglageAppris("antHab")) secteurE to diagE else secteurH to diagH
    // 3.495 : une direction presque toujours annulée (geste tenu, comme le tir de 2K26 vers le bas) n'est plus anticipée
    val dirA = diagA.takeIf { it >= 4 } ?: secteurA
    val parVitesse = !departRapide(a, departRepos[st], maintenant, seuilDirection(dirA), delaiAnticipation())
    if (parVitesse && !(reglageAppris("antVif", 6) && dansDelai && departParVitesse(a, vitesse, seuilDirection(dirA), delaiAnticipation(), facteurVif))) return
    if (dirA >= 0 && (directionEvitee(dirA, ctxA) || directionEviteePartout(dirA))) return   // 3.523 : aussi toutes situations confondues
    val secteurAvant = coupSecteur[st]; val diagAvant = coupDiagonale[st]
    coupSecteur[st] = secteurA; coupDiagonale[st] = diagA
    // 3.501 : un second coup qui part dans l'écart du double coup est anticipé comme double coup
    val double = maintenant - coupFinA[st] < coupDoubleMs() && prefs.contains("sCoup2_${pr}_$st")
    val regle = (if (double) prefs.getString("sCoup2_${pr}_$st", null) else null) ?: regleCoup(prefs, pr, st)
    // 3.501 / 3.506 : la règle de ce coup est déjà armée sur le stick : rien à écrire
    // 3.514 : aussi quand le stick porte le bord de ce coup (courbe mixte, y compris avec L2 tenue)
    if (regle == null || (estArme() && regle == regleArmement()) || (courbeMixteActive() && regle == bordActuel)) { coupSecteur[st] = secteurAvant; coupDiagonale[st] = diagAvant; return }
    anticipe[st] = true; anticipeA[st] = maintenant; anticipeRegle[st] = regle; anticipeDir[st] = dirA; contexteAnticipe = ctxA
    arriveeCoup = 0L; ecritureCoupDemandee = false; picA[st] = 0L; demandeCoup = maintenant; sortieCoup = 0L; debutEnvoiCoup = 0L
    anticipeMax[st] = a; anticipeCroit[st] = maintenant
    volCandidat[st] = -1; volFois[st] = 0; corrigeEnVol[st] = false; gainMesure[st] = false
    gachettesAnticipe[0] = gachetteTenue[0]; gachettesAnticipe[1] = gachetteTenue[1]
    passeDroit = true
    val sens = coupDiagonale[st].takeIf { it >= 4 && prefs.contains("sCoupDir_${pr}_${it}_$st") } ?: coupSecteur[st]
    // 3.509 : écriture directe si les trames de ce réglage sont prêtes (la demande ci-dessous met ensuite l'appli à jour, sans rien renvoyer)
    // 3.526 : miroir : bascule sur le profil miroir au lieu d'écrire le coup
    if (st == 1 && miroirPourCoup(regle) && basculerMiroir()) { coupDirect = true; noterJournal("Stick droit", "coup rapide anticipé ${sens.takeIf { it >= 0 }?.let { DIRECTIONS[it] + " " } ?: ""}sur le stick droit".replace("  ", " "), "miroir : profil ${(Miroir.slot ?: 0) + 1}", true); return }
    ecritureCoupDemandee = true; sortieCoup = maintenant
    tramesDevant = scuf.enAttente()
    coupDirect = ecrireDirect(regle)
    if (!coupDirect) { ecritureCoupDemandee = false; sortieCoup = 0L }
    demanderStick(st, regle, "coup rapide anticipé ${sens.takeIf { it >= 0 }?.let { DIRECTIONS[it] + " " } ?: ""}sur le stick droit${if (parVitesse) " (départ vif)" else ""}".replace("  ", " "))
}

/** 3.508 : le stick droit est en plein geste (parti du centre depuis moins que la durée d'un geste, avec des coups rapides). */
internal fun MainActivity.gesteDroitEnCours(now: Long): Boolean =
    stickAmplitude[1] >= 0.2f && departRepos[1] != 0L && now - departRepos[1] < coupGesteMs() && aUnCoupRapide(getSharedPreferences("etat", Context.MODE_PRIVATE), scufProfile, 1)

/** 3.506 : correction en vol (voir suiviAnticipation). */
private fun MainActivity.corrigerEnVol(st: Int, x: Float, y: Float) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    val diag = diagonaleStick(x, y).takeIf { it >= 4 && prefs.contains("sCoupDir_${pr}_${it}_$st") }
    val d = diag ?: secteurStick(x, y)
    if (d == anticipeDir[st]) { volCandidat[st] = -1; volFois[st] = 0; return }
    if (d != volCandidat[st]) { volCandidat[st] = d; volFois[st] = 1; return }
    if (++volFois[st] < 2) return
    val ancienS = coupSecteur[st]; val ancienD = coupDiagonale[st]
    coupSecteur[st] = secteurStick(x, y); coupDiagonale[st] = diag ?: -1
    val regle = (if (maintenant() - coupFinA[st] < coupDoubleMs()) prefs.getString("sCoup2_${pr}_$st", null) else null) ?: regleCoup(prefs, pr, st)
    volCandidat[st] = -1; volFois[st] = 0
    if (regle == null) { coupSecteur[st] = ancienS; coupDiagonale[st] = ancienD; return }
    anticipeDir[st] = d; corrigeEnVol[st] = true
    if (regle == anticipeRegle[st]) return
    anticipeRegle[st] = regle
    passeDroit = true
    ecrireDirect(regle)
    demanderStick(st, regle, "coup anticipé corrigé en vol : ${DIRECTIONS[d]}")
}
private fun maintenant() = System.currentTimeMillis()

private fun MainActivity.annulerAnticipation(st: Int, raison: String) {
    val gardee = anticipeRegle[st]
    anticipeRegle[st] = null
    // 3.526 : coup anticipé sur le miroir qui n'est pas venu : retour sur le profil joué, rien à écrire
    if (st == 1 && Miroir.actif && !coupActif[st]) { retourMiroir(raison); return }
    // 3.511 : double coup anticipé qui n'est pas venu : le stick reprend la règle du premier coup, encore active
    if (coupActif[st]) { valeurAuDepart?.takeIf { it != gardee }?.let { demanderStick(st, it, "$raison : règle du coup gardée") }; return }
    // 3.508 : annulation paresseuse : la règle anticipée est celle que l'habitude écrirait de toute façon dans ce contexte : elle reste en place
    if (gardee != null && gardee == regleHabituelle()) { noterJournal("Stick droit", "$raison : règle gardée (habitude)", nomCourt(gardee), false); return }
    retourStick(st)?.let { demanderStick(st, it, raison) }
}

/** Coup confirmé : apprend le temps de montée du geste ; vrai si la direction devinée était la bonne. */
private fun MainActivity.confirmerAnticipation(st: Int): Boolean = etatConfirmation(st) != 1

/** 0 juste, 1 direction corrigée au retour, 2 juste mais la gâchette a changé pendant le geste (3.506 : plus compté comme corrigé), 3 corrigé en vol. */
private fun MainActivity.etatConfirmation(st: Int): Int {
    if (dernierMontee[st] >= 0L && reglageAutoActif()) {
        tempsMontee.add(dernierMontee[st]); dernierMontee[st] = -1L
        if (tempsMontee.size >= ANTICIP_FENETRE) {
            val ms = delaiAppris(tempsMontee); tempsMontee.clear()
            val avant = delaiAnticipation()
            if (ms != avant) {
                getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putLong("anticipMs_${jeuAnticipation()}", ms).apply()
                // 3.509 : noté seulement si la valeur affichée change
                if (enSecondes(avant.toInt()) != enSecondes(ms.toInt())) noterJournal("Réglage auto", "coup anticipé appris en jouant", "délai ${enSecondes(avant.toInt())} → ${enSecondes(ms.toInt())}", false)
            }
        }
    }
    if (!anticipe[st]) return 0
    val dirBilan = anticipeDir[st]
    noterBilan(true)
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val finale = regleCoup(prefs, scufProfile, st)
    val juste = finale == null || finale == anticipeRegle[st]
    val gachetteChangee = gachettesAnticipe[0] != gachetteTenue[0] || gachettesAnticipe[1] != gachetteTenue[1]
    val etat = when { juste && corrigeEnVol[st] -> 3; juste -> 0; gachetteChangee -> 2; else -> 1 }
    compterAnticipation(when (etat) { 1 -> "C"; 3 -> "V"; else -> "J" }, dirBilan)
    return etat
}

private fun MainActivity.noterBilan(confirme: Boolean) {
    val dir = anticipeDir[1]
    if (!confirme) compterAnticipation("A", dir)
    noterDirection(anticipeDir[1], confirme); anticipeDir[1] = -1
    if (!reglageAutoActif()) return
    // 3.502 : seuil appris par direction (même règle que le seuil du pack, sur les 12 derniers coups anticipés de cette direction)
    if (dir >= 0) {
        val b = bilanParDirection.getOrPut(dir) { ArrayDeque() }
        b.addLast(confirme)
        if (b.size >= ANTICIP_FENETRE) {
            val ann = b.count { !it }; val tot = b.size; b.clear()
            val avantD = seuilDirection(dir); val apresD = seuilApprisAnticipation(avantD, ann, tot)
            if (apresD != avantD) {
                getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putFloat("anticipSeuil_${jeuAnticipation()}_d$dir", apresD).apply()
                noterJournal("Réglage auto", "coup anticipé ${DIRECTIONS[dir]} : $ann annulés sur $tot", "seuil ${(avantD * 100).toInt()} → ${(apresD * 100).toInt()} %", false)
            }
        }
    }
    bilanAnticipation.addLast(confirme)
    if (bilanAnticipation.size < ANTICIP_FENETRE) return
    val annules = bilanAnticipation.count { !it }; val total = bilanAnticipation.size
    bilanAnticipation.clear()
    val avant = seuilAnticipation()
    val apres = seuilApprisAnticipation(avant, annules, total)
    if (apres != avant) {
        getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putFloat("anticipSeuil_${jeuAnticipation()}", apres).apply()
        noterJournal("Réglage auto", "coup anticipé : $annules annulés sur $total", "seuil ${(avant * 100).toInt()} → ${(apres * 100).toInt()} %", false)
    }
}

/**
 * Double coup rapide (3.440) : un second coup rapide moins de 0,4 s après le premier. Le premier s'applique tout de suite (rien n'attend un éventuel second),
 * le second remplace alors sa règle par celle du double coup (sCoup2_). Aucun retard ajouté au coup rapide simple.
 */
internal const val DOUBLE_COUP_MS = 400L
internal val coupDouble = BooleanArray(2)
/** Coup rapide croisé (3.452) : un coup rapide au stick droit change le stick gauche (sCoupAutre_{pr}_0), sans jamais de coup rapide au stick gauche lui-même. */
internal val coupCroise = BooleanArray(2)
private val coupFinA = LongArray(2)
internal val coupJetonPublic = IntArray(2)

private fun MainActivity.coupDeStick(st: Int, precision: String = "") {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val pr = scufProfile
    if (st == 0) return   // stick gauche : déplacement du personnage, jamais de coup rapide
    val maintenant = System.currentTimeMillis()
    // 3.512 : l'écart du double coup est mesuré au départ du second coup, comme pour son anticipation
    val tDepart = if (st == 1 && dernierDepart > 0L && dernierDepart <= maintenant) dernierDepart else maintenant
    val double = !coupDouble[st] && tDepart - coupFinA[st] < coupDoubleMs() && prefs.contains("sCoup2_${pr}_$st")
    coupFinA[st] = maintenant
    coupDouble[st] = double
    val regle = regleCoup(prefs, pr, st) ?: prefs.getString("sCoupAutre_${pr}_${1 - st}", null)?.let { r -> coupActif[st] = false
        coupCroise[1 - st] = true; demanderStick(1 - st, r, "coup rapide sur le stick droit (autre stick)")
        val jeton = ++coupJetonPublic[st]; finCoupIntelligente(st, jeton, maintenant, "droit"); return } ?: return
    val nom = if (st == 0) "gauche" else "droit"
    coupActif[st] = true
    val jeton = ++coupJetonPublic[st]
    val sens = coupDiagonale[st].takeIf { it >= 4 && prefs.contains("sCoupDir_${pr}_${it}_$st") } ?: coupSecteur[st]
    val quoi = if (double) "double coup rapide" else "coup rapide ${sens.takeIf { it >= 0 }?.let { DIRECTIONS[it] + " " } ?: ""}"
    val texteCoup = "$quoi${if (gachetteTenue[0] && prefs.contains("sCoupL2_${pr}_$st")) " (L2 tenue)" else ""} sur le stick $nom$precision".replace("  ", " ")
    // 3.515 : coup simple déjà couvert par le bord de la courbe mixte : rien n'est écrit (ni le coup, ni le retour)
    coupParBord[st] = st == 1 && !double && coupParBordActif() && courbeMixteActive() && bordActuel == regle
    // 3.526 : miroir : coup déjà sur le miroir (anticipé), ou bascule maintenant ; un double coup ou un autre coup revient d'abord sur le profil joué
    coupMiroir[st] = false
    if (st == 1 && Miroir.actif) { if (double || regle != Miroir.coup || coupParBord[st]) retourMiroir("autre coup") else coupMiroir[st] = true }
    else if (st == 1 && !double && !coupParBord[st] && miroirPourCoup(regle) && basculerMiroir()) coupMiroir[st] = true
    if (coupParBord[st]) { coupsCouverts++; noterJournal("Stick droit", texteCoup, "déjà dans le bord de la courbe : rien écrit", false) }
    else if (coupMiroir[st]) noterJournal("Stick droit", texteCoup, "miroir : profil ${(Miroir.slot ?: 0) + 1}", true)
    else demanderStick(st, regle, texteCoup)
    prefs.getString("sCoupAutre_${pr}_${1 - st}", null)?.let { coupCroise[1 - st] = true; demanderStick(1 - st, it, "coup rapide sur le stick $nom (autre stick)") }
    finCoupIntelligente(st, jeton, maintenant, nom)
}

/**
 * Fin intelligente (3.444) : le stick reprend son réglage quand tu as fini, c'est-à-dire quand il reste calme près du centre (moins de 10 % pendant 0,3 s),
 * au plus tôt 0,3 s après le coup et au plus tard à la durée maximale réglée.
 */
internal const val FIN_MIN_MS = 300L
internal const val FIN_CALME_MS = 300L

internal const val RETOUR_MIXTE_MS = 500L
/** Le réglage que reprendrait le stick droit après le coup porte le bord de la règle du coup en cours. */
private fun MainActivity.retourPorteLeCoup(): Boolean {
    if (!courbeMixteActive() || !coupActif[1] || rotationCourante[1] >= 0 || coupDouble[1]) return false
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val coup = regleCoup(p, scufProfile, 1) ?: return false
    coupActif[1] = false
    val cible = try { retourStick(1) } finally { coupActif[1] = true }
    return cible != null && coupPourBord(cible) == coup
}

internal fun MainActivity.finCoupRotation(st: Int, jeton: Int, debut: Long) = finCoupIntelligente(st, jeton, debut, if (st == 0) "gauche" else "droit")

private fun MainActivity.finCoupIntelligente(st: Int, jeton: Int, debut: Long, nom: String) {
    main.postDelayed({
        if (coupJetonPublic[st] != jeton) return@postDelayed   // un autre coup rapide a suivi : c'est lui qui décide de la fin
        if (anticipe[st] || rotAnticipee[st] >= 0) { finCoupIntelligente(st, jeton, debut, nom); return@postDelayed }   // 3.494 : un geste a commencé
        val maintenant = System.currentTimeMillis()
        val calme = calmeDepuis[st] != 0L && maintenant - calmeDepuis[st] >= FIN_CALME_MS
        // 3.514 : si le retour porte déjà le bord de ce coup (courbe mixte), la durée minimale tombe à 0,5 s (le stick reste prêt pour un autre coup)
        val mixte = st == 1 && retourPorteLeCoup()
        val minimum = if (mixte) minOf(tempoCoup(4).toLong(), retourMixteMs()) else tempoCoup(4).toLong()
        if (maintenant - debut < minimum || (!calme && maintenant - debut < coupDureeMs())) { finCoupIntelligente(st, jeton, debut, nom); return@postDelayed }
        val avait = coupActif[st]
        coupActif[st] = false; coupDouble[st] = false; rotationCourante[st] = -1; val parBord = coupParBord[st]; coupParBord[st] = false
        val surMiroir = coupMiroir[st]; coupMiroir[st] = false
        if (surMiroir) retourMiroir("fin du coup")
        if (avait && !parBord && !surMiroir) retourStick(st)?.let { demanderStick(st, it, "fin du coup rapide sur le stick $nom") }
        // 3.518 : retour rapide (courbe mixte) : un autre coup a-t-il suivi juste après ? La durée du retour s'ajuste
        if (avait && mixte && maintenant - debut < tempoCoup(4)) main.postDelayed({ noterRetourMixte(coupEnCours()) }, 300L)
        if (coupCroise[1 - st]) { coupCroise[1 - st] = false; retourStick(1 - st)?.let { demanderStick(1 - st, it, "fin du coup rapide (autre stick)") } }
    }, 50L)
}

/** Gâchette appuyée : double appui (deux appuis courts en moins de 0,35 s) tout de suite, appui long vérifié 0,6 s plus tard. */
private fun MainActivity.gachetteAppuyee(s: Int) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val pr = scufProfile
    val maintenant = System.currentTimeMillis()
    val nom = if (s == 0) "L2" else "R2"
    gachetteAppui[s] = maintenant
    noterEvenement(if (s == 0) "L2t" else "R2t")   // 3.535
    // 3.516 : une habitude prévoit un coup avec cette gâchette : le lien rapide se met en place dès l'appui, avant le geste
    if (anticipationActive() && !modePrudent() && lienRapideUtile() && regleHabitudeGachette(s) != null) { preparerLienRapide(); if (scuf.ready) scuf.garderLienRapide(3000L) }
    if (gachetteAppuiCourt[s] && maintenant - gachetteLacheeA[s] < seuilRegle(6)) {
        gachetteDouble[s] = true
        prefs.getString("gDouble_${pr}_$s", null)?.let { demanderAction(s, it, "$nom tapée deux fois") }
    }
    val tampon = maintenant
    main.postDelayed({
        if (!gachetteTenue[s] || gachetteAppui[s] != tampon) return@postDelayed
        gachetteLongue[s] = true
        situationL2Longue(s)   // 3.531
        val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val prof = scufProfile
        // 3.534 : après une bascule, scufProfile est le profil basculé : ses propres règles « tenue longtemps » s'appliquent
        if (!gachetteDouble[s]) p.getString("gLong_${prof}_$s", null)?.let { demanderAction(s, it, "$nom tenue longtemps") }
        for (st in 0..1) p.getString("sLong_${prof}_${s}_$st", null)?.let { demanderStick(st, it, "$nom tenue longtemps") }
    }, dureeTenueLongue())
}

/** 3.495 : « tenue longtemps » plus tard dans le pack Shooteur de 2K26 (le Fadeaway au poste a le temps de servir), sinon le réglage choisi ; 1,5 s depuis la 3.497. */
internal fun MainActivity.dureeTenueLongue(): Long {
    val g = JEUX_REGLAGE.firstOrNull { it.id == "nba2k26" }
    val shooteur = g != null && jeuReglageActif(g, scufProfile) && packChoisi(g)?.id == "nbashooteur"
    return if (shooteur) maxOf(seuilRegle(5), 1500L) else seuilRegle(5)
}

/** Gâchette lâchée : fin de l'appui long et du double appui ; elle et les sticks concernés reprennent leur réglage. */
private fun MainActivity.gachetteLachee(s: Int) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val pr = scufProfile
    val maintenant = System.currentTimeMillis()
    val nom = if (s == 0) "L2" else "R2"
    val longue = gachetteLongue[s]; val double = gachetteDouble[s]
    noterEvenement(if (s == 0) "L2r" else "R2r")   // 3.535
    if (s == 0 && Situation.actif) main.post { evaluerSituation() }   // 3.533 : L2 lâchée : la situation est réévaluée tout de suite
    if (reglesTenueEnvoyees[s] && prefs.contains("sLong_${pr}_${s}_1")) noterTenueLongue(s, longue)   // 3.524
    gachetteAppuiCourt[s] = !double && maintenant - gachetteAppui[s] < 300L
    gachetteLacheeA[s] = maintenant
    gachetteLongue[s] = false; gachetteDouble[s] = false
    if ((longue && prefs.contains("gLong_${pr}_$s")) || (double && prefs.contains("gDouble_${pr}_$s")))
        retourGachette(s)?.let { demanderAction(s, it, "$nom lâchée") }
    if (longue) for (st in 0..1) if (prefs.contains("sLong_${pr}_${s}_$st") && !prefs.contains("sRelache_${pr}_${s}_$st"))
        retourStick(st)?.let { demanderStick(st, it, "$nom lâchée après un appui long") }
}

/** Retire les règles ajoutées en 3.434 d'un stick. */
internal fun android.content.SharedPreferences.Editor.sansReglesPlusStick(pr: Int, side: Int): android.content.SharedPreferences.Editor {
    for (d in 0..3) remove("sDir_${pr}_${d}_$side")
    for (d in 0..7) remove("sCoupDir_${pr}_${d}_$side")
    for (k in 0..3) { remove("sRot_${pr}_${k}_$side"); remove("sRotL2_${pr}_${k}_$side") }
    for (src in 0..1) remove("sLong_${pr}_${src}_$side")
    return remove("sCoup_${pr}_$side").remove("sCoup2_${pr}_$side").remove("sCoupL2_${pr}_$side").remove("sCoupAutre_${pr}_$side")
        .remove("sStable_${pr}_$side").remove("sApresTir_${pr}_$side")
}

/** Retire les règles ajoutées en 3.434 d'une gâchette. */
internal fun android.content.SharedPreferences.Editor.sansReglesPlusGachette(pr: Int, side: Int): android.content.SharedPreferences.Editor =
    remove("gLong_${pr}_$side").remove("gDouble_${pr}_$side").remove("gVite_${pr}_$side").remove("gMi_${pr}_$side")

/** Ce que reprend un stick quand un déclencheur se relâche : une source encore active, sinon son entrée d'origine. */
internal fun MainActivity.retourStick(st: Int): String? {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    val r = regleEncoreTenue(st) ?: (if (st == 1) regleArmement() else null) ?: p.getString("sRetour_${pr}_$st", null) ?: p.getString("sRepos_${pr}_$st", null)
        ?: p.getString("sRelache_${pr}_0_$st", null) ?: p.getString("sRelache_${pr}_1_$st", null)
    // 3.510 : stick droit au repos : le coup armé plutôt que la règle du stick gauche (même objectif), après un coup, deux sticks relâchés, une annulation
    return if (st == 1 && r != null) armementSur(r) ?: r else r
}

/** Ce que reprend une gâchette quand un déclencheur de stick se relâche. */
internal fun MainActivity.retourGachette(c: Int): String? {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    // 3.506 : un stick relâché qui a une règle « relâché » pour cette gâchette passe avant la base (avant, « plus à fond » ramenait la base du pack)
    return gachetteGardee(c) ?: (0..1).firstNotNullOfOrNull { src -> if (!autreStickPousse[src]) p.getString("gRepos_${pr}_${src}_$c", null) else null }
        ?: p.getString("gRetour_${pr}_$c", null) ?: p.getString("gRepos_${pr}_0_$c", null)
        ?: p.getString("gRepos_${pr}_1_$c", null) ?: p.getString("relache_${pr}_${1 - c}", null)
}

internal fun MainActivity.suiviGachettes() {
    suiviGachettesSeules()
    // L2 + R2 ensemble : chaque stick passe à sa règle « sDeux_ » ; quand l'une est lâchée, il reprend celle de la gâchette encore tenue (ou sa base)
    val deux = gachetteTenue[0] && gachetteTenue[1]
    if (deux == deuxGachettesTenues) return
    deuxGachettesTenues = deux
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val pr = scufProfile
    for (st in 0..1) {
        if (!prefs.contains("sDeux_${pr}_$st")) continue
        if (deux) prefs.getString("sDeux_${pr}_$st", null)?.let { demanderStick(st, it, "tenue de L2 + R2") }
        else (regleEncoreTenue(st) ?: prefs.getString("sRelache_${pr}_0_$st", null) ?: prefs.getString("sRelache_${pr}_1_$st", null))
            ?.let { demanderStick(st, it, "relâchement de L2 + R2") }
    }
}

/** 3.498 : durée minimale d'appui avant les règles « L2 / R2 tenue » (les petits appuis ne coûtent plus d'écriture). */
internal const val TENUE_MIN_MS = 150L
internal val reglesTenueEnvoyees = BooleanArray(2)
private val jetonTenue = IntArray(2)

/** Faut-il appliquer les règles « tenue » ? Seulement si l'appui a duré au moins TENUE_MIN_MS (fonction pure, testée). */
internal fun appuiAssezLong(dureeMs: Long): Boolean = dureeMs >= TENUE_MIN_MS

private fun MainActivity.envoyerReglesTenue(s: Int) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    reglesTenueEnvoyees[s] = true
    prefs.getString("tient_${pr}_$s", null)?.let { demanderAction(1 - s, it, "tenue de ${if (s == 0) "L2" else "R2"}") }
    // 3.509 : si l'habitude de cette gâchette prévoit le coup, elle passe d'abord : la règle « tenue » du stick droit ne l'écrase plus
    val habitude = habitudeGachettePrete(s)
    // 3.524 : tenue longue habituelle : la règle « tenue longtemps » du stick droit part dès l'appui
    val longueDirecte = if (!habitude && tenueLongueHabituelle(s)) prefs.getString("sLong_${pr}_${s}_1", null) else null
    for (st in 0..1) prefs.getString("sTient_${pr}_${s}_$st", null)?.let { if (!(st == 1 && (habitude || longueDirecte != null))) demanderStick(st, it, "tenue de ${if (s == 0) "L2" else "R2"}") }
    longueDirecte?.let { demanderStick(1, it, "tenue de ${if (s == 0) "L2" else "R2"} (tenue longue habituelle)") }
    predireHabitude(s)
    planifierArmement()   // 3.506 : armement avec L2 tenue
}

private fun MainActivity.suiviGachettesSeules() {
    val alpha = alphaLissage()
    for (s in 0..1) {
        // Filtre médian (pics isolés écartés) puis lissage exponentiel ; sans lissage, la valeur brute
        val brute = if (alpha >= 1f) gachetteVal[s] else mediane3(s, gachetteVal[s])
        gachetteLissee[s] = lisser(gachetteLissee[s], brute, alpha)
        val v = gachetteLissee[s]
        val tenue = v > 0.35f
        val lachee = v < 0.10f
        val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
        val pr = scufProfile
        suiviVitesseEtMiCourse(s, gachetteVal[s], v)
        if (gachetteVal[s] > 0.05f) activite()
        if (!gachetteTenue[s]) {
            if (!tenue) continue
            gachetteTenue[s] = true
            gachetteAppuyee(s)
            if (s == 1) apresTir()
            // 3.498 : les règles « tenue » partent seulement si la gâchette est encore tenue 0,15 s plus tard (un petit appui ne change rien)
            reglesTenueEnvoyees[s] = false
            val jeton = ++jetonTenue[s]
            main.postDelayed({ if (gachetteTenue[s] && jetonTenue[s] == jeton) envoyerReglesTenue(s) }, TENUE_MIN_MS)
        } else if (lachee) {
            gachetteTenue[s] = false
            gachetteLachee(s)
            if (reglesTenueEnvoyees[s]) {
                prefs.getString("relache_${pr}_$s", null)?.let { demanderAction(1 - s, gachetteGardee(1 - s) ?: it, "relâchement de ${if (s == 0) "L2" else "R2"}") }
                // 3.512 : stick droit au repos : directement le coup armé (même objectif), sans passer par la règle puis l'armement
                for (st in 0..1) prefs.getString("sRelache_${pr}_${s}_$st", null)?.let { rel -> val r = regleEncoreTenue(st) ?: rel; val arme = if (st == 1) armementSur(r) else null
                    demanderStick(st, arme ?: r, "relâchement de ${if (s == 0) "L2" else "R2"}${if (arme != null) " (coup armé)" else ""}") }
                planifierArmement()
            }
            reglesTenueEnvoyees[s] = false
        }
    }
}

/** Action qu'un stick garde parce qu'une autre source (L2, R2 ou l'autre stick) est encore tenue ; null si aucune. Évite de revenir à la base alors qu'on tient toujours une autre gâchette. */
internal fun MainActivity.regleEncoreTenue(st: Int): String? {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val pr = scufProfile
    // 3.457 : ordre de priorité réglable (onglet Joysticks, « Priorités des règles »)
    for (source in ordreSources(prefs, "ordreStick", SOURCES_STICK.map { it.first })) {
        val r = when (source) {
            // 3.532 : plus « à fond » une fois le stick revenu près du centre ; direction d'abord pendant le tir maintenu (stick droit)
            "fond" -> if (stickAFond[st] && stickAmplitude[st] > 0.5f) (directionPendantFond(st) ?: prefs.getString("sFond_${pr}_$st", null)) else null
            "coup" -> if (coupActif[st] && !coupParBord[st] && !coupMiroir[st]) regleCoup(prefs, pr, st) else null
            "croise" -> if (coupCroise[st]) prefs.getString("sCoupAutre_${pr}_$st", null) else null
            "apresTir" -> if (apresTirActif[st]) prefs.getString("sApresTir_${pr}_$st", null) else null
            "stable" -> if (stableActif[st]) prefs.getString("sStable_${pr}_$st", null) else null
            "direction" -> if (stickDirection[st] >= 0) prefs.getString("sDir_${pr}_${stickDirection[st]}_$st", null) else null
            "longue" -> (0..1).firstNotNullOfOrNull { src -> if (gachetteLongue[src]) prefs.getString("sLong_${pr}_${src}_$st", null) else null }
            "deux" -> if (gachetteTenue[0] && gachetteTenue[1]) prefs.getString("sDeux_${pr}_$st", null) else null
            "deuxSticks" -> if (deuxSticksPousses) prefs.getString("sDeuxSticks_${pr}_$st", null) else null
            // 3.510 : stick droit, gâchette tenue dont l'habitude prévoit le coup : le coup prévu reste (la règle « tenue » ne revient pas)
            "tient" -> (0..1).firstNotNullOfOrNull { src -> if (!gachetteTenue[src]) null else if (st == 1) (regleHabitudeGachette(src) ?: prefs.getString("sTient_${pr}_${src}_$st", null)) else prefs.getString("sTient_${pr}_${src}_$st", null) }
            "pousse" -> if (autreStickPousse[1 - st]) prefs.getString("sPousse_${pr}_$st", null) else null
            else -> null
        }
        if (r != null) return r
    }
    return null
}

/** Action qu'une gâchette garde parce qu'une autre source est encore active (l'autre gâchette tenue, ou un stick poussé qui a une règle pour elle) ; null si aucune. */
internal fun MainActivity.gachetteGardee(c: Int): String? {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val pr = scufProfile
    for (source in ordreSources(prefs, "ordreGachette", SOURCES_GACHETTE.map { it.first })) {
        val r = when (source) {
            "double" -> if (gachetteDouble[c]) prefs.getString("gDouble_${pr}_$c", null) else null
            "vite" -> if (gachetteVite[c]) prefs.getString("gVite_${pr}_$c", null) else null
            "mi" -> if (gachetteMi[c]) prefs.getString("gMi_${pr}_$c", null) else null
            "longue" -> if (gachetteLongue[c]) prefs.getString("gLong_${pr}_$c", null) else null
            "fond" -> (0..1).firstNotNullOfOrNull { src -> if (stickAFond[src]) prefs.getString("gFond_${pr}_${src}_$c", null) else null }
            "deuxSticks" -> if (deuxSticksPousses) prefs.getString("gDeuxSticks_${pr}_$c", null) else null
            "tient" -> if (gachetteTenue[1 - c]) prefs.getString("tient_${pr}_${1 - c}", null) else null
            "pousse" -> (0..1).firstNotNullOfOrNull { src -> if (autreStickPousse[src]) prefs.getString("gPousse_${pr}_${src}_$c", null) else null }
            else -> null
        }
        if (r != null) return r
    }
    return null
}

/**
 * Suivi du mouvement des sticks : quand un stick est poussé (plus de 50 % pendant 0,3 s) ou revient au repos (moins de 15 % pendant 0,5 s),
 * l'autre stick passe à l'action prévue (réglages sPousse_ et sRepos_ du stick visé). Les seuils et les délais évitent de changer à chaque va-et-vient.
 */
internal fun MainActivity.suiviSticks(brute: FloatArray) {
    // Lecture lissée (lissage exponentiel simple) : c'est elle qui décide des changements automatiques des sticks
    val alpha = alphaLissage()
    for (s in 0..1) stickLisse[s] = lisser(stickLisse[s], if (alpha >= 1f) brute[s] else mediane3(2 + s, brute[s]), alpha)
    val amplitude = floatArrayOf(stickLisse[0], stickLisse[1])
    suiviSticksAutre(amplitude)
    suiviCoups(brute)
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val pr = scufProfile
    // Stick poussé à fond : ce stick et les gâchettes passent à leur règle « à fond », puis reprennent la leur sous 85 %
    // 3.455 : le stick gauche (déplacement) doit rester à fond 0,4 s, sinon courir suffisait à déclencher la règle ; pas d'attente pour la direction de F1
    val maintenant = System.currentTimeMillis()
    val f1 = JEUX_REGLAGE.firstOrNull { it.id == "f1" }?.let { jeuReglageActif(it, pr) } == true
    for (s in 0..1) {
        val nom = if (s == 0) "gauche" else "droit"
        val a = amplitude[s]
        noterPosition(s, a)   // 3.537 : carte de vos positions
        // 3.528 : temps passé au sommet, mesuré pour les coups rapides
        if (a > 0.95f) { if (fondDepuis[s] == 0L) fondDepuis[s] = maintenant } else { if (s == 1 && fondDepuis[s] != 0L) { sejourHautMs = maintenant - fondDepuis[s]; sejourHautA = maintenant }; fondDepuis[s] = 0L }
        // 3.545 : le réseau peut reconnaître un tir maintenu avant le délai appris
        val parReseau = s == 1 && fondDepuis[s] != 0L && maintenant - fondDepuis[s] < delaiFond() && tirTotDecide()
        val tenuAssez = if (s == 1) (!aUnCoupRapide(prefs, pr, 1) || (fondDepuis[s] != 0L && maintenant - fondDepuis[s] >= delaiFond()) || parReseau)
            else f1 || (fondDepuis[s] != 0L && maintenant - fondDepuis[s] >= FOND_GAUCHE_MS)
        if (!stickAFond[s] && a > 0.95f && tenuAssez && !(s == 1 && coupEnCours())) {
            sousFondDepuis[s] = 0L
            stickAFond[s] = true
            if (s == 1) noterFondDebut()   // 3.527 : diagnostic
            if (parReseau && aUnCoupRapide(prefs, pr, 1)) { val gain = delaiFond() - (maintenant - fondDepuis[s]); noterGainTirTot(gain); noterJournal("Réseau", "tir maintenu reconnu tôt", "règle « à fond » $gain ms avant le délai appris", false) }
            if (s == 1) noterEvenement("TIR" + (secteurCourant[1].takeIf { it in 0..3 }?.toString() ?: ""))   // 3.535
            // 3.541 : double miroir : bascule sur le profil qui porte déjà les règles « à fond » au lieu de les écrire
            val regleTir = if (s == 1) (directionPendantFond(1) ?: prefs.getString("sFond_${pr}_1", null)) else null   // 3.555 : pour l'Oracle
            if (s == 1 && cerveauDejaBascule(regleTir)) { ++jetonGachetteStickPublic[1]; val m = miroirFondActif(); noterJournal("Stick droit", "stick droit à fond", "déjà sur le profil ${((m?.slot) ?: 0) + 1} grâce à l'IA : rien écrit", true); noterTirOracle(regleTir, if (m === MiroirFond) "fond" else "oracle") }   // 3.560
            else if (s == 1 && miroirPourFond() && basculerMiroir(MiroirFond)) { ++jetonGachetteStickPublic[1]; noterJournal("Stick droit", "stick droit à fond", "miroir « à fond » : profil ${(MiroirFond.slot ?: 0) + 1}", true); noterTirOracle(regleTir, "fond") }
            else if (s == 1 && miroirPourOracle() && basculerMiroir(MiroirOracle)) { ++jetonGachetteStickPublic[1]; noterJournal("Oracle", "tir prévu", "bascule sur le profil ${(MiroirOracle.slot ?: 0) + 1} (${nomCourt(regleTir ?: "")}) : rien écrit", true); noterTirOracle(regleTir, "oracle") }
            else {
            if (s == 1) noterTirOracle(regleTir, "autre")
            (directionPendantFond(s) ?: prefs.getString("sFond_${pr}_$s", null))?.let { if (s == 1 && !modePrudent()) passeDroit = true; if (s == 1) noterRegleFond(it); demanderStick(s, it, "stick $nom à fond") }
            gachettesPlusTard(s, f1) { for (c in 0..1) prefs.getString("gFond_${pr}_${s}_$c", null)?.let { demanderAction(c, it, "stick $nom à fond") } }
            }
        }
        if (a < FOND_SORTIE) { if (sousFondDepuis[s] == 0L) sousFondDepuis[s] = maintenant } else sousFondDepuis[s] = 0L
        if (stickAFond[s] && (sortieFond(a, sousFondDepuis[s], maintenant) || a < 0.2f)) {   // 3.532 : stick revenu au centre : sortie tout de suite
            stickAFond[s] = false
            if (s == 1) noterFondFin(a)   // 3.527 : diagnostic
            val fondM = if (s == 1) miroirFondActif() else null
            if (fondM != null) { ++jetonGachetteStickPublic[1]; retourMiroir("fin du tir", fondM) }   // 3.541 : rien à écrire au retour ; 3.552 : les demandes mises en attente partent maintenant
            else {
            if (prefs.contains("sFond_${pr}_$s")) retourStick(s)?.let { if (s == 1 && !modePrudent()) passeDroit = true; demanderStick(s, it, "stick $nom plus à fond") }
            gachettesPlusTard(s, f1) { for (c in 0..1) if (prefs.contains("gFond_${pr}_${s}_$c")) retourGachette(c)?.let { demanderAction(c, it, "stick $nom plus à fond") } }
            }
            // 3.557 : la règle « deux sticks poussés » reportée pendant le tir part maintenant (si les deux sticks sont encore poussés)
            if (s == 1 && TirPrioritaire.deuxApresTir) { TirPrioritaire.deuxApresTir = false; if (deuxSticksPousses) prefs.getString("sDeuxSticks_${pr}_1", null)?.let { demanderStick(1, it, "deux sticks poussés (après le tir)") } }
        }
    }
    // Les deux sticks poussés ensemble
    val deux = autreStickPousse[0] && autreStickPousse[1]
    if (deux != deuxSticksPousses) {
        deuxSticksPousses = deux
        val raison = if (deux) "deux sticks poussés" else "deux sticks relâchés"
        for (st in 0..1) if (prefs.contains("sDeuxSticks_${pr}_$st")) {
            // 3.557 : tir maintenu prioritaire : le stick droit garde la règle de son tir, la règle « deux sticks » attend la fin du tir
            if (st == 1 && stickAFond[1] && tirPrioritaireActif() && fondEstUnTir()) {
                TirPrioritaire.deuxApresTir = deux
                if (deux) { TirPrioritaire.reportes++; noterJournal("Stick droit", raison, "tir maintenu en cours : la règle attend la fin du tir", false) }
                continue
            }
            (if (deux) prefs.getString("sDeuxSticks_${pr}_$st", null) else retourStick(st))?.let { demanderStick(st, it, raison) }
        }
        for (c in 0..1) if (prefs.contains("gDeuxSticks_${pr}_$c"))
            (if (deux) prefs.getString("gDeuxSticks_${pr}_$c", null) else retourGachette(c))?.let { demanderAction(c, it, raison) }
    }
}

/*
 * 3.506 : les règles des gâchettes qui suivent un stick (poussé, relâché, à fond, plus à fond) attendent que l'état du stick tienne 0,4 s.
 * Un nouvel état du même stick annule ce qui attendait : les allers-retours rapides en dribble n'écrivent plus rien. F1 garde l'effet immédiat (braquer).
 */
internal const val GACHETTE_STICK_MS = 400L
private val jetonGachetteStick = IntArray(2)
internal val jetonGachetteStickPublic get() = jetonGachetteStick   // 3.541 : le miroir « à fond » annule les gâchettes en attente
private fun MainActivity.estF1(): Boolean = JEUX_REGLAGE.firstOrNull { it.id == "f1" }?.let { jeuReglageActif(it, scufProfile) } == true
private fun MainActivity.gachettesPlusTard(src: Int, tout: Boolean, action: () -> Unit) {
    val jeton = ++jetonGachetteStick[src]
    if (tout) { action(); return }
    main.postDelayed({ if (jeton == jetonGachetteStick[src]) action() }, GACHETTE_STICK_MS)
}

/*
 * 3.509 : les règles d'un stick qui suivent l'autre stick (poussé, relâché) attendent que son état tienne 0,4 s en tout (délai de détection compris).
 * Un nouvel état annule ce qui attendait : les allers-retours rapides n'écrivent plus rien. F1 garde l'effet immédiat.
 */
internal const val STICK_AUTRE_MS = 400L
private val jetonStickAutre = IntArray(2)
private fun MainActivity.sticksPlusTard(src: Int, dejaAttendu: Long, action: () -> Unit) {
    val jeton = ++jetonStickAutre[src]
    val reste = if (estF1()) 0L else (STICK_AUTRE_MS - dejaAttendu).coerceAtLeast(0L)
    if (reste == 0L) { action(); return }
    main.postDelayed({ if (jeton == jetonStickAutre[src]) action() }, reste)
}

private fun MainActivity.suiviSticksAutre(amplitude: FloatArray) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val pr = scufProfile
    val maintenant = System.currentTimeMillis()
    for (src in 0..1) {
        val cible = 1 - src
        val nom = if (src == 0) "gauche" else "droit"
        val franchi = if (!autreStickPousse[src]) amplitude[src] > 0.5f else amplitude[src] < 0.15f
        if (!franchi) { autreStickDepuis[src] = 0L; continue }
        // Un geste du stick droit (coup rapide, rotation) ne compte pas comme « stick droit poussé »
        if (src == 1 && !autreStickPousse[src] && coupEnCours()) { autreStickDepuis[src] = 0L; continue }
        if (autreStickDepuis[src] == 0L) autreStickDepuis[src] = maintenant
        val delais = delaisSticksMs()
        val nba = src == 0 && JEUX_REGLAGE.firstOrNull { it.id == "nba2k26" }?.let { jeuReglageActif(it, pr) } == true
        // 3.494 : le stick droit qui a des coups rapides ne compte comme « poussé » qu'au-delà de la durée d'un geste (un coup rapide est déjà revenu)
        val geste = src == 1 && !autreStickPousse[src] && aUnCoupRapide(prefs, pr, 1)
        val attente = maxOf(if (nba) NBA_SUIVI_GAUCHE_MS else if (autreStickPousse[src]) delais.second else delais.first, if (geste) coupGesteMs() else 0L)
        if (maintenant - autreStickDepuis[src] < attente) continue
        autreStickDepuis[src] = 0L
        autreStickPousse[src] = !autreStickPousse[src]
        noterEvenement(if (src == 0) (if (autreStickPousse[src]) "SGp" else "SGr") else (if (autreStickPousse[src]) "SDp" else "SDr"))   // 3.535
        if (autreStickPousse[src]) {
            sticksPlusTard(src, attente) { if (!(cible == 1 && coupEnCours())) prefs.getString("sPousse_${pr}_$cible", null)?.let { r -> val arme = if (cible == 1) armementSur(r) else null; demanderStick(cible, arme ?: r, if (arme != null) "armement : coup rapide prêt (stick $nom poussé)" else "stick $nom poussé") } }
            if (src == 0) predireDeplacement()
            gachettesPlusTard(src, estF1()) { for (c in 0..1) prefs.getString("gPousse_${pr}_${src}_$c", null)?.let { if (!(gachetteTenue[1 - c] && prefs.contains("tient_${pr}_${1 - c}"))) demanderAction(c, gachetteGardee(c) ?: it, "stick $nom poussé") } }
        } else {
            sticksPlusTard(src, attente) { if (!(cible == 1 && coupEnCours())) prefs.getString("sRepos_${pr}_$cible", null)?.let { rep -> val r = regleEncoreTenue(cible) ?: rep; val arme = if (cible == 1) armementSur(r) else null; demanderStick(cible, arme ?: r, if (arme != null) "armement : coup rapide prêt (stick $nom relâché)" else "stick $nom relâché") } }
            gachettesPlusTard(src, estF1()) { for (c in 0..1) prefs.getString("gRepos_${pr}_${src}_$c", null)?.let { rep -> demanderAction(c, gachetteGardee(c) ?: rep, "stick $nom relâché") } }
        }
    }
}

/** Demande l'action d'un stick : elle entre dans la file des changements automatiques (gâchettes comprises), rien n'est écrasé. */
internal fun MainActivity.demanderStick(side: Int, id: String, raison: String) {
    if (side == 1) { noterIdDemande(raison, id); if (declencheurCoupe(raison, id)) return }   // 3.549, 3.551 : déclencheur ou règle retiré par l'évolution du pack
    if (!compterRegle(raison)) return
    fileAuto.ajouter(DemandeAuto(true, side, id, raison))
    appliquerVoulues()
}

/**
 * Applique à un stick l'action choisie (précis, équilibré, vif) : couches de courbe, forme et préréglage nommé, puis écrit dans la manette (codes connus seulement).
 * id = null : l'action est détachée, les réglages actuels restent. Un choix explicite peut être le réglage d'un jeu, avec sa variante quand une gâchette est tenue.
 */
internal fun MainActivity.actionStickAppliquer(side: Int, id: String?, essai: Int = 0, raison: String? = null, jeuId: String? = null, reglageId: String? = null, sansEcriture: Boolean = false, completer: Boolean = false) {
    val pr = scufProfile
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val a = ACTIONS_STICK.firstOrNull { it.id == id }
    if (a == null) { prefs.edit().remove("actionStick_${pr}_$side").remove("valeurStick_${pr}_$side").also { if (raison == null) it.remove("reglageStick_${pr}_$side") }.apply(); return }
    val jeu = (JEUX_REGLAGE + TYPES_STICK).firstOrNull { it.id == jeuId }
    val reglage = if (jeu != null && reglageId != null) reglageDe(jeu.id, side, reglageId) else null
    if (!layersReady(avertir = raison == null)) {
        // layersReady a lancé la lecture de la manette : on réessaie quand elle est finie (3 essais, toutes les 3 s)
        if (scuf.ready && essai < 3) main.postDelayed({ actionStickAppliquer(side, id, essai + 1, raison, jeuId, reglageId, sansEcriture, completer) }, 3000)
        else main.post { rebuildKeepScroll() }
        return
    }
    // Courbes de ce stick dans ce jeu, prises dans les courbes ajoutées à l'appli (profilStick) ; sans profil, celles de l'objectif
    val formesStick = reglage?.formes ?: profilStick(jeu?.id ?: "", side, a.id)
    // Place automatique de la courbe (selon l'objectif et la hauteur du stick) : répartie entre les couches, et appliquée aux points enregistrés et envoyés
    val placeTotale = hauteurPour(a.id) + (reglage?.ajuste ?: 0) + ajusteHauteur(pr, side)
    val (seq, pts) = if (formesStick != null) formesStick to pointsPlaces(formesStick, placeTotale) else combinaisonPlacee(a.id, placeTotale)
    val places = repartirPlace(placeTotale, seq.size)
    val lettres = listOf("A", "B", "C", "D")
    val ed = prefs.edit()
    for (i in 0..3) {
        val l = lettres[i]
        ed.putInt("curve${l}_${pr}_$side", seq.getOrElse(i) { Curve.LINEAR.remplacante() }.ordinal)
            .putBoolean("curveOn${l}_${pr}_$side", true)
            .putInt("curveH${l}_${pr}_$side", places.getOrElse(i) { 0 })
    }
    // Choix explicite : le réglage de jeu est retenu pour ce stick, avec la variante quand une gâchette est tenue
    if (raison == null) {
        if (jeu != null) ed.putString("reglageStick_${pr}_$side", jeu.id + (reglage?.let { ":" + it.id } ?: "")) else ed.remove("reglageStick_${pr}_$side")
        if (jeu != null) {
            ecrireReglesStick(ed, pr, side, jeu.id, reglage, completer)
        }
    }
    // Réglage créé avec sa propre forme (packs) : elle prime sur celle de l'objectif et sur celles des courbes (formeFinale)
    val forme = reglage?.forme ?: formePour(a.id, side)
    val cote = if (side == 0) "Gauche" else "Droit"
    val nomA = if (jeu != null) (reglage?.nom ?: "préréglage ${jeu.nom} (${a.nom})") else a.nom
    val nom = if (jeu != null && raison == null) (if (reglage != null) "${jeu.nom} — ${reglage.nom} · $cote" else nomPresetJeu(jeu, side, true)) else "${a.nom} · $cote"
    ed.putString("sigStick_${pr}_$side", signatureStick(side, a.id, jeuId, reglageId) + (if (side == 1 && jeu != null) suffixeBord(cleStick(jeu.id, reglage)) else ""))
    ed.putInt("formeStick_${pr}_$side", forme).putBoolean("formeExplicite_${pr}_$side", reglage?.forme != null).putString("actionStick_${pr}_$side", a.id).putString("valeurStick_${pr}_$side", if (jeu != null) cleStick(jeu.id, reglage) else a.id)
        .putString("presetNom_${pr}_s$side", nom).putInt("presetForme_$nom", forme).apply()
    if (raison == null && jeu != null && jeu.id !in JEUX_MENUS_COMPLETS) sansReglesIdentiquesStick(pr, side)
    saveStickPreset(side, if (side == 1 && jeu != null) avecTimingTir(cleStick(jeu.id, reglage), avecBordDuCoup(cleStick(jeu.id, reglage), pts)) else pts)
    val liste = savedPresets(true); liste.removeAll { it.first == nom }
    liste.add(nom to pts); storePresets(true, liste)
    presetSel.remove("s$side")
    majDiagonale(side)
    if (!sansEcriture) {
        saveState(); verifSilencieuse = true
        ecritureMinimale = raison != null
        if (side == 1) stickDroitDirect = null
        if (raison != null && jeu != null) commencerCapture(cleStick(jeu.id, reglage) + (if (side == 1) suffixeBord(cleStick(jeu.id, reglage)) else ""), true, side)
        if (raison == null) oublierTramesPretes()
        try { applyLayers() } finally { ecritureMinimale = false; finirCapture() }
    }
    dernierChangementStick = "${if (side == 0) "stick gauche" else "stick droit"} → $nomA à ${heure()}" + (raison?.let { " ($it)" } ?: "") + (capuchonHauteur(pr, side)?.let { " [stick $it]" } ?: "")
    if (jeu != null && raison == null) setStreams(modeFor(currentTab))
    if (!sansEcriture) { main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 1500) }
}

/** Demande l'action pour une gâchette : elle entre dans la file des changements automatiques, un changement part à la fois (pause selon la vitesse choisie). */
internal fun MainActivity.demanderAction(side: Int, id: String, raison: String) {
    if (declencheurGachetteCoupe(side, raison)) return   // 3.559 : déclencheur de gâchette retiré par l'évolution du pack
    if (!compterRegle(raison)) return
    fileAuto.ajouter(DemandeAuto(false, side, id, raison))
    appliquerVoulues()
}

/** Jeux activés pour ce profil, avec leur vitesse conseillée. */
internal fun MainActivity.jeuxActifsVitesse(): List<Pair<JeuReglage, Int>> =
    JEUX_REGLAGE.filter { jeuReglageActif(it, scufProfile) }.mapNotNull { g -> VITESSE_JEU[g.id]?.let { g to it } }

/** Vitesse choisie à la main dans les cartes Sticks et Gâchettes ; null = selon le jeu activé. */
internal fun MainActivity.vitesseChoisie(): Int? = getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("vitesseAuto", -1).takeIf { it in 0..3 }

/** Vitesse appliquée : celle choisie à la main, sinon la plus rapide des jeux activés, sinon rapide. */
internal fun MainActivity.vitesseAuto(): Int = vitesseChoisie() ?: (jeuxActifsVitesse().maxOfOrNull { it.second } ?: 2)

/** Pause minimale entre deux changements automatiques (gâchettes et sticks) ; en plus, la manette doit avoir fini d'écrire le changement précédent. */
internal fun MainActivity.pauseAutoMs(): Long = longArrayOf(1000L, 500L, 250L, 80L)[vitesseAuto()]

/** Temps qu'un stick doit rester poussé, puis relâché, pour être pris en compte (évite de changer à chaque va-et-vient). */
internal fun MainActivity.delaisSticksMs(): Pair<Long, Long> = when (vitesseAuto()) { 0 -> 300L to 500L; 1 -> 200L to 350L; 2 -> 120L to 250L; else -> 60L to 150L }

internal fun MainActivity.vitesseAutoViews(): List<View> {
    val niveaux = listOf("Selon le jeu activé (recommandé)", "Prudent : 1 s entre deux changements", "Normal : 0,5 s", "Rapide : 0,25 s", "Maximum : dès que la manette a fini")
    val idx = (vitesseChoisie() ?: -1) + 1
    val actifs = jeuxActifsVitesse()
    val info = when {
        vitesseChoisie() != null -> "Vitesse choisie : ${NOMS_VITESSE[vitesseAuto()]}."
        actifs.isEmpty() -> "Aucun jeu activé : vitesse Rapide."
        else -> "Vitesse appliquée : ${NOMS_VITESSE[vitesseAuto()]} (" + actifs.joinToString(", ") { "${it.first.nom} : ${NOMS_VITESSE[it.second].lowercase()}" } + ")."
    }
    return listOf(label("Vitesse des changements automatiques"), spinner(niveaux, idx) { k ->
        if (k == idx) return@spinner
        getSharedPreferences("etat", Context.MODE_PRIVATE).edit().apply { if (k == 0) remove("vitesseAuto") else putInt("vitesseAuto", k - 1) }.apply()
        rebuildKeepScroll()
    }, body(info), label("Lissage des changements automatiques"), spinner(NIVEAUX_LISSAGE, getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("lissageAuto", 1).coerceIn(0, 2)) { k ->
        getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putInt("lissageAuto", k).apply()
    }, body("Lisse la lecture de L2, R2 et des sticks qui déclenche les changements automatiques (filtre médian qui écarte les mesures isolées fausses, puis lissage exponentiel simple), pour qu'un réglage ne bascule pas en boucle quand tu restes juste à la limite. La réponse de la manette n'est pas touchée. Plus c'est fort, plus le changement arrive un peu plus tard."))
}

internal const val REGROUPEMENT_MS = 50L
internal var demandesApresTir = 0   // 3.552 : demandes mises en attente pendant un tir sur le miroir « à fond »
private fun nomCible(d: DemandeAuto) = if (d.stick) (if (d.side == 0) "Stick gauche" else "Stick droit") else (if (d.side == 0) "L2" else "R2")

internal val RAISONS_ECLAIR = listOf("coup rapide anticipé", "coup prévu", "enchaînement prévu", "armement", "coup anticipé corrigé en vol", "rotation anticipée", "rythme", "stick droit à fond", "stick droit plus à fond")

/*
 * 3.516 : après une écriture directe, le calcul complet du réglage attend que les trames directes soient parties (au plus 100 ms) :
 * l'envoi Bluetooth passe par le fil principal de l'appli, et le calcul (26 à 100 ms) retardait la trame suivante.
 */
internal var calculEnAttente = false
internal var calculsDifferes = 0
private fun MainActivity.apresEnvoiDirect(debut: Long, action: () -> Unit) {
    if (scuf.inactif() || !scuf.ready || System.currentTimeMillis() - debut >= 100L) { calculEnAttente = false; action(); return }
    calculEnAttente = true
    main.postDelayed({ apresEnvoiDirect(debut, action) }, 4L)
}

internal fun MainActivity.appliquerVoulues() {
    if (fileAuto.estVide()) return
    if (calculEnAttente) { main.removeCallbacks(autoPlanifie); main.postDelayed(autoPlanifie, 5L); return }
    // 3.517 : pendant la préchauffe du pack ou le banc d'essai, les changements attendent (ils partent juste après)
    if (prechauffeEnCours || bancActif) { main.removeCallbacks(autoPlanifie); main.postDelayed(autoPlanifie, 100L); return }
    val now = System.currentTimeMillis()
    // Des changements qui s'enchaînent (deux demandes en attente, ou le dernier changement date de moins de 2 s) : lien Bluetooth rapide, remis en équilibré 2 s après le dernier
    if (scuf.ready && (fileAuto.taille >= 2 || now - dernierAuto < 2000L)) scuf.lienRapide()
    val attente = if (passeDroit) 0L else pauseAutoMs() - (now - dernierAuto)
    passeDroit = false
    if (attente > 0) { main.removeCallbacks(autoPlanifie); main.postDelayed(autoPlanifie, attente); return }
    // La manette doit avoir fini d'écrire le changement précédent (1,5 s d'attente au plus, au cas où l'envoi resterait bloqué)
    if (!scuf.inactif() && now - dernierAuto < 1500L) { main.removeCallbacks(autoPlanifie); main.postDelayed(autoPlanifie, 40); return }
    // 3.508 : voie libre : pendant un geste du stick droit, les changements moins urgents (gâchettes, stick gauche, règles) attendent la fin du geste
    fileAuto.premiere()?.let { d0 -> if (!estPrioritaire(d0.raison) && gesteDroitEnCours(now)) { main.removeCallbacks(autoPlanifie); main.postDelayed(autoPlanifie, 40); return } }
    // 3.514 : regroupement : un changement non urgent attend 50 ms ; si un autre arrive pour la même cible, seul le dernier sera écrit
    fileAuto.premiere()?.let { d0 -> val age = now - d0.a; if (!modePrudent() && !estPrioritaire(d0.raison) && age < REGROUPEMENT_MS) { main.removeCallbacks(autoPlanifie); main.postDelayed(autoPlanifie, REGROUPEMENT_MS - age); return } }
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    // Une seule écriture à la fois : le premier changement qui a quelque chose à faire part, les autres attendent le prochain créneau, dans l'ordre
    while (true) {
        val d = fileAuto.prendre() ?: return
        if (miroirActif()) {
            // 3.547 : pendant un tir sur le miroir « à fond », une demande que le miroir porte déjà n'a rien à écrire (et ne force plus le retour)
            if (d.stick && miroirFondActif()?.let { it.reglesSticks[d.side] == d.id } == true) { noterJournal(nomCible(d), d.raison, "déjà dans le ${nomMiroir(miroirFondActif()!!)} : rien écrit", false); continue }
            // 3.552 : pendant un tir sur le miroir « à fond », une demande ordinaire (L2 relâchée, stick gauche…) attend la fin du tir au lieu de forcer le retour
            if (miroirFondActif() != null && !estPrioritaire(d.raison)) { fileAuto.remettreDevant(d); demandesApresTir++; return }
            retourMiroirActif("changement pendant le coup")   // 3.526
        }   // toute écriture se fait sur le profil joué
        val directAvant = d.stick && d.side == 1 && stickDroitDirect != null
        if (d.stick && d.side == 1) stickDroitDirect = null
        if (!estPrioritaire(d.raison) && fileAuto.aPlusRecent(d)) { noterJournal(nomCible(d), d.raison, "remplacé par un changement plus récent", false); continue }
        // 3.530 : demande ordinaire calculée avant une demande prioritaire déjà écrite pour la même cible : périmée
        if (demandePerimee(estPrioritaire(d.raison), d.a, dernierePrioritaire[d.cible])) { noterJournal(nomCible(d), d.raison, "remplacé par un changement plus récent", false); continue }
        if (estPrioritaire(d.raison)) dernierePrioritaire[d.cible] = d.a   // 3.509 : la demande normale reprend la main sur le stick droit
        val pr = scufProfile
        if (d.stick) {
            val rg = regleStickDe(d.id, d.side)
            val derniere = prefs.getString("valeurStick_${pr}_${d.side}", null)
            if (!scuf.ready || rg == null || (prefs.getString("actionStick_${pr}_${d.side}", null) == rg.action && (derniere == null || derniere == d.id))) continue
            // 3.455 : même courbe, même forme, même place que ce qui est déjà dans la manette (ex. deux tirs de 2K26) : rien n'est écrit, seul le nom change
            if (prefs.getString("sigStick_${pr}_${d.side}", null) == signatureStick(d.side, rg.action, rg.jeu?.id, rg.reglage?.id) + (if (d.side == 1 && rg.jeu != null) suffixeBord(d.id) else "")) {
                prefs.edit().putString("valeurStick_${pr}_${d.side}", d.id).apply()
                dernierChangementStick = "${if (d.side == 0) "stick gauche" else "stick droit"} → ${rg.reglage?.nom ?: rg.action} à ${heure()} (${d.raison}, réglage identique : rien écrit)"
                noterJournal(if (d.side == 0) "Stick gauche" else "Stick droit", d.raison, rg.reglage?.nom ?: rg.action, false)
                continue
            }
            dernierAuto = now
            noterJournal(if (d.side == 0) "Stick gauche" else "Stick droit", d.raison, rg.reglage?.nom ?: rg.action, true)
            // 3.507 : aussi l'armement, la correction en vol, la rotation anticipée et le rythme (aucune relecture après l'envoi)
            ecritureEclair = RAISONS_ECLAIR.any { d.raison.startsWith(it) }
            if (d.side == 1 && d.raison.startsWith("coup rapide anticipé") && sortieCoup == 0L) { ecritureCoupDemandee = true; sortieCoup = System.currentTimeMillis() }
            // 3.515 : écriture directe pour tous les changements (blocs déjà calculés pour ce réglage)
            val envoye = rg.jeu != null && ecrireDirectCible(true, d.side, d.id + (if (d.side == 1) suffixeBord(d.id) else ""))
            val eclair = ecritureEclair; ecritureEclair = false
            val calcul = { ecritureEclair = eclair; try { actionStickAppliquer(d.side, rg.action, raison = d.raison, jeuId = rg.jeu?.id, reglageId = rg.reglage?.id) } finally { ecritureEclair = false } }
            if ((envoye || directAvant) && !scuf.inactif() && !modePrudent()) { calculsDifferes++; if (directAvant) stickDroitDirect = d.id; apresEnvoiDirect(System.currentTimeMillis(), calcul) } else calcul()
        } else {
            val rg = regleGachetteDe(d.id, d.side)
            val derniere = prefs.getString("valeurGachette_${pr}_${d.side}", null)
            if (!scuf.ready || rg == null || (prefs.getString("actionGachette_${pr}_${d.side}", null) == rg.action && (derniere == null || derniere == d.id))) continue
            if (prefs.getString("sigGachette_${pr}_${d.side}", null) == signatureGachette(d.side, rg.action, rg.jeu?.id, rg.reglage?.id) + suffixeGachette(d.side, d.id)) {
                prefs.edit().putString("valeurGachette_${pr}_${d.side}", d.id).apply()
                dernierChangementGachette = "${if (d.side == 0) "L2" else "R2"} → ${rg.reglage?.nom ?: rg.action} à ${heure()} (${d.raison}, réglage identique : rien écrit)"
                noterJournal(if (d.side == 0) "L2" else "R2", d.raison, rg.reglage?.nom ?: rg.action, false)
                continue
            }
            dernierAuto = now
            noterJournal(if (d.side == 0) "L2" else "R2", d.raison, rg.reglage?.nom ?: rg.action, true)
            val envoye = rg.jeu != null && ecrireDirectCible(false, d.side, d.id + suffixeGachette(d.side, d.id))
            val calcul = { actionGachetteAppliquer(d.side, rg.action, raison = d.raison, jeuId = rg.jeu?.id, reglageId = rg.reglage?.id) }
            if (envoye && !scuf.inactif() && !modePrudent()) { calculsDifferes++; apresEnvoiDirect(System.currentTimeMillis(), calcul) } else calcul()
        }
        if (!fileAuto.estVide()) { main.removeCallbacks(autoPlanifie); main.postDelayed(autoPlanifie, pauseAutoMs()) }
        return
    }
}

/** Nom d'une action pour une gâchette : celui du dernier jeu activé s'il en a un, sinon le nom général. */
internal fun MainActivity.nomAction(side: Int, a: ActionGachette): String {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    // Le réglage de jeu choisi pour cette gâchette, sinon le dernier jeu activé
    val jeu = (prefs.getString("reglageGachette_${scufProfile}_$side", null) ?: prefs.getString("jeuGachettes_$scufProfile", null))?.substringBefore(":")
    return nomActionJeu(jeu, side, a)
}

/**
 * Applique à une gâchette l'action choisie : couches de courbe, course et préréglage nommé, puis écrit dans la manette (codes connus seulement).
 * id = null : l'action est détachée, les réglages actuels restent et se modifient à la main.
 */
internal fun MainActivity.actionGachetteAppliquer(side: Int, id: String?, essai: Int = 0, raison: String? = null, jeuId: String? = null, reglageId: String? = null, sansEcriture: Boolean = false, completer: Boolean = false) {
    val pr = scufProfile
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val a = ACTIONS_GACHETTE.firstOrNull { it.id == id }
    if (a == null) { prefs.edit().remove("actionGachette_${pr}_$side").remove("valeurGachette_${pr}_$side").also { if (raison == null) it.remove("reglageGachette_${pr}_$side") }.apply(); return }
    val jeu = JEUX_REGLAGE.firstOrNull { it.id == jeuId }
    val reglage = if (jeu != null && reglageId != null) REGLAGES_GACHETTES.firstOrNull { it.jeu == jeu.id && it.side == side && it.id == reglageId } else null
    if (!layersReady(avertir = raison == null)) {
        // layersReady a lancé la lecture de la manette : on réessaie quand elle est finie (3 essais, toutes les 3 s)
        if (scuf.ready && essai < 3) main.postDelayed({ actionGachetteAppliquer(side, id, essai + 1, raison, jeuId, reglageId, sansEcriture, completer) }, 3000)
        else main.post { rebuildKeepScroll() }
        return
    }
    // Course et courbe choisies pour cette action dans le catalogue de l'appli (profilGachette) : celles du jeu s'il y en a un, sinon celles de l'action ; « à fond » garde celles de son objectif
    val profil = reglage?.profil ?: profilGachette(jeu?.id ?: "", side, a.id)
    val valeurG = if (jeu != null) "${jeu.id}:${reglage?.id ?: "base"}" else a.id
    prefs.edit().putString("sigGachette_${pr}_$side", signatureGachette(side, a.id, jeuId, reglageId) + suffixeGachette(side, valeurG)).apply()
    // Place automatique de la courbe selon l'objectif de l'action (précis plus bas, réactif plus haut), répartie entre les couches et appliquée aux points
    val placeTotale = hauteurPour(a.objectif)
    val (seq, pts) = if (profil != null) profil.formes to pointsPlaces(profil.formes, placeTotale) else combinaisonPlacee(a.objectif, placeTotale)
    val places = repartirPlace(placeTotale, seq.size)
    val lettres = listOf("A", "B", "C", "D")
    val ed = prefs.edit()
    for (i in 0..3) {
        val l = lettres[i]
        ed.putInt("trigcurve${l}_${pr}_$side", seq.getOrElse(i) { Curve.LINEAR.remplacante() }.ordinal)
            .putBoolean("trigcurveOn${l}_${pr}_$side", true)
            .putInt("trigcurveH${l}_${pr}_$side", places.getOrElse(i) { 0 })
    }
    // Choix explicite : le réglage de jeu est retenu pour cette gâchette, avec les règles du préréglage qui la font changer (l'autre gâchette tenue ou lâchée)
    if (raison == null) {
        if (jeu != null) ed.putString("reglageGachette_${pr}_$side", jeu.id + (reglage?.let { ":" + it.id } ?: "")) else ed.remove("reglageGachette_${pr}_$side")
        if (jeu != null && reglage != null && reglage.explicite) {
            // Préréglage créé de zéro : ses règles telles quelles (l'autre gâchette tenue, stick gauche ou droit poussé), relâché = retour à lui-même, rien du préréglage du jeu
            val entree = "${jeu.id}:${reglage.id}"
            val kT = "tient_${pr}_${1 - side}"; val kRl = "relache_${pr}_${1 - side}"
            if (reglage.cleAutre != null) ed.putString(kT, reglage.cleAutre).putString(kRl, entree) else ed.remove(kT).remove(kRl)
            for (src in 0..1) {
                val dep = stickGachetteJeu(jeu, side, reglage, src)
                val kP = "gPousse_${pr}_${src}_$side"; val kR = "gRepos_${pr}_${src}_$side"
                if (dep != null) ed.putString(kP, dep.first).putString(kR, dep.second) else ed.remove(kP).remove(kR)
            }
            ecrireReglesPlusGachette(ed, pr, side, jeu.id, reglage.id)
        } else if (jeu != null) {
            // Règles qui font changer cette gâchette quand l'autre est tenue ou lâchée : celles du réglage choisi, sinon celles du préréglage du jeu
            val o = reglagesOrigine(jeu)
            // « completer » : un réglage sans variante prend celle du préréglage du jeu (à l'activation d'un jeu, aucun menu ne reste à « Rien »)
            val propre = reglage?.variante
            val tientR = if (reglage == null) o["tient${1 - side}"] else propre ?: (if (completer) o["tient${1 - side}"] else null)
            val relacheR = if (reglage == null) o["relache${1 - side}"] else if (propre != null) reglage.base else (if (completer) o["relache${1 - side}"] else null)
            val tientC = cleGachettePourAction(jeu, side, tientR)
            // Relâché : retour à l'entrée elle-même (son réglage créé, jamais le préréglage du jeu) dès qu'elle a une variante, propre ou complétée
            val relacheC = if (reglage != null && (propre != null || tientC != null)) "${jeu.id}:${reglage.id}" else cleGachettePourAction(jeu, side, relacheR)
            for ((c, v) in listOf("tient" to tientC, "relache" to relacheC)) { val k = "${c}_${pr}_${1 - side}"; if (v != null) ed.putString(k, v) else ed.remove(k) }
            // Stick gauche ou droit poussé : la règle du jeu, pour le préréglage comme pour chaque autre réglage et pack (chacun part de son propre cran)
            for (src in 0..1) {
                val dep = stickGachetteJeu(jeu, side, reglage, src)
                val kP = "gPousse_${pr}_${src}_$side"; val kR = "gRepos_${pr}_${src}_$side"
                if (dep != null) ed.putString(kP, dep.first).putString(kR, dep.second) else ed.remove(kP).remove(kR)
            }
        }
    }
    // 3.459 : hors F1, une gâchette ne change plus avec les mouvements des sticks (poussé, relâché, à fond, deux sticks) : la caméra ou le déplacement
    // la faisaient basculer sans arrêt ; elle ne suit plus que les gâchettes (l'autre tenue, appui long, écrasée, mi-course, double appui)
    if (raison == null && jeu != null) sansReglesSticksPourGachette(prefs, ed, pr, side, jeu.id)
    val pct = profil?.course ?: courseObjectif(a.objectif)
    val cote = if (side == 0) "L2" else "R2"
    val nomA = if (jeu != null && raison == null) (reglage?.nom ?: nomActionJeu(jeu.id, side, a)) else nomAction(side, a)
    val nom = if (jeu != null && raison == null) (if (reglage != null) "${jeu.nom} — ${reglage.nom} · $cote" else nomPresetJeu(jeu, side, false)) else "$nomA · $cote"
    val nomAff = if (jeu != null) (reglage?.nom ?: nomActionJeu(jeu.id, side, a)) else nomA
    ed.putInt("course_${pr}_$side", pct).putString("actionGachette_${pr}_$side", a.id).putString("valeurGachette_${pr}_$side", if (jeu != null) "${jeu.id}:${reglage?.id ?: "base"}" else a.id)
        .putString("presetNom_${pr}_t$side", nom).apply()
    if (raison == null && jeu != null && jeu.id !in JEUX_MENUS_COMPLETS) sansReglesIdentiquesGachette(pr, side)
    trigMode[side] = 0; trigStart[side] = 0; trigEnd[side] = pct
    // 3.515 : bord de la gâchette (mi-course au milieu, écrasée en fin de course)
    saveTrigPreset(side, avecBordGachette(side, valeurG, pts))
    val liste = savedPresets(false); liste.removeAll { it.first == nom }
    liste.add(nom to pts); storePresets(false, liste)
    presetSel.remove("t$side")
    if (!sansEcriture) {
        saveState(); verifSilencieuse = true
        ecritureMinimale = raison != null
        if (raison != null && jeu != null) commencerCapture(valeurG + suffixeGachette(side, valeurG), false, side)
        if (raison == null) oublierTramesPretes()
        try { applyLayers() } finally { ecritureMinimale = false; finirCapture() }
    }
    dernierChangementGachette = "$cote → $nomAff à ${heure()}" + (raison?.let { " ($it)" } ?: "")
    majInfoSuivi(true)
    if (jeu != null && raison == null) setStreams(modeFor(currentTab))
    if (!sansEcriture) { main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 1500) }
}

/** Meilleure association (1 à 4 couches, sans les paliers) pour un objectif, d'après les sorties à 25, 50 et 75 %. */
internal fun MainActivity.combinaisonPour(objectif: String): Pair<List<Curve>, List<Pair<Int, Int>>> {
    // Courbe cible complète (0 à 100 %) : chaque combinaison est jugée sur les 101 valeurs de sortie, pas sur quelques points
    val points = when (objectif) {
        "precis" -> listOf(0 to 0, 10 to 2, 25 to 5, 50 to 20, 75 to 50, 90 to 85, 100 to 100)
        "reactif" -> listOf(0 to 0, 10 to 30, 25 to 50, 50 to 75, 75 to 90, 90 to 97, 100 to 100)
        "fond" -> listOf(0 to 0, 5 to 70, 10 to 90, 25 to 97, 100 to 100)
        else -> listOf(0 to 0, 10 to 10, 25 to 20, 50 to 50, 75 to 80, 90 to 92, 100 to 100)
    }
    val cible = IntArray(101) { x ->
        val (a, b) = points.zipWithNext().first { (a, b) -> x >= a.first && x <= b.first }
        Math.round(a.second + (b.second - a.second).toFloat() * (x - a.first) / (b.first - a.first))
    }
    fun reponse(seq: List<Curve>): IntArray = IntArray(101) { x ->
        var y = x / 100f
        for (c in seq) y = c.apply(y)
        Math.round(y * 100f).coerceIn(0, 100)
    }
    // Recherche limitée aux courbes d'avant la 3.404 : les courbes ajoutées ensuite ne changent pas les réglages calculés automatiquement
    val formes = COURBES.filter { it != Curve.STEPPED && it.ordinal <= Curve.PLATEAU_LEGER.ordinal }
    var meilleur: List<Curve> = listOf(Curve.LINEAR)
    var score = Long.MAX_VALUE
    fun tester(seq: List<Curve>) {
        val r = reponse(seq)
        var s = 0L
        for (x in 0..100) { val d = (r[x] - cible[x]).toLong(); s += d * d }
        if (s < score) { score = s; meilleur = seq }
    }
    for (a in formes) tester(listOf(a))
    for (a in formes) for (b in formes) { if (a == b) continue; tester(listOf(a, b)) }
    // Recherche limitée à 2 couches maximum (choix de l'utilisateur)
    // Points envoyés : 11 points tous les 10 %, comme avant
    var p = courbeTest(meilleur[0])
    for (c in meilleur.drop(1)) p = CurvePoints.even(CurvePoints.compose(p, courbeTest(c)))
    return meilleur to CurvePoints.adapter({ x -> formesDouble(meilleur, x) }, p)
}

/** Remplit les quatre couches des sticks et des gâchettes du jeu avec l'association adaptée à leur objectif. */
internal fun MainActivity.combinerPourJeu(g: JeuReglage, pr: Int) {
    val ed = getSharedPreferences("etat", Context.MODE_PRIVATE).edit()
    val lettres = listOf("A", "B", "C", "D")
    for (stick in listOf(true, false)) {
        val objectifs = (if (stick) OBJECTIFS_JEU else OBJECTIFS_GACHETTES)[g.id] ?: continue
        val kind = if (stick) "" else "trig"
        for (side in 0..1) {
            val objectif = if (side == 0) objectifs.first else objectifs.second
            // Gâchette : course et courbe choisies pour l'action du jeu (profilGachette) ; stick : courbe choisie pour son objectif (profilStick) ; sinon celles de l'objectif
            val profilT = if (stick) null else profilGachette(g.id, side, actionPourJeu(g.id, side, objectif))
            val formesJeu = if (stick) profilStick(g.id, side, objectif) else profilT?.formes
            // Place automatique de la courbe : selon l'objectif (et la hauteur du stick), répartie entre les couches et appliquée aux points
            val placeTotale = hauteurPour(objectif) + (if (stick) ajusteHauteur(pr, side) else 0)
            val (seq, pts) = if (formesJeu != null) formesJeu to pointsPlaces(formesJeu, placeTotale) else combinaisonPlacee(objectif, placeTotale)
            val places = repartirPlace(placeTotale, seq.size)
            // Forme du stick adaptée à l'action : précis = cercle, équilibré = carré arrondi, réactif = carré
            if (stick) {
                val forme = formePour(objectif, side)
                ed.putInt("formeStick_${pr}_$side", forme).remove("formeExplicite_${pr}_$side")
                // Type de diagonale (calcul de l'appli) : on garde le choix d'avant pour le remettre au retrait du jeu
                val prof = store.active
                val cleDiag = "diagAvant_${pr}_$side"
                if (!getSharedPreferences("etat", Context.MODE_PRIVATE).contains(cleDiag))
                    ed.putInt(cleDiag, if (side == 0) (if (prof.leftAxial) 1 else if (prof.leftPenta) 2 else 0) else (if (prof.rightAxial) 1 else if (prof.rightPenta) 2 else 0))
                val t = diagonalePour(forme)
                if (side == 0) { prof.leftAxial = t == 1; prof.leftPenta = t == 2 } else { prof.rightAxial = t == 1; prof.rightPenta = t == 2 }
                store.save()
            }
            for (i in 0..3) {
                val l = lettres[i]
                ed.putInt("${kind}curve${l}_${pr}_$side", seq.getOrElse(i) { Curve.LINEAR.remplacante() }.ordinal)
                    // Les quatre interrupteurs sont allumés ; les couches en trop sont linéaires (sans effet sur le résultat)
                    .putBoolean("${kind}curveOn${l}_${pr}_$side", true)
                    // Place réglée automatiquement pour le jeu : répartie entre les couches de la courbe
                    .putInt("${kind}curveH${l}_${pr}_$side", places.getOrElse(i) { 0 })
            }
            // Lissage de ce côté selon l'interrupteur « Lissage automatique » (courbe plus douce, points placés automatiquement)
            ed.putBoolean("${kind}lisse_${pr}_$side", CurvePoints.placementAuto)
            ed.apply()
            // Gâchette : la course suit l'action de la gâchette dans le jeu (réactif court, précis progressif)
            if (!stick) {
                val pct = profilT?.course ?: when (objectif) { "reactif" -> 10; "precis" -> 100; else -> 25 }
                ed.putInt("course_${pr}_$side", pct).putString("actionGachette_${pr}_$side", actionPourJeu(g.id, side, objectif)).remove("valeurGachette_${pr}_$side").apply()
                trigMode[side] = 0; trigStart[side] = 0; trigEnd[side] = pct
            }
            if (stick) {
                // Réglage du jeu pour ce stick : retenu, sans variante (les autres réglages se choisissent dans la carte « Action de chaque stick »)
                ed.putString("reglageStick_${pr}_$side", g.id).putString("actionStick_${pr}_$side", objectif).remove("valeurStick_${pr}_$side")
                for (src in 0..1) ed.remove("sTient_${pr}_${src}_$side").remove("sRelache_${pr}_${src}_$side")
                ed.remove("sPousse_${pr}_$side").remove("sRepos_${pr}_$side").remove("sDeux_${pr}_$side").remove("sFond_${pr}_$side").remove("sDeuxSticks_${pr}_$side").remove("sRetour_${pr}_$side").sansReglesPlusStick(pr, side)
            }
            if (stick) saveStickPreset(side, pts) else saveTrigPreset(side, pts)
            // Chaque côté devient aussi un préréglage nommé, à part, au nom de l'entrée du jeu dans l'action (nomPresetJeu)
            val nom = nomPresetJeu(g, side, stick)
            val liste = savedPresets(stick); liste.removeAll { it.first == nom }
            liste.add(nom to pts); storePresets(stick, liste)
            // Ce préréglage devient celui affiché et choisi dans l'éditeur pour ce côté
            ed.putString("presetNom_${pr}_${if (stick) "s" else "t"}$side", nom)
            if (stick) ed.putInt("presetForme_$nom", formePour(objectif, side))
            presetSel.remove((if (stick) "s" else "t") + side)
        }
        if (!stick) {
            // Réglage du jeu pour chaque gâchette, tiré de son préréglage : retenu pour L2 et R2, avec les règles tient / lâche
            ed.putString("jeuGachettes_$pr", g.id)
            val o = reglagesOrigine(g)
            for (sd in 0..1) {
                ed.putString("reglageGachette_${pr}_$sd", g.id)
                for (c in listOf("tient", "relache")) {
                    val v = o["$c$sd"]?.let { cleGachettePourAction(g, 1 - sd, it) }
                    if (v != null) ed.putString("${c}_${pr}_$sd", v) else ed.remove("${c}_${pr}_$sd")
                }
            }
        }
    }
    ed.apply()
    setStreams(modeFor(currentTab))
    // Redessine la carte pour que les interrupteurs suivent les courbes choisies
    main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 1900)
}

/**
 * Forme du stick dans la manette : 0 cercle, 1 carré arrondi, 2 carré.
 * En diagonale, à même poussée, le cercle donne 71 % de la force d'un axe, le carré arrondi 84 %, le carré 100 % (modèle de simulation).
 * Stick gauche (déplacement) : carré, sauf objectif précis. Stick droit (caméra, visée) : suit l'objectif.
 */
internal fun MainActivity.formePour(objectif: String, side: Int): Int = when {
    objectif == "precis" -> 0
    side == 0 -> 2
    objectif == "reactif" -> 2
    else -> 1
}

/**
 * Forme automatique d'une courbe d'après sa réactivité (sortie moyenne) : sous 38 % cercle, jusqu'à 60 % carré arrondi, au-delà carré.
 * La courbe linéaire n'impose aucune forme (null). Seuils issus de la simulation, à vérifier à la main.
 */
internal fun MainActivity.formeAutoPour(c: Curve): Int? {
    if (c == Curve.LINEAR) return null
    val e = (0..100).map { c.apply(it / 100f).toDouble() }.average()
    return when { e < 0.38 -> 0; e < 0.60 -> 1; else -> 2 }
}

/**
 * Forme finale d'un stick : la plus ouverte (carré > carré arrondi > cercle) entre le jeu actif et les couches de courbe allumées ; null si rien n'en impose.
 * Chaque couche suit sa courbe (automatique), une forme choisie, ou aucune. Sans réglage de couche enregistré pour ce stick, les couches par défaut n'imposent rien.
 */
internal fun MainActivity.formeFinale(pr: Int, side: Int): Int? {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val jeu = prefs.getInt("formeStick_${pr}_$side", -1).takeIf { it in 0..2 }
    // Forme imposée par un réglage créé (packs) : elle seule compte, les courbes allumées ne l'ouvrent pas davantage
    if (jeu != null && prefs.getBoolean("formeExplicite_${pr}_$side", false)) return jeu
    val utilisee = (0..3).any { prefs.contains("curve${'A' + it}_${pr}_$side") || prefs.contains("curveOn${'A' + it}_${pr}_$side") }
    val couches: List<Int> = if (!utilisee) emptyList() else (0..3).mapNotNull { i ->
        if (!prefs.getBoolean("curveOn${'A' + i}_${pr}_$side", i < 2)) return@mapNotNull null
        // 0 automatique (suit la courbe), 1 à 3 forme choisie, 4 aucune
        when (val v = prefs.getInt("curveForme${'A' + i}_${pr}_$side", 0)) {
            0 -> formeAutoPour(courbeEnregistree(prefs.getInt("curve${'A' + i}_${pr}_$side", COUCHES_DEFAUT[i])))
            in 1..3 -> v - 1
            else -> null
        }
    }
    return (listOfNotNull(jeu) + couches).maxOrNull()
}

/** Aligne le type de diagonale de l'appli (axiale, pentagone, radiale) sur la forme finale du stick. */
internal fun MainActivity.majDiagonale(side: Int, forme: Int? = formeFinale(scufProfile, side)) {
    val f = forme ?: return
    val t = diagonalePour(f)
    val prof = store.active
    if (side == 0) { prof.leftAxial = t == 1; prof.leftPenta = t == 2 } else { prof.rightAxial = t == 1; prof.rightPenta = t == 2 }
    store.save()
}

/** Type de diagonale du stick (calcul de l'appli) qui suit la forme : 0 radiale, 1 axiale, 2 pentagone. */
internal fun MainActivity.diagonalePour(forme: Int): Int = when (forme) {
    2 -> 1
    1 -> 2
    else -> 0
}

/** Hauteur de la courbe (−20 à +20) selon l'objectif : réactif monte la courbe, précis la baisse. */
internal fun MainActivity.hauteurPour(objectif: String): Int = placeObjectif(objectif)

/** Meilleure association pour un objectif (combinaisonPour), avec la place totale [total] appliquée aux points ; total 0 : exactement celle de combinaisonPour. */
internal fun MainActivity.combinaisonPlacee(objectif: String, total: Int): Pair<List<Curve>, List<Pair<Int, Int>>> {
    val (seq, pts) = combinaisonPour(objectif)
    return seq to (if (total == 0) pts else pointsPlaces(seq, total))
}

/** Courbe de 11 points : moyenne pondérée des 17 formes pour un objectif. */
internal fun MainActivity.melangePour(objectif: String): List<Pair<Int, Int>> {
    val poids = MELANGE_POIDS[objectif] ?: return (0..10).map { it * 10 to it * 10 }
    val formes = Curve.values()
    return (0..10).map { i ->
        val x = i / 10f
        val y = poids.indices.sumOf { k -> poids[k] * formes[k].apply(x).toDouble() }
        (i * 10) to (y * 100).toInt().coerceIn(0, 100)
    }
}

/** Ajoute trois préréglages « Mélange · précis/équilibré/réactif » pour joysticks et gâchettes. */
internal fun MainActivity.ajouterMelanges() {
    for (stick in listOf(true, false)) {
        val liste = savedPresets(stick)
        for (obj in listOf("precis", "equilibre", "reactif")) {
            val nom = "Mélange 17 courbes · $obj"
            liste.removeAll { it.first == nom }
            liste.add(nom to melangePour(obj))
        }
        storePresets(stick, liste)
    }
}

/** Courbe d'une action de gâchette (11 points) : celle de son profil dans le catalogue, sinon celle de son objectif (« à fond »). */
internal fun MainActivity.pointsGachette(jeuId: String?, side: Int, a: ActionGachette): List<Pair<Int, Int>> =
    profilGachette(jeuId ?: "", side, a.id)?.let { pointsPlaces(it.formes, hauteurPour(a.objectif)) } ?: combinaisonPlacee(a.objectif, hauteurPour(a.objectif)).second

/** Courbe d'un stick pour un objectif (11 points) : celle de son profil dans les courbes ajoutées, sinon celle de son objectif. */
internal fun MainActivity.pointsStick(jeuId: String?, side: Int, objectif: String, ajuste: Int = 0): List<Pair<Int, Int>> =
    profilStick(jeuId ?: "", side, objectif)?.let { pointsPlaces(it, hauteurPour(objectif) + ajuste) } ?: combinaisonPlacee(objectif, hauteurPour(objectif) + ajuste).second


/**
 * Déclencheurs ajoutés pour une gâchette d'un pack créé (tous les packs) : les deux sticks poussés ensemble = l'état prévu quand le stick droit est poussé, sinon le gauche ;
 * un stick poussé à fond = l'état du pack à la course la plus courte (le plus vif), s'il est plus vif que la base. Ailleurs, ces menus sont vidés.
 */
internal fun MainActivity.ecrireReglesPlusGachette(ed: android.content.SharedPreferences.Editor, pr: Int, side: Int, jeuId: String, reglageId: String) {
    val pks = packsDuReglage(jeuId, reglageId)
    val c = pks.firstOrNull()?.let { if (side == 0) it.l2 else it.r2 }
    val soi = "$jeuId:$reglageId"
    ed.putString("gRetour_${pr}_$side", soi)
    ed.sansReglesPlusGachette(pr, side)
    // États de rechange des packs (le premier d'abord), avec leur clé
    val etats = pks.flatMap { pk -> val cp = if (side == 0) pk.l2 else pk.r2
        listOfNotNull(cp.autre?.let { Triple(it, "_au", pk.id) }, cp.stickG?.let { Triple(it, "_sg", pk.id) }, cp.stickD?.let { Triple(it, "_sd", pk.id) }) }
    val deux = (etats.firstOrNull { it.second == "_sd" } ?: etats.firstOrNull { it.second == "_sg" })?.let { "$jeuId:c_${it.third}${it.second}" } ?: soi
    ed.putString("gDeuxSticks_${pr}_$side", deux)
    val vif = etats.minByOrNull { it.first.course }?.takeIf { c != null && it.first.course < c.base.course }
    for (src in 0..1) ed.putString("gFond_${pr}_${src}_$side", if (vif != null) "$jeuId:c_${vif.third}${vif.second}" else soi)
    // Jeux avec techniques de gâchette : elles remplissent tous les menus
    ecrireTechniquesGachette(ed, pr, side, jeuId, packDeReglage(jeuId, reglageId))
}


/**
 * Empreinte de ce qu'un réglage écrit vraiment dans la manette (3.455) : action, courbes, place de la courbe, forme. Deux réglages de même empreinte
 * (ex. tous les tirs de 2K26, tous les gestes de FC 24) donnent exactement la même chose en main : le changement automatique de l'un à l'autre n'écrit rien.
 */
internal fun MainActivity.signatureStick(side: Int, action: String, jeuId: String?, reglageId: String?): String {
    val jeu = (JEUX_REGLAGE + TYPES_STICK).firstOrNull { it.id == jeuId }
    val r = if (jeu != null && reglageId != null) reglageDe(jeu.id, side, reglageId) else null
    val formes = r?.formes ?: profilStick(jeu?.id ?: "", side, action)
    return "$action|${formes?.joinToString(",") { it.name }}|${r?.ajuste ?: 0}|${ajusteHauteur(scufProfile, side)}|${r?.forme ?: formePour(action, side)}"
}

internal fun MainActivity.signatureGachette(side: Int, action: String, jeuId: String?, reglageId: String?): String {
    val r = if (jeuId != null && reglageId != null) REGLAGES_GACHETTES.firstOrNull { it.jeu == jeuId && it.side == side && it.id == reglageId } else null
    val p = r?.profil ?: profilGachette(jeuId ?: "", side, action)
    return "$action|${p?.course}|${p?.formes?.joinToString(",") { it.name }}"
}


/*
 * Règles ajoutées en 3.456 :
 * 1. Visée stabilisée (sStable_{pr}_{st}) : L2 tenue et stick presque immobile (moins de 35 %) pendant 0,4 s → réglage ultra-fin ; il repart au-delà de 45 % ou quand L2 est lâchée.
 * 2. Gâchette écrasée (gVite_{pr}_{c}) : de 10 % à 90 % en moins de 0,1 s → elle passe à sa règle jusqu'au relâchement.
 * 3. Gâchette à mi-course (gMi_{pr}_{c}) : tenue entre 30 et 70 % pendant 0,25 s → sa règle tant qu'elle reste entre 20 et 80 %.
 * 4. Après un tir (sApresTir_{pr}_{st}) : R2 appuyée → le stick passe à sa règle pendant 0,5 s (contrôle du recul).
 * 6. Remise à zéro après 3 s sans rien toucher : chaque stick et chaque gâchette reprend son réglage de base (option, allumée par défaut).
 */
internal const val STABLE_MS = 400L
internal const val VITE_MS = 100L
internal const val MI_MS = 250L
internal const val APRES_TIR_MS = 500L
internal const val INACTIVITE_MS = 3000L
internal val stableActif = BooleanArray(2)
private val stableDepuis = LongArray(2)
internal val gachetteVite = BooleanArray(2)
internal val gachetteMi = BooleanArray(2)
private val departDix = LongArray(2)
private val miDepuis = LongArray(2)
/** 3.507 : mi-course anticipée : la gâchette s'arrête dans la bande (moins de 2 points d'écart) depuis 80 ms. */
private val miStable = LongArray(2)
private val miPrec = FloatArray(2)
private val miAnticipee = BooleanArray(2)
internal const val MI_ANTICIPE_MS = 80L
internal val apresTirActif = BooleanArray(2)
private var apresTirJeton = 0
private var derniereActivite = 0L
private var inactiviteFaite = true
private var boucleInactivite = false

private fun MainActivity.suiviStable(a: Float, maintenant: Long) {
    val st = 1
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val pr = scufProfile
    val regle = prefs.getString("sStable_${pr}_$st", null) ?: return
    if (stableActif[st]) {
        if (a > seuilRegle(0) / 100f + 0.10f || !gachetteTenue[0]) {
            stableActif[st] = false; stableDepuis[st] = 0L
            retourStick(st)?.let { demanderStick(st, it, "fin de la visée stabilisée") }
        }
        return
    }
    if (!gachetteTenue[0] || a > seuilRegle(0) / 100f) { stableDepuis[st] = 0L; return }
    if (stableDepuis[st] == 0L) { stableDepuis[st] = maintenant; return }
    if (maintenant - stableDepuis[st] >= seuilRegle(1)) { stableActif[st] = true; demanderStick(st, regle, "visée stabilisée (L2 tenue, stick droit immobile)") }
}

internal val viteAnticipee = BooleanArray(2)

/** La gâchette arrivera-t-elle au bout (90 %) avant le seuil, à la vitesse prise depuis 10 % ? Jugé dès 35 % de course (fonction pure, testée). */
internal fun ecraseeProbable(brute: Float, ecouleMs: Long, seuilMs: Long): Boolean {
    if (brute < 0.35f || brute > 0.90f || ecouleMs <= 0L) return false
    val prevu = ecouleMs * 0.80f / (brute - 0.10f)
    return prevu < seuilMs
}

private fun MainActivity.suiviVitesseEtMiCourse(s: Int, brute: Float, lissee: Float) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val pr = scufProfile
    val maintenant = System.currentTimeMillis()
    val nom = if (s == 0) "L2" else "R2"
    // Écrasée : temps entre 10 % et 90 % sur la valeur brute (le lissage ralentirait la mesure)
    if (brute < 0.10f) {
        departDix[s] = 0L
        if (gachetteVite[s]) { gachetteVite[s] = false; retourGachette(s)?.let { demanderAction(s, it, "$nom relâchée") } }
    } else {
        if (departDix[s] == 0L) departDix[s] = maintenant
        val ecoule = maintenant - departDix[s]
        if (!gachetteVite[s] && brute > 0.90f && ecoule < seuilRegle(4)) {
            prefs.getString("gVite_${pr}_$s", null)?.let { gachetteVite[s] = true; gachetteMi[s] = false; demanderGachetteSauf(s, it, "$nom écrasée"); noterVite(s, true) }
        }
        // 3.492 : gâchette écrasée anticipée, dès qu'elle part assez vite pour arriver au bout à temps (écrite pendant l'appui)
        // 3.506 : plus d'anticipation tant qu'elle est annulée une fois sur deux ou plus (10 derniers appuis, par pack)
        if (!gachetteVite[s] && anticipationActive() && !viteEvitee(s) && ecraseeProbable(brute, ecoule, seuilRegle(4))) {
            prefs.getString("gVite_${pr}_$s", null)?.let { gachetteVite[s] = true; viteAnticipee[s] = true; gachetteMi[s] = false; passeDroit = true; demanderGachetteSauf(s, it, "$nom écrasée (anticipée)") }
        }
        // Pas allée au bout à temps : ce n'était pas une gâchette écrasée
        if (viteAnticipee[s] && brute <= 0.90f && ecoule > seuilRegle(4) + 50L) { viteAnticipee[s] = false; gachetteVite[s] = false; noterVite(s, false); retourGachette(s)?.let { demanderAction(s, it, "$nom écrasée anticipée annulée") } }
        if (brute > 0.90f && viteAnticipee[s]) { viteAnticipee[s] = false; noterVite(s, true) }
    }
    // Mi-course
    val regleMi = prefs.getString("gMi_${pr}_$s", null)
    if (regleMi == null || gachetteVite[s]) { miDepuis[s] = 0L; return }
    val calme = kotlin.math.abs(lissee - miPrec[s]) < 0.02f
    miPrec[s] = lissee
    if (gachetteMi[s]) {
        if (lissee < seuilRegle(2) / 100f - 0.10f || lissee > seuilRegle(3) / 100f + 0.10f) {
            // 3.507 : une mi-course anticipée qui n'a pas tenu la durée normale est jugée ratée
            if (miAnticipee[s]) { miAnticipee[s] = false; noterAppris("antMi_$s", maintenant - miDepuis[s] >= MI_MS) }
            gachetteMi[s] = false; miDepuis[s] = 0L; miStable[s] = 0L; retourGachette(s)?.let { demanderAction(s, it, "$nom sortie de mi-course") }
        } else if (miAnticipee[s] && maintenant - miDepuis[s] >= MI_MS) { miAnticipee[s] = false; noterAppris("antMi_$s", true) }
        return
    }
    if (lissee in seuilRegle(2) / 100f..seuilRegle(3) / 100f) {
        if (miDepuis[s] == 0L) miDepuis[s] = maintenant
        if (calme) { if (miStable[s] == 0L) miStable[s] = maintenant } else miStable[s] = 0L
        if (maintenant - miDepuis[s] >= MI_MS) { gachetteMi[s] = true; demanderGachetteSauf(s, regleMi, "$nom à mi-course") }
        else if (anticipationActive() && reglageAppris("antMi_$s") && miStable[s] != 0L && maintenant - miStable[s] >= MI_ANTICIPE_MS) {
            gachetteMi[s] = true; miAnticipee[s] = true; passeDroit = true; demanderGachetteSauf(s, regleMi, "$nom à mi-course (anticipée)")
        }
    } else { miDepuis[s] = 0L; miStable[s] = 0L }
}

private fun MainActivity.apresTir() {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val pr = scufProfile
    for (st in 0..1) {
        val regle = prefs.getString("sApresTir_${pr}_$st", null) ?: continue
        apresTirActif[st] = true
        val jeton = ++apresTirJeton
        demanderStick(st, regle, "après un tir (R2)")
        main.postDelayed({
            if (jeton != apresTirJeton) return@postDelayed
            apresTirActif[st] = false
            retourStick(st)?.let { demanderStick(st, it, "fin de l'après-tir") }
        }, seuilRegle(7))
    }
}

/** Remise à zéro après inactivité : activée par défaut, réglable dans l'onglet Joysticks. */
internal fun MainActivity.remiseInactiviteActive(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("remiseInactivite", true)

/** 3.499 : jeux de sport (arrêts de jeu fréquents : lancers francs, remises en jeu, ralentis) ; la remise à la base attend 6 s, sauf réglage fait à la main. */
internal val JEUX_ARRETS_FREQUENTS = setOf("nba2k26", "fc24")
internal const val INACTIVITE_SPORT_MS = 6000L

internal fun delaiInactivitePour(jeuActif: String?, regleALaMain: Boolean, regle: Long): Long =
    if (!regleALaMain && jeuActif in JEUX_ARRETS_FREQUENTS) maxOf(regle, INACTIVITE_SPORT_MS) else regle

internal fun MainActivity.delaiInactivite(): Long {
    val jeu = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, scufProfile) }?.id
    return delaiInactivitePour(jeu, getSharedPreferences("etat", Context.MODE_PRIVATE).contains("inactiviteMs"), seuilRegle(8))
}

/** Vrai tant qu'une gâchette est tenue ou enfoncée, ou qu'un stick est poussé (fonction pure, testée). */
internal fun manetteTenue(tenues: BooleanArray, gachettes: FloatArray, sticks: FloatArray): Boolean =
    tenues.any { it } || gachettes.any { it > 0.05f } || sticks.any { it > 0.10f }

private fun MainActivity.activite() {
    derniereActivite = System.currentTimeMillis()
    inactiviteFaite = false
    if (!boucleInactivite) { boucleInactivite = true; main.postDelayed({ verifierInactivite() }, 1000L) }
}

private fun MainActivity.verifierInactivite() {
    if (inactiviteFaite || !scuf.ready) { boucleInactivite = false; return }
    // 3.483 : un stick ou une gâchette gardé en place (accélérateur tenu, braquage tenu) compte comme une action, même sans nouveau message de la manette
    if (System.currentTimeMillis() - derniereActivite < delaiInactivite() || manetteTenue(gachetteTenue, gachetteVal, stickLisse)) { main.postDelayed({ verifierInactivite() }, 500L); return }
    boucleInactivite = false
    inactiviteFaite = true
    if (!remiseInactiviteActive()) return
    if (miroirActif()) retourMiroirActif("pause")   // 3.526
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val pr = scufProfile
    for (i in 0..1) { coupActif[i] = false; coupParBord[i] = false; coupMiroir[i] = false; coupCroise[i] = false; coupDouble[i] = false; stickDirection[i] = -1; stableActif[i] = false; apresTirActif[i] = false
        gachetteLongue[i] = false; gachetteDouble[i] = false; gachetteVite[i] = false; gachetteMi[i] = false }
    val sec = "${delaiInactivite() / 1000} s sans toucher la manette : réglage de base"
    // 3.510 : le stick droit reprend le coup armé plutôt que sa base (pas de double écriture au mouvement suivant)
    // 3.525 : la règle en place porte déjà le coup armé (ou son bord, courbe mixte) : rien à écrire sur le stick droit
    val dejaArme = estArme()
    for (st in 0..1) prefs.getString("sRetour_${pr}_$st", null)?.let { b -> if (st == 1 && dejaArme) return@let
        val arme = if (st == 1) regleArmement()?.takeIf { stickAmplitude[1] < 0.2f } else null; demanderStick(st, arme ?: b, if (arme != null) "$sec (coup armé)" else sec) }
    for (c in 0..1) prefs.getString("gRetour_${pr}_$c", null)?.let { demanderAction(c, it, sec) }
}


/* ------------------------------------------------------------------ 3.457 ------------------------------------------------------------------ */

/** Seuils des règles, réglables (un réglage pour tous les jeux). */
internal val SEUILS_REGLES = listOf(
    TempoCoup("stableSeuil", "Visée stabilisée : stick droit sous", 20, 60, 35, "%"),
    TempoCoup("stableMs", "Visée stabilisée : immobile pendant", 200, 1000, 400, "ms"),
    TempoCoup("miBas", "Mi-course : à partir de", 10, 50, 30, "%"),
    TempoCoup("miHaut", "Mi-course : jusqu'à", 50, 90, 70, "%"),
    TempoCoup("viteMs", "Gâchette écrasée : en moins de", 50, 250, 100, "ms"),
    TempoCoup("longMs", "Gâchette tenue longtemps : après", 300, 1200, 600, "ms"),
    TempoCoup("doubleGMs", "Gâchette tapée deux fois : écart maximum", 200, 600, 350, "ms"),
    TempoCoup("apresTirMs", "Après un tir : pendant", 200, 1500, 500, "ms"),
    TempoCoup("inactiviteMs", "Réglage de base après (sans toucher la manette)", 1000, 10000, 3000, "ms")
)

internal fun MainActivity.seuilRegle(i: Int): Long {
    val t = SEUILS_REGLES[i]
    return getSharedPreferences("etat", Context.MODE_PRIVATE).getInt(t.cle, t.defaut).coerceIn(t.min, t.max).toLong()
}

/** Sources qui peuvent tenir un stick ou une gâchette sur une règle, dans l'ordre de priorité par défaut. */
internal val SOURCES_STICK = listOf(
    "coup" to "Coup rapide", "croise" to "Coup rapide de l'autre stick", "fond" to "Ce stick à fond", "apresTir" to "Après un tir",
    "stable" to "Visée stabilisée", "direction" to "Direction du stick", "longue" to "L2 ou R2 tenue longtemps", "deux" to "L2 + R2 ensemble",
    "deuxSticks" to "Deux sticks poussés", "tient" to "L2 ou R2 tenue", "pousse" to "Autre stick poussé"
)
internal val SOURCES_GACHETTE = listOf(
    "double" to "Tapée deux fois", "vite" to "Écrasée d'un coup", "mi" to "À mi-course", "longue" to "Tenue longtemps",
    "fond" to "Un stick à fond", "deuxSticks" to "Deux sticks poussés", "tient" to "L'autre gâchette tenue", "pousse" to "Un stick poussé"
)

/** Ordre enregistré (les sources inconnues sont écartées, les nouvelles ajoutées à la fin). */
internal fun ordreSources(prefs: android.content.SharedPreferences, cle: String, defaut: List<String>): List<String> {
    val l = prefs.getString(cle, null)?.split(",")?.filter { it in defaut }.orEmpty()
    return l + defaut.filter { it !in l }
}

/** Monte une source d'un cran dans l'ordre de priorité. */
internal fun monterSource(ordre: List<String>, source: String): List<String> {
    val i = ordre.indexOf(source)
    if (i <= 0) return ordre
    return ordre.toMutableList().also { it[i] = it[i - 1]; it[i - 1] = source }
}

/** Journal des 30 derniers changements automatiques. */
internal class EntreeJournal(val heure: String, val element: String, val raison: String, val cible: String, val ecrit: Boolean)
internal val journalAuto = ArrayDeque<EntreeJournal>()
internal const val JOURNAL_MAX = 30

internal fun MainActivity.noterJournal(element: String, raison: String, cible: String, ecrit: Boolean) {
    if (ecrit) evoEcriture(element, raison)   // 3.549 : évolution du pack
    journalAuto.addFirst(EntreeJournal(heure(), element, raison, cible, ecrit))
    noterExport(System.currentTimeMillis(), scufProfile, element, raison, cible, ecrit)
    while (journalAuto.size > JOURNAL_MAX) journalAuto.removeLast()
}

/** Statistiques par règle (raison du changement) : total et déclenchements de la dernière minute. Une règle qui s'emballe est coupée 30 s. */
internal val statsTotal = HashMap<String, Int>()
private val statsMinute = HashMap<String, ArrayDeque<Long>>()
private val coupeesJusqua = HashMap<String, Long>()
internal const val EMBALLEMENT_PAR_MINUTE = 40
internal const val COUPURE_MS = 30_000L

/** Clé de statistique : la raison sans les détails qui changent (direction précise, etc. restent : ce sont des règles différentes). */
internal fun cleRegle(raison: String): String = raison.substringBefore(" (").trim()

/** Compte un déclenchement ; faux si la règle est coupée parce qu'elle s'emballe. */
internal fun MainActivity.compterRegle(raison: String): Boolean {
    val cle = cleRegle(raison)
    val maintenant = System.currentTimeMillis()
    coupeesJusqua[cle]?.let { if (maintenant < it) return false else coupeesJusqua.remove(cle) }
    statsTotal[cle] = (statsTotal[cle] ?: 0) + 1
    noterTechniqueRejeu(cle)   // 3.550 : techniques dans l'enregistrement
    val q = statsMinute.getOrPut(cle) { ArrayDeque() }
    q.addLast(maintenant)
    while (q.isNotEmpty() && maintenant - q.first() > 60_000L) q.removeFirst()
    if (q.size > EMBALLEMENT_PAR_MINUTE && getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("couperEmballees", true)) {
        coupeesJusqua[cle] = maintenant + COUPURE_MS
        q.clear()
        noterJournal("Règle", cle, "coupée 30 s : plus de $EMBALLEMENT_PAR_MINUTE déclenchements par minute", false)
        resserrerSeuil(cle)
        return false
    }
    return true
}

internal fun parMinute(cle: String): Int {
    val q = statsMinute[cle] ?: return 0
    val maintenant = System.currentTimeMillis()
    return q.count { maintenant - it <= 60_000L }
}

/** Écrans : journal, statistiques, seuils, priorités (onglet Joysticks). */
internal fun MainActivity.journalEtReglesViews(): List<View> {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val v = ArrayList<View>()
    fun rep(titre: String, contenu: List<View>) = repliable(titre, contenu, ouvert = false)
    // Journal
    val lignes = if (journalAuto.isEmpty()) "Aucun changement automatique depuis l'ouverture de l'appli."
        else journalAuto.joinToString("\n") { e -> "${e.heure} · ${e.element} → ${e.cible} (${e.raison})${if (e.ecrit) "" else " · rien écrit"}" }
    v.add(rep("📜 Journal des changements automatiques (${journalAuto.size})", listOf(body(lignes),
        Button(this).apply { text = "Actualiser"; setOnClickListener { rebuildKeepScroll() } },
        body("⚡ Coup anticipé, bilan par jeu :\n" + bilanAnticipationTexte()),
        Button(this).apply { text = "Oublier ce que le coup anticipé a appris"; setOnClickListener { effacerApprentissageAnticipation(); rebuildKeepScroll() } },
        Button(this).apply { text = "💾 Enregistrer le journal en fichier (${journalExport.size} lignes)"; setOnClickListener { enregistrerJournal() } },
        Button(this).apply { text = "🎞 Exporter l'enregistrement pour le rejeu (${texteEnregistrementActuel().substringAfter(": ").substringBefore(",")})"; setOnClickListener { exporterRejeu() } },
        Button(this).apply { text = "📤 Envoyer le journal en texte"; setOnClickListener { partagerJournal() } },
        Button(this).apply { text = "📋 Copier le journal complet"; setOnClickListener { copierJournal() } },
        body("Le journal complet garde les $JOURNAL_EXPORT_MAX derniers changements avec l'heure à la milliseconde, les packs, les règles et les statistiques. Efface-le avant un match, puis enregistre-le en fichier après et joins le fichier à la conversation : le texte copié est coupé vers 200 lignes."),
        Button(this).apply { text = "Effacer le journal et les statistiques"; setOnClickListener { scuf.effacerMesures(); journalAuto.clear(); journalExport.clear(); effacerEnregistrement(); statsTotal.clear(); statsMinute.clear(); coupeesJusqua.clear(); rebuildKeepScroll() } }
    )))
    // Statistiques
    val tri = statsTotal.entries.sortedByDescending { it.value }.take(12)
    val texteStats = if (tri.isEmpty()) "Pas encore de statistiques." else tri.joinToString("\n") { (cle, n) ->
        val pm = parMinute(cle)
        "$cle : $n fois, $pm la dernière minute" + when { coupeesJusqua.containsKey(cle) -> " · COUPÉE (s'emballe)"; pm > EMBALLEMENT_PAR_MINUTE / 2 -> " · fréquente"; else -> "" }
    }
    v.add(rep("📊 Statistiques des règles", listOf(body(texteStats),
        switchRow("Couper 30 s une règle qui part plus de $EMBALLEMENT_PAR_MINUTE fois par minute", prefs.getBoolean("couperEmballees", true)) { c -> prefs.edit().putBoolean("couperEmballees", c).apply() },
        body("Les règles jamais déclenchées n'apparaissent pas : si une règle que tu attends manque après une partie, c'est qu'elle ne s'est jamais déclenchée.")
    )))
    // Seuils
    val seuils = ArrayList<View>()
    for (i in SEUILS_REGLES.indices) { val t = SEUILS_REGLES[i]
        seuils.add(if (t.unite == "ms") sliderSecondes(t.nom, t.min, t.max, seuilRegle(i).toInt()) { x -> prefs.edit().putInt(t.cle, x.coerceIn(t.min, t.max)).apply() }
                   else liveSlider(t.nom, t.min, t.max, seuilRegle(i).toInt(), t.unite) { x -> prefs.edit().putInt(t.cle, x.coerceIn(t.min, t.max)).apply() }) }
    seuils.add(Button(this).apply { text = "Remettre les seuils d'origine"; setOnClickListener { prefs.edit().apply { SEUILS_REGLES.forEach { remove(it.cle) } }.apply(); rebuildKeepScroll() } })
    v.add(rep("🎚️ Seuils des règles (tous les jeux)", seuils))
    // Priorités
    fun liste(cle: String, sources: List<Pair<String, String>>): List<View> {
        val ordre = ordreSources(prefs, cle, sources.map { it.first })
        return ordre.mapIndexed { i, id ->
            val nom = sources.first { it.first == id }.second
            Button(this).apply {
                text = "${i + 1}. $nom" + if (i > 0) "   ⬆" else ""
                isAllCaps = false
                setOnClickListener { if (i > 0) { prefs.edit().putString(cle, monterSource(ordre, id).joinToString(",")).apply(); rebuildKeepScroll() } }
            }
        }
    }
    v.add(rep("🔢 Priorités des règles", listOf(body("Quand plusieurs règles sont actives en même temps, la première de la liste décide. Touche une règle pour la monter d'un cran.")) +
        listOf(label("Sticks")) + liste("ordreStick", SOURCES_STICK) + listOf(label("Gâchettes")) + liste("ordreGachette", SOURCES_GACHETTE) +
        listOf(Button(this).apply { text = "Remettre l'ordre d'origine"; setOnClickListener { prefs.edit().remove("ordreStick").remove("ordreGachette").apply(); rebuildKeepScroll() } })))
    return v
}


/* ------------------------------------------------------------------ 3.458 : tout automatique ------------------------------------------------------------------ */

/** Réglage automatique (allumé par défaut) : les seuils se resserrent d'eux-mêmes quand une règle s'emballe, et le coup rapide apprend ton geste en jouant. */
internal fun MainActivity.reglageAutoActif(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("reglageAuto", true)

/** Seuil à resserrer pour une règle qui s'emballe : (liste, index, pas). Liste 0 = tempo du coup rapide, 1 = seuils des règles. */
internal fun seuilsPourRegle(cle: String): List<Triple<Int, Int, Int>> = when {
    cle.contains("visée stabilisée") -> listOf(Triple(1, 1, 100), Triple(1, 0, -5))
    cle.contains("mi-course") -> listOf(Triple(1, 2, 5), Triple(1, 3, -5))
    cle.contains("écrasée") -> listOf(Triple(1, 4, -15))
    cle.contains("tenue longtemps") -> listOf(Triple(1, 5, 100))
    cle.contains("tapée deux fois") -> listOf(Triple(1, 6, -50))
    cle.contains("double coup rapide") -> listOf(Triple(0, 2, -50))
    cle.contains("coup rapide") -> listOf(Triple(0, 0, -25), Triple(0, 3, 3))
    cle.contains("après un tir") -> listOf(Triple(1, 7, -100))
    else -> emptyList()
}

/** Resserre d'un cran les seuils de la règle qui s'emballe (dans leurs limites) et le note au journal. */
internal fun MainActivity.resserrerSeuil(cle: String) {
    if (!reglageAutoActif()) return
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val ed = prefs.edit()
    val faits = ArrayList<String>()
    for ((liste, i, pas) in seuilsPourRegle(cle)) {
        val t = if (liste == 0) TEMPO_COUP[i] else SEUILS_REGLES[i]
        val avant = prefs.getInt(t.cle, t.defaut).coerceIn(t.min, t.max)
        val apres = (avant + pas).coerceIn(t.min, t.max)
        if (apres != avant) { ed.putInt(t.cle, apres); faits.add(if (t.unite == "ms") "${t.nom} : ${enSecondes(avant)} → ${enSecondes(apres)}" else "${t.nom} : $avant → $apres ${t.unite}") }
    }
    ed.apply()
    if (faits.isNotEmpty()) noterJournal("Réglage auto", cle, faits.joinToString(" ; "), false)
}

/** Coup rapide appris en jouant : les 20 derniers coups rapides détectés recalculent la durée du geste et le seuil (comme le calibrage), en continu. */
private val coupsAppris = ArrayList<Pair<Long, Float>>()
internal const val APPRENTISSAGE_NB = 20

private fun MainActivity.apprendreCoup(duree: Long, pic: Float) {
    if (!reglageAutoActif()) return
    coupsAppris.add(duree to pic)
    if (coupsAppris.size < APPRENTISSAGE_NB) return
    val (d, s) = resultatCalibrage(coupsAppris.map { it.first }, coupsAppris.map { it.second })
    coupsAppris.clear()
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val avantD = tempoCoup(0); val avantS = tempoCoup(3)
    // Pas de grand saut : au plus 50 ms et 5 points par mise à jour
    val nd = d.coerceIn(avantD - 50, avantD + 50); val ns = s.coerceIn(avantS - 5, avantS + 5)
    prefs.edit().putInt("coupGesteMs", nd).putInt("coupSeuil", ns).putBoolean("coupCalibre", true).apply()
    if (nd != avantD || ns != avantS) noterJournal("Réglage auto", "coup rapide appris en jouant", "geste ${enSecondes(avantD)} → ${enSecondes(nd)}, seuil $avantS → $ns %", false)
}


/* ------------------------------------------------------------------ 3.459 ------------------------------------------------------------------ */

/** Jeux où une gâchette suit encore les sticks : F1, où braquer change vraiment le besoin au frein et à l'accélérateur. */
internal val JEUX_GACHETTE_SUIT_STICKS = setOf("f1", "fc24")   // 3.505 : FC 24 garde ses techniques de gâchette selon les sticks (dribble, gestes)
/** 3.505 : jeux dont tous les menus restent remplis, même quand une règle vise le réglage de base (l'écriture identique n'est plus renvoyée à la manette). */
internal val JEUX_MENUS_COMPLETS = setOf("fc24")

internal fun sansReglesSticksPourGachette(prefs: android.content.SharedPreferences, ed: android.content.SharedPreferences.Editor, pr: Int, side: Int, jeuId: String) {
    if (jeuId in JEUX_GACHETTE_SUIT_STICKS) {
        // 3.482 : en F1, seul le stick gauche (braquer) change le frein et l'accélérateur ; le stick droit ne sert qu'aux rapports
        if (jeuId == "f1") { ed.remove("gPousse_${pr}_1_$side").remove("gRepos_${pr}_1_$side").remove("gFond_${pr}_1_$side").remove("gDeuxSticks_${pr}_$side") }
        return
    }
    for (src in 0..1) ed.remove("gPousse_${pr}_${src}_$side").remove("gRepos_${pr}_${src}_$side").remove("gFond_${pr}_${src}_$side")
    ed.remove("gDeuxSticks_${pr}_$side")
}


/* ------------------------------------------------------------------ 3.460 ------------------------------------------------------------------ */

/** Menus « Quand je… passe à » d'un stick qui visent un réglage (pas les retours : relâché, au repos, base). */
internal fun clesReglesStick(pr: Int, side: Int): List<String> =
    (0..1).map { "sTient_${pr}_${it}_$side" } + listOf("sPousse_${pr}_$side", "sDeux_${pr}_$side", "sFond_${pr}_$side", "sDeuxSticks_${pr}_$side",
        "sCoup_${pr}_$side", "sCoup2_${pr}_$side", "sCoupL2_${pr}_$side", "sCoupAutre_${pr}_$side", "sStable_${pr}_$side", "sApresTir_${pr}_$side") +
    (0..3).map { "sDir_${pr}_${it}_$side" } + (0..7).map { "sCoupDir_${pr}_${it}_$side" } + (0..1).map { "sLong_${pr}_${it}_$side" } +
    (0..3).map { "sRot_${pr}_${it}_$side" } + (0..3).map { "sRotL2_${pr}_${it}_$side" }

/** Menus d'une gâchette qui visent un réglage : l'autre gâchette tenue, appui long, double appui, écrasée, mi-course, et ceux des sticks (F1). */
internal fun clesReglesGachette(pr: Int, side: Int): List<String> =
    listOf("tient_${pr}_${1 - side}", "gLong_${pr}_$side", "gDouble_${pr}_$side", "gVite_${pr}_$side", "gMi_${pr}_$side", "gDeuxSticks_${pr}_$side") +
    (0..1).flatMap { listOf("gPousse_${pr}_${it}_$side", "gFond_${pr}_${it}_$side") }

/**
 * 3.460 : après la sélection d'un jeu, une règle qui vise exactement le même réglage que la base du stick (même courbe, même place, même forme) est retirée :
 * elle ne changeait rien en main et remplissait le journal de « rien écrit ».
 */
internal fun MainActivity.sansReglesIdentiquesStick(pr: Int, side: Int) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val base = prefs.getString("sRetour_${pr}_$side", null) ?: return
    val sigBase = regleStickDe(base, side)?.let { signatureStick(side, it.action, it.jeu?.id, it.reglage?.id) } ?: return
    val ed = prefs.edit()
    for (k in clesReglesStick(pr, side)) {
        val v = prefs.getString(k, null) ?: continue
        val sig = regleStickDe(v, side)?.let { signatureStick(side, it.action, it.jeu?.id, it.reglage?.id) }
        if (sig == sigBase) ed.remove(k)
    }
    ed.apply()
}

internal fun MainActivity.sansReglesIdentiquesGachette(pr: Int, side: Int) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val base = prefs.getString("gRetour_${pr}_$side", null) ?: return
    val sigBase = regleGachetteDe(base, side)?.let { signatureGachette(side, it.action, it.jeu?.id, it.reglage?.id) } ?: return
    val ed = prefs.edit()
    for (k in clesReglesGachette(pr, side)) {
        val v = prefs.getString(k, null) ?: continue
        val sig = regleGachetteDe(v, side)?.let { signatureGachette(side, it.action, it.jeu?.id, it.reglage?.id) }
        if (sig == sigBase) ed.remove(k)
    }
    ed.apply()
}

/** 3.460 : « stick droit à fond » gardé seulement là où il sert (tirs de 2K26, gestes de FC 24, attaques de KCD2) ; ailleurs c'est la caméra qui va à fond. */
internal val JEUX_FOND_STICK_DROIT = setOf("nba2k26", "fc24", "kcd2")


/* ------------------------------------------------------------------ 3.466 : rotations du stick ------------------------------------------------------------------ */

/**
 * Rotation du stick droit : le stick tenu loin (plus de 60 %) tourne, puis revient au centre, le tout en moins de 0,8 s.
 * Quart de tour = de 70° à 135°, demi-tour = 135° et plus ; sens horaire ou antihoraire. Règles sRot_{pr}_{k}_{st} :
 * 0 quart de tour horaire, 1 quart de tour antihoraire, 2 demi-tour horaire, 3 demi-tour antihoraire. Elles passent avant le coup rapide.
 */
internal val ROTATIONS = listOf("quart de tour horaire", "quart de tour antihoraire", "demi-tour horaire", "demi-tour antihoraire")
internal const val ROTATION_MS = 800L
internal val rotationCourante = intArrayOf(-1, -1)
private val rotationAngle = FloatArray(2)
private val rotationDernier = floatArrayOf(Float.NaN, Float.NaN)

/** Type de rotation selon l'angle parcouru (en degrés, positif = antihoraire) ; -1 si trop petit. */
internal fun typeRotation(degres: Float): Int {
    val a = kotlin.math.abs(degres)
    if (a < 70f) return -1
    val horaire = degres < 0f
    return if (a < 135f) (if (horaire) 0 else 1) else (if (horaire) 2 else 3)
}

/** Écart d'angle ramené entre -180° et 180°. */
internal fun ecartAngle(de: Float, a: Float): Float {
    var d = a - de
    while (d > 180f) d -= 360f
    while (d < -180f) d += 360f
    return d
}

/*
 * Rotation anticipée (3.492) : dès que le stick droit a tourné de 50° (vite, avant la durée d'une rotation), le quart de tour dans ce sens est écrit ;
 * à 135°, le demi-tour. Sans rotation au retour au centre, le stick reprend son réglage.
 */
internal const val ROTATION_ANTICIPEE = 50f
internal val rotAnticipee = intArrayOf(-1, -1)

/** Rotation à écrire d'après l'angle déjà parcouru (fonction pure, testée) : -1 rien, sinon 0 à 3 comme ROTATIONS. */
internal fun rotationEnCours(degres: Float): Int {
    val a = kotlin.math.abs(degres); if (a < ROTATION_ANTICIPEE) return -1
    val horaire = degres < 0f
    return if (a < 135f) (if (horaire) 0 else 1) else (if (horaire) 2 else 3)
}

private fun MainActivity.anticiperRotation(s: Int, maintenant: Long) {
    if (!anticipationActive() || prudenceVisee(s) || maintenant - coupDepart[s] > ROTATION_MS) return
    val k0 = rotationEnCours(rotationAngle[s]); if (k0 < 0 || k0 <= rotAnticipee[s] && rotAnticipee[s] % 2 == k0 % 2) return
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    // 3.514 : quand vos rotations dans ce sens finissent presque toujours en demi-tour (8 sur 10), le demi-tour est écrit tout de suite
    val k = if (k0 < 2 && demiTourHabituel(k0 % 2) && regleRotation(prefs, scufProfile, k0 + 2, s) != null) k0 + 2 else k0
    val regle = regleRotation(prefs, scufProfile, k, s) ?: return
    rotAnticipee[s] = k; anticipe[s] = false
    passeDroit = true
    demanderStick(s, regle, "rotation anticipée (${ROTATIONS[k]})${if (gachetteTenue[0] && prefs.contains("sRotL2_${scufProfile}_${k}_$s")) " avec L2" else ""} du stick droit")
}

private fun suiviRotation(s: Int, a: Float, maintenant: Long) {
    if (a < 0.6f) { rotationDernier[s] = Float.NaN; return }
    val ang = Math.toDegrees(kotlin.math.atan2(stickY[s].toDouble(), stickX[s].toDouble())).toFloat()
    if (!rotationDernier[s].isNaN()) rotationAngle[s] += ecartAngle(rotationDernier[s], ang)
    rotationDernier[s] = ang
}

/** Au retour au centre : rotation reconnue et appliquée (vrai), ou rien (faux). L'angle repart de zéro. */
private fun MainActivity.rotationFinie(s: Int, maintenant: Long): Boolean {
    val angle = rotationAngle[s]
    rotationAngle[s] = 0f; rotationDernier[s] = Float.NaN
    if (s != 1 || maintenant - coupDepart[s] > ROTATION_MS) return false
    val k = typeRotation(angle)
    if (k < 0) return false
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val pr = scufProfile
    val regle = regleRotation(prefs, pr, k, s) ?: return false
    noterRotation(k)
    // 3.514 : bilan par geste (rotation : armée, anticipée à temps, ou écrite après)
    noterGeste("rotation", when { rotAnticipee[s] == k -> "T"; prefs.getString("valeurStick_${pr}_1", null) == regle -> "A"; else -> "R" })
    rotationCourante[s] = k
    coupActif[s] = true
    val jeton = ++coupJetonPublic[s]
    demanderStick(s, regle, "${ROTATIONS[k]}${if (gachetteTenue[0] && prefs.contains("sRotL2_${pr}_${k}_$s")) " avec L2" else ""} du stick droit")
    finCoupRotation(s, jeton, maintenant)
    return true
}
