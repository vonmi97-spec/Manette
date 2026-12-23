package com.vonmi.manetteconfig

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/*
 * 4.2, premier essai : le téléphone filme la télé. « L'œil » mesure la réponse de la caméra du jeu au stick droit ; « Chrono télé » mesure le retard entre le pouce et l'image.
 * Les images sont calculées sur le téléphone et oubliées aussitôt : rien n'est enregistré ni envoyé. L'appli ne bouge jamais le stick.
 */
internal const val ONGLET_OEIL = 14
internal const val ONGLET_CHRONO = 15
internal const val DEMANDE_CAMERA = 45
internal const val COUL_L = 80   // 4.3 : couleurs, une case sur quatre
internal const val COUL_H = 60

internal object Oeil {
    @Volatile var mode = 0   // 0 rien, 1 L'œil, 2 Chrono télé, 3 arbitre des tirs, 4 il regarde (3 et 4 : pendant le jeu, la manette vit normalement)
    val reserve: Boolean get() = mode == 1 || mode == 2
    var debut = 0L
    var vitesse = VitesseImage(); var reponse = ReponseJeu(); var chrono = ChronoTele()
    var vue: TextView? = null; var image: ImageView? = null
    var camera: CameraDevice? = null; var lecteur: ImageReader? = null; var fil: HandlerThread? = null; var session = 0
    var ips = 0; var vuesOk = 0; var vuesTotal = 0; var numero = 0
    var ecran = 0   // choix du mode de la télé pour le chrono
    /** Dernières positions : temps (s), sortie X et Y du stick droit (ce que reçoit le jeu), poussée des deux sticks. */
    private val passe = ArrayDeque<DoubleArray>()
    private var lache = true
    fun vider() = synchronized(passe) { passe.clear(); lache = true }

    fun recoit(payload: ByteArray): Boolean {
        if (mode == 0 || mode == 4) return false
        if (mode == 3) { if (payload[0].toInt() == 8 && payload.size >= 18) { fun v(i: Int) = ((payload[2 + i * 2].toInt() and 0xFF) or (payload[3 + i * 2].toInt() shl 8)).toShort() / 32768f
            val t = SystemClock.elapsedRealtimeNanos() / 1e9; synchronized(SuiviTirs.arbitre) { SuiviTirs.arbitre.stick(t, v(4), v(5)) } }; return false }
        if (payload[0].toInt() == 8 && payload.size >= 18) {
            fun v(i: Int) = ((payload[2 + i * 2].toInt() and 0xFF) or (payload[3 + i * 2].toInt() shl 8)).toShort() / 32768.0
            val t = SystemClock.elapsedRealtimeNanos() / 1e9
            synchronized(passe) { passe.addLast(doubleArrayOf(t, v(6), v(7))); while (passe.size > 200) passe.removeFirst() }
            val a = maxOf(Math.hypot(v(0), v(1)), Math.hypot(v(4), v(5)))
            if (a < 0.15) lache = true else if (a > 0.5 && lache) { lache = false; if (mode == 2) synchronized(chrono) { chrono.geste(t) } }
        }
        return true
    }
    /** Sortie horizontale tenue depuis 0,45 s (à 4 points près), sinon null. */
    fun tenue(t: Double): Float? = synchronized(passe) {
        if (passe.isEmpty()) return null
        val i = passe.indexOfLast { it[0] <= t - 0.45 }.coerceAtLeast(0); if (passe[i][0] > t - 0.45) return null
        var bas = 2.0; var haut = -2.0; var y = 0.0
        for (k in i until passe.size) { val p = passe[k]; if (p[0] > t) break; bas = minOf(bas, p[1]); haut = maxOf(haut, p[1]); y = maxOf(y, Math.abs(p[2])) }
        if (haut - bas > 0.04 || y > 0.2) null else Math.abs((haut + bas) / 2).toFloat().coerceAtMost(1f)
    }
}

/** Position du point (i, j) de l'image droite dans l'image du capteur tournée de [rot] degrés (fonction pure, testée). */
internal fun pointCapteur(u: Float, v: Float, l: Int, h: Int, rot: Int): Pair<Int, Int> {
    val (x, y) = when (rot) { 90 -> v to 1f - u; 180 -> 1f - u to 1f - v; 270 -> 1f - v to u; else -> u to v }
    return (x * l).toInt().coerceIn(0, l - 1) to (y * h).toInt().coerceIn(0, h - 1)
}

private class Grille(l: Int, h: Int, rot: Int, pasLigne: Int) {
    /** Deux points du capteur par case : assez pour réduire le bruit. */
    val a = IntArray(OEIL_L * OEIL_H); val b = IntArray(OEIL_L * OEIL_H)
    init { for (j in 0 until OEIL_H) for (i in 0 until OEIL_L) { val k = j * OEIL_L + i
        pointCapteur((i + 0.25f) / OEIL_L, (j + 0.25f) / OEIL_H, l, h, rot).let { (x, y) -> a[k] = y * pasLigne + x }; pointCapteur((i + 0.75f) / OEIL_L, (j + 0.75f) / OEIL_H, l, h, rot).let { (x, y) -> b[k] = y * pasLigne + x } } }
}

internal fun MainActivity.lancerOeil(mode: Int) {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (mode <= 2 && (jeuTousEnCours || bancActif || prechauffeEnCours || etapesEcriture > 0 || miroirActif() || miroirEnConstruction())) { toast("L'appli prépare le jeu : réessaie dans quelques secondes"); return }
    if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) { requestPermissions(arrayOf(Manifest.permission.CAMERA), DEMANDE_CAMERA); toast("Autorise la caméra, puis relance"); return }
    val o = Oeil; o.vider(); o.vitesse = VitesseImage(); o.reponse = ReponseJeu(); o.chrono = ChronoTele(); o.ips = 0; o.vuesOk = 0; o.vuesTotal = 0; o.numero = 0
    o.debut = System.currentTimeMillis(); o.mode = mode; if (o.reserve) bancActif = true; if (mode == 3) SuiviTirs.repartir(); ApercuDirect.preparer()   // 5.29
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    setStreams(3); rebuildKeepScroll()
    try { ouvrirCamera() } catch (e: Throwable) { arreterOeil(); toast("Caméra impossible à ouvrir : ${e.message ?: e.javaClass.simpleName}"); return }
    suivreOeil(o.session)
}

@SuppressLint("MissingPermission")
@Suppress("DEPRECATION")
private fun MainActivity.ouvrirCamera() {
    val o = Oeil; val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
    val id = cm.cameraIdList.first { cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK }
    val car = cm.getCameraCharacteristics(id)
    val taille = car.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)!!.getOutputSizes(ImageFormat.YUV_420_888).filter { it.width >= 640 && it.height >= 480 }.minByOrNull { it.width * it.height }!!
    val cadence = car.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)!!.filter { it.upper <= 60 }.maxWithOrNull(compareBy({ it.upper }, { it.lower }))
    val rotEcran = (currentDisplay()?.rotation ?: 0) * 90
    val rot = ((car.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90) - rotEcran + 360) % 360
    val horlogeReelle = car.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE) == CameraMetadata.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME
    val moi = ++o.session
    val fil = HandlerThread("oeil").apply { start() }; o.fil = fil; val h = Handler(fil.looper)
    val lecteur = ImageReader.newInstance(taille.width, taille.height, ImageFormat.YUV_420_888, 3); o.lecteur = lecteur
    var grille: Grille? = null; val g = FloatArray(OEIL_L * OEIL_H)
    var cases: IntArray? = null; val cy = FloatArray(COUL_L * COUL_H); val cu = FloatArray(COUL_L * COUL_H); val cv = FloatArray(COUL_L * COUL_H)
    lecteur.setOnImageAvailableListener({ r ->
        val im: Image = try { r.acquireLatestImage() } catch (_: Throwable) { null } ?: return@setOnImageAvailableListener
        try {
            if (moi != o.session || o.mode == 0) return@setOnImageAvailableListener
            val plan = im.planes[0]; val tampon = plan.buffer; val f = grille ?: Grille(taille.width, taille.height, rot, plan.rowStride).also { grille = it }
            for (k in g.indices) g[k] = ((tampon.get(f.a[k]).toInt() and 0xFF) + (tampon.get(f.b[k]).toInt() and 0xFF)) / 2f
            // Heure de l'image dans l'horloge des positions du stick
            val t = (if (horlogeReelle) im.timestamp else SystemClock.elapsedRealtimeNanos() - (System.nanoTime() - im.timestamp)) / 1e9
            if (o.mode >= 3) {
                val pu = im.planes[1]; val pv = im.planes[2]; val l2 = taille.width / 2; val h2 = taille.height / 2
                val c = cases ?: IntArray(COUL_L * COUL_H) { k -> pointCapteur((k % COUL_L + 0.5f) / COUL_L, (k / COUL_L + 0.5f) / COUL_H, l2, h2, rot).let { (x, y) -> y * pu.rowStride + x * pu.pixelStride } }.also { cases = it }
                for (k in c.indices) { cu[k] = ((pu.buffer.get(c[k]).toInt() and 0xFF) - 128).toFloat(); cv[k] = ((pv.buffer.get(c[k]).toInt() and 0xFF) - 128).toFloat()
                    var m = 0f; val y0 = k / COUL_L * 4; val x0 = k % COUL_L * 4; for (j in 0..3) for (i in 0..3) m += g[(y0 + j) * OEIL_L + x0 + i]; cy[k] = m / 16f }
                if (o.mode == 3) SuiviTirs.image(this, t, g, cy, cu, cv) else Regard.image(this, t, cy, cu, cv)
            }
            imageOeil(t, g)
        } catch (_: Throwable) { } finally { im.close() }
    }, h)
    cm.openCamera(id, object : CameraDevice.StateCallback() {
        override fun onOpened(c: CameraDevice) {
            if (moi != o.session) { c.close(); return }
            o.camera = c
            val ap = ApercuDirect.taille(car.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)!!.getOutputSizes(SurfaceTexture::class.java).orEmpty().map { it.width to it.height }, taille.width to taille.height)   // 5.29
            val ecran = ApercuDirect.surface(ap.first, ap.second); main.post { ApercuDirect.retourner(this@ouvrirCamera) }
            fun ouvrir(vers: android.view.Surface?) { try {
                c.createCaptureSession(listOfNotNull(lecteur.surface, vers), object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(s: CameraCaptureSession) {
                        try {
                            val d = c.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply { addTarget(lecteur.surface); vers?.let { addTarget(it) }
                                cadence?.let { set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
                                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO); set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF) }
                            s.setRepeatingRequest(d.build(), null, h); ApercuDirect.direct = vers != null
                        } catch (_: Throwable) { echec(moi) }
                    }
                    override fun onConfigureFailed(s: CameraCaptureSession) { if (vers != null) ouvrir(null) else echec(moi) }   // sans l'image directe, l'aperçu gris revient
                }, h)
            } catch (_: Throwable) { if (vers != null) ouvrir(null) else echec(moi) } }
            ouvrir(ecran)
        }
        override fun onDisconnected(c: CameraDevice) { c.close(); echec(moi) }
        override fun onError(c: CameraDevice, e: Int) { c.close(); echec(moi) }
    }, h)
}

private fun MainActivity.echec(session: Int) { main.post { if (session == Oeil.session && Oeil.mode != 0) { arreterOeil(); toast("La caméra s'est arrêtée : ferme les autres applis photo et recommence") } } }

/** Une image, sur le fil de la caméra. */
private fun MainActivity.imageOeil(t: Double, g: FloatArray) {
    val o = Oeil; o.numero++; o.vuesTotal++
    if (o.mode == 1) {
        val v = o.vitesse.ajouter(t, g)
        if (v != null) { o.vuesOk++; o.tenue(t)?.let { s -> synchronized(o.reponse) { o.reponse.noter(s, v) } } }
    } else if (o.mode == 2) synchronized(o.chrono) { o.chrono.image(t, g) }
    if (ApercuDirect.direct || o.numero % (if (o.mode >= 3) 15 else 4) != 0) return   // 5.29 : aperçu gris seulement en secours
    // Aperçu : exactement ce qui est mesuré, une case sur deux, avec le cadre à remplir
    val l = OEIL_L / 2; val h = OEIL_H / 2; val c = IntArray(l * h)
    val cg = (l * CADRE_G).toInt(); val cd = (l * CADRE_D).toInt(); val ch = (h * 0.15f).toInt(); val cb = (h * 0.85f).toInt()
    for (y in 0 until h) for (x in 0 until l) { val n = g[y * 2 * OEIL_L + x * 2].toInt().coerceIn(0, 255)
        c[y * l + x] = if ((x == cg || x == cd) && y in ch..cb || (y == ch || y == cb) && x in cg..cd) ACCENT else (0xFF shl 24) or (n shl 16) or (n shl 8) or n }
    val b = Bitmap.createBitmap(c, l, h, Bitmap.Config.ARGB_8888); main.post { if (o.mode != 0) o.image?.setImageBitmap(b) }
}

private fun MainActivity.suivreOeil(session: Int) {
    val o = Oeil; if (o.mode == 0 || session != o.session) return
    if (!scuf.ready || !auPremierPlan) { arreterOeil(); return }
    val s = (System.currentTimeMillis() - o.debut) / 1000
    if (o.vuesTotal == 0 && s > 6) { arreterOeil(); toast("La caméra n'envoie pas d'image"); return }
    if (o.mode == 1) {
        val (n, haut, fini) = synchronized(o.reponse) { Triple(o.reponse.remplies(), o.reponse.haut(), o.reponse.complete()) }
        o.vue?.text = "Pousse le stick droit vers la droite TRÈS lentement jusqu'au bord, reviens lentement, et recommence.\n" +
            "Positions mesurées : $n sur 15 au moins" + (if (haut) ", bord compris" else ", bord pas encore vu") + " · images lisibles : ${if (o.vuesTotal == 0) 0 else o.vuesOk * 100 / o.vuesTotal} % · ${if (s < 1) 0 else o.vuesTotal / s} images par seconde · $s s" +
            (if (s > 25 && !haut) "\nLe bord va trop vite pour la caméra ? Baisse la sensibilité de la caméra dans le jeu, le temps de la mesure." else "")
        if (fini || s > 150) { finirOeil(); return }
    } else if (o.mode == 3) {
        val l = synchronized(SuiviTirs.arbitre) { SuiviTirs.arbitre.tirs.toList() }; o.vue?.text = "Joue normalement. Tirs vus : ${l.size}, verts : ${l.count { it.vert }}" + (l.lastOrNull()?.let { "\nDernier : ${NOMS_TIR[it.direction]}, ${it.duree} ms, ${if (it.vert) "vert" else "pas de vert"}" } ?: "")
    } else if (o.mode == 4) {
        if (Regard.phase in 1..2) { val n = synchronized(Regard.vus) { Regard.vus[Regard.phase - 1].size }; o.vue?.text = "Joue normalement dans cette situation : ${100 - n} images encore"; if (n >= 100) { finirApprentissage(); return } }
        else o.vue?.text = "Je vois : ${nomsSituations(Regard.jeu).getOrNull(Regard.lisseur.retenue) ?: "je ne sais pas encore"}"
    } else {
        val t = SystemClock.elapsedRealtimeNanos() / 1e9
        val (n, pret, agite) = synchronized(o.chrono) { Triple(o.chrono.mesures.size, o.chrono.pret(t), o.chrono.agite) }
        o.vue?.text = (if (agite) "⚠ L'image bouge toute seule : va dans un menu sans animation" else if (pret) "👉 Un coup de stick sec, maintenant" else "Attends, stick lâché…") + "\nMesures : $n sur 12 · $s s"
        if (n >= 12 || s > 120) { finirChrono(); return }
    }
    main.postDelayed({ suivreOeil(session) }, 100L)
}

internal fun MainActivity.arreterOeil() {
    val o = Oeil; if (o.mode == 0) return
    val reserve = o.reserve; o.mode = 0; o.session++; o.vue = null; o.image = null
    try { o.camera?.close() } catch (_: Throwable) { }; try { o.lecteur?.close() } catch (_: Throwable) { }; o.fil?.quitSafely()
    o.camera = null; o.lecteur = null; o.fil = null
    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    if (reserve) bancActif = false
    setStreams(modeFor(currentTab)); if (reserve) appliquerVoulues(); rebuildKeepScroll()
}

/** Points mesurés gardés pour un jeu : « 0:0.00,5:0.00,… » (fonction pure, testée). */
internal fun lireOeil(s: String?): List<Pair<Int, Float>>? = s?.split(",")?.mapNotNull { e -> e.split(":").takeIf { it.size == 2 }?.let { (it[0].toIntOrNull() ?: return@mapNotNull null) to (it[1].toFloatOrNull() ?: return@mapNotNull null) } }?.takeIf { it.size >= 6 }
internal fun ecrireOeil(p: List<Pair<Int, Float>>) = p.joinToString(",") { "${it.first}:${"%.3f".format(java.util.Locale.US, it.second)}" }

private fun MainActivity.finirOeil() {
    val p = synchronized(Oeil.reponse) { Oeil.reponse.points() }; val haut = Oeil.reponse.haut(); val lisibles = Oeil.vuesOk * 100 / maxOf(1, Oeil.vuesTotal)
    arreterOeil()
    val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) } ?: return
    noterJournal("L'œil", "mesure", "${g.nom} : ${if (p.isEmpty()) "trop peu de positions" else ecrireOeil(p)} · bord ${if (haut) "vu" else "pas vu"} · $lisibles % d'images lisibles", false)
    if (p.isEmpty()) { toast("Pas assez de mesures : rapproche le téléphone, éclaire moins la pièce, pousse plus lentement"); return }
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString("oeil_${g.id}", ecrireOeil(p)).putBoolean("oeilHaut_${g.id}", haut).apply()
    rebuildKeepScroll()
}

private fun MainActivity.finirChrono() {
    val r = synchronized(Oeil.chrono) { Oeil.chrono.resultat() }; val n = Oeil.chrono.mesures.size
    arreterOeil()
    if (r == null) { toast("Seulement $n mesures : il en faut 8. Choisis un menu où chaque coup de stick change l'image"); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val nom = MODES_TELE[Oeil.ecran]
    val l = listOf("$nom : ${r.first} ms (± ${r.second})") + (p.getString("chronoTele", "") ?: "").split("\n").filter { it.isNotBlank() }
    p.edit().putString("chronoTele", l.take(8).joinToString("\n")).apply()
    noterJournal("Chrono télé", nom, "${r.first} ms, écart ${r.second} ms, $n mesures", false); rebuildKeepScroll()
}
internal val MODES_TELE = listOf("Mode jeu", "Autre mode", "Autre écran")

private fun MainActivity.apercu(): FrameLayout = FrameLayout(this).apply {
    addView(ApercuDirect.creer(this@apercu)); addView(ImageView(this@apercu).apply { scaleType = ImageView.ScaleType.FIT_XY; Oeil.image = this }); addView(CadreTele(this@apercu, dp(2).toFloat()))
    val large = paysage(); val h = dp(if (large) 170 else 320)
    layoutParams = LinearLayout.LayoutParams(if (large) h * 4 / 3 else h * 3 / 4, h).apply { gravity = Gravity.CENTER_HORIZONTAL }
}
internal fun MainActivity.carteEnCours(nom: String) {
    val t = texte("La caméra s'ouvre…", 15f, TEXT); Oeil.vue = t
    content.addView(card(title(nom), t, apercu(), button("Arrêter") { arreterOeil() }))
}

internal fun MainActivity.buildOeil() {
    if (Oeil.mode == 1) { carteEnCours("👁️ Mesure en cours"); return }
    val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) }
    if (g == null || g.id !in TripleCamera.JEUX) { content.addView(card(title("👁️ L'œil — essai"), body("L'œil mesure la caméra du jeu : il marche dans les 7 jeux d'aventure. Dans NBA, FC 24 et F1, le stick ne tourne pas la caméra. Active d'abord un jeu d'aventure."), button("Mes jeux") { showTab(ONGLET_JEUX) })); return }
    content.addView(card(title("👁️ L'œil — essai"),
        body("Le téléphone filme ta télé pendant que tu tournes la caméra du jeu, et l'appli mesure comment ${g.nom} répond vraiment."),
        body("1. Pose le téléphone bien droit et stable face à la télé.\n2. Dans le jeu, sois debout, sans ennemi, dans un décor avec des détails.\n3. La télé doit remplir le cadre orange.\n4. Ne touche que le stick droit."),
        body("Les images restent sur le téléphone et sont oubliées aussitôt."), button("Commencer") { lancerOeil(1) }))
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val m = lireOeil(p.getString("oeil_${g.id}", null)) ?: return
    val haut = p.getBoolean("oeilHaut_${g.id}", false); val z = CalculOeil.zone(m); val zr = z ?: zoneJeu(g.id, 1); val cible = SurMesure.cibles(g.id).firstOrNull { it.cle == TripleCamera.exploration(g.id) }
    val v = arrayListOf<android.view.View>(title("Résultat pour ${g.nom}"))
    v.add(label("Réponse du jeu (vitesse de la caméra selon le stick)"))
    v.add(CourbeApercu(this).apply { pts = (listOf(0 to 0) + m.filter { it.first in 1..99 }.map { it.first to Math.round(it.second * 100) } + (100 to 100)); couleur = ACCENT; lisse = false })
    v.add(body(if (z == null) "Zone morte du jeu : pas vue. L'appli l'annule peut-être déjà (${zoneJeu(g.id, 1)} %)." else if (z == 0) "Zone morte du jeu : aucune, ou moins de 5 %." else "Zone morte du jeu : environ $z % (à 4 points près). L'appli en annule ${zoneJeu(g.id, 1)} %."))
    val zoneUtile = z != null && z in 1..NeutreJeu.ZONE_MAX && Math.abs(z - zoneJeu(g.id, 1)) >= 3
    val ecart = CalculOeil.ecart(m, zr); var courbe: List<Pair<Int, Int>>? = null
    if (!haut) v.add(body("Le bord du stick n'a pas pu être mesuré : seule la zone morte est proposée."))
    else { v.add(body(if (ecart < 10) "Le jeu répond presque droit : aucune courbe à corriger." else "Le jeu déforme ton geste de $ecart points au pire."))
        if (ecart >= 10 && cible != null) courbe = CalculOeil.courbe(m, zr, pointsPlaces(listOf(cible.courbe), 0)) }
    val enPlace = p.contains("oeilAvant_${g.id}")
    if (courbe != null) { v.add(label("Courbe corrigée proposée pour regarder autour")); v.add(CourbeApercu(this).apply { pts = courbe; couleur = CouleursSections.JEUX; lisse = false }) }
    if (!enPlace && (zoneUtile || courbe != null)) v.add(button("Mettre cette correction") { accepterOeil(g, if (zoneUtile) z else null, courbe, cible) })
    if (enPlace) v.add(button("Revenir à avant L'œil") { annulerOeil(g, cible) })
    content.addView(card(*v.toTypedArray()))
}

private fun MainActivity.accepterOeil(g: JeuReglage, zone: Int?, courbe: List<Pair<Int, Int>>?, c: CibleMesure?) {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }; if (jeuTousEnCours || bancActif) { toast("Patiente : un jeu est en train de se régler"); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val ed = p.edit()
    ed.putString("oeilAvant_${g.id}", "${if (p.contains(cleZoneJeu(g.id, 1))) p.getInt(cleZoneJeu(g.id, 1), 0) else -1}|${neutreJeuActif(g.id)}|${c?.let { p.getString(SurMesure.cleCourbe(it.cle), "") } ?: ""}")
    if (zone != null) ed.putInt(cleZoneJeu(g.id, 1), zone).putBoolean(cleNeutreJeu(g.id), true)
    if (courbe != null && c != null) ed.putString(SurMesure.cleCourbe(c.cle), ptsToStr(courbe))
    ed.apply(); oublierTramesPretes(); noterJournal("L'œil", "correction acceptée", "${g.nom} : zone ${zone ?: "gardée"}, courbe ${courbe?.joinToString(" ") { "${it.first}→${it.second}" } ?: "gardée"}", false)
    jeuReglageAvecPack(g, packChoisi(g)); rebuildKeepScroll()
}
private fun MainActivity.annulerOeil(g: JeuReglage, c: CibleMesure?) {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }; if (jeuTousEnCours || bancActif) { toast("Patiente : un jeu est en train de se régler"); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val a = (p.getString("oeilAvant_${g.id}", null) ?: return).split("|"); val ed = p.edit().remove("oeilAvant_${g.id}")
    val z = a.getOrNull(0)?.toIntOrNull() ?: -1; if (z >= 0) ed.putInt(cleZoneJeu(g.id, 1), z) else ed.remove(cleZoneJeu(g.id, 1))
    ed.putBoolean(cleNeutreJeu(g.id), a.getOrNull(1) != "false")
    if (c != null) a.getOrNull(2).orEmpty().let { if (it.isEmpty()) ed.remove(SurMesure.cleCourbe(c.cle)) else ed.putString(SurMesure.cleCourbe(c.cle), it) }
    ed.apply(); oublierTramesPretes(); noterJournal("L'œil", "retour en arrière", g.nom, false); jeuReglageAvecPack(g, packChoisi(g)); rebuildKeepScroll()
}

internal fun MainActivity.buildChrono() {
    if (Oeil.mode == 2) { carteEnCours("⏱️ Chrono en cours"); return }
    content.addView(card(title("⏱️ Chrono télé — essai"),
        body("Le téléphone filme ta télé et mesure le temps entre ton coup de stick et l'image. Fais la mesure dans chaque mode de la télé, puis garde le plus rapide."),
        body("1. Ouvre un menu sans animation où le stick gauche déplace la sélection (réglages de la PS5 par exemple).\n2. Pose le téléphone face à la télé, l'image dans le cadre orange.\n3. Attends « maintenant », puis un coup de stick sec. 12 fois."),
        chipRow(MODES_TELE, Oeil.ecran, ACCENT2) { i -> Oeil.ecran = i; rebuildKeepScroll() }, button("Commencer") { lancerOeil(2) }))
    val r = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("chronoTele", null) ?: return
    content.addView(card(title("Mes mesures"), texte(r, 15f, TEXT), body("Compare les modes entre eux : la différence est plus sûre que le chiffre seul, qui peut se tromper de 20 à 30 ms. Moins de 5 ms d'écart ne veut rien dire."),
        button("Effacer les mesures") { getSharedPreferences("etat", Context.MODE_PRIVATE).edit().remove("chronoTele").apply(); rebuildKeepScroll() }))
}
