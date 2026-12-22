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

// Raccourcis d'accueil : un raccourci par jeu.

internal fun MainActivity.jeuDemandeDepuis(i: android.content.Intent?) {
    val id = i?.getStringExtra("jeu") ?: return
    i?.removeExtra("jeu")
    val g = JEUX_REGLAGE.firstOrNull { it.id == id } ?: return
    jeuDemande = g.id
    toast("${g.nom} : j'attends la manette…")
    main.postDelayed({ essaiJeuDemande(0) }, 800)
}

/** Attend que la manette soit connectée et ses réglages lus (jusqu'à 45 s), puis applique le jeu demandé. Silencieux (détection automatique) : aucun message à l'écran. */
internal fun MainActivity.essaiJeuDemande(essai: Int, silencieux: Boolean = false) {
    val g = JEUX_REGLAGE.firstOrNull { it.id == jeuDemande } ?: return
    if (!layersReady(avertir = false)) {
        if (essai < 15) main.postDelayed({ essaiJeuDemande(essai + 1, silencieux) }, 3000)
        else { jeuDemande = null; if (!silencieux) toast("${g.nom} : la manette ne répond pas, vérifie qu'elle est allumée et connectée") }
        return
    }
    jeuDemande = null
    // 3.600 : le jeu s'applique sur le profil 1 ; les profils 2 et 3 sont réservés au cache
    if (jeuTousEnCours) return
    if (silencieux && jeuReglageActif(g, 0) && JEUX_REGLAGE.none { j -> (0..2).any { p -> (p != 0 || j.id != g.id) && jeuReglageActif(j, p) } }) return
    jeuSurTousProfils(g, true)
}

internal fun MainActivity.noterJeuRecent(id: String) {
    val pf = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val liste = (listOf(id) + pf.getString("jeuxRecents", "")!!.split(",").filter { it.isNotEmpty() && it != id }).take(8)
    pf.edit().putString("jeuxRecents", liste.joinToString(",")).apply()
    publierRaccourcis()
}

/** Un raccourci par jeu, les derniers utilisés en premier (le lanceur n'en montre que 4 ou 5). */
internal fun MainActivity.publierRaccourcis() {
    val sm = getSystemService(android.content.pm.ShortcutManager::class.java) ?: return
    val recents = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("jeuxRecents", "")!!.split(",")
    val tries = JEUX_REGLAGE.sortedBy { g -> recents.indexOf(g.id).let { if (it < 0) 99 else it } }
    val liste = tries.take(sm.maxShortcutCountPerActivity).mapIndexed { i, g ->
        android.content.pm.ShortcutInfo.Builder(this, "jeu_" + g.id)
            .setShortLabel(g.nom.take(16)).setLongLabel(g.nom)
            .setIcon(iconeEmoji(g.emoji))
            .setIntent(android.content.Intent(this, MainActivity::class.java).setAction("com.vonmi.manetteconfig.JEU").putExtra("jeu", g.id))
            .setRank(i).build()
    }
    sm.setDynamicShortcuts(liste)
}

internal fun MainActivity.iconeEmoji(emoji: String): android.graphics.drawable.Icon = try {
    val t = 192
    val bmp = android.graphics.Bitmap.createBitmap(t, t, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    c.drawCircle(t / 2f, t / 2f, t / 2f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = BG })
    val pt = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textSize = t * 0.5f; textAlign = android.graphics.Paint.Align.CENTER }
    c.drawText(emoji, t / 2f, t / 2f - (pt.fontMetrics.ascent + pt.fontMetrics.descent) / 2f, pt)
    android.graphics.drawable.Icon.createWithBitmap(bmp)
} catch (_: Throwable) { android.graphics.drawable.Icon.createWithResource(this, applicationInfo.icon) }
