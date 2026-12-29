package com.vonmi.manetteconfig

import android.content.Context
import android.content.Intent

/*
 * 3.540 : enregistrement des sessions pour le rejeu (niveau 6, étape 1). L'appli garde le mouvement brut des deux sticks et des gâchettes
 * (seulement quand quelque chose bouge) et les événements notés (tir maintenu, coup rapide, gâchettes…), jusqu'à environ 16 Mo.
 * Le fichier .zip s'exporte depuis l'onglet du journal ; il sert à rejouer la session à travers d'autres réglages et à entraîner la reconnaissance
 * des gestes (niveau 7). 15.2 : plein, il efface son quart le plus ancien et continue. Format (rec.bin) : en-tête « MCREC1 », début (8 octets), pack ; puis des enregistrements :
 *   0, écart ms (2 octets), gauche x, y, droit x, y (−127..127), L2, R2 (0..255)   ·   1, écart ms (2 octets), longueur, texte de l'événement
 */
internal const val DEMANDE_FICHIER_REJEU = 4814   // 3.543 : 4812 était déjà celui de la sauvegarde (l'export était remplacé par la sauvegarde)
private const val REJEU_MAX = 16 * 1024 * 1024
private class Tampon : java.io.ByteArrayOutputStream() { fun depuis(i: Int): ByteArray = buf.copyOfRange(i.coerceIn(0, count), count) }
private val rejeu = Tampon()
/* 3.543 : l'enregistrement est aussi gardé dans un fichier du téléphone (toutes les 30 s), pour survivre à une fermeture ou une mise à jour. */
private var rejeuCharge = false
private var rejeuEcrit = 0
private fun MainActivity.fichierRejeu() = java.io.File(filesDir, "rejeu.bin")
private fun MainActivity.chargerRejeu() {
    if (rejeuCharge) return
    rejeuCharge = true
    try {
        val f = fichierRejeu(); if (!f.exists()) return
        val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
        val b = f.readBytes()
        synchronized(rejeu) {
            if (rejeu.size() > 0) return
            rejeu.write(b); rejeuEcrit = b.size
            rejeuDebut = p.getLong("rejeuDebut", 0L); rejeuPack = p.getString("rejeuPack", "") ?: ""; rejeuDernier = p.getLong("rejeuDernier", 0L)
        }
    } catch (_: Throwable) { }
}
/** Ajoute au fichier ce qui n'y est pas encore (appelée toutes les 30 s et avant l'export). */
/** Où couper pour ne garder que la fin : place, temps écoulé jusque-là, dernier jeu vu avant (fonction pure, testée). */
internal class Coupe(val place: Int, val ms: Long, val pack: String?)
internal fun coupeEnregistrement(b: ByteArray, n: Int, enlever: Int): Coupe { var i = 0; var x = 0L; var pack: String? = null
    while (i + 3 < n && i < enlever) { val l = if (b[i].toInt() == 0) 9 else 4 + (b[i + 3].toInt() and 0xFF); if (i + l > n) break
        x += (b[i + 1].toInt() and 0xFF) or ((b[i + 2].toInt() and 0xFF) shl 8)
        if (l != 9 || b[i].toInt() != 0) { val s = String(b, i + 4, l - 4, Charsets.UTF_8); if (s.startsWith("JEU:")) pack = s.substring(4) }; i += l }
    return Coupe(i, x, pack) }
/** 22.4 : où commence la suite, [ms] après le début (fonction pure, testée). */
internal fun coupeAuTemps(b: ByteArray, n: Int, ms: Long): Coupe { var i = 0; var x = 0L; var pack: String? = null
    while (i + 3 < n) { val l = if (b[i].toInt() == 0) 9 else 4 + (b[i + 3].toInt() and 0xFF); if (i + l > n) break
        val d = (b[i + 1].toInt() and 0xFF) or ((b[i + 2].toInt() and 0xFF) shl 8); if (x + d > ms) break
        x += d; if (b[i].toInt() != 0) { val s = String(b, i + 4, l - 4, Charsets.UTF_8); if (s.startsWith("JEU:")) pack = s.substring(4) }; i += l }
    return Coupe(i, x, pack) }
@Volatile private var rejeuCoupe = false
/** Plein : le quart le plus ancien s'efface, dans un fil à part ; l'ancien fichier reste en place tant que le nouveau n'est pas écrit. */
private fun MainActivity.couperRejeu() { if (rejeuCoupe) return; rejeuCoupe = true; val app = applicationContext
    Thread { try { val reste = synchronized(rejeu) { val b = rejeu.toByteArray(); val c = coupeEnregistrement(b, b.size, REJEU_MAX / 4); val r = b.copyOfRange(c.place, b.size)
                rejeu.reset(); rejeu.write(r); rejeuDebut += c.ms; c.pack?.let { rejeuPack = it }; rejeuEcrit = 0; r }
            val f = java.io.File(app.filesDir, "rejeu.bin"); val t = java.io.File(app.filesDir, "rejeu.tmp"); t.writeBytes(reste); if (t.renameTo(f)) { rejeuEcrit = reste.size
                app.getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putLong("rejeuDebut", rejeuDebut).putString("rejeuPack", rejeuPack).putLong("rejeuDernier", rejeuDernier).apply() } else { f.delete() }
            main.post { noterJournal("Enregistrement", "place faite", "le quart le plus ancien est effacé, l'enregistrement continue", false) }
        } catch (e: Throwable) { Erreurs.noter(e) } finally { rejeuCoupe = false } }.start() }
/** Une copie pour calculer, avec le pack du début. */
internal fun MainActivity.copieEnregistrement(): Pair<ByteArray, String> { chargerRejeu(); return synchronized(rejeu) { rejeu.toByteArray() to rejeuPack } }

internal fun MainActivity.sauverRejeu() {
    chargerRejeu()
    if (rejeuCoupe) return
    if (rejeu.size() > REJEU_MAX) { couperRejeu(); return }
    val nouveau = synchronized(rejeu) { rejeu.depuis(rejeuEcrit) }
    if (nouveau.isEmpty()) return
    try {
        java.io.FileOutputStream(fichierRejeu(), true).use { it.write(nouveau) }
        rejeuEcrit += nouveau.size
        getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putLong("rejeuDebut", rejeuDebut).putString("rejeuPack", rejeuPack).putLong("rejeuDernier", rejeuDernier).apply()
    } catch (_: Throwable) { }
}
private var rejeuDebut = 0L
private var rejeuPack = ""
private var rejeuDernier = 0L
private val dernierEchantillon = IntArray(6) { 999 }

internal fun MainActivity.enregistrementActif(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("enregistrerRejeu", true)

private fun ecart(t: Long): Int {
    var d = (if (rejeuDernier == 0L) 0L else t - rejeuDernier).coerceIn(0L, 86_400_000L); rejeuDernier = t
    // 3.569 : une pause de plus de 65 s décalait l'heure de tout le reste : elle est notée en plusieurs morceaux
    val b = "PAUSE".toByteArray()
    while (d > 60_000L) { rejeu.write(1); rejeu.write(60_000 and 0xFF); rejeu.write(60_000 shr 8); rejeu.write(b.size); rejeu.write(b); d -= 60_000L }
    return d.toInt()
}

private fun MainActivity.ouvrirSiBesoin(t: Long) {
    if (rejeu.size() == 0) { rejeuDebut = t; rejeuPack = jeuAnticipation(); rejeuDernier = t }
}

/** Échantillon (fonction appelée à chaque trame des sticks). */
internal fun MainActivity.enregistrerEchantillon(lx: Float, ly: Float, rx: Float, ry: Float, l2: Float, r2: Float) {
    if (!enregistrementActif()) return
    if (!rejeuCharge) chargerRejeu()
    val v = intArrayOf((lx * 127).toInt(), (ly * 127).toInt(), (rx * 127).toInt(), (ry * 127).toInt(), (l2 * 255).toInt().coerceIn(0, 255), (r2 * 255).toInt().coerceIn(0, 255))
    if (v.indices.all { kotlin.math.abs(v[it] - dernierEchantillon[it]) <= 1 }) return
    synchronized(rejeu) {
        if (rejeu.size() > REJEU_MAX + 1_000_000) return   // 15.2 : la place se fait toutes les 30 s
        val t = System.currentTimeMillis(); ouvrirSiBesoin(t)
        val d = ecart(t)
        rejeu.write(0); rejeu.write(d and 0xFF); rejeu.write(d shr 8)
        for (i in 0..3) rejeu.write(v[i].coerceIn(-127, 127) and 0xFF)
        rejeu.write(v[4]); rejeu.write(v[5])
        v.copyInto(dernierEchantillon)
    }
}

internal fun MainActivity.enregistrerEvenementRejeu(e: String) {
    if (!enregistrementActif()) return
    synchronized(rejeu) {
        if (rejeu.size() > REJEU_MAX + 1_000_000) return   // 15.2 : la place se fait toutes les 30 s
        val t = System.currentTimeMillis(); ouvrirSiBesoin(t)
        val d = ecart(t); val b = e.take(60).toByteArray(Charsets.UTF_8)
        rejeu.write(1); rejeu.write(d and 0xFF); rejeu.write(d shr 8); rejeu.write(b.size); rejeu.write(b)
    }
}

internal fun viderEnregistrement() = synchronized(rejeu) { rejeu.reset(); rejeuDernier = 0L; rejeuEcrit = 0; dernierEchantillon.fill(999) }
internal fun MainActivity.effacerEnregistrement() { rejeuCharge = true; viderEnregistrement(); try { fichierRejeu().delete() } catch (_: Throwable) { } }

internal fun MainActivity.texteEnregistrementActuel(): String { chargerRejeu(); return texteEnregistrement() }

internal fun texteEnregistrement(): String {
    val n = rejeu.size()
    if (n == 0) return "Enregistrement pour le rejeu : vide"
    val min = (rejeuDernier - rejeuDebut) / 60_000L
    return "Enregistrement pour le rejeu : ${n / 1024} Ko, environ $min min depuis ${java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE).format(java.util.Date(rejeuDebut))} (${rejeuPack})" +
        if (n > REJEU_MAX) " · plein : le plus ancien va s'effacer" else ""
}

internal fun MainActivity.exporterRejeu() {
    chargerRejeu()
    if (rejeu.size() == 0) { toast("Rien d'enregistré pour l'instant"); return }
    sauverRejeu()
    try {
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "application/zip"
            putExtra(Intent.EXTRA_TITLE, "rejeu-manette-" + java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.FRANCE).format(java.util.Date(rejeuDebut)) + ".zip")
        }
        startActivityForResult(i, DEMANDE_FICHIER_REJEU)
    } catch (_: Throwable) { toast("Enregistrement impossible") }
}

internal class CopieRejeu(val donnees: ByteArray, val debut: Long, val pack: String)
/** Une copie de l'enregistrement, entier ou seulement après [depuis] (heure du téléphone). */
internal fun MainActivity.copieRejeu(depuis: Long?): CopieRejeu { chargerRejeu(); return synchronized(rejeu) { val b = rejeu.toByteArray()
    if (depuis == null || depuis <= rejeuDebut) CopieRejeu(b, rejeuDebut, rejeuPack) else { val c = coupeAuTemps(b, b.size, depuis - rejeuDebut); CopieRejeu(b.copyOfRange(c.place, b.size), rejeuDebut + c.ms, c.pack ?: rejeuPack) } } }
/** Le fichier à envoyer : l'enregistrement et le journal ensemble (7.8). */
internal fun ecrireZipRejeu(out: java.io.OutputStream, c: CopieRejeu, journal: String) { java.util.zip.ZipOutputStream(out).use { z ->
    z.putNextEntry(java.util.zip.ZipEntry("rec.bin")); z.write("MCREC1".toByteArray()); z.write(java.nio.ByteBuffer.allocate(8).putLong(c.debut).array())
    val p = c.pack.toByteArray(Charsets.UTF_8); z.write(p.size); z.write(p); z.write(c.donnees); z.closeEntry()
    z.putNextEntry(java.util.zip.ZipEntry("journal.txt")); z.write(journal.toByteArray(Charsets.UTF_8)); z.closeEntry() } }
internal fun MainActivity.rejeuEnregistreDans(uri: android.net.Uri) { val c = copieRejeu(null); val j = texteExportJournal()
    Thread { val ok = try { (contentResolver.openOutputStream(uri) ?: throw IllegalStateException()).use { ecrireZipRejeu(it, c, j) }; true } catch (_: Throwable) { false }
        main.post { toast(if (ok) "Enregistrement et journal gardés" else "Export impossible") } }.start() }

/** 4.3 : la partie enregistrée, si elle est de ce jeu : amplitude du stick gauche et du stick droit. */
internal fun MainActivity.partieEnregistree(jeu: String): Partie? {
    chargerRejeu(); if (rejeuPack.substringBefore(".") != jeu) return null
    return synchronized(rejeu) { rejeu.toByteArray() }.let { lirePartie(it) }
}
/** Lecture du format décrit en tête de fichier (fonction pure, testée). */
/** Partie enregistrée : temps, stick gauche, stick droit. */
internal class Partie(val t: LongArray, val g: FloatArray, val d: FloatArray)
internal fun lirePartie(b: ByteArray): Partie {
    val t = ArrayList<Long>(); val g = ArrayList<Float>(); val d = ArrayList<Float>(); var i = 0; var x = 0L
    while (i + 3 < b.size) { x += (b[i + 1].toInt() and 0xFF) or ((b[i + 2].toInt() and 0xFF) shl 8)
        if (b[i].toInt() == 0) { if (i + 9 > b.size) break; t.add(x); g.add(kotlin.math.hypot(b[i + 3] / 127f, b[i + 4] / 127f)); d.add(kotlin.math.hypot(b[i + 5] / 127f, b[i + 6] / 127f)); i += 9 } else i += 4 + (b[i + 3].toInt() and 0xFF) }
    return Partie(t.toLongArray(), g.toFloatArray(), d.toFloatArray())
}
internal fun tailleEnregistrement(): Int = rejeu.size()   // 4.9
