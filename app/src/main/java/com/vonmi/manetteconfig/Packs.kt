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
    return JeuReglage(g.id, g.nom, g.emoji, g.courbes, zones, sens, g.course)
}

/** Réglage du jeu avec son pack, comme à l'activation : base du jeu ajustée au pack, puis le pack lui-même une fois les écritures de base finies. */
internal fun MainActivity.jeuReglageAvecPack(g: JeuReglage, pk: PackJeu?) {
    val pr = scufProfile
    jeuReglageInterne(jeuAjusteAuPack(g, pk))
    remplirReglesSticks(g, pk)
    // Le pack part dès que les réglages de base sont écrits, relus et contrôlés (au plus tard 8,5 s après, comme avant avec 2 s de marge)
    etapeEcriture(600L, 8500L, apresLesAutres = true) { if (jeuReglageActif(g, pr)) packAppliquer(g, pk) }
}

/**
 * Identifiant du pack retenu pour un jeu : le choix enregistré s'il existe, sinon le pack du profil, sinon Tournoi.
 * Seuls les packs créés pour la manette s'appliquent : un ancien choix « jeu » (le préréglage du jeu seul) ou un pack qui n'existe plus
 * (ex. Dynamique, Confort) retombe sur le pack du profil.
 */
internal fun packRetenu(choix: String?, defaut: String, disponibles: List<String>): String? =
    listOfNotNull(choix, defaut, "tournoi").firstOrNull { it in disponibles }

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

/** Second pack associé d'office à un profil : celui du profil, sinon Tournoi, Compétitif ou Précision, jamais la base. */
internal fun packAssocieAuto(profil: Int, base: String, disponibles: List<String>): String? =
    listOf(packParDefaut(profil), "tournoi", "competitif", "precision").firstOrNull { it != base && it in disponibles }

/**
 * Une fois par profil, au démarrage : si un jeu y est déjà actif, il est réappliqué avec ses packs associés dès que la manette est prête
 * (les jeux activés avant cette version n'avaient pas leur second pack).
 */
internal fun MainActivity.packsAssociesUneFois(essai: Int = 0) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val pr = scufProfile
    val cle = "f1Progressif1_$pr"
    if (prefs.getBoolean(cle, false)) return
    if (!layersReady(avertir = false)) { if (essai < 20) main.postDelayed({ packsAssociesUneFois(essai + 1) }, 3000); return }
    prefs.edit().putBoolean(cle, true).apply()
    val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, pr) } ?: return
    toast("${g.nom} : techniques du jeu appliquées")
    jeuReglageAvecPack(g, packChoisi(g))
}

/** Éléments d'un pack qu'on peut prendre dans un autre pack du même jeu : stick gauche, stick droit, L2, R2. */
internal val ELEMENTS_PACK = listOf("sg" to "Stick gauche", "sd" to "Stick droit", "l2" to "L2", "r2" to "R2")

internal fun PackJeu.element(e: String) = when (e) { "sg" -> sg; "sd" -> sd; "l2" -> l2; else -> r2 }

/** Pack d'un élément choisi à part (null = celui du pack du jeu). */
internal fun MainActivity.packElement(g: JeuReglage, e: String): PackJeu? {
    val id = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("packPart_${scufProfile}_${g.id}_$e", null) ?: return null
    return packsDuJeu(g).firstOrNull { it.id == id }
}

/** Pack du jeu avec, pour chaque élément choisi à part, l'élément d'un autre pack (ex. stick gauche du pack Défense, gâchettes du pack Compétitif). */
internal fun MainActivity.packCombine(g: JeuReglage, base: PackJeu): PackJeu {
    val parts = ELEMENTS_PACK.map { (e, _) -> packElement(g, e)?.takeIf { it.id != base.id } }
    if (parts.all { it == null }) return base
    val noms = ELEMENTS_PACK.indices.mapNotNull { i -> parts[i]?.let { "${ELEMENTS_PACK[i].second} ${it.nom}" } }
    fun el(i: Int) = (parts[i] ?: base).element(ELEMENTS_PACK[i].first)
    return PackJeu(base.jeu, base.id, "${base.nom} + ${noms.joinToString(", ")}", el(0), el(1), el(2), el(3))
}

/**
 * Pack d'un jeu quand aucun n'a été choisi pour le profil : profil 1 = Compétitif, profil 2 = Précision, profil 3 = Tournoi ;
 * 2K26 prend toujours Défense (stick gauche de défense, tir infiniment précis au stick droit) et FC 24 toujours Tirs (visée précise, changements selon l'inclinaison des sticks).
 */
internal fun packParDefaut(profil: Int, jeuId: String = ""): String = when (jeuId) {
    "fc24" -> TirsFc24.PACK
    // Ghost of Tsushima : un style de combat par profil (1 Pierre, 2 Eau, 3 Vent)
    "got" -> when (profil) { 1 -> "eau"; 2 -> "vent"; else -> "pierre" }
    else -> when (profil) { 1 -> "competitif"; 2 -> "precision"; else -> "tournoi" }
}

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
internal fun MainActivity.packTirsFc24UneFois() {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (prefs.getBoolean("packTirsFc24b", false)) return
    val ed = prefs.edit()
    for (pr in 0..2) ed.remove("packJeu_${pr}_fc24")
    ed.putBoolean("packTirsFc24b", true).apply()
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
    saveState()
    verifSilencieuse = true
    applyLayers()
    val nomPack = "${g.nom} — pack ${pack?.nom ?: "préréglage du jeu"}"
    dernierChangementStick = "$nomPack à ${heure()}"
    dernierChangementGachette = "$nomPack à ${heure()}"
    setStreams(modeFor(currentTab))
    main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 1500)
}
