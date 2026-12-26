package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 10.8 : centre des sticks, mesuré en jouant. Deux choses ensemble : où le stick se repose, et de combien il dépasse le centre quand il est lâché d'un coup. La zone morte proposée couvre les deux au plus juste.
 * Mesuré sur ses parties : repos à 2 ou 3 % dans 95 % des cas ; dépassement de 4 % à gauche et 6 % à droite une fois sur deux, pendant 30 à 40 ms. Rien ne change sans accord.
 */
internal class MesureCentre {
    /** Nombre de repos et de lâchers, par % de course. */
    val repos = IntArray(61); val rebonds = IntArray(61); var neuf = 0
    private var ax = 0f; private var ay = 0f; private var at = -1L
    private var ph = -1f; private var px = 0f; private var py = 0f; private var pt = 0L
    private var etape = 0; private var t0 = 0L; private var ux = 0f; private var uy = 0f; private var m = 0f
    private fun i(a: Float) = Math.round(a * 100f).coerceIn(0, 60)
    fun noter(x: Float, y: Float, t: Long) {
        val h = kotlin.math.hypot(x, y)
        // Repos : immobile de 0,4 à 5 s près du centre
        if (at < 0L) { ax = x; ay = y; at = t }
        else if (kotlin.math.hypot(x - ax, y - ay) > 0.013f) { val a = kotlin.math.hypot(ax, ay); if (t - at in 400L..5000L && a < 0.25f) { repos[i(a)]++; neuf++ }; ax = x; ay = y; at = t }
        // Lâcher : 1 il revient, 2 il a passé le centre, 3 il s'est calmé. S'il repart, c'était un geste : pas compté
        if (etape == 3) { if (t - t0 >= 150L) { rebonds[i(m)]++; neuf++; etape = 0 } else if (h > 0.12f) etape = 0 }
        if (etape == 2) { m = maxOf(m, h); if (h < 0.03f) { etape = if (t - t0 <= 120L) 3 else 0; t0 = t } else if (t - t0 > 120L) etape = 0 }
        if (etape == 1) { val o = -(x * ux + y * uy); if (t - t0 > 120L) etape = 0 else if (h < 0.15f || o > 0f) { m = maxOf(0f, o); t0 = t; etape = if (h < 0.03f) 3 else 2 } }
        if (ph >= 0.6f && h < 0.6f && t - pt < 100L) { etape = 1; t0 = pt; ux = px / ph; uy = py / ph }
        ph = h; px = x; py = y; pt = t
    }
    fun ecrire(): String = listOf(repos, rebonds).joinToString("|") { h -> h.indices.filter { h[it] > 0 }.joinToString(",") { "$it:${h[it]}" } }
    fun lire(s: String?) { val p = s?.split("|") ?: return
        for ((k, h) in listOf(repos, rebonds).withIndex()) p.getOrNull(k)?.split(",")?.forEach { val z = it.split(":"); val j = z[0].toIntOrNull(); val n = z.getOrNull(1)?.toIntOrNull(); if (j != null && n != null && j in 0..60) h[j] = n } }
}

internal object CentreSticks {
    const val ASSEZ = 100; val mesures = arrayOfNulls<MesureCentre>(2)
    fun quantile(h: IntArray, p: Double): Int { val s = h.sum() * p; var c = 0; for (i in h.indices) { c += h[i]; if (c > s) return i }; return 60 }
    fun pret(m: MesureCentre) = m.repos.sum() >= ASSEZ && m.rebonds.sum() >= ASSEZ
    /** Au-dessus de 95 % des repos (+ 1 point) et de la moitié des dépassements, de 3 à 8 % (fonction pure, testée). */
    fun zone(m: MesureCentre): Int = maxOf(quantile(m.repos, 0.95) + 1, quantile(m.rebonds, 0.5)).coerceIn(3, 8)
    /** Un point d'écart est dans le bruit de la mesure (fonction pure, testée). */
    fun propose(zone: Int, actuelle: Int, refusee: Int): Boolean = kotlin.math.abs(zone - actuelle) >= 2 && (refusee < 0 || kotlin.math.abs(zone - refusee) >= 2)
}
private fun MainActivity.ceP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun MainActivity.mesureCentre(s: Int): MesureCentre = CentreSticks.mesures[s] ?: MesureCentre().also { it.lire(ceP().getString("centreMes_$s", null)); CentreSticks.mesures[s] = it }
internal fun MainActivity.suiviCentre(s: Int, x: Float, y: Float) { if (bancActif) return; val m = mesureCentre(s); m.noter(x, y, System.currentTimeMillis()); if (m.neuf >= 20) { m.neuf = 0; ceP().edit().putString("centreMes_$s", m.ecrire()).apply() } }

/** Zone acceptée pour ce stick, dans tous les jeux sauf la F1 (la direction et les rapports gardent les leurs). */
internal fun MainActivity.zoneCentre(s: Int, jeu: String?): Int? = if (jeu == "f1") null else ceP().getInt("centreZone_$s", -1).takeIf { it in 3..8 }
private fun MainActivity.poserCentre(s: Int, z: Int?) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    val e = ceP().edit(); if (z == null) e.remove("centreZone_$s") else e.putInt("centreZone_$s", z).remove("centreNon_$s"); e.apply()
    main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
    noterJournal(if (s == 0) "Stick gauche" else "Stick droit", "centre", if (z == null) "zone du jeu remise" else "zone $z %", false); rebuildKeepScroll()
}
internal fun MainActivity.cartesCentre(jeu: String): List<View> = if (jeu == "f1" || !scuf.ready) emptyList() else (0..1).mapNotNull { s ->
    val m = mesureCentre(s); if (AntiRebond.niveaux.get(s) > 0 || !CentreSticks.pret(m) || cfg[cfgKey(0x11, scufProfile, s)] == null) return@mapNotNull null
    val z = CentreSticks.zone(m); val la = zone16(0x11, s, 0); if (!CentreSticks.propose(z, la, ceP().getInt("centreNon_$s", -1))) return@mapNotNull null
    card(title("🎯 Centre du stick ${if (s == 0) "gauche" else "droit"}"),
        body("Zone morte proposée : $z %. Maintenant : $la %.\n" + (if (z < la) "Le stick répond plus tôt, sans bouger tout seul." else "Le stick rebondit moins à l'envers quand tu le lâches ; il répond un tout petit peu plus tard.") + "\nDans tous tes jeux, sauf la F1.").apply { maxLines = 6 },
        button("Appliquer") { poserCentre(s, z); toast("Centre réglé à $z %") }, button("Non") { ceP().edit().putInt("centreNon_$s", z).apply(); rebuildKeepScroll() }) }
/** Dans Jouer, seulement quand une zone mesurée est en place : pour revenir en arrière. */
internal fun MainActivity.detailCentre(jeu: String): String? = (0..1).mapNotNull { s -> zoneCentre(s, jeu)?.let { "${if (s == 0) "gauche" else "droit"} $it %" } }.takeIf { it.isNotEmpty() }?.joinToString(" · ")
internal fun MainActivity.choisirCentre(jeu: String) { val l = (0..1).filter { zoneCentre(it, jeu) != null }
    dialogue().setTitle("Centre des sticks").setItems(l.map { "Remettre la zone du jeu : stick ${if (it == 0) "gauche" else "droit"}" }.toTypedArray()) { _, i -> poserCentre(l[i], null) }.setNegativeButton("Fermer", null).show() }
internal fun MainActivity.texteCentre(): String = "Centre des sticks : " + (0..1).joinToString(" · ") { s -> val m = mesureCentre(s); val x = CentreSticks
    "${if (s == 0) "gauche" else "droit"} : ${m.repos.sum()} repos, ${m.rebonds.sum()} lâchers sur ${x.ASSEZ}" + (if (x.pret(m)) ", repos sous ${x.quantile(m.repos, 0.95)} %, dépassement ${x.quantile(m.rebonds, 0.5)} % (3 sur 4 sous ${x.quantile(m.rebonds, 0.75)} %), zone calculée ${x.zone(m)} %" else "") + ", zone acceptée ${ceP().getInt("centreZone_$s", -1).let { if (it < 0) "aucune" else "$it %" }}" }
