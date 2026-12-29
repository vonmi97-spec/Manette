package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.522 : bilan par tranche de 15 minutes pour les longues sessions. Chaque tranche donne les gestes (armés, écrits après), le retard,
 * le calcul et l'envoi, les écritures évitées et les pertes, avec le pack et le mode (normal ou prudent) actifs ; une tranche se ferme
 * plus tôt quand le pack ou le mode change, pour qu'elle n'en mélange jamais deux.
 */
internal const val TRANCHE_MS = 15 * 60_000L
private class DebutTranche(val ms: Long, val pack: String, val prudent: Boolean, val compteurs: Map<String, Long>, val session: List<Long>)
private var trancheEnCours: DebutTranche? = null
internal val tranches = ArrayList<String>()
private var tranchesJeton = 0

private fun MainActivity.compteursSession(): List<Long> =
    listOf(coupsCouverts.toLong(), gachettesCouvertes.toLong(), directesAutres.toLong(), relecturesSautees.toLong(), pertesSansReponse.toLong(), scuf.tramesRetirees.toLong())

private fun MainActivity.ouvrirTranche() {
    val k = jeuAnticipation()
    trancheEnCours = DebutTranche(System.currentTimeMillis(), k, modePrudent(), compteursActuels(getSharedPreferences("etat", Context.MODE_PRIVATE), k), compteursSession())
}

private fun heureDe(ms: Long) = java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE).format(java.util.Date(ms))

/** Texte d'une tranche (fonction pure, testée). */
internal fun texteTranche(debut: String, fin: String, pack: String, prudent: Boolean, m: Map<String, Long>, s: List<Long>): String {
    val g = if ((m["n"] ?: 0L) == 0L) "aucun geste" else listOfNotNull("${m["n"]} gestes",
        m["armés %"]?.let { "armés $it %" }, m["écrits après %"]?.let { "écrits après $it %" },
        m["retard ms"]?.let { "retard $it ms" }, m["calcul ms"]?.let { "calcul $it ms" }, m["envoi ms"]?.let { "envoi $it ms" }).joinToString(", ")
    return "$debut–$fin · $pack · ${if (prudent) "prudent" else "normal"} : $g · évitées : ${s[0]} coups couverts, ${s[1]} gâchette, ${s[2]} directs, ${s[3]} relectures sautées · ${s[4]} perdus, ${s[5]} périmées retirées"
}

private fun MainActivity.texteTrancheEnCours(fin: Long): String? {
    val d = trancheEnCours ?: return null
    val c = compteursActuels(getSharedPreferences("etat", Context.MODE_PRIVATE), d.pack)
    val diff = c.mapValues { (n, v) -> (v - (d.compteurs[n] ?: 0L)).coerceAtLeast(0L) }
    val s = compteursSession().mapIndexed { i, v -> (v - d.session.getOrElse(i) { 0L }).coerceAtLeast(0L) }
    val m = mesuresPeriode(diff)
    if ((m["n"] ?: 0L) == 0L && s.all { it == 0L }) return null
    return texteTranche(heureDe(d.ms), heureDe(fin), d.pack, d.prudent, m, s) + texteFormeEnCours()   // 3.538
}

private fun MainActivity.fermerTranche() {
    texteTrancheEnCours(System.currentTimeMillis())?.let { tranches.add(it); if (tranches.size > 200) tranches.removeAt(0) }
    nouvelleTrancheForme()   // 3.538
    ouvrirTranche()
}

internal fun MainActivity.planifierTranches() {
    val j = ++tranchesJeton
    if (trancheEnCours == null) ouvrirTranche()
    fun tick() {
        main.postDelayed({
            if (j != tranchesJeton) return@postDelayed
            verifierSessionJeu()   // 3.539
            sauverRejeu()   // 3.543
            suiviBatterie()   // 22.4
            verifierEvolution()   // 3.549
            val d = trancheEnCours
            if (d == null) ouvrirTranche()
            else if (System.currentTimeMillis() - d.ms >= TRANCHE_MS || d.pack != jeuAnticipation() || d.prudent != modePrudent()) fermerTranche()
            tick()
        }, 30_000L)
    }
    tick()
}

internal fun MainActivity.texteTranches(): String {
    val l = ArrayList(tranches)
    texteTrancheEnCours(System.currentTimeMillis())?.let { l.add("$it (en cours)") }
    return if (l.isEmpty()) "aucune tranche pour l'instant" else l.joinToString("\n")
}
