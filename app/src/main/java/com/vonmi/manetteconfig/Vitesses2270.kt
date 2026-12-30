package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 22.7 : « fais la même chose pour le stick gauche et les gâchettes » : il choisit lui-même leur vitesse, de 1 à 7, jeu par jeu. La 4 est son réglage d'avant, au point près.
 * La force change au milieu de la course ; le début (jusqu'à 3 %, là où vivent les rebonds) et le maximum ne bougent pas. Une seule courbe, écrite une fois : rien de plus ne part en jeu.
 * 22.8 : le stick droit sans viser aussi (son choix) : la caméra, et dans 2K26 et FC 24 les dribbles et les feintes. La visée garde sa propre vitesse.
 * Pas sur les courbes qui coupent la force exprès : arrêt net, lâcher lourd, force centrifuge, lâcher net, R2 qui tient l'arc.
 * 24.0 : chaque niveau change vraiment quelque chose. Avant, seule la force du milieu bougeait : avec le déclic 4, de 1 à 7, la force à 80 % ne passait que de 125 à 132 ms (stick gauche, Horizon). Le maximum arrive maintenant aussi plus tôt ou plus tard :
 * 80 ms à 186 au même endroit, 57 à 123 pour la caméra, 59 à 99 pour R2, 93 à 183 pour R2 dans FC 24. Les gestes effleurés comptent plus en vitesse rapide (3 puis 7 sur 100). Course courte et F1 : comme avant.
 * 24.1 : dix niveaux (son choix), trois de plus du côté rapide. Affichés de 1 à 10, gardés de -3 à 6 : ses anciens choix restent les mêmes courbes, avec 3 de plus (1 devient 4, la normale 7).
 * Déclic 4, force à 80 %, niveaux 1, 2, 3 puis 4 : stick gauche 2K26 35, 56, 76, 93 ms ; Horizon 30, 48, 65, 80 ; caméra 25, 37, 47, 57 ; R2 Horizon 38, 46, 53, 59 ; R2 FC 24 60, 72, 83, 93. Au niveau 1, environ 20 gestes effleurés sur 100 comptent aux sticks.
 */
internal object Vitesses { const val NORMALE = 3; val NOMS = listOf("Stick gauche", "L2", "R2", "Stick droit"); const val MIN = -3; const val MAX = 6; const val COMBIEN = 10; private val EXPOSANTS = listOf(0.35, 0.42, 0.50, 0.60, 0.72, 0.86, 1.0, 1.20, 1.45, 1.75)
    val TITRES = listOf("la plus rapide", "ultra rapide", "extrême", "très très rapide", "très rapide", "rapide", "normale", "douce", "très douce", "la plus lente")
    val niveaux = java.util.concurrent.ConcurrentHashMap<String, Int>()
    fun cle(jeu: String, i: Int) = "vitesse2270_${jeu}_$i"
    fun de(jeu: String?, i: Int): Int = jeu?.let { niveaux[cle(it, i)] } ?: NORMALE
    fun force(y: Int, n: Int): Int = if (n == NORMALE || y !in 4..97) y else Math.round(100 * Math.pow(y / 100.0, EXPOSANTS[n.coerceIn(MIN, MAX) - MIN])).toInt().coerceIn(4, 97)
    /** La même courbe, plus vive ou plus douce au milieu (fonction pure, testée). */
    fun courbe(p: List<Pair<Int, Int>>, n: Int): List<Pair<Int, Int>> = if (n == NORMALE) p else p.map { (x, y) -> x to force(y, n) }
    fun signature(jeu: String?, i: Int): String = de(jeu, i).let { if (it == NORMALE) "" else "|ve$it" }
    /** 24.0 : course où le maximum arrive, rapportée à celle de la vitesse 4. */
    val COURSES = listOf(0.25f, 0.36f, 0.48f, 0.60f, 0.72f, 0.86f, 1f, 1.12f, 1.25f, 1.40f); const val PLUS_TOT = 12; const val PLUS_TARD = 92
    /** La force du milieu, puis la course entière : plus courte de 1 à 3, plus longue de 5 à 7 (fonction pure, testée). */
    fun entiere(p: List<Pair<Int, Int>>, n: Int): List<Pair<Int, Int>> { if (n == NORMALE || n !in MIN..MAX) return p; val c = courbe(p, maxOf(n, 0)); val h = c.firstOrNull { it.second >= 98 }?.first ?: return c
        val fin = Math.round(h * part(n)).let { if (n < NORMALE) maxOf(it, PLUS_TOT) else minOf(it, PLUS_TARD) }; if (if (n < NORMALE) fin >= h else fin <= h) return c
        val r = ArrayList<Pair<Int, Int>>(); for ((x, y) in c) { if (x > h) break; val v = if (x == h) fin else Math.round(x.toFloat() * fin / h); r.add((if (r.isEmpty()) 0 else maxOf(v, r.last().first + 1)) to y) }
        val d = r.last().first; val reste = c.size - r.size; if (d >= 100) return c
        if (reste == 0) { r.removeAt(r.size / 2); r.add(100 to 100) } else for (k in 1..reste) r.add(d + (100 - d) * k / reste to 100)
        return if (r.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }) r else c }
    /** Course demandée avant de poser une courbe de tenue : avec une vitesse lente, le maximum arrive plus loin (fonction pure, testée). */
    fun seuil(jeu: String?, i: Int, m: Int): Int = if (jeu == "f1" || de(jeu, i) <= NORMALE) m else minOf(95, Math.round(m * part(de(jeu, i))))
    fun part(n: Int): Float = COURSES[n - MIN]
    /** Le numéro affiché, de 1 à 10. */
    fun numero(n: Int): Int = n - MIN + 1
    fun titre(n: Int): String = TITRES[n - MIN]
    /** Rien à changer sur les courbes qui coupent la force exprès (fonction pure, testée). */
    fun gachetteLibre(regle: String?) = !ArcTenu.est(regle) && !LacherL2.est(regle) && regle?.endsWith(":" + FlecheNette.REGLAGE) != true
    /** Stick droit : la visée a sa vitesse à elle ; le tir à part et les gestes d'un instant gardent leur courbe (fonction pure, testée). */
    fun droitLibre(regle: String?) = regle != null && !Visee.est(regle) && regle != TirAPart.REGLE && !DegresFoot.gardeSaCourbe(regle)
    fun nom(jeu: String, i: Int) = if (i != 3) NOMS[i] else if (jeu in PoseSport.JEUX) "Dribbles et feintes" else "Caméra"
    fun aide(n: Int): String = if (n == NORMALE) "ton réglage d'avant, inchangé" else if (n < NORMALE) "toute la force ${Math.round(100 - part(n) * 100)} % plus tôt dans la course" else "toute la force ${Math.round(part(n) * 100 - 100)} % plus loin dans la course" }
private fun MainActivity.vtP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireVitesses() { lireDemiCourse(); val x = Vitesses; x.niveaux.clear(); for (g in JEUX_REGLAGE) for (i in 0..3) x.cle(g.id, i).let { k -> if (vtP().contains(k)) x.niveaux[k] = vtP().getInt(k, x.NORMALE).coerceIn(x.MIN, x.MAX) } }
/** Dernière étape de chaque courbe. */
internal fun MainActivity.vitesseChoisie(pr: Int, stick: Boolean, side: Int, p: List<Pair<Int, Int>>): List<Pair<Int, Int>> { val regle = vtP().getString(if (stick) "valeurStick_${pr}_$side" else "valeurGachette_${pr}_$side", null) ?: return p; val js = DegresFoot.jeuDe(regle); if (stick) { if (DeclicSeul.stick(js, side)) return DeclicSeul.courbeStick(js!!, side) } else if (DeclicSeul.gachette(js, side, gachetteEstLongue(side))) return DeclicSeul.courbeGachette(js!!, side)   // 25.1
    if (stick) dribbleDemi(pr, side, regle, p)?.let { return it }; if (stick) demiStick(side, regle, p, stickAFond(pr, side)).let { d -> if (stickAFond(pr, side) || side == 1 && !Vitesses.droitLibre(regle)) return if (side == 0 && js != "f1") AnneauGauche.courbe(d) else d; val j = DegresFoot.jeuDe(regle); val n = vitesseStick(j, side, regle); return if (j == "f1") Vitesses.courbe(d, n) else DepartFerme.courbe(Vitesses.entiere(d, n), DepartFerme.de(j, side)) }
    return demiCourse(side, regle, p).let { if (Vitesses.gachetteLibre(regle)) DegresFoot.jeuDe(regle).let { j -> val n = vitesseGachette(j, side, regle); if (j == "f1" || !gachetteEstLongue(side)) Vitesses.courbe(it, n) else Vitesses.entiere(it, n) } else it } }
internal fun MainActivity.ligneVitesse(jeu: String, i: Int): View { val n = Vitesses.de(jeu, i); return ligne(if (i == 0) "🕹️" else if (i == 3) "🎥" else "🎚️", "Vitesse, ${Vitesses.nom(jeu, i).replaceFirstChar { if (i in 1..2) it else it.lowercaseChar() }} : ${Vitesses.numero(n)} sur 10", Vitesses.titre(n).replaceFirstChar { it.uppercase() } + ", " + Vitesses.aide(n)) { choisirVitesse(jeu, i) } }
private fun MainActivity.choisirVitesse(jeu: String, i: Int) { val x = Vitesses; val quoi = x.nom(jeu, i)
    dialogue().setTitle("Vitesse : $quoi").setSingleChoiceItems(Array(x.COMBIEN) { "${it + 1} · ${x.TITRES[it]}\n${x.aide(it + x.MIN)}" }, x.de(jeu, i) - x.MIN) { d, k -> val n = k + x.MIN; d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }; if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2, puis recommence"); return@setSingleChoiceItems }
        x.niveaux[x.cle(jeu, i)] = n; vtP().edit().putInt(x.cle(jeu, i), n).apply(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal(quoi, "vitesse, choisie", "${x.numero(n)} sur 10", false); toast("$quoi : vitesse ${x.numero(n)}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
private val ORDRE = listOf(3, 0, 1, 2)
/** Jouer : une seule ligne pour toutes les vitesses. */
internal fun MainActivity.ligneMesVitesses(jeu: String): View { val x = Vitesses; val visee = jeu in TripleCamera.VISEE; val tir = jeu == TirAPart.JEU
    val dit = (if (visee) "Visée ${ViseeLente.texte(jeu).substringBefore(" ")} · " else "") + (if (tir) "Tir ${titreVitesseTir().substringBefore(" sur")} · " else "") + ORDRE.joinToString(" · ") { "${x.nom(jeu, it).let { s -> if (it in 1..2) s else s.lowercase() }} ${x.numero(x.de(jeu, it))}" }
    return ligne("🏹", "Mes vitesses", "$dit\n1 : la plus rapide, puis de plus en plus lent") { val l = ArrayList<Pair<String, () -> Unit>>()
        if (visee) l.add("Visée" to { choisirVitesseVisee(jeu) }); if (tir) l.add("Tir" to { choisirVitesseTir() }); for (i in ORDRE) l.add(x.nom(jeu, i) to { choisirVitesse(jeu, i) })
        for (s in 0..3) l.add("Demi-course ${DemiCourse.NOMS[s]} : ${if (DemiCourse.agit(jeu, s)) "allumée" else "éteinte"}" to { basculerDemiCourse(jeu, s) })
        dialogue().setTitle("Mes vitesses").setItems(l.map { it.first }.toTypedArray()) { _, k -> l[k].second() }.setNegativeButton("Fermer", null).show() } }
