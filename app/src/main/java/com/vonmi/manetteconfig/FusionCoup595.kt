package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.595 : le coup anticipé est réuni à l'IA. Avant, deux systèmes jugeaient le même geste chacun de leur côté : la vitesse du stick annonçait un coup rapide,
 * l'IA réunie reconnaissait un tir. Maintenant, un départ vif n'est annoncé que si l'IA le confirme, à partir de 32 ms de geste (deux amplitudes, direction,
 * L2, stick gauche, geste d'avant) ; et un tir reconnu par l'IA annule tout de suite un coup annoncé.
 * Mesuré sur 1 244 gestes enregistrés, chaque session laissée de côté à son tour : annonces justes 51 % → 73 % (mieux dans les 10 sessions),
 * tirs pris pour des coups 394 → 99. En échange, 393 coups annoncés au lieu de 516 : les autres sont écrits après le geste, ou déjà armés.
 */
internal const val COUP_IA_MS = 32
internal const val COUP_IA_SEUIL = 0.5f
internal const val COUP_IA_MIN = 40
internal const val COUP_IA_GAIN_PCT = 10
internal val POIDS_COUP_IA = floatArrayOf(-0.26154f, 2.89197f, -0.48980f, 1.09917f, 1.30451f, 0.93697f, -3.96572f, 0.91264f, 0.72774f, -0.86549f, -2.34446f)

/** Les 11 traits à 32 ms (fonction pure, testée) : 2 amplitudes, puis direction, L2, stick gauche, temps depuis le geste précédent, tir précédent, constante. */
internal fun traits32(x17: FloatArray): FloatArray = x17.copyOfRange(0, 2) + x17.copyOfRange(8, 17)

/** Bilan d'un pack : départs vifs vus, dont vrais coups ; annonces que l'IA fait ou ferait, dont vrais coups. */
internal class BilanCoupIA(var vus: Int = 0, var vusJustes: Int = 0, var ia: Int = 0, var iaJustes: Int = 0) {
    fun noter(coup: Boolean, annonce: Boolean) {
        vus++; if (coup) vusJustes++
        if (annonce) { ia++; if (coup) iaJustes++ }
        if (vus >= 400) { vus /= 2; vusJustes /= 2; ia /= 2; iaJustes /= 2 }   // les gestes récents comptent plus
    }
    /** L'IA fait nettement mieux que la vitesse seule (au moins 10 points, sur au moins 40 annonces). */
    fun meilleure(): Boolean = ia >= COUP_IA_MIN && iaJustes * 100 / ia >= vusJustes * 100 / vus.coerceAtLeast(1) + COUP_IA_GAIN_PCT
    fun texte() = "$vus,$vusJustes,$ia,$iaJustes"
}
internal fun lireBilanCoupIA(s: String?): BilanCoupIA = s?.split(",")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 4 }?.let { BilanCoupIA(it[0], it[1], it[2], it[3]) } ?: BilanCoupIA()

internal object CoupIA {
    var pack: String? = null; var poids = POIDS_COUP_IA; var bilan = BilanCoupIA(); var aSauver = 0
    var traits: FloatArray? = null; var proba = -1f
    var candidat = false                 // ce geste a été un départ vif
    var refuses = 0; var coupesParTir = 0
}

internal fun MainActivity.fusionCoupActive(): Boolean = cerveauActif() && getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("coupParIA", true)

private fun MainActivity.chargerCoupIA() {
    val k = jeuAnticipation(); if (CoupIA.pack == k) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    CoupIA.pack = k; CoupIA.aSauver = 0
    CoupIA.poids = p.getString("coupIAPoids_$k", null)?.split(",")?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == POIDS_COUP_IA.size }?.toFloatArray() ?: POIDS_COUP_IA.copyOf()
    CoupIA.bilan = lireBilanCoupIA(p.getString("coupIABilan_$k", null))
}

/** Dans 2K26 l'IA décide tout de suite (apprise sur vos parties) ; ailleurs, une fois qu'elle a fait mieux que la vitesse seule. */
internal fun MainActivity.coupIADecide(): Boolean { chargerCoupIA(); return fusionCoupActive() && (jeuAnticipation() == PACK_TIR_TOT || CoupIA.bilan.meilleure()) }

internal fun MainActivity.coupIADebut() { chargerCoupIA(); CoupIA.traits = null; CoupIA.proba = -1f; CoupIA.candidat = false }

/** À chaque mesure du geste : dès 32 ms, la probabilité d'un coup rapide. */
internal fun MainActivity.coupIAObserver(now: Long) {
    val t = TirTot
    if (CoupIA.traits != null || t.n == 0 || now - t.t[0] < COUP_IA_MS || !fusionCoupActive()) return
    val x = traits32(traitsTirTot2(t.t, t.rx, t.ry, t.lx, t.ly, t.l2, t.n, t.finPrec, t.tirPrec, COUP_IA_MS))
    CoupIA.traits = x; CoupIA.proba = probaTirTot(x, CoupIA.poids)
}

/** Départ vif : vrai = l'annonce attend (moins de 32 ms) ou est refusée par l'IA. Un geste que l'IA ne suit pas garde la règle d'avant. */
internal fun MainActivity.coupIARetient(): Boolean {
    if (!TirTot.enGeste || !fusionCoupActive()) return false
    val premier = !CoupIA.candidat; CoupIA.candidat = true
    if (!coupIADecide()) return false
    if (CoupIA.proba < 0f) return true
    val refuse = CoupIA.proba <= COUP_IA_SEUIL || TirTot.decide
    if (refuse && premier) CoupIA.refuses++
    return refuse
}

/** Fin du geste : l'IA apprend, et le bilan du pack est tenu à jour. */
internal fun MainActivity.coupIAFin(coup: Boolean) {
    val x = CoupIA.traits ?: return
    if (CoupIA.candidat) CoupIA.bilan.noter(coup, CoupIA.proba > COUP_IA_SEUIL)
    CoupIA.poids = apprendreTirTot(CoupIA.poids, x, coup)
    CoupIA.traits = null; CoupIA.candidat = false
    if (++CoupIA.aSauver < 10) return
    CoupIA.aSauver = 0
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString("coupIAPoids_${CoupIA.pack}", CoupIA.poids.joinToString(",")).putString("coupIABilan_${CoupIA.pack}", CoupIA.bilan.texte()).apply()
}

internal fun MainActivity.texteCoupIA(): String {
    if (!fusionCoupActive()) return "Coup rapide décidé par l'IA : coupé (vitesse du stick seule)"
    val decide = coupIADecide(); val b = CoupIA.bilan
    return "Coup rapide décidé par l'IA : ${if (decide) "actif dans ce pack" else "en observation dans ce pack (il lui faut $COUP_IA_MIN annonces et $COUP_IA_GAIN_PCT points de mieux que la vitesse seule)"}" +
        (if (b.vus > 0) " · départs vifs : ${b.vus}, vrais coups ${b.vusJustes * 100 / b.vus} %" else " · aucun départ vif jugé") +
        (if (b.ia > 0) " · annonces de l'IA : ${b.ia}, justes ${b.iaJustes * 100 / b.ia} %" else "") + " · cette session : ${CoupIA.refuses} refusés, ${CoupIA.coupesParTir} coups annoncés arrêtés par un tir reconnu"
}
