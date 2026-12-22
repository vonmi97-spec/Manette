package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.603 : les essais « Touches en cache » sont retirés (la manette ne fait pas deux actions avec une touche). Reste la réparation :
 * si un essai d'une ancienne version avait été coupé en route, les touches du profil libre sont remises à la connexion.
 */
internal const val CLE_REMISE_T = "essaiTouchesRemise"

/** Réparation notée par un essai : profil libre, profil joué, touches d'origine ; null si illisible (fonction pure, testée). */
internal class RemiseT(val slot: Int, val joue: Int, val touches: List<Pair<Int, Int>>)
internal fun lireRemiseT(s: String?): RemiseT? {
    val parts = s?.split("|") ?: return null
    val slot = parts.getOrNull(0)?.toIntOrNull()?.takeIf { it in 0..2 } ?: return null
    val joue = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..2 && it != slot } ?: return null
    val t = parts.getOrNull(2).orEmpty().split(",").mapNotNull { e -> val a = e.substringBefore(":").toIntOrNull(); val b = e.substringAfter(":").toIntOrNull(); if (a != null && b != null) a to b else null }
    return if (t.isEmpty()) null else RemiseT(slot, joue, t)
}

/** Les touches lues sont bien celles d'origine (fonction pure, testée). */
internal fun touchesRemises(lues: Map<Int, Int?>?, r: RemiseT): Boolean = lues != null && r.touches.all { (e, s) -> lues[e] == s }

private var remiseEnCours = false

/** Un essai coupé en route est réparé, puis relu ; la note n'est effacée qu'une fois les touches vérifiées (3.591). « suite » : vrai si tout est en ordre. */
internal fun MainActivity.remettreTouchesEssai(essai: Int = 0, suite: (Boolean) -> Unit = {}) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val note = p.getString(CLE_REMISE_T, null)
    if (note == null) { suite(true); return }
    val r = lireRemiseT(note)
    if (r == null) { p.edit().remove(CLE_REMISE_T).apply(); suite(true); return }
    if (!scuf.ready || (remiseEnCours && essai == 0)) { suite(false); return }
    remiseEnCours = true
    if (scufActive == r.slot) scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, r.joue))
    for ((e, s) in r.touches) scuf.send(ScufProtocol.writeRemap(r.slot, e, s))
    main.postDelayed({
        Miroir.remapLu.remove(r.slot)
        lectureBoutonsJusqua = System.currentTimeMillis() + 3000L
        scuf.send(ScufProtocol.readRemap(r.slot))
        main.postDelayed({
            val ok = touchesRemises(entreesBoutons(Miroir.remapLu[r.slot])?.filter { it.etat == 1 }?.associate { it.entree to it.sortie }, r)
            if (!ok && essai < 2 && scuf.ready) remettreTouchesEssai(essai + 1, suite)
            else {
                remiseEnCours = false
                if (ok) p.edit().remove(CLE_REMISE_T).apply()
                noterJournal("Boutons", "essai des touches coupé en route", if (ok) "touches du profil ${r.slot + 1} remises et vérifiées" else "touches du profil ${r.slot + 1} pas encore remises", ok)
                suite(ok)
            }
        }, 1000L)
    }, 500L)
}
