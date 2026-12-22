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

// Zones mortes : mémo, « +N % », zones sur 16 bits.

internal fun MainActivity.cleZone(pr: Int, code: Int, side: Int) = "zoneMemo_${pr}_${code}_$side"

/** Mémorise les 4 octets de zones d'un bloc : ils sont remis automatiquement à chaque connexion. */
internal fun MainActivity.memoBloc(code: Int, side: Int) {
    val o = (0..3).map { advByte(code, side, it) }
    if (o.all { it != null }) getSharedPreferences("etat", Context.MODE_PRIVATE).edit()
        .putString(cleZone(scufProfile, code, side), o.joinToString(",")).apply()
}

internal fun MainActivity.memoDe(pr: Int, code: Int, side: Int): List<Int>? =
    getSharedPreferences("etat", Context.MODE_PRIVATE).getString(cleZone(pr, code, side), null)
        ?.split(",")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 4 }

/** Après une lecture : si la manette a perdu les zones mémorisées, on les lui renvoie (au plus une fois par 15 s et par bloc). */
internal fun MainActivity.reappliquerZones(code: Int, side: Int) {
    if (code != 0x11 && code != 0x15) return
    if (bancActif) return   // 3.603 : une écriture en cours de contrôle se vérifie elle-même
    val m = memoDe(scufProfile, code, side) ?: return
    val o = (0..3).map { advByte(code, side, it) }
    if (o.any { it == null } || o == m) return
    val cle = cleZone(scufProfile, code, side)
    val maintenant = System.currentTimeMillis()
    if (maintenant - (dernierAppliZone[cle] ?: 0L) < 15000) return
    dernierAppliZone[cle] = maintenant
    writeAdv(code, side, false) { for (i in 0..3) it[i] = m[i].toByte() }
    toast("Tes zones mémorisées sont remises")
    main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 1200)
}

internal fun MainActivity.zonePlus(pr: Int, kind: String, zone: Int) =
    getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("zonePlus_${pr}_${kind}_$zone", 0)

/** Vrai si un préréglage actif écrit les zones de ce bloc (mêmes conditions que dans applyLayers). */
internal fun MainActivity.zonesDePreset(code: Int, side: Int): Boolean {
    val pr = scufProfile
    return if (code == 0x11)
        zonePlusActive(pr, "stick")
    else
        gachetteLongue(pr, side) || courseFin(pr, side) == 2 || zonePlusActive(pr, "trig")
}

internal fun MainActivity.zonePlusActive(pr: Int, kind: String) = zonePlus(pr, kind, 0) > 0 || zonePlus(pr, kind, 1) > 0

/** Ajoute les « + % » aux zones (16 bits) d'un bloc de zones sticks (0x11) ou gâchettes (0x15). */
internal fun MainActivity.plusZones(pr: Int, code: Int, data: ByteArray): ByteArray {
    val kind = if (code == 0x11) "stick" else if (code == 0x15) "trig" else return data
    if (data.size < 4 || !zonePlusActive(pr, kind)) return data
    val d = data.copyOf()
    for ((hi, zone) in listOf(0 to 0, 2 to 1)) {
        val v = minOf(65535, (d[hi].toInt() and 0xFF) * 256 + (d[hi + 1].toInt() and 0xFF) + zonePlus(pr, kind, zone))
        d[hi] = (v shr 8).toByte(); d[hi + 1] = (v and 0xFF).toByte()
    }
    return d
}

internal fun MainActivity.saisirPlus(kind: String, zone: Int, nom: String) {
    val pr = scufProfile
    val et = EditText(this).apply {
        inputType = android.text.InputType.TYPE_CLASS_NUMBER
        setText(zonePlus(pr, kind, zone).toString()); selectAll()
    }
    dialogue().setTitle("$nom : ajouter combien de % ?")
        .setMessage("Ce nombre est ajouté à la zone calculée par les préréglages actifs (0 = rien ajouté, maximum 65535).")
        .setView(et)
        .setPositiveButton("Appliquer") { _, _ ->
            val x = et.text.toString().toIntOrNull()
            if (x == null || x !in 0..65535) { toast("Entre un nombre de 0 à 65535"); return@setPositiveButton }
            if (!layersReady()) return@setPositiveButton
            getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putInt("zonePlus_${pr}_${kind}_$zone", x).apply()
            applyLayers()
        }.setNegativeButton("Annuler", null).show()
}

internal fun MainActivity.memoriserZones() {
    if (BLOCS_ZONES.any { (c, sd) -> (0..3).any { advByte(c, sd, it) == null } }) { toast("Lis d'abord les réglages : touche « Relire »"); return }
    for ((c, sd) in BLOCS_ZONES) memoBloc(c, sd)
    toast("Zones mémorisées")
    rebuildKeepScroll()
}

internal fun MainActivity.remettreMesZones() {
    if (BLOCS_ZONES.all { (c, sd) -> memoDe(scufProfile, c, sd) == null }) { toast("Rien de mémorisé : mémorise d'abord tes zones"); return }
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (BLOCS_ZONES.any { advByte(it.first, it.second, 1) == null }) { toast("Lis d'abord les réglages : touche « Relire »"); return }
    for ((c, sd) in BLOCS_ZONES) {
        val m = memoDe(scufProfile, c, sd) ?: continue
        writeAdv(c, sd, false) { for (i in 0..3) it[i] = m[i].toByte() }
    }
    toast("Tes zones sont remises")
    main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 1200)
}

/** Zones mortes (bloc 0x11 sticks / 0x15 gâchettes) : octet 1 = zone morte minimale, octet 3 = zone morte maximale (0 à 15 %). */
internal fun MainActivity.deadzoneSliders(v: MutableList<View>, code: Int, side: Int) {
    val int16 = zone16(code, side, 0); val ext16 = zone16(code, side, 2)
    v.add(liveSlider("Zone intérieure", 0, 255, minOf(int16, 255), "%") { x -> ecrireZone16(code, side, 0, x) })
    v.add(body("Début de course ignoré : plus bas = le stick réagit plus tôt."))
    v.add(liveSlider("Zone extérieure", 0, 255, minOf(ext16, 255), "%") { x -> ecrireZone16(code, side, 2, x) })
    v.add(body("100 % atteint avant la fin de course : plus haut = maximum atteint plus tôt."))
    if (int16 > 255 || ext16 > 255) v.add(body("⚠ Une zone dépasse 255 % : le curseur est au maximum, la vraie valeur est celle du bouton ci-dessous."))
    // Valeur exacte (jusqu'à 65535) : deux boutons côte à côte
    val ligne = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    for ((hi, nom, val_) in listOf(Triple(0, "Intérieure", int16), Triple(2, "Extérieure", ext16))) {
        ligne.addView(button("✎ $nom : $val_ %") { saisirZone(code, side, hi, val_) }.apply {
            textSize = 12.5f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { topMargin = dp(6); marginEnd = dp(6) }
        })
    }
    v.add(ligne)
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (prefs.contains("dz16Avant_${scufProfile}_${code}_$side") || prefs.contains("dzAvant_${scufProfile}_${code}_$side"))
        v.add(button("↩ Remettre les zones d'avant") {
            if (prefs.contains("dz16Avant_${scufProfile}_${code}_$side")) remettreZones16(code, side)
            else remettreZones(code, side)
        }.apply { alpha = 0.85f })
}

/** Zone sur 16 bits : octet de poids fort [hi], poids faible [hi+1]. */
internal fun MainActivity.zone16(code: Int, side: Int, hi: Int): Int =
    (advByte(code, side, hi) ?: 0) * 256 + (advByte(code, side, hi + 1) ?: 0)

internal fun MainActivity.saisirZone(code: Int, side: Int, hi: Int, actuel: Int) {
    val et = EditText(this).apply {
        inputType = android.text.InputType.TYPE_CLASS_NUMBER
        setText(actuel.toString()); selectAll()
    }
    dialogue().setTitle(if (hi == 0) "Zone intérieure (0 à 65535 %)" else "Zone extérieure (0 à 65535 %)")
        .setMessage("La valeur est répartie sur deux octets : poids fort puis poids faible.")
        .setView(et)
        .setPositiveButton("Envoyer") { _, _ ->
            val x = et.text.toString().toIntOrNull()
            if (x == null || x !in 0..65535) { toast("Entre un nombre de 0 à 65535"); return@setPositiveButton }
            ecrireZone16(code, side, hi, x)
        }.setNegativeButton("Annuler", null).show()
}

internal fun MainActivity.ecrireZone16(code: Int, side: Int, hi: Int, x: Int) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val cle = "dz16Avant_${scufProfile}_${code}_$side"
    if (!prefs.contains(cle)) {
        val o = (0..3).map { advByte(code, side, it) }
        if (o.all { it != null }) prefs.edit().putString(cle, o.joinToString(",")).apply()
    }
    val key = cfgKey(code, scufProfile, side)
    writeAdv(code, side, false) { it[hi] = (x shr 8).toByte(); it[hi + 1] = (x and 0xFF).toByte() }
    memoBloc(code, side)
    if (UneEcriture.capture != null) return   // 3.600
    val envoye = cfg[key]
    main.postDelayed({
        val h = advByte(code, side, hi); val l = advByte(code, side, hi + 1)
        val lu = if (h != null && l != null) h * 256 + l else null
        toast(when {
            cfg[key] === envoye -> "⚠ Pas de réponse de la manette à la relecture : touche « Relire »"
            lu == x -> "✔ La manette a gardé $x %"
            else -> "⚠ Demandé $x %, la manette a gardé $lu %"
        })
        main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 100)
    }, 1500)
}

internal fun MainActivity.remettreZones16(code: Int, side: Int) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val cle = "dz16Avant_${scufProfile}_${code}_$side"
    val o = (prefs.getString(cle, null) ?: return).split(",").mapNotNull { it.toIntOrNull() }
    if (o.size != 4) return
    writeAdv(code, side, false) { for (i in 0..3) it[i] = o[i].toByte() }
    memoBloc(code, side)
    prefs.edit().remove(cle).apply()
    main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 300)
    toast("Octets remis : ${o.joinToString(" ")}")
}

internal fun MainActivity.remettreZones(code: Int, side: Int) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val cle = "dzAvant_${scufProfile}_${code}_$side"
    val p = (prefs.getString(cle, null) ?: return).split(",").mapNotNull { it.toIntOrNull() }
    if (p.size != 2) return
    writeAdv(code, side, false) { it[1] = p[0].toByte(); it[3] = p[1].toByte() }
    memoBloc(code, side)
    prefs.edit().remove(cle).apply()
    main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 300)
    toast("Zones remises : intérieure ${p[0]} %, extérieure ${p[1]} %")
}
