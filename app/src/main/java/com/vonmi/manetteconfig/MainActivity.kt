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
    internal var barreBas: LinearLayout? = null   // 4.0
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

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) try { pleinEcran() } catch (_: Throwable) { }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        getSharedPreferences("etat", MODE_PRIVATE).edit().remove("iaCle").apply()   // la fonction IA est retirée : la clé Gemini enregistrée est effacée
        installCrashReporter()
        try { oublierCourbeUnique() } catch (_: Throwable) { }   // 3.609 : avant toute lecture des réglages
        CurvePoints.placementAuto = getSharedPreferences("etat", MODE_PRIVATE).getBoolean("placementAuto", true)
        try { pleinEcran() } catch (_: Throwable) { }
        store = ProfileStore(this)
        scuf = ScufBle(applicationContext, this)
        scuf.garder2M = getSharedPreferences("etat", MODE_PRIVATE).let { it.getBoolean("banc2M", false) && !it.getBoolean("modePrudent", false) }   // 3.571
        scuf.filDedie = getSharedPreferences("etat", MODE_PRIVATE).let { it.getBoolean("filDedie", true) && !it.getBoolean("modePrudent", false) }
        getSharedPreferences("etat", MODE_PRIVATE).edit().remove("modeStable1990").remove("stableCoupeesLaissees2030").apply()   // 22.3 : le mode stable est retiré, les palettes changent de nouveau
        loadNames()
        try { loadState() } catch (e: Throwable) { Erreurs.noter(e) }   // 6.0 : une seule valeur illisible effaçait tous les réglages
        try { lireSansAide() } catch (e: Throwable) { Erreurs.noter(e) }   // 27.3
        try { lireAstucesVoix() } catch (e: Throwable) { Erreurs.noter(e) }   // 27.5
        try { lireOuJeSuis() } catch (e: Throwable) { Erreurs.noter(e) }   // 28.6
        try { lireEnLigne() } catch (e: Throwable) { Erreurs.noter(e) }   // 13.5
        try { lireAttente() } catch (e: Throwable) { Erreurs.noter(e) }   // 13.2
        try { creerPreReglagesGachettesUneFois() } catch (_: Throwable) { }
        try { packDefense2k26UneFois() } catch (_: Throwable) { }
        try { packTirsFc24UneFois() } catch (_: Throwable) { }
        try { doubleCoupRemisUneFois() } catch (_: Throwable) { }
        try { seuilShooteurRemisUneFois() } catch (_: Throwable) { }
        try { menage400() } catch (_: Throwable) { }   // 4.0
        try { lireEtatF1(); apprisVersPostesUneFois() } catch (_: Throwable) { }   // 3.574
        main.postDelayed({ try { packsAssociesUneFois() } catch (_: Throwable) { }; try { tirsSansCourbeUniqueUneFois() } catch (_: Throwable) { }; try { effacerFiltreUneFois() } catch (_: Throwable) { }; try { reserverProfilsUneFois() } catch (_: Throwable) { }; try { mettreJeuAJour() } catch (_: Throwable) { }; try { nettoyerReve() } catch (_: Throwable) { } }, 4000)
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

        // 4.0 : barre du bas, toujours visible
        val bas = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(CARD); setPadding(dp(4), dp(4), dp(4), dp(6)) }
        barreBas = bas
        root.addView(bas, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        window.navigationBarColor = CARD

        setContentView(root)
        try { applyOrientation() } catch (_: Throwable) { }
        try { applyRefresh() } catch (_: Throwable) { }
        refreshHeader()
        showTab(0)
        showLastCrash()
        try { autoConnect() } catch (_: Throwable) { }
        BoutonsRapides.recevoir = { sens -> main.post { boutonRapide(sens) } }   // 4.1
        try { publierRaccourcis() } catch (_: Throwable) { }
        try { demarrerSondeJeu() } catch (_: Throwable) { }
        if (savedInstanceState == null) { jeuDemandeDepuis(intent); photoDemandeeDepuis(intent); tropheeDemandeDepuis(intent) }
        try { majAuDemarrage() } catch (_: Throwable) { }   // 5.28
        try { scanAuDemarrage() } catch (_: Throwable) { }   // 5.21
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        jeuDemandeDepuis(intent)
        photoDemandeeDepuis(intent)   // 5.10
        tropheeDemandeDepuis(intent)   // 5.15
    }

    // ----- Raccourcis d'accueil : appui long sur l'icône de l'appli = un raccourci par jeu ; un tap ouvre l'appli et applique le préréglage une fois la manette prête -----
    internal var jeuDemande: String? = null

    /** 3.463 : vrai seulement quand l'appli est à l'écran ; une fenêtre (AlertDialog) n'est jamais ouverte sinon (plantage BadTokenException en jeu). */
    internal var auPremierPlan = false

    @Deprecated("Activity simple, sans androidx")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == DEMANDE_FICHIER_JOURNAL && resultCode == RESULT_OK) data?.data?.let { journalEnregistreDans(it) }
        if (requestCode == DEMANDE_FICHIER_REJEU && resultCode == RESULT_OK) data?.data?.let { rejeuEnregistreDans(it) }
        if (requestCode == DEMANDE_SAUVEGARDE && resultCode == RESULT_OK) data?.data?.let { sauvegardeVers(it) }
        if (requestCode == DEMANDE_IMPORT && resultCode == RESULT_OK) data?.data?.let { importDepuis(it) }
        if (requestCode == DEMANDE_PARTAGE && resultCode == RESULT_OK) data?.data?.let { partageVers(it) }   // 4.1
        if (requestCode == DEMANDE_PHOTO_JEU && resultCode == RESULT_OK) data?.let { photosJeuDepuis(it) }   // 5.10
        if (requestCode == DEMANDE_RECEVOIR && resultCode == RESULT_OK) data?.data?.let { partageDepuis(it) }
    }

    override fun onResume() {
        super.onResume()
        auPremierPlan = true
        inputManager.registerInputDeviceListener(this, Handler(Looper.getMainLooper()))
        refreshHeader()
        if (::content.isInitialized) setStreams(modeFor(currentTab))
        majMaintien(true)
        if (Batterie.retour) { Batterie.retour = false; if (::content.isInitialized) rebuildKeepScroll() }
    }

    override fun onDestroy() {
        super.onDestroy()
        BoutonsRapides.recevoir = null   // 4.1
        fermerOreille(); fermerVoix(); fermerAppelAstuce(); fermerAstucesVoix()   // 4.4, 27.5, 27.7
        arreterSondeJeu()
        try { stopService(android.content.Intent(this, SuiviService::class.java)) } catch (_: Throwable) { }
        retirerNotifProfil()
        majWidget(hors = true)
        scuf.listener = null
        scuf.disconnect()
        main.removeCallbacksAndMessages(null)   // 6.0 : plus rien ne tourne pour un écran fermé
    }

    override fun onPause() {
        try { sauverRejeu(); sauverCoches() } catch (_: Throwable) { }   // 3.543, 5.3
        super.onPause()
        auPremierPlan = false
        arreterSante()   // 4.1, 4.2
        Livre.comptes?.let { getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString("livre_nba2k26", Livre.ecrire(it)).apply() }   // 5.0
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
        majWidget()
        try { nettoyerLabo() } catch (_: Throwable) { }   // 14.9
        try { majBoutonsRapides(BoutonsRapides.texte.takeIf { BoutonsRapides.titre != null && it.startsWith("Lâche") }) } catch (_: Throwable) { }   // 4.1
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

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        @Suppress("DEPRECATION")
        if (!reculer()) super.onBackPressed()
    }


    // ---------- Écriture dans la mémoire SCUF ----------

    internal var scufSection = 0
    internal var controllerView: ControllerView? = null

    // ----- Vérification : relecture de la manette et comparaison avec ce qui a été envoyé -----
    internal val verifyExpect = mutableMapOf<String, ByteArray>()
    internal val verifyRun = Runnable { verifierQuandFini() }
    /** Heure limite de la vérification en cours : passé ce moment, elle part même si une relecture manque (comme l'ancien délai fixe de 3 s). */
    internal var verifLimite = 0L
    /** Étapes d'écriture planifiées (zones d'un jeu, contrôle, pack) qui n'ont pas encore commencé : tant qu'il y en a, la manette n'a pas fini. */
    internal var etapesEcriture = 0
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
        bancEcartFlux()
        if (santeRecoit(payload)) { noterFlux(); return }   // 4.1 : pendant la mesure, aucun changement automatique
        if (testZoneRecoit(payload)) { noterFlux(); return }   // 18.9
        when (payload[0].toInt()) {
            8 -> if (payload.size >= 18) {
                fun v(i: Int) = ((payload[2 + i * 2].toInt() and 0xFF) or (payload[3 + i * 2].toInt() shl 8)).toShort() / 32768f
                liveL?.let { it.zoneInt = zone16(0x11, 0, 0); it.zoneExt = zone16(0x11, 0, 2); it.preset = zonesDePreset(0x11, 0) }
                liveR?.let { it.zoneInt = zone16(0x11, 1, 0); it.zoneExt = zone16(0x11, 1, 2); it.preset = zonesDePreset(0x11, 1) }
                liveL?.set(v(0), v(1), v(2), v(3), 0)
                liveR?.set(v(4), v(5), v(6), v(7), 0)
                stickX[0] = v(0); stickY[0] = v(1); stickX[1] = v(4); stickY[1] = v(5)
                if (EnLigne.actif) {   // 13.5 : réglage en ligne, aucun geste n'est suivi, donc rien ne change
                    noterFlux(); stickAmplitude[0] = kotlin.math.hypot(v(0), v(1)); stickAmplitude[1] = kotlin.math.hypot(v(4), v(5))
                    degresEnDirect?.let { it.mettre(0, kotlin.math.hypot(v(0), v(1)), kotlin.math.hypot(v(2), v(3))); it.mettre(1, kotlin.math.hypot(v(4), v(5)), kotlin.math.hypot(v(6), v(7))) }
                    return
                }
                if (SansAide.actif) {   // 27.3 : l'appli regarde, elle n'écrit rien
                    stickAmplitude[0] = kotlin.math.hypot(v(0), v(1)); stickAmplitude[1] = kotlin.math.hypot(v(4), v(5))
                    enregistrerEchantillon(v(0), v(1), v(4), v(5), gachetteVal[0], gachetteVal[1]); noterFlux(); suiviTirAnneau(v(4), v(5)); suiviViseeAPart(); suiviViseeFoot()   // 28.1, 28.2
                    suiviLivre(v(4), v(5), kotlin.math.hypot(v(6), v(7)), stickAmplitude[0]); suiviFiche(v(0), v(1), v(4), v(5)); suiviCoche(v(0), v(1), v(4), v(5)); suiviJeuRejeu(); suiviCentre(0, v(0), v(1)); suiviCentre(1, v(4), v(5))
                    degresEnDirect?.let { it.mettre(0, stickAmplitude[0], kotlin.math.hypot(v(2), v(3))); it.mettre(1, stickAmplitude[1], kotlin.math.hypot(v(6), v(7))) }
                    return
                }
                suiviFinition()   // 3.572
                enregistrerEchantillon(v(0), v(1), v(4), v(5), gachetteVal[0], gachetteVal[1])   // 3.540 : rejeu
                coachObserver(v(4), v(5))   // 3.547 : coach de tir
                noterFlux()
                suiviSticks(floatArrayOf(kotlin.math.hypot(v(0), v(1)), kotlin.math.hypot(v(4), v(5))))
                secousseStick(0, kotlin.math.hypot(v(0), v(1))); secousseStick(1, kotlin.math.hypot(v(4), v(5)))   // 21.7
                suiviCentrifuge(v(0), v(1)); suiviAnneauGauche(kotlin.math.hypot(v(0), v(1))); suiviTirAnneau(v(4), v(5))   // 18.6, 26.6
                suiviViseeSeule(v(4), v(5))   // 19.4
                suiviEffetGyro(v(4), v(5))   // 20.5
                if (!DeclicSeul.stick(jeuADegres(), 0)) suiviArretAuto(v(0), v(1)); suiviPoseSport(0, v(0), v(1)); suiviPoseSport(1, v(4), v(5))   // 20.7
                suiviTripleCourbe()   // 3.619
                suiviDepartOr(kotlin.math.hypot(v(0), v(1)))   // 4.8
                suiviSurMesure(kotlin.math.hypot(v(0), v(1)), kotlin.math.hypot(v(4), v(5)))   // 4.0
                suiviLivre(v(4), v(5), kotlin.math.hypot(v(6), v(7)), kotlin.math.hypot(v(0), v(1)))   // 5.0
                suiviFiche(v(0), v(1), v(4), v(5))   // 5.2
                suiviCoche(v(0), v(1), v(4), v(5))   // 5.6
                suiviJeuRejeu()   // 5.3
                suiviDirections(floatArrayOf(v(0), v(4)), floatArrayOf(v(1), v(5)))
                suiviRaccourciF1(v(4), v(5))
                suiviMonPouce(0, kotlin.math.hypot(v(0), v(1)))   // 10.1
                suiviCentre(0, v(0), v(1)); suiviCentre(1, v(4), v(5))   // 10.8
                degresEnDirect?.let { it.mettre(0, kotlin.math.hypot(v(0), v(1)), kotlin.math.hypot(v(2), v(3))); it.mettre(1, kotlin.math.hypot(v(4), v(5)), kotlin.math.hypot(v(6), v(7))) }
            }
            7 -> if (payload.size >= 6) {
                val b = IntArray(4) { payload[2 + it].toInt() and 0xFF }
                for (i in 0..3) if (b[i] > trigMax[i]) trigMax[i] = b[i]
                if (EnLigne.actif) { dernierSignal = System.currentTimeMillis(); degresEnDirect?.let { it.mettre(2, b[0] / 255f, b[1] / 255f); it.mettre(3, b[2] / 255f, b[3] / 255f) }; return }   // 13.5
                // Suivi tenue / lâchée : position réelle de chaque gâchette (octets 0 et 2), échelle d'après les appuis récents
                gachetteVal[0] = sansRebondG(0, echellesGachettes[0].valeur(b[0]))   // 3.572 : course courte
                LacherL2.course = b[0] * 100 / 255   // 18.8
                gachetteVal[1] = sansRebondG(1, echellesGachettes[1].valeur(b[2])); LacherNet.course = b[2] * 100 / 255   // 3.614
                suiviAstuces()   // 27.5
                if (SansAide.actif) {   // 27.3
                    suiviTouchesTenues(); suiviViseeAPart(); suiviViseeFoot(); suiviCourseGachette(0, b[0]); suiviCourseGachette(1, b[2]); suiviFicheGachette(); suiviCocheGachettes()
                    degresEnDirect?.let { it.mettre(2, b[0] / 255f, b[1] / 255f); it.mettre(3, b[2] / 255f, b[3] / 255f) }; dernierSignal = System.currentTimeMillis(); if (liveT.size != 2) return
                    fun n(i: Int) = b[i].toFloat() / maxOf(trigMax[i], 1)
                    liveT[0].set(n(0), n(1)); liveT[1].set(n(2), n(3)); return
                }
                suiviSlowMotion(b[0] / 255f); suiviCourseGachette(0, b[0]); suiviCourseGachette(1, b[2])   // 8.3
                suiviMonPouce(2, b[0] / 255f); suiviMonPouce(3, b[2] / 255f)   // 10.1
                degresEnDirect?.let { it.mettre(2, b[0] / 255f, b[1] / 255f); it.mettre(3, b[2] / 255f, b[3] / 255f) }
                dernierSignal = System.currentTimeMillis()
                suiviGachettes(); secousseR2(gachetteVal[1]); suiviArc(if (gachetteTenue[1]) 1f else 0f); suiviFicheGachette(); suiviCocheGachettes(); suiviSousPack(); majInfoSuivi()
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

    /** 8.3 : la course a changé : les courbes partent dès que les gâchettes et les sticks sont lâchés. */
    internal val refaireEnLigneR: Runnable = object : Runnable { override fun run() { if (!EnLigne.actif || !scuf.ready || EnLigne.enCours) return; if (bancActif || !manetteFinie()) main.postDelayed(this, 400L) else poserEnLigne(EnLigne.version, true) } }   // 13.5
    internal val courseAEcrire: Runnable = object : Runnable {
        override fun run() { if (gachetteTenue[0] || gachetteTenue[1] || coupEnCours() || bancActif) main.postDelayed(this, 300L) else { ecrireCourseGachettes(); ecrireZonesDepart(); rebuildKeepScroll() } }
    }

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

    // ----- Préréglages (courbes proposées, courbe modifiée à la main et préréglages enregistrés) -----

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
        if (requestCode == EcouteMachine.DEMANDE) majMaintien()   // 27.8
        if (requestCode == 42 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) pickDevice()
        else if (requestCode == 42) toast("Autorisation Bluetooth nécessaire")
        else if (requestCode == 43 || requestCode == 44) {
            // Autorisation donnée : la notification du profil actif part tout de suite
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) scufActive?.let { notifierProfil(it, true, null) }
            infoMaintien()
        }
    }

    override fun onLog(line: String) {
        bleLog.addLast(line)
        while (bleLog.size > 60) bleLog.removeFirst()
        bleLogText?.text = bleLog.joinToString("\n")
    }

    override fun onState(state: String) {
        bleState = state
        bleStateText?.text = state
        // Manette pas prête : le profil actif est inconnu, la prochaine lecture sera une connexion ; plus de notification périmée
        if (!scuf.ready) { scufActive = null; retirerNotifProfil() }
        scuf.suivreProfil = scuf.ready   // 3.445 : toujours suivi (lecture seule), les changements automatiques suivent le profil actif
        refreshHeader()
        if (surJouer(currentTab)) { main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 200) }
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

    override fun onPayload(recu: ByteArray, request: ByteArray?) {
        val payload = recu
        val code = payload[0].toInt() and 0xFF
        val ok = payload.size > 2 && payload[2].toInt() == 0
        if (bancReponse(code, payload)) return   // 3.517 : réponse réservée au banc d'essai
        if (miroirReponse(code, payload, request)) return   // 3.526 : réponse réservée au miroir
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
                val lu = (payload[3].toInt() and 0xFF).coerceIn(0, 2)
                profilActifRecu(lu)
                profilDemandeVerifier(lu)
            }
            ScufProtocol.WRITE_ACTIVE_PROFILE -> profilActifEcrit(ok, request?.getOrNull(2)?.toInt())
            ScufProtocol.WRITE_LIGHTING -> eclairageEcrit(ok)
            ScufProtocol.READ_LIGHTING -> eclairageLu(payload, request?.getOrNull(2)?.toInt())
            ScufProtocol.WRITE_REMAP -> if (!toucheL2Reponse(ok, request) && !PalettesJeu.enCours && (!ok || !getSharedPreferences("etat", Context.MODE_PRIVATE).contains("identTouches"))) toast(if (ok) "Assignation enregistrée ✔" else "La manette a refusé l'écriture")
            0x64 -> toast(if (ok) "Courbe du stick enregistrée ✔" else "La manette a refusé la courbe")
            ScufProtocol.READ_SOCD -> if (payload.size > 3 && payload[2].toInt() == 0) {
                socdMode = payload[3].toInt() and 0xFF
                if (currentTab == 5) rebuildKeepScroll()
            }
            ScufProtocol.WRITE_SOCD -> toast(if (ok) "SOCD enregistré ✔" else "La manette a refusé le réglage SOCD")
            ScufProtocol.READ_POLLING -> if (payload.size > 3) {
                pollingIdx = payload[3].toInt() and 0xFF
                if (currentTab == 5 || surJouer(currentTab)) rebuildKeepScroll()
            }
            ScufProtocol.WRITE_POLLING -> if (ok && (Rebrancher.enCours || getSharedPreferences("etat", MODE_PRIVATE).contains(Rebrancher.NOTE))) Unit else toast(if (ok) "Taux de réponse enregistré ✔" else "La manette a refusé le réglage")
            0x66 -> toast(if (ok) "Courbe de gâchette enregistrée ✔" else "La manette a refusé la courbe")
            in ScufProtocol.SIDE_READS -> if (request != null && request.size >= 4) {
                val k = cfgKey(code, request[2].toInt(), request[3].toInt())
                val premiere = cfg[k] == null
                cfg[k] = payload
                lectureMs[k] = System.currentTimeMillis()
                controlerSansReponse(k, payload)
                if (request[2].toInt() == scufProfile) reappliquerZones(code, request[3].toInt())
                if (code == 0x11 || code == 0x15) majZonesLive()
                if (notifProfil != null) notifProfilVerifier()
                scheduleRefresh()
                if (premiere && (currentTab in 0..4 || currentTab == ONGLET_IA || currentTab >= ONGLET_COURBES)) { main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 500) }
            }
        }
    }

    internal val main: android.os.Handler = FilSur()   // 6.0

    internal val trigMode = intArrayOf(0, 0)
    internal val trigStart = intArrayOf(0, 0)
    internal val trigEnd = intArrayOf(100, 100)
    // Modes de gâchette puis mêmes formes que les sticks (courbes proposées seulement ; position >= TRIG_MODES.size, mode enregistré = TRIG_MODES.size + numéro de la courbe)
    internal val TRIG_ALL: List<String> = TRIG_MODES.toList() + COURBES.map { "Forme : " + it.label }

    // ----- Préréglages de jeu : un interrupteur applique tous les réglages (valeurs choisies pour le jeu, pas un calcul de l'appli) -----

    internal val gachetteTenue = BooleanArray(2)
    internal val gachetteVal = FloatArray(2)
    /** 27.5 : un tic par seconde, seulement quand les astuces à l'oreille sont allumées. */
    /** 28.6 : regarde les nouvelles captures, seulement quand « Où je suis » est allumé. */
    internal val ticOuJeSuis: Runnable = object : Runnable { override fun run() { try { unTicOuJeSuis() } catch (e: Throwable) { Erreurs.noter(e) }; if (OuJeSuis.actif) main.postDelayed(this, OuJeSuis.PERIODE_MS) } }
    internal val finAppel = Runnable { fermerOreille(); taireVoix(); fermerAppelAstuce() }   // 27.7
    internal val ticAstuces: Runnable = object : Runnable { override fun run() { try { unTicAstuces() } catch (e: Throwable) { Erreurs.noter(e) }; if (AstucesVoix.actif || GuideVoix.actif) main.postDelayed(this, 1000L) } }
    internal var dernierAuto = 0L
    internal var dernierSignal = 0L
    internal var infoMaj = 0L
    internal var dernierChangementGachette = "aucun pour l'instant"
    internal var suiviInfo: TextView? = null
    /** Changements automatiques en attente (gâchettes et sticks), dans l'ordre où ils ont été demandés. */
    internal val fileAuto = FileDemandesAuto()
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
        ReglageStick("nba2k26", 1, "tirultra", "Tir ultra précis (courbe plus douce, rien ne change pendant le tir)", "precis", ajuste = -6, regles = TirInfiniPrecis.reglesDe("tirultra"), explicite = true),
        ReglageStick("nba2k26", 1, "tirmax", "Tir infiniment précis (courbe la plus douce, rien ne change pendant le tir)", "precis", ajuste = TirInfiniPrecis.AJUSTE, regles = TirInfiniPrecis.reglesDe(TirInfiniPrecis.REGLAGE), formes = TirInfiniPrecis.FORMES, explicite = true, forme = TirInfiniPrecis.FORME),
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
        ReglageStick("kcd2", 0, "vif", "Déplacement vif (esquive, sprint)", "reactif"),
        ReglageStick("kcd2", 0, "furtif", "Déplacement précis (furtivité)", "precis"),
        ReglageStick("kcd2", 0, "equiparade", "Déplacement équilibré, précis en parade (L2)", "equilibre", 0, "precis"),
        ReglageStick("kcd2", 0, "vifvisee", "Déplacement vif, précis en parade ou à l'arc (L2)", "reactif", 0, "precis"),
        ReglageStick("kcd2", 0, "visecam", "Déplacement équilibré, précis quand je vise (stick droit)", "equilibre", 2, "precis"),
        ReglageStick("kcd2", 1, "arc", "Direction d'attaque vive, précise à l'arc (L2)", "reactif", 0, "precis"),
        ReglageStick("kcd2", 1, "fine", "Visée très précise (arc sans réticule)", "precis"),
        ReglageStick("kcd2", 1, "vive", "Direction d'attaque vive (combat)", "reactif"),
        ReglageStick("kcd2", 1, "marche", "Caméra précise à l'arrêt, vive en déplacement (stick gauche)", "precis", 2, "reactif"),
        ReglageStick("got", 0, "vif", "Déplacement vif (esquive, roulade)", "reactif"),
        ReglageStick("got", 0, "furtif", "Déplacement précis (infiltration)", "precis"),
        ReglageStick("got", 0, "equivisee", "Déplacement équilibré, précis à l'arc (L2)", "equilibre", 0, "precis"),
        ReglageStick("got", 0, "vifvisee", "Déplacement vif, précis à l'arc (L2)", "reactif", 0, "precis"),
        ReglageStick("got", 0, "visecam", "Déplacement équilibré, précis quand je vise (stick droit)", "equilibre", 2, "precis"),
        ReglageStick("got", 1, "arc", "Caméra vive, précise à l'arc (L2)", "reactif", 0, "precis"),
        ReglageStick("got", 1, "fine", "Visée très précise (arc long)", "precis"),
        ReglageStick("got", 1, "vive", "Caméra vive (combat aux postures)", "reactif"),
        ReglageStick("got", 1, "marche", "Caméra précise à l'arrêt, vive en déplacement (stick gauche)", "precis", 2, "reactif"),
        ReglageStick("wolong", 0, "vif", "Déplacement vif (course)", "reactif"),
        ReglageStick("wolong", 0, "furtif", "Déplacement précis (approche discrète)", "precis"),
        ReglageStick("wolong", 0, "equivisee", "Déplacement équilibré, précis en visée (L2)", "equilibre", 0, "precis"),
        ReglageStick("wolong", 0, "vifvisee", "Déplacement vif, précis en visée (L2)", "reactif", 0, "precis"),
        ReglageStick("wolong", 0, "visecam", "Déplacement équilibré, précis quand je vise (stick droit)", "equilibre", 2, "precis"),
        ReglageStick("wolong", 1, "arc", "Caméra vive, précise en visée (L2)", "reactif", 0, "precis"),
        ReglageStick("wolong", 1, "fine", "Visée très précise (tir lointain)", "precis"),
        ReglageStick("wolong", 1, "vive", "Caméra vive (combat)", "reactif"),
        ReglageStick("wolong", 1, "marche", "Caméra précise à l'arrêt, vive en déplacement (stick gauche)", "precis", 2, "reactif"),
        ReglageStick("banishers", 0, "vif", "Déplacement vif (course)", "reactif"),
        ReglageStick("banishers", 0, "furtif", "Déplacement précis (passages étroits)", "precis"),
        ReglageStick("banishers", 0, "equivisee", "Déplacement équilibré, précis au fusil (L2)", "equilibre", 0, "precis"),
        ReglageStick("banishers", 0, "vifvisee", "Déplacement vif, précis au fusil (L2)", "reactif", 0, "precis"),
        ReglageStick("banishers", 0, "visecam", "Déplacement équilibré, précis quand je vise (stick droit)", "equilibre", 2, "precis"),
        ReglageStick("banishers", 1, "fusil", "Caméra vive, précise au fusil (L2)", "reactif", 0, "precis"),
        ReglageStick("banishers", 1, "fine", "Visée très précise (points faibles)", "precis"),
        ReglageStick("banishers", 1, "vive", "Caméra vive (combat)", "reactif"),
        ReglageStick("banishers", 1, "marche", "Caméra précise à l'arrêt, vive en déplacement (stick gauche)", "precis", 2, "reactif"),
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
        capJeu("dav", 0, "concave", "déplacement vif, équilibré en visée (R2)", "reactif", 1, "equilibre"),
        capJeu("dav", 0, "dome", "déplacement doux, équilibré quand le stick droit est poussé", "precis", 2, "equilibre"),
        capJeu("dav", 0, "creux", "déplacement équilibré, précis en visée (R2)", "equilibre", 1, "precis"),
        capJeu("dav", 1, "concave", "caméra équilibrée, précise en visée (R2)", "equilibre", 1, "precis"),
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
        capJeu("kcd2", 0, "concave", "déplacement vif, précis en parade (L2)", "reactif", 0, "precis"),
        capJeu("kcd2", 0, "dome", "déplacement doux, équilibré quand le stick droit est poussé", "precis", 2, "equilibre"),
        capJeu("kcd2", 0, "creux", "déplacement équilibré, précis en parade (L2)", "equilibre", 0, "precis"),
        capJeu("kcd2", 1, "concave", "direction d'attaque vive, précise à l'arc (L2)", "reactif", 0, "precis"),
        capJeu("kcd2", 1, "dome", "visée à l'arc très précise", "precis"),
        capJeu("kcd2", 1, "creux", "visée précise, équilibrée en déplacement (stick gauche)", "precis", 2, "equilibre"),
        capJeu("got", 0, "concave", "déplacement vif, précis à l'arc (L2)", "reactif", 0, "precis"),
        capJeu("got", 0, "dome", "déplacement doux, équilibré quand le stick droit est poussé", "precis", 2, "equilibre"),
        capJeu("got", 0, "creux", "déplacement équilibré, précis à l'arc (L2)", "equilibre", 0, "precis"),
        capJeu("got", 1, "concave", "caméra vive, précise à l'arc (L2)", "reactif", 0, "precis"),
        capJeu("got", 1, "dome", "visée à l'arc très précise", "precis"),
        capJeu("got", 1, "creux", "visée précise, équilibrée en déplacement (stick gauche)", "precis", 2, "equilibre"),
        capJeu("wolong", 0, "concave", "déplacement vif, précis en visée (L2)", "reactif", 0, "precis"),
        capJeu("wolong", 0, "dome", "déplacement doux, équilibré quand le stick droit est poussé", "precis", 2, "equilibre"),
        capJeu("wolong", 0, "creux", "déplacement équilibré, précis en visée (L2)", "equilibre", 0, "precis"),
        capJeu("wolong", 1, "concave", "caméra vive, précise en visée (L2)", "reactif", 0, "precis"),
        capJeu("wolong", 1, "dome", "visée à l'arc très précise", "precis"),
        capJeu("wolong", 1, "creux", "visée précise, équilibrée en déplacement (stick gauche)", "precis", 2, "equilibre"),
        capJeu("banishers", 0, "concave", "déplacement vif, précis au fusil (L2)", "reactif", 0, "precis"),
        capJeu("banishers", 0, "dome", "déplacement doux, équilibré quand le stick droit est poussé", "precis", 2, "equilibre"),
        capJeu("banishers", 0, "creux", "déplacement équilibré, précis au fusil (L2)", "equilibre", 0, "precis"),
        capJeu("banishers", 1, "concave", "caméra vive, précise au fusil (L2)", "reactif", 0, "precis"),
        capJeu("banishers", 1, "dome", "visée au fusil très précise", "precis"),
        capJeu("banishers", 1, "creux", "visée précise, équilibrée en déplacement (stick gauche)", "precis", 2, "equilibre"),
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
        autoJeu("cp2077", 1),
        autoJeu("kcd2", 0),
        autoJeu("kcd2", 1),
        autoJeu("got", 0),
        autoJeu("got", 1),
        autoJeu("wolong", 0),
        autoJeu("wolong", 1),
        autoJeu("banishers", 0),
        autoJeu("banishers", 1)
    )

    /** Tous les réglages de stick : ceux écrits à la main, puis ceux créés à partir des données de chaque jeu (reglagesSticksPlus), calculés au premier usage. */
    internal val REGLAGES_STICKS: List<ReglageStick> by lazy { REGLAGES_STICKS_BASE + reglagesSticksPlus() + reglagesTournoi() + reglagesSticksCrees() + reglagesSticksCombines() + reglagesTirTechniques() + reglagesArretNet() + reglageArretVif() + reglagesCentrifuge() + reglagesTripleCamera() + reglagesDoubleLarge() + reglagesDepartOr() + reglagesGesteImmediat() + reglagesTirAPart() + reglagesViseeTir() + reglagesVolantAPart() + reglagesQuartCercle() + reglagesTripleCourbe() + reglagesVolantF1() + reglagesTechniques2K26() + reglagesTirsFc24() + reglagesGestesFc24() + reglagesSticksTechniques() + reglagesSticksTechniquesPacks() }

    internal var dernierChangementStick = "aucun pour l'instant"


    /** Vrai pendant qu'un jeu se règle sur les trois profils : le profil édité change tout seul, on ne touche à rien d'autre. */
    internal var jeuTousEnCours = false

    // ---------- Notification du profil actif ----------

    /** Profil dont la notification attend ses lectures (null = rien en attente), profil d'avant, connexion ou changement, instant du changement. */
    internal var notifProfil: Int? = null
    internal var notifAvant: Int? = null
    internal var notifConnexion = false
    internal var notifDepuis = 0L

    /** Si toutes les lectures n'arrivent pas, la notification part quand même, sans les lignes qui n'ont pas été relues. */
    internal val notifSecours = Runnable { notifProfilEnvoyer() }

    // ---------- Entrées manette ----------

    /** 17.1 : pendant le test des touches seulement. */
    override fun dispatchKeyEvent(ev: android.view.KeyEvent): Boolean = TestTouches.touche(ev) || super.dispatchKeyEvent(ev)

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        TestTouches.axes(ev)
        if (isFromController(ev.source) && ev.action == MotionEvent.ACTION_MOVE) {
            handleMotion(ev); return true
        }
        return super.dispatchGenericMotionEvent(ev)
    }
}
