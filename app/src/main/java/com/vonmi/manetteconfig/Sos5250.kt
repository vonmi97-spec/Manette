package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 5.25 : le bouton SOS. Bloqué dans un jeu d'aventure, le joueur fait une capture avec le bouton Créer, le nom de la quête à l'écran. Le scan des captures (5.21) la lit, et l'aide part sur le téléphone : ce que l'appli sait de la quête,
 * et deux recherches, soluce et images, ouvertes dans le navigateur seulement si le joueur touche le bouton. Une capture sans nom de quête reste sans réponse : on prend aussi des photos pour le plaisir.
 */
internal class AideSos(val jeu: String, val titre: String, val texte: String, val liens: List<Pair<String, String>>)

internal object Sos {
    /** Plus vieille que ça, une capture n'est plus un appel à l'aide. */
    const val FRAICHE_MS = 30 * 60_000L
    fun recherche(nomJeu: String, quete: String, images: Boolean) = "https://www.google.com/search?q=" + java.net.URLEncoder.encode("$nomJeu $quete soluce", "UTF-8") + if (images) "&udm=2" else ""
    /** Nom de la quête, et la quête secondaire si c'en est une ; null : rien à aider (fonction pure, testée). Une ou deux quêtes secondaires à l'écran : c'est celle qui est suivie ; davantage : c'est la liste du journal, la principale compte. */
    fun quelle(l: LecturePhoto): Triple<String, String, Quete?>? { val s = l.secondaires; if (l.finies.isNotEmpty() && s.isEmpty() && l.quete == null) return null
        if (s.size in 1..2) return Triple(s[0].nom, s[0].en, s[0]); l.annexes.firstOrNull()?.let { return Triple(it.fr, it.en, s.firstOrNull { q -> q.en == it.en }) }; l.quete?.let { return Triple(it.fr, it.en, null) }; return s.firstOrNull()?.let { Triple(it.nom, it.en, it) } }
    /** Trophées qui demandent cette quête (nom anglais) (fonction pure, testée). */
    fun trophees(jeu: String, q: Quete?, en: String): List<String> = QuetesProuvees.TROPHEES[jeu].orEmpty().filter { (_, l) -> l.any { if (it.startsWith("# ")) it.substring(2) == q?.section else CorrespondanceJeu.normaliser(it) == CorrespondanceJeu.normaliser(en) } }.keys.toList()
    /** Le message (fonction pure, testée). [etape] : prochaine étape du trophée lié. */
    fun aide(jeu: String, nomJeu: String, l: LecturePhoto, etape: (String) -> String?): AideSos? { val (nom, en, q) = quelle(l) ?: return null; val t = trophees(jeu, q, en)
        val lignes = listOfNotNull(q?.section?.let { "📍 $it" }, q?.note?.takeIf { it.isNotEmpty() }?.let { (if (q.ratable) "⚠️ " else "") + it }, t.firstNotNullOfOrNull { n -> etape(n) }, "Touche « Soluce » ou « Images » pour voir comment faire.")
        return AideSos(jeu, "🆘 $nom", lignes.joinToString("\n"), listOf("📖 Soluce" to recherche(nomJeu, nom, false), "🖼️ Images" to recherche(nomJeu, nom, true))) }
    var derniere: AideSos? = null; var derniereA = 0L
}
private fun MainActivity.soP() = getSharedPreferences("trophees", Context.MODE_PRIVATE)
internal fun MainActivity.sosActif() = soP().getBoolean("sosActif", true)
/** Après un scan : la capture la plus récente, si elle est fraîche. */
internal fun MainActivity.repondreSos(l: List<Triple<String, LecturePhoto, Long>>) { if (!sosActif()) return; val t = System.currentTimeMillis()
    for ((jeu, x, date) in l.filter { it.first in Quetes.JEUX && t - it.third in -300_000L..Sos.FRAICHE_MS }.sortedByDescending { it.third }) { val a = Sos.aide(jeu, JEUX_REGLAGE.first { it.id == jeu }.nom, x) { n -> tropheesDe(jeu).firstOrNull { CorrespondanceJeu.normaliser(it.nomEn) == CorrespondanceJeu.normaliser(n) && !it.acquis }?.let { tr -> "🏆 ${SuiviDirect.nom(tr).replaceFirstChar { it.uppercase() }}" + (prochaineEtape(jeu, tr)?.let { "\n$it" } ?: "") } } ?: continue
        Sos.derniere = a; Sos.derniereA = t; notifierTrophee(jeu, AlerteTrophee('H', a.titre, a.texte, null, a.liens)); if (currentTab == ONGLET_QUETES || currentTab == ONGLET_SOIR) rebuildKeepScroll(); return } }
internal fun MainActivity.carteSos(jeu: String): View? { if (jeu !in Quetes.JEUX || jetonsGardes() == null) return null
    val v = arrayListOf<View>(title("🆘 Bouton SOS").apply { tag = "fixe" }, body("Bloqué ? Laisse le nom de la quête à l'écran et fais une capture avec le bouton Créer. L'aide arrive ici en quelques minutes.").apply { maxLines = 5 }); val a = Sos.derniere?.takeIf { it.jeu == jeu && System.currentTimeMillis() - Sos.derniereA < 6 * 3600_000L }
    if (a != null) { v.add(texte(a.titre, 17f, ACCENT, true)); v.add(texte(a.texte, 15f, TEXT)); for ((n, u) in a.liens) v.add(button(n) { try { startActivity(lienCarte(u)) } catch (_: Throwable) { toast("Aucun navigateur ne s'ouvre") } }) }
    if (sosActif()) v.add(button(if (ScanPsn.enCours) "Je regarde…" else "J'ai fait une capture : regarde") { scannerCaptures(true) })
    v.add(switchRow("M'aider quand je fais une capture", sosActif()) { c -> soP().edit().putBoolean("sosActif", c).apply(); rebuildKeepScroll() }); return card(*v.toTypedArray()) }
