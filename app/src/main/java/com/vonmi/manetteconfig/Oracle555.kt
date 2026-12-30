package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.555 : niveau 17, l'Oracle.
 * Le profil joué porte la règle de repos, le miroir « à fond » la règle de tir la plus fréquente. Le dernier profil libre est confié à l'Oracle :
 * il prépare d'avance la règle de tir la plus probable parmi les autres, d'après vos derniers tirs (les plus récents comptent le plus).
 * Au tir, la manette bascule dessus au lieu d'écrire, puis revient au relâchement. Quand la prévision change, l'Oracle réécrit seulement
 * le stick droit de son profil, manette au repos. Le contenu d'origine du profil est gardé et remis, comme pour les autres miroirs.
 *
 * Correction des sticks en temps réel : vos enregistrements montrent que le pouce glisse dans une autre direction pendant environ 1 tir
 * maintenu sur 10 (31 sur 318 plus de 0,12 s), ce qui faisait changer la règle en plein tir. La direction du tir reste maintenant celle
 * du départ tant que le stick droit est à fond. Hors du tir, une direction ne change qu'à 10° au-delà de la diagonale (moins d'allers-retours).
 */
internal object Oracle {
    val historique = ArrayList<String>()
    var jeuCharge: String? = null
    var tirs = 0; var parFond = 0; var parOracle = 0; var prevus = 0; var justes = 0; var reciblages = 0
    var derniereCible = 0L
}
internal var oracleImpossiblePour: String? = null
internal const val ORACLE_HISTORIQUE = 40
internal const val ORACLE_DECROISSANCE = 0.9f
internal const val ORACLE_SCORE_MIN = 1.5f

internal fun MainActivity.oracleAutorise(): Boolean = miroirFondAutorise() && getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("oracle", true)

/** Score de chaque règle candidate : chaque tir compte 1, multiplié par 0,9 à chaque tir candidat plus récent (fonction pure, testée).
 *  3.557 : seuls les tirs que l'Oracle peut préparer comptent ; les autres (Suspension, Fadeaway) n'effacent plus leur poids. */
internal fun scoresOracle(hist: List<String>, candidats: Set<String>): Map<String, Float> {
    val s = HashMap<String, Float>(); var w = 1f
    for (r in hist.asReversed()) { if (r in candidats) { s[r] = (s[r] ?: 0f) + w; w *= ORACLE_DECROISSANCE } }
    return s
}

/** Règle que l'Oracle prépare : la mieux notée (au moins 1,5) ; celle déjà préparée est gardée tant qu'elle vaut au moins 70 % de la meilleure. */
internal fun choisirOracle(hist: List<String>, candidats: Set<String>, actuelle: String?): String? {
    val s = scoresOracle(hist, candidats)
    val meilleure = s.maxByOrNull { it.value } ?: return null
    if (meilleure.value < ORACLE_SCORE_MIN) return null
    if (actuelle != null && actuelle in candidats && (s[actuelle] ?: 0f) >= meilleure.value * 0.7f) return actuelle
    return meilleure.key
}

private fun MainActivity.chargerHistoriqueOracle() {
    val jeu = jeuAnticipation(); if (Oracle.jeuCharge == jeu) return
    Oracle.historique.clear()
    (getSharedPreferences("etat", Context.MODE_PRIVATE).getString("oracleHist_$jeu", "") ?: "").split(";").filter { it.isNotEmpty() }.forEach { Oracle.historique.add(it) }
    Oracle.jeuCharge = jeu
}

/** Règles que l'Oracle peut préparer : celles du tir dans ce profil, sans celle que porte déjà le miroir « à fond ». */
internal fun MainActivity.candidatsOracle(src: Int): Set<String> = MiroirFond.coup?.substringBefore("|").let { f -> reglesFondPossibles(src).filterNot { memeCourbeTir(it, f) }.toSet() }   // 3.610 : une autre courbe, pas seulement un autre tir

/** À chaque tir maintenu : règle voulue et chemin pris (miroir « à fond », Oracle ou autre). */
internal fun MainActivity.noterTirOracle(regle: String?, via: String) {
    if (regle == null) return
    chargerHistoriqueOracle()
    Oracle.tirs++
    when (via) { "fond" -> Oracle.parFond++; "oracle" -> Oracle.parOracle++ }
    val preparee = MiroirOracle.coup?.substringBefore("|")
    if (via != "fond" && MiroirOracle.pret && preparee != null && regle in candidatsOracle(scufProfile)) { Oracle.prevus++; if (memeCourbeTir(regle, preparee)) Oracle.justes++ }
    Oracle.historique.add(regle); while (Oracle.historique.size > ORACLE_HISTORIQUE) Oracle.historique.removeAt(0)
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString("oracleHist_${jeuAnticipation()}", Oracle.historique.joinToString(";")).apply()
    if (MiroirOracle.slot == null) main.postDelayed({ construireMiroirOracle() }, 2500L)
}

internal fun MainActivity.miroirPourOracle(): Boolean = oracleAutorise() && miroirPourFondDe(MiroirOracle)

internal fun MainActivity.construireMiroirOracle() {
    if (EnLigne.actif || SansAide.actif) return   // 13.5, 27.3
    if (cacheGachettesJeu()) return   // 3.587 : les deux profils libres portent L2 et R2
    if (cacheSprint()) { construireSprint(); return }   // 18.4
    val m = MiroirOracle
    if (IaFigee.active || !oracleAutorise() || m.slot != null || !scuf.ready || bancActif || prechauffeEnCours) return
    if (Miroir.slot != null) { m.etat = "en attente : remise d'un ancien miroir"; return }
    if (MiroirFond.slot == null || !MiroirFond.pret) { m.etat = "en attente du miroir « à fond »"; return }
    val src = scufProfile
    if (scufActive != src || oracleImpossiblePour == "$src:${jeuAnticipation()}") return
    if (MiroirOracle.construction || MiroirFond.construction || Miroir.construction) { main.postDelayed({ construireMiroirOracle() }, 5000L); return }
    chargerHistoriqueOracle()
    val candidats = candidatsOracle(src)
    if (candidats.isEmpty()) { m.etat = "rien à préparer : le profil joué et le miroir « à fond » portent déjà toutes les règles de tir de ce pack"; return }
    val regle = choisirOracle(Oracle.historique, candidats, null) ?: cacheParDefaut(candidats)   // 3.573
        ?: run { m.etat = "en attente : il faut au moins 2 tirs récents vers une direction que le miroir « à fond » ne porte pas"; return }
    construireFondPour(m, src, regle) { construireMiroirOracle() }
}

/** Manette au repos : si la prévision a changé, seul le stick droit du profil de l'Oracle est réécrit. Vrai si quelque chose est parti. */
internal fun MainActivity.reciblerOracle(src: Int): Boolean {
    val m = MiroirOracle; val slot = m.slot ?: return false
    if (!oracleAutorise()) return false
    chargerHistoriqueOracle()
    val actuelle = m.coup?.substringBefore("|")
    val voulue = choisirOracle(Oracle.historique, candidatsOracle(src), actuelle) ?: return false
    val now = System.currentTimeMillis()
    if (memeCourbeTir(voulue, actuelle) || now - Oracle.derniereCible < 15_000L) return false
    val sig = signatureFond(src, voulue) ?: return false
    val l = tramesListe(cleTrames(true, 1, voulue + suffixeBord(voulue), src)) ?: run { planifierPrechauffe(3000L); return false }
    val nouveaux = HashMap<Int, ByteArray>()
    for (t in l) { val code = t.cle.substringBefore(":").toIntOrNull() ?: continue; if (code in STICK_CODES) nouveaux[code] = t.attendu }
    val aEcrire = LinkedHashMap<String, ByteArray>()   // 3.581
    for (code in STICK_CODES) {
        val k = "$code:1"
        val d = nouveaux[code] ?: donneesBloc(code, src, 1) ?: continue
        if (d.contentEquals(m.copie[k])) continue
        m.copie[k] = d
        aEcrire[k] = d
    }
    majCache(m, slot, aEcrire)
    m.coup = sig; m.reglesSticks[1] = voulue
    Oracle.reciblages++; Oracle.derniereCible = now
    m.etat = "prêt : profil ${slot + 1} (copie du profil ${src + 1}, prépare ${nomCourt(voulue)})"
    noterJournal("Oracle", "prévision changée", "le profil ${slot + 1} prépare maintenant ${nomCourt(voulue)}", true)
    return true
}

internal fun MainActivity.texteOracle(): String {
    val o = Oracle
    val juste = if (o.prevus > 0) " · prévisions justes : ${o.justes} sur ${o.prevus} tirs hors miroir « à fond » (${o.justes * 100 / o.prevus} %)" else ""
    return "Oracle : ${if (!oracleAutorise()) "coupé" else MiroirOracle.etat} · ${o.tirs} tirs maintenus : ${o.parFond} par le miroir « à fond », ${o.parOracle} par l'Oracle, ${o.tirs - o.parFond - o.parOracle} écrits ou déjà en place$juste · ${o.reciblages} prévisions changées"
}

/* ---------------- 3.557 : tir maintenu prioritaire ---------------- */
/*
 * Pendant un tir maintenu, la règle « deux sticks poussés » du stick droit attendait pas : en tirant en vous déplaçant, la courbe Fadeaway
 * était écrite environ 0,3 s après le départ d'une Suspension (17 fois sur une session). Elle attend maintenant la fin du tir.
 */
internal object TirPrioritaire { var reportes = 0; var deuxApresTir = false }
internal fun MainActivity.tirPrioritaireActif(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("tirPrioritaire", true)

/** 3.558 : seulement quand la règle « à fond » du stick droit est un tir (NBA : tir_…) ; dans FC 24, « deux sticks » est un geste (roulette crochet) qui se fait stick droit tenu. */
internal fun regleEstUnTir(regle: String?): Boolean = regle?.substringAfter(":")?.startsWith("tir_") == true
internal fun MainActivity.fondEstUnTir(): Boolean = regleEstUnTir(directionPendantFond(1) ?: regleFondTir(getSharedPreferences("etat", Context.MODE_PRIVATE), scufProfile, 1))

internal fun MainActivity.texteTirPrioritaire(): String =
    "Tir maintenu prioritaire : ${if (!tirPrioritaireActif()) "coupé" else "actif"} · ${TirPrioritaire.reportes} règles « deux sticks poussés » reportées à la fin du tir"

/* ---------------- Correction des sticks en temps réel ---------------- */
internal object CorrectionSticks { var verrous = 0; var hysteresis = 0; var tirVerrouille = false; val dernierBrut = intArrayOf(-1, -1) }
internal const val MARGE_DIRECTION_DEG = 10f

internal fun MainActivity.correctionSticksActive(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("correctionSticks", true)

/** Secteur avec marge (fonction pure, testée) : on ne quitte la direction courante qu'à plus de 45° + marge de son centre. 0 haut, 1 bas, 2 gauche, 3 droite. */
internal fun secteurAvecMarge(x: Float, y: Float, courant: Int, margeDeg: Float = MARGE_DIRECTION_DEG): Int {
    val s = secteurStick(x, y)
    if (courant !in 0..3 || s == courant) return s
    val centre = when (courant) { 0 -> 90.0; 1 -> -90.0; 2 -> 180.0; else -> 0.0 }
    var d = kotlin.math.abs(Math.toDegrees(kotlin.math.atan2(y.toDouble(), x.toDouble())) - centre) % 360.0
    if (d > 180.0) d = 360.0 - d
    return if (d > 45.0 + margeDeg) s else courant
}

/** Direction retenue pour ce stick ; null = rien à changer (direction du tir tenue). */
internal fun MainActivity.corrigerSecteur(st: Int, brut: Int, x: Float, y: Float): Int? {
    if (st == 1 && !stickAFond[1]) CorrectionSticks.tirVerrouille = false
    if (!correctionSticksActive() || brut < 0) { CorrectionSticks.dernierBrut[st] = brut; return brut }
    val courant = secteurCourant[st]
    if (st == 1 && stickAFond[1] && courant in 0..3) {
        if (brut != courant && !CorrectionSticks.tirVerrouille) {
            CorrectionSticks.tirVerrouille = true; CorrectionSticks.verrous++
            noterJournal("Correction", "direction du tir tenue", "le pouce est passé ${DIRECTIONS[brut]} pendant le tir : la règle reste celle du départ (${DIRECTIONS[courant]})", false)
        }
        CorrectionSticks.dernierBrut[st] = brut
        return null
    }
    val d = secteurAvecMarge(x, y, courant)
    if (d != brut && CorrectionSticks.dernierBrut[st] != brut) CorrectionSticks.hysteresis++
    CorrectionSticks.dernierBrut[st] = brut
    return d
}

internal fun MainActivity.texteCorrection(): String =
    "Correction des sticks : ${if (!correctionSticksActive()) "coupée" else "active"} · ${CorrectionSticks.verrous} tirs dont la direction a été tenue · ${CorrectionSticks.hysteresis} changements de direction évités près des diagonales"
