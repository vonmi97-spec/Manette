package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.547 : coach de tir (niveau 13, étapes 1 et 2 : mesure seulement, rien ne change en jeu).
 * Vos enregistrements montrent que vous tirez en tenant le stick droit à fond puis en le lâchant (pas de lancer vers le haut) :
 * la réussite dépend donc surtout du moment du lâcher, c'est-à-dire de la durée de tenue.
 * Pour chaque tir maintenu (au moins le délai appris au sommet), l'appli note la règle du tir, la durée de tenue, le balayage du pouce
 * pendant la tenue (degrés) et la vitesse du lâcher (temps pour revenir sous 20 %). Après un match, vous entrez votre pourcentage au tir
 * (feuille de match de 2K) : l'appli le range avec la régularité mesurée, pour trouver ce qui va avec vos bons matchs.
 */
internal class TirMesure(val regle: String, val tenueMs: Long, val balayageDeg: Float, val lacherMs: Long, val variante: String = "origine")

internal object Coach {
    val tirs = ArrayList<TirMesure>()
    var hautDebut = 0L; var hautFin = 0L; var angDebut = 0f; var angMin = 0f; var angMax = 0f; var regle: String? = null
}

private fun ecartAngleCoach(a: Float, ref: Float): Float { var d = a - ref; while (d > 180f) d -= 360f; while (d < -180f) d += 360f; return d }

/** À chaque trame des sticks. */
internal fun MainActivity.coachObserver(rx: Float, ry: Float) {
    val now = System.currentTimeMillis(); val a = kotlin.math.hypot(rx, ry); val C = Coach
    val ang = Math.toDegrees(kotlin.math.atan2(ry, rx).toDouble()).toFloat()
    if (a >= 0.95f) {
        if (C.hautDebut == 0L) { C.hautDebut = now; C.hautFin = 0L; C.angDebut = ang; C.angMin = 0f; C.angMax = 0f; C.regle = null }
        if (C.hautFin == 0L) { val d = ecartAngleCoach(ang, C.angDebut); if (d < C.angMin) C.angMin = d; if (d > C.angMax) C.angMax = d }
        if (C.regle == null && stickAFond[1]) C.regle = directionPendantFond(1) ?: getSharedPreferences("etat", Context.MODE_PRIVATE).getString("sFond_${scufProfile}_1", null) ?: "?"
    } else if (C.hautDebut != 0L) {
        if (C.hautFin == 0L) C.hautFin = now
        if (a < 0.2f) {
            val tenue = C.hautFin - C.hautDebut
            if (tenue >= delaiFond() && C.regle != null) {
                C.tirs.add(TirMesure(C.regle!!, tenue, C.angMax - C.angMin, now - C.hautFin, varianteLacher())); if (C.tirs.size > 400) C.tirs.removeAt(0)
            }
            C.hautDebut = 0L
        }
    }
}

/** Régularité d'une série (fonction pure, testée) : (médiane, écart interquartile en % de la médiane). */
internal fun regularite(v: List<Long>): Pair<Long, Int>? {
    if (v.size < 3) return null
    val s = v.sorted(); val med = s[s.size / 2]; val q1 = s[s.size / 4]; val q3 = s[(s.size * 3) / 4]
    return med to if (med > 0) ((q3 - q1) * 100 / med).toInt() else 0
}

internal fun texteCoach(): String {
    val T = Coach.tirs
    if (T.isEmpty()) return "Coach de tir : pas encore de tir maintenu mesuré"
    val l = ArrayList<String>()
    l.add("Coach de tir (${T.size} tirs maintenus depuis l'ouverture de l'appli) :")
    for ((r, ts) in T.groupBy { it.regle }.entries.sortedByDescending { it.value.size }) {
        val ten = regularite(ts.map { it.tenueMs }); val lac = regularite(ts.map { it.lacherMs })
        val bal = ts.map { it.balayageDeg }.sorted().let { it[it.size / 2] }
        l.add("  ${nomCourt(r)} : ${ts.size} tirs" + (ten?.let { " · tenue ${it.first} ms (régularité ±${it.second / 2} %)" } ?: " · tenue ${ts.map { it.tenueMs }}") +
            " · pouce : balayage ${"%.0f".format(bal)}°" + (lac?.let { " · lâcher en ${it.first} ms" } ?: ""))
    }
    // 3.548 : lâcher par variante de courbe
    val parV = T.groupBy { it.variante }
    if (parV.size > 1 || parV.keys.firstOrNull() != "origine") l.add("  Par variante du lâcher : " + parV.entries.joinToString(" · ") { (v, ts) -> "${nomVariante(v)} : ${ts.size} tirs" + (regularite(ts.map { it.lacherMs })?.let { ", lâcher ${it.first} ms ±${it.second / 2} %" } ?: "") })
    return l.joinToString("\n")
}

/** Résumé enregistré avec le pourcentage d'un match : nombre de tirs, régularité de tenue, balayage médian (sur les tirs depuis le match précédent). */
private var tirsAuDernierMatch = 0

internal fun MainActivity.enregistrerPourcentageMatch(pct: Int) {
    val T = Coach.tirs.drop(tirsAuDernierMatch.coerceAtMost(Coach.tirs.size)); tirsAuDernierMatch = Coach.tirs.size
    val reg = regularite(T.map { it.tenueMs }); val bal = T.map { it.balayageDeg }.sorted().let { if (it.isEmpty()) -1f else it[it.size / 2] }
    val ligne = "${System.currentTimeMillis()}|$pct|${T.size}|${reg?.first ?: -1}|${reg?.second ?: -1}|${"%.0f".format(java.util.Locale.US, bal)}|${jeuAnticipation()}|${varianteLacher()}"
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val l = ((p.getString("matchsTir", "") ?: "").split(";").filter { it.isNotBlank() } + ligne).takeLast(40)
    p.edit().putString("matchsTir", l.joinToString(";")).apply()
    noterJournal("Coach de tir", "pourcentage au tir du match", "$pct % · ${T.size} tirs mesurés · ${nomVariante(varianteLacher())}" + (reg?.let { " · tenue ${it.first} ms ±${it.second / 2} %" } ?: ""), false)
    // 3.548 : lâcher automatique : la variante suivante (ou la meilleure) pour le prochain match
    lacherApresMatch(l.map { it.split("|") }.filter { it.size >= 8 && it[6] == jeuAnticipation() }.map { it[7] to it[1].toInt() })
}

/** Comparaison des matchs (fonction pure, testée) : pourcentage moyen des matchs les plus réguliers contre les moins réguliers. */
internal fun comparaisonMatchs(matchs: List<Pair<Int, Int>>): Pair<Int, Int>? {
    val m = matchs.filter { it.second >= 0 }
    if (m.size < 4) return null
    val tri = m.sortedBy { it.second }; val moitie = tri.size / 2
    return tri.take(moitie).map { it.first }.average().toInt() to tri.drop(moitie).map { it.first }.average().toInt()
}

internal fun MainActivity.texteMatchs(): String {
    val l = (getSharedPreferences("etat", Context.MODE_PRIVATE).getString("matchsTir", "") ?: "").split(";").filter { it.isNotBlank() }.map { it.split("|") }
    if (l.isEmpty()) return "Matchs : aucun pourcentage entré (bouton « 🏀 Pourcentage au tir du match »)"
    val f = java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.FRANCE)
    val lignes = l.takeLast(10).joinToString("\n") { m -> "  ${f.format(java.util.Date(m[0].toLong()))} · ${m[1]} % au tir · ${m[2]} tirs mesurés" + (if (m.size >= 8) " · ${nomVariante(m[7])}" else "") + (if (m[3] != "-1") " · tenue ${m[3]} ms ±${m[4].toInt() / 2} % · balayage ${m[5]}°" else "") }
    val c = comparaisonMatchs(l.map { it[1].toInt() to it[4].toInt() })
    val parV = l.filter { it.size >= 8 }.groupBy { it[7] }.entries.joinToString(" · ") { (v, ms) -> "${nomVariante(v)} : ${ms.map { it[1].toInt() }.average().toInt()} % sur ${ms.size} matchs" }
    return "Matchs (pourcentage entré après le match) :\n$lignes" + (if (parV.isNotEmpty()) "\n  Par variante du lâcher : $parV" else "") + (c?.let { "\n  Matchs à la tenue la plus régulière : ${it.first} % en moyenne · les moins réguliers : ${it.second} %" } ?: "\n  (comparaison à partir de 4 matchs)")
}

internal fun MainActivity.demanderPourcentageMatch() {
    val et = android.widget.EditText(this).apply { inputType = android.text.InputType.TYPE_CLASS_NUMBER; hint = "par exemple 48" }
    dialogue().setTitle("Pourcentage au tir du match").setMessage("Le pourcentage au tir de votre joueur sur la feuille de match de 2K (0 à 100)").setView(et)
        .setPositiveButton("Enregistrer") { _, _ -> et.text.toString().toIntOrNull()?.takeIf { it in 0..100 }?.let { enregistrerPourcentageMatch(it); toast("Enregistré : $it %") } ?: toast("Entre un nombre de 0 à 100") }
        .setNegativeButton("Annuler", null).show()
}
