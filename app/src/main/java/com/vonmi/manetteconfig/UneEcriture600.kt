package com.vonmi.manetteconfig

import android.content.Context
import android.os.SystemClock
import android.view.View
import org.json.JSONObject

/*
 * 3.600 : un jeu s'active en une seule écriture, sur le profil 1 seulement ; les profils 2 et 3 sont réservés au cache.
 * Le préréglage et son pack sont calculés ensemble sans rien envoyer, puis le résultat part en rafale et il est relu bloc par bloc.
 * Un bloc encore faux après une seconde écriture : l'ancienne méthode (préréglage, puis pack) prend le relais.
 * Mesuré sur la manette avec NBA 2K26 (3.599) : 461 ms au lieu de 1 859 ms, mêmes 12 blocs, 3 fois sur 3.
 */
internal object UneEcriture {
    /** Quand elle est là, les écritures de blocs y sont notées (« code:côté ») au lieu de partir vers la manette. */
    var capture: LinkedHashMap<String, ByteArray>? = null
}

internal fun MainActivity.uneEcriturePossible(): Boolean = UneEcriture.capture == null && !bancActif && !prechauffeEnCours && etapesEcriture == 0 &&
    scuf.ready && rafalePossible() && !modePrudent() && blocsLus(scufProfile)

/** Fait « calcul » sans rien envoyer, puis écrit le résultat d'un coup et le relit. « secours » si le calcul ou l'écriture échoue. */
internal fun MainActivity.enUneFois(quoi: String, calcul: () -> Unit, secours: (Map<String, ByteArray>) -> Unit) {
    val pr = scufProfile; val t0 = SystemClock.uptimeMillis()
    val m = LinkedHashMap<String, ByteArray>()
    suspendreMiroirs()
    var erreur: Throwable? = null
    UneEcriture.capture = m
    try { calcul() } catch (e: Throwable) { erreur = e } finally { UneEcriture.capture = null; verifSilencieuse = false; main.removeCallbacks(verifyRun); verifyExpect.clear() }
    if (erreur != null) {
        noterJournal("Pack", "écriture en une fois impossible", "$quoi : ${erreur.javaClass.simpleName}, ancienne méthode", false)
        restaurerMiroir("nouveau jeu"); secours(m); return
    }
    for (k in m.keys) attenteVerif.remove(cleDuBloc(k, pr))
    val calculMs = SystemClock.uptimeMillis() - t0; val envoiA = System.currentTimeMillis()   // 3.601 : temps notés séparément
    bancActif = true; etapesEcriture++   // les changements automatiques et le cache attendent la fin
    scuf.garderLienRapide(5000L)
    ecrireEtVerifier(pr, m) { ok ->
        bancActif = false; etapesEcriture = maxOf(0, etapesEcriture - 1); Miroir.reponsesEcriture = 0
        val ms = SystemClock.uptimeMillis() - t0
        if (ok) for ((k, d) in m) { val c = cleDuBloc(k, pr); dernierEnvoi[c] = d.copyOf(); envoiMs.remove(c); lectureMs[c] = System.currentTimeMillis() }
        noterJournal("Pack", if (ok) "écrit en une fois" else "écriture en une fois ratée", "$quoi, profil ${pr + 1} : ${m.size} blocs" + if (ok) " relus, en $ms ms (calcul $calculMs, première réponse après ${TempsRafale.premiere - envoiA}, dernière après ${TempsRafale.derniere - envoiA})" else ", ancienne méthode (${TempsRafale.lus})", ok)
        if (scuf.ready) { restaurerMiroir("nouveau jeu"); if (!ok && scufProfile == pr) secours(m) }
        saveState(); appliquerVoulues(); rebuildKeepScroll()
    }
}

internal fun MainActivity.cleDuBloc(k: String, pr: Int): String = cfgKey(k.substringBefore(":").toInt(), pr, k.substringAfter(":").toInt())

/** Profils à traiter : le jeu ne va que sur le profil 1 ; les autres ne sont visités que pour en retirer un jeu (fonction pure, testée). */
internal fun profilsATraiter(activer: Boolean, avecJeu: Set<Int>): List<Int> = if (activer) listOf(0) + listOf(1, 2).filter { it in avecJeu } else (0..2).filter { it in avecJeu }

/** Une fois : le jeu actif passe sur le profil 1 seul, les profils 2 et 3 reprennent leurs réglages d'avant et servent de cache. */
internal fun MainActivity.reserverProfilsUneFois(essai: Int = 0) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (p.getBoolean("profil1Seul600", false)) return
    val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) } ?: JEUX_REGLAGE.firstOrNull { j -> (1..2).any { jeuReglageActif(j, it) } }
    if (g != null && (jeuTousEnCours || bancActif || prechauffeEnCours || !auReposMiroir() || !layersReady(avertir = false))) { if (essai < 60) main.postDelayed({ reserverProfilsUneFois(essai + 1) }, 3000L); return }
    p.edit().putBoolean("profil1Seul600", true).apply()
    if (g == null) return
    toast("${g.nom} : profil 1 seulement, les profils 2 et 3 deviennent le cache…")
    jeuSurTousProfils(g, true)
}

/** Le bouton de la manette a choisi un profil réservé au cache. */
internal fun MainActivity.avertirProfilCache(profil: Int) {
    if (profil != 0 && !jeuTousEnCours && JEUX_REGLAGE.any { jeuReglageActif(it, 0) }) toast("Profil ${profil + 1} réservé au cache : ton jeu est sur le profil 1")
}

/* ---------------- Sauvegarde d'un jeu ---------------- */
private val HORS_SAUVEGARDE = setOf("base", "dz16Avant", "diagAvant", "palOrig", "profil", "profilDate", "verif", "sigStick", "sigGachette", "reglesPlus7")

/** Réglage du profil 1 à garder avec le jeu : « nom_0 » ou « nom_0_… » (fonction pure, testée). Ce que l'appli apprend n'en fait pas partie. */
internal fun cleReglageProfil1(k: String): Boolean {
    val f = k.split("_")
    return f.size >= 2 && f[1] == "0" && f[0] !in HORS_SAUVEGARDE && !f[0].startsWith("ant") && !f[0].startsWith("evo")
}

/** Réglages propres à un jeu, hors profil (fonction pure, testée). */
internal fun cleReglageJeu(k: String, jeu: String): Boolean = k == "neutreJeu_$jeu" || k.startsWith("surMesure_$jeu:") || k.startsWith("vif_$jeu:") || k == "vifStick_$jeu" || k == "departOr_$jeu" || k == "orVivant_$jeu" || k == "flecheNette_$jeu" || k == "arretNet_$jeu" || k == "arretVif_$jeu" || k == "cameraLarge_$jeu" || k == "packSimple_$jeu" || k == "doubleLarge_$jeu" || k == "gesteImmediat_$jeu" || k == "pedalesLarges_$jeu" || k == "tripleCourbe_$jeu" || k == "cameraNette_$jeu" || k.startsWith("zoneJeu_${jeu}_") || (jeu == "f1" && (k == "f1Pluie" || k == "f1SansAides")) || (jeu == "nba2k26" && k == "relachementNet")

internal class SauvegardeJeu(val date: String, val reglages: Map<String, Any>, val blocs: Map<String, ByteArray>)

internal fun ecrireSauvegardeJeu(s: SauvegardeJeu): String {
    val r = JSONObject()
    for ((k, v) in s.reglages) when (v) {
        is String -> r.put(k, "s$v"); is Int -> r.put(k, "i$v"); is Long -> r.put(k, "l$v"); is Float -> r.put(k, "f$v"); is Boolean -> r.put(k, "b$v")
    }
    val b = JSONObject(); for ((k, d) in s.blocs) b.put(k, d.joinToString("") { "%02x".format(it.toInt() and 0xFF) })
    return JSONObject().put("date", s.date).put("reglages", r).put("blocs", b).toString()
}

/** Sauvegarde relue ; null si elle est abîmée ou incomplète (fonction pure, testée). */
internal fun lireSauvegardeJeu(t: String): SauvegardeJeu? = try {
    val o = JSONObject(t); val r = o.getJSONObject("reglages"); val b = o.getJSONObject("blocs")
    val reglages = LinkedHashMap<String, Any>()
    for (k in r.keys()) { val v = r.getString(k); val x = v.substring(1)
        reglages[k] = when (v[0]) { 's' -> x; 'i' -> x.toInt(); 'l' -> x.toLong(); 'f' -> x.toFloat(); 'b' -> x == "true"; else -> throw IllegalArgumentException() } }
    val blocs = LinkedHashMap<String, ByteArray>()
    for (k in b.keys()) { val h = b.getString(k); blocs[k] = ByteArray(h.length / 2) { h.substring(it * 2, it * 2 + 2).toInt(16).toByte() } }
    val attendus = ScufProtocol.SIDE_READS.flatMap { c -> listOf("$c:0", "$c:1") }.toSet()
    if (blocs.keys == attendus && blocs.values.none { it.isEmpty() } && reglages.isNotEmpty()) SauvegardeJeu(o.getString("date"), reglages, blocs) else null
} catch (_: Throwable) { null }

private fun cleSauveJeu(g: JeuReglage) = "jeuSauve_${g.id}"

private fun MainActivity.jeuPretPourSauvegarde(g: JeuReglage): Boolean {
    val refus = when {
        !scuf.ready -> "Connecte d'abord la manette"
        jeuTousEnCours || bancActif || prechauffeEnCours || etapesEcriture > 0 || miroirActif() || miroirEnConstruction() || !fileAuto.estVide() -> "L'appli prépare le jeu : réessaie dans quelques secondes"
        !jeuReglageActif(g, 0) -> "Active d'abord ${g.nom}"
        scufProfile != 0 || scufActive != 0 -> "Reviens d'abord sur le profil 1"
        !auReposMiroir() -> "Lâche les sticks et les gâchettes, puis recommence"
        else -> null
    }
    if (refus != null) toast(refus)
    return refus == null
}

internal fun MainActivity.sauvegarderJeu(g: JeuReglage) {
    if (!jeuPretPourSauvegarde(g)) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val blocs = LinkedHashMap<String, ByteArray>()
    for (c in ScufProtocol.SIDE_READS) for (s in 0..1) blocs["$c:$s"] = donneesBloc(c, 0, s) ?: run { toast("Réglages pas encore lus : patiente un instant"); return }
    val reglages = LinkedHashMap<String, Any>()
    for ((k, v) in p.all) if (v != null && v !is Set<*> && (cleReglageProfil1(k) || cleReglageJeu(k, g.id))) reglages[k] = v
    val date = java.text.SimpleDateFormat("dd/MM à HH:mm", java.util.Locale.FRANCE).format(java.util.Date())
    val t = ecrireSauvegardeJeu(SauvegardeJeu(date, reglages, blocs))
    if (lireSauvegardeJeu(t) == null) { toast("Sauvegarde impossible : contenu incomplet"); return }
    p.edit().putString(cleSauveJeu(g), t).apply()
    noterJournal("Pack", "jeu sauvegardé", "${g.nom} : ${reglages.size} réglages et ${blocs.size} blocs", false)
    toast("✔ ${g.nom} sauvegardé"); rebuildKeepScroll()
}

internal fun MainActivity.revenirSauvegardeJeu(g: JeuReglage) {
    if (!jeuPretPourSauvegarde(g)) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val s = p.getString(cleSauveJeu(g), null)?.let { lireSauvegardeJeu(it) } ?: run { toast("Sauvegarde illisible"); return }
    if (s.reglages.values.any { it is String && sansCourbeUnique(it) != it }) { toast("Cette sauvegarde utilise une courbe retirée (Retardement ou Ultra rapide) : refais-en une"); return }   // 3.609
    suspendreMiroirs(); bancActif = true; etapesEcriture++
    // La manette d'abord ; les réglages de l'appli ne changent que si les 12 blocs sont bien reçus
    ecrireEtVerifier(0, s.blocs) { ok ->
        bancActif = false; etapesEcriture = maxOf(0, etapesEcriture - 1); Miroir.reponsesEcriture = 0
        if (ok) {
            val ed = p.edit()
            for (k in p.all.keys) if ((cleReglageProfil1(k) || cleReglageJeu(k, g.id)) && k !in s.reglages) ed.remove(k)
            for ((k, v) in s.reglages) when (v) { is String -> ed.putString(k, v); is Int -> ed.putInt(k, v); is Long -> ed.putLong(k, v); is Float -> ed.putFloat(k, v); is Boolean -> ed.putBoolean(k, v) }
            ed.apply()
            lireEtatF1()
            for ((k, d) in s.blocs) { val c = cleDuBloc(k, 0); attenteVerif.remove(c); cfg[c] = (cfg[c]?.takeIf { it.size >= 3 }?.copyOf(3) ?: ByteArray(3)) + d }
            oublierTramesPretes()
        }
        noterJournal("Pack", if (ok) "retour à la sauvegarde" else "retour à la sauvegarde raté", "${g.nom}, sauvegarde du ${s.date}", ok)
        toast(if (ok) "✔ ${g.nom} : sauvegarde du ${s.date} remise" else "⚠ La manette n'a pas tout reçu : recommence")
        if (scuf.ready) { restaurerMiroir("retour à la sauvegarde"); readConfig(0); planifierPrechauffe(1500L) }
        rebuildKeepScroll()
    }
}

/** Options du jeu, dans sa carte : ce que fait son pack, ses choix, sa sauvegarde. */
internal fun MainActivity.optionsJeuVues(g: JeuReglage): List<View> {
    val v = ArrayList<View>(); val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE); val actif = jeuReglageActif(g, 0)
    val pk = packChoisi(g)
    if (pk != null) {
        val aj = jeuAjusteAuPack(g, pk)
        fun nomSens(i: Int) = SENSIBILITES[i].first.substringBefore(" —")
        (RESUMES_PACKS["${pk.jeu}|${pk.id}"] ?: RESUMES_PACKS[pk.id])?.let { v.add(body(it)) }
        v.add(body("Zones mortes : ${aj.zones[0]} / ${aj.zones[1]} % (sticks), ${aj.zones[2]} / ${aj.zones[3]} % (L2 / R2) ; sensibilité ${nomSens(aj.sens[0])} / ${nomSens(aj.sens[1])}."))
    }
    if (g.id == "f1") { v.addAll(volantF1Vues(g)); v.addAll(pedalesF1Vues(g)); v.addAll(reglagesF1Vues(g)) }
    if (g.id in FlecheNette.JEUX) v.addAll(flecheNetteVues(g))   // 3.613
    if (g.id in DoubleLarge.JEUX) v.addAll(doubleLargeVues(g))   // 3.628
    if (g.id in DepartOr.JEUX && DoubleLarge.large(g.id)) v.addAll(departOrVues(g))   // 4.8
    if (g.id in TripleCourbe.JEUX && !DoubleLarge.large(g.id)) v.addAll(tripleCourbeVues(g))   // 3.619
    if (g.id in PackSimple.JEUX) v.addAll(packSimpleVues(g))   // 3.626
    if (g.id in TripleCamera.JEUX) v.addAll(tripleCameraVues(g))   // 3.623
    if (g.id in GesteImmediat.JEUX && ArretNet.actif(g.id, 1)) v.addAll(gesteImmediatVues(g))   // 3.629
    if (g.id in ArretNet.GAUCHE) v.addAll(arretNetVues(g))   // 3.615
    if (g.id == "nba2k26") {
        v.add(body(TirInfiniPrecis.RESUME))
        v.add(switchRow("🎯 Relâchement net : le jeu voit le tir lâché dès que le pouce quitte le bord", relachementNetActif()) { c -> changerRelachementNet(c) })   // 3.611
        v.add(body("Pour tous les tirs : suspension, fadeaway, dunks, layups, tirs au poste. Les dribbles ne changent pas. Pousse le stick bien à fond et garde-le au bord jusqu'au moment de lâcher."))
    }
    v.addAll(partageVues(g))   // 4.1
    val s = prefs.getString(cleSauveJeu(g), null)?.let { lireSauvegardeJeu(it) }
    if (actif) {
        v.add(body(if (s == null) "Pas encore de sauvegarde pour ce jeu." else "Sauvegarde du ${s.date}."))
        v.add(button("💾 Sauvegarder ce jeu") {
            if (s == null) sauvegarderJeu(g)
            else dialogue().setTitle("Remplacer la sauvegarde de ${g.nom} ?").setMessage("Celle du ${s.date} sera perdue.").setPositiveButton("Remplacer") { _, _ -> sauvegarderJeu(g) }.setNegativeButton("Annuler", null).show()
        })
        if (s != null) v.add(button("↩️ Revenir à ma sauvegarde") {
            dialogue().setTitle("Revenir à la sauvegarde de ${g.nom} ?").setMessage("Les réglages du ${s.date} remplacent ceux d'aujourd'hui. Ce que l'appli a appris de ton jeu est gardé.")
                .setPositiveButton("Revenir") { _, _ -> revenirSauvegardeJeu(g) }.setNegativeButton("Annuler", null).show()
        })
    }
    return v
}
