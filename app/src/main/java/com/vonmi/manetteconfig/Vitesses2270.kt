package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 22.7 : « fais la même chose pour le stick gauche et les gâchettes » : il choisit lui-même leur vitesse, de 1 à 7, jeu par jeu. La 4 est son réglage d'avant, au point près.
 * La force change au milieu de la course ; le début (jusqu'à 3 %, là où vivent les rebonds) et le maximum ne bougent pas. Une seule courbe, écrite une fois : rien de plus ne part en jeu.
 * Pas sur les courbes qui coupent la force exprès : arrêt net, lâcher lourd, force centrifuge, lâcher net, R2 qui tient l'arc.
 */
internal object Vitesses { const val NORMALE = 3; val NOMS = listOf("Stick gauche", "L2", "R2"); private val EXPOSANTS = listOf(0.60, 0.72, 0.86, 1.0, 1.20, 1.45, 1.75)
    val TITRES = listOf("la plus rapide", "très rapide", "rapide", "normale", "douce", "très douce", "la plus lente")
    val niveaux = java.util.concurrent.ConcurrentHashMap<String, Int>()
    fun cle(jeu: String, i: Int) = "vitesse2270_${jeu}_$i"
    fun de(jeu: String?, i: Int): Int = jeu?.let { niveaux[cle(it, i)] } ?: NORMALE
    fun force(y: Int, n: Int): Int = if (n == NORMALE || y !in 4..97) y else Math.round(100 * Math.pow(y / 100.0, EXPOSANTS[n.coerceIn(0, 6)])).toInt().coerceIn(4, 97)
    /** La même courbe, plus vive ou plus douce au milieu (fonction pure, testée). */
    fun courbe(p: List<Pair<Int, Int>>, n: Int): List<Pair<Int, Int>> = if (n == NORMALE) p else p.map { (x, y) -> x to force(y, n) }
    fun signature(jeu: String?, i: Int): String = de(jeu, i).let { if (it == NORMALE) "" else "|vt$it" }
    /** Rien à changer sur les courbes qui coupent la force exprès (fonction pure, testée). */
    fun gachetteLibre(regle: String?) = !ArcTenu.est(regle) && !LacherL2.est(regle) && regle?.endsWith(":" + FlecheNette.REGLAGE) != true
    fun aide(n: Int): String = if (n == NORMALE) "ton réglage d'avant, inchangé" else "là où tu avais 50 % de force, tu en as ${force(50, n)} %" }
private fun MainActivity.vtP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireVitesses() { val x = Vitesses; x.niveaux.clear(); for (g in JEUX_REGLAGE) for (i in 0..2) x.cle(g.id, i).let { k -> if (vtP().contains(k)) x.niveaux[k] = vtP().getInt(k, x.NORMALE).coerceIn(0, 6) } }
/** Dernière étape de chaque courbe. */
internal fun MainActivity.vitesseChoisie(pr: Int, stick: Boolean, side: Int, p: List<Pair<Int, Int>>): List<Pair<Int, Int>> { if (stick && (side != 0 || stickAFond(pr, 0))) return p
    val regle = vtP().getString(if (stick) "valeurStick_${pr}_0" else "valeurGachette_${pr}_$side", null) ?: return p; if (!stick && !Vitesses.gachetteLibre(regle)) return p
    return Vitesses.courbe(p, Vitesses.de(DegresFoot.jeuDe(regle), if (stick) 0 else side + 1)) }
internal fun MainActivity.ligneVitesse(jeu: String, i: Int): View { val n = Vitesses.de(jeu, i); return ligne(if (i == 0) "🕹️" else "🎚️", "Vitesse ${if (i == 0) "du stick gauche" else "de " + Vitesses.NOMS[i]} : ${n + 1} sur 7", Vitesses.TITRES[n].replaceFirstChar { it.uppercase() } + ", " + Vitesses.aide(n)) { choisirVitesse(jeu, i) } }
private fun MainActivity.choisirVitesse(jeu: String, i: Int) { val x = Vitesses; val quoi = x.NOMS[i]
    dialogue().setTitle("Vitesse : $quoi").setSingleChoiceItems(Array(7) { "${it + 1} · ${x.TITRES[it]}\n${x.aide(it)}" }, x.de(jeu, i)) { d, n -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }; if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2, puis recommence"); return@setSingleChoiceItems }
        x.niveaux[x.cle(jeu, i)] = n; vtP().edit().putInt(x.cle(jeu, i), n).apply(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal(quoi, "vitesse, choisie", "${n + 1} sur 7", false); toast("$quoi : vitesse ${n + 1}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
/** Jouer : une seule ligne pour toutes les vitesses. */
internal fun MainActivity.ligneMesVitesses(jeu: String): View { val x = Vitesses; val visee = jeu in TripleCamera.VISEE
    val dit = (if (visee) "Visée ${ViseeSeule.texte(jeu, ViseeSeule.cran(jeu)).substringBefore(" ")} · " else "") + (0..2).joinToString(" · ") { "${x.NOMS[it].lowercase().replace("l2", "L2").replace("r2", "R2")} ${x.de(jeu, it) + 1}" }
    return ligne("🏹", "Mes vitesses", "$dit\n1 : la plus rapide, 7 : la plus lente") { val l = (if (visee) listOf("Visée au stick droit") else emptyList()) + x.NOMS
        dialogue().setTitle("Mes vitesses").setItems(l.toTypedArray()) { _, k -> if (visee && k == 0) choisirVitesseVisee(jeu) else choisirVitesse(jeu, if (visee) k - 1 else k) }.setNegativeButton("Fermer", null).show() } }
