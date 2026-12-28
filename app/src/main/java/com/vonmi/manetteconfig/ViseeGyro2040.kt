package com.vonmi.manetteconfig

import android.content.Context

/**
 * 20.4 : viser avec le gyroscope. La SCUF Omega envoie ses mouvements à la PS5 comme une DualSense ; c'est le jeu qui les lit, l'appli ne les voit pas.
 * Le poignet fait alors la visée fine : le stick droit, lui, est rendu plus rapide pendant la visée. Rejoué sur 712 de ses poussées en visant dans Horizon, même geste du pouce :
 * les grands mouvements font 80 % de leur chemin en 977 ms au lieu de 1263 ; les petits vont deux fois plus vite, c'est le poignet qui les remplace.
 * Le réglage automatique de la visée continue, avec sa propre vitesse pour le gyroscope : la visée normale n'est pas touchée et revient telle quelle.
 */
internal object ViseeGyro { const val CLE = "viseeGyro_"; const val CLE_CRAN = "viseeCranG_"; const val DEPART = -1; const val MIN = -3
    /** Les jeux de la liste qui ont une visée par mouvement. */
    val JEUX = setOf("horizon", "swo")
    val actifs: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet(); val crans = java.util.concurrent.ConcurrentHashMap<String, Int>()
    fun est(jeu: String?) = jeu != null && jeu in actifs
    fun signature() = actifs.sorted().joinToString("") { "|g$it${crans[it] ?: DEPART}" }
}
private fun MainActivity.vgP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireViseeGyro() { val x = ViseeGyro; x.actifs.clear(); x.crans.clear(); for (j in x.JEUX) { if (vgP().getBoolean(x.CLE + j, false)) x.actifs.add(j); if (vgP().contains(x.CLE_CRAN + j)) x.crans[j] = vgP().getInt(x.CLE_CRAN + j, x.DEPART).coerceIn(x.MIN, ViseeSeule.CRANS - 1) } }
internal fun detailViseeGyro(jeu: String) = if (ViseeGyro.est(jeu)) "Allumée : le stick va plus vite en visant, ton poignet finit la visée" else "Éteinte. Le stick amène la visée, ton poignet la pose"
internal fun MainActivity.basculerViseeGyro(jeu: String) { val x = ViseeGyro
    fun poser(on: Boolean) { if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
        val e = vgP().edit().putBoolean(x.CLE + jeu, on); if (on) { x.actifs.add(jeu); if (!Visee.precise) { Visee.precise = true; e.putBoolean(Visee.CLE_PRECISE, true) } } else x.actifs.remove(jeu); e.apply()
        ViseeSeule.mesures.remove(jeu); ViseeSeule.sens.remove(jeu); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal("Stick droit", "visée avec le gyroscope", if (on) "allumée" else "éteinte", false); toast(if (on) "Gyroscope : le stick est prêt" else "Visée normale remise"); rebuildKeepScroll() }
    if (x.est(jeu)) { poser(false); return }
    dialogue().setTitle("🌀 Viser avec le gyroscope").setMessage("Une seule chose à faire, dans le jeu :\n\n" + (if (jeu == "horizon") "Options, Paramètres, Commandes, puis allume « Visée par mouvement » (Motion Aiming)." else "Dans les options des commandes, allume la visée par mouvement (gyroscope).") + "\n\nEnsuite : le stick amène la visée près de la cible, ton poignet la pose dessus.\n\nSans ce réglage dans le jeu, la visée serait seulement plus vive et moins fine.")
        .setPositiveButton("Allumer") { _, _ -> poser(true) }.setNegativeButton("Annuler", null).show() }
