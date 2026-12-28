package com.vonmi.manetteconfig

/**
 * 21.5 : la mémoire du gyroscope à quartz (son choix). La gâchette de visée lâchée puis reprise en moins d'une seconde : l'effet garde le sens du dernier geste. Retour en arrière : fin tout de suite ; même sens : rapide.
 * Rare dans Horizon : 8 visées sur 121 reprises en moins de 0,6 s. Si le stick droit bouge entre les deux, la caméra a tourné : la mémoire est effacée. Classe pure, testée.
 */
internal class MemoireVisee { private var depuis = 0L
    val active get() = depuis != 0L
    fun garder(t: Long) { depuis = t }
    fun effacer() { depuis = 0L }
    /** Vrai tant que la reprise compte ; après une seconde, la mémoire s'efface. */
    fun valable(t: Long): Boolean { if (depuis != 0L && t - depuis > DUREE_MS) depuis = 0L; return depuis != 0L }
    companion object { const val DUREE_MS = 1000L } }
/** La visée reprend : la courbe fine est remise dès que la règle de visée est en place. */
internal fun MainActivity.reprendreVisee(jeu: String) { val e = EffetGyro; val m = e.memoire; if (!m.active) return; val t = System.currentTimeMillis()
    if (!m.valable(t)) { e.sens.vider(); return }; if (e.ou >= 0 || !viseePosee()) return
    m.effacer(); e.suivi.reprendre(t); e.reprises++; poserFin(jeu) }
