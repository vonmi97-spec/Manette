package com.vonmi.manetteconfig

import android.content.Context

/*
 * 12.1 : le stick plus ferme et sans rebond, sans rien ajouter à la manette.
 * Anti-rebond : pendant que le stick est poussé à fond, sa zone morte ne sert à rien ; elle passe donc à 12 % à ce moment-là. Elle est déjà en place quand il est lâché et cache son dépassement du centre.
 * Stick calmé, la petite zone revient. Calculé sur 6 178 lâchers de ses parties : dépassements cachés, 52 → 92 % à gauche et 36 → 84 % à droite.
 * L'agrandissement est posé tout en bas, sur les trames : le reste de l'appli ne voit que la zone normale.
 */
/** Quand agrandir et quand rendre la zone (classe pure, testée). */
internal class SuiviRebond { var pose = false; private var tp = 0L; private var tm = 0L; private var tc = 0L
    /** 1 : agrandir, 2 : rendre, 0 : rien. */
    fun suivre(h: Float, t: Long): Int {
        if (h >= 0.85f) { tm = 0L; tc = 0L; if (tp == 0L) tp = t; if (!pose && t - tp >= POSE_MS) { pose = true; return 1 }; return 0 }
        tp = 0L; if (!pose) return 0
        if (h < 0.12f) { tm = 0L; if (tc == 0L) tc = t; if (t - tc >= CALME_MS) { vider(); return 2 } }
        else { tc = 0L; if (tm == 0L) tm = t; if (t - tm >= DOSE_MS) { vider(); return 2 } }   // il dose : la petite zone revient
        return 0 }
    fun vider() { pose = false; tp = 0L; tm = 0L; tc = 0L }
    companion object { const val POSE_MS = 60L; const val CALME_MS = 150L; const val DOSE_MS = 400L }
}

internal object AntiRebond {
    const val ZONE = 12; private const val ECRIRE = 0x12; private const val LIRE = 0x11
    val suivis = arrayOf(SuiviRebond(), SuiviRebond())
    /** Profil où la zone est agrandie, -1 : aucun ; zone normale de ce profil. */
    val profil = java.util.concurrent.atomic.AtomicIntegerArray(intArrayOf(-1, -1)); val normale = java.util.concurrent.atomic.AtomicIntegerArray(2)
    val renduA = LongArray(2); var poses = 0; @Volatile var actif = true
    val force = FloatArray(2); val jeton = IntArray(2)
    private fun v(b: ByteArray, i: Int) = b[i].toInt() and 0xFF
    /** Trame qui part : l'écriture de la zone d'un stick agrandi part avec la grande zone ; toutes les autres sont intactes (testée). */
    fun sortie(f: ByteArray): ByteArray { if (profil.get(0) < 0 && profil.get(1) < 0) return f; val p = ScufProtocol.parse(f)?.second ?: return f
        if (p.size < 6 || v(p, 0) != ECRIRE || v(p, 3) > 1 || profil.get(v(p, 3)) != v(p, 2)) return f
        val s = v(p, 3); val z = v(p, 4) * 256 + v(p, 5); normale.set(s, z); if (z >= ZONE) return f
        val q = p.copyOf(); q[4] = 0; q[5] = ZONE.toByte(); return ScufProtocol.frame(ScufProtocol.HDR_CMD, q) }
    /** Lecture qui arrive : la grande zone est rendue comme la normale (testée). */
    fun entree(p: ByteArray, demande: ByteArray?, t: Long): ByteArray { if (demande == null || demande.size < 4 || p.size < 5 || v(p, 0) != LIRE || v(p, 3) * 256 + v(p, 4) != ZONE) return p; val s = v(demande, 3); if (s > 1) return p
        if (profil.get(s) != v(demande, 2) && t - renduA[s] > 1500L) return p; val z = normale.get(s); val q = p.copyOf(); q[3] = (z shr 8).toByte(); q[4] = (z and 0xFF).toByte(); return q }
}
private fun MainActivity.frP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private const val SALE = "antiRebondSale"

/** À chaque position d'un stick. */
internal fun MainActivity.suiviRebond(s: Int, h: Float) { val x = AntiRebond; x.force[s] = h; val t = System.currentTimeMillis()
    val possible = x.actif && scuf.ready && !bancActif && !jeuTousEnCours && !modePrudent() && etapesEcriture == 0 && jeuADegres().let { it != null && it != "f1" }
    if (!possible) { if (x.suivis[s].pose) { x.suivis[s].vider(); rendreZone(s) }; return }
    when (x.suivis[s].suivre(h, t)) { 1 -> agrandirZone(s); 2 -> rendreZone(s) }
    // Stick immobile : la manette n'envoie plus rien, il faut revenir voir
    if (x.suivis[s].pose && h < 0.85f) { val j = ++x.jeton[s]; for (d in longArrayOf(170L, 420L)) main.postDelayed({ if (j == x.jeton[s] && x.suivis[s].pose && x.suivis[s].suivre(x.force[s], System.currentTimeMillis()) == 2) rendreZone(s) }, d) } else x.jeton[s]++ }

private fun MainActivity.agrandirZone(s: Int) { val x = AntiRebond; val pr = scufProfile; val d = donneesBloc(0x11, pr, s)
    if (d == null || d.size < 4 || miroirActif() || miroirEnConstruction()) { x.suivis[s].vider(); return }
    val z = (d[0].toInt() and 0xFF) * 256 + (d[1].toInt() and 0xFF); if (z >= x.ZONE) return
    x.normale.set(s, z); x.profil.set(s, pr); x.poses++; frP().edit().putInt("${SALE}_$s", pr * 1000 + z).apply()
    scuf.send(ScufProtocol.read(0x12, pr, s, *IntArray(d.size) { d[it].toInt() and 0xFF }), enTete = true) }

private fun MainActivity.rendreZone(s: Int) { val x = AntiRebond; val pr = x.profil.getAndSet(s, -1); if (pr < 0 || !scuf.ready) return; x.renduA[s] = System.currentTimeMillis()
    val d = donneesBloc(0x11, pr, s) ?: return; scuf.send(ScufProtocol.read(0x12, pr, s, *IntArray(d.size) { d[it].toInt() and 0xFF }), enTete = true)
    main.postDelayed({ if (x.profil.get(s) < 0) frP().edit().remove("${SALE}_$s").apply() }, 1000L) }

/** À la connexion : si la liaison a coupé pendant un stick à fond, la petite zone est remise. */
internal fun MainActivity.rebondConnexion() { val x = AntiRebond; val p = frP(); x.actif = p.getBoolean("antiRebond", true)
    for (s in 0..1) { x.suivis[s].vider(); x.jeton[s]++; val n = p.getInt("${SALE}_$s", -1); if (n < 0) { x.profil.set(s, -1); continue }
        x.normale.set(s, n % 1000); x.profil.set(s, n / 1000)
        fun remettre(essai: Int) { main.postDelayed({ if (scuf.ready && !x.suivis[s].pose && x.profil.get(s) >= 0) { if (donneesBloc(0x11, x.profil.get(s), s) != null) rendreZone(s) else if (essai < 10) remettre(essai + 1) } }, 1500L) }; remettre(0) } }

/** Fermeté : le même effet dans le jeu demande un peu plus de pouce, surtout au début, comme un ressort plus dur. Le maximum ne recule presque pas. */
internal object Fermete {
    val niveaux = IntArray(2); val NOMS = listOf("normal", "plus ferme", "très ferme", "ultra ferme", "maximum")   // 12.2 : deux niveaux de plus
    private val PARTS = listOf(null, doubleArrayOf(1.15, 1.10, 1.03), doubleArrayOf(1.30, 1.20, 1.05), doubleArrayOf(1.50, 1.28, 1.08), doubleArrayOf(1.75, 1.36, 1.10))
    /** Quart, moitié, trois quarts, maximum en demi-degrés, toujours dans l'ordre (fonction pure, testée). */
    fun adapter(d: Map<Int, Int>, niveau: Int): Map<Int, Int> { val p = PARTS.getOrNull(niveau) ?: return d; if (d.size != 4) return d
        val x = maxOf(d.getValue(98), minOf(43, d.getValue(98) + niveau)); val v = listOf(25, 50, 75).mapIndexed { i, k -> Math.round(d.getValue(k) * p[i]).toInt() }.toMutableList()
        v[2] = maxOf(d.getValue(75), minOf(v[2], x - 3)); v[1] = maxOf(d.getValue(50), minOf(v[1], v[2] - 3)); v[0] = maxOf(d.getValue(25), minOf(v[0], v[1] - 3)); return mapOf(25 to v[0], 50 to v[1], 75 to v[2], 98 to x) }
}
internal fun MainActivity.lireFermete() { val p = frP(); for (s in 0..1) Fermete.niveaux[s] = p.getInt("fermete_$s", 0).coerceIn(0, Fermete.NOMS.size - 1); AntiRebond.actif = p.getBoolean("antiRebond", true) }
internal fun detailFermete(): String = "Gauche ${Fermete.NOMS[Fermete.niveaux[0]]} · droit ${Fermete.NOMS[Fermete.niveaux[1]]} · anti-rebond ${if (AntiRebond.actif) "allumé" else "coupé"}"
internal fun MainActivity.choisirFermete() { val f = Fermete
    dialogue().setTitle("Fermeté et rebond des sticks").setItems(arrayOf("Stick gauche : ${f.NOMS[f.niveaux[0]]}", "Stick droit : ${f.NOMS[f.niveaux[1]]}", "Anti-rebond : ${if (AntiRebond.actif) "allumé" else "coupé"}. Le stick lâché ne repart plus à l'envers dans le jeu")) { _, i -> if (i < 2) choisirNiveau(i) else {
        val on = !AntiRebond.actif; frP().edit().putBoolean("antiRebond", on).apply(); AntiRebond.actif = on; for (s in 0..1) if (!on && AntiRebond.suivis[s].pose) { AntiRebond.suivis[s].vider(); rendreZone(s) }
        noterJournal("Sticks", "anti-rebond", if (on) "allumé" else "coupé", false); toast("Anti-rebond ${if (on) "allumé" else "coupé"}"); rebuildKeepScroll() } }.setNegativeButton("Fermer", null).show() }
private fun MainActivity.choisirNiveau(s: Int) { val f = Fermete; val jeu = jeuADegres(); val cote = if (s == 0) "gauche" else "droit"
    val ex = jeu?.let { j -> (degresBrut(j, s)?.takeIf { it.demis.isNotEmpty() } ?: DegresFoot.tous(j, s).firstOrNull { it.demis.isNotEmpty() })?.let { HauteurSticks.selonHauteur(it, j, s) } }
    val aides = listOf("comme maintenant", "un peu plus de pouce pour le même effet", "nettement plus de pouce, surtout au début", "le début demande moitié plus de pouce, la fin monte plus vite", "le plus dur : presque tout l'effet arrive à la fin de la course")
    dialogue().setTitle("Stick $cote : fermeté" + (ex?.let { "\n${it.nom}" } ?: "")).setSingleChoiceItems(f.NOMS.mapIndexed { i, n -> "${n.replaceFirstChar { it.uppercase() }}\n${aides[i]}" + (ex?.let { p -> "\n" + f.adapter(p.demis, i).values.joinToString(" · ") { CourseSticks.texteDegres(it) } } ?: "") }.toTypedArray(), f.niveaux[s]) { d, i -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
        frP().edit().putInt("fermete_$s", i).apply(); f.niveaux[s] = i; main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal("Stick $cote", "fermeté", f.NOMS[i], false); toast("Stick $cote : ${f.NOMS[i]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
