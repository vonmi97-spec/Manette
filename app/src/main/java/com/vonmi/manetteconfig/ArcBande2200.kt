package com.vonmi.manetteconfig

/**
 * 22.0 : l'arc bandé. À l'arc, il garde R2 environ 2,2 s et la flèche part au lâcher (255 tirs dans Horizon). Après 1 s de R2, ses gestes ratés dépassent la cible 64 fois sur 100, contre 49 avant.
 * Or l'effet gyroscope redevenait rapide après 0,6 s de calme, juste avant le tir. R2 tenue 1 s en visant : la visée reste fine jusqu'à 0,4 s après le lâcher, le temps que la flèche parte.
 * Seulement les jeux où l'on vise à l'arc avec L2 et R2 : avec une arme à feu, tenir R2, c'est tirer en rafale. Classe pure, testée.
 * 22.1 : R2 en course courte retombe à 0 un court instant quand le doigt se relâche un peu ; le compte d'une seconde repartait de zéro. Il suit maintenant la tenue confirmée (3.618), plus la valeur brute.
 */
internal class ArcBande { private var depuis = 0L; private var jusqua = 0L
    /** Vrai quand R2 vient d'être pressée. */
    fun suivre(v: Float, t: Long): Boolean { if (depuis == 0L) { if (v < 0.12f) return false; depuis = t; return true }
        if (v < 0.06f) { if (t - depuis >= TENUE_MS) jusqua = t + APRES_MS; depuis = 0L }; return false }
    fun bande(t: Long) = depuis != 0L && t - depuis >= TENUE_MS || t < jusqua
    fun vider() { depuis = 0L; jusqua = 0L }
    companion object { const val TENUE_MS = 1000L; const val APRES_MS = 400L; val JEUX = setOf("horizon", "got", "kcd2") } }
internal fun MainActivity.arcTendu(jeu: String?): Boolean = EffetGyro.adapte && jeu in ArcBande.JEUX && EffetGyro.arc.bande(System.currentTimeMillis())
/** À chaque position de R2 : une seconde après l'appui, la visée devient fine. */
internal fun MainActivity.suiviArc(v: Float) { val a = EffetGyro.arc; if (!scuf.ready) { a.vider(); return }; if (!a.suivre(v, System.currentTimeMillis()) || jeuADegres() !in ArcBande.JEUX) return
    main.postDelayed({ tendreArc() }, ArcBande.TENUE_MS + 10L) }
