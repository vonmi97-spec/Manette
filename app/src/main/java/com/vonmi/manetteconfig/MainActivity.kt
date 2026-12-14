package com.vonmi.manetteconfig

import android.app.Activity
import android.app.AlertDialog
import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.input.InputManager
import android.os.Build
import android.os.Bundle
import android.os.CombinedVibration
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject

class MainActivity : Activity(), InputManager.InputDeviceListener, ScufBle.Listener {

    private lateinit var store: ProfileStore
    private lateinit var inputManager: InputManager
    private lateinit var content: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var profileText: TextView
    private val tabButtons = mutableListOf<Button>()
    private var currentTab = 0

    // Vues du testeur (non nulles seulement sur l'onglet Test)
    private var leftStick: StickView? = null
    private var rightStick: StickView? = null
    private var l2View: TriggerView? = null
    private var r2View: TriggerView? = null
    private var lamps: Map<Int, ButtonLamp> = emptyMap()
    private var lastKeyText: TextView? = null
    private var paddleCheckText: TextView? = null
    private val pressed = mutableSetOf<Int>()

    private val tabs = listOf("Manette", "Test", "Sticks", "Gâchettes", "Palettes", "Profils", "SCUF ⚡")

    // Liaison directe avec la mémoire de la manette
    private lateinit var scuf: ScufBle
    private val bleLog = ArrayDeque<String>()
    private var bleState = "Non connectée"
    private var bleStateText: TextView? = null
    private var bleLogText: TextView? = null
    private var remapText: TextView? = null
    private var lastRemap: List<Pair<Int, Int?>> = emptyList()
    private var scufProfile = 0

    // Plein écran immersif : barres d'état et de navigation masquées (glisser depuis le bord pour les afficher).
    @Suppress("DEPRECATION")
    private fun pleinEcran() {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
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

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) pleinEcran()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pleinEcran()
        store = ProfileStore(this)
        scuf = ScufBle(applicationContext, this)
        inputManager = getSystemService(Context.INPUT_SERVICE) as InputManager
        window.decorView.setBackgroundColor(BG)
        window.statusBarColor = BG

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(14), dp(14), 0) }

        root.addView(TextView(this).apply {
            text = getString(R.string.app_name); textSize = 24f; setTextColor(TEXT); typeface = Typeface.DEFAULT_BOLD
        })
        statusText = TextView(this).apply { textSize = 13f; setTextColor(MUTED) }
        root.addView(statusText)
        profileText = TextView(this).apply { textSize = 14f; setTextColor(ACCENT); setPadding(0, dp(4), 0, dp(8)) }
        root.addView(profileText)

        val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tabs.forEachIndexed { i, name ->
            val b = Button(this).apply {
                text = name; isAllCaps = false; textSize = 13f
                setOnClickListener { showTab(i) }
            }
            tabButtons.add(b)
            tabRow.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        }
        root.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(tabRow) })

        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(10), 0, dp(30)) }
        root.addView(ScrollView(this).apply { addView(content) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        root.addView(TextView(this).apply {
            text = "© 2026 vonmi97-spec. Tous droits réservés."
            textSize = 11f
            setTextColor(MUTED)
            gravity = android.view.Gravity.CENTER
        })
        setContentView(root)
        refreshHeader()
        showTab(0)
    }

    override fun onResume() {
        super.onResume()
        inputManager.registerInputDeviceListener(this, Handler(Looper.getMainLooper()))
        refreshHeader()
    }

    override fun onDestroy() {
        super.onDestroy()
        scuf.listener = null
        scuf.disconnect()
    }

    override fun onPause() {
        super.onPause()
        inputManager.unregisterInputDeviceListener(this)
        store.save()
    }

    override fun onInputDeviceAdded(deviceId: Int) { refreshHeader(); if (currentTab == 0) showTab(0) }
    override fun onInputDeviceRemoved(deviceId: Int) { refreshHeader(); if (currentTab == 0) showTab(0) }
    override fun onInputDeviceChanged(deviceId: Int) { refreshHeader() }

    // ---------- Manettes ----------

    private fun controllers(): List<InputDevice> = inputManager.inputDeviceIds.mapNotNull { InputDevice.getDevice(it) }
        .filter { d ->
            !d.isVirtual && ((d.sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (d.sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK)
        }

    private fun refreshHeader() {
        val c = controllers()
        statusText.text = if (c.isEmpty()) "● Aucune manette détectée — connecte-la en Bluetooth ou USB"
        else "● Connectée : " + c.joinToString { it.name }
        statusText.setTextColor(if (c.isEmpty()) MUTED else 0xFF4CD964.toInt())
        profileText.text = "Profil actif : ${store.active.name}"
    }

    // ---------- Onglets ----------

    private fun showTab(i: Int) {
        currentTab = i
        tabButtons.forEachIndexed { idx, b ->
            b.background = rounded(if (idx == i) ACCENT else CARD, 40f)
            b.setTextColor(if (idx == i) 0xFF000000.toInt() else TEXT)
        }
        leftStick = null; rightStick = null; l2View = null; r2View = null
        lamps = emptyMap(); lastKeyText = null; paddleCheckText = null
        bleStateText = null; bleLogText = null; remapText = null
        content.removeAllViews()
        when (i) {
            0 -> buildControllerTab()
            1 -> buildTestTab()
            2 -> buildSticksTab()
            3 -> buildTriggersTab()
            4 -> buildPaddlesTab()
            5 -> buildProfilesTab()
            6 -> buildScufTab()
        }
    }

    private fun buildControllerTab() {
        val list = controllers()
        if (list.isEmpty()) {
            content.addView(card(
                title("Aucune manette"),
                body("1. Mets la manette en mode appairage (bouton PS + Create/Share maintenus jusqu'au clignotement).\n" +
                    "2. Sur le téléphone : Paramètres → Bluetooth → appairer le nouvel appareil.\n" +
                    "3. Reviens ici : la manette s'affiche automatiquement.\n\nUn câble USB-C (OTG) fonctionne aussi.")
            ))
        }
        for (d in list) {
            val infos = StringBuilder()
            infos.append("Identifiant : ${hex(d.vendorId)}:${hex(d.productId)}\n")
            infos.append("Descripteur : ${d.descriptor.take(12)}…\n")
            val axes = d.motionRanges.map { MotionEvent.axisToString(it.axis).removePrefix("AXIS_") }
            infos.append("Axes : ${axes.joinToString()}\n")
            if (Build.VERSION.SDK_INT >= 31) {
                val bat = d.batteryState
                if (bat.isPresent && !bat.capacity.isNaN()) infos.append("Batterie : ${(bat.capacity * 100).toInt()} %\n")
                else infos.append("Batterie : non communiquée par la manette\n")
            }
            infos.append("Vibration : ${if (hasVibrator(d)) "disponible" else "non disponible sur ce téléphone"}")
            val testBtn = button("Tester la vibration") { vibrate(d, 400) }
            content.addView(card(title(d.name), body(infos.toString()), testBtn))
        }
        content.addView(card(
            title("À savoir"),
            body("Les onglets Test, Sticks, Gâchettes et Palettes travaillent sur ce que la manette envoie au téléphone. " +
                "L'onglet SCUF ⚡ se connecte au canal de configuration de la SCUF Omega et écrit les assignations " +
                "des palettes directement dans sa mémoire.")
        ))
    }

    private fun buildTestTab() {
        val p = store.active
        content.addView(body("Bouge les sticks et appuie sur les touches. Gris = signal brut, couleur = après tes réglages du profil « ${p.name} »."))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        leftStick = StickView(this, "Stick gauche").also { row.addView(it, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }) }
        rightStick = StickView(this, "Stick droit").also { row.addView(it, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)) }
        content.addView(card(row))
        l2View = TriggerView(this, "L2"); r2View = TriggerView(this, "R2")
        content.addView(card(l2View!!, r2View!!))

        val buttons = listOf(
            KeyEvent.KEYCODE_BUTTON_A to "Croix", KeyEvent.KEYCODE_BUTTON_B to "Rond",
            KeyEvent.KEYCODE_BUTTON_X to "Carré", KeyEvent.KEYCODE_BUTTON_Y to "Triangle",
            KeyEvent.KEYCODE_BUTTON_L1 to "L1", KeyEvent.KEYCODE_BUTTON_R1 to "R1",
            KeyEvent.KEYCODE_BUTTON_L2 to "L2", KeyEvent.KEYCODE_BUTTON_R2 to "R2",
            KeyEvent.KEYCODE_BUTTON_THUMBL to "L3", KeyEvent.KEYCODE_BUTTON_THUMBR to "R3",
            KeyEvent.KEYCODE_DPAD_UP to "Haut", KeyEvent.KEYCODE_DPAD_DOWN to "Bas",
            KeyEvent.KEYCODE_DPAD_LEFT to "Gauche", KeyEvent.KEYCODE_DPAD_RIGHT to "Droite",
            KeyEvent.KEYCODE_BUTTON_SELECT to "Create", KeyEvent.KEYCODE_BUTTON_START to "Options",
            KeyEvent.KEYCODE_BUTTON_MODE to "PS"
        )
        val map = mutableMapOf<Int, ButtonLamp>()
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        buttons.chunked(4).forEach { chunk ->
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            chunk.forEach { (code, name) ->
                val lamp = ButtonLamp(this, name)
                map[code] = lamp
                r.addView(lamp, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            repeat(4 - chunk.size) { r.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)) }
            grid.addView(r)
        }
        lamps = map
        lastKeyText = body("Dernière touche : —")
        content.addView(card(grid, lastKeyText!!))
    }

    private fun buildSticksTab() {
        val p = store.active
        for (left in listOf(true, false)) {
            val curveView = CurveView(this)
            fun upd() = if (left) curveView.set(p.leftDeadzone, p.leftSensitivity, p.leftCurve)
                        else curveView.set(p.rightDeadzone, p.rightSensitivity, p.rightCurve)
            upd()
            content.addView(card(
                title(if (left) "Stick gauche (déplacement)" else "Stick droit (visée / caméra)"),
                curveView,
                slider("Zone morte", 0, 30, if (left) p.leftDeadzone else p.rightDeadzone, "%") {
                    if (left) p.leftDeadzone = it else p.rightDeadzone = it; upd(); store.save()
                },
                slider("Sensibilité", 50, 150, if (left) p.leftSensitivity else p.rightSensitivity, "%") {
                    if (left) p.leftSensitivity = it else p.rightSensitivity = it; upd(); store.save()
                },
                label("Courbe de réponse"),
                spinner(Curve.values().map { it.label }, (if (left) p.leftCurve else p.rightCurve).ordinal) {
                    if (left) p.leftCurve = Curve.values()[it] else p.rightCurve = Curve.values()[it]; upd(); store.save()
                },
                check("Inverser l'axe vertical", if (left) p.invertLeftY else p.invertRightY) {
                    if (left) p.invertLeftY = it else p.invertRightY = it; store.save()
                }
            ))
        }
        content.addView(body("Astuce : vérifie le résultat en direct dans l'onglet Test."))
    }

    private fun buildTriggersTab() {
        val p = store.active
        for (left in listOf(true, false)) {
            content.addView(card(
                title(if (left) "Gâchette L2" else "Gâchette R2"),
                label("Mode"),
                spinner(TriggerMode.values().map { it.label }, (if (left) p.l2Mode else p.r2Mode).ordinal) {
                    if (left) p.l2Mode = TriggerMode.values()[it] else p.r2Mode = TriggerMode.values()[it]; store.save()
                },
                slider("Seuil de déclenchement", 0, 40, if (left) p.l2Threshold else p.r2Threshold, "%") {
                    if (left) p.l2Threshold = it else p.r2Threshold = it; store.save()
                }
            ))
        }
        content.addView(card(
            title("Vibration"),
            slider("Intensité", 0, 100, p.vibration, "%") { p.vibration = it; store.save() },
            button("Tester") { controllers().firstOrNull()?.let { vibrate(it, 400) } ?: toast("Aucune manette connectée") }
        ))
        content.addView(body("Les verrous physiques de gâchettes (bloquée / débloquée) se règlent sur la manette elle-même ; " +
            "le mode « Course courte » simule ici l'effet pour le testeur et sert de référence dans ton profil."))
    }

    private fun buildPaddlesTab() {
        val p = store.active
        paddleCheckText = TextView(this).apply {
            text = "Appuie sur une palette de la manette…"; textSize = 20f; setTextColor(ACCENT)
            typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(12))
        }
        content.addView(card(
            title("Vérifier une palette"),
            body("Appuie sur une palette, un bouton SAX ou une touche G : l'appli affiche la touche réellement envoyée par la manette."),
            paddleCheckText!!
        ))
        val rows = mutableListOf<View>(title("Assignations du profil « ${p.name} »"))
        for ((key, name) in PADDLES) {
            rows.add(label(name))
            rows.add(spinner(TARGETS, TARGETS.indexOf(p.paddles[key] ?: "Aucune").coerceAtLeast(0)) {
                p.paddles[key] = TARGETS[it]; store.save()
            })
        }
        content.addView(card(*rows.toTypedArray()))
        content.addView(body("L'assignation se programme sur la manette (procédure du bouton de profil décrite dans sa notice, " +
            "ou appli officielle du fabricant). Cette fiche te sert d'aide-mémoire par jeu, et la zone ci-dessus confirme que la programmation a bien pris."))
    }

    private fun buildProfilesTab() {
        val names = store.profiles.map { it.name }
        content.addView(card(
            title("Profil actif"),
            spinner(names, store.activeIndex) { store.activeIndex = it; store.save(); refreshHeader() },
            button("Nouveau profil") {
                askName("Profil ${store.profiles.size + 1}") { n ->
                    store.profiles.add(Profile(n)); store.activeIndex = store.profiles.size - 1; saveAndReload()
                }
            },
            button("Dupliquer") {
                askName(store.active.name + " (copie)") { n ->
                    store.profiles.add(store.active.copyAs(n)); store.activeIndex = store.profiles.size - 1; saveAndReload()
                }
            },
            button("Renommer") { askName(store.active.name) { n -> store.active.name = n; saveAndReload() } },
            button("Supprimer") {
                if (store.profiles.size <= 1) { toast("Il faut garder au moins un profil"); return@button }
                AlertDialog.Builder(this).setMessage("Supprimer « ${store.active.name} » ?")
                    .setPositiveButton("Supprimer") { _, _ ->
                        store.profiles.removeAt(store.activeIndex); store.activeIndex = 0; saveAndReload()
                    }.setNegativeButton("Annuler", null).show()
            }
        ))
        content.addView(card(
            title("Préréglages par type de jeu"),
            body("Ajoute un profil prêt à l'emploi, puis ajuste-le."),
            *presets().map { pr ->
                button(pr.name) {
                    store.profiles.add(pr); store.activeIndex = store.profiles.size - 1; saveAndReload()
                    toast("Profil « ${pr.name} » ajouté")
                }
            }.toTypedArray()
        ))
        content.addView(card(
            title("Sauvegarde"),
            button("Partager le profil actif") {
                val i = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"; putExtra(Intent.EXTRA_TEXT, store.active.toJson().toString(2))
                }
                startActivity(Intent.createChooser(i, "Partager le profil"))
            },
            button("Importer depuis le presse-papiers") {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val txt = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
                try {
                    val pr = Profile.fromJson(JSONObject(txt ?: ""))
                    store.profiles.add(pr); store.activeIndex = store.profiles.size - 1; saveAndReload()
                    toast("Profil importé")
                } catch (e: Exception) { toast("Copie d'abord un profil partagé (texte JSON)") }
            }
        ))
    }

    private fun saveAndReload() { store.save(); refreshHeader(); showTab(currentTab) }

    // ---------- Écriture dans la mémoire SCUF ----------

    private fun hex2(v: Int) = "0x" + String.format("%02X", v)

    private fun buildScufTab() {
        content.addView(card(
            title("Mémoire de la manette (SCUF Omega)"),
            body("Connexion Bluetooth directe avec le canal de configuration de la manette, comme l'appli officielle. " +
                "Ferme d'abord l'appli SCUF officielle. Les assignations écrites ici sont enregistrées DANS la manette.\n\n" +
                "Fonction expérimentale : seul le remappage des palettes/boutons est activé. " +
                "En cas de souci, la réinitialisation de la manette (voir sa notice) remet tout d'usine."),
            TextView(this).apply {
                text = bleState; textSize = 15f; setTextColor(ACCENT); setPadding(0, dp(4), 0, dp(4))
                bleStateText = this
            },
            button("Connecter la manette") { pickDevice() },
            button("Déconnecter") { scuf.disconnect(); onState("Non connectée") }
        ))

        paddleCheckText = TextView(this).apply {
            text = "Appuie sur une palette : la touche envoyée s'affiche ici"; textSize = 16f
            setTextColor(ACCENT); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8))
        }
        val codes = (0x01..0x1D).toList()
        val outs = (0x01..0x10).toList()
        var input = 0x12
        var output = 0x01
        remapText = body(formatRemap())
        content.addView(card(
            title("Assignations"),
            label("Profil de la manette"),
            spinner(listOf("Profil 1", "Profil 2", "Profil 3"), scufProfile) { scufProfile = it },
            button("Lire les assignations du profil") {
                if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
                scuf.send(ScufProtocol.readRemap(scufProfile))
            },
            remapText!!,
            label("Entrée (palette / SAX / touche G)"),
            spinner(codes.map { "Entrée " + hex2(it) + inputHint(it) }, codes.indexOf(0x12)) { input = codes[it] },
            label("Doit envoyer la sortie"),
            spinner(outs.map { "Sortie " + hex2(it) }, 0) { output = outs[it] },
            button("Écrire dans la manette") {
                if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
                AlertDialog.Builder(this)
                    .setMessage("Écrire : entrée ${hex2(input)} → sortie ${hex2(output)} dans le profil ${scufProfile + 1} ?")
                    .setPositiveButton("Écrire") { _, _ ->
                        scuf.send(ScufProtocol.writeRemap(scufProfile, input, output))
                        scuf.send(ScufProtocol.readRemap(scufProfile))
                    }
                    .setNegativeButton("Annuler", null).show()
            },
            body("Astuce : après l'écriture, sélectionne ce profil sur la manette et appuie sur la palette ; la touche réellement envoyée s'affiche ci-dessous. Note la correspondance des codes pour la suite."),
            paddleCheckText!!
        ))

        bleLogText = TextView(this).apply {
            textSize = 11f; setTextColor(MUTED); typeface = Typeface.MONOSPACE
            text = bleLog.joinToString("\n")
        }
        content.addView(card(title("Journal des échanges"), bleLogText!!))
    }

    private fun inputHint(code: Int): String = when {
        lastRemap.any { it.first == code && it.second != null && code >= 0x11 } -> "  (assignée)"
        code >= 0x11 -> "  (bouton supplémentaire)"
        else -> ""
    }

    private fun formatRemap(): String {
        if (lastRemap.isEmpty()) return "Aucune table lue pour l'instant."
        val extra = lastRemap.filter { it.first >= 0x11 }
        return "Boutons supplémentaires du profil ${scufProfile + 1} :\n" + extra.joinToString("\n") { (i, o) ->
            "  ${hex2(i)} → " + (o?.let { hex2(it) } ?: "désactivée")
        } + "\n\nBoutons standard modifiés : " +
            (lastRemap.filter { it.first < 0x11 && it.second != null && it.second != it.first }
                .joinToString { "${hex2(it.first)}→${hex2(it.second!!)}" }.ifEmpty { "aucun" })
    }

    private fun pickDevice() {
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 42)
            return
        }
        val adapter = (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        if (adapter == null || !adapter.isEnabled) { toast("Active le Bluetooth"); return }
        @Suppress("MissingPermission")
        val devices = adapter.bondedDevices.toList()
        if (devices.isEmpty()) { toast("Aucun appareil appairé"); return }
        @Suppress("MissingPermission")
        val names = devices.map { (it.name ?: "Sans nom") + "  " + it.address }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Choisis ta manette")
            .setItems(names) { _, which -> scuf.connect(devices[which]) }
            .setNegativeButton("Annuler", null).show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 42 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) pickDevice()
        else if (requestCode == 42) toast("Autorisation Bluetooth nécessaire")
    }

    override fun onLog(line: String) {
        bleLog.addLast(line)
        while (bleLog.size > 60) bleLog.removeFirst()
        bleLogText?.text = bleLog.joinToString("\n")
    }

    override fun onState(state: String) {
        bleState = state
        bleStateText?.text = state
    }

    override fun onPayload(payload: ByteArray) {
        val code = payload[0].toInt() and 0xFF
        when (code) {
            ScufProtocol.READ_REMAP -> ScufProtocol.parseRemap(payload)?.let {
                lastRemap = it
                remapText?.text = formatRemap()
            }
            ScufProtocol.BATTERY -> if (payload.size > 3) onState("Prête ✔ — batterie ${payload[3].toInt() and 0xFF} %")
            ScufProtocol.ACTIVE_PROFILE -> if (payload.size > 3) {
                scufProfile = (payload[3].toInt() and 0xFF).coerceIn(0, 2)
                if (currentTab == 6) showTab(6)
            }
            ScufProtocol.WRITE_REMAP -> toast(if (payload.size > 2 && payload[2].toInt() == 0) "Assignation enregistrée ✔" else "La manette a refusé l'écriture")
        }
    }

    // ---------- Entrées manette ----------

    private fun isFromController(src: Int) =
        (src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
        (src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (isFromController(ev.source) && ev.action == MotionEvent.ACTION_MOVE) {
            handleMotion(ev); return true
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    private fun handleMotion(ev: MotionEvent) {
        val p = store.active
        val lx = ev.getAxisValue(MotionEvent.AXIS_X); val ly = ev.getAxisValue(MotionEvent.AXIS_Y)
        val rx = ev.getAxisValue(MotionEvent.AXIS_Z); val ry = ev.getAxisValue(MotionEvent.AXIS_RZ)
        val lt = maxOf(ev.getAxisValue(MotionEvent.AXIS_LTRIGGER), ev.getAxisValue(MotionEvent.AXIS_BRAKE))
        val rt = maxOf(ev.getAxisValue(MotionEvent.AXIS_RTRIGGER), ev.getAxisValue(MotionEvent.AXIS_GAS))

        leftStick?.let {
            val (ox, oy) = processStick(lx, ly, p.leftDeadzone, p.leftSensitivity, p.leftCurve, p.invertLeftY)
            it.set(lx, ly, ox, oy, p.leftDeadzone)
        }
        rightStick?.let {
            val (ox, oy) = processStick(rx, ry, p.rightDeadzone, p.rightSensitivity, p.rightCurve, p.invertRightY)
            it.set(rx, ry, ox, oy, p.rightDeadzone)
        }
        l2View?.set(lt, processTrigger(lt, p.l2Mode, p.l2Threshold))
        r2View?.set(rt, processTrigger(rt, p.r2Mode, p.r2Threshold))

        // Croix directionnelle signalée par axes HAT sur certaines manettes
        val hx = ev.getAxisValue(MotionEvent.AXIS_HAT_X); val hy = ev.getAxisValue(MotionEvent.AXIS_HAT_Y)
        lamps[KeyEvent.KEYCODE_DPAD_LEFT]?.on = hx < -0.5f || KeyEvent.KEYCODE_DPAD_LEFT in pressed
        lamps[KeyEvent.KEYCODE_DPAD_RIGHT]?.on = hx > 0.5f || KeyEvent.KEYCODE_DPAD_RIGHT in pressed
        lamps[KeyEvent.KEYCODE_DPAD_UP]?.on = hy < -0.5f || KeyEvent.KEYCODE_DPAD_UP in pressed
        lamps[KeyEvent.KEYCODE_DPAD_DOWN]?.on = hy > 0.5f || KeyEvent.KEYCODE_DPAD_DOWN in pressed
        lamps[KeyEvent.KEYCODE_BUTTON_L2]?.on = lt > 0.5f || KeyEvent.KEYCODE_BUTTON_L2 in pressed
        lamps[KeyEvent.KEYCODE_BUTTON_R2]?.on = rt > 0.5f || KeyEvent.KEYCODE_BUTTON_R2 in pressed
    }

    override fun dispatchKeyEvent(ev: KeyEvent): Boolean {
        val fromPad = isFromController(ev.source) || KeyEvent.isGamepadButton(ev.keyCode)
        val captureTab = currentTab == 1 || currentTab == 4 || currentTab == 6
        if (fromPad && captureTab && ev.keyCode != KeyEvent.KEYCODE_BACK) {
            val down = ev.action == KeyEvent.ACTION_DOWN
            if (down) pressed.add(ev.keyCode) else pressed.remove(ev.keyCode)
            lamps[ev.keyCode]?.on = down
            if (down && ev.repeatCount == 0) {
                val n = keyName(ev.keyCode)
                lastKeyText?.text = "Dernière touche : $n"
                paddleCheckText?.text = "Touche reçue : $n"
            }
            return true
        }
        return super.dispatchKeyEvent(ev)
    }

    private fun keyName(code: Int): String = when (code) {
        KeyEvent.KEYCODE_BUTTON_A -> "Croix"
        KeyEvent.KEYCODE_BUTTON_B -> "Rond"
        KeyEvent.KEYCODE_BUTTON_X -> "Carré"
        KeyEvent.KEYCODE_BUTTON_Y -> "Triangle"
        KeyEvent.KEYCODE_BUTTON_L1 -> "L1"
        KeyEvent.KEYCODE_BUTTON_R1 -> "R1"
        KeyEvent.KEYCODE_BUTTON_L2 -> "L2"
        KeyEvent.KEYCODE_BUTTON_R2 -> "R2"
        KeyEvent.KEYCODE_BUTTON_THUMBL -> "L3"
        KeyEvent.KEYCODE_BUTTON_THUMBR -> "R3"
        KeyEvent.KEYCODE_DPAD_UP -> "Haut"
        KeyEvent.KEYCODE_DPAD_DOWN -> "Bas"
        KeyEvent.KEYCODE_DPAD_LEFT -> "Gauche"
        KeyEvent.KEYCODE_DPAD_RIGHT -> "Droite"
        KeyEvent.KEYCODE_BUTTON_START -> "Options"
        KeyEvent.KEYCODE_BUTTON_SELECT -> "Create"
        KeyEvent.KEYCODE_BUTTON_MODE -> "PS"
        else -> KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_")
    }

    // ---------- Vibration ----------

    private fun hasVibrator(d: InputDevice): Boolean =
        if (Build.VERSION.SDK_INT >= 31) d.vibratorManager.vibratorIds.isNotEmpty()
        else @Suppress("DEPRECATION") d.vibrator.hasVibrator()

    private fun vibrate(d: InputDevice, ms: Long) {
        val pct = store.active.vibration
        if (pct == 0) { toast("Vibration réglée à 0 %"); return }
        val amp = (pct * 255 / 100).coerceIn(1, 255)
        val effect = VibrationEffect.createOneShot(ms, amp)
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                if (d.vibratorManager.vibratorIds.isEmpty()) { toast("Vibration non disponible"); return }
                d.vibratorManager.vibrate(CombinedVibration.createParallel(effect))
            } else {
                @Suppress("DEPRECATION")
                val v = d.vibrator
                if (!v.hasVibrator()) { toast("Vibration non disponible"); return }
                v.vibrate(effect)
            }
        } catch (e: Exception) { toast("Vibration impossible : ${e.message}") }
    }

    // ---------- Petits composants UI ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun hex(v: Int) = String.format("%04X", v)
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun rounded(color: Int, r: Float) = GradientDrawable().apply { setColor(color); cornerRadius = r }

    private fun card(vararg children: View): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(CARD, dp(14).toFloat())
        setPadding(dp(14), dp(12), dp(14), dp(12))
        children.forEach { addView(it) }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) }
    }

    private fun title(s: String) = TextView(this).apply {
        text = s; textSize = 17f; setTextColor(TEXT); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, dp(6))
    }

    private fun body(s: String) = TextView(this).apply {
        text = s; textSize = 14f; setTextColor(MUTED); setPadding(0, dp(2), 0, dp(8)); setLineSpacing(0f, 1.15f)
    }

    private fun label(s: String) = TextView(this).apply {
        text = s; textSize = 14f; setTextColor(TEXT); setPadding(0, dp(8), 0, dp(2))
    }

    private fun button(s: String, onClick: () -> Unit) = Button(this).apply {
        text = s; isAllCaps = false; setTextColor(0xFF000000.toInt())
        background = rounded(ACCENT, dp(10).toFloat())
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
    }

    private fun slider(name: String, min: Int, max: Int, value: Int, suffix: String, onChange: (Int) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val lbl = label("$name : $value $suffix")
        val sb = SeekBar(this).apply {
            this.max = max - min
            progress = (value - min).coerceIn(0, max - min)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = p + min
                    lbl.text = "$name : $v $suffix"
                    if (fromUser) onChange(v)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        box.addView(lbl); box.addView(sb)
        return box
    }

    private fun spinner(items: List<String>, selected: Int, onSelect: (Int) -> Unit): Spinner = Spinner(this).apply {
        adapter = object : ArrayAdapter<String>(this@MainActivity, android.R.layout.simple_spinner_item, items) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                (super.getView(position, convertView, parent) as TextView).apply { setTextColor(ACCENT); textSize = 15f }
        }.also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        setSelection(selected.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
        var first = true
        onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (first) { first = false; return }
                onSelect(position)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun check(s: String, value: Boolean, onChange: (Boolean) -> Unit) = CheckBox(this).apply {
        text = s; isChecked = value; setTextColor(TEXT)
        setOnCheckedChangeListener { _, c -> onChange(c) }
    }

    private fun askName(def: String, onOk: (String) -> Unit) {
        val et = EditText(this).apply { setText(def); selectAll() }
        AlertDialog.Builder(this).setTitle("Nom du profil").setView(et)
            .setPositiveButton("OK") { _, _ ->
                val n = et.text.toString().trim()
                if (n.isNotEmpty()) onOk(n)
            }
            .setNegativeButton("Annuler", null).show()
    }
}
