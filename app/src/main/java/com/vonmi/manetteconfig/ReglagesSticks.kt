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

// Réglages de sticks par jeu : choix, règles, capuchons, pack Tournoi.

internal fun MainActivity.nomStickObj(o: String): String = when (o) { "precis" -> "précis"; "equilibre" -> "équilibré"; else -> "vif" }

internal fun MainActivity.capuchonType(pr: Int, side: Int): String? = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("capType_${pr}_$side", null)

internal fun MainActivity.capuchonHauteur(pr: Int, side: Int): String? = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("capHaut_${pr}_$side", null)

/**
 * Décalage de la hauteur de la courbe selon la hauteur du stick : un stick court fait un grand mouvement pour un petit geste du pouce, donc courbe plus basse ;
 * un stick long demande plus de débattement, donc courbe plus haute. Appliqué à toutes les courbes de ce stick (hypothèse à vérifier en jeu).
 */
internal fun MainActivity.ajusteHauteur(pr: Int, side: Int): Int = when (capuchonHauteur(pr, side)) { "court" -> -6; "long" -> 6; else -> 0 }

/** Décalage selon le type : le concave cale le pouce (courbe un peu plus haute), le creux un peu moins, le dôme laisse glisser pour les corrections fines (plus basse). */
internal fun MainActivity.ajusteType(type: String?): Int = when (type) { "concave" -> 4; "creux" -> 2; "dome" -> -4; else -> 0 }

internal fun MainActivity.nomType(type: String?): String = when (type) { "concave" -> "concave"; "dome" -> "dôme"; "creux" -> "creux"; else -> "" }

/** Préréglage d'un jeu avec son changement automatique (id « auto ») : la base du jeu, et une variante quand L2 / R2 est tenue ou que l'autre stick est poussé. Remplit les menus « Quand je… passe à ». */
internal fun MainActivity.autoJeu(jeu: String, side: Int): ReglageStick {
    val g = reglesDefaut(jeu, side)
    val base = OBJECTIFS_JEU[jeu]?.let { if (side == 0) it.first else it.second } ?: "equilibre"
    return ReglageStick(jeu, side, "auto", "préréglage du jeu avec changements automatiques (L2 : ${nomStickObj(g[0])}, R2 : ${nomStickObj(g[1])}, autre stick : ${nomStickObj(g[2])})", base, null, null, 0, g)
}

/** Préréglage d'un jeu pour un type de capuchon (id « cap_concave », « cap_dome » ou « cap_creux ») : objectif et variante propres au jeu, décalage de courbe propre au type. */
internal fun MainActivity.capJeu(jeu: String, side: Int, type: String, desc: String, base: String, declencheur: Int? = null, variante: String? = null) =
    ReglageStick(jeu, side, "cap_$type", "stick ${nomType(type)} : $desc", base, declencheur, variante, ajusteType(type),
        (0..2).map { d -> if (d == declencheur && variante != null) variante else reglesDefaut(jeu, side)[d] })

/** Tir ultra précis pour un type de capuchon : courbe un cran plus douce que « Précis » (en plus du décalage du type), aucun changement automatique. */
internal fun MainActivity.capUltra(jeu: String, side: Int, type: String) =
    ReglageStick(jeu, side, "cap_$type", "stick ${nomType(type)} : tir ultra précis, rien ne change pendant le tir", "precis", null, null, ajusteType(type) - 6, null)

/**
 * Réglage de stick par identifiant : celui de la liste, ou « cap » = le préréglage du jeu adapté au type de capuchon choisi pour ce stick (null tant que le type n'est pas choisi).
 */
internal fun MainActivity.reglageDe(jeuId: String, side: Int, reglageId: String): ReglageStick? {
    REGLAGES_STICKS.firstOrNull { it.jeu == jeuId && it.side == side && it.id == reglageId }?.let { return it }
    if (reglageId != "cap") return null
    val type = capuchonType(scufProfile, side) ?: return null
    REGLAGES_STICKS.firstOrNull { it.jeu == jeuId && it.side == side && it.id == "cap_$type" }?.let { return it }
    val o = OBJECTIFS_JEU[jeuId] ?: return null
    return ReglageStick(jeuId, side, "cap", "adapté à mon stick ${nomType(type)}", if (side == 0) o.first else o.second, null, null, ajusteType(type))
}

/** Réglage de stick d'un jeu pour un pack (null = préréglage du jeu) : celui du pack, sinon celui du type de capuchon, sinon les changements automatiques du jeu. */
internal fun MainActivity.reglageStickPack(g: JeuReglage, side: Int, pack: PackJeu?): ReglageStick? {
    val rid0 = (if (side == 0) pack?.sg else pack?.sd).orEmpty()
    val rid = if (rid0.isEmpty()) (if (capuchonType(scufProfile, side) != null) "cap" else (STICK_DEFAUT_JEU["${g.id}|$side"] ?: "auto")) else rid0
    return reglageDe(g.id, side, rid)
}

internal fun MainActivity.regleStickDe(valeur: String, side: Int): RegleStick? {
    ACTIONS_STICK.firstOrNull { it.id == valeur }?.let { return RegleStick(it.id, null, null, it.nom) }
    val rid = valeur.substringAfter(":", "")
    val jeu = (JEUX_REGLAGE + TYPES_STICK).firstOrNull { it.id == valeur.substringBefore(":") } ?: return null
    if (rid.isEmpty()) return null
    if (rid == "base") return baseStickDuJeu(jeu.id, side)?.let { RegleStick(it, jeu, null, "${jeu.nom} — préréglage du jeu") }
    val r = reglageDe(jeu.id, side, rid) ?: return null
    return RegleStick(r.base, jeu, r, "${jeu.nom} — ${r.nom}")
}

/** Valeur de règle d'une entrée de stick : « jeu:réglage » ; le préréglage d'un jeu et ses changements automatiques sont « jeu:base ». */
internal fun MainActivity.cleStick(jeuId: String, reglage: ReglageStick?): String = "$jeuId:${if (reglage == null || reglage.id == "auto") "base" else reglage.id}"

/**
 * Entrée 🎮 du jeu qui correspond à une action de stick, pour remplir un menu : un réglage créé du jeu de même base (celui de la source d'abord, puis un réglage simple) ;
 * à défaut le préréglage du jeu si c'est sa base, sinon l'action seule.
 */
internal fun MainActivity.cleStickPourAction(jeuId: String, side: Int, action: String?, source: Int): String? {
    if (action == null) return null
    val candidats = REGLAGES_STICKS.filter { it.jeu == jeuId && it.side == side && it.base == action && !it.id.startsWith("auto") && !it.id.startsWith("cap_") && it.id != "tournoi" && !it.explicite }
    val r = candidats.firstOrNull { it.declencheur == source } ?: candidats.firstOrNull { it.declencheur == null } ?: candidats.firstOrNull()
    if (r != null) return "$jeuId:${r.id}"
    return if (baseStickDuJeu(jeuId, side) == action) "$jeuId:base" else action
}

internal fun MainActivity.regleGachetteDe(valeur: String, cible: Int): RegleGachette? {
    ACTIONS_GACHETTE.firstOrNull { it.id == valeur }?.let { return RegleGachette(it.id, null, null, nomAction(cible, it)) }
    val rid = valeur.substringAfter(":", "")
    val jeu = JEUX_REGLAGE.firstOrNull { it.id == valeur.substringBefore(":") } ?: return null
    if (rid.isEmpty()) return null
    if (rid == "base") return reglagesOrigine(jeu)["act$cible"]?.let { RegleGachette(it, jeu, null, "${jeu.nom} — préréglage du jeu") }
    val r = REGLAGES_GACHETTES.firstOrNull { it.jeu == jeu.id && it.side == cible && it.id == rid } ?: return null
    return RegleGachette(r.base, jeu, r, "${jeu.nom} — ${r.nom}")
}

/** Remplit tout de suite les menus « Quand je… passe à » des sticks pour un jeu et un pack : préférences seulement, sans attendre la lecture de la manette. */
internal fun MainActivity.remplirReglesSticks(g: JeuReglage, pack: PackJeu?) {
    val pr = scufProfile
    val ed = getSharedPreferences("etat", Context.MODE_PRIVATE).edit()
    for (side in 0..1) {
        val r = techniqueDefaut(g.id, side, pack?.id)?.let { t -> val id = cleTechnique(g.id, t, pack?.id).substringAfter(":"); REGLAGES_STICKS.firstOrNull { it.jeu == g.id && it.side == side && it.id == id } } ?: reglageStickPack(g, side, pack)
        ed.putString("reglageStick_${pr}_$side", g.id + (r?.let { ":" + it.id } ?: ""))
        ecrireReglesStick(ed, pr, side, g.id, r, true)
    }
    ed.apply()
}

/**
 * Écrit les règles d'un stick (menus « Quand je… passe à ») : une action par source (L2, R2, l'autre stick), relâchée = retour à la base du réglage.
 * « completer » remplit les sources que le réglage ne prévoit pas avec les changements automatiques du jeu : aucun menu ne reste à « Rien » à l'activation d'un jeu.
 */
internal fun MainActivity.ecrireReglesStick(ed: android.content.SharedPreferences.Editor, pr: Int, side: Int, jeuId: String, reglage: ReglageStick?, completer: Boolean) {
    // Stick sans règles (ex. les rapports de F1) : les menus « Quand je… passe à » sont vidés
    if ("$jeuId|$side" in STICKS_SANS_REGLES || (reglage != null && "$jeuId|$side|${reglage.id}" in REGLAGES_SANS_REGLES)) {
        for (src in 0..1) ed.remove("sTient_${pr}_${src}_$side").remove("sRelache_${pr}_${src}_$side")
        ed.remove("sPousse_${pr}_$side").remove("sRepos_${pr}_$side").remove("sDeux_${pr}_$side").remove("sFond_${pr}_$side").remove("sDeuxSticks_${pr}_$side").remove("sRetour_${pr}_$side").sansReglesPlusStick(pr, side)
        return
    }
    ed.sansReglesPlusStick(pr, side)
    val rg = reglage?.regles
    val explicite = reglage?.explicite == true
    val defaut = if (!explicite && completer && reglage != null && REGLES_DEFAUT.containsKey("$jeuId|$side")) reglesDefaut(jeuId, side) else null
    // Réglage créé de zéro : ses règles sont des clés « jeu:réglage » (vide = rien), rien ne vient du préréglage du jeu
    fun varianteDe(src: Int): String? {
        if (explicite) return rg?.getOrNull(src)?.takeIf { it.isNotEmpty() }
        return (rg?.getOrNull(src) ?: (if (reglage != null && reglage.declencheur == src) reglage.variante else null) ?: defaut?.getOrNull(src))
            ?.let { cleStickPourAction(jeuId, side, it, src) }
    }
    // Relâché : retour à l'entrée elle-même (son décalage de courbe est gardé)
    val retour = reglage?.let { cleStick(jeuId, it) }
    for (src in 0..1) {
        val variante = varianteDe(src)
        val kT = "sTient_${pr}_${src}_$side"; val kR = "sRelache_${pr}_${src}_$side"
        // Aucun menu vide : sans variante, le stick garde son réglage (il vise lui-même)
        val v = variante ?: retour
        if (v != null) ed.putString(kT, v).putString(kR, retour ?: v) else ed.remove(kT).remove(kR)
    }
    // Déclencheur « l'autre stick poussé » : la variante quand il est poussé, l'entrée elle-même quand il est relâché
    val kP = "sPousse_${pr}_$side"; val kRe = "sRepos_${pr}_$side"
    val varP = varianteDe(2) ?: retour
    if (varP != null) ed.putString(kP, varP).putString(kRe, retour ?: varP) else ed.remove(kP).remove(kRe)
    // L2 + R2 tenues ensemble : l'état prévu pour R2 (souvent le sprint), sinon celui de L2
    val varD = varianteDe(1) ?: varianteDe(0) ?: retour
    if (varD != null) ed.putString("sDeux_${pr}_$side", varD) else ed.remove("sDeux_${pr}_$side")
    if (retour != null) ed.putString("sRetour_${pr}_$side", retour) else ed.remove("sRetour_${pr}_$side")
    // Packs créés (tous) : stick à fond = l'état vif du pack (sinon l'action Vif), deux sticks poussés = l'état précis du pack (sinon l'action Précis) ;
    // rien quand la base l'est déjà. Les autres réglages n'ont pas ces règles.
    val pks = packsDuReglage(jeuId, reglage?.id)
    val c = pks.firstOrNull()?.let { if (side == 0) it.sg else it.sd }
    fun etatPour(objectif: String): String? {
        if (c == null || c.base.objectif == objectif) return null
        for (pk in pks) {
            val cp = if (side == 0) pk.sg else pk.sd
            val e = listOf(cp.l2 to "_l2", cp.r2 to "_r2", cp.autre to "_au").firstOrNull { it.first?.objectif == objectif }
            if (e != null) return "$jeuId:c_${pk.id}${e.second}"
        }
        return null
    }
    val fond = etatPour("reactif") ?: retour; val deuxS = etatPour("precis") ?: retour
    if (fond != null) ed.putString("sFond_${pr}_$side", fond) else ed.remove("sFond_${pr}_$side")
    if (deuxS != null) ed.putString("sDeuxSticks_${pr}_$side", deuxS) else ed.remove("sDeuxSticks_${pr}_$side")
    // NBA 2K26, stick droit (tir infiniment précis) : une technique de tir dans chaque menu de changement automatique (toutes ont la même courbe)
    if (jeuId == "nba2k26" && side == 1 && (reglage?.id == TirInfiniPrecis.REGLAGE || reglage?.id?.startsWith("tir_") == true))
        run {
            // Pack Shooteur ou Finisseur : ses propres types de tir dans les menus ; sinon les techniques de base
            val pk = JEUX_REGLAGE.firstOrNull { it.id == "nba2k26" }?.let { packChoisi(it)?.id }
            val techs = TIRS_PAR_DECLENCHEUR_PACK[pk] ?: TIRS_PAR_DECLENCHEUR.map { it.second }
            val suffixe = if (pk in TirInfiniPrecis.PACKS_HYBRIDES) "__fin" else ""
            // 3.488 : les techniques de dribble, de triple menace et de poste (nba_…) n'ont pas de variante « __fin » : seuls les tirs la prennent
            for (i in TIRS_PAR_DECLENCHEUR.indices) { val t = techs.getOrNull(i) ?: TIRS_PAR_DECLENCHEUR[i].second
                ed.putString("${TIRS_PAR_DECLENCHEUR[i].first.replace("PR", pr.toString())}_$side", "nba2k26:$t${if (t.startsWith("tir_")) suffixe else ""}") }
            if (pk == PACK_COMPLET) for ((cle, t) in FINITIONS_R2 + ROTATIONS_L2_SHOOTEUR) ed.putString("${cle.replace("PR", pr.toString())}_$side", "nba2k26:$t${if (t.startsWith("tir_")) suffixe else ""}")   // 3.572
        }
    // NBA 2K26, stick gauche (3.488) : les techniques du pack quand L2 (poste / intensité défensive) ou R2 (sprint) est tenue, et L2 + R2
    if (jeuId == "nba2k26" && side == 0 && reglage?.id?.startsWith("c_") == true)
        run {
            val pk = JEUX_REGLAGE.firstOrNull { it.id == "nba2k26" }?.let { packChoisi(it)?.id }
            for ((cle, t) in GAUCHE_PAR_PACK_2K26[pk].orEmpty()) ed.putString("${cle.replace("PR", pr.toString())}_0", "nba2k26:$t")
        }
    // FC 24, stick droit (gestes techniques) : un geste dans chaque menu de changement automatique, pour le pack comme pour un geste choisi
    // 3.504 : selon le pack (Milieu : courses et une-deux ; Défenseur : changement de joueur)
    if (jeuId == "fc24" && side == 1 && (reglage?.id?.startsWith("c_") == true || reglage?.id?.startsWith("geste_") == true || reglage?.id?.startsWith("act_") == true)) {
        val pk = packDeReglage(jeuId, reglage?.id) ?: JEUX_REGLAGE.firstOrNull { it.id == "fc24" }?.let { packChoisi(it)?.id }
        for ((cle, geste) in gestesFc24Pack(pk)) ed.putString("${cle.replace("PR", pr.toString())}_$side", "fc24:$geste")
    }
    // Autres jeux : leurs techniques dans chaque menu, pour un pack comme pour une technique choisie
    if (reglage?.id?.startsWith("c_") == true || reglage?.id?.startsWith("tq_") == true) ecrireTechniquesStick(ed, pr, side, jeuId, packDeReglage(jeuId, reglage?.id))
    if (side == 1 && jeuId !in JEUX_FOND_STICK_DROIT) ed.remove("sFond_${pr}_$side")
    if (jeuId == "f1") sansStickDroitF1(ed, pr, side)
}

/**
 * F1 25 (3.482) : le stick droit ne sert qu'aux rapports. Il n'a aucun changement automatique (coup rapide, direction, rotation, gâchette tenue…),
 * et le bouger ne change rien ailleurs : ni le stick gauche (autre stick poussé, deux sticks poussés), ni le frein ni l'accélérateur.
 */
internal fun sansStickDroitF1(ed: android.content.SharedPreferences.Editor, pr: Int, side: Int) {
    if (side == 1) {
        for (k in clesReglesStick(pr, 1)) ed.remove(k)
        ed.sansReglesPlusStick(pr, 1)
        for (src in 0..1) ed.remove("sRelache_${pr}_${src}_1")
        ed.remove("sRepos_${pr}_1").remove("sRetour_${pr}_1")
    } else {
        ed.remove("sPousse_${pr}_0").remove("sRepos_${pr}_0").remove("sDeuxSticks_${pr}_0")
    }
}

/**
 * Réglage « tournoi » du stick gauche : celui du pack (vif, précis quand L2 ou R2 est tenue) avec, en plus, le changement automatique de l'autre stick (précis quand il est poussé).
 * Il porte les trois sources à la fois (L2, R2, autre stick) ; la source que le pack ne règle pas garde le changement automatique du jeu.
 */
internal fun MainActivity.reglagesTournoi(): List<ReglageStick> = mapOf("fc24" to "vifjockey", "dav" to "vifvisee", "w3" to "vifparade", "nba2k26" to "vifprotec", "swo" to "vifvisee", "horizon" to "vifarc", "cp2077" to "vifvisee", "kcd2" to "vifvisee", "got" to "vifvisee").mapNotNull { (jeu, rid) ->
    val v = REGLAGES_STICKS_BASE.firstOrNull { it.jeu == jeu && it.side == 0 && it.id == rid } ?: return@mapNotNull null
    val d = v.declencheur ?: return@mapNotNull null
    val jeuxRegles = reglesDefaut(jeu, 0)
    val regles = List(3) { s -> if (s == d) (v.variante ?: v.base) else if (s == 2) "precis" else jeuxRegles[s] }
    ReglageStick(jeu, 0, "tournoi", "Combiné : ${v.nom.substringBefore(" (")}, précis aussi quand l'autre stick est poussé", v.base, null, null, 0, regles)
}

internal fun MainActivity.plusVifStick(x: String) = if (x == "precis") "equilibre" else "reactif"

internal fun MainActivity.plusFinStick(x: String) = if (x == "reactif") "equilibre" else "precis"

/**
 * Réglages de stick créés à partir des données déjà là (objectif, changements automatiques et réglages de chaque jeu), pas copiés d'ailleurs : hypothèses à vérifier en jeu.
 * 1. changements automatiques complets plus vifs ou plus fins que ceux du jeu (L2, R2 et l'autre stick tous réglés) ;
 * 2. une variante pour chaque source (L2, R2, autre stick) qui n'en avait pas encore dans ce jeu ;
 * 3. un réglage seul pour chaque objectif (précis, équilibré, vif) qui n'en avait pas.
 */
internal fun MainActivity.reglagesSticksPlus(): List<ReglageStick> {
    val plus = ArrayList<ReglageStick>()
    val sources = listOf("quand L2 est tenue", "quand R2 est tenue", "quand l'autre stick est poussé")
    for (jeu in OBJECTIFS_JEU.keys) for (side in 0..1) {
        val b0 = baseStickDuJeu(jeu, side) ?: continue
        if ("$jeu|$side" in STICKS_SANS_REGLES) continue
        val role = ROLES_STICK["$jeu|$side"] ?: (if (side == 0) "Déplacement" else "Caméra")
        val d = reglesDefaut(jeu, side)
        val propres = REGLAGES_STICKS_BASE.filter { it.jeu == jeu && it.side == side && !it.id.startsWith("cap_") && it.id != "auto" }
        fun automatique(id: String, qualite: String, f: (String) -> String) {
            val regles = d.map(f); val base = f(b0)
            if (base == b0 && regles == d) return
            plus.add(ReglageStick(jeu, side, id, "changements automatiques $qualite (L2 : ${nomStickObj(regles[0])}, R2 : ${nomStickObj(regles[1])}, autre stick : ${nomStickObj(regles[2])})", base, null, null, 0, regles))
        }
        automatique("auto_comp", "plus vifs") { plusVifStick(it) }
        automatique("auto_fin", "plus fins") { plusFinStick(it) }
        for (s in 0..2) {
            if (propres.any { it.declencheur == s }) continue
            val v = d[s].takeIf { it != b0 } ?: (if (b0 == "precis") "equilibre" else "precis")
            plus.add(ReglageStick(jeu, side, "src$s", "$role ${nomStickObj(b0)}, ${nomStickObj(v)} ${sources[s]}", b0, s, v))
        }
        for (x in listOf("precis", "equilibre", "reactif")) {
            if (x == b0 || propres.any { it.declencheur == null && it.base == x }) continue
            plus.add(ReglageStick(jeu, side, "solo_$x", "$role ${nomStickObj(x)}", x))
        }
    }
    return plus
}


/** Stick droit de 2K26 : la technique de tir de chaque menu « Quand je… passe à » (clé sans le stick, « PR » = profil). */
internal val TIRS_PAR_DECLENCHEUR = listOf(
    "sTient_PR_0" to "tir_poste",         // L2 tenue (poste, 3.485) : tir signature au poste
    "sRelache_PR_0" to "tir_suspension",  // L2 lâchée : tir en suspension
    "sTient_PR_1" to "tir_dunk",          // R2 tenue (sprint) : dunk
    "sRelache_PR_1" to "tir_planche",     // R2 lâchée : tir sur planche
    "sDeux_PR" to "tir_berceau",          // L2 + R2 : layup en berceau
    "sPousse_PR" to "tir_layup",          // stick gauche poussé (pénétration) : layup
    "sRepos_PR" to "tir_lancerfranc",     // stick gauche relâché (arrêté) : lancer franc
    "sFond_PR" to "tir_flotteur",         // stick droit à fond : flotteur
    "sDeuxSticks_PR" to "tir_crochet",    // les deux sticks poussés : crochet dos au panier
    // Règles ajoutées (3.434) : direction du stick droit (haut, bas, gauche, droite), coup rapide, L2 et R2 tenues longtemps
    "sDir_PR_0" to "tir_dunk", "sDir_PR_1" to "tir_suspension", "sDir_PR_2" to "tir_eurostep", "sDir_PR_3" to "tir_spin",
    "sCoup_PR" to "tir_rapide", "sLong_PR_0" to "tir_lob", "sLong_PR_1" to "tir_dunkcontact",
    // Coup rapide selon sa direction (3.438) : haut, bas, gauche, droite
    "sCoupDir_PR_0" to "tir_ultraprecis", "sCoupDir_PR_1" to "tir_ultraprecis", "sCoupDir_PR_2" to "tir_ultraprecis", "sCoupDir_PR_3" to "tir_ultraprecis",
    "sCoup2_PR" to "tir_reverse",  // double coup rapide (3.440) : reverse
    // Coup rapide en diagonale (3.465) : haut-gauche, haut-droite, bas-gauche, bas-droite (stick penché)
    "sCoupDir_PR_4" to "tir_ultraprecis", "sCoupDir_PR_5" to "tir_ultraprecis", "sCoupDir_PR_6" to "tir_ultraprecis", "sCoupDir_PR_7" to "tir_ultraprecis",
    // Rotations (3.466) : quart de tour horaire, antihoraire, demi-tour horaire, antihoraire
    "sRot_PR_0" to "tir_reverse", "sRot_PR_1" to "tir_eurostep", "sRot_PR_2" to "tir_arcencielplus", "sRot_PR_3" to "tir_arcenciel"
)


/** Stick droit de FC 24 : le geste technique de chaque menu « Quand je… passe à » (clé sans le stick, « PR » = profil), d'après la touche qui l'accompagne dans le jeu. */
internal val GESTES_PAR_DECLENCHEUR_CLES: List<String> get() = GESTES_PAR_DECLENCHEUR.map { it.first }
internal val GESTES_PAR_DECLENCHEUR = listOf(
    // 3.502 : d'après les fiches « Gestes techniques » du jeu (touche qui accompagne le geste, à l'arrêt ou en courant)
    "sTient_PR_0" to "geste_rateauarrierecrochet", // L2 tenue : râteau arrière et crochet (L2 + maintenir ↓)
    "sRelache_PR_0" to "geste_feintecorps", // L2 lâchée : feinte de corps
    "sTient_PR_1" to "geste_passement",    // R2 tenue (sprint) : passement de jambes en course
    "sRelache_PR_1" to "geste_feinteavant", // R2 lâchée : feinte vers l'avant et crochet
    "sDeux_PR" to "geste_roulette",         // L2 + R2 : roulette
    "sPousse_PR" to "geste_rateautalonnade", // stick gauche poussé (en courant) : râteau et talonnade
    "sRepos_PR" to "geste_feinterateau",    // stick gauche relâché (à l'arrêt) : feinte de râteau
    "sFond_PR" to "geste_arcenciel",        // stick droit à fond : arc-en-ciel avancé
    "sDeuxSticks_PR" to "geste_roulettecrochetsticks",  // les deux sticks poussés : roulette crochet
    // Direction tenue : maintenir ↑ = pichenette, maintenir ↓ = roulettes rapides, maintenir ← ou → = feinte de râteau (à l'arrêt)
    "sDir_PR_0" to "geste_pichenette", "sDir_PR_1" to "geste_rateauxrapides", "sDir_PR_2" to "geste_feinterateau", "sDir_PR_3" to "geste_feinterateau",
    "sCoup_PR" to "geste_feintecorps", "sLong_PR_0" to "geste_tourdumonde", "sLong_PR_1" to "geste_stopgo",
    // Coup rapide selon sa direction : ↑ changement de direction, ↓ râteau arrière, ← ou → feinte de corps
    "sCoupDir_PR_0" to "geste_changementdirection", "sCoupDir_PR_1" to "geste_rateauarriere", "sCoupDir_PR_2" to "geste_feintecorps", "sCoupDir_PR_3" to "geste_feintecorps",
    "sCoup2_PR" to "geste_feinteavant",     // double coup rapide : feinte vers l'avant et crochet (↓ ↓)
    "sCoupL2_PR" to "geste_roulette3temps", // coup rapide avec L2 tenue : roulette en trois temps
    // 3.503 : L2 tenue et stick droit immobile = roulette feinte de crochet (L2 + ↑ puis ←/→) ; après un appui sur R2 (sprint) = arrêt et pivot en courant
    "sStable_PR" to "geste_roulettefeintecrochet", "sApresTir_PR" to "geste_pivot",
    // Rotations : quart de tour = passements, demi-tour = flip flap et flip flap inversé
    "sRot_PR_0" to "geste_passement", "sRot_PR_1" to "geste_passementinv", "sRot_PR_2" to "geste_elastico", "sRot_PR_3" to "geste_elasticoinv",
    // Rotations avec L2 tenue (jongles) : quart de tour = flip flap en l'air (et inversé), demi-tour = tour du monde, T. autour du monde
    "sRotL2_PR_0" to "geste_flipflapair", "sRotL2_PR_1" to "geste_flipflapairinv", "sRotL2_PR_2" to "geste_tourdumonde", "sRotL2_PR_3" to "geste_tautourmonde",
    // Coup rapide en diagonale : ↖ ↗ ↙ ↘
    "sCoupDir_PR_4" to "geste_roulette", "sCoupDir_PR_5" to "geste_arcenciel", "sCoupDir_PR_6" to "geste_roulettetalon", "sCoupDir_PR_7" to "geste_pivot"
)


/** Stick droit de 2K26 pour les packs Shooteur et Finisseur : la technique de chaque menu, dans l'ordre de TIRS_PAR_DECLENCHEUR (tir infiniment précis partout). */
/** Stick gauche de 2K26 par pack (3.488) : L2 tenue (poste / intensité défensive), R2 tenue (sprint), L2 + R2 ; « PR » = profil, le stick est ajouté. */
internal val GAUCHE_PAR_PACK_2K26: Map<String, List<Pair<String, String>>> = mapOf(
    "nbameneur" to listOf("sTient_PR_0" to "nba_repousser", "sTient_PR_1" to "nba_sprint", "sDeux_PR" to "nba_protectionrapide"),
    "nbashooteur" to listOf("sTient_PR_0" to "nba_entrerposte", "sTient_PR_1" to "nba_sprint", "sDeux_PR" to "nba_petitspas"),
    "nbafinisseur" to listOf("sTient_PR_0" to "nba_lutteposte", "sTient_PR_1" to "nba_sprint", "sDeux_PR" to "nba_eurostepdir"),
    "nbashooteurfeinte" to listOf("sTient_PR_0" to "nba_repousser", "sTient_PR_1" to "nba_sprint", "sDeux_PR" to "nba_petitspas")
)

internal val TIRS_PAR_DECLENCHEUR_PACK: Map<String, List<String>> = mapOf(
    // Meneur (3.488) : les dribbles du stick droit (directions, double coup, rotations), le reste comme la liste de base
    "nbameneur" to listOf("tir_poste", "tir_suspension", "tir_dunk", "tir_planche", "tir_berceau", "tir_layup", "tir_lancerfranc", "tir_flotteur", "tir_crochet",
        "nba_hesitation", "nba_stepback", "nba_crossover", "nba_inandout", "tir_rapide", "tir_lob", "nba_combopenetration",
        "tir_ultraprecis", "tir_ultraprecis", "tir_ultraprecis", "tir_ultraprecis", "nba_combobreakdown", "tir_ultraprecis", "tir_ultraprecis", "tir_ultraprecis",
        "tir_ultraprecis", "nba_renverse", "nba_semirenverse", "tir_arcencielplus", "tir_arcenciel"),
    // L2 tenue, L2 lâchée, R2 tenue, R2 lâchée, L2 + R2, stick gauche poussé, stick gauche relâché, stick droit à fond, deux sticks
    // puis stick droit vers le haut, le bas, la gauche, la droite, coup rapide, L2 tenue longtemps, R2 tenue longtemps,
    // coup rapide vers le haut, le bas, la gauche, la droite, double coup rapide, puis en diagonale ↖ ↗ ↙ ↘ (3.465),
    // puis quart de tour horaire, antihoraire, demi-tour horaire, antihoraire (3.466)
    // 3.572 : Shooteur complet : R2 tenue = Finisseur (dunk), double coup et rotations = Meneur ; voir Complet572.kt
    "nbashooteur" to listOf("tir_fadeposte", "tir_suspension", "tir_dunk", "tir_suspension", "tir_stepback", "tir_coindecoupe", "tir_suspension", "tir_logo",
        "tir_fadeaway", "tir_hopshot", "tir_suspension", "tir_stepback", "tir_fadeaway", "tir_rapide", "tir_lob", "tir_dunkelabore",
        "tir_ultraprecis", "tir_ultraprecis", "tir_ultraprecis", "tir_ultraprecis", "nba_combobreakdown", "tir_ultraprecis", "tir_ultraprecis", "tir_ultraprecis",
        "tir_ultraprecis", "nba_renverse", "nba_semirenverse", "tir_arcencielplus", "tir_arcenciel"),
    // Shooteur + feintes : feinte de tir quand L2 est tenue, jab step et hésitation sur les gestes du stick, double feinte au double coup rapide
    "nbashooteurfeinte" to listOf("tir_pumpfake", "tir_suspension", "tir_pullup", "tir_suspension", "tir_stepback", "tir_jabstep", "tir_apresspasse", "tir_logo",
        "tir_hesitation", "tir_hopshot", "tir_suspension", "tir_jabstep", "tir_stepthrough", "tir_pumpfake", "tir_lob", "nba_hesitationdeg",
        "tir_ultraprecis", "tir_ultraprecis", "tir_ultraprecis", "tir_ultraprecis", "tir_doublefeinte", "tir_ultraprecis", "tir_ultraprecis", "tir_ultraprecis",
        "tir_ultraprecis", "nba_tmhesitation", "nba_tmjablateral", "tir_arcencielplus", "tir_arcenciel"),
    "nbafinisseur" to listOf("tir_crochet", "tir_layup", "tir_dunk", "tir_scoop", "tir_alleyoop", "tir_eurostep", "tir_claquette", "tir_dunkcontact",
        "tir_spin", "tir_dunk", "tir_layup", "tir_eurostep", "tir_reverse", "tir_hopstep", "tir_lob", "tir_dunkelabore",
        "tir_ultraprecis", "tir_ultraprecis", "tir_ultraprecis", "tir_ultraprecis", "tir_layuparc", "tir_ultraprecis", "tir_ultraprecis", "tir_ultraprecis",
        "tir_ultraprecis", "nba_dropstep", "nba_retourner", "tir_spin", "tir_flotteurarc")
)
