package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 27.3 : « que l'application n'aide pas, uniquement pour l'écriture des préréglages et des modifications que seulement moi applique » (sa demande).
 * Allumé, dans tous les jeux et tous les réglages, F1 comprise : aucun geste n'écrit plus rien dans la manette. Ni courbe, ni touche, ni profil préparé d'avance.
 * L'appli regarde encore les sticks et les gâchettes pour ses stats, ses fiches et l'enregistrement des parties : elle n'écrit pas.
 * 27.4 : « je ne dois rien perdre ». Dosage prend aussi la courbe unique à étages : visée fine au début, caméra ensuite, arrêt net et lâcher du tir dedans. Rejoué avec l'anneau : arrêt 45 et 46 ms dans FC 24, 52 ou moins dans 2K26, contre 46, 59 et 62 quand l'appli changeait la courbe en jouant.
 * Ses palettes qui changent quand il tient L2 ou R2 restent : il les a choisies lui-même. Le volant de la F1 était déjà une seule courbe (16.2).
 * Restent : ce qu'il touche dans l'appli ou la notification, l'interrupteur au dos (son geste à lui), et la remise en place d'un bloc perdu ou au branchement, avec les mêmes valeurs.
 */
internal object SansAide { const val CLE = "sansAide2730"; @Volatile var actif = false; internal val lachee = LongArray(2)
    /** Gâchette tenue ou non, pour attendre qu'elle soit lâchée avant d'écrire ce qu'il choisit (fonction pure, testée). */
    fun tenue(avant: Boolean, v: Float): Boolean = if (avant) v >= 0.10f else v > 0.30f }
private fun MainActivity.saP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireSansAide() { SansAide.actif = saP().getBoolean(SansAide.CLE, true) }
private fun MainActivity.choisirSansAide(on: Boolean) { if (on == SansAide.actif) return; if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }; if (gachetteTenue[0] || gachetteTenue[1] || stickAmplitude.any { it > 0.2f }) { toast("Lâche les gâchettes et les sticks, puis recommence"); return }
    ViseeAPart.enVisee = false; ViseeFoot.vider(); SansAide.actif = on; saP().edit().putBoolean(SansAide.CLE, on).apply(); fileAuto.vider(); for (s in 0..1) { stickAFond[s] = false; coupActif[s] = false }
    noterJournal("Réglage", "aide pendant le jeu", if (on) "éteinte : rien ne s'écrit tout seul" else "allumée", false); relireReglages()
    toast(if (on) "🔒 Rien ne change plus pendant le jeu" else "L'appli suit de nouveau tes gestes"); rebuildKeepScroll() }
/** Dans Jouer, sous les trois réglages. */
internal fun MainActivity.ligneSansAide(): View { val on = SansAide.actif
    return ligne(if (on) "🔒" else "🔓", "Aide pendant le jeu : ${if (on) "éteinte" else "allumée"}", if (on) "Seul ce que tu choisis agit. Tes techniques sont dans tes courbes" else "L'appli change les courbes selon tes gestes") {
        dialogue().setTitle("🔒 Aide pendant le jeu").setSingleChoiceItems(arrayOf("Éteinte\ntes préréglages et tes changements, rien d'autre", "Allumée\narrêt net, tir, virages et touches suivent tes gestes, surtout en Dosage et en F1"), if (on) 0 else 1) { d, i -> d.dismiss(); choisirSansAide(i == 0) }.setNegativeButton("Fermer", null).show() } }
/** 27.4 : ses touches à lui quand L2 ou R2 est tenue (son choix, 1117 fois dans une partie d'Horizon) ; aucune courbe. */
internal fun MainActivity.suiviTouchesTenues() { val x = SansAide; val t = System.currentTimeMillis()
    for (s in 0..1) { val avant = gachetteTenue[s]; val v = gachetteVal[s]
        if (x.tenue(avant, v)) { x.lachee[s] = 0L; if (!avant) { gachetteTenue[s] = true; gachetteAppui[s] = t; toucheL2Appui(s) }; continue }
        if (!avant) continue
        // Course courte : la gâchette retombe parfois à 0 un instant ; elle n'est lâchée que si elle y reste
        if (echellesGachettes[s].petite) { val d = delaiLacher(true); if (x.lachee[s] == 0L) { x.lachee[s] = t; main.postDelayed({ suiviTouchesTenues() }, d + 5L) }; if (!lacherConfirme(true, x.lachee[s], t, d)) continue }
        x.lachee[s] = 0L; gachetteTenue[s] = false; toucheL2Lachee(s) } }
