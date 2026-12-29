package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 23.2 : « ⭐ Mon réglage », ses deux trouvailles réunies : les demi-courses et les vitesses, avec sa fermeté (déjà la même partout). « Avec les fermetés c'est top. »
 * La demi-course resserre la fermeté au lieu de l'enlever : presque rien au début, puis toute la force d'un coup au milieu.
 * Un appui copie celles du jeu en cours dans les autres. La F1 seulement s'il le demande, et jamais son volant ; la visée garde sa vitesse, sauf s'il le demande. Tout ce qui est remplacé est gardé : on peut revenir en arrière.
 */
internal object MonReglage { const val AVANT = "monReglageAvant"
    class Valeur(val nombre: Int?, val oui: Boolean?)
    private fun parts(jeu: String) = if (jeu == "f1") listOf(1, 2, 3) to listOf(0, 1, 3) else (0..3).toList() to (0..3).toList()
    /** Ce qu'il faut écrire dans [jeu] pour faire comme la source ; F1 : rien sur le stick gauche (fonction pure, testée). */
    fun copie(jeu: String, vitesses: List<Int>, demis: List<Boolean>, visee: Int?): Map<String, Valeur> { val (v, d) = parts(jeu); val m = LinkedHashMap<String, Valeur>()
        for (i in v) m[Vitesses.cle(jeu, i)] = Valeur(vitesses[i], null); for (s in d) m[DemiCourse.cle(jeu, s)] = Valeur(null, demis[s])
        if (visee != null && jeu in TripleCamera.VISEE) { m[ViseeSeule.CLE + jeu] = Valeur(visee, null); m["viseeAuto_$jeu"] = Valeur(null, false) }; return m }
    /** Les jeux qui reçoivent la copie (fonction pure, testée). */
    fun cibles(source: String, f1: Boolean): List<String> = JEUX_REGLAGE.map { it.id }.filter { it != source && (f1 || it != "f1") }
    fun ecrire(m: Map<String, Any?>): String = m.entries.joinToString(";") { (k, v) -> "$k=" + when (v) { is Int -> "n$v"; is Boolean -> if (v) "o" else "x"; else -> "-" } }
    /** Relit la sauvegarde ; une clé sans valeur est à effacer (fonction pure, testée). */
    fun lire(s: String): Map<String, Any?> = s.split(";").mapNotNull { e -> val k = e.substringBefore("=", ""); val v = e.substringAfter("=", ""); if (k.isEmpty()) null else if (v == "-") k to null else if (v == "o") k to true else if (v == "x") k to false else v.removePrefix("n").toIntOrNull()?.let { k to it } }.toMap() }
private fun MainActivity.mrP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun MainActivity.recette(jeu: String): String { val d = (0..3).filter { DemiCourse.agit(jeu, it) }.joinToString(", ") { DemiCourse.NOMS[it] }
    return "Demi-course : ${d.ifEmpty { "aucune" }}\nVitesses : gauche ${Vitesses.numero(Vitesses.de(jeu, 0))}, ${Vitesses.nom(jeu, 3).lowercase()} ${Vitesses.numero(Vitesses.de(jeu, 3))}, L2 ${Vitesses.numero(Vitesses.de(jeu, 1))}, R2 ${Vitesses.numero(Vitesses.de(jeu, 2))}" }
internal fun MainActivity.ligneMonReglage(jeu: String): View = ligne("⭐", "Mon réglage", recette(jeu) + "\nTouche pour le copier dans tes autres jeux") { ouvrirMonReglage(jeu) }
private fun MainActivity.ouvrirMonReglage(jeu: String) { if (jeu == "f1") { toast("Choisis d'abord un autre jeu : la F1 a son réglage à part"); return }
    val visee = jeu in TripleCamera.VISEE; val l = ArrayList<Pair<String, () -> Unit>>()
    l.add("Copier dans tous mes jeux\nsauf la F1 ; chaque jeu garde sa vitesse de visée" to { copierReglage(jeu, false, false) })
    if (visee) l.add("Copier avec ma vitesse de visée\nla ${ViseeSeule.cran(jeu).coerceAtLeast(0) + 1} partout, sauf la F1" to { copierReglage(jeu, false, true) })
    l.add("Copier dans la F1 aussi\nses gâchettes et sa caméra, jamais son volant" to { copierReglage(jeu, true, false) })
    if (mrP().contains(MonReglage.AVANT)) l.add("↩ Revenir en arrière\nremet tes jeux comme avant la dernière copie" to { annulerCopie() })
    dialogue().setTitle("⭐ Mon réglage").setItems(l.map { it.first }.toTypedArray()) { _, i -> l[i].second() }.setNegativeButton("Fermer", null).show() }
private fun MainActivity.reglageLibre(): Boolean { if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return false }; if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2, puis recommence"); return false }; return true }
private fun MainActivity.copierReglage(jeu: String, f1: Boolean, visee: Boolean) { if (!reglageLibre()) return; val x = MonReglage; val cibles = x.cibles(jeu, f1); val p = mrP(); val tout = p.all; val avant = LinkedHashMap<String, Any?>(); val e = p.edit()
    for (c in cibles) for ((k, v) in x.copie(c, (0..3).map { Vitesses.de(jeu, it) }, (0..3).map { DemiCourse.agit(jeu, it) }, if (visee) ViseeSeule.cran(jeu).coerceAtLeast(0) else null)) { avant[k] = tout[k]; if (v.nombre != null) e.putInt(k, v.nombre) else e.putBoolean(k, v.oui == true) }
    e.putString(x.AVANT, x.ecrire(avant)).apply(); relireReglages(); noterJournal("Réglage", "mon réglage copié", "de $jeu vers ${cibles.joinToString(", ")}${if (visee) ", visée comprise" else ""}", false); toast("⭐ Copié dans ${cibles.size} jeux"); rebuildKeepScroll() }
private fun MainActivity.annulerCopie() { if (!reglageLibre()) return; val x = MonReglage; val s = mrP().getString(x.AVANT, null) ?: return; val e = mrP().edit()
    for ((k, v) in x.lire(s)) when (v) { is Int -> e.putInt(k, v); is Boolean -> e.putBoolean(k, v); else -> e.remove(k) }
    e.remove(x.AVANT).apply(); relireReglages(); noterJournal("Réglage", "mon réglage", "remis comme avant la copie", false); toast("Tes jeux sont comme avant"); rebuildKeepScroll() }
/** Relit tout, et réécrit la manette si le jeu en cours a changé. */
internal fun MainActivity.relireReglages() { lireViseeSeule(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L) }
