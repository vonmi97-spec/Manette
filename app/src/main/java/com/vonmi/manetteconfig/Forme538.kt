package com.vonmi.manetteconfig

/*
 * 3.538 : indice de forme (niveau 4, étape 1 : mesure seulement). Pour chaque tranche de 15 minutes, au stick droit :
 *  - agitation : mouvement moyen du pouce par mesure dans la zone de visée (15 à 70 %) ; plus il monte, moins le pouce est posé ;
 *  - montée : temps moyen pour passer de 20 % à 95 % (pousser à fond), quand ça prend moins de 0,5 s ;
 *  - corrections : petits retours en arrière dans la zone de visée, par minute de visée.
 * Chaque tranche est comparée à la première tranche assez remplie de la session.
 */
internal class Forme(var nVisee: Long = 0, var mouvVisee: Double = 0.0, var nMontees: Int = 0, var msMontees: Long = 0, var corrections: Int = 0)
private var forme = Forme()
private var formeRef: Forme? = null
private var montee0 = 0L
private var dernierSens = 0
private var avantA = 0f

internal fun noterForme(a: Float, maintenant: Long) {
    val d = a - avantA; avantA = a
    if (a in 0.15f..0.70f) {
        forme.nVisee++; forme.mouvVisee += kotlin.math.abs(d)
        if (kotlin.math.abs(d) > 0.02f) { val sens = if (d > 0) 1 else -1; if (dernierSens != 0 && sens != dernierSens) forme.corrections++; dernierSens = sens }
    } else dernierSens = 0
    if (a < 0.2f) montee0 = 0L
    else if (montee0 == 0L && a < 0.5f && d > 0) montee0 = maintenant
    if (a >= 0.95f && montee0 != 0L) { val ms = maintenant - montee0; if (ms in 1..500) { forme.nMontees++; forme.msMontees += ms }; montee0 = 0L }
}

private const val VISEE_MIN = 3000L   // environ 50 s de visée

/** Indicateurs d'une tranche (fonction pure, testée) : agitation ×1000, montée en ms, corrections par minute de visée. */
internal fun indicateursForme(f: Forme): Triple<Int?, Int?, Int?> {
    val ag = if (f.nVisee >= VISEE_MIN) (f.mouvVisee * 1000 / f.nVisee).toInt() else null
    val mo = if (f.nMontees >= 5) (f.msMontees / f.nMontees).toInt() else null
    val co = if (f.nVisee >= VISEE_MIN) (f.corrections * 3600L / f.nVisee).toInt() else null   // 60 mesures/s
    return Triple(ag, mo, co)
}

private fun ecart(v: Int?, r: Int?): String = if (v == null || r == null || r == 0 || v == r) "" else " (${if (v > r) "+" else ""}${(v - r) * 100 / r} %)"

/** Texte de forme d'une tranche, comparé à la référence (fonction pure, testée). */
internal fun texteForme(f: Forme, ref: Forme?): String {
    val (ag, mo, co) = indicateursForme(f); val r = ref?.let { indicateursForme(it) }
    if (ag == null && mo == null) return " · forme : pas assez de visée"
    return " · forme : " + listOfNotNull(ag?.let { "agitation $it${ecart(it, r?.first)}" }, mo?.let { "montée $it ms${ecart(it, r?.second)}" }, co?.let { "corrections $it/min${ecart(it, r?.third)}" }).joinToString(", ") +
        if (ref == null || ref === f) " (référence de la session)" else ""
}

internal fun texteFormeEnCours(): String = texteForme(forme, formeRef)

/** Appelée à la fermeture d'une tranche : la première tranche assez remplie devient la référence. */
internal fun nouvelleTrancheForme() {
    // 3.544 : la référence est la première tranche qui a au moins une mesure (la montée suffit : en Shooteur, il n'y a presque pas de visée)
    if (formeRef == null && indicateursForme(forme).let { it.first != null || it.second != null }) formeRef = forme
    forme = Forme()
}
