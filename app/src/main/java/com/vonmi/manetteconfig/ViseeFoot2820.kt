package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 28.2 : « je voudrais un système de visée pour FC 24 ». La passe précise (R1 + Triangle) et le tir précis se placent avec le stick gauche, et sa courbe de course passe de rien à tout en quelques pour cent.
 * Un petit coup de L2 (moins de 0,3 s) rend le stick gauche progressif pendant quelques secondes. L'appli ne voit pas R1 ni Triangle ; tenir L2 mettrait de l'effet dans la passe.
 * Sur 251 minutes de ses matchs, un appui aussi court arrive une fois toutes les 25 minutes ; la protection de balle, L2 tenue, ne déclenche rien.
 * 28.4 : dans son match du 31/12, 20 coups pris sur 20, mais le stick à fond 89 % du temps : toute la force partait quand même. La force au bout est donc limitée (son choix, 50 % au départ), même à la butée de l'anneau.
 * En échange il court moins vite pendant la visée : elle s'arrête dès qu'il appuie sur R2 pour sprinter. Éteint au départ ; aide éteinte, c'est la seule courbe écrite pendant un match.
 */
internal object ViseeFoot { const val CLE = "viseeFoot2820"; const val JEU = "fc24"; const val COUP_MS = 300L; const val RESTE_MS = 2000L
    /** 28.3 : « faudrait augmenter le temps » : il choisit la durée, 6 s au départ au lieu de 3. */
    val DUREES = listOf(4, 6, 8, 10); const val CLE_DUREE = "viseeFootDuree2840"; @Volatile var duree = 4
    val FORCES = listOf(35, 50, 70, 100); const val CLE_FORCE = "viseeFootForce"; @Volatile var force = 50; private var r2 = false
    @Volatile var actif = false; @Volatile var pose = false; private var presse = 0L; private var tenue = false; private var arme = 0L; var dernier = 0L; var attend = false
    /** Où toute la force arrive : avant la butée de l'anneau (fonction pure, testée). */
    fun fond(niveau: Int) = if (niveau == 0) 60 else (niveau - 9).coerceIn(44, 60)
    /**
     * 30.7 : « il faut améliorer la souris ». La ligne droite va jusqu'à l'endroit où son pouce pousse vraiment. Rejouée sur ses 17 visées du 2 janvier : à 56 %, la force était bloquée au maximum 92 % du temps ; à 78 %, 41.
     * Stick à fond, la même force qu'avant ; un peu moins poussé, il dose : 50 à 70 au lieu de toujours 70.
     * 30.8 : « allonge-la au maximum » : 90 % avec son anneau, le plus loin qu'il atteint en poussant fort ; bloquée au maximum 7 % du temps (fonction pure, testée).
     */
    fun fondSouris(niveau: Int) = if (niveau == 0) 96 else (niveau + 25).coerceIn(80, 96)
    /** Une montée régulière sur toute la course (fonction pure, testée). */
    fun courbe(fond: Int, force: Int = 100, droite: Boolean = false): List<Pair<Int, Int>> { val r = arrayListOf(0 to 0); for ((u, y) in listOf(0.12f to 2, 0.27f to 10, 0.42f to 22, 0.57f to 38, 0.72f to 58, 0.86f to 80, 1f to 100)) r.add(maxOf(Math.round(fond * u), r.last().first + 1) to (if (droite) Math.round(100 * u) else y)); for (i in 1..3) r.add(fond + (100 - fond) * i / 3 to 100); return r.map { (x, y) -> x to if (y == 0) 0 else maxOf(1, Math.round(y * force / 100f)) } }
    /** R2 enfoncée pendant la visée : il sprinte, on rend la course tout de suite (fonction testée). */
    fun sprint(t: Long, v: Float) { val n = if (r2) v > 0.1f else v > 0.3f; if (n && !r2 && pose && t - arme > 200L) arme = 0L; r2 = n }
    /**
     * 31.0 : « il y a une baisse, j'ai pas compris pourquoi » : il courait à 70 % jusqu'à 10 s après sa passe. La visée s'arrête maintenant dès qu'il lâche le stick 0,15 s, s'il l'a poussé au moins 0,3 s depuis le coup de L2.
     * Un relâchement plus court, ou juste avant de viser, ne l'arrête pas (fonction testée).
     */
    const val POUSSE_MS = 300L; const val LACHE_MS = 150L; private var pousse = 0L; private var centre = 0L; private var vu = 0L
    fun relache(t: Long, r: Float) { if (!pose || arme == 0L) { pousse = 0L; centre = 0L; vu = t; return }; val dt = (t - vu).coerceIn(0L, 300L); vu = t
        if (r > 0.5f) pousse += dt; if (r >= CENTRE) { centre = 0L; return }; if (centre == 0L) centre = t; if (pousse >= POUSSE_MS && t - centre >= LACHE_MS) arme = 0L }
    const val CENTRE = 0.10f
    /** À chaque position de L2 : un petit coup arme la visée (fonction testée). */
    fun l2(t: Long, v: Float) { if (!tenue && v > 0.3f) { tenue = true; presse = t } else if (tenue && v < 0.1f) { tenue = false; if (t - presse < COUP_MS) arme = t } }
    /** Vrai : poser ; faux : rendre ; null : rien. On rend stick au centre ou à fond, jamais pendant qu'il place le viseur, 2 s de plus au plus (fonction testée). */
    fun voulu(t: Long, r: Float, fond: Int): Boolean? { if (arme == 0L) return if (pose) false else null; val d = t - arme; val fin = duree * 1000L
        if (!pose) { if (d < fin) return true; arme = 0L; return null }
        return if (d >= fin + RESTE_MS || d >= fin && (r < 0.10f || r * 100 >= fond)) false else null }
    fun rendue() { arme = 0L }
    fun vider() { arme = 0L; pousse = 0L; centre = 0L; vu = 0L; pose = false; tenue = false }
    fun agit(jeu: String) = actif && pose && jeu == JEU }
private fun MainActivity.vfP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireViseeFoot() { ViseeFoot.actif = vfP().getBoolean(ViseeFoot.CLE, false); ViseeFoot.duree = vfP().getInt(ViseeFoot.CLE_DUREE, 4).let { if (it in ViseeFoot.DUREES) it else 4 }; ViseeFoot.force = vfP().getInt(ViseeFoot.CLE_FORCE, 50).let { if (it in ViseeFoot.FORCES) it else 50 } }
private fun MainActivity.choisirForceFoot(n: Int) { val x = ViseeFoot; x.force = n; vfP().edit().putInt(x.CLE_FORCE, n).apply(); noterJournal("Réglage", "force de la visée FC 24", "$n %", false); toast("🎯 Stick à fond : $n % de la force"); rebuildKeepScroll() }
private fun MainActivity.choisirDureeFoot(n: Int) { val x = ViseeFoot; x.duree = n; vfP().edit().putInt(x.CLE_DUREE, n).apply(); noterJournal("Réglage", "durée de la visée FC 24", "$n s", false); toast("🎯 La visée dure $n secondes"); rebuildKeepScroll() }
private fun MainActivity.choisirViseeFoot(on: Boolean) { val x = ViseeFoot; if (on == x.actif) return; if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours) { toast("Lâche L2 et R2, puis recommence"); return }
    x.vider(); x.actif = on; vfP().edit().putBoolean(x.CLE, on).apply(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L); setStreams(modeFor(currentTab)); noterJournal("Réglage", "visée FC 24", if (on) "allumée" else "éteinte", false); toast(if (on) "🎯 Visée FC 24 allumée" else "Visée FC 24 éteinte"); rebuildKeepScroll() }
/** Aide éteinte seulement, à chaque position reçue. */
internal fun MainActivity.suiviViseeFoot() { val x = ViseeFoot; if (!x.actif && !x.pose) return; val t = System.currentTimeMillis(); val ici = jeuADegres() == x.JEU && DeclicSeul.stick(x.JEU, 0)
    if (ici && x.actif) { x.l2(t, gachetteVal[0]); x.sprint(t, gachetteVal[1]); x.relache(t, stickAmplitude[0]) } else x.rendue(); val w = x.voulu(t, stickAmplitude[0], x.fond(AnneauGauche.niveau))
    if (w != null && t - x.dernier >= 150L && scuf.ready && scuf.inactif() && !bancActif && !prechauffeEnCours && !jeuTousEnCours) { x.dernier = t; poserViseeFoot(w) }
    if (!x.attend && (w != null || x.pose)) { x.attend = true; main.postDelayed({ x.attend = false; suiviViseeFoot() }, 30L) } }
private fun MainActivity.poserViseeFoot(on: Boolean) { val x = ViseeFoot; val rg = vfP().getString("valeurStick_${scufProfile}_0", null)?.let { regleStickDe(it, 0) }; if (rg?.jeu == null) { x.vider(); return }
    x.pose = on; if (!on) x.rendue(); noterJournal("Stick gauche", "visée FC 24", if (on) "posée" else "rendue", true); ecritureEclair = true
    try { actionStickAppliquer(0, rg.action, raison = "visée FC 24", jeuId = rg.jeu.id, reglageId = rg.reglage?.id) } finally { ecritureEclair = false } }
/** Dans Jouer, pour FC 24. */
internal fun MainActivity.carteViseeFoot(): View { val x = ViseeFoot; val agit = SansAide.actif && DeclicSeul.stick(x.JEU, 0)
    return card(title("🎯 Visée des passes et des tirs"), chipRow(listOf("Éteinte", "Allumée"), if (x.actif) 1 else 0, ACCENT2) { choisirViseeFoot(it == 1) }, body("Stick à fond, il envoie"), chipRow(x.FORCES.map { "$it %" }, x.FORCES.indexOf(x.force), ACCENT) { choisirForceFoot(x.FORCES[it]) }, body("Elle dure"), chipRow(x.DUREES.map { "$it s" }, x.DUREES.indexOf(x.duree), ACCENT) { choisirDureeFoot(x.DUREES[it]) }, body((if (x.actif && !agit) "⚠ Elle n'agit que si l'aide pendant le jeu est éteinte.\n\n" else "") + "Donne un petit coup de L2, puis fais ta passe précise (R1 + Triangle) ou ton tir. Pendant ${x.duree} secondes, le stick gauche dose doucement. Un autre petit coup repart de zéro. " + (if (x.force == 100) "À fond, tu cours pareil" else "Tu cours moins vite pendant ce temps. Appuie sur R2 et ta course revient tout de suite"))) }
