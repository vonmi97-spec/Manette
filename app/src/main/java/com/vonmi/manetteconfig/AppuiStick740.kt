package com.vonmi.manetteconfig

import android.content.Context

/*
 * 7.6 : l'option du stick gauche (7.1 à 7.5) est retirée. Il ne reste que la réparation : si la 7.4 ou la 7.5 a été coupée pendant une course,
 * une note garde la vraie courbe de L2 ; elle est remise à la connexion, puis la note s'efface.
 */
internal object AppuiStick {
    const val NOTE = "appuiStickNote"
    /** « profil|trame en hexadécimal » → la trame, seulement si c'est bien une courbe de L2 pour ce profil (fonction pure, testée). */
    fun lireNote(s: String?): ByteArray? { val q = s?.split("|") ?: return null; val p = q[0].toIntOrNull()?.takeIf { it in 0..2 } ?: return null; val h = q.getOrNull(1) ?: return null; if (h.isEmpty() || h.length % 2 != 0) return null
        val f = ByteArray(h.length / 2) { (h.substring(it * 2, it * 2 + 2).toIntOrNull(16) ?: return null).toByte() }; if (ScufProtocol.refus(f) != null) return null
        val c = ScufProtocol.parse(f)?.second ?: return null; return f.takeIf { c.size == 27 && c[0].toInt() == 0x66 && c[2].toInt() == p && c[3].toInt() == 0 } }
}
internal fun MainActivity.appuiStickConnexion() { val e = getSharedPreferences("etat", Context.MODE_PRIVATE); if (!e.contains(AppuiStick.NOTE)) return; if (!scuf.ready) return
    AppuiStick.lireNote(e.getString(AppuiStick.NOTE, null))?.let { scuf.send(it, enTete = true) }; e.edit().remove(AppuiStick.NOTE).remove("appuiStickSur").apply() }
