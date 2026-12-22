package com.vonmi.manetteconfig

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout

/*
 * 3.566 : menus reclassés. L'IA, le tir, l'évolution, le coup rapide et le journal étaient tous dans la carte « Action de chaque stick ».
 * Ils ont maintenant deux écrans à eux : « IA et automatismes » (onglet 7) et « Journal et bilans » (onglet 8). Aucun réglage n'est changé.
 */
internal const val ONGLET_IA = 7
internal const val ONGLET_JOURNAL = 8

internal fun MainActivity.bouton(t: String, action: () -> Unit): View = Button(this).apply { text = t; isAllCaps = false; setOnClickListener { action() } }

/** Interrupteur relié à une préférence (allumé par défaut). */
private fun MainActivity.option(nom: String, cle: String, apres: (Boolean) -> Unit = {}): View {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    return switchRow(nom, prefs.getBoolean(cle, true)) { c -> prefs.edit().putBoolean(cle, c).apply(); apres(c) }
}

private fun MainActivity.etatRepliable(cle: String, vararg textes: String): View =
    repliable("Voir l'état", textes.map { body(it) }, ouvert = false, couleur = MUTED, cle = cle)

internal fun MainActivity.buildIA() {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    // 3.567 : les actions des sticks et des gâchettes sont ici, avec le reste des automatismes
    content.addView(actionsSticksCard())
    content.addView(actionsGachettesCard())
    content.addView(card(
        title("🧠 IA"),
        option("IA réunie : reconnaît le tir et sa direction dès le début du geste", "cerveau"),
        option("L'IA décide aussi des coups rapides anticipés", "coupParIA"),
        option("Mode actif : décide plus souvent (coupé : plus prudent)", "tirTotActif"),
        option("IA figée : écrit le réglage appris dans la manette après 2 min sans jouer", "iaFigee"),
        bouton("🧊 Figer l'IA dans la manette maintenant") {
            if (!scuf.ready) toast("Connecte d'abord la manette")
            else if (modePrudent() || !iaFigeeAutorisee()) toast("IA figée coupée : allume-la et coupe le mode prudent")
            else { figerIa("à la demande"); toast("IA figée envoyée à la manette") }
        },
        etatRepliable("etat_ia", texteCerveau(), texteIaFigee(), texteLiaisonIA())
    ))
    content.addView(card(
        title("🏀 Tir maintenu"),
        switchRow("💣 Retardement (NBA 2K26) : une seule courbe pour tous les tirs, relâchement vu un peu plus tard", retardementActif()) { c -> changerRetardement(c) },
        option("Miroir « à fond » : un profil libre porte déjà le tir le plus écrit", "miroirFond") { c -> if (c) planifierMiroir(1000L) else restaurerUn(MiroirFond, "miroir « à fond » coupé") },
        option("Oracle : l'autre profil libre prépare le tir suivant le plus probable", "oracle") { c -> if (c) planifierMiroir(1000L) else restaurerUn(MiroirOracle, "Oracle coupé") },
        switchRow("La direction du stick choisit le tir (Suspension, Step-back, Hop shot, Fadeaway)", directionDabord()) { c -> prefs.edit().putBoolean("tirDirectionDabord", c).apply() },
        option("Garder la direction de départ pendant le tir", "correctionSticks"),
        option("« Deux sticks poussés » attend la fin du tir", "tirPrioritaire"),
        liveSlider("Timing du tir : − plus tôt, + plus tard (3 = neutre)", 0, 6, decalageTir() + 3, "") { x -> prefs.edit().putInt("decalageTir", (x - 3).coerceIn(-3, 3)).apply(); oublierTramesPretes() },
        bouton("Entrer mon pourcentage au tir du match") { demanderPourcentageMatch() },
        etatRepliable("etat_tir", texteMiroir(), texteCorrection(), texteTirPrioritaire())
    ))
    content.addView(card(
        title("🎯 Cache sur L2 et R2"),
        body("Jeux d'aventure (Cyberpunk, Outlaws, Horizon, Ghost of Tsushima, Witcher 3, Veilguard, KCD2) et F1 : les profils 2 et 3 portent déjà les réglages de L2 tenue et de R2 tenue. Coupe-le pour comparer."),
        option("Basculer dès l'appui, sans attendre", "cacheGachettes") { c -> if (c) { restaurerMiroir("cache L2 / R2 allumé"); planifierMiroir(3000L) } else { restaurerUn(MiroirL2, "cache L2 / R2 coupé"); restaurerUn(MiroirR2, "cache L2 / R2 coupé"); planifierMiroir(3000L) } },
        etatRepliable("etat_cacheg", texteCacheGachettes())
    ))
    content.addView(card(
        title("🌱 Évolution du pack"),
        switchRow("Le pack évolue tout seul : un essai à la fois, gardé seulement s'il fait mieux", prefs.getBoolean("evoActive_${jeuAnticipation()}", false)) { c -> prefs.edit().putBoolean("evoActive_${jeuAnticipation()}", c).apply() },
        bouton("↩ Revenir à la version précédente") { revenirVersionPrecedente() },
        etatRepliable("etat_evo", texteEvolution())
    ))
    content.addView(card(title("⚡ Coup rapide"), *coupRapideViews().toTypedArray()))
    content.addView(card(title("⏱️ Vitesse et règles"), *(vitesseAutoViews() +
        option("Lien Bluetooth rapide pendant tout le match (coupé 1 min après le dernier mouvement)", "lienMatch") { c -> if (!c) scuf.lienEquilibre() } +
        switchRow("Remettre le réglage de base quand je ne touche plus la manette", remiseInactiviteActive()) { c -> prefs.edit().putBoolean("remiseInactivite", c).apply() } +
        seuilsEtPrioritesViews()).toTypedArray()))
    content.addView(card(
        title("🔧 Réglages techniques"),
        switchRow("🛟 Mode prudent : coupe l'IA et les automatismes récents (à essayer si quelque chose ne va pas)", modePrudent()) { c -> basculerModePrudent(c) },
        repliable("Réglages fins (à laisser allumés)", techniqueViews(), ouvert = false, couleur = MUTED, cle = "tech_auto")
    ))
}

/** Coup rapide : l'essentiel, puis les réglages fins repliés. */
private fun MainActivity.coupRapideViews(): List<View> {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val fins = ArrayList<View>()
    for (i in TEMPO_COUP.indices) {
        val t = TEMPO_COUP[i]
        fins.add(if (t.unite == "ms") sliderSecondes(t.nom, t.min, t.max, tempoCoup(i)) { x -> prefs.edit().putInt(t.cle, x.coerceIn(t.min, t.max)).apply() }
              else liveSlider(t.nom, t.min, t.max, tempoCoup(i), t.unite) { x -> prefs.edit().putInt(t.cle, x.coerceIn(t.min, t.max)).apply() })
    }
    fins.add(body("Durée du geste : plus courte = seulement les gestes très secs ; plus longue = plus facile, mais plus d'erreurs. Seuil : plus bas = le geste compte même sans aller au bout."))
    fins.add(bouton("Remettre les valeurs d'origine") { prefs.edit().apply { TEMPO_COUP.forEach { remove(it.cle) } }.remove("coupCalibre").apply(); rebuildKeepScroll() })
    return listOf(
        switchRow("Coup anticipé : le réglage arrive pendant le geste", anticipationActive()) { c -> prefs.edit().putBoolean("coupAnticipe", c).apply() },
        switchRow("Armement : le coup est prêt d'avance, stick au repos", armementActif()) { c -> prefs.edit().putBoolean("armement", c).apply() },
        switchRow("Armement aussi en dribble", armementSurContexteActif()) { c -> prefs.edit().putBoolean("armementContexte", c).apply() },
        switchRow("Apprendre mon geste en jouant", reglageAutoActif()) { c -> prefs.edit().putBoolean("reglageAuto", c).apply() },
        bouton(if (calibrageCoup) "Calibrage en cours : ${calibrageDurees.size} / $CALIBRAGE_NB (touche pour annuler)" else "🎯 Calibrer sur mon geste (10 coups rapides)") {
            if (calibrageCoup) { calibrageCoup = false; setStreams(modeFor(currentTab)) } else commencerCalibrage()
            rebuildKeepScroll()
        },
        repliable("Réglages fins du geste" + if (prefs.getBoolean("coupCalibre", false)) " (calibrés sur ton geste)" else "", fins, ouvert = false, couleur = MUTED, cle = "coup_fins"))
}

private fun MainActivity.techniqueViews(): List<View> {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    fun s(nom: String, on: Boolean, cle: String) = switchRow(nom, on) { c -> prefs.edit().putBoolean(cle, c).apply() }
    val v = arrayListOf(
        s("Courbe mixte : le centre de la règle en cours et le bord du coup", courbeMixteActive(), "courbeMixte"),
        s("Ne rien écrire quand le bord couvre déjà le coup", coupParBordActif(), "coupParBord"),
        s("Bord du coup dans la courbe de base du stick droit", bordCoupActif(), "bordCoup"),
        s("Bord de la gâchette dans la courbe de base de L2 et R2", bordGachetteActif(), "bordGachette"),
        s("Écriture directe des réglages déjà calculés", ecritureDirecteToutActive(), "directeTout"),
        switchRow("Écriture sans attendre la réponse de la manette", ecritureSansReponseActive()) { c -> prefs.edit().putBoolean("sansReponse", c).apply(); if (c) pertesSansReponse = 0 },
        s("Fil d'envoi séparé (au prochain lancement)", prefs.getBoolean("filDedie", true), "filDedie"),
        bouton(if (prechauffeEnCours) "Préchauffe en cours…" else "🔥 Préchauffer le pack (manette posée)") { prechauffer(manuel = true) },
        bouton(if (bancActif) "Banc d'essai en cours…" else "🔬 Banc d'essai de la liaison (1 min, manette posée)") { lancerBanc(); rebuildKeepScroll() })
    prefs.getString("bancTexte", null)?.let { v.add(body(it)) }
    return v
}

internal fun MainActivity.buildJournal() {
    content.addView(card(title("📜 Journal et enregistrement"), *journalViews().toTypedArray()))
    content.addView(card(title("📊 Bilan"), body(bilanAppliTexte())))
    val profils = arrayListOf(title("🎮 Test des profils"),
        body("Manette posée, environ 15 s : boutons identiques, contenu des profils et du cache, puis 20 changements de profil chronométrés. Aucun réglage n'est modifié."),
        bouton(if (testProfilsActif) "Test en cours…" else "Tester les profils et le cache") { lancerTestProfils(); rebuildKeepScroll() })
    getSharedPreferences("etat", Context.MODE_PRIVATE).getString("testProfilsTexte", null)?.let { profils.add(body(it)) }
    profils.add(body("Envoi en une fois : tout le contenu du premier profil de cache, puis du second, part de quatre façons et est relu (1 à 2 min, manette posée). Chaque profil est remis comme avant."))
    profils.add(bouton(if (testProfilsActif) "Essai en cours…" else "📦 Tester l'envoi en une seule fois") { lancerEssaiEnvoiProfil(); rebuildKeepScroll() })
    getSharedPreferences("etat", Context.MODE_PRIVATE).getString("envoiProfilTexte", null)?.let { profils.add(body(it)) }
    profils.add(body("Fusion des packs : le jeu actif est appliqué sur un profil libre comme aujourd'hui (préréglage puis pack), puis en une seule écriture, 3 fois chacun (environ 1 min, manette posée). L'appli compare le temps et les réglages reçus, puis remet tout comme avant."))
    profils.add(bouton(if (FusionEssai.actif) "Test de fusion en cours…" else "🔗 Tester la fusion des packs") { lancerEssaiFusion(); rebuildKeepScroll() })
    getSharedPreferences("etat", Context.MODE_PRIVATE).getString("fusionTexte", null)?.let { profils.add(body(it)) }
    val gEnCours = EssaiGachettes.observateur != null && !EssaiTouches.actif && !FusionEssai.actif
    profils.add(body("Cache sur les gâchettes : 15 appuis sur L2 puis 15 sur R2 (environ 1 min 30, manette en main, PS5 à l'accueil ou jeu en pause). L'appli compare la bascule de profil à l'écriture, et cherche un accroc. Tout est remis comme avant."))
    profils.add(bouton(if (gEnCours) "Arrêter l'essai des gâchettes" else "🎯 Tester le cache sur L2 et R2") { lancerEssaiGachettes(); rebuildKeepScroll() })
    if (gEnCours) profils.add(body(EssaiGachettes.consigne).also { EssaiGachettes.vue = it as? android.widget.TextView })
    getSharedPreferences("etat", Context.MODE_PRIVATE).getString("essaiGachettesTexte", null)?.let { if (!gEnCours) profils.add(body(it)) }
    content.addView(card(*profils.toTypedArray()))
    content.addView(card(title("🔘 Touches en cache (essai)"), *essaiTouchesVues().toTypedArray()))
    val essai = arrayListOf(title("🧪 Session d'essai"),
        body("Sauvegarde, banc d'essai, puis 15 minutes de jeu : l'appli propose ensuite d'exporter le journal."),
        bouton("Lancer une session d'essai") { lancerSessionEssai(); rebuildKeepScroll() })
    texteSessionEssai()?.let { essai.add(body(it)) }
    essai.add(bouton("↩ Remettre la sauvegarde de la session d'essai") { restaurerSauvegardeEssai() })
    content.addView(card(*essai.toTypedArray()))
}

/** Paramètres : sauvegarde complète de l'appli (réglages et apprentissages). */
internal fun MainActivity.sauvegardeAppliCard(): View = card(
    title("💾 Sauvegarde de l'appli"),
    body("Tous les réglages et ce que l'appli a appris, dans un fichier."),
    twoButtons("Sauvegarder", { demanderSauvegarde() }, "Importer", { demanderImport() }))

/** Accueil : six cases, deux par ligne (trois en horizontal). */
internal fun MainActivity.casesAccueil(): View {
    val large = paysage(); val parLigne = if (large) 3 else 2
    val n = modesActifs(scufProfile).size
    fun fond() = rounded(CARD, dp(10).toFloat())
    val cases = listOf(
        grandeCase("🎮", "Jeux et packs", if (n == 0) "Choisir mon jeu" else "$n mode(s) actif(s)", degrade(0xFF6B3A12.toInt(), 0xFF1E1E20.toInt())) { showTab(4) },
        grandeCase("🧠", "IA et automatismes", "Actions, tir, coup rapide", degrade(0xFF2F4A7A.toInt(), 0xFF1E1E20.toInt())) { showTab(ONGLET_IA) },
        grandeCase("🎛️", "Configurer", "Sticks, gâchettes, touches", fond()) { showTab(6) },
        grandeCase("📜", "Journal", "Exporter, bilans", fond()) { showTab(ONGLET_JOURNAL) },
        grandeCase("⚙️", "Paramètres", "Connexion, sauvegardes", fond()) { showTab(5) },
        grandeCase("📘", "Guide", "Les premiers pas", fond()) { montrerGuide() })
    return LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        cases.chunked(parLigne).forEach { rang ->
            addView(LinearLayout(this@casesAccueil).apply {
                orientation = LinearLayout.HORIZONTAL
                rang.forEachIndexed { i, c -> addView(c, LinearLayout.LayoutParams(0, dp(if (large) 100 else 120), 1f).apply { if (i > 0) marginStart = dp(10) }) }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        }
    }
}
