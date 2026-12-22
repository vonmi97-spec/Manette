package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.598 : NBA 2K26, tir qui suit un dribble (double coup ou rotation, les seuls gestes qui posent une autre courbe que celle du tir).
 * Avant, la courbe du dribble restait au moins 3 s (réglage appris) et le tir maintenu n'était pas reconnu pendant ce temps.
 * 1. La courbe du tir revient 1 s après le dribble. Sur les enregistrements : 15 tirs sur 19 la trouvent déjà en place (9 sur 19 avant).
 * 2. Un tir parti plus tôt met fin au dribble dès qu'il est reconnu.
 * 3. Avec Retardement, tous les tirs ont la même courbe : n'importe quel profil en cache convient, quelle que soit la direction.
 */
internal const val DRIBBLE_RETOUR_MS = 1000L

internal fun regleDribble(regle: String?): Boolean = regle?.startsWith("nba2k26:nba_") == true

/** Même courbe de tir : la même règle, ou deux tirs avec Retardement (fonction pure, testée). */
internal fun memeCourbeTir(a: String?, b: String?): Boolean = a != null && b != null && (a == b || (a.endsWith(SUFFIXE_RETARDEMENT) && b.endsWith(SUFFIXE_RETARDEMENT)) || (a.endsWith(SUFFIXE_NET) && b.endsWith(SUFFIXE_NET)))

internal object ApresDribble { var tirs = 0 }

/** Le stick droit porte la courbe d'un dribble fini, et aucun autre geste n'est annoncé. */
internal fun MainActivity.dribbleEnPlace(): Boolean = coupActif[1] && !anticipe[1] && rotAnticipee[1] < 0 &&
    regleDribble(getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurStick_${scufProfile}_1", null))

/** Un tir est reconnu : le dribble est fini, le tir n'attend plus. Si la manette est sur un cache, le profil joué reprend aussi la courbe du tir au retour. */
internal fun MainActivity.finirDribblePourTir() {
    ++coupJetonPublic[1]
    coupActif[1] = false; coupDouble[1] = false; rotationCourante[1] = -1; coupParBord[1] = false
    ApresDribble.tirs++
    main.post { if (miroirFondActif() != null) getSharedPreferences("etat", Context.MODE_PRIVATE).getString("sRetour_${scufProfile}_1", null)?.let { demanderStick(1, it, "fin du dribble : tir") } }
}
