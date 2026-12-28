package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.519 :
 * 1. Mode prudent : un interrupteur coupe tout ce qui a été ajouté depuis la 3.513 ; l'appli se comporte comme la 3.512 (les corrections de défauts restent).
 * 3. Vérification : à la connexion, ce que la manette contient est comparé à ce que l'appli doit y avoir (réglages de repos), et seuls les blocs
 *    différents sont réécrits ; manette au repos, la courbe des sticks et des gâchettes est relue toutes les 2 min ; un bloc perdu est réécrit aussitôt.
 */
internal fun MainActivity.modePrudent(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("modePrudent", false)

internal fun MainActivity.basculerModePrudent(actif: Boolean) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    p.edit().putBoolean("modePrudent", actif).apply()
    oublierTramesPretes()
    if (actif) restaurerMiroir("mode prudent")   // 3.526
    noterJournal("Réglage auto", if (actif) "mode prudent activé" else "mode prudent coupé", if (actif) "nouveautés depuis la 3.513 coupées" else "toutes les nouveautés actives", false)
    reecrireRepos("mode prudent")
    toast("Fil d'envoi : pris en compte au prochain lancement de l'appli")
}

/** Réglages de repos voulus maintenant (sticks et gâchettes). */
internal fun MainActivity.ciblesRepos(): List<CiblePrechauffe> {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    return listOf(true to 0, true to 1, false to 0, false to 1).mapNotNull { (st, s) ->
        val v = (if (st) retourStick(s) else retourGachette(s)) ?: p.getString(if (st) "valeurStick_${pr}_$s" else "valeurGachette_${pr}_$s", null)
        v?.let { CiblePrechauffe(st, s, it) }
    }
}

/** Réécrit les réglages de repos : seuls les blocs différents de ce que la manette contient partent ; renvoie le nombre de blocs envoyés. */
internal fun MainActivity.reecrireRepos(raison: String): Int {
    if (!scuf.ready || EnLigne.actif) return 0
    val avant = envoisCompteur
    for (c in ciblesRepos()) appliquerCible(c, raison)
    return envoisCompteur - avant
}

internal var envoisCompteur = 0

/* ---------- À la connexion ---------- */
private var verifJeton = 0
internal fun MainActivity.planifierVerificationDemarrage() {
    val j = ++verifJeton
    main.postDelayed({ if (j == verifJeton) verificationDemarrage(0) }, 8000L)
    planifierControleRepos()
    planifierTranches()   // 3.522
    fondImpossiblePour = null; oracleImpossiblePour = null   // 3.527 : nouvel essai du miroir à chaque connexion
    main.postDelayed({ lireBoutonsDesProfils() }, 12_000L)
}
private fun MainActivity.verificationDemarrage(essai: Int) {
    if (!scuf.ready) return
    val pr = scufProfile
    val lu = listOf(0x63, 0x65).all { c -> (0..1).all { s -> cfg[cfgKey(c, pr, s)] != null } }
    if (!lu || jeuTousEnCours || prechauffeEnCours || bancActif || stickAmplitude[0] > 0.2f || stickAmplitude[1] > 0.2f || gachetteTenue[0] || gachetteTenue[1] || coupEnCours()) {
        if (essai < 10) main.postDelayed({ verificationDemarrage(essai + 1) }, 3000L); return
    }
    remettreTouchesEssai()   // 3.590
    identRemettre()   // 5.33
    miroirAuDemarrage()   // 3.526
    ecrireZonesDepart()   // 9.5
    if (EnLigne.actif) { connexionEnLigne(); return }   // 13.5
    val avant = HashMap(envoiMs)
    val n = reecrireRepos("vérification au démarrage")
    val noms = envoiMs.filter { (k, t) -> avant[k] != t }.keys.mapNotNull { k -> k.split(":").takeIf { it.size == 3 }?.let { nomBlocEnvoi(it[0].toInt(), it[2].toInt()) } }.joinToString(", ")   // 3.601
    noterJournal("Liaison", "vérification au démarrage", if (n == 0) "tout est en place dans la manette" else "$n blocs différents réécrits : $noms", n > 0)
}

/* ---------- Contrôle au repos ---------- */
internal const val CONTROLE_REPOS_MS = 120_000L
private var controleJeton = 0
private fun MainActivity.planifierControleRepos() {
    val j = ++controleJeton
    fun tick() {
        if (j != controleJeton) return
        main.postDelayed({ if (j == controleJeton) { controleRepos(); tick() } }, CONTROLE_REPOS_MS)
    }
    tick()
}
private fun MainActivity.controleRepos() {
    if (!scuf.ready || EnLigne.actif || prechauffeEnCours || bancActif || coupEnCours() || courbeProvisoire()) return
    miroirMettreAJour(); if (MiroirFond.slot == null) construireMiroirFond(); if (MiroirOracle.slot == null) construireMiroirOracle()   // 3.526, 3.541, 3.555
    if (stickAmplitude[0] > 0.2f || stickAmplitude[1] > 0.2f || gachetteTenue[0] || gachetteTenue[1]) return
    val pr = scufProfile; val t = System.currentTimeMillis()
    for (code in listOf(0x63, 0x65)) for (s in 0..1) {
        val k = cfgKey(code, pr, s); val att = dernierEnvoi[k] ?: continue
        attenteVerif[k] = att.copyOf(); lectureDemandee[k] = t
        scuf.send(ScufProtocol.read(code, pr, s))
    }
}

/* ---------- Réécriture après une perte ---------- */
private val derniereReecriture = HashMap<String, Long>()
/** Délai minimum entre deux réécritures d'un même bloc (évite une boucle si la manette refusait un réglage) : fonction pure, testée. */
internal fun reecritureAutorisee(derniere: Long?, maintenant: Long): Boolean = derniere == null || maintenant - derniere >= 10_000L
internal fun MainActivity.reecrireApresPerte(cle: String) {
    val parts = cle.split(":"); if (parts.size != 3) return
    val code = parts[0].toIntOrNull() ?: return; val pr = parts[1].toIntOrNull() ?: return; val side = parts[2].toIntOrNull() ?: return
    if (pr != scufProfile || side !in 0..1) return
    val t = System.currentTimeMillis()
    if (!reecritureAutorisee(derniereReecriture[cle], t)) return
    derniereReecriture[cle] = t
    val stick = code in STICK_CODES
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val v = p.getString(if (stick) "valeurStick_${pr}_$side" else "valeurGachette_${pr}_$side", null) ?: return
    main.postDelayed({ if (!prechauffeEnCours && !bancActif) { appliquerCible(CiblePrechauffe(stick, side, v), "réécriture après une perte"); noterJournal("Liaison", "bloc perdu réécrit", cle, true) } }, 150L)
}
