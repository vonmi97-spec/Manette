package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 5.16 : les quêtes secondaires des sept jeux d'aventure, à cocher (assets/quetes/<jeu>.txt). Une ligne : nom français|nom anglais|chapitre|note ; « # » : une section ; une note qui commence par « ! » : ratable ou à faire à temps.
 * Relevées le 23/12/2026 : dragonageunivers.fr, game-maps.com et Push Square (Dragon Age) ; ActuGaming, GamerGirl et knowll.com (Ghost of Tsushima, sans l'île d'Iki) ; PowerPyx (Cyberpunk 2077, Horizon, Kingdom Come 2) ;
 * Twinfinite et Game8 (Star Wars Outlaws) ; ConsolePulse, Fextralife et GamesRadar (The Witcher 3). Le compte PlayStation ne dit pas quelles quêtes sont finies : le joueur coche, ou l'appli les reconnaît sur une photo.
 */
internal const val ONGLET_QUETES = 28
internal class Quete(val section: String, val fr: String, val en: String, val chapitre: Int, val note: String, val ratable: Boolean) { val nom: String get() = fr.ifEmpty { en }; val cle: String get() = CorrespondanceJeu.normaliser(en.ifEmpty { fr }) }

internal object Quetes {
    val JEUX = listOf("dav", "got", "cp2077", "horizon", "swo", "kcd2", "w3")
    /** Lit une liste (fonction pure, testée). */
    fun lire(texte: String): List<Quete> { var s = ""; return texte.lineSequence().mapNotNull { l -> if (l.startsWith("# ")) { s = l.substring(2).trim(); null } else { val p = l.split("|"); if (p.size != 4 || p[0].isEmpty() && p[1].isEmpty()) null else Quete(s, p[0].trim(), p[1].trim(), p[2].trim().toIntOrNull() ?: 0, p[3].trim().removePrefix("!"), p[3].trim().startsWith("!")) } }.toList() }
    private val listes = HashMap<String, List<Quete>>()
    fun de(c: Context, jeu: String): List<Quete> = synchronized(listes) { listes.getOrPut(jeu) { try { lire(c.assets.open("quetes/$jeu.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }) } catch (_: Throwable) { emptyList() } } }
    /** Quêtes dont le nom est écrit sur la photo (fonction pure, testée). Les noms très courts ne comptent pas : ils se confondent avec les menus. */
    fun surPhoto(l: List<Quete>, lignes: List<String>): List<Quete> { val t = lignes + lignes.zipWithNext { a, b -> "$a $b" }; return l.filter { q -> listOf(q.fr, q.en).any { n -> CorrespondanceJeu.normaliser(n).length >= 8 && t.any { PhotoJeu.estNom(it, n) } } } }
    /** 0 à faire, 1 toutes, 2 ratables (fonction pure, testée). */
    fun filtrer(l: List<Quete>, faites: Set<String>, f: Int): List<Quete> = when (f) { 0 -> l.filter { it.cle !in faites }; 2 -> l.filter { it.ratable }; else -> l }
    var jeu: String? = null; var filtre = 0
}
private fun MainActivity.quP() = getSharedPreferences("trophees", Context.MODE_PRIVATE)
internal fun MainActivity.quetesFaites(jeu: String): Set<String> = quP().getStringSet("q_$jeu", null).orEmpty()
/** Une quête décochée à la main n'est plus jamais cochée toute seule (« qn_ »). */
internal fun MainActivity.cocherQuetes(jeu: String, l: List<Quete>, oui: Boolean) { val f = quetesFaites(jeu); val k = l.map { it.cle }.toSet(); val non = quP().getStringSet("qn_$jeu", null).orEmpty(); quP().edit().putStringSet("q_$jeu", if (oui) f + k else f - k).putStringSet("qn_$jeu", if (oui) non - k else non + k).apply(); if (oui) completerQuetes(jeu) }
/** Coche ce qui est prouvé : trophée gagné, ou quête suivante déjà faite. Rend les nouvelles. */
internal fun MainActivity.completerQuetes(jeu: String): List<Quete> { if (jeu !in Quetes.JEUX) return emptyList(); val l = Quetes.de(this, jeu); val f = quetesFaites(jeu); val non = quP().getStringSet("qn_$jeu", null).orEmpty()
    val n = QuetesProuvees.deduire(jeu, l, f, lus(jeu).orEmpty().filter { it.acquis }.map { it.nomEn }).filter { it !in non }.toSet(); if (n.isEmpty()) return emptyList()
    quP().edit().putStringSet("q_$jeu", f + n).putStringSet("qa_$jeu", quP().getStringSet("qa_$jeu", null).orEmpty() + n).apply(); val r = l.filter { it.cle in n }; noterJournal("Quêtes", "cochées toutes seules", "$jeu : ${r.joinToString(", ") { it.nom }.take(200)}", false); return r }
internal fun MainActivity.ouvrirQuetes(jeu: String) { Quetes.jeu = jeu; showTab(ONGLET_QUETES) }
internal fun MainActivity.avanceQuetes(jeu: String): String { val l = Quetes.de(this, jeu); val f = quetesFaites(jeu); return "${l.count { it.cle in f }} sur ${l.size}" }

internal fun MainActivity.buildQuetes() {
    for (j in Quetes.JEUX) if (j == (Quetes.jeu ?: j)) completerQuetes(j)   // 5.17
    val x = Quetes; val jeu = x.jeu?.takeIf { it in x.JEUX } ?: JEUX_REGLAGE.firstOrNull { it.id in x.JEUX && jeuReglageActif(it, 0) }?.id ?: "dav"; val g = JEUX_REGLAGE.first { it.id == jeu }; val l = x.de(this, jeu); val f = quetesFaites(jeu)
    val pos = positionDe(jeu, tropheesDe(jeu))?.pos ?: -1; val chapitre = if (jeu == "dav") pos + 2 else 0
    val compte = texte("${l.count { it.cle in f }} sur ${l.size}", 26f, ACCENT, true); val v = arrayListOf<View>(title("📜 ${g.emoji} ${g.nom}").apply { tag = "fixe" }, compte, body("Touche une quête quand elle est finie. Ton compte PlayStation ne me dit pas lesquelles le sont." + (if (jeu == "got") " L'île d'Iki n'y est pas encore." else "") + if (l.any { it.fr.isEmpty() }) " Les noms que je n'ai pas en français sont en anglais." else "").apply { maxLines = 7 })
    val presse = l.filter { it.ratable && it.cle !in f }; if (presse.isNotEmpty() && x.filtre != 2) v.add(texte("⚠️ ${presse.size} à faire à temps", 15f, CouleursSections.ALERTE, true).apply { setPadding(0, dp(6), 0, dp(6)); setOnClickListener { x.filtre = 2; rebuildKeepScroll() } })
    val seules = quP().getStringSet("qa_$jeu", null).orEmpty().filter { it in f }.toSet(); if (seules.isNotEmpty()) v.add(texte("✨ ${seules.size} cochée${if (seules.size > 1) "s" else ""} toute${if (seules.size > 1) "s" else ""} seule${if (seules.size > 1) "s" else ""}, grâce à tes trophées et aux séries. Décoche si je me trompe.", 15f, ACCENT))
    v.add(button("Un autre jeu") { dialogue().setTitle("Quel jeu ?").setItems(x.JEUX.map { j -> JEUX_REGLAGE.first { it.id == j }.let { "${it.emoji} ${it.nom} — ${avanceQuetes(j)}" } }.toTypedArray()) { _, i -> x.jeu = x.JEUX[i]; showTab(ONGLET_QUETES) }.show() })
    v.add(button("📷 Cocher avec mes photos") { choisirPhotoJeu() }); v.add(button("🏆 Ses trophées") { Trophees.jeu = jeu; Trophees.ouvert = null; showTab(ONGLET_TROPHEES) }); content.addView(card(*v.toTypedArray()))
    content.addView(carteSuiviDirect(jeu, true))   // 5.18
    content.addView(chipRow(listOf("À faire", "Toutes", "À temps"), x.filtre, ACCENT2) { i -> x.filtre = i; rebuildKeepScroll() })
    val m = x.filtrer(l, f, x.filtre); if (m.isEmpty()) content.addView(card(body(if (x.filtre == 2) "Aucune quête à faire à temps connue dans ce jeu." else "Tout est coché, bravo !")))
    for ((s, qs) in m.groupBy { it.section }) { val w = arrayListOf<View>(title(s))
        for (q in qs) { fun ligne(fait: Boolean) = (if (fait) "☑  " else "☐  ") + (if (q.ratable && !fait) "⚠️ " else "") + q.nom
            val d = listOf(if (chapitre > 0 && q.chapitre > chapitre) "S'ouvre au chapitre ${q.chapitre}." else "", q.note, if (q.fr.isNotEmpty() && q.en.isNotEmpty()) "En anglais : ${q.en}." else "").filter { it.isNotEmpty() }.joinToString(" ")
            w.add(texte(ligne(q.cle in f), 16f, if (q.cle in f) MUTED else TEXT, true).apply { setPadding(0, dp(12), 0, if (d.isEmpty()) dp(12) else 0); setOnClickListener { val fait = q.cle !in quetesFaites(jeu); cocherQuetes(jeu, listOf(q), fait); text = ligne(fait); setTextColor(if (fait) MUTED else TEXT); compte.text = avanceQuetes(jeu) } })   // sur place : l'écran ne saute pas
            if (d.isNotEmpty()) w.add(texte(d, 13f, MUTED).apply { setPadding(dp(28), 0, 0, dp(8)) }) }
        content.addView(card(*w.toTypedArray())) }
}
