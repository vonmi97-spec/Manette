package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.527 :
 * 1. Miroir construit seulement quand il peut servir (au moins 3 coups simples non couverts sur les 20 derniers du pack) ; quand les boutons
 *    des profils diffèrent, plus de nouvel essai avant le prochain pack ou la prochaine connexion.
 * 2. Diagnostic : octets bruts de la table des boutons des 3 profils (lus une fois à la connexion) dans le journal.
 * 3. Diagnostic : stick droit à fond (durée passée à fond, relâché d'un coup ou redescendu), par pack, sans rien changer au comportement.
 */
internal var lectureBoutonsJusqua = 0L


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
    return "\nStick droit à fond : ${n.sum()} fois (réglage écrit ${if (k == jeuAnticipation()) delaiFond() else tempoCoup(0)} ms après l'arrivée à fond${if (k == jeuAnticipation()) delaiFondTexte() else ""}) · temps à fond : moins de 0,3 s : ${n[0]}, 0,3 à 0,6 s : ${n[1]}, 0,6 à 1 s : ${n[2]}, plus de 1 s : ${n[3]} · relâché d'un coup : ${p.getInt("antFondRel_$k", 0)}"
}

/*
 * 3.528 : délai « à fond » appris. Un vrai coup rapide ne reste qu'un instant au sommet ; un tir maintenu y reste. L'appli mesure le temps
 * que vos coups rapides passent au-delà de 95 % et écrit la règle « à fond » dès que le stick y reste plus longtemps que 9 coups sur 10
 * (+ 60 ms de marge), entre 150 et 500 ms. Tant qu'elle n'a pas 15 coups mesurés, elle garde la durée du geste.
 */
internal var sejourHautMs = 0L
internal var sejourHautA = 0L
/** Délai appris (fonction pure, testée) ; null tant qu'il n'y a pas 15 mesures. */
internal fun delaiFondAppris(sejours: List<Long>): Long? {
    if (sejours.size < 15) return null
    val s = sejours.sorted(); val p90 = s[(s.size * 9 / 10).coerceAtMost(s.size - 1)]
    return (p90 + 60L).coerceIn(150L, 500L)
}
private fun MainActivity.sejoursCoups(): List<Long> =
    (getSharedPreferences("etat", Context.MODE_PRIVATE).getString("antSejour_${jeuAnticipation()}", "") ?: "").split(",").mapNotNull { it.toLongOrNull() }
/**
 * 19.6 : NBA 2K26, jamais plus de 0,2 s. Le délai appris était monté de 182 à 500 ms : le relâchement net arrivait trop tard sur les tirs courts. Sur ses 842 passages à fond : à 200 ms, tous ceux de plus de 250 ms sont servis
 * (à 500 ms, aucun de 250 à 500) ; 19 gestes brefs sur 100 reçoivent aussi le réglage, 28 à 180 ms et 46 à 150 : plus bas ne sert plus à rien (fonction pure, testée).
 */
internal const val FOND_MAX_NBA = 200L
internal fun plafondFond(jeu: String, ms: Long): Long = if (jeu.substringBefore(".") == TirAPart.JEU) minOf(ms, FOND_MAX_NBA) else ms
internal fun MainActivity.delaiFond(): Long = if (modePrudent()) tempoCoup(0).toLong() else plafondFond(jeuAnticipation(), delaiFondAppris(sejoursCoups())?.coerceAtMost(tempoCoup(0).toLong()) ?: tempoCoup(0).toLong())
/** Coup rapide confirmé : temps passé au sommet pendant ce geste (0 s'il n'a pas dépassé 95 %). */
internal fun MainActivity.noterSejourCoup() {
    if (!reglageAutoActif()) return
    val ms = if (System.currentTimeMillis() - sejourHautA < 700L) sejourHautMs else 0L
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = "antSejour_${jeuAnticipation()}"
    val avant = delaiFond()
    p.edit().putString(k, (sejoursCoups() + ms).takeLast(30).joinToString(",")).apply()
    val apres = delaiFond()
    if (apres != avant && (avant - apres > 40L || apres - avant > 40L)) noterJournal("Réglage auto", "stick droit à fond : vos coups rapides restent au plus ${apres - 60L} ms au sommet (9 sur 10)", "règle « à fond » écrite après $apres ms au lieu de $avant", false)
}
internal fun MainActivity.delaiFondTexte(): String {
    val n = sejoursCoups().size
    return if (delaiFondAppris(sejoursCoups()) == null) " · délai appris : pas encore ($n coups mesurés sur 15)" else " · délai appris : ${delaiFond()} ms ($n coups mesurés)"
}
