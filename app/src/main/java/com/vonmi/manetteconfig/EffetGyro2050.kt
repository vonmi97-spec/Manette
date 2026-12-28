package com.vonmi.manetteconfig

import android.content.Context

/**
 * 20.5 : l'effet du gyroscope dans le stick droit, dans tous les jeux où l'on vise, sans rien allumer dans le jeu (sa demande : « intègre-le dans les sticks »).
 * La manette n'envoie pas ses mouvements au téléphone : ce n'est pas le poignet qui vise. L'appli donne au pouce les deux temps du gyroscope : la première approche est plus rapide, les corrections qui suivent sont plus fines.
 * Mesuré sur 106 de ses visées dans Horizon : la première approche est trop courte 46 fois sur 100 et dépasse 35 fois ; les corrections dépassent 42 fois et sont trop courtes 38 fois. Entre les deux, le stick revient au centre 168 ms (médiane).
 * La courbe de pose s'écrit à ce moment-là, stick presque au centre ; l'approche revient après 0,6 s de calme ou à la fin de la visée. Jamais de zone écrite, aucun changement de profil.
 */
internal class SuiviPose { private var en = false; private var debut = 0L; private var fin = 0L; var pose = false; private set
    /** 1 : place à la pose, 2 : place à l'approche, 0 : rien (classe pure, testée). */
    fun suivre(r: Float, t: Long): Int { if (!en) { val c = calme(t); if (c != 0) return c; if (r >= 0.16f) { en = true; debut = t }; return 0 }
        if (r >= 0.10f) return 0; en = false; if (t - debut < 30L) return 0; fin = t; if (pose) return 0; pose = true; return 1 }
    fun calme(t: Long): Int { if (!pose || en || t - fin < CALME_MS) return 0; pose = false; return 2 }
    fun vider() { en = false; pose = false; fin = 0L }
    companion object { const val CALME_MS = 600L } }
internal object EffetGyro { const val CLE = "effetGyro"; const val BLOC = "99:1"; @Volatile var actif = false; val suivi = SuiviPose(); var poses = 0; var boucle = false
    /** Profil où la courbe de pose est écrite, -1 : aucun ; [base] : la courbe à y remettre. */
    var ou = -1; var base: ByteArray? = null; var source = -1
    /**
     * 20.6 : Kingdom Come 2 aussi (L2 y bande l'arc) : à fond, là où se choisit la direction d'attaque, la courbe est la même.
     * The Witcher 3 : l'arbalète et les bombes se visent avec R1, que l'appli ne voit pas. L'effet est donc sur la caméra, gâchettes lâchées : grands mouvements comme avant, puis les petites retouches prennent la courbe fine de la visée.
     */
    val CAMERA = setOf("w3"); val JEUX = TripleCamera.VISEE.keys + CAMERA
    /** La règle du stick droit que l'effet accompagne dans ce jeu (fonction pure, testée). */
    fun technique(jeu: String?) = if (jeu in CAMERA) "tq_camexploration" else "tq_camvisee"
    fun agit(jeu: String?) = actif && jeu != null && jeu in JEUX && !ViseeGyro.est(jeu)
    /** La visée elle-même : approche, deux crans plus rapide que la vitesse réglée toute seule ; les autres visées ne changent pas (fonction pure, testée). */
    fun cranApproche(jeu: String?, regle: String?, cran: Int) = if (agit(jeu) && regle?.substringAfter(":")?.substringBefore("__") == "tq_camvisee") (cran - 2).coerceAtLeast(ViseeGyro.MIN) else cran
    fun cranPose(cran: Int) = (cran + 1).coerceAtMost(ViseeSeule.CRANS - 1)
    fun signature() = if (actif) "|eg" else ""
}
private fun MainActivity.egP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireEffetGyro() { EffetGyro.actif = egP().getBoolean(EffetGyro.CLE, true); EffetGyro.suivi.vider(); EffetGyro.ou = -1; EffetGyro.base = null }
private fun MainActivity.viseEnCours(jeu: String?): Boolean { if (jeu == null || !EffetGyro.agit(jeu)) return false
    val tenue = if (jeu in EffetGyro.CAMERA) !gachetteTenue[0] && !gachetteTenue[1] else gachetteTenue[TripleCamera.VISEE[jeu] ?: return false]
    return Visee.precise && tenue && scuf.ready && !modePrudent() && !EnLigne.actif && !jeuTousEnCours && !bancActif }
/** Ce qui est écrit pour le stick droit sur ce profil, en ce moment. */
private fun MainActivity.courbeDroite(p: Int): ByteArray? = miroirs.firstOrNull { it.actif && it.slot == p }?.copie?.get(EffetGyro.BLOC) ?: if (p == scufProfile) dernierEnvoi[cfgKey(0x63, p, 1)]?.copyOf() else null
/** La règle en place est-elle la visée ? Sur le profil prêt d'une gâchette, c'est celle de cette gâchette. */
private fun MainActivity.viseePosee(): Boolean { val r = (if (miroirActif()) TripleCamera.VISEE[jeuADegres()]?.let { egP().getString("sTient_${scufProfile}_${it}_1", null) } else egP().getString("valeurStick_${scufProfile}_1", null)); return r != null && r.substringAfter(":").substringBefore("__") == EffetGyro.technique(jeuADegres()) }

/** À chaque position reçue du stick droit. */
internal fun MainActivity.suiviEffetGyro(x: Float, y: Float) { val e = EffetGyro; val jeu = jeuADegres()
    if (!viseEnCours(jeu)) { finPose(); return }
    traiterPose(jeu!!, e.suivi.suivre(kotlin.math.hypot(x, y), System.currentTimeMillis())) }
private fun MainActivity.traiterPose(jeu: String, etat: Int) { val e = EffetGyro
    if (etat == 2) { remettreApproche(); return }
    if (etat != 1) return
    val p = miroirs.firstOrNull { it.actif }?.slot ?: scufProfile; val b = if (viseePosee()) courbeDroite(p) else null; if (b == null) { e.suivi.vider(); return }
    e.ou = p; e.source = scufProfile; e.base = b; e.poses++
    envoyerBlocs(p, mapOf(e.BLOC to EnLigne.octets(Visee.courbe(AntiRebond.zonePour(1, jeu), e.cranPose(ViseeSeule.cran(jeu))))), rafalePossible()); surveillerPose() }
/** La courbe d'approche revient, sauf si une autre règle a déjà pris sa place. */
private fun MainActivity.remettreApproche() { val e = EffetGyro; val p = e.ou; val b = e.base; e.ou = -1; e.base = null; if (p < 0 || b == null || !scuf.ready) return
    if (p == e.source && dernierEnvoi[cfgKey(0x63, p, 1)]?.contentEquals(b) != true) return
    envoyerBlocs(p, mapOf(e.BLOC to b), rafalePossible()) }
private fun MainActivity.finPose() { val e = EffetGyro; e.suivi.vider(); if (e.ou >= 0) remettreApproche() }
/** Un stick immobile n'envoie plus rien : le calme et la fin de la visée sont vérifiés aussi au temps. */
private fun MainActivity.surveillerPose() { val e = EffetGyro; if (e.boucle) return; e.boucle = true
    main.postDelayed({ e.boucle = false; if (e.ou >= 0) { val jeu = jeuADegres(); if (!viseEnCours(jeu)) finPose() else { traiterPose(jeu!!, e.suivi.calme(System.currentTimeMillis())); if (e.ou >= 0) surveillerPose() } } }, 50L) }
internal fun detailEffetGyro(jeu: String) = if (EffetGyro.actif && jeu in EffetGyro.CAMERA) "Allumé : la caméra bouge comme avant, puis devient fine pour les petites retouches. Rien à activer dans le jeu" else if (EffetGyro.actif) "Allumé : en visant, rapide pour approcher, puis fin pour poser. Rien à activer dans le jeu" else "Éteint : une seule vitesse en visant"
internal fun MainActivity.basculerEffetGyro() { if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }; if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2, puis recommence"); return }
    val on = !EffetGyro.actif; finPose(); val e = egP().edit().putBoolean(EffetGyro.CLE, on); if (on && !Visee.precise) { Visee.precise = true; e.putBoolean(Visee.CLE_PRECISE, true) }; e.apply(); EffetGyro.actif = on
    oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L); noterJournal("Stick droit", "effet gyroscope", if (on) "allumé" else "éteint", false); toast(if (on) "Effet gyroscope allumé" else "Effet gyroscope éteint"); rebuildKeepScroll() }
