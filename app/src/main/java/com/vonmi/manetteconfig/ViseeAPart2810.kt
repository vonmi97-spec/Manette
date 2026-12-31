package com.vonmi.manetteconfig

import android.content.Context

/*
 * 28.1 : « la visée à part, faut l'améliorer aussi », « elle fonctionne mais c'est pas assez précis ». Quand la gâchette de visée est tenue, le stick droit prend une courbe plus longue à doser.
 * Rejoué sur ses 1032 visées d'Horizon : pouce calme, la caméra bouge de 2,7 au lieu de 4,4 ; course pour doser 42 au lieu de 30 ; grands gestes en visant 160 ms au lieu de 106.
 * La courbe ne change que quand le stick est au centre : 37 % des visées commencent stick déjà poussé, et la caméra sauterait. Elle est en place pour 9 gestes de visée sur 10. Même chose pour la rendre.
 * Avec l'aide éteinte, c'est la seule courbe écrite pendant le jeu, et seulement s'il l'a allumée. Éteinte au départ.
 */
internal object ViseeAPart { const val CLE = "viseeAPart2810"; @Volatile var actif = false; @Volatile var enVisee = false; var presse = 0L; var lache = 0L; var tenue = false; var dernier = 0L; var attend = false
    val JEUX = TripleCamera.VISEE.keys - "kcd2"; const val CENTRE = 0.10f; const val ABANDON_MS = 1500L; const val ECART_MS = 200L
    /** R2 sert aussi à frapper dans Dragon Age : il faut la tenir plus longtemps. */
    fun delai(gachette: Int) = if (gachette == 1) 300L else 60L
    /** Vrai : poser la courbe de visée ; faux : rendre la caméra ; null : rien (fonction pure, testée). */
    fun voulu(en: Boolean, tenue: Boolean, depuis: Long, r: Float, delai: Long): Boolean? = if (!en && tenue && depuis >= delai && r < CENTRE) true else if (en && !tenue && (r < CENTRE || depuis >= ABANDON_MS)) false else null
    /** La courbe quand la visée est posée (28.1). */
    fun pose(jeu: String) = actif && enVisee && jeu in JEUX }
private fun MainActivity.vaP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireViseeAPart() { ViseeAPart.actif = vaP().getBoolean(ViseeAPart.CLE, false) }
internal fun MainActivity.choisirViseeAPart(on: Boolean) { val x = ViseeAPart; if (on == x.actif) return; if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours) { toast("Lâche L2 et R2, puis recommence"); return }
    x.actif = on; x.enVisee = false; vaP().edit().putBoolean(x.CLE, on).apply(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L); setStreams(modeFor(currentTab)); noterJournal("Réglage", "visée à part", if (on) "allumée" else "éteinte", false); toast(if (on) "🎯 Visée à part allumée" else "Visée à part éteinte"); rebuildKeepScroll() }
/** Quand rien d'autre n'écrit pendant le jeu (aide éteinte), à chaque position reçue. */
internal fun MainActivity.suiviViseeAPart() { val x = ViseeAPart; if (!x.actif && !x.enVisee) return; val jeu = jeuADegres() ?: return; val g = TripleCamera.VISEE[jeu]
    val t = System.currentTimeMillis(); val v = if (g != null && x.actif && jeu in x.JEUX && DeclicSeul.stick(jeu, 1)) gachetteVal[g] else 0f; val n = if (x.tenue) v >= 0.10f else v > 0.15f; if (n != x.tenue) { x.tenue = n; if (n) x.presse = t else x.lache = t }
    val w = x.voulu(x.enVisee, n, t - (if (n) x.presse else x.lache), stickAmplitude[1], x.delai(g ?: 0))
    if (w != null && t - x.dernier >= x.ECART_MS && scuf.ready && scuf.inactif() && !bancActif && !prechauffeEnCours && !jeuTousEnCours) { x.dernier = t; poserViseeAPart(w) }
    // La manette n'envoie rien quand plus rien ne bouge : on regarde encore tant qu'un changement est attendu
    if (!x.attend && n != x.enVisee) { x.attend = true; main.postDelayed({ x.attend = false; suiviViseeAPart() }, 30L) } }
private fun MainActivity.poserViseeAPart(on: Boolean) { val x = ViseeAPart; val rg = vaP().getString("valeurStick_${scufProfile}_1", null)?.let { regleStickDe(it, 1) } ?: return; if (rg.jeu == null) return
    x.enVisee = on; noterJournal("Stick droit", "visée à part", if (on) "posée" else "rendue", true); ecritureEclair = true
    try { actionStickAppliquer(1, rg.action, raison = "visée à part", jeuId = rg.jeu.id, reglageId = rg.reglage?.id) } finally { ecritureEclair = false } }
