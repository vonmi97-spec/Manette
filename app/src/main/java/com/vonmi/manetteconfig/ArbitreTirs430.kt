package com.vonmi.manetteconfig

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap

/*
 * 4.3 : l'arbitre des tirs (NBA 2K26), essai. Le téléphone filme la télé. À chaque tir au stick droit, l'appli note la durée du geste et cherche le vert qui s'allume à l'écran.
 * Elle compare ensuite la durée des tirs verts et des autres. Elle informe, elle ne lâche jamais le tir. Les seuils de couleur sont estimés : les petites images exportées serviront à les régler.
 */
internal const val DEMANDE_IMAGES_TIRS = 4817
internal class TirVu(val direction: Int, val duree: Int, val vert: Boolean, val ecart: Float) { fun texte() = "$direction,$duree,${if (vert) 1 else 0},${"%.4f".format(java.util.Locale.US, ecart)}" }
internal fun lireTirs(s: String?): List<TirVu> = s.orEmpty().split(";").mapNotNull { e -> val p = e.split(","); if (p.size != 4) null else TirVu(p[0].toIntOrNull() ?: return@mapNotNull null, p[1].toIntOrNull() ?: return@mapNotNull null, p[2] == "1", p[3].toFloatOrNull() ?: return@mapNotNull null) }

/** Reconnaît les tirs et le vert (testée, sans Android). Temps en secondes. */
internal class ArbitreTirs {
    private var haut = 0.0; private var dir = 0
    class Attente(val t: Double, val dir: Int, val duree: Int)
    var attente: Attente? = null; val tirs = ArrayList<TirVu>(); private val passe = ArrayDeque<Pair<Double, Float>>()
    fun stick(t: Double, x: Float, y: Float) {
        val a = kotlin.math.hypot(x, y)
        if (a > 0.95f) { if (haut == 0.0) { haut = t; dir = directionTir(x, y) } }
        else if (a < 0.85f && haut > 0.0) { val d = Math.round((t - haut) * 1000).toInt(); haut = 0.0; if (d in 230..2000 && attente == null) attente = Attente(t, dir, d) }
    }
    /** Part de l'image d'un vert vif ; rend le tir jugé quand 1,6 s sont passées. */
    fun image(t: Double, vert: Float): TirVu? {
        passe.addLast(t to vert); while (passe.size > 200) passe.removeFirst()
        val a = attente ?: return null; if (t < a.t + 1.6) return null
        attente = null
        val avant = passe.filter { it.first in a.t - 0.8..a.t }.map { it.second }.sorted(); val apres = passe.filter { it.first > a.t + 0.05 && it.first <= a.t + 1.6 }.map { it.second }.sorted()
        if (avant.size < 5 || apres.size < 8) return null
        val e = apres[apres.size - 3] - avant[avant.size * 9 / 10]   // le 3e plus fort : une seule image ne suffit pas
        return TirVu(a.dir, a.duree, e > SEUIL_VERT, e).also { tirs.add(it) }
    }
    companion object { const val SEUIL_VERT = 0.004f }
}
/** 0 haut, 1 bas, 2 gauche, 3 droite. */
internal fun directionTir(x: Float, y: Float): Int = if (Math.abs(y) >= Math.abs(x)) (if (y > 0) 0 else 1)   // 4.6 : y positif vers le haut, comme secteurStick
    else if (x < 0) 2 else 3
internal val NOMS_TIR = listOf("Stick en haut", "Stick en bas", "Stick à gauche", "Stick à droite")

/** Vert vif dans une image réduite : part des cases du cadre (fonction pure, testée). u et v centrés sur 0. */
internal fun partVerte(y: FloatArray, u: FloatArray, v: FloatArray): Float {
    var n = 0; var vus = 0
    for (j in (COUL_H * 0.15f).toInt() until (COUL_H * 0.85f).toInt()) for (i in (COUL_L * CADRE_G).toInt() until (COUL_L * CADRE_D).toInt()) { val k = j * COUL_L + i; vus++; if (u[k] < -22f && v[k] < -28f && y[k] > 90f) n++ }
    return if (vus == 0) 0f else n.toFloat() / vus
}

/** Conseil par direction : comparaison de la durée des verts et des autres (fonction pure, testée). */
internal fun conseilsTirs(l: List<TirVu>): List<String> = l.groupBy { it.direction }.toSortedMap().map { (d, t) ->
    val v = t.filter { it.vert }.map { it.duree }.sorted(); val r = t.filter { !it.vert }.map { it.duree }.sorted()
    val debut = "${NOMS_TIR[d.coerceIn(0, 3)]} : ${v.size} verts sur ${t.size}"
    if (v.size < 5 || r.size < 5) "$debut · pas encore assez pour un conseil" else {
        val mv = v[v.size / 2]; val e = r[r.size / 2] - mv; val tot = r.count { it < mv - 15 }; val tard = r.count { it > mv + 15 }
        "$debut · geste d'environ $mv ms quand c'est vert" + when { e >= 15 && tard > tot -> " : tes ratés durent $e ms de plus, lâche plus tôt"; e <= -15 && tot > tard -> " : tes ratés durent ${-e} ms de moins, lâche plus tard"; else -> " : tes ratés ne viennent pas toujours du même côté ($tot trop tôt, $tard trop tard)" } }
}

internal object SuiviTirs { var arbitre = ArbitreTirs(); var numero = 0; private var faites = 0; private var dernierT = 0.0
    private val MOMENTS = listOf(0.15, 0.4, 0.7, 1.0, 1.4)
    fun repartir() { arbitre = ArbitreTirs(); faites = 0; dernierT = 0.0 }
    /** Sur le fil de la caméra : juge le tir et garde cinq petites images. */
    fun image(a: MainActivity, t: Double, g: FloatArray, y: FloatArray, u: FloatArray, v: FloatArray) {
        val at = synchronized(arbitre) { arbitre.attente }
        if (at != null) { if (at.t != dernierT) { dernierT = at.t; faites = 0; numero++ }
            while (faites < MOMENTS.size && t >= at.t + MOMENTS[faites]) { garder(a, "%03d_%d_%s".format(numero % 40, faites, listOf("haut", "bas", "gauche", "droite")[at.dir]), g, u, v); faites++ } }
        val r = synchronized(arbitre) { arbitre.image(t, partVerte(y, u, v)) } ?: return
        a.main.post { a.noterTirVu(r) }
    }
    private fun garder(a: MainActivity, nom: String, g: FloatArray, u: FloatArray, v: FloatArray) = try {
        val d = java.io.File(a.filesDir, "tirs").apply { mkdirs() }; val prefixe = nom.take(5); d.listFiles()?.filter { it.name.startsWith(prefixe) }?.forEach { it.delete() }
        java.io.File(d, "$nom.jpg").outputStream().use { enCouleur(g, u, v).compress(Bitmap.CompressFormat.JPEG, 80, it) }; Unit
    } catch (_: Throwable) { }
}

internal fun enCouleur(g: FloatArray, u: FloatArray, v: FloatArray): Bitmap {
    val c = IntArray(OEIL_L * OEIL_H) { k -> val x = k % OEIL_L * COUL_L / OEIL_L; val yy = k / OEIL_L * COUL_H / OEIL_H; val uu = u[yy * COUL_L + x]; val vv = v[yy * COUL_L + x]; val l = g[k]
        fun o(f: Float) = f.toInt().coerceIn(0, 255)
        (0xFF shl 24) or (o(l + 1.402f * vv) shl 16) or (o(l - 0.344f * uu - 0.714f * vv) shl 8) or o(l + 1.772f * uu) }
    return Bitmap.createBitmap(c, OEIL_L, OEIL_H, Bitmap.Config.ARGB_8888)
}

internal fun MainActivity.noterTirVu(r: TirVu) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val l = (lireTirs(p.getString("tirsVus", null)) + r).takeLast(300)
    p.edit().putString("tirsVus", l.joinToString(";") { it.texte() }).apply()
    noterJournal("Arbitre des tirs", NOMS_TIR[r.direction], "${r.duree} ms, ${if (r.vert) "vert" else "pas de vert"} (écart ${"%.4f".format(java.util.Locale.US, r.ecart)})", false)
}

internal fun MainActivity.buildArbitre() {
    if (Oeil.mode == 3) { carteEnCours("🏀 L'arbitre regarde"); return }
    val g = JEUX_REGLAGE.first { it.id == "nba2k26" }; val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (!jeuReglageActif(g, 0)) { content.addView(card(title("🏀 L'arbitre des tirs — essai"), body("Active d'abord NBA 2K26."), button("Mes jeux") { showTab(ONGLET_JEUX) })); return }
    content.addView(card(title("🏀 L'arbitre des tirs — essai"), body("Le téléphone filme ta télé pendant que tu joues. À chaque tir au stick droit, l'appli mesure ton geste et regarde si le vert s'allume."),
        body("1. Laisse le retour de tir affiché dans le jeu.\n2. Pose le téléphone face à la télé, l'image dans le cadre orange.\n3. Joue, l'appli ouverte. Commence par l'entraînement : au moins 30 tirs.\nL'appli ne lâche jamais le tir à ta place."), button("Commencer") { lancerOeil(3) }))
    val l = lireTirs(p.getString("tirsVus", null)); if (l.isEmpty()) return
    content.addView(card(title("Mes tirs"), texte(conseilsTirs(l).joinToString("\n\n"), 14f, TEXT), body("Premier essai : le vert peut être mal vu. Compare avec ce que tu as vu à l'écran, et envoie-moi les images si ça ne colle pas. Elles montrent ta télé et ce qu'il y a autour : regarde-les avant de les envoyer."),
        twoButtons("Exporter les images", { exporterImagesTirs() }, "Effacer", { p.edit().remove("tirsVus").apply(); java.io.File(filesDir, "tirs").deleteRecursively(); rebuildKeepScroll() })))
}
internal fun MainActivity.exporterImagesTirs() {
    if (java.io.File(filesDir, "tirs").listFiles().isNullOrEmpty()) { toast("Aucune image pour l'instant"); return }
    try { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "application/zip"; putExtra(Intent.EXTRA_TITLE, "tirs-nba.zip") }, DEMANDE_IMAGES_TIRS) } catch (_: Throwable) { toast("Export impossible") }
}
internal fun MainActivity.imagesTirsVers(uri: android.net.Uri) = try {
    contentResolver.openOutputStream(uri)?.use { o -> java.util.zip.ZipOutputStream(o).use { z ->
        for (f in java.io.File(filesDir, "tirs").listFiles().orEmpty().sortedBy { it.name }) { z.putNextEntry(java.util.zip.ZipEntry(f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
        z.putNextEntry(java.util.zip.ZipEntry("tirs.txt")); z.write((getSharedPreferences("etat", Context.MODE_PRIVATE).getString("tirsVus", "") ?: "").replace(";", "\n").toByteArray()); z.closeEntry() } } ?: throw IllegalStateException()
    toast("Images exportées")
} catch (_: Throwable) { toast("Export impossible") }
