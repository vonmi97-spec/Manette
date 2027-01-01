package com.vonmi.manetteconfig

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import java.io.File
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/*
 * 29.0 : mieux se repérer sur une capture de la carte.
 * 1. Plusieurs noms visibles : de quel côté du lieu on est, et entre quels lieux. Une direction, jamais une distance : l'échelle de la carte change avec le zoom.
 * 2. Un nom inconnu lu près du joueur est gardé ; le joueur dit une fois à quel lieu il correspond.
 * 3. L'icône du personnage : montrée une fois du doigt, retrouvée ensuite par ses couleurs, même tournée. Pas trouvée, ou deux fois : le centre de la carte, comme avant.
 */
/** Les couleurs qui distinguent l'icône, et combien de points de chacune autour d'elle. */
internal class Empreinte(val couleurs: List<Int>, val points: List<Int>) { fun texte() = couleurs.zip(points).joinToString(";") { "${it.first},${it.second}" }
    companion object { fun lire(s: String?): Empreinte? = try { s?.split(";")?.map { it.split(",") }?.let { l -> Empreinte(l.map { it[0].toInt() }, l.map { it[1].toInt() }) }?.takeIf { it.couleurs.isNotEmpty() && it.points.all { n -> n > 0 } } } catch (_: Exception) { null } } }
/** Un lieu lu sur la carte ; [x] et [y] en largeurs d'image. */
internal class Vu(val lieu: LieuConnu, val x: Float, val y: Float)

internal object Localiser {
    const val LARGEUR = 960; const val RAYON = 13; private const val ECART = 30; const val PRES = 0.05f; private const val MIN_POINTS = 12
    var image: Bitmap? = null; var imageJeu: String? = null; var trouvee: Boolean? = null   // en mémoire seulement
    val positions = java.util.concurrent.ConcurrentHashMap<String, Pair<Float, Float>>()

    private fun proche(a: Int, b: Int) = abs((a shr 16 and 255) - (b shr 16 and 255)) <= ECART && abs((a shr 8 and 255) - (b shr 8 and 255)) <= ECART && abs((a and 255) - (b and 255)) <= ECART
    /** L'icône touchée en ([cx], [cy]) : ses couleurs rares ailleurs sur la carte ; null si rien ne la distingue (fonction pure, testée). */
    fun apprendre(px: IntArray, w: Int, h: Int, cx: Int, cy: Int): Empreinte? { if (px.size < w * h || cx !in 0 until w || cy !in 0 until h) return null
        fun bac(c: Int) = (c shr 21 and 7 shl 6) or (c shr 13 and 7 shl 3) or (c shr 5 and 7)
        val x0 = maxOf(0, cx - RAYON); val x1 = minOf(w - 1, cx + RAYON); val y0 = maxOf(0, cy - RAYON); val y1 = minOf(h - 1, cy + RAYON); val ici = IntArray(512); val r = LongArray(512); val g = LongArray(512); val b = LongArray(512); val total = IntArray(512)
        for (i in 0 until w * h) total[bac(px[i])]++
        for (y in y0..y1) for (x in x0..x1) { val c = px[y * w + x]; val k = bac(c); ici[k]++; r[k] += (c shr 16 and 255).toLong(); g[k] += (c shr 8 and 255).toLong(); b[k] += (c and 255).toLong() }
        val aire = (x1 - x0 + 1) * (y1 - y0 + 1); val gardes = (0 until 512).filter { ici[it] >= MIN_POINTS && ici[it].toFloat() / aire > 6f * (total[it] - ici[it] + 1) / (w * h) }.sortedByDescending { ici[it] }.take(3); if (gardes.isEmpty()) return null
        val couleurs = ArrayList<Int>(); for (k in gardes) { val c = ((r[k] / ici[k]).toInt() shl 16) or ((g[k] / ici[k]).toInt() shl 8) or (b[k] / ici[k]).toInt(); if (couleurs.none { proche(it, c) }) couleurs.add(c) }
        return Empreinte(couleurs, couleurs.map { c -> var n = 0; for (y in y0..y1) for (x in x0..x1) if (proche(px[y * w + x], c)) n++; maxOf(1, n) }) }
    /** Où est l'icône ; null si elle manque, ou si un autre endroit lui ressemble presque autant (fonction pure, testée). */
    fun trouver(px: IntArray, w: Int, h: Int, e: Empreinte): Pair<Int, Int>? { if (px.size < w * h) return null; val k = e.couleurs.size; val somme = e.points.sum().toFloat()
        val cumuls = e.couleurs.map { c -> val s = IntArray((w + 1) * (h + 1)); for (y in 0 until h) { var l = 0; for (x in 0 until w) { if (proche(px[y * w + x], c)) l++; s[(y + 1) * (w + 1) + x + 1] = s[y * (w + 1) + x + 1] + l } }; s }
        val nx = (w + 1) / 2; val ny = (h + 1) / 2; val notes = FloatArray(nx * ny); var mieux = 0f
        for (j in 0 until ny) for (i in 0 until nx) { val x = i * 2; val y = j * 2; val a = maxOf(0, x - RAYON); val b = minOf(w, x + RAYON + 1); val c = maxOf(0, y - RAYON); val d = minOf(h, y + RAYON + 1); var n = 0
            for (q in 0 until k) { val s = cumuls[q]; n += minOf(e.points[q], s[d * (w + 1) + b] - s[c * (w + 1) + b] - s[d * (w + 1) + a] + s[c * (w + 1) + a]) }; val v = n / somme; notes[j * nx + i] = v; if (v > mieux) mieux = v }
        if (mieux < 0.7f) return null; var sx = 0L; var sy = 0L; var n = 0; var premier: Pair<Int, Int>? = null
        for (j in 0 until ny) for (i in 0 until nx) if (notes[j * nx + i] >= mieux - 0.001f) { val p = premier ?: (i * 2 to j * 2).also { premier = it }; if (abs(i * 2 - p.first) <= 2 * RAYON && abs(j * 2 - p.second) <= 2 * RAYON) { sx += i * 2; sy += j * 2; n++ } }
        val mx = (sx / n).toInt(); val my = (sy / n).toInt(); val loin = 3 * RAYON
        for (j in 0 until ny) for (i in 0 until nx) if ((abs(i * 2 - mx) > loin || abs(j * 2 - my) > loin) && notes[j * nx + i] > mieux * 0.8f) return null
        return mx to my }

    private val COTES = listOf("est", "sud-est", "sud", "sud-ouest", "ouest", "nord-ouest", "nord", "nord-est")
    /** La direction de ([dx], [dy]), y vers le bas (fonction pure, testée). */
    fun direction(dx: Float, dy: Float): Int = Math.floorMod(Math.round(atan2(dy, dx) / (Math.PI / 4)).toInt(), 8)
    fun cote(d: Int) = COTES[d].let { if (it[0] in "eo") "à l'$it" else "au $it" }
    fun de(n: String) = if (n.startsWith("Les ")) "des ${n.substring(4)}" else if (n.startsWith("Le ")) "du ${n.substring(3)}" else if (OuJeSuis.plat(n).firstOrNull()?.let { it in "aeiou" } == true) "d'$n" else "de $n"
    private val OU = Regex("^(?:juste |tout )?(?:au |à l')(nord-est|nord-ouest|sud-est|sud-ouest|nord|sud|est|ouest)(?=$|,)")
    /** La direction écrite dans la fiche, quand elle part du lieu lui-même. */
    fun directionDe(ou: String): Int? = OU.find(ou)?.groupValues?.get(1)?.let { COTES.indexOf(it) }
    /** Les lieux connus lus sur la carte, du plus proche au plus loin de [p] (fonction pure, testée). */
    fun vus(l: List<LigneLue>, connus: List<LieuConnu>, p: Pair<Float, Float>): List<Vu> = l.filter { it.largeur > 0 }.mapNotNull { x -> connus.firstOrNull { c -> (listOf(c.nom) + c.autres).any { n -> PhotoJeu.estNom(x.texte, n) } }?.let { Vu(it, (x.x + x.w / 2f) / x.largeur, x.y.toFloat() / x.largeur) } }
        .sortedBy { hypot(it.x - p.first, it.y - p.second) }.distinctBy { it.lieu.nom }
    /** « Tu es au sud de Mélopée », « entre Mélopée et Cagnard » (fonction pure, testée). */
    fun debut(v: List<Vu>, p: Pair<Float, Float>): String { val a = v[0]; val dx = p.first - a.x; val dy = p.second - a.y; if (hypot(dx, dy) < PRES) return "Tu es près ${de(a.lieu.nom)}."
        for (b in v.drop(1)) { val ux = b.x - a.x; val uy = b.y - a.y; val n = hypot(ux, uy); if (n < 2 * PRES) continue; val t = (dx * ux + dy * uy) / (n * n); val ecart = abs(dx * uy - dy * ux) / n
            if (t in 0.2f..0.8f && ecart < 0.2f * n) return "Tu es entre ${a.lieu.nom} et ${b.lieu.nom}, " + if (t > 0.4f) "à peu près au milieu." else "plus près ${de(a.lieu.nom)}." }
        return "Tu es ${cote(direction(dx, dy))} ${de(a.lieu.nom)}." }
    /** Est-on du bon côté du lieu pour cette chose ? (fonction pure, testée) */
    fun bonCote(a: AFaire, v: Vu, p: Pair<Float, Float>): String { val d = directionDe(a.ou) ?: return ""; val dx = p.first - v.x; val dy = p.second - v.y; if (hypot(dx, dy) < PRES) return ""; val e = Math.floorMod(d - direction(dx, dy), 8).let { minOf(it, 8 - it) }
        return if (e <= 1) ", tu es du bon côté" else if (e >= 3) ", tu es du côté opposé" else "" }

    /** Un nom inconnu : texte, place, nombre de fois vu à la même place. Un mot toujours à la même place est un menu. */
    class Inconnu(val texte: String, val x: Int, val y: Int, val menu: Boolean) { fun ecrire() = "$texte|$x|$y|${if (menu) 1 else 0}"
        companion object { fun lire(s: String): Inconnu? = s.split("|").takeIf { it.size == 4 }?.let { Inconnu(it[0], it[1].toIntOrNull() ?: return null, it[2].toIntOrNull() ?: return null, it[3] == "1") } } }
    /** Les noms à demander après cette capture, les plus récents d'abord (fonction pure, testée). */
    fun inconnus(avant: List<Inconnu>, l: List<LigneLue>, connus: List<LieuConnu>, ecartes: Set<String>, p: Pair<Float, Float>): List<Inconnu> { val neufs = l.filter { it.largeur > 0 && OuJeSuis.etiquette(listOf(it), p) != null && vus(listOf(it), connus, p).isEmpty() && OuJeSuis.plat(it.texte) !in ecartes }
            .sortedBy { hypot((it.x + it.w / 2f) / it.largeur - p.first, it.y.toFloat() / it.largeur - p.second) }.take(6).map { Inconnu(it.texte.trim().replace("|", " "), it.x * 1000 / it.largeur, it.y * 1000 / it.largeur, false) }
        val r = neufs.map { n -> val v = avant.firstOrNull { OuJeSuis.plat(it.texte) == OuJeSuis.plat(n.texte) }; Inconnu(n.texte, n.x, n.y, v != null && (v.menu || abs(v.x - n.x) <= 4 && abs(v.y - n.y) <= 4)) }
        return (r + avant.filter { v -> r.none { OuJeSuis.plat(it.texte) == OuJeSuis.plat(v.texte) } }).take(40) }
}

private fun MainActivity.loP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun MainActivity.nomsAppris(jeu: String): Map<String, String> = loP().getStringSet("nomsAppris_$jeu", null).orEmpty().map { it.split("=") }.filter { it.size == 2 }.associate { it[0] to it[1] }
private fun MainActivity.inconnusDe(jeu: String) = loP().getString("nomsInconnus_$jeu", null).orEmpty().lines().mapNotNull { Localiser.Inconnu.lire(it) }
private fun MainActivity.ecrireInconnus(jeu: String, l: List<Localiser.Inconnu>) { loP().edit().putString("nomsInconnus_$jeu", l.joinToString("\n") { it.ecrire() }).apply() }
/** Les lieux de la fiche, avec les noms que le joueur a appris à l'appli. */
internal fun MainActivity.avecNomsAppris(jeu: String, l: List<LieuConnu>): List<LieuConnu> { val a = nomsAppris(jeu); return if (a.isEmpty()) l else l.map { x -> val n = a.filterValues { it == x.nom }.keys; if (n.isEmpty()) x else LieuConnu(x.nom, x.autres + n, x.aFaire) } }
internal fun MainActivity.garderInconnus(jeu: String, l: List<LigneLue>, connus: List<LieuConnu>, p: Pair<Float, Float>) { ecrireInconnus(jeu, Localiser.inconnus(inconnusDe(jeu), l, connus, loP().getStringSet("nomsEcartes_$jeu", null).orEmpty(), p)) }

/** Hors du fil de l'interface, avant que la copie de la capture soit effacée : cherche l'icône, et garde une petite image en mémoire pour la montrer. */
internal fun MainActivity.regarderCarte(f: File, c: CapturePsn) { if (!OuJeSuis.actif || System.currentTimeMillis() - c.date > OuJeSuis.FRAICHE_MS) return; val x = Localiser
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o); if (o.outWidth < 600 || o.outHeight <= 0) return; if (c.jeu == CarteIcones.JEU) { lireIcones(f, c, o.outWidth); return }; var e = 1; while (o.outWidth / (e * 2) >= x.LARGEUR) e *= 2
    val g = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = e }) ?: return; val b = Bitmap.createScaledBitmap(g, x.LARGEUR, g.height * x.LARGEUR / g.width, true); if (b !== g) g.recycle()
    val p = Empreinte.lire(loP().getString("icone_${c.jeu}", null))?.let { m -> val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); val r = x.trouver(px, b.width, b.height, m); x.trouvee = r != null; r }
    if (p != null) x.positions[c.id] = p.first.toFloat() / b.width to p.second.toFloat() / b.width; x.image = b; x.imageJeu = c.jeu }

/** 29.3 : la carte d'Horizon, lue par ses icônes. */
private fun MainActivity.lireIcones(f: File, c: CapturePsn, large: Int) { val x = CarteIcones; var e = 1; while (large / (e * 2) >= x.LARGEUR) e *= 2; val g = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = e }) ?: return
    val b = Bitmap.createScaledBitmap(g, x.LARGEUR, g.height * x.LARGEUR / g.width, true); if (b !== g) g.recycle(); val w = b.width; val h = b.height; val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h); b.recycle()
    val monde = x.monde(assets.open("lieux/horizon_carte.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }); x.lire(x.taches(px, w, h), w, h, monde)?.let { x.lectures[c.id] = it } }

/** Les deux choses à faire une fois, montrées seulement quand elles servent. */
internal fun MainActivity.lignesLocaliser(jeu: String, connus: List<LieuConnu>): List<View> { val x = Localiser; if (!OuJeSuis.actif || jeu == CarteIcones.JEU) return emptyList(); val v = ArrayList<View>(); val appris = loP().contains("icone_$jeu")
    if (x.image != null && x.imageJeu == jeu && (!appris || x.trouvee == false)) v.add(ligne("👆", "Montre-moi ton personnage", if (appris) "Je ne l'ai pas retrouvé sur ta dernière carte" else "Une seule fois : touche-le sur ta dernière carte") { montrerIcone(jeu) })
    val noms = inconnusDe(jeu).filter { !it.menu }.take(12); if (noms.isNotEmpty() && connus.isNotEmpty()) v.add(ligne("❓", "Noms à m'apprendre : ${noms.size}", noms.take(3).joinToString(", ") { it.texte }) { dialogue().setTitle("Quel nom je t'explique ?").setItems(noms.map { it.texte }.toTypedArray()) { _, i -> apprendreNom(jeu, noms[i], connus) }.setNegativeButton("Fermer", null).show() })
    return v }
private fun MainActivity.apprendreNom(jeu: String, n: Localiser.Inconnu, connus: List<LieuConnu>) { dialogue().setTitle("« ${n.texte} », c'est quel lieu ?").setItems((listOf("Aucun de ceux-là") + connus.map { it.nom }).toTypedArray()) { _, i -> val cle = OuJeSuis.plat(n.texte); val e = loP().edit()
    if (i == 0) e.putStringSet("nomsEcartes_$jeu", loP().getStringSet("nomsEcartes_$jeu", null).orEmpty() + cle) else e.putStringSet("nomsAppris_$jeu", (nomsAppris(jeu) + (n.texte.replace("=", " ") to connus[i - 1].nom)).map { "${it.key}=${it.value}" }.toSet())
    e.apply(); ecrireInconnus(jeu, inconnusDe(jeu).filter { OuJeSuis.plat(it.texte) != cle }); noterJournal("Où je suis", "nom appris", if (i == 0) "${n.texte} : écarté" else "${n.texte} : ${connus[i - 1].nom}", false); toast(if (i == 0) "Je n'en parle plus" else "C'est retenu"); rebuildKeepScroll() }.setNegativeButton("Annuler", null).show() }
/** Deux touches : la zone, agrandie quatre fois, puis le personnage. */
private fun MainActivity.montrerIcone(jeu: String) { val b = Localiser.image ?: return; val vue = ImageView(this).apply { adjustViewBounds = true; setImageBitmap(b) }; var coin: Pair<Int, Int>? = null; val zw = b.width / 4; val zh = b.height / 4
    val d = dialogue().setTitle("👆 Touche ton personnage\nD'abord à peu près, puis juste dessus").setView(vue).setNegativeButton("Annuler", null).show()
    vue.setOnTouchListener { v, m -> if (m.action == MotionEvent.ACTION_UP && v.width > 0 && v.height > 0) { val fx = (m.x / v.width).coerceIn(0f, 0.999f); val fy = (m.y / v.height).coerceIn(0f, 0.999f); val z = coin
        if (z == null) { val c = ((fx * b.width).toInt() - zw / 2).coerceIn(0, b.width - zw) to ((fy * b.height).toInt() - zh / 2).coerceIn(0, b.height - zh); coin = c; vue.setImageBitmap(Bitmap.createBitmap(b, c.first, c.second, zw, zh)) }
        else { val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); val cx = z.first + (fx * zw).toInt(); val cy = z.second + (fy * zh).toInt(); val e = Localiser.apprendre(px, b.width, b.height, cx, cy); val t = e?.let { Localiser.trouver(px, b.width, b.height, it) }; d.dismiss()
            if (e != null && t != null && hypot((t.first - cx).toFloat(), (t.second - cy).toFloat()) < 2.5f * Localiser.RAYON) { loP().edit().putString("icone_$jeu", e.texte()).apply(); Localiser.trouvee = true; noterJournal("Où je suis", "icône", "$jeu : apprise", false); toast("C'est retenu, je le chercherai") } else { noterJournal("Où je suis", "icône", "$jeu : pas assez différente du reste", false); toast("Trop ressemblant au reste de la carte : je garde le centre") }
            rebuildKeepScroll() } }; true } }
