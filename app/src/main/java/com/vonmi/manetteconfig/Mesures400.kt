package com.vonmi.manetteconfig

/** 3.570 : temps réel d'une bascule de profil : de l'ordre à la réponse de la manette. */
internal object TempsBascule {
    var ordre = 0L; var n = 0; var ms = 0L
    fun depart(t: Long) { ordre = t }
    fun reponse(t: Long) { if (ordre == 0L) return; if (t - ordre < 1500L) { n++; ms += t - ordre }; ordre = 0L }
    fun texte() = if (n == 0) "Bascule du tir : pas encore mesurée" else "Bascule du tir : ${ms / n} ms en moyenne entre l'ordre et la réponse de la manette ($n fois)"
}

/** Nom d'un bloc pour le bilan (fonction pure, testée). */
internal fun nomBlocEnvoi(code: Int, side: Int): String = when (code) {
    0x15 -> "zones de ${if (side == 0) "L2" else "R2"}"; 0x11 -> "zones du stick ${if (side == 0) "gauche" else "droit"}"
    0x63 -> "courbe du stick ${if (side == 0) "gauche" else "droit"}"; 0x65 -> "courbe de ${if (side == 0) "L2" else "R2"}"
    else -> "bloc 0x%02x côté %d".format(code, side) }

/** Ce que l'IA qui devinait et les essais techniques avaient enregistré ne sert plus : effacé une fois (fonction pure, testée). */
internal fun inutile400(cle: String): Boolean = cle.startsWith("cerveau") || cle.startsWith("tirTot") || cle.startsWith("coupIA") || cle == "coupParIA" || cle.startsWith("liaison_") ||
    cle in listOf("testProfilsTexte", "envoiProfilTexte", "essaiGachettesTexte", "sessionEssaiFin")

internal fun MainActivity.menage400() {
    val p = getSharedPreferences("etat", android.content.Context.MODE_PRIVATE)
    if (p.getBoolean("menage400", false)) return
    val ed = p.edit(); for (k in p.all.keys) if (inutile400(k)) ed.remove(k)
    ed.putBoolean("menage400", true).apply()
}
