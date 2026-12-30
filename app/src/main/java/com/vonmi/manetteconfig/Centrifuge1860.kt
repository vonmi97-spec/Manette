package com.vonmi.manetteconfig

import android.content.Context

/**
 * 18.6 : force centrifuge du stick gauche (son idée), avec le lâcher lourd. Un stick qui tourne à fond est poussé vers le bord ; un stick qui revient tout droit est lâché.
 * Pendant le virage, la force reste entière jusqu'à 13° ; 1 s après la fin de la rotation (0,2 avant la 21.8), le lâcher lourd revient.
 * Calculé sur 458 min de FC 24 (3 459 virages, 2 021 lâchers après une course à fond), 40 ms de retard compris : virages où la force tombe sous 25 %, 12 % sans lâcher lourd, 21 avec, 16 avec les deux ;
 * lâcher : 98, 78 et 79 ms. En échange, environ 30 écritures de courbe de plus par minute. Jamais de zone écrite : la même zone et la même forme que l'arrêt net.
 * Stick droit : 72 virages en 246 min de caméra dans Dragon Age, à peine mieux avec elle : elle n'y est pas.
 */
internal class SuiviVirage {
    private val passe = ArrayDeque<Pair<Long, Double>>(); var dernier = 0L; private set; var actif = false; private set
    /** 1 : le virage commence, 2 : il est fini, 0 : rien (classe pure, testée). */
    fun suivre(x: Float, y: Float, aFond: Boolean, t: Long): Int {
        if (!aFond) { vider(); return 0 }
        val r = kotlin.math.hypot(x, y)
        if (r < AnneauGauche.course(COURSE)) passe.clear() else {
            val a = Math.toDegrees(kotlin.math.atan2(y, x).toDouble()); passe.addLast(t to a)
            while (t - passe.first().first > FENETRE_MS) passe.removeFirst()
            val e = kotlin.math.abs(a - passe.first().second); if (minOf(e, 360 - e) >= ANGLE) { dernier = t; if (!actif) { actif = true; return 1 } } }
        return fin(t) }
    fun fin(t: Long): Int { if (!actif || t - dernier < TENUE_MS) return 0; actif = false; return 2 }
    fun vider() { passe.clear(); actif = false }
    companion object { const val COURSE = 0.60f; const val FENETRE_MS = 60L; const val ANGLE = 15.0; 
        /** 21.8 : l'élan de la toupie (son idée) : 1 s au lieu de 0,2. Rejoué sur 397 min de FC 24 : courses coupées sans le vouloir, 2,36 par minute au lieu de 2,68, et un tiers d'écritures en moins ; 2K26 2,44 au lieu de 2,63 ; Dragon Age 1,58 au lieu de 1,82 ; arrêt 10 ms plus tard au plus (médiane). */
        const val TENUE_MS = 1000L }
}
internal object Centrifuge {
    const val REGLAGE = "tq_centrifuge"; const val RAISON = "virage à fond"; const val CLE = "centrifuge"
    @Volatile var actif = false; val suivi = SuiviVirage(); var avant: String? = null; var virages = 0; var boucle = false; var interrompue = false
    val COURBE = listOf(0 to 0, 8 to 1, 16 to 4, 25 to 12, 35 to 25, 43 to 50, 50 to 75, 56 to 98, 60 to 100, 80 to 100, 100 to 100)
    fun est(regle: String?) = regle?.substringAfter(":")?.substringBefore("__") == REGLAGE
    /** Elle n'agit que si le lâcher lourd est vraiment sur le stick (fonction pure, testée). */
    fun possible(enPlace: String?, lourd: Int): Boolean = LacherLourd.courbe(0, enPlace, lourd) != null
    fun signature(reglage: String?) = if (est(reglage)) "|cg" else ""
}
/** Mêmes objectif et forme que l'arrêt net : seule la courbe change. */
internal fun reglagesCentrifuge(): List<ReglageStick> = reglagesDoubleLarge().filter { "${it.jeu}:${it.id}" == DoubleLarge.arret(it.jeu) }.map { r ->
    ReglageStick(r.jeu, 0, Centrifuge.REGLAGE, "Technique — Force centrifuge (virage à fond)", r.base, ajuste = r.ajuste, regles = List(3) { "${r.jeu}:${Centrifuge.REGLAGE}" }, formes = r.formes, explicite = true, forme = r.forme) }

/** À chaque position reçue du stick gauche. */
internal fun MainActivity.suiviCentrifuge(x: Float, y: Float) { val c = Centrifuge
    if (!c.actif || LacherLourd.niveau == 0) return
    // Sur un profil prêt (L2 ou R2 tenue), rien : écrire obligerait à le quitter
    val libre = stickAFond[0] && scuf.ready && !modePrudent() && !jeuTousEnCours && !bancActif && !miroirActif()
    // 21.9 : L2 ou R2 pressée pendant l'élan : le lâcher lourd doit revenir dès qu'elle est relâchée, sinon il manquait jusqu'à la fin de la course
    if (!libre) { if (!stickAFond[0]) c.interrompue = false else if (c.suivi.actif) c.interrompue = true; c.suivi.vider(); return }
    if (c.interrompue) { c.interrompue = false; if (c.est(getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurStick_${scufProfile}_0", null))) c.avant?.let { passeDroit = true; demanderStick(0, it, "fin de virage") } }
    suiteVirage(c.suivi.suivre(x, y, true, System.currentTimeMillis())) }
private fun MainActivity.suiteVirage(etat: Int) { val c = Centrifuge
    val enPlace = getSharedPreferences("etat", Context.MODE_PRIVATE).takeIf { etat != 0 }?.getString("valeurStick_${scufProfile}_0", null)
    if (etat == 1) { if (!c.possible(enPlace, LacherLourd.niveau) && !(c.est(enPlace) && c.avant != null)) { c.suivi.vider(); return }
        if (!c.est(enPlace)) c.avant = enPlace   // sinon : nouveau virage avant que le lâcher lourd soit revenu
        c.virages++; passeDroit = true; demanderStick(0, "${enPlace!!.substringBefore(":")}:${c.REGLAGE}", c.RAISON); surveillerVirage() }
    else if (etat == 2) c.avant?.let { passeDroit = true; demanderStick(0, it, "fin de virage") } }
/** Un stick tenu sans bouger n'envoie plus rien : la fin du virage est vérifiée aussi au temps. */
private fun MainActivity.surveillerVirage() { val c = Centrifuge; if (c.boucle) return; c.boucle = true
    main.postDelayed({ c.boucle = false; if (c.suivi.actif && stickAFond[0]) { suiteVirage(c.suivi.fin(System.currentTimeMillis())); if (c.suivi.actif) surveillerVirage() } }, 60L) }
