package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 23.7, 23.8 : l'accélération (sa demande) : toute la force arrive à 40, 30, 22 ou 15 % de la course, avec la forme du déclic 4. L2, R2, stick gauche, stick droit, chacun son cran, jeu par jeu, avec ou sans demi-course.
 * Rejoué sur ses gestes, force à 80 % (moyenne), déclic 4 puis crans 3, 4, 5 : R2 longue FC 24 147 ms, 101, 85, 71 ; Horizon 79, 60, 51, 42 ; stick gauche FC 24 176, 99, 71, 45 ; 2K26 148, 97, 72, 47 ; Horizon 129, 83, 62, 40 ; caméra d'Horizon 88, 59, 46, 32.
 * La 23.7 excluait R2 à tort : ses milliers de petits appuis à 30 % venaient de la course courte, où la mesure n'a que quelques marches. En longue : FC 24 78 petits pour 212 vrais, Horizon 29 pour 1 034.
 * En échange, on dose moins, et les gestes effleurés comptent. La visée, le tir à part, l'arc tenu et les courbes de tenue ne changent pas. F1 non plus : volant et pédales se dosent.
 */
internal object Acceleration { const val AVANT = 0; val niveaux = java.util.concurrent.ConcurrentHashMap<String, Int>()
    val TITRES = listOf("éteinte", "vive", "très vive", "explosive", "au contact"); val COURSES = listOf(100, 40, 30, 22, 15)
    val AIDES = listOf("comme maintenant", "toute la force à 40 % de la course", "toute la force à 30 % de la course", "toute la force à 22 % de la course", "toute la force à 15 % : un geste effleuré suffit")
    fun cle(jeu: String, i: Int) = "accel_${jeu}_$i"
    fun possible(jeu: String?) = jeu != null && jeu != "f1"
    /** [i] : 0 L2, 1 R2, 2 stick gauche, 3 stick droit, comme la demi-course. */
    fun de(jeu: String?, i: Int) = if (!possible(jeu)) AVANT else niveaux[cle(jeu!!, i)] ?: AVANT
    /** Onze points, toute la force à la course choisie ; null : éteinte (fonction pure, testée). */
    fun courbe(n: Int): List<Pair<Int, Int>>? { if (n !in 1..4) return null; val c = COURSES[n]; val r = arrayListOf(0 to 0)
        for ((x, y) in listOf(48 to 1, 72 to 5, 84 to 40, 92 to 72, 100 to 100)) r.add(maxOf(Math.round(c * x / 100f), r.last().first + 1) to y)
        val d = r.last().first; for (k in 1..5) r.add(d + (100 - d) * k / 5 to 100); return r }
    fun gachette(side: Int, regle: String?) = if (regle != null && Vitesses.gachetteLibre(regle)) courbe(de(DegresFoot.jeuDe(regle), side)) else null
    /** Stick : ni la visée, ni le tir à part, ni les gestes d'un instant (fonction pure, testée). */
    fun stick(side: Int, regle: String?) = if (regle != null && DemiCourse.stickLibre(side, regle) && (side == 0 || Vitesses.droitLibre(regle))) courbe(de(DegresFoot.jeuDe(regle), side + 2)) else null
    fun signature(jeu: String?, i: Int) = de(jeu, i).let { if (it != AVANT) "|ac$it" else "" }
    fun texte(jeu: String) = (0..3).joinToString(" · ") { "${DemiCourse.NOMS[it]} ${de(jeu, it) + 1}" }.replaceFirstChar { it.uppercase() } }
private fun MainActivity.acP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireAcceleration() { val x = Acceleration; x.niveaux.clear(); for (g in JEUX_REGLAGE) for (i in 0..3) { val k = x.cle(g.id, i); val n = if (acP().contains(k)) acP().getInt(k, x.AVANT) else if (i == 0) acP().getInt("accelL2_${g.id}", x.AVANT) else x.AVANT; if (n != x.AVANT) x.niveaux[k] = n.coerceIn(0, 4) } }
internal fun MainActivity.ligneAcceleration(jeu: String): View { val x = Acceleration
    return ligne("⚡", "Accélération", "${x.texte(jeu)}\n1 : éteinte, 5 : au contact") { dialogue().setTitle("⚡ Accélération").setItems(Array(4) { "${DemiCourse.NOMS[it].replaceFirstChar { c -> c.uppercase() }} : ${x.de(jeu, it) + 1} sur 5, ${x.TITRES[x.de(jeu, it)]}" + (if (it < 2 && !gachetteEstLongue(it)) "\n⚠ interrupteur au dos sur courte : ne fait rien" else "") }) { _, i -> choisirAcceleration(jeu, i) }.setNegativeButton("Fermer", null).show() } }
private fun MainActivity.choisirAcceleration(jeu: String, i: Int) { val x = Acceleration; val nom = DemiCourse.NOMS[i].replaceFirstChar { it.uppercase() }
    dialogue().setTitle("⚡ Accélération : $nom").setSingleChoiceItems(Array(5) { "${it + 1} · ${x.TITRES[it]}\n${x.AIDES[it]}" }, x.de(jeu, i)) { d, n -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }; if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2, puis recommence"); return@setSingleChoiceItems }
        x.niveaux[x.cle(jeu, i)] = n; acP().edit().putInt(x.cle(jeu, i), n).apply(); LacherL2.enPlace = false; LacherNet.enPlace = false; oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal(nom, "accélération, choisie", "${n + 1} sur 5", false); toast("$nom : accélération ${n + 1}, ${x.TITRES[n]}" + (if (i < 2 && n > 0 && !gachetteEstLongue(i)) ". Mets l'interrupteur au dos sur longue" else "")); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
