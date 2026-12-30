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

// Modes combinables : courbes, raideur, forme, neutre.

internal fun MainActivity.baseMap(pr: Int): MutableMap<String, String> =
    (getSharedPreferences("etat", Context.MODE_PRIVATE).getString("base_$pr", "") ?: "").split(";")
        .filter { it.contains("=") }.associate { it.substringBefore("=") to it.substringAfter("=") }.toMutableMap()

internal fun MainActivity.modesActifs(pr: Int): List<String> {
    val l = mutableListOf<String>()
    for (side in 0..1) sensIndex(pr, side)?.let { i ->
        SENSIBILITES.getOrNull(i)?.let { l.add("🎯 Sensibilité ${if (side == 0) "gauche" else "droite"} : ${it.first}") }
    }
    for (side in 0..1) anneauFin(pr, side)?.let { l.add("⭕ Anneau ${if (side == 0) "gauche" else "droit"} : 100 % à $it %") }
    for (side in 0..1) courseFin(pr, side)?.let { l.add("⚡ Course ${if (side == 0) "L2" else "R2"} : 100 % ${if (it == CurvePoints.ULTRA_LONGUE) "au fond (ultra longue)" else "à $it %"}") }
    for ((kind, nom) in listOf("stick" to "sticks", "trig" to "gâchettes")) {
        val c = NEUTRE_CATS.filter { neutre(pr, kind, it) }
        val cis = (0..1).map { courbeIntensite(pr, kind, it) }
        if (cis.any { it != 0 }) l.add("🎚️ Courbe réglée à la main sur les $nom : gauche ${cis[0]}, droite ${cis[1]}")
        if (c.isNotEmpty()) l.add("⏸ Neutralisé sur les $nom : ${c.joinToString { when (it) { "zones" -> "zones"; "courbe" -> "courbe"; else -> "anti-dérive" } }}")
    }
    for ((kind, nom) in listOf("stick" to "sticks", "trig" to "gâchettes")) {
        val a = zonePlus(pr, kind, 0); val b = zonePlus(pr, kind, 1)
        if (a > 0 || b > 0) l.add("➕ Zones $nom : intérieure +$a %, extérieure +$b %")
    }
    if (l.isEmpty() && baseMap(pr).isNotEmpty()) l.add("Anciens réglages à remettre")
    return l
}

internal fun MainActivity.oublierModes(pr: Int) {
    val ed = getSharedPreferences("etat", Context.MODE_PRIVATE).edit()
    for (n in listOf("boost_", "boostSticks_", "boostCible_", "boostSel_", "ultra_", "game_", "auto_")) ed.remove("$n$pr")
    for (kind in listOf("stick", "trig")) for (z in 0..1) ed.remove("zonePlus_${pr}_${kind}_$z")
    for (kind in listOf("stick", "trig")) { for (c in NEUTRE_CATS) { ed.remove("neutre_${pr}_${kind}_$c"); for (sd in 0..1) ed.remove("neutre_${pr}_${kind}_${c}_$sd") }; for (sd in 0..1) { ed.remove("tresRaide_${pr}_${kind}_$sd"); ed.remove("ultraRaide_${pr}_${kind}_$sd") }; ed.remove("courbeInt_${pr}_$kind"); for (sd in 0..1) ed.remove("courbeInt_${pr}_${kind}_$sd") }
    for (side in 0..1) for (n in listOf("hauts_", "hauteur_", "hautCurve_", "sens_", "course_", "assist_", "anneau_")) ed.remove("$n${pr}_$side")
    ed.apply()
}

/** Vrai si tous les réglages nécessaires sont connus ; sinon lance une lecture. */
internal fun MainActivity.layersReady(avertir: Boolean = true): Boolean {
    if (!scuf.ready) { if (avertir) toast("Connecte d'abord la manette"); return false }
    val pr = scufProfile
    val base = baseMap(pr)
    val missing = LAYER_CODES.any { c -> (0..1).any { side -> val k = cfgKey(c, pr, side); k !in base && cfg[k] == null } }
    if (missing) { if (avertir) toast("Réglages pas encore lus : patiente un instant"); readConfig(pr) }
    return !missing
}

/** Intensité de la courbe réglée à la main (−100 doux … +100 vif), 0 = aucune. */
/** Intensité propre à un côté (gauche 0 / droit 1) ; à défaut, l'ancienne valeur commune aux deux côtés. */
internal fun MainActivity.courbeIntensite(pr: Int, kind: String, side: Int): Int {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    return prefs.getInt("courbeInt_${pr}_${kind}_$side", prefs.getInt("courbeInt_${pr}_$kind", 0))
}

/** Adaptation automatique : active par défaut, l'interrupteur la coupe. */
internal fun MainActivity.adaptationAuto(pr: Int, kind: String) =
    getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("adapt_${pr}_$kind", true)

/** Niveau de raideur de la courbe d'un côté : 0 aucun, 1 raide, 2 très raide / ultra raide. */
internal fun MainActivity.niveauRaide(pr: Int, kind: String, side: Int): Int = when {
    ultraRaide(pr, kind, side) -> 2
    tresRaide(pr, kind, side) -> 1
    courbeIntensite(pr, kind, side) >= 9000 -> 2
    courbeIntensite(pr, kind, side) >= 1000 -> 1
    else -> 0
}

/** Préréglage de stick choisi, mémorisé pour qu'il s'applique automatiquement. */
internal fun MainActivity.saveStickPreset(side: Int, pts: List<Pair<Int, Int>>?) {
    val pr = scufProfile
    val ed = getSharedPreferences("etat", Context.MODE_PRIVATE).edit()
    if (pts == null) ed.remove("stickPre_${pr}_$side") else ed.putString("stickPre_${pr}_$side", ptsToStr(pts))
    ed.apply()
}

internal fun MainActivity.stickPreset(pr: Int, side: Int): List<Pair<Int, Int>>? =
    getSharedPreferences("etat", Context.MODE_PRIVATE).getString("stickPre_${pr}_$side", null)?.let { strToPts(it) }

/** Préréglage de gâchette choisi, mémorisé pour qu'il s'applique automatiquement. */
internal fun MainActivity.saveTrigPreset(side: Int, pts: List<Pair<Int, Int>>?) {
    val pr = scufProfile
    val ed = getSharedPreferences("etat", Context.MODE_PRIVATE).edit()
    if (pts == null) ed.remove("trigPre_${pr}_$side") else ed.putString("trigPre_${pr}_$side", ptsToStr(pts))
    ed.apply()
}

internal fun MainActivity.trigPreset(pr: Int, side: Int): List<Pair<Int, Int>>? =
    getSharedPreferences("etat", Context.MODE_PRIVATE).getString("trigPre_${pr}_$side", null)?.let { strToPts(it) }

/** Type de courbe imposé par la course de la gâchette, si l'adaptation automatique est active : 2 ultra raide, 1 très raide, 0 réglable ; null si pas de règle. */
internal fun MainActivity.raideurHauteur(pr: Int, kind: String, side: Int): Int? {
    if (!adaptationAuto(pr, kind)) return null
    // Gâchettes : la course choisie décide du type (course courte = réponse vive)
    if (kind == "trig") return when (courseFin(pr, side)) {
        1, 2 -> 2
        5, 10 -> 1
        null -> null
        else -> 0
    }
    return null
}

internal fun MainActivity.tresRaide(pr: Int, kind: String, side: Int): Boolean =
    raideurHauteur(pr, kind, side)?.let { it == 1 }
        ?: getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("tresRaide_${pr}_${kind}_$side", false)

internal fun MainActivity.ultraRaide(pr: Int, kind: String, side: Int): Boolean =
    raideurHauteur(pr, kind, side)?.let { it == 2 }
        ?: getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("ultraRaide_${pr}_${kind}_$side", false)

internal fun MainActivity.courbePerso(pr: Int, kind: String, side: Int): List<Pair<Int, Int>>? =
    if (ultraRaide(pr, kind, side)) ULTRA_RAIDE else if (tresRaide(pr, kind, side)) TRES_RAIDE else courbeDepuis(courbeIntensite(pr, kind, side))

/** Courbe pour une intensité [t] (−1000 doux … +1000 départ raide), null si 0. */
internal fun MainActivity.courbeDepuis(t: Int): List<Pair<Int, Int>>? = CurvePoints.intensite(t)

/** Courbe obtenue en combinant les modes actifs d'un côté ; null si rien n'agit. */
internal fun MainActivity.courbeModes(pr: Int, code: Int, side: Int): List<Pair<Int, Int>>? {
    val stick = code == 0x63
    // La courbe réglée à la main passe en premier : sa grille de points (rapprochés au départ) est conservée
    val couches = if (!stick) listOfNotNull(courbePerso(pr, "trig", side), trigPreset(pr, side),
        courseFin(pr, side)?.let { when (it) {
            CurvePoints.LONGUE -> CurvePoints.longue()
            CurvePoints.ULTRA_LONGUE -> CurvePoints.ultraLongue()
            else -> CurvePoints.travel(it)
        } })
    else listOfNotNull(courbePerso(pr, "stick", side), stickPreset(pr, side), anneauFin(pr, side)?.let { CurvePoints.anneau(it) },
        sensIndex(pr, side)?.let { SENSIBILITES.getOrNull(it)?.second })
    val finale = couches.reduceOrNull { a, b -> CurvePoints.compose(a, b) } ?: return null
    // Plusieurs couches : les points sont replacés sur la courbe exacte qu'elles forment ensemble (segments droits, rien n'est lissé ni déplacé en dehors de ça)
    val r = if (couches.size < 2) finale else CurvePoints.adapter(CurvePoints.courbeContinue(couches, false), finale)
    return avecAnneau(pr, stick, side, vitesseChoisie(pr, stick, side, if (stick) anglesDuStick(pr, side, r) else anglesDeGachette(pr, side, r)))   // 8.2, 8.5, 8.8, 9.3
}

/** Recalcule et écrit les réglages du profil courant selon les modes actifs. */
internal fun MainActivity.applyLayers() {
    if (!scuf.ready && UneEcriture.capture == null) { noterAttente(Attente.COUCHES); return }   // 13.2
    if (EnLigne.actif && UneEcriture.capture == null) { refaireEnLigne(); return }   // 13.5
    val pr = scufProfile
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val base = baseMap(pr)
    for (side in 0..1) {
        // Forme du stick : la plus ouverte entre celle du jeu actif et celles des couches allumées (0 cercle, 1 carré arrondi, 2 carré)
        val formeJeu = formeFinale(pr, side)
        for (code in LAYER_CODES) {
            // 3.509 : le stick droit vient d'être écrit en direct (coup anticipé) : sa demande normale le remettra à jour
            if (side == 1 && code in STICK_CODES && stickDroitDirect != null) continue
            val key = cfgKey(code, pr, side)
            val kind = if (code == 0x63 || code == 0x11 || code == 0x13) "stick" else "trig"
            val nZones = neutreS(pr, kind, "zones", side); val nAnti = neutreS(pr, kind, "anti", side)
            val curveCouches = if (code == 0x63 || code == 0x65)
                (if (neutreS(pr, kind, "courbe", side)) (courbePerso(pr, kind, side) ?: (0..10).map { it * 10 to it * 10 })
                 else courbeModes(pr, code, side)) else null
            // « Neutraliser les options du jeu » : la zone morte du jeu est annulée en dernier sur la courbe des sticks, après le pack et tous leurs états
            // F1, frein (L2) : plafond du pack « Sans ABS ni antipatinage » et linéarité du jeu annulée, posés en dernier (voir AntiBlocage.kt)
            val curve = when (code) { 0x63 -> compenseZoneJeu(pr, side, curveCouches); 0x65 -> freinDeF1(pr, side, curveCouches); else -> curveCouches }
            val adapt = adaptationAuto(pr, kind) && niveauRaide(pr, kind, side) > 0
            val touched = curve != null || adapt || ((code == 0x11 || code == 0x15) && nZones) || (code == 0x13 && nAnti) ||
                (code == 0x11 && zonePlusActive(pr, "stick")) ||
                (code == 0x13 && formeJeu != null) ||
                (code == 0x15 && (gachetteLongue(pr, side) || courseFin(pr, side) == 2 || zonePlusActive(pr, "trig")))
            if (!touched) {
                base.remove(key)?.let { restoreEntry("$key=$it") }
                continue
            }
            val original = base.getOrPut(key) { ScufProtocol.hex(cfg[key]!!).replace(" ", "") }
            if (curve != null) { sendCurve(code, side, curve); continue }
            val bytes = ByteArray(original.length / 2) { i -> original.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
            if (bytes.size < 4) continue
            val data = bytes.copyOfRange(3, bytes.size)
            val calcule = plusZones(pr, code, when (code) {
                0x11 -> data.copyOf()
                0x15 -> data.copyOf().also { d ->
                    // Gâchette longue : zone morte de départ au plus bas que la manette accepte
                    if ((gachetteLongue(pr, side) || courseFin(pr, side) == 2) && d.size >= 4) d[1] = 1
                }
                else -> data.also { d ->
                    if (formeJeu != null) d[0] = formeJeu.toByte()
                }
            })
            // Neutralisation par catégorie (interrupteurs « Réglages actifs ») : appliquée en dernier
            val fin = calcule.copyOf()
            if (nZones && (code == 0x11 || code == 0x15)) for (i in 0 until minOf(4, fin.size)) fin[i] = 0
            if (nAnti && code == 0x13 && fin.size >= 4) fin[3] = 0
            // Adaptation automatique : une courbe raide demande une zone intérieure minimale et l'anti-dérive
            if (adapt) {
                val niveau = niveauRaide(pr, kind, side)
                if (!nZones && (code == 0x11 || code == 0x15) && fin.size >= 4) {
                    val mini = if (code == 0x11) (if (niveau == 2) 15 else 8) else (if (niveau == 2) 4 else 2)
                    val actuel = (fin[0].toInt() and 0xFF) * 256 + (fin[1].toInt() and 0xFF)
                    if (actuel < mini) { fin[0] = 0; fin[1] = mini.toByte() }
                }
                if (!nAnti && code == 0x13 && fin.size >= 5) { fin[3] = 1; if (fin[4].toInt() == 0) fin[4] = 1 }
            }
            sendBlock(code, side, fin)
        }
    }
    // Le taux d'interrogation n'est plus forcé : un ancien taux sauvegardé éventuel est remis
    base.remove("poll")?.let { restoreEntry("poll=$it") }
    if (UneEcriture.capture == null) scuf.send(ScufProtocol.read(ScufProtocol.READ_POLLING))
    val ed = prefs.edit()
    if (base.isEmpty()) ed.remove("base_$pr")
    else ed.putString("base_$pr", base.entries.joinToString(";") { "${it.key}=${it.value}" })
    ed.apply()
    main.postDelayed({ rebuildKeepScroll() }, 1500)
    startVerify()
}

/** Vrai si la catégorie [cat] (zones, courbe, anti) des sticks ou gâchettes ([kind] : stick, trig) est neutralisée. */
internal fun MainActivity.neutre(pr: Int, kind: String, cat: String) = neutreS(pr, kind, cat, 0) || neutreS(pr, kind, cat, 1)

/** Même chose pour un seul côté (0 gauche, 1 droit) ; à défaut, l'ancien réglage commun aux deux côtés. */
internal fun MainActivity.neutreS(pr: Int, kind: String, cat: String, side: Int): Boolean {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    return prefs.getBoolean("neutre_${pr}_${kind}_${cat}_$side", prefs.getBoolean("neutre_${pr}_${kind}_$cat", false))
}

internal fun MainActivity.curve(p: Double) = (0..10).map { i ->
    val x = i / 10.0
    i * 10 to if (i == 0) 0 else ((1.0 - Math.pow(1.0 - x, p)) * 100).toInt().coerceIn(0, 100)
}

/** Courbe « précise » : réponse plus douce au centre (visée fine). */
internal fun MainActivity.precise(p: Double) = (0..10).map { i ->
    val x = i / 10.0
    i * 10 to if (i == 0) 0 else (Math.pow(x, p) * 100).toInt().coerceIn(0, 100)
}

internal fun MainActivity.gachetteLongue(pr: Int, side: Int) =
    courseFin(pr, side).let { it == CurvePoints.LONGUE || it == CurvePoints.ULTRA_LONGUE }

internal fun MainActivity.sensIndex(pr: Int, side: Int) =
    getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("sens_${pr}_$side", -1).takeIf { it >= 0 }

internal fun MainActivity.courseFin(pr: Int, side: Int) =
    getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("course_${pr}_$side", -1).takeIf { it >= 0 }

internal fun MainActivity.anneauFin(pr: Int, side: Int) =
    getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("anneau_${pr}_$side", -1).takeIf { it >= 0 }
