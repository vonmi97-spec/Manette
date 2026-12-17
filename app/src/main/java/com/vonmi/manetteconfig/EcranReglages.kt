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

// Écran des réglages et du diagnostic.

internal fun MainActivity.buildSettings() {
    content.addView(card(
        title("Orientation de l'écran"),
        body("Automatique suit la rotation du téléphone (si la rotation auto est activée)."),
        chipRow(ORIENTATIONS, getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("orientation_v2", 2), ACCENT) { i ->
            getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putInt("orientation_v2", i).apply()
            applyOrientation(); rebuildKeepScroll()
        }
    ))
    buildPollingSection()
    content.addView(card(
        title("Notification du profil"),
        body("À la connexion de la manette puis à chaque changement de profil, une notification indique le profil actif et ce qu'il contient (zones des sticks et des gâchettes, jeux réglés depuis l'appli). Elle s'affiche aussi sur l'écran verrouillé, sans son."),
        switchRow("Notifier le profil actif", notifProfilActif()) { reglerNotifProfil(it) },
        body("Le changement de profil est détecté en lisant le profil actif de la manette toutes les 10 secondes (lecture seule) : la notification peut donc arriver avec jusqu'à 10 secondes de retard. Pour que ça marche écran éteint, l'appli reste active : la petite notification « ManetteConfig suit ta manette » reste affichée tant que la manette est connectée."),
        body(etatCanalProfil()),
        twoButtons("Réglages de la notification", { ouvrirReglagesNotif() }, "Tester (5 s)", { testerNotifProfil() }),
    ))
    content.addView(card(
        title("Placement automatique des points"),
        body("Une courbe n'a que 11 points, reliés par des droites. Quand une courbe se plie vite (départ raide), les points se resserrent là où elle se plie, à la place d'un point tous les 10 %. Ils ne changent que si la manette suit alors la courbe plus fidèlement (au moins 0,5 point de plus) ; sinon, les points restent tous les 10 %. Concerne les courbes des couches et les changements automatiques."),
        switchRow("Placer les points automatiquement", CurvePoints.placementAuto) { on ->
            CurvePoints.placementAuto = on
            getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putBoolean("placementAuto", on).apply()
        },
        body("Les courbes déjà envoyées à la manette ne changent qu'au prochain envoi (réglage de couche, changement automatique, préréglage de jeu).")
    ))
    content.addView(backupCard())
    content.addView(card(
        title("Connexion"),
        TextView(this).apply { text = bleState; textSize = 15f; setTextColor(if (scuf.ready) ACCENT else MUTED); bleStateText = this },
        body("Ferme l'appli SCUF officielle avant d'utiliser celle-ci : la manette n'accepte qu'une appli de réglage à la fois."),
        twoButtons("Choisir la manette", { pickDevice() }, "Déconnecter", { scuf.disconnect(); onState("Non connectée") })
    ))
    content.addView(boutonsStandardCard())
    content.addView(card(
        title("Affichage des menus"),
        body("Touche le titre d'une carte pour la replier ou la déplier."),
        twoButtons("Tout déplier", { pliTout(false) }, "Tout replier", { pliTout(true) })
    ))
    content.addView(card(
        title("Noms des boutons et actions"),
        body("Corrige ou complète le nom d'un code de la manette (mémorisé sur le téléphone)."),
        button("Nommer une action") { nameDialog(true) },
        button("Nommer un bouton physique") { nameDialog(false) }
    ))
    content.addView(card(
        title("À propos"),
        body("Manette Config ${packageManager.getPackageInfo(packageName, 0).versionName}\n" +
            "Outil indépendant, non affilié à SCUF ou Corsair. En cas de souci, la réinitialisation de la manette (voir sa notice) remet tout d'usine.")
    ))
    content.addView(title("Diagnostic"))
    buildScufAdvanced()
}

internal fun MainActivity.buildAdvanced(stick: Boolean) {
    val resolutions = listOf("8 bits", "10 bits", "12 bits")
    for (side in 0..1) {
        val nom = if (stick) (if (side == 0) "joystick gauche" else "joystick droit") else (if (side == 0) "gâchette gauche (L2)" else "gâchette droite (R2)")
        val v = mutableListOf<View>(title("Paramètres avancés — $nom"))
        if (stick) {
            val res = advByte(0x13, side, 2)
            v.add(label("Résolution — le plus petit mouvement détecté"))
            v.add(chipRow(resolutions, res ?: -1, ACCENT2) { i -> writeAdv(0x13, side) { it[2] = i.toByte() } })
            v.add(switchRow("Anti-dérive (recentre le stick s'il dérive)", advByte(0x13, side, 3)?.let { it != 0 }) { c ->
                writeAdv(0x13, side) { it[3] = (if (c) 1 else 0).toByte() } })
            val timer = advByte(0x13, side, 4)
            val timers = listOf(1, 2, 3, 4)
            v.add(label("Minuteur de l'anti-dérive (1 s = le plus court que la manette accepte)"))
            v.add(chipRow(timers.map { "$it s" }, timers.indexOf(timer ?: -1), ACCENT2) { i -> writeAdv(0x13, side) { it[4] = timers[i].toByte() } })
            val ix = advByte(0x13, side, 5)?.let { it != 0 }
            val iy = advByte(0x13, side, 6)?.let { it != 0 }
            v.add(label("Axes inversés — état : " + when {
                ix == null || iy == null -> "pas encore lu"
                !ix && !iy -> "normal"
                !ix && iy -> "haut/bas inversé"
                ix && !iy -> "gauche/droite inversé"
                else -> "haut/bas et gauche/droite inversés"
            }))
            v.add(chipRow(listOf("Normal", "Haut/bas", "Gauche/droite", "Les deux"), when {
                ix == null || iy == null -> -1
                !ix && !iy -> 0
                !ix && iy -> 1
                ix && !iy -> 2
                else -> 3
            }, ACCENT2) { i ->
                writeAdv(0x13, side) { it[5] = (if (i >= 2) 1 else 0).toByte(); it[6] = (if (i == 1 || i == 3) 1 else 0).toByte() } })
            v.add(switchRow("Inverser l'axe X", advByte(0x13, side, 5)?.let { it != 0 }) { c ->
                writeAdv(0x13, side) { it[5] = (if (c) 1 else 0).toByte() } })
            v.add(switchRow("Inverser l'axe Y", advByte(0x13, side, 6)?.let { it != 0 }) { c ->
                writeAdv(0x13, side) { it[6] = (if (c) 1 else 0).toByte() } })
        } else {
            val res = advByte(0x17, side, 1)
            v.add(label("Résolution — le plus petit mouvement détecté"))
            v.add(chipRow(resolutions, res ?: -1, ACCENT2) { i -> writeAdv(0x17, side) { it[1] = i.toByte() } })
            v.add(liveSlider("Actionnement (déclenchement des gâchettes réattribuées)", 0, 100, advByte(0x17, side, 2), "%") { x ->
                writeAdv(0x17, side) { it[2] = x.toByte() } })
            v.add(button("✔ Écrire ces réglages dans la manette") { ecrireGachette(side) })
        }
        if (cfg[cfgKey(if (stick) 0x13 else 0x17, scufProfile, side)] == null) v.add(body("Pas encore lu : connecte la manette puis « Relire »."))
        content.addView(card(*v.toTypedArray()))
    }
}

internal fun MainActivity.buildPollingSection() {
    val actuel = pollingIdx?.let { "${ScufProtocol.POLLING_HZ.getOrNull(it) ?: "?"} Hz" } ?: "pas encore lu"
    content.addView(card(
        title("Taux de réponse (polling)"),
        body("Nombre de fois par seconde où la manette envoie l'état des touches. Sur PS5, la manette est limitée à 250 Hz ; 1000 Hz sert surtout sur PC."),
        label("Réglage actuel : $actuel"),
        label("Taux actif"),
        chipRow(listOf("125 Hz", "250 Hz", "500 Hz", "1000 Hz"), if (pollingIdx != null && pollingIdx in 0..3) pollingIdx!! else -1, ACCENT2) { idx ->
            if (!scuf.ready) { toast("Connecte d'abord la manette"); return@chipRow }
            scuf.send(ScufProtocol.read(ScufProtocol.WRITE_POLLING, idx))
            scuf.send(ScufProtocol.read(ScufProtocol.READ_POLLING))
        },
        button("Relire") { if (scuf.ready) scuf.send(ScufProtocol.read(ScufProtocol.READ_POLLING)) else toast("Connecte d'abord la manette") }
    ))
}

internal fun MainActivity.buildScufAdvanced() {

    configBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    content.addView(card(title("Configuration lue dans la manette"), configBox!!,
        button("Relire") { if (scuf.ready) readConfig(scufProfile) else toast("Connecte d'abord la manette") }))
    refreshConfig()

    bleLogText = TextView(this).apply {
        textSize = 11f; setTextColor(MUTED); typeface = Typeface.MONOSPACE
        text = bleLog.joinToString("\n")
    }
    content.addView(card(title("Journal des échanges"), bleLogText!!))
}

internal fun MainActivity.refreshConfig() {
    val box = configBox ?: return
    box.removeAllViews()
    if (!scuf.ready && cfg.isEmpty()) {
        box.addView(body("Connecte la manette : sa configuration s'affichera automatiquement ici."))
        return
    }
    val pr = scufProfile
    box.addView(body("Profil actif lu : ${pr + 1}" +
        (scufBattery?.let { "   •   Batterie : $it %" } ?: "") +
        (scufSerial?.let { "\nN° de série : $it" } ?: "") +
        scufInfos.entries.joinToString("") { "\n${it.key} : ${it.value}" } +
        (if (scufInfos.isEmpty() && scufInfosLues) "\nFirmware : la manette ne le donne pas en Bluetooth standard (lecture seule, rien n'est écrit)" + (scufInfoBrute?.let { "\nRéponse d'infos brute : $it" } ?: "") else "")))
    for (side in 0..1) {
        val nom = if (side == 0) "gauche" else "droit"
        box.addView(label("Stick $nom — courbe de réponse"))
        val sp = points(cfg[cfgKey(0x63, pr, side)])
        if (sp != null) box.addView(PointsView(this).apply { set(sp) })
        else box.addView(body("pas encore lue"))
        box.addView(body("Points : " + (sp?.joinToString(" ") { "${it.first}→${it.second}" } ?: "—")))
        box.addView(label("Gâchette ${if (side == 0) "L2" else "R2"} — courbe"))
        val tp = points(cfg[cfgKey(0x65, pr, side)])
        if (tp != null) box.addView(PointsView(this).apply { set(tp) })
        else box.addView(body("pas encore lue"))
    }
    box.addView(label("Autres réglages (pas encore identifiés)"))
    box.addView(body((listOf(0x11, 0x13, 0x15, 0x17).flatMap { c ->
        (0..1).map { side -> "${hex2(c)} ${if (side == 0) "G" else "D"} : " + rawData(cfg[cfgKey(c, pr, side)]) }
    }).joinToString("\n")))
    box.addView(label("Boutons assignés à chaque action"))
    box.addView(body(formatRemap()))
}
