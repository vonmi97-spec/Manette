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

class MainActivity : Activity(), InputManager.InputDeviceListener, ScufBle.Listener {

    internal lateinit var store: ProfileStore
    internal lateinit var inputManager: InputManager
    internal lateinit var content: LinearLayout
    internal lateinit var statusText: TextView
    internal lateinit var profileText: TextView
    internal var currentTab = 0

    // Vues du testeur (non nulles seulement sur l'onglet Test)
    internal var leftStick: StickView? = null
    internal var rightStick: StickView? = null
    internal var l2View: TriggerView? = null
    internal var r2View: TriggerView? = null

    internal var rootView: LinearLayout? = null
    internal var scrollView: ScrollView? = null
    internal var topBar: LinearLayout? = null

    internal lateinit var headerState: TextView
    internal var scufActive: Int? = null

    // Liaison directe avec la mémoire de la manette
    internal lateinit var scuf: ScufBle
    internal val bleLog = ArrayDeque<String>()
    internal var bleState = "Non connectée"
    internal var bleStateText: TextView? = null
    internal var bleLogText: TextView? = null
    internal var lastRemap: List<Pair<Int, Int?>> = emptyList()
    internal var scufProfile = 0
    internal val cfg = mutableMapOf<String, ByteArray>()
    internal var scufSerial: String? = null
    /** Informations standard lues dans la manette (fabricant, modèle, matériel, firmware, logiciel), et réponse brute de la commande d'infos pour le cas où rien n'est fourni. */
    internal var scufInfos: Map<String, String> = emptyMap()
    internal var scufInfosLues = false
    internal var scufInfoBrute: String? = null
    internal var scufBattery: Int? = null
    internal var configBox: LinearLayout? = null
    internal val stickType = intArrayOf(0, 0)
    internal val stickSens = intArrayOf(100, 100)
    internal val stickDz = intArrayOf(5, 5)
    internal val refreshCfg = Runnable { refreshConfig() }
    internal val rebuildR = Runnable { rebuildKeepScroll() }

    // Noms appris des codes (sorties = actions, entrées = boutons physiques)
    internal val outNames = mutableMapOf<Int, String>()
    internal val inNames = mutableMapOf<Int, String>()

    /** Enregistre l'erreur d'un plantage pour l'afficher à l'ouverture suivante. */
    internal fun installCrashReporter() {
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

    internal fun showLastCrash() {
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
    internal fun pleinEcran() {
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
        if (hasFocus) try { pleinEcran() } catch (_: Throwable) { }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        getSharedPreferences("etat", MODE_PRIVATE).edit().remove("iaCle").apply()   // la fonction IA est retirée : la clé Gemini enregistrée est effacée
        installCrashReporter()
        try { pleinEcran() } catch (_: Throwable) { }
        store = ProfileStore(this)
        scuf = ScufBle(applicationContext, this)
        loadNames()
        try { loadState() } catch (_: Throwable) { getSharedPreferences("etat", MODE_PRIVATE).edit().clear().apply() }
        try { creerPreReglagesGachettesUneFois() } catch (_: Throwable) { }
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
        try { publierRaccourcis() } catch (_: Throwable) { }
        if (savedInstanceState == null) jeuDemandeDepuis(intent)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        jeuDemandeDepuis(intent)
    }

    // ----- Raccourcis d'accueil : appui long sur l'icône de l'appli = un raccourci par jeu ; un tap ouvre l'appli et applique le préréglage une fois la manette prête -----
    internal var jeuDemande: String? = null

    override fun onResume() {
        super.onResume()
        inputManager.registerInputDeviceListener(this, Handler(Looper.getMainLooper()))
        refreshHeader()
        if (::content.isInitialized) setStreams(modeFor(currentTab))
        majMaintien(true)
    }

    override fun onDestroy() {
        super.onDestroy()
        try { stopService(android.content.Intent(this, SuiviService::class.java)) } catch (_: Throwable) { }
        scuf.listener = null
        scuf.disconnect()
    }

    override fun onPause() {
        super.onPause()
        setStreams((if (gachettesSuiviActif()) 2 else 0) or (if (sticksSuiviActif()) 1 else 0))
        saveState()
        inputManager.unregisterInputDeviceListener(this)
        store.save()
        majMaintien()
    }

    override fun onInputDeviceAdded(deviceId: Int) { refreshHeader(); if (currentTab == 0) showTab(0) }
    override fun onInputDeviceRemoved(deviceId: Int) { refreshHeader(); if (currentTab == 0) showTab(0) }
    override fun onInputDeviceChanged(deviceId: Int) { refreshHeader() }

    internal fun refreshHeader() {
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

    internal fun enAvance() = when (currentTab) { 2 -> stickSub == 1; 3 -> trigSub == 1; else -> false }

    internal fun ouvrirAvance(oui: Boolean) {
        when (currentTab) {
            2 -> stickSub = if (oui) 1 else 0
            3 -> trigSub = if (oui) 1 else 0
        }
        showTab(currentTab)
    }

    /** Un cran en arrière : Avancé → écran simple → accueil. Faux si on est déjà à l'accueil. */
    internal fun reculer(): Boolean {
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
    internal fun refreshBarre() {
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
        if (currentTab in 2..3 && !enAvance()) ajouter(pastille("Avancé", CARD, ACCENT) { ouvrirAvance(true) })
        if (currentTab != 5) {
            val couleur = listOf(0xFF2F5BFF.toInt(), 0xFF9A9CA3.toInt(), 0xFF4CD137.toInt())[scufProfile]
            val nom = android.text.SpannableString("●  Profil ${scufProfile + 1} ▾")
            nom.setSpan(android.text.style.ForegroundColorSpan(couleur), 0, 1, 0)
            ajouter(pastille(nom, CARD, TEXT) { choisirProfil() })
        }
    }

    internal fun barButton(texte: String, onClick: () -> Unit) = TextView(this).apply {
        text = texte; textSize = 12f; setTextColor(TEXT); gravity = Gravity.CENTER_VERTICAL; maxLines = 2
        ellipsize = android.text.TextUtils.TruncateAt.END
        setPadding(dp(14), dp(2), dp(14), dp(2)); background = rounded(CARD, dp(14).toFloat())
        setOnClickListener { onClick() }
    }

    internal fun choisirProfil() {
        if (jeuTousEnCours) { toast("Patiente : un jeu se règle sur les 3 profils"); return }
        val noms = Array(3) { "Profil ${it + 1}" + if (scufActive == it) "  (actif sur la manette)" else "" }
        AlertDialog.Builder(this).setTitle("Profil à régler")
            .setSingleChoiceItems(noms, scufProfile) { d, i ->
                d.dismiss()
                if (i != scufProfile) { scufProfile = i; if (scuf.ready) readConfig(i); refreshHeader(); rebuildKeepScroll() }
            }
            .setNegativeButton("Annuler", null).show()
    }

    // ---------- Onglets ----------

    internal fun showTab(i: Int) {
        currentTab = i
        refreshHeader()
        leftStick = null; rightStick = null; l2View = null; r2View = null
        bleStateText = null; bleLogText = null; configBox = null; controllerView = null
        inversionSwitch = null
        liveL = null; liveR = null; liveT = emptyList(); liveInfo = null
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

    // ---------- Écriture dans la mémoire SCUF ----------

    internal var scufSection = 0
    internal var controllerView: ControllerView? = null

    // ----- Vérification : relecture de la manette et comparaison avec ce qui a été envoyé -----
    internal val verifyExpect = mutableMapOf<String, ByteArray>()
    internal val verifyRun = Runnable { verifyNow() }
    /** Vrai quand les réglages viennent d'un changement d'action de gâchette : la vérification reste silencieuse (sauf si un réglage n'est pas confirmé). */
    internal var verifSilencieuse = false

    /** Moment du dernier envoi d'écriture et de la dernière lecture reçue, par bloc (code:profil:côté). */
    internal val envoiMs = mutableMapOf<String, Long>()
    internal val lectureMs = mutableMapOf<String, Long>()
    /** Vrai pendant un changement automatique : les blocs déjà en place dans la manette ne sont pas réécrits. */
    internal var ecritureMinimale = false

    // ----- Mouvements en direct -----

    internal var liveL: StickView? = null
    internal var liveR: StickView? = null
    internal var liveT: List<TriggerView> = emptyList()
    internal var liveInfo: TextView? = null
    internal var streaming = 0
    internal val trigMax = IntArray(4) { 1 }

    override fun onStream(payload: ByteArray) {
        if (payload.size < 2) return
        when (payload[0].toInt()) {
            8 -> if (payload.size >= 18) {
                fun v(i: Int) = ((payload[2 + i * 2].toInt() and 0xFF) or (payload[3 + i * 2].toInt() shl 8)).toShort() / 32768f
                liveL?.let { it.zoneInt = zone16(0x11, 0, 0); it.zoneExt = zone16(0x11, 0, 2); it.preset = zonesDePreset(0x11, 0) }
                liveR?.let { it.zoneInt = zone16(0x11, 1, 0); it.zoneExt = zone16(0x11, 1, 2); it.preset = zonesDePreset(0x11, 1) }
                liveL?.set(v(0), v(1), v(2), v(3), 0)
                liveR?.set(v(4), v(5), v(6), v(7), 0)
                suiviSticks(floatArrayOf(kotlin.math.hypot(v(0), v(1)), kotlin.math.hypot(v(4), v(5))))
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
    internal var stickSub = 0

    // ----- Écran Gâchettes : page simple + Avancé -----
    internal var trigSub = 0

    internal val SENSIBILITES = listOf(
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

    internal var sensCible = 0
    internal var courseCible = 0

    // ----- Onglet Préréglages : tout ce qui s'applique en un appui -----

    internal var socdMode: Int? = null

    // ----- Fréquence d'affichage (60 / 120 Hz) -----

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        try { applyRefresh() } catch (_: Throwable) { }
        refreshHeader()
        // attendre la nouvelle mise en page pour mesurer la hauteur disponible
        main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 250)
    }

    /** Dernière table d'assignation reçue, telle quelle (diagnostic). */
    internal var tableBrute = ""
    /** Profil et boutons à contrôler à la prochaine relecture après une remise en état. */
    internal var attenteStandard: Pair<Int, List<Int>>? = null

    // ----- Mémo de mes zones mortes (sticks et gâchettes) -----

    internal val dernierAppliZone = mutableMapOf<String, Long>()

    // ----- Zones ajoutées aux préréglages : « +N % » ajouté aux zones calculées par les préréglages -----

    internal var verifEnCours: Triple<Int, Int?, Boolean>? = null

    internal var pollingIdx: Int? = null

    internal fun rebuildKeepScroll() {
        val sv = content.parent as? ScrollView
        val y = sv?.scrollY ?: 0
        showTab(currentTab)
        sv?.post { sv.scrollTo(0, y) }
    }

    // ----- Préréglages (intégrés, « Personnalisé » et préréglages enregistrés) -----

    internal val presetSel = mutableMapOf<String, Int>()
    internal val customPts = mutableMapOf<String, List<Pair<Int, Int>>>()
    internal val customBase = mutableMapOf<String, List<Pair<Int, Int>>>()
    internal val customSens = mutableMapOf<String, Int>()


    // ----- Inversion des gâchettes -----

    internal var inversionSwitch: android.widget.Switch? = null
    /** Profil de la dernière table d'assignation reçue de la manette (-1 : aucune depuis l'ouverture). */
    internal var remapProfile = -1

    // ----- Maintien en arrière-plan : tant que la manette est connectée et qu'un changement automatique est actif, un service de premier plan garde l'appli vivante écran éteint -----
    internal var maintienDemande = false

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 42 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) pickDevice()
        else if (requestCode == 42) toast("Autorisation Bluetooth nécessaire")
        else if (requestCode == 43) infoMaintien()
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
        majMaintien()
    }

    override fun onInfos(infos: Map<String, String>) {
        scufInfosLues = true
        if (infos.isNotEmpty()) scufInfos = infos
        saveState()
        scheduleRefresh()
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
                updateLayout()
                scheduleRefresh()
            }
            ScufProtocol.BATTERY -> if (payload.size > 3) {
                scufBattery = payload[3].toInt() and 0xFF
                onState("Prête ✔ — batterie $scufBattery %"); scheduleRefresh()
            }
            ScufProtocol.DEVICE_INFO -> { scufSerial = asciiRun(payload); scufInfoBrute = ScufProtocol.hex(payload); scheduleRefresh() }
            ScufProtocol.ACTIVE_PROFILE -> if (payload.size > 3) {
                scufActive = (payload[3].toInt() and 0xFF).coerceIn(0, 2)
                // Pendant un réglage sur les 3 profils, le profil édité est géré par la séquence
                if (!jeuTousEnCours) { scufProfile = scufActive!!; readConfig(scufProfile) }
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

    internal val main = android.os.Handler(android.os.Looper.getMainLooper())

    internal val trigMode = intArrayOf(0, 0)
    internal val trigStart = intArrayOf(0, 0)
    internal val trigEnd = intArrayOf(100, 100)
    // Modes de gâchette puis mêmes formes que les sticks (indices >= TRIG_MODES.size)
    internal val TRIG_ALL: List<String> = TRIG_MODES.toList() + Curve.values().map { "Forme : " + it.label }

    // ----- Préréglages de jeu : un interrupteur applique tous les réglages (valeurs choisies pour le jeu, pas un calcul de l'appli) -----

    internal val gachetteTenue = BooleanArray(2)
    internal val gachetteVal = FloatArray(2)
    internal var dernierAuto = 0L
    internal var dernierSignal = 0L
    internal var infoMaj = 0L
    internal var dernierChangementGachette = "aucun pour l'instant"
    internal var suiviInfo: TextView? = null
    internal val actionVoulue = arrayOfNulls<String>(2)
    internal val autoPlanifie = Runnable { appliquerVoulues() }
    internal val infoTick = object : Runnable {
        override fun run() {
            val t = suiviInfo ?: return
            if (!t.isAttachedToWindow) return
            majInfoSuivi(true)
            main.postDelayed(this, 500)
        }
    }

    internal val autreStickPousse = BooleanArray(2)

    internal val autreStickDepuis = LongArray(2)

    // ----- Valeur d'une règle (menus « Quand je… passe à ») : une action seule (« precis », « tir »…) ou une entrée 🎮 d'un jeu, « jeu:réglage » (« jeu:base » = préréglage du jeu) -----

    /** Le premier réglage de chaque stick vient du préréglage du jeu (OBJECTIFS_JEU) ; ceux-ci sont d'autres façons de jouer (hypothèses d'après les commandes des jeux, à vérifier en jeu). */
    internal val REGLAGES_STICKS_BASE = listOf(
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
    internal val REGLAGES_STICKS: List<ReglageStick> by lazy { REGLAGES_STICKS_BASE + reglagesSticksPlus() + reglagesTournoi() }

    internal fun plusFinStick(x: String) = if (x == "reactif") "equilibre" else "precis"

    /**
     * Réglages de stick créés à partir des données déjà là (objectif, changements automatiques et réglages de chaque jeu), pas copiés d'ailleurs : hypothèses à vérifier en jeu.
     * 1. changements automatiques complets plus vifs ou plus fins que ceux du jeu (L2, R2 et l'autre stick tous réglés) ;
     * 2. une variante pour chaque source (L2, R2, autre stick) qui n'en avait pas encore dans ce jeu ;
     * 3. un réglage seul pour chaque objectif (précis, équilibré, vif) qui n'en avait pas.
     */
    internal fun reglagesSticksPlus(): List<ReglageStick> {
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

    internal val stickVoulu = arrayOfNulls<String>(2)
    internal val raisonStick = arrayOfNulls<String>(2)
    internal var dernierChangementStick = "aucun pour l'instant"

    internal val raisonAuto = arrayOfNulls<String>(2)

    /** Vrai pendant qu'un jeu se règle sur les trois profils : le profil édité change tout seul, on ne touche à rien d'autre. */
    internal var jeuTousEnCours = false


    // ---------- Entrées manette ----------

    internal fun isFromController(src: Int) =
        (src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
        (src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (isFromController(ev.source) && ev.action == MotionEvent.ACTION_MOVE) {
            handleMotion(ev); return true
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    internal fun handleMotion(ev: MotionEvent) {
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
}
