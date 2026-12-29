package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 24.3 : le slow motion (son idée). L2 tenue à fond, il vise comme d'habitude ; il la relâche un peu, vers la moitié, et les sticks passent au ralenti ; il la renfonce, ils reprennent leur vitesse.
 * Pas « L2 à fond = ralenti » : sur 441 visées dans Horizon, L2 est à fond dans 79 sur 100 et 64 % du temps, il aurait été au ralenti presque toujours. Relâchée vers la moitié pendant 0,15 s : 6 visées sur 100 sans le vouloir.
 * La demi-course de L2 est nécessaire : elle garde toute la force à la moitié de la course, sinon le jeu quitterait la visée.
 * Pas de ralenti au lâcher du pouce : rejoué, le viseur filait 19 % plus loin après le lâcher (48 et plus une fois sur quatre), alors qu'il dépasse déjà sa cible une fois sur deux.
 */
internal class SuiviSlow { var en = false; private set; private var profond = false; private var sous = 0L
    /** 1 : le ralenti commence, 2 : il finit, 0 : rien (classe pure, testée). [v] : course de L2, de 0 à 1. */
    fun suivre(v: Float, t: Long): Int { if (v < LACHEE) { profond = false; sous = 0L; return finir() }
        if (v >= FOND) profond = true
        if (en) return if (v >= SORTIE) finir() else 0
        if (!profond || v > ENTREE) { sous = 0L; return 0 }; if (sous == 0L) sous = t; return verifier(t) }
    /** Un doigt immobile n'envoie plus rien : le temps passé est vérifié à part. */
    fun verifier(t: Long): Int { if (en || sous == 0L || t - sous < TENUE_MS) return 0; en = true; return 1 }
    private fun finir(): Int { sous = 0L; if (!en) return 0; en = false; return 2 }
    fun vider() { en = false; profond = false; sous = 0L }
    companion object { const val FOND = 0.85f; const val ENTREE = 0.62f; const val SORTIE = 0.72f; const val LACHEE = 0.20f; const val TENUE_MS = 140L } }
internal object SlowMotion { const val CLE = "slowMotion"; const val CLE_FORCE = "slowMotionForce"; val suivi = SuiviSlow()
    val JEUX: Set<String> = TripleCamera.VISEE.filterValues { it == 0 }.keys - "kcd2"
    val MODES = listOf("éteint", "stick droit", "les deux sticks"); val FORCES = listOf(50, 33, 25, 15); val NOMS = listOf("moitié de la vitesse", "un tiers de la vitesse", "un quart de la vitesse", "presque arrêté")
    /** Le stick gauche ne descend pas sous 40 % : plus bas, le personnage peut ne plus marcher. */
    const val MARCHE = 40
    @Volatile var mode = 1; @Volatile var force = 1; var fois = 0; var boucle = false; val ou = intArrayOf(-1, -1); val regle = arrayOfNulls<ByteArray>(2); var refaites = 0
    val actif: Boolean get() = ou.any { it >= 0 }
    fun part(side: Int, n: Int = force): Int = FORCES[n.coerceIn(0, 3)].let { if (side == 0) maxOf(it, MARCHE) else it }
    /** La même courbe, toutes ses forces réduites ; null : ce n'est pas une courbe (fonction pure, testée). */
    fun ralentir(b: ByteArray, part: Int): ByteArray? { val n = b.getOrNull(0)?.toInt() ?: return null; if (n < 3 || b.size < 1 + 2 * n) return null
        return b.copyOf().also { for (i in 0 until n) { val y = it[2 + 2 * i].toInt() and 0xFF; if (y > 0) it[2 + 2 * i] = maxOf(1, Math.round(y * part / 100f)).toByte() } } }
    /** L2 garde-t-elle toute sa force à la moitié ? (fonction pure, testée) */
    fun l2Prete(jeu: String?) = DemiCourse.agit(jeu, 0) && Vitesses.de(jeu, 1) <= Vitesses.NORMALE }
private fun MainActivity.smP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireSlowMotion() { val x = SlowMotion; x.mode = smP().getInt(x.CLE, 1).coerceIn(0, 2); x.force = smP().getInt(x.CLE_FORCE, 1).coerceIn(0, 3); x.suivi.vider(); x.ou.fill(-1) }
private fun MainActivity.slowPossible(): Boolean { val j = jeuADegres(); return SlowMotion.mode > 0 && j != null && !DeclicSeul.stick(j, 1) && j in SlowMotion.JEUX && SlowMotion.l2Prete(j) && gachetteEstLongue(0) && scuf.ready && !modePrudent() && !EnLigne.actif && !jeuTousEnCours && !bancActif }
/** La courbe que ce profil doit porter, sans le ralenti. */
private fun MainActivity.sansSlow(p: Int, s: Int): ByteArray? = miroirs.firstOrNull { it.slot == p }?.copie?.get("99:$s") ?: dernierEnvoi[cfgKey(0x63, p, s)]?.copyOf()
/** À chaque position de L2. */
internal fun MainActivity.suiviSlowMotion(v: Float) { val x = SlowMotion; if (!slowPossible()) { x.suivi.vider(); if (x.actif) finSlow(); return }
    when (x.suivi.suivre(v, System.currentTimeMillis())) { 1 -> debutSlow(); 2 -> finSlow() }; if (!x.suivi.en && v in SuiviSlow.LACHEE..SuiviSlow.ENTREE) main.postDelayed({ if (slowPossible() && x.suivi.verifier(System.currentTimeMillis()) == 1) debutSlow() }, SuiviSlow.TENUE_MS + 10L) }
private fun MainActivity.debutSlow() { val x = SlowMotion; x.fois++; x.refaites = 0
    // Les autres effets du stick droit s'effacent : leur fin aurait remis la vitesse normale en plein ralenti
    EffetGyro.ou = -1; EffetGyro.base = null; EffetGyro.suivi.vider(); for (s in 0..1) { TirSansSecousse.episodes[s].ou = -1; PoseSport.cotes[s].ou = -1; PoseSport.cotes[s].base = null }
    enregistrerEvenementRejeu("E:slow"); for (s in (if (x.mode == 2) listOf(1, 0) else listOf(1))) poserSlow(s); surveillerSlow() }
private fun MainActivity.poserSlow(s: Int) { val x = SlowMotion; val p = miroirs.firstOrNull { it.actif }?.slot ?: scufProfile; val b = sansSlow(p, s) ?: return; val d = x.ralentir(b, x.part(s)) ?: return
    x.ou[s] = p; x.regle[s] = b; ecrireProvisoire(p, s, d, true) }
private fun MainActivity.finSlow() { val x = SlowMotion; if (!x.actif) return; enregistrerEvenementRejeu("E:slowfin")
    for (s in 1 downTo 0) { val p = x.ou[s]; if (p < 0) continue; x.ou[s] = -1; x.regle[s] = null; if (scuf.ready) sansSlow(p, s)?.let { ecrireProvisoire(p, s, it, true) } } }
/** Une règle ou un changement de profil a pu remettre la vitesse normale : le ralenti se repose, quatre fois au plus. */
private fun MainActivity.surveillerSlow() { val x = SlowMotion; if (x.boucle) return; x.boucle = true
    main.postDelayed({ x.boucle = false; if (x.actif) { if (!slowPossible() || !x.suivi.en) { x.suivi.vider(); finSlow() } else { val p = miroirs.firstOrNull { it.actif }?.slot ?: scufProfile
        for (s in 0..1) { val o = x.ou[s]; if (o < 0) continue; if (o != p) { if (x.refaites < 4) { x.refaites++; x.ou[s] = -1; sansSlow(o, s)?.let { ecrireProvisoire(o, s, it, false) }; poserSlow(s) } } else if (sansSlow(o, s)?.contentEquals(x.regle[s]) == false && x.refaites < 4) { x.refaites++; poserSlow(s) } }
        surveillerSlow() } } }, 80L) }
internal fun MainActivity.ligneSlowMotion(jeu: String): View { val x = SlowMotion; val pret = x.l2Prete(jeu)
    return ligne("🐌", "Slow motion : ${x.MODES[x.mode]}" + (if (x.mode > 0) ", ${x.NOMS[x.force]}" else ""), if (x.mode == 0) "Éteint" else if (!pret) "⚠ Touche ici pour le préparer : il faut la demi-course de L2" else if (!gachetteEstLongue(0)) "⚠ Mets l'interrupteur de L2 au dos sur longue" else "En visant, relâche L2 jusqu'à la moitié : ralenti. Renfonce-la : vitesse normale") { choisirSlowMotion(jeu) } }
private fun MainActivity.choisirSlowMotion(jeu: String) { val x = SlowMotion
    dialogue().setTitle("🐌 Slow motion").setItems(arrayOf("Éteint", "Visée : le stick droit ralentit", "Complet : les deux sticks ralentissent", "Force : ${x.NOMS[x.force]}")) { _, i ->
        if (i == 3) dialogue().setTitle("🐌 Force du ralenti").setSingleChoiceItems(Array(4) { "${it + 1} · ${x.NOMS[it]}" }, x.force) { d, n -> d.dismiss(); x.force = n; smP().edit().putInt(x.CLE_FORCE, n).apply(); noterJournal("Sticks", "slow motion, force", x.NOMS[n], false); toast("Slow motion : ${x.NOMS[n]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show()
        else { if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2, puis recommence"); return@setItems }; if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setItems }
            x.mode = i; smP().edit().putInt(x.CLE, i).apply(); noterJournal("Sticks", "slow motion", x.MODES[i], false)
            if (i > 0 && !DemiCourse.agit(jeu, 0)) basculerDemiCourse(jeu, 0); if (i > 0 && Vitesses.de(jeu, 1) > Vitesses.NORMALE) toast("Mets aussi la vitesse de L2 à 7 ou plus rapide") else toast("Slow motion : ${x.MODES[i]}"); rebuildKeepScroll() } }.setNegativeButton("Fermer", null).show() }
