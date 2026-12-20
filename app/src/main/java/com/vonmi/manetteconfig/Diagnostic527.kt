package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.527 :
 * 1. Miroir construit seulement quand il peut servir (au moins 3 coups simples non couverts sur les 20 derniers du pack) ; quand les boutons
 *    des profils diffèrent, plus de nouvel essai avant le prochain pack ou la prochaine connexion.
 * 2. Diagnostic : octets bruts de la table des boutons des 3 profils (lus une fois à la connexion) dans le journal.
 * 3. Diagnostic : stick droit à fond (durée passée à fond, relâché d'un coup ou redescendu), par pack, sans rien changer au comportement.
 */
internal var miroirImpossiblePour: String? = null
internal var lectureBoutonsJusqua = 0L

internal fun MainActivity.coupsNonCouverts(): Int {
    val h = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("antArmeH_${jeuAnticipation()}", "") ?: ""
    return h.takeLast(20).count { it == '0' }
}
/** Le miroir peut servir : au moins 3 coups non couverts sur les 20 derniers (fonction pure, testée). */
internal fun miroirUtile(nonCouverts: Int): Boolean = nonCouverts >= 3

internal fun MainActivity.lireBoutonsDesProfils() {
    if (!scuf.ready) return
    lectureBoutonsJusqua = System.currentTimeMillis() + 3000L
    for (p in 0..2) scuf.send(ScufProtocol.readRemap(p))
}

internal fun texteBoutonsBruts(): String = (0..2).joinToString("\n") { p ->
    "Boutons du profil ${p + 1} : " + (Miroir.remapLu[p]?.joinToString(" ") { "%02x".format(it.toInt() and 0xFF) } ?: "pas lus")
}

/* ---------- Stick droit à fond ---------- */
private var fondDebut = 0L
internal fun MainActivity.noterFondDebut() { fondDebut = System.currentTimeMillis() }
/** Tranche de durée à fond : 0 (< 0,3 s), 1 (0,3 à 0,6 s), 2 (0,6 à 1 s), 3 (plus de 1 s) : fonction pure, testée. */
internal fun trancheFond(ms: Long): Int = when { ms < 300L -> 0; ms < 600L -> 1; ms < 1000L -> 2; else -> 3 }
internal fun MainActivity.noterFondFin(amplitude: Float) {
    if (fondDebut == 0L) return
    val ms = System.currentTimeMillis() - fondDebut; fondDebut = 0L
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val j = jeuAnticipation()
    val kb = "antFond_${j}_${trancheFond(ms)}"; val ed = p.edit().putInt(kb, p.getInt(kb, 0) + 1)
    if (amplitude < 0.3f) { val kr = "antFondRel_$j"; ed.putInt(kr, p.getInt(kr, 0) + 1) }
    ed.apply()
}
internal fun MainActivity.fondTexte(k: String): String {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val n = (0..3).map { p.getInt("antFond_${k}_$it", 0) }
    if (n.sum() == 0) return ""
    return "\nStick droit à fond : ${n.sum()} fois (réglage écrit ${tempoCoup(0)} ms après l'arrivée à fond) · temps à fond : moins de 0,3 s : ${n[0]}, 0,3 à 0,6 s : ${n[1]}, 0,6 à 1 s : ${n[2]}, plus de 1 s : ${n[3]} · relâché d'un coup : ${p.getInt("antFondRel_$k", 0)}"
}
