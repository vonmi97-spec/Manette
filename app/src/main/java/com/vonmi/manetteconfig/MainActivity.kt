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

    private var rootView: LinearLayout? = null
    private var scrollView: ScrollView? = null
    private var topBar: LinearLayout? = null

    /** Hauteur visible en horizontal ; 0 en vertical (les vues gardent alors leur taille habituelle). */
    private fun hauteurUtile(): Int {
        if (!paysage()) return 0
        val h = scrollView?.height ?: 0
        val ecran = resources.displayMetrics.heightPixels
        return if (h in 1 until ecran) h else ecran - dp(100)
    }
    private lateinit var headerState: TextView
    private var boutonsAvance = false
    private var scufActive: Int? = null

    // Liaison directe avec la mémoire de la manette
    private lateinit var scuf: ScufBle
    private val bleLog = ArrayDeque<String>()
    private var bleState = "Non connectée"
    private var bleStateText: TextView? = null
    private var bleLogText: TextView? = null
    private var remapText: TextView? = null
    private var lastRemap: List<Pair<Int, Int?>> = emptyList()
    private var scufProfile = 0
    private val cfg = mutableMapOf<String, ByteArray>()
    private var scufSerial: String? = null
    private var scufBattery: Int? = null
    private var configBox: LinearLayout? = null
    private val stickType = intArrayOf(0, 0)
    private val stickSens = intArrayOf(100, 100)
    private val stickDz = intArrayOf(5, 5)
    private val refreshCfg = Runnable { refreshConfig() }
    private val rebuildR = Runnable { rebuildKeepScroll() }

    // Noms appris des codes (sorties = actions, entrées = boutons physiques)
    private val outNames = mutableMapOf<Int, String>()
    private val inNames = mutableMapOf<Int, String>()


    /** Enregistre l'erreur d'un plantage pour l'afficher à l'ouverture suivante. */
    private fun installCrashReporter() {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                val sw = java.io.StringWriter(); e.printStackTrace(java.io.PrintWriter(sw))
                getSharedPreferences("crash", MODE_PRIVATE).edit()
                    .putString("trace", "Version ${try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Throwable) { "?" }}\n" + sw.toString().take(6000))
                    .commit()
            } catch (_: Throwable) { }
            prev?.uncaughtException(t, e)
        }
    }

    private fun showLastCrash() {
        val pr = getSharedPreferences("crash", MODE_PRIVATE)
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
    private fun pleinEcran() {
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

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) releaseAll()
        if (hasFocus) try { pleinEcran() } catch (_: Throwable) { }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashReporter()
        try { pleinEcran() } catch (_: Throwable) { }
        store = ProfileStore(this)
        scuf = ScufBle(applicationContext, this)
        loadNames()
        try { loadState() } catch (_: Throwable) { getSharedPreferences("etat", MODE_PRIVATE).edit().clear().apply() }
        if (outNames.isEmpty()) { outNames[0x08] = "Croix"; saveNames() }
        inputManager = getSystemService(Context.INPUT_SERVICE) as InputManager
        window.decorView.setBackgroundColor(BG)
        window.statusBarColor = BG

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        rootView = root

        // Barre du haut : son contenu dépend de l'écran (voir refreshBarre)
        val haut = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topBar = haut
        root.addView(haut)
        headerState = TextView(this).apply {
            textSize = 12f; setTextColor(MUTED); gravity = Gravity.CENTER; setPadding(dp(16), dp(2), dp(16), dp(2))
            setOnClickListener { if (!scuf.ready) pickDevice() else relire() }
        }
        root.addView(headerState)
        // anciens éléments génériques (conservés invisibles)
        statusText = TextView(this); profileText = TextView(this)

        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(4), dp(14), dp(16)) }
        root.addView(ScrollView(this).apply { addView(content); scrollView = this }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        root.addView(TextView(this).apply {
            text = "© 2026 vonmi97-spec. Tous droits réservés."
            textSize = 10f; setTextColor(MUTED); gravity = Gravity.CENTER
        })
        window.navigationBarColor = BG

        setContentView(root)
        try { applyOrientation() } catch (_: Throwable) { }
        try { applyRefresh() } catch (_: Throwable) { }
        refreshHeader()
        showTab(0)
        showLastCrash()
        try { autoConnect() } catch (_: Throwable) { }
        if (savedInstanceState == null) try { animationOuverture() } catch (_: Throwable) { }
    }

    /** Écran d'ouverture : le titre apparaît en grossissant, un trait orange se déploie, puis tout s'efface. */
    private fun animationOuverture() {
        val overlay = android.widget.FrameLayout(this).apply { setBackgroundColor(BG); isClickable = true }
        val colonne = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        val titre = TextView(this).apply {
            text = "Manette Config"; textSize = 30f; setTextColor(0xFFFFFFFF.toInt()); gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD; alpha = 0f; scaleX = 0.8f; scaleY = 0.8f
        }
        val trait = View(this).apply { setBackgroundColor(ACCENT); scaleX = 0f }
        val sous = TextView(this).apply {
            text = "SCUF Omega"; textSize = 14f; setTextColor(MUTED); gravity = Gravity.CENTER; alpha = 0f
        }
        colonne.addView(titre)
        colonne.addView(trait, LinearLayout.LayoutParams(dp(140), dp(3)).apply { topMargin = dp(12); bottomMargin = dp(10) })
        colonne.addView(sous)
        overlay.addView(colonne, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        addContentView(overlay, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        titre.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(600).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
        trait.animate().scaleX(1f).setStartDelay(300).setDuration(700).start()
        sous.animate().alpha(1f).setStartDelay(600).setDuration(400).start()
        overlay.postDelayed({
            overlay.animate().alpha(0f).setDuration(400).withEndAction { (overlay.parent as? ViewGroup)?.removeView(overlay) }.start()
        }, 1600)
    }

    override fun onResume() {
        super.onResume()
        inputManager.registerInputDeviceListener(this, Handler(Looper.getMainLooper()))
        refreshHeader()
        if (::content.isInitialized) setStreams(modeFor(currentTab))
        main.removeCallbacks(pollAutoTick); if (pollAutoOn()) main.post(pollAutoTick)
    }

    override fun onDestroy() {
        super.onDestroy()
        scuf.listener = null
        scuf.disconnect()
    }

    override fun onPause() {
        super.onPause()
        releaseAll()
        setStreams((if (gachettesSuiviActif()) 2 else 0) or (if (sticksSuiviActif()) 1 else 0))
        saveState()
        inputManager.unregisterInputDeviceListener(this)
        store.save()
    }

    override fun onInputDeviceAdded(deviceId: Int) { refreshHeader(); if (currentTab == 0) showTab(0) }
    override fun onInputDeviceRemoved(deviceId: Int) { refreshHeader(); if (currentTab == 0) showTab(0) }
    override fun onInputDeviceChanged(deviceId: Int) { refreshHeader() }

    // ---------- Manettes ----------

    private fun controllers(): List<InputDevice> = inputManager.inputDeviceIds.toList().mapNotNull { InputDevice.getDevice(it) }
        .filter { d ->
            !d.isVirtual && !d.name.lowercase().startsWith("uinput") && ((d.sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (d.sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK)
        }

    private fun paysage() = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    private fun refreshHeader() {
        if (!::headerState.isInitialized) return
        if (scuf.ready) {
            headerState.text = "● $bleState  ·  touche pour relire"
            headerState.setTextColor(ACCENT); headerState.background = null
            headerState.setPadding(dp(16), dp(2), dp(16), dp(2))
        } else {
            headerState.text = "Connecter la manette  ·  $bleState"
            headerState.setTextColor(0xFF000000.toInt()); headerState.background = rounded(ACCENT, dp(18).toFloat())
            headerState.setPadding(dp(16), dp(4), dp(16), dp(4))
        }
        headerState.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(2) }
        // Marge sur les côtés en horizontal, pour l'encoche de l'écran
        val marge = if (paysage()) dp(24) else 0
        rootView?.setPadding(marge, 0, marge, 0)
        // En horizontal, laisser la place de l'heure (à gauche) et de la batterie (à droite)
        if (paysage()) topBar?.setPadding(dp(76), dp(6), dp(98), 0) else topBar?.setPadding(dp(8), dp(28), dp(8), 0)
        val accueil = currentTab == 0
        topBar?.visibility = if (accueil) View.GONE else View.VISIBLE
        headerState.visibility = if (accueil) View.GONE else View.VISIBLE
        refreshBarre()
    }

    private val TITRES = listOf("Manette Config", "Boutons", "Joysticks", "Gâchettes", "Modes", "Paramètres", "Configurer")

    private fun enAvance() = when (currentTab) { 1 -> boutonsAvance; 2 -> stickSub == 1; 3 -> trigSub == 1; else -> false }

    private fun ouvrirAvance(oui: Boolean) {
        when (currentTab) {
            1 -> boutonsAvance = oui
            2 -> stickSub = if (oui) 1 else 0
            3 -> trigSub = if (oui) 1 else 0
        }
        releaseAll()
        showTab(currentTab)
    }

    /** Un cran en arrière : Avancé → écran simple → accueil. Faux si on est déjà à l'accueil. */
    private fun reculer(): Boolean {
        if (enAvance()) ouvrirAvance(false)
        else if (currentTab in 1..3) showTab(6)
        else if (currentTab != 0) showTab(0)
        else return false
        return true
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        @Suppress("DEPRECATION")
        if (!reculer()) super.onBackPressed()
    }

    /** Barre du haut : retour, nom de l'écran, puis Avancé et profil. */
    private fun refreshBarre() {
        val bar = topBar ?: return
        bar.removeAllViews()
        fun pastille(texte: CharSequence, fond: Int, couleur: Int, onClick: () -> Unit) = TextView(this).apply {
            text = texte; textSize = 13f; gravity = Gravity.CENTER; setTextColor(couleur); maxLines = 1
            setPadding(dp(12), 0, dp(12), 0); background = rounded(fond, dp(18).toFloat())
            setOnClickListener { onClick() }
        }
        fun ajouter(v: View) = bar.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34))
            .apply { marginStart = dp(6) })
        if (currentTab != 0) bar.addView(pastille(if (enAvance() || currentTab in 1..3) "← Retour" else "← Accueil", CHIP, TEXT) { reculer() },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)))
        bar.addView(TextView(this).apply {
            text = TITRES[currentTab.coerceIn(0, 6)] + if (enAvance()) " — Avancé" else ""
            textSize = 17f; setTextColor(TEXT); typeface = Typeface.DEFAULT_BOLD; maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(dp(10), 0, dp(4), 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (currentTab in 1..3 && !enAvance()) ajouter(pastille("Avancé", CARD, ACCENT) { ouvrirAvance(true) })
        if (currentTab != 5) {
            val couleur = listOf(0xFF2F5BFF.toInt(), 0xFF9A9CA3.toInt(), 0xFF4CD137.toInt())[scufProfile]
            val nom = android.text.SpannableString("●  Profil ${scufProfile + 1} ▾")
            nom.setSpan(android.text.style.ForegroundColorSpan(couleur), 0, 1, 0)
            ajouter(pastille(nom, CARD, TEXT) { choisirProfil() })
        }
    }

    private fun barButton(texte: String, onClick: () -> Unit) = TextView(this).apply {
        text = texte; textSize = 12f; setTextColor(TEXT); gravity = Gravity.CENTER_VERTICAL; maxLines = 2
        ellipsize = android.text.TextUtils.TruncateAt.END
        setPadding(dp(14), dp(2), dp(14), dp(2)); background = rounded(CARD, dp(14).toFloat())
        setOnClickListener { onClick() }
    }

    private fun choisirProfil() {
        val noms = Array(3) { "Profil ${it + 1}" + if (scufActive == it) "  (actif sur la manette)" else "" }
        AlertDialog.Builder(this).setTitle("Profil à régler")
            .setSingleChoiceItems(noms, scufProfile) { d, i ->
                d.dismiss()
                if (i != scufProfile) { scufProfile = i; if (scuf.ready) readConfig(i); refreshHeader(); rebuildKeepScroll() }
            }
            .setNegativeButton("Annuler", null).show()
    }

    // ---------- Onglets ----------

    private fun showTab(i: Int) {
        if (i != currentTab) releaseAll()
        if (i != 1) detector = null
        currentTab = i
        refreshHeader()
        leftStick = null; rightStick = null; l2View = null; r2View = null
        lamps = emptyMap(); lastKeyText = null; paddleCheckText = null
        bleStateText = null; bleLogText = null; remapText = null; configBox = null; controllerView = null
        inversionSwitch = null
        liveL = null; liveR = null; liveT = emptyList(); liveInfo = null; assistText = null
        if (i != 2 && assistPhase in 1..2) assistPhase = 0
        setStreams(modeFor(i))
        content.removeAllViews()
        try {
            when (i) {
                0 -> buildHome()
                1 -> buildButtons()
                2 -> buildSticks()
                3 -> buildTriggers()
                4 -> buildPresetsTab()
                6 -> buildConfigurer()
                else -> buildSettings()
            }
        } catch (e: Throwable) {
            val sw = java.io.StringWriter(); e.printStackTrace(java.io.PrintWriter(sw))
            content.addView(card(title("Erreur d'affichage"),
                body("Cet écran n'a pas pu s'afficher. Envoie ce message pour que ce soit corrigé :\n\n" + sw.toString().take(1500))))
        }
        (content.parent as? ScrollView)?.scrollTo(0, 0)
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

    private var scufSection = 0
    private var controllerView: ControllerView? = null
    private var detectPending = false

    private fun pliTout(replie: Boolean) {
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val e = prefs.edit()
        if (replie) {
            for (i in 0..5) { showTab(i); for (k in 0 until content.childCount) {
                val c = content.getChildAt(k) as? LinearLayout ?: continue
                val t = c.getChildAt(0) as? TextView ?: continue
                if (t.tag == "titre") e.putBoolean("pli_" + t.text.toString().removePrefix("▾  ").removePrefix("▸  ")
                    .substringBefore(" (").substringBefore(" — actif").substringBefore(" — profil"), true)
            } }
        } else prefs.all.keys.filter { it.startsWith("pli_") }.forEach { e.remove(it) }
        e.remove("pli_Affichage des menus")
        e.apply()
        showTab(5)
        toast(if (replie) "Tous les menus sont repliés" else "Tous les menus sont dépliés")
    }

    private fun twoButtons(a: String, fa: () -> Unit, b: String, fb: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
        addView(button(a, fa), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        addView(button(b, fb), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    }

    private fun relire() { if (scuf.ready) readConfig(scufProfile) else { toast("Connexion à la manette…"); autoConnect() } }

    /** Le choix du profil est maintenant dans l'en-tête (toujours visible). */
    private fun profileSelector(): View = View(this).apply { visibility = View.GONE }

    // ----- Mode Boost -----

    private val BOOST = listOf("Léger", "Fort", "Max", "Très lent", "Ultra lent", "Ultra max", "Infini ∞", "Sans limite ♾️")
    /** Ordre d'affichage : une ligne pour les niveaux lents, une pour les rapides. */
    private val BOOST_LIGNES = listOf(listOf(4, 3), listOf(0, 1, 2), listOf(5, 6, 7))
    private fun boostLent(level: Int) = level == 3 || level == 4

    /** Courbe de boost : réponse forte dès le début, 100 % atteint plus tôt. */
    private fun boostPoints(stick: Boolean, level: Int): List<Pair<Int, Int>> =
        if (boostLent(level)) CurvePoints.slow(if (level == 4) 4.0 else 2.5) else (0..10).map { i ->
        val x = i / 10f
        val y = if (stick) {
            val p = listOf(1.6f, 2.2f, 3.0f, 0f, 0f, 5.0f, 40f, 400f)[level]
            1f - Math.pow((1f - x).toDouble(), p.toDouble()).toFloat()
        } else (x * listOf(1.5f, 2f, 3f, 0f, 0f, 6f, 100f, 1000f)[level]).coerceAtMost(1f)
        i * 10 to if (i == 0) 0 else (y * 100).toInt().coerceIn(0, 100)
    }

    private val NOMS_COTES = listOf("Stick gauche", "Stick droit", "Gâchette L2", "Gâchette R2")

    /** Sticks et gâchettes concernés par le Boost. */
    private fun boostSel(pr: Int): Set<String> {
        if (!boostActive(pr)) return emptySet()
        val raw = getSharedPreferences("etat", MODE_PRIVATE).getString("boostSel_$pr", null)
        return if (raw != null) Cotes.lire(raw) else Cotes.depuisCible(boostCible(pr))
    }

    private fun ultraSel(pr: Int): Set<String> = Cotes.lire(getSharedPreferences("etat", MODE_PRIVATE).getString("ultra_$pr", null))

    private fun nomsCotes(sel: Set<String>) =
        if (sel.size == 4) "partout" else Cotes.TOUS.indices.filter { Cotes.TOUS[it] in sel }.joinToString { NOMS_COTES[it].lowercase() }
    private val STICK_CODES = listOf(0x63, 0x11)
    private val TRIGGER_CODES = listOf(0x65, 0x15)

    /** Réglages modifiés par le boost : 0 = sticks et gâchettes, 1 = sticks, 2 = gâchettes. */
    private fun boostCible(pr: Int): Int {
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        // Ancienne option « sticks seulement » (v3.8 à v3.10)
        return prefs.getInt("boostCible_$pr", if (prefs.getBoolean("boostSticks_$pr", false)) 1 else 0)
    }

    // ----- Modes combinables : assistant, jeux, Hauteur, sensibilité, course, Boost, Ultra-rapide -----
    // Une seule sauvegarde des réglages d'origine (base_<profil>) ; la manette reçoit toujours
    // le résultat recalculé à partir de cette base et de tous les modes actifs.

    private val LAYER_CODES = listOf(0x63, 0x65, 0x11, 0x13, 0x15)

    private fun baseMap(pr: Int): MutableMap<String, String> =
        (getSharedPreferences("etat", MODE_PRIVATE).getString("base_$pr", "") ?: "").split(";")
            .filter { it.contains("=") }.associate { it.substringBefore("=") to it.substringAfter("=") }.toMutableMap()

    /** Reprend les sauvegardes séparées des versions précédentes dans la base commune. */
    private fun migrateLayers(pr: Int) {
        migrerHauteur(pr)
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val names = listOf("hauts_${pr}_0", "hauts_${pr}_1", "boost_$pr", "ultra_$pr")
        val old = names.filter { prefs.getString(it, "")?.contains("=") == true }
        val ancienJeu = gamePresets().firstOrNull { prefs.getString("${it.id}_$pr", "")?.contains("=") == true }
        val ancienAssistant = prefs.getString("auto_$pr", "")?.contains("=") == true
        if (old.isEmpty() && ancienJeu == null && !ancienAssistant) return
        val base = baseMap(pr)
        val ed = prefs.edit()
        for (name in old) {
            val entries = prefs.getString(name, "")!!.split(";").filter { it.contains("=") }
            entries.forEach { e -> base.getOrPut(e.substringBefore("=")) { e.substringAfter("=") } }
            ed.putString(name, if (name.startsWith("ultra_")) entries.map { it.substringBefore(":") }.distinct().joinToString(",") else "on")
        }
        fun reprendre(name: String) {
            prefs.getString(name, "")!!.split(";").filter { it.contains("=") }
                .forEach { e -> base.getOrPut(e.substringBefore("=")) { e.substringAfter("=") } }
            ed.remove(name)
        }
        if (ancienJeu != null) { reprendre("${ancienJeu.id}_$pr"); ed.putString("game_$pr", ancienJeu.id) }
        // Les mesures de l'ancien assistant ne sont pas connues : seule sa sauvegarde est reprise.
        if (ancienAssistant) reprendre("auto_$pr")
        ed.putString("base_$pr", base.entries.joinToString(";") { "${it.key}=${it.value}" }).apply()
    }

    private fun jeuActif(pr: Int): GamePreset? {
        // Préréglages de jeux retirés de l'appli : plus aucun n'est appliqué
        if (true) return null
        val id = getSharedPreferences("etat", MODE_PRIVATE).getString("game_$pr", null) ?: return null
        return gamePresets().firstOrNull { it.id == id }
    }

    private class Mesure(val anti: Boolean, val timer: Int, val dzMin: Int, val pts: List<Pair<Int, Int>>)

    private fun assistantActif(pr: Int, side: Int): Mesure? {
        val raw = getSharedPreferences("etat", MODE_PRIVATE).getString("assist_${pr}_$side", null) ?: return null
        val tete = raw.substringBefore("|").split(",").mapNotNull { it.toIntOrNull() }
        val pts = strToPts(raw.substringAfter("|")) ?: return null
        return if (tete.size == 3) Mesure(tete[0] == 1, tete[1], tete[2], pts) else null
    }

    private fun modesActifs(pr: Int): List<String> {
        migrateLayers(pr)
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val l = mutableListOf<String>()
        if (assistantActif(pr, 0) != null) l.add("🎯 Assistant")
        jeuActif(pr)?.let { l.add("🎮 ${it.titre.substringBefore(" —")}") }
        hauteurActive(pr)?.let { l.add("🕹️ Hauteur : $it") }
        for (side in 0..1) sensIndex(pr, side)?.let { i ->
            SENSIBILITES.getOrNull(i)?.let { l.add("🎯 Sensibilité ${if (side == 0) "gauche" else "droite"} : ${it.first}") }
        }
        for (side in 0..1) anneauFin(pr, side)?.let { l.add("⭕ Anneau ${if (side == 0) "gauche" else "droit"} : 100 % à $it %") }
        for (side in 0..1) courseFin(pr, side)?.let { l.add("⚡ Course ${if (side == 0) "L2" else "R2"} : 100 % ${if (it == CurvePoints.ULTRA_LONGUE) "au fond (ultra longue)" else "à $it %"}") }
        if (boostActive(pr)) l.add("⚡ Boost ${BOOST[prefs.getInt("boostLevel_$pr", 1)]} (${nomsCotes(boostSel(pr))})")
        val ultra = ultraSel(pr)
        if (ultra.isNotEmpty()) l.add("🚀 Ultra-rapide ${prefs.getInt("ultraEnd_$pr", 5)} % (${nomsCotes(ultra)})")
        for ((kind, nom) in listOf("stick" to "sticks", "trig" to "gâchettes")) {
            val c = NEUTRE_CATS.filter { neutre(pr, kind, it) }
            val cis = (0..1).map { courbeIntensite(pr, kind, it) }
            if (cis.any { it != 0 }) l.add("🎚️ Courbe réglée à la main sur les $nom : gauche ${cis[0]}, droite ${cis[1]}")
            if (c.isNotEmpty()) l.add("⏸ Neutralisé sur les $nom : ${c.joinToString { when (it) { "zones" -> "zones"; "courbe" -> "courbe"; else -> "anti-dérive" } }}")
        }
        for ((kind, nom) in listOf("stick" to "sticks", "trig" to "gâchettes")) {
            val a = zonePlus(pr, kind, 0); val b = zonePlus(pr, kind, 1)
            if (a > 0 || b > 0) l.add("➕ Zones $nom : intérieure +$a %, extérieure +$b %")
        }
        if (l.isEmpty() && baseMap(pr).isNotEmpty()) l.add("Anciens réglages à remettre")
        return l
    }

    private fun oublierModes(pr: Int) {
        val ed = getSharedPreferences("etat", MODE_PRIVATE).edit()
        for (n in listOf("boost_", "boostSticks_", "boostCible_", "boostSel_", "ultra_", "game_", "auto_")) ed.remove("$n$pr")
        for (kind in listOf("stick", "trig")) for (z in 0..1) ed.remove("zonePlus_${pr}_${kind}_$z")
        for (kind in listOf("stick", "trig")) { for (c in NEUTRE_CATS) { ed.remove("neutre_${pr}_${kind}_$c"); for (sd in 0..1) ed.remove("neutre_${pr}_${kind}_${c}_$sd") }; for (sd in 0..1) { ed.remove("tresRaide_${pr}_${kind}_$sd"); ed.remove("ultraRaide_${pr}_${kind}_$sd") }; ed.remove("courbeInt_${pr}_$kind"); for (sd in 0..1) ed.remove("courbeInt_${pr}_${kind}_$sd") }
        for (side in 0..1) for (n in listOf("hauts_", "hauteur_", "hautCurve_", "sens_", "course_", "assist_", "anneau_")) ed.remove("$n${pr}_$side")
        ed.apply()
        hautDraft.remove("$pr:0"); hautDraft.remove("$pr:1")
    }

    private fun modesCard(): View {
        val pr = scufProfile
        val actifs = modesActifs(pr)
        val v = mutableListOf<View>(
            title("📋 Modes actifs — profil ${pr + 1}"),
            body(if (actifs.isEmpty()) "Aucun mode actif." else actifs.joinToString("\n") { "• $it" })
        )
        if (actifs.isNotEmpty()) v.add(button("Tout désactiver (remettre mes réglages d'origine)") {
            if (!layersReady()) return@button
            AlertDialog.Builder(this).setMessage("Désactiver tous les modes du profil ${pr + 1} et remettre tes réglages d'origine ?")
                .setPositiveButton("Tout désactiver") { _, _ ->
                    if (!scuf.ready || scufProfile != pr) return@setPositiveButton
                    oublierModes(pr)
                    applyLayers()
                }.setNegativeButton("Annuler", null).show()
        })
        return card(*v.toTypedArray())
    }

    /** Photo des réglages d'un profil, sans les modes, pour y revenir après des essais. */
    private fun backupCard(): View {
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val date = prefs.getString("profilDate_$pr", null)
        val v = mutableListOf<View>(
            title("💾 Sauvegarde du profil ${pr + 1}"),
            body("Enregistre les courbes, zones mortes, réglages avancés et taux de réponse (sans les modes actifs). " +
                "L'assignation des boutons n'est pas comprise. " + (date?.let { "Dernière sauvegarde : $it." } ?: "Aucune sauvegarde."))
        )
        v.add(button("Sauvegarder maintenant") {
            if (!layersReady()) return@button
            fun enregistrer() {
                val base = baseMap(pr)
                val entries = ScufProtocol.SIDE_READS.flatMap { c -> (0..1).mapNotNull { side ->
                    val k = cfgKey(c, pr, side)
                    (base[k] ?: cfg[k]?.let { ScufProtocol.hex(it).replace(" ", "") })?.let { "$k=$it" }
                } }.toMutableList()
                (base["poll"] ?: pollingIdx?.toString())?.let { entries.add("poll=$it") }
                val quand = java.text.SimpleDateFormat("dd/MM à HH:mm", java.util.Locale.FRANCE).format(java.util.Date())
                prefs.edit().putString("profil_$pr", entries.joinToString(";")).putString("profilDate_$pr", quand).apply()
                toast("Profil ${pr + 1} sauvegardé ✔")
                rebuildKeepScroll()
            }
            if (date == null) enregistrer()
            else AlertDialog.Builder(this).setMessage("Remplacer la sauvegarde du $date ?")
                .setPositiveButton("Remplacer") { _, _ -> enregistrer() }.setNegativeButton("Annuler", null).show()
        })
        if (date != null) v.add(button("Restaurer cette sauvegarde") {
            if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
            AlertDialog.Builder(this).setMessage("Désactiver les modes et remettre la sauvegarde du $date sur le profil ${pr + 1} ?")
                .setPositiveButton("Restaurer") { _, _ ->
                    if (!scuf.ready || scufProfile != pr) return@setPositiveButton
                    oublierModes(pr)
                    prefs.edit().remove("base_$pr").apply()
                    prefs.getString("profil_$pr", "")!!.split(";").forEach { restoreEntry(it) }
                    scuf.send(ScufProtocol.read(ScufProtocol.READ_POLLING))
                    main.postDelayed({ rebuildKeepScroll() }, 1500)
                    startVerify()
                }.setNegativeButton("Annuler", null).show()
        })
        return card(*v.toTypedArray())
    }

    /** Vrai si tous les réglages nécessaires sont connus ; sinon lance une lecture. */
    private fun layersReady(avertir: Boolean = true): Boolean {
        if (!scuf.ready) { if (avertir) toast("Connecte d'abord la manette"); return false }
        val pr = scufProfile
        migrateLayers(pr)
        val base = baseMap(pr)
        val missing = LAYER_CODES.any { c -> (0..1).any { side -> val k = cfgKey(c, pr, side); k !in base && cfg[k] == null } }
        if (missing) { if (avertir) toast("Réglages pas encore lus : patiente un instant"); readConfig(pr) }
        return !missing
    }

    /** Intensité de la courbe réglée à la main (−100 doux … +100 vif), 0 = aucune. */
    /** Intensité propre à un côté (gauche 0 / droit 1) ; à défaut, l'ancienne valeur commune aux deux côtés. */
    private fun courbeIntensite(pr: Int, kind: String, side: Int): Int {
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        return prefs.getInt("courbeInt_${pr}_${kind}_$side", prefs.getInt("courbeInt_${pr}_$kind", 0))
    }

    /** Adaptation automatique : active par défaut, l'interrupteur la coupe. */
    private fun adaptationAuto(pr: Int, kind: String) =
        getSharedPreferences("etat", MODE_PRIVATE).getBoolean("adapt_${pr}_$kind", true)

    /** Niveau de raideur de la courbe d'un côté : 0 aucun, 1 raide, 2 très raide / ultra raide. */
    private fun niveauRaide(pr: Int, kind: String, side: Int): Int = when {
        ultraRaide(pr, kind, side) -> 2
        tresRaide(pr, kind, side) -> 1
        courbeIntensite(pr, kind, side) >= 9000 -> 2
        courbeIntensite(pr, kind, side) >= 1000 -> 1
        else -> 0
    }

    /** Course adaptée à une forme de gâchette : 100 % atteint à ce pourcentage (au moins 10 % imposé par l'appli). */
    private fun formeCourse(c: Curve): Int = when (c) {
        Curve.AGGRESSIVE, Curve.XBOX_INSTANT, Curve.ENHANCED_PLUS, Curve.ENHANCED_PRO, Curve.CODA -> 10
        Curve.LINEAR, Curve.SMOOTH -> 100
        else -> 25
    }

    /** Préréglage de stick choisi, mémorisé pour qu'il s'applique automatiquement. */
    private fun saveStickPreset(side: Int, pts: List<Pair<Int, Int>>?) {
        val pr = scufProfile
        val ed = getSharedPreferences("etat", MODE_PRIVATE).edit()
        if (pts == null) ed.remove("stickPre_${pr}_$side") else ed.putString("stickPre_${pr}_$side", ptsToStr(pts))
        ed.apply()
    }

    private fun stickPreset(pr: Int, side: Int): List<Pair<Int, Int>>? =
        getSharedPreferences("etat", MODE_PRIVATE).getString("stickPre_${pr}_$side", null)?.let { strToPts(it) }

    /** Préréglage de gâchette choisi, mémorisé pour qu'il s'applique automatiquement. */
    private fun saveTrigPreset(side: Int, pts: List<Pair<Int, Int>>?) {
        val pr = scufProfile
        val ed = getSharedPreferences("etat", MODE_PRIVATE).edit()
        if (pts == null) ed.remove("trigPre_${pr}_$side") else ed.putString("trigPre_${pr}_$side", ptsToStr(pts))
        ed.apply()
    }

    private fun trigPreset(pr: Int, side: Int): List<Pair<Int, Int>>? =
        getSharedPreferences("etat", MODE_PRIVATE).getString("trigPre_${pr}_$side", null)?.let { strToPts(it) }

    /** Type de courbe imposé par la hauteur du stick (ou la course de la gâchette), si l'adaptation automatique est active : 2 ultra raide, 1 très raide, 0 réglable ; null si pas de règle. */
    private fun raideurHauteur(pr: Int, kind: String, side: Int): Int? {
        if (!adaptationAuto(pr, kind)) return null
        // Gâchettes : la course choisie fait le même travail que la hauteur des sticks (course courte = réponse vive)
        if (kind == "trig") return when (courseFin(pr, side)) {
            1, 2 -> 2
            5, 10 -> 1
            null -> null
            else -> 0
        }
        if (kind != "stick") return null
        return when (hauteurActive(pr, side)) {
            "ultra" -> 2
            "haut" -> 1
            null -> null
            else -> 0
        }
    }

    private fun tresRaide(pr: Int, kind: String, side: Int): Boolean =
        raideurHauteur(pr, kind, side)?.let { it == 1 }
            ?: getSharedPreferences("etat", MODE_PRIVATE).getBoolean("tresRaide_${pr}_${kind}_$side", false)

    private fun ultraRaide(pr: Int, kind: String, side: Int): Boolean =
        raideurHauteur(pr, kind, side)?.let { it == 2 }
            ?: getSharedPreferences("etat", MODE_PRIVATE).getBoolean("ultraRaide_${pr}_${kind}_$side", false)

    private val ULTRA_RAIDE = listOf(0 to 60, 1 to 100, 2 to 100, 3 to 100, 5 to 100, 8 to 100, 12 to 100, 20 to 100, 40 to 100, 70 to 100, 100 to 100)

    private val TRES_RAIDE = listOf(0 to 25, 1 to 100, 2 to 100, 3 to 100, 5 to 100, 8 to 100, 12 to 100, 20 to 100, 40 to 100, 70 to 100, 100 to 100)

    private fun courbePerso(pr: Int, kind: String, side: Int): List<Pair<Int, Int>>? =
        if (ultraRaide(pr, kind, side)) ULTRA_RAIDE else if (tresRaide(pr, kind, side)) TRES_RAIDE else courbeDepuis(courbeIntensite(pr, kind, side))

    /** Courbe pour une intensité [t] (−1000 doux … +1000 départ raide), null si 0. */
    private fun courbeDepuis(t: Int): List<Pair<Int, Int>>? {
        return when {
            // Points rapprochés au départ (la manette les accepte) : plus t monte, plus le début de course est raide
            t > 0 -> {
                // Au-delà de 25000 (curseur 500) : la courbe démarre au-dessus de zéro (essai, la manette peut refuser)
                val decal = if (t > 25000) ((t - 25000) / 39000.0 * 50.0).toInt().coerceIn(0, 90) else 0
                listOf(0, 1, 2, 3, 5, 8, 12, 20, 40, 70, 100).map { x ->
                    x to maxOf(decal, Math.round(100.0 * (1.0 - Math.pow(1.0 - x / 100.0, 1.0 + minOf(t, 25000) / 100.0 * 3.0))).toInt().coerceIn(0, 100))
                }
            }
            t < 0 -> precise(1.0 + (-t) / 100.0 * 1.5)
            else -> null
        }
    }

    /** Courbe obtenue en combinant les modes actifs d'un côté, plus le Boost au niveau [boost] ; null si rien n'agit. */
    private fun courbeModes(pr: Int, code: Int, side: Int, boost: Int?): List<Pair<Int, Int>>? {
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val stick = code == 0x63
        val ultra = prefs.getInt("ultraEnd_$pr", 5).takeIf { "$code:$side" in ultraSel(pr) }
        val jeu = jeuActif(pr)
        val boostPts = boost?.let { boostPoints(stick, it) }
        // La courbe réglée à la main passe en premier : sa grille de points (rapprochés au départ) est conservée
        if (!stick) return CurvePoints.layered(ultra, courbePerso(pr, "trig", side), trigPreset(pr, side), jeu?.let { if (side == 0) it.l2 else it.r2 },
            courseFin(pr, side)?.let { when (it) {
                CurvePoints.LONGUE -> CurvePoints.longue()
                CurvePoints.ULTRA_LONGUE -> CurvePoints.ultraLongue()
                else -> CurvePoints.travel(it)
            } }, boostPts)
        val hauteur = hauteurActive(pr, side)?.let { id -> HAUTEURS.firstOrNull { it.id == id } }
        return CurvePoints.layered(ultra, courbePerso(pr, "stick", side), stickPreset(pr, side), anneauFin(pr, side)?.let { CurvePoints.anneau(it) }, assistantActif(pr, side)?.pts, jeu?.let { if (side == 0) it.stickL else it.stickR },
            // Hauteur ≥ 1 : la raideur passe par le curseur de courbe (réglé automatiquement) ; sinon courbe douce propre à la hauteur
            hauteur?.let { h -> prefs.getString("hautCurve_${pr}_$side", null)?.let { strToPts(it) } ?: hauteurPoints(h) },
            sensIndex(pr, side)?.let { SENSIBILITES.getOrNull(it)?.second }, boostPts)
    }

    /** Recalcule et écrit les réglages du profil courant selon les modes actifs. */
    private fun applyLayers() {
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val base = baseMap(pr)
        val boost = boostActive(pr)
        val level = prefs.getInt("boostLevel_$pr", 1)
        val cotesBoost = boostSel(pr)
        val off = listOf(8, 12, 15, 0, 0, 20, 25, 40).getOrElse(level) { 15 }
        val jeu = jeuActif(pr)
        for (side in 0..1) {
            val height = hauteurActive(pr, side)?.let { id -> HAUTEURS.firstOrNull { it.id == id } }
            val mesure = assistantActif(pr, side)
            val stickBoost = "99:$side" in cotesBoost
            val triggerBoost = "101:$side" in cotesBoost
            val zoneStick = jeu?.let { if (side == 0) it.dzStickL else it.dzStickR }
            val zoneGachette = jeu?.let { if (side == 0) it.dzL2 else it.dzR2 }
            // Forme du stick : la plus ouverte entre celle du jeu actif et celles des couches allumées (0 cercle, 1 carré arrondi, 2 carré)
            val formeJeu = formeFinale(pr, side)
            for (code in LAYER_CODES) {
                val key = cfgKey(code, pr, side)
                val kind = if (code == 0x63 || code == 0x11 || code == 0x13) "stick" else "trig"
                val nZones = neutreS(pr, kind, "zones", side); val nAnti = neutreS(pr, kind, "anti", side)
                val curve = if (code == 0x63 || code == 0x65)
                    (if (neutreS(pr, kind, "courbe", side)) (courbePerso(pr, kind, side) ?: (0..10).map { it * 10 to it * 10 })
                     else courbeModes(pr, code, side, level.takeIf { if (code == 0x63) stickBoost else triggerBoost })) else null
                val adapt = adaptationAuto(pr, kind) && niveauRaide(pr, kind, side) > 0
                val touched = curve != null || adapt || ((code == 0x11 || code == 0x15) && nZones) || (code == 0x13 && nAnti) ||
                    (code == 0x11 && (jeu != null || height != null || stickBoost || mesure != null || zonePlusActive(pr, "stick"))) ||
                    (code == 0x13 && (height != null || mesure != null || formeJeu != null)) ||
                    (code == 0x15 && (jeu != null || triggerBoost || gachetteLongue(pr, side) || courseFin(pr, side) == 2 || zonePlusActive(pr, "trig")))
                if (!touched) {
                    base.remove(key)?.let { restoreEntry("$key=$it") }
                    continue
                }
                val original = base.getOrPut(key) { ScufProtocol.hex(cfg[key]!!).replace(" ", "") }
                if (curve != null) { sendCurve(code, side, curve); continue }
                val bytes = ByteArray(original.length / 2) { i -> original.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
                if (bytes.size < 4) continue
                val data = bytes.copyOfRange(3, bytes.size)
                val calcule = plusZones(pr, code, when (code) {
                    0x11 -> Zones.stick(data, zoneStick, height?.let { it.dzMinMax to it.dzMax },
                        off.takeIf { stickBoost && !boostLent(level) }, mesure?.dzMin)
                    0x15 -> Zones.trigger(data, zoneGachette, off.takeIf { triggerBoost && !boostLent(level) }).also { d ->
                        // Gâchette longue : zone morte de départ au plus bas que la manette accepte
                        if ((gachetteLongue(pr, side) || courseFin(pr, side) == 2) && d.size >= 4) d[1] = 1
                    }
                    else -> data.also { d ->
                        if (height != null) d[0] = if (height.carre) 2 else 0
                        else if (formeJeu != null) d[0] = formeJeu.toByte()
                        if (mesure != null && d.size >= 5) { d[3] = (if (mesure.anti) 1 else 0).toByte(); d[4] = mesure.timer.toByte() }
                    }
                })
                // Neutralisation par catégorie (interrupteurs « Réglages actifs ») : appliquée en dernier
                val fin = calcule.copyOf()
                if (nZones && (code == 0x11 || code == 0x15)) for (i in 0 until minOf(4, fin.size)) fin[i] = 0
                if (nAnti && code == 0x13 && fin.size >= 4) fin[3] = 0
                // Adaptation automatique : une courbe raide demande une zone intérieure minimale et l'anti-dérive
                if (adapt) {
                    val niveau = niveauRaide(pr, kind, side)
                    if (!nZones && (code == 0x11 || code == 0x15) && fin.size >= 4) {
                        val mini = if (code == 0x11) (if (niveau == 2) 15 else 8) else (if (niveau == 2) 4 else 2)
                        val actuel = (fin[0].toInt() and 0xFF) * 256 + (fin[1].toInt() and 0xFF)
                        if (actuel < mini) { fin[0] = 0; fin[1] = mini.toByte() }
                    }
                    if (!nAnti && code == 0x13 && fin.size >= 5) { fin[3] = 1; if (fin[4].toInt() == 0) fin[4] = 1 }
                }
                sendBlock(code, side, fin)
            }
        }
        // Taux : celui choisi pour le jeu actif, sinon celui du Boost (250 Hz par défaut, limite PS5), sinon celui d'avant
        val taux: Int? = null   // le Boost ne force plus de taux : le polling reste celui choisi
        if (taux != null) {
            base.getOrPut("poll") { "${pollingIdx ?: -1}" }
            scuf.send(ScufProtocol.read(ScufProtocol.WRITE_POLLING, taux))
        } else base.remove("poll")?.let { restoreEntry("poll=$it") }
        scuf.send(ScufProtocol.read(ScufProtocol.READ_POLLING))
        val ed = prefs.edit()
        if (base.isEmpty()) ed.remove("base_$pr")
        else ed.putString("base_$pr", base.entries.joinToString(";") { "${it.key}=${it.value}" })
        ed.apply()
        main.postDelayed({ rebuildKeepScroll() }, 1500)
        startVerify()
    }

    private val NEUTRE_CATS = listOf("zones", "courbe", "anti")

    /** Vrai si la catégorie [cat] (zones, courbe, anti) des sticks ou gâchettes ([kind] : stick, trig) est neutralisée. */
    private fun neutre(pr: Int, kind: String, cat: String) = neutreS(pr, kind, cat, 0) || neutreS(pr, kind, cat, 1)

    /** Même chose pour un seul côté (0 gauche, 1 droit) ; à défaut, l'ancien réglage commun aux deux côtés. */
    private fun neutreS(pr: Int, kind: String, cat: String, side: Int): Boolean {
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        return prefs.getBoolean("neutre_${pr}_${kind}_${cat}_$side", prefs.getBoolean("neutre_${pr}_${kind}_$cat", false))
    }

    /** Courbe très raide au départ avec 11 points rapprochés au début : à 2 % de course ≈ 45 %, à 12 % ≈ 98 %. */
    private fun courbeRaide(): List<Pair<Int, Int>> =
        listOf(0, 1, 2, 3, 5, 8, 12, 20, 40, 70, 100).map { x ->
            x to Math.round(100.0 * (1.0 - Math.pow(1.0 - x / 100.0, 30.0))).toInt().coerceIn(0, 100)
        }

    private fun essaiCourbeRaide(code: Int) {
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val raide = courbeRaide()
        for (side in 0..1) {
            val orig = points(cfg[cfgKey(code, pr, side)])
            val pk = "cbAvant_${pr}_${code}_$side"
            if (!prefs.contains(pk) && orig != null && orig.size == 11) prefs.edit().putString(pk, ptsToStr(orig)).apply()
            sendCurve(code, side, raide)
        }
        main.postDelayed({
            val lus = (0..1).map { points(cfg[cfgKey(code, pr, it)]) }
            toast(when {
                lus.all { it == raide } -> "✔ La manette a gardé les 11 points rapprochés : le début de course est raide"
                lus.all { it != null } -> "⚠ La manette a modifié les points. Lu : ${lus[0]?.joinToString(" ") { "${it.first}:${it.second}" }}"
                else -> "⚠ Pas de réponse : touche « Relire »"
            })
            main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 100)
        }, 2000)
    }

    private fun remettreCourbeRaide(code: Int) {
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        for (side in 0..1) {
            val pk = "cbAvant_${pr}_${code}_$side"
            prefs.getString(pk, null)?.let { strToPts(it) }?.let { sendCurve(code, side, it) }
            prefs.edit().remove(pk).apply()
        }
        toast("Courbe d'avant l'essai remise")
        main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 1500)
    }

    private fun neutreActif(pr: Int) = listOf("stick", "trig").any { k -> NEUTRE_CATS.any { neutre(pr, k, it) } }

    /** Interrupteurs « Réglages actifs » : chaque catégorie coupée est mise en neutre (zones à 0, courbe linéaire, anti-dérive coupée). */
    private fun neutreCard(kind: String): View {
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val cats = if (kind == "stick") NEUTRE_CATS else listOf("zones", "courbe")
        fun regler(cat: String, actif: Boolean) {
            if (!layersReady()) { rebuildKeepScroll(); return }
            prefs.edit().putBoolean("neutre_${pr}_${kind}_$cat", !actif).putBoolean("neutre_${pr}_${kind}_${cat}_0", !actif).putBoolean("neutre_${pr}_${kind}_${cat}_1", !actif).apply()
            applyLayers()
        }
        val v = ArrayList<View>()
        v.add(title(if (kind == "stick") "Réglages actifs — sticks (profil ${pr + 1})" else "Réglages actifs — gâchettes (profil ${pr + 1})"))
        v.add(body("Un bloc par " + (if (kind == "stick") "stick" else "gâchette") + ". Un interrupteur coupé remet ce réglage au neutre (zone 0, courbe droite, pas d'anti-dérive)."))
        val cotes = if (kind == "stick") listOf("Stick gauche", "Stick droit") else listOf("Gâchette L2", "Gâchette R2")
        v.add(switchRow("🤖 Adaptation automatique des autres réglages", adaptationAuto(pr, kind)) { on ->
            if (!layersReady()) { rebuildKeepScroll(); return@switchRow }
            prefs.edit().putBoolean("adapt_${pr}_$kind", on).apply()
            applyLayers() })
        v.add(body("Active par défaut. Quand une courbe raide est choisie (très raide, ultra raide, ou curseur à 100 ou plus), l'appli règle seule la zone intérieure au minimum utile" + (if (kind == "stick") " (8 % très raide, 15 % ultra raide) et active l'anti-dérive" else " (2 % très raide, 4 % ultra raide)") + ". Ce sont des règles fixes, pas une vraie IA ; un réglage coupé reste coupé." + (if (kind == "stick") " Pour les sticks, la hauteur choisit aussi le type : ultra hauts → ultra raide, hauts → très raide, mi-hauteur et plus bas → réglable." else " Pour les gâchettes, la course choisit aussi le type : 100 % à 2 % ou moins → ultra raide, 100 % à 5 % ou 10 % → très raide, sinon réglable.")))
        fun bascule(cat: String, sd: Int) = { actif: Boolean ->
            if (!layersReady()) rebuildKeepScroll() else {
                prefs.edit().putBoolean("neutre_${pr}_${kind}_${cat}_$sd", !actif).apply()
                applyLayers()
            }
        }
        // Curseur de −100 à +100 ; la valeur envoyée croît au carré, pour régler finement près du centre
        fun versT(c: Int) = Integer.signum(c) * Math.round(Math.pow(Math.abs(c) / 100.0, 2.0) * 1000.0).toInt()
        fun versCurseur(t: Int) = Integer.signum(t) * Math.round(Math.sqrt(Math.abs(t) / 1000.0) * 100.0).toInt()
        for (sd in 0..1) {
            val bloc = ArrayList<View>()
            bloc.add(switchRow("Zones mortes", !neutreS(pr, kind, "zones", sd), bascule("zones", sd)))
            if (kind == "stick") bloc.add(switchRow("Anti-dérive", !neutreS(pr, kind, "anti", sd), bascule("anti", sd)))
            bloc.add(switchRow("Courbes des préréglages (en plus de la courbe ci-dessous)", !neutreS(pr, kind, "courbe", sd), bascule("courbe", sd)))
            val mode = if (ultraRaide(pr, kind, sd)) 2 else if (tresRaide(pr, kind, sd)) 1 else 0
            bloc.add(label("Ma courbe pour ${cotes[sd].lowercase()}"))
            bloc.add(chipRow(listOf("Réglable", "🚀 Très raide", "⚡ Ultra raide"), mode, ACCENT) { i ->
                if (!layersReady()) { rebuildKeepScroll(); return@chipRow }
                prefs.edit().putBoolean("tresRaide_${pr}_${kind}_$sd", i == 1).putBoolean("ultraRaide_${pr}_${kind}_$sd", i == 2).apply()
                applyLayers() })
            val vue = CourbeApercu(this).apply { pts = courbePerso(pr, kind, sd) ?: (0..10).map { it * 10 to it * 10 } }
            bloc.add(vue)
            when (mode) {
                1 -> bloc.add(body("Très raide : démarre à 25 %, atteint 100 % dès 1 % de course."))
                2 -> bloc.add(body("Ultra raide : démarre à 60 %, atteint 100 % dès 1 % de course. Garde la zone morte intérieure."))
                else -> bloc.add(liveSlider("◀ Doux · Raide ▶  (0 = droite)", -5000, 5000, versCurseur(courbeIntensite(pr, kind, sd)), "",
                    onProgress = { c -> vue.pts = courbeDepuis(versT(c)) ?: (0..10).map { it * 10 to it * 10 }; vue.invalidate() }) { c ->
                    if (!layersReady()) { rebuildKeepScroll(); return@liveSlider }
                    prefs.edit().putInt("courbeInt_${pr}_${kind}_$sd", versT(c)).apply()
                    applyLayers() })
            }
            v.add(repliable(cotes[sd], bloc, couleur = couleurCote(kind == "stick", sd)))
        }
        v.add(dualCurveCard(kind == "stick"))
        return card(*v.toTypedArray())
    }

    private fun boostActive(pr: Int) = getSharedPreferences("etat", MODE_PRIVATE).contains("boost_$pr")

    // ----- Vérification : relecture de la manette et comparaison avec ce qui a été envoyé -----
    private val verifyExpect = mutableMapOf<String, ByteArray>()
    private val verifyRun = Runnable { verifyNow() }
    /** Vrai quand les réglages viennent d'un changement d'action de gâchette : la vérification reste silencieuse (sauf si un réglage n'est pas confirmé). */
    private var verifSilencieuse = false

    private fun startVerify() {
        main.removeCallbacks(verifyRun)
        main.postDelayed(verifyRun, 3000)
    }

    private fun verifyNow() {
        val silence = verifSilencieuse
        verifSilencieuse = false
        if (verifyExpect.isEmpty()) return
        val pr = scufProfile
        val noms = mapOf(0x63 to "courbe stick", 0x65 to "courbe gâchette", 0x11 to "zones mortes stick", 0x15 to "zones mortes gâchette", 0x13 to "réglages avancés stick")
        val ko = mutableListOf<String>()
        for ((k, attendu) in verifyExpect) {
            val parts = k.split(":")
            val lu = cfg[k]?.let { if (it.size > 3) it.copyOfRange(3, it.size) else null }
            if (lu == null || !lu.copyOf(minOf(lu.size, attendu.size)).contentEquals(attendu.copyOf(minOf(lu.size, attendu.size))) || lu.size < attendu.size) {
                val code = parts[0].toIntOrNull() ?: 0; val side = parts.getOrNull(2)?.toIntOrNull() ?: 0
                ko.add("${noms[code] ?: hex2(code)} ${if (side == 0) "gauche" else "droit(e)"}")
            }
        }
        val total = verifyExpect.size
        val avecCourbes = verifyExpect.keys.any { it.startsWith("${0x63}:") || it.startsWith("${0x65}:") }
        verifyExpect.clear()
        val heure = java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE).format(java.util.Date())
        val res = if (ko.isEmpty()) "✔ Vérifié à $heure : $total/$total réglages confirmés dans la manette"
                  else "⚠ Vérifié à $heure : ${total - ko.size}/$total confirmés. Non confirmés : ${ko.joinToString()}"
        getSharedPreferences("etat", MODE_PRIVATE).edit().putString("verif_$pr", res).apply()
        if (silence && ko.isEmpty()) { rebuildKeepScroll(); return }
        AlertDialog.Builder(this).setTitle(if (ko.isEmpty()) "Réglages appliqués ✔" else "Vérification")
            .setMessage(res + if (ko.isEmpty()) "" else "\n\nRéessaie avec la manette bien connectée (Relire, puis réactive l'interrupteur).")
            .setPositiveButton("OK", null)
            .apply {
                if (!avecCourbes) return@apply
                val box = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), 0)
                    addView(curvesRow(0x63, "Joystick gauche", "Joystick droit"))
                    addView(curvesRow(0x65, "Gâchette L2", "Gâchette R2"))
                }
                setView(ScrollView(this@MainActivity).apply { addView(box) })
            }.show()
        rebuildKeepScroll()
    }

    /** Moment du dernier envoi d'écriture et de la dernière lecture reçue, par bloc (code:profil:côté). */
    private val envoiMs = mutableMapOf<String, Long>()
    private val lectureMs = mutableMapOf<String, Long>()
    /** Vrai pendant un changement automatique : les blocs déjà en place dans la manette ne sont pas réécrits. */
    private var ecritureMinimale = false

    /** Vrai si le bloc [cle] contient déjà [attendu] d'après une lecture faite après notre dernière écriture : inutile de le réécrire. */
    private fun dejaEnPlace(cle: String, attendu: ByteArray): Boolean {
        if (!ecritureMinimale) return false
        val lu = cfg[cle]?.let { if (it.size > 3) it.copyOfRange(3, it.size) else null } ?: return false
        if (lu.size < attendu.size || !lu.copyOf(attendu.size).contentEquals(attendu)) return false
        return (lectureMs[cle] ?: 0L) > (envoiMs[cle] ?: 0L)
    }

    private fun sendCurve(read: Int, side: Int, pts: List<Pair<Int, Int>>) {
        val cle = cfgKey(read, scufProfile, side)
        val attendu = byteArrayOf(pts.size.toByte()) + ByteArray(pts.size * 2) { i -> (if (i % 2 == 0) pts[i / 2].first else pts[i / 2].second).toByte() }
        verifyExpect[cle] = attendu
        if (dejaEnPlace(cle, attendu)) return
        envoiMs[cle] = System.currentTimeMillis()
        val args = mutableListOf(scufProfile, side, pts.size)
        pts.forEach { args.add(it.first); args.add(it.second) }
        scuf.send(ScufProtocol.read(read + 1, *args.toIntArray()))
        scuf.send(ScufProtocol.read(read, scufProfile, side))
    }

    private fun sendBlock(read: Int, side: Int, data: ByteArray) {
        val cle = cfgKey(read, scufProfile, side)
        verifyExpect[cle] = data.copyOf()
        // La mémoire des zones suit ce qui est envoyé (préréglages compris), sinon la remise automatique l'annulerait
        if ((read == 0x11 || read == 0x15) && data.size >= 4) getSharedPreferences("etat", MODE_PRIVATE).edit()
            .putString(cleZone(scufProfile, read, side), (0..3).joinToString(",") { (data[it].toInt() and 0xFF).toString() }).apply()
        if (dejaEnPlace(cle, data)) return
        envoiMs[cle] = System.currentTimeMillis()
        val args = intArrayOf(scufProfile, side) + IntArray(data.size) { data[it].toInt() and 0xFF }
        scuf.send(ScufProtocol.read(read + 1, *args))
        scuf.send(ScufProtocol.read(read, scufProfile, side))
    }

    private fun activateBoost(level: Int, cotes: Set<String>) {
        if (!layersReady()) return
        val pr = scufProfile
        getSharedPreferences("etat", MODE_PRIVATE).edit()
            .putString("boost_$pr", "on").putInt("boostLevel_$pr", level).putString("boostSel_$pr", cotes.joinToString(",")).apply()
        applyLayers()
        toast("Boost ${BOOST[level]} activé sur le profil ${pr + 1} ⚡")
    }

    private fun restoreBoost() {
        if (!layersReady()) return
        val pr = scufProfile
        getSharedPreferences("etat", MODE_PRIVATE).edit()
            .remove("boost_$pr").remove("boostLevel_$pr").remove("boostSticks_$pr").remove("boostCible_$pr").remove("boostSel_$pr").apply()
        applyLayers()
        toast("Boost retiré du profil ${pr + 1}")
    }

    /** Remet dans la manette un réglage sauvegardé avant le boost (« clé=octets » ou « poll=n »). */
    private fun restoreEntry(entry: String) {
        val kv = entry.split("=", limit = 2); if (kv.size != 2) return
        val (k, v) = kv[0] to kv[1]
        if (k == "poll") { v.toIntOrNull()?.takeIf { it in 0..3 }?.let { scuf.send(ScufProtocol.read(ScufProtocol.WRITE_POLLING, it)) }; return }
        val parts = k.split(":")
        if (parts.size != 3 || v.length % 2 != 0) return
        val code = parts[0].toInt(); val side = parts[2].toInt()
        val bytes = ByteArray(v.length / 2) { i -> v.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        if (bytes.size < 4) return
        if (code == 0x63 || code == 0x65) points(bytes)?.let { sendCurve(code, side, it) }
        else sendBlock(code, side, bytes.copyOfRange(3, bytes.size))
    }

    private fun boostCard(): View {
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val actif = boostActive(pr)
        var niveau = prefs.getInt("boostLevel_$pr", 1)
        val sel = boostSel(pr)
        val apercu = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun majApercu() {
            apercu.removeAllViews()
            val base = baseMap(pr)
            val choisis = boostSel(pr)
            for ((code, noms) in listOf(0x63 to listOf("Stick gauche", "Stick droit"), 0x65 to listOf("Gâchette L2", "Gâchette R2"))) {
                val ligne = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                for (side in 0..1) {
                    // Boost éteint : on montre ce que donnerait le niveau choisi sur chaque côté
                    val avec = choisis.isEmpty() || "$code:$side" in choisis
                    val cle = cfgKey(code, pr, side)
                    val origine = base[cle]?.let { h -> points(ByteArray(h.length / 2) { k -> h.substring(k * 2, k * 2 + 2).toInt(16).toByte() }) }
                        ?: points(cfg[cle])
                    val pts = courbeModes(pr, code, side, niveau.takeIf { avec }) ?: origine
                    val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    col.addView(label(noms[side] + if (avec) "" else " (sans Boost)"))
                    col.addView(if (pts != null) PointsView(this).apply { set(pts) } else body("pas encore lue"))
                    ligne.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (side == 0) marginEnd = dp(8) })
                }
                apercu.addView(ligne)
            }
            val notes = mutableListOf(if (choisis.isEmpty()) "Aperçu : Boost ${BOOST[niveau]} pas encore activé, combiné aux autres modes actifs."
                else "Courbes avec tous les modes actifs.")
            if (!boostLent(niveau)) notes.add("Le Boost règle aussi la zone morte maximale (${listOf(8, 12, 15, 0, 0, 20, 25, 40)[niveau]} %), non dessinée ici.")
            if (ultraSel(pr).isNotEmpty()) notes.add("Ultra-rapide est prioritaire : sur ses côtés, le niveau de Boost ne change pas la courbe.")
            apercu.addView(body(notes.joinToString("\n")))
        }
        majApercu()
        val chips = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun majChips() {
            chips.removeAllViews()
            for (ligne in BOOST_LIGNES) {
                chips.addView(chipRow(ligne.map { BOOST[it] }, if (actif) ligne.indexOf(niveau) else -1, ACCENT) { k ->
                    if (!layersReady()) { rebuildKeepScroll(); return@chipRow }
                    val i = ligne[k]
                    if (actif && niveau == i) restoreBoost()
                    else { niveau = i; activateBoost(i, boostSel(pr).ifEmpty { Cotes.TOUS.toSet() }) }
                    main.postDelayed({ rebuildKeepScroll() }, 1500)
                })
            }
        }
        majChips()
        val interrupteurs = Cotes.TOUS.mapIndexed { i, cote ->
            switchRow("Boost : ${NOMS_COTES[i]}", cote in sel) { on ->
                if (!layersReady()) { rebuildKeepScroll(); return@switchRow }
                val nouveau = if (on) boostSel(pr) + cote else boostSel(pr) - cote
                if (nouveau.isEmpty()) restoreBoost() else activateBoost(niveau, nouveau)
            }
        }
        return card(
            title("⚡ Mode Boost" + if (actif) " — actif (${BOOST[prefs.getInt("boostLevel_$pr", 1)]})" else ""),
            body("Profil ${pr + 1}. Léger → Sans limite : réponse plus forte, 100 % atteint plus tôt. Ultra lent et Très lent : l'inverse. Touche le niveau actif pour le retirer ; tes réglages d'avant reviennent."),
            label("Niveau (un seul à la fois)"), chips, apercu,
            *interrupteurs.toTypedArray()
        )
    }

    // ----- Assistant de réglage automatique des sticks -----

    private var assistPhase = 0          // 0 attente, 1 repos, 2 rotation, 3 résultats
    private var assistLeft = 0
    private val restMax = FloatArray(2); private val sumX = FloatArray(2); private val sumY = FloatArray(2)
    private var restN = 0
    private val rotMax = FloatArray(2)
    private var assistText: TextView? = null
    private var assistResult: List<Triple<Float, Float, Float>> = emptyList()   // bruit %, décentrage %, amplitude %

    private fun assistFeed(lx: Float, ly: Float, rx: Float, ry: Float) {
        val xs = floatArrayOf(lx, rx); val ys = floatArrayOf(ly, ry)
        when (assistPhase) {
            1 -> { for (k in 0..1) { restMax[k] = maxOf(restMax[k], Math.hypot(xs[k].toDouble(), ys[k].toDouble()).toFloat()); sumX[k] += xs[k]; sumY[k] += ys[k] }; restN++ }
            2 -> for (k in 0..1) rotMax[k] = maxOf(rotMax[k], Math.hypot(xs[k].toDouble(), ys[k].toDouble()).toFloat().coerceAtMost(1f))
        }
    }

    private fun startAssistant() {
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
        if (assistPhase in 1..2) return
        if (streaming != 1) setStreams(1)
        for (k in 0..1) { restMax[k] = 0f; sumX[k] = 0f; sumY[k] = 0f; rotMax[k] = 0f }
        restN = 0; assistPhase = 1; assistLeft = 5
        tickAssistant()
    }

    private fun tickAssistant() {
        val t = assistText
        when (assistPhase) {
            1 -> t?.text = "① Lâche les deux sticks, ne les touche pas… $assistLeft"
            2 -> t?.text = "② Fais tourner les deux sticks à fond, en grands cercles… $assistLeft"
        }
        if (assistPhase !in 1..2) return
        if (assistLeft > 0) { assistLeft--; main.postDelayed({ tickAssistant() }, 1000); return }
        if (assistPhase == 1) {
            if (restN < 20) { assistPhase = 0; t?.text = "Pas de données reçues des sticks. Reste sur cet écran, manette connectée, et recommence."; return }
            assistPhase = 2; assistLeft = 5; tickAssistant(); return
        }
        assistResult = (0..1).map { k ->
            Triple(restMax[k] * 100f, Math.hypot((sumX[k] / restN).toDouble(), (sumY[k] / restN).toDouble()).toFloat() * 100f, rotMax[k] * 100f)
        }
        assistPhase = 3
        rebuildKeepScroll()
    }

    private data class Reco(val antiDrift: Boolean, val timer: Int, val dzMin: Int, val pts: List<Pair<Int, Int>>)

    private fun recommend(r: Triple<Float, Float, Float>): Reco {
        val (bruit, decentre, ampl) = r
        val d = maxOf(bruit, decentre)
        val anti = d >= 3f
        val timer = when { d >= 8f -> 5; d >= 5f -> 10; d >= 3f -> 15; else -> 25 }
        val dzMin = Math.ceil((d + 1f).toDouble()).toInt().coerceIn(1, 15)
        val lift = when { d < 2f -> 1f; d < 4f -> 0.6f; d < 8f -> 0.3f; else -> 0f }
        val fin = ampl.coerceIn(60f, 100f)
        var prev = 0
        val pts = (0..10).map { i ->
            val x = i / 10f
            val concave = 1f - Math.pow((1f - x).toDouble(), 1.8).toFloat()
            var y = (x + lift * (concave - x)) * 100f
            if (fin < 97f) y = y * 100f / fin
            var yi = if (i == 0) 0 else if (i == 10) 100 else y.toInt().coerceIn(0, 100)
            if (yi < prev) yi = prev; prev = yi
            i * 10 to yi
        }
        return Reco(anti, timer, dzMin, pts)
    }

    private fun applyAssistant() {
        if (assistResult.size != 2 || !layersReady()) return
        val pr = scufProfile
        val ed = getSharedPreferences("etat", MODE_PRIVATE).edit()
        for (side in 0..1) {
            val r = recommend(assistResult[side])
            ed.putString("assist_${pr}_$side", "${if (r.antiDrift) 1 else 0},${r.timer},${r.dzMin}|${ptsToStr(r.pts)}")
        }
        ed.apply()
        applyLayers()
        toast("Réglages de l'assistant appliqués au profil ${pr + 1} ✔")
    }

    private fun restoreAssistant() {
        if (!layersReady()) return
        val pr = scufProfile
        getSharedPreferences("etat", MODE_PRIVATE).edit().remove("assist_${pr}_0").remove("assist_${pr}_1").apply()
        applyLayers()
        toast("Réglages de l'assistant retirés du profil ${pr + 1}")
    }

    private fun assistantCard(): View {
        val pr = scufProfile
        val v = mutableListOf<View>(title("🎯 Assistant de réglage automatique"))
        assistText = body(when (assistPhase) {
            1, 2 -> "Mesure en cours…"
            else -> "Mesure tes sticks (5 s au repos puis 5 s en rotation) et propose le réglage le plus réactif possible sans dérive."
        })
        v.add(assistText!!)
        if (assistPhase == 3 && assistResult.size == 2) {
            for (side in 0..1) {
                val (bruit, dec, ampl) = assistResult[side]
                val r = recommend(assistResult[side])
                val etat = when { maxOf(bruit, dec) < 2f -> "excellent"; maxOf(bruit, dec) < 4f -> "bon"; maxOf(bruit, dec) < 8f -> "moyen"; else -> "à surveiller" }
                v.add(label("Stick ${if (side == 0) "gauche" else "droit"} — état : $etat"))
                v.add(body(String.format("Tremblement au repos : %.1f %%  •  Décentrage : %.1f %%  •  Amplitude : %.0f %%", bruit, dec, ampl) +
                    "\nProposé : anti-dérive ${if (r.antiDrift) "activé (${r.timer} s)" else "désactivé"}, zone morte minimale ${r.dzMin} %, courbe réactive"))
                v.add(PointsView(this).apply { set(r.pts) })
            }
        }
        v.add(button(if (assistPhase == 3) "Refaire la mesure" else "Lancer l'assistant") { startAssistant() })
        migrateLayers(pr)
        val applique = assistantActif(pr, 0) != null
        if (applique || (assistPhase == 3 && assistResult.size == 2))
            v.add(switchRow("Réglages de l'assistant (profil ${pr + 1})", applique) { on ->
                if (!scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return@switchRow }
                if (on) applyAssistant() else restoreAssistant()
                main.postDelayed({ rebuildKeepScroll() }, 1700)
            })
        return card(*v.toTypedArray())
    }

    // ----- Préréglages selon la hauteur des sticks (haut / mi-hauteur / bas) -----

    private data class Hauteur(val id: String, val nom: String, val emoji: String, val expo: Double,
                               val dzMinMax: Int, val dzMax: Int, val carre: Boolean, val texte: String)

    private val HAUTEURS = listOf(
        Hauteur("ultra", "Sticks ultra hauts", "🚀", 1.8, 2, 15, true,
            "Très grandes rallonges : le pouce parcourt beaucoup de chemin, la réponse est donc nettement avancée.\n" +
            "Zone morte max. 15 %, min. 2 % au plus, forme carrée, courbe très relevée."),
        Hauteur("haut", "Sticks hauts", "🗼", 1.4, 3, 12, true,
            "Rallonges hautes : la course du pouce est longue, on atteint 100 % plus tôt sans perdre la précision.\n" +
            "Zone morte max. 12 %, min. 3 % au plus, forme carrée, courbe relevée."),
        Hauteur("mi", "Sticks mi-hauteur", "🕹️", 1.2, 3, 10, true,
            "Rallonges moyennes : compromis entre vitesse et précision.\n" +
            "Zone morte max. 10 %, min. 3 % au plus, forme carrée, courbe légèrement relevée."),
        Hauteur("bas", "Sticks bas", "🔘", 1.0, 4, 8, false,
            "Sticks d'origine ou bas : course courte, réponse rapide mais moins précise, donc courbe linéaire pour garder le contrôle au centre.\n" +
            "Zone morte max. 8 %, min. 4 % au plus, forme ronde."),
        Hauteur("ultrabas", "Sticks ultra petits", "🔻", 0.8, 5, 6, false,
            "Rallonges les plus basses (ou stick nu) : la course du pouce est minuscule, donc la réponse est douce près du centre pour garder la précision.\n" +
            "Zone morte max. 6 %, min. 5 % au plus, forme ronde, courbe légèrement abaissée.")
    )

    /** Forme de courbe propre à chaque hauteur : réponse plus vive pour les rallonges, plus fine pour les sticks bas. */
    private fun formeHauteur(h: Hauteur): Curve = when (h.id) {
        "ultra" -> Curve.XBOX_INSTANT
        "haut" -> Curve.ENHANCED_PRO
        "mi" -> Curve.SINUSOIDAL
        "bas" -> Curve.LOGARITHMIC
        else -> Curve.CODA
    }

    private fun hauteurPoints(h: Hauteur): List<Pair<Int, Int>> {
        val forme = formeHauteur(h)
        return (0..10).map { i ->
            val x = i / 10f
            i * 10 to if (i == 0) 0 else (forme.apply(x) * 100).toInt().coerceIn(0, 100)
        }
    }

    /** Courbes en cours de modification, conservées quand l'écran se reconstruit. */
    private val hautDraft = mutableMapOf<String, List<Pair<Int, Int>>>()

    private val COTES = listOf("Stick gauche", "Stick droit")

    /** Ancienne sauvegarde commune aux deux sticks (≤ v3.3) → une sauvegarde par stick. */
    private fun migrerHauteur(pr: Int) {
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val raw = prefs.getString("hauts_$pr", null) ?: return
        val id = prefs.getString("hauteur_$pr", "haut")
        val ed = prefs.edit()
        for (side in 0..1) {
            val part = raw.split(";").filter { it.split("=")[0].split(":").getOrNull(2) == side.toString() }
            ed.putString("hauts_${pr}_$side", part.joinToString(";")).putString("hauteur_${pr}_$side", id)
        }
        ed.remove("hauts_$pr").remove("hauteur_$pr").apply()
    }

    private fun hauteurActive(pr: Int, side: Int): String? {
        migrerHauteur(pr)
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        if (!prefs.contains("hauts_${pr}_$side")) return null
        return prefs.getString("hauteur_${pr}_$side", "haut")
    }

    private fun hauteurActive(pr: Int): String? {
        val g = hauteurActive(pr, 0)?.let { id -> HAUTEURS.firstOrNull { it.id == id }?.nom }
        val d = hauteurActive(pr, 1)?.let { id -> HAUTEURS.firstOrNull { it.id == id }?.nom }
        return when {
            g == null && d == null -> null
            g == d -> g
            else -> "G : ${g ?: "—"} · D : ${d ?: "—"}"
        }
    }

    private fun applyHauteur(h: Hauteur, side: Int) {
        if (!layersReady()) return
        val pr = scufProfile
        getSharedPreferences("etat", MODE_PRIVATE).edit()
            .putString("hauts_${pr}_$side", "on").putString("hauteur_${pr}_$side", h.id).remove("hautCurve_${pr}_$side")
            // Réglage automatique : la hauteur décide de la courbe, de la zone et de l'anti-dérive de ce stick
            .putInt("courbeInt_${pr}_stick_$side", if (h.expo > 1.0) Math.round((h.expo - 1.0) * 100.0 / 3.0).toInt() else 0).putBoolean("tresRaide_${pr}_stick_$side", false).putBoolean("ultraRaide_${pr}_stick_$side", false)
            .putBoolean("neutre_${pr}_stick_courbe_$side", false).putBoolean("neutre_${pr}_stick_zones_$side", false).putBoolean("neutre_${pr}_stick_anti_$side", false)
            .remove("sens_${pr}_$side").remove("anneau_${pr}_$side").apply()
        hautDraft.remove("$pr:$side")
        applyLayers()
        toast("« ${h.nom} » : curseur de courbe, zones mortes et anti-dérive du ${COTES[side].lowercase()} réglés automatiquement ✔")
    }

    private fun restoreHauts(side: Int) {
        if (!layersReady()) return
        val pr = scufProfile
        getSharedPreferences("etat", MODE_PRIVATE).edit()
            .remove("hauts_${pr}_$side").remove("hauteur_${pr}_$side").remove("hautCurve_${pr}_$side").apply()
        hautDraft.remove("$pr:$side")
        applyLayers()
        toast("Hauteur retirée du ${COTES[side].lowercase()} (profil ${pr + 1})")
    }

    private fun hautsCard(): View {
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val resume = hauteurActive(pr)
        val v = mutableListOf<View>(
            title("🕹️ Hauteur des sticks" + (resume?.let { " — $it" } ?: "")),
            body("Choisis la hauteur de chaque stick séparément : l'appli règle alors toute seule sa courbe, sa zone morte, sa forme et son anti-dérive (elle remplace les autres courbes de ce stick). " +
                "Sur un même stick, un seul choix à la fois ; tout désactiver remet ses réglages d'avant. L'appli relit ensuite la manette pour vérifier.")
        )
        for (side in 0..1) {
            val actif = hauteurActive(pr, side)
            v.add(label((if (side == 0) "◀ " else "▶ ") + COTES[side].uppercase()))
            for (h in HAUTEURS) {
                v.add(switchRow("${h.emoji} ${h.nom}", actif == h.id) { on ->
                    if (!scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return@switchRow }
                    if (on) applyHauteur(h, side) else restoreHauts(side)
                    main.postDelayed({ rebuildKeepScroll() }, 1700)
                })
            }
            HAUTEURS.firstOrNull { it.id == actif }?.let { h ->
                v.add(body(h.texte))
                val key = "$pr:$side"
                val txt = body("")
                fun show(p: List<Pair<Int, Int>>) { txt.text = "Points (entrée→sortie %) : " + p.joinToString("  ") { "${it.first}→${it.second}" } }
                val start = hautDraft[key] ?: prefs.getString("hautCurve_${pr}_$side", null)?.let { strToPts(it) } ?: hauteurPoints(h)
                val ed = EditablePointsView(this, freeX = true) { p -> hautDraft[key] = p; show(p) }.apply { setPoints(start) }
                show(ed.points())
                v.add(body("Fais glisser les jauges pour ajuster la courbe, puis écris-la."))
                v.add(ed); v.add(txt)
                v.add(button("Courbe du préréglage") {
                    ed.setPoints(hauteurPoints(h)); hautDraft[key] = ed.points(); show(ed.points())
                })
                v.add(button("Écrire cette courbe (${COTES[side].lowercase()})") {
                    if (!layersReady()) return@button
                    val p = ed.points()
                    hautDraft[key] = p
                    prefs.edit().putString("hautCurve_${pr}_$side", ptsToStr(p)).apply()
                    applyLayers()
                })
            }
        }
        if (resume == null) v.add(label("Ultra hauts : max. 15 %, carré · Hauts : max. 12 %, carré · Mi-hauteur : max. 10 %, carré · Bas : max. 8 %, rond, linéaire"))
        prefs.getString("verif_$pr", null)?.let { v.add(label(it)) }
        return card(*v.toTypedArray())
    }

    // ----- Préréglage de jeu : NBA 2K26 (défense / contres) -----

    private fun curve(p: Double) = (0..10).map { i ->
        val x = i / 10.0
        i * 10 to if (i == 0) 0 else ((1.0 - Math.pow(1.0 - x, p)) * 100).toInt().coerceIn(0, 100)
    }

    /** Préréglage de jeu : courbes (sticks 0x63, gâchettes 0x65) et zones mortes min/max (sticks 0x11, gâchettes 0x15). */
    private data class GamePreset(
        val id: String, val titre: String, val emoji: String, val description: String, val astuce: String,
        val stickL: List<Pair<Int, Int>>, val stickR: List<Pair<Int, Int>>,
        val l2: List<Pair<Int, Int>>, val r2: List<Pair<Int, Int>>,
        val dzStickL: Pair<Int, Int>, val dzStickR: Pair<Int, Int>, val dzL2: Pair<Int, Int>, val dzR2: Pair<Int, Int>
    )

    private fun gamePresets() = listOf(
        GamePreset("tir", "Jeux de tir — Visée et réactivité", "🎯",
            "• Stick droit (visée) : zone morte min. 2 %, max. 6 %, courbe relevée pour tourner vite puis affiner.\n" +
            "• Stick gauche (déplacements) : zone morte min. 3 %, max. 8 %, courbe légèrement relevée.\n" +
            "• L2 (viser) et R2 (tirer) en course courte : zone morte min. 1 %, max. 15 %.",
            "Si le stick droit dérive, monte sa zone intérieure d'un cran à la fois. Une palette arrière sur Cercle ou X (s'accroupir, sauter) évite de lâcher la visée.",
            curve(1.1), curve(1.25), travelPoints(true), travelPoints(true), 3 to 8, 2 to 6, 1 to 15, 1 to 15),
        GamePreset("sport", "Jeux de sport — Déplacement et gestes", "🏟️",
            "• Stick gauche (déplacement / dribble) vif : zone morte min. 3 %, max. 8 %, courbe relevée pour les changements de direction.\n" +
            "• Stick droit (gestes, défense) : zone morte min. 4 %, max. 10 %, courbe plus relevée pour déclencher sans pousser à fond.\n" +
            "• L2 en course courte (jockey / posture) ; R2 en course longue (sprint dosé).",
            "Laisse l'interrupteur de R2 en course standard pour garder un sprint progressif.",
            curve(1.25), curve(1.5), travelPoints(true), travelPoints(false), 3 to 8, 4 to 10, 1 to 15, 2 to 10),
        GamePreset("aventure", "Jeux d'aventure — Caméra stable et exploration", "🗺️",
            "• Stick droit (caméra) stable : zone morte min. 4 %, max. 8 %, courbe douce près du centre.\n" +
            "• Stick gauche (exploration) linéaire : zone morte min. 3 %, max. 8 %.\n" +
            "• L2 et R2 en course longue : zone morte min. 2 %, max. 12 %, dosage progressif (viser, courir, esquiver).",
            "Si la caméra bouge toute seule, monte la zone intérieure du stick droit. Règle ensuite la vitesse de caméra dans le jeu.",
            curve(1.0), precise(1.15), travelPoints(false), travelPoints(false), 3 to 8, 4 to 8, 2 to 12, 2 to 12),
        GamePreset("2k", "NBA 2K26 — Défense et contres", "🏀",
            "• Stick droit (mains levées / contest) très réactif : zone morte min. 2 %, max. 12 %, courbe forte au début.\n" +
            "• Stick gauche (glissements défensifs) précis : zone morte min. 3 %, max. 10 %.\n" +
            "• L2 (posture défensive) et R2 (sprint) en course courte, zone morte min. 1 %, max. 15 %.",
            "Garde une palette arrière sur Triangle (contre) pour contester sans lâcher le stick droit, et l'interrupteur physique de L2 en position instantanée. Dans 2K26, un simple appui sur L2 déclenche une protection rapide de la balle : la course courte la rend plus nette.",
            curve(1.2), curve(2.0), travelPoints(true), travelPoints(true), 3 to 10, 2 to 12, 1 to 15, 1 to 15),
        GamePreset("fc24", "EA FC 24 — Dribble, gestes techniques et défense", "⚽",
            "• Stick gauche (déplacement / dribble) vif et précis : zone morte min. 2 %, max. 8 %, courbe légèrement relevée pour les changements de direction.\n" +
            "• Stick droit (gestes techniques) : zone morte min. 5 % pour éviter les gestes involontaires, max. 15 % pour déclencher les gestes sans pousser à fond.\n" +
            "• L2 (jockey) en course courte : zone morte min. 1 %, max. 15 % — on passe en jockey dès l'appui.\n" +
            "• R2 (sprint) en course longue : zone morte min. 2 %, max. 10 % — garde le dosage progressif du sprint.",
            "Mets l'interrupteur physique de L2 en position instantanée et laisse R2 en course standard pour pouvoir doser le sprint. Pour défendre en courant, tiens L2 et R2 ensemble (jockey en courant).",
            curve(1.3), curve(1.8), travelPoints(true), travelPoints(false), 2 to 8, 5 to 15, 1 to 15, 2 to 10),
        GamePreset("witcher3", "The Witcher 3 — Combat et signes", "🐺",
            "• L2 (contre-attaque / sens de sorceleur) et R2 (lancer un signe) en course courte : contres et signes plus rapides.\n" +
            "• Stick droit (caméra) stable : zone morte min. 4 %, max. 10 %, courbe légèrement relevée.\n" +
            "• Stick gauche (déplacements, esquives) : zone morte min. 3 %, max. 8 %.",
            "Assigne une palette à Cercle (esquive) et une autre à X (roulade) pour esquiver sans lâcher la caméra. Pendant la parade (L2 tenue), la croix directionnelle gauche et droite change de signe.",
            curve(1.1), curve(1.3), travelPoints(true), travelPoints(true), 3 to 8, 4 to 10, 1 to 15, 1 to 15),
        GamePreset("horizonfw", "Horizon Forbidden West — Visée à l'arc", "🏹",
            "• Stick droit (visée) précis au centre : zone morte min. 3 %, max. 6 %, courbe douce pour les tirs sur les composants.\n" +
            "• L2 (viser) en course courte : l'arc se lève dès l'appui.\n" +
            "• R2 (tirer) en course courte, zone morte min. 1 %.\n" +
            "• Stick gauche : zone morte min. 3 %, max. 8 %.",
            "Assigne une palette à Cercle (esquive) et une à R3 (concentration) pour garder le pouce sur la visée. Hors visée, R2 maintenue lance l'attaque lourde au corps à corps : la course courte la rend plus réactive.",
            curve(1.1), precise(1.4), travelPoints(true), travelPoints(true), 3 to 8, 3 to 6, 1 to 15, 1 to 12),
        GamePreset("ghost", "Ghost of Tsushima — Sabre et arc", "⚔️",
            "• Stick droit (caméra / arc) précis : zone morte min. 3 %, max. 6 %, courbe douce.\n" +
            "• L2 (viser à l'arc) et R2 (tirer / changer de posture) en course courte.\n" +
            "• Stick gauche (déplacements) : zone morte min. 3 %, max. 8 %.",
            "La parade se fait sur L1 : assigne-la aussi à une palette arrière pour parer sans bouger les doigts. Garde une palette sur Cercle (esquive).",
            curve(1.1), precise(1.3), travelPoints(true), travelPoints(true), 3 to 8, 3 to 6, 1 to 15, 1 to 15),
        GamePreset("f1", "F1 2026 — Pilotage précis", "🏎️",
            "• Stick gauche (direction) linéaire : zone morte min. 1 %, max. 3 % pour atteindre le braquage complet.\n" +
            "• L2 (frein) et R2 (accélérateur) en course longue et linéaire : zone morte min. 1 %, max. 3 % pour doser finement.\n" +
            "• Stick droit (passage des rapports : haut = monter, bas = rétrograder) franc : courbe forte au début, zone morte min. 5 %, max. 10 %.\n" +
            "• La manette reste neutre pour la direction et les pédales : la linéarité se règle dans le menu Calibration du jeu.",
            "Dans le jeu (Commandes), associe le stick droit vers le haut au rapport supérieur et vers le bas à la rétrogradation. Laisse les interrupteurs physiques des gâchettes en course standard. Dans le jeu (Commandes > Calibration), valeurs courantes sur manette : Steering Deadzone 0, Steering Linearity 30 à 40, Steering Saturation 0 à 20 si le stick n'atteint pas le braquage maximal, Brake Linearity 25, Throttle Linearity 0 à 30.",
            curve(1.0), curve(1.8), travelPoints(false), travelPoints(false), 1 to 3, 5 to 10, 1 to 3, 1 to 3),
        GamePreset("outlaws", "Star Wars Outlaws — Blaster et speeder", "🔫",
            "• Stick droit (visée au blaster) précis : zone morte min. 3 %, max. 6 %, courbe douce au centre.\n" +
            "• Stick gauche (déplacements, speeder) linéaire : zone morte min. 3 %, max. 8 %.\n" +
            "• L2 (viser) et R2 (tirer) en course courte pour des tirs plus rapides.",
            "Dans le jeu (Paramètres > Commandes), baisse la zone morte intérieure des deux sticks (vers 24) et mets la zone morte extérieure à 0 : la manette gère déjà la sienne. Une palette sur Cercle (s'accroupir / se mettre à couvert).",
            curve(1.0), precise(1.25), travelPoints(true), travelPoints(true), 3 to 8, 3 to 6, 1 to 15, 1 to 15),
        GamePreset("veilguard", "Dragon Age: The Veilguard — Parades, esquives et tir", "🐉",
            "• Stick gauche (déplacements, esquives) vif : zone morte min. 3 %, max. 8 %.\n" +
            "• Stick droit (caméra, visée) précis au centre : zone morte min. 3 %, max. 8 %, courbe douce.\n" +
            "• L2 (raccourcis de compétences) et R2 (viser, tirer) en course courte : zone morte min. 1 %, max. 15 %.",
            "La parade est sur L1 et l'esquive sur Cercle : mets chacune sur une palette arrière pour garder le pouce sur la caméra. " +
            "Dans le jeu, tu peux aussi baisser les zones mortes des sticks et des gâchettes. Les compétences se lancent en tenant L2 puis une touche : la course courte de L2 rend ces combinaisons plus nettes.",
            curve(1.15), precise(1.2), travelPoints(true), travelPoints(true), 3 to 8, 3 to 8, 1 to 15, 1 to 15),
        GamePreset("cyberpunk", "Cyberpunk 2077 — Gunfights, esquives et conduite", "🌃",
            "• Stick droit (visée) précis au centre : zone morte min. 3 %, max. 6 %, courbe douce pour viser tête et points faibles.\n" +
            "• Stick gauche (déplacements, glissade, conduite) légèrement vif : zone morte min. 3 %, max. 8 %.\n" +
            "• L2 (viser, bloquer, freiner) et R2 (tirer, accélérer) en course courte : zone morte min. 1 %, max. 15 %.",
            "Assigne une palette à Cercle (glisser, se mettre à couvert) et une à R3 (corps à corps rapide) pour garder le pouce sur la visée. En voiture, L2 freine et R2 accélère : si tu conduis beaucoup, choisis une course plus longue pour L2 et R2.",
            curve(1.1), precise(1.25), travelPoints(true), travelPoints(true), 3 to 8, 3 to 6, 1 to 15, 1 to 15)
    )

    /** Courbe « précise » : réponse plus douce au centre (visée fine). */
    private fun precise(p: Double) = (0..10).map { i ->
        val x = i / 10.0
        i * 10 to if (i == 0) 0 else (Math.pow(x, p) * 100).toInt().coerceIn(0, 100)
    }

    private fun applyGame(g: GamePreset) {
        if (!layersReady()) return
        val pr = scufProfile
        getSharedPreferences("etat", MODE_PRIVATE).edit().putString("game_$pr", g.id).apply()
        applyLayers()
        toast("Préréglage ${g.titre.substringBefore(" —")} appliqué au profil ${pr + 1} ${g.emoji}")
    }

    private fun restoreGame() {
        if (!layersReady()) return
        val pr = scufProfile
        getSharedPreferences("etat", MODE_PRIVATE).edit().remove("game_$pr").apply()
        applyLayers()
        toast("Jeu désactivé sur le profil ${pr + 1}")
    }

    /** Taux de réponse choisi pour un jeu (indice dans POLLING_HZ), ou null pour ne rien changer. */
    private fun tauxJeu(id: String) = getSharedPreferences("etat", MODE_PRIVATE).getInt("pollJeu_$id", -1)
        .takeIf { it in 0..3 }

    /** Taux de réponse appliqué par le Boost : indice dans POLLING_HZ, 250 Hz par défaut (limite de la PS5). */
    private fun tauxBoost() = 1   // 250 Hz

    private fun gamesCard(ids: Set<String>? = null): View {
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        migrateLayers(pr)
        val actif = jeuActif(pr)
        val v = mutableListOf<View>(
            title("🎮 Préréglages de jeux" + (actif?.let { " — actif : ${it.titre.substringBefore(" —")}" } ?: "")),
            body("Réglages automatiques adaptés à chaque jeu, pour les sticks et gâchettes du profil ${pr + 1}.")
        )
        for (g in gamePresets().filter { ids == null || it.id in ids }) {
            v.add(switchRow("${g.emoji} ${g.titre}", actif?.id == g.id) { on ->
                if (!scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return@switchRow }
                if (on) applyGame(g) else restoreGame()
                main.postDelayed({ rebuildKeepScroll() }, 1700)
            })
            v.add(body(g.description + "\n💡 " + g.astuce))
        }
        v.add(body("Activer un jeu applique ses réglages tout de suite ; le taux de réponse (polling) reste celui choisi dans les réglages. Le désactiver remet tes réglages d'avant. Les autres modes actifs se combinent avec lui. L'appli relit ensuite la manette pour vérifier."))
        prefs.getString("verif_$pr", null)?.let { v.add(label(it)) }
        return card(*v.toTypedArray())
    }

    // ----- Mouvements en direct -----

    private var liveL: StickView? = null
    private var liveR: StickView? = null
    private var liveT: List<TriggerView> = emptyList()
    private var liveInfo: TextView? = null
    private var streaming = 0
    private val trigMax = IntArray(4) { 1 }

    private fun gachettesSuiviActif(): Boolean {
        val p = getSharedPreferences("etat", MODE_PRIVATE); val pr = scufProfile
        return (0..1).any { p.contains("tient_${pr}_$it") || p.contains("relache_${pr}_$it") ||
            (0..1).any { st -> p.contains("sTient_${pr}_${it}_$st") || p.contains("sRelache_${pr}_${it}_$st") } }
    }

    /** Vrai tant qu'un stick a un réglage « quand l'autre stick est poussé ou relâché » : le flux des sticks est alors demandé. */
    private fun sticksSuiviActif(): Boolean {
        val p = getSharedPreferences("etat", MODE_PRIVATE); val pr = scufProfile
        return (0..1).any { p.contains("sPousse_${pr}_$it") || p.contains("sRepos_${pr}_$it") }
    }

    /** Flux demandé : 0 aucun, 1 sticks, 2 gâchettes, 3 les deux (les gâchettes sont ajoutées tant qu'un réglage tenue / lâchée existe, les sticks tant qu'un réglage « autre stick » existe). */
    private fun modeFor(tab: Int): Int {
        val base = when (tab) { 2 -> if (stickSub == 0) 1 else 0; 3 -> if (trigSub == 0) 2 else 0; else -> 0 }
        return base or (if (gachettesSuiviActif()) 2 else 0) or (if (sticksSuiviActif()) 1 else 0)
    }

    /** 0 = aucun flux, 1 = sticks, 2 = gâchettes. */
    // ----- Polling automatique selon l'activité des sticks -----
    private fun pollAutoOn() = false   // fonction retirée
    private var pollAutoHaut = false
    private val DELAIS_AUTO = listOf(15, 30, 60, 120)
    private fun pollAutoIdxHaut() = getSharedPreferences("etat", MODE_PRIVATE).getInt("pollAutoHautIdx", 3).coerceIn(0, 3)
    private fun pollAutoIdxBas() = getSharedPreferences("etat", MODE_PRIVATE).getInt("pollAutoBasIdx", 1).coerceIn(0, 3)
    private fun pollAutoDelai() = DELAIS_AUTO[getSharedPreferences("etat", MODE_PRIVATE).getInt("pollAutoDelaiIdx", 2).coerceIn(0, 3)] * 1000L
    private fun pollAutoPref(cle: String, v: Int) { getSharedPreferences("etat", MODE_PRIVATE).edit().putInt(cle, v).apply(); pollAutoHaut = false; rebuildKeepScroll() }
    private var dernierMouvement = 0L
    private var dernierChangement = 0L
    private val pollAutoTick = object : Runnable {
        override fun run() {
            if (!pollAutoOn()) return
            if (scuf.ready && pollAutoHaut && System.currentTimeMillis() - dernierMouvement > pollAutoDelai()) pollAutoEcrire(false)
            main.postDelayed(this, 1000)
        }
    }

    /** Taux haut (1000 Hz) pendant que les sticks bougent, taux de repos (250 Hz) après 3 s d'immobilité. */
    private fun pollAutoEcrire(haut: Boolean) {
        if (haut == pollAutoHaut) return
        val now = System.currentTimeMillis()
        if (now - dernierChangement < 15000) return
        dernierChangement = now
        pollAutoHaut = haut
        scuf.send(ScufProtocol.read(ScufProtocol.WRITE_POLLING, if (haut) pollAutoIdxHaut() else pollAutoIdxBas()))
    }

    private fun pollAutoMouvement(x1: Float, y1: Float, x2: Float, y2: Float) {
        if (!pollAutoOn() || !scuf.ready) return
        if (maxOf(kotlin.math.abs(x1), kotlin.math.abs(y1), kotlin.math.abs(x2), kotlin.math.abs(y2)) > 0.15f) {
            dernierMouvement = System.currentTimeMillis()
            pollAutoEcrire(true)
        }
    }

    private fun pollAutoActiver(on: Boolean) {
        getSharedPreferences("etat", MODE_PRIVATE).edit().putBoolean("pollAuto", on).apply()
        main.removeCallbacks(pollAutoTick)
        if (on) {
            if (!scuf.ready) toast("Connecte la manette : le polling automatique démarrera ensuite")
            pollAutoHaut = false; dernierMouvement = 0L
            main.post(pollAutoTick)
        } else if (scuf.ready) {
            pollAutoHaut = false
            scuf.send(ScufProtocol.read(ScufProtocol.WRITE_POLLING, pollAutoIdxBas()))
        }
        streaming = -1
        setStreams(modeFor(currentTab))
    }

    private fun setStreams(modeDemande: Int) {
        val mode = if (pollAutoOn()) 1 else modeDemande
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

    private fun liveSticksCard(): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val place = (hauteurUtile() - dp(62)).coerceAtLeast(0)
        val gauche = StickView(this, "Stick gauche").apply { forme = advByte(0x13, 0, 0) ?: 0; hauteurMax = place }
        val droit = StickView(this, "Stick droit").apply { forme = advByte(0x13, 1, 0) ?: 0; hauteurMax = place }
        liveL = gauche; liveR = droit
        majZonesLive()
        row.addView(formeButton(0), LinearLayout.LayoutParams(dp(80), dp(46)))
        row.addView(gauche, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(droit, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(formeButton(1), LinearLayout.LayoutParams(dp(80), dp(46)))
        liveInfo = body(if (scuf.ready) "Point gris : le stick. Point orange : ce que reçoit le jeu. Rouge : zone intérieure. Bleu : zone extérieure. Vert : zones d'un préréglage actif." else "Connecte la manette pour voir les mouvements.")
            .apply { gravity = Gravity.CENTER }
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        fun appliquer() {
            val g = prefs.getBoolean("pointGris", true); val o = prefs.getBoolean("pointOrange", true)
            for (sv in listOf(gauche, droit)) { sv.showRaw = g; sv.showOut = o; sv.invalidate() }
        }
        appliquer()
        val interrupteurs = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(switchRow("⚫ Point gris : le stick réel (mécanique)", prefs.getBoolean("pointGris", true)) { on ->
                prefs.edit().putBoolean("pointGris", on).apply(); appliquer() })
            addView(switchRow("🟠 Point orange : ce que reçoit le jeu", prefs.getBoolean("pointOrange", true)) { on ->
                prefs.edit().putBoolean("pointOrange", on).apply(); appliquer() })
        }
        return LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(row); addView(interrupteurs); addView(liveInfo) }
    }

    private val FORMES = arrayOf("Cercle", "Carré arrondi", "Carré")

    /** Bouton « Forme » d'un stick ; la valeur envoyée à la manette est la position dans la liste. */
    private fun formeButton(side: Int): View {
        val forme = advByte(0x13, side, 0)
        return barButton("Forme ${if (side == 0) "G" else "D"}\n" + (forme?.let { FORMES.getOrNull(it) } ?: "?")) {
            AlertDialog.Builder(this).setTitle("Forme du joystick ${if (side == 0) "gauche" else "droit"}")
                .setSingleChoiceItems(FORMES, forme ?: -1) { d, i ->
                    d.dismiss()
                    writeAdv(0x13, side) { it[0] = i.toByte() }
                }
                .setNegativeButton("Annuler", null).show()
        }.apply { gravity = Gravity.CENTER; setPadding(dp(4), dp(4), dp(4), dp(4)) }
    }

    private fun liveTriggersCard(): View {
        val l = TriggerView(this, "L2", true); val r = TriggerView(this, "R2", true)
        l.hauteurMax = dp(210); r.hauteurMax = l.hauteurMax
        liveT = listOf(l, r)
        majZonesLive()
        liveInfo = body(if (scuf.ready) "Orange : ce que reçoit le jeu. Trait blanc : la gâchette. Rouge : zone intérieure. Bleu : zone extérieure. Vert : zones d'un préréglage actif." else "Connecte la manette pour voir les mouvements.")
            .apply { gravity = Gravity.CENTER }
        val milieu = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        row.addView(l, LinearLayout.LayoutParams(dp(80), ViewGroup.LayoutParams.WRAP_CONTENT))
        row.addView(milieu, LinearLayout.LayoutParams(dp(110), ViewGroup.LayoutParams.WRAP_CONTENT))
        row.addView(r, LinearLayout.LayoutParams(dp(80), ViewGroup.LayoutParams.WRAP_CONTENT))
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        fun appliquer() {
            val g = prefs.getBoolean("gachBlanc", true); val o = prefs.getBoolean("gachOrange", true)
            for (tv in listOf(l, r)) { tv.showRaw = g; tv.showOut = o; tv.invalidate() }
        }
        appliquer()
        val interrupteurs = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(switchRow("⚪ Trait blanc : la gâchette réelle (mécanique)", prefs.getBoolean("gachBlanc", true)) { on ->
                prefs.edit().putBoolean("gachBlanc", on).apply(); appliquer() })
            addView(switchRow("🟠 Barre orange : ce que reçoit le jeu", prefs.getBoolean("gachOrange", true)) { on ->
                prefs.edit().putBoolean("gachOrange", on).apply(); appliquer() })
        }
        return LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(row); addView(interrupteurs); addView(liveInfo) }
    }

    /** Applique tout de suite les zones connues aux vues en direct (sans attendre le flux de la manette). */
    private fun majZonesLive() {
        liveL?.let { it.zoneInt = zone16(0x11, 0, 0); it.zoneExt = zone16(0x11, 0, 2); it.preset = zonesDePreset(0x11, 0); it.invalidate() }
        liveR?.let { it.zoneInt = zone16(0x11, 1, 0); it.zoneExt = zone16(0x11, 1, 2); it.preset = zonesDePreset(0x11, 1); it.invalidate() }
        if (liveT.size == 2) for (k in 0..1) { liveT[k].zoneInt = zone16(0x15, k, 0); liveT[k].zoneExt = zone16(0x15, k, 2); liveT[k].preset = zonesDePreset(0x15, k); liveT[k].invalidate() }
    }

    override fun onStream(payload: ByteArray) {
        if (payload.size < 2) return
        when (payload[0].toInt()) {
            8 -> if (payload.size >= 18) {
                fun v(i: Int) = ((payload[2 + i * 2].toInt() and 0xFF) or (payload[3 + i * 2].toInt() shl 8)).toShort() / 32768f
                liveL?.let { it.zoneInt = zone16(0x11, 0, 0); it.zoneExt = zone16(0x11, 0, 2); it.preset = zonesDePreset(0x11, 0) }
                liveR?.let { it.zoneInt = zone16(0x11, 1, 0); it.zoneExt = zone16(0x11, 1, 2); it.preset = zonesDePreset(0x11, 1) }
                liveL?.set(v(0), v(1), v(2), v(3), 0)
                liveR?.set(v(4), v(5), v(6), v(7), 0)
                pollAutoMouvement(v(0), v(1), v(4), v(5))
                suiviSticks(floatArrayOf(kotlin.math.hypot(v(0), v(1)), kotlin.math.hypot(v(4), v(5))))
                if (assistPhase in 1..2) assistFeed(v(0), v(1), v(4), v(5))
            }
            7 -> if (payload.size >= 6) {
                val b = IntArray(4) { payload[2 + it].toInt() and 0xFF }
                for (i in 0..3) if (b[i] > trigMax[i]) trigMax[i] = b[i]
                // Suivi tenue / lâchée : position réelle de chaque gâchette (octets 0 et 2), échelle connue une fois enfoncée à fond (au moins 20)
                gachetteVal[0] = if (trigMax[0] >= 20) b[0].toFloat() / trigMax[0] else 0f
                gachetteVal[1] = if (trigMax[2] >= 20) b[2].toFloat() / trigMax[2] else 0f
                dernierSignal = System.currentTimeMillis()
                suiviGachettes(); majInfoSuivi()
                if (liveT.size != 2) return
                // Échelle ajustée à l'amplitude reçue (format des gâchettes pas encore confirmé)
                fun n(i: Int) = b[i].toFloat() / maxOf(trigMax[i], 1)
                for (k in 0..1) { liveT[k].zoneInt = zone16(0x15, k, 0); liveT[k].zoneExt = zone16(0x15, k, 2); liveT[k].preset = zonesDePreset(0x15, k) }
                liveT[0].set(n(0), n(1)); liveT[1].set(n(2), n(3))
                liveInfo?.text = "Valeurs reçues : " + b.joinToString(" ")
            }
        }
    }

    // ----- Écran Joysticks : page simple + Avancé -----
    private var stickSub = 0

    private fun buildSticks() {
        content.addView(actionsSticksCard())
        if (stickSub == 0) {
            content.addView(liveSticksCard())
            content.addView(hautsCard())
            content.addView(neutreCard("stick"))
            content.addView(sensitivityCard())
            content.addView(zonesPlusCard(listOf("stick")))
            for (side in 0..1) content.addView(essentialStickCard(side))
        } else {
            for (side in 0..1) buildPresetEditor(true, side)
            content.addView(deuxCourbesTest())
            content.addView(assistantCard())
            buildAdvanced(true)
        }
    }

    // ----- Réglage pour extension de gâchette (levier plus long) -----
    private fun extensionCard(): View {
        val niveaux = listOf("Courte (100 % à 65 %)" to 65, "Moyenne (100 % à 50 %)" to 50, "Longue (100 % à 35 %)" to 35)
        return card(
            title("Extension de gâchette"),
            body("Avec une extension, le bout de la gâchette parcourt plus de distance : on atteint donc 100 % plus tôt. Choisis la taille de ton extension : l'appli règle la course sur L2 et R2 (courbe réduite, zone intérieure 2 %, zone extérieure 5 %)."),
            chipRow(niveaux.map { it.first }, -1, ACCENT2) { i -> appliquerExtension(niveaux[i].second) },
            button("↩ Revenir à la course normale") { appliquerExtension(100) }
        )
    }

    private fun appliquerExtension(fin: Int) {
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
        if (!layersReady()) { toast("Lis d'abord les réglages : touche « Relire »"); return }
        for (side in 0..1) {
            val pts = (0..100 step 10).map { x -> x to (x * 100 / fin).coerceAtMost(100) }
            writeTriggerCurve(side, pts)
            if (fin < 100) writeAdv(0x15, side, false) { it[1] = 2; it[3] = 5 }
        }
        toast(if (fin < 100) "Extension réglée : 100 % atteint à $fin % de course" else "Course normale remise (zones inchangées)")
        main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 1200)
    }

    // ----- Écran Gâchettes : page simple + Avancé -----
    private var trigSub = 0

    private fun buildTriggers() {
        content.addView(actionsGachettesCard())
        if (trigSub == 0) {
            content.addView(liveTriggersCard())
            content.addView(neutreCard("trig"))
            content.addView(triggerPresetsCard())
            content.addView(zonesPlusCard(listOf("trig")))
            content.addView(boostCard())
            for (side in 0..1) content.addView(essentialTriggerCard(side))
        } else {
            for (side in 0..1) buildPresetEditor(false, side)
            buildAdvanced(false)
        }
    }

    /** 100 % à 1–5 % de course sur les sticks et/ou les gâchettes, avec retour aux courbes d'avant. */
    private fun ultraCard(): View {
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val sel = ultraSel(pr)
        var end = prefs.getInt("ultraEnd_$pr", 5)
        fun ecrire(nouveaux: Set<String>) {
            if (!layersReady()) { rebuildKeepScroll(); return }
            if (nouveaux.isEmpty()) prefs.edit().remove("ultra_$pr").putInt("ultraEnd_$pr", end).apply()
            else prefs.edit().putString("ultra_$pr", nouveaux.joinToString(",")).putInt("ultraEnd_$pr", end).apply()
            applyLayers()
        }
        val choix = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun majChoix() {
            choix.removeAllViews()
            for (n in listOf(1, 2, 3, 5)) choix.addView(Button(this).apply {
                text = "$n %"; isAllCaps = false
                background = rounded(if (n == end) ACCENT else CHIP, 40f)
                setTextColor(if (n == end) 0xFF000000.toInt() else TEXT)
                setOnClickListener {
                    end = n; prefs.edit().putInt("ultraEnd_$pr", n).apply(); majChoix()
                    if (ultraSel(pr).isNotEmpty()) ecrire(ultraSel(pr))
                }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        }
        majChoix()
        return card(
            title("🚀 Ultra-rapide" + if (sel.isNotEmpty()) " — actif ($end %)" else ""),
            body("100 % atteint entre 1 et 5 % de la course, sur le profil ${pr + 1}. C'est presque du tout ou rien : un stick légèrement décentré " +
                "ou un doigt posé sur une gâchette peut déclencher l'action. Tant qu'il est actif, sa courbe passe devant celles des autres modes, " +
                "qui reviennent quand tu le désactives."),
            label("100 % atteint à"), choix,
            *Cotes.TOUS.mapIndexed { i, cote ->
                switchRow("Ultra-rapide : ${NOMS_COTES[i]}", cote in sel) { on ->
                    ecrire(if (on) ultraSel(pr) + cote else ultraSel(pr) - cote)
                }
            }.toTypedArray()
        )
    }

    private val SENSIBILITES = listOf(
        "Précision — 80 %" to CurvePoints.sensitivity(80),
        "Normale — 100 %" to CurvePoints.sensitivity(100),
        "Réactive — 120 %" to CurvePoints.sensitivity(120),
        "Très réactive — 140 %" to CurvePoints.sensitivity(140),
        "Maximum — 200 % (100 % à mi-course)" to CurvePoints.sensitivity(200),
        "🔥 Extrême — 100 % à 10 % de course" to CurvePoints.travel(10),
        "💥 Instantané — 100 % à 1 % de course" to CurvePoints.travel(1),
        "🐢 Très lent — 18 % à mi-course" to CurvePoints.slow(2.5),
        "🐌 Ultra lent — 6 % à mi-course" to CurvePoints.slow(4.0),
        // Courbes maison, ajoutées par l'appli (sans équivalent dans l'appli SCUF)
        "🎚️ Progressif en S — doux au centre, vif au bord" to (0..10).map { i -> val x = i / 10.0; i * 10 to ((3 * x * x - 2 * x * x * x) * 100).toInt().coerceIn(0, 100) },
        "🧭 Visée fine — très doux jusqu'à 40 %" to precise(1.8),
        "🏁 Départ vif — 50 % à 20 % de course" to curve(3.0),
        "📈 Double pente — lent puis rapide après 60 %" to listOf(0 to 0, 10 to 2, 20 to 4, 30 to 7, 40 to 10, 50 to 14, 60 to 20, 70 to 40, 80 to 65, 90 to 85, 100 to 100),
        "⚡ Presque tout ou rien — 100 % à 40 % de course" to CurvePoints.travel(40),
        "🚀 Très raide — 90 % dès 1 % de course" to listOf(0 to 0, 1 to 90, 2 to 94, 3 to 96, 5 to 97, 8 to 98, 12 to 99, 20 to 100, 40 to 100, 70 to 100, 100 to 100),
        "🚀 Très raide décalée — démarre à 60 % (essai)" to listOf(0 to 60, 1 to 90, 2 to 94, 3 to 96, 5 to 97, 8 to 98, 12 to 99, 20 to 100, 40 to 100, 70 to 100, 100 to 100)
    )

    private val COURSES = listOf(
        "💥 Instantanée — 100 % à 1 %" to 1,
        "⚡ Gâchette ultra courte — 100 % à 2 %" to 2,
        "Ultra-courte — 100 % à 5 %" to 5,
        "Très courte — 100 % à 10 %" to 10,
        "Quart de course — 100 % à 25 %" to 25,
        "Demi-course — 100 % à 50 %" to 50,
        "Trois quarts — 100 % à 75 %" to 75,
        "Course complète — progressive" to 100,
        "🎯 Gâchette longue — réagit au toucher, 100 % à 90 %" to CurvePoints.LONGUE,
        "🏔️ Gâchette ultra longue — réagit au toucher, 100 % au fond" to CurvePoints.ULTRA_LONGUE
    )

    private var sensCible = 0
    private var courseCible = 0

    private fun gachetteLongue(pr: Int, side: Int) =
        courseFin(pr, side).let { it == CurvePoints.LONGUE || it == CurvePoints.ULTRA_LONGUE }

    private fun sensIndex(pr: Int, side: Int) =
        getSharedPreferences("etat", MODE_PRIVATE).getInt("sens_${pr}_$side", -1).takeIf { it >= 0 }

    private fun courseFin(pr: Int, side: Int) =
        getSharedPreferences("etat", MODE_PRIVATE).getInt("course_${pr}_$side", -1).takeIf { it >= 0 }

    /** Choix du côté (les deux, gauche, droit) puis un interrupteur par préréglage. */
    private fun presetSwitches(pref: String, cibles: List<String>, noms: List<String>, valeurs: List<Int>,
                               cible: () -> Int, setCible: (Int) -> Unit, sections: Map<Int, String> = emptyMap()): List<View> {
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun sides() = when (cible()) { 1 -> listOf(0); 2 -> listOf(1); else -> listOf(0, 1) }
        fun maj() {
            chips.removeAllViews(); rows.removeAllViews()
            cibles.forEachIndexed { i, n ->
                chips.addView(Button(this).apply {
                    text = n; isAllCaps = false
                    background = rounded(if (i == cible()) ACCENT else CHIP, 40f)
                    setTextColor(if (i == cible()) 0xFF000000.toInt() else TEXT)
                    setOnClickListener { setCible(i); maj() }
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
            }
            fun courant(side: Int) = valeurs.indexOf(prefs.getInt("${pref}_${pr}_$side", -1))
            val cs = sides().map { courant(it) }
            val commun = if (cs.all { it == cs[0] }) cs[0] else -2
            val texte = when {
                commun >= 0 -> noms[commun]
                commun == -1 -> "Aucun"
                else -> "Différents (voir ci-dessous)"
            }
            rows.addView(button("▾  $texte") {
                val sel = if (commun >= 0) commun else if (commun == -1) -1 else -2
                lateinit var dlg: AlertDialog
                fun choisir(which: Int) {
                    dlg.dismiss()
                    if (!layersReady()) { maj(); return }
                    val ed = prefs.edit()
                    for (side in sides()) if (which < 0) ed.remove("${pref}_${pr}_$side") else ed.putInt("${pref}_${pr}_$side", valeurs[which])
                    ed.apply()
                    maj()
                    applyLayers()
                }
                val liste = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(4), dp(8), dp(4)) }
                fun ligne(texte: String, indice: Int) {
                    val actifL = indice == sel
                    val principal = texte.substringBefore(" — ").substringBefore(" : ")
                    val detail = when { " — " in texte -> texte.substringAfter(" — "); " : " in texte -> texte.substringAfter(" : "); else -> "" }
                    liste.addView(TextView(this).apply {
                        val sb = android.text.SpannableStringBuilder((if (actifL) "✓  " else "") + principal)
                        sb.setSpan(android.text.style.StyleSpan(Typeface.BOLD), 0, sb.length, 0)
                        if (detail.isNotEmpty()) {
                            val d0 = sb.length + 1
                            sb.append("\n").append(detail)
                            sb.setSpan(android.text.style.RelativeSizeSpan(0.82f), d0, sb.length, 0)
                            sb.setSpan(android.text.style.ForegroundColorSpan(MUTED), d0, sb.length, 0)
                        }
                        text = sb; textSize = 15f; setTextColor(if (actifL) 0xFF000000.toInt() else TEXT)
                        setPadding(dp(14), dp(9), dp(14), dp(9))
                        background = rounded(if (actifL) ACCENT else 0x00000000, dp(12).toFloat())
                        setOnClickListener { choisir(indice) }
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(2) })
                }
                ligne("Aucun — retrouve mes réglages d'avant", -1)
                noms.forEachIndexed { i, nom ->
                    sections[i]?.let { t ->
                        liste.addView(TextView(this).apply {
                            text = t.uppercase(); textSize = 11.5f; setTextColor(ACCENT); typeface = Typeface.DEFAULT_BOLD
                            setPadding(dp(14), dp(12), dp(14), dp(2))
                        })
                    }
                    ligne(nom, i)
                }
                dlg = AlertDialog.Builder(this).setTitle("Choisir (${cibles[cible()]})")
                    .setView(android.widget.ScrollView(this).apply { addView(liste) })
                    .setNegativeButton("Annuler", null).show()
            })
            for (side in 0..1) {
                val i = courant(side)
                rows.addView(body("${cibles[side + 1]} : " + (if (i >= 0) noms[i] else "aucun")))
            }
        }
        maj()
        return listOf(chips, rows)
    }

    /** Anneau posé sur le stick : la course est limitée, 100 % doit être atteint à l'amplitude restante. */
    private val ANNEAUX = listOf(90, 80, 70, 60)
    /** Types d'anneau : souple (course peu réduite), moyen, dur (course très réduite). */
    private val TYPES_ANNEAU = listOf("Anneau souple" to 85, "Anneau moyen" to 75, "Anneau dur" to 65)
    private var anneauCible = 0

    private fun anneauFin(pr: Int, side: Int) =
        getSharedPreferences("etat", MODE_PRIVATE).getInt("anneau_${pr}_$side", -1).takeIf { it >= 0 }

    private fun anneauCard(): View {
        val actif = (0..1).any { anneauFin(scufProfile, it) != null }
        return card(*(listOf(
            title("⭕ Anneau de précision" + if (actif) " — actif" else ""),
            body("Avec un anneau posé sur le stick, la course est plus courte. Choisis l'anneau le plus proche : 100 % est " +
                "atteint plus tôt et la réponse est vive dès le début du mouvement (anneau fin : 90 %, anneau épais : 60 %). Types : souple = 85 %, moyen = 75 %, dur = 65 %. Pour mesurer : « Avancé » → Assistant, il donne " +
                "l'amplitude atteinte ; prends la valeur égale ou juste en dessous. Ne le cumule pas avec le réglage de " +
                "l'assistant. Retire le préréglage quand tu enlèves l'anneau. Profil ${scufProfile + 1}.")
        ) + presetSwitches("anneau", listOf("Les deux", "Gauche", "Droit"), TYPES_ANNEAU.map { "${it.first} : 100 % à ${it.second} % de course" } + ANNEAUX.map { "100 % à $it % de course" }, TYPES_ANNEAU.map { it.second } + ANNEAUX,
            { anneauCible }, { anneauCible = it })).toTypedArray())
    }

    private fun sensitivityCard(): View {
        val actif = (0..1).any { sensIndex(scufProfile, it) != null }
        return card(*(listOf(
            title("🎯 Préréglages de sensibilité" + if (actif) " — actif" else ""),
            body("Choisis le stick, puis active un niveau (un seul par stick). Désactiver remet tes réglages d'avant. " +
                "Profil ${scufProfile + 1}. En 80 %, la sortie remonte à 100 % en bout de course. En Très lent et Ultra lent (en bas), le stick reste doux et n'atteint 100 % qu'à fond. " +
                "En Extrême et Instantané, le stick devient presque tout ou rien : un léger décentrage peut faire bouger seul.")
        ) + presetSwitches("sens", listOf("Les deux", "Gauche", "Droit"), SENSIBILITES.map { it.first }, SENSIBILITES.indices.toList(),
            { sensCible }, { sensCible = it },
            sections = mapOf(0 to "Niveaux de sensibilité", 5 to "Très réactif", 7 to "Lent", 9 to "Courbes maison", 15 to "Très raide"))).toTypedArray())
    }

    /** Préréglages de course pour L2, R2 ou les deux. */
    private fun triggerPresetsCard(): View {
        val actif = (0..1).any { courseFin(scufProfile, it) != null }
        return card(*(listOf(
            title("⚡ Préréglages de course" + if (actif) " — actif" else ""),
            body("Choisis la gâchette, puis active une course (une seule par gâchette). Désactiver remet tes réglages d'avant. " +
                "Profil ${scufProfile + 1}. En instantanée ou ultra-courte, un doigt posé peut suffire à déclencher.")
        ) + presetSwitches("course", listOf("L2 et R2", "L2", "R2"), COURSES.map { it.first }, COURSES.map { it.second },
            { courseCible }, { courseCible = it },
            sections = mapOf(0 to "Déclenche très vite", 4 to "Course moyenne", 7 to "Course complète", 8 to "Réagit au toucher"))).toTypedArray())
    }

    /** Renvoie à la manette les réglages affichés d'une gâchette (courbe, zones mortes, avancés) puis les vérifie à la relecture. */
    private fun ecrireGachette(side: Int) {
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
        val pr = scufProfile
        val pts = points(cfg[cfgKey(0x65, pr, side)])
        if (pts == null) { toast("Réglages pas encore lus : appuie sur « Relire »"); return }
        sendCurve(0x65, side, pts)
        for (code in listOf(0x15, 0x17)) {
            val p = cfg[cfgKey(code, pr, side)]
            if (p != null && p.size >= 4 && p[2].toInt() == 0) sendBlock(code, side, p.copyOfRange(3, p.size))
        }
        startVerify()
        toast("Réglages de ${if (side == 0) "L2" else "R2"} envoyés, vérification en cours…")
    }

    /** Réglages essentiels d'une gâchette : course et zones mortes. */
    private fun essentialTriggerCard(side: Int): View {
        val nom = if (side == 0) "Gâchette L2" else "Gâchette R2"
        val v = mutableListOf<View>(title(nom))
        val type = travelType(points(cfg[cfgKey(0x65, scufProfile, side)]))
        v.add(label("Course actuelle : " + when (type) { 1 -> "courte"; 0 -> "longue"; 2 -> "personnalisée"; else -> "pas encore lue" }))
        v.add(switchRow("Course courte (100 % à mi-course)", type == 1) { on ->
            if (!scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return@switchRow }
            writeTriggerCurve(side, travelPoints(on))
            toast((if (side == 0) "L2" else "R2") + " : course " + if (on) "courte" else "longue")
            main.postDelayed({ rebuildKeepScroll() }, 1200)
        })
        deadzoneSliders(v, 0x15, side)
        v.add(button("✔ Écrire ces réglages dans la manette") { ecrireGachette(side) })
        v.add(body("Pour un vrai déclic instantané, bascule aussi l'interrupteur physique au dos de la manette."))
        return card(*v.toTypedArray())
    }

    // ----- Onglet Préréglages : tout ce qui s'applique en un appui -----
    private fun buildPresetsTab() {
        content.addView(body("Chaque préréglage s'applique au profil choisi en haut et vérifie le résultat dans la manette. Les modes se combinent entre eux."))
        content.addView(jeuxCard())
        content.addView(packsCard())
        content.addView(modesCard())
        content.addView(mesZonesCard())
        content.addView(zonesPlusCard())
        content.addView(mesPresetsCard())
        content.addView(title("Rapidité de réponse"))
        content.addView(sensitivityCard())
        content.addView(triggerPresetsCard())
        content.addView(boostCard())
        content.addView(ultraCard())
        content.addView(title("Forme des sticks"))
        content.addView(hautsCard())
        content.addView(title("Sécurité"))
        content.addView(backupCard())
    }

    /** Réglages essentiels d'un stick : zones mortes (la forme est dans « Mouvements en direct »). */
    private fun essentialStickCard(side: Int): View {
        val nom = if (side == 0) "Joystick gauche" else "Joystick droit"
        val v = mutableListOf<View>(title(nom))
        deadzoneSliders(v, 0x11, side)
        if (cfg[cfgKey(0x11, scufProfile, side)] == null) v.add(body("Pas encore lu : connecte la manette puis « Relire »."))
        else v.add(body("Zone intérieure : plus basse = réagit plus tôt. Zone extérieure : plus haute = 100 % atteint plus tôt."))
        return card(*v.toTypedArray())
    }

    private fun texte(t: String, taille: Float, couleur: Int, gras: Boolean = false) = TextView(this).apply {
        text = t; textSize = taille; setTextColor(couleur)
        if (gras) typeface = Typeface.DEFAULT_BOLD
    }

    /** Grande case : une icône au-dessus d'un titre, avec une ligne d'explication facultative. */
    private fun grandeCase(icone: String, titre: String, resume: String?, fond: android.graphics.drawable.Drawable,
                           onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        background = fond; setPadding(dp(8), dp(6), dp(8), dp(6))
        addView(texte(icone, 30f, TEXT).apply { gravity = Gravity.CENTER })
        addView(texte(titre, 16f, TEXT).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0) })
        resume?.let { addView(texte(it, 12f, MUTED).apply { gravity = Gravity.CENTER }) }
        setOnClickListener { onClick() }
    }

    private fun degrade(haut: Int, bas: Int) = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(haut, bas))
        .apply { cornerRadius = dp(10).toFloat() }

    private fun buildHome() {
        val large = paysage()
        val ecart = dp(10)
        val corps = (resources.displayMetrics.heightPixels - dp(104)).coerceIn(dp(220), dp(340))

        // En-tête : pastille et message de bienvenue
        content.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(if (large) 56 else 4), dp(if (large) 6 else 28), 0, dp(10))
            addView(texte("MC", 16f, 0xFF000000.toInt(), true).apply {
                gravity = Gravity.CENTER
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(ACCENT) }
            }, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(12) })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(texte("Bienvenue dans Manette Config", 13f, ACCENT))
                addView(texte("Configurez. Ajustez. Jouez. 🚀", 17f, TEXT, true))
            })
        })

        val actifs = modesActifs(scufProfile).size
        val configurer = grandeCase("🎛️", "Configurer", null, rounded(CARD, dp(10).toFloat())) { showTab(6) }
        val parametres = grandeCase("⚙️", "Paramètres", null, rounded(CARD, dp(10).toFloat())) { showTab(5) }
        val guide = grandeCase("📘", "GUIDE DE DÉMARRAGE", "Les premiers pas",
            degrade(0xFF5A6472.toInt(), 0xFF2A2F37.toInt())) { montrerGuide() }
        val modes = grandeCase("⚡", "MODES ET PRÉRÉGLAGES", if (actifs == 0) "Jeux, Boost" else "$actifs mode(s) actif(s)",
            degrade(0xFF6B3A12.toInt(), 0xFF1E1E20.toInt())) { showTab(4) }
        val etat = carteManette()

        fun rangee(a: View, b: View, hauteur: Int) = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(a, LinearLayout.LayoutParams(0, hauteur, 1f).apply { marginEnd = ecart })
            addView(b, LinearLayout.LayoutParams(0, hauteur, 1f))
        }
        if (large) {
            val bas = (corps * 0.34f).toInt()
            val gauche = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(configurer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { bottomMargin = ecart })
                addView(parametres, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            }
            val droite = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(rangee(guide, modes, corps - bas - ecart))
                addView(etat, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, bas).apply { topMargin = ecart })
            }
            content.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(gauche, LinearLayout.LayoutParams(0, corps, 1f).apply { marginEnd = ecart })
                addView(droite, LinearLayout.LayoutParams(0, corps, 2.4f))
            })
        } else {
            content.addView(rangee(configurer, parametres, dp(130)))
            content.addView(rangee(guide, modes, dp(150)), LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = ecart })
            content.addView(etat, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(110)).apply { topMargin = ecart })
        }
    }

    /** Bandeau de la manette : connexion, profil et batterie. */
    private fun carteManette(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        background = rounded(CARD, dp(10).toFloat()); setPadding(dp(16), dp(6), dp(16), dp(6))
        val vert = 0xFF1EE05A.toInt()
        addView(texte("🎮", 34f, TEXT), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { marginEnd = dp(16) })
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            addView(texte("SCUF OMEGA", 17f, TEXT, true))
            addView(LinearLayout(this@MainActivity).apply {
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

    private fun montrerGuide() {
        AlertDialog.Builder(this).setTitle("Guide de démarrage")
            .setMessage("1. Allume la manette et appaire-la au téléphone en Bluetooth.\n\n" +
                "2. Sur l'accueil, touche le bandeau « SCUF OMEGA » pour la connecter.\n\n" +
                "3. Choisis le profil à régler.\n\n" +
                "4. « Configurer » : joysticks et gâchettes. « Avancé » donne les courbes et les réglages fins.\n\n" +
                "5. « Modes et préréglages » : jeux, Boost et tes préréglages.\n\n" +
                "Avant de faire des essais, enregistre ton profil : « Modes et préréglages » → « Sauvegarde du profil ».")
            .setPositiveButton("OK", null).show()
    }

    /** Écran « Configurer » : que veut-on régler ? */
    private fun buildConfigurer() {
        val large = paysage()
        val hauteur = if (large) (resources.displayMetrics.heightPixels - dp(130)).coerceIn(dp(120), dp(220)) else dp(130)
        val cases = listOf(
            grandeCase("🕹️", "Joysticks", "Sensibilité, zones mortes", rounded(CARD, dp(10).toFloat())) { stickSub = 0; showTab(2) },
            grandeCase("🎯", "Gâchettes", "Course, inversion", rounded(CARD, dp(10).toFloat())) { trigSub = 0; showTab(3) },
            grandeCase("🎮", "Touches", "Assignation, combinaisons, SOCD", rounded(CARD, dp(10).toFloat())) { showTab(1) })
        val row = LinearLayout(this).apply { orientation = if (large) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL }
        cases.forEachIndexed { i, c ->
            row.addView(c, if (large) LinearLayout.LayoutParams(0, hauteur, 1f).apply { if (i > 0) marginStart = dp(10) }
                else LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, hauteur).apply { bottomMargin = dp(10) })
        }
        content.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(8) })
    }

    private fun curvesRow(code: Int, a: String, b: String): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        for ((side, nom) in listOf(0 to a, 1 to b)) {
            val col = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
            col.addView(label(nom))
            val pts = points(cfg[cfgKey(code, scufProfile, side)])
            col.addView(if (pts != null) PointsView(this@MainActivity).apply { set(pts) } else body("pas encore lue"))
            addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (side == 0) marginEnd = dp(8) })
        }
    }

    /** Points d'une forme de courbe pour l'aperçu (sans envoi à la manette). */
    private fun courbeTest(c: Curve): List<Pair<Int, Int>> =
        (0..10).map { it * 10 to (c.apply(it / 10f) * 100).toInt().coerceIn(0, 100) }

    /** Carte en haut de la page Gâchettes : action de chaque gâchette, et ce qui change quand on la lâche. */
    private fun actionsGachettesCard(): View {
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val version = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Throwable) { "?" }
        val v = mutableListOf<View>(
            title("🎯 Action de chaque gâchette"),
            body("Choisis ce que fait chaque gâchette : la courbe et la course sont écrites dans la manette tout de suite. Version $version."),
            repliable("ℹ️ Comment lire ces menus", listOf(body(
                "• Une section par jeu (🎮) : « Préréglage du jeu » vient de son préréglage, les autres sont d'autres façons de jouer (avec une variante quand l'autre gâchette est tenue).\n" +
                "• « Quand je tiens ou lâche… passe à » : une gâchette peut changer l'autre. « Rien » = aucune règle.")),
                ouvert = false, couleur = MUTED)
        )
        val info = body("En attente d'un signal des gâchettes : appuie sur L2 ou R2 (la manette doit être connectée à l'appli).")
        suiviInfo = info
        v.add(info)
        main.removeCallbacks(infoTick); main.postDelayed(infoTick, 500)
        fun libellesPour(s: Int) = listOf("Aucune — réglages libres") + ACTIONS_GACHETTE.map { "${it.emoji} ${nomAction(s, it)} — ${objectifTexte(it.objectif)}" }
        // Un réglage par jeu et par gâchette, créé à partir du préréglage du jeu : action de base + variante quand l'autre gâchette est tenue
        val jeuxGachettes = JEUX_REGLAGE.filter { OBJECTIFS_GACHETTES[it.id] != null }
        // Pour chaque jeu : d'abord le réglage de son préréglage, puis d'autres façons de jouer (REGLAGES_GACHETTES)
        fun entreesJeux(s: Int): List<Pair<JeuReglage, ReglageGachette?>> = jeuxGachettes.flatMap { g ->
            listOf<Pair<JeuReglage, ReglageGachette?>>(g to null) + REGLAGES_GACHETTES.filter { it.jeu == g.id && it.side == s }.map { g to it }
        }
        fun libellesAction(s: Int) = libellesPour(s) + entreesJeux(s).map { (g, r) ->
            if (r != null) "🎮 ${g.nom} — ${r.nom}" else {
                val o = reglagesOrigine(g)
                val base = ACTIONS_GACHETTE.firstOrNull { it.id == o["act$s"] }
                val variante = ACTIONS_GACHETTE.firstOrNull { it.id == o["tient${1 - s}"] }?.takeIf { it.id != base?.id }
                "🎮 ${g.nom} — " + (base?.let { nomActionJeu(g.id, s, it) } ?: "?") + (variante?.let { " + " + nomActionJeu(g.id, s, it) } ?: "")
            }
        }
        // Liste groupée : les actions de base, puis une section par jeu avec des sous-titres (rien = true pour les menus « passe à »)
        fun choixItemsG(s: Int, rien: Boolean): List<ChoixItem> {
            val bases = libellesPour(s).let { if (rien) listOf("Rien") + it.drop(1) else it }
            val entrees = entreesJeux(s)
            val complets = libellesAction(s).drop(libellesPour(s).size)
            return bases.map { ChoixItem(it, "Actions de base", it) } + entrees.mapIndexed { i, (g, r) ->
                val sous = when {
                    r == null -> "Préréglage du jeu"
                    r.id.startsWith("n_") || r.id.endsWith("_v") -> "Autres combinaisons"
                    else -> "Réglages du jeu"
                }
                ChoixItem(complets[i], "${g.emoji} ${g.nom}", complets[i].removePrefix("🎮 ${g.nom} — ").replaceFirstChar { c -> c.uppercaseChar() }, sous)
            }
        }
        prefs.getString("jeuGachettes_$pr", null)?.let { id -> JEUX_REGLAGE.firstOrNull { it.id == id } }
            ?.let { v.add(body("Noms des actions adaptés au jeu : ${it.emoji} ${it.nom}.")) }
        for (side in 0..1) {
            val cote = if (side == 0) "L2" else "R2"
            val bloc = ArrayList<View>()
            val choisi = prefs.getString("reglageGachette_${pr}_$side", null)
            val jeuChoisi = entreesJeux(side).indexOfFirst { (g, r) -> choisi == g.id + (r?.let { ":" + it.id } ?: "") }
            val idx = if (jeuChoisi >= 0) 1 + ACTIONS_GACHETTE.size + jeuChoisi
                else ACTIONS_GACHETTE.indexOfFirst { it.id == prefs.getString("actionGachette_${pr}_$side", null) } + 1
            bloc.add(label("Action de $cote"))
            bloc.add(choixGroupe("Action de $cote", choixItemsG(side, false), idx) { k ->
                if (k == idx) return@choixGroupe
                when {
                    k == 0 -> actionGachetteAppliquer(side, null)
                    k <= ACTIONS_GACHETTE.size -> actionGachetteAppliquer(side, ACTIONS_GACHETTE[k - 1].id)
                    else -> {
                        val (g, r) = entreesJeux(side)[k - 1 - ACTIONS_GACHETTE.size]
                        actionGachetteAppliquer(side, r?.base ?: reglagesOrigine(g)["act$side"], jeuId = g.id, reglageId = r?.id)
                    }
                }
            })
            // Tenue / lâchée (suivi en direct, voir suiviGachettes). D'abord ce qui change CETTE gâchette quand on tient ou lâche l'autre,
            // puis ce que cette gâchette fait changer à l'autre. Chaque réglage figure donc dans la section des deux gâchettes.
            val regBloc = ArrayList<View>()
            regBloc.add(body("Une gâchette peut changer l'autre quand tu la tiens ou la lâches. « Rien » = aucune règle."))
            var nbRegles = 0
            for (source in listOf(1 - side, side)) {
                val coteS = if (source == 0) "L2" else "R2"
                val cible = 1 - source
                val coteC = if (cible == 0) "L2" else "R2"
                for ((cle, quand) in listOf("tient" to "tiens", "relache" to "lâche")) {
                    val clePref = "${cle}_${pr}_$source"
                    if (prefs.getString(clePref, null) != null) nbRegles++
                    val q = "Quand je $quand $coteS, $coteC passe à"
                    regBloc.add(label(q))
                    // Rien, les actions, puis les réglages 🎮 des jeux pour cette gâchette
                    val vals = (listOf<String?>(null) + ACTIONS_GACHETTE.map { it.id } + entreesJeux(cible).map { (g, r) -> g.id + ":" + (r?.id ?: "base") }).toMutableList()
                    val items = choixItemsG(cible, true).toMutableList()
                    val courant = prefs.getString(clePref, null)
                    if (courant != null && courant !in vals) {
                        vals.add(courant)
                        val l = regleGachetteDe(courant, cible)?.let { "🎮 ${it.nom}" } ?: courant
                        items.add(ChoixItem(l, "Autre", l))
                    }
                    regBloc.add(choixGroupe(q, items, vals.indexOf(courant).coerceAtLeast(0)) { k ->
                        val nouveau = vals[k]
                        if (nouveau == prefs.getString(clePref, null)) return@choixGroupe
                        prefs.edit().apply { if (nouveau == null) remove(clePref) else putString(clePref, nouveau) }.apply()
                        setStreams(modeFor(currentTab))
                    })
                }
            }
            bloc.add(repliable("⚡ Changements automatiques — " + (if (nbRegles == 0) "aucune règle" else if (nbRegles == 1) "1 règle" else "$nbRegles règles"), regBloc, ouvert = nbRegles > 0, couleur = TEXT))
            v.add(repliable("Gâchette $cote", bloc, couleur = couleurCote(false, side)))
        }
        v.addAll(vitesseAutoViews())
        v.add(body("Le suivi passe par la connexion Bluetooth de l'appli avec la manette, la même que les barres : il ne dépend pas de l'endroit où tu joues. Il reste actif appli en arrière-plan, mais Android peut la fermer au bout d'un moment : l'appli doit rester connectée."))
        return card(*v.toTypedArray())
    }

    /** Quatre couches de courbe par élément ; chaque interrupteur allume une couche. Les couches allumées s'associent en une seule, envoyée à la manette. */
    private fun dualCurveCard(stick: Boolean): View {
        val kind = if (stick) "" else "trig"
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val pr = scufProfile
        val ordre = Curve.values().toList()
        val labels = ordre.map { it.label }
        val v = mutableListOf<View>(
            title(if (stick) "Courbes par stick" else "Courbes par gâchette"),
            body("Chaque ${if (stick) "stick" else "gâchette"} peut avoir jusqu'à quatre couches. Interrupteur allumé = la couche s'applique. Les couches allumées s'associent en une seule courbe, envoyée à la manette. Aucune allumée = linéaire."),
            body("Repères : stick gauche en bleu, stick droit en turquoise, L2 en violet, R2 en rose. Courbe 1 en orange, courbe 2 en vert, courbe 3 en jaune, courbe 4 en blanc.")
        )
        for (side in 0..1) {
            val bloc = ArrayList<View>()
            val nom = if (stick) (if (side == 0) "Joystick gauche" else "Joystick droit") else (if (side == 0) "Gâchette L2" else "Gâchette R2")
            val formes = IntArray(4)
            val allumees = BooleanArray(4)
            val apercus = Array(4) { CourbeApercu(this) }
            val place = IntArray(4)
            var lisse = prefs.getBoolean("${kind}lisse_${pr}_$side", false)
            val defauts = intArrayOf(Curve.AGGRESSIVE.ordinal, Curve.SMOOTH.ordinal, Curve.LINEAR.ordinal, Curve.LINEAR.ordinal)
            for (i in 0..3) {
                formes[i] = prefs.getInt("${kind}curve${'A' + i}_${pr}_$side", defauts[i])
                allumees[i] = prefs.getBoolean("${kind}curveOn${'A' + i}_${pr}_$side", i < 2)
                place[i] = prefs.getInt("${kind}curveH${'A' + i}_${pr}_$side", 0).coerceIn(-20, 20)
                apercus[i].pts = decaler(courbeTest(Curve.values()[formes[i]]), place[i])
                apercus[i].couleur = COULEURS_COURBES[i]
                apercus[i].lisse = lisse
            }
            fun courbeFinale(): List<Pair<Int, Int>> {
                val actives = (0..3).filter { allumees[it] }.map { decaler(courbeTest(Curve.values()[formes[it]]), place[it]) }
                return when (actives.size) {
                    0 -> courbeTest(Curve.LINEAR)
                    1 -> actives[0]
                    else -> if (lisse) CurvePoints.evenLisse(actives.reduce { x, y -> CurvePoints.composeLisse(x, y) })
                        else CurvePoints.even(actives.reduce { x, y -> CurvePoints.compose(x, y) })
                }
            }
            fun appliquer() {
                if (stick) majDiagonale(side)
                // Réglage fait à la main : la gâchette n'est plus rattachée à une action prédéfinie
                if (!stick) prefs.edit().remove("actionGachette_${pr}_$side").apply()
                if (!layersReady()) return
                val pts = courbeFinale()
                if (stick) saveStickPreset(side, pts) else saveTrigPreset(side, pts)
                applyLayers()
                val nb = allumees.count { it }
                toast("$nom : " + (if (nb == 0) "linéaire" else "$nb couche(s) associée(s)") + ", envoyé à la manette")
                main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 1200)
            }
            bloc.add(switchRow("Lissage entre les couches (courbe plus douce)", lisse) { on ->
                lisse = on
                prefs.edit().putBoolean("${kind}lisse_${pr}_$side", on).apply()
                apercus.forEach { it.lisse = on; it.invalidate() }
                appliquer()
                rebuildKeepScroll()
            })
            for (i in 0..3) {
                val lettre = 'A' + i
                val nbAllumees = allumees.count { it }
                val etat = when {
                    !allumees[i] -> "○ Courbe ${i + 1} — coupée"
                    nbAllumees >= 2 -> "● Courbe ${i + 1} — associée"
                    else -> "● Courbe ${i + 1} — active seule"
                }
                bloc.add(texte(etat, 14f, if (allumees[i]) COULEURS_COURBES[i] else MUTED, allumees[i]))
                bloc.add(switchRow("Courbe ${i + 1} activée", allumees[i]) { on ->
                    allumees[i] = on
                    prefs.edit().putBoolean("${kind}curveOn${lettre}_${pr}_$side", on).apply()
                    appliquer()
                    rebuildKeepScroll()
                })
                if (allumees[i]) {
                    bloc.add(spinner(labels, ordre.indexOf(Curve.values()[formes[i]])) { k ->
                        val ord = ordre[k].ordinal
                        if (ord == formes[i]) return@spinner
                        formes[i] = ord
                        prefs.edit().putInt("${kind}curve${lettre}_${pr}_$side", ord).apply()
                        apercus[i].pts = decaler(courbeTest(Curve.values()[ord]), place[i])
                        appliquer()
                        if (stick) main.post { rebuildKeepScroll() }
                    })
                    bloc.add(slider("Place de la courbe (− bas, + haut)", -20, 20, place[i], " %") { d ->
                        place[i] = d
                        prefs.edit().putInt("${kind}curveH${lettre}_${pr}_$side", d).apply()
                        apercus[i].pts = decaler(courbeTest(Curve.values()[formes[i]]), d)
                        appliquer()
                    })
                    if (stick) {
                        // Forme du stick de cette couche : automatique (suit la courbe), choisie ou aucune. Les couches allumées se combinent (la plus ouverte).
                        val auto = formeAutoPour(Curve.values()[formes[i]])
                        bloc.add(spinner(listOf("Forme : automatique — " + (auto?.let { FORMES[it] } ?: "aucune pour cette courbe"),
                            "Forme : Cercle", "Forme : Carré arrondi", "Forme : Carré", "Forme : aucune"),
                            prefs.getInt("curveForme${lettre}_${pr}_$side", 0).coerceIn(0, 4)) { k ->
                            if (k == prefs.getInt("curveForme${lettre}_${pr}_$side", 0)) return@spinner
                            prefs.edit().putInt("curveForme${lettre}_${pr}_$side", k).apply()
                            appliquer()
                        })
                    }
                    bloc.add(apercus[i])
                }
            }
            bloc.add(button("Enregistrer comme préréglage") {
                // Nom par défaut : côté + couches allumées, ex. « Gauche : Douce + Linéaire »
                val cote = if (stick) (if (side == 0) "Gauche" else "Droit") else (if (side == 0) "L2" else "R2")
                val couches = (0..3).filter { allumees[it] }.map { Curve.values()[formes[it]].label.substringBefore(" (") }
                val nomDefaut = "$cote : " + couches.ifEmpty { listOf("Linéaire") }.joinToString(" + ")
                val et = EditText(this@MainActivity).apply { hint = "Nom du préréglage"; setText(nomDefaut) }
                AlertDialog.Builder(this@MainActivity).setTitle("Enregistrer ce préréglage").setView(et)
                    .setPositiveButton("Enregistrer") { _, _ ->
                        val n = et.text.toString().trim().ifEmpty { nomDefaut }
                        val liste = savedPresets(stick); liste.removeAll { it.first == n }
                        liste.add(n to courbeFinale()); storePresets(stick, liste)
                        toast("« $n » enregistré ✔"); rebuildKeepScroll()
                    }.setNegativeButton("Annuler", null).show()
            })
            v.add(repliable(nom, bloc, couleur = couleurCote(stick, side)))
        }
        return card(*v.toTypedArray())
    }

    /** Monte (+) ou baisse (−) la courbe au milieu, sans toucher aux extrémités (0 et 100). */
    private fun decaler(p: List<Pair<Int, Int>>, d: Int): List<Pair<Int, Int>> =
        if (d == 0) p else p.map { (x, y) -> x to Math.round(y + d * Math.sin(Math.PI * x / 100.0)).toInt().coerceIn(0, 100) }

    /** Test : deux courbes, une par sens du stick. Aperçu seulement, rien n'est envoyé à la manette. */
    private fun deuxCourbesTest(): View {
        val labels = Curve.values().map { it.label }
        var positif = Curve.AGGRESSIVE.ordinal
        var negatif = Curve.SMOOTH.ordinal
        val apercuPos = CourbeApercu(this).apply { pts = courbeTest(Curve.values()[positif]) }
        val apercuNeg = CourbeApercu(this).apply { pts = courbeTest(Curve.values()[negatif]) }
        return card(
            title("Deux courbes — test"),
            body("Aperçu seulement : rien n'est envoyé à la manette, qui n'accepte pour l'instant qu'une courbe par stick."),
            label("Sens positif (vers le haut ou la droite)"),
            spinner(labels, positif) { positif = it; apercuPos.pts = courbeTest(Curve.values()[it]) },
            apercuPos,
            label("Sens négatif (vers le bas ou la gauche)"),
            spinner(labels, negatif) { negatif = it; apercuNeg.pts = courbeTest(Curve.values()[it]) },
            apercuNeg,
            body("Test d'écriture sûr : écrit une courbe de test avec les codes connus, la relit, puis remet la courbe d'origine."),
            button("Test d'écriture : stick gauche") { testEcritureSure(0) },
            button("Test d'écriture : stick droit") { testEcritureSure(1) }
        )
    }

    private fun pareilCourbe(a: List<Pair<Int, Int>>, b: List<Pair<Int, Int>>) =
        a.size == b.size && a.zip(b).all { (x, y) -> kotlin.math.abs(x.second - y.second) <= 2 }

    /** Écrit une courbe de test, la relit, puis remet la courbe d'origine (codes connus uniquement). */
    private fun testEcritureSure(side: Int) {
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
        val pr = scufProfile
        val orig = points(cfg[cfgKey(0x63, pr, side)])?.takeIf { it.size == 11 }
            ?: run { toast("Relis d'abord les courbes (touche « Relire »)"); return }
        val nom = if (side == 0) "gauche" else "droit"
        AlertDialog.Builder(this)
            .setMessage("Test sur le stick $nom : la courbe sera remplacée par une courbe de test, relue, puis remise à l'identique. Continuer ?")
            .setPositiveButton("Lancer") { _, _ ->
                val test = courbeTest(if (orig == courbeTest(Curve.EXPO)) Curve.LINEAR else Curve.EXPO)
                getSharedPreferences("etat", MODE_PRIVATE).edit().putString("testOrig_${pr}_$side", ptsToStr(orig)).apply()
                sendCurve(0x63, side, test)
                main.postDelayed({
                    val ecrit = points(cfg[cfgKey(0x63, pr, side)])?.let { pareilCourbe(it, test) } ?: false
                    sendCurve(0x63, side, orig)
                    main.postDelayed({
                        val remis = points(cfg[cfgKey(0x63, pr, side)])?.let { pareilCourbe(it, orig) } ?: false
                        if (remis) getSharedPreferences("etat", MODE_PRIVATE).edit().remove("testOrig_${pr}_$side").apply()
                        AlertDialog.Builder(this)
                            .setTitle("Résultat du test (stick $nom)")
                            .setMessage("Courbe de test relue par la manette : ${if (ecrit) "oui" else "non"}\nCourbe d'origine remise : ${if (remis) "oui" else "non, relis les courbes et vérifie le stick"}")
                            .setPositiveButton("OK", null).show()
                    }, 2500)
                }, 2500)
            }
            .setNegativeButton("Annuler", null).show()
    }

    /** Courbes relues dans la manette, modes compris. */
    private fun courbesCard(sticks: Boolean, gachettes: Boolean): View {
        val v = mutableListOf<View>(title("Courbes dans la manette"))
        if (sticks) v.add(curvesRow(0x63, "Joystick gauche", "Joystick droit"))
        if (gachettes) v.add(curvesRow(0x65, "Gâchette L2", "Gâchette R2"))
        if (sticks) v.add(deuxCourbesTest())
        if (sticks) v.addAll(debutMouViews("sticks", 0x63, 0x11, "des deux sticks"))
        if (gachettes) v.addAll(debutMouViews("gachettes", 0x65, 0x15, "des deux gâchettes"))
        if (sticks) v.addAll(boutonsCopie(true))
        if (gachettes) v.addAll(boutonsCopie(false))
        return card(*v.toTypedArray())
    }

    /** Recopie d'un côté sur l'autre la courbe, les zones mortes, les réglages avancés et la course (profil actif). */
    private fun copierReglages(stick: Boolean, de: Int) {
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
        val vers = 1 - de
        val pr = scufProfile
        val courbe = if (stick) 0x63 else 0x65
        val blocs = if (stick) listOf(0x11, 0x13) else listOf(0x15, 0x17)
        val noms = if (stick) listOf("stick gauche", "stick droit") else listOf("L2", "R2")
        val pts = points(cfg[cfgKey(courbe, pr, de)])
        if (pts == null) { toast("Réglages de ${noms[de]} pas encore lus : appuie sur « Relire »"); return }
        AlertDialog.Builder(this).setMessage("Copier tous les réglages de ${noms[de]} sur ${noms[vers]} (profil ${pr + 1}) ?")
            .setPositiveButton("Copier") { _, _ ->
                sendCurve(courbe, vers, pts)
                for (code in blocs) {
                    val p = cfg[cfgKey(code, pr, de)]
                    if (p != null && p.size >= 4 && p[2].toInt() == 0) sendBlock(code, vers, p.copyOfRange(3, p.size))
                }
                val prefs = getSharedPreferences("etat", MODE_PRIVATE)
                for (k in listOf("course", "sens")) {
                    val v = prefs.getInt("${k}_${pr}_$de", -1)
                    if (v >= 0) prefs.edit().putInt("${k}_${pr}_$vers", v).apply() else prefs.edit().remove("${k}_${pr}_$vers").apply()
                }
                startVerify()
                toast("${noms[de]} copié sur ${noms[vers]} : appuie sur « Relire » pour vérifier")
                rebuildKeepScroll()
            }.setNegativeButton("Annuler", null).show()
    }

    private fun boutonsCopie(stick: Boolean): List<View> {
        val n = if (stick) listOf("stick gauche", "stick droit") else listOf("L2", "R2")
        return listOf(
            button("Copier ${n[0]} vers ${n[1]}") { copierReglages(stick, 0) },
            button("Copier ${n[1]} vers ${n[0]}") { copierReglages(stick, 1) }
        )
    }

    /** Réglage en un geste : zone coupée au début de la course (zone morte minimale) + courbe molle (+) ou vive (−) au départ. */
    private fun debutMouViews(famille: String, codeCourbe: Int, codeAdv: Int, nom: String): List<View> {
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        var zone = prefs.getInt("mou_${famille}_zone", if (famille == "sticks") 5 else 2)
        var doux = prefs.getInt("mou_${famille}_vif", 0)
        fun appliquer(cotes: IntRange = 0..1) {
            if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
            val p = if (doux >= 0) 1.0 + doux / 40.0 else 1.0 / (1.0 + (-doux) / 40.0)
            val pts = (0..10).map { i -> i * 10 to (if (i == 0) 0 else if (i == 10) 100 else (Math.pow(i / 10.0, p) * 100).toInt().coerceIn(0, 100)) }
            for (side in cotes) {
                sendCurve(codeCourbe, side, pts)
                writeAdv(codeAdv, side) { it[1] = zone.toByte() }
            }
            startVerify()
            toast("Réglage envoyé : appuie sur « Relire » pour voir ce que la manette a gardé")
        }
        return listOf(
            title("Réponse vive / molle ($nom)"),
            body("Zone coupée : début de course ignoré (zone morte minimale, 0 à 15 %). " +
                "Début de course : valeurs négatives = réponse VIVE (forte dès les petits mouvements), positives = molle, 0 = linéaire. " +
                "Le 100 % est toujours atteint en fin de course."),
            slider("Zone coupée", 0, 15, zone, "%") { zone = it; prefs.edit().putInt("mou_${famille}_zone", it).apply() },
            slider("Début de course (− vif / + mou)", -100, 100, doux, "") { doux = it; prefs.edit().putInt("mou_${famille}_vif", it).apply() },
            button("⚡ Réponse vive (zone ${if (famille == "sticks") 5 else 1} %, courbe relevée)") {
                zone = if (famille == "sticks") 5 else 1; doux = -60
                prefs.edit().putInt("mou_${famille}_zone", zone).putInt("mou_${famille}_vif", -60).apply()
                appliquer(); rebuildKeepScroll()
            },
            *(if (famille == "gachettes") arrayOf(button("⚡ Rendre R2 plus vive (R2 seulement, zone 0 %)") {
                zone = 0; doux = -70
                prefs.edit().putInt("mou_${famille}_zone", 0).putInt("mou_${famille}_vif", -70).apply()
                appliquer(1..1); rebuildKeepScroll()
            }) else emptyArray<View>()),
            button("Appliquer les curseurs aux deux côtés") { appliquer() }
        )
    }

    private fun buildButtons() {
        scufSection = scufSection.coerceIn(0, 3)
        if (boutonsAvance) {
            content.addView(identCard())
            content.addView(detectionCard())
            return
        }
        val zones = listOf(3, 0, 1, 2)
        content.addView(subTabs(listOf("Avant", "Arrière", "Dessus", "Touches G"), zones.indexOf(scufSection)) {
            scufSection = zones[it]; showTab(1)
        })
        buildLayoutSection(scufSection)
        content.addView(assignationsCard())
        content.addView(toutRemettreCard())
    }

    /** Liste de toutes les assignations lues dans la manette ; touche une ligne pour la changer. */
    private fun assignationsCard(): View {
        val pr = scufProfile
        val lue = if (remapProfile == pr) lastRemap else emptyList()
        val sorties = BOUTONS_STANDARD.mapNotNull { n -> stdCode(n)?.let { n to it } }
        val stdCodes = sorties.map { it.second }
        val v = mutableListOf<View>(title("🎮 Assignation des touches — profil ${pr + 1}"))
        if (lue.isEmpty()) {
            v.add(body("Table pas encore lue : connecte la manette puis touche « Relire »."))
        } else {
            v.add(body("Touche une ligne pour changer l'action de cette touche (une seule action). Pour deux touches ensemble, utilise la carte plus bas."))
            for ((code, sortie) in lue) {
                val nom = inNames[code] ?: outNames[code] ?: physMap().entries.firstOrNull { it.value == code }?.let { "Palette ${it.key}" } ?: "Touche supplémentaire ${hex2(code)}"
                val actuel = actionTexte(code, sortie)
                v.add(button("$nom → $actuel") {
                    if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
                    AlertDialog.Builder(this).setTitle("$nom envoie…")
                        .setItems((sorties.map { it.first } + "➕ Deux touches ensemble…").toTypedArray()) { _, i ->
                            val cle = "palOrig_${pr}_$code"
                            val prefs = getSharedPreferences("etat", MODE_PRIVATE)
                            if (code !in stdCodes && !prefs.contains(cle) && sortie != null) prefs.edit().putInt(cle, sortie).apply()
                            if (i >= sorties.size) { deuxTouches(code, sortie); return@setItems }
                            run {
                                prefs.edit().remove("comboOut_${pr}_$code").apply()
                                scuf.send(ScufProtocol.writeRemap(pr, code, sorties[i].second))
                                scuf.send(ScufProtocol.readRemap(pr))
                                verifierEcriture(code, sorties[i].second)
                            }
                        }.setNegativeButton("Annuler", null).show()
                })
            }
        }
        v.add(button("Relire") { relire() })
        v.add(body(if (tableBrute.isEmpty()) "Aucune table reçue." else "Table brute (pour diagnostic) :\n$tableBrute"))
        return card(*v.toTypedArray())
    }

    private var socdMode: Int? = null

    /** Les icônes et leur ordre sont ceux de l'appli SCUF officielle. */
    private val SOCD_MODES = listOf("◁ + ▷", "◁ + ▶", "◀ + ▷", "▲ / ▽", "◀ + ▶")

    private fun socdCard(): View {
        val actuel = socdMode
        val nom = actuel?.let { if (it == 0) "Neutre" else "mode ${it + 1} (${SOCD_MODES.getOrNull(it) ?: "?"})" }
        val v = mutableListOf<View>(
            title("↔️ SOCD (directions opposées)"),
            body("Ce que fait la manette quand deux directions opposées de la croix sont pressées ensemble. " +
                "Réglage commun aux 3 profils.\nActuel : ${nom ?: "pas encore lu"}"),
            body("Mêmes icônes, dans le même ordre, que l'appli SCUF officielle : touche-les là-bas pour lire leur description. " +
                "Le premier est Neutre. En compétition, vérifie que le mode choisi est autorisé.")
        )
        SOCD_MODES.forEachIndexed { i, icone ->
            v.add(switchRow(if (i == 0) "Neutre   $icone" else "Mode ${i + 1}   $icone", actuel == i) { on ->
                if (!scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return@switchRow }
                // Désactiver un mode revient à Neutre.
                scuf.send(ScufProtocol.read(ScufProtocol.WRITE_SOCD, if (on) i else 0))
                scuf.send(ScufProtocol.read(ScufProtocol.READ_SOCD))
                main.postDelayed({ rebuildKeepScroll() }, 1500)
            })
        }
        v.add(button("Relire") { if (scuf.ready) scuf.send(ScufProtocol.read(ScufProtocol.READ_SOCD)) else toast("Connecte d'abord la manette") })
        return card(*v.toTypedArray())
    }

    // ----- Détection automatique des touches assignées -----

    private var detector: PaddleDetector? = null
    private var axisTarget: String? = null

    /** Boutons arrière et touches G : ceux qui envoient une action choisie par l'utilisateur. */
    private val detectSlots get() = ScufLayout.ALL_SLOTS.filter { it.std == null && it.id !in setOf("VOLM", "MUTE", "VOLP") }

    /** Profil réellement actif sur la manette : c'est lui qui répond aux appuis. */
    private fun detectProfile() = scufActive ?: scufProfile

    private fun detected(): MutableMap<String, String> =
        (getSharedPreferences("etat", MODE_PRIVATE).getString("touches_${detectProfile()}", "") ?: "")
            .split(";").mapNotNull { e -> e.split("=", limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }
            .toMap().toMutableMap()

    private fun saveDetected(id: String, action: String) {
        val all = detected()
        all[id] = action
        getSharedPreferences("etat", MODE_PRIVATE).edit()
            .putString("touches_${detectProfile()}", all.entries.joinToString(";") { "${it.key}=${it.value}" }).apply()
    }

    private fun detectionCard(): View {
        val results = detected()
        val waiting = detector?.current
        val lines = detectSlots.joinToString("\n") { "• ${it.label} : ${results[it.id] ?: "—"}" }
        val views = mutableListOf<View>(
            title("🔎 Détection automatique — profil ${detectProfile() + 1}"),
            body("Appuie sur chaque bouton demandé : l'appli note l'action qu'il envoie. Rien n'est écrit dans la manette.")
        )
        if (waiting != null) {
            views.add(label("👉 Appuie sur : " + detectSlots.first { it.id == waiting }.label))
            views.add(button("Aucune réaction : passer") {
                detector?.let { d -> d.current?.let { saveDetected(it, "aucune touche reçue") }; d.skip() }
                rebuildKeepScroll()
            })
            views.add(button("Arrêter") { detector = null; rebuildKeepScroll() })
        } else {
            views.add(button("Détecter les touches assignées") {
                if (controllers().isEmpty()) { toast("Aucune manette détectée par le téléphone"); return@button }
                getSharedPreferences("etat", MODE_PRIVATE).edit().remove("touches_${detectProfile()}").apply()
                detector = PaddleDetector(detectSlots.map { it.id })
                rebuildKeepScroll()
            })
        }
        views.add(body(lines))
        return card(*views.toTypedArray())
    }

    private fun onDetected(action: String) {
        val id = detector?.accept() ?: return
        saveDetected(id, action)
        rebuildKeepScroll()
    }

    /** Croix directionnelle et gâchettes envoyées sous forme d'axes. */
    private fun detectAxes(hx: Float, hy: Float, lt: Float, rt: Float) {
        if (detector == null) return
        val now = when {
            hx < -0.5f -> "Gauche"
            hx > 0.5f -> "Droite"
            hy < -0.5f -> "Haut"
            hy > 0.5f -> "Bas"
            lt > 0.5f -> "L2"
            rt > 0.5f -> "R2"
            else -> null
        }
        val resting = maxOf(kotlin.math.abs(hx), kotlin.math.abs(hy), lt, rt) < 0.2f
        if (now != null && axisTarget == null) { axisTarget = now; onDetected(now) }
        else if (resting) { axisTarget = null; if (pressed.isEmpty()) detector?.released() }
    }

    private fun releaseAll() {
        pressed.clear()
        axisTarget = null
        detector?.released()
        lamps.values.forEach { it.on = false }
    }

    // ----- Fréquence d'affichage (60 / 120 Hz) -----

    @Suppress("DEPRECATION")
    private fun currentDisplay(): android.view.Display? =
        if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay

    private fun maxHz(): Int {
        val d = currentDisplay() ?: return 60
        val cur = d.mode
        return d.supportedModes.filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
            .maxOfOrNull { it.refreshRate }?.let { Math.round(it) } ?: 60
    }

    /** 0 = automatique (système), 1 = 60 Hz, 2 = maximum de l'écran (120 Hz sur le Redmi). Par défaut : maximum. */
    private fun applyRefresh() {
        val choice = getSharedPreferences("etat", MODE_PRIVATE).getInt("hz", 2)
        val d = currentDisplay() ?: return
        val cur = d.mode
        val same = d.supportedModes.filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
        val target = when (choice) {
            1 -> same.minByOrNull { Math.abs(it.refreshRate - 60f) }
            2 -> same.maxByOrNull { it.refreshRate }
            else -> null
        }
        val lp = window.attributes
        lp.preferredDisplayModeId = target?.modeId ?: 0
        lp.preferredRefreshRate = target?.refreshRate ?: 0f
        window.attributes = lp
    }

    private val ORIENTATIONS = listOf("Automatique", "Portrait", "Paysage")

    private fun applyOrientation() {
        requestedOrientation = when (getSharedPreferences("etat", MODE_PRIVATE).getInt("orientation_v2", 2)) {
            1 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            2 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        try { applyRefresh() } catch (_: Throwable) { }
        refreshHeader()
        // attendre la nouvelle mise en page pour mesurer la hauteur disponible
        main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 250)
    }

    private val BOUTONS_STANDARD = listOf("Croix", "Rond", "Carré", "Triangle", "Haut", "Bas", "Gauche", "Droite",
        "L1", "R1", "L2", "R2", "L3", "R3", "Options", "Create")
    /** Dernière table d'assignation reçue, telle quelle (diagnostic). */
    private var tableBrute = ""
    /** Profil et boutons à contrôler à la prochaine relecture après une remise en état. */
    private var attenteStandard: Pair<Int, List<Int>>? = null

    private fun boutonsStandardCard(): View {
        val pr = scufProfile
        val codes = BOUTONS_STANDARD.mapNotNull { stdCode(it) }
        val lue = if (remapProfile == pr) lastRemap.toMap() else null
        val etat = when {
            lue == null -> "Table du profil pas encore lue : touche le bandeau en haut ou le bouton « Relire »."
            else -> "Lu dans la manette : ${codes.count { lue[it] == it }} boutons standard sur ${codes.size}, " +
                "${codes.count { !lue.containsKey(it) }} absents de la table."
        }
        return card(
            title("Réparer les boutons — profil ${pr + 1}"),
            body(etat),
            twoButtons("Relire", { relire() }, "Remettre les boutons standard", {
                if (!scuf.ready) toast("Connecte d'abord la manette")
                else AlertDialog.Builder(this).setTitle("Boutons standard sur le profil ${pr + 1} ?")
                    .setMessage("Croix, Rond, Carré, Triangle, directions, L1, R1, L2, R2, L3, R3, Options et Create " +
                        "reprendront chacun leur action normale. Les inversions et changements faits sur ces boutons " +
                        "dans ce profil seront perdus. Les palettes et touches supplémentaires ne sont pas modifiées.")
                    .setPositiveButton("Remettre") { _, _ ->
                        attenteStandard = pr to codes
                        codes.forEach { scuf.send(ScufProtocol.writeRemap(pr, it, it)) }
                        scuf.send(ScufProtocol.readRemap(pr))
                    }.setNegativeButton("Annuler", null).show()
            }),
            body(if (tableBrute.isEmpty()) "Aucune table reçue." else "Table reçue (pour diagnostic) :\n$tableBrute")
        )
    }

    // ----- Touche de clavier (+ modificateurs) sur un bouton ou une palette -----
    private var comboIn: Int? = null
    private var comboKey: Int? = null
    private val comboMods = mutableSetOf<Int>()

    private val MODIFS = listOf("Ctrl" to 0xE0, "Shift" to 0xE1, "Alt" to 0xE2, "Win" to 0xE3)
    private val TOUCHES_CLAVIER: List<Pair<String, Int>> =
        ('A'..'Z').mapIndexed { i, c -> c.toString() to 0x04 + i } +
        ('1'..'9').mapIndexed { i, c -> c.toString() to 0x1E + i } + listOf("0" to 0x27) +
        (1..12).map { "F$it" to 0x3A + it - 1 } +
        listOf("Entrée" to 0x28, "Échap" to 0x29, "Retour arrière" to 0x2A, "Tab" to 0x2B, "Espace" to 0x2C,
            "Flèche droite" to 0x4F, "Flèche gauche" to 0x50, "Flèche bas" to 0x51, "Flèche haut" to 0x52)

    private fun clavierTexte(l: List<Int>): String {
        val mods = l.drop(1).filter { it != 0 }.map { m -> MODIFS.firstOrNull { it.second == m }?.first ?: hex2(m) }
        val touche = TOUCHES_CLAVIER.firstOrNull { it.second == l[0] }?.first ?: hex2(l[0])
        return "Clavier : " + (mods + touche).joinToString(" + ")
    }

    /** Combinaisons « une touche » envoyées comme touche de clavier (Maj + lettre) : seul format que la manette accepte pour ça. */
    private val FUSION_CLAVIER = mapOf("R1 + Rond" to 0x12, "R1 + Triangle" to 0x17)   // O et T (codes USB HID)

    private val COMBOS_FUSION = listOf("R1 + Rond" to ("R1" to "Rond"), "R1 + Triangle" to ("R1" to "Triangle"))

    private fun actionTexte(code: Int, sortie: Int?): String {
        val nomFusion = getSharedPreferences("etat", MODE_PRIVATE).getString("comboOut_${scufProfile}_$code", null)
        return ScufProtocol.clavier[code]?.let { if (nomFusion != null) "$nomFusion (combinaison)" else clavierTexte(it) }
            ?: sortie?.let { outName(it) } ?: "désactivée"
    }

    private fun comboEntrees(): List<Pair<String, Int>> {
        val pal = physMap().entries.sortedBy { it.key }.map { "Palette ${it.key}" to it.value }
        val std = BOUTONS_STANDARD.mapNotNull { n -> stdCode(n)?.let { n to it } }
        val connus = (pal + std).map { it.second }.toSet()
        val extras = (if (remapProfile == scufProfile) lastRemap else emptyList()).map { it.first }
            .filter { it !in connus }.map { "Palette / touche supplémentaire ${hex2(it)}" to it }
        return pal + extras + std
    }

    private fun comboNom(code: Int?) = code?.let { c -> comboEntrees().firstOrNull { it.second == c }?.first ?: outName(c) } ?: "à choisir"

    private fun comboChoix(titre: String, liste: List<Pair<String, Int>>, set: (Int) -> Unit) {
        AlertDialog.Builder(this).setTitle(titre)
            .setItems(liste.map { it.first }.toTypedArray()) { _, i -> set(liste[i].second); rebuildKeepScroll() }
            .setNegativeButton("Annuler", null).show()
    }

    private fun comboCard(): View {
        val pr = scufProfile
        val v = mutableListOf<View>(
            title("⌨️ Touche de clavier — profil ${pr + 1}"),
            body("Comme « Clavier » dans l'appli SCUF : une touche et jusqu'à 3 modificateurs (Ctrl, Shift, Alt, Win) sur un bouton ou une palette. " +
                "Utile sur PC ou Android ; sur PS5 une touche de clavier ne fait rien. Lis d'abord la table (bouton « Relire »).")
        )
        v.add(button("Bouton ou palette : ${comboNom(comboIn)}") { comboChoix("Bouton ou palette", comboEntrees()) { comboIn = it } })
        v.add(button("Touche : ${TOUCHES_CLAVIER.firstOrNull { it.second == comboKey }?.first ?: "à choisir"}") {
            comboChoix("Touche", TOUCHES_CLAVIER) { comboKey = it }
        })
        v.add(label("Modificateurs (3 au maximum)"))
        for ((nom, code) in MODIFS) {
            v.add(switchRow(nom, code in comboMods) { on ->
                if (on) { if (comboMods.size >= 3) { toast("3 modificateurs au maximum"); rebuildKeepScroll(); return@switchRow }; comboMods.add(code) }
                else comboMods.remove(code)
            })
        }
        v.add(button("Appliquer") { comboAppliquer() })
        v.add(label("Deux boutons de manette (PS5)"))
        v.add(body("Expérimental : la manette peut l'enregistrer sans l'exécuter sur la console. Choisis le bouton ou la palette ci-dessus, " +
            "puis deux boutons de manette (ou un raccourci), et touche « Valider ». « Retirer » remet l'assignation d'avant."))
        v.add(button("Premier bouton de manette : ${comboNom(comboA)}") { comboChoix("Premier bouton", BOUTONS_STANDARD.mapNotNull { n -> stdCode(n)?.let { n to it } }) { comboA = it } })
        v.add(button("Deuxième bouton de manette : ${comboNom(comboB)}") { comboChoix("Deuxième bouton", BOUTONS_STANDARD.mapNotNull { n -> stdCode(n)?.let { n to it } }) { comboB = it } })
        v.add(label("Raccourcis"))
        v.add(twoButtons("R1 + Rond", { comboA = stdCode("R1"); comboB = stdCode("Rond"); rebuildKeepScroll() },
            "R1 + Triangle", { comboA = stdCode("R1"); comboB = stdCode("Triangle"); rebuildKeepScroll() }))
        v.add(button("Valider") { comboManette(1) })
        v.add(button("Retirer la touche de clavier de ce bouton") { comboRetirer() })
        return card(*v.toTypedArray())
    }

    /** Choix de deux boutons de manette, puis envoi d'une seule entrée « deux touches » pour la touche [code]. */
    private fun deuxTouches(code: Int, sortieAvant: Int?) {
        val noms = BOUTONS_STANDARD.mapNotNull { n -> stdCode(n)?.let { n to it } }
        val coches = BooleanArray(noms.size)
        val dlg = AlertDialog.Builder(this).setTitle("Choisis deux touches")
            .setMultiChoiceItems(noms.map { it.first }.toTypedArray(), coches) { d, i, on ->
                coches[i] = on
                if (coches.count { it } > 2) { coches[i] = false; (d as AlertDialog).listView.setItemChecked(i, false) }
                (d as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = coches.count { c -> c } == 2
            }
            .setPositiveButton("Assigner") { _, _ ->
                val choisis = noms.filterIndexed { k, _ -> coches[k] }
                if (choisis.size != 2) return@setPositiveButton
                val pr = scufProfile
                if (!scuf.ready) { toast("Connecte d'abord la manette"); return@setPositiveButton }
                val prefs = getSharedPreferences("etat", MODE_PRIVATE)
                val cle = "palOrig_${pr}_$code"
                if (!prefs.contains(cle) && sortieAvant != null) prefs.edit().putInt(cle, sortieAvant).apply()
                prefs.edit().putString("comboOut_${pr}_$code", choisis[0].first + " + " + choisis[1].first).apply()
                scuf.send(ScufProtocol.writeRemapBrut(pr, code, 2, choisis[0].second, choisis[1].second, 0, 0))
                scuf.send(ScufProtocol.readRemap(pr))
                verifierEcriture(code, null, clavier = true)
            }
            .setNegativeButton("Annuler", null).show()
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
    }

    private var comboA: Int? = null
    private var comboB: Int? = null

    private fun comboManette(essai: Int) {
        val pr = scufProfile
        val i = comboIn; val x = comboA; val y = comboB
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
        if (i == null || x == null || y == null) { toast("Choisis le bouton et les deux boutons de manette"); return }
        if (remapProfile != pr || lastRemap.isEmpty()) { toast("Lis d'abord la table : bouton « Relire »"); return }
        val avant = lastRemap.firstOrNull { it.first == i }
        val cle = "palOrig_${pr}_$i"
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        if (avant?.second != null && !prefs.contains(cle)) prefs.edit().putInt(cle, avant.second!!).apply()
        scuf.send(when (essai) {
            1 -> ScufProtocol.writeRemapBrut(pr, i, 2, x, y, 0, 0)
            2 -> ScufProtocol.writeRemapBrut(pr, i, 3, x, y, 0, 0)
            else -> ScufProtocol.writeRemapBrut(pr, i, 1, x, y)
        })
        scuf.send(ScufProtocol.readRemap(pr))
        toast("Combinaison envoyée")
        main.postDelayed({ rebuildKeepScroll() }, 1500)
    }

    /** Réglage en un geste pour FC 24 : R1 sur la palette gauche haute, Triangle sur la palette droite haute (SAX inchangées). */
    private fun fc24Card(): View = card(
        title("Réglage FC 24 (palettes)"),
        body("Met R1 sur la palette arrière gauche haute et Triangle sur la palette arrière droite haute. Tir placé : palette R1 + SAX droit (Rond). Passe de précision : palette R1 + palette Triangle. Les SAX (Croix, Rond) ne sont pas modifiées."),
        button("Appliquer le réglage FC 24") { appliquerFc24() }
    )

    // ----- Mémo de mes zones mortes (sticks et gâchettes) -----
    private val BLOCS_ZONES = listOf(0x11 to 0, 0x11 to 1, 0x15 to 0, 0x15 to 1)

    private fun cleZone(pr: Int, code: Int, side: Int) = "zoneMemo_${pr}_${code}_$side"

    /** Mémorise les 4 octets de zones d'un bloc : ils sont remis automatiquement à chaque connexion. */
    private fun memoBloc(code: Int, side: Int) {
        val o = (0..3).map { advByte(code, side, it) }
        if (o.all { it != null }) getSharedPreferences("etat", MODE_PRIVATE).edit()
            .putString(cleZone(scufProfile, code, side), o.joinToString(",")).apply()
    }

    private fun memoDe(pr: Int, code: Int, side: Int): List<Int>? =
        getSharedPreferences("etat", MODE_PRIVATE).getString(cleZone(pr, code, side), null)
            ?.split(",")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 4 }

    private val dernierAppliZone = mutableMapOf<String, Long>()

    /** Après une lecture : si la manette a perdu les zones mémorisées, on les lui renvoie (au plus une fois par 15 s et par bloc). */
    private fun reappliquerZones(code: Int, side: Int) {
        if (code != 0x11 && code != 0x15) return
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

    // ----- Zones ajoutées aux préréglages : « +N % » ajouté aux zones calculées par les préréglages -----
    private fun zonePlus(pr: Int, kind: String, zone: Int) =
        getSharedPreferences("etat", MODE_PRIVATE).getInt("zonePlus_${pr}_${kind}_$zone", 0)

    /** Vrai si un préréglage actif écrit les zones de ce bloc (mêmes conditions que dans applyLayers). */
    private fun zonesDePreset(code: Int, side: Int): Boolean {
        val pr = scufProfile
        val boost = boostActive(pr) && "${if (code == 0x11) 99 else 101}:$side" in boostSel(pr)
        return if (code == 0x11)
            jeuActif(pr) != null || hauteurActive(pr, side) != null || boost || assistantActif(pr, side) != null || zonePlusActive(pr, "stick")
        else
            jeuActif(pr) != null || boost || gachetteLongue(pr, side) || courseFin(pr, side) == 2 || zonePlusActive(pr, "trig")
    }

    private fun zonePlusActive(pr: Int, kind: String) = zonePlus(pr, kind, 0) > 0 || zonePlus(pr, kind, 1) > 0

    /** Ajoute les « + % » aux zones (16 bits) d'un bloc de zones sticks (0x11) ou gâchettes (0x15). */
    private fun plusZones(pr: Int, code: Int, data: ByteArray): ByteArray {
        val kind = if (code == 0x11) "stick" else if (code == 0x15) "trig" else return data
        if (data.size < 4 || !zonePlusActive(pr, kind)) return data
        val d = data.copyOf()
        for ((hi, zone) in listOf(0 to 0, 2 to 1)) {
            val v = minOf(65535, (d[hi].toInt() and 0xFF) * 256 + (d[hi + 1].toInt() and 0xFF) + zonePlus(pr, kind, zone))
            d[hi] = (v shr 8).toByte(); d[hi + 1] = (v and 0xFF).toByte()
        }
        return d
    }

    private fun saisirPlus(kind: String, zone: Int, nom: String) {
        val pr = scufProfile
        val et = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(zonePlus(pr, kind, zone).toString()); selectAll()
        }
        AlertDialog.Builder(this).setTitle("$nom : ajouter combien de % ?")
            .setMessage("Ce nombre est ajouté à la zone calculée par les préréglages actifs (0 = rien ajouté, maximum 65535).")
            .setView(et)
            .setPositiveButton("Appliquer") { _, _ ->
                val x = et.text.toString().toIntOrNull()
                if (x == null || x !in 0..65535) { toast("Entre un nombre de 0 à 65535"); return@setPositiveButton }
                if (!layersReady()) return@setPositiveButton
                getSharedPreferences("etat", MODE_PRIVATE).edit().putInt("zonePlus_${pr}_${kind}_$zone", x).apply()
                applyLayers()
            }.setNegativeButton("Annuler", null).show()
    }

    private fun zonesPlusCard(kinds: List<String> = listOf("stick", "trig")): View {
        val pr = scufProfile
        fun b(kind: String, zone: Int, nom: String) =
            button("$nom : +${zonePlus(pr, kind, zone)} %") { saisirPlus(kind, zone, nom) }
        return card(
            title("➕ Ajouter aux zones des préréglages — profil ${pr + 1}"),
            body("Ajoute un nombre de % à la zone intérieure ou extérieure, par-dessus le préréglage choisi. 0 retire l'ajout."),
            *(kinds.flatMap { k ->
                val n = if (k == "stick") "Stick" else "Gâchette"
                listOf(b(k, 0, "$n, zone intérieure"), b(k, 1, "$n, zone extérieure"))
            }).toTypedArray()
        )
    }

    private fun mesZonesCard(): View {
        val pr = scufProfile
        val resume = BLOCS_ZONES.mapNotNull { (code, side) ->
            memoDe(pr, code, side)?.let { m ->
                (if (code == 0x11) "Stick " else "Gâchette ") + (if (side == 0) "G" else "D") + " : ${m[0] * 256 + m[1]} % / ${m[2] * 256 + m[3]} %"
            }
        }.joinToString("  ·  ").ifEmpty { "rien de mémorisé" }
        return card(
            title("Mes zones mortes (profil ${pr + 1})"),
            body("Tes zones sont mémorisées automatiquement à chaque changement, et remises toutes seules si la manette les perd (reconnexion, extinction). Mémorisé : $resume"),
            button("Mémoriser mes zones actuelles") { memoriserZones() },
            button("Remettre mes zones") { remettreMesZones() }
        )
    }

    private fun memoriserZones() {
        if (BLOCS_ZONES.any { (c, sd) -> (0..3).any { advByte(c, sd, it) == null } }) { toast("Lis d'abord les réglages : touche « Relire »"); return }
        for ((c, sd) in BLOCS_ZONES) memoBloc(c, sd)
        toast("Zones mémorisées")
        rebuildKeepScroll()
    }

    private fun remettreMesZones() {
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

    private fun appliquerFc24() = appliquerPalettes(listOf("P1" to "R1", "P3" to "Triangle"), "FC 24")

    /** Réglage 2K26 : actions rapides sur les 4 palettes arrière. */
    private fun k26Card(): View = card(
        title("Réglage 2K26 (actions rapides)"),
        body("Met les actions rapides sur les palettes arrière : haute gauche = Carré (tir), basse gauche = Triangle (passe lobée / alley-oop), haute droite = Croix (passe), basse droite = Rond (passe rapide / vol). Tu gardes les pouces sur les sticks."),
        button("Appliquer le réglage 2K26") { appliquerPalettes(listOf("P1" to "Carré", "P2" to "Triangle", "P3" to "Croix", "P4" to "Rond"), "2K26") }
    )

    /** Réglage Dragon Age: The Veilguard : actions de combat sur les palettes. */
    private fun dragonCard(): View = card(
        title("Réglage Dragon Age Veilguard"),
        body("Met les actions de combat sur les palettes arrière pour garder le stick droit (caméra) libre : haute gauche = Croix (esquive / saut), basse gauche = Rond (parade), haute droite = Carré (attaque légère), basse droite = Triangle (attaque lourde)."),
        button("Appliquer le réglage Veilguard") { appliquerPalettes(listOf("P1" to "Croix", "P2" to "Rond", "P3" to "Carré", "P4" to "Triangle"), "Veilguard") }
    )

    private fun appliquerPalettes(plan: List<Pair<String, String>>, nom: String) {
        val pr = scufProfile
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
        if (remapProfile != pr || lastRemap.isEmpty()) { toast("Lis d'abord la table : bouton « Relire »"); return }
        val paires = plan.map { (slot, out) -> Triple(slot, slotInput(ScufLayout.ALL_SLOTS.first { it.id == slot }), stdCode(out)) }
        val manque = paires.flatMap { (slot, i, o) ->
            listOfNotNull(if (i == null) "palette $slot" else null, if (o == null) "action ${plan.first { it.first == slot }.second}" else null)
        }.distinct()
        if (manque.isNotEmpty()) {
            AlertDialog.Builder(this).setTitle("Réglage impossible pour l'instant")
                .setMessage("L'appli ne connaît pas encore : ${manque.joinToString(", ")}.\n\nOuvre l'onglet Arrière, assigne une fois chaque palette (l'appli la reconnaît quand tu la presses) et nomme les actions, puis relance ce réglage.")
                .setPositiveButton("OK", null).show()
            return
        }
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        for ((_, input, sortie) in paires) {
            val avant = lastRemap.firstOrNull { it.first == input!! }?.second
            val cle = "palOrig_${pr}_$input"
            if (avant != null && !prefs.contains(cle)) prefs.edit().putInt(cle, avant).apply()
            prefs.edit().remove("comboOut_${pr}_$input").apply()
            scuf.send(ScufProtocol.writeRemap(pr, input!!, sortie!!))
        }
        scuf.send(ScufProtocol.readRemap(pr))
        verifierEcriture(paires.last().second!!, paires.last().third!!)
        toast("Réglage $nom envoyé")
    }

    private var verifEnCours: Triple<Int, Int?, Boolean>? = null

    /** Attend la vraie réponse de la manette à la relecture (pas un délai fixe), puis dit si le réglage est gardé. */
    private fun verifierEcriture(input: Int, sortie: Int?, clavier: Boolean = false) {
        verifEnCours = Triple(input, sortie, clavier)
        main.postDelayed({
            if (verifEnCours != null) {   // aucune réponse reçue
                verifEnCours = null
                toast("⚠ Pas de réponse de la manette à la relecture : touche « Relire »")
            }
        }, 5000)
    }

    private fun resultatVerification() {
        val (input, sortie, clavier) = verifEnCours ?: return
        verifEnCours = null
        val lu = lastRemap.firstOrNull { it.first == input }
        val ok = if (clavier) ScufProtocol.clavier.containsKey(input) else lu != null && lu.second == sortie && !ScufProtocol.clavier.containsKey(input)
        if (ok) toast("✔ Écrit dans la manette et relu")
        else AlertDialog.Builder(this).setTitle("⚠ La manette n'a pas gardé ce réglage")
            .setMessage("Relu : " + (if (lu == null) "entrée absente de la table" else actionTexte(input, lu.second)) +
                "\n\nTable brute :\n$tableBrute\n\nEnvoie-moi une capture de ce message.")
            .setPositiveButton("OK", null).show()
        rebuildKeepScroll()
    }

    // ----- Exploration prudente des codes d'action inconnus -----
    private var explIn: Int? = null
    private var explCode = 0x11

    private fun explorationCard(): View {
        val pr = scufProfile
        val actuel = explIn?.let { i -> lastRemap.firstOrNull { it.first == i }?.second }
        return card(
            title("🔬 Explorer les codes d'action — profil ${pr + 1}"),
            body("Expérimental. Écris un code d'action inconnu sur une palette, puis appuie dessus sur la console pour voir ce qu'il fait. " +
                "Les codes 0x01 à 0x10 sont les boutons connus ; les autres sont à découvrir. L'assignation d'avant est mémorisée : « Remettre » la rétablit. " +
                "Essaie sur une palette dont tu peux te passer."),
            button("Palette ou bouton : ${comboNom(explIn)}") { comboChoix("Palette ou bouton", comboEntrees()) { explIn = it } },
            label("Code à essayer : ${hex2(explCode)}" + (if (explIn != null) "   (actuel : ${actuel?.let { hex2(it) } ?: "désactivé"})" else "")),
            twoButtons("− 1", { explCode = (explCode - 1) and 0xFF; rebuildKeepScroll() }, "+ 1", { explCode = (explCode + 1) and 0xFF; rebuildKeepScroll() }),
            twoButtons("− 16", { explCode = (explCode - 16) and 0xFF; rebuildKeepScroll() }, "+ 16", { explCode = (explCode + 16) and 0xFF; rebuildKeepScroll() }),
            button("Écrire ce code") { explorerEcrire() },
            button("Remettre l'assignation d'avant") { explorerRemettre() })
    }

    private fun explorerEcrire() {
        val pr = scufProfile
        val i = explIn
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
        if (i == null) { toast("Choisis d'abord la palette"); return }
        if (remapProfile != pr || lastRemap.isEmpty()) { toast("Lis d'abord la table : bouton « Relire »"); return }
        val cle = "palOrig_${pr}_$i"
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val avant = lastRemap.firstOrNull { it.first == i }?.second
        if (avant != null && !prefs.contains(cle)) prefs.edit().putInt(cle, avant).apply()
        scuf.send(ScufProtocol.writeRemap(pr, i, explCode))
        scuf.send(ScufProtocol.readRemap(pr))
        verifierEcriture(i, explCode)
    }

    private fun explorerRemettre() {
        val pr = scufProfile
        val i = explIn
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
        if (i == null) { toast("Choisis d'abord la palette"); return }
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val cle = "palOrig_${pr}_$i"
        val o = prefs.getInt(cle, -1)
        if (o < 0) { toast("Rien de mémorisé pour cette palette"); return }
        scuf.send(ScufProtocol.writeRemap(pr, i, o))
        prefs.edit().remove(cle).apply()
        scuf.send(ScufProtocol.readRemap(pr))
        verifierEcriture(i, o)
    }

    private fun comboAppliquer() {
        val pr = scufProfile
        val i = comboIn; val k = comboKey
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
        if (i == null || k == null) { toast("Choisis le bouton et la touche"); return }
        if (remapProfile != pr || lastRemap.isEmpty()) { toast("Lis d'abord la table : bouton « Relire »"); return }
        val avant = lastRemap.firstOrNull { it.first == i }
        val cle = "palOrig_${pr}_$i"
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        if (avant?.second != null && !prefs.contains(cle)) prefs.edit().putInt(cle, avant.second!!).apply()
        scuf.send(ScufProtocol.writeRemapClavier(pr, i, k, *comboMods.sorted().toIntArray()))
        scuf.send(ScufProtocol.readRemap(pr))
        verifierEcriture(i, null, clavier = true)
    }

    private fun comboRetirer() {
        val pr = scufProfile
        val i = comboIn
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
        if (i == null) { toast("Choisis d'abord le bouton"); return }
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val cle = "palOrig_${pr}_$i"
        val o = prefs.getInt(cle, -1)
        scuf.send(if (o >= 0) ScufProtocol.writeRemap(pr, i, o) else ScufProtocol.writeRemapOff(pr, i))
        prefs.edit().remove(cle).apply()
        scuf.send(ScufProtocol.readRemap(pr))
        toast(if (o >= 0) "Assignation d'avant remise" else "Touche retirée (bouton désactivé)")
        main.postDelayed({ rebuildKeepScroll() }, 1500)
    }

    // ----- Palettes (touches supplémentaires) assignées aux directions pour le SOCD -----
    private fun palettesCard(): View {
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val std = BOUTONS_STANDARD.mapNotNull { stdCode(it) }.toSet()
        val lue = if (remapProfile == pr) lastRemap else emptyList()
        val extras = lue.filter { it.first !in std }
        val dirs = listOf("Haut", "Bas", "Gauche", "Droite").mapNotNull { n -> stdCode(n)?.let { n to it } }
        val v = mutableListOf<View>(
            title("🕹️ Palettes en directions (SOCD) — profil ${pr + 1}"),
            body("Assigne une palette ou touche supplémentaire à Haut, Bas, Gauche ou Droite : le mode SOCD choisi plus bas gère alors " +
                "deux directions opposées pressées ensemble, y compris depuis les palettes. L'ancienne assignation est mémorisée pour pouvoir la remettre.")
        )
        if (extras.isEmpty()) v.add(body("Aucune touche supplémentaire lue : connecte la manette puis « Relire »."))
        for ((code, sortie) in extras) {
            val nom = inNames[code] ?: "Touche supplémentaire ${hex2(code)}"
            val actuel = actionTexte(code, sortie)
            v.add(label("$nom → $actuel"))
            v.add(chipRow(dirs.map { it.first }, dirs.indexOfFirst { it.second == sortie }, ACCENT) { i ->
                if (!scuf.ready) { toast("Connecte d'abord la manette"); return@chipRow }
                val cle = "palOrig_${pr}_$code"
                if (!prefs.contains(cle)) prefs.edit().putInt(cle, sortie ?: -1).apply()
                scuf.send(ScufProtocol.writeRemap(pr, code, dirs[i].second))
                scuf.send(ScufProtocol.readRemap(pr))
                verifierEcriture(code, dirs[i].second)
            })
            if (prefs.getInt("palOrig_${pr}_$code", -1) >= 0) v.add(button("Remettre l'ancienne assignation") {
                val o = prefs.getInt("palOrig_${pr}_$code", -1)
                scuf.send(ScufProtocol.writeRemap(pr, code, o))
                scuf.send(ScufProtocol.readRemap(pr))
                prefs.edit().remove("palOrig_${pr}_$code").apply()
                main.postDelayed({ rebuildKeepScroll() }, 1500)
            })
        }
        v.add(button("Relire") { relire() })
        return card(*v.toTypedArray())
    }

    // ----- Remapper les directions de la croix (touches SOCD) -----
    private fun croixCard(): View {
        val pr = scufProfile
        val lue = (if (remapProfile == pr) lastRemap else emptyList()).toMap()
        val noms = listOf("Haut", "Bas", "Gauche", "Droite")
        val sorties = BOUTONS_STANDARD.mapNotNull { n -> stdCode(n)?.let { n to it } }
        val v = mutableListOf<View>(
            title("✚ Remapper la croix (SOCD) — profil ${pr + 1}"),
            body("Change l'action de chaque direction : par exemple Haut qui envoie Bas, ou Gauche qui envoie un bouton. " +
                "Le SOCD s'applique ensuite aux directions obtenues.")
        )
        for (n in noms) {
            val code = stdCode(n) ?: continue
            val actuel = if (code in lue) lue[code]?.let { outName(it) } ?: "désactivée" else "pas encore lue"
            v.add(button("$n → $actuel") {
                if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
                AlertDialog.Builder(this).setTitle("$n envoie…")
                    .setItems(sorties.map { it.first }.toTypedArray()) { _, i ->
                        scuf.send(ScufProtocol.writeRemap(pr, code, sorties[i].second))
                        scuf.send(ScufProtocol.readRemap(pr))
                        verifierEcriture(code, sorties[i].second)
                    }.setNegativeButton("Annuler", null).show()
            })
        }
        v.add(twoButtons("Relire", { relire() }, "Remettre la croix", {
            if (!scuf.ready) toast("Connecte d'abord la manette")
            else {
                noms.forEach { n -> stdCode(n)?.let { scuf.send(ScufProtocol.writeRemap(pr, it, it)) } }
                scuf.send(ScufProtocol.readRemap(pr))
                main.postDelayed({ rebuildKeepScroll() }, 1500)
            }
        }))
        return card(*v.toTypedArray())
    }

    /** Remet d'un coup l'assignation d'origine : boutons standard, croix et palettes modifiées par l'appli. */
    private fun toutRemettreCard(): View {
        val pr = scufProfile
        return card(
            title("↩️ Remettre l'assignation des touches — profil ${pr + 1}"),
            body("Boutons standard et croix reprennent leur action normale ; les palettes modifiées ici retrouvent l'assignation mémorisée avant ton changement."),
            button("Tout remettre") {
                if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
                AlertDialog.Builder(this).setTitle("Remettre les touches du profil ${pr + 1} ?")
                    .setMessage("Les changements faits sur les boutons standard, la croix et les palettes de ce profil seront annulés.")
                    .setPositiveButton("Remettre") { _, _ ->
                        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
                        val codes = BOUTONS_STANDARD.mapNotNull { stdCode(it) }
                        attenteStandard = pr to codes
                        codes.forEach { scuf.send(ScufProtocol.writeRemap(pr, it, it)) }
                        val ed = prefs.edit()
                        for (k in prefs.all.keys.filter { it.startsWith("palOrig_${pr}_") }) {
                            val code = k.removePrefix("palOrig_${pr}_").toIntOrNull() ?: continue
                            val o = prefs.getInt(k, -1)
                            if (o >= 0) scuf.send(ScufProtocol.writeRemap(pr, code, o))
                            ed.remove(k)
                        }
                        ed.apply()
                        scuf.send(ScufProtocol.readRemap(pr))
                        main.postDelayed({ rebuildKeepScroll() }, 1800)
                    }.setNegativeButton("Annuler", null).show()
            })
    }

    private fun controlerStandard(profil: Int, table: List<Pair<Int, Int?>>) {
        val (p, codes) = attenteStandard ?: return
        if (p != profil) return
        attenteStandard = null
        val lue = table.toMap()
        val bons = codes.count { lue[it] == it }
        AlertDialog.Builder(this).setTitle(if (bons == codes.size) "Boutons remis ✔" else "⚠ Réparation incomplète")
            .setMessage("$bons boutons sur ${codes.size} relus avec leur action normale (profil ${p + 1})." +
                if (bons == codes.size) "\nTeste-les sur la console."
                else "\nEnvoie une capture de la carte « Réparer les boutons » (Paramètres).")
            .setPositiveButton("OK", null).show()
    }

    // ----- Diagnostic USB (OTG) : voir si la manette expose une interface de réglage par câble -----
    private fun usbCard(): View = card(
        title("🔌 USB (OTG) — diagnostic"),
        body("Branche la manette au téléphone avec un câble USB-C / OTG, puis touche le bouton. L'appli liste ce que la manette expose par USB " +
            "(identifiants, interfaces, canaux). Ça ne change rien dans la manette : c'est seulement pour savoir si un réglage par câble est possible."),
        button("Lister les appareils USB") { usbLister() })

    private fun usbLister() {
        val um = getSystemService(Context.USB_SERVICE) as android.hardware.usb.UsbManager
        val appareils = um.deviceList.values.toList()
        if (appareils.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Aucun appareil USB")
                .setMessage("Rien n'est détecté. Vérifie le câble (il doit permettre les données, pas seulement la charge), l'adaptateur OTG, et que la manette est allumée.")
                .setPositiveButton("OK", null).show()
            return
        }
        val sb = StringBuilder()
        for (dv in appareils) {
            sb.append("${dv.deviceName}\nVID ${"%04x".format(dv.vendorId)}  PID ${"%04x".format(dv.productId)}  classe ${dv.deviceClass}\n")
            sb.append("Fabricant : ${try { dv.manufacturerName } catch (_: Exception) { null } ?: "?"}  Produit : ${try { dv.productName } catch (_: Exception) { null } ?: "?"}\n")
            for (k in 0 until dv.interfaceCount) {
                val itf = dv.getInterface(k)
                sb.append("  Interface ${itf.id} : classe ${itf.interfaceClass}, sous-classe ${itf.interfaceSubclass}, protocole ${itf.interfaceProtocol}\n")
                for (e in 0 until itf.endpointCount) {
                    val ep = itf.getEndpoint(e)
                    val sens = if (ep.direction == android.hardware.usb.UsbConstants.USB_DIR_IN) "entrée" else "sortie"
                    sb.append("    canal ${hex2(ep.address)} : $sens, type ${ep.type}, taille ${ep.maxPacketSize}\n")
                }
            }
            sb.append("\n")
        }
        AlertDialog.Builder(this).setTitle("Appareils USB (${appareils.size})")
            .setMessage(sb.toString().trim()).setPositiveButton("OK", null).show()
    }

    private fun buildSettings() {
        content.addView(card(
            title("Orientation de l'écran"),
            body("Automatique suit la rotation du téléphone (si la rotation auto est activée)."),
            chipRow(ORIENTATIONS, getSharedPreferences("etat", MODE_PRIVATE).getInt("orientation_v2", 2), ACCENT) { i ->
                getSharedPreferences("etat", MODE_PRIVATE).edit().putInt("orientation_v2", i).apply()
                applyOrientation(); rebuildKeepScroll()
            }
        ))
        val hzMax = maxHz()
        val actuel = currentDisplay()?.refreshRate?.let { Math.round(it) }
        content.addView(card(
            title("Fluidité de l'écran"),
            body("Fréquence d'affichage de l'appli. Le maximum rend les animations et les mouvements en direct plus fluides, mais consomme un peu plus de batterie." +
                (actuel?.let { "\nFréquence actuelle : $it Hz" } ?: "")),
            chipRow(listOf("Automatique", "60 Hz", "$hzMax Hz (max)"), getSharedPreferences("etat", MODE_PRIVATE).getInt("hz", 2), ACCENT) { i ->
                getSharedPreferences("etat", MODE_PRIVATE).edit().putInt("hz", i).apply()
                applyRefresh(); main.postDelayed({ rebuildKeepScroll() }, 400)
            },
            body("Si l'appli reste à 60 Hz : Paramètres du téléphone → Écran → Fréquence d'actualisation → choisis 120 Hz (ou « Personnalisé » et active 120 Hz pour Manette Config).")
        ))
        buildPollingSection()
        content.addView(backupCard())
        content.addView(card(
            title("Connexion"),
            TextView(this).apply { text = bleState; textSize = 15f; setTextColor(if (scuf.ready) ACCENT else MUTED); bleStateText = this },
            body("Ferme l'appli SCUF officielle avant d'utiliser celle-ci : la manette n'accepte qu'une appli de réglage à la fois."),
            twoButtons("Choisir la manette", { pickDevice() }, "Déconnecter", { scuf.disconnect(); onState("Non connectée") })
        ))
        content.addView(boutonsStandardCard())
        content.addView(usbCard())
        content.addView(iaCard())
        content.addView(mesureCard())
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

    private var pollingIdx: Int? = null

    /** Relit le bloc [readCode] (profil, côté), modifie un octet et le renvoie avec la commande d'écriture (readCode + 1). */
    private fun writeAdv(readCode: Int, side: Int, reconstruire: Boolean = true, mutate: (ByteArray) -> Unit) {
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
        val key = cfgKey(readCode, scufProfile, side)
        val p = cfg[key]
        if (p == null || p.size < 4 || p[2].toInt() != 0) { toast("Réglage pas encore lu : appuie sur « Relire »"); return }
        val data = p.copyOfRange(3, p.size)
        mutate(data)
        envoiMs[key] = System.currentTimeMillis()
        val args = intArrayOf(scufProfile, side) + IntArray(data.size) { data[it].toInt() and 0xFF }
        scuf.send(ScufProtocol.read(readCode + 1, *args))
        scuf.send(ScufProtocol.read(readCode, scufProfile, side))
        cfg[key] = p.copyOfRange(0, 3) + data
        if (reconstruire) rebuildKeepScroll()
    }

    private fun rebuildKeepScroll() {
        val sv = content.parent as? ScrollView
        val y = sv?.scrollY ?: 0
        showTab(currentTab)
        sv?.post { sv.scrollTo(0, y) }
    }

    private fun advByte(readCode: Int, side: Int, idx: Int): Int? {
        val p = cfg[cfgKey(readCode, scufProfile, side)] ?: return null
        return p.getOrNull(3 + idx)?.toInt()?.and(0xFF)
    }

    private fun switchRow(label: String, on: Boolean?, onToggle: (Boolean) -> Unit): View =
        android.widget.Switch(this).apply {
            text = label; setTextColor(TEXT); textSize = 13.5f
            val etats = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
            thumbTintList = android.content.res.ColorStateList(etats, intArrayOf(ACCENT, 0xFFBDBDBD.toInt()))
            trackTintList = android.content.res.ColorStateList(etats, intArrayOf(0x88FF8A1F.toInt(), 0x55FFFFFF))
            isChecked = on == true; isEnabled = on != null
            setPadding(0, dp(3), 0, dp(3))
            setOnCheckedChangeListener { _, c -> onToggle(c) }
        }

    private fun liveSlider(name: String, min: Int, max: Int, value: Int?, suffix: String, onProgress: ((Int) -> Unit)? = null, onDone: (Int) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val lbl = label("$name : ${value ?: "?"} $suffix  (touche ici pour taper la valeur)")
        val sb = SeekBar(this).apply {
            this.max = max - min
            progress = ((value ?: min) - min).coerceIn(0, max - min)
            isEnabled = value != null
            minimumHeight = dp(64)
            setPadding(dp(18), dp(10), dp(18), dp(10))
            thumb = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(ACCENT); setSize(dp(34), dp(34))
            }
            thumbOffset = 0
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { lbl.text = "$name : ${p + min} $suffix"; onProgress?.invoke(p + min) }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) { onDone((s?.progress ?: 0) + min) }
            })
        }
        fun regler(v: Int) {
            val x = v.coerceIn(min, max)
            sb.progress = x - min
            lbl.text = "$name : $x $suffix"
            onDone(x)
        }
        fun pas(t: String, d: Int) = Button(this).apply {
            text = t; textSize = 18f; isAllCaps = false; isEnabled = value != null
            setOnClickListener { regler((sb.progress + min) + d) }
        }
        lbl.setOnClickListener {
            if (value == null) return@setOnClickListener
            val et = EditText(this).apply {
                inputType = android.text.InputType.TYPE_CLASS_NUMBER or (if (min < 0) android.text.InputType.TYPE_NUMBER_FLAG_SIGNED else 0)
                setText((sb.progress + min).toString()); selectAll()
            }
            AlertDialog.Builder(this).setTitle(name.substringBefore(" ("))
                .setMessage("Valeur de $min à $max $suffix")
                .setView(et)
                .setPositiveButton("OK") { _, _ ->
                    et.text.toString().toIntOrNull()?.let { regler(it) } ?: toast("Entre un nombre de $min à $max")
                }.setNegativeButton("Annuler", null).show()
        }
        val ligne = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        ligne.addView(pas("−", -1), LinearLayout.LayoutParams(dp(56), dp(52)))
        ligne.addView(sb, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        ligne.addView(pas("+", 1), LinearLayout.LayoutParams(dp(56), dp(52)))
        box.addView(lbl); box.addView(ligne)
        return box
    }

    // ----- Préréglages (intégrés, « Personnalisé » et préréglages enregistrés) -----

    private val presetSel = mutableMapOf<String, Int>()
    private val customPts = mutableMapOf<String, List<Pair<Int, Int>>>()
    private val customBase = mutableMapOf<String, List<Pair<Int, Int>>>()
    private val customSens = mutableMapOf<String, Int>()

    private fun savedPresets(stick: Boolean): MutableList<Pair<String, List<Pair<Int, Int>>>> {
        val raw = getSharedPreferences("scuf", MODE_PRIVATE).getString(if (stick) "presets_s" else "presets_t", "")!!
        return raw.split(";").mapNotNull { e ->
            val parts = e.split("|")
            if (parts.size != 2) return@mapNotNull null
            val values = parts[1].split(",")
            val pts = values.mapIndexedNotNull { i, v ->
                val xy = v.split(":")
                if (xy.size == 2) xy[0].toIntOrNull()?.let { x -> xy[1].toIntOrNull()?.let { y -> x to y } }
                else v.toIntOrNull()?.let { y -> i * 10 to y }
            }
            if (values.size == 11 && pts.size == 11) parts[0] to pts else null
        }.toMutableList()
    }

    private fun storePresets(stick: Boolean, list: List<Pair<String, List<Pair<Int, Int>>>>) {
        getSharedPreferences("scuf", MODE_PRIVATE).edit().putString(if (stick) "presets_s" else "presets_t",
            list.joinToString(";") { "${it.first.replace(";", " ").replace("|", " ")}|${ptsToStr(it.second)}" }).apply()
    }

    /** Demande confirmation puis efface un préréglage enregistré (la manette n'est pas modifiée). */
    private fun supprimerPreset(stick: Boolean, nom: String) {
        AlertDialog.Builder(this).setTitle("Supprimer « $nom » ?")
            .setMessage("Le préréglage est effacé du téléphone. La manette garde sa courbe actuelle.")
            .setPositiveButton("Supprimer") { _, _ ->
                val list = savedPresets(stick)
                val index = list.indexOfFirst { it.first == nom }
                if (index < 0) return@setPositiveButton
                list.removeAt(index); storePresets(stick, list)
                // La liste est commune aux deux côtés : on décale la sélection de chacun
                val perso = if (stick) Curve.values().size else TRIG_ALL.size
                for (side in 0..1) {
                    val key = (if (stick) "s" else "t") + side
                    val choisi = (presetSel[key] ?: continue) - perso - 1
                    if (choisi == index) presetSel[key] = perso
                    else if (choisi > index) presetSel[key] = perso + choisi
                }
                toast("« $nom » supprimé"); rebuildKeepScroll()
            }.setNegativeButton("Annuler", null).show()
    }

    /** Liste des préréglages enregistrés, avec un bouton de suppression pour chacun. */
    private fun mesPresetsCard(): View {
        val v = mutableListOf<View>(title("Mes préréglages"))
        for (stick in listOf(true, false)) for ((nom, _) in savedPresets(stick)) {
            v.add(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                addView(label("★ $nom — ${if (stick) "joysticks" else "gâchettes"}"),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(button("Supprimer") { supprimerPreset(stick, nom) }, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
            })
        }
        if (v.size == 1) v.add(body("Aucun préréglage enregistré. Pour en créer un : Joysticks ou Gâchettes → « Avancé » → « Enregistrer »."))
        return card(*v.toTypedArray())
    }

    private fun buildPresetEditor(stick: Boolean, side: Int) {
        val key = (if (stick) "s" else "t") + side
        val nom = if (stick) (if (side == 0) "joystick gauche" else "joystick droit") else (if (side == 0) "gâchette gauche (L2)" else "gâchette droite (R2)")
        val read = if (stick) 0x63 else 0x65
        val builtins: List<String> = if (stick) Curve.values().map { it.label } else TRIG_ALL
        val saved = savedPresets(stick)
        val customIdx = builtins.size
        val options = builtins + listOf("Personnalisé") + saved.map { "★ " + it.first }
        val actuelle = points(cfg[cfgKey(read, scufProfile, side)])?.takeIf { it.size == 11 }
        val nomActif = getSharedPreferences("etat", MODE_PRIVATE).getString("presetNom_${scufProfile}_$key", null)
        val indexActif = nomActif?.let { n -> saved.indexOfFirst { it.first == n }.takeIf { it >= 0 }?.let { customIdx + 1 + it } }
        var sel = (presetSel[key] ?: indexActif ?: customIdx).coerceIn(0, options.size - 1)

        val txt = body("")
        val suppr = button("") { if (sel > customIdx) supprimerPreset(stick, saved[sel - customIdx - 1].first) }
        fun majSuppr() {
            suppr.visibility = if (sel > customIdx) View.VISIBLE else View.GONE
            if (sel > customIdx) suppr.text = "Supprimer « ${saved[sel - customIdx - 1].first} »"
        }
        fun fmt(p: List<Pair<Int, Int>>) = "Réponse : " + listOf(25, 50, 75).joinToString("  ·  ") { x -> "à $x % de course → ${CurvePoints.at(p, x)} %" }
        var programmatic = false
        val sp = Spinner(this)
        val sliders = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        // Sensibilité de la courbe personnalisée : multiplie la courbe de base (50 à 200 %)
        val sensBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val sensLbl = label("Sensibilité : ${customSens[key] ?: 100} %")
        val sensBar = SeekBar(this).apply { max = 150; progress = (customSens[key] ?: 100) - 50 }
        sensBox.addView(sensLbl); sensBox.addView(sensBar)
        sensBox.addView(body("Au-dessus de 100 % : réponse plus forte dès les petits mouvements."))
        fun resetSens() { customSens[key] = 100; sensBar.progress = 50; sensLbl.text = "Sensibilité : 100 %" }
        val ed = EditablePointsView(this, freeX = true) { p ->
            customPts[key] = p; txt.text = fmt(p)
            customBase[key] = p; resetSens()
            if (sel != customIdx) { sel = customIdx; presetSel[key] = customIdx; programmatic = true; sp.setSelection(customIdx); sliders.visibility = View.GONE }
            majSuppr()
        }

        fun generate(i: Int): List<Pair<Int, Int>> = if (stick) { stickType[side] = i; stickPoints(side) } else { trigMode[side] = i; triggerPoints(side) }

        fun applyPreset(i: Int) {
            val pts = when {
                i < customIdx -> generate(i)
                i == customIdx -> customPts[key] ?: actuelle ?: (0..10).map { it * 10 to it * 10 }
                else -> saved[i - customIdx - 1].second
            }
            ed.setPoints(pts); txt.text = fmt(ed.points())
            if (stick) saveStickPreset(side, if (i < customIdx) stickBase(side) else pts)
            else saveTrigPreset(side, if (i < customIdx) triggerBase(side) else pts)
            sliders.visibility = if (i < customIdx) View.VISIBLE else View.GONE
            sensBox.visibility = if (i >= customIdx) View.VISIBLE else View.GONE
            if (i >= customIdx && (customBase[key] == null || i != customIdx)) { customBase[key] = ed.points(); resetSens() }
            majSuppr()
        }

        // Réglages des préréglages intégrés
        var refreshTrigSliders: () -> Unit = {}
        if (stick) {
            sliders.addView(slider("Zone morte", 0, 30, stickDz[side], "%") { stickDz[side] = it; if (sel < customIdx) applyPreset(sel) })
            sliders.addView(slider("Sensibilité", 50, 150, stickSens[side], "%") { stickSens[side] = it; if (sel < customIdx) applyPreset(sel) })
        } else {
            refreshTrigSliders = {
                sliders.removeAllViews()
                sliders.addView(slider("Début de course", 0, 60, trigStart[side], "%") { trigStart[side] = it; if (sel < customIdx) applyPreset(sel) })
                sliders.addView(slider("100 % atteint à", 1, 100, trigEnd[side], "%") { trigEnd[side] = it; if (sel < customIdx) applyPreset(sel) })
            }
            refreshTrigSliders()
        }

        sp.adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, options) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                (super.getView(position, convertView, parent) as TextView).apply { setTextColor(ACCENT); textSize = 16f }
        }.also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        sp.setSelection(sel)
        var first = true
        sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (first) { first = false; return }
                if (programmatic) { programmatic = false; return }
                sel = position; presetSel[key] = position
                // Une forme de gâchette règle sa course automatiquement, les curseurs suivent
                if (!stick && position >= TRIG_MODES.size && position < customIdx) {
                    trigStart[side] = 0; trigEnd[side] = formeCourse(Curve.values()[position - TRIG_MODES.size])
                    refreshTrigSliders()
                }
                applyPreset(position)
                // Le préréglage de gâchette s'applique tout de suite, adapté à la course et à la raideur
                if (scuf.ready && layersReady()) applyLayers()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        applyPreset(sel)
        sensBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, pr: Int, fromUser: Boolean) {
                if (!fromUser) return
                val f = pr + 50
                customSens[key] = f; sensLbl.text = "Sensibilité : $f %"
                val base = customBase[key] ?: ed.points().also { customBase[key] = it }
                val scaled = base.map { (x, y) -> x to (if (x == 0) 0 else if (x == 100) 100 else (y * f / 100).coerceIn(0, 100)) }
                ed.setPoints(scaled); customPts[key] = scaled; txt.text = fmt(scaled)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        val views = mutableListOf<View>(
            title("Préréglage — $nom (profil ${scufProfile + 1})"),
            label("1. Choisis une courbe de base"),
            sp, sliders, sensBox,
            // Type de zone : forme réelle du stick dans la manette (cercle, carré arrondi, carré) ou axiale / pentagone (calcul de l'appli seulement)
            *(if (stick) arrayOf<View>(
                spinner(listOf("Cercle (manette)", "Carré arrondi (manette)", "Carré (manette)", "Axiale (appli)", "Pentagone (appli)"),
                    if (if (side == 0) store.active.leftAxial else store.active.rightAxial) 3
                    else if (if (side == 0) store.active.leftPenta else store.active.rightPenta) 4
                    else (advByte(0x13, side, 0) ?: 0).coerceIn(0, 2)
                ) { idx ->
                    val ax = idx == 3; val pe = idx == 4
                    if (side == 0) { store.active.leftAxial = ax; store.active.leftPenta = pe } else { store.active.rightAxial = ax; store.active.rightPenta = pe }
                    store.save()
                    // Cercle, carré arrondi, carré : réglage connu de la manette (code 0x13, octet 0), écrit seulement sur ton choix
                    if (idx in 0..2) writeAdv(0x13, side) { it[0] = idx.toByte() }
                }
            ) else arrayOf<View>()),
            label("2. Ajuste les points si besoin"),
            body("Glisse chaque barre vers le haut pour une réponse plus forte à ce niveau de course, vers le bas pour une réponse plus douce."),
            ed, txt,
            label("3. Garde ou enregistre ta courbe"),
            button("Remettre les points tous les 10 %") {
                val even = CurvePoints.even(ed.points())
                customPts[key] = even; customBase[key] = even; resetSens()
                sel = customIdx; presetSel[key] = customIdx; programmatic = sp.selectedItemPosition != customIdx
                sp.setSelection(customIdx); applyPreset(customIdx)
            },
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
                addView(button("Courbe actuelle") {
                    if (actuelle == null) { toast("Pas encore lue : « Relire »"); return@button }
                    customPts[key] = actuelle; sel = customIdx; presetSel[key] = customIdx; programmatic = true; sp.setSelection(customIdx); applyPreset(customIdx)
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
                addView(button("Enregistrer") {
                    val et = EditText(this@MainActivity).apply { hint = "Nom du préréglage" }
                    AlertDialog.Builder(this@MainActivity).setTitle("Enregistrer ce préréglage").setView(et)
                        .setPositiveButton("Enregistrer") { _, _ ->
                            val n = et.text.toString().trim().ifEmpty { "Préréglage ${saved.size + 1}" }
                            val list = savedPresets(stick); list.removeAll { it.first == n }
                            list.add(n to ed.points()); storePresets(stick, list)
                            presetSel[key] = customIdx + 1 + list.indexOfFirst { it.first == n }
                            toast("« $n » enregistré ✔"); rebuildKeepScroll()
                        }.setNegativeButton("Annuler", null).show()
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
        )
        views.add(suppr)
        views.add(button("Écrire dans la manette") {
            if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
            val pts = ed.points()
            AlertDialog.Builder(this).setMessage("Écrire « ${options[sel]} » pour le $nom dans le profil ${scufProfile + 1} ?")
                .setPositiveButton("Écrire") { _, _ ->
                    sendCurve(read, side, pts)
                    startVerify()
                    if (stick) {
                        val f = if (sel < customIdx) formeAutoPour(Curve.values()[sel])
                            else if (sel > customIdx) getSharedPreferences("etat", MODE_PRIVATE).getInt("presetForme_${saved[sel - customIdx - 1].first}", -1).takeIf { it in 0..2 }
                            else null
                        if (f != null) {
                            majDiagonale(side, f)
                            main.postDelayed({ writeAdv(0x13, side) { it[0] = f.toByte() } }, 800)
                        }
                    }
                }.setNegativeButton("Annuler", null).show()
        })
        content.addView(card(*views.toTypedArray()))
    }

    /** Zones mortes (bloc 0x11 sticks / 0x15 gâchettes) : octet 1 = zone morte minimale, octet 3 = zone morte maximale (0 à 15 %). */
    private fun deadzoneSliders(v: MutableList<View>, code: Int, side: Int) {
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
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        if (prefs.contains("dz16Avant_${scufProfile}_${code}_$side") || prefs.contains("dzAvant_${scufProfile}_${code}_$side"))
            v.add(button("↩ Remettre les zones d'avant") {
                if (prefs.contains("dz16Avant_${scufProfile}_${code}_$side")) remettreZones16(code, side)
                else remettreZones(code, side)
            }.apply { alpha = 0.85f })
    }

    /** Zone sur 16 bits : octet de poids fort [hi], poids faible [hi+1]. */
    private fun zone16(code: Int, side: Int, hi: Int): Int =
        (advByte(code, side, hi) ?: 0) * 256 + (advByte(code, side, hi + 1) ?: 0)

    private fun saisirZone(code: Int, side: Int, hi: Int, actuel: Int) {
        val et = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(actuel.toString()); selectAll()
        }
        AlertDialog.Builder(this).setTitle(if (hi == 0) "Zone intérieure (0 à 65535 %)" else "Zone extérieure (0 à 65535 %)")
            .setMessage("La valeur est répartie sur deux octets : poids fort puis poids faible.")
            .setView(et)
            .setPositiveButton("Envoyer") { _, _ ->
                val x = et.text.toString().toIntOrNull()
                if (x == null || x !in 0..65535) { toast("Entre un nombre de 0 à 65535"); return@setPositiveButton }
                ecrireZone16(code, side, hi, x)
            }.setNegativeButton("Annuler", null).show()
    }

    private fun ecrireZone16(code: Int, side: Int, hi: Int, x: Int) {
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val cle = "dz16Avant_${scufProfile}_${code}_$side"
        if (!prefs.contains(cle)) {
            val o = (0..3).map { advByte(code, side, it) }
            if (o.all { it != null }) prefs.edit().putString(cle, o.joinToString(",")).apply()
        }
        val key = cfgKey(code, scufProfile, side)
        writeAdv(code, side, false) { it[hi] = (x shr 8).toByte(); it[hi + 1] = (x and 0xFF).toByte() }
        memoBloc(code, side)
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

    private fun remettreZones16(code: Int, side: Int) {
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val cle = "dz16Avant_${scufProfile}_${code}_$side"
        val o = (prefs.getString(cle, null) ?: return).split(",").mapNotNull { it.toIntOrNull() }
        if (o.size != 4) return
        writeAdv(code, side, false) { for (i in 0..3) it[i] = o[i].toByte() }
        memoBloc(code, side)
        prefs.edit().remove(cle).apply()
        main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 300)
        toast("Octets remis : ${o.joinToString(" ")}")
    }

    /** Écrit une zone (jusqu'à 50 %), mémorise la valeur d'avant et vérifie ce que la manette a réellement gardé. */
    private fun essaiZone(code: Int, side: Int, idx: Int, x: Int) {
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val cle = "dzAvant_${scufProfile}_${code}_$side"
        if (!prefs.contains(cle)) {
            val a = advByte(code, side, 1); val b = advByte(code, side, 3)
            if (a != null && b != null) prefs.edit().putString(cle, "$a,$b").apply()
        }
        val key = cfgKey(code, scufProfile, side)
        writeAdv(code, side, false) { it[idx] = x.toByte() }
        memoBloc(code, side)
        val envoye = cfg[key]   // si la relecture de la manette arrive, cette valeur est remplacée par une autre
        main.postDelayed({
            val lu = advByte(code, side, idx)
            toast(when {
                cfg[key] === envoye -> "⚠ Pas de réponse de la manette à la relecture : touche « Relire »"
                lu == x -> "✔ La manette a gardé $x %"
                else -> "⚠ Demandé $x %, la manette a gardé $lu %"
            })
            main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 100)
        }, 1500)
    }

    private fun remettreZones(code: Int, side: Int) {
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val cle = "dzAvant_${scufProfile}_${code}_$side"
        val p = (prefs.getString(cle, null) ?: return).split(",").mapNotNull { it.toIntOrNull() }
        if (p.size != 2) return
        writeAdv(code, side, false) { it[1] = p[0].toByte(); it[3] = p[1].toByte() }
        memoBloc(code, side)
        prefs.edit().remove(cle).apply()
        main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 300)
        toast("Zones remises : intérieure ${p[0]} %, extérieure ${p[1]} %")
    }

    /** Paramètres avancés, comme l'écran « Paramètres avancés » de l'appli officielle. */
    private var essaiEnCours = false

    /**
     * Essai d'un code de résolution inconnu (3, après 0 = 8, 1 = 10, 2 = 12 bits) : envoi, relecture,
     * puis remise de la valeur d'avant, elle aussi relue.
     */
    private fun essaiResolution(code: Int, side: Int, index: Int) {
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
        if (essaiEnCours) { toast("Un essai est déjà en cours"); return }
        val pr = scufProfile
        val cle = cfgKey(code, pr, side)
        val lu = cfg[cle]
        if (lu == null || lu.size < index + 4 || lu[2].toInt() != 0) { toast("Réglage pas encore lu : appuie sur « Relire »"); return }
        val avant = lu.copyOfRange(3, lu.size)
        if (avant[index].toInt() !in 0..2) { toast("Remets d'abord 12 bits"); return }
        fun envoyer(data: ByteArray) {
            val args = intArrayOf(pr, side) + IntArray(data.size) { data[it].toInt() and 0xFF }
            cfg.remove(cle)   // seule une vraie relecture doit remplir la valeur
            scuf.send(ScufProtocol.read(code + 1, *args))
            scuf.send(ScufProtocol.read(code, pr, side))
        }
        fun relu(): Int? = cfg[cle]?.takeIf { it.size >= index + 4 && it[2].toInt() == 0 }?.get(3 + index)?.toInt()
        essaiEnCours = true
        toast("Essai en cours, ne touche à rien…")
        envoyer(avant.copyOf().also { it[index] = 3 })
        main.postDelayed({
            val pendant = relu()
            envoyer(avant)
            main.postDelayed({
                essaiEnCours = false
                val apres = relu()
                val resultat = when (pendant) {
                    null -> "Pas de réponse de la manette pendant l'essai."
                    3 -> "La manette a gardé le code 3. Cela ne prouve pas qu'elle mesure plus finement que 12 bits."
                    else -> "La manette a refusé le code 3 : 12 bits reste son maximum connu."
                }
                val retour = if (apres == avant[index].toInt()) "Réglage d'avant remis et vérifié ✔"
                    else "⚠ Retour non confirmé : touche « Relire » puis choisis 12 bits."
                AlertDialog.Builder(this).setTitle("Résultat de l'essai")
                    .setMessage("$resultat\n\n$retour").setPositiveButton("OK", null).show()
                rebuildKeepScroll()
            }, 2000)
        }, 2000)
    }

    private fun boutonEssai(code: Int, side: Int, index: Int) = button("Essai expérimental : au-delà de 12 bits") {
        AlertDialog.Builder(this).setTitle("Essai non garanti")
            .setMessage("Aucun code au-delà de 12 bits n'est connu. L'appli envoie le code suivant, relit la manette, " +
                "puis remet ton réglage. La manette peut mal réagir : si c'est le cas, éteins-la et rallume-la.")
            .setPositiveButton("Essayer") { _, _ -> essaiResolution(code, side, index) }
            .setNegativeButton("Annuler", null).show()
    }

    private fun buildAdvanced(stick: Boolean) {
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

    /** Écrit un octet inconnu d'un bloc, mémorise l'ancienne valeur et vérifie ce que la manette a gardé. */
    private fun essaiOctet(code: Int, side: Int, idx: Int, valeur: Int) {
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val cle = "octAvant_${scufProfile}_${code}_${side}_$idx"
        advByte(code, side, idx)?.let { if (!prefs.contains(cle)) prefs.edit().putInt(cle, it).apply() }
        val key = cfgKey(code, scufProfile, side)
        writeAdv(code, side, false) { it[idx] = valeur.toByte() }
        val envoye = cfg[key]
        main.postDelayed({
            val lu = advByte(code, side, idx)
            toast(when {
                cfg[key] === envoye -> "⚠ Pas de réponse de la manette : touche « Relire »"
                lu == valeur -> "✔ La manette a gardé $valeur dans l'octet [$idx]"
                else -> "⚠ Demandé $valeur, la manette a gardé $lu"
            })
            main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 100)
        }, 1500)
    }

    /** Octets bruts des blocs de réglage : sert à chercher des réglages cachés (forme, etc.). */
    private fun octetsBrutsCard(codes: List<Int>, side: Int, nom: String): View {
        val v = mutableListOf<View>(title("Octets bruts — $nom"))
        v.add(body("Contenu complet de chaque bloc lu dans la manette (profil ${scufProfile + 1}). Octet 0 = premier octet de données, après l'en-tête profil/côté. Envoie-moi cet affichage si tu cherches un réglage caché."))
        for (code in codes) {
            val p = cfg[cfgKey(code, scufProfile, side)]
            val hex = if (p == null) "pas encore lu : « Relire »"
                else p.copyOfRange(minOf(3, p.size), p.size).withIndex().joinToString("  ") { (i, b) -> "[$i]=%02X".format(b.toInt() and 0xFF) }
            v.add(label("Bloc 0x%02X (%d octets)".format(code, p?.let { maxOf(0, it.size - 3) } ?: 0)))
            v.add(body(hex).apply { typeface = android.graphics.Typeface.MONOSPACE; setTextIsSelectable(true) })
        }
        return card(*v.toTypedArray())
    }

    /**
     * Essai d'un code de taux inconnu (4, après 0 à 3 = 125 à 1000 Hz) : envoi, relecture,
     * puis remise du taux d'avant, lui aussi relu.
     */
    private fun essaiPolling() {
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
        if (essaiEnCours) { toast("Un essai est déjà en cours"); return }
        val avant = pollingIdx
        if (avant == null || avant !in ScufProtocol.POLLING_HZ.indices) { toast("Choisis d'abord un taux connu et touche « Relire »"); return }
        fun envoyer(code: Int) {
            pollingIdx = null   // seule une vraie relecture doit remplir la valeur
            scuf.send(ScufProtocol.read(ScufProtocol.WRITE_POLLING, code))
            scuf.send(ScufProtocol.read(ScufProtocol.READ_POLLING))
        }
        essaiEnCours = true
        toast("Essai en cours, ne touche à rien…")
        envoyer(4)
        main.postDelayed({
            val pendant = pollingIdx
            envoyer(avant)
            main.postDelayed({
                essaiEnCours = false
                val resultat = when (pendant) {
                    null -> "Pas de réponse de la manette pendant l'essai."
                    4 -> "La manette a gardé le code 4. Cela ne prouve pas qu'elle dépasse 1000 Hz."
                    else -> "La manette a refusé le code 4 : 1000 Hz reste son maximum connu."
                }
                val retour = if (pollingIdx == avant) "Taux d'avant (${ScufProtocol.POLLING_HZ[avant]} Hz) remis et vérifié ✔"
                    else "⚠ Retour non confirmé : touche « Relire » puis choisis ${ScufProtocol.POLLING_HZ[avant]} Hz."
                if (pollingIdx == null) pollingIdx = avant
                AlertDialog.Builder(this).setTitle("Résultat de l'essai")
                    .setMessage("$resultat\n\n$retour").setPositiveButton("OK", null).show()
                rebuildKeepScroll()
            }, 2000)
        }, 2000)
    }

    private fun buildPollingSection() {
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

    private fun compact(b: Button) {
        b.minHeight = dp(36); b.minimumHeight = dp(36); b.minWidth = dp(64); b.minimumWidth = dp(64)
        b.setPadding(dp(18), 0, dp(18), 0); b.stateListAnimator = null
    }

    /** Sous-menu : une barre fine et centrée. */
    private fun subTabs(items: List<String>, selected: Int, onClick: (Int) -> Unit): View {
        val barre = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; background = rounded(CARD, dp(18).toFloat()); setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        items.forEachIndexed { i, nom ->
            barre.addView(TextView(this).apply {
                text = nom; textSize = 13f; gravity = Gravity.CENTER; setPadding(dp(18), 0, dp(18), 0)
                background = rounded(if (i == selected) ACCENT else CARD, dp(15).toFloat())
                setTextColor(if (i == selected) 0xFF000000.toInt() else TEXT)
                setOnClickListener { onClick(i) }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)))
        }
        barre.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(2); bottomMargin = dp(8) }
        return barre
    }

    private fun chipRow(items: List<String>, selected: Int, color: Int, onClick: (Int) -> Unit): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(8)) }
        items.forEachIndexed { i, name ->
            row.addView(Button(this).apply {
                text = name; isAllCaps = false; textSize = 12.5f; compact(this)
                background = rounded(if (i == selected) color else CHIP, dp(18).toFloat())
                setTextColor(if (i == selected) 0xFF000000.toInt() else TEXT)
                setOnClickListener { onClick(i) }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        }
        return HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }
    }

    /** Éditeurs « Personnalisé » : on part de la courbe enregistrée dans la manette et on déplace chaque point. */
    private fun buildCustomEditors(stick: Boolean) {
        val read = if (stick) 0x63 else 0x65
        for (side in 0..1) {
            val nom = if (stick) (if (side == 0) "joystick gauche" else "joystick droit") else (if (side == 0) "gâchette L2" else "gâchette R2")
            val txt = body("")
            fun fmt(p: List<Pair<Int, Int>>) = "Réponse : " + listOf(25, 50, 75).joinToString("  ·  ") { x -> "à $x % de course → ${CurvePoints.at(p, x)} %" }
            val ed = EditablePointsView(this) { p -> txt.text = fmt(p) }
            val actuelle = points(cfg[cfgKey(read, scufProfile, side)])
            if (actuelle != null && actuelle.size == 11) ed.setPoints(actuelle)
            txt.text = fmt(ed.points())
            content.addView(card(
                title("Personnalisé — $nom (profil ${scufProfile + 1})"),
                body(if (actuelle != null) "Courbe actuelle de la manette. Fais glisser les jauges : en haut de la liste = petit enfoncement, jauge pleine = réponse forte."
                     else "Courbe pas encore lue (connecte la manette puis « Relire »). Fais glisser les jauges."),
                ed, txt,
                LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    addView(button("Linéaire") { ed.setPoints((0..10).map { it * 10 to it * 10 }); txt.text = fmt(ed.points()) },
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
                    addView(button("Actuelle") {
                        val a = points(cfg[cfgKey(read, scufProfile, side)])
                        if (a != null && a.size == 11) { ed.setPoints(a); txt.text = fmt(ed.points()) } else toast("Pas encore lue")
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                },
                button("Écrire dans la manette") {
                    if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
                    val pts = ed.points()
                    AlertDialog.Builder(this).setMessage("Écrire cette courbe pour le $nom dans le profil ${scufProfile + 1} ?")
                        .setPositiveButton("Écrire") { _, _ ->
                            val args = mutableListOf(scufProfile, side, pts.size)
                            pts.forEach { args.add(it.first); args.add(it.second) }
                            envoiMs[cfgKey(read, scufProfile, side)] = System.currentTimeMillis()
                            scuf.send(ScufProtocol.read(read + 1, *args.toIntArray()))
                            scuf.send(ScufProtocol.read(read, scufProfile, side))
                        }.setNegativeButton("Annuler", null).show()
                }
            ))
        }
        content.addView(body("Ou pars d'un préréglage :"))
    }

    private fun buildCurrentCurves(code: Int, what: String) {
        val views = mutableListOf<View>(title("$what — réglage actuel (profil ${scufProfile + 1})"))
        for (side in 0..1) {
            val nom = if (code == 0x63) (if (side == 0) "gauche" else "droit") else (if (side == 0) "L2" else "R2")
            views.add(label("$what $nom"))
            val pts = points(cfg[cfgKey(code, scufProfile, side)])
            if (pts != null) views.add(PointsView(this).apply { set(pts) }) else views.add(body("pas encore lu — connecte la manette"))
        }
        content.addView(card(*views.toTypedArray()))
    }

    // ----- Boutons : schéma comme l'appli officielle -----

    private fun physMap(): MutableMap<String, Int> {
        val m = mutableMapOf<String, Int>()
        getSharedPreferences("scuf", MODE_PRIVATE).getString("phys", "")!!.split(";").forEach { kv ->
            val p = kv.split("=", limit = 2)
            if (p.size == 2) p[1].toIntOrNull()?.let { m[p[0]] = it }
        }
        return m
    }

    private fun savePhys(m: Map<String, Int>) {
        getSharedPreferences("scuf", MODE_PRIVATE).edit().putString("phys", m.entries.joinToString(";") { "${it.key}=${it.value}" }).apply()
    }

    private fun stdCode(name: String): Int? = outNames.entries.firstOrNull { it.value == name }?.key

    private fun slotInput(s: Slot): Int? = if (s.std != null) stdCode(s.std) else physMap()[s.id]

    private fun slotText(s: Slot): String {
        val input = slotInput(s) ?: return if (s.std != null) s.std else "?"
        if (lastRemap.isEmpty()) return "…"
        val e = lastRemap.firstOrNull { it.first == input } ?: return "?"
        return e.second?.let { outName(it) } ?: "Désactivé"
    }

    private fun slotModified(s: Slot): Boolean {
        val input = slotInput(s) ?: return false
        val e = lastRemap.firstOrNull { it.first == input } ?: return false
        return if (s.std != null) e.second != input else e.second != null
    }

    // ----- Inversion des gâchettes -----

    private var inversionSwitch: android.widget.Switch? = null
    /** Profil de la dernière table d'assignation reçue de la manette (-1 : aucune depuis l'ouverture). */
    private var remapProfile = -1

    /** L2 et R2 sont-ils croisés ? null tant que la table de ce profil n'a pas été lue. */
    private fun gachettesInversees(): Boolean? {
        val l2 = stdCode("L2") ?: return null
        val r2 = stdCode("R2") ?: return null
        if (remapProfile != scufProfile) return null
        val table = lastRemap.toMap()
        if (!table.containsKey(l2) || !table.containsKey(r2)) return null
        return table[l2] == r2 && table[r2] == l2
    }

    private fun inverserGachettes(on: Boolean) {
        val l2 = stdCode("L2")
        val r2 = stdCode("R2")
        if (l2 == null || r2 == null || !scuf.ready) {
            toast("Connecte d'abord la manette")
            majInversion()
            return
        }
        val profile = scufProfile
        scuf.send(ScufProtocol.writeRemap(profile, l2, if (on) r2 else l2))
        scuf.send(ScufProtocol.writeRemap(profile, r2, if (on) l2 else r2))
        scuf.send(ScufProtocol.readRemap(profile))
        // Si la manette ne répond pas, l'interrupteur revient à l'état réellement lu.
        main.postDelayed({ majInversion() }, 3000)
    }

    private fun majInversion() {
        val sw = inversionSwitch ?: return
        val etat = gachettesInversees()
        sw.setOnCheckedChangeListener(null)
        sw.isChecked = etat == true
        sw.isEnabled = etat != null
        sw.setOnCheckedChangeListener { _, c -> inverserGachettes(c) }
    }

    private fun inversionCard(): View {
        val sw = switchRow("Inverser L2 et R2", false) { inverserGachettes(it) } as android.widget.Switch
        inversionSwitch = sw
        majInversion()
        val aide = if (stdCode("L2") == null || stdCode("R2") == null)
            "L2 et R2 ne sont pas encore identifiés : donne leurs noms dans Paramètres → « Noms des boutons et actions »."
        else "La gâchette gauche envoie R2 et la droite L2, sur ce profil seulement. " +
            "Éteint : chaque gâchette reprend son action normale. N'active pas en plus l'inversion de la PS5."
        return card(title("Gâchettes inversées — profil ${scufProfile + 1}"), sw, body(aide))
    }

    private fun updateLayout() {
        majInversion()
        val v = controllerView ?: return
        val slots = ScufLayout.SLOTS[scufSection] ?: return
        v.texts = slots.associate { it.id to slotText(it) }
        v.modified = slots.filter { slotModified(it) }.map { it.id }.toSet()
        v.unknown = slots.filter { slotInput(it) == null }.map { it.id }.toSet()
        v.invalidate()
    }

    private fun buildLayoutSection(sec: Int) {
        val slots = ScufLayout.SLOTS[sec] ?: return
        val v = ControllerView(this, slots, sec == 0) { onSlotTap(it) }
        controllerView = v
        updateLayout()
        v.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { gravity = Gravity.CENTER_HORIZONTAL }
        v.hauteurMax = (hauteurUtile() - dp(54)).coerceAtLeast(0)
        content.addView(v)
        content.addView(body("Touche un bouton pour le changer. Blanc : modifié. Pointillés : pas encore identifié (voir « Avancé »).")
            .apply { gravity = Gravity.CENTER })
    }

    private fun identCard(): View {
        val inconnus = ScufLayout.ALL_SLOTS.count { slotInput(it) == null }
        return card(
            title("Identifier les boutons ($inconnus restants)"),
            body("La manette désigne les boutons par des codes. Pour relier un code à un bouton, sans risque :\n" +
                "1. Appuie sur « Mémoriser l'état ».\n" +
                "2. Dans l'appli SCUF officielle, change l'action d'UN SEUL bouton (même profil).\n" +
                "3. Reviens ici et appuie sur « Détecter » : indique quel bouton tu as changé et quelle action tu lui as donnée."),
            button("1. Mémoriser l'état") { snapshotSave() },
            button("3. Détecter le changement") {
                if (!scuf.ready) { toast("Connexion à la manette…"); autoConnect(); return@button }
                detectPending = true; scuf.send(ScufProtocol.readRemap(scufProfile))
            }
        )
    }

    private fun snapshotSave() {
        if (lastRemap.isEmpty()) { toast("Lis d'abord la configuration (bouton Relire)"); return }
        val txt = lastRemap.joinToString(",") { "${it.first}:${it.second ?: -1}" }
        getSharedPreferences("scuf", MODE_PRIVATE).edit().putString("snap", "$scufProfile|$txt").apply()
        toast("État mémorisé ✔ — change un seul bouton dans l'appli SCUF")
    }

    private fun compareSnapshot(now: List<Pair<Int, Int?>>) {
        val raw = getSharedPreferences("scuf", MODE_PRIVATE).getString("snap", null)
        if (raw == null) { toast("Appuie d'abord sur « Mémoriser l'état »"); return }
        val before = raw.substringAfter("|").split(",").mapNotNull {
            val p = it.split(":"); if (p.size == 2) p[0].toIntOrNull()?.let { k -> k to p[1].toIntOrNull() } else null
        }.toMap()
        val diff = now.filter { (i, o) -> before.containsKey(i) && (before[i] ?: -1) != (o ?: -1) }
        when {
            diff.isEmpty() -> toast("Aucun changement détecté. Vérifie le profil choisi.")
            diff.size > 1 -> toast("${diff.size} changements détectés : recommence en ne changeant qu'un seul bouton")
            else -> askWhichButton(diff[0].first, diff[0].second)
        }
    }

    private fun askWhichButton(input: Int, out: Int?) {
        val all = ScufLayout.ALL_SLOTS
        val labels = all.map { it.label + (if (slotInput(it) != null) "  ✔" else "") }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Quel bouton as-tu changé ? (code ${hex2(input)})")
            .setItems(labels) { _, w ->
                val s = all[w]
                if (s.std != null) outNames[input] = s.std
                else { val m = physMap(); m.entries.removeAll { it.value == input }; m[s.id] = input; savePhys(m) }
                saveNames()
                if (out != null && out != input) askWhichAction(out) else { snapshotSave(); showTab(currentTab) }
            }
            .setNegativeButton("Annuler", null).show()
    }

    private fun askWhichAction(out: Int) {
        AlertDialog.Builder(this).setTitle("Quelle action lui as-tu donnée ? (code ${hex2(out)})")
            .setItems(OUT_CHOICES) { _, c -> outNames[out] = OUT_CHOICES[c]; saveNames(); snapshotSave(); showTab(currentTab) }
            .setNegativeButton("Je ne sais pas") { _, _ -> snapshotSave(); showTab(currentTab) }.show()
    }

    private fun onSlotTap(s: Slot) {
        val input = slotInput(s)
        if (input == null) {
            AlertDialog.Builder(this).setTitle(s.label)
                .setMessage("Ce bouton n'est pas encore identifié. Utilise « Identifier les boutons » juste en dessous (une seule fois par bouton).")
                .setPositiveButton("OK", null).show()
            return
        }
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
        chooseAction(s, input)
    }

    /** Choix de l'action d'un bouton : groupes, couleurs de l'appli, action actuelle mise en évidence. */
    private fun chooseAction(slot: Slot, input: Int) {
        val current = lastRemap.firstOrNull { it.first == input }?.second
        val profile = scufProfile
        val groups = listOf(
            "Touches d'action" to listOf("Croix", "Rond", "Carré", "Triangle"),
            "Pavé directionnel" to listOf("Haut", "Droite", "Bas", "Gauche"),
            "Gâchettes" to listOf("L1", "R1", "L2", "R2"),
            "Sticks et menu" to listOf("L3", "R3", "Options", "Create", "PS", "Pavé tactile", "Muet", "Désactivé")
        )
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(6), dp(14), dp(6)) }
        var dialog: AlertDialog? = null
        val remaining = allOutputs().toMutableList()

        val colonnes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        if (paysage()) list.addView(colonnes)

        fun addGroup(name: String, codes: List<Int>, enColonne: Boolean) {
            if (codes.isEmpty()) return
            val cible = if (enColonne && paysage()) LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                .also { colonnes.addView(it, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }) }
            else list
            cible.addView(label(name))
            codes.chunked(2).forEach { pair ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                pair.forEach { code ->
                    row.addView(Button(this).apply {
                        text = (if (code == current) "✓ " else "") + outName(code); isAllCaps = false; textSize = 15f
                        background = rounded(if (code == current) ACCENT else CHIP, dp(12).toFloat())
                        setTextColor(if (code == current) 0xFF000000.toInt() else TEXT)
                        setOnClickListener {
                            dialog?.dismiss()
                            if (!scuf.ready) { toast("Connecte d'abord la manette"); return@setOnClickListener }
                            getSharedPreferences("etat", MODE_PRIVATE).edit().remove("comboOut_${profile}_$input").apply()
                            scuf.send(ScufProtocol.writeRemap(profile, input, code))
                            scuf.send(ScufProtocol.readRemap(profile))
                        }
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
                }
                if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
                cible.addView(row)
            }
        }

        list.addView(button("🚫 Ne rien mettre (bouton désactivé)") {
            dialog?.dismiss()
            if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
            val prefs = getSharedPreferences("etat", MODE_PRIVATE)
            if (current != null && !prefs.contains("palOrig_${profile}_$input")) prefs.edit().putInt("palOrig_${profile}_$input", current).apply()
            prefs.edit().remove("comboOut_${profile}_$input").apply()
            scuf.send(ScufProtocol.writeRemapOff(profile, input))
            scuf.send(ScufProtocol.readRemap(profile))
            toast("${slot.label} : rien d'assigné")
        })
        for ((name, actions) in groups) {
            val codes = actions.flatMap { action -> remaining.filter { outNames[it] == action } }
            remaining.removeAll(codes)
            addGroup(name, codes, true)
        }
        addGroup("Autres codes", remaining, false)
        list.addView(label("Deux touches en même temps"))
        list.addView(button("➕ Choisir deux touches de manette…") {
            dialog?.dismiss()
            deuxTouches(input, current)
        })

        dialog = AlertDialog.Builder(this).setTitle("${slot.label} — profil ${profile + 1}")
            .setView(ScrollView(this).apply { addView(list) })
            .setNegativeButton("Annuler", null).show()
        dialog?.window?.setBackgroundDrawable(rounded(CARD, dp(16).toFloat()))
        if (paysage()) dialog?.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        dialog?.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(ACCENT)
    }

    private fun buildScufAdvanced() {

        configBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(card(title("Configuration lue dans la manette"), configBox!!,
            button("Relire") { if (scuf.ready) readConfig(scufProfile) else toast("Connecte d'abord la manette") }))
        refreshConfig()

        paddleCheckText = TextView(this).apply {
            text = "Appuie sur une palette : la touche envoyée s'affiche ici"; textSize = 16f
            setTextColor(ACCENT); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8))
        }
        val codes = (0x01..0x1D).toList()
        val outs = allOutputs()
        var input = 0x12
        var output = outs.first()
        content.addView(card(
            title("Affichage des menus"),
            body("Touche le titre d'une carte pour la replier ou la déplier."),
            twoButtons("Tout déplier", { pliTout(false) }, "Tout replier", { pliTout(true) })
        ))
        content.addView(card(
            title("Noms des boutons et actions"),
            body("La manette désigne les boutons par des codes. Ouvre ton profil dans l'appli SCUF officielle pour voir ce que fait chaque palette, puis donne ici le bon nom à chaque code (une seule fois, c'est mémorisé)."),
            button("Nommer une action (ce que le bouton envoie)") { nameDialog(true) },
            button("Nommer un bouton physique (palette, SAX, G…)") { nameDialog(false) }
        ))
        remapText = body(formatRemap())
        content.addView(card(
            title("Boutons assignés à chaque action"),
            label("Profil de la manette"),
            spinner(listOf("Profil 1", "Profil 2", "Profil 3"), scufProfile) { scufProfile = it; if (scuf.ready) readConfig(it) },
            button("Lire les assignations du profil") {
                if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
                scuf.send(ScufProtocol.readRemap(scufProfile))
            },
            remapText!!,
            label("Bouton à configurer (toutes les touches)"),
            spinner(codes.map { inName(it) + "  (" + hex2(it) + ")" }, codes.indexOf(0x12)) { input = codes[it] },
            label("Action qu'il doit déclencher"),
            spinner(outs.map { outName(it) + "  (" + hex2(it) + ")" }, 0) { output = outs[it] },
            button("Écrire dans la manette") {
                if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
                AlertDialog.Builder(this)
                    .setMessage("Écrire : ${inName(input)} → ${outName(output)} dans le profil ${scufProfile + 1} ?")
                    .setPositiveButton("Écrire") { _, _ ->
                        scuf.send(ScufProtocol.writeRemap(scufProfile, input, output))
                        scuf.send(ScufProtocol.readRemap(scufProfile))
                    }
                    .setNegativeButton("Annuler", null).show()
            },
            body("Astuce : après l'écriture, sélectionne ce profil sur la manette et appuie sur la palette ; la touche réellement envoyée s'affiche ci-dessous. Note la correspondance des codes pour la suite."),
            paddleCheckText!!
        ))

        // Sonde en lecture seule : demande à la manette des codes de courbe inconnus, sans rien écrire
        content.addView(card(title("Sonde (lecture seule)"),
            body("Demande à la manette les codes 0x67 à 0x6A pour chaque stick, sans rien modifier. Les réponses apparaissent dans le journal ci-dessous."),
            button("Lire les codes 0x67 à 0x6A") {
                if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
                for (c in 0x67..0x6A) for (sd in 0..1) scuf.send(ScufProtocol.read(c, scufProfile, sd))
                toast("Lecture envoyée : voir le journal")
            }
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

    private fun outName(o: Int) = outNames[o] ?: "Action ${hex2(o)}"
    private fun inName(i: Int) = inNames[i] ?: if (i >= 0x11) "Bouton suppl. ${hex2(i)}" else "Bouton ${outName(i)}"

    /** Pour chaque action, les boutons qui la déclenchent. */
    private fun formatRemap(): String {
        if (lastRemap.isEmpty()) return "Aucune table lue pour l'instant."
        val byOut = lastRemap.filter { it.second != null }.groupBy({ it.second!! }, { it.first })
        val lines = byOut.keys.sorted().map { o ->
            val btns = byOut[o]!!.sorted().joinToString(", ") { inName(it) }
            "• ${outName(o)}  ←  $btns"
        }
        val off = lastRemap.filter { it.second == null && it.first >= 0x11 }.joinToString(", ") { inName(it.first) }
        return "Profil ${scufProfile + 1} — action ← boutons qui la déclenchent :\n" + lines.joinToString("\n") +
            (if (off.isNotEmpty()) "\n\nDésactivés : $off" else "") +
            (if (outNames.isEmpty()) "\n\nAstuce : utilise « Nommer une action » pour remplacer les codes par les vrais noms." else "")
    }

    // ----- Sauvegarde de l'état de l'appli (survit à la fermeture) -----

    private fun ptsToStr(p: List<Pair<Int, Int>>) = p.joinToString(",") { "${it.first}:${it.second}" }
    private fun strToPts(s: String): List<Pair<Int, Int>>? = s.split(",").mapNotNull {
        val a = it.split(":"); if (a.size == 2) a[0].toIntOrNull()?.let { x -> a[1].toIntOrNull()?.let { y -> x to y } } else null
    }.takeIf { it.size == 11 }

    private fun saveState() {
        val e = getSharedPreferences("etat", MODE_PRIVATE).edit()
        e.putInt("section", scufSection).putInt("profil", scufProfile).putInt("stickSub", stickSub).putInt("trigSub", trigSub)
        e.putString("presetSel", presetSel.entries.joinToString(";") { "${it.key}=${it.value}" })
        e.putInt("curveCount", Curve.values().size)
        e.putInt("trigCount", TRIG_ALL.size)
        e.putString("customSens", customSens.entries.joinToString(";") { "${it.key}=${it.value}" })
        e.putString("customPts", customPts.entries.joinToString(";") { "${it.key}=${ptsToStr(it.value)}" })
        e.putString("customBase", customBase.entries.joinToString(";") { "${it.key}=${ptsToStr(it.value)}" })
        e.putString("ints", (stickType + stickSens + stickDz + trigMode + trigStart + trigEnd).joinToString(","))
        e.putString("cfg", cfg.entries.joinToString(";") { "${it.key}=${ScufProtocol.hex(it.value).replace(" ", "")}" })
        e.putString("remap", lastRemap.joinToString(",") { "${it.first}:${it.second ?: -1}" })
        pollingIdx?.let { e.putInt("polling", it) }
        scufBattery?.let { e.putInt("batterie", it) }
        scufSerial?.let { e.putString("serie", it) }
        e.apply()
    }

    private fun loadState() {
        val pr = getSharedPreferences("etat", MODE_PRIVATE)
        // Une seule fois : les courbes de hauteur enregistrées avant les nouvelles formes sont recalculées
        if (pr.getInt("hautVer", 1) < 2) {
            val ed = pr.edit()
            pr.all.keys.filter { it.startsWith("hautCurve_") }.forEach { ed.remove(it) }
            ed.putInt("hautVer", 2).apply()
        }
        scufSection = pr.getInt("section", 0).coerceIn(0, 3); scufProfile = pr.getInt("profil", 0).coerceIn(0, 2)
        stickSub = pr.getInt("stickSub", 0).coerceIn(0, 1)
        trigSub = pr.getInt("trigSub", 0).coerceIn(0, 1)
        fun pairs(k: String) = pr.getString(k, "")!!.split(";").mapNotNull { val a = it.split("=", limit = 2); if (a.size == 2) a[0] to a[1] else null }
        // Anciennes sauvegardes (avant les courbes ajoutées) : l'index « Personnalisé » des sticks est décalé
        val nbSauvees = pr.getInt("curveCount", if (pr.getInt("curveVer", 1) >= 2) 8 else 5)
        val ajoutees = Curve.values().size - nbSauvees
        // Idem pour les gâchettes : les formes des sticks ont été ajoutées après les modes
        val nbTrig = pr.getInt("trigCount", TRIG_MODES.size)
        val ajouteesTrig = TRIG_ALL.size - nbTrig
        pairs("presetSel").forEach { (k, v) ->
            v.toIntOrNull()?.let { n ->
                presetSel[k] = when {
                    k.startsWith("s") && n >= nbSauvees -> n + ajoutees
                    k.startsWith("t") && n >= nbTrig -> n + ajouteesTrig
                    else -> n
                }
            }
        }
        pairs("customSens").forEach { (k, v) -> v.toIntOrNull()?.let { customSens[k] = it } }
        pairs("customPts").forEach { (k, v) -> strToPts(v)?.let { customPts[k] = it } }
        pairs("customBase").forEach { (k, v) -> strToPts(v)?.let { customBase[k] = it } }
        pr.getString("ints", null)?.split(",")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 12 }?.let { v ->
            for (i in 0..1) { stickType[i] = v[i]; stickSens[i] = v[2 + i]; stickDz[i] = v[4 + i]; trigMode[i] = v[6 + i]; trigStart[i] = v[8 + i]; trigEnd[i] = v[10 + i] }
        }
        pairs("cfg").forEach { (k, v) ->
            if (v.length % 2 == 0) cfg[k] = ByteArray(v.length / 2) { i -> v.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        }
        lastRemap = pr.getString("remap", "")!!.split(",").mapNotNull {
            val a = it.split(":"); if (a.size == 2) a[0].toIntOrNull()?.let { k -> k to a[1].toIntOrNull()?.takeIf { o -> o >= 0 } } else null
        }
        if (pr.contains("polling")) pollingIdx = pr.getInt("polling", 3)
        if (pr.contains("batterie")) scufBattery = pr.getInt("batterie", 0)
        scufSerial = pr.getString("serie", null)
    }

    private fun loadNames() {
        val pr = getSharedPreferences("scuf", MODE_PRIVATE)
        fun load(key: String, into: MutableMap<Int, String>) {
            pr.getString(key, "")!!.split(";").forEach { kv ->
                val parts = kv.split("=", limit = 2)
                if (parts.size == 2) parts[0].toIntOrNull()?.let { into[it] = parts[1] }
            }
        }
        load("out", outNames); load("in", inNames)
    }

    private fun saveNames() {
        getSharedPreferences("scuf", MODE_PRIVATE).edit()
            .putString("out", outNames.entries.joinToString(";") { "${it.key}=${it.value}" })
            .putString("in", inNames.entries.joinToString(";") { "${it.key}=${it.value}" })
            .apply()
    }

    private val OUT_CHOICES = arrayOf("Croix", "Rond", "Carré", "Triangle", "L1", "R1", "L2", "R2", "L3", "R3",
        "Haut", "Bas", "Gauche", "Droite", "Options", "Create", "PS", "Pavé tactile", "Muet", "Désactivé")
    private val IN_CHOICES = arrayOf("Palette P1 (gauche ext.)", "Palette P2 (gauche int.)", "Palette P3 (droite int.)",
        "Palette P4 (droite ext.)", "SAX gauche", "SAX droit", "Touche G1", "Touche G2", "Touche G3", "Touche G4", "Touche G5",
        "Bouton de profil", "Autre")

    private fun allOutputs(): List<Int> = ((0x01..0x10) + listOf(0x81) + lastRemap.mapNotNull { it.second }).distinct()
        .sortedWith(compareBy<Int>({ OUT_CHOICES.indexOf(outNames[it]).let { i -> if (i < 0) OUT_CHOICES.size else i } }, { it }))

    private fun nameDialog(action: Boolean) {
        val codes = if (action) allOutputs() else (0x01..0x1D).toList()
        val labels = codes.map { (if (action) outName(it) else inName(it)) + "  (" + hex2(it) + ")" }.toTypedArray()
        AlertDialog.Builder(this).setTitle(if (action) "Quelle action nommer ?" else "Quel bouton nommer ?")
            .setItems(labels) { _, w ->
                val code = codes[w]
                val choices = if (action || code < 0x11) OUT_CHOICES else IN_CHOICES
                AlertDialog.Builder(this).setTitle("Nom pour ${hex2(code)}")
                    .setItems(choices) { _, c ->
                        if (action) outNames[code] = choices[c] else inNames[code] = choices[c]
                        saveNames(); showTab(currentTab)
                    }
                    .setNeutralButton("Effacer le nom") { _, _ ->
                        if (action) outNames.remove(code) else inNames.remove(code); saveNames(); showTab(currentTab)
                    }
                    .setNegativeButton("Annuler", null).show()
            }
            .setNegativeButton("Annuler", null).show()
    }

    // Sauvegarde de la table d'un profil avant une série d'écritures risquées, pour pouvoir la remettre.
    private fun checkRestore(profile: Int, table: List<Pair<Int, Int?>>) {
        val pr = getSharedPreferences("scuf", MODE_PRIVATE)
        // Réparation unique : l'assistant de la v1.2 a pu assigner toutes les palettes du profil 3 à 0x01.
        if (profile == 2 && !pr.getBoolean("fix396", false) && ScufProtocol.clavier.containsKey(0x18)) {
            // La palette 0x18 est restée en touche de clavier (Maj+T) après les essais : retour à son action d'origine.
            pr.edit().putBoolean("fix396", true).apply()
            scuf.send(ScufProtocol.writeRemap(2, 0x18, 0x0B))
            scuf.send(ScufProtocol.readRemap(2))
            toast("Palette 0x18 remise à l'origine ✔")
        }
        if (profile == 2 && !pr.getBoolean("fix378", false)) {
            // Remet les palettes 0x18 et 0x1C laissées par des essais (R1+Rond / R1+Triangle).
            pr.edit().putBoolean("fix378", true).apply()
            val t = table.toMap()
            var change = false
            if (t[0x18] == 0x07) { scuf.send(ScufProtocol.writeRemap(2, 0x18, 0x0B)); change = true }
            if (t[0x1C] == 0x0C) { scuf.send(ScufProtocol.writeRemap(2, 0x1C, 0x10)); change = true }
            if (change) { scuf.send(ScufProtocol.readRemap(2)); toast("Palettes d'essai remises à l'origine ✔") }
        }
        if (profile == 2 && !pr.getBoolean("fix12", false)) {
            val extras = table.filter { it.first >= 0x11 && it.second != null }
            if (extras.size >= 3 && extras.all { it.second == 0x01 }) {
                val origine = listOf(0x12 to 0x08, 0x13 to 0x0E, 0x14 to 0x08, 0x15 to 0x06, 0x16 to 0x05,
                    0x18 to 0x0B, 0x1A to 0x81, 0x1C to 0x10, 0x1D to 0x0F)
                origine.forEach { (i, o) -> scuf.send(ScufProtocol.writeRemap(2, i, o)) }
                scuf.send(ScufProtocol.readRemap(2))
                toast("Assignations d'origine du profil 3 remises ✔")
            }
            pr.edit().putBoolean("fix12", true).apply()
        }
    }

    /** Reconnecte automatiquement la dernière manette SCUF utilisée. */
    private fun autoConnect() {
        val addr = getSharedPreferences("scuf", MODE_PRIVATE).getString("addr", null) ?: return
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
        val adapter = (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter ?: return
        if (!adapter.isEnabled) return
        try { scuf.connect(adapter.getRemoteDevice(addr)) } catch (_: Exception) { }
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
            .setItems(names) { _, which ->
                getSharedPreferences("scuf", MODE_PRIVATE).edit().putString("addr", devices[which].address).apply()
                scuf.connect(devices[which])
            }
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
        refreshHeader()
        if (currentTab == 0) { main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 200) }
        if (!scuf.ready) streaming = 0
        else main.postDelayed({ setStreams(modeFor(currentTab)) }, 1200)
    }

    override fun onPayload(payload: ByteArray, request: ByteArray?) {
        val code = payload[0].toInt() and 0xFF
        val ok = payload.size > 2 && payload[2].toInt() == 0
        when (code) {
            ScufProtocol.READ_REMAP -> ScufProtocol.parseRemap(payload)?.let {
                lastRemap = it
                val prof = request?.getOrNull(2)?.toInt() ?: scufProfile
                if (request != null) remapProfile = prof
                tableBrute = ScufProtocol.hex(payload)
                resultatVerification()
                controlerStandard(prof, it)
                if (currentTab == 5 || currentTab == 1) { main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 500) }
                checkRestore(prof, it)
                if (detectPending) { detectPending = false; compareSnapshot(it) }
                updateLayout()
                remapText?.text = formatRemap()
                scheduleRefresh()
            }
            ScufProtocol.BATTERY -> if (payload.size > 3) {
                scufBattery = payload[3].toInt() and 0xFF
                onState("Prête ✔ — batterie $scufBattery %"); scheduleRefresh()
            }
            ScufProtocol.DEVICE_INFO -> { scufSerial = asciiRun(payload); scheduleRefresh() }
            ScufProtocol.ACTIVE_PROFILE -> if (payload.size > 3) {
                scufActive = (payload[3].toInt() and 0xFF).coerceIn(0, 2)
                scufProfile = scufActive!!
                readConfig(scufProfile)
                refreshHeader()
                if (currentTab != 5) showTab(currentTab)
            }
            ScufProtocol.WRITE_REMAP -> toast(if (ok) "Assignation enregistrée ✔" else "La manette a refusé l'écriture")
            0x64 -> toast(if (ok) "Courbe du stick enregistrée ✔" else "La manette a refusé la courbe")
            ScufProtocol.READ_SOCD -> if (payload.size > 3 && payload[2].toInt() == 0) {
                socdMode = payload[3].toInt() and 0xFF
                if (currentTab == 5) rebuildKeepScroll()
            }
            ScufProtocol.WRITE_SOCD -> toast(if (ok) "SOCD enregistré ✔" else "La manette a refusé le réglage SOCD")
            ScufProtocol.READ_POLLING -> if (payload.size > 3) {
                pollingIdx = payload[3].toInt() and 0xFF
                if (currentTab == 5 || currentTab == 0) rebuildKeepScroll()
            }
            ScufProtocol.WRITE_POLLING -> toast(if (ok) "Taux de réponse enregistré ✔" else "La manette a refusé le réglage")
            0x66 -> toast(if (ok) "Courbe de gâchette enregistrée ✔" else "La manette a refusé la courbe")
            in ScufProtocol.SIDE_READS -> if (request != null && request.size >= 4) {
                val k = cfgKey(code, request[2].toInt(), request[3].toInt())
                val premiere = cfg[k] == null
                cfg[k] = payload
                lectureMs[k] = System.currentTimeMillis()
                if (request[2].toInt() == scufProfile) reappliquerZones(code, request[3].toInt())
                if (code == 0x11 || code == 0x15) majZonesLive()
                scheduleRefresh()
                if (premiere && currentTab in 0..4) { main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 500) }
            }
        }
    }

    private fun cfgKey(code: Int, profile: Int, side: Int) = "$code:$profile:$side"

    private fun readConfig(profile: Int) {
        scuf.send(ScufProtocol.read(ScufProtocol.READ_SOCD))
        scuf.send(ScufProtocol.read(ScufProtocol.READ_POLLING))
        scuf.send(ScufProtocol.readRemap(profile))
        for (side in 0..1) for (c in ScufProtocol.SIDE_READS) scuf.send(ScufProtocol.read(c, profile, side))
    }

    private fun scheduleRefresh() {
        main.removeCallbacks(refreshCfg); main.postDelayed(refreshCfg, 150)
    }

    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    private fun asciiRun(p: ByteArray): String? {
        var best = ""; var cur = StringBuilder()
        for (b in p) {
            val v = b.toInt() and 0xFF
            if (v in 0x20..0x7E) cur.append(v.toChar()) else { if (cur.length > best.length) best = cur.toString(); cur = StringBuilder() }
        }
        if (cur.length > best.length) best = cur.toString()
        return best.takeIf { it.length >= 6 }
    }

    private fun points(p: ByteArray?): List<Pair<Int, Int>>? {
        if (p == null || p.size < 4 || p[2].toInt() != 0) return null
        val n = p[3].toInt() and 0xFF
        val out = mutableListOf<Pair<Int, Int>>()
        for (i in 0 until n) {
            val a = 4 + i * 2
            if (a + 1 >= p.size) break
            out.add((p[a].toInt() and 0xFF) to (p[a + 1].toInt() and 0xFF))
        }
        return out
    }

    private fun rawData(p: ByteArray?): String =
        if (p == null) "—" else if (p.size > 3) ScufProtocol.hex(p.copyOfRange(3, p.size)) else "(vide)"

    private fun refreshConfig() {
        val box = configBox ?: return
        box.removeAllViews()
        if (!scuf.ready && cfg.isEmpty()) {
            box.addView(body("Connecte la manette : sa configuration s'affichera automatiquement ici."))
            return
        }
        val pr = scufProfile
        box.addView(body("Profil actif lu : ${pr + 1}" +
            (scufBattery?.let { "   •   Batterie : $it %" } ?: "") +
            (scufSerial?.let { "\nN° de série : $it" } ?: "")))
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

    private fun stickPoints(side: Int): List<Pair<Int, Int>> = adapterRaideur(stickBase(side), "stick", side)

    /** Forme du stick sans adaptation à la raideur. */
    private fun stickBase(side: Int): List<Pair<Int, Int>> {
        val curve = Curve.values()[stickType[side]]
        val pts = mutableListOf(0 to 0)
        var prev = 0
        for (x in 10..90 step 10) {
            var y = (curveValue(x / 100f, stickDz[side], stickSens[side], curve) * 100).toInt().coerceIn(0, 100)
            if (y < prev) y = prev
            prev = y
            pts.add(x to y)
        }
        pts.add(100 to 100)
        return pts
    }

    /** Adapte une forme de préréglage à la raideur réglée du côté (Réglable, Très raide, Ultra raide) : la raideur agit d'abord, puis la forme. */
    private fun adapterRaideur(pts: List<Pair<Int, Int>>, kind: String, side: Int): List<Pair<Int, Int>> {
        val raide = courbePerso(scufProfile, kind, side) ?: return pts
        return CurvePoints.even(CurvePoints.compose(raide, pts))
    }

    private val trigMode = intArrayOf(0, 0)
    private val trigStart = intArrayOf(0, 0)
    private val trigEnd = intArrayOf(100, 100)
    private val TRIG_MODES = arrayOf("Linéaire", "Course courte (100 % à mi-course)", "Instantanée (hair trigger)", "Progressive (précise au début)")
    // Modes de gâchette puis mêmes formes que les sticks (indices >= TRIG_MODES.size)
    private val TRIG_ALL: List<String> = TRIG_MODES.toList() + Curve.values().map { "Forme : " + it.label }

    private fun triggerPoints(side: Int): List<Pair<Int, Int>> = adapterRaideur(triggerBase(side), "trig", side)

    /** Forme de la gâchette sans adaptation à la raideur. */
    private fun triggerBase(side: Int): List<Pair<Int, Int>> {
        val pts = mutableListOf(0 to 0)
        var prev = 0
        for (x in 10..90 step 10) {
            val start = trigStart[side]; val end = trigEnd[side].coerceAtLeast(start + 10)
            val n = ((x - start).toFloat() / (end - start)).coerceIn(0f, 1f)
            val mode = trigMode[side]
            val v = if (mode >= TRIG_MODES.size) Curve.values()[mode - TRIG_MODES.size].apply(n) else when (mode) {
                1 -> (n * 2f).coerceAtMost(1f)
                2 -> if (x > start) 1f else 0f
                3 -> n * n
                else -> n
            }
            var y = (v * 100).toInt().coerceIn(0, 100)
            if (y < prev) y = prev
            prev = y
            pts.add(x to y)
        }
        pts.add(100 to 100)
        return pts
    }

    private fun writeTriggerCurve(side: Int, pts: List<Pair<Int, Int>>) {
        val args = mutableListOf(scufProfile, side, pts.size)
        pts.forEach { args.add(it.first); args.add(it.second) }
        scuf.send(ScufProtocol.read(0x66, *args.toIntArray()))
        scuf.send(ScufProtocol.read(0x65, scufProfile, side))
    }

    /** Course courte : 100 % atteint à mi-course. Course longue : course complète linéaire. */
    private fun travelPoints(short: Boolean): List<Pair<Int, Int>> =
        (0..100 step 10).map { x -> x to (if (short) (x * 2).coerceAtMost(100) else x) }

    /** Reconnaît la course à partir de la courbe enregistrée : 0 = longue, 1 = courte, 2 = personnalisée, -1 = inconnue. */
    private fun travelType(pts: List<Pair<Int, Int>>?): Int {
        if (pts == null || pts.size != 11) return -1
        if (pts.all { (x, y) -> Math.abs(y - x) <= 3 }) return 0
        val atteint = pts.firstOrNull { it.second >= 98 }?.first ?: 100
        val croissante = pts.zipWithNext().all { (a, b) -> b.second >= a.second }
        return if (croissante && atteint <= 60) 1 else 2
    }

    private fun buildTriggerTravel() {
        val views = mutableListOf<View>(
            title("Course des gâchettes"),
            body("Course courte : la gâchette donne 100 % à mi-course (tir plus rapide). Course longue : toute la course est utilisée (conduite, précision).\n" +
                "Pour un vrai déclic instantané, utilise aussi l'interrupteur de gâchette au dos de la manette.")
        )
        for (side in 0..1) {
            val nom = if (side == 0) "L2" else "R2"
            val pts = points(cfg[cfgKey(0x65, scufProfile, side)])
            val type = travelType(pts)
            views.add(label("Gâchette $nom — course détectée : " + when (type) {
                1 -> "courte"; 0 -> "longue"; 2 -> "personnalisée"; else -> "pas encore lue"
            }))
            views.add(switchRow("Course courte", type == 1) { on ->
                if (!scuf.ready) { toast("Connecte d'abord la manette"); return@switchRow }
                writeTriggerCurve(side, travelPoints(on))
                toast("$nom : course ${if (on) "courte" else "longue"}")
            })
        }
        views.add(body("Interrupteur activé = course courte, désactivé = course longue."))
        content.addView(card(*views.toTypedArray()))
    }

    private fun buildTriggerEditors() {
        for (side in 0..1) {
            val nom = if (side == 0) "L2" else "R2"
            val preview = PointsView(this)
            val txt = body("")
            fun upd() { val p = triggerPoints(side); preview.set(p); txt.text = "Points : " + p.joinToString(" ") { "${it.first}→${it.second}" } }
            upd()
            content.addView(card(
                title("Régler la gâchette $nom"),
                preview, txt,
                label("Comportement"),
                spinner(TRIG_ALL, trigMode[side]) { trigMode[side] = it; upd() },
                slider("Début de course (zone morte)", 0, 60, trigStart[side], "%") { trigStart[side] = it; upd() },
                slider("Fin de course (100 % atteint à)", 1, 100, trigEnd[side], "%") { trigEnd[side] = it; upd() },
                button("Écrire dans la manette (profil ${scufProfile + 1})") {
                    if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
                    val pts = triggerPoints(side)
                    AlertDialog.Builder(this)
                        .setMessage("Écrire cette courbe pour la gâchette $nom dans le profil ${scufProfile + 1} ?")
                        .setPositiveButton("Écrire") { _, _ -> writeTriggerCurve(side, pts) }
                        .setNegativeButton("Annuler", null).show()
                }
            ))
        }
    }

    private fun buildStickEditors() {
        for (side in 0..1) {
            val nom = if (side == 0) "gauche" else "droit"
            val preview = PointsView(this)
            val txt = body("")
            fun upd() { val p = stickPoints(side); preview.set(p); txt.text = "Points : " + p.joinToString(" ") { "${it.first}→${it.second}" } }
            upd()
            content.addView(card(
                title("Régler le stick $nom"),
                preview, txt,
                label("Type de courbe"),
                spinner(Curve.values().map { it.label }, stickType[side]) { stickType[side] = it; upd() },
                slider("Zone morte", 0, 30, stickDz[side], "%") { stickDz[side] = it; upd() },
                slider("Sensibilité", 50, 150, stickSens[side], "%") { stickSens[side] = it; upd() },
                button("Écrire dans la manette (profil ${scufProfile + 1})") {
                    if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
                    val pts = stickPoints(side)
                    AlertDialog.Builder(this)
                        .setMessage("Écrire cette courbe pour le stick $nom dans le profil ${scufProfile + 1} ?")
                        .setPositiveButton("Écrire") { _, _ ->
                            val args = mutableListOf(scufProfile, side, pts.size)
                            pts.forEach { args.add(it.first); args.add(it.second) }
                            scuf.send(ScufProtocol.read(0x64, *args.toIntArray()))
                            scuf.send(ScufProtocol.read(0x63, scufProfile, side))
                        }
                        .setNegativeButton("Annuler", null).show()
                }
            ))
        }
    }


    // ----- Analyse de ton jeu : enregistre l'usage des sticks et gâchettes, puis règle les courbes (calcul sur le téléphone, sans internet) -----
    private var analyseMode = 0 // 0 arrêté, 1 jeu, 2 repos
    private val analyseMag = Array(4) { ArrayList<Float>() }   // 0 stick G, 1 stick D, 2 L2, 3 R2
    private val analyseRepos = Array(2) { ArrayList<Float>() }
    private var analyseTexte: TextView? = null
    private val NOMS_ANALYSE = listOf("Stick gauche", "Stick droit", "Gâchette L2", "Gâchette R2")

    private fun analyseEchantillon(ev: MotionEvent) {
        val xs = listOf(MotionEvent.AXIS_X to MotionEvent.AXIS_Y, MotionEvent.AXIS_Z to MotionEvent.AXIS_RZ)
        for (sd in 0..1) {
            val x = ev.getAxisValue(xs[sd].first); val y = ev.getAxisValue(xs[sd].second)
            val r = minOf(1.5f, Math.sqrt((x * x + y * y).toDouble()).toFloat())
            if (analyseMode == 1) { if (analyseMag[sd].size < 200000) analyseMag[sd].add(r) }
            else if (analyseMode == 2) { if (analyseRepos[sd].size < 20000) analyseRepos[sd].add(r) }
        }
        if (analyseMode == 1) {
            val l = maxOf(ev.getAxisValue(MotionEvent.AXIS_LTRIGGER), ev.getAxisValue(MotionEvent.AXIS_BRAKE))
            val r = maxOf(ev.getAxisValue(MotionEvent.AXIS_RTRIGGER), ev.getAxisValue(MotionEvent.AXIS_GAS))
            if (analyseMag[2].size < 200000) analyseMag[2].add(l.coerceIn(0f, 1.5f))
            if (analyseMag[3].size < 200000) analyseMag[3].add(r.coerceIn(0f, 1.5f))
        }
    }

    /** Niveau conseillé : 300 courbe raide, -300 douce, 0 droite ; null si pas assez de données. */
    private fun analyseConseil(i: Int): Int? {
        val mv = analyseMag[i].filter { it > 0.08f }
        if (mv.size < 100) return null
        val petit = mv.count { it < 0.4f } * 100 / mv.size
        val grand = mv.count { it > 0.85f } * 100 / mv.size
        return when { petit >= 60 -> 300; grand >= 40 -> -300; else -> 0 }
    }

    private fun analyseRapport(): String {
        val sb = StringBuilder()
        for (i in 0..3) {
            sb.append("• ${NOMS_ANALYSE[i]}\n")
            val mv = analyseMag[i].filter { it > 0.08f }
            if (mv.size < 100) sb.append("  Pas assez de mouvements enregistrés (${mv.size}).\n")
            else {
                val petit = mv.count { it < 0.4f } * 100 / mv.size
                val grand = mv.count { it > 0.85f } * 100 / mv.size
                sb.append("  Petits mouvements : $petit %  ·  Fond de course : $grand %\n")
                sb.append("  Courbe conseillée : " + when (analyseConseil(i)) {
                    300 -> "raide (départ vif)"
                    -300 -> "douce (plus de contrôle)"
                    else -> "droite (rien à changer)"
                } + "\n")
            }
            if (i < 2) {
                val rp = analyseRepos[i]
                if (rp.size >= 50) {
                    val tri = rp.sorted(); val p99 = tri[(tri.size * 0.99).toInt().coerceAtMost(tri.size - 1)]
                    sb.append("  Repos : bouge jusqu'à ${"%.1f".format(p99 * 100)} % → zone intérieure conseillée : environ ${Math.ceil(p99 * 100.0).toInt() + 1} %.\n")
                }
            }
        }
        return sb.toString()
    }

    /** Règle toutes les courbes d'un coup d'après l'analyse ; les côtés sans données prennent la moyenne des autres du même type. */
    private fun analyseToutRegler() {
        if (!layersReady()) return
        val brut = (0..3).map { analyseConseil(it) }
        if (brut.all { it == null }) { toast("Enregistre d'abord ton jeu (quelques minutes)"); return }
        val ed = getSharedPreferences("etat", MODE_PRIVATE).edit()
        for (i in 0..3) {
            val kind = if (i < 2) "stick" else "trig"
            val sd = i % 2
            val t = brut[i] ?: brut[if (i < 2) 1 - i else 5 - i] ?: 0
            ed.putInt("courbeInt_${scufProfile}_${kind}_$sd", t)
            ed.putBoolean("tresRaide_${scufProfile}_${kind}_$sd", false).putBoolean("ultraRaide_${scufProfile}_${kind}_$sd", false)
            ed.putBoolean("neutre_${scufProfile}_${kind}_courbe_$sd", false)
        }
        ed.apply()
        applyLayers()
        toast("Courbes des 2 sticks et des 2 gâchettes réglées")
    }

    private fun analyseCard(): View {
        val txt = body(if (analyseMag.all { it.isEmpty() }) "Aucune donnée" else analyseRapport()).apply { textSize = 14f }
        analyseTexte = txt
        val tick = object : Runnable { override fun run() {
            if (analyseMode == 0) return
            analyseTexte?.text = (if (analyseMode == 1) "Enregistrement du jeu… ${analyseMag[0].size} échantillons\n\n" else "Mesure du repos : ne touche pas les sticks… ${analyseRepos[0].size}\n\n") + analyseRapport()
            main.postDelayed(this, 500)
        } }
        return card(title("🧠 Réglage automatique des courbes"),
            body("Branche la manette au téléphone (USB OTG ou Bluetooth), lance l'enregistrement, puis joue quelques minutes avec les sticks et les gâchettes. L'appli règle ensuite d'un seul geste la courbe des 2 sticks et des 2 gâchettes. Calcul sur le téléphone : pas d'internet. Ce sont des règles statistiques, pas une vraie IA ; tu peux les corriger après."),
            button(if (analyseMode == 1) "Arrêter l'enregistrement" else "1. Enregistrer mon jeu") {
                if (analyseMode == 1) analyseMode = 0 else { analyseMode = 1; main.post(tick) }
                rebuildKeepScroll()
            },
            button(if (analyseMode == 2) "Arrêter la mesure du repos" else "2. Mesurer le repos (facultatif, mains lâchées)") {
                if (analyseMode == 2) analyseMode = 0 else { analyseRepos.forEach { it.clear() }; analyseMode = 2; main.post(tick) }
                rebuildKeepScroll()
            },
            txt,
            button("✔ Régler toutes les courbes automatiquement") { analyseMode = 0; analyseToutRegler() },
            button("Effacer l'analyse") { analyseMode = 0; analyseMag.forEach { it.clear() }; analyseRepos.forEach { it.clear() }; txt.text = "Aucune donnée" })
    }


    // ----- Assistant IA par copier-coller : marche avec n'importe quelle IA (Xiaomi HyperOS IA, Gemini, ChatGPT…), sans clé ni internet dans l'appli -----
    private var iaSouhait = ""
    private var iaProposition: JSONObject? = null
    private var iaTexte: TextView? = null

    private fun versTCourbe(c: Int) = Integer.signum(c) * Math.round(Math.pow(Math.abs(c) / 100.0, 2.0) * 1000.0).toInt()

    /** Les réglages d'un jeu ou de l'IA s'ajoutent aux modes déjà actifs (Boost, sensibilité, course, hauteur, anneaux…) : on ne coupe plus rien. */
    private fun forcerReglages(pr: Int) {
        // volontairement vide : les modes actifs restent actifs
    }

    private fun iaDemande(): String {
        val pr = scufProfile
        val noms = listOf("Stick gauche", "Stick droit", "Gâchette L2", "Gâchette R2")
        val actuel = StringBuilder()
        for (i in 0..3) {
            val kind = if (i < 2) "stick" else "trig"; val sd = i % 2; val code = if (i < 2) 0x11 else 0x15
            val c = courbeIntensite(pr, kind, sd)
            val curseur = Integer.signum(c) * Math.round(Math.sqrt(Math.abs(c) / 1000.0) * 100.0).toInt()
            actuel.append("- ${noms[i]} : courbe $curseur, zone intérieure ${zone16(code, sd, 0)} %, zone extérieure ${zone16(code, sd, 2)} %\n")
        }
        return """Tu règles une manette SCUF (PS5) avec mon appli. Voici ce que je veux : "${iaSouhait.ifBlank { "des réglages équilibrés" }}".

Réglages actuels :
$actuel
Règles de la manette (à respecter) :
- courbe : nombre entier de -500 à 500. 0 = courbe droite, positif = plus raide (petits mouvements plus forts, départ vif), négatif = plus douce. 100 est déjà très raide, 300 extrême.
- zone_int (zone morte intérieure, en %) : entier de 0 à 30 pour un stick, de 0 à 15 pour une gâchette. Trop bas = le stick qui dérive bouge tout seul.
- anti_derive : true ou false (sticks seulement).
- preset : numéro du préréglage de courbe à sélectionner, ou -1 pour ne rien choisir. Pour les sticks, un numéro de la liste « sensibilité » ; pour les gâchettes, un numéro de la liste « course ».
Liste sensibilité (sticks) :
${SENSIBILITES.mapIndexed { i, x -> "$i = ${x.first}" }.joinToString("\n")}
Liste course (gâchettes) :
${COURSES.mapIndexed { i, x -> "$i = ${x.first}" }.joinToString("\n")}
- type : le type de courbe, adapté au jeu. "reglable" = la courbe est donnée par le nombre "courbe" (jeux de course, simulation, précision). "tres_raide" = réponse quasi immédiate, démarre à 25 % (jeux de tir ou très nerveux). "ultra_raide" = encore plus immédiat, démarre à 60 % (compétitif extrême, à éviter si le stick dérive). Choisis un type par stick et par gâchette.

Réponds UNIQUEMENT avec ce JSON, sans texte autour ni balises :
{"sticks":[{"preset":-1,"type":"reglable","courbe":0,"zone_int":0,"anti_derive":true},{"preset":-1,"type":"reglable","courbe":0,"zone_int":0,"anti_derive":true}],"gachettes":[{"preset":-1,"type":"reglable","courbe":0,"zone_int":0},{"preset":-1,"type":"reglable","courbe":0,"zone_int":0}],"explication":"une ou deux phrases en français"}
Premier élément = gauche, deuxième = droit (L2 puis R2 pour les gâchettes)."""
    }

    private fun iaLire(reponse: String) {
        val a = reponse.indexOf('{'); val b = reponse.lastIndexOf('}')
        val t = iaTexte
        if (a < 0 || b <= a) { t?.text = "Je ne trouve pas de réglages dans ce texte. Colle la réponse complète de l'IA."; return }
        try {
            val j = JSONObject(reponse.substring(a, b + 1))
            val st = j.getJSONArray("sticks"); val ga = j.getJSONArray("gachettes")
            val out = JSONObject()
            val sticks = org.json.JSONArray(); val gach = org.json.JSONArray()
            val noms = listOf("Stick gauche", "Stick droit", "Gâchette L2", "Gâchette R2")
            val resume = StringBuilder()
            for (i in 0..3) {
                val o = (if (i < 2) st else ga).getJSONObject(i % 2)
                val courbe = o.getInt("courbe").coerceIn(-500, 500)
                val zone = o.getInt("zone_int").coerceIn(0, if (i < 2) 30 else 15)
                val anti = i < 2 && o.optBoolean("anti_derive", true)
                val type = o.optString("type", "reglable").let { if (it in listOf("reglable", "tres_raide", "ultra_raide")) it else "reglable" }
                val r = JSONObject().put("courbe", courbe).put("zone", zone).put("anti", anti).put("type", type)
                    .put("preset", o.optInt("preset", -1).let { v -> if (v in 0 until (if (i < 2) SENSIBILITES.size else COURSES.size)) v else -1 })
                (if (i < 2) sticks else gach).put(r)
                resume.append("• ${noms[i]} : " + r.getInt("preset").let { v -> if (v >= 0) "préréglage « " + (if (i < 2) SENSIBILITES[v].first else COURSES[v].first) + " », " else "" } + "courbe ${type.replace('_', ' ')} $courbe, zone intérieure $zone %" + (if (i < 2) ", anti-dérive " + (if (anti) "oui" else "non") else "") + "\n")
            }
            out.put("sticks", sticks).put("gachettes", gach)
            iaProposition = out
            t?.text = "Proposition de l'IA (valeurs vérifiées) :\n$resume" + j.optString("explication", "").let { if (it.isNotBlank()) "\n$it\n" else "" } + "\nAppuie sur « Appliquer » pour l'envoyer à la manette."
        } catch (e: Exception) {
            iaProposition = null
            t?.text = "Réponse non reconnue (${e.message}). Demande à l'IA de répondre seulement avec le JSON demandé."
        }
    }

    private fun iaAppliquer() {
        val prop = iaProposition ?: run { toast("Rien à appliquer"); return }
        if (!layersReady()) return
        val pr = scufProfile
        forcerReglages(pr)
        val ed = getSharedPreferences("etat", MODE_PRIVATE).edit()
        val zones = ArrayList<Triple<Int, Int, Int>>()
        for (i in 0..3) {
            val o = (if (i < 2) prop.getJSONArray("sticks") else prop.getJSONArray("gachettes")).getJSONObject(i % 2)
            val kind = if (i < 2) "stick" else "trig"; val sd = i % 2
            ed.putInt("courbeInt_${pr}_${kind}_$sd", versTCourbe(o.getInt("courbe")))
            val type = o.optString("type", "reglable")
            val pre = o.optInt("preset", -1)
            if (pre >= 0) {
                if (i < 2) ed.putInt("sens_${pr}_$sd", pre) else ed.putInt("course_${pr}_$sd", COURSES[pre].second)
            }
            ed.putBoolean("tresRaide_${pr}_${kind}_$sd", type == "tres_raide").putBoolean("ultraRaide_${pr}_${kind}_$sd", type == "ultra_raide")
            ed.putBoolean("neutre_${pr}_${kind}_courbe_$sd", false).putBoolean("neutre_${pr}_${kind}_zones_$sd", false)
            zones.add(Triple(if (i < 2) 0x11 else 0x15, sd, o.getInt("zone")))
        }
        ed.apply()
        applyLayers()
        main.postDelayed({
            for ((code, sd, z) in zones) ecrireZone16(code, sd, 0, z)
            for (sd in 0..1) {
                val anti = prop.getJSONArray("sticks").getJSONObject(sd).getBoolean("anti")
                getSharedPreferences("etat", MODE_PRIVATE).edit().putBoolean("neutre_${pr}_stick_anti_$sd", false).apply()
                writeAdv(0x13, sd) { it[3] = if (anti) 1 else 0; if (anti && it[4].toInt() == 0) it[4] = 1 }
            }
            toast("Réglages de l'IA envoyés")
        }, 1800)
        main.postDelayed({ verifierZones(zones, prop) }, 4500)
    }

    /** Appelle Gemini (clé gratuite AI Studio). Essaie plusieurs noms de modèles car ils changent souvent. */
    private fun iaGemini(cle: String, demande: String, fin: (String?, String) -> Unit) {
        Thread {
            val modeles = listOf("gemini-flash-latest", "gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite", "gemini-2.5-flash")
            var dernier = "Aucune réponse"
            for (modele in modeles) {
                try {
                    val url = java.net.URL("https://generativelanguage.googleapis.com/v1beta/models/$modele:generateContent")
                    val c = url.openConnection() as java.net.HttpURLConnection
                    c.requestMethod = "POST"; c.connectTimeout = 15000; c.readTimeout = 60000; c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json"); c.setRequestProperty("x-goog-api-key", cle)
                    val corps = JSONObject()
                        .put("contents", org.json.JSONArray().put(JSONObject().put("parts", org.json.JSONArray().put(JSONObject().put("text", demande)))))
                        .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
                    c.outputStream.use { it.write(corps.toString().toByteArray()) }
                    val code = c.responseCode
                    val texte = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
                    if (code in 200..299) {
                        val rep = JSONObject(texte).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
                        runOnUiThread { fin(rep, "") }
                        return@Thread
                    }
                    val msg = try { JSONObject(texte).getJSONObject("error").getString("message") } catch (e: Exception) { texte.take(200) }
                    dernier = "Erreur $code ($modele) : $msg"
                    if (code == 400 || code == 401 || code == 403 || code == 429) break   // clé refusée ou quota : inutile d'essayer un autre modèle
                } catch (e: Exception) { dernier = "Pas de connexion ou réponse illisible : ${e.message}"; break }
            }
            runOnUiThread { fin(null, dernier) }
        }.start()
    }

    /** Relit les zones et l'anti-dérive après l'application ; ce qui n'a pas été gardé est renvoyé une fois, puis l'écran est rafraîchi. */
    private fun verifierZones(zones: List<Triple<Int, Int, Int>>, prop: JSONObject?) {
        var repris = 0
        for ((code, sd, z) in zones) if (zone16(code, sd, 0) != z) { ecrireZone16(code, sd, 0, z); repris++ }
        if (prop != null) for (sd in 0..1) {
            val voulu = prop.getJSONArray("sticks").getJSONObject(sd).getBoolean("anti")
            if ((advByte(0x13, sd, 3) == 1) != voulu) { writeAdv(0x13, sd) { it[3] = if (voulu) 1 else 0; if (voulu && it[4].toInt() == 0) it[4] = 1 }; repris++ }
        }
        if (repris > 0) toast("$repris réglage(s) renvoyé(s) à la manette")
        main.postDelayed({ rebuildKeepScroll() }, 1800)
    }

    private fun iaCard(): View {
        val champ = { indice: String, lignes: Int -> EditText(this).apply {
            hint = indice; setHintTextColor(MUTED); setTextColor(TEXT); textSize = 14f
            minLines = lignes; gravity = Gravity.TOP or Gravity.START
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = rounded(CHIP, dp(12).toFloat()); setPadding(dp(12), dp(10), dp(12), dp(10))
        } }
        val souhait = champ("Ex. : je joue à Warzone, sticks hauts, visée précise mais départ vif", 2).apply { setText(iaSouhait) }
        val reponse = champ("Colle ici la réponse de l'IA (ou touche « Lire le presse-papiers »)", 3)
        val cleChamp = champ("Clé Gemini gratuite (aistudio.google.com → Get API key)", 1).apply {
            setText(getSharedPreferences("etat", MODE_PRIVATE).getString("iaCle", "") ?: "")
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val t = body(iaProposition?.let { "Une proposition est prête : appuie sur « Appliquer »." } ?: "Aucune proposition pour l'instant.")
        iaTexte = t
        val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
        return card(title("🤖 Assistant IA (avec ton IA Xiaomi)"),
            body("Aucune clé, aucun internet dans l'appli : tu utilises ton IA habituelle (HyperOS IA, Gemini, ChatGPT…). 1) Décris ce que tu veux, 2) copie la demande dans ton IA, 3) colle sa réponse ici, 4) vérifie et applique. L'appli contrôle les valeurs avant d'envoyer à la manette."),
            souhait,
            button("1. Copier la demande pour mon IA") {
                iaSouhait = souhait.text.toString()
                cm.setPrimaryClip(android.content.ClipData.newPlainText("demande", iaDemande()))
                toast("Demande copiée : ouvre ton IA et colle-la")
            },
            button("↗ Envoyer la demande à une appli") {
                iaSouhait = souhait.text.toString()
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, iaDemande()) }, "Envoyer à mon IA"))
            },
            cleChamp,
            button("⚡ Demander à Gemini directement") {
                iaSouhait = souhait.text.toString()
                val cle = cleChamp.text.toString().trim()
                if (cle.isEmpty()) { toast("Colle d'abord ta clé Gemini"); return@button }
                getSharedPreferences("etat", MODE_PRIVATE).edit().putString("iaCle", cle).apply()
                t.text = "Gemini réfléchit…"
                iaGemini(cle, iaDemande()) { rep, err ->
                    if (rep != null) { reponse.setText(rep); iaLire(rep) } else t.text = err
                }
            },
            body("Sinon, méthode manuelle (copier-coller) :"),
            reponse,
            button("2. Lire le presse-papiers et vérifier") {
                val texte = reponse.text.toString().ifBlank { cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString() ?: "" }
                if (reponse.text.isBlank()) reponse.setText(texte)
                iaLire(texte)
            },
            t,
            button("3. Appliquer à la manette") { iaAppliquer() })
    }


    // ----- Préréglages de jeu : un interrupteur applique tous les réglages (valeurs choisies pour le jeu, pas un calcul de l'appli) -----
    private class JeuReglage(val id: String, val nom: String, val emoji: String, val souhait: String, val resume: String,
                             val courbes: IntArray, val zones: IntArray, val sens: IntArray, val course: IntArray)

    private val JEUX_REGLAGE = listOf(
        JeuReglage("fc24", "EA FC 24", "⚽",
            "EA FC 24 sur PS5 : dribble précis, feintes au stick droit, sprint avec R2, défense réactive",
            "Stick gauche (déplacement, dribble) : courbe légèrement vive, zone 8 %. Stick droit (feintes) : courbe 12, zone 6 %. L2 (jockey, tenu) : quart de course, courbe droite, zone 3 %. R2 (sprint) : 10 % de course, départ plus vif, zone 2 %.",
            intArrayOf(20, 12, 0, 60), intArrayOf(8, 6, 3, 2), intArrayOf(2, 1), intArrayOf(4, 3)),
        JeuReglage("f1", "F1 2025", "🏎️",
            "F1 25 (EA Sports) sur PS5 : direction précise et progressive au stick gauche, accélérateur R2 et frein L2 progressifs et bien modulables, passage des rapports au stick droit (haut = rapport supérieur, bas = rétrogradation)",
            "Stick gauche (direction) : progressif en S, courbe très légère, zone 3 % (si tu règles Steering Linearity dans le jeu, passe ce stick en Normale 100 % pour ne pas adoucir deux fois). Stick droit (rapports : haut = monter, bas = rétrograder) : franc, 100 % dès la moitié de la course, zone 10 %. L2 (frein) et R2 (accélérateur) : courbe droite pour doser finement, zone 2 %.",
            intArrayOf(-15, 30, 0, 0), intArrayOf(3, 10, 2, 2), intArrayOf(9, 4), intArrayOf(7, 7)),
        JeuReglage("dav", "Dragon Age: The Veilguard", "🐉",
            "Dragon Age The Veilguard sur PS5 : jeu d'action-RPG, déplacement fluide, caméra souple au stick droit, combats et compétences avec L2 et R2",
            "Stick gauche : sensibilité normale, zone 8 %. Stick droit (caméra) : préréglage progressif en S, courbe douce, zone 8 %. L2 (raccourcis de compétences) et R2 (viser, tirer) : course de 10 %, zone 2 %.",
            intArrayOf(10, -10, 0, 0), intArrayOf(8, 8, 2, 2), intArrayOf(1, 9), intArrayOf(3, 3)),
        JeuReglage("w3", "The Witcher 3: Wild Hunt", "🐺",
            "The Witcher 3 Wild Hunt sur PS5 : déplacement et esquives précis, caméra souple, signes et arbalète avec L2 et R2",
            "Stick gauche : sensibilité normale, zone 10 % (anti-dérive des vieux sticks). Stick droit (caméra) : progressif en S, courbe douce, zone 8 %. L2 (parade, sens de sorceleur) et R2 (signes) : course de 10 %, zone 2 %.",
            intArrayOf(0, -10, 0, 0), intArrayOf(10, 8, 2, 2), intArrayOf(1, 9), intArrayOf(3, 3)),
        JeuReglage("nba2k26", "NBA 2K26", "🏀",
            "NBA 2K26 sur PS5 : dribble réactif au stick gauche, tir précis au stick droit (Shot Stick), sprint avec R2, défense avec L2",
            "Stick gauche (dribble) : préréglage réactif, zone 8 %. Stick droit (Shot Stick) : précision, courbe douce, zone 5 % . À l'activation du jeu, le stick droit prend « Tir ultra précis » : courbe un cran plus douce, aucun changement automatique pendant le tir. R2 (sprint) : course 10 %, L2 (protection, défense) : quart de course, zone 3 %.",
            intArrayOf(20, -10, 0, 40), intArrayOf(8, 5, 3, 3), intArrayOf(2, 0), intArrayOf(4, 3)),
        JeuReglage("swo", "Star Wars Outlaws", "🚀",
            "Star Wars Outlaws sur PS5 : déplacement et couvertures précis, visée fine au stick droit, tir avec R2, visée avec L2",
            "Stick gauche : sensibilité normale, zone 8 %. Stick droit (visée) : visée fine, courbe douce, zone 6 %. L2 (viser) : gâchette longue, R2 (tirer) : quart de course, zone 3 %.",
            intArrayOf(0, -15, 0, 0), intArrayOf(8, 6, 3, 3), intArrayOf(1, 10), intArrayOf(8, 4)),
        JeuReglage("horizon", "Horizon Forbidden West", "🏹",
            "Horizon Forbidden West sur PS5 : visée à l'arc au stick droit précis, L2 pour viser (arc qui se lève dès l'appui), R2 pour tirer en course courte",
            "Stick gauche (déplacement) : sensibilité normale, zone 8 %. Stick droit (visée) : précision, courbe douce, zone 6 %. L2 (viser) : course instantanée, réaction vive, zone 2 %. R2 (tirer) : 5 % de course, zone 1 %.",
            intArrayOf(0, -15, 20, 0), intArrayOf(8, 6, 2, 1), intArrayOf(1, 0), intArrayOf(0, 2)),
        JeuReglage("cp2077", "Cyberpunk 2077", "🌃",
            "Cyberpunk 2077 sur PS5 : déplacement vif au stick gauche, visée précise au stick droit, L2 pour viser (ou freiner en voiture), R2 pour tirer (ou accélérer)",
            "Stick gauche (déplacement, conduite) : sensibilité normale, courbe un peu vive, zone 8 %. Stick droit (visée) : progressif en S, courbe douce, zone 6 %. L2 (viser, freiner) : demi-course, zone 2 %. R2 (tirer, accélérer) : quart de course, zone 2 %.",
            intArrayOf(10, -12, 0, 10), intArrayOf(8, 6, 2, 2), intArrayOf(1, 9), intArrayOf(5, 4))
    )

    /** Objectif de la courbe pour (stick gauche, stick droit) selon le jeu : précis, équilibré ou réactif. */
    private val OBJECTIFS_JEU = mapOf(
        "fc24" to ("reactif" to "equilibre"), "f1" to ("precis" to "reactif"),
        "dav" to ("equilibre" to "precis"), "w3" to ("equilibre" to "precis"),
        "nba2k26" to ("reactif" to "precis"), "swo" to ("equilibre" to "precis"), "horizon" to ("equilibre" to "precis"), "cp2077" to ("equilibre" to "precis"))

    /** Action prédéfinie d'une gâchette : un objectif de courbe (précis, équilibré, réactif) dont découlent les couches de courbe et la course. */
    private class ActionGachette(val id: String, val emoji: String, val nom: String, val objectif: String)

    private val ACTIONS_GACHETTE = listOf(
        ActionGachette("tir", "🔫", "Tir", "reactif"),
        ActionGachette("visee", "🎯", "Visée / zoom", "precis"),
        ActionGachette("accel", "🏎️", "Accélérateur", "equilibre"),
        ActionGachette("frein", "🛑", "Frein", "equilibre"),
        ActionGachette("sprint", "🏃", "Sprint / action", "equilibre"),
        ActionGachette("accelfin", "🏎️", "Accélérateur fin", "precis"),
        ActionGachette("freinfin", "🛑", "Freinage précis", "precis"),
        ActionGachette("accelmax", "🚀", "Accélération à fond", "fond")
    )

    private val gachetteTenue = BooleanArray(2)
    private val gachetteVal = FloatArray(2)
    private var dernierAuto = 0L
    private var dernierSignal = 0L
    private var infoMaj = 0L
    private var dernierChangementGachette = "aucun pour l'instant"
    private var suiviInfo: TextView? = null
    private val actionVoulue = arrayOfNulls<String>(2)
    private val autoPlanifie = Runnable { appliquerVoulues() }
    private val infoTick = object : Runnable {
        override fun run() {
            val t = suiviInfo ?: return
            if (!t.isAttachedToWindow) return
            majInfoSuivi(true)
            main.postDelayed(this, 500)
        }
    }

    private fun heure(): String = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.FRANCE).format(java.util.Date())

    /** Ligne d'état de la carte « Action de chaque gâchette » : valeurs en direct et dernier changement automatique. */
    private fun majInfoSuivi(force: Boolean = false) {
        val t = suiviInfo ?: return
        val now = System.currentTimeMillis()
        if (!force && now - infoMaj < 150) return
        infoMaj = now
        val etat = if (now - dernierSignal < 3000) "signal des gâchettes reçu"
            else "aucun signal des gâchettes : la manette n'est pas connectée à l'appli (Bluetooth)"
        t.text = "L2 ${(gachetteVal[0] * 100).toInt()} % · R2 ${(gachetteVal[1] * 100).toInt()} % — $etat\nDernier changement : $dernierChangementGachette"
    }

    /**
     * Suit L2 et R2 par le flux Bluetooth de l'appli avec la manette (celui des barres de la page Gâchettes).
     * Tenue : l'autre gâchette passe à l'action « quand je tiens » ; lâchée : à l'action « quand je lâche ».
     * Seuils 35 % (tenue) et 10 % (lâchée) pour éviter les rebonds.
     */
    private fun suiviGachettes() {
        for (s in 0..1) {
            val v = gachetteVal[s]
            val tenue = v > 0.35f
            val lachee = v < 0.10f
            val prefs = getSharedPreferences("etat", MODE_PRIVATE)
            val pr = scufProfile
            if (!gachetteTenue[s]) {
                if (!tenue) continue
                gachetteTenue[s] = true
                prefs.getString("tient_${pr}_$s", null)?.let { demanderAction(1 - s, it, "tenue de ${if (s == 0) "L2" else "R2"}") }
                for (st in 0..1) prefs.getString("sTient_${pr}_${s}_$st", null)?.let { demanderStick(st, it, "tenue de ${if (s == 0) "L2" else "R2"}") }
            } else if (lachee) {
                gachetteTenue[s] = false
                prefs.getString("relache_${pr}_$s", null)?.let { demanderAction(1 - s, it, "relâchement de ${if (s == 0) "L2" else "R2"}") }
                for (st in 0..1) prefs.getString("sRelache_${pr}_${s}_$st", null)?.let { rel -> demanderStick(st, regleEncoreTenue(st) ?: rel, "relâchement de ${if (s == 0) "L2" else "R2"}") }
            }
        }
    }

    private val autreStickPousse = BooleanArray(2)

    /** Action qu'un stick garde parce qu'une autre source (L2, R2 ou l'autre stick) est encore tenue ; null si aucune. Évite de revenir à la base alors qu'on tient toujours une autre gâchette. */
    private fun regleEncoreTenue(st: Int): String? {
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val pr = scufProfile
        for (src in 0..1) if (gachetteTenue[src]) prefs.getString("sTient_${pr}_${src}_$st", null)?.let { return it }
        if (autreStickPousse[1 - st]) prefs.getString("sPousse_${pr}_$st", null)?.let { return it }
        return null
    }
    private val autreStickDepuis = LongArray(2)

    /**
     * Suivi du mouvement des sticks : quand un stick est poussé (plus de 50 % pendant 0,3 s) ou revient au repos (moins de 15 % pendant 0,5 s),
     * l'autre stick passe à l'action prévue (réglages sPousse_ et sRepos_ du stick visé). Les seuils et les délais évitent de changer à chaque va-et-vient.
     */
    private fun suiviSticks(amplitude: FloatArray) {
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val pr = scufProfile
        val maintenant = System.currentTimeMillis()
        for (src in 0..1) {
            val cible = 1 - src
            val nom = if (src == 0) "gauche" else "droit"
            val franchi = if (!autreStickPousse[src]) amplitude[src] > 0.5f else amplitude[src] < 0.15f
            if (!franchi) { autreStickDepuis[src] = 0L; continue }
            if (autreStickDepuis[src] == 0L) autreStickDepuis[src] = maintenant
            val delais = delaisSticksMs()
            if (maintenant - autreStickDepuis[src] < (if (autreStickPousse[src]) delais.second else delais.first)) continue
            autreStickDepuis[src] = 0L
            autreStickPousse[src] = !autreStickPousse[src]
            if (autreStickPousse[src]) prefs.getString("sPousse_${pr}_$cible", null)?.let { demanderStick(cible, it, "stick $nom poussé") }
            else prefs.getString("sRepos_${pr}_$cible", null)?.let { rep -> demanderStick(cible, regleEncoreTenue(cible) ?: rep, "stick $nom relâché") }
        }
    }

    // ----- Sticks : actions, réglages par jeu et changement quand une gâchette est tenue ou que l'autre stick est poussé -----
    /** Action d'un stick : son id est l'objectif de la courbe (précis, équilibré, vif) dont découlent les couches de courbe et la forme. */
    private class ActionStick(val id: String, val emoji: String, val nom: String)

    private val ACTIONS_STICK = listOf(ActionStick("precis", "🎯", "Précis"), ActionStick("equilibre", "⚖️", "Équilibré"), ActionStick("reactif", "⚡", "Vif"))

    /** Types de capuchon de stick (concave, dôme, creux) : leurs réglages sont dans REGLAGES_STICKS, avec le type à la place du jeu. */
    private val TYPES_STICK = listOf(
        JeuReglage("concave", "Stick concave", "🕹️", "", "", intArrayOf(), intArrayOf(), intArrayOf(), intArrayOf()),
        JeuReglage("dome", "Stick dôme", "🕹️", "", "", intArrayOf(), intArrayOf(), intArrayOf(), intArrayOf()),
        JeuReglage("creux", "Stick creux", "🕹️", "", "", intArrayOf(), intArrayOf(), intArrayOf(), intArrayOf())
    )

    /** Autre réglage de stick propre à un jeu ; variante prise quand « declencheur » (0 = L2 tenue, 1 = R2 tenue, 2 = l'autre stick poussé) est vrai, base sinon. */
    private class ReglageStick(val jeu: String, val side: Int, val id: String, val nom: String, val base: String, val declencheur: Int? = null, val variante: String? = null, val ajuste: Int = 0, val regles: List<String>? = null)

    /** Sticks qui ne changent jamais d'action tout seuls (le stick droit de F1 25 sert aux rapports) : aucune règle « Quand je… passe à » n'y est écrite. */
    private val STICKS_SANS_REGLES = setOf("f1|1")

    /** Réglages précis qui ne changent jamais d'action tout seuls (« jeu|stick|réglage ») : le tir ultra précis du stick droit de 2K26. */
    private val REGLAGES_SANS_REGLES = setOf("nba2k26|1|tirultra", "nba2k26|1|cap_concave", "nba2k26|1|cap_dome", "nba2k26|1|cap_creux")

    /** Réglage de stick pris d'office à l'activation d'un jeu quand aucun pack ni type de capuchon ne le fixe (« jeu|stick » → réglage) : le tir ultra précis de 2K26. */
    private val STICK_DEFAUT_JEU = mapOf("nba2k26|1" to "tirultra")

    /**
     * Changements automatiques complets d'un jeu pour un stick : l'action quand L2 est tenue, quand R2 est tenue, quand l'autre stick est poussé (relâché : retour à la base du jeu).
     * Ils remplissent tous les menus « Quand je… passe à » à l'activation du jeu. Hypothèses d'après les commandes des jeux, à vérifier en jeu.
     * Déclaré avant REGLAGES_STICKS, qui s'en sert à sa création.
     */
    private val REGLES_DEFAUT: Map<String, List<String>> = mapOf(
        "fc24|0" to listOf("precis", "equilibre", "equilibre"), "fc24|1" to listOf("precis", "reactif", "reactif"),
        "f1|0" to listOf("equilibre", "equilibre", "equilibre"), "f1|1" to listOf("reactif", "reactif", "reactif"),
        "dav|0" to listOf("precis", "reactif", "reactif"), "dav|1" to listOf("precis", "reactif", "equilibre"),
        "w3|0" to listOf("precis", "reactif", "reactif"), "w3|1" to listOf("precis", "reactif", "equilibre"),
        "nba2k26|0" to listOf("equilibre", "reactif", "equilibre"), "nba2k26|1" to listOf("equilibre", "precis", "reactif"),
        "swo|0" to listOf("precis", "equilibre", "reactif"), "swo|1" to listOf("precis", "precis", "equilibre"),
        "horizon|0" to listOf("precis", "equilibre", "reactif"), "horizon|1" to listOf("precis", "precis", "equilibre"),
        "cp2077|0" to listOf("precis", "equilibre", "reactif"), "cp2077|1" to listOf("precis", "precis", "equilibre")
    )

    private fun reglesDefaut(jeu: String, side: Int): List<String> = REGLES_DEFAUT["$jeu|$side"] ?: listOf("equilibre", "equilibre", "equilibre")

    private fun nomStickObj(o: String): String = when (o) { "precis" -> "précis"; "equilibre" -> "équilibré"; else -> "vif" }

    // ----- Capuchon de chaque stick : type (concave, dôme, creux) et hauteur (court, long), choisis dans la carte « Action de chaque stick » -----
    private fun capuchonType(pr: Int, side: Int): String? = getSharedPreferences("etat", MODE_PRIVATE).getString("capType_${pr}_$side", null)
    private fun capuchonHauteur(pr: Int, side: Int): String? = getSharedPreferences("etat", MODE_PRIVATE).getString("capHaut_${pr}_$side", null)

    /**
     * Décalage de la hauteur de la courbe selon la hauteur du stick : un stick court fait un grand mouvement pour un petit geste du pouce, donc courbe plus basse ;
     * un stick long demande plus de débattement, donc courbe plus haute. Appliqué à toutes les courbes de ce stick (hypothèse à vérifier en jeu).
     */
    private fun ajusteHauteur(pr: Int, side: Int): Int = when (capuchonHauteur(pr, side)) { "court" -> -6; "long" -> 6; else -> 0 }

    /** Décalage selon le type : le concave cale le pouce (courbe un peu plus haute), le creux un peu moins, le dôme laisse glisser pour les corrections fines (plus basse). */
    private fun ajusteType(type: String?): Int = when (type) { "concave" -> 4; "creux" -> 2; "dome" -> -4; else -> 0 }

    private fun nomType(type: String?): String = when (type) { "concave" -> "concave"; "dome" -> "dôme"; "creux" -> "creux"; else -> "" }

    /** Préréglage d'un jeu avec son changement automatique (id « auto ») : la base du jeu, et une variante quand L2 / R2 est tenue ou que l'autre stick est poussé. Remplit les menus « Quand je… passe à ». */
    private fun autoJeu(jeu: String, side: Int): ReglageStick {
        val g = reglesDefaut(jeu, side)
        val base = OBJECTIFS_JEU[jeu]?.let { if (side == 0) it.first else it.second } ?: "equilibre"
        return ReglageStick(jeu, side, "auto", "préréglage du jeu avec changements automatiques (L2 : ${nomStickObj(g[0])}, R2 : ${nomStickObj(g[1])}, autre stick : ${nomStickObj(g[2])})", base, null, null, 0, g)
    }

    /** Préréglage d'un jeu pour un type de capuchon (id « cap_concave », « cap_dome » ou « cap_creux ») : objectif et variante propres au jeu, décalage de courbe propre au type. */
    private fun capJeu(jeu: String, side: Int, type: String, desc: String, base: String, declencheur: Int? = null, variante: String? = null) =
        ReglageStick(jeu, side, "cap_$type", "stick ${nomType(type)} : $desc", base, declencheur, variante, ajusteType(type),
            (0..2).map { d -> if (d == declencheur && variante != null) variante else reglesDefaut(jeu, side)[d] })

    /** Tir ultra précis pour un type de capuchon : courbe un cran plus douce que « Précis » (en plus du décalage du type), aucun changement automatique. */
    private fun capUltra(jeu: String, side: Int, type: String) =
        ReglageStick(jeu, side, "cap_$type", "stick ${nomType(type)} : tir ultra précis, rien ne change pendant le tir", "precis", null, null, ajusteType(type) - 6, null)

    /**
     * Réglage de stick par identifiant : celui de la liste, ou « cap » = le préréglage du jeu adapté au type de capuchon choisi pour ce stick (null tant que le type n'est pas choisi).
     */
    private fun reglageDe(jeuId: String, side: Int, reglageId: String): ReglageStick? {
        REGLAGES_STICKS.firstOrNull { it.jeu == jeuId && it.side == side && it.id == reglageId }?.let { return it }
        if (reglageId != "cap") return null
        val type = capuchonType(scufProfile, side) ?: return null
        REGLAGES_STICKS.firstOrNull { it.jeu == jeuId && it.side == side && it.id == "cap_$type" }?.let { return it }
        val o = OBJECTIFS_JEU[jeuId] ?: return null
        return ReglageStick(jeuId, side, "cap", "adapté à mon stick ${nomType(type)}", if (side == 0) o.first else o.second, null, null, ajusteType(type))
    }

    /** Réglage de stick d'un jeu pour un pack (null = préréglage du jeu) : celui du pack, sinon celui du type de capuchon, sinon les changements automatiques du jeu. */
    private fun reglageStickPack(g: JeuReglage, side: Int, pack: PackJeu?): ReglageStick? {
        val rid0 = (if (side == 0) pack?.sg else pack?.sd).orEmpty()
        val rid = if (rid0.isEmpty()) (if (capuchonType(scufProfile, side) != null) "cap" else (STICK_DEFAUT_JEU["${g.id}|$side"] ?: "auto")) else rid0
        return reglageDe(g.id, side, rid)
    }

    // ----- Valeur d'une règle (menus « Quand je… passe à ») : une action seule (« precis », « tir »…) ou une entrée 🎮 d'un jeu, « jeu:réglage » (« jeu:base » = préréglage du jeu) -----
    /** Ce qu'une règle de stick applique : l'action de base de l'entrée, avec le décalage de courbe de son réglage ; nom = ce qui s'affiche dans « Dernier changement ». */
    private class RegleStick(val action: String, val jeu: JeuReglage?, val reglage: ReglageStick?, val nom: String)

    private fun baseStickDuJeu(jeuId: String, side: Int): String? = OBJECTIFS_JEU[jeuId]?.let { if (side == 0) it.first else it.second }

    private fun regleStickDe(valeur: String, side: Int): RegleStick? {
        ACTIONS_STICK.firstOrNull { it.id == valeur }?.let { return RegleStick(it.id, null, null, it.nom) }
        val rid = valeur.substringAfter(":", "")
        val jeu = (JEUX_REGLAGE + TYPES_STICK).firstOrNull { it.id == valeur.substringBefore(":") } ?: return null
        if (rid.isEmpty()) return null
        if (rid == "base") return baseStickDuJeu(jeu.id, side)?.let { RegleStick(it, jeu, null, "${jeu.nom} — préréglage du jeu") }
        val r = reglageDe(jeu.id, side, rid) ?: return null
        return RegleStick(r.base, jeu, r, "${jeu.nom} — ${r.nom}")
    }

    /** Valeur de règle d'une entrée de stick : « jeu:réglage » ; le préréglage d'un jeu et ses changements automatiques sont « jeu:base ». */
    private fun cleStick(jeuId: String, reglage: ReglageStick?): String = "$jeuId:${if (reglage == null || reglage.id == "auto") "base" else reglage.id}"

    /**
     * Entrée 🎮 du jeu qui correspond à une action de stick, pour remplir un menu : le préréglage du jeu si c'est sa base, sinon un réglage du jeu de même base
     * (celui de la source d'abord, puis un réglage simple) ; l'action seule s'il n'y en a pas.
     */
    private fun cleStickPourAction(jeuId: String, side: Int, action: String?, source: Int): String? {
        if (action == null) return null
        if (baseStickDuJeu(jeuId, side) == action) return "$jeuId:base"
        val candidats = REGLAGES_STICKS.filter { it.jeu == jeuId && it.side == side && it.base == action && !it.id.startsWith("auto") && !it.id.startsWith("cap_") }
        val r = candidats.firstOrNull { it.declencheur == source } ?: candidats.firstOrNull { it.declencheur == null } ?: candidats.firstOrNull()
        return if (r != null) "$jeuId:${r.id}" else action
    }

    /** Ce qu'une règle de gâchette applique : l'action de base de l'entrée 🎮 (ou l'action seule). */
    private class RegleGachette(val action: String, val jeu: JeuReglage?, val reglage: ReglageGachette?, val nom: String)

    private fun regleGachetteDe(valeur: String, cible: Int): RegleGachette? {
        ACTIONS_GACHETTE.firstOrNull { it.id == valeur }?.let { return RegleGachette(it.id, null, null, nomAction(cible, it)) }
        val rid = valeur.substringAfter(":", "")
        val jeu = JEUX_REGLAGE.firstOrNull { it.id == valeur.substringBefore(":") } ?: return null
        if (rid.isEmpty()) return null
        if (rid == "base") return reglagesOrigine(jeu)["act$cible"]?.let { RegleGachette(it, jeu, null, "${jeu.nom} — préréglage du jeu") }
        val r = REGLAGES_GACHETTES.firstOrNull { it.jeu == jeu.id && it.side == cible && it.id == rid } ?: return null
        return RegleGachette(r.base, jeu, r, "${jeu.nom} — ${r.nom}")
    }

    /** Entrée 🎮 du jeu qui correspond à une action de gâchette : le préréglage du jeu si c'est sa base, sinon un réglage du jeu de même base ; l'action seule s'il n'y en a pas. */
    private fun cleGachettePourAction(jeu: JeuReglage, cible: Int, action: String?): String? {
        if (action == null) return null
        if (reglagesOrigine(jeu)["act$cible"] == action) return "${jeu.id}:base"
        val candidats = REGLAGES_GACHETTES.filter { it.jeu == jeu.id && it.side == cible && it.base == action }
        return (candidats.firstOrNull { it.variante == null } ?: candidats.firstOrNull())?.let { "${jeu.id}:${it.id}" } ?: action
    }

    /** Remplit tout de suite les menus « Quand je… passe à » des sticks pour un jeu et un pack : préférences seulement, sans attendre la lecture de la manette. */
    private fun remplirReglesSticks(g: JeuReglage, pack: PackJeu?) {
        val pr = scufProfile
        val ed = getSharedPreferences("etat", MODE_PRIVATE).edit()
        for (side in 0..1) {
            val r = reglageStickPack(g, side, pack)
            ed.putString("reglageStick_${pr}_$side", g.id + (r?.let { ":" + it.id } ?: ""))
            ecrireReglesStick(ed, pr, side, g.id, r, true)
        }
        ed.apply()
    }

    /**
     * Écrit les règles d'un stick (menus « Quand je… passe à ») : une action par source (L2, R2, l'autre stick), relâchée = retour à la base du réglage.
     * « completer » remplit les sources que le réglage ne prévoit pas avec les changements automatiques du jeu : aucun menu ne reste à « Rien » à l'activation d'un jeu.
     */
    private fun ecrireReglesStick(ed: android.content.SharedPreferences.Editor, pr: Int, side: Int, jeuId: String, reglage: ReglageStick?, completer: Boolean) {
        // Stick sans règles (ex. les rapports de F1) : les menus « Quand je… passe à » sont vidés
        if ("$jeuId|$side" in STICKS_SANS_REGLES || (reglage != null && "$jeuId|$side|${reglage.id}" in REGLAGES_SANS_REGLES)) {
            for (src in 0..1) ed.remove("sTient_${pr}_${src}_$side").remove("sRelache_${pr}_${src}_$side")
            ed.remove("sPousse_${pr}_$side").remove("sRepos_${pr}_$side")
            return
        }
        val rg = reglage?.regles
        val defaut = if (completer && reglage != null && REGLES_DEFAUT.containsKey("$jeuId|$side")) reglesDefaut(jeuId, side) else null
        fun varianteDe(src: Int): String? = (rg?.getOrNull(src) ?: (if (reglage != null && reglage.declencheur == src) reglage.variante else null) ?: defaut?.getOrNull(src))
            ?.let { cleStickPourAction(jeuId, side, it, src) }
        // Relâché : retour à l'entrée elle-même (son décalage de courbe est gardé)
        val retour = reglage?.let { cleStick(jeuId, it) }
        for (src in 0..1) {
            val variante = varianteDe(src)
            val kT = "sTient_${pr}_${src}_$side"; val kR = "sRelache_${pr}_${src}_$side"
            if (variante != null) ed.putString(kT, variante).putString(kR, retour) else ed.remove(kT).remove(kR)
        }
        // Déclencheur « l'autre stick poussé » : la variante quand il est poussé, l'entrée elle-même quand il est relâché
        val kP = "sPousse_${pr}_$side"; val kRe = "sRepos_${pr}_$side"
        val varP = varianteDe(2)
        if (varP != null) ed.putString(kP, varP).putString(kRe, retour) else ed.remove(kP).remove(kRe)
    }

    /** Le premier réglage de chaque stick vient du préréglage du jeu (OBJECTIFS_JEU) ; ceux-ci sont d'autres façons de jouer (hypothèses d'après les commandes des jeux, à vérifier en jeu). */
    private val REGLAGES_STICKS_BASE = listOf(
        ReglageStick("fc24", 0, "dribble", "Dribble fin, vif au sprint (R2)", "precis", 1, "reactif"),
        ReglageStick("fc24", 0, "defense", "Défense contrôlée, précise en jockey (L2)", "equilibre", 0, "precis"),
        ReglageStick("fc24", 1, "feintes", "Feintes vives", "reactif"),
        ReglageStick("fc24", 1, "fines", "Feintes précises", "precis"),
        ReglageStick("f1", 0, "freinage", "Direction équilibrée, précise au freinage (L2)", "equilibre", 0, "precis"),
        ReglageStick("f1", 0, "vive", "Direction vive (circuit sinueux)", "reactif"),
        ReglageStick("f1", 1, "vive", "Passage des rapports franc (haut = monter, bas = rétrograder)", "reactif"),
        ReglageStick("f1", 1, "douce", "Passage des rapports sans faux départ (poussée plus nette)", "equilibre"),
        ReglageStick("dav", 0, "vif", "Déplacement vif (esquive)", "reactif"),
        ReglageStick("dav", 0, "furtif", "Déplacement précis (furtivité)", "precis"),
        ReglageStick("dav", 1, "visee", "Caméra équilibrée, précise en visée (R2)", "equilibre", 1, "precis"),
        ReglageStick("dav", 1, "vive", "Caméra vive", "reactif"),
        ReglageStick("w3", 0, "vif", "Déplacement vif (esquive, roulade)", "reactif"),
        ReglageStick("w3", 0, "precis", "Déplacement précis (corniches)", "precis"),
        ReglageStick("w3", 1, "signe", "Caméra équilibrée, précise en signe (R2)", "equilibre", 1, "precis"),
        ReglageStick("w3", 1, "vive", "Caméra vive (combat)", "reactif"),
        ReglageStick("nba2k26", 0, "dribble", "Dribble équilibré, vif au sprint (R2)", "equilibre", 1, "reactif"),
        ReglageStick("nba2k26", 0, "defense", "Défense équilibrée, vive en intense (L2)", "equilibre", 0, "reactif"),
        ReglageStick("nba2k26", 1, "equilibre", "Tir / feinte équilibré", "equilibre"),
        ReglageStick("nba2k26", 1, "vif", "Tir / feinte vif", "reactif"),
        ReglageStick("nba2k26", 1, "tirultra", "Tir ultra précis (courbe plus douce, rien ne change pendant le tir)", "precis", ajuste = -6),
        ReglageStick("swo", 0, "vif", "Déplacement vif (esquive)", "reactif"),
        ReglageStick("swo", 0, "furtif", "Déplacement précis (furtivité)", "precis"),
        ReglageStick("swo", 1, "vise", "Caméra équilibrée, précise en visée (L2)", "equilibre", 0, "precis"),
        ReglageStick("swo", 1, "vive", "Caméra vive (combat rapproché)", "reactif"),
        ReglageStick("horizon", 0, "vif", "Déplacement vif (esquive)", "reactif"),
        ReglageStick("horizon", 0, "furtif", "Déplacement précis (approche furtive)", "precis"),
        ReglageStick("horizon", 1, "arc", "Caméra équilibrée, précise à l'arc (L2)", "equilibre", 0, "precis"),
        ReglageStick("horizon", 1, "vive", "Caméra vive (machines rapides)", "reactif"),
        // Autres façons de jouer : chaque stick change selon L2 ou R2 tenue (variante), puis revient à sa base quand elle est lâchée
        ReglageStick("fc24", 0, "vifjockey", "Course vive, fine en jockey (L2)", "reactif", 0, "precis"),
        ReglageStick("fc24", 0, "equisprint", "Contrôle équilibré, vif au sprint (R2)", "equilibre", 1, "reactif"),
        ReglageStick("fc24", 1, "vifjockey", "Feintes vives, fines en jockey (L2)", "reactif", 0, "precis"),
        ReglageStick("fc24", 1, "equisprint", "Feintes équilibrées, vives au sprint (R2)", "equilibre", 1, "reactif"),
        ReglageStick("f1", 0, "vifbrake", "Direction vive, précise au freinage (L2)", "reactif", 0, "precis"),
        ReglageStick("f1", 0, "precisaccel", "Direction précise, plus vive à l'accélération (R2)", "precis", 1, "equilibre"),
        ReglageStick("dav", 0, "vifvisee", "Déplacement vif, précis en visée (R2)", "reactif", 1, "precis"),
        ReglageStick("dav", 0, "equivisee", "Déplacement équilibré, précis en visée (R2)", "equilibre", 1, "precis"),
        ReglageStick("dav", 1, "vifvisee", "Caméra vive, précise en visée (R2)", "reactif", 1, "precis"),
        ReglageStick("dav", 1, "precisecomp", "Caméra précise, équilibrée avec compétences (L2)", "precis", 0, "equilibre"),
        ReglageStick("w3", 0, "vifparade", "Déplacement vif, précis en parade (L2)", "reactif", 0, "precis"),
        ReglageStick("w3", 0, "equisigne", "Déplacement équilibré, précis en signe (R2)", "equilibre", 1, "precis"),
        ReglageStick("w3", 1, "vifparade", "Caméra vive, précise en parade (L2)", "reactif", 0, "precis"),
        ReglageStick("w3", 1, "equiparade", "Caméra équilibrée, précise en parade (L2)", "equilibre", 0, "precis"),
        ReglageStick("nba2k26", 0, "vifprotec", "Dribble vif, précis en protection (L2)", "reactif", 0, "precis"),
        ReglageStick("nba2k26", 0, "precissprint", "Dribble précis, vif au sprint (R2)", "precis", 1, "reactif"),
        ReglageStick("nba2k26", 1, "precissprint", "Tir précis, vif au sprint (R2)", "precis", 1, "reactif"),
        ReglageStick("nba2k26", 1, "vifprotec", "Feinte vive, précise en protection (L2)", "reactif", 0, "precis"),
        ReglageStick("swo", 0, "vifvisee", "Déplacement vif, précis en visée (L2)", "reactif", 0, "precis"),
        ReglageStick("swo", 0, "equivisee", "Déplacement équilibré, précis en visée (L2)", "equilibre", 0, "precis"),
        ReglageStick("swo", 1, "vifvisee", "Caméra vive, précise en visée (L2)", "reactif", 0, "precis"),
        ReglageStick("swo", 1, "precistir", "Caméra précise, équilibrée au tir (R2)", "precis", 1, "equilibre"),
        ReglageStick("horizon", 0, "vifarc", "Déplacement vif, précis à l'arc (L2)", "reactif", 0, "precis"),
        ReglageStick("horizon", 0, "equiarc", "Déplacement équilibré, précis à l'arc (L2)", "equilibre", 0, "precis"),
        ReglageStick("horizon", 1, "vifarc", "Caméra vive, précise à l'arc (L2)", "reactif", 0, "precis"),
        ReglageStick("horizon", 1, "precistir", "Caméra précise, équilibrée au tir (R2)", "precis", 1, "equilibre"),
        // Changement selon l'autre stick : la variante est prise quand l'autre stick est poussé, la base quand il est relâché
        ReglageStick("fc24", 0, "feintefine", "Dribble vif, précis pendant les feintes (stick droit)", "reactif", 2, "precis"),
        ReglageStick("fc24", 0, "feinteequi", "Course équilibrée, précise pendant les feintes (stick droit)", "equilibre", 2, "precis"),
        ReglageStick("fc24", 1, "feintecourse", "Feintes précises à l'arrêt, vives en course (stick gauche)", "precis", 2, "reactif"),
        ReglageStick("fc24", 1, "feintecourseq", "Feintes équilibrées à l'arrêt, vives en course (stick gauche)", "equilibre", 2, "reactif"),
        ReglageStick("f1", 0, "regard", "Direction équilibrée, précise pendant un passage de rapport (stick droit poussé)", "equilibre", 2, "precis"),
        ReglageStick("f1", 0, "regardvif", "Direction vive, précise pendant un passage de rapport (stick droit poussé)", "reactif", 2, "precis"),
        ReglageStick("dav", 0, "strafe", "Déplacement équilibré, précis quand je tourne la caméra (stick droit)", "equilibre", 2, "precis"),
        ReglageStick("dav", 0, "strafevif", "Déplacement vif, précis quand je tourne la caméra (stick droit)", "reactif", 2, "precis"),
        ReglageStick("dav", 1, "enmarche", "Caméra vive à l'arrêt, équilibrée en marche (stick gauche)", "reactif", 2, "equilibre"),
        ReglageStick("dav", 1, "enmarcheprec", "Caméra précise à l'arrêt, équilibrée en marche (stick gauche)", "precis", 2, "equilibre"),
        ReglageStick("w3", 0, "combatcam", "Déplacement équilibré, vif quand je tourne la caméra (combat)", "equilibre", 2, "reactif"),
        ReglageStick("w3", 0, "explocam", "Déplacement précis, équilibré quand je tourne la caméra (exploration)", "precis", 2, "equilibre"),
        ReglageStick("w3", 1, "enmarche", "Caméra équilibrée à l'arrêt, vive en déplacement (combat)", "equilibre", 2, "reactif"),
        ReglageStick("w3", 1, "enmarcheprec", "Caméra précise à l'arrêt, équilibrée en déplacement", "precis", 2, "equilibre"),
        ReglageStick("nba2k26", 0, "mouvfin", "Dribble vif, précis pendant les mouvements (stick droit)", "reactif", 2, "precis"),
        ReglageStick("nba2k26", 0, "mouvequi", "Dribble équilibré, précis pendant les mouvements (stick droit)", "equilibre", 2, "precis"),
        ReglageStick("nba2k26", 1, "mouvdrib", "Mouvements précis à l'arrêt, vifs en déplacement (stick gauche)", "precis", 2, "reactif"),
        ReglageStick("nba2k26", 1, "mouvequiv", "Mouvements équilibrés à l'arrêt, vifs en déplacement (stick gauche)", "equilibre", 2, "reactif"),
        ReglageStick("swo", 0, "visecam", "Déplacement vif, précis quand je vise (stick droit)", "reactif", 2, "precis"),
        ReglageStick("swo", 0, "equicam", "Déplacement équilibré, précis quand je vise (stick droit)", "equilibre", 2, "precis"),
        ReglageStick("swo", 1, "marche", "Caméra précise à l'arrêt, vive en déplacement (stick gauche)", "precis", 2, "reactif"),
        ReglageStick("swo", 1, "marcheequi", "Caméra équilibrée à l'arrêt, vive en déplacement (stick gauche)", "equilibre", 2, "reactif"),
        ReglageStick("horizon", 0, "visecam", "Déplacement vif, précis quand je vise (stick droit)", "reactif", 2, "precis"),
        ReglageStick("horizon", 0, "equicam", "Déplacement équilibré, précis quand je vise (stick droit)", "equilibre", 2, "precis"),
        ReglageStick("horizon", 1, "marche", "Caméra précise à l'arrêt, vive en déplacement (stick gauche)", "precis", 2, "reactif"),
        ReglageStick("horizon", 1, "marcheequi", "Caméra équilibrée à l'arrêt, vive en déplacement (stick gauche)", "equilibre", 2, "reactif"),
        // Cyberpunk 2077 : déplacement et conduite au stick gauche, visée et caméra au stick droit (L2 viser ou freiner, R2 tirer ou accélérer)
        ReglageStick("cp2077", 0, "vif", "Déplacement vif (esquive, glissade)", "reactif"),
        ReglageStick("cp2077", 0, "furtif", "Déplacement précis (infiltration)", "precis"),
        ReglageStick("cp2077", 0, "equivisee", "Déplacement et conduite équilibrés, précis en visée ou au freinage (L2)", "equilibre", 0, "precis"),
        ReglageStick("cp2077", 0, "vifvisee", "Déplacement vif, précis en visée (L2)", "reactif", 0, "precis"),
        ReglageStick("cp2077", 0, "equitir", "Déplacement équilibré, précis au tir (R2)", "equilibre", 1, "precis"),
        ReglageStick("cp2077", 0, "visecam", "Déplacement vif, précis quand je vise (stick droit)", "reactif", 2, "precis"),
        ReglageStick("cp2077", 0, "equicam", "Déplacement équilibré, précis quand je vise (stick droit)", "equilibre", 2, "precis"),
        ReglageStick("cp2077", 1, "visee", "Visée équilibrée, précise en visée (L2)", "equilibre", 0, "precis"),
        ReglageStick("cp2077", 1, "vive", "Caméra vive (combat rapproché, shotguns)", "reactif"),
        ReglageStick("cp2077", 1, "fine", "Visée très précise (snipers)", "precis"),
        ReglageStick("cp2077", 1, "vifvisee", "Visée vive, précise en visée (L2)", "reactif", 0, "precis"),
        ReglageStick("cp2077", 1, "precistir", "Visée précise, équilibrée au tir (R2)", "precis", 1, "equilibre"),
        ReglageStick("cp2077", 1, "marche", "Caméra précise à l'arrêt, vive en déplacement (stick gauche)", "precis", 2, "reactif"),
        ReglageStick("cp2077", 1, "marcheequi", "Caméra équilibrée à l'arrêt, vive en déplacement (stick gauche)", "equilibre", 2, "reactif"),
        // Types de capuchon. Concave : pouce centré, mouvements et rotations rapides. Dôme : pouce qui glisse, micro-corrections et visée fine. Creux : pouce bien calé.
        ReglageStick("concave", 0, "mouvvif", "Mouvement vif (pouce centré)", "reactif"),
        ReglageStick("concave", 0, "mouvvise", "Mouvement équilibré, précis en visée (L2)", "equilibre", 0, "precis"),
        ReglageStick("concave", 0, "mouvsprint", "Mouvement équilibré, vif au sprint (R2)", "equilibre", 1, "reactif"),
        ReglageStick("concave", 0, "mouvfin", "Mouvement fin, vif quand le stick droit est poussé", "precis", 2, "reactif"),
        ReglageStick("concave", 1, "visevive", "Visée rapide, précise quand L2 est tenue", "reactif", 0, "precis"),
        ReglageStick("concave", 1, "viseequi", "Visée équilibrée", "equilibre"),
        ReglageStick("concave", 1, "camvive", "Caméra équilibrée, vive en déplacement (stick gauche)", "equilibre", 2, "reactif"),
        ReglageStick("concave", 1, "visetir", "Visée équilibrée, précise au tir (R2)", "equilibre", 1, "precis"),
        ReglageStick("dome", 0, "mouvequi", "Mouvement équilibré", "equilibre"),
        ReglageStick("dome", 0, "mouvdoux", "Mouvement doux et précis", "precis"),
        ReglageStick("dome", 0, "mouvvise", "Mouvement équilibré, précis en visée (L2)", "equilibre", 0, "precis"),
        ReglageStick("dome", 0, "mouvsprint", "Mouvement précis, équilibré au sprint (R2)", "precis", 1, "equilibre"),
        ReglageStick("dome", 1, "visefine", "Visée très précise", "precis"),
        ReglageStick("dome", 1, "visedepl", "Visée précise, équilibrée en déplacement (stick gauche)", "precis", 2, "equilibre"),
        ReglageStick("dome", 1, "viseequi", "Visée équilibrée, précise quand L2 est tenue", "equilibre", 0, "precis"),
        ReglageStick("dome", 1, "virages", "Caméra vive en virage, précise en visée (L2)", "reactif", 0, "precis"),
        ReglageStick("creux", 0, "mouvferme", "Mouvement équilibré, pouce calé", "equilibre"),
        ReglageStick("creux", 0, "mouvvif", "Mouvement vif, pouce calé", "reactif"),
        ReglageStick("creux", 0, "mouvvise", "Mouvement ferme, précis en visée (L2)", "equilibre", 0, "precis"),
        ReglageStick("creux", 0, "mouvsprint", "Mouvement précis, vif au sprint (R2)", "precis", 1, "reactif"),
        ReglageStick("creux", 1, "viseferme", "Visée équilibrée, pouce calé", "equilibre"),
        ReglageStick("creux", 1, "visefine", "Visée précise, équilibrée en déplacement (stick gauche)", "precis", 2, "equilibre"),
        ReglageStick("creux", 1, "visevive", "Visée vive, précise quand L2 est tenue", "reactif", 0, "precis"),
        ReglageStick("creux", 1, "visetir", "Visée équilibrée, vive au tir (R2)", "equilibre", 1, "reactif"),
        // Préréglages par type de capuchon : l'objectif et la variante viennent du jeu, le décalage de courbe du type. Hypothèses à vérifier en jeu.
        capJeu("fc24", 0, "concave", "dribble vif, précis en jockey (L2)", "reactif", 0, "precis"),
        capJeu("fc24", 0, "dome", "dribble équilibré, vif au sprint (R2)", "equilibre", 1, "reactif"),
        capJeu("fc24", 0, "creux", "dribble ferme, précis en jockey (L2)", "equilibre", 0, "precis"),
        capJeu("fc24", 1, "concave", "feintes vives", "reactif"),
        capJeu("fc24", 1, "dome", "feintes fines, équilibrées quand le stick gauche est poussé", "precis", 2, "equilibre"),
        capJeu("fc24", 1, "creux", "feintes équilibrées, vives au sprint (R2)", "equilibre", 1, "reactif"),
        capJeu("f1", 0, "concave", "direction équilibrée, précise à fond sur R2", "equilibre", 1, "precis"),
        capJeu("f1", 0, "dome", "direction très précise", "precis"),
        capJeu("f1", 0, "creux", "direction précise, équilibrée au freinage (L2)", "precis", 0, "equilibre"),
        capJeu("f1", 1, "concave", "rapports francs, pouce centré", "reactif"),
        capJeu("f1", 1, "dome", "rapports francs, pouce qui glisse", "reactif"),
        capJeu("f1", 1, "creux", "rapports francs, pouce bien calé", "reactif"),
        capJeu("dav", 0, "concave", "déplacement vif, équilibré en visée (L2)", "reactif", 0, "equilibre"),
        capJeu("dav", 0, "dome", "déplacement doux, équilibré quand le stick droit est poussé", "precis", 2, "equilibre"),
        capJeu("dav", 0, "creux", "déplacement équilibré, précis en visée (L2)", "equilibre", 0, "precis"),
        capJeu("dav", 1, "concave", "caméra équilibrée, précise en visée (L2)", "equilibre", 0, "precis"),
        capJeu("dav", 1, "dome", "caméra précise, équilibrée en déplacement (stick gauche)", "precis", 2, "equilibre"),
        capJeu("dav", 1, "creux", "caméra précise, vive au combat (R2)", "precis", 1, "reactif"),
        capJeu("w3", 0, "concave", "déplacement vif, précis aux signes (L2)", "reactif", 0, "precis"),
        capJeu("w3", 0, "dome", "déplacement doux, équilibré quand le stick droit est poussé", "precis", 2, "equilibre"),
        capJeu("w3", 0, "creux", "déplacement équilibré, précis aux signes (L2)", "equilibre", 0, "precis"),
        capJeu("w3", 1, "concave", "caméra vive, précise à l'arbalète (L2)", "reactif", 0, "precis"),
        capJeu("w3", 1, "dome", "caméra précise", "precis"),
        capJeu("w3", 1, "creux", "caméra équilibrée, précise à l'arbalète (L2)", "equilibre", 0, "precis"),
        capJeu("nba2k26", 0, "concave", "dribble vif, équilibré en défense (L2)", "reactif", 0, "equilibre"),
        capJeu("nba2k26", 0, "dome", "dribble équilibré, vif au sprint (R2)", "equilibre", 1, "reactif"),
        capJeu("nba2k26", 0, "creux", "dribble précis, vif au sprint (R2)", "precis", 1, "reactif"),
        capUltra("nba2k26", 1, "concave"),
        capUltra("nba2k26", 1, "dome"),
        capUltra("nba2k26", 1, "creux"),
        capJeu("swo", 0, "concave", "déplacement vif, précis en couverture (L2)", "reactif", 0, "precis"),
        capJeu("swo", 0, "dome", "déplacement doux, équilibré au tir (R2)", "precis", 1, "equilibre"),
        capJeu("swo", 0, "creux", "déplacement équilibré, précis en visée (L2)", "equilibre", 0, "precis"),
        capJeu("swo", 1, "concave", "visée vive, précise quand L2 est tenue", "reactif", 0, "precis"),
        capJeu("swo", 1, "dome", "visée fine, équilibrée en déplacement (stick gauche)", "precis", 2, "equilibre"),
        capJeu("swo", 1, "creux", "visée équilibrée, précise quand L2 est tenue", "equilibre", 0, "precis"),
        capJeu("horizon", 0, "concave", "déplacement vif, précis à l'arc (L2)", "reactif", 0, "precis"),
        capJeu("horizon", 0, "dome", "déplacement doux, équilibré quand le stick droit est poussé", "precis", 2, "equilibre"),
        capJeu("horizon", 0, "creux", "déplacement équilibré, précis à l'arc (L2)", "equilibre", 0, "precis"),
        capJeu("horizon", 1, "concave", "visée équilibrée, précise à l'arc (L2)", "equilibre", 0, "precis"),
        capJeu("horizon", 1, "dome", "visée à l'arc très précise", "precis"),
        capJeu("horizon", 1, "creux", "visée précise, équilibrée en course (stick gauche)", "precis", 2, "equilibre"),
        capJeu("cp2077", 0, "concave", "déplacement vif, précis en visée (L2)", "reactif", 0, "precis"),
        capJeu("cp2077", 0, "dome", "déplacement doux, équilibré quand le stick droit est poussé", "precis", 2, "equilibre"),
        capJeu("cp2077", 0, "creux", "déplacement équilibré, précis en visée (L2)", "equilibre", 0, "precis"),
        capJeu("cp2077", 1, "concave", "visée équilibrée, précise en visée (L2)", "equilibre", 0, "precis"),
        capJeu("cp2077", 1, "dome", "visée très précise (snipers)", "precis"),
        capJeu("cp2077", 1, "creux", "visée précise, équilibrée en déplacement (stick gauche)", "precis", 2, "equilibre"),
        // Préréglage du jeu avec changements automatiques (L2, R2, autre stick) : appliqué à l'activation du jeu quand aucun type de capuchon n'est choisi pour le stick
        autoJeu("fc24", 0),
        autoJeu("fc24", 1),
        autoJeu("f1", 0),
        autoJeu("dav", 0),
        autoJeu("dav", 1),
        autoJeu("w3", 0),
        autoJeu("w3", 1),
        autoJeu("nba2k26", 0),
        autoJeu("nba2k26", 1),
        autoJeu("swo", 0),
        autoJeu("swo", 1),
        autoJeu("horizon", 0),
        autoJeu("horizon", 1),
        autoJeu("cp2077", 0),
        autoJeu("cp2077", 1)
    )

    /** Tous les réglages de stick : ceux écrits à la main, puis ceux créés à partir des données de chaque jeu (reglagesSticksPlus), calculés au premier usage. */
    private val REGLAGES_STICKS: List<ReglageStick> by lazy { REGLAGES_STICKS_BASE + reglagesSticksPlus() }

    /** Rôle de chaque stick dans chaque jeu (d'après les noms des réglages), pour nommer les réglages créés. */
    private val ROLES_STICK = mapOf(
        "fc24|0" to "Dribble / déplacement", "fc24|1" to "Feintes", "f1|0" to "Direction", "f1|1" to "Rapports",
        "dav|0" to "Déplacement", "dav|1" to "Caméra", "w3|0" to "Déplacement", "w3|1" to "Caméra",
        "nba2k26|0" to "Dribble / défense", "nba2k26|1" to "Tir / feinte", "swo|0" to "Déplacement", "swo|1" to "Caméra",
        "horizon|0" to "Déplacement", "horizon|1" to "Caméra",
        "cp2077|0" to "Déplacement / conduite", "cp2077|1" to "Visée / caméra"
    )

    private fun plusVifStick(x: String) = if (x == "precis") "equilibre" else "reactif"
    private fun plusFinStick(x: String) = if (x == "reactif") "equilibre" else "precis"

    /**
     * Réglages de stick créés à partir des données déjà là (objectif, changements automatiques et réglages de chaque jeu), pas copiés d'ailleurs : hypothèses à vérifier en jeu.
     * 1. changements automatiques complets plus vifs ou plus fins que ceux du jeu (L2, R2 et l'autre stick tous réglés) ;
     * 2. une variante pour chaque source (L2, R2, autre stick) qui n'en avait pas encore dans ce jeu ;
     * 3. un réglage seul pour chaque objectif (précis, équilibré, vif) qui n'en avait pas.
     */
    private fun reglagesSticksPlus(): List<ReglageStick> {
        val plus = ArrayList<ReglageStick>()
        val sources = listOf("quand L2 est tenue", "quand R2 est tenue", "quand l'autre stick est poussé")
        for (jeu in OBJECTIFS_JEU.keys) for (side in 0..1) {
            val b0 = baseStickDuJeu(jeu, side) ?: continue
            if ("$jeu|$side" in STICKS_SANS_REGLES) continue
            val role = ROLES_STICK["$jeu|$side"] ?: (if (side == 0) "Déplacement" else "Caméra")
            val d = reglesDefaut(jeu, side)
            val propres = REGLAGES_STICKS_BASE.filter { it.jeu == jeu && it.side == side && !it.id.startsWith("cap_") && it.id != "auto" }
            fun automatique(id: String, qualite: String, f: (String) -> String) {
                val regles = d.map(f); val base = f(b0)
                if (base == b0 && regles == d) return
                plus.add(ReglageStick(jeu, side, id, "changements automatiques $qualite (L2 : ${nomStickObj(regles[0])}, R2 : ${nomStickObj(regles[1])}, autre stick : ${nomStickObj(regles[2])})", base, null, null, 0, regles))
            }
            automatique("auto_comp", "plus vifs") { plusVifStick(it) }
            automatique("auto_fin", "plus fins") { plusFinStick(it) }
            for (s in 0..2) {
                if (propres.any { it.declencheur == s }) continue
                val v = d[s].takeIf { it != b0 } ?: (if (b0 == "precis") "equilibre" else "precis")
                plus.add(ReglageStick(jeu, side, "src$s", "$role ${nomStickObj(b0)}, ${nomStickObj(v)} ${sources[s]}", b0, s, v))
            }
            for (x in listOf("precis", "equilibre", "reactif")) {
                if (x == b0 || propres.any { it.declencheur == null && it.base == x }) continue
                plus.add(ReglageStick(jeu, side, "solo_$x", "$role ${nomStickObj(x)}", x))
            }
        }
        return plus
    }

    private val stickVoulu = arrayOfNulls<String>(2)
    private val raisonStick = arrayOfNulls<String>(2)
    private var dernierChangementStick = "aucun pour l'instant"

    /** Demande l'action d'un stick, dans la même file que les gâchettes (une écriture toutes les 2,5 s au plus). */
    private fun demanderStick(side: Int, id: String, raison: String) {
        stickVoulu[side] = id; raisonStick[side] = raison
        appliquerVoulues()
    }

    /**
     * Applique à un stick l'action choisie (précis, équilibré, vif) : couches de courbe, forme et préréglage nommé, puis écrit dans la manette (codes connus seulement).
     * id = null : l'action est détachée, les réglages actuels restent. Un choix explicite peut être le réglage d'un jeu, avec sa variante quand une gâchette est tenue.
     */
    private fun actionStickAppliquer(side: Int, id: String?, essai: Int = 0, raison: String? = null, jeuId: String? = null, reglageId: String? = null, sansEcriture: Boolean = false, completer: Boolean = false) {
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val a = ACTIONS_STICK.firstOrNull { it.id == id }
        if (a == null) { prefs.edit().remove("actionStick_${pr}_$side").remove("valeurStick_${pr}_$side").also { if (raison == null) it.remove("reglageStick_${pr}_$side") }.apply(); return }
        val jeu = (JEUX_REGLAGE + TYPES_STICK).firstOrNull { it.id == jeuId }
        val reglage = if (jeu != null && reglageId != null) reglageDe(jeu.id, side, reglageId) else null
        if (!layersReady(avertir = raison == null)) {
            // layersReady a lancé la lecture de la manette : on réessaie quand elle est finie (3 essais, toutes les 3 s)
            if (scuf.ready && essai < 3) main.postDelayed({ actionStickAppliquer(side, id, essai + 1, raison, jeuId, reglageId, sansEcriture, completer) }, 3000)
            else main.post { rebuildKeepScroll() }
            return
        }
        val (seq, pts) = combinaisonPour(a.id)
        val ajuste = (reglage?.ajuste ?: 0) + ajusteHauteur(pr, side)
        val lettres = listOf("A", "B", "C", "D")
        val ed = prefs.edit()
        for (i in 0..3) {
            val l = lettres[i]
            ed.putInt("curve${l}_${pr}_$side", seq.getOrElse(i) { Curve.LINEAR }.ordinal)
                .putBoolean("curveOn${l}_${pr}_$side", true)
                .putInt("curveH${l}_${pr}_$side", if (i == 0) (hauteurPour(a.id) + ajuste).coerceIn(-20, 20) else 0)
        }
        // Choix explicite : le réglage de jeu est retenu pour ce stick, avec la variante quand une gâchette est tenue
        if (raison == null) {
            if (jeu != null) ed.putString("reglageStick_${pr}_$side", jeu.id + (reglage?.let { ":" + it.id } ?: "")) else ed.remove("reglageStick_${pr}_$side")
            if (jeu != null) {
                ecrireReglesStick(ed, pr, side, jeu.id, reglage, completer)
            }
        }
        val forme = formePour(a.id, side)
        val cote = if (side == 0) "Gauche" else "Droit"
        val nomA = if (jeu != null) (reglage?.nom ?: "préréglage ${jeu.nom} (${a.nom})") else a.nom
        val nom = if (jeu != null && raison == null) (if (reglage != null) "${jeu.nom} — ${reglage.nom} · $cote" else "${jeu.nom} · $cote") else "${a.nom} · $cote"
        ed.putInt("formeStick_${pr}_$side", forme).putString("actionStick_${pr}_$side", a.id).putString("valeurStick_${pr}_$side", if (jeu != null) cleStick(jeu.id, reglage) else a.id)
            .putString("presetNom_${pr}_s$side", nom).putInt("presetForme_$nom", forme).apply()
        saveStickPreset(side, pts)
        val liste = savedPresets(true); liste.removeAll { it.first == nom }
        liste.add(nom to pts); storePresets(true, liste)
        presetSel.remove("s$side")
        majDiagonale(side)
        if (!sansEcriture) {
            saveState(); verifSilencieuse = true
            ecritureMinimale = raison != null
            try { applyLayers() } finally { ecritureMinimale = false }
        }
        dernierChangementStick = "${if (side == 0) "stick gauche" else "stick droit"} → $nomA à ${heure()}" + (raison?.let { " ($it)" } ?: "") + (capuchonHauteur(pr, side)?.let { " [stick $it]" } ?: "")
        if (jeu != null && raison == null) setStreams(modeFor(currentTab))
        if (!sansEcriture) { main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 1500) }
    }

    /** Carte en haut de la page Sticks : action de chaque stick, réglages de chaque jeu, et ce qui change quand on tient ou lâche L2 / R2. */
    private fun actionsSticksCard(): View {
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val jeuxSticks = JEUX_REGLAGE.filter { OBJECTIFS_JEU[it.id] != null }
        fun entreesJeux(s: Int): List<Pair<JeuReglage, ReglageStick?>> {
            val type = capuchonType(pr, s)
            val liste = ArrayList<Pair<JeuReglage, ReglageStick?>>()
            for (g in jeuxSticks) {
                liste.add(g to null)
                // Les préréglages « stick concave / dôme / creux » du jeu : tous tant que le type n'est pas choisi, sinon celui du type choisi
                REGLAGES_STICKS.filter { it.jeu == g.id && it.side == s && (type == null || !it.id.startsWith("cap_") || it.id == "cap_$type") }.forEach { liste.add(g to it) }
            }
            for (t in TYPES_STICK) if (type == null || t.id == type)
                REGLAGES_STICKS.filter { it.jeu == t.id && it.side == s }.forEach { liste.add(t to it) }
            return liste
        }
        fun nomObjectif(id: String) = ACTIONS_STICK.firstOrNull { it.id == id }?.nom ?: id
        fun baseDuJeu(g: JeuReglage, s: Int): String = OBJECTIFS_JEU[g.id]?.let { if (s == 0) it.first else it.second } ?: "equilibre"
        // Après un changement de capuchon : le réglage déjà choisi pour ce stick est réappliqué avec le nouveau décalage
        fun reappliquer(s: Int) {
            val choisi = prefs.getString("reglageStick_${pr}_$s", null)
            if (choisi != null) {
                val g = (JEUX_REGLAGE + TYPES_STICK).firstOrNull { it.id == choisi.substringBefore(":") } ?: return
                val rid0 = if (choisi.contains(":")) choisi.substringAfter(":") else null
                // Pour un jeu, « auto » et les préréglages de type suivent le type choisi maintenant (sans type : le changement automatique du jeu)
                val rid = if (JEUX_REGLAGE.any { it.id == g.id } && (rid0 == "auto" || rid0?.startsWith("cap_") == true)) (if (capuchonType(pr, s) != null) "cap" else "auto") else rid0
                val r = rid?.let { reglageDe(g.id, s, it) }
                if (r == null && rid != null && TYPES_STICK.any { it.id == g.id }) return
                actionStickAppliquer(s, r?.base ?: baseDuJeu(g, s), jeuId = g.id, reglageId = r?.id)
            } else {
                val id = prefs.getString("actionStick_${pr}_$s", null) ?: return
                actionStickAppliquer(s, id)
            }
        }
        val generiques = ACTIONS_STICK.map { "${it.emoji} ${it.nom}" }
        fun libEntree(g: JeuReglage, r: ReglageStick?, s: Int) =
            if (r != null) "${if (TYPES_STICK.any { it.id == g.id }) "🕹️" else "🎮"} ${g.nom} — ${r.nom}" else "🎮 ${g.nom} — préréglage du jeu (${nomObjectif(baseDuJeu(g, s))})"
        fun sousStick(g: JeuReglage, r: ReglageStick?): String = when {
            TYPES_STICK.any { it.id == g.id } -> ""
            r == null -> "Préréglage du jeu"
            r.id.startsWith("cap_") -> "Selon ton capuchon"
            r.id.startsWith("auto") -> "Changements automatiques"
            r.id.startsWith("src") || r.id.startsWith("solo_") -> "Autres façons de jouer"
            else -> "Réglages du jeu"
        }
        // Liste groupée : les actions de base, puis une section par jeu (ou par type de capuchon) avec des sous-titres
        fun choixItems(premiers: List<String>, s: Int, entrees: List<Pair<JeuReglage, ReglageStick?>>): List<ChoixItem> =
            premiers.map { ChoixItem(it, "Actions de base", it) } + entrees.map { (g, r) ->
                ChoixItem(libEntree(g, r, s), "${g.emoji} ${g.nom}",
                    (r?.nom ?: "Préréglage complet (${nomObjectif(baseDuJeu(g, s))})").replaceFirstChar { c -> c.uppercaseChar() }, sousStick(g, r))
            }
        // Menus « Quand je… passe à » : Rien, les trois actions, puis les réglages 🎮 des jeux (sauf « changements automatiques », qui n'est pas une action)
        fun menuRegle(bloc: ArrayList<View>, s: Int, clePref: String, titre: String) {
            val entrees = entreesJeux(s).filter { (_, r) -> r?.id?.startsWith("auto") != true }
            val vals = (listOf<String?>(null) + ACTIONS_STICK.map { it.id } + entrees.map { (g, r) -> cleStick(g.id, r) }).toMutableList()
            val items = choixItems(listOf("Rien") + generiques, s, entrees).toMutableList()
            val courant = prefs.getString(clePref, null)
            if (courant != null && courant !in vals) {
                vals.add(courant)
                val l = regleStickDe(courant, s)?.let { "🎮 ${it.nom}" } ?: courant
                items.add(ChoixItem(l, "Autre", l))
            }
            bloc.add(choixGroupe(titre, items, vals.indexOf(courant).coerceAtLeast(0)) { k ->
                val nouveau = vals[k]
                if (nouveau == prefs.getString(clePref, null)) return@choixGroupe
                prefs.edit().apply { if (nouveau == null) remove(clePref) else putString(clePref, nouveau) }.apply()
                setStreams(modeFor(currentTab))
            })
        }
        val v = mutableListOf<View>(
            title("🕹️ Action de chaque stick"),
            body("Choisis ce que fait chaque stick : la courbe et la forme sont écrites dans la manette tout de suite."),
            repliable("ℹ️ Comment lire ces menus", listOf(body(
                "• Précis (cercle, courbe douce), Équilibré ou Vif (carré, courbe réactive) : les trois actions de base.\n" +
                "• Une section par jeu (🎮) : « Préréglage du jeu » vient de son préréglage, les autres sont d'autres façons de jouer, avec une variante quand L2 ou R2 est tenue ou quand l'autre stick est poussé.\n" +
                "• 🕹️ Selon ton capuchon : réglages par type de stick (concave, dôme, creux). Indique ton type et ta hauteur dans « Capuchon » : tant que le type n'est pas choisi, les trois sont listés.\n" +
                "• Activer un jeu dans Préréglages remplit tout seul chaque stick (réglage de son capuchon, sinon préréglage du jeu avec ses changements automatiques) et les règles « Quand je… passe à ».\n" +
                "• « Rien » = aucune règle. Si tu tiens L2 et R2 ensemble, le stick garde la règle de celle qui reste tenue.\n" +
                "• La hauteur ajuste toutes les courbes du stick : court = un peu plus bas (il est déjà nerveux), long = un peu plus haut.")),
                ouvert = false, couleur = MUTED),
            body("Dernier changement : $dernierChangementStick")
        )
        for (side in 0..1) {
            val cote = if (side == 0) "gauche" else "droit"
            val bloc = ArrayList<View>()
            val choisi = prefs.getString("reglageStick_${pr}_$side", null)
            val pos = entreesJeux(side).indexOfFirst { (g, r) -> choisi == g.id + (r?.let { ":" + it.id } ?: "") }
            val idx = if (pos >= 0) 1 + ACTIONS_STICK.size + pos
                else ACTIONS_STICK.indexOfFirst { it.id == prefs.getString("actionStick_${pr}_$side", null) } + 1
            val typesCap = listOf("concave", "dome", "creux")
            val hautCap = listOf("court", "long")
            val idxType = typesCap.indexOf(capuchonType(pr, side)) + 1
            val idxHaut = hautCap.indexOf(capuchonHauteur(pr, side)) + 1
            // Capuchon : type et hauteur, repliés avec un résumé dans le titre
            val capBloc = ArrayList<View>()
            capBloc.add(label("Type du capuchon"))
            capBloc.add(spinner(listOf("Non précisé", "Concave", "Dôme", "Creux"), idxType) { k ->
                if (k == idxType) return@spinner
                prefs.edit().apply { if (k == 0) remove("capType_${pr}_$side") else putString("capType_${pr}_$side", typesCap[k - 1]) }.apply()
                reappliquer(side)
                rebuildKeepScroll()
            })
            capBloc.add(label("Hauteur du capuchon"))
            capBloc.add(spinner(listOf("Non précisée", "Court", "Long"), idxHaut) { k ->
                if (k == idxHaut) return@spinner
                prefs.edit().apply { if (k == 0) remove("capHaut_${pr}_$side") else putString("capHaut_${pr}_$side", hautCap[k - 1]) }.apply()
                reappliquer(side)
                rebuildKeepScroll()
            })
            val resumeCap = listOfNotNull(listOf("concave", "dôme", "creux").getOrNull(idxType - 1), hautCap.getOrNull(idxHaut - 1)).joinToString(", ").ifEmpty { "non précisé" }
            bloc.add(repliable("🧢 Capuchon — $resumeCap", capBloc, ouvert = false, couleur = TEXT))
            bloc.add(label("Action du stick $cote"))
            bloc.add(choixGroupe("Action du stick $cote", choixItems(listOf("Aucune — réglages libres") + generiques, side, entreesJeux(side)), idx) { k ->
                if (k == idx) return@choixGroupe
                when {
                    k == 0 -> actionStickAppliquer(side, null)
                    k <= ACTIONS_STICK.size -> actionStickAppliquer(side, ACTIONS_STICK[k - 1].id)
                    else -> {
                        val (g, r) = entreesJeux(side)[k - 1 - ACTIONS_STICK.size]
                        actionStickAppliquer(side, r?.base ?: baseDuJeu(g, side), jeuId = g.id, reglageId = r?.id)
                    }
                }
            })
            // Règles automatiques, repliées avec le nombre de règles réglées
            val regBloc = ArrayList<View>()
            regBloc.add(body("Ce stick change tout seul d'action quand tu tiens ou lâches L2 ou R2, ou quand tu pousses ou relâches l'autre stick. « Rien » = aucune règle."))
            var nbRegles = 0
            // Tenue / lâchée : L2 ou R2 fait passer ce stick à l'action choisie (suivi en direct, voir suiviGachettes)
            for (src in 0..1) for ((cle, quand) in listOf("sTient" to "tiens", "sRelache" to "lâche")) {
                val clePref = "${cle}_${pr}_${src}_$side"
                if (prefs.getString(clePref, null) != null) nbRegles++
                val q = "Quand je $quand ${if (src == 0) "L2" else "R2"}, ce stick passe à"
                regBloc.add(label(q))
                menuRegle(regBloc, side, clePref, q)
            }
            // Quand l'autre stick est poussé (plus de 50 % pendant 0,3 s) ou relâché : ce stick passe à l'action choisie (suivi en direct des deux sticks)
            val autre = if (side == 0) "droit" else "gauche"
            for ((cle, quand) in listOf("sPousse" to "pousse", "sRepos" to "relâche")) {
                val clePref = "${cle}_${pr}_$side"
                if (prefs.getString(clePref, null) != null) nbRegles++
                val q = "Quand je $quand le stick $autre, ce stick passe à"
                regBloc.add(label(q))
                menuRegle(regBloc, side, clePref, q)
            }
            bloc.add(repliable("⚡ Changements automatiques — " + (if (nbRegles == 0) "aucune règle" else if (nbRegles == 1) "1 règle" else "$nbRegles règles"), regBloc, ouvert = nbRegles > 0, couleur = TEXT))
            v.add(repliable("Stick $cote", bloc, couleur = couleurCote(true, side)))
        }
        v.addAll(vitesseAutoViews())
        v.add(body("Le suivi de L2, R2 et des sticks passe par la connexion Bluetooth de l'appli avec la manette. Deux changements se suivent au plus vite selon la vitesse choisie, une fois que la manette a fini d'écrire le précédent, et seuls les réglages qui changent sont écrits : un stick doit rester poussé un court instant pour déclencher quelque chose, et l'appli doit rester connectée. « Selon le jeu activé » prend la vitesse conseillée du jeu (course et sport : maximum, action et aventure : rapide). Plus c'est rapide, plus la manette reçoit d'écritures : si elle se comporte mal, reviens à Normal ou Prudent."))
        return card(*v.toTypedArray())
    }

    private val raisonAuto = arrayOfNulls<String>(2)

    /** Demande l'action pour une gâchette ; un changement toutes les 2,5 s au plus (ménage la manette), le dernier demandé est gardé. */
    private fun demanderAction(side: Int, id: String, raison: String) {
        actionVoulue[side] = id; raisonAuto[side] = raison
        appliquerVoulues()
    }

    /**
     * Vitesse conseillée par jeu (0 prudent, 1 normal, 2 rapide, 3 maximum), d'après le rythme de ses actions : course et sport enchaînent très vite
     * les changements (freinage et accélération, sprint et jockey, dribble et défense) ; les jeux d'action et d'aventure un peu moins. Hypothèses à vérifier en jeu.
     */
    private val VITESSE_JEU = mapOf("f1" to 3, "fc24" to 3, "nba2k26" to 3, "dav" to 2, "w3" to 2, "swo" to 2, "horizon" to 2, "cp2077" to 2)
    private val NOMS_VITESSE = listOf("Prudent", "Normal", "Rapide", "Maximum")

    /** Jeux activés pour ce profil, avec leur vitesse conseillée. */
    private fun jeuxActifsVitesse(): List<Pair<JeuReglage, Int>> =
        JEUX_REGLAGE.filter { jeuReglageActif(it, scufProfile) }.mapNotNull { g -> VITESSE_JEU[g.id]?.let { g to it } }

    /** Vitesse choisie à la main dans les cartes Sticks et Gâchettes ; null = selon le jeu activé. */
    private fun vitesseChoisie(): Int? = getSharedPreferences("etat", MODE_PRIVATE).getInt("vitesseAuto", -1).takeIf { it in 0..3 }

    /** Vitesse appliquée : celle choisie à la main, sinon la plus rapide des jeux activés, sinon rapide. */
    private fun vitesseAuto(): Int = vitesseChoisie() ?: (jeuxActifsVitesse().maxOfOrNull { it.second } ?: 2)

    /** Pause minimale entre deux changements automatiques (gâchettes et sticks) ; en plus, la manette doit avoir fini d'écrire le changement précédent. */
    private fun pauseAutoMs(): Long = longArrayOf(1000L, 500L, 250L, 80L)[vitesseAuto()]

    /** Temps qu'un stick doit rester poussé, puis relâché, pour être pris en compte (évite de changer à chaque va-et-vient). */
    private fun delaisSticksMs(): Pair<Long, Long> = when (vitesseAuto()) { 0 -> 300L to 500L; 1 -> 200L to 350L; 2 -> 120L to 250L; else -> 60L to 150L }

    private fun vitesseAutoViews(): List<View> {
        val niveaux = listOf("Selon le jeu activé (recommandé)", "Prudent : 1 s entre deux changements", "Normal : 0,5 s", "Rapide : 0,25 s", "Maximum : dès que la manette a fini")
        val idx = (vitesseChoisie() ?: -1) + 1
        val actifs = jeuxActifsVitesse()
        val info = when {
            vitesseChoisie() != null -> "Vitesse choisie : ${NOMS_VITESSE[vitesseAuto()]}."
            actifs.isEmpty() -> "Aucun jeu activé : vitesse Rapide."
            else -> "Vitesse appliquée : ${NOMS_VITESSE[vitesseAuto()]} (" + actifs.joinToString(", ") { "${it.first.nom} : ${NOMS_VITESSE[it.second].lowercase()}" } + ")."
        }
        return listOf(label("Vitesse des changements automatiques"), spinner(niveaux, idx) { k ->
            if (k == idx) return@spinner
            getSharedPreferences("etat", MODE_PRIVATE).edit().apply { if (k == 0) remove("vitesseAuto") else putInt("vitesseAuto", k - 1) }.apply()
            rebuildKeepScroll()
        }, body(info))
    }

    private fun appliquerVoulues() {
        val now = System.currentTimeMillis()
        val attente = pauseAutoMs() - (now - dernierAuto)
        if (attente > 0) { main.removeCallbacks(autoPlanifie); main.postDelayed(autoPlanifie, attente); return }
        // La manette doit avoir fini d'écrire le changement précédent (1,5 s d'attente au plus, au cas où l'envoi resterait bloqué)
        if (!scuf.inactif() && now - dernierAuto < 1500L) { main.removeCallbacks(autoPlanifie); main.postDelayed(autoPlanifie, 40); return }
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        for (s in 0..1) {
            val valeur = actionVoulue[s] ?: continue
            actionVoulue[s] = null
            val rg = regleGachetteDe(valeur, s)
            val derniere = prefs.getString("valeurGachette_${scufProfile}_$s", null)
            if (!scuf.ready || rg == null || (prefs.getString("actionGachette_${scufProfile}_$s", null) == rg.action && (derniere == null || derniere == valeur))) continue
            dernierAuto = now
            actionGachetteAppliquer(s, rg.action, raison = raisonAuto[s], jeuId = rg.jeu?.id, reglageId = rg.reglage?.id)
            // Une seule écriture à la fois : l'autre gâchette attend le prochain créneau
            if (actionVoulue.any { it != null } || stickVoulu.any { it != null }) { main.removeCallbacks(autoPlanifie); main.postDelayed(autoPlanifie, pauseAutoMs()) }
            return
        }
        for (s in 0..1) {
            val valeur = stickVoulu[s] ?: continue
            stickVoulu[s] = null
            val rg = regleStickDe(valeur, s)
            val derniere = prefs.getString("valeurStick_${scufProfile}_$s", null)
            if (!scuf.ready || rg == null || (prefs.getString("actionStick_${scufProfile}_$s", null) == rg.action && (derniere == null || derniere == valeur))) continue
            dernierAuto = now
            actionStickAppliquer(s, rg.action, raison = raisonStick[s], jeuId = rg.jeu?.id, reglageId = rg.reglage?.id)
            if (actionVoulue.any { it != null } || stickVoulu.any { it != null }) { main.removeCallbacks(autoPlanifie); main.postDelayed(autoPlanifie, pauseAutoMs()) }
            return
        }
    }

    /**
     * Nom de chaque action de gâchette dans chaque jeu, « jeu|côté|action » (côté 0 = L2, 1 = R2), d'après les commandes par défaut sur PlayStation :
     * EA FC : L2 bouclier / jockey, R2 sprint. F1 : L2 frein, R2 accélérateur. Dragon Age : L2 compétences, R2 tir / lancer. Witcher 3 : L2 parade, R2 signes.
     * NBA 2K : L2 protection / défense, R2 sprint. Outlaws et Horizon : L2 viser, R2 tirer.
     */
    private val NOMS_ACTIONS_JEU = mapOf(
        "fc24|0|sprint" to "Bouclier / jockey", "fc24|1|tir" to "Sprint vif", "fc24|1|sprint" to "Sprint contrôlé (en jockey)",
        "f1|0|frein" to "Frein", "f1|0|freinfin" to "Freinage précis (sous accélération)", "f1|1|accel" to "Accélérateur", "f1|1|accelfin" to "Accélérateur fin (sous freinage)",
        "dav|0|sprint" to "Compétences (L2 + touche)", "dav|1|tir" to "Tir / lancer vif", "dav|1|sprint" to "Tir / lancer contrôlé",
        "w3|0|sprint" to "Parade / contre", "w3|1|tir" to "Signe vif", "w3|1|sprint" to "Signe contrôlé (en parade)",
        "nba2k26|0|sprint" to "Protection / défense intense", "nba2k26|1|tir" to "Sprint vif", "nba2k26|1|sprint" to "Sprint contrôlé (en protection)",
        "swo|0|visee" to "Visée", "swo|1|sprint" to "Tir", "swo|1|visee" to "Tir ajusté (en visée)",
        "horizon|0|visee" to "Visée à l'arc", "horizon|1|sprint" to "Tir / attaque", "horizon|1|visee" to "Tir ajusté (arc tendu)",
        // Noms des autres réglages de chaque jeu (REGLAGES_GACHETTES)
        "fc24|0|visee" to "Jockey précis", "fc24|0|tir" to "Pression vive", "fc24|1|accel" to "Sprint progressif",
        "fc24|1|visee" to "Sprint fin (en jockey)", "fc24|1|accelfin" to "Dribble fin (sprint dosé)",
        "f1|0|visee" to "Frein précis (continu)", "f1|0|tir" to "Frein vif", "f1|1|visee" to "Accélérateur doux (pluie)", "f1|1|tir" to "Accélérateur vif",
        "dav|0|tir" to "Compétences rapides", "dav|0|visee" to "Compétences sans faux départ", "dav|1|visee" to "Tir / lancer tendu (arc, sorts)", "dav|1|accel" to "Tir / lancer progressif",
        "w3|0|tir" to "Parade vive", "w3|0|visee" to "Sens de sorceleur (tenue longue)", "w3|1|visee" to "Signe dosé", "w3|1|accel" to "Signe progressif",
        "nba2k26|0|tir" to "Défense intense vive", "nba2k26|0|visee" to "Protection fine (dos au panier)", "nba2k26|1|accel" to "Sprint progressif", "nba2k26|1|visee" to "Sprint dosé (dribble)",
        "swo|0|tir" to "Visée vive", "swo|0|accel" to "Visée progressive", "swo|1|tir" to "Tir vif", "swo|1|accelfin" to "Tir de précision",
        "horizon|0|tir" to "Visée vive (machines proches)", "horizon|0|accel" to "Visée progressive", "horizon|1|tir" to "Tir rapide / attaque légère", "horizon|1|accelfin" to "Tir de précision (points faibles)",
        // R2 à fond : 100 % dès 2 % de course
        "fc24|1|accelmax" to "Sprint à fond", "f1|1|accelmax" to "Accélérateur à fond", "dav|1|accelmax" to "Tir / lancer instantané",
        "w3|1|accelmax" to "Signe instantané", "nba2k26|1|accelmax" to "Sprint à fond", "swo|1|accelmax" to "Tir instantané",
        "horizon|1|accelmax" to "Tir instantané",
        // Cyberpunk 2077 : L2 viser (blocage au corps à corps, frein en voiture), R2 tirer ou attaquer (accélérateur en voiture)
        "cp2077|0|visee" to "Visée / blocage", "cp2077|0|tir" to "Visée vive (combat rapproché)", "cp2077|0|accel" to "Visée progressive / frein progressif (véhicule)",
        "cp2077|1|tir" to "Tir / attaque rapide", "cp2077|1|sprint" to "Tir ajusté (en visée)", "cp2077|1|visee" to "Tir précis (snipers, armes tech chargées)",
        "cp2077|1|accel" to "Accélérateur progressif (véhicule)", "cp2077|1|accelfin" to "Tir de précision (snipers)", "cp2077|1|accelmax" to "Tir instantané"
    )

    /** Autre réglage de gâchette propre à un jeu : action de base, et variante prise quand l'autre gâchette est tenue (L2 tenue pour R2, R2 tenue pour L2). */
    private class ReglageGachette(val jeu: String, val side: Int, val id: String, val nom: String, val base: String, val variante: String? = null)

    /** Les réglages « de base » de chaque jeu viennent de son préréglage (reglagesOrigine) ; ceux-ci sont d'autres façons de jouer, chacun avec un objectif de courbe différent. */
    private val REGLAGES_GACHETTES_BASE = listOf(
        ReglageGachette("fc24", 0, "jockey", "Jockey précis", "visee"),
        ReglageGachette("fc24", 0, "pression", "Pression vive", "tir"),
        ReglageGachette("fc24", 1, "progressif", "Sprint progressif + fin en jockey", "accel", "visee"),
        ReglageGachette("fc24", 1, "dribble", "Dribble fin (sprint dosé)", "accelfin"),
        ReglageGachette("f1", 0, "continu", "Frein précis en continu (pluie)", "visee"),
        ReglageGachette("f1", 0, "vif", "Frein vif (qualification)", "tir"),
        ReglageGachette("f1", 1, "pluie", "Accélérateur doux (pluie)", "visee"),
        ReglageGachette("f1", 1, "quali", "Accélérateur vif + fin sous freinage", "tir", "accelfin"),
        ReglageGachette("dav", 0, "rapide", "Compétences rapides", "tir"),
        ReglageGachette("dav", 0, "sansfaux", "Compétences sans faux départ", "visee"),
        ReglageGachette("dav", 1, "tendu", "Tir / lancer tendu (arc, sorts)", "visee"),
        ReglageGachette("dav", 1, "progressif", "Tir / lancer progressif", "accel"),
        ReglageGachette("w3", 0, "vive", "Parade vive", "tir"),
        ReglageGachette("w3", 0, "sens", "Sens de sorceleur (tenue longue)", "visee"),
        ReglageGachette("w3", 1, "dose", "Signe dosé", "visee"),
        ReglageGachette("w3", 1, "progressif", "Signe progressif", "accel"),
        ReglageGachette("nba2k26", 0, "vive", "Défense intense vive", "tir"),
        ReglageGachette("nba2k26", 0, "dos", "Protection fine (dos au panier)", "visee"),
        ReglageGachette("nba2k26", 1, "progressif", "Sprint progressif", "accel"),
        ReglageGachette("nba2k26", 1, "dribble", "Sprint dosé (dribble)", "visee"),
        ReglageGachette("swo", 0, "vive", "Visée vive", "tir"),
        ReglageGachette("swo", 0, "progressive", "Visée progressive", "accel"),
        ReglageGachette("swo", 1, "vif", "Tir vif (corps à corps)", "tir", "sprint"),
        ReglageGachette("swo", 1, "precision", "Tir de précision", "accelfin"),
        ReglageGachette("horizon", 0, "vive", "Visée vive (machines proches)", "tir"),
        ReglageGachette("horizon", 0, "progressive", "Visée progressive", "accel"),
        ReglageGachette("horizon", 1, "rapide", "Tir rapide / attaque légère", "tir", "sprint"),
        ReglageGachette("horizon", 1, "precision", "Tir de précision (points faibles)", "accelfin"),
        // R2 à fond (100 % dès 2 % de course), avec la variante habituelle du jeu quand L2 est tenue
        ReglageGachette("fc24", 1, "fond", "Sprint à fond + contrôlé en jockey", "accelmax", "sprint"),
        ReglageGachette("f1", 1, "fond", "Accélérateur à fond + fin sous freinage", "accelmax", "accelfin"),
        ReglageGachette("dav", 1, "fond", "Tir / lancer instantané + contrôlé", "accelmax", "sprint"),
        ReglageGachette("w3", 1, "fond", "Signe instantané + contrôlé en parade", "accelmax", "sprint"),
        ReglageGachette("nba2k26", 1, "fond", "Sprint à fond + contrôlé en protection", "accelmax", "sprint"),
        ReglageGachette("swo", 1, "fond", "Tir instantané + ajusté en visée", "accelmax", "visee"),
        ReglageGachette("horizon", 1, "fond", "Tir instantané + ajusté à l'arc tendu", "accelmax", "visee"),
        // Cyberpunk 2077
        ReglageGachette("cp2077", 0, "vive", "Visée vive (combat rapproché)", "tir"),
        ReglageGachette("cp2077", 0, "progressive", "Visée progressive / frein progressif (véhicule)", "accel"),
        ReglageGachette("cp2077", 1, "rapide", "Tir rapide / attaque légère", "tir", "sprint"),
        ReglageGachette("cp2077", 1, "precision", "Tir de précision (snipers)", "accelfin"),
        ReglageGachette("cp2077", 1, "vehicule", "Accélérateur progressif (véhicule)", "accel"),
        ReglageGachette("cp2077", 1, "fond", "Tir instantané + ajusté en visée", "accelmax", "visee")
    )

    /** Tous les réglages de gâchette : ceux écrits à la main, puis ceux créés à partir des données de chaque jeu (reglagesGachettesPlus), calculés au premier usage. */
    private val REGLAGES_GACHETTES: List<ReglageGachette> by lazy { REGLAGES_GACHETTES_BASE + reglagesGachettesPlus() }

    /**
     * Réglages de gâchette créés à partir des données déjà là (actions nommées dans chaque jeu, préréglage et règles du jeu) : hypothèses à vérifier en jeu.
     * 1. chaque action que le jeu nomme pour une gâchette et qui n'avait pas de réglage devient un réglage, avec la variante du jeu quand l'autre gâchette est tenue ;
     * 2. chaque réglage sans variante en reçoit une, celle du préréglage du jeu.
     */
    private fun reglagesGachettesPlus(): List<ReglageGachette> {
        val plus = ArrayList<ReglageGachette>()
        for (g in JEUX_REGLAGE) {
            if (OBJECTIFS_GACHETTES[g.id] == null) continue
            val o = reglagesOrigine(g)
            for (side in 0..1) {
                val vJeu = o["tient${1 - side}"]
                val autre = if (side == 0) "R2" else "L2"
                fun nomDe(id: String) = ACTIONS_GACHETTE.firstOrNull { it.id == id }?.let { nomActionJeu(g.id, side, it) } ?: id
                val propres = REGLAGES_GACHETTES_BASE.filter { it.jeu == g.id && it.side == side }
                val bases = HashSet<String>()
                o["act$side"]?.let { bases.add(it) }
                propres.forEach { bases.add(it.base) }
                for (a in ACTIONS_GACHETTE) {
                    if (a.id in bases || NOMS_ACTIONS_JEU["${g.id}|$side|${a.id}"] == null) continue
                    val v = vJeu?.takeIf { it != a.id }
                    plus.add(ReglageGachette(g.id, side, "n_${a.id}", nomDe(a.id) + (v?.let { " + ${nomDe(it)} quand $autre est tenue" } ?: ""), a.id, v))
                }
                for (r in propres) if (r.variante == null && vJeu != null && vJeu != r.base)
                    plus.add(ReglageGachette(g.id, side, r.id + "_v", "${r.nom} + ${nomDe(vJeu)} quand $autre est tenue", r.base, vJeu))
            }
        }
        return plus
    }

    /** Nom d'une action pour une gâchette : celui du dernier jeu activé s'il en a un, sinon le nom général. */
    private fun nomAction(side: Int, a: ActionGachette): String {
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        // Le réglage de jeu choisi pour cette gâchette, sinon le dernier jeu activé
        val jeu = (prefs.getString("reglageGachette_${scufProfile}_$side", null) ?: prefs.getString("jeuGachettes_$scufProfile", null))?.substringBefore(":")
        return nomActionJeu(jeu, side, a)
    }

    /** Nom d'une action pour une gâchette dans un jeu donné ; le nom général si le jeu n'en prévoit pas. */
    private fun nomActionJeu(jeuId: String?, side: Int, a: ActionGachette): String =
        if (jeuId == null) a.nom else NOMS_ACTIONS_JEU["$jeuId|$side|${a.id}"] ?: a.nom

    /**
     * Réglage de chaque gâchette dans un jeu, créé à partir de son préréglage : action de L2 (act0) et de R2 (act1), et l'action prise par l'autre gâchette
     * quand on tient (tient0, tient1) ou lâche (relache0, relache1) L2 (0) ou R2 (1). Valeur absente = rien.
     */
    private fun reglagesOrigine(g: JeuReglage): Map<String, String?> {
        val o = OBJECTIFS_GACHETTES[g.id] ?: return emptyMap()
        val base = o.second
        val tient = actionPourJeu(g.id, 1, if (base == "reactif") "equilibre" else "precis")
        val relache = actionPourJeu(g.id, 1, base)
        val r = mutableMapOf<String, String?>("act0" to actionPourJeu(g.id, 0, o.first), "act1" to actionPourJeu(g.id, 1, o.second))
        // L2 tenue (visée, garde, frein : le jeu demande du contrôle) rend R2 plus précise ; L2 lâchée rend R2 à son action de base
        r["tient0"] = tient; r["relache0"] = relache
        // R2 tenue (on accélère, on tire, on sprinte) rend L2 plus précise (équilibrée si sa base est déjà réactive) ; R2 lâchée rend L2 à son action de base
        r["tient1"] = actionPourJeu(g.id, 0, if (o.first == "reactif") "equilibre" else "precis"); r["relache1"] = actionPourJeu(g.id, 0, o.first)
        // F1 : R2 tenue (on accélère) rend L2 précise ; R2 lâchée rend L2 à son frein de base
        if (g.id == "f1") { r["tient1"] = actionPourJeu(g.id, 0, "precis"); r["relache1"] = actionPourJeu(g.id, 0, o.first) }
        return r
    }

    /** Course de la gâchette selon l'objectif : réactif court (100 % à 10 %), précis progressif (course complète), équilibré au quart. */
    private fun courseObjectif(objectif: String): Int = when (objectif) { "fond" -> 2; "reactif" -> 10; "precis" -> 100; else -> 25 }

    private fun objectifTexte(objectif: String): String = when (objectif) { "fond" -> "100 % dès 2 % de course"; "reactif" -> "réactif"; "precis" -> "précis"; else -> "équilibré" }

    /** Action associée à une gâchette dans un jeu : frein et accélérateur pour F1, sinon selon l'objectif. */
    private fun actionPourJeu(jeuId: String, side: Int, objectif: String): String = when {
        jeuId == "f1" && side == 0 -> if (objectif == "precis") "freinfin" else "frein"
        jeuId == "f1" -> when (objectif) { "precis" -> "accelfin"; "reactif" -> "tir"; else -> "accel" }
        objectif == "reactif" -> "tir"
        objectif == "precis" -> "visee"
        else -> "sprint"
    }

    /**
     * Applique à une gâchette l'action choisie : couches de courbe, course et préréglage nommé, puis écrit dans la manette (codes connus seulement).
     * id = null : l'action est détachée, les réglages actuels restent et se modifient à la main.
     */
    private fun actionGachetteAppliquer(side: Int, id: String?, essai: Int = 0, raison: String? = null, jeuId: String? = null, reglageId: String? = null, sansEcriture: Boolean = false, completer: Boolean = false) {
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val a = ACTIONS_GACHETTE.firstOrNull { it.id == id }
        if (a == null) { prefs.edit().remove("actionGachette_${pr}_$side").remove("valeurGachette_${pr}_$side").also { if (raison == null) it.remove("reglageGachette_${pr}_$side") }.apply(); return }
        val jeu = JEUX_REGLAGE.firstOrNull { it.id == jeuId }
        val reglage = if (jeu != null && reglageId != null) REGLAGES_GACHETTES.firstOrNull { it.jeu == jeu.id && it.side == side && it.id == reglageId } else null
        if (!layersReady(avertir = raison == null)) {
            // layersReady a lancé la lecture de la manette : on réessaie quand elle est finie (3 essais, toutes les 3 s)
            if (scuf.ready && essai < 3) main.postDelayed({ actionGachetteAppliquer(side, id, essai + 1, raison, jeuId, reglageId, sansEcriture, completer) }, 3000)
            else main.post { rebuildKeepScroll() }
            return
        }
        val (seq, pts) = combinaisonPour(a.objectif)
        val lettres = listOf("A", "B", "C", "D")
        val ed = prefs.edit()
        for (i in 0..3) {
            val l = lettres[i]
            ed.putInt("trigcurve${l}_${pr}_$side", seq.getOrElse(i) { Curve.LINEAR }.ordinal)
                .putBoolean("trigcurveOn${l}_${pr}_$side", true)
                .putInt("trigcurveH${l}_${pr}_$side", 0)
        }
        // Choix explicite : le réglage de jeu est retenu pour cette gâchette, avec les règles du préréglage qui la font changer (l'autre gâchette tenue ou lâchée)
        if (raison == null) {
            if (jeu != null) ed.putString("reglageGachette_${pr}_$side", jeu.id + (reglage?.let { ":" + it.id } ?: "")) else ed.remove("reglageGachette_${pr}_$side")
            if (jeu != null) {
                // Règles qui font changer cette gâchette quand l'autre est tenue ou lâchée : celles du réglage choisi, sinon celles du préréglage du jeu
                val o = reglagesOrigine(jeu)
                // « completer » : un réglage sans variante prend celle du préréglage du jeu (à l'activation d'un jeu, aucun menu ne reste à « Rien »)
                val propre = reglage?.variante
                val tientR = if (reglage == null) o["tient${1 - side}"] else propre ?: (if (completer) o["tient${1 - side}"] else null)
                val relacheR = if (reglage == null) o["relache${1 - side}"] else if (propre != null) reglage.base else (if (completer) o["relache${1 - side}"] else null)
                val tientC = cleGachettePourAction(jeu, side, tientR)
                // Relâché : retour à l'entrée elle-même quand le réglage a une variante, sinon à l'action de base du jeu
                val relacheC = if (reglage != null && propre != null) "${jeu.id}:${reglage.id}" else cleGachettePourAction(jeu, side, relacheR)
                for ((c, v) in listOf("tient" to tientC, "relache" to relacheC)) { val k = "${c}_${pr}_${1 - side}"; if (v != null) ed.putString(k, v) else ed.remove(k) }
            }
        }
        val pct = courseObjectif(a.objectif)
        val cote = if (side == 0) "L2" else "R2"
        val nomA = if (jeu != null && raison == null) (reglage?.nom ?: nomActionJeu(jeu.id, side, a)) else nomAction(side, a)
        val nom = if (jeu != null && raison == null) (if (reglage != null) "${jeu.nom} — ${reglage.nom} · $cote" else "${jeu.nom} · $cote") else "$nomA · $cote"
        val nomAff = if (jeu != null) (reglage?.nom ?: nomActionJeu(jeu.id, side, a)) else nomA
        ed.putInt("course_${pr}_$side", pct).putString("actionGachette_${pr}_$side", a.id).putString("valeurGachette_${pr}_$side", if (jeu != null) "${jeu.id}:${reglage?.id ?: "base"}" else a.id)
            .putString("presetNom_${pr}_t$side", nom).apply()
        trigMode[side] = 0; trigStart[side] = 0; trigEnd[side] = pct
        saveTrigPreset(side, pts)
        val liste = savedPresets(false); liste.removeAll { it.first == nom }
        liste.add(nom to pts); storePresets(false, liste)
        presetSel.remove("t$side")
        if (!sansEcriture) {
            saveState(); verifSilencieuse = true
            ecritureMinimale = raison != null
            try { applyLayers() } finally { ecritureMinimale = false }
        }
        dernierChangementGachette = "$cote → $nomAff à ${heure()}" + (raison?.let { " ($it)" } ?: "")
        majInfoSuivi(true)
        if (jeu != null && raison == null) setStreams(modeFor(currentTab))
        if (!sansEcriture) { main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 1500) }
    }

    /** Meilleure association (1 à 4 couches, sans les paliers) pour un objectif, d'après les sorties à 25, 50 et 75 %. */
    private fun combinaisonPour(objectif: String): Pair<List<Curve>, List<Pair<Int, Int>>> {
        // Courbe cible complète (0 à 100 %) : chaque combinaison est jugée sur les 101 valeurs de sortie, pas sur quelques points
        val points = when (objectif) {
            "precis" -> listOf(0 to 0, 10 to 2, 25 to 5, 50 to 20, 75 to 50, 90 to 85, 100 to 100)
            "reactif" -> listOf(0 to 0, 10 to 30, 25 to 50, 50 to 75, 75 to 90, 90 to 97, 100 to 100)
            "fond" -> listOf(0 to 0, 5 to 70, 10 to 90, 25 to 97, 100 to 100)
            else -> listOf(0 to 0, 10 to 10, 25 to 20, 50 to 50, 75 to 80, 90 to 92, 100 to 100)
        }
        val cible = IntArray(101) { x ->
            val (a, b) = points.zipWithNext().first { (a, b) -> x >= a.first && x <= b.first }
            Math.round(a.second + (b.second - a.second).toFloat() * (x - a.first) / (b.first - a.first))
        }
        fun reponse(seq: List<Curve>): IntArray = IntArray(101) { x ->
            var y = x / 100f
            for (c in seq) y = c.apply(y)
            Math.round(y * 100f).coerceIn(0, 100)
        }
        val formes = Curve.values().filter { it != Curve.STEPPED }
        var meilleur: List<Curve> = listOf(Curve.LINEAR)
        var score = Long.MAX_VALUE
        fun tester(seq: List<Curve>) {
            val r = reponse(seq)
            var s = 0L
            for (x in 0..100) { val d = (r[x] - cible[x]).toLong(); s += d * d }
            if (s < score) { score = s; meilleur = seq }
        }
        for (a in formes) tester(listOf(a))
        for (a in formes) for (b in formes) { if (a == b) continue; tester(listOf(a, b)) }
        // Recherche limitée à 2 couches maximum (choix de l'utilisateur)
        // Points envoyés : 11 points tous les 10 %, comme avant
        var p = courbeTest(meilleur[0])
        for (c in meilleur.drop(1)) p = CurvePoints.even(CurvePoints.compose(p, courbeTest(c)))
        return meilleur to p
    }

    /** Objectif des gâchettes (L2, R2) selon le jeu. */
    private val OBJECTIFS_GACHETTES = mapOf(
        "fc24" to ("equilibre" to "reactif"),
        // Frein L2 direct (précis seulement quand R2 est tenue), accélérateur R2 plus souple
        "f1" to ("equilibre" to "equilibre"),
        // Garde L2 posée, attaque R2 vive
        "dav" to ("equilibre" to "reactif"),
        // Maniement de l'épée L2 équilibré, R2 vif
        "w3" to ("equilibre" to "reactif"),
        "nba2k26" to ("equilibre" to "reactif"), "swo" to ("precis" to "equilibre"),
        // Visée L2 fine, tir R2 équilibré
        "horizon" to ("precis" to "equilibre"),
        // Visée L2 fine (blocage au corps à corps, frein en voiture), tir R2 vif
        "cp2077" to ("precis" to "reactif"))

    /** Remplit les quatre couches des sticks et des gâchettes du jeu avec l'association adaptée à leur objectif. */
    private fun combinerPourJeu(g: JeuReglage, pr: Int) {
        val ed = getSharedPreferences("etat", MODE_PRIVATE).edit()
        val lettres = listOf("A", "B", "C", "D")
        for (stick in listOf(true, false)) {
            val objectifs = (if (stick) OBJECTIFS_JEU else OBJECTIFS_GACHETTES)[g.id] ?: continue
            val kind = if (stick) "" else "trig"
            for (side in 0..1) {
                val objectif = if (side == 0) objectifs.first else objectifs.second
                val (seq, pts) = combinaisonPour(objectif)
                // Forme du stick adaptée à l'action : précis = cercle, équilibré = carré arrondi, réactif = carré
                if (stick) {
                    val forme = formePour(objectif, side)
                    ed.putInt("formeStick_${pr}_$side", forme)
                    // Type de diagonale (calcul de l'appli) : on garde le choix d'avant pour le remettre au retrait du jeu
                    val prof = store.active
                    val cleDiag = "diagAvant_${pr}_$side"
                    if (!getSharedPreferences("etat", MODE_PRIVATE).contains(cleDiag))
                        ed.putInt(cleDiag, if (side == 0) (if (prof.leftAxial) 1 else if (prof.leftPenta) 2 else 0) else (if (prof.rightAxial) 1 else if (prof.rightPenta) 2 else 0))
                    val t = diagonalePour(forme)
                    if (side == 0) { prof.leftAxial = t == 1; prof.leftPenta = t == 2 } else { prof.rightAxial = t == 1; prof.rightPenta = t == 2 }
                    store.save()
                }
                for (i in 0..3) {
                    val l = lettres[i]
                    ed.putInt("${kind}curve${l}_${pr}_$side", seq.getOrElse(i) { Curve.LINEAR }.ordinal)
                        // Les quatre interrupteurs sont allumés ; les couches en trop sont linéaires (sans effet sur le résultat)
                        .putBoolean("${kind}curveOn${l}_${pr}_$side", true)
                        // Hauteur réglée automatiquement pour le jeu : sur la première couche seulement
                        .putInt("${kind}curveH${l}_${pr}_$side", if (i == 0) (hauteurPour(objectif) + (if (stick) ajusteHauteur(pr, side) else 0)).coerceIn(-20, 20) else 0)
                }
                ed.apply()
                // Gâchette : la course suit l'action de la gâchette dans le jeu (réactif court, précis progressif)
                if (!stick) {
                    val pct = when (objectif) { "reactif" -> 10; "precis" -> 100; else -> 25 }
                    ed.putInt("course_${pr}_$side", pct).putString("actionGachette_${pr}_$side", actionPourJeu(g.id, side, objectif)).remove("valeurGachette_${pr}_$side").apply()
                    trigMode[side] = 0; trigStart[side] = 0; trigEnd[side] = pct
                }
                if (stick) {
                    // Réglage du jeu pour ce stick : retenu, sans variante (les autres réglages se choisissent dans la carte « Action de chaque stick »)
                    ed.putString("reglageStick_${pr}_$side", g.id).putString("actionStick_${pr}_$side", objectif).remove("valeurStick_${pr}_$side")
                    for (src in 0..1) ed.remove("sTient_${pr}_${src}_$side").remove("sRelache_${pr}_${src}_$side")
                    ed.remove("sPousse_${pr}_$side").remove("sRepos_${pr}_$side")
                }
                if (stick) saveStickPreset(side, pts) else saveTrigPreset(side, pts)
                // Chaque côté devient aussi un préréglage nommé, à part (ex. « EA FC 24 · Gauche »)
                val cote = if (stick) (if (side == 0) "Gauche" else "Droit") else (if (side == 0) "L2" else "R2")
                val nom = "${g.nom} · $cote"
                val liste = savedPresets(stick); liste.removeAll { it.first == nom }
                liste.add(nom to pts); storePresets(stick, liste)
                // Ce préréglage devient celui affiché et choisi dans l'éditeur pour ce côté
                ed.putString("presetNom_${pr}_${if (stick) "s" else "t"}$side", nom)
                if (stick) ed.putInt("presetForme_$nom", formePour(objectif, side))
                presetSel.remove((if (stick) "s" else "t") + side)
            }
            if (!stick) {
                // Réglage du jeu pour chaque gâchette, tiré de son préréglage : retenu pour L2 et R2, avec les règles tient / lâche
                ed.putString("jeuGachettes_$pr", g.id)
                val o = reglagesOrigine(g)
                for (sd in 0..1) {
                    ed.putString("reglageGachette_${pr}_$sd", g.id)
                    for (c in listOf("tient", "relache")) {
                        val v = o["$c$sd"]?.let { cleGachettePourAction(g, 1 - sd, it) }
                        if (v != null) ed.putString("${c}_${pr}_$sd", v) else ed.remove("${c}_${pr}_$sd")
                    }
                }
            }
        }
        ed.apply()
        setStreams(modeFor(currentTab))
        // Redessine la carte pour que les interrupteurs suivent les courbes choisies
        main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 1900)
    }

    /**
     * Forme du stick dans la manette : 0 cercle, 1 carré arrondi, 2 carré.
     * En diagonale, à même poussée, le cercle donne 71 % de la force d'un axe, le carré arrondi 84 %, le carré 100 % (modèle de simulation).
     * Stick gauche (déplacement) : carré, sauf objectif précis. Stick droit (caméra, visée) : suit l'objectif.
     */
    private fun formePour(objectif: String, side: Int): Int = when {
        objectif == "precis" -> 0
        side == 0 -> 2
        objectif == "reactif" -> 2
        else -> 1
    }

    private val COUCHES_DEFAUT = intArrayOf(Curve.AGGRESSIVE.ordinal, Curve.SMOOTH.ordinal, Curve.LINEAR.ordinal, Curve.LINEAR.ordinal)

    /**
     * Forme automatique d'une courbe d'après sa réactivité (sortie moyenne) : sous 38 % cercle, jusqu'à 60 % carré arrondi, au-delà carré.
     * La courbe linéaire n'impose aucune forme (null). Seuils issus de la simulation, à vérifier à la main.
     */
    private fun formeAutoPour(c: Curve): Int? {
        if (c == Curve.LINEAR) return null
        val e = (0..100).map { c.apply(it / 100f).toDouble() }.average()
        return when { e < 0.38 -> 0; e < 0.60 -> 1; else -> 2 }
    }

    /**
     * Forme finale d'un stick : la plus ouverte (carré > carré arrondi > cercle) entre le jeu actif et les couches de courbe allumées ; null si rien n'en impose.
     * Chaque couche suit sa courbe (automatique), une forme choisie, ou aucune. Sans réglage de couche enregistré pour ce stick, les couches par défaut n'imposent rien.
     */
    private fun formeFinale(pr: Int, side: Int): Int? {
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val jeu = prefs.getInt("formeStick_${pr}_$side", -1).takeIf { it in 0..2 }
        val utilisee = (0..3).any { prefs.contains("curve${'A' + it}_${pr}_$side") || prefs.contains("curveOn${'A' + it}_${pr}_$side") }
        val couches: List<Int> = if (!utilisee) emptyList() else (0..3).mapNotNull { i ->
            if (!prefs.getBoolean("curveOn${'A' + i}_${pr}_$side", i < 2)) return@mapNotNull null
            // 0 automatique (suit la courbe), 1 à 3 forme choisie, 4 aucune
            when (val v = prefs.getInt("curveForme${'A' + i}_${pr}_$side", 0)) {
                0 -> formeAutoPour(Curve.values()[prefs.getInt("curve${'A' + i}_${pr}_$side", COUCHES_DEFAUT[i]).coerceIn(0, Curve.values().size - 1)])
                in 1..3 -> v - 1
                else -> null
            }
        }
        return (listOfNotNull(jeu) + couches).maxOrNull()
    }

    /** Aligne le type de diagonale de l'appli (axiale, pentagone, radiale) sur la forme finale du stick. */
    private fun majDiagonale(side: Int, forme: Int? = formeFinale(scufProfile, side)) {
        val f = forme ?: return
        val t = diagonalePour(f)
        val prof = store.active
        if (side == 0) { prof.leftAxial = t == 1; prof.leftPenta = t == 2 } else { prof.rightAxial = t == 1; prof.rightPenta = t == 2 }
        store.save()
    }

    /** Type de diagonale du stick (calcul de l'appli) qui suit la forme : 0 radiale, 1 axiale, 2 pentagone. */
    private fun diagonalePour(forme: Int): Int = when (forme) {
        2 -> 1
        1 -> 2
        else -> 0
    }

    /** Hauteur de la courbe (−20 à +20) selon l'objectif : réactif monte la courbe, précis la baisse. */
    private fun hauteurPour(objectif: String): Int = when (objectif) {
        "reactif" -> 10
        "precis" -> -10
        else -> 0
    }

    /** Poids (23 formes dans l'ordre de Curve, STEPPED à 0) : moyenne pondérée qui se rapproche de chaque objectif. Calculés par simulation, à vérifier sur la manette. */
    private val MELANGE_POIDS: Map<String, DoubleArray> = mapOf(
        "precis" to doubleArrayOf(0.0, 0.1002, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.8842, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0157, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
        "equilibre" to doubleArrayOf(0.0, 0.0747, 0.0278, 0.0054, 0.0917, 0.0, 0.1468, 0.0, 0.0009, 0.0247, 0.0113, 0.0363, 0.0201, 0.0, 0.0272, 0.0225, 0.3321, 0.0455, 0.0, 0.017, 0.0, 0.116, 0.0),
        "reactif" to doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.6145, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.1143, 0.0, 0.0, 0.1501, 0.0, 0.0706, 0.0, 0.0504)
    )

    /** Courbe de 11 points : moyenne pondérée des 17 formes pour un objectif. */
    private fun melangePour(objectif: String): List<Pair<Int, Int>> {
        val poids = MELANGE_POIDS[objectif] ?: return (0..10).map { it * 10 to it * 10 }
        val formes = Curve.values()
        return (0..10).map { i ->
            val x = i / 10f
            val y = poids.indices.sumOf { k -> poids[k] * formes[k].apply(x).toDouble() }
            (i * 10) to (y * 100).toInt().coerceIn(0, 100)
        }
    }

    /** Ajoute trois préréglages « Mélange · précis/équilibré/réactif » pour joysticks et gâchettes. */
    private fun ajouterMelanges() {
        for (stick in listOf(true, false)) {
            val liste = savedPresets(stick)
            for (obj in listOf("precis", "equilibre", "reactif")) {
                val nom = "Mélange 17 courbes · $obj"
                liste.removeAll { it.first == nom }
                liste.add(nom to melangePour(obj))
            }
            storePresets(stick, liste)
        }
    }

    /** Recalcule, pour tous les jeux, la combinaison de chaque côté avec toutes les courbes et l'enregistre en préréglage nommé (sans l'activer). */
    private fun refairePreReglagesJeux(): Int {
        var n = 0
        for (g in JEUX_REGLAGE) for (stick in listOf(true, false)) {
            val objectifs = (if (stick) OBJECTIFS_JEU else OBJECTIFS_GACHETTES)[g.id] ?: continue
            for (side in 0..1) {
                val (_, pts) = combinaisonPour(if (side == 0) objectifs.first else objectifs.second)
                val cote = if (stick) (if (side == 0) "Gauche" else "Droit") else (if (side == 0) "L2" else "R2")
                val nom = "${g.nom} · $cote"
                val liste = savedPresets(stick); liste.removeAll { it.first == nom }
                liste.add(nom to pts); storePresets(stick, liste)
                n++
            }
        }
        ajouterMelanges()
        return n
    }

    private fun jeuReglageActif(g: JeuReglage, pr: Int) = getSharedPreferences("etat", MODE_PRIVATE).contains("${g.id}Avant_$pr")

    private fun jeuReglageActiver(g: JeuReglage) {
        if (!layersReady()) return
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        if (!prefs.contains("${g.id}Avant_$pr")) {
            // On garde l'état d'avant pour pouvoir tout remettre en coupant l'interrupteur
            val avant = org.json.JSONArray()
            for (i in 0..3) {
                val kind = if (i < 2) "stick" else "trig"; val sd = i % 2; val code = if (i < 2) 0x11 else 0x15
                avant.put(JSONObject().put("courbe", courbeIntensite(pr, kind, sd)).put("zone", zone16(code, sd, 0))
                    .put("tres", tresRaide(pr, kind, sd)).put("ultra", ultraRaide(pr, kind, sd))
                    .put("pre", prefs.getInt(if (i < 2) "sens_${pr}_$sd" else "course_${pr}_$sd", -1)))
            }
            prefs.edit().putString("${g.id}Avant_$pr", avant.toString()).apply()
        }
        forcerReglages(pr)
        jeuReglageInterne(g)
        val pk = packChoisi(g)
        // Les menus « Quand je… passe à » des sticks se remplissent tout de suite (sans lecture de la manette) ; la courbe suit plus bas
        remplirReglesSticks(g, pk)
        // Adaptation automatique : le pack choisi pour ce jeu, le capuchon de chaque stick et leurs changements automatiques s'appliquent une fois les réglages de base écrits
        main.postDelayed({ if (jeuReglageActif(g, pr)) packAppliquer(g, pk) }, 6500)
    }

    private fun jeuReglageInterne(g: JeuReglage) {
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        forcerReglages(pr)
        val ed = prefs.edit()
        for (i in 0..3) {
            val kind = if (i < 2) "stick" else "trig"; val sd = i % 2
            ed.putInt("courbeInt_${pr}_${kind}_$sd", versTCourbe(g.courbes[i]))
            ed.putBoolean("tresRaide_${pr}_${kind}_$sd", false).putBoolean("ultraRaide_${pr}_${kind}_$sd", false)
            ed.putBoolean("neutre_${pr}_${kind}_courbe_$sd", false).putBoolean("neutre_${pr}_${kind}_zones_$sd", false)
            ed.putBoolean("neutre_${pr}_${kind}_anti_$sd", false)
            // Préréglage de courbe choisi pour ce jeu : sensibilité des sticks, course des gâchettes
            val pre = if (i < 2) g.sens[sd] else g.course[sd]
            if (pre >= 0) { if (i < 2) ed.putInt("sens_${pr}_$sd", pre) else ed.putInt("course_${pr}_$sd", COURSES[pre].second) }
            // Gâchette : l'éditeur avancé suit la course du jeu (100 % atteint à ce pourcentage, début à 0 %)
            if (i >= 2 && pre >= 0) { trigMode[sd] = 0; trigStart[sd] = 0; trigEnd[sd] = COURSES[pre].second; saveTrigPreset(sd, null) }
        }
        ed.apply()
        combinerPourJeu(g, pr)
        saveState()
        applyLayers()
        main.postDelayed({
            for (i in 0..3) ecrireZone16(if (i < 2) 0x11 else 0x15, i % 2, 0, g.zones[i])
            for (sd in 0..1) { val f = (formeFinale(pr, sd) ?: 0).toByte(); writeAdv(0x13, sd) { it[0] = f; it[3] = 1; it[4] = 2 } }   // forme du jeu et des courbes, anti-dérive active, minuteur 2 s
            toast("${g.nom} : réglages appliqués")
            rebuildKeepScroll()
        }, 1800)
        main.postDelayed({ verifierZones((0..3).map { Triple(if (it < 2) 0x11 else 0x15, it % 2, g.zones[it]) }, null) }, 4500)
    }

    private fun jeuReglageRetirer(g: JeuReglage) {
        if (!layersReady()) return
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val avant = prefs.getString("${g.id}Avant_$pr", null)?.let { org.json.JSONArray(it) } ?: return
        val ed = prefs.edit()
        for (i in 0..3) {
            val o = avant.getJSONObject(i); val kind = if (i < 2) "stick" else "trig"; val sd = i % 2
            ed.putInt("courbeInt_${pr}_${kind}_$sd", o.getInt("courbe"))
            ed.putBoolean("tresRaide_${pr}_${kind}_$sd", o.getBoolean("tres")).putBoolean("ultraRaide_${pr}_${kind}_$sd", o.getBoolean("ultra"))
            val cle = if (i < 2) "sens_${pr}_$sd" else "course_${pr}_$sd"
            val pre = o.optInt("pre", -1)
            if (pre >= 0) ed.putInt(cle, pre) else ed.remove(cle)
        }
        for (sd in 0..1) ed.remove("formeStick_${pr}_$sd").remove("actionGachette_${pr}_$sd").remove("valeurGachette_${pr}_$sd").remove("tient_${pr}_$sd").remove("relache_${pr}_$sd")
        if (prefs.getString("jeuGachettes_$pr", null) == g.id) ed.remove("jeuGachettes_$pr")
        for (sd in 0..1) if (prefs.getString("reglageGachette_${pr}_$sd", null)?.substringBefore(":") == g.id) ed.remove("reglageGachette_${pr}_$sd")
        for (sd in 0..1) if (prefs.getString("reglageStick_${pr}_$sd", null)?.substringBefore(":") == g.id) {
            ed.remove("reglageStick_${pr}_$sd").remove("actionStick_${pr}_$sd").remove("valeurStick_${pr}_$sd")
            for (src in 0..1) ed.remove("sTient_${pr}_${src}_$sd").remove("sRelache_${pr}_${src}_$sd")
            ed.remove("sPousse_${pr}_$sd").remove("sRepos_${pr}_$sd")
        }
        // Type de diagonale d'avant (zone axiale ou pentagone) remis tel qu'il était
        val profil = store.active
        for (sd in 0..1) {
            val cleDiag = "diagAvant_${pr}_$sd"
            if (prefs.contains(cleDiag)) {
                val v = prefs.getInt(cleDiag, 0)
                if (sd == 0) { profil.leftAxial = v == 1; profil.leftPenta = v == 2 } else { profil.rightAxial = v == 1; profil.rightPenta = v == 2 }
                ed.remove(cleDiag)
            }
        }
        store.save()
        ed.remove("${g.id}Avant_$pr").apply()
        setStreams(modeFor(currentTab))
        applyLayers()
        main.postDelayed({
            for (i in 0..3) ecrireZone16(if (i < 2) 0x11 else 0x15, i % 2, 0, avant.getJSONObject(i).getInt("zone"))
            toast("${g.nom} retiré : tes réglages d'avant sont revenus")
            rebuildKeepScroll()
        }, 1800)
    }

    // ----- Packs par jeu : les deux sticks et L2 / R2 d'un jeu réglés d'un coup, avec leurs variantes -----
    /** Pack d'un jeu : le réglage de chaque stick (sg, sd) et de chaque gâchette (l2, r2), par identifiant ; vide = celui du préréglage du jeu. */
    private class PackJeu(val jeu: String, val id: String, val nom: String, val sg: String, val sd: String, val l2: String, val r2: String)

    private val RESUMES_PACKS = mapOf(
        "jeu" to "tout vient du préréglage du jeu : chaque stick avec le réglage de son type de capuchon quand il est choisi, sinon avec les changements automatiques du jeu (sauf le stick droit de 2K26 : tir ultra précis, fixe) ; L2 et R2 avec leurs règles (cartes « Action de chaque stick » et « Action de chaque gâchette »).",
        "competitif" to "réponses vives : sticks vifs, L2 et R2 réactives (carré, course courte).",
        "confort" to "équilibré : courbes moyennes, avec plus de précision quand L2 ou R2 est tenue.",
        "precision" to "réponses fines : sticks en cercle, courbes douces, gâchettes à course longue.",
        "dynamique" to "tout change tout seul : R2 à fond, sticks et gâchettes qui passent en précis selon L2, R2 ou l'autre stick (deux changements se suivent au plus vite selon la vitesse choisie dans les cartes Sticks et Gâchettes)."
    )

    /** Quatre packs par jeu (compétitif, confort, précision, dynamique), construits avec les réglages de REGLAGES_STICKS et REGLAGES_GACHETTES. */
    private val PACKS_JEU = listOf(
        PackJeu("fc24", "competitif", "Compétitif", "vifjockey", "feintes", "pression", ""),
        PackJeu("fc24", "confort", "Confort", "defense", "", "", "progressif"),
        PackJeu("fc24", "precision", "Précision", "dribble", "fines", "jockey", "dribble"),
        PackJeu("f1", "competitif", "Compétitif", "vive", "vive", "vif", "quali"),
        PackJeu("f1", "confort", "Confort", "freinage", "", "", ""),
        PackJeu("f1", "precision", "Précision (pluie)", "", "douce", "continu", "pluie"),
        PackJeu("dav", "competitif", "Compétitif", "vif", "vive", "rapide", ""),
        PackJeu("dav", "confort", "Confort", "", "visee", "", "progressif"),
        PackJeu("dav", "precision", "Précision", "furtif", "", "sansfaux", "tendu"),
        PackJeu("w3", "competitif", "Compétitif", "vif", "vive", "vive", ""),
        PackJeu("w3", "confort", "Confort", "", "signe", "", "progressif"),
        PackJeu("w3", "precision", "Précision", "precis", "", "sens", "dose"),
        PackJeu("nba2k26", "competitif", "Compétitif", "vifprotec", "vif", "vive", ""),
        PackJeu("nba2k26", "confort", "Confort", "dribble", "equilibre", "", "progressif"),
        PackJeu("nba2k26", "precision", "Précision", "defense", "tirultra", "dos", "dribble"),
        PackJeu("swo", "competitif", "Compétitif", "vif", "vive", "vive", "vif"),
        PackJeu("swo", "confort", "Confort", "", "vise", "progressive", ""),
        PackJeu("swo", "precision", "Précision", "furtif", "", "", "precision"),
        PackJeu("horizon", "competitif", "Compétitif", "vif", "vive", "vive", "rapide"),
        PackJeu("horizon", "confort", "Confort", "", "arc", "progressive", ""),
        PackJeu("horizon", "precision", "Précision", "furtif", "", "", "precision"),
        // Dynamique : changements automatiques rapides (L2, R2, autre stick) ; R2 à fond avec la variante du jeu quand L2 est tenue
        PackJeu("fc24", "dynamique", "Dynamique", "feintefine", "feintecourse", "pression", "fond"),
        PackJeu("f1", "dynamique", "Dynamique", "vifbrake", "vive", "", "fond"),
        PackJeu("dav", "dynamique", "Dynamique", "strafevif", "vifvisee", "rapide", "fond"),
        PackJeu("w3", "dynamique", "Dynamique", "combatcam", "vifparade", "vive", "fond"),
        PackJeu("nba2k26", "dynamique", "Dynamique", "mouvfin", "mouvdrib", "vive", "fond"),
        PackJeu("swo", "dynamique", "Dynamique", "visecam", "marche", "vive", "fond"),
        PackJeu("horizon", "dynamique", "Dynamique", "visecam", "marche", "vive", "fond"),
        PackJeu("cp2077", "competitif", "Compétitif", "vif", "vive", "vive", "rapide"),
        PackJeu("cp2077", "confort", "Confort", "", "visee", "progressive", ""),
        PackJeu("cp2077", "precision", "Précision", "furtif", "fine", "", "precision"),
        PackJeu("cp2077", "dynamique", "Dynamique", "visecam", "marche", "vive", "fond")
    )

    private fun packsDuJeu(g: JeuReglage) = PACKS_JEU.filter { it.jeu == g.id }

    /** Pack choisi pour un jeu (null = préréglage du jeu). */
    private fun packChoisi(g: JeuReglage): PackJeu? =
        getSharedPreferences("etat", MODE_PRIVATE).getString("packJeu_${scufProfile}_${g.id}", null)?.let { id -> PACKS_JEU.firstOrNull { it.jeu == g.id && it.id == id } }

    /**
     * Règle d'un coup les deux sticks et L2 / R2 d'un jeu selon un pack (null = préréglage du jeu) : tout est préparé, puis une seule écriture dans la manette.
     */
    private fun packAppliquer(g: JeuReglage, pack: PackJeu?, essai: Int = 0) {
        if (essai == 0) remplirReglesSticks(g, pack)
        if (!layersReady()) {
            if (scuf.ready && essai < 3) main.postDelayed({ packAppliquer(g, pack, essai + 1) }, 3000)
            return
        }
        for (side in 0..1) {
            // Un stick que le pack ne fixe pas suit le préréglage du jeu : réglage de son type de capuchon s'il est choisi, sinon préréglage du jeu avec ses changements automatiques
            val r = reglageStickPack(g, side, pack)
            val base = r?.base ?: OBJECTIFS_JEU[g.id]?.let { if (side == 0) it.first else it.second } ?: "equilibre"
            actionStickAppliquer(side, base, jeuId = g.id, reglageId = r?.id, sansEcriture = true, completer = true)
        }
        for (side in 0..1) {
            val rid = (if (side == 0) pack?.l2 else pack?.r2).orEmpty()
            val r = REGLAGES_GACHETTES.firstOrNull { it.jeu == g.id && it.side == side && it.id == rid }
            actionGachetteAppliquer(side, r?.base ?: reglagesOrigine(g)["act$side"], jeuId = g.id, reglageId = r?.id, sansEcriture = true, completer = true)
        }
        saveState()
        verifSilencieuse = true
        applyLayers()
        val nomPack = "${g.nom} — pack ${pack?.nom ?: "préréglage du jeu"}"
        dernierChangementStick = "$nomPack à ${heure()}"
        dernierChangementGachette = "$nomPack à ${heure()}"
        setStreams(modeFor(currentTab))
        main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 1500)
    }

    /** Carte de l'onglet Préréglages : un pack par jeu (préréglage du jeu, compétitif, confort, précision, dynamique), appliqué automatiquement à l'activation du jeu. */
    private fun packsCard(): View {
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val v = mutableListOf<View>(
            title("📦 Packs par jeu"),
            body("Pour chaque jeu, un pack règle d'un coup les deux sticks et L2 / R2 avec leurs variantes (précision en plus quand une gâchette est tenue). Le pack choisi s'applique tout de suite si le jeu est activé, et automatiquement à chaque activation du jeu ensuite.")
        )
        for (g in JEUX_REGLAGE) {
            val packs = packsDuJeu(g)
            if (packs.isEmpty()) continue
            val choisi = packChoisi(g)
            val actif = jeuReglageActif(g, pr)
            v.add(label("${g.emoji} ${g.nom}" + if (actif) " · activé" else ""))
            v.add(spinner(listOf("Préréglage du jeu") + packs.map { it.nom }, if (choisi == null) 0 else packs.indexOf(choisi) + 1) { k ->
                val nouveau = if (k == 0) null else packs[k - 1]
                prefs.edit().apply { if (nouveau == null) remove("packJeu_${pr}_${g.id}") else putString("packJeu_${pr}_${g.id}", nouveau.id) }.apply()
                if (jeuReglageActif(g, pr)) packAppliquer(g, nouveau) else rebuildKeepScroll()
            })
            v.add(body(RESUMES_PACKS[choisi?.id ?: "jeu"] ?: ""))
        }
        v.add(body("Ce sont des valeurs que j'ai choisies d'après les commandes des jeux, à ajuster ensuite dans les cartes « Action de chaque stick » et « Action de chaque gâchette »."))
        return card(*v.toTypedArray())
    }

    private fun jeuxCard(): View {
        val pr = scufProfile
        val actifs = JEUX_REGLAGE.filter { jeuReglageActif(it, pr) }
        val vues = ArrayList<View>()
        vues.add(title("🎮 Préréglages de jeux" + if (actifs.isNotEmpty()) " — ${actifs.joinToString(", ") { it.nom }}" else ""))
        JEUX_REGLAGE.forEach { g ->
            vues.add(switchRow("${g.emoji} ${g.nom}", jeuReglageActif(g, pr)) { on ->
                if (!layersReady()) { rebuildKeepScroll(); return@switchRow }
                if (on) jeuReglageActiver(g) else jeuReglageRetirer(g)
            })
        }
        vues.add(body("Un interrupteur par jeu : il règle d'un coup, pour le profil ${pr + 1}, les courbes, les zones mortes, l'anti-dérive (forme ronde) et choisit le préréglage de sensibilité des sticks et de course des gâchettes. Tes autres modes (Boost…) restent actifs. Désactiver remet tes réglages d'avant. Ce sont des valeurs que j'ai choisies pour chaque jeu, pas un calcul : ajuste-les ensuite à ta main."))
        actifs.forEach { vues.add(body("${it.emoji} ${it.nom} : ${it.resume}")) }
        vues.add(button("Refaire les préréglages de tous les jeux") {
            val n = refairePreReglagesJeux()
            toast("$n préréglages de jeux refaits avec toutes les courbes")
            rebuildKeepScroll()
        })
        return card(*vues.toTypedArray())
    }

    // ---------- Entrées manette ----------

    // ----- Essai de mesure : fréquence réelle et rapidité d'appui -----
    private var mesureOn = false
    private val mesureMouv = ArrayList<Long>()
    private val mesureAppuis = ArrayList<Long>()
    private var mesureDernier = "—"
    private var mesureMaxHz = 0
    private var mesureTexte: TextView? = null
    // Résolution réelle : valeurs distinctes vues par axe (X, Y, Z, RZ, gâchette G, gâchette D)
    private val mesureAxes = listOf(MotionEvent.AXIS_X, MotionEvent.AXIS_Y, MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ, MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER)
    private val mesureNomsAxes = listOf("Stick gauche X", "Stick gauche Y", "Stick droit X", "Stick droit Y", "Gâchette gauche", "Gâchette droite")
    private val mesureValeurs = List(6) { java.util.TreeSet<Float>() }

    private fun mesureResolution(): String = mesureValeurs.indices.joinToString("\n") { i ->
        val v = mesureValeurs[i].toList()
        if (v.size < 3) "${mesureNomsAxes[i]} : pas assez de valeurs (${v.size})"
        else {
            var pas = Float.MAX_VALUE
            for (k in 1 until v.size) { val d = v[k] - v[k - 1]; if (d > 1e-5f && d < pas) pas = d }
            val plage = if (i < 4) 2f else 1f
            val niveaux = (plage / pas + 1).toDouble()
            val bits = Math.log(niveaux) / Math.log(2.0)
            "${mesureNomsAxes[i]} : ${v.size} valeurs vues, pas ${"%.5f".format(pas)} ≈ ${niveaux.toInt()} niveaux ≈ ${"%.1f".format(bits)} bits"
        }
    }
    private val mesureTick = object : Runnable {
        override fun run() {
            if (!mesureOn) return
            val now = android.os.SystemClock.uptimeMillis()
            val hz = mesureMouv.count { it >= now - 1000 }
            if (hz > mesureMaxHz) mesureMaxHz = hz
            val ap = mesureAppuis
            var minInt = Long.MAX_VALUE
            for (i in 1 until ap.size) minInt = minOf(minInt, ap[i] - ap[i - 1])
            var best = 0
            var j = 0
            for (i in ap.indices) { while (ap[i] - ap[j] >= 1000) j++; best = maxOf(best, i - j + 1) }
            val vue = controllers()
            val etat = if (vue.isEmpty()) "⚠ Le téléphone ne voit AUCUNE manette de jeu : rien ne peut être mesuré. Branche la manette en USB (OTG) ou appaire-la en Bluetooth au téléphone (une manette connectée à la PS5 n'est pas vue).\n\n"
                else "Manette vue par le téléphone : ${vue.joinToString { it.name }}\n" +
                    (if (mesureMouv.isEmpty() && ap.isEmpty()) "Aucun signal reçu pour l'instant : bouge un stick ou appuie sur un bouton.\n" else "") + "\n"
            mesureTexte?.text = etat + "Résolution réelle des axes (tourne chaque stick lentement en grands cercles, appuie à fond et relâche chaque gâchette) :\n" + mesureResolution() + "\n\nSticks : $hz Hz (dernière seconde), maximum $mesureMaxHz Hz\n" +
                "Boutons : ${ap.size} appuis, dernier : $mesureDernier\n" +
                "Intervalle le plus court : " + (if (minInt == Long.MAX_VALUE) "—" else "$minInt ms") +
                "\nMeilleur : $best appuis en 1 s"
            main.postDelayed(this, 250)
        }
    }

    private fun mesureCard(): View {
        val t = body("Branche la manette au téléphone en USB (OTG), en mode PS5, active l'essai et tourne chaque stick lentement en grands cercles : l'appli compte les valeurs différentes de chaque axe pour en déduire la vraie résolution (256 niveaux = 8 bits). Pour la fréquence, bouge vite un stick en rond.")
        val txt = body("Essai arrêté").apply { textSize = 15f }
        mesureTexte = txt
        return card(title("📏 Essai de mesure (résolution, polling, boutons)"), t,
            button(if (mesureOn) "Arrêter l'essai" else "Démarrer l'essai") {
                mesureOn = !mesureOn
                main.removeCallbacks(mesureTick)
                if (mesureOn) { mesureMouv.clear(); mesureAppuis.clear(); mesureValeurs.forEach { it.clear() }; mesureMaxHz = 0; mesureDernier = "—"; main.post(mesureTick) }
                rebuildKeepScroll()
            },
            button("Remettre à zéro") { mesureMouv.clear(); mesureAppuis.clear(); mesureValeurs.forEach { it.clear() }; mesureMaxHz = 0; mesureDernier = "—" },
            txt)
    }

    private fun isFromController(src: Int) =
        (src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
        (src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (analyseMode != 0 && isFromController(ev.source) && ev.action == MotionEvent.ACTION_MOVE) analyseEchantillon(ev)
        if (mesureOn && isFromController(ev.source) && ev.action == MotionEvent.ACTION_MOVE) {
            for (h in 0 until ev.historySize) {
                mesureMouv.add(ev.getHistoricalEventTime(h))
                for (i in mesureAxes.indices) mesureValeurs[i].add(ev.getHistoricalAxisValue(mesureAxes[i], h))
            }
            mesureMouv.add(ev.eventTime)
            for (i in mesureAxes.indices) mesureValeurs[i].add(ev.getAxisValue(mesureAxes[i]))
        }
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

        detectAxes(ev.getAxisValue(MotionEvent.AXIS_HAT_X), ev.getAxisValue(MotionEvent.AXIS_HAT_Y), lt, rt)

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
        if (mesureOn && (isFromController(ev.source) || KeyEvent.isGamepadButton(ev.keyCode)) && ev.keyCode != KeyEvent.KEYCODE_BACK) {
            if (ev.action == KeyEvent.ACTION_DOWN && ev.repeatCount == 0) { mesureAppuis.add(ev.eventTime); mesureDernier = keyName(ev.keyCode) }
            return true
        }
        val fromPad = isFromController(ev.source) || KeyEvent.isGamepadButton(ev.keyCode)
        val captureTab = currentTab == 5 || detector != null
        if (fromPad && captureTab && ev.keyCode != KeyEvent.KEYCODE_BACK) {
            val down = ev.action == KeyEvent.ACTION_DOWN
            if (down) pressed.add(ev.keyCode) else pressed.remove(ev.keyCode)
            lamps[ev.keyCode]?.on = down
            if (down && ev.repeatCount == 0) {
                val n = keyName(ev.keyCode)
                lastKeyText?.text = "Dernière touche : $n"
                paddleCheckText?.text = "Touche reçue : $n"
                onDetected(n)
            }
            if (!down && pressed.isEmpty() && axisTarget == null) detector?.released()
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

    /** Sous-menu repliable : toucher le titre déplie ou replie son contenu. */
    private fun repliable(titre: String, contenu: List<View>, ouvert: Boolean = true, couleur: Int = ACCENT): View {
        val corps = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (ouvert) View.VISIBLE else View.GONE
            contenu.forEach { addView(it) }
        }
        val entete = TextView(this).apply {
            text = (if (ouvert) "▾ " else "▸ ") + titre
            textSize = 15f; setTextColor(couleur); typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(8), 0, dp(8))
        }
        entete.setOnClickListener {
            val voir = corps.visibility != View.VISIBLE
            corps.visibility = if (voir) View.VISIBLE else View.GONE
            entete.text = (if (voir) "▾ " else "▸ ") + titre
        }
        return LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(entete); addView(corps) }
    }

    private fun card(vararg children: View): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(CARD, dp(14).toFloat())
        setPadding(dp(12), dp(8), dp(12), dp(8))
        children.forEach {
            addView(it)
            // Les courbes ont une largeur limitée : on les centre
            if (it is EditablePointsView || it is PointsView || it is CurveView)
                it.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { gravity = Gravity.CENTER_HORIZONTAL }
        }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        // Carte repliable : un appui sur le titre la replie / déplie (état mémorisé)
        val t = children.firstOrNull() as? TextView
        if (t != null && t.tag == "titre" && children.size > 1) {
            val base = t.text.toString()
            val key = "pli_" + base.substringBefore(" (").substringBefore(" — actif").substringBefore(" — profil")
            val prefs = getSharedPreferences("etat", MODE_PRIVATE)
            // Déplier rend à chaque élément sa visibilité d'avant : certains sont masqués exprès
            val avant = mutableMapOf<View, Int>()
            // En-tête sur deux lignes : titre en gras, détail (après « — ») en petit et grisé
            val principal = base.substringBefore(" — ")
            val detail = if (" — " in base) base.substringAfter(" — ") else ""
            t.gravity = Gravity.CENTER_VERTICAL
            t.minHeight = dp(46)
            t.setPadding(0, dp(6), 0, dp(6))
            fun appliquer(replie: Boolean) {
                val sb = android.text.SpannableStringBuilder()
                sb.append(if (replie) "▸  " else "▾  ")
                sb.setSpan(android.text.style.ForegroundColorSpan(ACCENT), 0, sb.length, 0)
                val d0 = sb.length
                sb.append(principal)
                if (detail.isNotEmpty()) {
                    sb.append("\n")
                    val d1 = sb.length
                    sb.append(detail)
                    sb.setSpan(android.text.style.RelativeSizeSpan(0.82f), d1, sb.length, 0)
                    sb.setSpan(android.text.style.StyleSpan(Typeface.NORMAL), d1, sb.length, 0)
                    sb.setSpan(android.text.style.ForegroundColorSpan(MUTED), d1, sb.length, 0)
                }
                t.text = sb
                for (i in 1 until childCount) {
                    val c = getChildAt(i)
                    if (replie) { avant.getOrPut(c) { c.visibility }; c.visibility = View.GONE }
                    else avant.remove(c)?.let { c.visibility = it }
                }
            }
            appliquer(prefs.getBoolean(key, false))
            t.setOnClickListener {
                val r = !prefs.getBoolean(key, false)
                prefs.edit().putBoolean(key, r).apply()
                appliquer(r)
            }
        }
    }

    private fun title(s: String) = TextView(this).apply {
        tag = "titre"
        text = s; textSize = 15f; setTextColor(TEXT); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, dp(4))
    }

    private fun body(s: String) = TextView(this).apply {
        text = s; textSize = 12.5f; setTextColor(MUTED); setPadding(0, dp(1), 0, dp(5)); setLineSpacing(0f, 1.1f)
    }

    private fun label(s: String) = TextView(this).apply {
        text = s; textSize = 13f; setTextColor(TEXT); setPadding(0, dp(5), 0, dp(1))
    }

    private fun button(s: String, onClick: () -> Unit) = Button(this).apply {
        text = s; isAllCaps = false; setTextColor(0xFF000000.toInt()); textSize = 13f
        background = rounded(ACCENT, dp(18).toFloat())
        compact(this)
        setOnClickListener { onClick() }
        // En horizontal, le bouton garde la largeur de son texte au lieu de toute la ligne
        layoutParams = LinearLayout.LayoutParams(
            if (paysage()) ViewGroup.LayoutParams.WRAP_CONTENT else ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6); gravity = Gravity.CENTER_HORIZONTAL }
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

    /** Un choix d'une liste longue : libellé complet (dans le champ), section, libellé court (dans la fenêtre) et sous-titre. */
    private class ChoixItem(val complet: String, val groupe: String, val court: String, val sous: String = "")

    /**
     * Remplace un menu déroulant trop long : un champ qui ouvre une fenêtre avec une section repliable par jeu, des sous-titres et le choix actuel coché.
     * L'indice renvoyé est celui de la liste d'origine : les appelants gardent leur logique.
     */
    private fun choixGroupe(titre: String, items: List<ChoixItem>, selected: Int, onSelect: (Int) -> Unit): View {
        var courant = selected.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        fun texteDe(i: Int) = items.getOrNull(i)?.complet ?: ""
        fun couleurDe(i: Int) = if (items.getOrNull(i)?.complet == "Rien") MUTED else ACCENT
        val texte = TextView(this).apply {
            text = texteDe(courant); textSize = 14f; setTextColor(couleurDe(courant))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val fleche = TextView(this).apply { text = "▾"; textSize = 16f; setTextColor(MUTED); setPadding(dp(8), 0, 0, 0) }
        val champ = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(BG, dp(10).toFloat())
            setPadding(dp(12), dp(10), dp(12), dp(10))
            minimumHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2); bottomMargin = dp(4) }
            addView(texte); addView(fleche)
        }
        champ.setOnClickListener {
            ouvrirChoixGroupe(titre, items, courant) { i ->
                courant = i
                texte.text = texteDe(i); texte.setTextColor(couleurDe(i))
                onSelect(i)
            }
        }
        return champ
    }

    private fun ouvrirChoixGroupe(titre: String, items: List<ChoixItem>, sel: Int, onChoix: (Int) -> Unit) {
        val groupes = LinkedHashMap<String, MutableList<Int>>()
        items.forEachIndexed { i, x -> groupes.getOrPut(x.groupe) { ArrayList() }.add(i) }
        val liste = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(4), dp(14), dp(10)) }
        var dialog: AlertDialog? = null
        var ligneChoisie: View? = null
        val groupeChoisi = items.getOrNull(sel)?.groupe
        val premier = groupes.keys.firstOrNull()
        for ((nom, indices) in groupes) {
            val corps = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            // Sous-titres : les entrées de même sorte sont regroupées, dans l'ordre où elles apparaissent
            for (rang in indices.map { items[it].sous }.distinct()) {
                if (rang.isNotEmpty()) corps.addView(TextView(this).apply {
                    text = rang; textSize = 12f; setTextColor(MUTED); typeface = Typeface.DEFAULT_BOLD
                    setPadding(dp(4), dp(10), 0, dp(2))
                })
                for (i in indices.filter { items[it].sous == rang }) {
                    val choisi = i == sel
                    val ligne = TextView(this).apply {
                        text = (if (choisi) "✓  " else "") + items[i].court
                        textSize = 14f; setTextColor(if (choisi) ACCENT else TEXT)
                        if (choisi) typeface = Typeface.DEFAULT_BOLD
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(12), dp(10), dp(8), dp(10)); minimumHeight = dp(44)
                        setOnClickListener { dialog?.dismiss(); onChoix(i) }
                    }
                    if (choisi) ligneChoisie = ligne
                    corps.addView(ligne)
                }
            }
            // Ouvertes : les actions de base et la section du choix actuel ; les autres jeux restent repliés
            corps.visibility = if (nom == groupeChoisi || nom == premier) View.VISIBLE else View.GONE
            val entete = TextView(this).apply {
                textSize = 15f; setTextColor(ACCENT); typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(44)
                setPadding(0, dp(8), 0, dp(4))
            }
            fun majEntete() { entete.text = (if (corps.visibility == View.VISIBLE) "▾  " else "▸  ") + nom + "  (" + indices.size + ")" }
            majEntete()
            entete.setOnClickListener { corps.visibility = if (corps.visibility == View.VISIBLE) View.GONE else View.VISIBLE; majEntete() }
            liste.addView(entete); liste.addView(corps)
        }
        val defil = ScrollView(this).apply { addView(liste) }
        val vue = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(CARD, dp(14).toFloat()) }
        vue.addView(TextView(this).apply { text = titre; textSize = 15f; setTextColor(TEXT); typeface = Typeface.DEFAULT_BOLD; setPadding(dp(18), dp(14), dp(18), dp(4)) })
        vue.addView(defil)
        val d = AlertDialog.Builder(this).setView(vue).create()
        dialog = d
        d.show()
        d.window?.setBackgroundDrawable(rounded(CARD, dp(14).toFloat()))
        defil.post { ligneChoisie?.let { r -> defil.scrollTo(0, ((r.parent as? View)?.top ?: 0) + r.top - dp(90)) } }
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
