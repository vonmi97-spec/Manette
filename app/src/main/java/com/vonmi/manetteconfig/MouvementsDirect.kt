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

// Mouvements en direct, affichage et orientation.

internal fun MainActivity.gachettesSuiviActif(): Boolean {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    return ViseeAPart.actif || ViseeFoot.actif || astucesAgissent() || sousPackActif() || (0..1).any { p.contains("tient_${pr}_$it") || p.contains("relache_${pr}_$it") || p.contains("gLong_${pr}_$it") || p.contains("gDouble_${pr}_$it") ||
        p.contains("gVite_${pr}_$it") || p.contains("gMi_${pr}_$it") || p.contains("sStable_${pr}_$it") || p.contains("sApresTir_${pr}_$it") ||
        (0..1).any { st -> p.contains("sLong_${pr}_${it}_$st") } ||
        (0..1).any { st -> p.contains("sTient_${pr}_${it}_$st") || p.contains("sRelache_${pr}_${it}_$st") } || p.contains("sDeux_${pr}_$it") }
}

/** Vrai tant qu'un stick a un réglage « quand l'autre stick est poussé ou relâché » : le flux des sticks est alors demandé. */
internal fun MainActivity.sticksSuiviActif(): Boolean {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    return ViseeAPart.actif || ViseeFoot.actif || astucesAgissent() || calibrageCoup || raccourciF1Actif() || (0..1).any { p.contains("sPousse_${pr}_$it") || p.contains("sRepos_${pr}_$it") || p.contains("sFond_${pr}_$it") || p.contains("sDeuxSticks_${pr}_$it") ||
        p.contains("sCoup_${pr}_$it") || p.contains("sCoup2_${pr}_$it") || p.contains("sCoupL2_${pr}_$it") || (0..3).any { d -> p.contains("sRot_${pr}_${d}_$it") || p.contains("sRotL2_${pr}_${d}_$it") } || p.contains("sCoupAutre_${pr}_$it") || p.contains("sStable_${pr}_$it") || (0..3).any { d -> p.contains("sDir_${pr}_${d}_$it") } || (0..7).any { d -> p.contains("sCoupDir_${pr}_${d}_$it") } ||
        p.contains("gDeuxSticks_${pr}_$it") || (0..1).any { c -> p.contains("gFond_${pr}_${it}_$c") } ||
        (0..1).any { c -> p.contains("gPousse_${pr}_${it}_$c") || p.contains("gRepos_${pr}_${it}_$c") } }
}

/** Flux demandé : 0 aucun, 1 sticks, 2 gâchettes, 3 les deux (les gâchettes sont ajoutées tant qu'un réglage tenue / lâchée existe, les sticks tant qu'un réglage « autre stick » existe). */
internal fun MainActivity.modeFor(tab: Int): Int {
    if (SanteSticks.actif || TestZone.actif || tab == ONGLET_LIVRE && (Livre.exercice != null || LivreJeux.exercice != null)) return 3   // 4.1
    if (jeuAnticipation().let { it.isNotEmpty() && lectureToujours(it.substringBefore(".")) }) return 3   // 3.626 : sans règle, plus rien n'était lu ni enregistré
    val base = when (tab) { 2 -> if (stickSub == 0) 1 else 0; 3 -> if (trigSub == 0) 2 else 0; ONGLET_IA -> 2; else -> 0 }
    return base or (if (gachettesSuiviActif()) 2 else 0) or (if (sticksSuiviActif()) 1 else 0)
}

/** 0 = aucun flux, 1 = sticks, 2 = gâchettes. */
internal fun MainActivity.setStreams(modeDemande: Int) {
    val mode = modeDemande
    if (!scuf.ready) { streaming = 0; return }
    if (streaming == mode) return
    when (streaming) {
        1 -> scuf.send(ScufProtocol.read(0x2c, 0))
        2 -> { scuf.send(ScufProtocol.read(0x2a, 0)); scuf.send(ScufProtocol.read(0x2e, 0)) }
        3 -> { scuf.send(ScufProtocol.read(0x2c, 0)); scuf.send(ScufProtocol.read(0x2a, 0)); scuf.send(ScufProtocol.read(0x2e, 0)) }
    }
    when (mode) {
        1 -> scuf.send(ScufProtocol.read(0x2c, 1))
        2 -> { scuf.send(ScufProtocol.read(0x2a, 1)); scuf.send(ScufProtocol.read(0x2e, 1)) }
        3 -> { scuf.send(ScufProtocol.read(0x2c, 1)); scuf.send(ScufProtocol.read(0x2a, 1)); scuf.send(ScufProtocol.read(0x2e, 1)) }
    }
    streaming = mode
}

/** Applique tout de suite les zones connues aux vues en direct (sans attendre le flux de la manette). */
internal fun MainActivity.majZonesLive() {
    liveL?.let { it.zoneInt = zone16(0x11, 0, 0); it.zoneExt = zone16(0x11, 0, 2); it.preset = zonesDePreset(0x11, 0); it.invalidate() }
    liveR?.let { it.zoneInt = zone16(0x11, 1, 0); it.zoneExt = zone16(0x11, 1, 2); it.preset = zonesDePreset(0x11, 1); it.invalidate() }
    if (liveT.size == 2) for (k in 0..1) { liveT[k].zoneInt = zone16(0x15, k, 0); liveT[k].zoneExt = zone16(0x15, k, 2); liveT[k].preset = zonesDePreset(0x15, k); liveT[k].invalidate() }
}

@Suppress("DEPRECATION")
internal fun MainActivity.currentDisplay(): android.view.Display? =
    if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay

/** Fréquence d'affichage : toujours le maximum de l'écran (120 Hz sur le Redmi). */
internal fun MainActivity.applyRefresh() {
    val d = currentDisplay() ?: return
    val cur = d.mode
    val target = d.supportedModes.filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
        .maxByOrNull { it.refreshRate }
    val lp = window.attributes
    lp.preferredDisplayModeId = target?.modeId ?: 0
    lp.preferredRefreshRate = target?.refreshRate ?: 0f
    window.attributes = lp
}

internal fun MainActivity.applyOrientation() {
    requestedOrientation = when (getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("orientation_v2", 2)) {
        1 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        2 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        else -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER
    }
}

internal fun MainActivity.isFromController(src: Int) =
    (src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
    (src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK

internal fun MainActivity.handleMotion(ev: MotionEvent) {
    val p = store.active
    val lx = ev.getAxisValue(MotionEvent.AXIS_X); val ly = ev.getAxisValue(MotionEvent.AXIS_Y)
    val rx = ev.getAxisValue(MotionEvent.AXIS_Z); val ry = ev.getAxisValue(MotionEvent.AXIS_RZ)
    val lt = maxOf(ev.getAxisValue(MotionEvent.AXIS_LTRIGGER), ev.getAxisValue(MotionEvent.AXIS_BRAKE))
    val rt = maxOf(ev.getAxisValue(MotionEvent.AXIS_RTRIGGER), ev.getAxisValue(MotionEvent.AXIS_GAS))

    leftStick?.let {
        val (ox, oy) = if (p.leftAxial) processStickAxial(lx, ly, p.leftDeadzone, p.leftSensitivity, p.leftCurve, p.invertLeftY)
            else if (p.leftPenta) processStickPenta(lx, ly, p.leftDeadzone, p.leftSensitivity, p.leftCurve, p.invertLeftY)
            else processStick(lx, ly, p.leftDeadzone, p.leftSensitivity, p.leftCurve, p.invertLeftY)
        it.set(lx, ly, ox, oy, p.leftDeadzone)
    }
    rightStick?.let {
        val (ox, oy) = if (p.rightAxial) processStickAxial(rx, ry, p.rightDeadzone, p.rightSensitivity, p.rightCurve, p.invertRightY)
            else if (p.rightPenta) processStickPenta(rx, ry, p.rightDeadzone, p.rightSensitivity, p.rightCurve, p.invertRightY)
            else processStick(rx, ry, p.rightDeadzone, p.rightSensitivity, p.rightCurve, p.invertRightY)
        it.set(rx, ry, ox, oy, p.rightDeadzone)
    }
    l2View?.set(lt, processTrigger(lt, p.l2Mode, p.l2Threshold))
    r2View?.set(rt, processTrigger(rt, p.r2Mode, p.r2Threshold))
}
