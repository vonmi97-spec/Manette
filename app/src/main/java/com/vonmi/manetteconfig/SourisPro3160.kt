package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 31.6 : « trouve la meilleure souris gaming et prends les réglages ». Les joueurs pros règlent leur souris pareil : vitesse lente, aucune accélération, réponse immédiate. L'appli savait déjà faire les trois, dans quatre cartes différentes :
 * un seul bouton les pose dans tous les jeux, et un autre remet exactement ce qu'il avait avant. Rien n'est écrit sans son appui. Un stick reste une vitesse : il ne devient pas une souris.
 * Pas touchés : les vitesses de caméra, la force de la visée de FC 24, Cyberpunk (réaction déjà forte), Kingdom Come 2 (le stick droit choisit l'attaque).
 */
internal object SourisPro { const val AVANT = "avantPro3160"
    /** Ligne longue sans anneau ; avec l'anneau, seule la normale convient (fonction pure, testée). */
    fun ligne(anneau: Int) = if (anneau > 0) 0 else 1
    /** Les sticks en souris : 2K26 des deux côtés, la visée de FC 24 ; le volant de la F1 non, il serait moins stable (fonction pure, testée). */
    fun sticks(avant: Set<String>): Set<String> = avant - SourisStick.VOLANT + listOf(SourisStick.cle("nba2k26", 0), SourisStick.cle("nba2k26", 1), SourisStick.VISEE_FOOT)
    /** Réaction légère au stick droit des jeux d'aventure ; un niveau déjà choisi reste (fonction pure, testée). */
    fun reactions(): List<String> = (ViseeSouple.JEUX - "cp2077").map { Reaction.cle(it, 1) }
    /** Ce qu'il avait : visée, ligne, visée à part, sticks, réactions (fonctions pures, testées). */
    fun noter(visee: Int, ligne: Int, aPart: Boolean, sticks: Set<String>, reactions: Map<String, Int>) = listOf("$visee", "$ligne", if (aPart) "1" else "0", sticks.sorted().joinToString(","), reactions.toSortedMap().entries.joinToString(",") { "${it.key}=${it.value}" }).joinToString("|")
    class Avant(val visee: Int, val ligne: Int, val aPart: Boolean, val sticks: Set<String>, val reactions: Map<String, Int>)
    fun lire(s: String?): Avant? { val l = s?.split("|") ?: return null; if (l.size != 5) return null
        return Avant(l[0].toIntOrNull() ?: return null, l[1].toIntOrNull() ?: return null, l[2] == "1", l[3].split(",").filter { it.isNotEmpty() }.toSet(), l[4].split(",").filter { "=" in it }.associate { it.substringBefore("=") to (it.substringAfter("=").toIntOrNull() ?: 0) }) } }
private fun MainActivity.spP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun MainActivity.sourisProEnPlace(): Boolean { val x = SourisPro; val a = SourisStick.actifs.toSet(); return ViseeSouple.niveau == ViseeSouple.SOURIS && ViseeSouple.ligne == x.ligne(AnneauGauche.niveau) && !ViseeAPart.actif && x.sticks(a) == a && x.reactions().all { spP().getInt(it, 0) > 0 } }
private fun MainActivity.poserSourisPro(retour: Boolean) { val x = SourisPro; if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours) { toast("Lâche L2 et R2, puis recommence"); return }; val p = spP(); val e = p.edit()
    if (retour) { val a = x.lire(p.getString(x.AVANT, null)) ?: return; e.putInt(ViseeSouple.CLE, a.visee).putInt(ViseeSouple.CLE_LIGNE, a.ligne).putBoolean(ViseeAPart.CLE, a.aPart).putStringSet("souris3060", a.sticks); for (k in x.reactions()) e.putInt(k, a.reactions[k] ?: 0); e.remove(x.AVANT) }
    else { if (!p.contains(x.AVANT)) e.putString(x.AVANT, x.noter(ViseeSouple.niveau, ViseeSouple.ligne, ViseeAPart.actif, SourisStick.actifs.toSet(), x.reactions().associateWith { p.getInt(it, 0) }))
        e.putInt(ViseeSouple.CLE, ViseeSouple.SOURIS).putInt(ViseeSouple.CLE_LIGNE, x.ligne(AnneauGauche.niveau)).putBoolean(ViseeAPart.CLE, false).putStringSet("souris3060", x.sticks(SourisStick.actifs.toSet())); for (k in x.reactions()) if (p.getInt(k, 0) == 0) e.putInt(k, 1) }
    e.apply(); ViseeAPart.enVisee = false; lireViseeSouple(); lireViseeAPart(); lireSourisStick()
    val f1 = JEUX_REGLAGE.first { it.id == "f1" }; if (jeuReglageActif(f1, scufProfile)) jeuReglageAvecPack(f1, packChoisi(f1)) else { oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L) }
    setStreams(modeFor(currentTab)); noterJournal("Réglage", "souris de pro", if (retour) "réglages d'avant remis" else "posée dans tous les jeux", false); toast(if (retour) "Tes réglages d'avant sont remis" else "🏆 Souris de pro posée"); rebuildKeepScroll() }
/** Dans Jouer, pour tous les jeux. */
internal fun MainActivity.carteSourisPro(): View { val x = SourisPro; val la = sourisProEnPlace(); val v = arrayListOf<View>(title("🏆 Souris de pro"), body(if (la) "✅ En place dans tous tes jeux" else "Les réglages des joueurs pros, posés d'un coup dans tous tes jeux : précise et lente au début, sans accélération, réponse immédiate"))
    if (!la) v.add(button("Tout régler") { poserSourisPro(false) }); if (x.lire(spP().getString(x.AVANT, null)) != null) v.add(button("Remettre mes réglages d'avant") { poserSourisPro(true) })
    return card(*v.toTypedArray()) }
