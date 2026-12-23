package com.vonmi.manetteconfig

import android.content.Context
import android.view.View
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/*
 * 5.11 : tous les jeux du compte PlayStation, avec les mêmes données que l'appli PlayStation : temps de jeu, dernière partie, trophées. Android ne laisse pas une appli entrer dans une autre : on lit le compte, pas l'appli.
 * Adresse de la liste des jeux relevée dans PSNAWP (title_stats). Lecture seule, méthode non officielle.
 */
internal const val ONGLET_JEUX_PSN = 26

/** Un jeu du compte. [minutes] −1 : temps inconnu (PS3, Vita, ou jamais lancé depuis que Sony compte) ; [dernier] 0 : inconnu ; [total] 0 : pas de trophées. */
internal class JeuPsn(val nom: String, val minutes: Int, val dernier: Long, val lancements: Int, val id: String, val service: String, val gagnes: Int, val total: Int, val progres: Int, val platine: Boolean) {
    fun json(): JSONObject = JSONObject().put("n", nom).put("m", minutes).put("d", dernier).put("l", lancements).put("i", id).put("s", service).put("g", gagnes).put("t", total).put("p", progres).put("x", platine)
    companion object { fun lire(o: JSONObject) = JeuPsn(o.optString("n"), o.optInt("m", -1), o.optLong("d"), o.optInt("l"), o.optString("i"), o.optString("s"), o.optInt("g"), o.optInt("t"), o.optInt("p"), o.optBoolean("x")) }
}

internal object JeuxPsn {
    fun urlJeux(decalage: Int) = "https://m.np.playstation.com/api/gamelist/v2/users/me/titles?categories=ps4_game,ps5_native_game&limit=200&offset=$decalage"
    /** « PT243H18M48S » en minutes, −1 si illisible (fonction pure, testée). */
    fun minutes(s: String): Int { val m = Regex("PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)(?:\\.\\d+)?S)?").matchEntire(s) ?: return -1; return (m.groupValues[1].toIntOrNull() ?: 0) * 60 + (m.groupValues[2].toIntOrNull() ?: 0) }
    private fun date(s: String): Long = try { Instant.parse(s).toEpochMilli() } catch (_: Exception) { 0L }
    /** Nom comparable : la liste des trophées ajoute parfois « Trophées » (fonction pure, testée). */
    fun cle(nom: String): String = CorrespondanceJeu.normaliser(nom.replace("™", "").replace("®", "")).split(" ").filter { it.isNotEmpty() && it !in setOf("trophies", "trophees", "trophy", "trophee", "set", "ps4", "ps5") }.joinToString(" ")
    /** Page de temps de jeu, et décalage de la suivante (0 : fini) (testée). */
    fun temps(json: String): Pair<List<JeuPsn>, Int>? { val o = try { JSONObject(json) } catch (_: Exception) { return null }; val a = o.optJSONArray("titles") ?: return null
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { it.optString("name").isNotEmpty() }.map { JeuPsn(it.optString("name"), minutes(it.optString("playDuration")), date(it.optString("lastPlayedDateTime")), it.optInt("playCount"), "", "", 0, 0, 0, false) } to (if (o.isNull("nextOffset")) 0 else o.optInt("nextOffset", 0)) }
    /** Page de trophées, et décalage de la suivante (testée). */
    fun trophees(json: String): Pair<List<JeuPsn>, Int>? { val o = try { JSONObject(json) } catch (_: Exception) { return null }; val a = o.optJSONArray("trophyTitles") ?: return null; fun somme(x: JSONObject?) = x?.let { listOf("bronze", "silver", "gold", "platinum").sumOf { g -> it.optInt(g) } } ?: 0
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { Regex("[A-Za-z0-9_]+").matches(it.optString("npCommunicationId")) }.map { val e = it.optJSONObject("earnedTrophies"); JeuPsn(it.optString("trophyTitleName"), -1, date(it.optString("lastUpdatedDateTime")), 0, it.optString("npCommunicationId"), if (it.optString("npServiceName") == "trophy") "trophy" else "trophy2", somme(e), somme(it.optJSONObject("definedTrophies")), it.optInt("progress"), (e?.optInt("platinum") ?: 0) > 0) } to (if (o.isNull("nextOffset")) 0 else o.optInt("nextOffset", 0)) }
    /** Un seul jeu par nom : versions PS4 et PS5 additionnées, trophées de la version la plus avancée (fonction pure, testée). */
    fun reunir(temps: List<JeuPsn>, trophees: List<JeuPsn>): List<JeuPsn> {
        fun k(n: String) = CorrespondanceJeu.jeuPour(n)?.let { "app:$it" } ?: cle(n)
        val t = temps.groupBy { k(it.nom) }.toMutableMap(); val r = ArrayList<JeuPsn>()
        for ((c, l) in trophees.groupBy { k(it.nom) }) { val b = l.maxWith(compareBy({ it.progres }, { if (it.service == "trophy2") 1 else 0 }))
            // Un titre un peu différent des deux côtés : même début, et un seul candidat
            val x = t.remove(c) ?: if (c.length < 8) null else t.keys.filter { it.length >= 8 && !it.startsWith("app:") && (it.startsWith("$c ") || c.startsWith("$it ")) }.singleOrNull()?.let { t.remove(it) }
            r.add(if (x == null) b else JeuPsn(x.maxBy { it.dernier }.nom, x.filter { it.minutes >= 0 }.let { m -> if (m.isEmpty()) -1 else m.sumOf { it.minutes } }, maxOf(x.maxOf { it.dernier }, b.dernier), x.sumOf { it.lancements }, b.id, b.service, b.gagnes, b.total, b.progres, b.platine)) }
        for (x in t.values) r.add(JeuPsn(x.maxBy { it.dernier }.nom, x.filter { it.minutes >= 0 }.let { m -> if (m.isEmpty()) -1 else m.sumOf { it.minutes } }, x.maxOf { it.dernier }, x.sumOf { it.lancements }, "", "", 0, 0, 0, false))
        return r.sortedByDescending { it.dernier }
    }
    /** 0 derniers joués, 1 plus joués, 2 platine le plus proche (fonction pure, testée). */
    fun trier(l: List<JeuPsn>, tri: Int): List<JeuPsn> = when (tri) { 1 -> l.filter { it.minutes > 0 }.sortedByDescending { it.minutes }; 2 -> l.filter { it.total > 0 && !it.platine && it.progres in 1..99 }.sortedByDescending { it.progres }; else -> l.sortedByDescending { it.dernier } }
    fun duree(m: Int): String = if (m < 0) "" else if (m < 60) "$m min" else "${m / 60} h" + if (m < 600 && m % 60 > 0) " %02d".format(m % 60) else ""
    /** « aujourd'hui », « hier », « il y a 12 jours »… selon les jours du calendrier (fonction pure, testée). */
    fun quand(ms: Long, maintenant: Long, zone: java.time.ZoneId): String { if (ms <= 0) return ""; fun j(x: Long): Long { return Instant.ofEpochMilli(x).atZone(zone).toLocalDate().toEpochDay() }
        val d = j(maintenant) - j(ms)
        return if (d <= 0) "aujourd'hui" else if (d == 1L) "hier" else if (d < 60) "il y a $d jours" else if (d < 730) "il y a ${d / 30} mois" else "il y a ${d / 365} ans" }

    var tri = 0; var combien = 20; var ouvert: JeuPsn? = null; var liste: List<Trophee>? = null; @Volatile var enCours = false; var message = ""; var defilement = 0; var memoire: Pair<String, List<JeuPsn>>? = null
}

private fun MainActivity.jP() = getSharedPreferences("trophees", Context.MODE_PRIVATE)
internal fun MainActivity.jeuxPsn(): List<JeuPsn> { val s = jP().getString("psnJeux", null) ?: return emptyList(); JeuxPsn.memoire?.let { if (it.first === s) return it.second }
    val l = try { val a = JSONArray(s); (0 until a.length()).map { JeuPsn.lire(a.getJSONObject(it)) } } catch (_: Exception) { emptyList() }; JeuxPsn.memoire = s to l; return l }
/** « 33 h de jeu · dernière partie hier », vide si inconnu. */
internal fun MainActivity.tempsPsn(jeu: String): String { val x = jeuxPsn().firstOrNull { CorrespondanceJeu.jeuPour(it.nom) == jeu } ?: return ""; return listOf(JeuxPsn.duree(x.minutes).let { if (it.isEmpty()) "" else "$it de jeu" }, JeuxPsn.quand(x.dernier, System.currentTimeMillis(), java.time.ZoneId.systemDefault()).let { if (it.isEmpty()) "" else "dernière partie $it" }).filter { it.isNotEmpty() }.joinToString(" · ") }

private fun MainActivity.getPsn(j: JetonsPsn, u: String, langue: String = "fr-FR"): String { val r = lireCompte(j) { PsnPresence.lire(u, it, langue) }; val p = r.reponse ?: throw IllegalStateException(r.erreur ?: "lecture impossible"); if (p.code !in 200..299) throw IllegalStateException("Sony a répondu ${p.code}"); return p.corps }
private fun pages(lire: (Int) -> Pair<List<JeuPsn>, Int>?): List<JeuPsn> { val r = ArrayList<JeuPsn>(); var d = 0; var tours = 0; do { val (l, suite) = lire(d) ?: throw IllegalStateException("réponse illisible"); r.addAll(l); if (suite <= d) break; d = suite; tours++ } while (tours < 20); return r }
/** Ouvre l'écran, et relit le compte si la dernière lecture a plus de 30 minutes. */
internal fun MainActivity.ouvrirJeuxPsn() { JeuxPsn.ouvert = null; showTab(ONGLET_JEUX_PSN); if (jetonsGardes() != null && !SondeJeu.expire && System.currentTimeMillis() - jP().getLong("psnJeuxA", 0L) > 1_800_000L) lireJeuxPsn() }
private fun MainActivity.lireJeuxPsn() {
    val j = jetonsGardes(); if (j == null) { toast("Relie d'abord le compte PlayStation"); return }; val x = JeuxPsn; if (x.enCours) return; x.enCours = true; x.message = "Je lis tes jeux…"; if (currentTab == ONGLET_JEUX_PSN) rebuildKeepScroll()
    Thread { var m: String
        try {
            val t = pages { d -> x.trophees(getPsn(j, Trophees.urlTitres(d))) }; var sansTemps = false
            val h = try { pages { d -> x.temps(getPsn(j, x.urlJeux(d))) } } catch (e: IllegalStateException) { sansTemps = true; emptyList() }
            val l = x.reunir(h, t); if (jetonsGardes() == null) throw IllegalStateException("le compte n'est plus relié"); jP().edit().putString("psnJeux", JSONArray(l.map { it.json() }).toString()).putLong("psnJeuxA", System.currentTimeMillis()).apply()
            m = if (sansTemps) "Trophées lus, mais Sony n'a pas donné le temps de jeu." else ""
            main.post { noterJournal("Compte PlayStation", "jeux lus", "${l.size} jeux, ${h.size} avec un temps de jeu, ${t.size} avec des trophées", false) }
        } catch (e: java.io.IOException) { m = "❌ Pas de connexion à Sony. Réessaie plus tard." } catch (e: Throwable) { m = "❌ Lecture impossible : ${e.message}" }
        x.enCours = false; main.post { x.message = m; if (currentTab == ONGLET_JEUX_PSN) rebuildKeepScroll() } }.start()
}
/** Un jeu de l'appli ouvre sa chasse complète ; un autre, sa liste de trophées lue à la demande. */
private fun MainActivity.ouvrirJeuPsn(g: JeuPsn) {
    val id = CorrespondanceJeu.jeuPour(g.nom); if (id != null && lus(id) != null) { Trophees.jeu = id; Trophees.ouvert = null; showTab(ONGLET_TROPHEES); return }
    val x = JeuxPsn; val j = jetonsGardes(); if (g.id.isEmpty()) { toast("Ce jeu n'a pas de trophées sur ton compte"); return }; if (j == null) { toast("Relie d'abord le compte PlayStation"); return }
    x.defilement = (content.parent as? android.widget.ScrollView)?.scrollY ?: 0; x.ouvert = g; x.liste = null; x.message = "Je lis ses trophées…"; showTab(ONGLET_JEUX_PSN)
    Thread { var l: List<Trophee>? = null; val m = try { val t = TitrePsn(g.id, g.service, g.nom, g.progres); val fr = getPsn(j, Trophees.urlListe(t)); l = Trophees.reunir(fr, fr, getPsn(j, Trophees.urlGagnes(t))); if (l == null) "❌ Réponse illisible." else "" } catch (e: java.io.IOException) { "❌ Pas de connexion à Sony." } catch (e: Throwable) { "❌ Lecture impossible : ${e.message}" }
        main.post { if (x.ouvert === g) { x.liste = l; x.message = m; if (currentTab == ONGLET_JEUX_PSN) rebuildKeepScroll() } } }.start()
}
internal fun MainActivity.fermerJeuPsn() { val y = JeuxPsn.defilement; JeuxPsn.ouvert = null; JeuxPsn.liste = null; JeuxPsn.message = ""; showTab(ONGLET_JEUX_PSN); val s = content.parent as? android.widget.ScrollView; s?.post { s.scrollTo(0, y) } }
private const val APPLI_PLAYSTATION = "com.scee.psxandroid"
private fun MainActivity.ouvrirAppliPlayStation() { try { startActivity(packageManager.getLaunchIntentForPackage(APPLI_PLAYSTATION)!!) } catch (_: Throwable) { toast("L'appli PlayStation n'est pas installée sur ce téléphone") } }

private fun MainActivity.vuesJeuPsn(g: JeuPsn): List<View> { val a = CorrespondanceJeu.jeuPour(g.nom)?.let { i -> JEUX_REGLAGE.firstOrNull { it.id == i } }; val x = JeuxPsn
    val s = listOf(x.duree(g.minutes), x.quand(g.dernier, System.currentTimeMillis(), java.time.ZoneId.systemDefault()), if (g.total > 0) "${if (g.platine) "🏆 platine · " else ""}${g.gagnes} trophées sur ${g.total}" else "").filter { it.isNotEmpty() }.joinToString(" · ")
    return listOf(texte((a?.let { "${it.emoji} " } ?: "") + g.nom, 16f, if (a != null) ACCENT else TEXT, true).apply { setPadding(0, dp(11), 0, 0); setOnClickListener { ouvrirJeuPsn(g) } }, body(s).apply { setOnClickListener { ouvrirJeuPsn(g) } }) }

internal fun MainActivity.buildJeuxPsn() {
    val x = JeuxPsn; x.ouvert?.let { buildJeuPsn(it); return }; val l = jeuxPsn(); val v = arrayListOf<View>(title("🎮 Mon compte PlayStation").apply { tag = "fixe" })
    if (jetonsGardes() == null || SondeJeu.expire) { v.add(body(if (SondeJeu.expire) "L'accès au compte a expiré : relie-le de nouveau." else "Relie ton compte une fois : je lis tes jeux, ton temps de jeu et tes trophées, comme l'appli PlayStation.").apply { maxLines = 6 }); if (PsnPresence.etatLien.isNotEmpty()) v.add(texte(PsnPresence.etatLien, 15f, ACCENT, true)); v.addAll(vuesLiaison()) }
    else { v.add(body(SondeJeu.etat()).apply { maxLines = 5 })
        if (l.isNotEmpty()) { v.add(texte("${l.size} jeux · ${l.sumOf { maxOf(0, it.minutes) } / 60} h de jeu", 19f, ACCENT, true)); v.add(body("${l.sumOf { it.gagnes }} trophées, dont ${l.count { it.platine }} platines.")) }
        v.add(button(if (x.enCours) "Lecture en cours…" else if (l.isEmpty()) "Lire mes jeux" else "Actualiser") { lireJeuxPsn() }) }
    if (x.message.isNotEmpty()) v.add(label(x.message)); v.add(button("Ouvrir l'appli PlayStation") { ouvrirAppliPlayStation() }); v.add(body("Dans l'appli PlayStation, partage une capture de ta page des quêtes vers « Où j'en suis dans le jeu ».").apply { maxLines = 4 }); content.addView(card(*v.toTypedArray()))
    if (l.isEmpty()) return
    content.addView(chipRow(listOf("Derniers joués", "Plus joués", "Platine proche"), x.tri, ACCENT2) { i -> x.tri = i; x.combien = 20; rebuildKeepScroll() }); val t = x.trier(l, x.tri)
    val w = arrayListOf<View>(title(listOf("🕹️ Derniers joués", "⏱️ Plus joués", "🏁 Platine proche")[x.tri]).apply { tag = "fixe" }, body(if (x.tri == 2) "Le pourcentage est celui de Sony. Certains demandent de jouer en ligne." else "Touche un jeu pour voir ses trophées. En orange : les jeux réglés par l'appli."))
    if (t.isEmpty()) w.add(body("Rien à montrer ici.")); for (g in t.take(x.combien)) w.addAll(vuesJeuPsn(g)); if (t.size > x.combien) w.add(button("Voir la suite (${t.size - x.combien})") { x.combien += 40; rebuildKeepScroll() }); content.addView(card(*w.toTypedArray()))
}
private fun MainActivity.buildJeuPsn(g: JeuPsn) { val x = JeuxPsn; val l = x.liste; val v = arrayListOf<View>(title(g.nom).apply { tag = "fixe" }); if (g.total > 0) v.add(texte("${g.gagnes} sur ${g.total}", 26f, ACCENT, true))
    if (g.minutes >= 0) v.add(body("${x.duree(g.minutes)} de jeu, lancé ${g.lancements} fois.")); if (x.message.isNotEmpty()) v.add(label(x.message)); v.add(button("Retour à mes jeux") { fermerJeuPsn() }); content.addView(card(*v.toTypedArray())); if (l == null) return
    fun lignes(t: List<Trophee>) = t.flatMap { o -> val secret = o.cache && !o.acquis; listOf<View>(texte("${Trophees.grade(o.grade)}  ${if (secret) "Trophée caché" else o.nom}", 15f, TEXT, true).apply { setPadding(0, dp(10), 0, 0) }, body(listOf(Trophees.rarete(o.taux), if (o.but > 1) "${o.fait} sur ${o.but}" else "", if (secret) "" else o.detail).filter { it.isNotEmpty() }.joinToString("\n")).apply { maxLines = 6 }) }.toTypedArray()
    val reste = l.filter { !it.acquis }.sortedWith(compareBy({ if (it.base) 0 else 1 }, { if (it.grade == "platinum") 1 else 0 }, { -it.taux })); val faits = l.filter { it.acquis }.sortedBy { if (it.taux < 0f) 101f else it.taux }
    if (reste.isNotEmpty()) content.addView(card(title("▶️ Ce qui reste — ${reste.size}").apply { tag = "fixe" }, body("Du plus facile au plus rare."), *lignes(reste))); if (faits.isNotEmpty()) content.addView(card(title("✅ Déjà gagnés — ${faits.size}").apply { tag = "fixe" }, *lignes(faits))) }
