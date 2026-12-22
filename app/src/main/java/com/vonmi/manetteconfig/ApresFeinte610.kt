package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.610 : NBA 2K26, feinte de tir au stick droit (vers le bas, relâché aussitôt) suivie d'un vrai tir.
 * Avant, la feinte comptait comme un coup rapide : la courbe des coups (Ficelle) prenait la place, et le tir qui suivait n'était pas reconnu tant que le coup n'était pas fini.
 * Maintenant la courbe du tir est écrite dès la fin de la feinte et gardée 2,5 s : aucune prévision ne la remplace. L2 et R2 gardent la main sur la leur.
 * Pauses mesurées entre feinte et tir : 1,5 et 2,3 s (deux cas seulement) ; la durée est un choix.
 */
internal const val GARDE_FEINTE_MS = 2500L

internal object ApresFeinte { var jusqua = 0L; var jeton = 0; var feintes = 0; var retenues = 0 }

/** Demandes faites d'avance, sans geste terminé : elles attendent la fin de la garde (fonction pure, testée). */
internal fun prevision(raison: String): Boolean =
    listOf("armement", "coup prévu", "enchaînement prévu", "rythme", "coup rapide anticipé", "coup anticipé", "rotation anticipée").any { raison.startsWith(it) }

/** Le tir demandé a déjà sa courbe en main : faut-il laisser le stick tel quel ? Oui en plein geste et pendant la garde, non pour la feinte elle-même (fonction pure, testée). */
internal fun gardeCourbeEnPlace(raison: String, garde: Boolean): Boolean =
    !raison.startsWith("feinte de tir") && (garde || raison.startsWith("stick droit à fond") || raison.startsWith("stick droit vers"))

/** Direction d'une feinte : vers le bas, pas en diagonale (fonction pure, testée). */
internal fun directionFeinte(secteur: Int, diagonale: Int): Boolean = secteur == 1 && diagonale < 4

internal fun MainActivity.gardeTir(): Boolean = System.currentTimeMillis() < ApresFeinte.jusqua && jeuAnticipation().startsWith("nba2k26")

/** Règle du tir vers le bas avec les gâchettes tenues en ce moment. */
private fun MainActivity.regleTirBas(): String? {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (!packComplet(p, scufProfile)) return null
    if (kotlin.math.hypot(stickX[1], stickY[1]) < 0.3f) Finition.poste = posteVoulu(gachetteTenue[0], gachetteTenue[1])
    return regleDirectionTir(p, scufProfile, 1, 1)?.takeIf { courbeDuTir(it) != null }
}

internal fun MainActivity.regleApresFeinte(): String? = if (gardeTir()) regleTirBas() else null

/** Coup rapide vers le bas confirmé dans NBA 2K26 : c'est une feinte de tir. Vrai si elle est prise en charge ici. */
internal fun MainActivity.feinteDeTir(): Boolean {
    if (!jeuAnticipation().startsWith("nba2k26") || modePrudent() || !directionFeinte(coupSecteur[1], coupDiagonale[1])) return false
    if (!getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("gardeFeinte", true)) return false
    val regle = regleTirBas() ?: return false
    ++coupJetonPublic[1]
    coupActif[1] = false; coupParBord[1] = false
    ApresFeinte.jusqua = System.currentTimeMillis() + GARDE_FEINTE_MS; ApresFeinte.feintes++
    val jeton = ++ApresFeinte.jeton
    passeDroit = true
    demanderStick(1, regle, "feinte de tir : la courbe du tir est gardée")
    main.postDelayed({ finGardeFeinte(jeton) }, GARDE_FEINTE_MS + 50L)
    return true
}

/** Fin de la garde : le stick reprend son réglage de repos, sauf pendant un geste. */
private fun MainActivity.finGardeFeinte(jeton: Int) {
    if (jeton != ApresFeinte.jeton) return
    if (stickAmplitude[1] >= 0.2f || coupEnCours() || miroirActif()) { main.postDelayed({ finGardeFeinte(jeton) }, 200L); return }
    if (jeuAnticipation().startsWith("nba2k26")) retourStick(1)?.let { demanderStick(1, it, "coup rapide de nouveau prêt après une feinte de tir") }
}

internal fun texteFeinte(): String = "Feintes de tir : ${ApresFeinte.feintes} · changements retenus juste après : ${ApresFeinte.retenues}"
