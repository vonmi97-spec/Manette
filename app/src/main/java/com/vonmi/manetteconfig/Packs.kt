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

// Packs par jeu : choix, application, pack par défaut du profil.

internal fun MainActivity.packsDuJeu(g: JeuReglage) = PACKS_JEU.filter { it.jeu == g.id }

/**
 * Le préréglage du jeu avec ce que le pack ajoute : zones mortes et sensibilité des sticks, zones mortes des gâchettes, calculées sur l'objectif
 * que le pack donne à chaque stick et à chaque gâchette (un pack Compétitif aux sticks vifs a donc des zones plus larges et la sensibilité Réactive,
 * un pack Précision aux courbes douces des zones plus fines). La course vient de l'action de la gâchette, posée par le pack.
 * Le stick droit de F1 (les rapports) garde sa zone et sa sensibilité.
 */
internal fun MainActivity.jeuAjusteAuPack(g: JeuReglage, pack: PackJeu?): JeuReglage {
    if (pack == null) return g
    val zones = g.zones.copyOf(); val sens = g.sens.copyOf()
    for (side in 0..1) {
        if (!(g.id == "f1" && side == 1)) {
            val objStick = reglageStickPack(g, side, pack)?.base ?: baseStickDuJeu(g.id, side)
            if (objStick != null) { zones[side] = zoneStickObjectif(objStick); sens[side] = sensStickObjectif(objStick) }
        }
        val rid = if (side == 0) pack.l2 else pack.r2
        val action = REGLAGES_GACHETTES.firstOrNull { it.jeu == g.id && it.side == side && it.id == rid }?.base ?: reglagesOrigine(g)["act$side"]
        ACTIONS_GACHETTE.firstOrNull { it.id == action }?.let { zones[2 + side] = zoneGachetteObjectif(it.objectif) }
    }
    for (side in 0..1) if (!(g.id == "f1" && side == 1)) zoneSante(side)?.let { zones[side] = it }   // 4.1 : plus petite zone sûre de ces sticks (le stick droit de F1 passe les rapports)
    return JeuReglage(g.id, g.nom, g.emoji, g.courbes, zones, sens, g.course)
}

/** Réglage du jeu avec son pack, comme à l'activation : base du jeu ajustée au pack, puis le pack lui-même une fois les écritures de base finies. */
internal fun MainActivity.jeuReglageAvecPack(g: JeuReglage, pk: PackJeu?) {
    if (!scuf.ready && UneEcriture.capture == null) { if (Attente.jeu() == null) noterAttente(Attente.PACK, g.id); return }   // 13.2
    if (UneEcriture.capture == null) quitterEnLigne("${g.nom} réglé de nouveau")   // 13.5
    if (uneEcriturePossible()) enUneFois(g.nom, { jeuReglageDeuxTemps(g, pk) }) { jeuReglageDeuxTemps(g, pk) } else jeuReglageDeuxTemps(g, pk)   // 3.600
}

/** Les deux temps d'avant la 3.600 : base du jeu, puis pack par-dessus (calcul de l'écriture en une fois, et secours). */
internal fun MainActivity.jeuReglageDeuxTemps(g: JeuReglage, pk: PackJeu?) {
    val pr = scufProfile
    if (UneEcriture.capture == null && getSharedPreferences("etat", android.content.Context.MODE_PRIVATE).all.keys.any { it.startsWith("miroirSauve") }) restaurerMiroir("nouveau pack")   // 3.526
    fondImpossiblePour = null; oracleImpossiblePour = null   // 3.527
    oublierTramesPretes()
    noterJournal("Pack", "pack appliqué", "${g.nom} — ${pk?.nom ?: "préréglage du jeu"}", true)
    reglagesLesPlusRapides()
    jeuReglageInterne(jeuAjusteAuPack(g, pk))
    remplirReglesSticks(g, pk)
    // Le pack part dès que les réglages de base sont écrits, relus et contrôlés (au plus tard 8,5 s après, comme avant avec 2 s de marge)
    etapeEcriture(600L, 8500L, apresLesAutres = true) {
        if (jeuReglageActif(g, pr)) packAppliquer(g, pk)
        if (!jeuTousEnCours) rafraichirNotifProfil()
        planifierPrechauffe(if (rafalePossible()) 1500L else 6000L)   // 3.517 : préchauffe du pack, manette au repos   // 3.448 : la notification montre le nouveau pack
    }
}

/**
 * Identifiant du pack retenu pour un jeu : le choix enregistré s'il existe, sinon le pack du profil, sinon Tournoi.
 * Seuls les packs créés pour la manette s'appliquent : un ancien choix « jeu » (le préréglage du jeu seul) ou un pack qui n'existe plus
 * (ex. Dynamique, Confort) retombe sur le pack du profil.
 */
internal fun packRetenu(choix: String?, defaut: String, disponibles: List<String>): String? =
    listOfNotNull(choix, defaut).firstOrNull { it in disponibles } ?: disponibles.firstOrNull()

/** Pack d'un jeu pour le profil en cours : toujours un pack créé (voir packRetenu). */
internal fun MainActivity.packChoisi(g: JeuReglage): PackJeu? {
    val packs = packsDuJeu(g)
    val choix = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("packJeu_${scufProfile}_${g.id}", null)
    val id = packRetenu(choix, packParDefaut(scufProfile, g.id), packs.map { it.id })
    val base = packs.firstOrNull { it.id == id } ?: return null
    val avec = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("packAvec_${scufProfile}_${g.id}", null)
    // Pas de choix : second pack associé automatiquement selon le profil (profil 1 Tournoi, 2 Compétitif, 3 Précision ; un autre si c'est déjà la base)
    val idAvec: String? = null   // un pack simple par profil : aucun second pack
    val b = packs.firstOrNull { it.id == idAvec && it.id != base.id } ?: return base
    val rid = "m_${base.id}__${b.id}"
    return PackJeu(g.id, base.id, "${base.nom} + ${b.nom}", rid, if (g.id == "nba2k26") TirInfiniPrecis.REGLAGE else rid, rid, rid)
}


/**
 * Une fois par profil, au démarrage : si un jeu y est déjà actif, il est réappliqué avec ses packs associés dès que la manette est prête
 * (les jeux activés avant cette version n'avaient pas leur second pack).
 */
internal fun MainActivity.packsAssociesUneFois(essai: Int = 0) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val pr = scufProfile
    val cle = "reglesPlus7_$pr"
    // Packs par usage (3.433) : les anciens choix de pack (Compétitif, Précision, Tournoi…) sont oubliés une fois, chaque profil reprend le pack de son profil
    nba2k26RefaitUneFois()
    cacheUneFois()   // 3.573
    if (jeuTousEnCours) return
    // 3.446 : les jeux s'appliquent sur les 3 profils, chacun avec son pack
    if (!prefs.getBoolean("tousProfilsForce", false)) prefs.edit().putBoolean("jeuxTousProfils", true).putBoolean("tousProfilsForce", true).apply()
    // 3.437 : plus aucun coup rapide sur le stick gauche
    if (!prefs.getBoolean("coupGaucheEfface", false)) prefs.edit().apply { for (p in 0..2) remove("sCoup_${p}_0") }.putBoolean("coupGaucheEfface", true).apply()
    if (!prefs.getBoolean("packsUsageEfface", false)) {
        val ed = prefs.edit()
        for (k in prefs.all.keys) if (k.startsWith("packJeu_") || k.startsWith("packAvec_") || k.startsWith("packPart_")) ed.remove(k)
        ed.putBoolean("packsUsageEfface", true).apply()
    }
    if (prefs.getBoolean(cle, false)) return
    if (!layersReady(avertir = false)) { if (essai < 20) main.postDelayed({ packsAssociesUneFois(essai + 1) }, 3000); return }
    prefs.edit().putBoolean(cle, true).apply()
    val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, pr) } ?: return
    toast("${g.nom} : techniques du jeu appliquées")
    jeuReglageAvecPack(g, packChoisi(g))
}

/** Éléments d'un pack qu'on peut prendre dans un autre pack du même jeu : stick gauche, stick droit, L2, R2. */
internal val ELEMENTS_PACK = listOf("sg" to "Stick gauche", "sd" to "Stick droit", "l2" to "L2", "r2" to "R2")




/**
 * Pack d'un jeu quand aucun n'a été choisi pour le profil (0, 1, 2 = profils 1, 2, 3) : le pack de ce profil dans PACKS_PAR_PROFIL (packs par usage, 3.433).
 */
internal fun packParDefaut(profil: Int, jeuId: String = ""): String = PACKS_PAR_PROFIL[jeuId]?.getOrNull(profil.coerceIn(0, 2)) ?: ""

/** Une fois : le pack Défense devient le pack de 2K26 sur chaque profil, même si un autre y avait été choisi avant (voir packParDefaut). */
internal fun MainActivity.packDefense2k26UneFois() {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (prefs.getBoolean("packDefenseRetire", false)) return
    val ed = prefs.edit()
    // Pack Défense retiré (3.408) : 2K26 reprend le pack de chaque profil, sans second pack
    for (pr in 0..2) ed.remove("packJeu_${pr}_nba2k26").remove("packAvec_${pr}_nba2k26")
    ed.putBoolean("packDefenseRetire", true).apply()
}

/** Une fois : le pack Tirs devient le pack de FC 24 sur chaque profil, même si un autre y avait été choisi avant (voir packParDefaut). */
/** 3.493 : une fois, l'écart maximum du double coup revient à 0,4 s (à 0,2 s, aucun double coup n'était reconnu). */
internal fun MainActivity.doubleCoupRemisUneFois() {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (prefs.getBoolean("doubleCoup400", false)) return
    prefs.edit().putInt("coupDoubleMs", 400).putBoolean("doubleCoup400", true).apply()
}

internal fun MainActivity.packTirsFc24UneFois() {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    // 3.478 : packs par poste (Attaquant, Milieu, Défenseur) à la place de Dribble, Gestes techniques et Tirs : les anciens choix sont oubliés
    if (prefs.getBoolean("packPostesFc24", false)) return
    val ed = prefs.edit()
    for (pr in 0..2) ed.remove("packJeu_${pr}_fc24").remove("packAvec_${pr}_fc24")
    ed.putBoolean("packPostesFc24", true).apply()
}

/**
 * Règle d'un coup les deux sticks et L2 / R2 d'un jeu selon un pack (packChoisi n'en rend plus null) : tout est préparé, puis une seule écriture dans la manette.
 */
internal fun MainActivity.packAppliquer(g: JeuReglage, pack: PackJeu?, essai: Int = 0) {
    if (essai == 0) remplirReglesSticks(g, pack)
    if (!layersReady()) {
        if (scuf.ready && essai < 3) main.postDelayed({ packAppliquer(g, pack, essai + 1) }, 3000)
        return
    }
    for (side in 0..1) {
        // Un stick que le pack ne fixe pas suit le préréglage du jeu : réglage de son type de capuchon s'il est choisi, sinon préréglage du jeu avec ses changements automatiques
        // La technique du jeu pour ce stick passe avant le pack (ses menus sont remplis avec les autres techniques)
        val r = techniqueDefaut(g.id, side, pack?.id)?.let { t -> val id = cleTechnique(g.id, t, pack?.id).substringAfter(":"); REGLAGES_STICKS.firstOrNull { it.jeu == g.id && it.side == side && it.id == id } } ?: reglageStickPack(g, side, pack)
        val base = r?.base ?: OBJECTIFS_JEU[g.id]?.let { if (side == 0) it.first else it.second } ?: "equilibre"
        actionStickAppliquer(side, base, jeuId = g.id, reglageId = r?.id, sansEcriture = true, completer = true)
    }
    for (side in 0..1) {
        val rid = techniqueDefaut(g.id, side + 2, pack?.id)?.let { cleTechnique(g.id, it, pack?.id).substringAfter(":") } ?: (if (side == 0) pack?.l2 else pack?.r2).orEmpty()
        val r = REGLAGES_GACHETTES.firstOrNull { it.jeu == g.id && it.side == side && it.id == rid }
        actionGachetteAppliquer(side, r?.base ?: reglagesOrigine(g)["act$side"], jeuId = g.id, reglageId = r?.id, sansEcriture = true, completer = true)
    }
    poserTripleCamera(g.id)   // 3.623
    poserPedalesF1(g.id)   // 3.624
    poserPackSimple(g.id)   // 3.626
    poserDoubleLarge(g.id)   // 3.628
    // 3.602 : le stick droit part directement avec son réglage de repos (coup armé, ou base des règles). Avant, il gardait
    // la courbe de base du pack jusqu'au premier changement automatique ou à la vérification de la connexion suivante
    retourStick(1)?.let { v -> if (v != getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurStick_${scufProfile}_1", null)) regleStickDe(v, 1)?.let {
        actionStickAppliquer(1, it.action, raison = "réglage de repos", jeuId = it.jeu?.id, reglageId = it.reglage?.id, sansEcriture = true)
        noterJournal("Stick droit", "réglage de repos posé avec le jeu", nomCourt(v), false)
    } }
    saveState()
    verifSilencieuse = true
    applyLayers()
    val nomPack = "${g.nom} — pack ${pack?.nom ?: "préréglage du jeu"}"
    dernierChangementStick = "$nomPack à ${heure()}"
    dernierChangementGachette = "$nomPack à ${heure()}"
    setStreams(modeFor(currentTab))
    main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 1500)
}


/*
 * Raccourci de F1 25 (3.436) : le stick droit sert aux rapports en haut et en bas ; à gauche et à droite il est libre.
 * Stick droit tenu à gauche (0,6 s) : pack Pluie ; tenu à droite : pack Course sur le sec. Le pack entier est appliqué (direction, frein, accélérateur
 * et leurs changements automatiques), comme s'il était choisi dans « Packs par jeu ». Le stick doit revenir au centre avant un nouveau changement.
 */
internal const val RACCOURCI_F1_MS = 600L
private var raccourciF1Sens = 0
private var raccourciF1Depuis = 0L
private var raccourciF1Arme = true

/** État de piste visé par le stick droit de F1 : -1 gauche (Pluie), 1 droite (Sec), 0 rien. Seulement franchement de côté : le haut et le bas (rapports) ne comptent pas. */
internal fun sensRaccourciF1(x: Float, y: Float): Int = when {
    kotlin.math.abs(x) < 0.7f || kotlin.math.abs(x) < 2f * kotlin.math.abs(y) -> 0
    x < 0f -> -1
    else -> 1
}

internal fun packRaccourciF1(sens: Int): String? = when (sens) { -1 -> "pluie"; 1 -> "sec"; else -> null }

internal fun MainActivity.raccourciF1Actif(): Boolean {
    if (!getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("raccourciF1", false)) return false
    val g = JEUX_REGLAGE.firstOrNull { it.id == "f1" } ?: return false
    return jeuReglageActif(g, scufProfile)
}

internal fun MainActivity.suiviRaccourciF1(x: Float, y: Float) {
    if (!raccourciF1Actif()) return
    if (kotlin.math.hypot(x, y) < 0.2f) { raccourciF1Arme = true; raccourciF1Sens = 0; return }
    if (!raccourciF1Arme) return
    val sens = sensRaccourciF1(x, y)
    val maintenant = System.currentTimeMillis()
    if (sens != raccourciF1Sens) { raccourciF1Sens = sens; raccourciF1Depuis = maintenant; return }
    if (sens == 0 || maintenant - raccourciF1Depuis < RACCOURCI_F1_MS) return
    raccourciF1Arme = false
    val g = JEUX_REGLAGE.firstOrNull { it.id == "f1" } ?: return
    val id = packRaccourciF1(sens) ?: return
    changerPluieF1(g, id == "pluie")   // 3.585 : un seul pack, le geste allume ou éteint « Piste mouillée »
}


/**
 * À la sélection de chaque jeu (3.442) : tout au plus rapide pour les changements automatiques. Vitesse « Maximum » (dès que la manette a fini l'écriture précédente),
 * aucun lissage (réaction immédiate), et seuil du coup rapide à 80 % (le geste compte plus tôt dans sa course).
 */
internal const val SEUIL_COUP_RAPIDE = 80

internal fun MainActivity.reglagesLesPlusRapides() {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    // Seuil calibré sur le geste du joueur : il est gardé
    prefs.edit().putInt("vitesseAuto", 3).putInt("lissageAuto", 0).apply { if (!prefs.getBoolean("coupCalibre", false)) putInt("coupSeuil", SEUIL_COUP_RAPIDE) }.apply()
}


/** Oublie les packs choisis à la main pour un jeu sur les 3 profils (pack, second pack, éléments pris dans un autre pack) : chaque profil reprend son pack. */
internal fun MainActivity.oublierChoixPacks(g: JeuReglage) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val ed = prefs.edit()
    for (p in 0..2) {
        ed.remove("packJeu_${p}_${g.id}").remove("packAvec_${p}_${g.id}")
        for ((e, _) in ELEMENTS_PACK) ed.remove("packPart_${p}_${g.id}_$e")
    }
    ed.apply()
}


/**
 * NBA 2K26 refait (3.449) : une fois, tout ce qui était enregistré pour les packs de 2K26 est effacé (pack choisi, second pack, éléments pris ailleurs),
 * puis le jeu est réappliqué sur les 3 profils s'il était actif sur l'un d'eux, chacun avec son nouveau pack (Meneur, Shooteur, Finisseur au panier).
 */
internal fun MainActivity.nba2k26RefaitUneFois(essai: Int = 0) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (!prefs.getBoolean("nba2k26Efface1", false)) {
        JEUX_REGLAGE.firstOrNull { it.id == "nba2k26" }?.let { oublierChoixPacks(it) }
        prefs.edit().putBoolean("nba2k26Efface1", true).apply()
    }
    // 3.450 : une fois, le jeu actif est réappliqué sur les 3 profils (chacun son pack, avec tous les coups rapides et règles ajoutées)
    if (prefs.getBoolean("toutReapplique33", false)) return
    val g = JEUX_REGLAGE.firstOrNull { j -> (0..2).any { jeuReglageActif(j, it) } }
    if (g == null) { prefs.edit().putBoolean("toutReapplique33", true).apply(); return }
    if (!layersReady(avertir = false) || jeuTousEnCours) { if (essai < 20) main.postDelayed({ nba2k26RefaitUneFois(essai + 1) }, 3000); return }
    prefs.edit().putBoolean("toutReapplique33", true).apply()
    oublierChoixPacks(g)
    toast("${g.nom} : réglage du jeu…")
    jeuSurTousProfils(g, true)
}


/*
 * Sous-pack au double appui sur L2 (3.480) : dans un jeu qui a un sous-pack, L2 tapée deux fois (deux appuis en moins de 0,4 s) passe du pack à son sous-pack
 * et inversement (FC 24 : Attaquant ↔ Attaquant + Tir). Le pack entier est appliqué, comme s'il était choisi dans « Packs par jeu ». Rien ne change depuis un autre pack.
 */
internal val SOUS_PACKS: Map<String, Pair<String, String>> = emptyMap()   // 3.582 : FC 24 n'a plus qu'un pack
internal const val SOUS_PACK_DOUBLE_MS = 400L
private const val APPUI = 0.5f
private const val RELACHE = 0.3f
private var sousPackL2Enfoncee = false
private var sousPackDernierAppui = 0L

/** Pack visé par le double appui : le sous-pack depuis le pack, le pack depuis le sous-pack, rien depuis un autre pack. */
internal fun packBascule(jeu: String, actuel: String?): String? {
    val (pack, sous) = SOUS_PACKS[jeu] ?: return null
    return when (actuel) { pack -> sous; sous -> pack; else -> null }
}

/** Vrai quand un nouvel appui arrive moins de SOUS_PACK_DOUBLE_MS après le précédent. */
internal fun doubleAppui(precedent: Long, maintenant: Long): Boolean = precedent > 0L && maintenant - precedent in 1..SOUS_PACK_DOUBLE_MS

internal fun MainActivity.sousPackJeuActif(): JeuReglage? {
    if (!getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("raccourciSousPack", true)) return null
    return JEUX_REGLAGE.firstOrNull { SOUS_PACKS.containsKey(it.id) && jeuReglageActif(it, scufProfile) }
}

internal fun MainActivity.sousPackActif(): Boolean = sousPackJeuActif() != null

internal fun MainActivity.suiviSousPack() {
    val g = sousPackJeuActif() ?: return
    val l2 = gachetteVal[0]
    if (sousPackL2Enfoncee) { if (l2 < RELACHE) sousPackL2Enfoncee = false; return }
    if (l2 < APPUI) return
    sousPackL2Enfoncee = true
    val maintenant = System.currentTimeMillis()
    if (!doubleAppui(sousPackDernierAppui, maintenant)) { sousPackDernierAppui = maintenant; return }
    sousPackDernierAppui = 0L
    val id = packBascule(g.id, packChoisi(g)?.id) ?: return
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString("packJeu_${scufProfile}_${g.id}", id).apply()
    val pk = packChoisi(g)
    toast("${g.nom} : pack ${pk?.nom ?: id}")
    jeuReglageAvecPack(g, pk)
}
