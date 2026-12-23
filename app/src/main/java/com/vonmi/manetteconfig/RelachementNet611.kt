package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.611 : NBA 2K26, relâchement net des tirs. 3.612 : toutes les familles (tirs, dunks et layups, feintes, tirs en cloche, Ficelle). Le joueur tient et lâche le tir lui-même ; seule la fin de la courbe change :
 * 5.13 : 100 % dès 93 % de course, et moins de 40 % sous 88 % (95 et 91 avant). Le début (jusqu'à 78 %) reste celui de chaque famille.
 * Sur 254 tirs tenus, tous dépassent 95 % de course ; sur 464 gestes courts, 7 s'arrêtent entre 80 et 91 % et sont donc moins bien vus.
 * Sur 85 tirs enregistrés, avec un seuil du jeu supposé à 50 % : un lâcher ordinaire est vu 7 ms après le départ du pouce au lieu de 12,
 * un lâcher lent (1 sur 10) environ 160 ms au lieu de 222, sans plus de tirs coupés (2 dans les deux cas).
 * 5.13, partie du 23/12/2026 (107 petits coups, 60 gestes tenus) : à 91-95, 18 petits coups restaient sous la moitié, presque tous vers le bas (stepback, dans le dos) ; à 88-93, 9. Le lâcher est vu 3 ms plus tard
 * en général, 23 ms pour un lâcher lent (1 sur 10). Plus bas, on gagne peu de petits coups et le lâcher lent se dégrade vite (47 ms à 86-91, 71 ms à 82-88).
 */
internal const val NET_PLAFOND = 38
internal const val NET_DEBUT = 88
internal const val NET_FIN = 93
/** Dans la signature des courbes écrites : la changer fait réécrire les courbes déjà préparées. */
internal const val SUFFIXE_NET = "|net88"

/** Haut de courbe net (fonction pure, testée) : 11 points, jamais décroissants. */
internal fun relachementNet(pts: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
    var haut = 0
    val bas = listOf(0, 15, 30, 45, 60, 70, 78, 85).map { x -> haut = maxOf(haut, Math.round(interpoler(pts, x).toFloat()).coerceIn(0, NET_PLAFOND)); x to (if (x == 0) 0 else haut) }
    return bas + listOf(NET_DEBUT to NET_PLAFOND, NET_FIN to 100, 100 to 100)
}

internal fun MainActivity.relachementNetActif(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("relachementNet", true)

internal fun MainActivity.relachementNetPour(regle: String): Boolean = courbeDuTir(regle) != null && !modePrudent() && relachementNetActif()

/** Les caches et les trames préparées portent la forme dans leur signature : ils se refont tout seuls. */
internal fun MainActivity.changerRelachementNet(on: Boolean) {
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putBoolean("relachementNet", on)
        .putString("valeurStick_${scufProfile}_1", "fin de courbe changée").apply()   // la règle en place sera réécrite, même si c'est la même
    oublierTramesPretes()
    noterJournal("Stick droit", "relâchement net", if (on) "allumé pour tous les tirs" else "coupé : fin de courbe d'avant", false)
    if (scuf.ready && JEUX_REGLAGE.firstOrNull { it.id == "nba2k26" }?.let { jeuReglageActif(it, scufProfile) } == true) { retourStick(1)?.let { demanderStick(1, it, "relâchement net changé") }; planifierPrechauffe(1500L); planifierMiroir(6000L) }
    rebuildKeepScroll()
}
