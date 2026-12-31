package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 28.6 : « savoir où je me trouve dans les jeux ». La PS5 ne donne pas la position : le joueur ouvre la carte et appuie sur une palette réglée sur Créer. La PS5 envoie la capture, l'appli la lit (ScanPsn) et la voix répond dans le casque.
 * Le lieu connu le plus proche du centre de la carte, là où elle s'ouvre sur le personnage ; sinon la quête à l'écran ; sinon le nom écrit le plus près du centre. Un nom, jamais une position exacte.
 * Lieux d'Horizon recoupés le 31/12/2026 : GameActuality, PSTHC, Gamosaurus, JVFrance, Gameranx, PowerPyx, ProGameGuides. Éteint au départ.
 */
/** Une chose à faire près d'un lieu. [genre] R : ruine, C : creuset, G : Grand-cou. */
internal class AFaire(val genre: Char, val id: String, val nom: String, val ou: String) { val cle get() = "$genre:$id" }
internal class LieuConnu(val nom: String, val autres: List<String>, val aFaire: List<AFaire>)
internal object OuJeSuis { const val CLE = "ouJeSuis2860"; const val PERIODE_MS = 45_000L; const val FRAICHE_MS = 10 * 60_000L; @Volatile var actif = false; var derniere: String? = null; var derniereA = 0L; var repondu = 0L
    /** Un lieu par ligne : nom, autres noms, ce que la voix ajoute (fonction pure, testée). */
    fun lieux(texte: String): List<LieuConnu> = texte.lineSequence().map { it.trim().split("|") }.filter { it.size == 3 }.map { LieuConnu(it[0], it[1].split(";").filter { n -> n.isNotEmpty() }, it[2].split(";").map { e -> e.split(":") }.filter { e -> e.size == 4 }.map { e -> AFaire(e[0][0], e[1], e[2], e[3]) }) }.toList()
    /** 28.7 : le trophée de chaque genre, nom anglais ; gagné, le genre n'est plus à faire. */
    val TROPHEES = mapOf('R' to "Completed 3 Relic Ruins", 'C' to "All Cores Overridden", 'G' to "All Tallnecks Overridden")
    /** Ce qui manque encore pour les trophées (fonction pure, testée). [faits] : cochés par le joueur ; [acquis] : trophées gagnés, noms anglais. */
    fun reste(l: List<AFaire>, faits: Set<String>, acquis: Collection<String>): List<AFaire> { val a = acquis.map { it.lowercase() }; return l.filter { it.cle !in faits && TROPHEES[it.genre]?.lowercase() !in a } }
    fun phrase(x: LieuConnu, faits: Set<String>, acquis: Collection<String>): String { val r = reste(x.aFaire, faits, acquis); return "Tu es près de ${x.nom}. " + if (r.isEmpty()) "Ici, il ne te manque plus de ruine, de creuset ni de Grand-cou pour tes trophées." else "Il te reste " + r.joinToString(", et ") { "${it.nom}, ${it.ou}" } + "." }
    /** Distance au centre de l'image, de 0 à 1 et plus. */
    private fun loin(l: LigneLue): Float = if (l.largeur <= 0 || l.hauteur <= 0) 1f else kotlin.math.hypot((l.x + l.w / 2f) / l.largeur - 0.5f, (l.y.toFloat() / l.hauteur - 0.5f) * l.hauteur / l.largeur) * 2f
    fun lieu(l: List<LigneLue>, connus: List<LieuConnu>): LieuConnu? = l.sortedBy { loin(it) }.firstNotNullOfOrNull { x -> connus.firstOrNull { c -> (listOf(c.nom) + c.autres).any { n -> PhotoJeu.estNom(x.texte, n) } } }
    /** Le nom écrit le plus près du centre : des lettres, quatre mots au plus, une majuscule au début (fonction pure, testée). */
    fun etiquette(l: List<LigneLue>): String? = l.filter { loin(it) < 0.55f }.sortedBy { loin(it) }.map { it.texte.trim() }.firstOrNull { t -> t.length in 5..32 && t[0].isUpperCase() && t.split(Regex("\\s+")).size <= 5 && t.count { it.isLetter() || it == ' ' || it == '\'' || it == '-' || it == '’' } == t.length }
    /** Ce que la voix dit (fonction pure, testée). */
    fun reponse(l: List<LigneLue>, connus: List<LieuConnu>, quete: Pair<String, String?>?, faits: Set<String> = emptySet(), acquis: Collection<String> = emptyList()): String { val x = lieu(l, connus)
        if (x != null) return phrase(x, faits, acquis)
        if (quete != null) return "Je vois la quête ${quete.first}." + (quete.second?.takeIf { it.isNotEmpty() }?.let { " $it" } ?: "")
        return etiquette(l)?.let { "Au centre, je lis $it. Je ne connais pas encore cet endroit." } ?: "J'ai reçu ta capture, mais je n'y lis aucun lieu. Ouvre la carte, puis recommence." } }
private fun MainActivity.ojP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireOuJeSuis() { OuJeSuis.actif = ojP().getBoolean(OuJeSuis.CLE, false); if (OuJeSuis.actif) { main.removeCallbacks(ticOuJeSuis); main.postDelayed(ticOuJeSuis, 20_000L) } }
/** Toutes les 45 s, manette connectée : les captures arrivent plus vite que toutes les 2 minutes. */
internal fun MainActivity.unTicOuJeSuis() { if (scuf.ready && jetonsGardes() != null && !ScanPsn.enCours && System.currentTimeMillis() - ScanPsn.vuA > 30_000L) scannerCaptures(false) }
private fun MainActivity.choisirOuJeSuis(on: Boolean) { val x = OuJeSuis; x.actif = on; ojP().edit().putBoolean(x.CLE, on).apply(); main.removeCallbacks(ticOuJeSuis); if (on) main.postDelayed(ticOuJeSuis, 3000L); noterJournal("Réglage", "où je suis", if (on) "allumé" else "éteint", false); toast(if (on) "📍 Fais une capture de la carte, je te réponds" else "📍 Éteint"); rebuildKeepScroll() }
private fun MainActivity.lieuxDe(jeu: String): List<LieuConnu> = try { OuJeSuis.lieux(assets.open("lieux/$jeu.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }) } catch (_: Throwable) { emptyList() }
private fun MainActivity.lieuxFaits(jeu: String): Set<String> = ojP().getStringSet("lieuxFaits_$jeu", null).orEmpty().toSet()
private fun MainActivity.acquisDe(jeu: String) = lus(jeu).orEmpty().filter { it.acquis }.map { it.nomEn }
/** Un guide à la voix fini : sa ruine est cochée toute seule. */
internal fun MainActivity.guideDeLieuFini(jeu: String, nom: String) { val n = nom.substringAfter(": ", ""); if (n.isEmpty()) return; val a = lieuxDe(jeu).flatMap { it.aFaire }.firstOrNull { it.genre == 'R' && it.nom.endsWith(n) } ?: return; ojP().edit().putStringSet("lieuxFaits_$jeu", lieuxFaits(jeu) + a.cle).apply() }
/** 28.7 : ce qui reste, à cocher. */
internal fun MainActivity.ligneCeQuiReste(jeu: String): View? { val x = OuJeSuis; val tout = lieuxDe(jeu).flatMap { it.aFaire }.distinctBy { it.cle }.sortedBy { "GCR".indexOf(it.genre) }; if (tout.isEmpty()) return null; val a = acquisDe(jeu); val r = x.reste(tout, lieuxFaits(jeu), a); val t = lus(jeu)
    fun compte(g: Char, nom: String): String? = if (x.reste(tout.filter { it.genre == g }, emptySet(), a).isEmpty()) "$nom : trophée gagné" else t?.firstOrNull { it.nomEn.equals(x.TROPHEES[g], true) }?.takeIf { it.but > 0 }?.let { "$nom : ${it.fait} sur ${it.but}" }
    return ligne("🏆", "Ce qui me reste ici : ${r.size}", listOfNotNull(compte('G', "Grands-cous"), compte('C', "Creusets"), compte('R', "Ruines")).joinToString(" · ").ifEmpty { "Coche ce que tu as déjà fait : la voix n'en parlera plus" }) { val v = x.reste(tout, emptySet(), a); if (v.isEmpty()) { toast("Tu as les trois trophées"); return@ligne }
        val f = lieuxFaits(jeu).toMutableSet(); dialogue().setTitle("🏆 Coche ce que tu as fait").setMultiChoiceItems(v.map { it.nom.replaceFirstChar { c -> c.uppercase() } }.toTypedArray(), BooleanArray(v.size) { v[it].cle in f }) { _, i, oui -> if (oui) f.add(v[i].cle) else f.remove(v[i].cle) }.setPositiveButton("OK") { _, _ -> ojP().edit().putStringSet("lieuxFaits_$jeu", f.toSet()).apply(); rebuildKeepScroll() }.setNegativeButton("Annuler", null).show() } }
/** Après un scan : la capture la plus récente du passage, si elle est fraîche. */
internal fun MainActivity.repondreOuJeSuis(l: List<Triple<CapturePsn, List<LigneLue>, LecturePhoto>>) { val x = OuJeSuis; if (!x.actif) return; val t = System.currentTimeMillis()
    val (c, lignes, lu) = l.filter { !it.first.video && t - it.first.date in -300_000L..x.FRAICHE_MS && it.first.date > x.repondu }.maxByOrNull { it.first.date } ?: return; x.repondu = c.date
    val r = x.reponse(lignes, lieuxDe(c.jeu), Sos.quelle(lu)?.let { it.first to it.third?.note }, lieuxFaits(c.jeu), acquisDe(c.jeu)); x.derniere = r; x.derniereA = t
    noterJournal("Où je suis", c.jeu, "répondu ${(t - c.date) / 1000} s après l'envoi par la PS5 : ${r.take(90)}", false); if (casquePret()) parlerAuCasque(r) else if (auPremierPlan) toast(r); if (auPremierPlan) rebuildKeepScroll() }
/** Dans Jouer, pour les jeux dont les captures sont lues. */
internal fun MainActivity.ligneOuJeSuis(): View { val x = OuJeSuis; val lie = jetonsGardes() != null; val d = x.derniere?.takeIf { System.currentTimeMillis() - x.derniereA < 6 * 3600_000L }
    return ligne("📍", "Où je suis : ${if (x.actif) "allumé" else "éteint"}", if (!lie) "Relie d'abord ton compte PlayStation" else if (x.actif && d != null) d else "Une capture de la carte, et la voix te répond") {
        dialogue().setTitle("📍 Où je suis").setMessage("En jeu : ouvre la carte et fais une capture. La voix dit où tu es, dans ton casque.\n\nUne seule fois, sur la PS5, dans Paramètres, Captures et diffusions :\n1. Captures : allume « Téléchargement en amont automatique ».\n2. Raccourcis pour la touche de création : choisis « Captures d'écran faciles ».\n\nEt ici, dans les touches de la manette : donne « Create » à une palette.").setPositiveButton(if (x.actif) "Éteindre" else "Allumer") { _, _ -> if (!lie) toast("Relie d'abord ton compte PlayStation") else choisirOuJeSuis(!x.actif) }.setNeutralButton("Regarder maintenant") { _, _ -> scannerCaptures(true) }.setNegativeButton("Fermer", null).show() } }
