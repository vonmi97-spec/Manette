package com.vonmi.manetteconfig

/*
 * 3.550 : niveau 16, comprendre les techniques.
 * Étape 1 : chaque technique reconnue par les règles de l'appli (rotations, doubles coups, coups rapides avec leur direction, directions du stick droit,
 * L2 tenue longtemps…) est notée dans l'enregistrement du rejeu (« T:… »), pour apprendre plus tard une technique par geste.
 * Étape 3 (observation seulement, rien ne change en jeu) : à 120 ms du début de chaque geste du stick droit, un modèle à 3 classes
 * (autre geste, coup rapide, tir maintenu) appris sur vos 4 sessions dit quelle technique arrive ; à la fin du geste, l'appli compare.
 * Vérifié sur des sessions jamais vues : 230 gestes sur 312 bien classés ; coup rapide et tir maintenu se ressemblent encore à 120 ms.
 * Rotations : seulement 3 dans vos enregistrements, pas encore assez pour les apprendre.
 */
internal val NOMS_TECHNIQUES = listOf("autre geste", "coup rapide", "tir maintenu")
internal val POIDS_TECHNIQUES = arrayOf(
    floatArrayOf(-0.34219f, 0.49568f, -0.11513f, 1.35825f, 0.42334f, -1.16801f, -3.22055f, -6.16937f, -3.48440f, 3.52087f, 0.96996f, 1.92717f, 0.57827f, -0.13511f, -1.38410f, 0.86930f, 5.06122f),
    floatArrayOf(0.99308f, -0.64943f, 0.86074f, 0.81021f, 0.86923f, -1.15409f, 2.18136f, 1.26624f, 0.80891f, -0.97329f, 0.49012f, -0.72764f, -1.69134f, 0.00513f, 0.70648f, -0.62278f, -2.39958f),
    floatArrayOf(-0.65089f, 0.15375f, -0.74561f, -2.16845f, -1.29257f, 2.32210f, 1.03919f, 4.90313f, 2.67549f, -2.54759f, -1.46008f, -1.19953f, 1.11306f, 0.12998f, 0.67762f, -0.24652f, -2.66164f))

internal object Techniques {
    var predite = -1
    val confusion = Array(3) { IntArray(3) }
}

/** Technique la plus probable (fonction pure, testée). */
internal fun techniqueDe(x: FloatArray, w: Array<FloatArray> = POIDS_TECHNIQUES): Int =
    w.indices.maxByOrNull { k -> var s = 0f; for (i in x.indices) s += w[k][i] * x[i]; s } ?: 0

internal fun techniquePredite(x: FloatArray) { Techniques.predite = techniqueDe(x) }

/** Fin du geste : la vraie technique (autre si le sommet n'est pas atteint, sinon coup rapide ou tir maintenu selon le temps au sommet). */
internal fun techniqueFin(sommetMs: Long?) {
    val p = Techniques.predite; Techniques.predite = -1
    if (p < 0) return
    val vrai = when { sommetMs == null -> 0; sommetMs >= SOMMET_TIR_MS -> 2; else -> 1 }
    Techniques.confusion[vrai][p]++
}

/** Techniques reconnues par les règles de l'appli, notées dans l'enregistrement. */
private val MOTS_TECHNIQUES = listOf("rotation", "tour", "double coup", "coup rapide", "tenue longtemps", "stick droit vers", "à fond")
internal fun MainActivity.noterTechniqueRejeu(cle: String) { if (MOTS_TECHNIQUES.any { cle.contains(it) }) enregistrerEvenementRejeu("T:" + cle.take(58)) }

internal fun texteTechniques(): String {
    val c = Techniques.confusion; val tot = c.sumOf { it.sum() }
    if (tot == 0) return "Techniques reconnues (observation) : pas encore de geste évalué (Shooteur NBA 2K26)"
    val justes = (0..2).sumOf { c[it][it] }
    return "Techniques reconnues à 120 ms (observation, rien ne change en jeu) : $justes justes sur $tot\n" +
        (0..2).joinToString("\n") { v -> "  vraie technique « ${NOMS_TECHNIQUES[v]} » : " + (0..2).joinToString(", ") { p -> "${c[v][p]} prévus « ${NOMS_TECHNIQUES[p]} »" } }
}
