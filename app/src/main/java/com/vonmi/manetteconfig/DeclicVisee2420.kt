package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 24.2 : le déclic de visée (« améliorer la visée du stick droit »). Le début garde exactement la vitesse de visée choisie, donc sa finesse ; quand le pouce pousse loin, toute la force arrive d'un coup.
 * Rejoué sur 5 864 gestes de visée dans Horizon, vitesse 7 : chemin des grands gestes 31 sans déclic, 32, 35, 37, 42 aux crans 2 à 5 (44 à la vitesse 1) ; petits gestes inchangés, tremblement du début 1,6 au lieu de 3,6 à la vitesse 1.
 * En échange, l'endroit du déclic se dose mal : 4 % de course y changent la force de 10 à 15 %, contre 7. Le frein et la fin fine le gardent, sinon un grand virage serait coupé ; R2 qui tend l'arc l'enlève.
 */
internal object DeclicVisee { const val DEPART = 2; val niveaux = java.util.concurrent.ConcurrentHashMap<String, Int>()
    val TITRES = listOf("éteint", "loin", "moyen", "tôt", "très tôt")
    val AIDES = listOf("la visée d'avant", "accélère presque au bord", "accélère quand tu pousses aux deux tiers", "accélère un peu après la moitié", "accélère dès la moitié")
    private val COURSES = listOf(null, 66 to 88, 60 to 82, 54 to 76, 48 to 70)
    fun cle(jeu: String) = "declicVisee_$jeu"
    /** Kingdom Come 2 choisit sa direction d'attaque avec le stick droit. */
    fun possible(jeu: String?) = jeu != null && jeu in TripleCamera.VISEE && jeu != "kcd2" && jeu != "f1"
    fun de(jeu: String?) = if (!possible(jeu)) 0 else niveaux[jeu!!] ?: DEPART
    /** Onze points ; avant le déclic, la courbe reçue au point près (fonction pure, testée). */
    fun courbe(c: List<Pair<Int, Int>>, n: Int): List<Pair<Int, Int>> { val (a, b) = COURSES.getOrNull(n) ?: return c; if (c.size != 11) return c
        val h = CurvePoints.at(c, a); val debut = c.filter { it.first < a - 3 }; if (debut.size > 7 || h >= 95) return c
        val r = ArrayList(debut); r.add(a to h); r.add((a + b) / 2 to (h + 100) / 2); r.add(b to 100); val reste = 11 - r.size; for (k in 1..reste) r.add(b + (100 - b) * k / reste to 100); return r }
    fun pour(c: List<Pair<Int, Int>>, jeu: String?) = ViseeLente.pour(courbe(c, de(jeu)), jeu)
    fun signature() = niveaux.entries.sortedBy { it.key }.joinToString("", "|dv") { "${it.key}${it.value}" } }
private fun MainActivity.dvP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireDeclicVisee() { lireSlowMotion(); lireViseeLente(); val x = DeclicVisee; x.niveaux.clear(); for (j in TripleCamera.VISEE.keys) if (dvP().contains(x.cle(j))) x.niveaux[j] = dvP().getInt(x.cle(j), x.DEPART).coerceIn(0, 4) }
internal fun MainActivity.ligneDeclicVisee(jeu: String): View { val x = DeclicVisee; val n = x.de(jeu)
    return ligne("🎯", "Déclic de visée : ${n + 1} sur 5, ${x.TITRES[n]}", if (!Visee.precise) "Il faut d'abord la visée « Précise », dans Mes sticks" else (if (n == 0) "La visée d'avant" else "Fin au début, puis ${x.AIDES[n]}")) { if (Visee.precise) choisirDeclicVisee(jeu) else choisirVisee() } }
private fun MainActivity.choisirDeclicVisee(jeu: String) { val x = DeclicVisee
    dialogue().setTitle("🎯 Déclic de visée").setSingleChoiceItems(Array(5) { "${it + 1} · ${x.TITRES[it]}\n${x.AIDES[it]}" }, x.de(jeu)) { d, n -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }; if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2, puis recommence"); return@setSingleChoiceItems }
        x.niveaux[jeu] = n; dvP().edit().putInt(x.cle(jeu), n).apply(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal("Stick droit", "déclic de visée, choisi", "${n + 1} sur 5", false); toast("Déclic de visée : ${n + 1}, ${x.TITRES[n]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
