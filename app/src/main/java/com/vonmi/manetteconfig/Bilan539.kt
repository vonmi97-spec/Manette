package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.539 : bilan de fin de session (niveau 5, étape 1 : propose seulement, rien n'est appliqué). Une session commence au premier
 * mouvement d'un stick et se termine après 5 minutes sans mouvement (ou au changement de pack). Le bilan reprend les chiffres que
 * j'analyse dans vos journaux et dit ce que l'appli ajusterait, avec des règles fixes et de petits pas.
 */
private class SessionJeu(val debut: Long, val pack: String, val compteurs: Map<String, Long>, val trames: Long, val tirs: Long)
internal var tirsJeu = 0L   // 3.544 : tirs maintenus (événements TIR), comptés pour le bilan
private var sessionJeu: SessionJeu? = null
private var derniereActiviteJeu = 0L
private const val FIN_SESSION_MS = 5 * 60_000L
private const val SESSION_MIN_MS = 5 * 60_000L

internal fun noterActiviteJeu(maintenant: Long) { derniereActiviteJeu = maintenant }

internal fun MainActivity.tramesTotal(): Long = (scuf.tramesRapide + scuf.tramesEquilibre + scuf.tramesSansReponse).toLong()

private fun MainActivity.directionsRetirees(): List<String> =
    listOf("libre", "L2", "R2", "course").flatMap { ctx -> (0..7).filter { directionEvitee(it, ctx) }.map { DIRECTIONS[it] + if (ctx == "libre") "" else " ($ctx)" } }

/** Ce que l'appli ajusterait (fonction pure, testée). m = chiffres de la session, trMin = trames par minute. */
internal fun propositions(m: Map<String, Long>, trMin: Long, delaiFondMs: Long, retirees: Int, tirs: Long = 0L, situationActive: Boolean = false): List<String> {
    val n = m["n"] ?: 0L
    // 3.544 : 15 gestes suffisent, tirs maintenus compris (en Shooteur, on fait surtout des tirs)
    if (n + tirs < 15) return listOf("pas assez de gestes pour décider (${n + tirs} sur 15)")
    val l = ArrayList<String>()
    val armes = m["armés %"] ?: 0L; val apres = m["écrits après %"] ?: 0L; val retard = m["retard ms"] ?: 0L
    if (armes < 80 && retirees > 0) l.add("rouvrir plus tôt les directions retirées ($retirees) : elles coûtent des coups armés")
    if (apres >= 15 && retard > 25 && delaiFondMs > 150) l.add("avancer la règle « à fond » : ${delaiFondMs} → ${(delaiFondMs - 20).coerceAtLeast(150)} ms")
    if (apres <= 5 && armes >= 90 && delaiFondMs < 480) l.add("le délai « à fond » a de la marge : le garder à ${delaiFondMs} ms")
    // 3.545 : seuil adapté à vos packs (chaque tir et chaque appui sur L2 écrivent 3 à 4 réglages) ; le pack qui suit n'est cité que s'il est activé
    if (trMin > 45) l.add("beaucoup d'écritures ($trMin trames/min)" + if (situationActive) " : vérifier les situations du pack qui suit (course, dribbles)" else " : surtout les règles des tirs et de L2 de votre pack")
    if (l.isEmpty()) l.add("rien à changer")
    return l
}

private fun heure(ms: Long) = java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE).format(java.util.Date(ms))

private fun MainActivity.texteBilan(s: SessionJeu, fin: Long): String? {
    val dureeMin = (fin - s.debut) / 60_000L
    if (dureeMin < 1) return null
    val c = compteursActuels(getSharedPreferences("etat", Context.MODE_PRIVATE), s.pack)
    val m = mesuresPeriode(c.mapValues { (k, v) -> (v - (s.compteurs[k] ?: 0L)).coerceAtLeast(0L) })
    val trMin = (tramesTotal() - s.trames).coerceAtLeast(0L) / dureeMin.coerceAtLeast(1L)
    val ret = directionsRetirees(); val df = delaiFond(); val tirs = (tirsJeu - s.tirs).coerceAtLeast(0L)
    val chiffres = listOfNotNull("${m["n"]} coups rapides", "$tirs tirs maintenus", m["armés %"]?.let { "armés $it %" }, m["écrits après %"]?.let { "écrits après $it %" }, m["retard ms"]?.let { "retard $it ms" },
        "$trMin trames/min", "délai à fond $df ms", if (ret.isEmpty()) "aucune direction retirée" else "retirées : ${ret.joinToString(", ")}").joinToString(", ")
    return "Session ${heure(s.debut)}–${heure(fin)} (${dureeMin} min) · ${s.pack} : $chiffres\n    l'appli ajusterait : ${propositions(m, trMin, df, ret.size, tirs, situationAutorisee()).joinToString(" ; ")}"
}

private fun MainActivity.fermerSessionJeu(fin: Long) {
    val s = sessionJeu ?: return; sessionJeu = null
    if (fin - s.debut < SESSION_MIN_MS) return
    val t = texteBilan(s, fin) ?: return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val anciens = (p.getString("bilansSession", "") ?: "").split("\n§\n").filter { it.isNotBlank() }
    p.edit().putString("bilansSession", (anciens + t).takeLast(10).joinToString("\n§\n")).apply()
    noterJournal("Bilan de session", t.substringBefore("\n"), t.substringAfter("l'appli ajusterait : "), false)
}

/** Appelée toutes les 30 s (avec les tranches). */
internal fun MainActivity.verifierSessionJeu() {
    val now = System.currentTimeMillis(); val s = sessionJeu
    if (derniereActiviteJeu > 0L) verifierIaFigee(now - derniereActiviteJeu)   // 3.561
    if (s != null && (now - derniereActiviteJeu >= FIN_SESSION_MS || s.pack != jeuAnticipation())) fermerSessionJeu(if (s.pack != jeuAnticipation()) now else derniereActiviteJeu)
    if (sessionJeu == null && now - derniereActiviteJeu < 60_000L) {
        val k = jeuAnticipation()
        sessionJeu = SessionJeu(now, k, compteursActuels(getSharedPreferences("etat", Context.MODE_PRIVATE), k), tramesTotal(), tirsJeu)
    }
}

internal fun MainActivity.texteBilans(): String {
    val l = (getSharedPreferences("etat", Context.MODE_PRIVATE).getString("bilansSession", "") ?: "").split("\n§\n").filter { it.isNotBlank() }.toMutableList()
    sessionJeu?.let { s -> texteBilan(s, System.currentTimeMillis())?.let { l.add("$it\n    (session en cours)") } }
    return if (l.isEmpty()) "aucune session terminée pour l'instant (une session finit après 5 min sans toucher aux sticks)" else l.joinToString("\n")
}
