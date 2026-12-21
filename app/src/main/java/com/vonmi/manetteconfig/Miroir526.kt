package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.526 : miroir tournant. Un des deux profils que vous ne jouez pas reçoit une copie du profil joué, avec la courbe du coup rapide sur le stick droit.
 * Au moment d'un coup simple qui n'est ni armé ni couvert par le bord, l'appli bascule sur ce profil (une trame très courte) au lieu d'écrire,
 * puis revient. Le contenu d'origine du profil emprunté est gardé (dans le téléphone aussi) et remis :
 *  - quand vous changez de pack, coupez le miroir ou activez le mode prudent ;
 *  - quand vous choisissez ce profil avec le bouton de la manette (quelques secondes avec la copie, le temps que l'appli le voie) ;
 *  - à la connexion suivante si l'appli a été fermée entre-temps.
 * Le miroir ne se construit que si les boutons (assignations) des deux profils sont identiques : rien n'est copié dans la table des boutons.
 */
internal object Miroir {
    var slot: Int? = null
    var source: Int? = null
    var coup: String? = null
    var pret = false
    var actif = false
    var depuis = 0L
    var retourA = 0L
    var ackAttendus = 0
    var reponsesEcriture = 0
    var construction = false
    val copie = HashMap<String, ByteArray>()
    val remapLu = HashMap<Int, ByteArray>()
    val eclairageLu = HashMap<Int, ByteArray>()
    var bascules = 0; var retours = 0; var remises = 0; var pasAJour = 0
    var etat = "pas encore construit"
}
internal val coupMiroir = BooleanArray(2)

internal fun MainActivity.miroirAutorise(): Boolean = !modePrudent() && getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("miroir", true) && !situationAutorisee()   // 3.533 : le pack qui suit votre jeu a besoin des 3 profils

private fun hexa(b: ByteArray): String = b.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
private fun deHexa(s: String): ByteArray = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
private fun cleBloc(code: Int, side: Int) = "$code:$side"
private val BLOCS = ScufProtocol.SIDE_READS.flatMap { c -> listOf(c to 0, c to 1) }

/** Tables d'assignation identiques (tout ce qui suit l'en-tête de la réponse) : fonction pure, testée. */
internal fun assignationsIdentiques(a: ByteArray?, b: ByteArray?): Boolean =
    a != null && b != null && a.size >= 9 && b.size >= 9 && a.copyOfRange(8, a.size).contentEquals(b.copyOfRange(8, b.size))

/** Profil à emprunter : le premier des autres profils dont les boutons sont identiques et dont tous les blocs sont lus (fonction pure, testée). */
internal fun choisirSlot(source: Int, identiques: (Int) -> Boolean, complet: (Int) -> Boolean): Int? = (0..2).filter { it != source }.firstOrNull { identiques(it) && complet(it) }

private fun MainActivity.donneesBloc(code: Int, pr: Int, side: Int): ByteArray? =
    dernierEnvoi[cfgKey(code, pr, side)]?.copyOf() ?: cfg[cfgKey(code, pr, side)]?.let { if (it.size > 3) it.copyOfRange(3, it.size) else null }

private fun MainActivity.coupMiroirVoulu(src: Int): String? {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    return techniqueUnique((0..7).map { p.getString("sCoupDir_${src}_${it}_1", null) }, p.getString("sCoup_${src}_1", null))
}

/* ---------------- Réponses de la manette ---------------- */
/** Vrai si la réponse est réservée au miroir (l'appli ne la traite pas). */
internal fun MainActivity.miroirReponse(code: Int, payload: ByteArray, request: ByteArray?): Boolean {
    val pr = request?.getOrNull(2)?.toInt()
    when (code) {
        ScufProtocol.READ_REMAP -> if (pr != null) { Miroir.remapLu[pr] = payload.copyOf(); return (Miroir.construction || System.currentTimeMillis() < lectureBoutonsJusqua) && pr != scufProfile }
        ScufProtocol.READ_LIGHTING -> if (pr != null) Miroir.eclairageLu[pr] = payload.copyOf()
        ScufProtocol.WRITE_ACTIVE_PROFILE -> if (Miroir.ackAttendus > 0) { Miroir.ackAttendus--; return true }
        ScufProtocol.ACTIVE_PROFILE -> if (payload.size > 3) {
            val lu = (payload[3].toInt() and 0xFF)
            if (situationReponse(lu)) return true   // 3.531
            val slot = Miroir.slot ?: return false
            if (Miroir.actif) return lu == slot
            // réponse à une lecture partie juste avant notre retour : ignorée
            if (lu == slot && System.currentTimeMillis() - Miroir.retourA < 1500L) return true
            if (lu == slot) {
                // Profil emprunté choisi à la main : il reprend son contenu d'origine avant que l'appli ne le lise
                Miroir.remises++
                restaurerMiroir("profil ${slot + 1} choisi sur la manette")
            } else if (lu != Miroir.source) restaurerMiroir("profil ${lu + 1} choisi sur la manette")
        }
        else -> if (Miroir.reponsesEcriture > 0 && (code - 1) in ScufProtocol.SIDE_READS) { Miroir.reponsesEcriture--; return true }
    }
    return false
}

/* ---------------- Construction ---------------- */
internal fun MainActivity.planifierMiroir(delai: Long = 4000L) { main.postDelayed({ construireMiroir() }, delai) }

private fun MainActivity.auRepos(): Boolean = stickAmplitude[0] < 0.2f && stickAmplitude[1] < 0.2f && !gachetteTenue[0] && !gachetteTenue[1]

internal fun MainActivity.construireMiroir() {
    if (!miroirAutorise() || Miroir.construction || Miroir.slot != null || !scuf.ready || bancActif || prechauffeEnCours || !anticipationActive()) return
    val src = scufProfile
    if (scufActive != src) return
    // 3.527 : seulement s'il peut servir, et pas de nouvel essai si les boutons différaient pour ce pack
    if (!miroirUtile(coupsNonCouverts())) { Miroir.etat = "pas utile pour l'instant (${coupsNonCouverts()} coups non couverts sur les 20 derniers)"; return }
    if (miroirImpossiblePour == "$src:${jeuAnticipation()}") return
    if (!auRepos() || coupEnCours()) { planifierMiroir(5000L); return }
    val coup = coupMiroirVoulu(src) ?: run { Miroir.etat = "impossible : plusieurs techniques de coup dans ce pack"; return }
    val trames = tramesListe(cleTrames(true, 1, coup, src)) ?: run { Miroir.etat = "en attente : coup pas encore préparé"; planifierMiroir(30_000L); return }
    Miroir.construction = true; Miroir.etat = "construction"
    scuf.send(ScufProtocol.readRemap(src)); scuf.send(Eclairages.lecture(src))
    for (c in (0..2).filter { it != src }) {
        scuf.send(ScufProtocol.readRemap(c)); scuf.send(Eclairages.lecture(c))
        for ((code, side) in BLOCS) scuf.send(ScufProtocol.read(code, c, side))
    }
    main.postDelayed({ finirConstruction(src, coup, trames) }, 3000L)
}

private fun MainActivity.finirConstruction(src: Int, coup: String, trames: List<TramePrete>) {
    if (!scuf.ready || scufProfile != src || scufActive != src) { Miroir.construction = false; return }
    val slot = choisirSlot(src, { assignationsIdentiques(Miroir.remapLu[src], Miroir.remapLu[it]) }, { c -> BLOCS.all { (code, side) -> cfg[cfgKey(code, c, side)] != null } })
    if (slot == null) {
        Miroir.construction = false
        Miroir.etat = "impossible : les boutons (assignations) des autres profils sont différents de celles du profil ${src + 1}"
        miroirImpossiblePour = "$src:${jeuAnticipation()}"
        noterJournal("Miroir", "miroir pas construit", Miroir.etat, false)
        return
    }
    // Contenu d'origine du profil emprunté, gardé aussi dans le téléphone
    val sauve = StringBuilder("$slot|$src|")
    sauve.append(BLOCS.joinToString(";") { (code, side) -> "${cleBloc(code, side)}=${hexa(donneesBloc(code, slot, side)!!)}" })
    sauve.append("|").append(Miroir.eclairageLu[slot]?.let { hexa(it) } ?: "")
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString("miroirSauve", sauve.toString()).apply()
    // Copie : les blocs du profil joué, avec ceux du coup sur le stick droit
    val coupParCode = trames.associateBy { it.cle.substringBefore(":").toIntOrNull() ?: -1 }
    Miroir.copie.clear()
    for ((code, side) in BLOCS) {
        val d = (if (side == 1 && code in STICK_CODES) coupParCode[code]?.attendu else null) ?: donneesBloc(code, src, side) ?: continue
        Miroir.copie[cleBloc(code, side)] = d
        if (d.contentEquals(donneesBloc(code, slot, side))) continue
        Miroir.reponsesEcriture++
        scuf.send(ScufProtocol.read(code + 1, slot, side, *IntArray(d.size) { d[it].toInt() and 0xFF }))
    }
    val lumSrc = Miroir.eclairageLu[src]?.let { Eclairages.depuisLecture(it) }
    val lumSlot = Miroir.eclairageLu[slot]?.let { Eclairages.depuisLecture(it) }
    if (lumSrc != null && (lumSlot == null || !Eclairages.identiques(lumSrc, lumSlot, slot))) scuf.send(Eclairages.ecriture(slot, lumSrc))
    Miroir.slot = slot; Miroir.source = src; Miroir.coup = coup
    scuf.miroirPresent = true
    fun attendre(n: Int) {
        if (!scuf.inactif() && n < 40) { main.postDelayed({ attendre(n + 1) }, 100L); return }
        Miroir.construction = false; Miroir.pret = true
        Miroir.etat = "prêt : profil ${slot + 1} (copie du profil ${src + 1}, coup ${nomCourt(coup)})"
        noterJournal("Miroir", "miroir prêt", Miroir.etat, true)
    }
    attendre(0)
}

/* ---------------- Mise à jour au repos ---------------- */
/** Blocs du profil joué qui ont changé depuis la copie (hors stick droit) : réécrits dans le miroir, manette au repos. */
internal fun MainActivity.miroirMettreAJour() {
    val slot = Miroir.slot ?: return; val src = Miroir.source ?: return
    if (!Miroir.pret || Miroir.actif || !auRepos() || src != scufProfile) return
    if (coupMiroirVoulu(src) != Miroir.coup) { restaurerMiroir("technique du coup changée"); planifierMiroir(); return }
    for ((code, side) in BLOCS) {
        if (side == 1 && code in STICK_CODES) continue
        val d = donneesBloc(code, src, side) ?: continue
        if (d.contentEquals(Miroir.copie[cleBloc(code, side)])) continue
        Miroir.copie[cleBloc(code, side)] = d
        Miroir.reponsesEcriture++
        scuf.send(ScufProtocol.read(code + 1, slot, side, *IntArray(d.size) { d[it].toInt() and 0xFF }))
    }
}

private fun MainActivity.miroirAJour(): Boolean {
    val src = Miroir.source ?: return false
    return BLOCS.all { (code, side) -> (side == 1 && code in STICK_CODES) || donneesBloc(code, src, side)?.contentEquals(Miroir.copie[cleBloc(code, side)]) != false }
}

/* ---------------- Bascule ---------------- */
internal fun MainActivity.miroirPourCoup(regle: String?): Boolean =
    miroirAutorise() && Miroir.pret && !Miroir.actif && regle != null && regle == Miroir.coup && Miroir.source == scufProfile && scufActive == Miroir.source && !coupParBord[1]

internal fun MainActivity.basculerMiroir(): Boolean {
    val slot = Miroir.slot ?: return false
    if (!scuf.ready) return false
    if (!miroirAJour()) Miroir.pasAJour++
    Miroir.actif = true; Miroir.depuis = System.currentTimeMillis(); Miroir.bascules++
    Miroir.ackAttendus++
    scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, slot), enTete = true)
    main.postDelayed({ Miroir.ackAttendus = 0 }, 1500L)
    val depuis = Miroir.depuis
    main.postDelayed({ if (Miroir.actif && Miroir.depuis == depuis) retourMiroir("sécurité : 3 s sur le miroir") }, 3000L)
    return true
}

internal fun MainActivity.retourMiroir(raison: String) {
    if (!Miroir.actif) return
    val src = Miroir.source ?: return
    Miroir.actif = false; Miroir.retours++; Miroir.retourA = System.currentTimeMillis()
    coupMiroir[0] = false; coupMiroir[1] = false
    Miroir.ackAttendus++
    scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, src), enTete = true)
    main.postDelayed({ Miroir.ackAttendus = 0 }, 1500L)
    if (!raison.startsWith("fin du coup")) noterJournal("Miroir", "retour sur le profil ${src + 1}", raison, true)
}

/* ---------------- Remise du profil emprunté ---------------- */
internal fun MainActivity.restaurerMiroir(raison: String) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val s = p.getString("miroirSauve", null)
    if (Miroir.actif) retourMiroir(raison)
    Miroir.pret = false; Miroir.construction = false
    scuf.miroirPresent = false
    if (s == null) { Miroir.slot = null; Miroir.source = null; return }
    val parts = s.split("|")
    val slot = parts.getOrNull(0)?.toIntOrNull()
    if (slot == null || slot !in 0..2 || !scuf.ready) { if (!scuf.ready) return; p.edit().remove("miroirSauve").apply(); Miroir.slot = null; return }
    var n = 0
    parts.getOrNull(2)?.split(";")?.forEach { e ->
        val kv = e.split("="); if (kv.size != 2) return@forEach
        val code = kv[0].substringBefore(":").toIntOrNull() ?: return@forEach; val side = kv[0].substringAfter(":").toIntOrNull() ?: return@forEach
        val d = try { deHexa(kv[1]) } catch (_: Throwable) { return@forEach }
        Miroir.reponsesEcriture++; n++
        scuf.send(ScufProtocol.read(code + 1, slot, side, *IntArray(d.size) { d[it].toInt() and 0xFF }))
    }
    parts.getOrNull(3)?.takeIf { it.isNotEmpty() }?.let { h -> try { Eclairages.depuisLecture(deHexa(h))?.let { scuf.send(Eclairages.ecriture(slot, it)) } } catch (_: Throwable) { } }
    p.edit().remove("miroirSauve").apply()
    Miroir.slot = null; Miroir.source = null; Miroir.coup = null; Miroir.copie.clear()
    Miroir.etat = "profil ${slot + 1} remis ($raison)"
    noterJournal("Miroir", "profil ${slot + 1} remis comme avant", "$raison ($n blocs)", true)
}

/** À la connexion : un miroir resté d'une session précédente est remis (en revenant d'abord sur le profil joué si la manette est restée dessus). */
internal fun MainActivity.miroirAuDemarrage() {
    val s = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("miroirSauve", null) ?: run { planifierMiroir(15_000L); return }
    val parts = s.split("|"); val slot = parts.getOrNull(0)?.toIntOrNull(); val src = parts.getOrNull(1)?.toIntOrNull()
    if (slot != null && src != null && scufActive == slot) {
        Miroir.ackAttendus++
        scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, src))
        main.postDelayed({ Miroir.ackAttendus = 0 }, 1500L)
    }
    Miroir.slot = slot; Miroir.source = src
    restaurerMiroir("miroir resté de la session précédente")
    planifierMiroir(15_000L)
}

internal fun MainActivity.texteMiroir(): String =
    "Miroir : ${if (!miroirAutorise()) "coupé" else Miroir.etat} · ${Miroir.bascules} bascules, ${Miroir.retours} retours, ${Miroir.remises} remises (profil choisi à la main), ${Miroir.pasAJour} coups avec un miroir pas tout à fait à jour"
