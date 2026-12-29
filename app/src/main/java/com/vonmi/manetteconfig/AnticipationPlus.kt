package com.vonmi.manetteconfig

import android.content.Context

/*
 * Coup anticipé, suite (3.491) :
 * 1. Habitudes : pour chaque jeu, l'appli compte quel coup rapide tu fais quand L2 ou R2 est tenue. Quand une habitude est nette
 *    (au moins 12 coups, et le même 3 fois sur 4), ce coup est écrit dès que tu prends la gâchette, avant même que le stick bouge.
 * 2. Écriture éclair : le lien Bluetooth passe en rapide dès que le stick droit part du centre, le coup anticipé n'attend pas la pause
 *    entre deux changements, et il n'est pas relu après l'écriture (une trame de moins).
 * 3. Enchaînements : l'appli retient le coup qui suit souvent un autre (moins de 1,5 s après). Quand c'est net (8 fois au moins, 7 sur 10),
 *    le suivant est préparé dès la fin du premier.
 * 4. Bilan : coups anticipés justes, corrigés et annulés, seuil, délai, habitudes et enchaînements appris, par jeu (journal et export).
 */
internal const val HABITUDE_MIN = 12
internal const val CHAINE_MIN = 8
internal const val CHAINE_MS = 1500L

/** Comptes « réglage visé → nombre » lus depuis les préférences (« a|3;b|5 »). */
internal fun lireComptes(texte: String?): MutableMap<String, Int> =
    texte.orEmpty().split(";").mapNotNull { e -> val p = e.split("|"); if (p.size == 2) p[1].toIntOrNull()?.let { p[0] to it } else null }.toMap().toMutableMap()

internal fun ecrireComptes(m: Map<String, Int>): String = m.entries.joinToString(";") { "${it.key}|${it.value}" }

/** Le coup le plus fréquent, s'il est assez net : au moins [min] coups et une part d'au moins [part] (fonction pure, testée). */
internal fun habitudeNette(m: Map<String, Int>, min: Int = HABITUDE_MIN, part: Double = 0.75): String? {
    val total = m.values.sum(); if (total < min) return null
    val (r, n) = m.maxByOrNull { it.value } ?: return null
    return if (n.toDouble() / total >= part) r else null
}

private fun MainActivity.prefsAnticipation() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun MainActivity.jeuEnCours(): String = jeuAnticipation()

/** Écriture éclair : vrai pendant l'écriture d'un coup anticipé (pas de relecture après l'envoi). */
internal var ecritureEclair = false
/** Le prochain changement passe sans attendre la pause entre deux changements. */
internal var passeDroit = false

/** Lien rapide dès que le stick droit quitte le centre, quand ce stick a des coups rapides. */
internal fun MainActivity.preparerLienRapide() {
    // 3.508 : branchement de la mesure d'arrivée du coup anticipé (une fois)
    if (scuf.surSuiviParti == null) scuf.surSuiviParti = { if (arriveeCoup == 0L && ecritureCoupDemandee) arriveeCoup = System.currentTimeMillis() }
    if (scuf.surSuiviDebut == null) scuf.surSuiviDebut = { if (debutEnvoiCoup == 0L && ecritureCoupDemandee) debutEnvoiCoup = System.currentTimeMillis() }
    // 3.509 : une fois, l'écriture sans réponse coupée à tort en 3.508 (fausses pertes) est remise
    val pp = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (!pp.getBoolean("sansReponseRemis509", false)) { pp.edit().putBoolean("sansReponse", true).putBoolean("sansReponseRemis509", true).apply(); pertesSansReponse = 0 }
    if (!pp.getBoolean("pertesRemises511", false)) { pp.edit().putBoolean("sansReponse", true).putBoolean("pertesRemises511", true).apply(); pertesSansReponse = 0 }
    if (scuf.ready && anticipationActive() && lienRapideUtile()) scuf.lienRapide()
}

/* ------------------------------------------------------------------ 3.508 ------------------------------------------------------------------ */

/** 3.509 : étapes de l'écriture du coup anticipé (demande, sortie de la file, début de l'envoi). */
internal var demandeCoup = 0L
internal var sortieCoup = 0L
internal var debutEnvoiCoup = 0L
internal var coupDirect = false
internal var tramesDevant = 0

internal fun MainActivity.noterArme() {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = "antArrArme_${jeuAnticipation()}"
    p.edit().putLong(k, p.getLong(k, 0L) + 1L).apply()
}

/** Arrivée du coup anticipé dans la manette : null déjà en place (rien à écrire), Long.MIN_VALUE pas partie avant le retour du stick, sinon avance sur le pic (négative = retard). */
internal fun MainActivity.noterArrivee(v: Long?) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = jeuAnticipation(); val ed = p.edit()
    fun plus(c: String, n: Long = 1L) { ed.putLong("${c}_$k", p.getLong("${c}_$k", 0L) + n) }
    when {
        v == null -> plus("antArrPlace")
        v == Long.MIN_VALUE -> plus("antArrRate")
        v >= 0L -> { plus("antArrAvant"); plus("antArrAvantMs", v) }
        else -> { plus("antArrApres"); plus("antArrApresMs", -v) }
    }
    // 3.509 : détail du temps entre la demande et l'envoi parti
    if (v != null && v != Long.MIN_VALUE && demandeCoup > 0L && sortieCoup >= demandeCoup && debutEnvoiCoup >= sortieCoup && arriveeCoup >= debutEnvoiCoup) {
        plus("antTpsNb"); plus("antTpsFile", sortieCoup - demandeCoup); plus("antTpsCalcul", debutEnvoiCoup - sortieCoup); plus("antTpsEnvoi", arriveeCoup - debutEnvoiCoup)
        if (coupDirect) plus("antTpsDirect"); plus("antTpsDevant", tramesDevant.toLong())
    }
    ed.apply()
}

internal fun arriveeTexte(p: android.content.SharedPreferences, k: String): String {
    val av = p.getLong("antArrAvant_$k", 0L); val ap = p.getLong("antArrApres_$k", 0L); val pl = p.getLong("antArrPlace_$k", 0L); val ra = p.getLong("antArrRate_$k", 0L)
    val ar = p.getLong("antArrArme_$k", 0L)
    if (av + ap + pl + ra + ar == 0L) return ""
    val mav = if (av > 0) p.getLong("antArrAvantMs_$k", 0L) / av else 0L; val map = if (ap > 0) p.getLong("antArrApresMs_$k", 0L) / ap else 0L
    val tn = p.getLong("antTpsNb_$k", 0L)
    val detail = if (tn > 0) "\nTemps de l'écriture : file ${p.getLong("antTpsFile_$k", 0L) / tn} ms, calcul ${p.getLong("antTpsCalcul_$k", 0L) / tn} ms, envoi ${p.getLong("antTpsEnvoi_$k", 0L) / tn} ms ($tn coups, " +
        "${p.getLong("antTpsDirect_$k", 0L)} en écriture directe, ${p.getLong("antTpsDevant_$k", 0L) * 10 / tn / 10.0} trames devant en moyenne)" else ""
    return "\nÉcriture du coup : $ar armés d'avance, $av arrivées avant le pic (de $mav ms), $ap après (de $map ms), $pl déjà en place, $ra parties trop tard" + detail
}

/** Règle que l'habitude écrirait dans le contexte présent (L2, R2 tenue, en déplacement), sinon null. */
internal fun MainActivity.regleHabituelle(): String? {
    val ctx = when { gachetteTenue[0] -> "L2"; gachetteTenue[1] -> "R2"; stickAmplitude[0] >= COURSE_SEUIL -> "G"; else -> return null }
    return habitudeNette(lireComptes(getSharedPreferences("etat", Context.MODE_PRIVATE).getString("habit_${jeuAnticipation()}_$ctx", null)))
}

/*
 * Mesures du stick (3.508) : intervalle entre deux positions reçues, avec le lien rapide et avec le lien équilibré.
 * Si le lien rapide donne des mesures plus serrées (4 ms ou plus, sur 300 mesures de chaque), il est gardé tant que les sticks bougent.
 */
private var dernierFlux = 0L
private var dernierGarde = 0L
internal var fluxRapideN = 0L; internal var fluxRapideMs = 0L; internal var fluxEqN = 0L; internal var fluxEqMs = 0L
internal fun fluxPlusRapide(nR: Long, msR: Long, nE: Long, msE: Long): Boolean = nR >= 300 && nE >= 300 && (msR + 4 * nR) * nE <= msE * nR

internal fun MainActivity.noterFlux() {
    val t = android.os.SystemClock.uptimeMillis()
    if (dernierFlux > 0L) { val dt = t - dernierFlux; if (dt in 1L..200L) { if (scuf.lienRapideActif) { fluxRapideN++; fluxRapideMs += dt } else { fluxEqN++; fluxEqMs += dt } } }
    dernierFlux = t
    // 3.516 : repos des sticks, pour la lecture du profil actif
    if (stickAmplitude[0] > 0.2f || stickAmplitude[1] > 0.2f) dernierMouvementStick = t
    if (reposPour !== scuf) { reposPour = scuf; scuf.sticksAuRepos = { android.os.SystemClock.uptimeMillis() - dernierMouvementStick >= 1000L } }
    // 3.568 : lien rapide gardé pendant tout le match : chaque mouvement le prolonge d'une minute (avant : 5 s, il retombait à chaque pause)
    if (lienRapideUtile() && !bancActif && (stickAmplitude[0] > 0.2f || stickAmplitude[1] > 0.2f) && t - dernierGarde > 2000L) {
        if (lienMatchActif()) { dernierGarde = t; scuf.garderLienRapide(LIEN_MATCH_MS) }
        else if (anticipationActive() && fluxPlusRapide(fluxRapideN, fluxRapideMs, fluxEqN, fluxEqMs)) { dernierGarde = t; scuf.garderLienRapide(5000L) }
    }
}

internal const val LIEN_MATCH_MS = 60_000L
internal fun MainActivity.lienMatchActif(): Boolean = !modePrudent() && getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("lienMatch", true)
/** Fin du maintien (fonction pure, testée) : une demande plus courte ne raccourcit jamais celle en cours. */
internal fun finMaintienLien(actuelle: Long, maintenant: Long, ms: Long): Long = maxOf(actuelle, maintenant + ms)

private var dernierMouvementStick = 0L
private var reposPour: ScufBle? = null

internal fun MainActivity.texteLiaisonPlus(): String {
    val l = ArrayList<String>()
    l.add("Écriture sans réponse : ${if (!scuf.sansReponsePossible()) "non prise en charge par la manette" else if (!ecritureSansReponseActive()) "coupée" else "active"}" +
        (if (scuf.tramesSansReponse > 0) ", ${scuf.tramesSansReponse} envois, ${scuf.msSansReponse / scuf.tramesSansReponse} ms en moyenne" else "") + ", $pertesSansReponse perdus")
    if (fluxRapideN + fluxEqN > 0) l.add("Mesures du stick : toutes les ${if (fluxRapideN > 0) fluxRapideMs * 10 / fluxRapideN / 10.0 else "-"} ms (lien rapide, $fluxRapideN) · ${if (fluxEqN > 0) fluxEqMs * 10 / fluxEqN / 10.0 else "-"} ms (équilibré, $fluxEqN)" +
        if (fluxPlusRapide(fluxRapideN, fluxRapideMs, fluxEqN, fluxEqMs)) " : lien rapide gardé en jeu" else "")
    texteEcritures515()?.let { l.add(it) }
    l.add(texteMiroir())   // 3.526
    l.add("Timing du tir : ${decalageTir()}")   // 3.531
    if (scuf.tramesRetirees > 0 || calculsDifferes > 0) l.add("File d'envoi : ${scuf.tramesRetirees} écritures périmées retirées, $calculsDifferes calculs lancés après l'envoi direct")
    return l.joinToString("\n")
}

/*
 * Bord du coup (3.508) : quand la base du stick droit est écrite, sa courbe au-delà de 80 % glisse vers celle du coup rapide le plus joué
 * (mélange progressif de 80 à 100 %, jamais décroissant). Le centre reste celui de la base.
 */
internal fun MainActivity.bordCoupActif(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("bordCoup", true)

internal fun interpoler(pts: List<Pair<Int, Int>>, x: Int): Float {
    if (pts.isEmpty()) return x.toFloat()
    val t = pts.sortedBy { it.first }
    if (x <= t.first().first) return t.first().second.toFloat()
    for (i in 1 until t.size) if (x <= t[i].first) {
        val (x0, y0) = t[i - 1]; val (x1, y1) = t[i]
        return if (x1 == x0) y1.toFloat() else y0 + (y1 - y0) * (x - x0).toFloat() / (x1 - x0)
    }
    return t.last().second.toFloat()
}

/** Courbe de base dont le bord (au-delà de 80) glisse vers celle du coup (fonction pure, testée). */
internal fun bordDuCoup(base: List<Pair<Int, Int>>, coup: List<Pair<Int, Int>>, debut: Int = 80): List<Pair<Int, Int>> {
    var prec = Int.MIN_VALUE
    val d = debut.coerceIn(50, 95)
    return base.map { (x, y) ->
        val ny = if (x <= d) y else { val w = (x - d) / (100f - d); Math.round(y * (1 - w) + interpoler(coup, x) * w) }
        val m = maxOf(ny, prec); prec = m; x to m
    }
}

internal fun MainActivity.regleBord(): String? {
    regleArmement()?.let { return it }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    val n = (0..7).map { nombreCoupsDirection(it, "libre") + nombreCoupsDirection(it, "course") }
    if (n.sum() < 10) return p.getString("sCoup_${pr}_1", null)
    val d = n.indices.maxByOrNull { n[it] } ?: return null
    return p.getString("sCoupDir_${pr}_${d}_1", null) ?: p.getString("sCoup_${pr}_1", null)
}

internal fun MainActivity.pointsDeRegle(valeur: String): List<Pair<Int, Int>>? {
    val rg = regleStickDe(valeur, 1) ?: return null
    pointsSurMesure(rg.jeu?.id, rg.reglage?.id)?.let { return it }   // 4.0
    val formes = rg.reglage?.formes ?: profilStick(rg.jeu?.id ?: "", 1, rg.action)
    val place = hauteurPour(rg.action) + (rg.reglage?.ajuste ?: 0) + ajusteHauteur(scufProfile, 1)
    return if (formes != null) pointsPlaces(formes, place) else combinaisonPlacee(rg.action, place).second
}

internal fun MainActivity.avecBordDuCoup(valeur: String, pts: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
    val coup = coupPourBord(valeur)
    val cp = coup?.let { pointsDeRegle(it) }
    bordActuel = if (cp != null) coup else null
    return if (cp != null) bordDuCoup(pts, cp, debutBord()) else pts
}

/*
 * 3.514 : point de mélange appris par pack : l'app garde l'amplitude maximale de vos gestes lents du stick droit (pas des coups rapides)
 * et place le début du bord juste au-dessus de 9 gestes sur 10 (3 points de marge), entre 75 et 92 %. 80 % tant qu'elle n'a pas 20 gestes.
 */
private val gestesLents = ArrayList<Float>()
internal fun MainActivity.debutBord(): Int = getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("bordDebut_${jeuAnticipation()}", 80)
/** Début du bord d'après les amplitudes des gestes lents (fonction pure, testée). */
internal fun debutBordAppris(pics: List<Float>): Int? {
    if (pics.size < 20) return null
    val s = pics.sorted(); val p90 = s[(s.size * 9 / 10).coerceAtMost(s.size - 1)]
    return (Math.round(p90 * 100f) + 3).coerceIn(75, 92)
}
internal fun MainActivity.noterGesteLent(pic: Float) {
    if (!reglageAutoActif()) return
    gestesLents.add(pic)
    val d = debutBordAppris(gestesLents) ?: return
    gestesLents.clear()
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = "bordDebut_${jeuAnticipation()}"
    val avant = p.getInt(k, 80)
    if (d != avant) { p.edit().putInt(k, d).apply(); noterJournal("Réglage auto", "bord du coup appris sur vos gestes lents", "$avant → $d %", false) }
}

/*
 * 3.513 : courbe mixte. Au repos, une règle du stick gauche (poussé, relâché, gâchette lâchée) garde son centre et prend le bord du coup armé
 * (au-delà de 80 %), au lieu d'être remplacée par lui : un geste lent garde la sensation du layup, le pic d'un coup rapide a déjà celle du coup.
 */
internal var bordActuel: String? = null
internal fun MainActivity.courbeMixteActive(): Boolean = !modePrudent() && getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("courbeMixte", true)
internal fun reglesContexte(p: android.content.SharedPreferences, pr: Int): List<String> =
    listOfNotNull(p.getString("sPousse_${pr}_1", null), p.getString("sRepos_${pr}_1", null), p.getString("sRelache_${pr}_0_1", null), p.getString("sRelache_${pr}_1_1", null))
/** 3.514 : règles « L2 tenue » et « R2 tenue » du stick droit (courbe mixte avec la gâchette tenue). */
internal fun reglesTenue(p: android.content.SharedPreferences, pr: Int): List<String> =
    listOfNotNull(p.getString("sTient_${pr}_0_1", null), p.getString("sTient_${pr}_1_1", null))

/** Coup dont le bord va sur ce réglage du stick droit, sinon null. */
internal fun MainActivity.coupPourBord(valeur: String): String? {
    if (!anticipationActive()) return null
    if (DegresFoot.jeuDe(valeur)?.let { degresJeu(it, 1) } != null) return null   // 9.7 : la courbe vient du préréglage, elle ne porte plus le bord d'un autre geste
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    if (valeur == p.getString("sRetour_${pr}_1", null)) return if (bordCoupActif()) regleBord()?.takeIf { it != valeur } else null
    if (!courbeMixteActive() || !armementActif()) return null
    // 3.514 : règle « gâchette tenue » : le bord du coup qu'on ferait avec cette gâchette (coup avec L2, sinon la technique commune des coups)
    if (valeur in reglesTenue(p, pr)) {
        val c = p.getString("sCoupL2_${pr}_1", null)?.takeIf { valeur == p.getString("sTient_${pr}_0_1", null) }
            ?: techniqueUnique((0..7).map { p.getString("sCoupDir_${pr}_${it}_1", null) }, p.getString("sCoup_${pr}_1", null))
        return c?.takeIf { it != valeur }
    }
    if (valeur !in reglesContexte(p, pr)) return null
    return regleArmement()?.takeIf { it != valeur }
}

/** Ajout à la signature du stick droit quand sa courbe porte le bord d'un coup (une même règle, avec ou sans bord, n'est pas la même écriture). */
/** 3.606 : le bord d'un coup qui a la même courbe que la règle ne change rien : il ne compte pas (fonction pure, testée). */
internal fun bordUtile(valeur: String, coup: String?): String? = coup?.takeIf { !memeCourbeTir(valeur, it) }
internal fun MainActivity.suffixeBord(valeur: String): String = if (DeclicSeul.stick(DegresFoot.jeuDe(valeur), 1)) "" else (bordUtile(valeur, coupPourBord(valeur))?.let { "|bord:$it@${debutBord()}" } ?: "") + suffixeTir(valeur)
/** 3.531 : timing du tir sur la règle « à fond » du stick droit. */
internal fun MainActivity.suffixeTir(valeur: String): String = if (relachementNetPour(valeur)) SUFFIXE_NET else if (decalageTir() != 0 && valeur == getSharedPreferences("etat", Context.MODE_PRIVATE).getString("sFond_${scufProfile}_1", null)) "|tir:${decalageTir()}" else ""
internal fun MainActivity.avecTimingTir(valeur: String, pts: List<Pair<Int, Int>>): List<Pair<Int, Int>> = if (relachementNetPour(valeur)) relachementNet(pts) else if (suffixeTir(valeur).isEmpty()) pts else hautDecale(pts, decalageTir())   // 3.611

/** Bilan : « J » juste, « C » corrigé, « A » annulé. */
internal fun MainActivity.compterAnticipation(type: String, d: Int = -1) {
    val p = prefsAnticipation(); val k = "ant${type}_${jeuEnCours()}"
    val ed = p.edit().putInt(k, p.getInt(k, 0) + 1)
    // 3.502 : bilan par direction (justes, corrigés, annulés)
    if (d >= 0 && type != "V") { val kd = "antD${type}_${jeuEnCours()}_$d"; ed.putInt(kd, p.getInt(kd, 0) + 1) }
    if (d >= 0 && type == "V") { val kd = "antDJ_${jeuEnCours()}_$d"; ed.putInt(kd, p.getInt(kd, 0) + 1) }
    ed.apply()
}

/** 3.502 : bilan par direction d'un pack, pour le journal et l'export. */
internal fun bilanDirectionsTexte(p: android.content.SharedPreferences, k: String): String {
    val l = (0..7).mapNotNull { d ->
        val j = p.getInt("antDJ_${k}_$d", 0); val c = p.getInt("antDC_${k}_$d", 0); val a = p.getInt("antDA_${k}_$d", 0)
        if (j + c + a == 0) null else {
            val s = if (p.contains("anticipSeuil_${k}_d$d")) ", seuil ${(p.getFloat("anticipSeuil_${k}_d$d", ANTICIPATION_SEUIL) * 100).toInt()} %" else ""
            "${DIRECTIONS[d]} : $j justes, $c corrigés, $a annulés$s"
        }
    }
    return if (l.isEmpty()) "" else "\nPar direction : " + l.joinToString(" · ")
}

private var dernierCoupRegle: String? = null
private var dernierCoupA = 0L

/** Coup rapide confirmé : retient l'habitude (gâchette tenue) et l'enchaînement, puis prépare le suivant s'il est net. */
/** Double coup préparé (3.492) : quand tu fais souvent un double coup (au moins 3 coups sur 10, sur 10 coups ou plus), son réglage est écrit
 *  juste après le premier coup ; sans second coup dans l'écart prévu, le premier reprend sa place. */
internal const val DOUBLE_PART = 0.3
internal fun doubleFrequent(doubles: Int, total: Int, part: Double = DOUBLE_PART): Boolean = total >= 10 && doubles.toDouble() / total >= part
internal const val DOUBLE_PART_BAS = 0.10
/** La préparation du double coup n'a servi que moins de 3 fois sur ses 10 dernières (fonction pure, testée). */
internal fun preparationInutile(h: String): Boolean = h.length >= VITE_FENETRE && h.count { it == '1' } < 3
internal var doublePrepareEnCours = false
internal fun MainActivity.noterDoublePrepare(ok: Boolean) {
    if (!doublePrepareEnCours) return
    doublePrepareEnCours = false
    if (!reglageAutoActif()) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = "antDblPrep_${jeuAnticipation()}"
    p.edit().putString(k, ajouterVite(p.getString(k, "") ?: "", ok)).apply()
}

internal fun MainActivity.retenirCoup(regle: String?, l2: Boolean, r2: Boolean, double: Boolean = false, jeton: Int = 0, ecartDoubleMs: Long = 400L) {
    if (regle == null) return
    val maintenant = System.currentTimeMillis()
    val jeu = jeuEnCours()
    val p = prefsAnticipation()
    if (reglageAutoActif()) {
        val ed = p.edit()
        val ctx = if (l2) "L2" else if (r2) "R2" else if (autreStickPousse[0]) "G" else null
        if (ctx != null) { val k = "habit_${jeu}_$ctx"; val m = lireComptes(p.getString(k, null)); m[regle] = (m[regle] ?: 0) + 1; ed.putString(k, ecrireComptes(m)) }
        val avant = dernierCoupRegle
        if (avant != null && maintenant - dernierCoupA <= CHAINE_MS) {
            val k = "chaine_${jeu}_$avant"; val m = lireComptes(p.getString(k, null)); m[regle] = (m[regle] ?: 0) + 1; ed.putString(k, ecrireComptes(m))
        }
        val kd = "coupsDoubles_$jeu"; val kt = "coupsTotal_$jeu"
        ed.putInt(kt, p.getInt(kt, 0) + 1); if (double) ed.putInt(kd, p.getInt(kd, 0) + 1)
        ed.apply()
    }
    dernierCoupRegle = regle; dernierCoupA = maintenant
    if (!anticipationActive()) return
    val suivant = habitudeNette(lireComptes(p.getString("chaine_${jeu}_$regle", null)), CHAINE_MIN, 0.7)
    if (suivant != null) { if (suivant != regle) main.postDelayed({ demanderStick(1, suivant, "enchaînement prévu (après ${nomCourt(regle)})") }, 60L); return }
    // Double coup préparé ; 3.514 : dès 10 % de doubles coups (au lieu de 30 %) tant que la préparation sert au moins 3 fois sur 10 dans ce pack
    val doubles = p.getInt("coupsDoubles_$jeu", 0); val total = p.getInt("coupsTotal_$jeu", 0)
    val prepOk = !modePrudent() && (!reglageAutoActif() || !preparationInutile(p.getString("antDblPrep_$jeu", "") ?: ""))
    if (double || !(doubleFrequent(doubles, total) || (prepOk && doubleFrequent(doubles, total, DOUBLE_PART_BAS)))) return
    // 3.525 : après un coup couvert par le bord, pas de préparation tant que les doubles coups restent sous 30 %
    if (coupParBord[1] && !doubleFrequent(doubles, total)) return
    if (CameraSeule.actif(p, scufProfile, 1)) return   // 24.5
    val r2Double = p.getString("sCoup2_${scufProfile}_1", null) ?: return
    if (r2Double == regle) return
    doublePrepareEnCours = true
    main.postDelayed({ passeDroit = true; demanderStick(1, r2Double, "double coup préparé") }, 60L)
    main.postDelayed({ if (coupJetonPublic[1] == jeton) { if (doublePrepareEnCours) noterDoublePrepare(false)
        // 3.525 : coup couvert par le bord : retour à la règle de repos (courbe mixte), pas au coup complet
        val cible = if (coupParBord[1]) (retourStick(1) ?: regle) else regle
        demanderStick(1, cible, "double coup préparé : pas de second coup") } }, ecartDoubleMs + 60L)
}

/** Gâchette prise : si l'habitude est nette, le coup rapide habituel est écrit tout de suite. */
internal fun MainActivity.regleHabitudeGachette(s: Int): String? {
    if (!anticipationActive()) return null
    val prefs = prefsAnticipation()
    if (!aUnCoupRapide(prefs, scufProfile, 1)) return null
    return habitudeNette(lireComptes(prefs.getString("habit_${jeuEnCours()}_${if (s == 0) "L2" else "R2"}", null)))
}

internal fun MainActivity.habitudeGachettePrete(s: Int): Boolean {
    if (!anticipationActive()) return false
    val prefs = prefsAnticipation()
    if (!aUnCoupRapide(prefs, scufProfile, 1)) return false
    return habitudeNette(lireComptes(prefs.getString("habit_${jeuEnCours()}_${if (s == 0) "L2" else "R2"}", null))) != null
}

internal fun MainActivity.predireHabitude(s: Int) {
    if (!anticipationActive()) return
    val prefs = prefsAnticipation(); val pr = scufProfile
    if (!aUnCoupRapide(prefs, pr, 1)) return
    val ctx = if (s == 0) "L2" else "R2"
    val regle = habitudeNette(lireComptes(prefs.getString("habit_${jeuEnCours()}_$ctx", null))) ?: return
    preparerLienRapide()
    demanderStick(1, regle, "coup prévu (habitude : $ctx tenue)")
}

internal fun nomCourt(regle: String): String = regle.substringAfter(":").substringBefore("__")

/** Bilan par pack (3.492) pour le journal et l'export. */
internal fun MainActivity.bilanAnticipationTexte(): String {
    val p = prefsAnticipation()
    val cles = (JEUX_REGLAGE.map { it.id to it.nom } + PACKS_JEU.map { "${it.jeu}.${it.id}" to "${JEUX_REGLAGE.firstOrNull { g -> g.id == it.jeu }?.nom ?: it.jeu} — ${it.nom}" })
        .filter { (k, _) -> listOf("J", "C", "A", "V").any { p.getInt("ant${it}_$k", 0) > 0 } || p.contains("anticipSeuil_$k") }
    if (cles.isEmpty()) return "Pas encore de coup anticipé."
    return cles.joinToString("\n\n") { (k, nom) ->
        val j = p.getInt("antJ_$k", 0); val c = p.getInt("antC_$k", 0); val a = p.getInt("antA_$k", 0); val v = p.getInt("antV_$k", 0); val t = (j + c + a + v).coerceAtLeast(1)
        val gn = p.getInt("antGainNb_$k", 0); val gain = if (gn > 0) "\nAvance moyenne sur le pic du geste : ${p.getLong("antGainSom_$k", 0L) / gn} ms ($gn coups)" else ""
        val vites = listOf(0, 1).mapNotNull { s -> p.getString("antVite_${k}_$s", null)?.takeIf { it.isNotEmpty() }?.let { h -> "${if (s == 0) "L2" else "R2"} écrasée anticipée : ${h.count { it == '1' }} justes sur ${h.length}${if (viteTropAnnulee(h)) " (plus anticipée)" else ""}" } } +
            NOMS_APPRIS.mapNotNull { (n, nomA) -> p.getString("${n}_$k", null)?.takeIf { it.isNotEmpty() }?.let { h -> "$nomA : ${h.count { it == '1' }} bons sur ${h.length}${if (viteTropAnnulee(h)) " (coupé)" else ""}" } }
        val seuil = (p.getFloat("anticipSeuil_$k", ANTICIPATION_SEUIL) * 100).toInt(); val ms = p.getLong("anticipMs_$k", ANTICIPATION_MS)
        val hab = listOf("L2", "R2", "G").mapNotNull { ctx -> habitudeNette(lireComptes(p.getString("habit_${k}_$ctx", null)))?.let { "${if (ctx == "G") "en déplacement" else "$ctx tenue"} → ${nomCourt(it)}" } }
        val nbChaines = p.all.keys.count { it.startsWith("chaine_${k}_") && habitudeNette(lireComptes(p.getString(it, null)), CHAINE_MIN, 0.7) != null }
        val d = p.getInt("coupsDoubles_$k", 0); val tc = p.getInt("coupsTotal_$k", 0)
        "$nom : $j justes (${j * 100 / t} %), $v corrigés en vol, $c corrigés, $a annulés · seuil $seuil %, délai ${enSecondes(ms.toInt())}" + gain + arriveeTexte(p, k) + gestesTexte(p, k) +
            (if (p.contains("bordDebut_$k")) "\nBord du coup à partir de ${p.getInt("bordDebut_$k", 80)} %" else "") +
            (if (vites.isNotEmpty()) "\n" + vites.joinToString(" · ") else "") +
            (if (hab.isNotEmpty()) "\nHabitudes : ${hab.joinToString(", ")}" else "") +
            (if (nbChaines > 0) "\nEnchaînements appris : $nbChaines" else "") +
            (if (tc > 0) "\nDoubles coups : $d sur $tc${if (doubleFrequent(d, tc)) " (préparés)" else ""}" else "") + bilanDirectionsTexte(p, k) + directionsEviteesTexte(k) + directionsPartoutTexte(k) + fondTexte(k) + (if (k == jeuAnticipation()) anticipationCoupeeTexte() else "")
    }
}

internal fun MainActivity.effacerApprentissageAnticipation() {
    val p = prefsAnticipation(); val ed = p.edit()
    for (k in p.all.keys) if (k.startsWith("habit_") || k.startsWith("chaine_") || k.startsWith("antJ_") || k.startsWith("antC_") || k.startsWith("antA_") ||
        k.startsWith("anticipSeuil_") || k.startsWith("anticipMs_") || k.startsWith("coupsDoubles_") || k.startsWith("coupsTotal_") || k.startsWith("antDir_") || k.startsWith("antDirN_") || k.startsWith("antV_") ||
        k.startsWith("antArr") || k.startsWith("antPre_") || k.startsWith("antRot_") || k.startsWith("antGeste_") || k.startsWith("bordDebut_") || k.startsWith("antDblPrep_") || k.startsWith("antGainSom_") || k.startsWith("antGainNb_") || k.startsWith("antVite_") || k.startsWith("antVif_") || k.startsWith("antHab_") || k.startsWith("antMi_") ||
        k.startsWith("antDJ_") || k.startsWith("antDirG") || k.startsWith("antFond") || k.startsWith("antSejour_") || k.startsWith("avance") || k.startsWith("carte_") || k.startsWith("liaison_") || k.startsWith("antArmeH_") || k.startsWith("antDC_") || k.startsWith("antDA_")) ed.remove(k)
    ed.apply()
    viderCartes()   // 3.537, 3.569
    ed.remove("tirTotPoids2").remove("tirTotPoids3").remove("tirTotPoids4").remove("tirTotPoids5").remove("tirTotPoids6").apply()   // 3.546 : le réseau repart de ses poids appris sur vos enregistrements
}


/*
 * Coup anticipé par direction (3.495) : pour chaque pack et chaque direction, l'appli garde les 4 derniers coups anticipés (confirmé ou annulé).
 * Une direction annulée au moins 3 fois sur 4 n'est plus anticipée (le coup rapide y marche toujours, écrit après le geste) ;
 * elle redevient anticipée si un vrai coup rapide y est fait 3 fois de suite.
 */
internal const val DIR_FENETRE = 4

/** Historique d'une direction : « 1 » confirmé, « 0 » annulé, le plus récent à la fin (fonction pure, testée). */
internal fun ajouterHistorique(h: String, confirme: Boolean): String = (h + if (confirme) "1" else "0").takeLast(DIR_FENETRE)
internal fun directionTropAnnulee(h: String): Boolean = h.length >= DIR_FENETRE && h.count { it == '0' } >= 3

/** 3.496 : contexte d'une direction, appris à part : au poste (L2 tenue) ou libre. */
internal fun contexteDirection(l2: Boolean, r2: Boolean = false, course: Boolean = false): String = if (l2) "L2" else if (r2) "R2" else if (course) "course" else "libre"
/** 3.502 : stick gauche poussé à plus de 30 % = en course (les gestes « en courant » ne partent pas comme ceux « à l'arrêt »). */
internal const val COURSE_SEUIL = 0.3f
/** Contexte noté au moment du coup anticipé (pour le bilan à la confirmation ou à l'annulation). */
internal var contexteAnticipe = "libre"

internal fun cleDirection(cle: String, ctx: String, d: Int) = "antDir_${cle}_${ctx}_$d"

internal fun MainActivity.directionEvitee(d: Int, ctx: String): Boolean =
    reglageAutoActif() && directionTropAnnulee(getSharedPreferences("etat", Context.MODE_PRIVATE).getString(cleDirection(jeuAnticipation(), ctx, d), "") ?: "")

private fun nomContexte(ctx: String) = when (ctx) { "L2" -> " avec L2 tenue"; "R2" -> " avec R2 tenue"; "course" -> " en course"; else -> "" }

internal fun MainActivity.noterDirection(d: Int, confirme: Boolean) {
    if (d < 0 || !reglageAutoActif()) return
    val ctx = contexteAnticipe
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = cleDirection(jeuAnticipation(), ctx, d)
    val avant = p.getString(k, "") ?: ""
    val apres = ajouterHistorique(avant, confirme)
    p.edit().putString(k, apres).apply()
    noterDirectionGlobale(d, confirme)   // 3.523
    if (directionTropAnnulee(apres) && !directionTropAnnulee(avant)) noterJournal("Réglage auto", "coup anticipé ${DIRECTIONS[d]}${nomContexte(ctx)} : 3 annulés sur 4", "direction plus anticipée", false)
}

/** Coup rapide confirmé dans une direction non anticipée : il compte pour la rouvrir (3 vrais coups de suite), dans son contexte. */
internal fun MainActivity.coupDansDirection(d: Int, l2: Boolean, r2: Boolean = false, course: Boolean = false) {
    if (d < 0 || !reglageAutoActif()) return
    val ctx = contexteDirection(l2, r2, course)
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = cleDirection(jeuAnticipation(), ctx, d)
    val h = p.getString(k, "") ?: ""
    if (!directionTropAnnulee(h)) return
    val apres = ajouterHistorique(h, true)
    p.edit().putString(k, apres).apply()
    if (!directionTropAnnulee(apres)) noterJournal("Réglage auto", "coup rapide ${DIRECTIONS[d]}${nomContexte(ctx)} : vrais coups répétés", "direction de nouveau anticipée", false)
}

/*
 * Direction habituelle (3.502) : quand l'élan part à moins de 8° d'une limite entre deux directions, l'appli prend celle où tu fais le plus de
 * vrais coups rapides dans ce contexte (au moins 5 coups, et deux fois plus que l'autre) ; sinon elle garde l'élan.
 */
internal const val ZONE_HESITATION = 8.0
private val LIMITES_CARDINALES = listOf(Triple(45.0, 3, 0), Triple(135.0, 0, 2), Triple(-45.0, 3, 1), Triple(-135.0, 2, 1))
private val LIMITES_DIAGONALES = listOf(Triple(22.5, 3, 5), Triple(67.5, 5, 0), Triple(112.5, 0, 4), Triple(157.5, 4, 2),
    Triple(-22.5, 3, 7), Triple(-67.5, 7, 1), Triple(-112.5, 1, 6), Triple(-157.5, 6, 2))

/** Les deux directions entre lesquelles l'élan hésite, sinon null (fonction pure, testée). */
internal fun directionsVoisines(x: Float, y: Float, diagonales: Boolean): Pair<Int, Int>? {
    if (x == 0f && y == 0f) return null
    val ang = Math.toDegrees(kotlin.math.atan2(y.toDouble(), x.toDouble()))
    return (if (diagonales) LIMITES_DIAGONALES else LIMITES_CARDINALES).firstOrNull { kotlin.math.abs(ang - it.first) < ZONE_HESITATION }?.let { it.second to it.third }
}

/** 0 = la première, 1 = la seconde, null = pas d'habitude nette (fonction pure, testée). */
internal fun choisirDirection(n1: Int, n2: Int): Int? = when {
    maxOf(n1, n2) < 5 -> null
    n1 >= 2 * n2 -> 0
    n2 >= 2 * n1 -> 1
    else -> null
}

internal fun MainActivity.nombreCoupsDirection(d: Int, ctx: String): Int =
    getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("antDirN_${jeuAnticipation()}_${ctx}_$d", 0)

/** Vrai coup rapide dans une direction : il compte pour l'habitude de direction. */
internal fun MainActivity.compterCoupDirection(d: Int, ctx: String) {
    if (d < 0 || !reglageAutoActif()) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = "antDirN_${jeuAnticipation()}_${ctx}_$d"
    p.edit().putInt(k, (p.getInt(k, 0) + 1).coerceAtMost(500)).apply()
}

/** Direction retenue pour un élan : (secteur, diagonale ou -1). */
internal fun MainActivity.directionHabituelle(dx: Float, dy: Float, ctx: String, diagonales: Boolean, secteur: Int, diagonale: Int): Pair<Int, Int> {
    val (d1, d2) = directionsVoisines(dx, dy, diagonales) ?: return secteur to diagonale
    val i = choisirDirection(nombreCoupsDirection(d1, ctx), nombreCoupsDirection(d2, ctx)) ?: return secteur to diagonale
    val d = if (i == 0) d1 else d2
    return if (d >= 4) secteur to d else d to -1
}

/*
 * Annulation précoce (3.502) : un coup anticipé dont le stick s'arrête sous le seuil du coup rapide (plus de 60 ms sans monter, 100 ms après
 * l'anticipation) n'est pas un coup rapide : le stick reprend son réglage sans attendre la durée du geste.
 */
internal fun fauxDepart(maxA: Float, seuil: Float, depuisMs: Long, calmeMs: Long): Boolean = depuisMs >= 100L && calmeMs >= 60L && maxA < seuil - 0.05f

/*
 * Fin anticipée (3.502) : le coup rapide est reconnu dès que le stick revient vite vers le centre (sous 50 %, en chute de 12 points ou plus
 * depuis la mesure précédente), sans attendre qu'il passe sous 20 %.
 */
internal fun finAnticipee(a: Float, chute: Float, pic: Boolean, depuisMs: Long, gesteMs: Long): Boolean = pic && a < 0.5f && chute >= 0.12f && depuisMs < gesteMs

internal fun MainActivity.directionsEviteesTexte(cle: String): String {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    return listOf("libre" to "", "course" to " (en course)", "L2" to " (L2 tenue)", "R2" to " (R2 tenue)").joinToString("") { (ctx, nom) ->
        val l = (0..7).filter { directionTropAnnulee(p.getString(cleDirection(cle, ctx, it), "") ?: "") }.map { DIRECTIONS[it] }
        if (l.isEmpty()) "" else "\nPas anticipé$nom : ${l.joinToString(", ")}"
    }
}


/** 3.497 : une fois, le seuil du coup anticipé du Shooteur de 2K26 repart de 50 % (il était monté au maximum à cause des tirs, désormais écartés par direction). */
internal fun MainActivity.seuilShooteurRemisUneFois() {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (p.getBoolean("seuilShooteur50", false)) return
    p.edit().putFloat("anticipSeuil_nba2k26.nbashooteur", 0.50f).putBoolean("seuilShooteur50", true).apply()
}


/*
 * Armement (3.501) : quand les 8 coups rapides du stick droit mènent tous à la même technique (2K26 : le tir ultra-précis), la direction ne compte pas.
 * Cette technique est donc écrite d'avance, stick au repos depuis 0,5 s, et le stick y revient au lieu de sa base : au moment du coup, rien à écrire.
 * Pas d'armement quand une gâchette est tenue (ses règles passent avant), quand une direction est écartée (gestes tenus, comme le tir vers le bas),
 * ni quand une autre règle occupe le stick droit (il n'est armé que depuis sa base).
 */
internal const val ARMEMENT_MS = 500L

/** Technique commune aux 8 coups rapides, ou null si elles diffèrent ou manquent (fonction pure, testée). */
internal fun techniqueUnique(coupsDir: List<String?>, coup: String?): String? {
    if (coupsDir.all { it == null }) return coup
    if (coupsDir.any { it == null }) return null
    return coupsDir.distinct().singleOrNull()
}

internal fun MainActivity.armementActif(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("armement", true)
internal fun MainActivity.armementSurContexteActif(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("armementContexte", true)

/** Même objectif (précis, équilibré, vif) pour deux réglages du stick droit. */
internal fun MainActivity.memeObjectif(a: String, b: String): Boolean {
    val ra = regleStickDe(a, 1) ?: return false; val rb = regleStickDe(b, 1) ?: return false
    return ra.action == rb.action
}

/** 3.509 : réglage armé à écrire à la place d'une règle du stick gauche (poussé, relâché) pour le stick droit au repos, sinon null. */
internal fun MainActivity.armementSur(regle: String): String? {
    // 3.513 : avec la courbe mixte, la règle du stick gauche reste (elle prend le bord du coup) au lieu d'être remplacée
    if (courbeMixteActive()) return null
    if (!armementSurContexteActif() || stickAmplitude[1] >= 0.2f || coupActif[1] || anticipe[1]) return null
    val r = regleArmement() ?: return null
    return if (r != regle && memeObjectif(regle, r)) r else null
}

internal fun MainActivity.regleArmement(): String? {
    if (!anticipationActive() || !armementActif() || gachetteTenue[1]) return null
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    // 3.506 : L2 tenue : le coup rapide avec L2 est armé s'il a le même objectif que la règle « L2 tenue » du stick droit (la sensibilité au repos ne change pas de famille)
    if (gachetteTenue[0]) {
        val c = p.getString("sCoupL2_${pr}_1", null) ?: return null
        if (!courbeMixteActive() && (0..7).any { directionEvitee(it, "L2") }) return null   // 3.536 : avec la courbe mixte, une direction retirée ne coupe plus l'armement
        val t = p.getString("sTient_${pr}_0_1", null)
        if (t != null && t != c && regleStickDe(t, 1)?.action != regleStickDe(c, 1)?.action) return null
        return c
    }
    val unique = techniqueUnique((0..7).map { p.getString("sCoupDir_${pr}_${it}_1", null) }, p.getString("sCoup_${pr}_1", null))
    if (unique != null) return if (!courbeMixteActive() && (0..7).any { directionEvitee(it, "libre") }) null else unique   // 3.536
    // 3.506 : armement par habitude : une direction jouée au moins 7 fois sur 10 dans ce contexte (20 coups ou plus)
    val ctx = contexteDirection(false, false, stickAmplitude[0] >= COURSE_SEUIL)
    val nombres = (0..7).map { nombreCoupsDirection(it, ctx) }
    val d = directionDominante(nombres)
    if (d == null) {
        if (modePrudent()) return null
        // 3.518 : technique dominante (plusieurs directions, même technique : familles de gestes de FC 24)
        val regles = (0..7).map { p.getString("sCoupDir_${pr}_${it}_1", null) ?: p.getString("sCoup_${pr}_1", null) }
        val t = techniqueDominante(regles, nombres) ?: return null
        return if (!courbeMixteActive() && (0..7).any { regles[it] == t && directionEvitee(it, ctx) }) null else t   // 3.536
    }
    if (directionEvitee(d, ctx)) return null
    return p.getString("sCoupDir_${pr}_${d}_1", null) ?: p.getString("sCoup_${pr}_1", null)
}

/** Direction jouée au moins 70 % du temps, sur 20 coups ou plus ; sinon null (fonction pure, testée). */
internal fun directionDominante(n: List<Int>): Int? {
    val total = n.sum(); if (total < 20) return null
    val i = n.indices.maxByOrNull { n[it] } ?: return null
    return if (n[i] * 10 >= total * 7) i else null
}

/** 3.506 : départ assez vif pour passer le seuil dans la moitié du délai, annoncé dès 25 % (fonction pure, testée). */
internal fun departParVitesse(a: Float, vitesseParMs: Float, seuil: Float, delaiMs: Long, facteur: Float = 2f): Boolean = a >= 0.25f && vitesseParMs * delaiMs >= facteur * seuil

/** 3.506 : geste anticipé qui est allé presque au seuil (à 15 points près, au moins 60 %) et revenu dans la durée du geste (fonction pure, testée). */
internal fun gestePresqueArrive(pic: Float, seuil: Float, dureeMs: Long, gesteMs: Long): Boolean = pic >= 0.6f && pic < seuil && pic >= seuil - 0.15f && dureeMs < gesteMs

/** 3.506 : avance du coup anticipé sur le pic du geste, par pack (somme et nombre, pour le bilan). */
internal fun MainActivity.noterGain(ms: Long) {
    if (ms <= 0L || ms > 1000L) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = jeuAnticipation()
    p.edit().putLong("antGainSom_$k", p.getLong("antGainSom_$k", 0L) + ms).putInt("antGainNb_$k", p.getInt("antGainNb_$k", 0) + 1).apply()
}

/*
 * 3.506 : gâchette écrasée anticipée apprise par pack : historique des 10 derniers appuis (« 1 » écrasée pour de vrai, « 0 » anticipation annulée).
 * Plus d'anticipation à partir de 5 annulations sur 10 ; elle revient quand les vrais appuis écrasés reprennent le dessus (la gâchette écrasée marche toujours).
 */
internal const val VITE_FENETRE = 10
internal fun ajouterVite(h: String, ok: Boolean): String = (h + if (ok) "1" else "0").takeLast(VITE_FENETRE)
internal fun viteTropAnnulee(h: String): Boolean = h.length >= VITE_FENETRE && h.count { it == '0' } * 2 >= VITE_FENETRE

internal fun MainActivity.viteEvitee(s: Int): Boolean =
    reglageAutoActif() && viteTropAnnulee(getSharedPreferences("etat", Context.MODE_PRIVATE).getString("antVite_${jeuAnticipation()}_$s", "") ?: "")

internal fun MainActivity.noterVite(s: Int, ok: Boolean) {
    if (!reglageAutoActif()) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = "antVite_${jeuAnticipation()}_$s"
    val avant = p.getString(k, "") ?: ""; val apres = ajouterVite(avant, ok)
    p.edit().putString(k, apres).apply()
    val nom = if (s == 0) "L2" else "R2"
    if (viteTropAnnulee(apres) && !viteTropAnnulee(avant)) noterJournal("Réglage auto", "$nom écrasée anticipée : ${apres.count { it == '0' }} annulées sur $VITE_FENETRE", "plus anticipée", false)
    if (!viteTropAnnulee(apres) && viteTropAnnulee(avant)) noterJournal("Réglage auto", "$nom écrasée pour de vrai plus souvent", "de nouveau anticipée", false)
}

/*
 * 3.507 : réglages appris par pack (départ vif, direction habituelle, mi-course anticipée) : 10 derniers essais, « 1 » bon, « 0 » raté.
 * Coupé à partir de 5 ratés sur 10, rouvert quand les essais redeviennent bons (ils sont jugés même quand le réglage ne sert pas, sauf la mi-course).
 */
internal fun MainActivity.reglageAppris(nom: String, fenetre: Int = VITE_FENETRE): Boolean =
    !reglageAutoActif() || !tropRate(getSharedPreferences("etat", Context.MODE_PRIVATE).getString("${nom}_${jeuAnticipation()}", "") ?: "", fenetre)

/** Au moins la moitié de ratés sur les [n] derniers essais (fonction pure, testée). */
internal fun tropRate(h: String, n: Int): Boolean { val d = h.takeLast(n); return d.length >= n && d.count { it == '0' } * 2 >= n }
private val FENETRES_APPRIS = mapOf("antVif" to 6)

private val NOMS_APPRIS = mapOf("antVif" to "départ vif", "antHab" to "direction habituelle", "antPre" to "pré-départ", "antMi_0" to "L2 à mi-course anticipée", "antMi_1" to "R2 à mi-course anticipée")

internal fun MainActivity.noterAppris(nom: String, ok: Boolean) {
    if (!reglageAutoActif()) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = "${nom}_${jeuAnticipation()}"
    val avant = p.getString(k, "") ?: ""; val apres = ajouterVite(avant, ok)
    p.edit().putString(k, apres).apply()
    val n = NOMS_APPRIS[nom] ?: nom
    val f = FENETRES_APPRIS[nom] ?: VITE_FENETRE
    if (tropRate(apres, f) && !tropRate(avant, f)) noterJournal("Réglage auto", "$n : ${apres.takeLast(f).count { it == '0' }} ratés sur $f", "coupé pour ce pack", false)
    if (!tropRate(apres, f) && tropRate(avant, f)) noterJournal("Réglage auto", "$n : de nouveau juste", "remis pour ce pack", false)
}

/*
 * 3.507 : rythme : trois coups rapides de suite avec la même règle, à intervalles réguliers (écarts à 30 % près, entre 0,6 et 8 s) :
 * la règle est écrite 0,3 s avant le coup attendu, si le stick droit est au repos ; sans coup dans les 0,6 s qui suivent, le stick reprend son réglage.
 */
private val coupsRythme = ArrayDeque<Pair<Long, String?>>()
private var jetonRythme = 0

/** Écart moyen si les 3 derniers écarts sont réguliers, sinon null (fonction pure, testée). */
internal fun rythmeRegulier(ecarts: List<Long>): Long? {
    if (ecarts.size < 3) return null
    val e = ecarts.takeLast(3); val mn = e.minOrNull() ?: return null; val mx = e.maxOrNull() ?: return null
    if (mn <= 0L || mx * 10 > mn * 13) return null
    val moy = e.sum() / 3
    return if (moy in 600L..8000L) moy else null
}

internal fun MainActivity.noterRythme(regle: String?) {
    val t = System.currentTimeMillis()
    coupsRythme.addLast(t to regle)
    while (coupsRythme.size > 4) coupsRythme.removeFirst()
    if (!anticipationActive() || regle == null || coupsRythme.size < 4 || coupsRythme.any { it.second != regle }) return
    val l = coupsRythme.toList()
    val moy = rythmeRegulier((1 until l.size).map { l[it].first - l[it - 1].first }) ?: return
    val jeton = ++jetonRythme
    main.postDelayed({
        if (jeton != jetonRythme || stickAmplitude[1] >= 0.2f || coupActif[1] || anticipe[1]) return@postDelayed
        val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
        if (p.getString("valeurStick_${scufProfile}_1", null) == regle) return@postDelayed
        passeDroit = true; preparerLienRapide()
        demanderStick(1, regle, "rythme : coup suivant prêt")
        main.postDelayed({
            if (jeton != jetonRythme || coupActif[1] || stickAmplitude[1] >= 0.2f) return@postDelayed
            if (getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurStick_${scufProfile}_1", null) == regle && (coupsRythme.lastOrNull()?.first ?: 0L) == l.last().first)
                retourStick(1)?.let { demanderStick(1, it, "rythme : coup attendu pas venu") }
        }, 900L)
    }, (moy - 300L).coerceAtLeast(100L))
}

/* 3.514 : rotations : « 1 » finie en demi-tour, « 0 » en quart de tour, 10 dernières par sens et par pack. */
internal fun demiTourFrequent(h: String): Boolean = h.length >= VITE_FENETRE && h.count { it == '1' } >= 8
internal fun MainActivity.demiTourHabituel(sens: Int): Boolean =
    reglageAutoActif() && !modePrudent() && demiTourFrequent(getSharedPreferences("etat", Context.MODE_PRIVATE).getString("antRot_${jeuAnticipation()}_$sens", "") ?: "")
internal fun MainActivity.noterRotation(k: Int) {
    if (!reglageAutoActif()) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val key = "antRot_${jeuAnticipation()}_${k % 2}"
    p.edit().putString(key, ajouterVite(p.getString(key, "") ?: "", k >= 2)).apply()
}

/* 3.514 : bilan par geste : coup simple, double coup, rotation ; A armé d'avance, T anticipé à temps, R écrit après le geste. */
internal fun MainActivity.noterGeste(type: String, res: String) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = "antGeste_${jeuAnticipation()}_${type}_$res"
    p.edit().putLong(k, p.getLong(k, 0L) + 1L).apply()
    if (type == "coup") { noterRetardCoup(res); noterCoupArme(res) }   // 3.518, 3.525
}
internal fun gestesTexte(p: android.content.SharedPreferences, k: String): String {
    val l = listOf("coup" to "coup simple", "double" to "double coup", "rotation" to "rotation").mapNotNull { (t, nom) ->
        val a = p.getLong("antGeste_${k}_${t}_A", 0L); val tt = p.getLong("antGeste_${k}_${t}_T", 0L); val r = p.getLong("antGeste_${k}_${t}_R", 0L)
        if (a + tt + r == 0L) null else "$nom : $a armés, $tt anticipés, $r écrits après"
    }
    return if (l.isEmpty()) "" else "\nPar geste : " + l.joinToString(" · ")
}

/*
 * 3.506 : lien Bluetooth rapide gardé pendant le jeu : à partir de 3 coups rapides en 30 s, la priorité haute reste demandée
 * (au lieu de revenir à l'équilibre 2 s après chaque coup) ; elle revient à l'équilibre 30 s après le dernier coup.
 */
private val coupsRecents = ArrayDeque<Long>()
internal fun MainActivity.noterCoupPourLien() {
    val t = System.currentTimeMillis()
    coupsRecents.addLast(t)
    while (coupsRecents.isNotEmpty() && t - coupsRecents.first() > 30000L) coupsRecents.removeFirst()
    if (coupsRecents.size >= 3 && scuf.ready && anticipationActive()) scuf.garderLienRapide(30000L)
}

/** Le stick droit porte déjà la technique armée. */
internal fun MainActivity.estArme(): Boolean {
    val r = regleArmement() ?: return false
    val v = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurStick_${scufProfile}_1", null)
    // 3.513 : une règle du stick gauche qui porte le bord du coup armé compte comme armée (le pic du coup a déjà sa sensibilité)
    return v == r || (bordActuel == r && courbeMixteActive())
}

private var jetonArmement = 0
private var dernierArme: String? = null

/** Stick droit revenu au repos : s'il est sur sa base, il est armé 0,5 s plus tard (s'il est resté au repos). */
internal fun MainActivity.planifierArmement() {
    val jeton = ++jetonArmement
    main.postDelayed({
        if (jeton != jetonArmement || gardeTir() || stickAmplitude[1] >= 0.2f || coupActif[1] || anticipe[1]) return@postDelayed
        val r = regleArmement() ?: return@postDelayed
        val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
        val v = p.getString("valeurStick_${pr}_1", null)
        // 3.506 : avec L2 tenue, la base est la règle « L2 tenue » ; un armement précédent peut être remplacé
        val base = if (gachetteTenue[0]) p.getString("sTient_${pr}_0_1", null) ?: p.getString("sRetour_${pr}_1", null) else p.getString("sRetour_${pr}_1", null)
        // 3.509 : aussi par-dessus une règle du stick gauche (poussé, relâché, gâchette lâchée) de même objectif
        val contexte = listOfNotNull(p.getString("sPousse_${pr}_1", null), p.getString("sRepos_${pr}_1", null), p.getString("sRelache_${pr}_0_1", null), p.getString("sRelache_${pr}_1_1", null))
        val surContexte = v != null && armementSurContexteActif() && !courbeMixteActive() && v in contexte && memeObjectif(v, r)
        if (v == r || (v != null && v != base && v != dernierArme && !surContexte)) return@postDelayed
        dernierArme = r
        passeDroit = true
        demanderStick(1, r, "armement${if (gachetteTenue[0]) " avec L2" else ""} : coup rapide prêt")
    }, ARMEMENT_MS)
}

/** 3.501 : habitude « en déplacement » (stick gauche poussé, sans gâchette) : écrite d'avance si aucune règle du stick gauche n'occupe déjà le stick droit. */
internal fun MainActivity.predireDeplacement() {
    if (!anticipationActive() || gachetteTenue[0] || gachetteTenue[1]) return
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    if (prefs.contains("sPousse_${pr}_1") || !aUnCoupRapide(prefs, pr, 1)) return
    val regle = habitudeNette(lireComptes(prefs.getString("habit_${jeuAnticipation()}_G", null))) ?: return
    preparerLienRapide()
    demanderStick(1, regle, "coup prévu (habitude : en déplacement)")
}
