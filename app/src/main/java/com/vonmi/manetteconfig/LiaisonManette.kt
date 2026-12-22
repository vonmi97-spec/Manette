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

// Lecture et écriture de la configuration dans la manette, vérification, connexion.

internal fun MainActivity.relire() { if (scuf.ready) readConfig(scufProfile) else { toast("Connexion à la manette…"); autoConnect() } }

// ----- Modes combinables : jeux, sensibilité, course, anneaux, zones -----
// Une seule sauvegarde des réglages d'origine (base_<profil>) ; la manette reçoit toujours
// le résultat recalculé à partir de cette base et de tous les modes actifs.

/**
 * Vrai quand rien n'attend plus d'être envoyé à la manette et que chaque bloc écrit ces 15 dernières secondes a été relu après son écriture
 * (la manette a répondu : l'écriture est faite, la mémoire de l'appli est à jour).
 */
internal fun MainActivity.fileFinie(): Boolean {
    if (!scuf.inactif()) return false
    val maintenant = System.currentTimeMillis()
    return envoiMs.none { (cle, t) -> maintenant - t < 15000L && (lectureMs[cle] ?: 0L) <= t }
}

/** Comme [fileFinie], et plus aucune étape d'écriture planifiée n'attend de commencer. */
internal fun MainActivity.manetteFinie(): Boolean = etapesEcriture == 0 && fileFinie()

/** Attend que [fini] soit vrai deux fois de suite (à 0,1 s d'écart), au plus tôt après [minMs], au plus tard après [maxMs] (l'ancien délai fixe), puis lance [action]. */
private fun MainActivity.attendreFin(minMs: Long, maxMs: Long, fini: () -> Boolean, action: () -> Unit) {
    val limite = System.currentTimeMillis() + maxMs
    var calmes = 0
    fun essai() {
        calmes = if (fini()) calmes + 1 else 0
        if (calmes >= 2 || System.currentTimeMillis() >= limite) action() else main.postDelayed({ essai() }, 100)
    }
    main.postDelayed({ essai() }, minOf(minMs, maxMs))
}

/** Lance [action] dès que la manette a tout fini (étapes planifiées comprises) : à la place d'une attente fixe, avec cette attente comme limite. */
internal fun MainActivity.quandManetteFinie(minMs: Long, maxMs: Long, action: () -> Unit) = attendreFin(minMs, maxMs, { manetteFinie() }, action)

/**
 * Étape qui écrit dans la manette, lancée dès que les écritures d'avant sont faites et relues. Tant qu'elle n'a pas commencé, [manetteFinie] reste faux,
 * pour que rien ne parte avant elle (par exemple le pack d'un jeu, ou le profil suivant).
 */
internal fun MainActivity.etapeEcriture(minMs: Long, maxMs: Long, apresLesAutres: Boolean = false, action: () -> Unit) {
    if (UneEcriture.capture != null) { action(); return }   // 3.600 : calcul sans envoi : pas d'attente
    etapesEcriture++
    // Une étape qui doit passer après toutes les autres (le pack d'un jeu) attend qu'il n'en reste qu'elle
    attendreFin(minMs, maxMs, { (!apresLesAutres || etapesEcriture <= 1) && fileFinie() }) {
        etapesEcriture = maxOf(0, etapesEcriture - 1)
        action()
    }
}

internal fun MainActivity.startVerify() {
    if (UneEcriture.capture != null) return   // 3.600 : l'écriture en une fois est relue à part
    main.removeCallbacks(verifyRun)
    verifLimite = System.currentTimeMillis() + 3000L
    main.postDelayed(verifyRun, 400)
}

/** La vérification part dès que toutes les écritures sont relues (plus de délai fixe de 3 s), et au plus tard à l'ancienne échéance. */
internal fun MainActivity.verifierQuandFini() {
    if (fileFinie() || System.currentTimeMillis() >= verifLimite) verifyNow() else main.postDelayed(verifyRun, 100)
}

internal fun MainActivity.verifyNow() {
    val silence = verifSilencieuse
    verifSilencieuse = false
    if (verifyExpect.isEmpty()) return
    val pr = scufProfile
    val noms = mapOf(0x63 to "courbe stick", 0x65 to "courbe gâchette", 0x11 to "zones mortes stick", 0x15 to "zones mortes gâchette", 0x13 to "réglages avancés stick")
    val ko = mutableListOf<String>()
    for ((k, attendu) in verifyExpect) {
        val parts = k.split(":")
        val lu = cfg[k]?.let { if (it.size > 3) it.copyOfRange(3, it.size) else null }
        if (lu == null || !lu.copyOf(minOf(lu.size, attendu.size)).contentEquals(attendu.copyOf(minOf(lu.size, attendu.size))) || lu.size < attendu.size) {
            val code = parts[0].toIntOrNull() ?: 0; val side = parts.getOrNull(2)?.toIntOrNull() ?: 0
            ko.add("${noms[code] ?: hex2(code)} ${if (side == 0) "gauche" else "droit(e)"}")
        }
    }
    val total = verifyExpect.size
    val avecCourbes = verifyExpect.keys.any { it.startsWith("${0x63}:") || it.startsWith("${0x65}:") }
    verifyExpect.clear()
    val heure = java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE).format(java.util.Date())
    val res = if (ko.isEmpty()) "✔ Vérifié à $heure : $total/$total réglages confirmés dans la manette"
              else "⚠ Vérifié à $heure : ${total - ko.size}/$total confirmés. Non confirmés : ${ko.joinToString()}"
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString("verif_$pr", res).apply()
    if (silence && ko.isEmpty()) { rebuildKeepScroll(); return }
    dialogue().setTitle(if (ko.isEmpty()) "Réglages appliqués ✔" else "Vérification")
        .setMessage(res + if (ko.isEmpty()) "" else "\n\nRéessaie avec la manette bien connectée (Relire, puis réactive l'interrupteur).")
        .setPositiveButton("OK", null)
        .apply {
            if (!avecCourbes) return@apply
            val box = LinearLayout(this@verifyNow).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), 0)
                addView(curvesRow(0x63, "Joystick gauche", "Joystick droit"))
                addView(curvesRow(0x65, "Gâchette L2", "Gâchette R2"))
            }
            setView(ScrollView(this@verifyNow).apply { addView(box) })
        }.show()
    rebuildKeepScroll()
}

/** Vrai si le bloc [cle] contient déjà [attendu] d'après une lecture faite après notre dernière écriture : inutile de le réécrire. */
/**
 * 3.500 : dernier contenu envoyé à chaque bloc de la manette. Un changement automatique recalcule tous les blocs (deux sticks, deux gâchettes) :
 * un bloc identique au dernier envoyé n'est plus renvoyé, même sans relecture entre-temps (cas de l'écriture éclair). Oublié à chaque relecture.
 */
internal val dernierEnvoi = HashMap<String, ByteArray>()

/** Le bloc a-t-il déjà été envoyé tel quel ? (fonction pure, testée) */
internal fun dejaEnvoye(dernier: ByteArray?, attendu: ByteArray): Boolean = dernier != null && dernier.contentEquals(attendu)

internal fun MainActivity.dejaEnPlace(cle: String, attendu: ByteArray): Boolean {
    if (!ecritureMinimale) return false
    if (dejaEnvoye(dernierEnvoi[cle], attendu)) return true
    val lu = cfg[cle]?.let { if (it.size > 3) it.copyOfRange(3, it.size) else null } ?: return false
    if (lu.size < attendu.size || !lu.copyOf(attendu.size).contentEquals(attendu)) return false
    return (lectureMs[cle] ?: 0L) > (envoiMs[cle] ?: 0L)
}

internal fun MainActivity.sendCurve(read: Int, side: Int, pts: List<Pair<Int, Int>>) {
    val cle = cfgKey(read, scufProfile, side)
    val attendu = byteArrayOf(pts.size.toByte()) + ByteArray(pts.size * 2) { i -> (if (i % 2 == 0) pts[i / 2].first else pts[i / 2].second).toByte() }
    if (UneEcriture.capture == null) verifyExpect[cle] = attendu
    val args = mutableListOf(scufProfile, side, pts.size)
    pts.forEach { args.add(it.first); args.add(it.second) }
    val trame = ScufProtocol.read(read + 1, *args.toIntArray())
    capturer(cle, side, read, attendu, trame)
    UneEcriture.capture?.let { m -> m["$read:$side"] = attendu.copyOf(); cfg[cle] = (cfg[cle]?.takeIf { it.size >= 3 }?.copyOf(3) ?: ByteArray(3)) + attendu; return }   // 3.600
    if (dejaEnPlace(cle, attendu)) return
    envoiMs[cle] = System.currentTimeMillis()
    dernierEnvoi[cle] = attendu.copyOf()
    attenteVerif.remove(cle)   // 3.509 : une écriture plus récente annule la relecture en attente (fausses pertes en 3.508)
    val sr = envoiSansReponse()
    envoisCompteur++
    scuf.send(trame, sansReponse = sr, suivi = ecritureEclair && side == 1, enTete = ecritureEclair)
    if (sr) verifierPlusTard(cle, read, side, attendu)
    // 3.491 : coup anticipé, pas de relecture ; 3.510 : envoi sans réponse, relu plus tard (verifierPlusTard)
    if (!ecritureEclair && !sr) scuf.send(ScufProtocol.read(read, scufProfile, side))
}

internal fun MainActivity.sendBlock(read: Int, side: Int, data: ByteArray) {
    val cle = cfgKey(read, scufProfile, side)
    if (UneEcriture.capture == null) verifyExpect[cle] = data.copyOf()
    // La mémoire des zones suit ce qui est envoyé (préréglages compris), sinon la remise automatique l'annulerait
    if ((read == 0x11 || read == 0x15) && data.size >= 4) getSharedPreferences("etat", Context.MODE_PRIVATE).edit()
        .putString(cleZone(scufProfile, read, side), (0..3).joinToString(",") { (data[it].toInt() and 0xFF).toString() }).apply()
    val args = intArrayOf(scufProfile, side) + IntArray(data.size) { data[it].toInt() and 0xFF }
    val trame = ScufProtocol.read(read + 1, *args)
    capturer(cle, side, read, data, trame)
    UneEcriture.capture?.let { m -> m["$read:$side"] = data.copyOf(); cfg[cle] = (cfg[cle]?.takeIf { it.size >= 3 }?.copyOf(3) ?: ByteArray(3)) + data; return }   // 3.600
    if (dejaEnPlace(cle, data)) return
    envoiMs[cle] = System.currentTimeMillis()
    dernierEnvoi[cle] = data.copyOf()
    attenteVerif.remove(cle)
    val sr = envoiSansReponse()
    envoisCompteur++
    scuf.send(trame, sansReponse = sr, suivi = ecritureEclair && side == 1, enTete = ecritureEclair)
    if (sr) verifierPlusTard(cle, read, side, data)
    if (!ecritureEclair && !sr) scuf.send(ScufProtocol.read(read, scufProfile, side))
}

/*
 * 3.508 : écriture sans réponse pour les gestes anticipés (interrupteur « Écriture sans réponse », activé par défaut).
 * Chaque bloc envoyé ainsi est relu 0,8 s plus tard, quand le stick droit est au repos ; s'il n'est pas arrivé, il sera renvoyé au prochain changement,
 * et après 3 pertes l'écriture sans réponse est coupée (le journal le note).
 */
/*
 * 3.509 : trames prêtes. Quand un réglage du stick droit est écrit par un changement automatique, les blocs calculés pour ce stick
 * (courbe, zones, forme) sont gardés pour ce réglage et ce profil. Le coup anticipé suivant les envoie tels quels (écriture directe),
 * sans passer par la file ni recalculer tous les blocs ; la demande normale suit et met l'appli à jour (rien n'est renvoyé).
 * Oubliées à chaque relecture de la manette et à chaque pack appliqué.
 */
internal class TramePrete(val cle: String, val attendu: ByteArray, val trame: ByteArray)
internal val tramesPretes = HashMap<String, List<TramePrete>>()
internal var captureCoup: String? = null
private val captureListe = ArrayList<TramePrete>()
/** Réglage du stick droit écrit directement, en attente de sa demande normale : les autres écritures ne touchent pas à ce stick. */
internal var stickDroitDirect: String? = null

private var captureStick = true
private var captureCote = 1
private fun capturer(cle: String, side: Int, read: Int, attendu: ByteArray, trame: ByteArray) {
    if (captureCoup != null && side == captureCote && (read in STICK_CODES) == captureStick) captureListe.add(TramePrete(cle, attendu.copyOf(), trame))
}
/** 3.515 : clé des trames prêtes d'un réglage (stick droit : la même qu'avant, pour garder celles déjà enregistrées). */
internal fun cleTrames(stick: Boolean, cote: Int, regle: String, pr: Int): String = if (stick && cote == 1) "$regle@$pr" else "${if (stick) "s" else "t"}$cote:$regle@$pr"
internal val STICK_CODES = setOf(0x63, 0x11, 0x13)

internal fun commencerCapture(regle: String, stick: Boolean = true, cote: Int = 1) { captureCoup = regle; captureStick = stick; captureCote = cote; captureListe.clear() }
internal fun MainActivity.finirCapture() {
    val r = captureCoup ?: return
    captureCoup = null
    if (captureListe.isNotEmpty()) {
        val k = cleTrames(captureStick, captureCote, r, scufProfile); tramesPretes[k] = captureListe.toList()
        // 3.512 : gardées aussi dans le téléphone, pour être prêtes dès le premier coup après un redémarrage de l'appli
        getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString("trames_$k", captureListe.joinToString(";") { "${it.cle}|${hexa(it.attendu)}|${hexa(it.trame)}" }).apply()
    }
    captureListe.clear()
}

private fun hexa(b: ByteArray): String = b.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
private fun deHexa(s: String): ByteArray = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

/** Trames prêtes d'un réglage : en mémoire, sinon relues dans le téléphone. */
private fun MainActivity.tramesDe(k: String): List<TramePrete>? = tramesPretes[k] ?: try {
    getSharedPreferences("etat", Context.MODE_PRIVATE).getString("trames_$k", null)?.split(";")?.map { e -> val f = e.split("|"); TramePrete(f[0], deHexa(f[1]), deHexa(f[2])) }?.also { tramesPretes[k] = it }
} catch (_: Throwable) { null }

/** 3.526 : blocs prêts d'un réglage. */
internal fun MainActivity.tramesListe(cle: String): List<TramePrete>? = tramesDe(cle)

/** 3.517 : vrai si les blocs de ce réglage sont prêts (clé de cleTrames). */
internal fun MainActivity.tramesPretesPour(cle: String): Boolean = tramesDe(cle) != null

/** Oublie toutes les trames prêtes (nouveau pack) : en mémoire et dans le téléphone. */
internal fun MainActivity.oublierTramesPretes() {
    tramesPretes.clear()
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val ed = p.edit()
    for (k in p.all.keys) if (k.startsWith("trames_")) ed.remove(k)
    ed.apply()
}

/** Écriture directe d'un réglage du stick droit dont les trames sont prêtes : vrai si elle a eu lieu (ou si tout était déjà en place). */
internal fun MainActivity.ecrireDirect(regleVoulue: String): Boolean {
    if (!scuf.ready) return false
    val regle = regleSelonR2(regleVoulue)   // 3.605
    val l = tramesDe("$regle@$scufProfile") ?: return false
    val sr = ecritureSansReponseActive() && scuf.sansReponsePossible()
    var envoye = false
    val aEnvoyer = l.filter { !dejaEnvoye(dernierEnvoi[it.cle], it.attendu) }
    val groupe = sr && envoiGroupeActif() && scuf.sendGroupe(aEnvoyer.map { it.trame }, suivi = true, enTete = true)   // 3.571
    for (t in aEnvoyer) {
        dernierEnvoi[t.cle] = t.attendu.copyOf(); envoiMs[t.cle] = System.currentTimeMillis(); attenteVerif.remove(t.cle)
        if (!groupe) scuf.send(t.trame, sansReponse = sr, suivi = true, enTete = true)
        envoye = true
        if (sr) verifierPlusTardPublic(t.cle, t.attendu)
    }
    stickDroitDirect = regle
    // Garde-fou : la demande normale suit tout de suite ; si elle ne passait pas, le stick droit est rendu aux autres écritures après 0,6 s
    main.postDelayed({ if (stickDroitDirect == regle) stickDroitDirect = null }, 600L)
    if (!envoye) ecritureCoupDemandee = false
    return true
}

/** 3.515 : écriture directe d'un réglage quelconque (stick ou gâchette) dont les blocs sont prêts ; le calcul qui suit ne renvoie rien s'il trouve la même chose. Vrai si une trame est partie (3.516). */
internal fun MainActivity.ecrireDirectCible(stick: Boolean, cote: Int, regle: String): Boolean {
    if (!scuf.ready || !ecritureDirecteToutActive()) return false
    val l = tramesDe(cleTrames(stick, cote, regle, scufProfile)) ?: return false
    val sr = ecritureSansReponseActive() && scuf.sansReponsePossible()
    var envoye = false
    val aEnvoyer = l.filter { !dejaEnvoye(dernierEnvoi[it.cle], it.attendu) }
    val groupe = sr && envoiGroupeActif() && scuf.sendGroupe(aEnvoyer.map { it.trame }, suivi = ecritureEclair && stick && cote == 1, enTete = ecritureEclair)   // 3.571
    for (t in aEnvoyer) {
        dernierEnvoi[t.cle] = t.attendu.copyOf(); envoiMs[t.cle] = System.currentTimeMillis(); attenteVerif.remove(t.cle)
        if (!groupe) scuf.send(t.trame, sansReponse = sr, suivi = ecritureEclair && stick && cote == 1, enTete = ecritureEclair)
        envoye = true
        if (sr) verifierPlusTardPublic(t.cle, t.attendu)
    }
    if (envoye) directesAutres++
    return envoye
}

internal fun MainActivity.ecritureSansReponseActive(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("sansReponse", true)
// 3.510 : tous les changements automatiques (ecritureMinimale), plus seulement les gestes anticipés
private fun MainActivity.envoiSansReponse(): Boolean = (ecritureEclair || ecritureMinimale) && ecritureSansReponseActive() && scuf.sansReponsePossible()
internal val attenteVerif = HashMap<String, ByteArray>()
internal var pertesSansReponse = 0

internal fun MainActivity.verifierPlusTardPublic(cle: String, attendu: ByteArray) {
    val parts = cle.split(":"); if (parts.size != 3) return
    verifierPlusTard(cle, parts[0].toInt(), parts[2].toInt(), attendu)
}

private fun MainActivity.verifierPlusTard(cle: String, read: Int, side: Int, attendu: ByteArray, essai: Int = 0) {
    // 3.515 : relectures espacées (une sur cinq après 200 écritures vérifiées sans perte)
    if (essai == 0 && !relireMaintenant()) { attenteVerif.remove(cle); return }
    attenteVerif[cle] = attendu.copyOf()
    val pr = scufProfile
    main.postDelayed({
        if (attenteVerif[cle]?.contentEquals(attendu) != true || !scuf.ready) return@postDelayed
        if (stickAmplitude[1] >= 0.2f && essai < 5) { verifierPlusTard(cle, read, side, attendu, essai + 1); return@postDelayed }
        lectureDemandee[cle] = System.currentTimeMillis()
        scuf.send(ScufProtocol.read(read, pr, side))
    }, 800L)
}
/** 3.511 : instant où la relecture de vérification a été demandée, par bloc. */
internal val lectureDemandee = HashMap<String, Long>()

/** Relecture d'un bloc : comparée à ce qui a été envoyé sans réponse. */
internal fun MainActivity.controlerSansReponse(cle: String, payload: ByteArray) {
    val attendu = attenteVerif[cle] ?: return
    // 3.511 : réponse à une relecture demandée avant la dernière écriture de ce bloc : elle montre l'ancien contenu, on attend la suivante
    if ((lectureDemandee[cle] ?: 0L) < (envoiMs[cle] ?: 0L)) return
    attenteVerif.remove(cle)
    val lu = if (payload.size > 3) payload.copyOfRange(3, payload.size) else return
    if (lu.size >= attendu.size && lu.copyOf(attendu.size).contentEquals(attendu)) { noterVerification(true); return }
    dernierEnvoi.remove(cle)
    noterVerification(false)
    reecrireApresPerte(cle)   // 3.519
    pertesSansReponse++
    noterJournal("Liaison", "écriture sans réponse perdue ($pertesSansReponse)", cle, false)
    if (pertesSansReponse >= 3 && ecritureSansReponseActive()) {
        getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putBoolean("sansReponse", false).apply()
        noterJournal("Réglage auto", "écriture sans réponse : 3 envois perdus", "coupée, retour à l'écriture avec réponse", false)
    }
}

/** Remet dans la manette un réglage sauvegardé avant les modes (« clé=octets » ou « poll=n »). */
internal fun MainActivity.restoreEntry(entry: String) {
    val kv = entry.split("=", limit = 2); if (kv.size != 2) return
    val (k, v) = kv[0] to kv[1]
    if (k == "poll") { v.toIntOrNull()?.takeIf { it in 0..3 }?.let { scuf.send(ScufProtocol.read(ScufProtocol.WRITE_POLLING, it)) }; return }
    val parts = k.split(":")
    if (parts.size != 3 || v.length % 2 != 0) return
    val code = parts[0].toInt(); val side = parts[2].toInt()
    val bytes = ByteArray(v.length / 2) { i -> v.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    if (bytes.size < 4) return
    if (code == 0x63 || code == 0x65) points(bytes)?.let { sendCurve(code, side, it) }
    else sendBlock(code, side, bytes.copyOfRange(3, bytes.size))
}

/** Renvoie à la manette les réglages affichés d'une gâchette (courbe, zones mortes, avancés) puis les vérifie à la relecture. */
internal fun MainActivity.ecrireGachette(side: Int) {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    val pr = scufProfile
    val pts = points(cfg[cfgKey(0x65, pr, side)])
    if (pts == null) { toast("Réglages pas encore lus : appuie sur « Relire »"); return }
    sendCurve(0x65, side, pts)
    for (code in listOf(0x15, 0x17)) {
        val p = cfg[cfgKey(code, pr, side)]
        if (p != null && p.size >= 4 && p[2].toInt() == 0) sendBlock(code, side, p.copyOfRange(3, p.size))
    }
    startVerify()
    toast("Réglages de ${if (side == 0) "L2" else "R2"} envoyés, vérification en cours…")
}

/** Attend la vraie réponse de la manette à la relecture (pas un délai fixe), puis dit si le réglage est gardé. */
internal fun MainActivity.verifierEcriture(input: Int, sortie: Int?, clavier: Boolean = false) {
    verifEnCours = Triple(input, sortie, clavier)
    main.postDelayed({
        if (verifEnCours != null) {   // aucune réponse reçue
            verifEnCours = null
            toast("⚠ Pas de réponse de la manette à la relecture : touche « Relire »")
        }
    }, 5000)
}

internal fun MainActivity.resultatVerification() {
    val (input, sortie, clavier) = verifEnCours ?: return
    verifEnCours = null
    val lu = lastRemap.firstOrNull { it.first == input }
    val ok = if (clavier) ScufProtocol.clavier.containsKey(input) else lu != null && lu.second == sortie && !ScufProtocol.clavier.containsKey(input)
    if (ok) toast("✔ Écrit dans la manette et relu")
    else dialogue().setTitle("⚠ La manette n'a pas gardé ce réglage")
        .setMessage("Relu : " + (if (lu == null) "entrée absente de la table" else actionTexte(input, lu.second)) +
            "\n\nTable brute :\n$tableBrute\n\nEnvoie-moi une capture de ce message.")
        .setPositiveButton("OK", null).show()
    rebuildKeepScroll()
}

internal fun MainActivity.controlerStandard(profil: Int, table: List<Pair<Int, Int?>>) {
    val (p, codes) = attenteStandard ?: return
    if (p != profil) return
    attenteStandard = null
    val lue = table.toMap()
    val bons = codes.count { lue[it] == it }
    dialogue().setTitle(if (bons == codes.size) "Boutons remis ✔" else "⚠ Réparation incomplète")
        .setMessage("$bons boutons sur ${codes.size} relus avec leur action normale (profil ${p + 1})." +
            if (bons == codes.size) "\nTeste-les sur la console."
            else "\nEnvoie une capture de la carte « Réparer les boutons » (Paramètres).")
        .setPositiveButton("OK", null).show()
}

/** Relit le bloc [readCode] (profil, côté), modifie un octet et le renvoie avec la commande d'écriture (readCode + 1). */
internal fun MainActivity.writeAdv(readCode: Int, side: Int, reconstruire: Boolean = true, mutate: (ByteArray) -> Unit) {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    val key = cfgKey(readCode, scufProfile, side)
    val p = cfg[key]
    if (p == null || p.size < 4 || p[2].toInt() != 0) { toast("Réglage pas encore lu : appuie sur « Relire »"); return }
    val data = p.copyOfRange(3, p.size)
    mutate(data)
    UneEcriture.capture?.let { m -> m["$readCode:$side"] = data.copyOf(); cfg[key] = p.copyOfRange(0, 3) + data; return }   // 3.599
    envoiMs[key] = System.currentTimeMillis()
    val args = intArrayOf(scufProfile, side) + IntArray(data.size) { data[it].toInt() and 0xFF }
    scuf.send(ScufProtocol.read(readCode + 1, *args))
    scuf.send(ScufProtocol.read(readCode, scufProfile, side))
    cfg[key] = p.copyOfRange(0, 3) + data
    if (reconstruire) rebuildKeepScroll()
}

internal fun MainActivity.advByte(readCode: Int, side: Int, idx: Int): Int? {
    val p = cfg[cfgKey(readCode, scufProfile, side)] ?: return null
    return p.getOrNull(3 + idx)?.toInt()?.and(0xFF)
}

internal fun MainActivity.majMaintien(demander: Boolean = false) {
    val veut = scuf.ready && (gachettesSuiviActif() || sticksSuiviActif() || notifProfilActif() || detectionJeuAutoActive())
    val i = android.content.Intent(this, SuiviService::class.java)
    try {
        if (!veut) { stopService(i); return }
        startForegroundService(i)
        if (demander && !maintienDemande) {
            maintienDemande = true
            val pf = getSharedPreferences("etat", Context.MODE_PRIVATE)
            if (Build.VERSION.SDK_INT >= 33 && !pf.getBoolean("notifDemandee", false) &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                pf.edit().putBoolean("notifDemandee", true).apply()
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 43)
            } else infoMaintien()
        }
    } catch (_: Throwable) { }
}

/** Une seule fois : rappelle de mettre l'appli « Sans restriction » dans l'économie d'énergie, sinon certains téléphones la coupent quand même. */
internal fun MainActivity.infoMaintien() {
    val pf = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (pf.getBoolean("maintienInfo", false)) return
    pf.edit().putBoolean("maintienInfo", true).apply()
    dialogue().setTitle("Garder l'appli active écran éteint")
        .setMessage("Pour les changements automatiques et la notification du profil, l'appli doit tourner écran éteint. Sur Xiaomi, le système peut la couper en arrière-plan : dans les réglages de l'appli, mets « Économie d'énergie » sur « Sans restriction ».")
        .setPositiveButton("Ouvrir les réglages") { _, _ ->
            try { startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", packageName, null))) } catch (_: Throwable) { }
        }
        .setNegativeButton("Plus tard", null).show()
}

/** Reconnecte automatiquement la dernière manette SCUF utilisée. */
internal fun MainActivity.autoConnect() {
    val addr = getSharedPreferences("scuf", Context.MODE_PRIVATE).getString("addr", null) ?: return
    if (Build.VERSION.SDK_INT >= 31 &&
        checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
    val adapter = (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter ?: return
    if (!adapter.isEnabled) return
    try { scuf.connect(adapter.getRemoteDevice(addr)) } catch (_: Exception) { }
}

internal fun MainActivity.pickDevice() {
    if (Build.VERSION.SDK_INT >= 31 &&
        checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
        requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 42)
        return
    }
    val adapter = (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    if (adapter == null || !adapter.isEnabled) { toast("Active le Bluetooth"); return }
    @Suppress("MissingPermission")
    val devices = adapter.bondedDevices.toList()
    if (devices.isEmpty()) { toast("Aucun appareil appairé"); return }
    @Suppress("MissingPermission")
    val names = devices.map { (it.name ?: "Sans nom") + "  " + it.address }.toTypedArray()
    dialogue().setTitle("Choisis ta manette")
        .setItems(names) { _, which ->
            getSharedPreferences("scuf", Context.MODE_PRIVATE).edit().putString("addr", devices[which].address).apply()
            scuf.connect(devices[which])
        }
        .setNegativeButton("Annuler", null).show()
}

internal fun MainActivity.cfgKey(code: Int, profile: Int, side: Int) = "$code:$profile:$side"

internal fun MainActivity.readConfig(profile: Int) {
    // 3.455 : à chaque relecture, l'empreinte du dernier réglage écrit est oubliée (la manette a pu changer ailleurs) : le prochain changement s'écrit
    getSharedPreferences("etat", android.content.Context.MODE_PRIVATE).edit().apply { for (s in 0..1) remove("sigStick_${profile}_$s").remove("sigGachette_${profile}_$s") }.apply()
    // 3.512 : les trames prêtes restent (elles ne dépendent que du réglage et du profil) ; une trame périmée est corrigée par la demande normale qui suit
    dernierEnvoi.clear(); attenteVerif.clear()
    scuf.send(ScufProtocol.read(ScufProtocol.READ_SOCD))
    scuf.send(ScufProtocol.read(ScufProtocol.READ_POLLING))
    scuf.send(ScufProtocol.readRemap(profile))
    scuf.send(Eclairages.lecture(profile))
    for (side in 0..1) for (c in ScufProtocol.SIDE_READS) scuf.send(ScufProtocol.read(c, profile, side))
}

internal fun MainActivity.scheduleRefresh() {
    main.removeCallbacks(refreshCfg); main.postDelayed(refreshCfg, 150)
}

internal fun MainActivity.asciiRun(p: ByteArray): String? {
    var best = ""; var cur = StringBuilder()
    for (b in p) {
        val v = b.toInt() and 0xFF
        if (v in 0x20..0x7E) cur.append(v.toChar()) else { if (cur.length > best.length) best = cur.toString(); cur = StringBuilder() }
    }
    if (cur.length > best.length) best = cur.toString()
    return best.takeIf { it.length >= 6 }
}

internal fun MainActivity.points(p: ByteArray?): List<Pair<Int, Int>>? {
    if (p == null || p.size < 4 || p[2].toInt() != 0) return null
    val n = p[3].toInt() and 0xFF
    val out = mutableListOf<Pair<Int, Int>>()
    for (i in 0 until n) {
        val a = 4 + i * 2
        if (a + 1 >= p.size) break
        out.add((p[a].toInt() and 0xFF) to (p[a + 1].toInt() and 0xFF))
    }
    return out
}

internal fun MainActivity.rawData(p: ByteArray?): String =
    if (p == null) "—" else if (p.size > 3) ScufProtocol.hex(p.copyOfRange(3, p.size)) else "(vide)"

internal fun MainActivity.stickPoints(side: Int): List<Pair<Int, Int>> = adapterRaideur(stickBase(side), "stick", side)

/** Forme du stick sans adaptation à la raideur. */
internal fun MainActivity.stickBase(side: Int): List<Pair<Int, Int>> {
    val curve = Curve.values()[stickType[side]]
    val pts = mutableListOf(0 to 0)
    var prev = 0
    for (x in 10..90 step 10) {
        var y = (curveValue(x / 100f, stickDz[side], stickSens[side], curve) * 100).toInt().coerceIn(0, 100)
        if (y < prev) y = prev
        prev = y
        pts.add(x to y)
    }
    pts.add(100 to 100)
    // Placement automatique : points resserrés là où la courbe se plie (zone morte et sensibilité comprises)
    val dz = stickDz[side]; val sens = stickSens[side]
    return CurvePoints.adapter({ x -> curveValue((x / 100.0).toFloat(), dz, sens, curve) * 100.0 }, pts)
}

/** Adapte une forme de préréglage à la raideur réglée du côté (Réglable, Très raide, Ultra raide) : la raideur agit d'abord, puis la forme. */
internal fun MainActivity.adapterRaideur(pts: List<Pair<Int, Int>>, kind: String, side: Int): List<Pair<Int, Int>> {
    val raide = courbePerso(scufProfile, kind, side) ?: return pts
    val base = CurvePoints.even(CurvePoints.compose(raide, pts))
    return CurvePoints.adapter(CurvePoints.courbeContinue(listOf(raide, pts), true), base)
}

internal fun MainActivity.triggerPoints(side: Int): List<Pair<Int, Int>> = adapterRaideur(triggerBase(side), "trig", side)

/** Forme de la gâchette sans adaptation à la raideur. */
internal fun MainActivity.triggerBase(side: Int): List<Pair<Int, Int>> {
    val pts = mutableListOf(0 to 0)
    var prev = 0
    for (x in 10..90 step 10) {
        val start = trigStart[side]; val end = trigEnd[side].coerceAtLeast(start + 10)
        val n = ((x - start).toFloat() / (end - start)).coerceIn(0f, 1f)
        val mode = trigMode[side]
        val v = if (mode >= TRIG_MODES.size) Curve.values()[mode - TRIG_MODES.size].apply(n) else when (mode) {
            1 -> (n * 2f).coerceAtMost(1f)
            2 -> if (x > start) 1f else 0f
            3 -> n * n
            else -> n
        }
        var y = (v * 100).toInt().coerceIn(0, 100)
        if (y < prev) y = prev
        prev = y
        pts.add(x to y)
    }
    pts.add(100 to 100)
    // Placement automatique : même forme, calculée à tous les pour cent, points resserrés là où la courbe se plie
    val debut = trigStart[side]; val fin = trigEnd[side].coerceAtLeast(debut + 10); val mode = trigMode[side]
    return CurvePoints.adapter({ x ->
        val n = ((x - debut).toFloat() / (fin - debut)).coerceIn(0f, 1f)
        val v = if (mode >= TRIG_MODES.size) Curve.values()[mode - TRIG_MODES.size].apply(n) else when (mode) {
            1 -> (n * 2f).coerceAtMost(1f)
            2 -> if (x > debut) 1f else 0f
            3 -> n * n
            else -> n
        }
        v * 100.0
    }, pts)
}

internal fun MainActivity.writeTriggerCurve(side: Int, pts: List<Pair<Int, Int>>) {
    val args = mutableListOf(scufProfile, side, pts.size)
    pts.forEach { args.add(it.first); args.add(it.second) }
    scuf.send(ScufProtocol.read(0x66, *args.toIntArray()))
    scuf.send(ScufProtocol.read(0x65, scufProfile, side))
}

/** Course courte : 100 % atteint à mi-course. Course longue : course complète linéaire. */
internal fun MainActivity.travelPoints(short: Boolean): List<Pair<Int, Int>> =
    (0..100 step 10).map { x -> x to (if (short) (x * 2).coerceAtMost(100) else x) }

/** Reconnaît la course à partir de la courbe enregistrée : 0 = longue, 1 = courte, 2 = personnalisée, -1 = inconnue. */
internal fun MainActivity.travelType(pts: List<Pair<Int, Int>>?): Int {
    if (pts == null || pts.size != 11) return -1
    if (pts.all { (x, y) -> Math.abs(y - x) <= 3 }) return 0
    val atteint = pts.firstOrNull { it.second >= 98 }?.first ?: 100
    val croissante = pts.zipWithNext().all { (a, b) -> b.second >= a.second }
    return if (croissante && atteint <= 60) 1 else 2
}

internal fun MainActivity.versTCourbe(c: Int) = Integer.signum(c) * Math.round(Math.pow(Math.abs(c) / 100.0, 2.0) * 1000.0).toInt()

/** Relit les zones et l'anti-dérive après l'application ; ce qui n'a pas été gardé est renvoyé une fois, puis l'écran est rafraîchi. */
internal fun MainActivity.verifierZones(zones: List<Triple<Int, Int, Int>>, prop: JSONObject?) {
    var repris = 0
    for ((code, sd, z) in zones) if (zone16(code, sd, 0) != z) { ecrireZone16(code, sd, 0, z); repris++ }
    if (prop != null) for (sd in 0..1) {
        val voulu = prop.getJSONArray("sticks").getJSONObject(sd).getBoolean("anti")
        if ((advByte(0x13, sd, 3) == 1) != voulu) { writeAdv(0x13, sd) { it[3] = if (voulu) 1 else 0; if (voulu && it[4].toInt() == 0) it[4] = 1 }; repris++ }
    }
    if (repris > 0) toast("$repris réglage(s) renvoyé(s) à la manette")
    main.postDelayed({ rebuildKeepScroll() }, 1800)
}
