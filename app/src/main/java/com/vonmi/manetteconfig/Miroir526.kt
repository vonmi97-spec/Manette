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
/*
 * 3.541 : double miroir. Le second profil libre reçoit la règle « à fond » du stick droit (et les règles « à fond » des gâchettes) :
 * au tir maintenu, la manette bascule dessus au lieu d'écrire jusqu'à trois réglages, puis revient au relâchement (rien à écrire au retour).
 * Les champs partagés (réponses attendues, boutons et éclairages lus, remises) restent dans « Miroir ».
 */
internal class EtatMiroir(val role: String, val cleSauve: String) {
    var slot: Int? = null
    var source: Int? = null
    var coup: String? = null   // règle portée : technique du coup rapide, ou signature des règles « à fond »
    var pret = false
    var actif = false
    var depuis = 0L
    var retourA = 0L
    var ackAttendus = 0
    var reponsesEcriture = 0
    var construction = false
    val copie = HashMap<String, ByteArray>()
    val figes = HashSet<String>()
    val reglesSticks = HashMap<Int, String>()   // 3.547 : règle portée par chaque stick (miroir « à fond » : stick droit et stick gauche du tir)
    val remapLu = HashMap<Int, ByteArray>()
    val eclairageLu = HashMap<Int, ByteArray>()
    var bascules = 0; var retours = 0; var remises = 0; var pasAJour = 0
    var etat = "pas encore construit"
}
internal val Miroir = EtatMiroir("coup", "miroirSauve")
internal val MiroirFond = EtatMiroir("fond", "miroirSauve2")
internal val MiroirOracle = EtatMiroir("oracle", "miroirSauve3")   // 3.555 : l'Oracle prépare le tir suivant le plus probable
private val miroirs get() = listOf(Miroir, MiroirFond, MiroirOracle)
internal fun miroirActif(): Boolean = Miroir.actif || MiroirFond.actif || MiroirOracle.actif
/** 3.555 : miroirs qui portent des règles « à fond » (tir maintenu). */
internal fun EtatMiroir.porteFond(): Boolean = this === MiroirFond || this === MiroirOracle
internal fun miroirFondActif(): EtatMiroir? = if (MiroirFond.actif) MiroirFond else if (MiroirOracle.actif) MiroirOracle else null
internal fun nomMiroir(m: EtatMiroir): String = if (m === Miroir) "miroir" else if (m === MiroirFond) "miroir « à fond »" else "Oracle"
internal var fondImpossiblePour: String? = null
internal val coupMiroir = BooleanArray(2)

internal fun MainActivity.miroirAutorise(): Boolean = !modePrudent() && getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("miroir", true) && !situationAutorisee()   // 3.533 : le pack qui suit votre jeu a besoin des 3 profils

internal fun MainActivity.miroirFondAutorise(): Boolean = miroirAutorise() && getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("miroirFond", true)

private fun hexa(b: ByteArray): String = b.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
private fun deHexa(s: String): ByteArray = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
private fun cleBloc(code: Int, side: Int) = "$code:$side"
private val BLOCS = ScufProtocol.SIDE_READS.flatMap { c -> listOf(c to 0, c to 1) }

/** Tables d'assignation identiques (tout ce qui suit l'en-tête de la réponse) : fonction pure, testée. */
internal fun assignationsIdentiques(a: ByteArray?, b: ByteArray?): Boolean =
    a != null && b != null && a.size >= 9 && b.size >= 9 && a.copyOfRange(8, a.size).contentEquals(b.copyOfRange(8, b.size))

/** Profil à emprunter : le premier des autres profils dont les boutons sont identiques et dont tous les blocs sont lus (fonction pure, testée). */
internal fun choisirSlot(source: Int, identiques: (Int) -> Boolean, complet: (Int) -> Boolean): Int? = (0..2).filter { it != source }.firstOrNull { identiques(it) && complet(it) }

internal fun MainActivity.donneesBloc(code: Int, pr: Int, side: Int): ByteArray? =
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
        ScufProtocol.READ_REMAP -> if (pr != null) { Miroir.remapLu[pr] = payload.copyOf(); return (miroirs.any { it.construction } || System.currentTimeMillis() < lectureBoutonsJusqua) && pr != scufProfile }
        ScufProtocol.READ_LIGHTING -> if (pr != null) Miroir.eclairageLu[pr] = payload.copyOf()
        ScufProtocol.WRITE_ACTIVE_PROFILE -> if (Miroir.ackAttendus > 0) { Miroir.ackAttendus--; return true }
        ScufProtocol.ACTIVE_PROFILE -> if (payload.size > 3) {
            val lu = (payload[3].toInt() and 0xFF)
            if (situationReponse(lu)) return true   // 3.531
            val presents = miroirs.filter { it.slot != null }
            if (presents.isEmpty()) return false
            presents.firstOrNull { it.actif }?.let { return lu == it.slot }
            // réponse à une lecture partie juste avant notre retour : ignorée
            if (presents.any { lu == it.slot } && System.currentTimeMillis() - Miroir.retourA < 1500L) return true
            val choisi = presents.firstOrNull { lu == it.slot }
            if (choisi != null) {
                // Profil emprunté choisi à la main : il reprend son contenu d'origine avant que l'appli ne le lise
                Miroir.remises++
                restaurerUn(choisi, "profil ${lu + 1} choisi sur la manette")
            } else if (lu != presents.first().source) restaurerMiroir("profil ${lu + 1} choisi sur la manette")
        }
        else -> if (Miroir.reponsesEcriture > 0 && (code - 1) in ScufProtocol.SIDE_READS) { Miroir.reponsesEcriture--; return true }
    }
    return false
}

/* ---------------- Construction ---------------- */
internal fun MainActivity.planifierMiroir(delai: Long = 4000L) { main.postDelayed({ construireMiroir(); construireMiroirFond(); main.postDelayed({ construireMiroirOracle() }, 6000L) }, delai) }

private fun MainActivity.auRepos(): Boolean = stickAmplitude[0] < 0.2f && stickAmplitude[1] < 0.2f && !gachetteTenue[0] && !gachetteTenue[1]

internal fun MainActivity.construireMiroir() {
    if (IaFigee.active || !miroirAutorise() || miroirs.any { it.construction } || Miroir.slot != null || !scuf.ready || bancActif || prechauffeEnCours || !anticipationActive()) return
    val src = scufProfile
    if (scufActive != src) return
    // 3.527 : seulement s'il peut servir, et pas de nouvel essai si les boutons différaient pour ce pack
    if (!miroirUtile(coupsNonCouverts())) { Miroir.etat = "pas utile pour l'instant (${coupsNonCouverts()} coups non couverts sur les 20 derniers)"; return }
    if (miroirImpossiblePour == "$src:${jeuAnticipation()}") return
    if (MiroirOracle.slot != null) { if (!MiroirOracle.actif && auRepos()) restaurerUn(MiroirOracle, "le miroir du coup a besoin du dernier profil libre"); planifierMiroir(5000L); return }   // 3.555
    if (!auRepos() || coupEnCours()) { planifierMiroir(5000L); return }
    val coup = coupMiroirVoulu(src) ?: run { Miroir.etat = "impossible : plusieurs techniques de coup dans ce pack"; return }
    val trames = tramesListe(cleTrames(true, 1, coup, src)) ?: run { Miroir.etat = "en attente : coup pas encore préparé"; planifierMiroir(30_000L); return }
    Miroir.construction = true; Miroir.etat = "construction"
    scuf.send(ScufProtocol.readRemap(src)); scuf.send(Eclairages.lecture(src))
    for (c in (0..2).filter { it != src }) {
        scuf.send(ScufProtocol.readRemap(c)); scuf.send(Eclairages.lecture(c))
        for ((code, side) in BLOCS) scuf.send(ScufProtocol.read(code, c, side))
    }
    val blocs = HashMap<String, ByteArray>()
    for (t in trames) { val code = t.cle.substringBefore(":").toIntOrNull() ?: continue; if (code in STICK_CODES) blocs[cleBloc(code, 1)] = t.attendu }
    main.postDelayed({ finirConstruction(Miroir, src, coup, blocs, STICK_CODES.map { cleBloc(it, 1) }.toSet()) }, 3000L)
}

/** 3.541 : second miroir, pour la règle « à fond » du stick droit et celles des gâchettes. */
/*
 * 3.545 : miroir « à fond » par direction. Avec « direction d'abord », la règle « à fond » change selon la direction : le miroir porte
 * la règle la plus souvent écrite (au moins 3 fois) et ne bascule que pour elle ; les autres directions s'écrivent comme avant.
 */
private val reglesFondEcrites = HashMap<String, HashMap<String, Int>>()

private fun MainActivity.comptesFond(): HashMap<String, Int> = reglesFondEcrites.getOrPut(jeuAnticipation()) {
    HashMap<String, Int>().also { m -> (getSharedPreferences("etat", Context.MODE_PRIVATE).getString("fondRegles_${jeuAnticipation()}", "") ?: "").split(";").forEach { e -> val r = e.substringBeforeLast("=", ""); val n = e.substringAfterLast("=", "").toIntOrNull(); if (r.isNotEmpty() && n != null) m[r] = n } }
}

internal fun MainActivity.noterRegleFond(regle: String) {
    val m = comptesFond(); m[regle] = (m[regle] ?: 0) + 1
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString("fondRegles_${jeuAnticipation()}", m.entries.joinToString(";") { "${it.key}=${it.value}" }).apply()
}

/** Règles « à fond » possibles du stick droit dans ce profil : celle du pack et, avec « direction d'abord », celles des directions. */
internal fun MainActivity.reglesFondPossibles(src: Int): Set<String> {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val toutes = (listOfNotNull(p.getString("sFond_${src}_1", null)) + if (directionDabord()) (0..3).mapNotNull { p.getString("sDir_${src}_${it}_1", null) } else emptyList()).toSet()
    // 3.547 : une règle déjà en place au repos (stick gauche relâché ou poussé) ne demande pas d'écriture : le miroir n'a rien à y gagner
    val base = listOfNotNull(p.getString("sRepos_${src}_1", null), p.getString("sPousse_${src}_1", null), p.getString("sRelache_${src}_0_1", null), p.getString("sRelache_${src}_1_1", null)).toSet()
    return if (toutes.size > 1) toutes - base else toutes
}

/** Choix de la règle portée par le miroir (fonction pure, testée) : une seule règle possible → elle ; sinon la plus écrite, au moins 3 fois. */
internal fun choisirRegleFond(possibles: Set<String>, comptes: Map<String, Int>): String? =
    if (possibles.size == 1) possibles.first() else possibles.filter { (comptes[it] ?: 0) >= 3 }.maxByOrNull { comptes[it] ?: 0 }

internal fun MainActivity.signatureFond(src: Int, regle: String?): String? {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val r = regle?.takeIf { it in reglesFondPossibles(src) } ?: return null
    return r + "|" + (0..1).joinToString("|") { p.getString("gFond_${src}_1_$it", null) ?: "-" } + "|" + (p.getString("sPousse_${src}_0", null) ?: "-") + suffixeTir(r) + suffixeLacher(r)
}

internal fun MainActivity.construireMiroirFond() {
    val m = MiroirFond
    if (IaFigee.active || !miroirFondAutorise() || m.slot != null || !scuf.ready || bancActif || prechauffeEnCours) return
    if (miroirs.any { it.construction }) { main.postDelayed({ construireMiroirFond() }, 5000L); return }
    val src = scufProfile
    if (scufActive != src || fondImpossiblePour == "$src:${jeuAnticipation()}") return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val possibles = reglesFondPossibles(src)
    if (possibles.isEmpty()) { m.etat = "pas de règle « à fond » au stick droit dans ce pack"; return }
    val regleM = choisirRegleFond(possibles, comptesFond()) ?: run { m.etat = "en attente : la règle « à fond » change selon la direction ; il faut 3 tirs écrits dans une même direction pour choisir"; main.postDelayed({ construireMiroirFond() }, 60_000L); return }
    construireFondPour(m, src, regleM) { construireMiroirFond() }
}

/** 3.555 : construction d'un miroir qui porte une règle « à fond » (miroir « à fond » ou Oracle). */
internal fun MainActivity.construireFondPour(m: EtatMiroir, src: Int, regleM: String, relance: () -> Unit) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val sig = signatureFond(src, regleM) ?: return
    if (!auRepos() || coupEnCours()) { main.postDelayed({ relance() }, 5000L); return }
    // 3.547 : le stick gauche du tir (« précis quand l'autre stick est poussé ») est aussi dans le miroir : sinon son écriture forçait le retour
    val regles = listOf(Triple(true, 1, regleM)) + listOfNotNull(p.getString("sPousse_${src}_0", null)?.let { Triple(true, 0, it) }) + (0..1).mapNotNull { c -> p.getString("gFond_${src}_1_$c", null)?.let { Triple(false, c, it) } }
    val blocs = HashMap<String, ByteArray>(); val figes = HashSet(STICK_CODES.map { cleBloc(it, 1) })
    for ((st, side, v) in regles) {
        val l = tramesListe(cleTrames(st, side, v + (if (st && side == 1) suffixeBord(v) else if (!st) suffixeGachette(side, v) else ""), src))
            ?: run { m.etat = "en attente : règles « à fond » pas encore préparées"; planifierPrechauffe(3000L); main.postDelayed({ relance() }, 30_000L); return }
        for (t in l) { val code = t.cle.substringBefore(":").toIntOrNull() ?: continue; val k = cleBloc(code, side); blocs[k] = t.attendu; figes.add(k) }
        if (st) { m.reglesSticks[side] = v; if (side == 0) figes.addAll(STICK_CODES.map { cleBloc(it, 0) }) }
    }
    m.construction = true; m.etat = "construction"
    scuf.send(ScufProtocol.readRemap(src)); scuf.send(Eclairages.lecture(src))
    for (c in (0..2).filter { it != src }) {
        scuf.send(ScufProtocol.readRemap(c)); scuf.send(Eclairages.lecture(c))
        for ((code, side) in BLOCS) scuf.send(ScufProtocol.read(code, c, side))
    }
    main.postDelayed({ finirConstruction(m, src, sig, blocs, figes) }, 3000L)
}

private fun MainActivity.finirConstruction(m: EtatMiroir, src: Int, coup: String, blocsRegle: Map<String, ByteArray>, figes: Set<String>) {
    if (!scuf.ready || scufProfile != src || scufActive != src) { m.construction = false; return }
    val pris = miroirs.filter { it !== m }.mapNotNull { it.slot }
    val slot = choisirSlot(src, { it !in pris && assignationsIdentiques(Miroir.remapLu[src], Miroir.remapLu[it]) }, { c -> BLOCS.all { (code, side) -> cfg[cfgKey(code, c, side)] != null } })
    if (slot == null) {
        m.construction = false
        m.etat = if (pris.isNotEmpty()) "impossible : pas d'autre profil libre aux boutons identiques à ceux du profil ${src + 1}"
            else "impossible : les boutons (assignations) des autres profils sont différents de celles du profil ${src + 1}"
        if (m === Miroir) miroirImpossiblePour = "$src:${jeuAnticipation()}" else if (m === MiroirFond) fondImpossiblePour = "$src:${jeuAnticipation()}" else oracleImpossiblePour = "$src:${jeuAnticipation()}"
        noterJournal("Miroir", "${nomMiroir(m)} pas construit", m.etat, false)
        return
    }
    // Contenu d'origine du profil emprunté, gardé aussi dans le téléphone
    val sauve = StringBuilder("$slot|$src|")
    sauve.append(BLOCS.joinToString(";") { (code, side) -> "${cleBloc(code, side)}=${hexa(donneesBloc(code, slot, side)!!)}" })
    sauve.append("|").append(Miroir.eclairageLu[slot]?.let { hexa(it) } ?: "")
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString(m.cleSauve, sauve.toString()).apply()
    // Copie : les blocs du profil joué, avec ceux de la règle portée (coup ou « à fond »)
    m.copie.clear(); m.figes.clear(); m.figes.addAll(figes)
    for ((code, side) in BLOCS) {
        val d = blocsRegle[cleBloc(code, side)] ?: donneesBloc(code, src, side) ?: continue
        m.copie[cleBloc(code, side)] = d
        if (d.contentEquals(donneesBloc(code, slot, side))) continue
        Miroir.reponsesEcriture++
        scuf.send(ScufProtocol.read(code + 1, slot, side, *IntArray(d.size) { d[it].toInt() and 0xFF }))
    }
    val lumSrc = Miroir.eclairageLu[src]?.let { Eclairages.depuisLecture(it) }
    val lumSlot = Miroir.eclairageLu[slot]?.let { Eclairages.depuisLecture(it) }
    if (lumSrc != null && (lumSlot == null || !Eclairages.identiques(lumSrc, lumSlot, slot))) scuf.send(Eclairages.ecriture(slot, lumSrc))
    m.slot = slot; m.source = src; m.coup = coup
    scuf.miroirPresent = true
    fun attendre(n: Int) {
        if (!scuf.inactif() && n < 40) { main.postDelayed({ attendre(n + 1) }, 100L); return }
        m.construction = false; m.pret = true
        m.etat = "prêt : profil ${slot + 1} (copie du profil ${src + 1}, ${if (m === Miroir) "coup ${nomCourt(coup)}" else if (m === MiroirFond) "à fond ${nomCourt(coup.substringBefore("|"))}" else "prépare ${nomCourt(coup.substringBefore("|"))}"})"
        noterJournal(if (m === MiroirOracle) "Oracle" else "Miroir", "${nomMiroir(m)} prêt", m.etat, true)
    }
    attendre(0)
}

/* ---------------- Mise à jour au repos ---------------- */
/** Blocs du profil joué qui ont changé depuis la copie (hors stick droit) : réécrits dans le miroir, manette au repos. */
internal fun MainActivity.miroirMettreAJour() { for (m in miroirs) miroirMettreAJour(m) }

private fun MainActivity.miroirMettreAJour(m: EtatMiroir) {
    val slot = m.slot ?: return; val src = m.source ?: return
    if (!m.pret || miroirActif() || !auRepos() || src != scufProfile) return
    if (m === MiroirOracle && reciblerOracle(src)) return   // 3.555 : la prévision a changé : le profil prépare l'autre tir
    if ((if (m === Miroir) coupMiroirVoulu(src) else signatureFond(src, m.coup?.substringBefore("|"))) != m.coup) { restaurerUn(m, if (m === Miroir) "technique du coup changée" else "règles « à fond » changées"); planifierMiroir(); return }
    for ((code, side) in BLOCS) {
        if (cleBloc(code, side) in m.figes) continue
        val d = donneesBloc(code, src, side) ?: continue
        if (d.contentEquals(m.copie[cleBloc(code, side)])) continue
        m.copie[cleBloc(code, side)] = d
        Miroir.reponsesEcriture++
        scuf.send(ScufProtocol.read(code + 1, slot, side, *IntArray(d.size) { d[it].toInt() and 0xFF }))
    }
}

private fun MainActivity.miroirAJour(m: EtatMiroir): Boolean {
    val src = m.source ?: return false
    return BLOCS.all { (code, side) -> cleBloc(code, side) in m.figes || donneesBloc(code, src, side)?.contentEquals(m.copie[cleBloc(code, side)]) != false }
}

/* ---------------- Bascule ---------------- */
internal fun MainActivity.miroirPourCoup(regle: String?): Boolean =
    miroirAutorise() && Miroir.pret && !miroirActif() && regle != null && regle == Miroir.coup && Miroir.source == scufProfile && scufActive == Miroir.source && !coupParBord[1]

/** 3.541 : tir maintenu : le miroir « à fond » est prêt et porte exactement les règles « à fond » voulues maintenant. */
internal fun MainActivity.miroirPourFond(): Boolean = miroirFondAutorise() && miroirPourFondDe(MiroirFond)

internal fun MainActivity.miroirPourFondDe(m: EtatMiroir): Boolean =
    m.pret && !miroirActif() && m.source == scufProfile && scufActive == m.source &&
        m.coup?.substringBefore("|").let { r -> r != null && (directionPendantFond(1) ?: getSharedPreferences("etat", Context.MODE_PRIVATE).getString("sFond_${scufProfile}_1", null)) == r && signatureFond(scufProfile, r) == m.coup }

internal fun MainActivity.basculerMiroir(m: EtatMiroir = Miroir): Boolean {
    val slot = m.slot ?: return false
    if (!scuf.ready) return false
    if (!miroirAJour(m)) m.pasAJour++
    m.actif = true; m.depuis = System.currentTimeMillis(); m.bascules++
    Miroir.ackAttendus++
    scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, slot), enTete = true)
    main.postDelayed({ Miroir.ackAttendus = 0 }, 1500L)
    val depuis = m.depuis; val limite = if (m === Miroir) 3000L else 10_000L
    main.postDelayed({ if (m.actif && m.depuis == depuis) retourMiroir("sécurité : ${limite / 1000} s sur le miroir", m) }, limite)
    return true
}

internal fun MainActivity.retourMiroirActif(raison: String) { miroirs.firstOrNull { it.actif }?.let { retourMiroir(raison, it) } }

internal fun MainActivity.retourMiroir(raison: String, m: EtatMiroir = Miroir) {
    if (!m.actif) return
    val src = m.source ?: return
    m.actif = false; m.retours++; Miroir.retourA = System.currentTimeMillis()
    if (m === Miroir) { coupMiroir[0] = false; coupMiroir[1] = false }
    Miroir.ackAttendus++
    scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, src), enTete = true)
    main.postDelayed({ Miroir.ackAttendus = 0 }, 1500L)
    if (!raison.startsWith("fin du coup") && !raison.startsWith("fin du tir")) noterJournal("Miroir", "retour sur le profil ${src + 1}", raison, true)
    // 3.541 : retour forcé pendant le tir maintenu : les règles « à fond » sont écrites normalement sur le profil joué
    if (m.porteFond() && !raison.startsWith("fin du tir") && stickAFond[1]) main.post { ecrireReglesFond("$raison : règles « à fond » écrites") }
    if (m.porteFond()) main.post { appliquerVoulues() }   // 3.552 : les demandes mises en attente pendant le tir partent
}

internal fun MainActivity.ecrireReglesFond(raison: String) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    (directionPendantFond(1) ?: p.getString("sFond_${pr}_1", null))?.let { demanderStick(1, it, raison) }
    for (c in 0..1) p.getString("gFond_${pr}_1_$c", null)?.let { demanderAction(c, it, raison) }
    if (autreStickPousse[1]) p.getString("sPousse_${pr}_0", null)?.let { demanderStick(0, it, raison) }   // 3.547
}

/* ---------------- Remise du profil emprunté ---------------- */
internal fun MainActivity.restaurerMiroir(raison: String) { for (m in miroirs) restaurerUn(m, raison) }

internal fun MainActivity.restaurerUn(m: EtatMiroir, raison: String) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val s = p.getString(m.cleSauve, null)
    if (m.actif) retourMiroir(raison, m)
    m.pret = false; m.construction = false
    scuf.miroirPresent = miroirs.any { it !== m && it.slot != null }
    if (s == null) { m.slot = null; m.source = null; return }
    val parts = s.split("|")
    val slot = parts.getOrNull(0)?.toIntOrNull()
    if (slot == null || slot !in 0..2 || !scuf.ready) { if (!scuf.ready) return; p.edit().remove(m.cleSauve).apply(); m.slot = null; return }
    var n = 0
    parts.getOrNull(2)?.split(";")?.forEach { e ->
        val kv = e.split("="); if (kv.size != 2) return@forEach
        val code = kv[0].substringBefore(":").toIntOrNull() ?: return@forEach; val side = kv[0].substringAfter(":").toIntOrNull() ?: return@forEach
        val d = try { deHexa(kv[1]) } catch (_: Throwable) { return@forEach }
        Miroir.reponsesEcriture++; n++
        scuf.send(ScufProtocol.read(code + 1, slot, side, *IntArray(d.size) { d[it].toInt() and 0xFF }))
    }
    parts.getOrNull(3)?.takeIf { it.isNotEmpty() }?.let { h -> try { Eclairages.depuisLecture(deHexa(h))?.let { scuf.send(Eclairages.ecriture(slot, it)) } } catch (_: Throwable) { } }
    p.edit().remove(m.cleSauve).apply()
    m.slot = null; m.source = null; m.coup = null; m.copie.clear(); m.figes.clear(); m.reglesSticks.clear()
    m.etat = "profil ${slot + 1} remis ($raison)"
    noterJournal("Miroir", "profil ${slot + 1} remis comme avant", "$raison ($n blocs)", true)
}

/** À la connexion : un miroir resté d'une session précédente est remis (en revenant d'abord sur le profil joué si la manette est restée dessus). */
internal fun MainActivity.miroirAuDemarrage() {
    for (m in miroirs) {
        val s = getSharedPreferences("etat", Context.MODE_PRIVATE).getString(m.cleSauve, null) ?: continue
        val parts = s.split("|"); val slot = parts.getOrNull(0)?.toIntOrNull(); val src = parts.getOrNull(1)?.toIntOrNull()
        if (slot != null && src != null && scufActive == slot) {
            Miroir.ackAttendus++
            scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, src))
            main.postDelayed({ Miroir.ackAttendus = 0 }, 1500L)
        }
        m.slot = slot; m.source = src
        restaurerUn(m, "miroir resté de la session précédente")
    }
    planifierMiroir(15_000L)
}

internal fun MainActivity.texteMiroir(): String =
    "Miroir : ${if (!miroirAutorise()) "coupé" else Miroir.etat} · ${Miroir.bascules} bascules, ${Miroir.retours} retours, ${Miroir.remises} remises (profil choisi à la main), ${Miroir.pasAJour} coups avec un miroir pas tout à fait à jour" +
    "\nMiroir « à fond » : ${if (!miroirFondAutorise()) "coupé" else MiroirFond.etat} · ${MiroirFond.bascules} bascules, ${MiroirFond.retours} retours, ${MiroirFond.pasAJour} tirs avec un miroir pas tout à fait à jour, $demandesApresTir demandes mises en attente jusqu'à la fin du tir" +
    "\n" + texteOracle()
