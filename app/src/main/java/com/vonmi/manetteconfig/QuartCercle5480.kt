package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 5.48 : quarts de cercle plus faciles au stick droit tant que L2 ou R2 est tenue (coupé par défaut, un choix par jeu).
 * Mesuré sur 294 arcs de ses enregistrements : au milieu du geste, le pouce redescend à 55 % de course (médiane). Avec sa caméra de Dragon Age, 10 % des arcs restent au bord du début à la fin ;
 * calculé avec cette courbe : 46 % (le geste passe 88 % de son temps au bord au lieu de 50 %). La forme ajoute de la force en diagonale.
 * 5.52 : R2 lâchée en courant, le retour visait une règle que l'évolution du pack avait retirée : rien ne partait et le stick droit restait en quart de cercle. Le retour vise maintenant la base du pack
 * (ou la règle de la gâchette encore tenue), une fois les autres règles du lâcher passées, et l'évolution ne peut plus couper les quarts de cercle.
 */
internal object QuartCercle {
    /** F1 : le stick droit passe les rapports, on n'y touche pas. */
    val JEUX = JEUX_REGLAGE.map { it.id }.filter { it != "f1" }
    val FORMES = listOf("Normales (rond)", "Plus fortes (carré arrondi)", "Au maximum (carré)")
    const val FORME = 1
    fun regle(jeu: String, forme: Int) = "$jeu:tq_quart${forme.coerceIn(0, 2)}"
    fun est(id: String?) = id != null && id.contains(":tq_quart")
    /** [choix] : 1 = L2, 2 = R2, 3 = les deux (fonction pure, testée). */
    fun actif(choix: Int, l2: Boolean, r2: Boolean) = (choix and 1 != 0 && l2) || (choix and 2 != 0 && r2)
    /** Où revenir : la règle de la gâchette encore tenue, la base du pack, le réglage d'avant, celui du jeu (fonction pure, testée). */
    fun retour(tenue: String?, base: String?, avant: String?, jeu: String?): String? = listOf(tenue, base, avant, jeu).firstOrNull { it != null && !est(it) }
    var avant: String? = null; var enPlace = false; var jeton = 0
    /** 12.8 : gardé 8 s après le lâcher : R2 est souvent reprise avant, et le stick droit changeait deux fois par appui (108 écritures sur 337 en 9 min). */
    const val GARDE_MS = 8000L
}
/** À fond dès 55 % de course ; le centre reste doux pour ne pas partir tout seul. */
internal val COURBE_QUART = CourbeParPoints(0f to 0f, 0.1f to 0.05f, 0.2f to 0.18f, 0.3f to 0.42f, 0.4f to 0.74f, 0.5f to 0.96f, 0.55f to 1f, 1f to 1f)

internal fun reglagesQuartCercle(): List<ReglageStick> = QuartCercle.JEUX.flatMap { j -> (0..2).map { f -> val id = QuartCercle.regle(j, f)
    ReglageStick(j, 1, id.substringAfter(":"), "Technique — Quart de cercle, diagonales ${listOf("normales", "plus fortes", "au maximum")[f]}", "reactif", ajuste = -placeObjectif("reactif"), regles = List(3) { id }, formes = listOf(Curve.QUART_NET), explicite = true, forme = f) } }

private fun MainActivity.qcP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun MainActivity.quartJeu(): String? = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, scufProfile) }?.id?.takeIf { it in QuartCercle.JEUX }
/** Le réglage à garder tant que la gâchette choisie est tenue, sinon null. */
internal fun MainActivity.quartTenu(): String? { if (!gachetteTenue[0] && !gachetteTenue[1] || modePrudent()) return null; val j = quartJeu() ?: return null; return if (QuartCercle.actif(qcP().getInt("quart_$j", 0), gachetteTenue[0], gachetteTenue[1])) QuartCercle.regle(j, qcP().getInt("quartDiag_$j", QuartCercle.FORME)) else null }
internal fun MainActivity.quartAppui() { val r = quartTenu() ?: return; val x = QuartCercle; x.jeton++; if (x.enPlace && x.est(qcP().getString("valeurStick_${scufProfile}_1", null)) && qcP().getString("valeurStick_${scufProfile}_1", null) == r) return   // 12.8 : encore en place, rien à écrire
    if (!x.enPlace) { x.enPlace = true; x.avant = qcP().getString("valeurStick_${scufProfile}_1", null)?.takeIf { !x.est(it) } }; demanderStick(1, r, "quarts de cercle") }
/** Gâchette lâchée : le stick droit reprend son réglage. */
internal fun MainActivity.quartLache(essai: Int = 0) { val x = QuartCercle; val j = if (essai == 0) ++x.jeton else x.jeton; main.postDelayed({ if (j != x.jeton || !x.enPlace || quartTenu() != null) return@postDelayed
    if ((coupEnCours() || stickAmplitude[1] > 0.2f) && essai < 10) { quartLache(essai + 1); return@postDelayed }
    val p = qcP(); val pr = scufProfile; val autre = (0..1).firstOrNull { gachetteTenue[it] }; x.enPlace = false
    if (!x.est(p.getString("valeurStick_${pr}_1", null))) return@postDelayed   // une autre technique a déjà pris la place
    val r = QuartCercle.retour(autre?.let { p.getString("sTient_${pr}_${it}_1", null) }, p.getString("sRetour_${pr}_1", null), x.avant, quartJeu()?.let { "$it:base" }) ?: return@postDelayed
    demanderStick(1, r, "fin des quarts de cercle") }, if (essai == 0) x.GARDE_MS else 300L) }

internal fun MainActivity.carteQuartCercle(): View { val t = title("🌀 Quarts de cercle plus faciles").apply { tag = "fixe" }; val j = quartJeu(); val g = JEUX_REGLAGE.firstOrNull { it.id == j } ?: return card(t, body("Choisis d'abord ton jeu sur l'écran Jouer. Pas prévu pour F1."))
    val c = qcP().getInt("quart_$j", 0); fun garder(cle: String, v: Int) { if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2 d'abord"); rebuildKeepScroll(); return }; qcP().edit().putInt(cle, v).apply(); rebuildKeepScroll() }
    val v = arrayListOf<View>(t, body("${g.emoji} ${g.nom}. Gâchette tenue, le stick droit va au bord dès la moitié de sa course : le geste reste plein même si ton pouce coupe un peu le virage. C'est toi qui fais le mouvement.").apply { maxLines = 7 },
        switchRow("Avec L2 tenue", c and 1 != 0) { on -> garder("quart_$j", if (on) c or 1 else c and 2) }, switchRow("Avec R2 tenue", c and 2 != 0) { on -> garder("quart_$j", if (on) c or 2 else c and 1) })
    if (c != 0) { val d = qcP().getInt("quartDiag_$j", QuartCercle.FORME).coerceIn(0, 2); v.add(label("Force des diagonales")); v.add(spinner(QuartCercle.FORMES, d) { k -> if (k != d) garder("quartDiag_$j", k) })
        v.add(body(if (j == "nba2k26") "Avec L2, ça remplace le réglage de tes tirs au poste. Si tu en rates plus, coupe L2." else "La caméra ou la visée est plus vive tant que tu tiens la gâchette.").apply { maxLines = 4 }) }
    return card(*v.toTypedArray()) }
