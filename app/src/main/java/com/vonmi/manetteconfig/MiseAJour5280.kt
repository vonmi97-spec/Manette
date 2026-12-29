package com.vonmi.manetteconfig

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.View
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/*
 * 5.28 : la mise à jour depuis l'appli. Elle lit la liste publique des versions sur GitHub, sans compte, et sous un nom neutre : ni modèle du téléphone, ni identifiant. Le fichier est vérifié (empreinte SHA-256 donnée par GitHub, même appli, version plus récente),
 * puis c'est Android qui installe, après l'accord du joueur, et qui refuse tout fichier signé avec une autre clé.
 */
internal class VersionDispo(val numero: Int, val nom: String, val quoi: String, val url: String, val taille: Long, val empreinte: String)

internal object MiseAJour {
    /** 23.1 : GitHub range les versions d'un même jour par nom : apk-1000 passait derrière apk-999, au rang 14. Dix lignes ne suffisaient plus. */
    const val LISTE = "https://api.github.com/repos/vonmi97-spec/Manette/releases?per_page=80"
    private const val DEPOT = "https://github.com/vonmi97-spec/Manette/releases/download/"
    /** La plus récente au-dessus de [actuel] ; null : rien de neuf ou liste illisible (fonction pure, testée). Sans empreinte, on n'y touche pas. */
    fun plusRecente(json: String, actuel: Int): VersionDispo? { val a = try { JSONArray(json) } catch (_: Exception) { return null }
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { !it.optBoolean("draft") && !it.optBoolean("prerelease") }.mapNotNull { r -> val n = Regex("^apk-(\\d{1,8})$").find(r.optString("tag_name"))?.groupValues?.get(1)?.toInt() ?: return@mapNotNull null
            val f = r.optJSONArray("assets") ?: return@mapNotNull null; val x = (0 until f.length()).mapNotNull { f.optJSONObject(it) }.firstOrNull { it.optString("name") == "ManetteConfig.apk" } ?: return@mapNotNull null
            val u = x.optString("browser_download_url"); val e = x.optString("digest").removePrefix("sha256:").lowercase(); if (!u.startsWith(DEPOT) || !e.matches(Regex("[0-9a-f]{64}"))) return@mapNotNull null
            val nom = Regex("Manette Config (\\d+(?:\\.\\d+)+)$").find(r.optString("name"))?.groupValues?.get(1).orEmpty(); val quoi = if (r.isNull("body")) "" else r.optString("body").lineSequence().first().substringAfter(" : ", "").trim()
            VersionDispo(n, nom, quoi, u, x.optLong("size"), e) }.maxByOrNull { it.numero }?.takeIf { actuel > 0 && it.numero > actuel } }
    /** GitHub et son stockage, en https (fonction pure, testée). */
    fun adresseSure(u: String): Boolean = try { val x = java.net.URI(u); val h = x.host?.lowercase().orEmpty(); x.scheme == "https" && x.userInfo == null && (h == "github.com" || h == "api.github.com" || h.endsWith(".githubusercontent.com")) } catch (_: Exception) { false }
    fun nom(v: VersionDispo) = if (v.nom.isEmpty()) "Une nouvelle version" else "La version ${v.nom}"
    var dispo: VersionDispo? = null; @Volatile var enCours = false; var message = ""; var avance = -1
    const val TAILLE_MAX = 200_000_000L; const val PAUSE_MS = 6 * 3600_000L
}
/** Donne le fichier à l'installateur d'Android, et rien d'autre : un seul fichier, en lecture, le temps de l'installation. */
class FichierMaj : ContentProvider() {
    private fun f() = File(File(context!!.cacheDir, "maj"), "ManetteConfig.apk")
    override fun onCreate() = true
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor { val p = partie(uri); if (mode != "r" || p == null && uri.path != "/ManetteConfig.apk") throw java.io.FileNotFoundException(); return ParcelFileDescriptor.open(p ?: f(), ParcelFileDescriptor.MODE_READ_ONLY) }
    /** 22.4 : la partie à envoyer ; tout autre nom est refusé. */
    private fun partie(uri: Uri): File? = uri.path?.removePrefix("/partie/")?.takeIf { uri.path!!.startsWith("/partie/") && EnvoiPartie.NOM.matches(it) }?.let { File(File(context!!.cacheDir, "envoi"), it) }
    override fun getType(uri: Uri) = if (partie(uri) != null) "application/zip" else "application/vnd.android.package-archive"
    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor { val c = p ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE); return MatrixCursor(c).apply { addRow(c.map { when (it) { OpenableColumns.DISPLAY_NAME -> partie(uri)?.name ?: "ManetteConfig.apk"; OpenableColumns.SIZE -> (partie(uri) ?: f()).length(); else -> null } }) } }
    override fun insert(uri: Uri, v: ContentValues?): Uri? = null
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
}
private fun MainActivity.maP() = getSharedPreferences("maj", Context.MODE_PRIVATE)
private fun MainActivity.numeroApk() = resources.getInteger(R.integer.numero_apk)
internal fun MainActivity.versionInstallee(): String = try { packageManager.getPackageInfo(packageName, 0).versionName.orEmpty() } catch (_: Throwable) { "" }
private fun MainActivity.redessinerMaj() { if (currentTab in listOf(0, 6)) rebuildKeepScroll() }
/** Ouvre une adresse de GitHub ; les renvois sont suivis à la main, seulement vers GitHub. */
private fun ouvrirGithub(u: String): HttpURLConnection { var a = u; repeat(4) { if (!MiseAJour.adresseSure(a)) throw java.io.IOException("adresse refusée"); val c = URL(a).openConnection() as HttpURLConnection; c.instanceFollowRedirects = false; c.connectTimeout = 10000; c.readTimeout = 30000; c.setRequestProperty("User-Agent", "ManetteConfig")
    if (c.responseCode in 300..399) { a = c.getHeaderField("Location").orEmpty(); c.disconnect() } else return c }; throw java.io.IOException("trop de renvois") }

internal fun MainActivity.majAuDemarrage() { val f = File(cacheDir, "maj"); if (System.currentTimeMillis() - f.lastModified() > 3600_000L) f.deleteRecursively(); if (maP().getBoolean("auto", true) && System.currentTimeMillis() - maP().getLong("vu", 0L) > MiseAJour.PAUSE_MS) main.postDelayed({ try { chercherMaj(false) } catch (_: Throwable) { } }, 4000L) }
internal fun MainActivity.chercherMaj(demande: Boolean) { val x = MiseAJour; if (x.enCours) return; x.enCours = true; if (demande) { x.message = "Je regarde…"; redessinerMaj() }; val moi = numeroApk()
    Thread { var v: VersionDispo? = null; val m = try { val c = ouvrirGithub(x.LISTE); try { if (c.responseCode != 200) "GitHub a répondu ${c.responseCode}. Réessaie plus tard." else { v = x.plusRecente(c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }, moi); if (v == null) "✅ Tu as la dernière version." else "" } } finally { c.disconnect() } } catch (_: Throwable) { "Pas de connexion à GitHub." }
        main.post { x.enCours = false; val neuf = v?.numero != x.dispo?.numero; if (v != null || m.startsWith("✅")) { x.dispo = v; maP().edit().putLong("vu", System.currentTimeMillis()).apply() }; x.message = if (demande) m else ""; if (demande || neuf) redessinerMaj() } }.start() }
private fun MainActivity.installerMaj(v: VersionDispo) { val x = MiseAJour; if (x.enCours) return
    if (!packageManager.canRequestPackageInstalls()) { dialogue().setTitle("Une autorisation, une seule fois").setMessage("Android demande ton accord pour que Manette Config installe ses propres mises à jour. Active l'interrupteur, reviens ici et touche encore « Installer ».").setPositiveButton("Ouvrir le réglage") { _, _ -> try { startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))) } catch (_: Throwable) { toast("Réglages du téléphone, Applications, Manette Config") } }.setNegativeButton("Plus tard", null).show(); return }
    x.enCours = true; x.message = "Téléchargement…"; redessinerMaj(); val f = File(File(cacheDir, "maj").apply { mkdirs() }, "ManetteConfig.apk")
    Thread { val erreur = try { val c = ouvrirGithub(v.url); val h = MessageDigest.getInstance("SHA-256"); try { if (c.responseCode != 200) throw java.io.IOException("réponse ${c.responseCode}"); var t = 0L; var vu = -1; c.inputStream.use { e -> f.outputStream().use { s -> val b = ByteArray(65536); while (true) { val k = e.read(b); if (k < 0) break; t += k; if (t > x.TAILLE_MAX) throw java.io.IOException("fichier trop gros"); h.update(b, 0, k); s.write(b, 0, k)
                val pc = if (v.taille > 0) (t * 10 / v.taille).toInt() * 10 else -1; if (pc != vu) { vu = pc; main.post { if (pc >= 0) x.message = "Téléchargement : $pc %"; redessinerMaj() } } } } } } finally { c.disconnect() }
            val pi = packageManager.getPackageArchiveInfo(f.path, 0); if (h.digest().joinToString("") { "%02x".format(it) } != v.empreinte) "Fichier abîmé : je ne l'installe pas. Réessaie." else if (pi == null || pi.packageName != packageName) "Ce fichier n'est pas Manette Config : je ne l'installe pas." else null } catch (_: Throwable) { "Téléchargement coupé. Réessaie." }
        main.post { x.enCours = false; if (erreur != null) { f.delete(); x.message = "❌ $erreur" } else { x.message = "Android va te demander de confirmer."; noterJournal("Mise à jour", "téléchargée", "${v.nom} (${v.numero})", false)
            try { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://$packageName.maj/ManetteConfig.apk"), "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } catch (_: Throwable) { x.message = "❌ L'installateur d'Android ne s'ouvre pas." } }; redessinerMaj() } }.start() }

/** En haut de l'écran Jouer, seulement s'il y a du neuf. */
internal fun MainActivity.banniereMaj(): View? { val v = MiseAJour.dispo ?: return null; val w = arrayListOf<View>(title("🔄 ${MiseAJour.nom(v)} est là").apply { tag = "fixe" }); if (v.quoi.isNotEmpty()) w.add(body(v.quoi.replaceFirstChar { it.uppercase() } + ".").apply { maxLines = 4 }); if (MiseAJour.message.isNotEmpty()) w.add(texte(MiseAJour.message, 15f, ACCENT)); w.add(button(if (MiseAJour.enCours) "Patiente…" else "Installer") { installerMaj(v) }); return card(*w.toTypedArray()) }
/** Dans Avancé. */
internal fun MainActivity.carteMaj(): View = banniereMaj() ?: card(title("🔄 Mise à jour").apply { tag = "fixe" }, body("Tu as la version ${versionInstallee()}."), *(if (MiseAJour.message.isEmpty()) emptyArray() else arrayOf<View>(texte(MiseAJour.message, 15f, ACCENT))), button(if (MiseAJour.enCours) "Je regarde…" else "Chercher une nouvelle version") { chercherMaj(true) }, switchRow("Chercher toute seule", maP().getBoolean("auto", true)) { c -> maP().edit().putBoolean("auto", c).apply() })
