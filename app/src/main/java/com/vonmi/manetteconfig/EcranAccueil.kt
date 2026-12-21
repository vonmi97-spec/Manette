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

// Écran d'accueil.

/** Grande case : une icône au-dessus d'un titre, avec une ligne d'explication facultative. */
internal fun MainActivity.grandeCase(icone: String, titre: String, resume: String?, fond: android.graphics.drawable.Drawable,
                       onClick: () -> Unit) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
    background = fond; setPadding(dp(8), dp(6), dp(8), dp(6))
    addView(texte(icone, 30f, TEXT).apply { gravity = Gravity.CENTER })
    addView(texte(titre, 16f, TEXT).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0) })
    resume?.let { addView(texte(it, 12f, MUTED).apply { gravity = Gravity.CENTER }) }
    setOnClickListener { onClick() }
}

internal fun MainActivity.buildHome() {
    val large = paysage()

    // En-tête : pastille et message de bienvenue
    content.addView(LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(if (large) 56 else 4), dp(if (large) 6 else 28), 0, dp(10))
        addView(texte("MC", 16f, 0xFF000000.toInt(), true).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(ACCENT) }
        }, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(12) })
        addView(LinearLayout(this@buildHome).apply {
            orientation = LinearLayout.VERTICAL
            addView(texte("Bienvenue dans Manette Config", 13f, ACCENT))
            addView(texte("Configurez. Ajustez. Jouez. 🚀", 17f, TEXT, true))
        })
    })

    // 3.566 : la manette d'abord, puis six cases
    content.addView(carteManette(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(if (paysage()) 74 else 96)).apply { bottomMargin = dp(10) })
    content.addView(casesAccueil())
}

/** Bandeau de la manette : connexion, profil et batterie. */
internal fun MainActivity.carteManette(): View = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
    background = rounded(CARD, dp(10).toFloat()); setPadding(dp(16), dp(6), dp(16), dp(6))
    val vert = 0xFF1EE05A.toInt()
    addView(texte("🎮", 34f, TEXT), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { marginEnd = dp(16) })
    addView(LinearLayout(this@carteManette).apply {
        orientation = LinearLayout.VERTICAL
        addView(texte("SCUF OMEGA", 17f, TEXT, true))
        addView(LinearLayout(this@carteManette).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(texte(if (scuf.ready) "Connecté ✔" else "Toucher pour connecter", 14f, if (scuf.ready) vert else ACCENT))
            addView(texte("Profil ${scufProfile + 1} ▾", 14f, TEXT).apply {
                setPadding(dp(18), dp(6), dp(12), dp(6)); setOnClickListener { choisirProfil() }
            })
        })
    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    if (scuf.ready) scufBattery?.let { addView(texte("⚡ $it %", 15f, TEXT, true)) }
    setOnClickListener { if (scuf.ready) relire() else pickDevice() }
}

internal fun MainActivity.montrerGuide() {
    dialogue().setTitle("Guide de démarrage")
        .setMessage("1. Allume la manette et appaire-la au téléphone en Bluetooth.\n\n" +
            "2. Sur l'accueil, touche le bandeau « SCUF OMEGA » pour la connecter.\n\n" +
            "3. Choisis le profil à régler.\n\n" +
            "4. « Jeux et packs » : active ton jeu et choisis le pack de chaque profil.\n\n" +
            "5. « IA et automatismes » : l'action de chaque stick et gâchette, l'IA, le tir, le coup rapide et l'évolution du pack. Tout est déjà allumé.\n\n" +
            "6. « Configurer » : sticks, gâchettes et touches. « Avancé » donne les réglages fins.\n\n" +
            "7. « Journal » : après un match, exporte le journal et l'enregistrement des sticks.\n\n" +
            "Avant de faire des essais, enregistre ton profil : « Paramètres » → « Sauvegarde du profil ».")
        .setPositiveButton("OK", null).show()
}

/** Écran « Configurer » : que veut-on régler ? */
internal fun MainActivity.buildConfigurer() {
    val large = paysage()
    val hauteur = if (large) (resources.displayMetrics.heightPixels - dp(130)).coerceIn(dp(120), dp(220)) else dp(130)
    val cases = listOf(
        grandeCase("🕹️", "Joysticks", "Sensibilité, zones mortes", rounded(CARD, dp(10).toFloat())) { stickSub = 0; showTab(2) },
        grandeCase("🎯", "Gâchettes", "Course, inversion", rounded(CARD, dp(10).toFloat())) { trigSub = 0; showTab(3) },
        grandeCase("🎮", "Touches", "Assignation des boutons", rounded(CARD, dp(10).toFloat())) { showTab(1) })
    val row = LinearLayout(this).apply { orientation = if (large) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL }
    cases.forEachIndexed { i, c ->
        row.addView(c, if (large) LinearLayout.LayoutParams(0, hauteur, 1f).apply { if (i > 0) marginStart = dp(10) }
            else LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, hauteur).apply { bottomMargin = dp(10) })
    }
    content.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { topMargin = dp(8) })
}
