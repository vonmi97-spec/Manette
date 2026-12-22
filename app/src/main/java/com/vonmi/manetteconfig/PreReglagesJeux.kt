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

// Préréglages de jeux : création, renommage, activation sur tous les profils.

internal fun MainActivity.savedPresets(stick: Boolean): MutableList<Pair<String, List<Pair<Int, Int>>>> {
    val raw = getSharedPreferences("scuf", Context.MODE_PRIVATE).getString(if (stick) "presets_s" else "presets_t", "")!!
    return raw.split(";").mapNotNull { e ->
        val parts = e.split("|")
        if (parts.size != 2) return@mapNotNull null
        val values = parts[1].split(",")
        val pts = values.mapIndexedNotNull { i, v ->
            val xy = v.split(":")
            if (xy.size == 2) xy[0].toIntOrNull()?.let { x -> xy[1].toIntOrNull()?.let { y -> x to y } }
            else v.toIntOrNull()?.let { y -> i * 10 to y }
        }
        if (values.size == 11 && pts.size == 11) parts[0] to pts else null
    }.toMutableList()
}

internal fun MainActivity.storePresets(stick: Boolean, list: List<Pair<String, List<Pair<Int, Int>>>>) {
    getSharedPreferences("scuf", Context.MODE_PRIVATE).edit().putString(if (stick) "presets_s" else "presets_t",
        list.joinToString(";") { "${it.first.replace(";", " ").replace("|", " ")}|${ptsToStr(it.second)}" }).apply()
}

/** Demande confirmation puis efface un préréglage enregistré (la manette n'est pas modifiée). */
internal fun MainActivity.supprimerPreset(stick: Boolean, nom: String) {
    dialogue().setTitle("Supprimer « $nom » ?")
        .setMessage("Le préréglage est effacé du téléphone. La manette garde sa courbe actuelle.")
        .setPositiveButton("Supprimer") { _, _ ->
            val list = savedPresets(stick)
            val index = list.indexOfFirst { it.first == nom }
            if (index < 0) return@setPositiveButton
            list.removeAt(index); storePresets(stick, list)
            // La liste est commune aux deux côtés : on décale la sélection de chacun
            val perso = if (stick) COURBES.size else TRIG_ALL.size
            for (side in 0..1) {
                val key = (if (stick) "s" else "t") + side
                val choisi = (presetSel[key] ?: continue) - perso - 1
                if (choisi == index) presetSel[key] = perso
                else if (choisi > index) presetSel[key] = perso + choisi
            }
            toast("« $nom » supprimé"); rebuildKeepScroll()
        }.setNegativeButton("Annuler", null).show()
}

/** Enregistre le préréglage de courbe de chaque réglage de gâchette (liste de entreesPresetsGachettes), sans rien activer ; un préréglage du même nom est remplacé. */
internal fun MainActivity.refairePreReglagesGachettes(): Int {
    val liste = savedPresets(false)
    val entrees = entreesPresetsGachettes()
    for (e in entrees) {
        liste.removeAll { it.first == e.nom }
        liste.add(e.nom to (e.formes?.let { pointsPlaces(it, hauteurPour(e.action.objectif)) } ?: pointsGachette(e.jeuId, e.side, e.action)))
    }
    storePresets(false, liste)
    return entrees.size
}

/** Enregistre le préréglage de courbe de chaque réglage de stick d'un jeu et de chaque cran hors jeu, sous le nom que la carte « Action de chaque stick » leur donne. */
internal fun MainActivity.refairePreReglagesSticks(): Int {
    val liste = savedPresets(true)
    var n = 0
    fun ajouter(nom: String, pts: List<Pair<Int, Int>>) { liste.removeAll { it.first == nom }; liste.add(nom to pts); n++ }
    for (r in REGLAGES_STICKS) {
        val g = JEUX_REGLAGE.firstOrNull { it.id == r.jeu } ?: continue
        ajouter("${g.nom} — ${r.nom} · ${if (r.side == 0) "Gauche" else "Droit"}", r.formes?.let { pointsPlaces(it, hauteurPour(r.base) + r.ajuste) } ?: pointsStick(g.id, r.side, r.base, r.ajuste))
    }
    for (side in 0..1) for (a in ACTIONS_STICK) ajouter("${a.nom} · ${if (side == 0) "Gauche" else "Droit"}", pointsStick(null, side, a.id))
    // L'entrée « préréglage du jeu » de chaque stick, au nom qu'elle a dans l'action
    for (g in JEUX_REGLAGE) {
        val objectifs = OBJECTIFS_JEU[g.id] ?: continue
        for (side in 0..1) ajouter(nomPresetJeu(g, side, true), pointsStick(g.id, side, if (side == 0) objectifs.first else objectifs.second))
    }
    storePresets(true, liste)
    return n
}

/** Une fois par version : crée les préréglages de toutes les gâchettes et de tous les sticks pour qu'ils soient déjà dans la liste, sans attendre qu'on choisisse chaque réglage. */
internal fun MainActivity.creerPreReglagesGachettesUneFois() {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (prefs.getInt("presetsGachettesVersion", 0) >= 352) return
    renommerAnciensPreReglagesJeux()
    refairePreReglagesGachettes()
    refairePreReglagesSticks()
    prefs.edit().putInt("presetsGachettesVersion", 352).apply()
}

/** Les préréglages de base d'un jeu s'appelaient « EA FC 24 · L2 » : ils prennent le nom de leur entrée dans l'action, à la même place de la liste, et les choix en cours suivent. */
internal fun MainActivity.renommerAnciensPreReglagesJeux() {
    val etat = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val ed = etat.edit()
    for (stick in listOf(true, false)) {
        val liste = savedPresets(stick); var change = false
        for (g in JEUX_REGLAGE) if (OBJECTIFS_JEU.containsKey(g.id)) for (side in 0..1) {
            val ancien = "${g.nom} · ${if (stick) (if (side == 0) "Gauche" else "Droit") else (if (side == 0) "L2" else "R2")}"
            val nouveau = nomPresetJeu(g, side, stick)
            if (ancien == nouveau) continue
            liste.removeAll { it.first == nouveau }
            val i = liste.indexOfFirst { it.first == ancien }
            if (i >= 0) { liste[i] = nouveau to liste[i].second; change = true }
            for ((k, v) in etat.all) if (k.startsWith("presetNom_") && v == ancien) ed.putString(k, nouveau)
            if (etat.contains("presetForme_$ancien")) ed.putInt("presetForme_$nouveau", etat.getInt("presetForme_$ancien", 0)).remove("presetForme_$ancien")
        }
        if (change) storePresets(stick, liste)
    }
    ed.apply()
}

/** Recalcule, pour tous les jeux, la combinaison de chaque côté avec toutes les courbes et l'enregistre en préréglage nommé (sans l'activer). */
internal fun MainActivity.refairePreReglagesJeux(): Int {
    val n = refairePreReglagesGachettes() + refairePreReglagesSticks()
    ajouterMelanges()
    return n
}

/** Les réglages de ce profil sont-ils tous lus ? (sans relancer de lecture) */
internal fun MainActivity.profilLu(pr: Int): Boolean {
    val base = baseMap(pr)
    return LAYER_CODES.all { c -> (0..1).all { side -> val k = cfgKey(c, pr, side); k in base || cfg[k] != null } }
}

/**
 * 3.600 : active un jeu sur le profil 1 seulement (les profils 2 et 3 sont réservés au cache : un jeu qui y restait est retiré), ou le retire partout.
 * Chaque profil est lu, écrit en une fois et relu, puis on passe au suivant.
 */
internal fun MainActivity.jeuSurTousProfils(g: JeuReglage, on: Boolean) {
    if (jeuTousEnCours) { toast("Un jeu est déjà en train de se régler"); rebuildKeepScroll(); return }
    if (!layersReady()) { rebuildKeepScroll(); return }
    jeuTousEnCours = true
    if (on) marquerReglesAJour(g.id)   // 3.618
    // 3.447 : à la sélection, chaque profil reprend le pack de son profil (PACKS_PAR_PROFIL) ; un pack choisi à la main avant est oublié pour ce jeu
    if (on) oublierChoixPacks(g)
    val depart = scufProfile
    val ordre = profilsATraiter(on, (0..2).filter { p -> if (on) JEUX_REGLAGE.any { jeuReglageActif(it, p) } else jeuReglageActif(g, p) }.toSet())
    fun fin(message: String) {
        scufProfile = scufActive ?: depart   // 3.445 : l'appli reste sur le profil actif de la manette
        jeuTousEnCours = false
        if (scuf.ready) readConfig(scufProfile)
        saveState(); refreshHeader(); toast(message); rebuildKeepScroll()
        rafraichirNotifProfil()
    }
    // Attend la fin des écritures du profil en cours : plus d'étape planifiée (zones, contrôle, pack), plus rien à envoyer et tout relu, deux fois de suite
    fun attendre(debut: Long, minimum: Long, maximum: Long, calmes: Int = 0, suite: () -> Unit) {
        main.postDelayed({
            val ecoule = System.currentTimeMillis() - debut
            val calme = if (ecoule >= minimum && manetteFinie()) calmes + 1 else 0
            if (!scuf.ready) fin("Connexion perdue : arrêt du réglage du jeu")
            else if (calme >= 2 || ecoule >= maximum) suite()
            else attendre(debut, minimum, maximum, calme, suite)
        }, 200)
    }
    fun etape(i: Int) {
        if (!scuf.ready) { fin("Connexion perdue : arrêt du réglage du jeu"); return }
        if (i >= ordre.size) {
            fin(if (on) "✔ ${g.nom} activé sur le profil 1" else "${g.nom} retiré : tes réglages d'avant sont revenus")
            // 3.600 : tous les jeux se jouent sur le profil 1 ; les profils 2 et 3 servent de cache
            if (on && scufActive != 0) main.postDelayed({ if (scuf.ready && !jeuTousEnCours) { scufProfile = 0; readConfig(0); refreshHeader(); rebuildKeepScroll(); activerProfilManette(0); planifierPrechauffe(1500L) } }, 800L)
            return
        }
        val p = ordre[i]
        scufProfile = p
        fun lancer() {
            if (!on && !jeuReglageActif(g, p)) { etape(i + 1); return }
            if (on && p == 0) toast("${g.nom}…")
            val ici = on && p == 0   // 3.600 : le jeu ne va que sur le profil 1
            // 3.446 : les autres jeux actifs sur ce profil sont d'abord retirés (leurs réglages d'avant reviennent), un par un
            val autres = if (on) JEUX_REGLAGE.filter { (it.id != g.id || !ici) && jeuReglageActif(it, p) } else emptyList()
            if (uneEcriturePossible()) {
                val debut = System.currentTimeMillis()
                enUneFois(if (ici) g.nom else "retour aux réglages d'avant", {
                    autres.forEach { jeuReglageRetirer(it) }
                    if (ici) jeuReglageActiver(g) else if (!on) jeuReglageRetirer(g)
                }) { blocs -> if (ici) { if (jeuReglageActif(g, p)) jeuReglageDeuxTemps(g, packChoisi(g)) else jeuReglageActiver(g) } else { envoyerBlocs(p, blocs, false); readConfig(p) } }
                attendre(debut, 300L, 40000L) { etape(i + 1) }
                return
            }
            fun suite(k: Int) {
                if (k < autres.size) { jeuReglageRetirer(autres[k]); quandManetteFinie(600L, 4600L) { suite(k + 1) }; return }
                val debut = System.currentTimeMillis()
                if (ici) jeuReglageActiver(g) else if (!on) jeuReglageRetirer(g)
                attendre(debut, if (on) 1500L else 800L, if (on) 40000L else 20000L) { etape(i + 1) }
            }
            suite(0)
        }
        // 3.603 : la manette finit d'abord de répondre à ce qui précède (jeu coupé puis remis aussitôt : une vieille réponse passait pour la nouvelle)
        if (profilLu(p)) { quandManetteFinie(0L, 4000L) { if (scuf.ready) lancer() else fin("Connexion perdue : arrêt du réglage du jeu") }; return }
        readConfig(p)
        val debutLecture = System.currentTimeMillis()
        fun attendreLecture() {
            main.postDelayed({
                if (!scuf.ready) fin("Connexion perdue : arrêt du réglage du jeu")
                else if (profilLu(p)) quandManetteFinie(0L, 4000L) { if (scuf.ready) lancer() else fin("Connexion perdue : arrêt du réglage du jeu") }
                else if (System.currentTimeMillis() - debutLecture > 12000L) fin("Profil ${p + 1} : lecture trop longue, arrêt après $i profil(s)")
                else attendreLecture()
            }, 400)
        }
        attendreLecture()
    }
    etape(0)
}

internal fun MainActivity.jeuReglageActif(g: JeuReglage, pr: Int) = getSharedPreferences("etat", Context.MODE_PRIVATE).contains("${g.id}Avant_$pr")

internal fun MainActivity.jeuReglageActiver(g: JeuReglage) {
    if (!layersReady()) return
    val pr = scufProfile
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (!prefs.contains("${g.id}Avant_$pr")) {
        // On garde l'état d'avant pour pouvoir tout remettre en coupant l'interrupteur
        val avant = org.json.JSONArray()
        for (i in 0..3) {
            val kind = if (i < 2) "stick" else "trig"; val sd = i % 2; val code = if (i < 2) 0x11 else 0x15
            avant.put(JSONObject().put("courbe", courbeIntensite(pr, kind, sd)).put("zone", zone16(code, sd, 0))
                .put("tres", tresRaide(pr, kind, sd)).put("ultra", ultraRaide(pr, kind, sd))
                .put("pre", prefs.getInt(if (i < 2) "sens_${pr}_$sd" else "course_${pr}_$sd", -1)))
        }
        prefs.edit().putString("${g.id}Avant_$pr", avant.toString()).apply()
    }
    // Réglage de base ajusté au pack choisi pour ce jeu ; les menus « Quand je… passe à » des sticks se remplissent tout de suite (sans lecture de la manette)
    // et le pack, le capuchon de chaque stick et leurs changements automatiques s'appliquent une fois les réglages de base écrits
    jeuReglageAvecPack(g, packChoisi(g))
    try { noterJeuRecent(g.id) } catch (_: Throwable) { }
    majWidget()
}

internal fun MainActivity.jeuReglageInterne(g: JeuReglage) {
    val pr = scufProfile
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val ed = prefs.edit()
    for (i in 0..3) {
        val kind = if (i < 2) "stick" else "trig"; val sd = i % 2
        ed.putInt("courbeInt_${pr}_${kind}_$sd", versTCourbe(g.courbes[i]))
        ed.putBoolean("tresRaide_${pr}_${kind}_$sd", false).putBoolean("ultraRaide_${pr}_${kind}_$sd", false)
        ed.putBoolean("neutre_${pr}_${kind}_courbe_$sd", false).putBoolean("neutre_${pr}_${kind}_zones_$sd", false)
        ed.putBoolean("neutre_${pr}_${kind}_anti_$sd", false)
        // Préréglage de courbe choisi pour ce jeu : sensibilité des sticks, course des gâchettes
        val pre = if (i < 2) g.sens[sd] else g.course[sd]
        if (pre >= 0) { if (i < 2) ed.putInt("sens_${pr}_$sd", pre) else ed.putInt("course_${pr}_$sd", COURSES[pre].second) }
        // Gâchette : l'éditeur avancé suit la course du jeu (100 % atteint à ce pourcentage, début à 0 %)
        if (i >= 2 && pre >= 0) { trigMode[sd] = 0; trigStart[sd] = 0; trigEnd[sd] = COURSES[pre].second; saveTrigPreset(sd, null) }
    }
    ed.apply()
    combinerPourJeu(g, pr)
    saveState()
    applyLayers()
    // Les zones partent quand les courbes et blocs d'avant sont écrits et relus (au plus tard 3,8 s après), puis le contrôle des zones quand elles sont relues aussi
    etapeEcriture(400L, 3800L) {
        for (i in 0..3) ecrireZone16(if (i < 2) 0x11 else 0x15, i % 2, 0, g.zones[i])
        for (sd in 0..1) { val f = (formeFinale(pr, sd) ?: 0).toByte(); writeAdv(0x13, sd) { it[0] = f; it[3] = 1; it[4] = 2 } }   // forme du jeu et des courbes, anti-dérive active, minuteur 2 s
        // L'interrupteur « Neutraliser les options du jeu » s'allume avec le jeu : on dit la zone annulée, ou qu'il n'a pas encore d'effet faute de zone
        val zones = listOf(zoneJeu(g.id, 0), zoneJeu(g.id, 1))
        val neutre = neutreJeuActif(g.id)
        val sansZone = neutreSansEffet(g.id, neutre, zones)
        val annulee = if (neutre && !sansZone) zones.filterIndexed { i, _ -> zoneJeuPossible(g.id, i) }.distinct().joinToString(" / ") else ""
        toast("${g.nom} : réglages appliqués" + if (sansZone) " ; règle la zone du jeu dans « Neutraliser les options du jeu »" else if (annulee.isNotEmpty()) " ; zone du jeu annulée ($annulee %)" else "")
        rebuildKeepScroll()
        etapeEcriture(400L, 3000L) { verifierZones((0..3).map { Triple(if (it < 2) 0x11 else 0x15, it % 2, g.zones[it]) }, null) }
    }
}

internal fun MainActivity.jeuReglageRetirer(g: JeuReglage) {
    if (!layersReady()) return
    val pr = scufProfile
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val avant = prefs.getString("${g.id}Avant_$pr", null)?.let { org.json.JSONArray(it) } ?: return
    val ed = prefs.edit()
    for (i in 0..3) {
        val o = avant.getJSONObject(i); val kind = if (i < 2) "stick" else "trig"; val sd = i % 2
        ed.putInt("courbeInt_${pr}_${kind}_$sd", o.getInt("courbe"))
        ed.putBoolean("tresRaide_${pr}_${kind}_$sd", o.getBoolean("tres")).putBoolean("ultraRaide_${pr}_${kind}_$sd", o.getBoolean("ultra"))
        val cle = if (i < 2) "sens_${pr}_$sd" else "course_${pr}_$sd"
        val pre = o.optInt("pre", -1)
        if (pre >= 0) ed.putInt(cle, pre) else ed.remove(cle)
    }
    for (sd in 0..1) ed.remove("formeStick_${pr}_$sd").remove("formeExplicite_${pr}_$sd").remove("actionGachette_${pr}_$sd").remove("valeurGachette_${pr}_$sd").remove("tient_${pr}_$sd").remove("relache_${pr}_$sd")
        .remove("gPousse_${pr}_0_$sd").remove("gRepos_${pr}_0_$sd").remove("gPousse_${pr}_1_$sd").remove("gRepos_${pr}_1_$sd")
        .remove("gFond_${pr}_0_$sd").remove("gFond_${pr}_1_$sd").remove("gDeuxSticks_${pr}_$sd").remove("gRetour_${pr}_$sd").sansReglesPlusGachette(pr, sd)
    if (prefs.getString("jeuGachettes_$pr", null) == g.id) ed.remove("jeuGachettes_$pr")
    for (sd in 0..1) if (prefs.getString("reglageGachette_${pr}_$sd", null)?.substringBefore(":") == g.id) ed.remove("reglageGachette_${pr}_$sd")
    for (sd in 0..1) if (prefs.getString("reglageStick_${pr}_$sd", null)?.substringBefore(":") == g.id) {
        ed.remove("reglageStick_${pr}_$sd").remove("actionStick_${pr}_$sd").remove("valeurStick_${pr}_$sd")
        for (src in 0..1) ed.remove("sTient_${pr}_${src}_$sd").remove("sRelache_${pr}_${src}_$sd")
        ed.remove("sPousse_${pr}_$sd").remove("sRepos_${pr}_$sd").remove("sDeux_${pr}_$sd").remove("sFond_${pr}_$sd").remove("sDeuxSticks_${pr}_$sd").remove("sRetour_${pr}_$sd").sansReglesPlusStick(pr, sd)
    }
    // Type de diagonale d'avant (zone axiale ou pentagone) remis tel qu'il était
    val profil = store.active
    for (sd in 0..1) {
        val cleDiag = "diagAvant_${pr}_$sd"
        if (prefs.contains(cleDiag)) {
            val v = prefs.getInt(cleDiag, 0)
            if (sd == 0) { profil.leftAxial = v == 1; profil.leftPenta = v == 2 } else { profil.rightAxial = v == 1; profil.rightPenta = v == 2 }
            ed.remove(cleDiag)
        }
    }
    store.save()
    ed.remove("${g.id}Avant_$pr").apply()
    majWidget()
    setStreams(modeFor(currentTab))
    applyLayers()
    etapeEcriture(400L, 3800L) {
        for (i in 0..3) ecrireZone16(if (i < 2) 0x11 else 0x15, i % 2, 0, avant.getJSONObject(i).getInt("zone"))
        toast("${g.nom} retiré : tes réglages d'avant sont revenus")
        rebuildKeepScroll()
    }
}
