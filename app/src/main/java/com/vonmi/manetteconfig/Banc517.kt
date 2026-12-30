package com.vonmi.manetteconfig

import android.content.Context
import android.os.SystemClock

/*
 * 3.517 :
 * 1. Préchauffe du pack : après l'application d'un pack (et sur demande), chaque réglage du pack (règles des sticks et des gâchettes) est écrit
 *    une fois, manette au repos, pour que ses blocs soient prêts ; puis la base revient. Interrompue dès qu'on touche un stick ou une gâchette.
 * 3. Banc d'essai de la liaison : manette posée, l'appli écrit 10 fois en alternance la courbe du stick droit (et ses deux autres blocs)
 *    dans chaque mode (avec ou sans réponse, lien rapide ou équilibré) et mesure le temps jusqu'à ce que la manette ait le réglage ;
 *    elle mesure aussi le changement de profil (temps et coupure des entrées). Elle garde ensuite le mode le plus rapide.
 * 5. Comparaison entre journaux : chaque journal exporté donne ses chiffres depuis le précédent, avec l'écart.
 */

private fun MainActivity.bouge(): Boolean = stickAmplitude[0] > 0.2f || stickAmplitude[1] > 0.2f || gachetteTenue[0] || gachetteTenue[1]
private fun maintenantMs() = SystemClock.uptimeMillis()

/* ------------------------------------------------ 1. Préchauffe ------------------------------------------------ */
internal var prechauffeEnCours = false
private var prechauffeJeton = 0
internal class CiblePrechauffe(val stick: Boolean, val side: Int, val regle: String)

internal fun MainActivity.planifierPrechauffe(delai: Long = 5000L) {
    val j = ++prechauffeJeton
    main.postDelayed({ if (j == prechauffeJeton) prechauffer() }, delai)
}


/** Réglages du pack (règles des sticks et des gâchettes du profil) dont les blocs ne sont pas encore prêts. */
internal fun MainActivity.ciblesPrechauffe(): List<CiblePrechauffe> {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    val l = LinkedHashMap<String, CiblePrechauffe>()
    for ((k, v) in p.all) {
        if (v !is String || k.length < 2 || !k[1].isUpperCase()) continue
        val stick = k[0] == 's'
        if (!stick && k[0] != 'g') continue
        val parts = k.split('_')
        if (parts.size < 3 || parts[1] != pr.toString()) continue
        val side = parts.last().toIntOrNull()?.takeIf { it in 0..1 } ?: continue
        val ok = if (stick) regleStickDe(v, side)?.jeu != null else regleGachetteDe(v, side)?.jeu != null
        if (!ok) continue
        val cle = cleTrames(stick, side, v + (if (stick && side == 1) suffixeBord(v) else if (!stick) suffixeGachette(side, v) else ""), pr)
        if (!tramesPretesPour(cle)) l[cle] = CiblePrechauffe(stick, side, v)
    }
    // 3.621 : les courbes de la triple courbe, posées sans règle dans les menus
    val jeu = jeuAnticipation().substringBefore(".")
    if (TripleCourbe.actif(jeu)) for (v in listOf(TripleCourbe.depart(jeu), TripleCourbe.conduite(jeu))) {
        val cle = cleTrames(true, 0, v, pr)
        if (regleStickDe(v, 0)?.jeu != null && !tramesPretesPour(cle)) l[cle] = CiblePrechauffe(true, 0, v)
    }
    if (TirAPart.actif(jeu)) {   // 15.7
        val cle = cleTrames(true, 1, TirAPart.REGLE + suffixeBord(TirAPart.REGLE), pr)
        if (!tramesPretesPour(cle)) l[cle] = CiblePrechauffe(true, 1, TirAPart.REGLE)
    }
    if (ViseeTir.utile(jeu)) {   // 15.8
        val v = ViseeTir.regle(jeu); val cle = cleTrames(true, 1, v + suffixeBord(v), pr)
        if (!tramesPretesPour(cle)) l[cle] = CiblePrechauffe(true, 1, v)
    }
    if (VolantAPart.actif(jeu)) {   // 15.9
        val v = VolantAPart.regle(jeu); val cle = cleTrames(true, 0, v, pr)
        if (!tramesPretesPour(cle)) l[cle] = CiblePrechauffe(true, 0, v)
    }
    return l.values.toList()
}

internal fun MainActivity.appliquerCible(c: CiblePrechauffe, raison: String) {
    if (c.stick) regleStickDe(c.regle, c.side)?.let { actionStickAppliquer(c.side, it.action, raison = raison, jeuId = it.jeu?.id, reglageId = it.reglage?.id) }
    else regleGachetteDe(c.regle, c.side)?.let { actionGachetteAppliquer(c.side, it.action, raison = raison, jeuId = it.jeu?.id, reglageId = it.reglage?.id) }
}

internal fun MainActivity.prechauffer(manuel: Boolean = false) {
    if (!scuf.ready || EnLigne.actif || SansAide.actif && !manuel || prechauffeEnCours || bancActif || (modePrudent() && !manuel)) return
    if (bouge()) { if (!manuel) planifierPrechauffe(3000L) else toast("Pose la manette, puis recommence"); return }
    if (jeuTousEnCours && !manuel) { planifierPrechauffe(500L); return }   // 3.601 : le jeu finit de s'écrire
    val cibles = ciblesPrechauffe()
    if (cibles.isEmpty()) { if (manuel) toast("Tous les réglages du pack sont déjà prêts") else planifierMiroir(300L); return }
    val fantome = fantomePossible()
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    val bases = listOf(true to 0, true to 1, false to 0, false to 1).mapNotNull { (st, s) ->
        p.getString(if (st) "valeurStick_${pr}_$s" else "valeurGachette_${pr}_$s", null)?.let { CiblePrechauffe(st, s, it) } }
    prechauffeEnCours = true
    val debut = maintenantMs()
    var faits = 0
    fun fin(interrompue: Boolean) {
        // 3.519 : interrompue par un coup : le stick droit est rendu par la fin du coup (retour normal), pas écrasé ici
        if (!fantome) for (b in bases) if (!(interrompue && b.stick && b.side == 1 && coupEnCours())) appliquerCible(b, "fin de la préchauffe")
        prechauffeEnCours = false
        noterJournal("Réglage auto", (if (fantome) "profil fantôme" else "préchauffe du pack") + (if (interrompue) " interrompu (manette touchée)" else ""),
            "$faits réglages sur ${cibles.size} prêts en ${(maintenantMs() - debut) / 100 / 10.0} s" + if (fantome) ", dans le téléphone, rien écrit dans la manette" else "", false)
        if (manuel) toast("Préchauffe : $faits réglages prêts" + if (interrompue) " (interrompue)" else "")
        main.postDelayed({ appliquerVoulues() }, 50L)
        if (interrompue) planifierPrechauffe(if (fantome) 5000L else 15000L) else planifierMiroir(if (fantome) 200L else 3000L)   // 3.526, 3.601
    }
    fun etape(i: Int, attente: Int) {
        if (!scuf.ready) { prechauffeEnCours = false; return }
        if (bouge()) { fin(true); return }
        if (fantome) {   // 3.601
            if (i >= cibles.size) { fin(false); return }
            if (scufProfile != pr || !fantomePossible()) { fin(true); return }
            try { preparerFantome(cibles[i]); faits++ } catch (e: Throwable) { noterJournal("Réglage auto", "profil fantôme : technique non préparée", "${cibles[i].regle} (${e.javaClass.simpleName})", false) }
            main.postDelayed({ etape(i + 1, 0) }, 5L); return
        }
        if (!scuf.inactif() && attente < 50) { main.postDelayed({ etape(i, attente + 1) }, 30L); return }
        if (i >= cibles.size) { fin(false); return }
        appliquerCible(cibles[i], "préchauffe"); faits++
        main.postDelayed({ etape(i + 1, 0) }, 60L)
    }
    etape(0, 0)
}

/* ------------------------------------------------ 3. Banc d'essai ------------------------------------------------ */
internal var bancActif = false
private var bancProfil = false
internal var bancAttente: ((Int, ByteArray) -> Unit)? = null
private var ecartMax = 0L
private var dernierFluxBanc = 0L
internal const val BANC_TOURS = 10

internal fun bancEcartFlux() {
    if (!bancActif) return
    val t = maintenantMs()
    if (dernierFluxBanc > 0L) ecartMax = maxOf(ecartMax, t - dernierFluxBanc)
    dernierFluxBanc = t
}

/** Réponse de la manette pendant le banc : vrai si elle lui est réservée (l'appli ne la traite pas). */
internal fun bancReponse(code: Int, payload: ByteArray): Boolean {
    if (!bancActif) return false
    bancAttente?.invoke(code, payload)
    return code in setOf(0x64, 0x12, 0x14) || ((bancProfil || TestZone.actif) && (code == ScufProtocol.ACTIVE_PROFILE || code == ScufProtocol.WRITE_ACTIVE_PROFILE))
}

internal fun mediane(l: List<Long>): Long? = if (l.isEmpty()) null else l.sorted()[l.size / 2]

internal fun MainActivity.lienRapideUtile(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("bancLienRapide", true)

/** 3.571 : envoi groupé gardé par le banc d'essai (et pas en mode prudent). */
internal fun MainActivity.envoiGroupeActif(): Boolean = !modePrudent() && getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("bancGroupe", false)
/** Un essai est gardé s'il n'a rien perdu et fait gagner au moins « marge » ms (fonction pure, testée). */
internal fun essaiGarde(reference: Long?, essai: Long?, perdus: Int, mesures: Int, marge: Long): Boolean = reference != null && essai != null && perdus == 0 && mesures >= BANC_TOURS && essai <= reference - marge

private class ModeBanc(val nom: String, val sansRep: Boolean, val rapide: Boolean, val groupe: Boolean = false, val double: Boolean = false) { var refuse = false; val tous = ArrayList<Long>(); val un = ArrayList<Long>(); var perdus = 0 }

internal fun MainActivity.lancerBanc() {
    if (!scuf.ready || bancActif || prechauffeEnCours) return
    if (bouge()) { toast("Pose la manette (sticks et gâchettes lâchés), puis recommence"); return }
    val pr = scufProfile
    val kC = cfgKey(0x63, pr, 1); val kZ = cfgKey(0x11, pr, 1); val kF = cfgKey(0x13, pr, 1)
    fun donnees(k: String): ByteArray? = dernierEnvoi[k]?.copyOf() ?: cfg[k]?.let { if (it.size > 3) it.copyOfRange(3, it.size) else null }
    val courbe = donnees(kC); val zones = donnees(kZ); val forme = donnees(kF)
    if (courbe == null || courbe.size < 3 || zones == null || forme == null) { toast("Lis d'abord la manette (Configurer → Joysticks)"); return }
    val variante = varianteCourbe(courbe) ?: courbe   // 3.581 : l'ancienne variante pouvait redescendre, la manette la refusait
    fun trame(code: Int, d: ByteArray) = ScufProtocol.read(code + 1, pr, 1, *IntArray(d.size) { d[it].toInt() and 0xFF })
    val modes = arrayListOf(ModeBanc("avec réponse, lien équilibré", false, false), ModeBanc("avec réponse, lien rapide", false, true))
    if (scuf.sansReponsePossible()) { modes.add(ModeBanc("sans réponse, lien équilibré", true, false)); modes.add(ModeBanc("sans réponse, lien rapide", true, true))
        // 3.571 : un seul paquet, puis mode radio double débit (seul, puis avec un seul paquet)
        modes.add(ModeBanc("un seul paquet", true, true, groupe = true))
        if (android.os.Build.VERSION.SDK_INT >= 26 && scuf.phyInitial != 2) { modes.add(ModeBanc("double débit", true, true, double = true)); modes.add(ModeBanc("double débit et un seul paquet", true, true, groupe = true, double = true)) } }
    val profils = ArrayList<Long>(); val coupures = ArrayList<Long>(); var profilRefuse = false
    val fluxNormal = if (fluxRapideN + fluxEqN > 0) (fluxRapideMs + fluxEqMs) / (fluxRapideN + fluxEqN) else 0L
    bancActif = true; ecartMax = 0L; dernierFluxBanc = 0L
    toast("Banc d'essai : ne touche pas la manette (environ 1 minute)")
    noterJournal("Liaison", "banc d'essai lancé", "${modes.size} modes × $BANC_TOURS écritures, mode radio au départ : ${if (scuf.phyInitial == 2) "double débit" else if (scuf.phyInitial == 1) "normal" else "inconnu"}", false)

    val origineProfil = scufActive
    var profilTouche = false
    fun attendre(codes: Set<Int>, n: Int, chaque: ((Long) -> Unit)?, fini: (Long?, ByteArray?) -> Unit) {
        val t0 = maintenantMs(); var recu = 0; var clos = false
        bancAttente = { code, pl -> if (!clos && code in codes) { recu++; chaque?.invoke(maintenantMs() - t0); if (recu >= n) { clos = true; bancAttente = null; fini(maintenantMs() - t0, pl) } } }
        main.postDelayed({ if (!clos) { clos = true; bancAttente = null; fini(null, null) } }, 1500L)
    }
    fun terminer(abandon: Boolean) {
        bancAttente = null
        // 3.519 : remet ce que l'appli a écrit en dernier (un coup pendant le banc a pu changer la courbe, ou une de ses trames a pu être remplacée)
        scuf.send(trame(0x63, dernierEnvoi[kC] ?: courbe)); scuf.send(trame(0x11, dernierEnvoi[kZ] ?: zones)); scuf.send(trame(0x13, dernierEnvoi[kF] ?: forme))
        // le profil d'origine revient (au cas où un retour n'aurait pas eu de réponse)
        if (profilTouche && origineProfil != null) scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, origineProfil))
        scuf.send(ScufProtocol.read(0x63, pr, 1))   // 3.571 : l'appli relit la vraie courbe (le banc a lu sa variante)
        val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
        if (abandon) scuf.demanderPhy(scuf.garder2M)
        val sb = StringBuilder("Banc d'essai du ${heure()}${if (abandon) " (interrompu : manette touchée)" else ""} : ")
        sb.append(modes.filter { it.tous.isNotEmpty() }.joinToString(" · ") { m -> "${m.nom} ${mediane(m.tous)} ms" + (if (m.perdus > 0) " (${m.perdus} sans réponse)" else "") })
        if (scuf.phyInitial == 2) sb.append(" · double débit déjà actif")
        for (m in modes) if (m.refuse) sb.append(" · ${m.nom} : refusé")
        val unBloc = mediane(modes.filter { !it.sansRep }.flatMap { it.un })
        unBloc?.let { sb.append(" · un seul bloc : $it ms") }
        val mp = mediane(profils)
        if (profilRefuse) sb.append(" · changement de profil refusé par la manette")
        else if (mp != null) sb.append(" · changement de profil : $mp ms, flux coupé jusqu'à ${coupures.maxOrNull() ?: 0} ms (normal $fluxNormal ms)")
        if (!abandon) {
            val base = modes.filter { !it.groupe && !it.double }
            val avec = base.filter { !it.sansRep && it.tous.isNotEmpty() }.minByOrNull { mediane(it.tous)!! }
            val sans = base.filter { it.sansRep && it.tous.isNotEmpty() && it.perdus <= 1 }.minByOrNull { mediane(it.tous)!! }
            val ed = p.edit()
            val choixSans = sans != null && avec != null && mediane(sans.tous)!! <= mediane(avec.tous)!! - 2
            if (avec != null) ed.putBoolean("sansReponse", choixSans)
            val famille = base.filter { it.sansRep == choixSans && it.tous.isNotEmpty() }
            val eq = famille.firstOrNull { !it.rapide }?.let { mediane(it.tous) }; val ra = famille.firstOrNull { it.rapide }?.let { mediane(it.tous) }
            val rapideUtile = eq == null || ra == null || ra <= eq - 2
            ed.putBoolean("bancLienRapide", rapideUtile)
            val profilUtile = mp != null && unBloc != null && mp < unBloc - 2 && (coupures.maxOrNull() ?: 0L) <= maxOf(3 * fluxNormal, 30L)
            ed.putBoolean("bancProfilUtile", profilUtile)
            sb.append(". Gardé : écriture ${if (choixSans) "sans" else "avec"} réponse, lien ${if (rapideUtile) "rapide en jeu" else "équilibré"}")
            sb.append(if (mp == null) "" else if (profilUtile) ". Le changement de profil est plus rapide qu'une écriture : les profils miroirs valent la peine" else ". Le changement de profil n'est pas plus rapide qu'une écriture : les profils miroirs ne valent pas la peine")
            // 3.571 : chaque essai est gardé seulement s'il est plus rapide que l'envoi normal, sans aucune perte
            val ref = base.firstOrNull { it.sansRep && it.rapide }?.let { mediane(it.tous) }
            fun bon(g: Boolean, d: Boolean, r: Long?, marge: Long) = modes.firstOrNull { it.groupe == g && it.double == d && it.sansRep && it.rapide }?.let { !it.refuse && essaiGarde(r, mediane(it.tous), it.perdus, it.tous.size, marge) } == true
            val gGroupe = choixSans && bon(true, false, ref, 5L)
            val g2M = if (gGroupe) bon(true, true, modes.firstOrNull { it.groupe && !it.double }?.let { mediane(it.tous) }, 3L) else bon(false, true, ref, 3L)
            ed.putBoolean("bancGroupe", gGroupe).putBoolean("banc2M", g2M); scuf.garder2M = g2M; scuf.demanderPhy(g2M)
            sb.append(". Un seul paquet : ${if (gGroupe) "gardé" else "pas gardé"} · double débit : ${if (g2M) "gardé" else "pas gardé"}")
            ed.apply()
            if (choixSans) pertesSansReponse = 0
        }
        p.edit().putString("bancTexte", sb.toString()).apply()
        noterJournal("Liaison", "banc d'essai", sb.toString(), false)
        main.postDelayed({ bancProfil = false; bancActif = false; appliquerVoulues(); rebuildKeepScroll(); planifierMiroir(2000L) }, 600L)
    }
    lateinit var phaseProfil: (Int) -> Unit
    phaseProfil = { i ->
        if (origineProfil == null || i >= 6 || profilRefuse) terminer(false)
        else if (bouge()) terminer(true)
        else {
            bancProfil = true; profilTouche = true
            val vers = if (i % 2 == 0) (origineProfil + 1) % 3 else origineProfil
            ecartMax = 0L; dernierFluxBanc = 0L
            attendre(setOf(ScufProtocol.WRITE_ACTIVE_PROFILE), 1, null) { ms, pl ->
                if (ms == null || pl == null || pl.size < 3 || pl[2].toInt() != 0) profilRefuse = true else profils.add(ms)
                main.postDelayed({ coupures.add(ecartMax); phaseProfil(i + 1) }, 400L)
            }
            scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, vers))
        }
    }
    lateinit var tour: (Int, Int) -> Unit
    fun tourSuivant(m: Int, k: Int) { main.postDelayed({ if (k + 1 >= BANC_TOURS) tour(m + 1, 0) else tour(m, k + 1) }, 80L) }
    fun ecrire(m: Int, k: Int) {
        val mode = modes[m]
        val c = if (k % 2 == 0) variante else courbe
        if (!mode.sansRep) {
            var premier = -1L
            attendre(setOf(0x64, 0x12, 0x14), 3, { t -> if (premier < 0) premier = t }) { ms, _ -> if (ms != null) { mode.tous.add(ms); if (premier >= 0) mode.un.add(premier) } else mode.perdus++; tourSuivant(m, k) }
            scuf.send(trame(0x63, c)); scuf.send(trame(0x11, zones)); scuf.send(trame(0x13, forme))
        } else {
            // 3.571 : la courbe est relue après chaque essai : un paquet que la manette n'a pas compris en entier compte comme perdu
            val verifier = mode.groupe || mode.double
            attendre(setOf(0x13), 1, null) { ms, _ ->
                if (ms == null) { mode.perdus++; tourSuivant(m, k) }
                else if (!verifier) { mode.tous.add(ms); tourSuivant(m, k) }
                else {
                    attendre(setOf(0x63), 1, null) { lu, pl ->
                        if (lu != null && pl != null && pl.size > 3 && pl.copyOfRange(3, pl.size).contentEquals(c)) mode.tous.add(ms) else mode.perdus++
                        if (mode.groupe && mode.perdus >= 3) mode.refuse = true
                        if (mode.refuse) tour(m + 1, 0) else tourSuivant(m, k)
                    }
                    scuf.send(ScufProtocol.read(0x63, pr, 1))
                }
            }
            if (mode.groupe) {
                // la courbe est tantôt la dernière, tantôt la première du paquet : les deux places sont vérifiées
                val l = listOf(trame(0x11, zones), trame(0x13, forme)); val t = trame(0x63, c)
                if (!scuf.sendGroupe(if (k % 2 == 0) l + t else listOf(t) + l)) mode.refuse = true
            } else { scuf.send(trame(0x63, c), sansReponse = true); scuf.send(trame(0x11, zones), sansReponse = true); scuf.send(trame(0x13, forme), sansReponse = true) }
            scuf.send(ScufProtocol.read(0x13, pr, 1))
        }
    }
    tour = { m, k ->
        if (m >= modes.size) { scuf.demanderPhy(scuf.garder2M); main.postDelayed({ phaseProfil(0) }, 700L) }
        else if (bouge()) terminer(true)
        else if (k == 0) { if (modes[m].rapide) scuf.garderLienRapide(60_000L) else scuf.lienEquilibre()
            scuf.demanderPhy(modes[m].double)
            main.postDelayed({ if (modes[m].double && scuf.phyActuel != 2) { modes[m].refuse = true; tour(m + 1, 0) } else ecrire(m, 0) }, if (modes[m].double) 1200L else 700L) }
        else ecrire(m, k)
    }
    tour(0, 0)
}

/* ------------------------------------------------ 5. Comparaison entre journaux ------------------------------------------------ */
private val CLES_PERIODE = listOf("antArrAvant", "antArrApres", "antArrApresMs", "antArrPlace", "antTpsNb", "antTpsCalcul", "antTpsEnvoi")

/** Chiffres d'une période (différence entre deux relevés des compteurs) : fonction pure, testée. */
internal fun mesuresPeriode(d: Map<String, Long>): Map<String, Long> {
    val a = d["A"] ?: 0L; val t = d["T"] ?: 0L; val r = d["R"] ?: 0L; val n = a + t + r
    val m = LinkedHashMap<String, Long>()
    m["n"] = n
    if (n > 0) { m["armés %"] = a * 100 / n; m["écrits après %"] = r * 100 / n }
    val ap = d["antArrApres"] ?: 0L
    if (ap > 0) m["retard ms"] = (d["antArrApresMs"] ?: 0L) / ap
    val tn = d["antTpsNb"] ?: 0L
    if (tn > 0) { m["calcul ms"] = (d["antTpsCalcul"] ?: 0L) / tn; m["envoi ms"] = (d["antTpsEnvoi"] ?: 0L) / tn }
    return m
}

internal fun texteComparaison(m: Map<String, Long>, prec: Map<String, Long>?): String {
    val noms = mapOf("armés %" to "armés", "écrits après %" to "écrits après le geste", "retard ms" to "retard moyen", "calcul ms" to "calcul", "envoi ms" to "envoi")
    return "Depuis le journal précédent (${m["n"]} gestes) : " + noms.mapNotNull { (k, nom) ->
        val v = m[k] ?: return@mapNotNull null
        val unite = if (k.endsWith("%")) " %" else " ms"
        val e = prec?.get(k)?.let { val x = v - it; " (${if (x > 0) "+" else if (x < 0) "−" else "±"}${kotlin.math.abs(x)})" } ?: ""
        "$nom $v$unite$e"
    }.joinToString(", ")
}

private fun lireCarte(s: String?): Map<String, Long>? = s?.split(";")?.mapNotNull { e -> e.split("=").takeIf { it.size == 2 }?.let { it[0] to (it[1].toLongOrNull() ?: 0L) } }?.toMap()
private fun ecrireCarte(m: Map<String, Long>): String = m.entries.joinToString(";") { "${it.key}=${it.value}" }

internal fun MainActivity.compteursActuels(p: android.content.SharedPreferences, k: String): LinkedHashMap<String, Long> {
    val c = LinkedHashMap<String, Long>()
    for (n in CLES_PERIODE) c[n] = p.getLong("${n}_$k", 0L)
    for (res in listOf("A", "T", "R")) c[res] = listOf("coup", "double", "rotation").sumOf { p.getLong("antGeste_${k}_${it}_$res", 0L) }
    return c
}

internal fun MainActivity.comparaisonJournal(enregistrer: Boolean = true): String {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = jeuAnticipation()
    val c = compteursActuels(p, k)
    val snap = lireCarte(p.getString("journalSnap_$k", null))
    if (snap == null) { if (enregistrer) p.edit().putString("journalSnap_$k", ecrireCarte(c)).apply(); return "Comparaison entre journaux : elle commence au prochain journal ($k)" }
    val d = c.mapValues { (n, v) -> (v - (snap[n] ?: 0L)).coerceAtLeast(0L) }
    val m = mesuresPeriode(d)
    if ((m["n"] ?: 0L) < 10L) return "Comparaison entre journaux : pas assez de gestes depuis le précédent (${m["n"]})"
    val prec = lireCarte(p.getString("journalPer_$k", null))
    if (enregistrer) p.edit().putString("journalSnap_$k", ecrireCarte(c)).putString("journalPer_$k", ecrireCarte(m)).apply()
    return texteComparaison(m, prec)
}
