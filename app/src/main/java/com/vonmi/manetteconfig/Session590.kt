package com.vonmi.manetteconfig

import android.content.Context
import android.view.View
import org.json.JSONArray
import org.json.JSONObject

/*
 * 5.9 : la session du soir. Un jeu, un temps, et l'appli prépare quoi faire : une technique pour s'échauffer, un trophée proche, une avancée dans l'histoire.
 * Ce qui se voit sur le compte ou à la manette se coche tout seul. En dessous, la route des platines : les jeux du plus proche au plus loin.
 */
internal const val ONGLET_SESSION = 25
/** genre : T technique (cle = fiche ou technique), P trophée (cle = numéro), H histoire (cle = rang du jalon). [depart] : compte de la technique au début. */
internal class Tache(val genre: Char, val cle: String, val minutes: Int, val depart: Int = 0, var fait: Boolean = false)
internal class Session(val jeu: String, val minutes: Int, val debut: Long, val taches: List<Tache>, val gagnes: Set<Int>) {
    fun json() = JSONObject().put("j", jeu).put("m", minutes).put("d", debut).put("g", JSONArray(gagnes.toList())).put("t", JSONArray(taches.map { JSONObject().put("g", it.genre.toString()).put("c", it.cle).put("m", it.minutes).put("d", it.depart).put("f", it.fait) })).toString()
    companion object { fun lire(s: String?): Session? = try { val o = JSONObject(s!!); val t = o.getJSONArray("t"); val g = o.getJSONArray("g")
        Session(o.getString("j"), o.getInt("m"), o.getLong("d"), (0 until t.length()).map { i -> val x = t.getJSONObject(i); Tache(x.getString("g")[0], x.getString("c"), x.getInt("m"), x.optInt("d"), x.optBoolean("f")) }, (0 until g.length()).map { g.getInt(it) }.toSet()) } catch (_: Throwable) { null } }
}
/** Un jeu sur la route des platines. [heures] : estimation de ce qui reste, −1 si inconnue. */
internal class EtapeRoute(val jeu: String, val acquis: Int, val total: Int, val heures: Int, val enLigne: Boolean)

internal object Soiree {
    /** Prépare les tâches (fonction pure, testée). [technique] : clé et compte de départ de la technique choisie. */
    fun preparer(jeu: String, minutes: Int, l: List<Trophee>, p: Position?, technique: Pair<String, Int>?): List<Tache> {
        val r = ArrayList<Tache>(); val js = JALONS[jeu]; val histoire = js != null && p != null && p.pos < js.size - 1; val nT = if (minutes >= 120) 2 else 1
        if (technique != null) r.add(Tache('T', technique.first, if (minutes <= 30) 5 else 10, technique.second))
        var reste = minutes - r.sumOf { it.minutes }; val vises = proches(jeu, l, p).take(nT); val presse = p != null && js != null && p.avant.any { it.second === js.getOrNull(p.pos + 1) }
        val h = histoire && !presse && minutes > 30   // un ratable presse : on n'avance pas l'histoire
        val parTrophee = if (vises.isEmpty()) 0 else (if (h) reste * 4 / 10 else reste) / vises.size / 5 * 5
        for (t in vises) { r.add(Tache('P', t.id.toString(), parTrophee)); reste -= parTrophee }
        if (h || histoire && vises.isEmpty()) r.add(Tache('H', (p!!.pos + 1).toString(), reste))
        return r
    }
    /** Trophées à viser, dans l'ordre : ratable qui presse, puis ceux déjà bien avancés, puis le conseillé et les plus faciles (fonction pure, testée). */
    fun proches(jeu: String, l: List<Trophee>, p: Position?): List<Trophee> { val v = Trophees.aViser(jeu, l, p); val suivant = p?.let { JALONS[jeu]?.getOrNull(it.pos + 1) }; val presse = p?.avant.orEmpty().filter { it.second === suivant }.map { it.first }
        val ok = Trophees.plan(jeu, l, false).filter { t -> Trophees.raison(jeu, t) !in "PLHR" && p?.tard.orEmpty().none { it.id == t.id } }; val avances = ok.filter { it.but > 1 && it.fait * 2 >= it.but }.sortedByDescending { it.fait.toFloat() / it.but }
        return (presse + avances + listOfNotNull(v) + ok).distinctBy { it.id } }
    private val EN_LIGNE = setOf("nba2k26", "fc24", "f1")
    private val HEURES = mapOf("got" to 50, "w3" to 125, "cp2077" to 80, "kcd2" to 200, "dav" to 65, "swo" to 35, "horizon" to 45, "wolong" to 40)
    /** Du platine le plus proche au plus loin ; ceux qui demandent du jeu en ligne à la fin (fonction pure, testée). */
    fun route(l: Map<String, List<Trophee>>): List<EtapeRoute> = l.mapNotNull { (j, x) -> val b = x.filter { it.base }; if (b.isEmpty()) null else { val a = b.count { it.acquis }; EtapeRoute(j, a, b.size, HEURES[j]?.let { h -> if (a == b.size) 0 else maxOf(1, h * (b.size - a) / b.size) } ?: -1, j in EN_LIGNE) } }
        .sortedWith(compareBy({ if (it.acquis == it.total) 2 else if (it.enLigne) 1 else 0 }, { if (it.heures >= 0) it.heures else 1000 - 1000 * it.acquis / it.total }))
}

private fun MainActivity.sP() = getSharedPreferences("trophees", Context.MODE_PRIVATE)
private fun MainActivity.sessionEnCours() = Session.lire(sP().getString("session", null))
private fun MainActivity.garderSession(s: Session?) { val e = sP().edit(); if (s == null) e.remove("session") else e.putString("session", s.json()); e.apply() }
/** Compte actuel d'une technique : fiche du livre, ou technique de NBA 2K26 (« nba: »). */
private fun MainActivity.compteTechnique(jeu: String, cle: String): Int = if (cle.startsWith("nba:")) LIVRE_NBA.firstOrNull { it.id == cle.substring(4) }?.let { Livre.fait(it, comptesLivre()) } ?: 0 else LivreJeux.du(jeu).firstOrNull { it.id == cle }?.let { ficheFaite(it) } ?: 0
private fun nomTechnique(jeu: String, cle: String): String = if (cle.startsWith("nba:")) LIVRE_NBA.firstOrNull { it.id == cle.substring(4) }?.nom ?: cle else LivreJeux.du(jeu).firstOrNull { it.id == cle }?.nom ?: cle
/** La technique du soir : celle qui sert au trophée visé, sinon un objectif de NBA 2K26, sinon une technique pas encore acquise que l'appli sait vérifier. */
private fun MainActivity.techniqueDuSoir(jeu: String, l: List<Trophee>, p: Position?): Pair<String, Int>? {
    sauverCoches()
    if (jeu == "nba2k26") { val o = objectifsLivre(); val c = comptesLivre(); (LIVRE_NBA.filter { it.id in o && Livre.fait(it, c) < 3 }.ifEmpty { LIVRE_NBA.filter { Livre.fait(it, c) < 3 } }).randomOrNull()?.let { return "nba:${it.id}" to Livre.fait(it, c) } }
    val f = LivreJeux.du(jeu); Soiree.proches(jeu, l, p).take(2).firstNotNullOfOrNull { t -> (Trophees.chemin(jeu, t)?.fiche ?: Trophees.conseil(jeu, t)?.fiche)?.let { id -> f.firstOrNull { it.id == id } } }?.let { return it.id to ficheFaite(it) }
    return (f.filter { it.vue && ficheFaite(it) < LivreJeux.ACQUIS }.ifEmpty { f.filter { it.vue } }).randomOrNull()?.let { it.id to ficheFaite(it) }
}
/** Coche ce qui est prouvé : trophée gagné, jalon passé, technique refaite 5 fois. */
private fun MainActivity.majSession(s: Session, l: List<Trophee>): Session { val p = positionDe(s.jeu, l); var change = false
    for (t in s.taches) if (!t.fait) { val ok = when (t.genre) { 'P' -> l.firstOrNull { it.id.toString() == t.cle }?.acquis == true; 'H' -> (p?.pos ?: -1) >= (t.cle.toIntOrNull() ?: 99); else -> compteTechnique(s.jeu, t.cle) - t.depart >= 5 }; if (ok) { t.fait = true; change = true } }
    if (change) garderSession(s); return s }

private fun MainActivity.lancerSession(jeu: String, minutes: Int) { val l = tropheesDe(jeu); val p = positionDe(jeu, l); val t = Soiree.preparer(jeu, minutes, l, p, techniqueDuSoir(jeu, l, p))
    if (t.isEmpty()) { toast("Rien à préparer dans ce jeu pour l'instant"); return }; garderSession(Session(jeu, minutes, System.currentTimeMillis(), t, l.filter { it.acquis }.map { it.id }.toSet())); noterJournal("Session", "préparée", "$jeu, $minutes min, ${t.size} tâches", false); showTab(ONGLET_SESSION) }

private fun MainActivity.vuesTache(s: Session, l: List<Trophee>, t: Tache): List<View> {
    val (titre, detail, action) = when (t.genre) {
        'T' -> Triple("🎯 Échauffement : ${nomTechnique(s.jeu, t.cle)}", "Réussis-la 5 fois, à l'entraînement ou en jouant.", { if (t.cle.startsWith("nba:")) { showTab(ONGLET_LIVRE); LivreJeux.jeu = "nba2k26"; ouvrirTechnique(t.cle.substring(4)) } else LivreJeux.du(s.jeu).firstOrNull { it.id == t.cle }?.let { LivreJeux.jeu = s.jeu; ouvrirFiche(it) }; Unit })
        'P' -> { val x = l.firstOrNull { it.id.toString() == t.cle }; Triple("🏆 Trophée : ${if (x == null) "?" else if (x.cache && !x.acquis) "Trophée caché" else x.nom}", x?.let { prochaineEtape(s.jeu, it) }.orEmpty(), { if (x != null) { Trophees.jeu = s.jeu; ouvrirTrophee(x) } }) }
        else -> { val j = JALONS[s.jeu]?.getOrNull(t.cle.toIntOrNull() ?: -1); Triple("📖 Histoire", "Avance vers : ${j?.nom ?: "la suite"}. Pas besoin d'y arriver ce soir : coche quand tu as bien avancé.", { Trophees.jeu = s.jeu; Trophees.ouvert = null; showTab(ONGLET_TROPHEES) }) }
    }
    return listOf(texte((if (t.fait) "☑  " else "☐  ") + titre, 17f, if (t.fait) MUTED else TEXT, true).apply { setPadding(0, dp(12), 0, dp(4)); setOnClickListener { t.fait = !t.fait; garderSession(s); rebuildKeepScroll() } }, label("Environ ${t.minutes} min"), body(detail).apply { maxLines = 8 }, button(if (t.genre == 'T') "S'entraîner" else "Voir") { action() })
}

internal fun MainActivity.buildSession() {
    val s0 = sessionEnCours(); val x = Trophees
    if (s0 != null) {
        val l = tropheesDe(s0.jeu); val s = majSession(s0, l); val g = JEUX_REGLAGE.first { it.id == s.jeu }; val fin = s.taches.all { it.fait }; val passe = (System.currentTimeMillis() - s.debut) / 60_000
        val v = arrayListOf<View>(title("🗓️ ${g.emoji} ${g.nom} — ${s.taches.count { it.fait }} sur ${s.taches.size}").apply { tag = "fixe" }, body("Session de ${s.minutes} min, préparée il y a ${if (passe < 120) "$passe min" else "${passe / 60} h"}. Touche une ligne pour la cocher ; les trophées et les gestes que je vois se cochent tout seuls."))
        for (t in s.taches) v.addAll(vuesTache(s, l, t))
        val neufs = l.filter { it.acquis && it.id !in s.gagnes }; if (neufs.isNotEmpty()) v.add(texte("🎉 Gagnés pendant la session : ${neufs.joinToString(", ") { it.nom }}", 16f, CouleursSections.JEUX, true))
        if (fin) v.add(texte("✅ Session finie. Bien joué !", 18f, CouleursSections.JEUX, true))
        v.add(button(if (fin) "Terminer" else "Arrêter cette session") { garderSession(null); noterJournal("Session", "terminée", "${s.taches.count { it.fait }} sur ${s.taches.size}, ${neufs.size} trophées", false); rebuildKeepScroll() })
        content.addView(card(*v.toTypedArray()))
    } else {
        val g = JEUX_REGLAGE.firstOrNull { it.id == x.jeu } ?: JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) } ?: JEUX_REGLAGE.first { it.id == "got" }; val l = tropheesDe(g.id); val js = JALONS[g.id]; val p = positionDe(g.id, l)
        val v = arrayListOf<View>(title("🗓️ La session du soir").apply { tag = "fixe" }, texte("${g.emoji} ${g.nom}", 19f, ACCENT, true)); if (js != null && p != null) v.add(label("Tu en es à : ${js.getOrNull(p.pos)?.nom ?: "au début"}"))
        v.add(button("Changer de jeu") { dialogue().setTitle("À quoi joues-tu ce soir ?").setItems(JEUX_REGLAGE.map { "${it.emoji} ${it.nom}" }.toTypedArray()) { _, i -> x.jeu = JEUX_REGLAGE[i].id; showTab(ONGLET_SESSION) }.show() })
        v.add(label("Combien de temps as-tu ?")); for ((n, t) in listOf(30 to "30 minutes", 60 to "1 heure", 120 to "2 heures")) v.add(button(t) { lancerSession(g.id, n) })
        if (lus(g.id) == null) v.add(body("Tes trophées de ce jeu ne sont pas encore lus : la session sera moins précise.")); content.addView(card(*v.toTypedArray()))
    }
    val r = Soiree.route(JEUX_REGLAGE.mapNotNull { g -> lus(g.id)?.let { g.id to it } }.toMap()); if (r.isEmpty()) return
    val w = arrayListOf<View>(title("🏁 La route des platines").apply { tag = "fixe" }, body("Du plus proche au plus loin. Les heures viennent de guides, au prorata de ce qui te manque : en plus haute difficulté, compte plus."))
    for ((i, e) in r.withIndex()) { val g = JEUX_REGLAGE.first { it.id == e.jeu }; val fini = e.acquis == e.total
        w.add(texte("${if (fini) "🏆" else if (e.enLigne) "🌐" else "${i + 1}."} ${g.emoji} ${g.nom}", 16f, if (i == 0 && !fini) ACCENT else TEXT, true).apply { setPadding(0, dp(11), 0, 0); setOnClickListener { x.jeu = g.id; x.ouvert = null; showTab(ONGLET_TROPHEES) } })
        w.add(body(if (fini) "Platine gagné !" else "${e.acquis} sur ${e.total} · reste ${e.total - e.acquis}" + (if (e.heures > 0) " · environ ${e.heures} h" else "") + if (e.enLigne) " · demande du jeu en ligne" else "")) }
    content.addView(card(*w.toTypedArray()))
}
/** Carte de l'écran Jouer. */
internal fun MainActivity.carteSession(): View { val s = sessionEnCours()?.let { majSession(it, tropheesDe(it.jeu)) }
    return card(title("🗓️ La session du soir").apply { tag = "fixe" }, body(if (s == null) "Dis-moi le temps que tu as : je te prépare quoi faire." else "${JEUX_REGLAGE.first { it.id == s.jeu }.nom} : ${s.taches.count { it.fait }} sur ${s.taches.size} faits."), button(if (s == null) "Préparer ma session" else "Continuer") { showTab(ONGLET_SESSION) }) }
