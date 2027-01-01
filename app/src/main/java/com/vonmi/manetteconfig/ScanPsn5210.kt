package com.vonmi.manetteconfig

import android.content.Context
import android.net.ConnectivityManager
import android.view.View
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

/*
 * 5.21 : le scan automatique. La PS5 envoie déjà les captures sur le compte (onglet Captures de l'appli PlayStation, 14 jours) : l'appli les y lit avec le même accès que les trophées, reconnaît les quêtes sur le téléphone et coche.
 * Il suffit donc de faire une capture du journal en jeu. Adresse et champs relevés dans les projets libres psn-captures-backup et psnap ; méthode non officielle, lecture seule. Les images sont sur le stockage loué par Sony (cloudfront.net) :
 * l'appli n'ouvre que des adresses sûres données par Sony, seulement pour ses jeux d'aventure, et efface l'image après lecture.
 */
internal class CapturePsn(val id: String, val jeu: String, val video: Boolean, val url: String, val date: Long)

internal object ScanPsn {
    fun urlCaptures(suite: String?) = "https://m.np.playstation.com/api/gameMediaService/v2/c2s/category/cloudMediaGallery/ugcType/all?includeTokenizedUrls=true&limit=50" + if (suite == null) "" else "&nextCursorMark=" + java.net.URLEncoder.encode(suite, "UTF-8")
    /** Seulement en https, chez Sony ou sur son stockage (fonction pure, testée). */
    fun adresseSure(u: String): Boolean = try { val x = java.net.URI(u); x.scheme == "https" && x.userInfo == null && x.host != null && listOf(".cloudfront.net", ".playstation.com", ".playstation.net").any { x.host.lowercase().endsWith(it) } } catch (_: Exception) { false }
    /** Captures lisibles des jeux d'aventure, et la page suivante (testée). */
    fun captures(json: String): Pair<List<CapturePsn>, String?>? { val o = try { JSONObject(json) } catch (_: Exception) { return null }; val a = o.optJSONArray("ugcDocument") ?: return null
        val l = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { x -> val v = x.optInt("ugcType") == 2; val u = x.optString(if (v) "downloadUrl" else "screenshotUrl"); val j = CorrespondanceJeu.jeuPour(x.optString("sceTitleName")); val id = x.optString("id")
            if (id.isEmpty() || j == null || j !in OuJeSuis.JEUX || !adresseSure(u) || v && x.optString("transcodeStatus", "complete") !in listOf("complete", "", "null")) null else CapturePsn(id, j, v, u, try { Instant.parse(x.optString("uploadDate")).toEpochMilli() } catch (_: Exception) { 0L }) }
        val s = if (o.isNull("nextCursorMark")) "" else o.optString("nextCursorMark"); return l to s.takeIf { it.isNotEmpty() && it != "-1" } }
    /** Laissez-passer de Sony pour télécharger, tirés des en-têtes de la liste (fonction pure, testée). */
    fun laissezPasser(entetes: List<String>): Map<String, String> = entetes.mapNotNull { h -> val n = h.substringBefore("=").trim(); if (n.startsWith("CloudFront", true) && "=" in h) n to h.substringAfter("=").substringBefore(";").trim() else null }.toMap()
    /** La position lue ne fait qu'avancer (fonction pure, testée). [passes] : jalons déjà passés. */
    fun avance(chapitre: Int?, passes: Int): Int? = chapitre?.let { it - 1 }?.takeIf { it > passes }

    const val IMAGE_MAX = 40_000_000L; const val VIDEO_MAX = 300_000_000L
    @Volatile var enCours = false; var message = ""; @Volatile var vuA = 0L
}
private fun MainActivity.scP() = getSharedPreferences("trophees", Context.MODE_PRIVATE)
internal fun MainActivity.scanActif() = scP().getBoolean("scanAuto", true)

private fun MainActivity.wifi(): Boolean = try { !(getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).isActiveNetworkMetered } catch (_: Throwable) { false }
private fun telecharger(u: String, passe: Map<String, String>, f: File, max: Long): Boolean {
    if (!ScanPsn.adresseSure(u)) return false; val c = URL(u).openConnection() as HttpURLConnection
    try { c.instanceFollowRedirects = false; c.connectTimeout = 10000; c.readTimeout = 30000; if (passe.isNotEmpty()) c.setRequestProperty("Cookie", passe.entries.joinToString("; ") { "${it.key}=${it.value}" }); if (c.responseCode != 200) return false
        var t = 0L; c.inputStream.use { e -> f.outputStream().use { s -> val b = ByteArray(65536); while (true) { val k = e.read(b); if (k < 0) break; t += k; if (t > max) return false; s.write(b, 0, k) } } }; return t > 0 } finally { c.disconnect() } }

/** Lit les nouvelles captures du compte. [main] : demandé par le joueur (toutes les pages, et un message même sans rien de neuf). */
internal fun MainActivity.scannerCaptures(demande: Boolean) {
    val x = ScanPsn; val j = jetonsGardes(); if (j == null) { if (demande) toast("Relie d'abord le compte PlayStation"); return }; if (x.enCours || !demande && (!scanActif() || SondeJeu.expire)) return
    x.enCours = true; x.vuA = System.currentTimeMillis(); if (demande) { x.message = "Je regarde tes captures…"; redessinerScan() }
    val listes = Quetes.JEUX.associateWith { Quetes.de(this, it) }; val vues = scP().getStringSet("capVues", null).orEmpty(); val avecVideos = wifi()
    Thread {
        val passe = HashMap<String, String>(); val nouvelles = ArrayList<CapturePsn>(); val lues = ArrayList<Pair<String, LecturePhoto>>(); val sos = ArrayList<Triple<String, LecturePhoto, Long>>(); val brutes = ArrayList<Triple<CapturePsn, List<LigneLue>, LecturePhoto>>(); val finies = LinkedHashSet<String>(); var erreur: String? = null; var videosSautees = 0; val f = File(cacheDir, "photo_jeu_capture")
        try {
            var suite: String? = null; var page = 0
            do { val l = lireCompte(j) { acces -> val c = URL(x.urlCaptures(suite)).openConnection() as HttpURLConnection; try { c.connectTimeout = 10000; c.readTimeout = 15000; c.setRequestProperty("Authorization", "Bearer $acces"); c.setRequestProperty("Accept", "application/json"); val code = c.responseCode; val t = (if (code >= 400) c.errorStream else c.inputStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                    passe.putAll(x.laissezPasser(c.headerFields.filterKeys { it != null && it.equals("Set-Cookie", true) }.values.flatten())); PsnPresence.ReponseHttp(code, t, null) } finally { c.disconnect() } }
                val r = l.reponse ?: throw IllegalStateException(l.erreur ?: "lecture impossible"); if (r.code !in 200..299) throw IllegalStateException("Sony a répondu ${r.code}"); val (n, s) = x.captures(r.corps) ?: throw IllegalStateException("réponse illisible"); nouvelles.addAll(n.filter { it.id !in vues }); suite = s; page++ } while (suite != null && page < if (demande) 6 else 1)
            if (nouvelles.isNotEmpty()) { val lecteur = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                try { for ((i, c) in nouvelles.distinctBy { it.id }.sortedBy { it.date }.withIndex()) {
                    if (c.video && !avecVideos) { videosSautees++; continue }   // sans Wi-Fi, une vidéo attend le prochain passage
                    if (demande) main.post { x.message = "Capture ${i + 1} sur ${nouvelles.size}…"; redessinerScan() }
                    if (telecharger(c.url, passe, f, if (c.video) ScanPsn.VIDEO_MAX else ScanPsn.IMAGE_MAX)) { val m = mapOf(c.jeu to listes[c.jeu].orEmpty()); lireFichierJeu(f, lecteur, { _, _ -> }) { lignes -> val lu = PhotoJeu.lire(lignes, m, c.jeu); lues.add(c.jeu to lu); if (!c.video) { sos.add(Triple(c.jeu, lu, c.date)); brutes.add(Triple(c, lignes, lu)) } }; if (!c.video) try { regarderCarte(f, c) } catch (_: Throwable) { }; finies.add(c.id) }
                    f.delete() } } finally { lecteur.close() } }
        } catch (_: java.io.IOException) { erreur = "Pas de connexion à Sony." } catch (e: Throwable) { erreur = "Lecture impossible : ${e.message}" } finally { f.delete(); x.enCours = false }
        main.post { if (jetonsGardes() != null) { if (finies.isNotEmpty()) scP().edit().putStringSet("capVues", (vues.toList() + finies).takeLast(600).toSet()).apply()
            val t = try { appliquerScan(lues) } catch (_: Throwable) { emptyList() }; try { repondreSos(sos) } catch (_: Throwable) { }   // 5.25
            try { repondreOuJeSuis(brutes) } catch (e: Throwable) { Erreurs.noter(e) }   // 28.6
            x.message = if (erreur != null) "❌ $erreur" else "✅ ${if (finies.isEmpty()) "Aucune nouvelle capture" else "${finies.size} capture${if (finies.size > 1) "s lues" else " lue"}"}${if (t.isEmpty()) "." else " : " + t.joinToString(" ")}" + if (videosSautees > 0) " $videosSautees vidéo${if (videosSautees > 1) "s" else ""} en attente du Wi-Fi." else ""
            if (demande || finies.isNotEmpty() || erreur != null) noterJournal("Scan", if (demande) "demandé" else "automatique", x.message.take(200), false); if (demande || t.isNotEmpty()) redessinerScan() } }
    }.start()
}
private fun MainActivity.redessinerScan() { if (currentTab in listOf(ONGLET_QUETES, ONGLET_TROPHEES, ONGLET_SOIR)) rebuildKeepScroll() }
/** Coche et situe, jeu par jeu ; rend ce qui a changé. */
private fun MainActivity.appliquerScan(lues: List<Pair<String, LecturePhoto>>): List<String> { val r = ArrayList<String>()
    for ((jeu, l) in lues.groupBy({ it.first }, { it.second })) { val u = PhotoJeu.reunir(l.filter { it.jeu != null }); if (u.jeu != jeu) continue; val g = JEUX_REGLAGE.first { it.id == jeu }; val dit = ArrayList<String>(); val avant = quetesFaites(jeu); val non = scP().getStringSet("qn_$jeu", null).orEmpty()
        val nouvelles = u.finies.filter { it.cle !in avant && it.cle !in non }; if (nouvelles.isNotEmpty()) cocherQuetes(jeu, nouvelles, true)
        val n = (quetesFaites(jeu) - avant).size; if (n > 0) dit.add("$n quête${if (n > 1) "s cochées" else " cochée"}.")
        if (u.quete != null) { noterEnCours(jeu, u.secondaires); val t = tropheesDe(jeu); ScanPsn.avance(u.quete.chapitre, (positionDe(jeu, t)?.pos ?: -1) + 1)?.let { garderPosition(jeu, t, it); dit.add("Tu es au chapitre ${u.quete.chapitre}.") } }
        if (dit.isNotEmpty()) { r.add("${g.nom} : ${dit.joinToString(" ")}"); notifierTrophee(jeu, AlerteTrophee('S', "✨ ${g.nom} : j'ai lu ta capture", dit.joinToString(" "))) } }
    return r }

/** Tout vérifier : trophées de tous les jeux, puis séries, puis captures. */
private fun MainActivity.toutScanner() { if (System.currentTimeMillis() - scP().getLong("lu", 0L) > 300_000L) lireTrophees(); for (j in Quetes.JEUX) cocherSeul(j); scannerCaptures(true) }
/** À l'ouverture de l'appli : au plus toutes les 10 minutes. */
internal fun MainActivity.scanAuDemarrage() { main.postDelayed({ try { if (System.currentTimeMillis() - ScanPsn.vuA > 600_000L) scannerCaptures(false) } catch (_: Throwable) { } }, 9000L) }

internal fun MainActivity.carteScan(): View { val x = ScanPsn; val v = arrayListOf<View>(title("🔄 Scan automatique").apply { tag = "fixe" }, body("En jeu, ouvre le journal sur tes quêtes finies et fais une capture avec le bouton Créer. La PS5 l'envoie sur ton compte, je la lis et je coche. Une vidéo courte où la liste défile marche aussi.").apply { maxLines = 7 })
    v.add(switchRow("Lire mes captures toute seule", scanActif()) { c -> scP().edit().putBoolean("scanAuto", c).apply() }); if (x.message.isNotEmpty()) v.add(texte(x.message, 15f, ACCENT, true)); v.add(button(if (x.enCours) "Scan en cours…" else "Tout scanner maintenant") { toutScanner() })
    v.add(body("Il faut l'envoi automatique des captures : réglages de la PS5, Captures et diffusions, Captures. Sony les garde 14 jours.").apply { maxLines = 5 }); return card(*v.toTypedArray()) }
