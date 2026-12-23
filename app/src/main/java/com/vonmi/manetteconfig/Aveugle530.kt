package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 5.3 : le test à l'aveugle. L'appli met la courbe A ou la courbe B sans dire laquelle ; le joueur joue et note de 1 à 5. Les manches vont par deux, une de chaque, dans un ordre tiré au sort.
 * Tout est révélé à la fin, avec la chance que ce soit le hasard. Pendant le test, l'écran Courbes ne montre rien qui trahisse la courbe en place.
 */
internal class TestAveugle(val jeu: String, val cle: String, val nom: String, val nomA: String, val nomB: String, val a: String, val b: String, val ordre: String, val notes: List<Int>) {
    val fini: Boolean get() = notes.size >= ordre.length
    fun texte() = listOf(jeu, cle, nom, nomA, nomB, a, b, ordre, notes.joinToString(",")).joinToString("|")
    fun plus(n: Int) = TestAveugle(jeu, cle, nom, nomA, nomB, a, b, ordre, notes + n)
    fun moyenne(c: Char): Double = notes.indices.filter { ordre[it] == c }.map { notes[it] }.let { if (it.isEmpty()) 0.0 else it.average() }
    /** Paires gagnées par A, gagnées par B, à égalité. */
    fun paires(): Triple<Int, Int, Int> { var x = 0; var y = 0; var z = 0
        for (i in 0 until notes.size / 2) { val p = notes[2 * i]; val q = notes[2 * i + 1]; val da = if (ordre[2 * i] == 'A') p - q else q - p; if (da > 0) x++ else if (da < 0) y++ else z++ }; return Triple(x, y, z) }
    /** 'A', 'B', ou ' ' si le test ne départage pas (fonction pure, testée). */
    fun gagnante(): Char { val (x, y, _) = paires(); return if (hasard() < 4) ' ' else if (x > y) 'A' else 'B' }
    /** Une chance sur combien d'obtenir au moins autant de paires d'un même côté avec deux courbes pareilles. */
    fun hasard(): Int { val (x, y, _) = paires(); val n = x + y; val k = maxOf(x, y); if (n == 0) return 1; var s = 0.0; var c = 1.0; for (i in 0..n) { if (i >= k) s += c; c = c * (n - i) / (i + 1) }
        return Math.round(1.0 / minOf(1.0, 2 * s / Math.pow(2.0, n.toDouble()))).toInt() }
    companion object {
        fun lire(s: String?): TestAveugle? { val p = s?.split("|") ?: return null; if (p.size != 9) return null; return TestAveugle(p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7], p[8].split(",").mapNotNull { it.toIntOrNull() }) }
        fun ordre(paires: Int, r: java.util.Random) = (1..paires).joinToString("") { if (r.nextBoolean()) "AB" else "BA" }
    }
}

private const val CLE_AVEUGLE = "aveugle"
internal fun MainActivity.testAveugle(): TestAveugle? = TestAveugle.lire(getSharedPreferences("etat", Context.MODE_PRIVATE).getString(CLE_AVEUGLE, null))
private fun MainActivity.garder(t: TestAveugle?) { val ed = getSharedPreferences("etat", Context.MODE_PRIVATE).edit(); if (t == null) ed.remove(CLE_AVEUGLE) else ed.putString(CLE_AVEUGLE, t.texte()); ed.apply() }
private fun MainActivity.pret(jeu: String): Boolean {
    if (jeuTousEnCours || bancActif) { toast("Patiente : un jeu est en train de se régler"); return false }
    if (jeuReglageActif(JEUX_REGLAGE.first { it.id == jeu }, 0) && !scuf.ready) { toast("Connecte d'abord la manette"); return false }
    return true
}
/** Pose une courbe sans rien dire de laquelle il s'agit. */
private fun MainActivity.poserEnSilence(t: TestAveugle, pts: String) {
    val ed = getSharedPreferences("etat", Context.MODE_PRIVATE).edit(); if (pts.isEmpty()) ed.remove(SurMesure.cleCourbe(t.cle)) else ed.putString(SurMesure.cleCourbe(t.cle), ptsToStr(Reve.lirePts(pts) ?: return)); ed.apply()
    oublierTramesPretes(); val g = JEUX_REGLAGE.first { it.id == t.jeu }; if (jeuReglageActif(g, 0)) jeuReglageAvecPack(g, packChoisi(g))
}
private fun MainActivity.poserManche(t: TestAveugle) { poserEnSilence(t, if (t.ordre[t.notes.size] == 'A') t.a else t.b); noterJournal("Test à l'aveugle", t.nom, "manche ${t.notes.size + 1} sur ${t.ordre.length}", false); toast("Manche ${t.notes.size + 1} prête : joue !") }

/** [b] : la courbe à comparer à celle en place ; vide = celle de l'appli. */
internal fun MainActivity.commencerAveugle(c: CibleMesure, b: String, nomB: String) {
    if (!pret(c.jeu)) return
    dialogue().setTitle("Combien de manches ?").setItems(arrayOf("6 manches", "8 manches", "10 manches (le plus sûr)")) { _, i ->
        val a = pointsAcceptes(c.jeu, c.cle.substringAfter(":")); val t = TestAveugle(c.jeu, c.cle, c.nom, if (a == null) "la courbe de l'appli" else "ta courbe actuelle", nomB, a?.let { Reve.pts(it) } ?: "", b, TestAveugle.ordre(3 + i, java.util.Random()), emptyList())
        garder(t); poserManche(t); showTab(ONGLET_COURBES) }.setNegativeButton("Annuler", null).show()
}
private fun MainActivity.noterManche(t: TestAveugle, n: Int) {
    if (!t.fini && !pret(t.jeu)) return
    val s = t.plus(n); garder(s); if (s.fini) noterJournal("Test à l'aveugle", s.nom, resultatAveugle(s), false) else poserManche(s); rebuildKeepScroll()
}
internal fun resultatAveugle(t: TestAveugle): String { val (x, y, z) = t.paires()
    return "A = ${t.nomA} : %.1f sur 5 ; B = ${t.nomB} : %.1f sur 5. Paires : A $x, B $y, égalité $z. Ordre ${t.ordre}, notes ${t.notes.joinToString(" ")}".format(java.util.Locale.FRANCE, t.moyenne('A'), t.moyenne('B')) }
private fun MainActivity.finirAveugle(t: TestAveugle, garderB: Boolean) {
    if (!pret(t.jeu)) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); garder(null)
    if (garderB) { if (t.b.isEmpty()) p.edit().remove("reveAvant_${t.cle}").apply() else if (!courbeRevee(t.cle)) p.edit().putString("reveAvant_${t.cle}", t.a).apply(); oublierReves(t.cle) }
    poserEnSilence(t, if (garderB) t.b else t.a); toast(if (garderB) "Tu gardes ${t.nomB}" else "Tu gardes ${t.nomA}"); rebuildKeepScroll()
}

/** Écran Courbes pendant le test. */
internal fun MainActivity.carteAveugle(t: TestAveugle): View {
    val v = arrayListOf<View>(title("🎰 Test à l'aveugle — ${t.nom}"))
    if (!t.fini) {
        v.add(texte("Manche ${t.notes.size + 1} sur ${t.ordre.length}", 20f, ACCENT, true))
        v.add(body("Joue un quart-temps, une mi-temps ou une course, toujours la même durée. Puis note ce que tu as senti dans ta main, pas le score du match."))
        v.add(label("Comment était ce stick ou cette gâchette ?"))
        for ((n, s) in listOf(5 to "5 — Parfait", 4 to "4 — Bien", 3 to "3 — Moyen", 2 to "2 — Gênant", 1 to "1 — Mauvais")) v.add(button(s) { noterManche(t, n) })
        v.add(body("Je ne montre pas les courbes avant la fin : sinon, le test ne vaut plus rien."))
        v.add(button("Arrêter le test") { finirAveugle(t, false) })
    } else {
        val g = t.gagnante(); val (x, y, z) = t.paires(); val h = t.hasard()
        v.add(texte(when (g) { 'A' -> "Gagnante : ${t.nomA}"; 'B' -> "Gagnante : ${t.nomB}"; else -> "Pas de gagnante claire" }, 20f, CouleursSections.JEUX, true))
        v.add(body(("${t.nomA.replaceFirstChar { it.uppercase() }} : %.1f sur 5\n${t.nomB.replaceFirstChar { it.uppercase() }} : %.1f sur 5").format(java.util.Locale.FRANCE, t.moyenne('A'), t.moyenne('B'))))
        v.add(body("Par paires : $x pour la première, $y pour la seconde, $z à égalité. " + if (g == ' ') "Ta main ne fait pas de vraie différence entre les deux : garde celle que tu veux." else "Avec deux courbes pareilles, un tel résultat arriverait environ 1 fois sur $h par hasard."))
        for ((n, s) in listOf(t.nomA to t.a, t.nomB to t.b)) { v.add(label(n.replaceFirstChar { it.uppercase() })); v.add(CourbeApercu(this).apply { pts = Reve.lirePts(s) ?: SurMesure.cibles(t.jeu).firstOrNull { it.cle == t.cle }?.let { pointsPlaces(listOf(it.courbe), 0) }.orEmpty(); couleur = ACCENT; lisse = false }) }
        v.add(twoButtons("Garder la première", { finirAveugle(t, false) }, "Garder la seconde", { finirAveugle(t, true) }))
    }
    return card(*v.toTypedArray())
}
/** Ce qu'on peut comparer dans ce jeu, hors rêves (leur bouton est sur le rêve). */
internal fun MainActivity.carteProposerAveugle(g: JeuReglage): View? {
    val l = SurMesure.cibles(g.id).filter { pointsAcceptes(it.jeu, it.cle.substringAfter(":")) != null }; if (l.isEmpty()) return null
    val v = arrayListOf<View>(title("🎰 Test à l'aveugle"), body("Je mets ta courbe ou celle de l'appli sans te dire laquelle. Tu joues, tu notes, et je révèle tout à la fin."))
    for (c in l) v.add(button("${c.nom} : la mienne contre celle de l'appli") { commencerAveugle(c, "", "la courbe de l'appli") })
    return card(*v.toTypedArray())
}
