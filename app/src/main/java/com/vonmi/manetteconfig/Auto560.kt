package com.vonmi.manetteconfig

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject

/*
 * 5.6 : le livre se coche tout seul. En jouant, les gestes du stick droit et les appuis de gâchette reconnus comptent pour les fiches du jeu actif (5 fois : ✅), comme déjà les 36 techniques de NBA 2K26.
 * Les gestes qui ne se distinguent pas d'autre chose restent à l'entraînement : à FC 24, un simple coup du stick droit change aussi de joueur, et l'appli ne voit ni L1 ni R1.
 * Toutes les 10 minutes de jeu, les trophées gagnés sont relus sur le compte PlayStation : un trophée lié à une technique la coche aussi.
 */
internal object CocheAuto {
    /** Cette fiche peut-elle se cocher en jouant ? (fonction pure, testée) */
    fun possible(f: Fiche): Boolean { if (!f.vue) return false; if (f.element >= 2 || f.jeu != "fc24") return true
        val m = Motif.morceaux(f.motif); return !f.id.endsWith("inv") && listOf("L1", "R1", "jongle").none { it in f.comment || it in f.nom } && (m.size > 1 || m[0] in listOf("q", "d", "t", "r")) }
    /** Fiches du stick droit réussies par le dernier morceau : seulement les plus longs motifs, et à FC 24 seulement en courant (fonction pure, testée). */
    fun gestes(fiches: List<Fiche>, vus: List<Morceau>): List<Fiche> { val e = vus.lastOrNull() ?: return emptyList()
        val l = fiches.filter { f -> f.element == 1 && (f.jeu != "fc24" || e.face != null && f.l2 == e.l2) && Motif.juger(f, vus).isEmpty() }; val n = l.maxOfOrNull { Motif.morceaux(it.motif).size } ?: return emptyList(); return l.filter { Motif.morceaux(it.motif).size == n } }
    /** Fiches de la gâchette [cote] (0 L2, 1 R2) réussies par cet appui (fonction pure, testée). */
    fun appuis(fiches: List<Fiche>, cote: Int, a: Appui): List<Fiche> = if (a.pic < 0.3f) emptyList() else fiches.filter { it.element == cote + 2 && Motif.gachette(it.motif.removePrefix("g:"), a).isEmpty() }

    var jeu = ""; var luA = 0L; var fiches: List<Fiche> = emptyList(); var lecteur = LecteurMorceaux(); var appui = Array(2) { LecteurAppui() }; val vus = ArrayList<Morceau>(); val enPlus = HashMap<String, Int>(); var sauveA = 0L
    var trophA = 0L; @Volatile var trophEnCours = false
}
private fun MainActivity.pr() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun cleFicheAuto(f: Fiche) = "fiche_${f.jeu}_${f.id}"

/** À chaque trame des sticks, hors entraînement. */
internal fun MainActivity.suiviCoche(gx: Float, gy: Float, x: Float, y: Float) {
    val c = CocheAuto; val t = System.currentTimeMillis()
    if (t - c.luA > 2000L) { c.luA = t; val j = jeuAnticipation().substringBefore("."); if (j != c.jeu) { sauverCoches(); c.jeu = j; c.vus.clear(); c.lecteur = LecteurMorceaux(); c.appui = Array(2) { LecteurAppui() }; c.fiches = LivreJeux.du(j).filter { CocheAuto.possible(it) } }
        if (c.jeu.isNotEmpty() && t - c.trophA > 600_000L) { c.trophA = t; relireGagnes(c.jeu) } }
    if (LivreJeux.exercice != null || Livre.exercice != null || c.fiches.isEmpty()) return
    for (m in c.lecteur.voir(t, x, y, gx, gy, gachetteVal[0] > 0.2f)) { c.vus.add(m); while (c.vus.size > 6) c.vus.removeAt(0); val r = CocheAuto.gestes(c.fiches, c.vus); for (f in r) compterCoche(f); if (r.any { Motif.morceaux(it.motif).size > 1 }) c.vus.clear() }
    if (c.enPlus.isNotEmpty() && t - c.sauveA > 20_000L) sauverCoches()
}
/** À chaque trame des gâchettes. */
internal fun MainActivity.suiviCocheGachettes() {
    val c = CocheAuto; if (LivreJeux.exercice != null || c.fiches.isEmpty()) return
    for (i in 0..1) c.appui[i].voir(System.currentTimeMillis(), gachetteVal[i])?.let { a -> for (f in CocheAuto.appuis(c.fiches, i, a)) compterCoche(f) }
}
private fun MainActivity.compterCoche(f: Fiche) { val k = cleFicheAuto(f); val c = CocheAuto; val avant = pr().getInt(k, 0) + (c.enPlus[k] ?: 0); if (avant >= 999) return
    c.enPlus[k] = (c.enPlus[k] ?: 0) + 1; if (avant + 1 == LivreJeux.ACQUIS) noterNeuve(f) }
private fun MainActivity.noterNeuve(f: Fiche) { val l = (listOf("${f.jeu}|${f.nom}") + pr().getString("livreNeuves", "").orEmpty().split("\n").filter { it.isNotEmpty() }).distinct().take(12); pr().edit().putString("livreNeuves", l.joinToString("\n")).apply(); noterJournal("Livre", "coché tout seul", f.nom, false) }
internal fun MainActivity.sauverCoches() { val c = CocheAuto; c.sauveA = System.currentTimeMillis(); if (c.enPlus.isEmpty()) return; val p = pr(); val ed = p.edit(); for ((k, n) in c.enPlus) ed.putInt(k, (p.getInt(k, 0) + n).coerceAtMost(999)); ed.apply(); c.enPlus.clear() }
internal fun MainActivity.dernieresCoches(jeu: String): List<String> = pr().getString("livreNeuves", "").orEmpty().split("\n").filter { it.startsWith("$jeu|") }.map { it.substringAfter("|") }.take(5)

/** Un trophée gagné coche la technique qui lui est liée. */
internal fun MainActivity.cocherParTrophees(jeu: String, l: List<Trophee>) {
    for (t in l.filter { it.acquis }) { val id = Trophees.chemin(jeu, t)?.fiche ?: Trophees.conseil(jeu, t)?.fiche ?: continue; val f = LivreJeux.du(jeu).firstOrNull { it.id == id } ?: continue
        if (pr().getInt(cleFicheAuto(f), 0) < LivreJeux.ACQUIS) { pr().edit().putInt(cleFicheAuto(f), LivreJeux.ACQUIS).apply(); noterNeuve(f) } }
}
/** Relit seulement les trophées gagnés du jeu en cours, si la liste complète a déjà été lue une fois. */
private fun MainActivity.relireGagnes(jeu: String) {
    val c = CocheAuto; val j = jetonsGardes() ?: return; val p = getSharedPreferences("trophees", Context.MODE_PRIVATE); val ids = p.getString("t_$jeu", null)?.split("|") ?: return; val liste = p.getString("l_$jeu", null) ?: return
    if (c.trophEnCours || Trophees.enCours || SondeJeu.expire || ids.size != 2) return
    c.trophEnCours = true
    Thread { try {
        val rep = lireCompte(j) { PsnPresence.lire(Trophees.urlGagnes(TitrePsn(ids[0], ids[1], "", 0)), it, "fr-FR") }.reponse
        if (rep != null && rep.code in 200..299) { val a = JSONArray(liste); val l = (0 until a.length()).map { Trophee.lire(a.getJSONObject(it)) }; val (n, neufs) = Trophees.majGagnes(l, rep.corps)
            if (neufs.isNotEmpty() && jetonsGardes() != null) { p.edit().putString("l_$jeu", JSONArray(n.map { it.json() }).toString()).apply(); main.post { try { cocherParTrophees(jeu, neufs); for (t in neufs) noterJournal("Trophées", "gagné", t.nom, false); feliciter(neufs); if (currentTab == ONGLET_TROPHEES) rebuildKeepScroll() } catch (_: Throwable) { } } } }
    } catch (_: Throwable) { } finally { c.trophEnCours = false } }.start()
}
/** Met à jour gagné et progression ; rend la liste et les nouveaux (fonction pure, testée). */
internal fun Trophees.majGagnes(l: List<Trophee>, json: String): Pair<List<Trophee>, List<Trophee>> {
    val a = try { JSONObject(json).optJSONArray("trophies") } catch (_: Exception) { null } ?: return l to emptyList(); val g = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.associateBy { it.optInt("trophyId", -1) }
    val n = l.map { t -> val o = g[t.id] ?: return@map t; Trophee(t.id, t.grade, t.nom, t.detail, t.nomEn, t.detailEn, t.cache, t.acquis || o.optBoolean("earned"), o.optString("trophyEarnedRate").toFloatOrNull() ?: t.taux, t.base, o.optString("progress").toIntOrNull() ?: t.fait, t.but) }
    val avant = l.filter { it.acquis }.map { it.id }.toSet(); return n to n.filter { it.acquis && it.id !in avant }
}
private fun MainActivity.feliciter(l: List<Trophee>) { try {
    val m = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager; m.createNotificationChannel(NotificationChannel("trophees", "Trophées gagnés", NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null) })
    val i = PendingIntent.getActivity(this, 560, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    m.notify(560, Notification.Builder(this, "trophees").setSmallIcon(android.R.drawable.star_on).setContentTitle("🏆 Trophée gagné !").setContentText(l.joinToString(", ") { it.nom }).setContentIntent(i).setAutoCancel(true).build()) } catch (_: Throwable) { } }
