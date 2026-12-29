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
    fun calme(t: Long): Int { if (!pose || en || retenue || t - fin < CALME_MS) return 0; pose = false; return 2 }
    fun vider() { en = false; pose = false; fin = 0L }
    /** 21.2 : la vitesse d'approche est revenue pendant ce geste ; la pose reprendra quand le stick rentrera. */
    fun relancer() { pose = false }
    /** 21.5 : la visée reprend là où elle en était. */
    fun reprendre(t: Long) { pose = true; fin = t }
    /** 22.0 : arc bandé, la pose ne finit pas toute seule. */
    var retenue = false
    /** 21.3 : depuis combien de temps le stick est poussé dans ce geste ; 0 : au centre. */
    fun duree(t: Long): Long = if (en) t - debut else 0L
    companion object { const val CALME_MS = 600L } }
/**
 * 21.2 : le deuxième geste continue-t-il dans le même sens que le premier ? Alors la visée était trop courte et il faut encore avancer : la vitesse d'approche revient. En sens inverse, la cible est dépassée : la courbe reste fine.
 * Sur ses visées dans Horizon : 516 corrections, dont 209 dans le même sens et 204 en sens inverse. Classe pure, testée.
 */
internal class SuiviSens { private var en = false; private var ux = 0f; private var uy = 0f; private var pic = 0f; private var ax = 0f; private var ay = 0f
    /** Vrai une seule fois, au départ d'un geste qui continue dans le même sens que le précédent. */
    fun suivre(x: Float, y: Float): Boolean { val r = kotlin.math.hypot(x, y)
        if (!en) { if (r < 0.16f) return false; en = true; ax = ux; ay = uy; pic = r; ux = x / r; uy = y / r; return ax * ux + ay * uy > 0.5f }
        if (r < 0.10f) { en = false; return false }; if (r > pic) { pic = r; ux = x / r; uy = y / r }; return false }
    fun vider() { en = false; ux = 0f; uy = 0f; pic = 0f }
    /** 21.5 : la visée s'arrête, le sens du dernier geste est gardé. */
    fun pause() { en = false }
    /** -1 : vers la gauche, 1 : vers la droite, 2 : vers le haut, -2 : vers le bas (21.6), 0 : rien. */
    val cote: Int get() = if (ux == 0f && uy == 0f) 0 else if (kotlin.math.abs(ux) > kotlin.math.abs(uy)) (if (ux < 0f) -1 else 1) else if (uy < 0f) -2 else 2 }
internal object EffetGyro { val sens = SuiviSens(); var relances = 0; var marche = 0; var toupies = 0; val arc = ArcBande(); var arcs = 0; val memoire = MemoireVisee(); var reprises = 0; var freins = 0
    /**
     * 21.3 : le frein du satellite. Une poussée courte s'arrête souvent trop tôt, une poussée longue dépasse : l'approche reste rapide 0,4 s, puis prend la vitesse normale jusqu'à ce que le stick rentre.
     * Rejoué sur 471 gestes dans Horizon, même mouvement du pouce : poussées de plus de 0,6 s, 72 % dépassaient de plus de 15 % avec la vitesse rapide, 44 % avec le frein. L'ordre part à 350 ms, la manette l'applique vers 400.
     */
    const val FREIN_MS = 350L
    /**
     * 21.8 : le ralentissement de la toupie (son idée) : si la poussée dure encore 0,4 s après le frein, la courbe fine prend la suite.
     * Rejoué sur ses 166 poussées de plus de 0,8 s dans Horizon : 31 % dépassent nettement au lieu de 40 (pareil dans les deux moitiés), trop courtes 10 % comme avant, 0,07 s de plus.
     */
    const val TOUPIE_MS = 400L
    fun ralentit(jeu: String?, pose: Boolean, duree: Long, marche: Int, cote: Int = 0) = marche == 1 && freine(jeu, pose, duree - TOUPIE_MS, cote)
    fun freine(jeu: String?, pose: Boolean, duree: Long, cote: Int = 0) = adapte && jeu !in CAMERA && !pose && duree >= FreinAppris.moment(jeu, cote)
     const val CLE = "effetGyro"; @Volatile var actif = false; val suivi = SuiviPose(); var poses = 0; var boucle = false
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
    /**
     * 21.0 : l'approche s'adapte à la force de la poussée. Ses premières approches dans Horizon (188) : petites et moyennes, trop courtes une fois sur deux ; grandes, dépassées 63 fois sur 100.
     * Le bas de la courbe garde sa vitesse, le haut est retenu (à 75 % de course, 67 % de force au lieu de 76), le maximum ne bouge pas. Même geste du pouce : grandes poussées 9 % plus loin qu'avant l'effet au lieu de 16.
     */
    const val CLE_ADAPTE = "effetGyroAdapte"; @Volatile var adapte = false; private val FORCES = listOf(1.15, 1.05, 1.0, 1.0, 0.93, 0.87, 0.88, 1.0)
    fun adapter(c: List<Pair<Int, Int>>): List<Pair<Int, Int>> = if (c.size != 11) c else c.mapIndexed { i, p -> if (i in 2..9) p.first to Math.round(p.second * FORCES[i - 2]).toInt() else p }
    /** La courbe d'approche de cette règle, adaptée ou non (fonction pure, testée). */
    fun approche(jeu: String?, regle: String?, zone: Int, cran: Int): List<Pair<Int, Int>> { val a = cranApproche(jeu, regle, cran); val c = Visee.courbe(zone, a); return if (adapte && a != cran) adapter(c) else c }
    fun cranPose(cran: Int) = (cran + 1).coerceAtMost(ViseeSeule.CRANS - 1)
    fun signature() = if (!actif) "" else if (adapte) "|ega" else "|eg"
}
private fun MainActivity.egP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireEffetGyro() { EffetGyro.actif = egP().getBoolean(EffetGyro.CLE, true); EffetGyro.adapte = egP().getBoolean(EffetGyro.CLE_ADAPTE, true); EffetGyro.suivi.vider(); EffetGyro.ou = -1; EffetGyro.base = null; lireFreinAppris(); lireGyroDur() }
private fun MainActivity.viseEnCours(jeu: String?): Boolean { if (jeu == null || SlowMotion.actif || DeclicSeul.stick(jeu, 1) || !EffetGyro.agit(jeu)) return false
    val tenue = if (jeu in EffetGyro.CAMERA) !gachetteTenue[0] && !gachetteTenue[1] else gachetteTenue[TripleCamera.VISEE[jeu] ?: return false]
    return Visee.precise && tenue && scuf.ready && !modePrudent() && !EnLigne.actif && !jeuTousEnCours && !bancActif }
/** Ce qui est écrit pour le stick droit sur ce profil, en ce moment. */
private fun MainActivity.courbeDroite(p: Int): ByteArray? = courbeEcrite(p, 1)
/** La règle en place est-elle la visée ? Sur le profil prêt d'une gâchette, c'est celle de cette gâchette. */
internal fun MainActivity.viseePosee(): Boolean { val r = (if (miroirActif()) TripleCamera.VISEE[jeuADegres()]?.let { egP().getString("sTient_${scufProfile}_${it}_1", null) } else egP().getString("valeurStick_${scufProfile}_1", null)); return r != null && r.substringAfter(":").substringBefore("__") == EffetGyro.technique(jeuADegres()) }

/** À chaque position reçue du stick droit. */
internal fun MainActivity.suiviEffetGyro(x: Float, y: Float) { val e = EffetGyro; val jeu = jeuADegres()
    if (!viseEnCours(jeu)) { finPose(); if (e.memoire.active && kotlin.math.hypot(x, y) >= 0.16f) { e.memoire.effacer(); e.sens.vider() }; return }
    e.suivi.retenue = arcTendu(jeu); reprendreVisee(jeu!!)
    apprendreFrein(jeu, x, y); val continue_ = e.sens.suivre(x, y); traiterPose(jeu, e.suivi.suivre(kotlin.math.hypot(x, y), System.currentTimeMillis()))
    if (continue_ && e.adapte && e.ou >= 0 && e.suivi.pose && !e.suivi.retenue) { e.suivi.relancer(); e.relances++; enregistrerEvenementRejeu("E:relance"); remettreApproche(true) }
    if (e.adapte && e.suivi.duree(System.currentTimeMillis()) > 0L) surveillerPose() }
/** 21.3 : la poussée dure, la vitesse normale remplace la rapide ; la courbe d'approche est gardée pour la suite. */
private fun MainActivity.freiner(jeu: String) { val e = EffetGyro; if (e.ou < 0) e.marche = 0
    if (e.ou >= 0 && e.ralentit(jeu, e.suivi.pose, e.suivi.duree(System.currentTimeMillis()), e.marche, e.sens.cote)) { e.marche = 2; val p = e.ou
        if (p == e.source && dernierEnvoi[cfgKey(0x63, p, 1)]?.contentEquals(e.base ?: return) != true) return
        e.toupies++; enregistrerEvenementRejeu("E:toupie"); ecrireProvisoire(p, 1, EnLigne.octets(DeclicVisee.pour(Visee.courbe(AntiRebond.zonePour(1, jeu), e.cranPose(ViseeSeule.cran(jeu))), jeu)), true); return }
    if (e.ou >= 0 || !e.freine(jeu, e.suivi.pose, e.suivi.duree(System.currentTimeMillis()), e.sens.cote) || !viseePosee()) return
    val p = miroirs.firstOrNull { it.actif }?.slot ?: scufProfile; val b = courbeDroite(p) ?: return; val d = EnLigne.octets(DeclicVisee.pour(Visee.courbe(AntiRebond.zonePour(1, jeu), ViseeSeule.cran(jeu)), jeu)); if (d.contentEquals(b)) return
    e.ou = p; e.source = scufProfile; e.base = b; e.freins++; e.marche = 1; enregistrerEvenementRejeu("E:frein"); ecrireProvisoire(p, 1, d, true) }
private fun MainActivity.traiterPose(jeu: String, etat: Int) { val e = EffetGyro
    if (etat == 2) { remettreApproche(); return }
    if (etat == 1) poserFin(jeu) }
internal fun MainActivity.poserFin(jeu: String) { val e = EffetGyro
    val p = miroirs.firstOrNull { it.actif }?.slot ?: scufProfile; val b = if (viseePosee()) courbeDroite(p) else null; if (b == null) { e.suivi.vider(); return }
    val dejaFine = GyroDur.de(jeu) == 0 && e.marche == 2 && e.ou == p && e.base?.contentEquals(b) == true   // 21.9 : le ralentissement a déjà posé cette courbe
    e.ou = p; e.source = scufProfile; e.base = b; e.poses++; e.marche = 0; if (dejaFine) { surveillerPose(); return }
    ecrireProvisoire(p, 1, EnLigne.octets(Visee.courbe(AntiRebond.zonePour(1, jeu), e.cranPose(ViseeSeule.cran(jeu))).let { c -> if (jeu in e.CAMERA && Acceleration.de(jeu, 3) > 0) Acceleration.courbe(Acceleration.de(jeu, 3))!! else if (jeu in e.CAMERA && DemiCourse.agit(jeu, 3)) DemiCourse.courbe(c) else if (jeu in e.CAMERA) c else if (e.suivi.retenue) ViseeLente.pour(c, jeu) else DeclicVisee.pour(c, jeu) }.let { c -> if (e.suivi.retenue) c else GyroDur.durcir(c, GyroDur.de(jeu)) }), true); surveillerPose() }
/** 22.0 : R2 tenue depuis une seconde : la courbe fine prend la place, même au milieu d'un geste. */
internal fun MainActivity.tendreArc() { val e = EffetGyro; val jeu = jeuADegres(); if (!arcTendu(jeu) || !viseEnCours(jeu) || !viseePosee()) return
    e.suivi.retenue = true; if (e.suivi.pose && e.ou >= 0) return; e.suivi.reprendre(System.currentTimeMillis()); e.arcs++; enregistrerEvenementRejeu("E:arc"); poserFin(jeu!!) }
/** La courbe d'approche revient, sauf si une autre règle a déjà pris sa place. */
private fun MainActivity.remettreApproche(vite: Boolean = false) { val e = EffetGyro; val p = e.ou; val b = e.base; e.ou = -1; e.base = null; if (p < 0 || b == null || !scuf.ready) return
    if (p == e.source && dernierEnvoi[cfgKey(0x63, p, 1)]?.contentEquals(b) != true) return
    ecrireProvisoire(p, 1, b, vite) }
private fun MainActivity.finPose() { val e = EffetGyro; val t = System.currentTimeMillis()
    if (e.adapte && (e.suivi.pose || e.suivi.duree(t) > 0L) && jeuADegres() !in e.CAMERA) { e.memoire.garder(t); surveillerPose() }
    e.suivi.vider(); if (e.memoire.valable(t)) e.sens.pause() else e.sens.vider(); FreinAppris.mesures.values.forEach { it.coupure() }; if (e.ou >= 0) remettreApproche() }
/** Un stick immobile n'envoie plus rien : le calme et la fin de la visée sont vérifiés aussi au temps. */
private fun MainActivity.surveillerPose() { val e = EffetGyro; if (e.boucle) return; e.boucle = true
    main.postDelayed({ e.boucle = false; if (e.memoire.valable(System.currentTimeMillis())) { val j = jeuADegres(); if (j != null && viseEnCours(j)) reprendreVisee(j); surveillerPose() }
        if (e.ou >= 0 || e.suivi.duree(System.currentTimeMillis()) > 0L) { val jeu = jeuADegres(); if (!viseEnCours(jeu)) finPose() else { e.suivi.retenue = arcTendu(jeu); traiterPose(jeu!!, e.suivi.calme(System.currentTimeMillis())); freiner(jeu); if (e.ou >= 0 || e.suivi.duree(System.currentTimeMillis()) > 0L) surveillerPose() } } }, 50L) }
internal fun detailEffetGyro(jeu: String) = if (EffetGyro.actif && jeu in EffetGyro.CAMERA) "Allumé : la caméra bouge comme avant, puis devient fine pour les petites retouches. Rien à activer dans le jeu" else if (EffetGyro.actif) "Allumé, ${if (EffetGyro.adapte) "adapté à ta poussée : rapide sur les petites et moyennes, retenu sur les grandes" else "approche rapide partout"}, puis fin pour poser${if (EffetGyro.adapte) " ; il reste rapide si tu continues dans le même sens${if (jeu in ArcBande.JEUX) ", reste fin arc bandé (R2 tenue 1 s)" else ""}, et freine à ${FreinAppris.texte(jeu)} (il apprend seul, ${FreinAppris.ecarts.keys.filter { it == jeu || it == FreinAppris.vertical(jeu) }.sorted().joinToString(", ") { FreinAppris.texteCotes(it) }.ifEmpty { "même frein dans les quatre directions" }})" else ""}. Rien à activer dans le jeu" else "Éteint : une seule vitesse en visant"
internal fun MainActivity.choisirEffetGyro() { val x = EffetGyro
    dialogue().setTitle("🎯 Effet gyroscope dans le stick").setSingleChoiceItems(arrayOf("Adapté à ta poussée\npetites et moyennes poussées rapides, grandes retenues pour moins dépasser ; elle ralentit en deux temps quand la poussée dure ; rapide si tu continues dans le même sens, fin si tu reviens en arrière", "Rapide partout\napproche rapide, puis fin à chaque correction", "Éteint\nune seule vitesse en visant"), if (!x.actif) 2 else if (x.adapte) 0 else 1) { d, i -> d.dismiss(); poserEffetGyro(i < 2, i == 0) }.setNegativeButton("Fermer", null).show() }
private fun MainActivity.poserEffetGyro(on: Boolean, adapte: Boolean) { if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }; if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2, puis recommence"); return }
    finPose(); val e = egP().edit().putBoolean(EffetGyro.CLE, on); if (on) { e.putBoolean(EffetGyro.CLE_ADAPTE, adapte); EffetGyro.adapte = adapte }; if (on && !Visee.precise) { Visee.precise = true; e.putBoolean(Visee.CLE_PRECISE, true) }; e.apply(); EffetGyro.actif = on
    val nom = if (!on) "éteint" else if (adapte) "adapté à la poussée" else "rapide partout"; oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L); noterJournal("Stick droit", "effet gyroscope", nom, false); toast("Effet gyroscope : $nom"); rebuildKeepScroll() }
