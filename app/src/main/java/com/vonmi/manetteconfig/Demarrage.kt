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

// Démarrage : rapport d'arrêt inattendu et plein écran.

/** Enregistre l'erreur d'un plantage pour l'afficher à l'ouverture suivante. */
internal fun MainActivity.installCrashReporter() {
    val prev = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { t, e ->
        try {
            val sw = java.io.StringWriter(); e.printStackTrace(java.io.PrintWriter(sw))
            getSharedPreferences("crash", Context.MODE_PRIVATE).edit()
                .putString("trace", "Version ${try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Throwable) { "?" }}\n" + sw.toString().take(6000))
                .commit()
        } catch (_: Throwable) { }
        prev?.uncaughtException(t, e)
    }
}

internal fun MainActivity.showLastCrash() {
    val pr = getSharedPreferences("crash", Context.MODE_PRIVATE)
    val trace = pr.getString("trace", null) ?: return
    pr.edit().remove("trace").apply()
    AlertDialog.Builder(this).setTitle("L'appli s'est fermée la dernière fois")
        .setMessage("Envoie ce rapport pour que le problème soit corrigé :\n\n" + trace.take(1500))
        .setPositiveButton("Copier le rapport") { _, _ ->
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                .setPrimaryClip(android.content.ClipData.newPlainText("rapport", trace))
            toast("Rapport copié : colle-le dans la conversation")
        }
        .setNegativeButton("Fermer", null).show()
}

// Plein écran immersif : barres d'état et de navigation masquées (glisser depuis le bord pour les afficher).
@Suppress("DEPRECATION")
internal fun MainActivity.pleinEcran() {
    if (android.os.Build.VERSION.SDK_INT >= 28) {
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }
    if (android.os.Build.VERSION.SDK_INT >= 30) {
        window.setDecorFitsSystemWindows(false)
        window.insetsController?.apply {
            hide(android.view.WindowInsets.Type.statusBars() or android.view.WindowInsets.Type.navigationBars())
            systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    } else {
        window.decorView.systemUiVisibility = (android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
            or android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
    }
}
