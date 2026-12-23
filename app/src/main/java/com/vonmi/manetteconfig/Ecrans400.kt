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
internal const val ONGLET_COURBES = 9
internal const val ONGLET_BILAN = 10
internal const val ONGLET_AVANCE = 11
internal const val ONGLET_ZONES = 12
internal const val ONGLET_SANTE = 13   // 4.1
internal const val ONGLET_LABO = 16   // 4.3
internal const val ONGLET_TELEMETRIE = 17
internal const val ONGLET_ARBITRE = 18
internal const val ONGLET_REGARD = 19
internal const val ONGLET_DOUBLE = 20
internal const val ONGLET_DUEL = 21
internal const val ONGLET_LISIBLE = 22   // 4.6

internal class Principal(val onglet: Int, val icone: String, val nom: String)
internal val PRINCIPAUX = listOf(Principal(0, "🎮", "Jouer"), Principal(ONGLET_JEUX, "🕹️", "Mes jeux"), Principal(ONGLET_COURBES, "📈", "Courbes"), Principal(ONGLET_BILAN, "📊", "Bilan"), Principal(ONGLET_AVANCE, "⚙️", "Avancé"))

/** Écran principal auquel appartient un onglet : lui-même, ou Avancé (fonction pure, testée). */
internal fun principalDe(onglet: Int): Int = if (PRINCIPAUX.any { it.onglet == onglet }) onglet else if (onglet == ONGLET_LIVRE || onglet == ONGLET_TROPHEES || onglet == ONGLET_SESSION || onglet == ONGLET_JEUX_PSN || onglet == ONGLET_QUETES) 0 else ONGLET_AVANCE   // 5.8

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
    val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) }
    if (g == null) {
        content.addView(card(title("À quoi joues-tu ?"), body("Touche ton jeu : l'appli règle toute la manette sur le profil 1.")))
        // 5.4.2 : sans jeu actif ni manette, les trophées et le livre restent accessibles
        content.addView(ligne("🗓️", "La session du soir", "Dis ton temps, je prépare quoi faire") { showTab(ONGLET_SESSION) })
        content.addView(ligne("🏆", "Mes trophées", if (jetonsGardes() == null) "Relie ton compte PlayStation, puis choisis ton jeu" else "Le prochain à faire, dans chaque jeu") { Trophees.jeu = null; showTab(ONGLET_TROPHEES) })
        content.addView(ligne("🎮", "Mon compte PlayStation", "Tous mes jeux, mon temps de jeu, mes trophées") { ouvrirJeuxPsn() })   // 5.11
        content.addView(ligne("📜", "Quêtes secondaires", "Toutes, à cocher, dans tes 7 jeux d'aventure") { showTab(ONGLET_QUETES) })   // 5.16
        content.addView(ligne("📕", "Livre des techniques", "Les gestes de tes 10 jeux") { showTab(ONGLET_LIVRE) })
        content.addView(grilleJeux())
        return
    }
    val v = ArrayList<View>()
    v.add(title("${g.emoji} ${g.nom}"))
    v.add(etat(scuf.ready, if (scuf.ready) "Manette connectée" else "Manette non connectée : touche le bandeau"))
    if (scuf.ready) {
        v.add(etat(scufActive == null || scufActive == 0 || miroirActif(), if (scufActive == null || scufActive == 0 || miroirActif()) "Profil 1 actif" else "La manette est sur le profil ${(scufActive ?: 0) + 1} : passe sur le profil 1"))
        v.add(etat(!jeuTousEnCours, if (jeuTousEnCours) "Réglage en cours, laisse la manette posée" else "Réglages du jeu envoyés"))
        courseLongueUtile(g.id)?.let { perte -> val courte = (0..1).any { echellesGachettes[it].courte }; v.add(etat(!courte, if (courte) "Gâchette en course courte : $perte" else "Gâchettes en course longue, ou pas encore vues")) }
    }
    v.add(button("Changer de jeu") { showTab(ONGLET_JEUX) })
    content.addView(card(*v.toTypedArray()))
    content.addView(carteSession())   // 5.9
    val prets = SurMesure.cibles(g.id).filter { c -> SurMesure.pret(mesuresDe(c.cle), c.courbe, c.fixe) && pointsAcceptes(c.jeu, c.cle.substringAfter(":")) == null }
    if (prets.isNotEmpty() && testAveugle() == null) content.addView(card(title("📈 Une courbe pour ton pouce est prête"), body(prets.joinToString("\n") { "${it.nom} : environ ${SurMesure.gain(mesuresDe(it.cle), it.courbe, it.fixe)} % de tremblement en moins" }), button("Voir") { showTab(ONGLET_COURBES) }))
    val test = testAveugle(); val reves = revesDe(g.id)   // 5.3
    if (test != null) content.addView(card(title("🎰 Test à l'aveugle en cours"), body(if (test.fini) "Le résultat est prêt." else "Manche ${test.notes.size + 1} sur ${test.ordre.length}. Joue, puis note-la."), button(if (test.fini) "Voir le résultat" else "Noter la manche") { showTab(ONGLET_COURBES) }))
    else if (reves.isNotEmpty()) content.addView(card(title("🌙 Ta manette a rêvé"), body(reves.joinToString("\n") { (c, r) -> "${c.nom} : ${r.gain} % de tremblement en moins" }), button("Voir mes rêves") { showTab(ONGLET_COURBES) }))
    val (acquis, total) = avanceLivre(g.id)   // 5.2
    content.addView(card(title("📕 Le livre des techniques"), body("$acquis techniques sur $total. Choisis-en une, entraîne-toi, je te dis pourquoi un geste rate." + if (g.id == "nba2k26" && annoncesActives()) " En jouant, je t'annonce la prochaine à voix haute." else ""), button("Ouvrir le livre") { showTab(ONGLET_LIVRE) }))
    carteMatch(g.id)?.let { content.addView(it) }   // 5.23
    carteTournee(g.id)?.let { content.addView(it) }   // 5.26
    carteSos(g.id)?.let { content.addView(it) }   // 5.25
    cartePosition(g, tropheesDe(g.id), true)?.let { content.addView(it) } ?: content.addView(card(title("🏆 Mes trophées"), body(resumeTrophees(g.id)), button("Ouvrir la chasse") { Trophees.jeu = null; showTab(ONGLET_TROPHEES) }))   // 5.4, 5.7
    content.addView(ligne("🎮", "Mon compte PlayStation", "Tous mes jeux, mon temps de jeu, mes trophées") { ouvrirJeuxPsn() })   // 5.11
    if (g.id in Quetes.JEUX) content.addView(ligne("📜", "Quêtes secondaires", "${avanceQuetes(g.id)} cochées") { ouvrirQuetes(g.id) })   // 5.16
    content.addView(card(title("Après la partie"), body("Tes gestes sont enregistrés tout seuls. ${texteEnregistrementActuel()}"), button("Voir le bilan") { showTab(ONGLET_BILAN) }))
}

private fun MainActivity.grilleJeux(): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    JEUX_REGLAGE.chunked(if (paysage()) 5 else 2).forEach { rang ->
        addView(LinearLayout(this@grilleJeux).apply {
            orientation = LinearLayout.HORIZONTAL
            rang.forEachIndexed { i, g -> addView(grandeCase(g.emoji, g.nom, null, rounded(CARD, dp(10).toFloat())) {
                if (!scuf.ready) toast("Connecte d'abord la manette") else if (jeuTousEnCours) toast("Patiente : un jeu est en train de se régler") else jeuSurTousProfils(g, true)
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
    if (l.isNotEmpty()) content.addView(carteReve(g)); carteProposerAveugle(g)?.let { content.addView(it) }   // 5.3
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
    content.addView(ligne("🧪", "Labo", "F1 qui parle, arbitre des tirs, votre double, duel, caméra") { showTab(ONGLET_LABO) })
    content.addView(ligne("🩺", "Santé des sticks", "Centre, bords, plus petite zone morte sûre") { showTab(ONGLET_SANTE) })
    content.addView(ligne("🔌", "Connexion et sauvegardes", "Manette, sauvegarde, éclairage, notification") { showTab(5) })
    content.addView(ligne("🕹️", "Joysticks", "Zones mortes, sensibilité, anti-dérive") { stickSub = 0; showTab(2) })
    content.addView(ligne("🎯", "Gâchettes", "Course, zones mortes") { trigSub = 0; showTab(3) })
    content.addView(ligne("🎮", "Touches", "Assignation des boutons et des palettes") { showTab(1) })
    content.addView(ligne("🎚️", "Modes et zones du jeu", "Modes du profil, zone morte du jeu") { showTab(ONGLET_ZONES) })
    content.addView(ligne("⚡", "Automatismes", "Caches, évolution du pack, coup rapide, vitesse") { showTab(ONGLET_IA) })
    content.addView(ligne("🔒", "Confidentialité", "Les règles, et effacer mes données") { showTab(ONGLET_CONFIDENTIALITE) })   // 5.12
    content.addView(ligne("📘", "Guide", "Les premiers pas") { montrerGuide() })
}

internal fun MainActivity.buildZones() { content.addView(modesCard()); content.addView(neutreJeuCard()) }

private fun MainActivity.ligne(icone: String, nom: String, resume: String, action: () -> Unit) = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = rounded(CARD, dp(12).toFloat()); setPadding(dp(16), dp(10), dp(12), dp(10)); minimumHeight = dp(64)
    addView(texte(icone, 24f, TEXT), LinearLayout.LayoutParams(dp(44), ViewGroup.LayoutParams.WRAP_CONTENT))
    addView(LinearLayout(this@ligne).apply { orientation = LinearLayout.VERTICAL; addView(texte(nom, 16f, TEXT, true)); addView(texte(resume, 12.5f, MUTED)) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    addView(texte("›", 22f, MUTED))
    setOnClickListener { action() }
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
}

/** Labo : les essais les plus fous, chacun dans son écran. */
internal fun MainActivity.buildLabo() {
    content.addView(ligne("🔮", "Ce que l'adversaire sait de toi", "NBA et FC 24 : tes habitudes, et le dé dans l'oreille") { showTab(ONGLET_LISIBLE) })
    content.addView(ligne("🏎️", "F1 : ingénieur, guetteur, tableau de bord", "Le jeu vous parle : voix, voitures autour, temps perdu") { showTab(ONGLET_TELEMETRIE) })
    content.addView(ligne("🏀", "Arbitre des tirs (essai)", "NBA 2K26 : tes tirs verts et la durée de ton geste") { showTab(ONGLET_ARBITRE) })
    content.addView(ligne("🧠", "Il regarde le jeu (essai)", "Aventure : reconnaît à pied, en voiture, à cheval") { showTab(ONGLET_REGARD) })
    content.addView(ligne("🌙", "Votre double", "Rejoue ta partie avec des centaines de réglages") { showTab(ONGLET_DOUBLE) })
    content.addView(ligne("🥊", "Duel d'amis", "Vos gestes face à face") { showTab(ONGLET_DUEL) })
    content.addView(ligne("👁️", "L'œil (essai)", "Le téléphone filme la télé et mesure la caméra du jeu") { showTab(ONGLET_OEIL) })
    content.addView(ligne("⏱️", "Chrono télé (essai)", "Le retard entre ton pouce et l'image") { showTab(ONGLET_CHRONO) })
}
