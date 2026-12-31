package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 28.2 : « je voudrais un système de visée pour FC 24 ». La passe précise (R1 + Triangle) et le tir précis se placent avec le stick gauche, et sa courbe de course passe de rien à tout en quelques pour cent.
 * Un petit coup de L2 (moins de 0,3 s) rend le stick gauche progressif pendant 3 s. L'appli ne voit pas R1 ni Triangle ; tenir L2 mettrait de l'effet dans la passe.
 * Sur 251 minutes de ses matchs, un appui aussi court arrive une fois toutes les 25 minutes ; la protection de balle, L2 tenue, ne déclenche rien.
 * À fond, la force reste entière, anneau compris : sa course ne ralentit pas. Éteint au départ ; aide éteinte, c'est la seule courbe écrite pendant un match.
 */
internal object ViseeFoot { const val CLE = "viseeFoot2820"; const val JEU = "fc24"; const val COUP_MS = 300L; const val DUREE_MS = 3000L; const val MAX_MS = 5000L
    @Volatile var actif = false; @Volatile var pose = false; private var presse = 0L; private var tenue = false; private var arme = 0L; var dernier = 0L; var attend = false
    /** Où toute la force arrive : avant la butée de l'anneau (fonction pure, testée). */
    fun fond(niveau: Int) = if (niveau == 0) 60 else (niveau - 9).coerceIn(44, 60)
    /** Une montée régulière sur toute la course (fonction pure, testée). */
    fun courbe(fond: Int): List<Pair<Int, Int>> { val r = arrayListOf(0 to 0); for ((u, y) in listOf(0.12f to 2, 0.27f to 10, 0.42f to 22, 0.57f to 38, 0.72f to 58, 0.86f to 80, 1f to 100)) r.add(maxOf(Math.round(fond * u), r.last().first + 1) to y); for (i in 1..3) r.add(fond + (100 - fond) * i / 3 to 100); return r }
    /** À chaque position de L2 : un petit coup arme la visée (fonction testée). */
    fun l2(t: Long, v: Float) { if (!tenue && v > 0.3f) { tenue = true; presse = t } else if (tenue && v < 0.1f) { tenue = false; if (t - presse < COUP_MS) arme = t } }
    /** Vrai : poser ; faux : rendre ; null : rien. On rend stick au centre ou à fond, jamais pendant qu'il place le viseur, 5 s au plus (fonction testée). */
    fun voulu(t: Long, r: Float, fond: Int): Boolean? { if (arme == 0L) return if (pose) false else null; val d = t - arme
        if (!pose) { if (d < DUREE_MS) return true; arme = 0L; return null }
        return if (d >= MAX_MS || d >= DUREE_MS && (r < 0.10f || r * 100 >= fond)) false else null }
    fun rendue() { arme = 0L }
    fun vider() { arme = 0L; pose = false; tenue = false }
    fun agit(jeu: String) = actif && pose && jeu == JEU }
private fun MainActivity.vfP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireViseeFoot() { ViseeFoot.actif = vfP().getBoolean(ViseeFoot.CLE, false) }
private fun MainActivity.choisirViseeFoot(on: Boolean) { val x = ViseeFoot; if (on == x.actif) return; if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours) { toast("Lâche L2 et R2, puis recommence"); return }
    x.vider(); x.actif = on; vfP().edit().putBoolean(x.CLE, on).apply(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L); setStreams(modeFor(currentTab)); noterJournal("Réglage", "visée FC 24", if (on) "allumée" else "éteinte", false); toast(if (on) "🎯 Visée FC 24 allumée" else "Visée FC 24 éteinte"); rebuildKeepScroll() }
/** Aide éteinte seulement, à chaque position reçue. */
internal fun MainActivity.suiviViseeFoot() { val x = ViseeFoot; if (!x.actif && !x.pose) return; val t = System.currentTimeMillis(); val ici = jeuADegres() == x.JEU && DeclicSeul.stick(x.JEU, 0)
    if (ici && x.actif) x.l2(t, gachetteVal[0]) else x.rendue(); val w = x.voulu(t, stickAmplitude[0], x.fond(AnneauGauche.niveau))
    if (w != null && t - x.dernier >= 150L && scuf.ready && scuf.inactif() && !bancActif && !prechauffeEnCours && !jeuTousEnCours) { x.dernier = t; poserViseeFoot(w) }
    if (!x.attend && (w != null || x.pose)) { x.attend = true; main.postDelayed({ x.attend = false; suiviViseeFoot() }, 30L) } }
private fun MainActivity.poserViseeFoot(on: Boolean) { val x = ViseeFoot; val rg = vfP().getString("valeurStick_${scufProfile}_0", null)?.let { regleStickDe(it, 0) }; if (rg?.jeu == null) { x.vider(); return }
    x.pose = on; if (!on) x.rendue(); noterJournal("Stick gauche", "visée FC 24", if (on) "posée" else "rendue", true); ecritureEclair = true
    try { actionStickAppliquer(0, rg.action, raison = "visée FC 24", jeuId = rg.jeu.id, reglageId = rg.reglage?.id) } finally { ecritureEclair = false } }
/** Dans Jouer, pour FC 24. */
internal fun MainActivity.carteViseeFoot(): View { val x = ViseeFoot; val agit = SansAide.actif && DeclicSeul.stick(x.JEU, 0)
    return card(title("🎯 Visée des passes et des tirs"), chipRow(listOf("Éteinte", "Allumée"), if (x.actif) 1 else 0, ACCENT2) { choisirViseeFoot(it == 1) }, body((if (x.actif && !agit) "⚠ Elle n'agit que si l'aide pendant le jeu est éteinte.\n\n" else "") + "Donne un petit coup de L2, puis fais ta passe précise (R1 + Triangle) ou ton tir. Pendant 3 secondes, le stick gauche dose doucement. À fond, tu cours pareil")) }
