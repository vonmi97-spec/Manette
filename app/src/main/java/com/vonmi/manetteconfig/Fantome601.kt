package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.601 : profil fantôme. Il n'existe que dans le téléphone : toutes les techniques du jeu y sont calculées d'avance, prêtes à partir,
 * sans rien écrire dans la manette (avant, chacune y était écrite une fois pour être préparée).
 * Chaque calcul remet aussitôt l'appli exactement comme avant : le réglage joué ne change jamais pendant la préparation.
 */
internal fun MainActivity.blocsLus(pr: Int): Boolean =
    LAYER_CODES.all { c -> (0..1).all { s -> cfg[cfgKey(c, pr, s)]?.let { it.size > 4 && it[2].toInt() == 0 } == true } }

internal fun MainActivity.fantomePossible(): Boolean = scuf.ready && !modePrudent() && UneEcriture.capture == null && stickDroitDirect == null && blocsLus(scufProfile)

/** Clés à remettre après un calcul : tout ce qui a changé, sauf les techniques préparées elles-mêmes (fonction pure, testée). */
internal fun clesARemettre(avant: Map<String, *>, apres: Map<String, *>): List<String> =
    (avant.keys + apres.keys).filter { !it.startsWith("trames_") && avant[it] != apres[it] }

/** Prépare une technique dans le téléphone. */
internal fun MainActivity.preparerFantome(c: CiblePrechauffe) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    val avant = p.all.toMap()
    val blocs = LAYER_CODES.flatMap { code -> (0..1).map { cfgKey(code, pr, it) } }.associateWith { cfg[it] }
    val gachettes = listOf(trigMode.copyOf(), trigStart.copyOf(), trigEnd.copyOf()); val choix = HashMap(presetSel)
    val prof = store.active; val diag = listOf(prof.leftAxial, prof.leftPenta, prof.rightAxial, prof.rightPenta)
    val couvre = gachetteCouvre.copyOf(); val bord = bordActuel
    val textes = dernierChangementStick to dernierChangementGachette; val silence = verifSilencieuse; val attendus = HashMap(verifyExpect)
    UneEcriture.capture = LinkedHashMap()
    try { appliquerCible(c, "profil fantôme") } finally {
        UneEcriture.capture = null; captureCoup = null; ecritureMinimale = false
        for ((k, v) in blocs) if (v != null) cfg[k] = v
        gachettes[0].copyInto(trigMode); gachettes[1].copyInto(trigStart); gachettes[2].copyInto(trigEnd)
        presetSel.clear(); presetSel.putAll(choix)
        prof.leftAxial = diag[0]; prof.leftPenta = diag[1]; prof.rightAxial = diag[2]; prof.rightPenta = diag[3]; store.save()
        couvre.copyInto(gachetteCouvre); bordActuel = bord
        dernierChangementStick = textes.first; dernierChangementGachette = textes.second; verifSilencieuse = silence
        verifyExpect.clear(); verifyExpect.putAll(attendus)
        val ed = p.edit()
        for (k in clesARemettre(avant, p.all)) when (val v = avant[k]) {
            null -> ed.remove(k); is String -> ed.putString(k, v); is Int -> ed.putInt(k, v); is Boolean -> ed.putBoolean(k, v)
            is Long -> ed.putLong(k, v); is Float -> ed.putFloat(k, v); is Set<*> -> ed.putStringSet(k, v.filterIsInstance<String>().toSet())
        }
        ed.apply()
    }
}

/** Temps de la dernière écriture en rafale : première et dernière réponse de la manette à la relecture. */
internal object TempsRafale { var premiere = 0L; var derniere = 0L; var lus = "" }
