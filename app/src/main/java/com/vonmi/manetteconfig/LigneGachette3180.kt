package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 31.8 : « est-ce qu'on peut faire la même chose pour les gâchettes », puis « on teste ». Les 8 lignes souris, sur L2 et sur R2, jeu par jeu, éteintes au départ.
 * Il a été prévenu : une gâchette dit surtout oui ou non, et toute la force à 90 % de course arrive 50 à 60 ms après une course courte. Utile surtout là où la gâchette se dose.
 * Une seule courbe, toujours la même : rien ne s'écrit en jouant. Elle remplace, sur cette gâchette, le déclic, la vitesse et les techniques. Interrupteur au dos sur court : elle n'agit pas.
 */
internal object LigneGachette { const val CLIC = -1; val choix = java.util.concurrent.ConcurrentHashMap<String, Int>()
    fun cle(jeu: String, side: Int) = "ligneGachette3180_${jeu}_$side"
    fun de(jeu: String?, side: Int) = jeu?.let { choix[cle(it, side)] } ?: CLIC
    fun agit(jeu: String?, side: Int) = de(jeu, side) in 0..7
    /** Les mêmes huit que les sticks, sans anneau (fonction testée). */
    fun courbe(l: Int): List<Pair<Int, Int>> = if (l < 4) ViseeSouple.longueur(l) else SourisStick.visee(0, SourisStick.FORCES[(l - 4).coerceIn(0, 3)])
    fun nom(l: Int) = if (l !in 0..7) "Clic" else SourisStick.nomLigne(l)
    fun aide(l: Int) = if (l !in 0..7) "Ton réglage d'avant, inchangé" else if (l < 4) ViseeSouple.LIGNES[l].let { "Très doux jusqu'à ${it.first} %, toute la force à ${it.second} %" } else if (l == 7) "La force suit ton doigt, toute la force à 77 %" else "${SourisStick.FORCES[l - 4]} % au plus, toute la force tout au fond" }
private fun MainActivity.lgP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireLigneGachette() { val x = LigneGachette; x.choix.clear(); for (g in JEUX_REGLAGE) for (s in 0..1) lgP().getInt(x.cle(g.id, s), x.CLIC).let { if (it in 0..7) x.choix[x.cle(g.id, s)] = it } }
private fun MainActivity.choisirLigneGachette(jeu: String, side: Int) { val x = LigneGachette; val nom = if (side == 0) "L2" else "R2"
    dialogue().setTitle("Ligne de $nom").setSingleChoiceItems(Array(9) { "${x.nom(it - 1)}\n${x.aide(it - 1)}" }, x.de(jeu, side) + 1) { d, k -> val n = k - 1; d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }; if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2, puis recommence"); return@setSingleChoiceItems }; if (n == x.de(jeu, side)) return@setSingleChoiceItems
        if (n < 0) { x.choix.remove(x.cle(jeu, side)); lgP().edit().remove(x.cle(jeu, side)).apply() } else { x.choix[x.cle(jeu, side)] = n; lgP().edit().putInt(x.cle(jeu, side), n).apply() }
        oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L); noterJournal(nom, "ligne souris, choisie", x.nom(n), false); toast("$nom : ${x.nom(n)}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
/** Dans Jouer, pour tous les jeux. */
internal fun MainActivity.carteLigneGachette(g: JeuReglage): View { val x = LigneGachette; val v = arrayListOf<View>(title("🖱️ Lignes des gâchettes"), body("« Clic » garde ton réglage d'avant : le plus rapide. Une ligne permet de doser, mais l'action arrive un peu plus tard"))
    for (s in 0..1) { val n = x.de(g.id, s); v.add(ligne("🎚️", "${if (s == 0) "L2" else "R2"} : ${x.nom(n)}", x.aide(n) + (if (n >= 0 && !gachetteEstLongue(s)) "\n⚠ N'agit pas : l'interrupteur au dos est sur court" else "")) { choisirLigneGachette(g.id, s) }) }
    return card(*v.toTypedArray()) }
