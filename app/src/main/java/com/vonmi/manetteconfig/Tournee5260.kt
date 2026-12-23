package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 5.26 : la tournée du facteur. Une région par soirée : quêtes, coffres et trophées du même endroit, réunis en un seul trajet. Dans Dragon Age la région change à la soirée suivante ; dans les autres jeux, plus vastes, on y reste jusqu'à « C'est fini ici ».
 * Le compagnon de chaque région est celui de sa faction ; ses quêtes peuvent mener ailleurs, c'est écrit. Cyberpunk et Outlaws n'ont pas de liste rangée par lieu : pas de tournée.
 */
internal class Arret(val nom: String, val sections: List<String>, val compagnon: String = "")
/** Ce qui attend dans une région. [plusTard] : quêtes d'un chapitre à venir ; [aVerifier] : cochées par supposition. */
internal class Sac(val arret: Arret, val quetes: List<Quete>, val plusTard: Int, val aVerifier: List<Quete>, val siennes: List<Quete>, val trophees: List<Trophee>, val coffres: List<Coffre>, val autels: List<Autel> = emptyList()) {
    val vide: Boolean get() = autels.isEmpty() && quetes.isEmpty() && aVerifier.isEmpty() && siennes.isEmpty() && trophees.isEmpty() && coffres.isEmpty()
    val poids: Int get() = quetes.count { it.ratable } * 100 + trophees.size * 10 + quetes.size + siennes.size + autels.size }

internal object Tournee {
    private fun a(n: String, vararg s: String) = Arret(n, s.toList())
    val ARRETS: Map<String, List<Arret>> = mapOf(
        "dav" to listOf(Arret("Croisée des chemins", listOf("Le Phare et la Croisée des chemins"), "Harding"), Arret("Les Docks", listOf("Les Docks", "Les Docks, selon ton choix du chapitre 6"), "Neve"), Arret("Trévise", listOf("Trévise", "Trévise, selon ton choix du chapitre 6"), "Lucanis"), Arret("Forêt d'Arlathann", listOf("Forêt d'Arlathann"), "Bellara"),
            Arret("Terres marécageuses d'Hossberg", listOf("Terres marécageuses d'Hossberg"), "Davrin"), Arret("Côte du Riveïn", listOf("Côte du Riveïn"), "Taash"), Arret("Chambres de la Nécropole", listOf("Chambres de la Nécropole"), "Emmrich")),
        "got" to listOf(a("Izuhara", "Izuhara"), a("Toyotama", "Toyotama"), a("Kamiagata", "Kamiagata")),
        "horizon" to listOf("Crimson Narrows", "Chainscrape", "Barren Light", "Stone's Echo", "Plainsong", "La Base", "Arrowhand", "Scalding Spear", "Camp Nowhere", "Salt Bite et Breached Rock", "Hidden Ember", "Memorial Grove", "The Bulwark et Cliffwatch", "Tide's Reach et Thornmarsh", "Legacy's Landfall").map { a(it, it) },
        "kcd2" to listOf(a("Trosky", "Trosky : quêtes secondaires", "Trosky : petites tâches"), a("Kuttenberg", "Kuttenberg : quêtes secondaires", "Kuttenberg : petites tâches")),
        "w3" to listOf(a("Blanchefleur", "Blanchefleur"), a("Velen", "Velen"), a("Novigrad et Oxenfurt", "Novigrad et Oxenfurt"), a("Skellige", "Skellige"), a("Kaer Morhen", "Kaer Morhen"), a("Toussaint", "Blood and Wine")))
    /** Une région par soirée ; ailleurs, les régions sont trop grandes pour ça. */
    fun chaqueSoir(jeu: String) = jeu == "dav"
    const val LOT = 5
    /** Remplit le sac (fonction pure, testée). [chapitre] 0 : pas de chapitres connus. */
    fun sac(jeu: String, a: Arret, l: List<Quete>, faites: Set<String>, supposees: Set<String>, chapitre: Int, trophees: List<Trophee>, coffres: List<Coffre>, pris: Set<String>, autels: List<Autel> = emptyList()): Sac {
        val ici = l.filter { it.section in a.sections }; val reste = ici.filter { it.cle !in faites }; val siennes = if (a.compagnon.isEmpty()) emptyList() else l.filter { it.section == "Compagnon : ${a.compagnon}" && it.cle !in faites && ouverte(it, chapitre) }
        val k = trophees.filter { !it.acquis }.associateBy { CorrespondanceJeu.normaliser(it.nomEn) }; val noms = (ici + siennes).map { it.cle }.toSet()
        val t = QuetesProuvees.TROPHEES[jeu].orEmpty().filter { (_, qs) -> qs.any { q -> if (q.startsWith("# ")) q.substring(2) in a.sections else CorrespondanceJeu.normaliser(q) in noms } }.keys.mapNotNull { k[CorrespondanceJeu.normaliser(it)] }; val au = autels.filter { it.region == a.nom }; val dieux = if (au.isEmpty()) null else k[CorrespondanceJeu.normaliser(Autels.TROPHEE)]
        return Sac(a, reste.filter { ouverte(it, chapitre) }.sortedByDescending { it.ratable }, reste.count { !ouverte(it, chapitre) }, ici.filter { it.cle in supposees && it.cle in faites }, siennes, t + listOfNotNull(dieux), coffres.filter { it.region == a.nom && it.cle !in pris }, au) }
    private fun ouverte(q: Quete, chapitre: Int) = chapitre == 0 || q.chapitre <= chapitre
    /** La région suivante : la plus chargée parmi celles pas encore vues ; toutes vues, on refait un tour (fonction pure, testée). Dans les autres jeux, l'ordre du jeu. */
    fun suivante(jeu: String, l: List<Sac>, vues: Set<String>, finies: Set<String>): Sac? { val r = l.filter { !it.vide && it.arret.nom !in finies }; val n = r.filter { it.arret.nom !in vues }.ifEmpty { r }; return if (chaqueSoir(jeu)) n.maxByOrNull { it.poids } else n.firstOrNull() }
    /** Un lot de la liste, différent à chaque soirée [n] (fonction pure, testée). */
    fun <T> lot(l: List<T>, n: Int): List<T> = if (l.size <= LOT) l else (0 until LOT).map { l[(Math.floorMod(n * LOT, l.size) + it) % l.size] }
    /** Les compagnons qui ouvrent le plus de ces coffres (fonction pure, testée). */
    fun emmener(l: List<Coffre>, autels: List<Autel> = emptyList()): List<Pair<String, Int>> = listOf("Bellara", "Davrin", "Harding", "Lucanis", "Neve", "Taash").map { n -> n to (l.map { it.besoin } + autels.map { it.besoin }).count { !it.startsWith("Quêtes de") && n in it } }.filter { it.second > 0 }.sortedByDescending { it.second }.take(2)
    fun pluriel(n: Int, s: String) = "$n $s" + if (n > 1) "s" else ""
    fun resume(s: Sac): String = listOfNotNull(s.quetes.size.takeIf { it > 0 }?.let { pluriel(it, "quête") }, s.trophees.size.takeIf { it > 0 }?.let { pluriel(it, "trophée") }, s.autels.size.takeIf { it > 0 }?.let { pluriel(it, "autel") }, s.coffres.size.takeIf { it > 0 }?.let { pluriel(it, "coffre") }).joinToString(", ").ifEmpty { "un tour pour vérifier" }
}

private fun MainActivity.tfP() = getSharedPreferences("trophees", Context.MODE_PRIVATE)
private fun jourDeJeu(): Long = java.time.LocalDateTime.now().minusHours(5).toLocalDate().toEpochDay()   // une soirée finit à 5 h
internal fun MainActivity.tourneeActive(jeu: String) = jeu in Tournee.ARRETS && tfP().getBoolean("tfActif", true)
private fun MainActivity.tfSet(k: String): Set<String> = tfP().getStringSet(k, null).orEmpty()
private fun MainActivity.sacs(jeu: String): List<Sac> { val l = quetesUtiles(jeu); val f = quetesFaites(jeu); val t = tropheesDe(jeu); val c = Quetes.chapitre(jeu, positionDe(jeu, t)?.pos); val co = Coffres.de(this, jeu); val au = Autels.restants(Autels.de(this, jeu), autelsFaits(), t); return Tournee.ARRETS[jeu].orEmpty().map { Tournee.sac(jeu, it, l, f, tfSet("qs_$jeu"), c, t, co, tfSet("mdCoffres"), au) } }
/** La région de la soirée ; [suivant] : le joueur en veut une autre. On n'avance que si on y a joué. */
private fun MainActivity.sacDuSoir(jeu: String, suivant: Boolean = false): Sac? { val l = sacs(jeu); val p = tfP(); val finies = tfSet("tfFinies_$jeu"); val ici = p.getString("tfIci_$jeu", null); val joue = p.getLong("tfJoue_$jeu", 0L); val nouveauJour = joue in 1L until jourDeJeu()
    val garde = l.firstOrNull { it.arret.nom == ici && ici !in finies && !it.vide }; val e = p.edit(); if (nouveauJour) e.putInt("tfN_$jeu", p.getInt("tfN_$jeu", 0) + 1).remove("tfJoue_$jeu")
    if (garde != null && !suivant && !(nouveauJour && Tournee.chaqueSoir(jeu))) { e.apply(); return garde }
    val vues = tfSet("tfVues_$jeu") + listOfNotNull(ici); val possibles = l.filter { !it.vide && it.arret.nom !in finies }.map { it.arret.nom }; val tour = possibles.isNotEmpty() && possibles.all { it in vues }; val v = if (tour) listOfNotNull(ici).filter { possibles.size > 1 }.toSet() else vues
    val s = Tournee.suivante(jeu, l, v, finies); e.putStringSet("tfVues_$jeu", v).putString("tfIci_$jeu", s?.arret?.nom).apply(); return s }

/** Le message du début de partie, à la place de la consigne ; null : pas de tournée. */
internal fun MainActivity.alerteTournee(jeu: String, nouvelle: Boolean): AlerteTrophee? { if (!tourneeActive(jeu)) return null; val s = sacDuSoir(jeu) ?: return null; if (nouvelle) tfP().edit().putLong("tfJoue_$jeu", jourDeJeu()).apply(); val n = tfP().getInt("tfN_$jeu", 0); val co = Tournee.lot(s.coffres, n); val au = Tournee.lot(s.autels, n).take(2)
    val x = listOfNotNull(Tournee.resume(s).replaceFirstChar { it.uppercase() } + ".", Tournee.lot(s.quetes, n).takeIf { it.isNotEmpty() }?.joinToString("\n") { (if (it.ratable) "⚠️ " else "📜 ") + it.nom }, s.trophees.takeIf { it.isNotEmpty() }?.joinToString("\n") { "🏆 ${SuiviDirect.nom(it).replaceFirstChar { c -> c.uppercase() }}" },
        Tournee.emmener(co.take(3), au).takeIf { it.isNotEmpty() }?.let { "🧭 Emmène ${it.joinToString(" et ") { p -> p.first }}." }, au.takeIf { it.isNotEmpty() }?.joinToString("\n") { "${Autels.titre(it)} : ${Autels.suite(it)}" }, co.take(3).takeIf { it.isNotEmpty() }?.joinToString("\n") { Coffres.ligne(it) }, positionDe(jeu, tropheesDe(jeu))?.let { JALONS[jeu]?.getOrNull(it.pos + 1)?.alerte }?.let { "🚧 $it" })
    return AlerteTrophee('M', "📮 Ce soir : ${s.arret.nom}", x.joinToString("\n\n"), null, listOfNotNull(Coffres.CARTES[s.arret.nom]?.takeIf { jeu == "dav" && (s.coffres.isNotEmpty() || au.isNotEmpty()) }?.let { "🗺️ La carte" to it })) }

/** 5.28 : pour la carte « Ce soir ». */
internal fun MainActivity.resumeTournee(jeu: String): ResumeSoir? { if (!tourneeActive(jeu)) return null; val s = sacDuSoir(jeu) ?: return null; return ResumeSoir("📮 ${s.arret.nom}", listOfNotNull(Tournee.resume(s).replaceFirstChar { it.uppercase() }, s.quetes.firstOrNull()?.let { (if (it.ratable) "⚠️ " else "📜 ") + it.nom }, s.trophees.firstOrNull()?.let { "🏆 ${SuiviDirect.nom(it).replaceFirstChar { c -> c.uppercase() }}" })) }
internal fun MainActivity.carteTournee(jeu: String): View? { if (jeu !in Tournee.ARRETS) return null; val v = arrayListOf<View>(title("📮 La tournée du facteur").apply { tag = "fixe" }); val p = tfP(); val finies = tfSet("tfFinies_$jeu")
    if (tourneeActive(jeu)) { val s = sacDuSoir(jeu)
        if (s == null) v.add(body("Toutes les régions sont finies, bravo !")) else { val n = p.getInt("tfN_$jeu", 0); val co = Tournee.lot(s.coffres, n); val qs = Tournee.lot(s.quetes, n)
            v.add(label(if (Tournee.chaqueSoir(jeu)) "Ce soir" else "En ce moment")); v.add(texte(s.arret.nom, 22f, ACCENT, true)); v.add(texte(Tournee.resume(s).replaceFirstChar { it.uppercase() }, 15f, TEXT))
            for (q in qs) v.add(texte((if (q.ratable) "⚠️ " else "📜 ") + q.nom, 16f, TEXT, true).apply { setPadding(0, dp(8), 0, 0) }); if (s.quetes.size > qs.size) v.add(body("Et ${s.quetes.size - qs.size} de plus dans cette région."))
            for (t in s.trophees) v.add(texte("🏆 ${SuiviDirect.nom(t).replaceFirstChar { it.uppercase() }}", 16f, ACCENT).apply { setPadding(0, dp(8), 0, dp(4)); setOnClickListener { Trophees.jeu = jeu; ouvrirTrophee(t) } })
            val au = Tournee.lot(s.autels, n); for ((nom, k) in Tournee.emmener(co, au)) v.add(texte("🧭 Emmène $nom : utile $k fois", 15f, ACCENT).apply { setPadding(0, dp(8), 0, 0) })
            if (au.isNotEmpty()) { v.add(label("Autels — touche ceux que tu as faits")); for (x in au) { fun nom(fait: Boolean): String { return (if (fait) "☑  " else "") + Autels.titre(x) }
                v.add(texte(nom(false), 16f, TEXT, true).apply { setPadding(0, dp(10), 0, 0); setOnClickListener { val fait = x.cle !in autelsFaits(); cocherAutel(x, fait); text = nom(fait); setTextColor(if (fait) MUTED else TEXT) } }); v.add(texte(Autels.suite(x), 14f, MUTED)) }
                if (s.autels.size > au.size) v.add(body("Et ${s.autels.size - au.size} de plus dans cette région.")); v.add(body("🐺 un point de compétence, ❤️ de la vie en plus.")) }
            if (co.isNotEmpty()) { v.add(label("Coffres")); for (c in co) v.add(texte(Coffres.ligne(c), 15f, TEXT).apply { setPadding(0, dp(7), 0, dp(7)) }); v.add(button("🗺️ La carte et les images") { ouvrirCarte(s.arret.nom) }) }
            if (s.siennes.isNotEmpty()) { v.add(label("Avant de partir, passe voir ${s.arret.compagnon}")); v.add(body(s.siennes.take(Tournee.LOT).joinToString(" · ") { it.nom } + ". Ses quêtes peuvent mener ailleurs.").apply { maxLines = 6 }) }
            if (s.aVerifier.isNotEmpty()) { v.add(label("Je les crois finies : regarde en passant")); v.add(body(s.aVerifier.joinToString(" · ") { it.nom }).apply { maxLines = 8 }) }
            if (s.plusTard > 0) v.add(body("${Tournee.pluriel(s.plusTard, "quête")} de cette région s'ouvre${if (s.plusTard > 1) "nt" else ""} plus tard."))
            v.add(button("Une autre région") { sacDuSoir(jeu, true); rebuildKeepScroll() })
            v.add(button("C'est fini ici") { dialogue().setTitle("${s.arret.nom} : tout est fini ?").setMessage(if (s.quetes.isEmpty()) "Je ne te proposerai plus cette région." else "Je coche aussi : ${s.quetes.joinToString(", ") { it.nom }}.").setPositiveButton("Oui") { _, _ -> if (s.quetes.isNotEmpty()) cocherQuetes(jeu, s.quetes, true); p.edit().putStringSet("tfFinies_$jeu", finies + s.arret.nom).apply(); sacDuSoir(jeu, true); rebuildKeepScroll() }.setNegativeButton("Pas encore", null).show() }) }
        if (finies.isNotEmpty()) v.add(button("Rouvrir une région finie (${finies.size})") { val f = finies.toList(); dialogue().setTitle("Laquelle ?").setItems(f.toTypedArray()) { _, i -> p.edit().putStringSet("tfFinies_$jeu", finies - f[i]).apply(); rebuildKeepScroll() }.show() }) }
    v.add(switchRow("Me préparer une tournée", p.getBoolean("tfActif", true)) { c -> p.edit().putBoolean("tfActif", c).apply(); rebuildKeepScroll() }); return card(*v.toTypedArray()) }
