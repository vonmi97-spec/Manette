package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.549 : niveau 15, le pack qui évolue tout seul.
 * Étape 1 (toujours active, rien n'est appliqué) : pour chaque déclencheur du stick droit (« stick droit revenu au centre », « stick gauche poussé »…),
 * l'appli compte ses écritures et celles qui ont été remplacées par une autre écriture du stick droit sans que le stick droit ait servi entre les deux
 * (ni coup rapide, ni tir, ni stick droit poussé). Un déclencheur écrasé sans servir au moins 8 fois sur 10 (sur 10 écritures ou plus) est une mutation possible :
 * ne plus l'écrire.
 * Étape 2 (interrupteur, coupé par défaut) : l'appli essaie une mutation à la fois. Elle compare la période d'essai (au moins 15 min de jeu) à la période
 * d'avant : elle la garde si les écritures baissent d'au moins 5 % sans perdre de coups armés (3 points au plus), sans écrits après le geste en plus
 * (2 points au plus) et, si vous avez entré des pourcentages de match dans les deux périodes, sans perdre plus de 5 points au tir. Sinon elle l'annule.
 * Chaque mutation gardée fait une nouvelle version du pack (v1, v2…), avec retour arrière.
 */
private const val EVO_MIN_ECRITURES = 10
private const val EVO_GASPI_PCT = 80
private const val EVO_ESSAI_MS = 15 * 60_000L
private const val EVO_ESSAI_MAX_MS = 60 * 60_000L
internal const val EVO_MIN_OCCASIONS = 5

/* 3.553 : compteur d'écritures propre à l'appli (sauvegardé, insensible aux reconnexions de la manette) */
private var ecrituresTotal = -1L
internal fun MainActivity.ecrituresAppli(): Long {
    if (ecrituresTotal < 0) ecrituresTotal = getSharedPreferences("etat", Context.MODE_PRIVATE).getLong("ecrituresTotal", 0L)
    return ecrituresTotal
}
internal fun MainActivity.compterEcriture() {
    ecrituresTotal = ecrituresAppli() + 1
    if (ecrituresTotal % 10 == 0L) getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putLong("ecrituresTotal", ecrituresTotal).apply()
}

private val CRITIQUES = listOf("coup", "à fond", "armement", "base", "pack", "miroir", "écrites", "rotation", "sécurité", "pause", "tir", "figée", "quarts de cercle")

/** Un déclencheur peut-il être coupé ? (fonction pure, testée) : jamais les coups, tirs, armements, retours de base, packs. */
internal fun declencheurCoupable(raison: String): Boolean = if ("tq_quart" in raison) false else raison.startsWith(PREFIXE_REGLE) || CRITIQUES.none { raison.contains(it) }

private class EcritureDroit(val raison: String, val t: Long)
private var derniereEcritureDroit: EcritureDroit? = null
private var droitUtiliseDepuis = false
private val statsEvo = HashMap<String, HashMap<String, IntArray>>()   // pack → déclencheur → (écritures, écrasées sans servir)
private var aSauverEvo = 0
/* 3.551 : la règle demandée par chaque déclencheur, pour les mutations « règle » (ex. ne plus écrire Ficelle par un déclencheur secondaire, quel qu'il soit) */
private val idParDeclencheur = HashMap<String, String>()
internal fun noterIdDemande(raison: String, id: String) { idParDeclencheur[raison.substringBefore(" : ")] = id }
internal const val PREFIXE_REGLE = "règle:"
internal fun nomMutation(cle: String): String = if (cle.startsWith(PREFIXE_REGLE)) "la règle « ${nomCourt(cle.removePrefix(PREFIXE_REGLE))} » par un déclencheur secondaire"
    else gachetteDeCle(cle)?.let { g -> "« ${cle.substringAfter(SEP_GACHETTE)} » pour ${if (g == 0) "L2" else "R2"}" } ?: "« $cle »"

/*
 * 3.559 : l'évolution s'étend aux gâchettes. Une écriture de L2 (ou R2) est « écrasée sans servir » si la gâchette suivante est réécrite sans avoir été
 * appuyée entre les deux. Clé : « L2 · stick gauche à fond ». Pour une gâchette, « stick gauche à fond » et « plus à fond » sont coupables
 * (ce ne sont pas des tirs) ; jamais les règles du stick droit à fond, des coups ni de la base.
 */
internal const val SEP_GACHETTE = " · "
internal fun cleGachette(c: Int, raison: String): String = (if (c == 0) "L2" else "R2") + SEP_GACHETTE + raison
internal fun gachetteDeCle(cle: String): Int? = when { cle.startsWith("L2$SEP_GACHETTE") -> 0; cle.startsWith("R2$SEP_GACHETTE") -> 1; else -> null }
internal fun declencheurGachetteCoupable(raison: String): Boolean =
    declencheurCoupable(raison.replace("stick gauche plus à fond", "stick gauche plus fond").replace("stick gauche à fond", "stick gauche fond"))
/** Pour toute clé (stick droit ou gâchette). */
internal fun cleCoupable(cle: String): Boolean = gachetteDeCle(cle)?.let { declencheurGachetteCoupable(cle.substringAfter(SEP_GACHETTE)) } ?: declencheurCoupable(cle)
private val derniereEcritureGachette = arrayOfNulls<String>(2)
private val gachetteUtiliseeDepuis = BooleanArray(2)

/** 3.569 : les comptes d'avant étaient faussés (réglage écrit stick déjà poussé compté « sans servir ») : ils repartent de zéro, une fois. */
private fun MainActivity.remettreStatsEvo() {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); if (p.getBoolean("evoStats569", false)) return
    val ed = p.edit().putBoolean("evoStats569", true); for (k in p.all.keys) if (k.startsWith("evoStats_") || k.startsWith("evoEssai_")) ed.remove(k)
    ed.apply(); statsEvo.clear()
}

private fun MainActivity.stats(): HashMap<String, IntArray> = remettreStatsEvo().let { statsEvo }.getOrPut(jeuAnticipation()) {
    HashMap<String, IntArray>().also { m ->
        (getSharedPreferences("etat", Context.MODE_PRIVATE).getString("evoStats_${jeuAnticipation()}", "") ?: "").split(";").forEach { e ->
            val p = e.split("="); if (p.size == 2) { val v = p[1].split(","); if (v.size == 2) m[p[0]] = intArrayOf(v[0].toIntOrNull() ?: 0, v[1].toIntOrNull() ?: 0) }
        }
    }
}

/** Écriture réellement faite (appelée par le journal). */
internal fun MainActivity.evoEcriture(element: String, raison: String) {
    if (element == "Stick droit" || element == "Stick gauche" || element == "L2" || element == "R2") compterEcriture()
    if (element == "L2" || element == "R2") {   // 3.559
        val c = if (element == "L2") 0 else 1; val s = stats()
        derniereEcritureGachette[c]?.let { p -> if (declencheurGachetteCoupable(p)) { val k = s.getOrPut(cleGachette(c, p)) { IntArray(2) }; k[0]++; if (!gachetteUtiliseeDepuis[c]) k[1]++ } }
        derniereEcritureGachette[c] = raison.substringBefore(" : "); gachetteUtiliseeDepuis[c] = gachetteTenue[c]   // 3.569 : déjà appuyée = déjà en train de servir
        return
    }
    if (element != "Stick droit") return
    val now = System.currentTimeMillis(); val s = stats()
    derniereEcritureDroit?.let { p -> if (declencheurCoupable(p.raison)) {
        val c = s.getOrPut(p.raison) { IntArray(2) }; c[0]++; if (!droitUtiliseDepuis) c[1]++
        idParDeclencheur[p.raison]?.let { id -> val r = s.getOrPut(PREFIXE_REGLE + id) { IntArray(2) }; r[0]++; if (!droitUtiliseDepuis) r[1]++ }
    } }
    derniereEcritureDroit = EcritureDroit(raison.substringBefore(" : "), now); droitUtiliseDepuis = stickAmplitude[1] > 0.2f   // 3.569 : écrite pendant que le stick droit est poussé = elle sert (« deux sticks poussés » était comptée inutile à tort)
    if (++aSauverEvo >= 20) { aSauverEvo = 0; getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString("evoStats_${jeuAnticipation()}", s.entries.joinToString(";") { "${it.key}=${it.value[0]},${it.value[1]}" }).apply() }
}

/** Le stick droit a servi (coup rapide, tir, stick droit poussé). */
internal fun evoUtilisation(action: String) { if (action == "COUP" || action.startsWith("TIR") || action == "SDp") droitUtiliseDepuis = true; if (action == "L2t") gachetteUtiliseeDepuis[0] = true; if (action == "R2t") gachetteUtiliseeDepuis[1] = true }

/** Mutations possibles (fonction pure, testée) : déclencheurs écrasés sans servir, du plus coûteux au moins coûteux. */
internal fun mutationsPossibles(s: Map<String, IntArray>, coupes: Set<String>): List<Pair<String, IntArray>> =
    s.entries.filter { (r, c) -> r !in coupes && cleCoupable(r) && c[0] >= EVO_MIN_ECRITURES && c[1] * 100 >= c[0] * EVO_GASPI_PCT }
        .sortedByDescending { it.value[1] }.map { it.key to it.value }

/* ---------- Étape 2 : essais ---------- */

internal fun MainActivity.evolutionActive(): Boolean = !modePrudent() && getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("evoActive_${jeuAnticipation()}", false)
internal fun MainActivity.declencheursCoupes(): Set<String> = (getSharedPreferences("etat", Context.MODE_PRIVATE).getString("evoCoupes_${jeuAnticipation()}", "") ?: "").split("§").filter { it.isNotBlank() }.toSet()
private fun MainActivity.essaiEnCours(): String? = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("evoEssai_${jeuAnticipation()}", null)

/** 3.559 : le déclencheur de cette gâchette est-il coupé (gardé ou à l'essai) ? Appelée avant chaque demande de L2 ou R2. */
internal fun MainActivity.declencheurGachetteCoupe(c: Int, raison: String): Boolean {
    if (modePrudent()) return false
    val r = raison.substringBefore(" : ")
    if (!declencheurGachetteCoupable(r)) return false
    val cle = cleGachette(c, r)
    val essai = if (evolutionActive()) essaiEnCours() else null
    if (essai == cle) { val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = "evoOccasions_${jeuAnticipation()}"; p.edit().putInt(k, p.getInt(k, 0) + 1).apply() }
    return cle in declencheursCoupes() || cle == essai
}

/** Le déclencheur est-il coupé (gardé ou à l'essai) ? Appelée avant chaque demande du stick droit. */
internal fun MainActivity.declencheurCoupe(raison: String, id: String? = null): Boolean {
    if (modePrudent()) return false
    val r = raison.substringBefore(" : ")
    if (!declencheurCoupable(r) || QuartCercle.est(id)) return false   // jamais les coups, tirs, armements… ni les quarts de cercle (5.52)
    val cles = listOfNotNull(r, id?.let { PREFIXE_REGLE + it })
    val coupes = declencheursCoupes(); val essai = if (evolutionActive()) essaiEnCours() else null
    // 3.553 : chaque fois que la mutation à l'essai sert vraiment (le déclencheur se présente), on le compte
    if (essai != null && essai in cles) { val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = "evoOccasions_${jeuAnticipation()}"; p.edit().putInt(k, p.getInt(k, 0) + 1).apply() }
    return cles.any { it in coupes || it == essai }
}

internal const val EVO_MIN_GESTES_REF = 20L
/** 3.559 : dans FC 24, peu de gestes du stick droit : une référence vaut aussi si la manette a été jouée (au moins 10 écritures par minute). */
internal const val EVO_MIN_TRAMES_REF = 10L
internal class Mesures(val armes: Long, val apres: Long, val tramesMin: Long, val gestes: Long = 0L)

/** Décision (fonction pure, testée) : garder la mutation ? */
internal fun garderMutation(avant: Mesures, essai: Mesures, pctAvant: Double?, pctEssai: Double?): Boolean =
    essai.armes >= avant.armes - 3 && essai.apres <= avant.apres + 2 && essai.tramesMin * 100 <= avant.tramesMin * 95 &&
        (pctAvant == null || pctEssai == null || pctEssai >= pctAvant - 5)

private fun MainActivity.instantane(): String {
    val c = compteursActuels(getSharedPreferences("etat", Context.MODE_PRIVATE), jeuAnticipation())
    return "${System.currentTimeMillis()}#${ecrituresAppli()}#" + c.entries.joinToString(",") { "${it.key}=${it.value}" }
}

private fun MainActivity.mesuresDepuis(inst: String?): Pair<Mesures, Long>? {
    val p = inst?.split("#") ?: return null; if (p.size < 3) return null
    val t0 = p[0].toLongOrNull() ?: return null; val tr0 = p[1].toLongOrNull() ?: return null
    val c0 = p[2].split(",").mapNotNull { e -> e.split("=").takeIf { it.size == 2 }?.let { it[0] to (it[1].toLongOrNull() ?: 0L) } }.toMap()
    val c = compteursActuels(getSharedPreferences("etat", Context.MODE_PRIVATE), jeuAnticipation())
    val m = mesuresPeriode(c.mapValues { (k, v) -> (v - (c0[k] ?: 0L)).coerceAtLeast(0L) })
    val dureeMin = ((System.currentTimeMillis() - t0) / 60_000L).coerceAtLeast(1L)
    return Mesures(m["armés %"] ?: 0L, m["écrits après %"] ?: 0L, (ecrituresAppli() - tr0).coerceAtLeast(0L) / dureeMin, m["n"] ?: 0L) to (System.currentTimeMillis() - t0)
}

private fun MainActivity.pctEntre(t0: Long, t1: Long): Double? {
    val l = (getSharedPreferences("etat", Context.MODE_PRIVATE).getString("matchsTir", "") ?: "").split(";").filter { it.isNotBlank() }.map { it.split("|") }
        .filter { it.size >= 7 && it[6] == jeuAnticipation() && (it[0].toLongOrNull() ?: 0L) in t0..t1 }.mapNotNull { it[1].toIntOrNull() }
    return if (l.isEmpty()) null else l.average()
}

/** Appelée toutes les 30 s (avec les tranches). */
internal fun MainActivity.verifierEvolution() {
    // 3.559 : l'évolution (gâchettes comprises) est activée une fois pour le pack Milieu de FC 24
    run { val p = getSharedPreferences("etat", Context.MODE_PRIVATE); if (jeuAnticipation() == "fc24.fc24postes" && !p.getBoolean("evoFc24Milieu559", false)) p.edit().putBoolean("evoFc24Milieu559", true).putBoolean("evoActive_fc24.fc24postes", true).apply() }
    if (!evolutionActive()) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = jeuAnticipation()
    // 3.553 : les mesures d'avant (trames de la liaison, remises à zéro à chaque reconnexion) n'étaient pas fiables : les mutations gardées sont rejugées
    if (!p.getBoolean("evoRejuge553_$k", false)) {
        val gardees = declencheursCoupes()
        p.edit().putBoolean("evoRejuge553_$k", true).remove("evoCoupes_$k").remove("evoEssai_$k").remove("evoRef_$k").putInt("evoVersion_$k", 1)
            .putString("evoHist_$k", "").putString("evoRefus_$k", "").apply()
        if (gardees.isNotEmpty()) noterJournal("Évolution du pack", "mutations à rejuger", "${gardees.joinToString(", ") { nomMutation(it) }} de nouveau écrit, en attente d'un essai mesuré correctement", false)
        return
    }
    val essai = essaiEnCours()
    if (essai == null) {
        // Il faut d'abord une période de référence d'au moins 15 min, puis une mutation possible
        val ref = p.getString("evoRef_$k", null)
        if (ref == null) { p.edit().putString("evoRef_$k", instantane()).apply(); return }
        val (mesRef, duree) = mesuresDepuis(ref) ?: return
        if (duree < EVO_ESSAI_MS) return
        // 3.556 : une référence prise pendant que vous ne jouiez presque pas ne vaut rien : elle recommence
        if (mesRef.gestes < EVO_MIN_GESTES_REF && mesRef.tramesMin < EVO_MIN_TRAMES_REF) { p.edit().putString("evoRef_$k", instantane()).apply(); return }
        // 3.556 : une mutation refusée n'est plus jamais réessayée
        val refusees = (p.getString("evoRefus_$k", "") ?: "").split("§").filter { it.isNotBlank() }.toSet()
        val m = mutationsPossibles(stats(), declencheursCoupes() + refusees).firstOrNull() ?: return
        val avant = mesuresDepuis(ref)!!.first
        p.edit().putString("evoEssai_$k", m.first).putString("evoDebut_$k", instantane()).putInt("evoOccasions_$k", 0)
            .putString("evoAvant_$k", "${avant.armes},${avant.apres},${avant.tramesMin},${ref.substringBefore("#")}").apply()
        noterJournal("Évolution du pack", "essai d'une mutation", "ne plus écrire ${nomMutation(m.first)} (${m.second[1]} écritures sur ${m.second[0]} écrasées sans servir)", false)
        return
    }
    val (pendant, duree) = mesuresDepuis(p.getString("evoDebut_$k", null)) ?: return
    if (duree < EVO_ESSAI_MS) return
    // 3.553 : on ne juge qu'une mutation qui a vraiment servi (le déclencheur s'est présenté au moins 5 fois) ; après 1 h sans occasion, l'essai est abandonné sans verdict
    val occasions = p.getInt("evoOccasions_$k", 0)
    if (occasions < EVO_MIN_OCCASIONS) {
        if (duree >= EVO_ESSAI_MAX_MS) { p.edit().remove("evoEssai_$k").putString("evoRef_$k", instantane()).apply(); noterJournal("Évolution du pack", "essai abandonné sans verdict", "${nomMutation(essai)} : seulement $occasions occasions en 1 h", false) }
        return
    }
    val a = (p.getString("evoAvant_$k", "") ?: "").split(",").mapNotNull { it.toLongOrNull() }
    if (a.size < 4) { p.edit().remove("evoEssai_$k").apply(); return }
    val avant = Mesures(a[0], a[1], a[2]); val debut = p.getString("evoDebut_$k", "")!!.substringBefore("#").toLong()
    val garder = garderMutation(avant, pendant, pctEntre(a[3], debut), pctEntre(debut, System.currentTimeMillis()))
    val resume = "armés ${avant.armes} → ${pendant.armes} %, écrits après ${avant.apres} → ${pendant.apres} %, écritures ${avant.tramesMin} → ${pendant.tramesMin}/min, $occasions occasions"
    val ed = p.edit().remove("evoEssai_$k").putString("evoRef_$k", instantane())
    if (garder) {
        val coupes = declencheursCoupes() + essai
        val v = p.getInt("evoVersion_$k", 1) + 1
        val hist = ((p.getString("evoHist_$k", "") ?: "").split("¤").filter { it.isNotBlank() } + "${System.currentTimeMillis()}|$v|$essai|$resume").takeLast(30)
        ed.putString("evoCoupes_$k", coupes.joinToString("§")).putInt("evoVersion_$k", v).putString("evoHist_$k", hist.joinToString("¤"))
        noterJournal("Évolution du pack", "mutation gardée : version $v", "${nomMutation(essai)} n'est plus écrit · $resume", false)
    } else {
        val refusees = ((p.getString("evoRefus_$k", "") ?: "").split("§").filter { it.isNotBlank() } + essai).toSet()
        ed.putString("evoRefus_$k", refusees.joinToString("§"))
        noterJournal("Évolution du pack", "mutation annulée", "${nomMutation(essai)} de nouveau écrit · $resume", false)
    }
    ed.apply()
}

internal fun MainActivity.revenirVersionPrecedente() {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = jeuAnticipation()
    val hist = (p.getString("evoHist_$k", "") ?: "").split("¤").filter { it.isNotBlank() }
    if (p.contains("evoEssai_$k")) { p.edit().remove("evoEssai_$k").putString("evoRef_$k", instantane()).apply(); toast("Essai en cours annulé"); return }
    val dernier = hist.lastOrNull()?.split("|") ?: run { toast("Le pack est déjà à sa version d'origine"); return }
    val coupes = declencheursCoupes() - dernier[2]
    p.edit().putString("evoCoupes_$k", coupes.joinToString("§")).putInt("evoVersion_$k", (dernier[1].toIntOrNull() ?: 2) - 1)
        .putString("evoHist_$k", hist.dropLast(1).joinToString("¤"))
        .putString("evoRefus_$k", (((p.getString("evoRefus_$k", "") ?: "").split("§").filter { it.isNotBlank() }) + dernier[2]).toSet().joinToString("§")).apply()
    noterJournal("Évolution du pack", "retour à la version ${(dernier[1].toIntOrNull() ?: 2) - 1}", "${nomMutation(dernier[2])} de nouveau écrit", false)
    toast("Retour à la version ${(dernier[1].toIntOrNull() ?: 2) - 1}")
}

internal fun MainActivity.texteEvolution(): String {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = jeuAnticipation()
    val refus = (p.getString("evoRefus_$k", "") ?: "").split("§").filter { it.isNotBlank() }.toSet()
    val l = ArrayList<String>()
    l.add("Évolution du pack ($k) : ${if (evolutionActive()) "active" else "coupée (mutations seulement listées)"} · version ${p.getInt("evoVersion_$k", 1)}")
    essaiEnCours()?.let { l.add("  Essai en cours : ne plus écrire ${nomMutation(it)} (${p.getInt("evoOccasions_$k", 0)} occasions sur les $EVO_MIN_OCCASIONS nécessaires)") }
    val coupes = declencheursCoupes(); if (coupes.isNotEmpty()) l.add("  Plus écrits (mutations gardées) : ${coupes.joinToString(", ") { nomMutation(it) }}")
    val m = mutationsPossibles(stats(), coupes + refus)
    l.add(if (m.isEmpty()) "  Mutations possibles : aucune pour l'instant" else "  Mutations possibles :\n" + m.joinToString("\n") { (r, c) -> "    ne plus écrire ${nomMutation(r)} : ${c[1]} écritures sur ${c[0]} remplacées sans que le stick droit ait servi" })
    val autres = stats().entries.filter { (r, c) -> r !in coupes && cleCoupable(r) && c[0] >= EVO_MIN_ECRITURES && (r in refus || c[1] * 100 < c[0] * EVO_GASPI_PCT) }
    if (autres.isNotEmpty()) l.add("  Déclencheurs utiles : " + autres.joinToString(" · ") { (r, c) -> "${nomMutation(r)} ${100 - c[1] * 100 / c[0]} % servis" + if (r in refus) " (mutation déjà refusée)" else "" })
    (p.getString("evoHist_$k", "") ?: "").split("¤").filter { it.isNotBlank() }.forEach { h -> val x = h.split("|"); if (x.size >= 4) l.add("  Version ${x[1]} : ${nomMutation(x[2])} n'est plus écrit · ${x[3]}") }
    return l.joinToString("\n")
}
