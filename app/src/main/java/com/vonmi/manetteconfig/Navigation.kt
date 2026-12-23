package com.vonmi.manetteconfig

import android.app.Activity
import android.app.AlertDialog
import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.input.InputManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject

// Navigation : en-tête, barre d'onglets, retour, changement d'onglet.

internal fun MainActivity.enAvance() = when (currentTab) { 2 -> stickSub == 1; 3 -> trigSub == 1; else -> false }

internal fun MainActivity.ouvrirAvance(oui: Boolean) {
    when (currentTab) {
        2 -> stickSub = if (oui) 1 else 0
        3 -> trigSub = if (oui) 1 else 0
    }
    showTab(currentTab)
}

/** Un cran en arrière : Avancé → écran simple → accueil. Faux si on est déjà à l'accueil. */
internal fun MainActivity.reculer(): Boolean {
    if (enAvance()) ouvrirAvance(false)
    else if (currentTab == ONGLET_LIVRE) { if (Livre.exercice != null || LivreJeux.exercice != null) { Livre.exercice = null; LivreJeux.fermer(); showTab(ONGLET_LIVRE) } else showTab(0) }   // 5.0
    else if (currentTab == ONGLET_SESSION || currentTab == ONGLET_QUETES || currentTab == ONGLET_SOIR) showTab(0)   // 5.9, 5.16
    else if (currentTab == ONGLET_JEUX_PSN) { if (JeuxPsn.ouvert != null) fermerJeuPsn() else showTab(0) }   // 5.11
    else if (currentTab == ONGLET_TROPHEES) { if (Trophees.ouvert != null) fermerTrophee() else showTab(0) }   // 5.4
    else if (currentTab == ONGLET_CONFIDENTIALITE) showTab(ONGLET_AVANCE)   // 5.12
    else if (currentTab in listOf(ONGLET_OEIL, ONGLET_CHRONO) || currentTab > ONGLET_LABO) showTab(ONGLET_LABO)
    else if (principalDe(currentTab) != currentTab) showTab(ONGLET_AVANCE)
    else if (currentTab != 0) showTab(0)
    else return false
    return true
}

/** Barre du haut : retour, nom de l'écran, puis Avancé et profil. */
internal fun MainActivity.refreshBarre() {
    val bar = topBar ?: return
    bar.removeAllViews()
    fun pastille(texte: CharSequence, fond: Int, couleur: Int, onClick: () -> Unit) = TextView(this).apply {
        text = texte; textSize = 13f; gravity = Gravity.CENTER; setTextColor(couleur); maxLines = 1
        setPadding(dp(12), 0, dp(12), 0); background = rounded(fond, dp(18).toFloat())
        setOnClickListener { onClick() }
    }
    fun ajouter(v: View) = bar.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34))
        .apply { marginStart = dp(6) })
    if (enAvance() || principalDe(currentTab) != currentTab) bar.addView(pastille("← Retour", CHIP, TEXT) { reculer() },
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)))
    bar.addView(TextView(this).apply {
        text = TITRES[currentTab.coerceIn(0, TITRES.lastIndex)] + if (enAvance()) " — Avancé" else ""
        textSize = 17f; setTextColor(TEXT); typeface = Typeface.DEFAULT_BOLD; maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(dp(10), 0, dp(4), 0)
    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    if (currentTab in 2..3 && !enAvance()) ajouter(pastille("Avancé", CARD, ACCENT) { ouvrirAvance(true) })
    if (currentTab != 5) {
        val couleur = listOf(0xFF2F5BFF.toInt(), 0xFF9A9CA3.toInt(), 0xFF4CD137.toInt())[scufProfile]
        val nom = android.text.SpannableString("●  Profil ${scufProfile + 1} ▾")
        nom.setSpan(android.text.style.ForegroundColorSpan(couleur), 0, 1, 0)
        ajouter(pastille(nom, CARD, TEXT) { choisirProfil() })
    }
}

internal fun MainActivity.barButton(texte: String, onClick: () -> Unit) = TextView(this).apply {
    text = texte; textSize = 12f; setTextColor(TEXT); gravity = Gravity.CENTER_VERTICAL; maxLines = 2
    ellipsize = android.text.TextUtils.TruncateAt.END
    setPadding(dp(14), dp(2), dp(14), dp(2)); background = rounded(CARD, dp(14).toFloat())
    setOnClickListener { onClick() }
}

internal fun MainActivity.choisirProfil() {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    val noms = Array(3) { "Profil ${it + 1}" + if (scufActive == it) "  (actif sur la manette)" else "" }
    dialogue().setTitle("Profil à régler et à activer")
        .setSingleChoiceItems(noms, scufProfile) { d, i ->
            d.dismiss()
            if (i != scufProfile) { scufProfile = i; if (scuf.ready) readConfig(i); refreshHeader(); rebuildKeepScroll() }
            activerProfilManette(i)
        }
        .setNegativeButton("Annuler", null).show()
}

private var profilDemande: Int? = null

/** Active le profil [i] sur la manette (code 0x0E, celui de l'appli officielle). Rien n'est envoyé s'il l'est déjà ou si la manette n'est pas prête. */
internal fun MainActivity.activerProfilManette(i: Int) {
    if (!scuf.ready || i !in 0..2 || scufActive == i) return
    scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, i))
}

/** Réponse de la manette au changement de profil : si elle l'accepte, on relit le profil actif pour le confirmer. */
internal fun MainActivity.profilActifEcrit(ok: Boolean, index: Int?) {
    if (!ok || index == null) { profilDemande = null; toast("La manette a refusé le changement de profil"); return }
    profilDemande = index
    scuf.send(ScufProtocol.read(ScufProtocol.ACTIVE_PROFILE))
}

/** Profil actif relu : confirme (ou non) le dernier changement demandé depuis l'appli. */
internal fun MainActivity.profilDemandeVerifier(lu: Int) {
    val voulu = profilDemande ?: return
    profilDemande = null
    toast(if (lu == voulu) "✔ Profil ${lu + 1} actif sur la manette" else "⚠ La manette est restée sur le profil ${lu + 1}")
}

internal fun MainActivity.showTab(i: Int) {
    if (Oeil.mode != 0 && i != listOf(ONGLET_OEIL, ONGLET_CHRONO, ONGLET_ARBITRE, ONGLET_REGARD)[Oeil.mode - 1]) { currentTab = i; arreterOeil(); return }   // 4.2
    if (i != ONGLET_LIVRE) { Livre.exercice = null; Livre.vue = null; LivreJeux.fermer(); LivreJeux.jeu = null }
    if (i != ONGLET_TROPHEES) { Trophees.ouvert = null; Trophees.montrees.clear() }   // 5.5   // 5.0
    if (SanteSticks.actif && i != ONGLET_SANTE) { currentTab = i; arreterSante(); return }   // 4.1 : elle redessine l'écran choisi
    currentTab = i
    barreBas?.let { remplirBarreBas(it) }   // 4.0
    refreshHeader()
    leftStick = null; rightStick = null; l2View = null; r2View = null
    bleStateText = null; bleLogText = null; configBox = null; controllerView = null
    inversionSwitch = null
    liveL = null; liveR = null; liveT = emptyList(); liveInfo = null
    setStreams(modeFor(i))
    content.removeAllViews()
    try {
        when (i) {
            0 -> buildJouer()
            1 -> buildButtons()
            2 -> buildSticks()
            3 -> buildTriggers()
            4 -> buildPresetsTab()
            6, ONGLET_AVANCE -> buildAvance()
            ONGLET_COURBES -> buildCourbes()
            ONGLET_BILAN, ONGLET_JOURNAL -> buildBilan()
            ONGLET_ZONES -> buildZones()
            ONGLET_SANTE -> buildSante()
            ONGLET_OEIL -> buildOeil()
            ONGLET_CHRONO -> buildChrono()
            ONGLET_LABO -> buildLabo()
            ONGLET_TELEMETRIE -> buildTelemetrie()
            ONGLET_ARBITRE -> buildArbitre()
            ONGLET_REGARD -> buildRegard()
            ONGLET_DOUBLE -> buildDouble()
            ONGLET_DUEL -> buildDuel()
            ONGLET_LISIBLE -> buildLisible()
            ONGLET_LIVRE -> buildLivre()
            ONGLET_SESSION -> buildSession()   // 5.9
            ONGLET_JEUX_PSN -> buildJeuxPsn()   // 5.11
            ONGLET_CONFIDENTIALITE -> buildConfidentialite()   // 5.12
            ONGLET_SOIR -> buildSoir()   // 5.28
            ONGLET_QUETES -> buildQuetes()   // 5.16
            ONGLET_TROPHEES -> buildTrophees()   // 5.4
            ONGLET_IA -> buildIA()
            else -> buildSettings()
        }
    } catch (e: Throwable) {
        val sw = java.io.StringWriter(); e.printStackTrace(java.io.PrintWriter(sw))
        content.addView(card(title("Erreur d'affichage"),
            body("Cet écran n'a pas pu s'afficher. Envoie ce message pour que ce soit corrigé :\n\n" + sw.toString().take(1500))))
    }
    (content.parent as? ScrollView)?.scrollTo(0, 0)
}

internal fun MainActivity.rebuildKeepScroll() {
    val sv = content.parent as? ScrollView
    val y = sv?.scrollY ?: 0
    showTab(currentTab)
    sv?.post { sv.scrollTo(0, y) }
}
