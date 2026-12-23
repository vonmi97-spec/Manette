package com.vonmi.manetteconfig

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.view.View
import android.widget.EditText
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Essai : lire le jeu en cours sur le compte PlayStation (la même « présence » que montre l'appli PlayStation). Méthode non officielle de Sony,
// décrite par la bibliothèque libre psn-api. Lecture seule : rien n'est écrit dans la manette.

/** Jetons d'accès au compte : l'accès dure environ une heure, le jeton de renouvellement environ deux mois (heures en millisecondes, 0 = inconnue). */
class JetonsPsn(val acces: String, val accesFinMs: Long, val renouvellement: String?, val renouvellementFinMs: Long)

/** Ce que Sony indique du compte : statut, console, et le jeu en cours s'il y en a un. */
class PresencePsn(val statut: String?, val plateforme: String?, val jeu: String?, val idTitre: String?)

/**
 * Lecture de la présence du compte PlayStation : le jeton NPSSO (copié une fois depuis le site de Sony) est échangé contre un code, puis contre un accès
 * renouvelable ; avec cet accès, la présence du compte donne le jeu lancé. Les fonctions pures servent aux tests ; les fonctions réseau sont bloquantes.
 */
object PsnPresence {
    const val CLIENT_ID = "09515159-7237-4370-9b40-3806e67c0891"
    const val REDIRECTION = "com.scee.psxandroid.scecompcall://redirect"
    const val PORTEE = "psn:mobile.v2.core psn:clientapp"

    /** Identifiants publics de l'appli PlayStation (client_id:secret), repris tels quels de la bibliothèque psn-api. */
    const val BASIC = "Basic MDk1MTUxNTktNzIzNy00MzcwLTliNDAtMzgwNmU2N2MwODkxOnVjUGprYTV0bnRCMktxc1A="
    const val URL_AUTORISATION = "https://ca.account.sony.com/api/authz/v3/oauth/authorize"
    const val URL_JETON = "https://ca.account.sony.com/api/authz/v3/oauth/token"
    const val URL_PRESENCE = "https://m.np.playstation.com/api/userProfile/v1/internal/users/me/basicPresences?type=primary"

    /** Guillemets qui peuvent entourer le jeton quand on le copie (droits, apostrophe, typographiques). */
    private const val GUILLEMETS = "\"'“”"

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    // ---------- Fonctions pures ----------

    /** Jeton NPSSO d'après ce que la personne a collé : le jeton seul, ou la réponse complète {"npsso":"…"} ; null si ça n'y ressemble pas. */
    fun npsso(saisie: String): String? {
        val brut = Regex("\"npsso\"\\s*:\\s*\"([^\"]+)\"").find(saisie)?.groupValues?.get(1) ?: saisie
        val net = brut.trim().trim { it in GUILLEMETS }.trim()
        return net.takeIf { Regex("[A-Za-z0-9]{32,128}").matches(it) }
    }

    /** Adresse de la demande de code (le jeton NPSSO part dans un en-tête Cookie, jamais dans l'adresse). */
    fun urlAutorisation(): String =
        URL_AUTORISATION + "?access_type=offline&client_id=" + CLIENT_ID + "&redirect_uri=" + enc(REDIRECTION) + "&response_type=code&scope=" + enc(PORTEE)

    fun corpsCode(code: String): String = "code=" + enc(code) + "&redirect_uri=" + enc(REDIRECTION) + "&grant_type=authorization_code&token_format=jwt"

    fun corpsRenouvellement(renouvellement: String): String =
        "refresh_token=" + enc(renouvellement) + "&grant_type=refresh_token&token_format=jwt&scope=" + enc(PORTEE)

    /** Dernière étape de la liaison, affichée sur l'écran (5.4.1). */
    @Volatile var etatLien = ""
    /** Pourquoi ce texte n'est pas un jeton, sans jamais le recopier (testée). */
    fun pourquoiPas(s: String): String { val t = s.trim(); return "❌ " + when {
        t.isEmpty() -> "Rien n'est copié. Copie d'abord le texte de la page de Sony."
        "error" in t || "invalid" in t.lowercase() -> "La page de Sony dit que tu n'es pas connecté. Connecte-toi sur playstation.com dans ce même navigateur, puis rouvre la page."
        "http" in t || "ssocookie" in t -> "Tu as copié l'adresse de la page. Il faut copier le texte affiché dans la page."
        "npsso" in t -> "Il manque une partie du texte. Copie-le en entier, jusqu'à la dernière accolade."
        else -> "Ce texte de ${t.length} caractères n'est pas le jeton : il fait 64 lettres et chiffres, sans espace." } }

    /** Code d'accès dans l'adresse de redirection (« …redirect/?code=v3.XXXX&cid=… »), null s'il n'y est pas. */
    fun codeRedirection(location: String?): String? {
        val q = (location ?: return null).substringAfter('?', "")
        val code = q.split("&").firstOrNull { it.startsWith("code=") }?.substringAfter("code=") ?: return null
        return URLDecoder.decode(code, "UTF-8").takeIf { it.isNotEmpty() }
    }

    private fun chaine(o: JSONObject, cle: String): String? = if (!o.has(cle) || o.isNull(cle)) null else o.optString(cle).ifEmpty { null }

    /** Jetons d'après la réponse de Sony ; null si elle ne contient pas d'accès (jeton refusé, réponse d'erreur). */
    fun jetons(json: String, maintenantMs: Long): JetonsPsn? {
        val o = try { JSONObject(json) } catch (e: Exception) { return null }
        val acces = chaine(o, "access_token") ?: return null
        val dureeAcces = o.optLong("expires_in", 0L)
        val dureeRenouv = o.optLong("refresh_token_expires_in", 0L)
        return JetonsPsn(
            acces, if (dureeAcces > 0) maintenantMs + dureeAcces * 1000 else 0L,
            chaine(o, "refresh_token"), if (dureeRenouv > 0) maintenantMs + dureeRenouv * 1000 else 0L
        )
    }

    /** Jetons après un renouvellement : si Sony ne redonne pas de jeton de renouvellement, on garde l'ancien. */
    fun fusionner(ancien: JetonsPsn, nouveau: JetonsPsn): JetonsPsn =
        if (nouveau.renouvellement != null) nouveau
        else JetonsPsn(nouveau.acces, nouveau.accesFinMs, ancien.renouvellement, ancien.renouvellementFinMs)

    /** Présence d'après la réponse de Sony ; null si elle n'en contient pas (erreur, réponse illisible). */
    fun presence(json: String): PresencePsn? {
        val racine = try { JSONObject(json) } catch (e: Exception) { return null }
        val bp = racine.optJSONObject("basicPresence") ?: return null
        val plate = bp.optJSONObject("primaryPlatformInfo")
        val jeux = bp.optJSONArray("gameTitleInfoList")
        val jeu = if (jeux != null && jeux.length() > 0) jeux.optJSONObject(0) else null
        return PresencePsn(
            plate?.let { chaine(it, "onlineStatus") }, plate?.let { chaine(it, "platform") },
            jeu?.let { chaine(it, "titleName") }, jeu?.let { chaine(it, "npTitleId") }
        )
    }

    /** Résumé lisible de la présence. */
    fun resume(p: PresencePsn): String {
        val statut = p.statut?.let { when (it) { "online" -> "en ligne"; "offline" -> "hors ligne"; else -> it } } ?: "inconnu"
        val jeu = p.jeu?.let { it + (p.idTitre?.let { id -> " ($id)" } ?: "") } ?: "aucun jeu indiqué"
        return "Statut : $statut (${p.plateforme ?: "?"})\nJeu : $jeu"
    }

    /** Ligne d'état du compte relié, pour la carte. */
    fun statut(j: JetonsPsn?, maintenantMs: Long): String = when {
        j == null -> "Compte non relié."
        j.renouvellementFinMs in 1..maintenantMs -> "Accès expiré : relie de nouveau le compte."
        j.renouvellementFinMs > 0 -> "Compte relié ✔ (renouvelé tout seul jusqu'au ${SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(Date(j.renouvellementFinMs))})"
        else -> "Compte relié ✔"
    }

    // ---------- Réseau (bloquant : hors du fil de l'interface) ----------

    class ReponseHttp(val code: Int, val corps: String, val location: String?)

    class Echange(val jetons: JetonsPsn?, val erreur: String?)

    private fun requete(url: String, methode: String, entetes: Map<String, String>, corps: String? = null): ReponseHttp {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = methode
            // La redirection contient le code : on la lit au lieu de la suivre
            c.instanceFollowRedirects = false
            c.connectTimeout = 10000
            c.readTimeout = 10000
            for ((k, v) in entetes) c.setRequestProperty(k, v)
            if (corps != null) { c.doOutput = true; c.outputStream.use { it.write(corps.toByteArray(Charsets.UTF_8)) } }
            val code = c.responseCode
            val flux = try { if (code >= 400) c.errorStream else c.inputStream } catch (e: IOException) { null }
            val texte = flux?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return ReponseHttp(code, texte, c.getHeaderField("Location"))
        } finally {
            c.disconnect()
        }
    }

    private fun entetesJeton(): Map<String, String> = mapOf("Content-Type" to "application/x-www-form-urlencoded", "Authorization" to BASIC)

    private fun echange(rep: ReponseHttp, maintenantMs: Long): Echange {
        val j = jetons(rep.corps, maintenantMs)
        return if (j != null) Echange(j, null) else Echange(null, "Sony n'a pas donné d'accès (HTTP ${rep.code}).")
    }

    /** Jeton NPSSO → code → jetons. */
    fun echangerNpsso(npsso: String, maintenantMs: Long): Echange {
        val a = requete(urlAutorisation(), "GET", mapOf("Cookie" to "npsso=$npsso"))
        val code = codeRedirection(a.location)
            ?: return Echange(null, "Sony a refusé le jeton NPSSO (HTTP ${a.code}). Il est peut-être expiré : recopie-le depuis ca.account.sony.com/api/v1/ssocookie.")
        return echange(requete(URL_JETON, "POST", entetesJeton(), corpsCode(code)), maintenantMs)
    }

    fun renouveler(renouvellement: String, maintenantMs: Long): Echange =
        echange(requete(URL_JETON, "POST", entetesJeton(), corpsRenouvellement(renouvellement)), maintenantMs)

    fun lirePresence(acces: String): ReponseHttp =
        lire(URL_PRESENCE, acces, "fr-FR")

    /** Lecture seule d'une adresse du compte (5.4 : trophées, dans la langue demandée). */
    fun lire(url: String, acces: String, langue: String): ReponseHttp =
        requete(url, "GET", mapOf("Authorization" to "Bearer $acces", "Accept" to "application/json", "Accept-Language" to langue))
}

// ---------- Carte de l'onglet Préréglages ----------

/** Les jetons restent dans leur propre fichier, exclu des sauvegardes Google (res/xml/regles_*.xml). */
private fun MainActivity.prefsPsn() = getSharedPreferences("psn", Context.MODE_PRIVATE)

internal fun MainActivity.jetonsGardes(): JetonsPsn? {
    val p = prefsPsn()
    val acces = p.getString("acces", null) ?: return null
    return JetonsPsn(acces, p.getLong("accesFin", 0L), p.getString("renouv", null), p.getLong("renouvFin", 0L))
}

private fun MainActivity.garderJetons(j: JetonsPsn) {
    prefsPsn().edit().putString("acces", j.acces).putLong("accesFin", j.accesFinMs).putString("renouv", j.renouvellement).putLong("renouvFin", j.renouvellementFinMs).apply()
}

internal fun MainActivity.comptePsnCard(): View = card(
    title("🎮 Compte PlayStation"),
    body("L'appli lit le jeu lancé sur ta PS5 dans l'activité de ton compte PlayStation et applique son préréglage. Méthode non officielle, qui peut cesser de marcher. Lecture seule, rien n'est écrit dans la manette."),
    body("Pour relier : connecte-toi sur playstation.com dans le navigateur du téléphone, ouvre ca.account.sony.com/api/v1/ssocookie et copie la valeur de « npsso ». Ce jeton ouvre ton compte : ne le partage jamais. L'appli ne le garde pas."),
    body(PsnPresence.statut(jetonsGardes(), System.currentTimeMillis()) + if (PsnPresence.etatLien.isEmpty()) "" else "\n" + PsnPresence.etatLien),
    switchRow("Appliquer tout seul le jeu détecté", detectionJeuAutoVoulue()) { c ->
        getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putBoolean("detectJeuAuto", c).apply()
        majMaintien(true)
    },
    body("Une lecture toutes les 30 secondes, manette connectée. Si le jeu n'est pas l'un des tiens (ou à l'accueil de la PS5), rien ne change. " + SondeJeu.etat()),
    body(Batterie.statut(batterieExclue()) + " " + Batterie.AIDE_XIAOMI),
    button("Exclure l'appli de l'optimisation de batterie") { demanderExclusionBatterie() },
    button("Relier le compte") { demanderNpsso() },
    button("Lire le jeu en cours") { lireJeuPsn() },
    button("Oublier le compte") { demanderOublier() }
)

private fun MainActivity.demanderNpsso() {
    val champ = EditText(this).apply {
        hint = "Jeton NPSSO"
        // Champ masqué : le jeton ne s'affiche pas à l'écran
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        setSingleLine(true)
    }
    dialogue().setTitle("Relier le compte PlayStation")
        .setMessage("Colle la valeur de « npsso » (ou la réponse complète de la page de Sony).")
        .setView(champ)
        .setPositiveButton("Relier") { _, _ ->
            val n = PsnPresence.npsso(champ.text.toString())
            if (n == null) etatLien(PsnPresence.pourquoiPas(champ.text.toString())) else relierCompte(n)
        }.setNegativeButton("Annuler", null).show()
}

private fun MainActivity.message(titre: String, texte: String) {
    runOnUiThread { dialogue().setTitle(titre).setMessage(texte).setPositiveButton("OK", null).show() }
}

private fun erreurReseau(e: Exception): String = "Connexion impossible (${e.javaClass.simpleName}). Vérifie que le téléphone a internet."

private fun MainActivity.relierCompte(npsso: String) {
    etatLien("⏳ Jeton reconnu. Connexion à Sony…")
    Thread {
        val e = try { PsnPresence.echangerNpsso(npsso, System.currentTimeMillis()) } catch (ex: Exception) { PsnPresence.Echange(null, erreurReseau(ex)) }
        val j = e.jetons
        if (j == null) runOnUiThread { etatLien("❌ Compte non relié. " + (e.erreur ?: "Échec.")) }
        else runOnUiThread { garderJetons(j); SondeJeu.expire = false; majMaintien(true); viderPressePapiers(); etatLien("✅ Compte relié."); if (currentTab == ONGLET_TROPHEES) lireTrophees() }
    }.start()
}

/** Renouvelle l'accès avec le jeton de renouvellement : (nouveaux jetons déjà gardés, null) ou (null, message d'erreur). */
private fun MainActivity.renouvelerAcces(j: JetonsPsn): Pair<JetonsPsn?, String?> {
    val r = j.renouvellement
    val maintenant = System.currentTimeMillis()
    if (r == null || j.renouvellementFinMs in 1..maintenant) return null to "L'accès a expiré : relie de nouveau le compte avec un nouveau jeton NPSSO."
    val e = PsnPresence.renouveler(r, maintenant)
    val n = e.jetons ?: return null to ((e.erreur ?: "Renouvellement refusé.") + " Relie de nouveau le compte avec un nouveau jeton NPSSO.")
    if (jetonsGardes() == null) return null to "Le compte n'est plus relié."   // 5.12
    val f = PsnPresence.fusionner(j, n)
    garderJetons(f)
    return f to null
}

/** Résultat d'une lecture de la présence : la réponse de Sony, ou un message d'erreur ; [expire] = il faut relier de nouveau le compte. */
internal class LecturePsn(val reponse: PsnPresence.ReponseHttp?, val erreur: String?, val expire: Boolean = false)

/** Lit la présence du compte (bloquant, hors du fil de l'interface) : renouvelle l'accès quand il a expiré ou que Sony le refuse. */
internal fun MainActivity.lirePresenceCompte(depart: JetonsPsn): LecturePsn = lireCompte(depart) { PsnPresence.lirePresence(it) }

/** N'importe quelle lecture du compte, avec le même renouvellement ; une seule à la fois (5.4). */
internal fun MainActivity.lireCompte(depart: JetonsPsn, lire: (String) -> PsnPresence.ReponseHttp): LecturePsn = synchronized(PsnPresence) {
    var j = jetonsGardes() ?: return LecturePsn(null, "Le compte n'est plus relié.")   // 5.12 : oublié pendant une lecture
    if (System.currentTimeMillis() > j.accesFinMs - 60000) {
        val (n, e) = renouvelerAcces(j)
        if (n == null) return LecturePsn(null, e, true)
        j = n
    }
    var rep = lire(j.acces)
    // Accès refusé (révoqué avant son heure) : un renouvellement, puis un seul nouvel essai
    if (rep.code == 401) {
        val (n, e) = renouvelerAcces(j)
        if (n == null) return LecturePsn(null, e, true)
        rep = lire(n.acces)
    }
    return LecturePsn(rep, null)
}

private fun MainActivity.etatLien(t: String) { PsnPresence.etatLien = t; if (currentTab == ONGLET_TROPHEES || currentTab == ONGLET_JEUX) rebuildKeepScroll() else toast(t) }
/** Le jeton ne doit pas traîner dans le presse-papiers. */
private fun MainActivity.viderPressePapiers() { try { val c = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager; if (android.os.Build.VERSION.SDK_INT >= 28) c.clearPrimaryClip() else c.setPrimaryClip(android.content.ClipData.newPlainText("", "")) } catch (_: Throwable) { } }
private fun MainActivity.ouvrirPage(u: String) { try { startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u))) } catch (_: Throwable) { etatLien("❌ Aucun navigateur ne s'ouvre.") } }
/** Étapes de la liaison, chacune avec son bouton ; le jeton est pris dans ce qui vient d'être copié. */
internal fun MainActivity.vuesLiaison(): List<View> = listOf(
    label("1. Connecte-toi à ton compte"), button("Ouvrir playstation.com") { ouvrirPage("https://www.playstation.com") },
    label("2. Ouvre la page du jeton et copie tout son texte"), button("Ouvrir la page du jeton") { ouvrirPage("https://ca.account.sony.com/api/v1/ssocookie") },
    label("3. Reviens ici"), button("J'ai copié le texte") {
        val s = try { (getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString() } catch (_: Throwable) { null }.orEmpty()
        val n = PsnPresence.npsso(s); if (n == null) etatLien(PsnPresence.pourquoiPas(s)) else relierCompte(n) },
    body("Ce jeton ouvre ton compte : ne le montre à personne. L'appli l'efface de ce que tu as copié et ne le garde pas. Méthode non officielle, qui peut cesser de marcher.").apply { maxLines = 8 },
    texte("Coller à la main", 13f, MUTED).apply { setPadding(0, dp(10), 0, dp(6)); setOnClickListener { demanderNpsso() } })

private fun MainActivity.lireJeuPsn() {
    val depart = jetonsGardes()
    if (depart == null) { toast("Relie d'abord le compte"); return }
    toast("Lecture du compte PlayStation…")
    Thread {
        val texte = try {
            val l = lirePresenceCompte(depart)
            val rep = l.reponse
            when {
                rep == null -> l.erreur ?: "Lecture impossible."
                rep.code !in 200..299 -> "Sony a répondu HTTP ${rep.code}.\n\n${rep.corps.take(500)}"
                else -> {
                    val p = PsnPresence.presence(rep.corps)
                    if (p == null) "Réponse illisible.\n\n${rep.corps.take(700)}"
                    else PsnPresence.resume(p) + "\n" + CorrespondanceJeu.resume(p.jeu) +
                        (if (p.jeu == null) "\n\nSi un jeu est bien lancé, ton statut est peut-être réglé sur « Apparaître hors ligne » (réglages de la PS5)." else "") +
                        "\n\nRéponse brute :\n" + rep.corps.take(1200)
                }
            }
        } catch (e: Exception) {
            erreurReseau(e)
        }
        message("Réponse du compte PlayStation", texte)
    }.start()
}
