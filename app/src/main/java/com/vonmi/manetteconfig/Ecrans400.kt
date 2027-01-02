package com.vonmi.manetteconfig

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/*
 * 4.0 : quatre écrans pour jouer (Jouer, Mes jeux, Courbes, Bilan) et un cinquième, Avancé, où tout le reste est rangé.
 */
internal const val ONGLET_JEUX = 4
internal const val ONGLET_MES_STICKS = 30   // 15.3
internal const val ONGLET_MES_GACHETTES = 31
internal const val ONGLET_COURBES = 9
internal const val ONGLET_BILAN = 10
internal const val ONGLET_AVANCE = 11
internal const val ONGLET_ZONES = 12
internal const val ONGLET_SANTE = 13   // 4.1

internal class Principal(val onglet: Int, val icone: String, val nom: String)
internal val PRINCIPAUX = listOf(Principal(0, "🎮", "Jouer"), Principal(ONGLET_JEUX, "🕹️", "Mes jeux"), Principal(ONGLET_COURBES, "📈", "Courbes"), Principal(ONGLET_BILAN, "📊", "Bilan"), Principal(ONGLET_AVANCE, "⚙️", "Avancé"))

/** Écran principal auquel appartient un onglet : lui-même, ou Avancé (fonction pure, testée). */
internal fun principalDe(onglet: Int): Int = if (PRINCIPAUX.any { it.onglet == onglet }) onglet else if (onglet == ONGLET_SOIR || onglet == ONGLET_LIVRE || onglet == ONGLET_TROPHEES || onglet == ONGLET_SESSION || onglet == ONGLET_JEUX_PSN || onglet == ONGLET_QUETES || surJouer(onglet)) 0 else ONGLET_AVANCE   // 5.8

/** Barre du bas : les écrans principaux. */
internal fun MainActivity.remplirBarreBas(bar: LinearLayout) {
    bar.removeAllViews()
    val ici = principalDe(currentTab)
    for (p in PRINCIPAUX) bar.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; minimumHeight = dp(52)
        val choisi = p.onglet == ici
        addView(texte(p.icone, 18f, TEXT).apply { gravity = Gravity.CENTER; alpha = if (choisi) 1f else 0.55f })
        addView(texte(p.nom, 11f, if (choisi) ACCENT else MUTED, choisi).apply { gravity = Gravity.CENTER; maxLines = 1 })
        contentDescription = p.nom
        setOnClickListener { showTab(p.onglet) }
    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
}

/** 5.30 : seule la F1 a besoin de L2 en course longue ; ailleurs c'est R2 qui compte. Avant, L2 courte déclenchait l'alerte à tort (fonction pure, testée). */
internal fun coursesGenantes(jeu: String, l2Courte: Boolean, r2Courte: Boolean): Boolean = r2Courte || jeu == "f1" && l2Courte
/** 5.31 : NBA 2K26 seulement. L2 s'y lâche en 74 ms en course courte, 105 en longue (parties du 21 et du 22/12/2026) ; dans Dragon Age, aucun écart (23/12) (fonction pure, testée). */
internal fun conseilL2(jeu: String, l2Longue: Boolean): Boolean = jeu == "nba2k26" && l2Longue

/** Une ligne d'état : ✔ ou ⚠, puis ce qu'il faut savoir. */
private fun MainActivity.etat(ok: Boolean, t: String): TextView = texte((if (ok) "✔  " else "⚠  ") + t, 14f, if (ok) TEXT else CouleursSections.ALERTE).apply { setPadding(0, dp(4), 0, dp(4)) }

/** Jeux où une gâchette courte enlève une fonction. */
internal fun courseLongueUtile(jeu: String): String? = when (jeu) {
    "f1" -> "le frein et l'accélérateur ne se dosent presque plus"
    in FlecheNette.JEUX -> "le lâcher net de R2 est inactif"
    else -> null
}

/** Jouer : la manette, le jeu, et ce qui est prêt ou non. */
internal fun MainActivity.buildJouer() {
    content.addView(carteManette(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(if (paysage()) 74 else 96)).apply { topMargin = dp(if (paysage()) 6 else 34); bottomMargin = dp(10) })
    carteAttente()?.let { content.addView(it) }   // 13.2
    val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) }
    if (g == null) {
        banniereMaj()?.let { content.addView(it) }   // 5.28
        content.addView(card(title("À quoi joues-tu ?"), body("Touche ton jeu : l'appli règle toute la manette sur le profil 1.")))
        // 5.4.2 : sans jeu actif ni manette, les trophées et le livre restent accessibles
        content.addView(ligne("🗓️", "La session du soir", "Dis ton temps, je prépare quoi faire") { showTab(ONGLET_SESSION) })
        content.addView(ligne("🏆", "Mes trophées", if (jetonsGardes() == null) "Relie ton compte PlayStation, puis choisis ton jeu" else "Le prochain à faire, dans chaque jeu") { Trophees.jeu = null; showTab(ONGLET_TROPHEES) })
        content.addView(ligne("🎮", "Mon compte PlayStation", "Tous mes jeux, mon temps de jeu, mes trophées") { ouvrirJeuxPsn() })   // 5.11
        content.addView(ligne("📜", "Quêtes secondaires", "Toutes, à cocher, dans tes 7 jeux d'aventure") { showTab(ONGLET_QUETES) })   // 5.16
        content.addView(ligne("📕", "Livre des techniques", "Les gestes de tes ${JEUX_REGLAGE.size} jeux") { showTab(ONGLET_LIVRE) })
        content.addView(grilleJeux())
        return
    }
    banniereMaj()?.let { content.addView(it) }   // 5.28
    val v = arrayListOf<View>(title("${g.emoji} ${g.nom}")); val soucis = ArrayList<View>()   // 5.28 : une ligne si tout va bien, le détail seulement s'il y a un souci
    if (!scuf.ready) soucis.add(etat(false, "Manette non connectée. Règle tout quand même : ce sera appliqué à la connexion")) else {
        if (!(scufActive == null || scufActive == 0 || miroirActif())) soucis.add(etat(false, "La manette est sur le profil ${(scufActive ?: 0) + 1} : passe sur le profil 1"))
        if (jeuTousEnCours) soucis.add(etat(false, "Réglage en cours, laisse la manette posée"))
        val conseils = conseilsCourse(g.id); conseils.forEach { soucis.add(etat(false, it)) }   // 9.8
        if (conseils.isEmpty()) courseLongueUtile(g.id)?.let { perte -> if (coursesGenantes(g.id, echellesGachettes[0].courte, echellesGachettes[1].courte)) soucis.add(etat(false, "Gâchette en course courte : $perte")) }
    }
    if (soucis.isEmpty()) v.add(etat(true, "Tout est prêt, tu peux jouer")) else v.addAll(soucis)
    if (touchesVerifiees()) v.add(etat(true, "Tes touches choisies sont bien dans la manette"))   // 15.2
    if (scuf.ready && conseilL2(g.id, echellesGachettes[0].longue)) v.add(body("L2 est en course longue. En course courte (interrupteur au dos), tu la lâches plus vite."))   // 5.30
    v.add(button("Changer de jeu") { showTab(ONGLET_JEUX) }); content.addView(card(*v.toTypedArray()))
    content.addView(carteTroisReglages(g))   // 24.6
    content.addView(carteSourisPro())   // 31.6
    if (g.id == "fc24") content.addView(carteViseeGauche())   // 31.5
    carteViseeSouple(g.id)?.let { content.addView(it) }   // 28.0
    carteSouris(g.id)?.let { content.addView(it) }   // 30.6
    content.addView(carteReaction(g))   // 31.3
    content.addView(carteLigneGachette(g))   // 31.8
    content.addView(ligneSansAide())   // 27.3
    if (g.id == AstucesVoix.JEU) content.addView(ligneAstucesVoix())   // 27.5
    if (g.id in GuideVoix.JEUX) content.addView(vueGuideVoix(g.id))   // 27.9
    if (g.id in MonPlan.JEUX) ligneMonPlan(g.id)?.let { content.addView(it) }   // 29.5
    if (g.id == "fc24") ligneMonPlan(MonPlan.BUTEUR)?.let { content.addView(it) }   // 30.2
    if (g.id == "fc24") ligneMonPlan(MonPlan.TITRES)?.let { content.addView(it) }   // 29.9
    if (g.id == "nba2k26") ligneMonPlan(MonPlan.AILIER)?.let { content.addView(it) }   // 30.0
    if (g.id == "w3") ligneMonPlan(MonPlan.SUIVI_W3)?.let { content.addView(it) }   // 30.2
    if (g.id == "w3") ligneMonPlan(MonPlan.GERALT)?.let { content.addView(it) }   // 30.1
    if (g.id in CeQuiReste.JEUX) ligneCeQuiReste(g.id)?.let { content.addView(it) }   // 28.7
    if (g.id in GyroDur.JEUX) content.addView(ligneGyroDur(g.id))   // 26.2 : toujours visible
    if (g.id == TirAPart.JEU) content.addView(carteTirAnneau())   // 27.0
    // 24.7 : le jeu, les trois boutons, ce qui demande une réponse ; tout le reste est replié en trois rubriques
    carteControle()?.let { content.addView(it) }; carteClicsSticks()?.let { content.addView(it) }; cartePalettesManquantes(g)?.let { content.addView(it) }; carteTrio()?.let { content.addView(it) }   // 15.2
    if (photoScufEnCours()) content.addView(carteRetrouverTouche()) else cartePalettesAilleurs()?.let { content.addView(it) }   // 6.9, 8.1
    val test = testAveugle()   // 5.3
    if (test != null) content.addView(card(title("🎰 Test à l'aveugle en cours"), body(if (test.fini) "Le résultat est prêt." else "Manche ${test.notes.size + 1} sur ${test.ordre.length}. Joue, puis note-la."), button(if (test.fini) "Voir le résultat" else "Noter la manche") { showTab(ONGLET_COURBES) }))
    if (EnLigne.actif) vueEnLigne(g.id)?.let { content.addView(it) }   // 13.5 ; 22.3 : éteint, il est dans Avancé
    if (touchesEnPause()) lignePause()   // 22.3 : sinon dans « Mes gâchettes »
    val propositions = ArrayList<View>(cartesMonPouce(g.id)); propositions.addAll(cartesCentre(g.id))   // 10.1, 10.8
    val prets = SurMesure.cibles(g.id).filter { c -> SurMesure.pret(mesuresDe(c.cle), c.courbe, c.fixe) && pointsAcceptes(c.jeu, c.cle.substringAfter(":")) == null }
    if (prets.isNotEmpty() && test == null) propositions.add(card(title("📈 Une courbe pour ton pouce est prête"), body(prets.joinToString("\n") { "${it.nom} : environ ${SurMesure.gain(mesuresDe(it.cle), it.courbe, it.fixe)} % de tremblement en moins" }), button("Voir") { showTab(ONGLET_COURBES) }))
    val fins = ArrayList<View>(propositions)
    fins.add(ligneAnneau())   // 26.7 : toujours visible ; 27.1 : en F1 aussi
    fins.add(ligneMesDeclics(g.id))   // 25.5 : tous les déclics ensemble
    fins.add(ligneMesVitesses(g.id))   // 22.7
    if (Acceleration.possible(g.id)) fins.add(ligneAcceleration(g.id))   // 23.7
    if (g.id in SlowMotion.JEUX && !DeclicSeul.stick(g.id, 1)) fins.add(ligneSlowMotion(g.id))   // 24.3
    fins.add(ligneEffetGyro(g.id))   // 21.1 ; 22.3 : le tir sans secousse reste dans « Mes sticks »
    fins.add(ligne("✨", titreSymbiose(), detailSymbiose()) { choisirSymbiose() })   // 9.4
    fins.add(ligne("🕹️", "Mes sticks", "Altitude, longitude, latitude, fermeté, hauteur, centre") { showTab(ONGLET_MES_STICKS) })
    fins.add(ligne("🎚️", "Mes gâchettes", "L2 et R2 : course, fermeté, rebond") { showTab(ONGLET_MES_GACHETTES) })
    content.addView(repliable(titreFins(propositions.size), fins, false, cle = "jouer_fins"))
    content.addView(repliable("🔀 Mes touches", listOf(ligne("🔀", "L2 et R2 : mes techniques", resumeTouches(reglesT2(0).size, reglesT2(1).size, reglesT2(2).size)) { vueTouches = 0; showTab(1) },   // 6.8
        ligne("🔧", "Réparer les touches", "L2, R2 ou les palettes ne répondent plus ? Un appui. Si ça ne suffit pas : Avancé, Rebrancher sans débrancher") { reparerTouches() }), false, cle = "jouer_touches"))   // 10.6
    val (acquis, total) = avanceLivre(g.id); val suite = arrayListOf<View>(carteCeSoir(g.id))   // 5.2
    suite.add(ligne("🏆", "Mes trophées", resumeTrophees(g.id)) { Trophees.jeu = null; showTab(ONGLET_TROPHEES) })
    if (g.id in Quetes.JEUX) suite.add(ligne("📜", "Quêtes secondaires", "${avanceQuetes(g.id)} cochées") { ouvrirQuetes(g.id) })
    suite.add(ligne("📕", "Livre des techniques", "$acquis sur $total") { showTab(ONGLET_LIVRE) })
    content.addView(repliable(if (g.id in Quetes.JEUX) "🏆 Ce soir, trophées et quêtes" else "🏆 Ce soir et trophées", suite, false, cle = "jouer_suite"))
}
/** 24.7 : le titre de la rubrique repliée annonce ce qui attend dedans (fonction pure, testée). */
internal fun titreFins(propositions: Int): String = "🎛️ Affiner mes réglages" + (if (propositions == 0) "" else if (propositions == 1) " · 1 proposition" else " · $propositions propositions")

/** 15.3 : l'accueil et ses deux écrans de réglages (fonction pure, testée). */
internal fun surJouer(onglet: Int): Boolean = onglet == 0 || onglet == ONGLET_MES_STICKS || onglet == ONGLET_MES_GACHETTES
private fun MainActivity.sansJeu(): Boolean { if (JEUX_REGLAGE.any { jeuReglageActif(it, 0) }) return false; content.addView(card(title("Aucun jeu actif"), body("Choisis d'abord ton jeu."), button("Mes jeux") { showTab(ONGLET_JEUX) })); return true }
/** Tout ce qui règle les sticks, du début à la fin de la course. */
internal fun MainActivity.buildMesSticks() { if (sansJeu()) return; val g = JEUX_REGLAGE.first { jeuReglageActif(it, 0) }; val f1 = g.id == "f1"
    if (!f1) content.addView(ligne("🧭", "Les trois réglages trouvés pour toi", detailTrio()) { ouvrirTrio() })   // 15.2
    for (i in 2..3) content.addView(ligne("🕹️", titreCourse(i), detailCourse(i)) { choisirCourse(i) })   // 8.6
    if (!f1) { content.addView(ligne("⛰️", "Altitude : le début", detailAltitude()) { choisirAltitude() })   // 14.8
        content.addView(ligne("🌐", "Longitude : le milieu", detailLongitude()) { choisirLongitude() })   // 14.7
        content.addView(ligne("📐", "Latitude : la fin", detailLatitude()) { choisirLatitude() })   // 13.4
        content.addView(ligne("↔️", "Amplitude : la distance", detailAmplitudeS()) { choisirAmplitudeS() }) }   // 17.5
    if (g.id in TripleCamera.VISEE && !(SansAide.actif && DeclicSeul.stick(g.id, 1))) content.addView(ligne("🎯", "Stick droit : la visée à part", detailVisee()) { choisirVisee() })   // 15.4
    for (i in listOf(0, 3)) { content.addView(ligneVitesse(g.id, i)); content.addView(ligneDemiCourse(g.id, if (i == 0) 2 else 3)) }   // 22.7, 22.8
    if (g.id in TripleCamera.VISEE) content.addView(ligneVitesseVisee(g.id))   // 22.5
    content.addView(ligneEffetGyro(g.id))   // 20.5, 21.1
    content.addView(ligneSansSecousse(g.id))   // 21.7
    if (g.id in PoseSport.GAUCHE && g.id !in PoseSport.JEUX) content.addView(ligne("🎯", "Effet en deux temps, stick gauche", detailPoseSport(g.id)) { basculerPoseSport() })   // 20.7
    if (g.id in ViseeGyro.JEUX) content.addView(ligne("🌀", "Viser avec le vrai gyroscope", detailViseeGyro(g.id)) { basculerViseeGyro(g.id) })   // 20.4
    if (g.id in ViseeTir.JEUX) content.addView(ligne("🔥", "Stick droit : la visée pendant le tir", detailViseeTir()) { choisirViseeTir() })   // 15.8
    if (g.id == TirAPart.JEU) content.addView(ligneVitesseTir())   // 23.4
    if (g.id == TirAPart.JEU) content.addView(ligne("🏀", "Stick droit : le tir à part", detailTirAPart()) { choisirTirAPart() })   // 15.7
    if (g.id == TirAPart.JEU && TirAPart.niveau != TirAPart.ETEINT) content.addView(ligne("🏃", "Le tir à part, avec une gâchette", TirAPart.NOMS_GACHETTES[TirAPart.gachettes].replaceFirstChar { it.uppercase() }) { choisirTirGachettes() })   // 15.9
    if (g.id == TirAPart.JEU) content.addView(ligne("⛹️", "Stick droit : les dribbles en deux temps", detailDribbleDeux()) { choisirDribbleDeux() })   // 16.5
    if (g.id in VolantAPart.JEUX) content.addView(ligne("🚗", "Stick gauche : le volant à part", detailVolantAPart()) { choisirVolantAPart() })   // 15.9
    if (g.id != "f1" && g.id in DegresFoot.JEUX) content.addView(ligne("🛞", "SGL : stick gauche à glissement limité", detailSgl()) { basculerSgl() })   // 18.0
    if (ArretNet.regle(g.id, 0) != null) content.addView(ligne("🏋️", "Stick gauche : le lâcher lourd", detailLacherLourd(0)) { choisirLacherLourd(0) })   // 17.8
    val cam = ArretNet.regle(g.id, 1)?.endsWith(ArretNet.REGLAGE_CAMERA) == true; if (g.id == TirAPart.JEU) content.addView(ligne("🏋️", "Stick droit : le lâcher lourd", detailLacherNba()) { choisirLacherNba() }) else if (!f1) content.addView(ligne("🏋️", "Stick droit : le lâcher lourd", if (cam) detailLacherLourd(1) else ailleurs(ArretNet.CAMERA)) { if (cam) choisirLacherLourd(1) else toast(ailleurs(ArretNet.CAMERA)) })   // 17.9
    if (g.id in DegresFoot.JEUX) content.addView(ligne("🆕", "Préréglages des sticks", detailPresetsNeufs(g.id)) { choisirPresetsNeufs(g.id) })   // 17.6
    content.addView(ligne("🧱", "Fermeté et rebond", detailFermeteSticks()) { choisirFermete(0..3) })   // 12.1
    detailCentre(g.id)?.let { d -> content.addView(ligne("⚪", "Centre", d) { choisirCentre(g.id) }) }   // 10.8
    content.addView(ligne("📏", "Hauteur", detailHauteurs()) { choisirHauteurs() })   // 10.9
    content.addView(ligne("👁️", "Mes degrés en direct", "Mon pouce : ${avancePouce(g.id)}") { ouvrirDegresEnDirect() })   // 10.1
}
private fun MainActivity.lignePause() {
    content.addView(ligne(if (touchesEnPause()) "▶️" else "⏸", if (touchesEnPause()) "Touches de L2 et R2 en pause" else "Mettre L2 et R2 en pause", if (touchesEnPause()) "Tout est normal. Touche ici pour les remettre." else "L2 et R2 redeviennent normales, tes réglages sont gardés") { pauseTouches() })   // 8.1
}
internal fun MainActivity.buildMesGachettes() { if (sansJeu()) return
    JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) }?.let { g -> for (i in 1..2) { content.addView(ligneVitesse(g.id, i)); content.addView(ligneDemiCourse(g.id, i - 1)) } }   // 22.7, 22.9
    lignePause()   // 22.3
    for (i in 0..1) content.addView(ligne("🎚️", titreCourse(i), detailCourse(i)) { choisirCourse(i) })   // 8.6
    content.addView(ligne("🧱", "Fermeté et rebond", detailFermeteG() + "\n" + detailRebondG()) { choisirFermete(4..7) })   // 12.4, 12.8
    val jeuR2 = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) }?.id
    // 18.3 : une ligne qui ne sert pas dans ce jeu reste visible et dit pourquoi
    val lourdL2 = jeuR2 != null && jeuR2 in LacherL2.JEUX; content.addView(ligne("🏋️", "L2 : le lâcher lourd", if (lourdL2) detailLacherL2() else ailleurs(LacherL2.JEUX)) { if (lourdL2) basculerLacherL2() else toast(ailleurs(LacherL2.JEUX)) })   // 18.8
    val lourdR2 = jeuR2 != null && FlecheNette.active(jeuR2); content.addView(ligne("🏋️", "R2 : le lâcher lourd", if (lourdR2) detailLacherLourd(2) else ailleurs(FlecheNette.JEUX)) { if (lourdR2) choisirLacherLourd(2) else toast(ailleurs(FlecheNette.JEUX)) })   // 17.9
    val unSeul = JEUX_CACHE_GACHETTES - "f1" + "fc24"; val ici = jeuR2 != null && jeuR2 in unSeul; content.addView(ligne("⚡", "L2 et R2 en un seul changement", if (ici) detailPalettesPretes() else ailleurs(unSeul)) { if (ici) basculerPalettesPretes() else toast(ailleurs(unSeul)) })   // 18.1
    content.addView(ligne("↔️", "Amplitude", detailAmplitude()) { choisirAmplitude() })   // 17.5
    content.addView(ligne("🪜", "Course en deux étages", detailDeuxEtages()) { choisirDeuxEtages() })   // 17.3
}

/** « Pas dans ce jeu. Marche dans : FC 24, Horizon… » (fonction pure, testée). */
internal fun ailleurs(jeux: Collection<String>): String = if (jeux.size > 5) "Pas dans ce jeu. Marche dans tes jeux d'aventure" + (if ("fc24" in jeux) " et dans FC 24" else "") else "Pas dans ce jeu. Marche dans : " + JEUX_REGLAGE.filter { it.id in jeux }.joinToString(", ") { it.nom }
private fun MainActivity.grilleJeux(): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    JEUX_REGLAGE.chunked(if (paysage()) 5 else 2).forEach { rang ->
        addView(LinearLayout(this@grilleJeux).apply {
            orientation = LinearLayout.HORIZONTAL
            rang.forEachIndexed { i, g -> addView(grandeCase(g.emoji, g.nom, null, rounded(CARD, dp(10).toFloat())) {
                if (jeuTousEnCours) toast("Patiente : un jeu est en train de se régler") else { jeuSurTousProfils(g, true); if (!scuf.ready) showTab(0) }
            }, LinearLayout.LayoutParams(0, dp(96), 1f).apply { if (i > 0) marginStart = dp(10) }) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
    }
}

/** Courbes : celles du jeu actif qui se dosent, et la proposition sur mesure. */
internal fun MainActivity.buildCourbes() {
    val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) }
    if (g == null) { content.addView(card(title("Aucun jeu actif"), body("Active un jeu pour voir ses courbes."), button("Mes jeux") { showTab(ONGLET_JEUX) })); return }
    testAveugle()?.let { content.addView(carteAveugle(it)); return }   // 5.3 : rien d'autre, pour ne pas trahir la courbe
    val l = SurMesure.cibles(g.id)
    content.addView(card(title("${g.emoji} ${g.nom}"), body(if (l.isEmpty()) "Dans ce jeu, avec tes options actuelles, aucune courbe ne se règle sur mesure."
        else "L'appli regarde où ton pouce se pose quand tu doses, puis te propose une courbe plus calme à cet endroit. Rien ne change sans ton accord, et jamais pendant une partie. Les tirs, les gestes et l'arrêt net ne sont pas concernés.")))
    carteProposerAveugle(g)?.let { content.addView(it) }   // 5.3
    carteOrVivant(g)?.let { content.addView(it) }   // 4.9
    carteBoutonsRapides(g)?.let { content.addView(it) }   // 4.1
    for (c in l) content.addView(carteSurMesure(c))
}

/** Bilan : les fichiers de la partie, puis ce que l'appli en a mesuré. */
internal fun MainActivity.buildBilan() {
    content.addView(card(title("📤 Envoyer ma partie"), *journalViews().toTypedArray()))
    content.addView(card(title("📊 Ma partie"), body(bilanAppliTexte())))
    content.addView(card(title("🎯 Mes gestes"), body(texteCoach()), body(texteGachettes572())))
}

/** Avancé : tout ce qui ne sert pas à chaque partie. */
internal fun MainActivity.buildAvance() {
    content.addView(ligne("🔌", "Rebrancher sans débrancher", "« Réparer les touches » ne suffit pas ? La manette se relance en 6 secondes") { rebrancherSansDebrancher() })   // 20.2
    JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) }?.let { g -> if (!EnLigne.actif) vueEnLigne(g.id)?.let { content.addView(it) }; content.addView(ligneMonReglage(g.id)) }   // 22.3, 23.3
    content.addView(ligne("🎮", "Mon compte PlayStation", "Tous mes jeux et mon temps de jeu") { ouvrirJeuxPsn() })   // 22.3
    content.addView(ligne("🩺", "Santé des sticks", "Centre, bords, plus petite zone morte sûre") { showTab(ONGLET_SANTE) })
    content.addView(ligne("🔌", "Connexion et sauvegardes", "Manette, sauvegarde, éclairage, notification") { showTab(5) })
    content.addView(ligne("🕹️", "Joysticks", "Zones mortes, sensibilité, anti-dérive") { stickSub = 0; showTab(2) })
    content.addView(ligne("🎯", "Gâchettes", "Course, zones mortes") { trigSub = 0; showTab(3) })
    content.addView(ligne("🎮", "Touches", "Assignation des boutons et des palettes") { vueTouches = 1; showTab(1) })
    content.addView(ligne("🎚️", "Modes et zones du jeu", "Modes du profil, zone morte du jeu") { showTab(ONGLET_ZONES) })
    content.addView(ligne("⚡", "Automatismes", "Caches, évolution du pack, coup rapide, vitesse") { showTab(ONGLET_IA) })
    content.addView(carteMaj())   // 5.28
    content.addView(carteTestTouches())   // 17.1
    content.addView(carteTestZone())   // 18.9
    content.addView(carteDongle())   // 14.3
    content.addView(ligne("🔒", "Confidentialité", "Les règles, et effacer mes données") { showTab(ONGLET_CONFIDENTIALITE) })   // 5.12
    content.addView(ligne("📘", "Guide", "Les premiers pas") { montrerGuide() })
}

internal fun MainActivity.buildZones() { content.addView(modesCard()); content.addView(neutreJeuCard()) }

internal fun MainActivity.ligne(icone: String, nom: String, resume: String, action: () -> Unit) = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = rounded(CARD, dp(12).toFloat()); setPadding(dp(16), dp(10), dp(12), dp(10)); minimumHeight = dp(64)
    addView(texte(icone, 24f, TEXT), LinearLayout.LayoutParams(dp(44), ViewGroup.LayoutParams.WRAP_CONTENT))
    addView(LinearLayout(this@ligne).apply { orientation = LinearLayout.VERTICAL; addView(texte(nom, 16f, TEXT, true)); addView(texte(resume, 12.5f, MUTED)) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    addView(texte("›", 22f, MUTED))
    setOnClickListener { action() }
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
}
