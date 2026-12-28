package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.587 : cache sur L2 et R2 (jeux d'aventure). Dans ces jeux le stick droit est la caméra : les deux profils libres
 * n'avaient rien à préparer. Le premier porte maintenant les réglages « L2 tenue », le second ceux de « R2 tenue ».
 * Mesuré sur la manette (22/12/2026) : bascule 18 ms, sans accroc, contre 31 ms d'écriture après 150 ms d'attente.
 *
 * À l'appui, la manette bascule tout de suite. Si la gâchette est encore tenue 150 ms plus tard, les mêmes réglages sont écrits sur le profil joué
 * pendant que vous jouez sur l'autre, puis la manette y revient : les deux profils ont alors le même contenu, rien ne change en main, et toutes les
 * autres règles (coup rapide, appui long, L2 + R2…) marchent comme avant. Un petit appui revient au profil joué sans rien écrire.
 */
/** 3.588 : tous les jeux d'aventure ; 3.589 : F1 aussi, la direction change dès le début du freinage. KCD2 aussi : L2 / R2 y remplacent le cache des attaques (interrupteur coupé : il revient). */
internal val JEUX_CACHE_GACHETTES = setOf("cp2077", "swo", "horizon", "got", "w3", "dav", "kcd2", "wolong", "banishers", "f1")

internal val MiroirL2 = EtatMiroir("l2", "miroirSauve4")
internal val MiroirR2 = EtatMiroir("r2", "miroirSauve5")
private val cachesG = listOf(MiroirL2, MiroirR2)

internal object StatsCacheG { var retours = 0; var courts = 0; var coupes = 0; var gardes = 0; var ecritMs = 0L; val refus = LinkedHashMap<String, Int>() }

internal fun cacheGachetteActif(): EtatMiroir? = cachesG.firstOrNull { it.actif }

internal fun MainActivity.cacheGachettesActive(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("cacheGachettes", true)

internal fun jeuACacheGachettes(jeuPack: String): Boolean = jeuPack.substringBefore(".") in JEUX_CACHE_GACHETTES

/** Vrai si le jeu en cours met L2 et R2 en cache (interrupteur allumé, pas de mode prudent). */
internal fun MainActivity.cacheGachettesJeu(): Boolean = cacheGachettesActive() && miroirAutorise() && jeuACacheGachettes(jeuAnticipation())   // 3.609 : NBA 2K26 garde ses caches pour les tirs

/** Les réglages que cette gâchette tenue demande : (stick ou gâchette, côté, règle) (fonction pure, testée). */
internal fun reglesTenueDe(lire: (String) -> String?, pr: Int, s: Int): List<Triple<Boolean, Int, String>> =
    (0..1).mapNotNull { st -> lire("sTient_${pr}_${s}_$st")?.let { Triple(true, st, it) } } + listOfNotNull(lire("tient_${pr}_$s")?.let { Triple(false, 1 - s, it) })

private fun MainActivity.reglesCache(src: Int, s: Int) = getSharedPreferences("etat", Context.MODE_PRIVATE).let { p -> val l = reglesTenueDe({ k -> p.getString(k, null) }, src, s); if (s == 1 && cacheSprint()) reglesSprint(l) { side -> p.getString("gPousse_${src}_0_$side", null) } else l }
/** 18.4, FC 24 : le profil 3 ne servait à rien (un seul geste tenu, déjà sur le profil 2) : il porte le sprint, R2 tenue et ses palettes. */
internal fun MainActivity.cacheSprint(): Boolean = PalettesPretes.actif && !EnLigne.actif && miroirAutorise() && jeuAnticipation().substringBefore(".") == "fc24" && reglesEffectives(1).isNotEmpty()
/** Pendant un sprint, le stick gauche est poussé : L2 et R2 prennent les réglages de ce moment, sauf si R2 en donne déjà un (fonction pure, testée). */
internal fun reglesSprint(l: List<Triple<Boolean, Int, String>>, pousse: (Int) -> String?): List<Triple<Boolean, Int, String>> = l + (0..1).filter { side -> l.none { !it.first && it.second == side } }.mapNotNull { side -> pousse(side)?.let { Triple(false, side, it) } }
/** 18.4 : palettes prêtes : les courbes des sticks du profil joué bougent sans arrêt (départ, arrêt net) ; celles du profil prêt sont celles de repos, elles suffisent pendant la tenue. */
private fun MainActivity.sticksLibres(s: Int): Set<String> = if (!palettesPretes(s)) emptySet() else STICK_CODES.flatMap { c -> if (cacheSprint()) listOf("$c:0", "$c:1") else listOf("$c:0") }.toSet()

/** Après le profil du geste tenu : celui du sprint. */
internal fun MainActivity.construireSprint() {
    val m = MiroirR2; val src = scufProfile; val cle = "$src:${jeuAnticipation()}"
    if (IaFigee.active || m.slot != null || !scuf.ready || bancActif || prechauffeEnCours || scufActive != src || oracleImpossiblePour == cle) return
    if (MiroirOracle.slot != null) restaurerUn(MiroirOracle, "place laissée au sprint")
    fun plusTard(ms: Long) { main.postDelayed({ if (cacheSprint()) construireSprint() }, ms) }
    if (miroirEnConstruction() || !auReposMiroir() || coupEnCours()) { m.etat = "en attente : manette pas au repos"; plusTard(5000L); return }
    val blocs = HashMap<String, ByteArray>(); val figes = HashSet<String>()
    for ((st, side, v) in reglesCache(src, 1)) {
        val l = tramesListe(cleTrames(st, side, v + suffixeRegle(st, side, v), src)) ?: run { m.etat = "en attente : réglages pas encore préparés"; planifierPrechauffe(3000L); plusTard(30_000L); return }
        for (t in l) { val code = t.cle.substringBefore(":").toIntOrNull() ?: continue; blocs["$code:$side"] = t.attendu; figes.add("$code:$side") }
    }
    lancerConstruction(m, src, signatureCacheG(m, src), blocs, figes)
}

/**
 * 16.0 : L2 ne change que la visée, et la visée s'écrit directement (15.5) : le profil prêt ne sert plus. Il coûtait à chaque visée deux changements de profil, qui coupent un instant le flux de la manette,
 * en plus de la même écriture, et environ 45 messages à chaque construction (fonction pure, testée).
 */
internal fun cacheL2Inutile(regles: List<Triple<Boolean, Int, String>>, s: Int, sansReponse: Boolean): Boolean = s == 0 && sansReponse && regles.isNotEmpty() && regles.all { it.first && it.second == 1 && Visee.est(it.third) }
private fun MainActivity.aPreparer(src: Int, s: Int): Boolean = reglesCache(src, s).let { it.isNotEmpty() && !cacheL2Inutile(it, s, rafalePossible() && !modePrudent()) } || palettesAPreparer(s)   // 18.1

private fun MainActivity.suffixeRegle(stick: Boolean, side: Int, v: String): String = if (stick) (if (side == 1) suffixeBord(v) else "") else suffixeGachette(side, v)

internal fun MainActivity.signatureCacheG(m: EtatMiroir, src: Int): String =
    (if (m === MiroirL2) "L2 tenue|" else "R2 tenue|") + reglesCache(src, if (m === MiroirL2) 0 else 1).joinToString("|") { (st, side, v) -> v + suffixeRegle(st, side, v) }

internal fun MainActivity.construireCacheGachettes() {
    if (IaFigee.active || !scuf.ready || bancActif || prechauffeEnCours) return
    val src = scufProfile
    if (scufActive != src || fondImpossiblePour == "$src:${jeuAnticipation()}" || oracleImpossiblePour == "$src:${jeuAnticipation()}") return
    if (MiroirFond.slot != null) restaurerUn(MiroirFond, "place laissée à L2 et R2")
    if (MiroirOracle.slot != null) restaurerUn(MiroirOracle, "place laissée à L2 et R2")
    if (miroirEnConstruction()) { main.postDelayed({ construireMiroirFond() }, 5000L); return }
    val m = cachesG.firstOrNull { it.slot == null && aPreparer(src, if (it === MiroirL2) 0 else 1) } ?: return
    val s = if (m === MiroirL2) 0 else 1
    if (!auReposMiroir() || coupEnCours()) { m.etat = "en attente : manette pas au repos"; main.postDelayed({ construireMiroirFond() }, 5000L); return }
    val blocs = HashMap<String, ByteArray>(); val figes = HashSet<String>()
    for ((st, side, v) in reglesCache(src, s)) {
        val l = tramesListe(cleTrames(st, side, v + suffixeRegle(st, side, v), src))
            ?: run { m.etat = "en attente : réglages pas encore préparés"; planifierPrechauffe(3000L); main.postDelayed({ construireMiroirFond() }, 30_000L); return }
        for (t in l) { val code = t.cle.substringBefore(":").toIntOrNull() ?: continue; blocs["$code:$side"] = t.attendu; figes.add("$code:$side") }
    }
    lancerConstruction(m, src, signatureCacheG(m, src), blocs, figes)
    main.postDelayed({ construireMiroirFond() }, 6000L)   // l'autre gâchette ensuite
}

private fun MainActivity.signatureRegle(side: Int, id: String): String? =
    regleStickDe(id, side)?.let { signatureStick(side, it.action, it.jeu?.id, it.reglage?.id) + (if (side == 1 && it.jeu != null) suffixeBord(id) else "") }

/** Règle qu'un stick a sur le cache : celle de la gâchette tenue si elle en a une, sinon celle du profil joué (fonction pure, testée). */
internal fun regleSurCache(regles: List<Triple<Boolean, Int, String>>, side: Int, joue: String?): String? = regles.firstOrNull { it.first && it.second == side }?.third ?: joue

/** 3.607 : le cache où l'on joue porte déjà la courbe demandée : aucune raison de le quitter (ex. coup prévu avec L2, même courbe que le tir). */
internal fun MainActivity.cachePorteDeja(side: Int, id: String): Boolean {
    val m = cacheGachetteActif() ?: return false; val src = m.source ?: return false
    val ici = regleSurCache(reglesCache(src, if (m === MiroirL2) 0 else 1), side, getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurStick_${src}_$side", null)) ?: return false
    val a = signatureRegle(side, id) ?: return false
    if (a != signatureRegle(side, ici)) return false
    StatsCacheG.gardes++
    return true
}

/** À l'appui : bascule sur le profil prêt. Faux = les réglages s'écrivent comme avant. */
internal fun MainActivity.basculerGachette(s: Int): Boolean {
    if (!cacheGachettesJeu() && !(s == 1 && cacheSprint())) return false
    val m = cachesG[s]
    if (!aPreparer(scufProfile, s)) return false   // 15.0 : cette gâchette ne change aucun réglage : rien à préparer, et ce n'est pas un refus
    val refus = when {
        !m.pret || m.source != scufProfile || scufActive != m.source -> "cache pas prêt"
        miroirActif() -> "déjà sur un autre profil"
        gachetteTenue[1 - s] -> "autre gâchette tenue"
        coupEnCours() || coupActif[1] -> "coup rapide en cours"
        signatureCacheG(m, scufProfile) != m.coup -> "règles changées"
        !miroirAJour(m, sticksLibres(s)) -> "profil pas à jour"
        else -> null
    }
    if (refus != null) { StatsCacheG.refus[refus] = (StatsCacheG.refus[refus] ?: 0) + 1; return false }
    return basculerMiroir(m)
}

/** Petit appui, ou relâchement : retour tout de suite sur le profil joué. */
internal fun MainActivity.gachetteCacheLachee(s: Int) {
    val m = cachesG[s]
    if (!m.actif) return
    if (!reglesTenueEnvoyees[s]) StatsCacheG.courts++
    retourMiroir("gâchette lâchée", m)
}

/** Encore tenue après 150 ms : les réglages s'écrivent sur le profil joué ; quand tout est parti, retour (même contenu, rien ne change en main). */
internal fun MainActivity.retourApresEcriture(s: Int, depuis: Long = cachesG[s].depuis) {
    val m = cachesG[s]
    if (!m.actif || m.depuis != depuis || PalettesPretes.sur == s) return   // 18.1 : palettes prêtes, la manette reste sur ce profil jusqu'au lâcher
    if (fileAuto.estVide() && !calculEnAttente && scuf.inactif()) {
        StatsCacheG.retours++; StatsCacheG.ecritMs += System.currentTimeMillis() - depuis
        retourMiroir("gâchette : réglages écrits", m); return
    }
    main.postDelayed({ retourApresEcriture(s, depuis) }, 15L)
}

/** Une demande arrive pendant qu'on joue sur le cache d'une gâchette : seul un vrai geste du stick doit y mettre fin (fonction pure, testée). */
internal fun gesteCoupeCacheG(raison: String): Boolean = estPrioritaire(raison) && !raison.startsWith("armement")

internal fun MainActivity.texteCacheGachettes(): String {
    if (!cacheGachettesActive()) return "Cache L2 / R2 : coupé"
    if (cacheSprint()) return "Cache du sprint (R2) : ${MiroirR2.etat}, ${MiroirR2.bascules} bascules" + (if (StatsCacheG.refus.isEmpty()) "" else " · pas utilisé : " + StatsCacheG.refus.entries.joinToString(", ") { "${it.key} ${it.value} fois" })
    if (!cacheGachettesJeu()) return "Cache L2 / R2 : pas utilisé dans ce jeu"
    val st = StatsCacheG
    return "Cache L2 / R2 · L2 : ${if (MiroirL2.slot == null && !aPreparer(scufProfile, 0)) "pas besoin, écrite directement" else MiroirL2.etat}, ${MiroirL2.bascules} bascules · R2 : ${if (MiroirR2.slot == null && !aPreparer(scufProfile, 1)) "rien à préparer dans ce pack" else MiroirR2.etat}, ${MiroirR2.bascules} bascules · ${st.courts} petits appuis, ${st.coupes} coupés par un geste, ${st.gardes} gestes déjà couverts par le cache" +
        (if (st.retours > 0) " · retour après écriture : ${st.ecritMs / st.retours} ms en moyenne (${st.retours} fois)" else "") +
        (if (st.refus.isEmpty()) "" else " · pas utilisé : " + st.refus.entries.joinToString(", ") { "${it.key} ${it.value} fois" })
}
