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
            "2. « Jouer » : touche le bandeau « SCUF OMEGA » pour la connecter, puis choisis ton jeu.\n\n" +
            "3. « Mes jeux » : les options de chaque jeu, et sa sauvegarde.\n\n" +
            "4. « Courbes » : après un peu de jeu, l'appli te propose des courbes réglées sur ton pouce.\n\n" +
            "5. « Bilan » : après un match, exporte le journal et l'enregistrement des sticks.\n\n" +
            "6. « Avancé » : tout le reste (touches, zones mortes, automatismes, sauvegardes).\n\n" +
            "Reste sur le profil 1 pour jouer : les profils 2 et 3 servent à l'appli.")
        .setPositiveButton("OK", null).show()
}
