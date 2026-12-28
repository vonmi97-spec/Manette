package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 19.8 : deux codes de la manette portaient le même nom, « R3 » : le bon (0x0e) et un autre (0x81). Le menu « avec L2 » cache ce que la touche fait déjà :
 * il ne restait que le mauvais, et le SAX droit ne faisait plus R3 dès que L2 était tenue (journal du 28/12/2026 : « 1,19,129,14 »).
 * Un code en plus ne garde plus le nom d'un bouton normal, et tout ce qui l'utilisait reprend le bon code.
 */
internal object CodesJumeaux { const val CLE = "codesJumeaux1980"; const val CLICS = "clicsSticksLaisses"; val essayees = HashSet<Int>()
    /** Code en trop → code normal du même nom (fonction pure, testée). */
    fun trouver(noms: Map<Int, String>): Map<Int, Int> = noms.filter { (c, n) -> c > 0x10 && n in BOUTONS_STANDARD }.mapNotNull { (c, n) -> noms.entries.firstOrNull { it.key in 1..0x10 && it.value == n }?.let { c to it.key } }.toMap()
    /** Réglages « touche:action;touche:action » : seule l'action change (fonction pure, testée). */
    fun corriger(s: String, j: Map<Int, Int>): String = s.split(";").joinToString(";") { e -> val v = e.split(":"); val bon = v.getOrNull(1)?.toIntOrNull()?.let { j[it] }; if (v.size == 2 && bon != null) "${v[0]}:$bon" else e }
    fun estRegle(cle: String) = Regex("(touche(L2|R2|L2R2|Stick|StickG)_.*|palettesJeu_.*|palettesMiennes|touchesVoulues)").matches(cle)
    fun estRole(cle: String) = Regex("tenu(2?)(L2|R2|L2R2|Stick|StickG)_.*").matches(cle)
    fun ecrire(j: Map<Int, Int>) = j.entries.joinToString(";") { "${it.key}:${it.value}" }
    fun lire(s: String?): Map<Int, Int> = s.orEmpty().split(";").mapNotNull { e -> val v = e.split(":").mapNotNull { it.toIntOrNull() }; if (v.size == 2) v[0] to v[1] else null }.toMap()
    /** Clics des sticks éteints dans la manette : L3 (0x0b), R3 (0x0e) (fonction pure, testée). */
    fun clicsEteints(t: List<EntreeBouton>): List<Int> = t.filter { (it.entree == 0x0b || it.entree == 0x0e) && it.etat == 0 }.map { it.entree }
}
private fun MainActivity.cjP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
/** Au démarrage, juste après la lecture des noms. */
internal fun MainActivity.separerJumeaux() { val x = CodesJumeaux; val j = x.trouver(outNames); if (j.isEmpty()) return; val p = cjP(); val e = p.edit()
    for ((c, v) in p.all) { if (v is String && x.estRegle(c)) { val n = x.corriger(v, j); if (n != v) e.putString(c, n) } else if (v is Int && x.estRole(c)) j[v]?.let { e.putInt(c, it) } }
    e.putString(x.CLE, x.ecrire(x.lire(p.getString(x.CLE, null)) + j)).apply(); for (c in j.keys) outNames.remove(c); saveNames()
    noterJournal("Boutons", "deux codes du même nom", j.entries.joinToString(", ") { "${hex2(it.key)} remplacé par ${hex2(it.value)} (${outName(it.value)})" }, false) }
/** Après une relecture, rien de tenu : une touche choisie qui a reçu le mauvais code reçoit le bon, une seule fois. Vrai : une écriture est partie. */
internal fun MainActivity.reparerJumeaux(ecarts: Map<Int, Int>): Boolean { val x = CodesJumeaux; val j = x.lire(cjP().getString(x.CLE, null)); if (j.isEmpty()) return false
    val l = ecarts.filter { (t, a) -> a in j && t !in x.essayees }; for ((t, a) in l) { x.essayees.add(t); choisirTouche(scufProfile, t, j.getValue(a)) }; return l.isNotEmpty() }
/** Le clic d'un stick est éteint : une carte le dit et le remet en un appui. */
internal fun MainActivity.carteClicsSticks(): View? { val x = CodesJumeaux; if (!scuf.ready || ToucheL2.enPlace || ToucheL2.luPendant || cjP().getBoolean(x.CLICS, false)) return null
    val l = x.clicsEteints(entreesBoutons(Miroir.remapLu[scufProfile]) ?: return null); if (l.isEmpty()) return null; val noms = l.joinToString(" et ") { if (it == 0x0b) "L3 (stick gauche)" else "R3 (stick droit)" }
    return card(title("🕹️ Clic des sticks éteint").apply { tag = "fixe" }, body("Enfoncer le stick ne fait rien : $noms. Tes autres touches ne changent pas."),
        button("Remettre le clic des sticks") { if (ToucheL2.enPlace || jeuTousEnCours) { toast("Lâche L2 et R2, attends 2 secondes et recommence"); return@button }; for (t in l) choisirTouche(scufProfile, t, t); toast("J'écris tes touches…"); main.postDelayed({ rebuildKeepScroll() }, 3500L) },
        button("Laisser comme ça") { cjP().edit().putBoolean(x.CLICS, true).apply(); rebuildKeepScroll() }) }
