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

    internal fun jeuDemandeDepuis(i: android.content.Intent?) {
        val id = i?.getStringExtra("jeu") ?: return
        i?.removeExtra("jeu")
        val g = JEUX_REGLAGE.firstOrNull { it.id == id } ?: return
        jeuDemande = g.id
        toast("${g.nom} : j'attends la manette…")
        main.postDelayed({ essaiJeuDemande(0) }, 800)
    }

    /** Attend que la manette soit connectée et ses réglages lus (jusqu'à 45 s), puis applique le jeu demandé. */
    internal fun essaiJeuDemande(essai: Int) {
        val g = JEUX_REGLAGE.firstOrNull { it.id == jeuDemande } ?: return
        if (!layersReady(avertir = false)) {
            if (essai < 15) main.postDelayed({ essaiJeuDemande(essai + 1) }, 3000)
            else { jeuDemande = null; toast("${g.nom} : la manette ne répond pas, vérifie qu'elle est allumée et connectée") }
            return
        }
        jeuDemande = null
        val pr = scufProfile
        val actifs = JEUX_REGLAGE.filter { jeuReglageActif(it, pr) }
        if (actifs.size == 1 && actifs[0].id == g.id) { toast("${g.nom} est déjà appliqué sur le profil ${pr + 1}"); return }
        // Les autres jeux actifs sont retirés un par un (leurs réglages d'avant reviennent), puis celui-ci s'applique sur une base propre
        var delai = 0L
        for (o in actifs) { main.postDelayed({ jeuReglageRetirer(o) }, delai); delai += 2600L }
        main.postDelayed({ jeuReglageActiver(g) }, delai)
    }

    internal fun noterJeuRecent(id: String) {
        val pf = getSharedPreferences("etat", MODE_PRIVATE)
        val liste = (listOf(id) + pf.getString("jeuxRecents", "")!!.split(",").filter { it.isNotEmpty() && it != id }).take(8)
        pf.edit().putString("jeuxRecents", liste.joinToString(",")).apply()
        publierRaccourcis()
    }

    /** Un raccourci par jeu, les derniers utilisés en premier (le lanceur n'en montre que 4 ou 5). */
    internal fun publierRaccourcis() {
        val sm = getSystemService(android.content.pm.ShortcutManager::class.java) ?: return
        val recents = getSharedPreferences("etat", MODE_PRIVATE).getString("jeuxRecents", "")!!.split(",")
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

    internal fun iconeEmoji(emoji: String): android.graphics.drawable.Icon = try {
        val t = 192
        val bmp = android.graphics.Bitmap.createBitmap(t, t, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        c.drawCircle(t / 2f, t / 2f, t / 2f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = BG })
        val pt = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textSize = t * 0.5f; textAlign = android.graphics.Paint.Align.CENTER }
        c.drawText(emoji, t / 2f, t / 2f - (pt.fontMetrics.ascent + pt.fontMetrics.descent) / 2f, pt)
        android.graphics.drawable.Icon.createWithBitmap(bmp)
    } catch (_: Throwable) { android.graphics.drawable.Icon.createWithResource(this, applicationInfo.icon) }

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

    internal fun relire() { if (scuf.ready) readConfig(scufProfile) else { toast("Connexion à la manette…"); autoConnect() } }

    // ----- Modes combinables : jeux, sensibilité, course, anneaux, zones -----
    // Une seule sauvegarde des réglages d'origine (base_<profil>) ; la manette reçoit toujours
    // le résultat recalculé à partir de cette base et de tous les modes actifs.

    internal fun modesCard(): View {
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
    internal fun backupCard(): View {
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

    /** Interrupteurs « Réglages actifs » : chaque catégorie coupée est mise en neutre (zones à 0, courbe linéaire, anti-dérive coupée). */
    internal fun neutreCard(kind: String): View {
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

    // ----- Vérification : relecture de la manette et comparaison avec ce qui a été envoyé -----
    internal val verifyExpect = mutableMapOf<String, ByteArray>()
    internal val verifyRun = Runnable { verifyNow() }
    /** Vrai quand les réglages viennent d'un changement d'action de gâchette : la vérification reste silencieuse (sauf si un réglage n'est pas confirmé). */
    internal var verifSilencieuse = false

    internal fun startVerify() {
        main.removeCallbacks(verifyRun)
        main.postDelayed(verifyRun, 3000)
    }

    internal fun verifyNow() {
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
    internal val envoiMs = mutableMapOf<String, Long>()
    internal val lectureMs = mutableMapOf<String, Long>()
    /** Vrai pendant un changement automatique : les blocs déjà en place dans la manette ne sont pas réécrits. */
    internal var ecritureMinimale = false

    /** Vrai si le bloc [cle] contient déjà [attendu] d'après une lecture faite après notre dernière écriture : inutile de le réécrire. */
    internal fun dejaEnPlace(cle: String, attendu: ByteArray): Boolean {
        if (!ecritureMinimale) return false
        val lu = cfg[cle]?.let { if (it.size > 3) it.copyOfRange(3, it.size) else null } ?: return false
        if (lu.size < attendu.size || !lu.copyOf(attendu.size).contentEquals(attendu)) return false
        return (lectureMs[cle] ?: 0L) > (envoiMs[cle] ?: 0L)
    }

    internal fun sendCurve(read: Int, side: Int, pts: List<Pair<Int, Int>>) {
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

    internal fun sendBlock(read: Int, side: Int, data: ByteArray) {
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

    /** Remet dans la manette un réglage sauvegardé avant les modes (« clé=octets » ou « poll=n »). */
    internal fun restoreEntry(entry: String) {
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


    // ----- Mouvements en direct -----

    internal var liveL: StickView? = null
    internal var liveR: StickView? = null
    internal var liveT: List<TriggerView> = emptyList()
    internal var liveInfo: TextView? = null
    internal var streaming = 0
    internal val trigMax = IntArray(4) { 1 }

    internal fun gachettesSuiviActif(): Boolean {
        val p = getSharedPreferences("etat", MODE_PRIVATE); val pr = scufProfile
        return (0..1).any { p.contains("tient_${pr}_$it") || p.contains("relache_${pr}_$it") ||
            (0..1).any { st -> p.contains("sTient_${pr}_${it}_$st") || p.contains("sRelache_${pr}_${it}_$st") } }
    }

    /** Vrai tant qu'un stick a un réglage « quand l'autre stick est poussé ou relâché » : le flux des sticks est alors demandé. */
    internal fun sticksSuiviActif(): Boolean {
        val p = getSharedPreferences("etat", MODE_PRIVATE); val pr = scufProfile
        return (0..1).any { p.contains("sPousse_${pr}_$it") || p.contains("sRepos_${pr}_$it") ||
            (0..1).any { c -> p.contains("gPousse_${pr}_${it}_$c") || p.contains("gRepos_${pr}_${it}_$c") } }
    }

    /** Flux demandé : 0 aucun, 1 sticks, 2 gâchettes, 3 les deux (les gâchettes sont ajoutées tant qu'un réglage tenue / lâchée existe, les sticks tant qu'un réglage « autre stick » existe). */
    internal fun modeFor(tab: Int): Int {
        val base = when (tab) { 2 -> if (stickSub == 0) 1 else 0; 3 -> if (trigSub == 0) 2 else 0; else -> 0 }
        return base or (if (gachettesSuiviActif()) 2 else 0) or (if (sticksSuiviActif()) 1 else 0)
    }

    /** 0 = aucun flux, 1 = sticks, 2 = gâchettes. */
    internal fun setStreams(modeDemande: Int) {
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

    internal fun liveSticksCard(): View {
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

    /** Bouton « Forme » d'un stick ; la valeur envoyée à la manette est la position dans la liste. */
    internal fun formeButton(side: Int): View {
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

    internal fun liveTriggersCard(): View {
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
    internal fun majZonesLive() {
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

    internal fun buildSticks() {
        content.addView(actionsSticksCard())
        if (stickSub == 0) {
            content.addView(liveSticksCard())
            content.addView(neutreCard("stick"))
            content.addView(sensitivityCard())
            content.addView(zonesPlusCard(listOf("stick")))
            for (side in 0..1) content.addView(essentialStickCard(side))
        } else {
            for (side in 0..1) buildPresetEditor(true, side)
            buildAdvanced(true)
        }
    }

    // ----- Écran Gâchettes : page simple + Avancé -----
    internal var trigSub = 0

    internal fun buildTriggers() {
        content.addView(actionsGachettesCard())
        if (trigSub == 0) {
            content.addView(liveTriggersCard())
            content.addView(neutreCard("trig"))
            content.addView(triggerPresetsCard())
            content.addView(zonesPlusCard(listOf("trig")))
            for (side in 0..1) content.addView(essentialTriggerCard(side))
        } else {
            for (side in 0..1) buildPresetEditor(false, side)
            buildAdvanced(false)
        }
    }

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

    /** Choix du côté (les deux, gauche, droit) puis un interrupteur par préréglage. */
    internal fun presetSwitches(pref: String, cibles: List<String>, noms: List<String>, valeurs: List<Int>,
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

    internal fun sensitivityCard(): View {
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
    internal fun triggerPresetsCard(): View {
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
    internal fun ecrireGachette(side: Int) {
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
    internal fun essentialTriggerCard(side: Int): View {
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
    internal fun buildPresetsTab() {
        content.addView(body("Chaque préréglage s'applique au profil choisi en haut et vérifie le résultat dans la manette. Les modes se combinent entre eux."))
        content.addView(jeuxCard())
        content.addView(packsCard())
        content.addView(modesCard())
        content.addView(mesZonesCard())
        content.addView(mesPresetsCard())
        content.addView(title("Sécurité"))
        content.addView(backupCard())
    }

    /** Réglages essentiels d'un stick : zones mortes (la forme est dans « Mouvements en direct »). */
    internal fun essentialStickCard(side: Int): View {
        val nom = if (side == 0) "Joystick gauche" else "Joystick droit"
        val v = mutableListOf<View>(title(nom))
        deadzoneSliders(v, 0x11, side)
        if (cfg[cfgKey(0x11, scufProfile, side)] == null) v.add(body("Pas encore lu : connecte la manette puis « Relire »."))
        else v.add(body("Zone intérieure : plus basse = réagit plus tôt. Zone extérieure : plus haute = 100 % atteint plus tôt."))
        return card(*v.toTypedArray())
    }

    /** Grande case : une icône au-dessus d'un titre, avec une ligne d'explication facultative. */
    internal fun grandeCase(icone: String, titre: String, resume: String?, fond: android.graphics.drawable.Drawable,
                           onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        background = fond; setPadding(dp(8), dp(6), dp(8), dp(6))
        addView(texte(icone, 30f, TEXT).apply { gravity = Gravity.CENTER })
        addView(texte(titre, 16f, TEXT).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0) })
        resume?.let { addView(texte(it, 12f, MUTED).apply { gravity = Gravity.CENTER }) }
        setOnClickListener { onClick() }
    }

    internal fun buildHome() {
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
        val modes = grandeCase("⚡", "MODES ET PRÉRÉGLAGES", if (actifs == 0) "Jeux, préréglages" else "$actifs mode(s) actif(s)",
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
    internal fun carteManette(): View = LinearLayout(this).apply {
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

    internal fun montrerGuide() {
        AlertDialog.Builder(this).setTitle("Guide de démarrage")
            .setMessage("1. Allume la manette et appaire-la au téléphone en Bluetooth.\n\n" +
                "2. Sur l'accueil, touche le bandeau « SCUF OMEGA » pour la connecter.\n\n" +
                "3. Choisis le profil à régler.\n\n" +
                "4. « Configurer » : joysticks et gâchettes. « Avancé » donne les courbes et les réglages fins.\n\n" +
                "5. « Modes et préréglages » : jeux et tes préréglages.\n\n" +
                "Avant de faire des essais, enregistre ton profil : « Modes et préréglages » → « Sauvegarde du profil ».")
            .setPositiveButton("OK", null).show()
    }

    /** Écran « Configurer » : que veut-on régler ? */
    internal fun buildConfigurer() {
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

    internal fun curvesRow(code: Int, a: String, b: String): View = LinearLayout(this).apply {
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
    internal fun courbeTest(c: Curve): List<Pair<Int, Int>> =
        (0..10).map { it * 10 to (c.apply(it / 10f) * 100).toInt().coerceIn(0, 100) }

    /** Carte en haut de la page Gâchettes : action de chaque gâchette, et ce qui change quand on la lâche. */
    internal fun actionsGachettesCard(): View {
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val version = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Throwable) { "?" }
        val v = mutableListOf<View>(
            title("🎯 Action de chaque gâchette"),
            body("Choisis ce que fait chaque gâchette : la courbe et la course sont écrites dans la manette tout de suite. Chaque entrée a aussi son préréglage de courbe, du même nom, dans la liste des préréglages de gâchette. Version $version."),
            repliable("ℹ️ Comment lire ces menus", listOf(body(
                "• Une section par jeu (🎮) : « Préréglage du jeu » vient de son préréglage, les autres sont d'autres façons de jouer (avec une variante quand l'autre gâchette est tenue).\n" +
                "• « Quand je tiens ou lâche… passe à » : une gâchette peut changer l'autre. « Quand je pousse ou relâche le stick… » : un stick peut changer la gâchette. « Rien » = aucune règle.")),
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
            if (r != null) "🎮 ${g.nom} — ${r.nom}" else "🎮 " + nomEntreeJeu(g, s, false)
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
            regBloc.add(body("Une gâchette peut changer l'autre quand tu la tiens ou la lâches, et un stick poussé ou relâché peut la changer aussi. « Rien » = aucune règle."))
            var nbRegles = 0
            // Un menu « Quand je… passe à » : Rien, les actions, puis les réglages 🎮 des jeux pour la gâchette visée
            fun menuRegle(clePref: String, q: String, cible: Int) {
                if (prefs.getString(clePref, null) != null) nbRegles++
                regBloc.add(label(q))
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
            for (source in listOf(1 - side, side)) {
                val coteS = if (source == 0) "L2" else "R2"
                val cible = 1 - source
                val coteC = if (cible == 0) "L2" else "R2"
                for ((cle, quand) in listOf("tient" to "tiens", "relache" to "lâche")) {
                    menuRegle("${cle}_${pr}_$source", "Quand je $quand $coteS, $coteC passe à", cible)
                }
            }
            // Stick poussé ou relâché : cette gâchette change
            for (src in 0..1) for ((cle, quand) in listOf("gPousse" to "pousse", "gRepos" to "relâche")) {
                menuRegle("${cle}_${pr}_${src}_$side", "Quand je $quand le stick ${if (src == 0) "gauche" else "droit"}, $cote passe à", side)
            }
            bloc.add(repliable("⚡ Changements automatiques — " + (if (nbRegles == 0) "aucune règle" else if (nbRegles == 1) "1 règle" else "$nbRegles règles"), regBloc, ouvert = nbRegles > 0, couleur = TEXT))
            v.add(repliable("Gâchette $cote", bloc, couleur = couleurCote(false, side)))
        }
        v.addAll(vitesseAutoViews())
        v.add(body("Le suivi passe par la connexion Bluetooth de l'appli avec la manette, la même que les barres : il ne dépend pas de l'endroit où tu joues. Il reste actif appli en arrière-plan, mais Android peut la fermer au bout d'un moment : l'appli doit rester connectée."))
        return card(*v.toTypedArray())
    }

    /** Quatre couches de courbe par élément ; chaque interrupteur allume une couche. Les couches allumées s'associent en une seule, envoyée à la manette. */
    internal fun dualCurveCard(stick: Boolean): View {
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
    internal fun decaler(p: List<Pair<Int, Int>>, d: Int): List<Pair<Int, Int>> =
        if (d == 0) p else p.map { (x, y) -> x to Math.round(y + d * Math.sin(Math.PI * x / 100.0)).toInt().coerceIn(0, 100) }

    internal fun buildButtons() {
        scufSection = scufSection.coerceIn(0, 3)
        val zones = listOf(3, 0, 1, 2)
        content.addView(subTabs(listOf("Avant", "Arrière", "Dessus", "Touches G"), zones.indexOf(scufSection)) {
            scufSection = zones[it]; showTab(1)
        })
        buildLayoutSection(scufSection)
        content.addView(assignationsCard())
        content.addView(toutRemettreCard())
    }

    /** Liste de toutes les assignations lues dans la manette ; touche une ligne pour la changer. */
    internal fun assignationsCard(): View {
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

    internal var socdMode: Int? = null

    // ----- Fréquence d'affichage (60 / 120 Hz) -----

    @Suppress("DEPRECATION")
    internal fun currentDisplay(): android.view.Display? =
        if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay

    /** Fréquence d'affichage : toujours le maximum de l'écran (120 Hz sur le Redmi). */
    internal fun applyRefresh() {
        val d = currentDisplay() ?: return
        val cur = d.mode
        val target = d.supportedModes.filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
            .maxByOrNull { it.refreshRate }
        val lp = window.attributes
        lp.preferredDisplayModeId = target?.modeId ?: 0
        lp.preferredRefreshRate = target?.refreshRate ?: 0f
        window.attributes = lp
    }

    internal fun applyOrientation() {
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

    /** Dernière table d'assignation reçue, telle quelle (diagnostic). */
    internal var tableBrute = ""
    /** Profil et boutons à contrôler à la prochaine relecture après une remise en état. */
    internal var attenteStandard: Pair<Int, List<Int>>? = null

    internal fun boutonsStandardCard(): View {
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

    internal fun clavierTexte(l: List<Int>): String {
        val mods = l.drop(1).filter { it != 0 }.map { m -> MODIFS.firstOrNull { it.second == m }?.first ?: hex2(m) }
        val touche = TOUCHES_CLAVIER.firstOrNull { it.second == l[0] }?.first ?: hex2(l[0])
        return "Clavier : " + (mods + touche).joinToString(" + ")
    }

    internal fun actionTexte(code: Int, sortie: Int?): String {
        val nomFusion = getSharedPreferences("etat", MODE_PRIVATE).getString("comboOut_${scufProfile}_$code", null)
        return ScufProtocol.clavier[code]?.let { if (nomFusion != null) "$nomFusion (combinaison)" else clavierTexte(it) }
            ?: sortie?.let { outName(it) } ?: "désactivée"
    }

    /** Choix de deux boutons de manette, puis envoi d'une seule entrée « deux touches » pour la touche [code]. */
    internal fun deuxTouches(code: Int, sortieAvant: Int?) {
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

    // ----- Mémo de mes zones mortes (sticks et gâchettes) -----

    internal fun cleZone(pr: Int, code: Int, side: Int) = "zoneMemo_${pr}_${code}_$side"

    /** Mémorise les 4 octets de zones d'un bloc : ils sont remis automatiquement à chaque connexion. */
    internal fun memoBloc(code: Int, side: Int) {
        val o = (0..3).map { advByte(code, side, it) }
        if (o.all { it != null }) getSharedPreferences("etat", MODE_PRIVATE).edit()
            .putString(cleZone(scufProfile, code, side), o.joinToString(",")).apply()
    }

    internal fun memoDe(pr: Int, code: Int, side: Int): List<Int>? =
        getSharedPreferences("etat", MODE_PRIVATE).getString(cleZone(pr, code, side), null)
            ?.split(",")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 4 }

    internal val dernierAppliZone = mutableMapOf<String, Long>()

    /** Après une lecture : si la manette a perdu les zones mémorisées, on les lui renvoie (au plus une fois par 15 s et par bloc). */
    internal fun reappliquerZones(code: Int, side: Int) {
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
    internal fun zonePlus(pr: Int, kind: String, zone: Int) =
        getSharedPreferences("etat", MODE_PRIVATE).getInt("zonePlus_${pr}_${kind}_$zone", 0)

    /** Vrai si un préréglage actif écrit les zones de ce bloc (mêmes conditions que dans applyLayers). */
    internal fun zonesDePreset(code: Int, side: Int): Boolean {
        val pr = scufProfile
        return if (code == 0x11)
            zonePlusActive(pr, "stick")
        else
            gachetteLongue(pr, side) || courseFin(pr, side) == 2 || zonePlusActive(pr, "trig")
    }

    internal fun zonePlusActive(pr: Int, kind: String) = zonePlus(pr, kind, 0) > 0 || zonePlus(pr, kind, 1) > 0

    /** Ajoute les « + % » aux zones (16 bits) d'un bloc de zones sticks (0x11) ou gâchettes (0x15). */
    internal fun plusZones(pr: Int, code: Int, data: ByteArray): ByteArray {
        val kind = if (code == 0x11) "stick" else if (code == 0x15) "trig" else return data
        if (data.size < 4 || !zonePlusActive(pr, kind)) return data
        val d = data.copyOf()
        for ((hi, zone) in listOf(0 to 0, 2 to 1)) {
            val v = minOf(65535, (d[hi].toInt() and 0xFF) * 256 + (d[hi + 1].toInt() and 0xFF) + zonePlus(pr, kind, zone))
            d[hi] = (v shr 8).toByte(); d[hi + 1] = (v and 0xFF).toByte()
        }
        return d
    }

    internal fun saisirPlus(kind: String, zone: Int, nom: String) {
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

    internal fun zonesPlusCard(kinds: List<String> = listOf("stick", "trig")): View {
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

    internal fun mesZonesCard(): View {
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

    internal fun memoriserZones() {
        if (BLOCS_ZONES.any { (c, sd) -> (0..3).any { advByte(c, sd, it) == null } }) { toast("Lis d'abord les réglages : touche « Relire »"); return }
        for ((c, sd) in BLOCS_ZONES) memoBloc(c, sd)
        toast("Zones mémorisées")
        rebuildKeepScroll()
    }

    internal fun remettreMesZones() {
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

    internal var verifEnCours: Triple<Int, Int?, Boolean>? = null

    /** Attend la vraie réponse de la manette à la relecture (pas un délai fixe), puis dit si le réglage est gardé. */
    internal fun verifierEcriture(input: Int, sortie: Int?, clavier: Boolean = false) {
        verifEnCours = Triple(input, sortie, clavier)
        main.postDelayed({
            if (verifEnCours != null) {   // aucune réponse reçue
                verifEnCours = null
                toast("⚠ Pas de réponse de la manette à la relecture : touche « Relire »")
            }
        }, 5000)
    }

    internal fun resultatVerification() {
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

    /** Remet d'un coup l'assignation d'origine : boutons standard, croix et palettes modifiées par l'appli. */
    internal fun toutRemettreCard(): View {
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

    internal fun controlerStandard(profil: Int, table: List<Pair<Int, Int?>>) {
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

    internal fun buildSettings() {
        content.addView(card(
            title("Orientation de l'écran"),
            body("Automatique suit la rotation du téléphone (si la rotation auto est activée)."),
            chipRow(ORIENTATIONS, getSharedPreferences("etat", MODE_PRIVATE).getInt("orientation_v2", 2), ACCENT) { i ->
                getSharedPreferences("etat", MODE_PRIVATE).edit().putInt("orientation_v2", i).apply()
                applyOrientation(); rebuildKeepScroll()
            }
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

    internal var pollingIdx: Int? = null

    /** Relit le bloc [readCode] (profil, côté), modifie un octet et le renvoie avec la commande d'écriture (readCode + 1). */
    internal fun writeAdv(readCode: Int, side: Int, reconstruire: Boolean = true, mutate: (ByteArray) -> Unit) {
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

    internal fun rebuildKeepScroll() {
        val sv = content.parent as? ScrollView
        val y = sv?.scrollY ?: 0
        showTab(currentTab)
        sv?.post { sv.scrollTo(0, y) }
    }

    internal fun advByte(readCode: Int, side: Int, idx: Int): Int? {
        val p = cfg[cfgKey(readCode, scufProfile, side)] ?: return null
        return p.getOrNull(3 + idx)?.toInt()?.and(0xFF)
    }

    // ----- Préréglages (intégrés, « Personnalisé » et préréglages enregistrés) -----

    internal val presetSel = mutableMapOf<String, Int>()
    internal val customPts = mutableMapOf<String, List<Pair<Int, Int>>>()
    internal val customBase = mutableMapOf<String, List<Pair<Int, Int>>>()
    internal val customSens = mutableMapOf<String, Int>()

    /** Liste des préréglages enregistrés, avec un bouton de suppression pour chacun. */
    internal fun mesPresetsCard(): View {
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

    internal fun buildPresetEditor(stick: Boolean, side: Int) {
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
    internal fun deadzoneSliders(v: MutableList<View>, code: Int, side: Int) {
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
    internal fun zone16(code: Int, side: Int, hi: Int): Int =
        (advByte(code, side, hi) ?: 0) * 256 + (advByte(code, side, hi + 1) ?: 0)

    internal fun saisirZone(code: Int, side: Int, hi: Int, actuel: Int) {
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

    internal fun ecrireZone16(code: Int, side: Int, hi: Int, x: Int) {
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

    internal fun remettreZones16(code: Int, side: Int) {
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

    internal fun remettreZones(code: Int, side: Int) {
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

    internal fun buildAdvanced(stick: Boolean) {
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

    internal fun buildPollingSection() {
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

    // ----- Boutons : schéma comme l'appli officielle -----

    internal fun physMap(): MutableMap<String, Int> {
        val m = mutableMapOf<String, Int>()
        getSharedPreferences("scuf", MODE_PRIVATE).getString("phys", "")!!.split(";").forEach { kv ->
            val p = kv.split("=", limit = 2)
            if (p.size == 2) p[1].toIntOrNull()?.let { m[p[0]] = it }
        }
        return m
    }

    internal fun stdCode(name: String): Int? = outNames.entries.firstOrNull { it.value == name }?.key

    internal fun slotInput(s: Slot): Int? = if (s.std != null) stdCode(s.std) else physMap()[s.id]

    internal fun slotText(s: Slot): String {
        val input = slotInput(s) ?: return if (s.std != null) s.std else "?"
        if (lastRemap.isEmpty()) return "…"
        val e = lastRemap.firstOrNull { it.first == input } ?: return "?"
        return e.second?.let { outName(it) } ?: "Désactivé"
    }

    internal fun slotModified(s: Slot): Boolean {
        val input = slotInput(s) ?: return false
        val e = lastRemap.firstOrNull { it.first == input } ?: return false
        return if (s.std != null) e.second != input else e.second != null
    }

    // ----- Inversion des gâchettes -----

    internal var inversionSwitch: android.widget.Switch? = null
    /** Profil de la dernière table d'assignation reçue de la manette (-1 : aucune depuis l'ouverture). */
    internal var remapProfile = -1

    /** L2 et R2 sont-ils croisés ? null tant que la table de ce profil n'a pas été lue. */
    internal fun gachettesInversees(): Boolean? {
        val l2 = stdCode("L2") ?: return null
        val r2 = stdCode("R2") ?: return null
        if (remapProfile != scufProfile) return null
        val table = lastRemap.toMap()
        if (!table.containsKey(l2) || !table.containsKey(r2)) return null
        return table[l2] == r2 && table[r2] == l2
    }

    internal fun inverserGachettes(on: Boolean) {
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

    internal fun majInversion() {
        val sw = inversionSwitch ?: return
        val etat = gachettesInversees()
        sw.setOnCheckedChangeListener(null)
        sw.isChecked = etat == true
        sw.isEnabled = etat != null
        sw.setOnCheckedChangeListener { _, c -> inverserGachettes(c) }
    }

    internal fun updateLayout() {
        majInversion()
        val v = controllerView ?: return
        val slots = ScufLayout.SLOTS[scufSection] ?: return
        v.texts = slots.associate { it.id to slotText(it) }
        v.modified = slots.filter { slotModified(it) }.map { it.id }.toSet()
        v.unknown = slots.filter { slotInput(it) == null }.map { it.id }.toSet()
        v.invalidate()
    }

    internal fun buildLayoutSection(sec: Int) {
        val slots = ScufLayout.SLOTS[sec] ?: return
        val v = ControllerView(this, slots, sec == 0) { onSlotTap(it) }
        controllerView = v
        updateLayout()
        v.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { gravity = Gravity.CENTER_HORIZONTAL }
        v.hauteurMax = (hauteurUtile() - dp(54)).coerceAtLeast(0)
        content.addView(v)
        content.addView(body("Touche un bouton pour le changer. Blanc : modifié. Pointillés : pas encore identifié.")
            .apply { gravity = Gravity.CENTER })
    }

    internal fun onSlotTap(s: Slot) {
        val input = slotInput(s)
        if (input == null) {
            AlertDialog.Builder(this).setTitle(s.label)
                .setMessage("Ce bouton n'est pas encore identifié : l'appli ne connaît pas encore son code.")
                .setPositiveButton("OK", null).show()
            return
        }
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
        chooseAction(s, input)
    }

    /** Choix de l'action d'un bouton : groupes, couleurs de l'appli, action actuelle mise en évidence. */
    internal fun chooseAction(slot: Slot, input: Int) {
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

    internal fun buildScufAdvanced() {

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

    internal fun outName(o: Int) = outNames[o] ?: "Action ${hex2(o)}"
    internal fun inName(i: Int) = inNames[i] ?: if (i >= 0x11) "Bouton suppl. ${hex2(i)}" else "Bouton ${outName(i)}"

    /** Pour chaque action, les boutons qui la déclenchent. */
    internal fun formatRemap(): String {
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

    internal fun ptsToStr(p: List<Pair<Int, Int>>) = p.joinToString(",") { "${it.first}:${it.second}" }
    internal fun strToPts(s: String): List<Pair<Int, Int>>? = s.split(",").mapNotNull {
        val a = it.split(":"); if (a.size == 2) a[0].toIntOrNull()?.let { x -> a[1].toIntOrNull()?.let { y -> x to y } } else null
    }.takeIf { it.size == 11 }

    internal fun saveState() {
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
        if (scufInfos.isNotEmpty()) e.putString("infosStd", scufInfos.entries.joinToString(";") { "${it.key.replace("=", " ").replace(";", " ")}=${it.value.replace("=", " ").replace(";", " ")}" })
        e.apply()
    }

    internal fun loadState() {
        val pr = getSharedPreferences("etat", MODE_PRIVATE)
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
        scufInfos = pr.getString("infosStd", null)?.split(";")?.mapNotNull { p -> p.split("=").takeIf { it.size == 2 && it[0].isNotEmpty() }?.let { it[0] to it[1] } }?.toMap() ?: emptyMap()
    }

    internal fun loadNames() {
        val pr = getSharedPreferences("scuf", MODE_PRIVATE)
        fun load(key: String, into: MutableMap<Int, String>) {
            pr.getString(key, "")!!.split(";").forEach { kv ->
                val parts = kv.split("=", limit = 2)
                if (parts.size == 2) parts[0].toIntOrNull()?.let { into[it] = parts[1] }
            }
        }
        load("out", outNames); load("in", inNames)
    }

    internal fun saveNames() {
        getSharedPreferences("scuf", MODE_PRIVATE).edit()
            .putString("out", outNames.entries.joinToString(";") { "${it.key}=${it.value}" })
            .putString("in", inNames.entries.joinToString(";") { "${it.key}=${it.value}" })
            .apply()
    }

    internal fun allOutputs(): List<Int> = ((0x01..0x10) + listOf(0x81) + lastRemap.mapNotNull { it.second }).distinct()
        .sortedWith(compareBy<Int>({ OUT_CHOICES.indexOf(outNames[it]).let { i -> if (i < 0) OUT_CHOICES.size else i } }, { it }))

    internal fun nameDialog(action: Boolean) {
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
    internal fun checkRestore(profile: Int, table: List<Pair<Int, Int?>>) {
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

    // ----- Maintien en arrière-plan : tant que la manette est connectée et qu'un changement automatique est actif, un service de premier plan garde l'appli vivante écran éteint -----
    internal var maintienDemande = false

    internal fun majMaintien(demander: Boolean = false) {
        val veut = scuf.ready && (gachettesSuiviActif() || sticksSuiviActif())
        val i = android.content.Intent(this, SuiviService::class.java)
        try {
            if (!veut) { stopService(i); return }
            startForegroundService(i)
            if (demander && !maintienDemande) {
                maintienDemande = true
                val pf = getSharedPreferences("etat", MODE_PRIVATE)
                if (Build.VERSION.SDK_INT >= 33 && !pf.getBoolean("notifDemandee", false) &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    pf.edit().putBoolean("notifDemandee", true).apply()
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 43)
                } else infoMaintien()
            }
        } catch (_: Throwable) { }
    }

    /** Une seule fois : rappelle de mettre l'appli « Sans restriction » dans l'économie d'énergie, sinon certains téléphones la coupent quand même. */
    internal fun infoMaintien() {
        val pf = getSharedPreferences("etat", MODE_PRIVATE)
        if (pf.getBoolean("maintienInfo", false)) return
        pf.edit().putBoolean("maintienInfo", true).apply()
        AlertDialog.Builder(this).setTitle("Garder les changements automatiques écran éteint")
            .setMessage("Sur Xiaomi, le système peut couper l'appli en arrière-plan. Dans les réglages de l'appli, mets « Économie d'énergie » sur « Sans restriction ».")
            .setPositiveButton("Ouvrir les réglages") { _, _ ->
                try { startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", packageName, null))) } catch (_: Throwable) { }
            }
            .setNegativeButton("Plus tard", null).show()
    }

    /** Reconnecte automatiquement la dernière manette SCUF utilisée. */
    internal fun autoConnect() {
        val addr = getSharedPreferences("scuf", MODE_PRIVATE).getString("addr", null) ?: return
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
        val adapter = (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter ?: return
        if (!adapter.isEnabled) return
        try { scuf.connect(adapter.getRemoteDevice(addr)) } catch (_: Exception) { }
    }

    internal fun pickDevice() {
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

    internal fun cfgKey(code: Int, profile: Int, side: Int) = "$code:$profile:$side"

    internal fun readConfig(profile: Int) {
        scuf.send(ScufProtocol.read(ScufProtocol.READ_SOCD))
        scuf.send(ScufProtocol.read(ScufProtocol.READ_POLLING))
        scuf.send(ScufProtocol.readRemap(profile))
        for (side in 0..1) for (c in ScufProtocol.SIDE_READS) scuf.send(ScufProtocol.read(c, profile, side))
    }

    internal fun scheduleRefresh() {
        main.removeCallbacks(refreshCfg); main.postDelayed(refreshCfg, 150)
    }

    internal val main = android.os.Handler(android.os.Looper.getMainLooper())

    internal fun asciiRun(p: ByteArray): String? {
        var best = ""; var cur = StringBuilder()
        for (b in p) {
            val v = b.toInt() and 0xFF
            if (v in 0x20..0x7E) cur.append(v.toChar()) else { if (cur.length > best.length) best = cur.toString(); cur = StringBuilder() }
        }
        if (cur.length > best.length) best = cur.toString()
        return best.takeIf { it.length >= 6 }
    }

    internal fun points(p: ByteArray?): List<Pair<Int, Int>>? {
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

    internal fun rawData(p: ByteArray?): String =
        if (p == null) "—" else if (p.size > 3) ScufProtocol.hex(p.copyOfRange(3, p.size)) else "(vide)"

    internal fun refreshConfig() {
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

    internal fun stickPoints(side: Int): List<Pair<Int, Int>> = adapterRaideur(stickBase(side), "stick", side)

    /** Forme du stick sans adaptation à la raideur. */
    internal fun stickBase(side: Int): List<Pair<Int, Int>> {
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
    internal fun adapterRaideur(pts: List<Pair<Int, Int>>, kind: String, side: Int): List<Pair<Int, Int>> {
        val raide = courbePerso(scufProfile, kind, side) ?: return pts
        return CurvePoints.even(CurvePoints.compose(raide, pts))
    }

    internal val trigMode = intArrayOf(0, 0)
    internal val trigStart = intArrayOf(0, 0)
    internal val trigEnd = intArrayOf(100, 100)
    // Modes de gâchette puis mêmes formes que les sticks (indices >= TRIG_MODES.size)
    internal val TRIG_ALL: List<String> = TRIG_MODES.toList() + Curve.values().map { "Forme : " + it.label }

    internal fun triggerPoints(side: Int): List<Pair<Int, Int>> = adapterRaideur(triggerBase(side), "trig", side)

    /** Forme de la gâchette sans adaptation à la raideur. */
    internal fun triggerBase(side: Int): List<Pair<Int, Int>> {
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

    internal fun writeTriggerCurve(side: Int, pts: List<Pair<Int, Int>>) {
        val args = mutableListOf(scufProfile, side, pts.size)
        pts.forEach { args.add(it.first); args.add(it.second) }
        scuf.send(ScufProtocol.read(0x66, *args.toIntArray()))
        scuf.send(ScufProtocol.read(0x65, scufProfile, side))
    }

    /** Course courte : 100 % atteint à mi-course. Course longue : course complète linéaire. */
    internal fun travelPoints(short: Boolean): List<Pair<Int, Int>> =
        (0..100 step 10).map { x -> x to (if (short) (x * 2).coerceAtMost(100) else x) }

    /** Reconnaît la course à partir de la courbe enregistrée : 0 = longue, 1 = courte, 2 = personnalisée, -1 = inconnue. */
    internal fun travelType(pts: List<Pair<Int, Int>>?): Int {
        if (pts == null || pts.size != 11) return -1
        if (pts.all { (x, y) -> Math.abs(y - x) <= 3 }) return 0
        val atteint = pts.firstOrNull { it.second >= 98 }?.first ?: 100
        val croissante = pts.zipWithNext().all { (a, b) -> b.second >= a.second }
        return if (croissante && atteint <= 60) 1 else 2
    }

    internal fun versTCourbe(c: Int) = Integer.signum(c) * Math.round(Math.pow(Math.abs(c) / 100.0, 2.0) * 1000.0).toInt()

    /** Relit les zones et l'anti-dérive après l'application ; ce qui n'a pas été gardé est renvoyé une fois, puis l'écran est rafraîchi. */
    internal fun verifierZones(zones: List<Triple<Int, Int, Int>>, prop: JSONObject?) {
        var repris = 0
        for ((code, sd, z) in zones) if (zone16(code, sd, 0) != z) { ecrireZone16(code, sd, 0, z); repris++ }
        if (prop != null) for (sd in 0..1) {
            val voulu = prop.getJSONArray("sticks").getJSONObject(sd).getBoolean("anti")
            if ((advByte(0x13, sd, 3) == 1) != voulu) { writeAdv(0x13, sd) { it[3] = if (voulu) 1 else 0; if (voulu && it[4].toInt() == 0) it[4] = 1 }; repris++ }
        }
        if (repris > 0) toast("$repris réglage(s) renvoyé(s) à la manette")
        main.postDelayed({ rebuildKeepScroll() }, 1800)
    }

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

    /** Carte en haut de la page Sticks : action de chaque stick, réglages de chaque jeu, et ce qui change quand on tient ou lâche L2 / R2. */
    internal fun actionsSticksCard(): View {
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
            if (r != null) "${if (TYPES_STICK.any { it.id == g.id }) "🕹️" else "🎮"} ${g.nom} — ${r.nom}" else "🎮 " + nomEntreeJeu(g, s, true)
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

    internal val raisonAuto = arrayOfNulls<String>(2)

    /** Vrai pendant qu'un jeu se règle sur les trois profils : le profil édité change tout seul, on ne touche à rien d'autre. */
    internal var jeuTousEnCours = false

    // ----- Packs par jeu : les deux sticks et L2 / R2 d'un jeu réglés d'un coup, avec leurs variantes -----

    /** Carte de l'onglet Préréglages : un pack par jeu (préréglage du jeu, compétitif, précision, tournoi), appliqué automatiquement à l'activation du jeu. */
    internal fun packsCard(): View {
        val pr = scufProfile
        val prefs = getSharedPreferences("etat", MODE_PRIVATE)
        val v = mutableListOf<View>(
            title("📦 Packs par jeu"),
            body("Par défaut : profil 1 = Tournoi, profil 2 = Compétitif, profil 3 = Précision (choisis « Préréglage du jeu » pour n'avoir aucun pack). Pour chaque jeu, un pack règle d'un coup les deux sticks et L2 / R2 avec leurs variantes (précision en plus quand une gâchette est tenue). Le pack choisi s'applique tout de suite si le jeu est activé, et automatiquement à chaque activation du jeu ensuite.")
        )
        for (g in JEUX_REGLAGE) {
            val packs = packsDuJeu(g)
            if (packs.isEmpty()) continue
            val choisi = packChoisi(g)
            val actif = jeuReglageActif(g, pr)
            v.add(label("${g.emoji} ${g.nom}" + if (actif) " · activé" else ""))
            v.add(spinner(listOf("Préréglage du jeu") + packs.map { it.nom }, if (choisi == null) 0 else packs.indexOf(choisi) + 1) { k ->
                val nouveau = if (k == 0) null else packs[k - 1]
                prefs.edit().putString("packJeu_${pr}_${g.id}", nouveau?.id ?: "jeu").apply()
                if (jeuReglageActif(g, pr)) jeuReglageAvecPack(g, nouveau) else rebuildKeepScroll()
            })
            v.add(body(RESUMES_PACKS[choisi?.id ?: "jeu"] ?: ""))
            if (choisi != null) {
                val aj = jeuAjusteAuPack(g, choisi)
                fun nomSens(i: Int) = SENSIBILITES[i].first.substringBefore(" —")
                v.add(body("Ajouté au préréglage du jeu : zones mortes ${aj.zones[0]} / ${aj.zones[1]} % (sticks), ${aj.zones[2]} / ${aj.zones[3]} % (L2 / R2) ; sensibilité ${nomSens(aj.sens[0])} / ${nomSens(aj.sens[1])}."))
            }
        }
        v.add(body("Ce sont des valeurs que j'ai choisies d'après les commandes des jeux, à ajuster ensuite dans les cartes « Action de chaque stick » et « Action de chaque gâchette »."))
        return card(*v.toTypedArray())
    }

    internal fun jeuxCard(): View {
        val pr = scufProfile
        val actifs = JEUX_REGLAGE.filter { jeuReglageActif(it, pr) }
        val vues = ArrayList<View>()
        vues.add(title("🎮 Préréglages de jeux" + if (actifs.isNotEmpty()) " — ${actifs.joinToString(", ") { it.nom }}" else ""))
        vues.add(switchRow("Appliquer aux 3 profils", getSharedPreferences("etat", MODE_PRIVATE).getBoolean("jeuxTousProfils", false)) { on ->
            getSharedPreferences("etat", MODE_PRIVATE).edit().putBoolean("jeuxTousProfils", on).apply()
            rebuildKeepScroll()
        })
        JEUX_REGLAGE.forEach { g ->
            vues.add(switchRow("${g.emoji} ${g.nom}", jeuReglageActif(g, pr)) { on ->
                if (jeuTousEnCours) { toast("Patiente : un jeu se règle sur les 3 profils"); rebuildKeepScroll(); return@switchRow }
                if (getSharedPreferences("etat", MODE_PRIVATE).getBoolean("jeuxTousProfils", false)) { jeuSurTousProfils(g, on); return@switchRow }
                if (!layersReady()) { rebuildKeepScroll(); return@switchRow }
                if (on) jeuReglageActiver(g) else jeuReglageRetirer(g)
            })
        }
        vues.add(body("Un interrupteur par jeu : il règle d'un coup, pour le profil ${pr + 1} (ou pour les trois, avec « Appliquer aux 3 profils » : environ 30 s, ne touche à rien pendant ce temps ; un profil sans pack choisi reçoit Tournoi, Compétitif ou Précision pour les profils 1, 2 et 3), les courbes, les zones mortes, l'anti-dérive (forme ronde) et choisit le préréglage de sensibilité des sticks et de course des gâchettes. Tes autres modes restent actifs. Désactiver remet tes réglages d'avant. Ce sont des valeurs que j'ai choisies pour chaque jeu, pas un calcul : ajuste-les ensuite à ta main. Appui long sur l'icône de l'appli : un raccourci par jeu (les derniers utilisés en premier), qui ouvre l'appli et applique le jeu dès que la manette est prête."))
        actifs.forEach { vues.add(body("${it.emoji} ${it.nom} : ${resumeDuJeu(it)}")) }
        vues.add(button("Refaire les préréglages de tous les jeux") {
            val n = refairePreReglagesJeux()
            toast("$n préréglages de jeux refaits (un par réglage de gâchette et de stick)")
            rebuildKeepScroll()
        })
        return card(*vues.toTypedArray())
    }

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
