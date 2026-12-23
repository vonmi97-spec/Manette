package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.598 : NBA 2K26, tir qui suit un dribble (double coup ou rotation, les seuls gestes qui posent une autre courbe que celle du tir).
 * Avant, la courbe du dribble restait au moins 3 s (réglage appris) et le tir maintenu n'était pas reconnu pendant ce temps.
 * 1. La courbe du tir revient 1 s après le dribble. Sur les enregistrements : 15 tirs sur 19 la trouvent déjà en place (9 sur 19 avant).
 * 2. Un tir parti plus tôt met fin au dribble dès qu'il est reconnu.
 */
internal const val DRIBBLE_RETOUR_MS = 1000L

internal fun regleDribble(regle: String?): Boolean = regle?.startsWith("nba2k26:nba_") == true

/** 3.610 : courbe d'un tir de 2K26 (Main Froide pour les tirs, Attaque du Cercle pour les finitions, Ficelle…), null pour toute autre règle (fonction pure, testée). */
internal fun courbeDuTir(regle: String?): Curve? = regle?.takeIf { it.startsWith("nba2k26:tir_") && it.endsWith("__fin") }?.let { TirInfiniPrecis.courbeDebut(it.removePrefix("nba2k26:").removeSuffix("__fin")) }

/** Même courbe de tir : la même règle, ou deux tirs de la même famille (fonction pure, testée). */
internal fun memeCourbeTir(a: String?, b: String?): Boolean = a != null && b != null && (a == b || courbeDuTir(a).let { it != null && it == courbeDuTir(b) })

/** Le stick droit porte déjà la courbe de ce tir (même timing, même fin de courbe) : ni écriture ni bascule. */
internal fun MainActivity.tirEnPlace(regle: String): Boolean {
    if (courbeDuTir(regle) == null) return false
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val v = p.getString("valeurStick_${scufProfile}_1", null) ?: return false
    if ((p.getString("sigStick_${scufProfile}_1", null) ?: "").endsWith(SUFFIXE_NET) != relachementNetPour(regle)) return false   // 3.611 : écrit avant le changement de fin de courbe
    return memeCourbeTir(v, regle) && suffixeTir(v) == suffixeTir(regle)
}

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
