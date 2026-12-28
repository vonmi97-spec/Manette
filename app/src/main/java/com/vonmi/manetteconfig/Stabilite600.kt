package com.vonmi.manetteconfig

import android.os.Handler
import android.os.Looper
import android.os.Message

/*
 * 6.0 : stabilité.
 * Une erreur dans un calcul en jeu fermait toute l'appli, avec des palettes parfois restées changées. Elle est maintenant rattrapée, comptée et écrite dans le journal exporté ; le reste continue.
 */
internal object Erreurs {
    class Vue(var fois: Int, val trace: String)
    private const val MAX = 12
    private val vues = LinkedHashMap<String, Vue>()
    /** Première ligne utile de l'erreur : son nom et l'endroit dans l'appli. */
    fun cle(e: Throwable): String = e.javaClass.simpleName + " " + (e.stackTrace.firstOrNull { it.className.startsWith("com.vonmi.") }?.let { "${it.fileName}:${it.lineNumber}" } ?: "ailleurs")
    @Synchronized fun noter(e: Throwable) { val k = cle(e); val v = vues[k]; if (v != null) { v.fois++; return }; if (vues.size < MAX) vues[k] = Vue(1, (e.message ?: "").take(200) + "\n" + e.stackTrace.take(8).joinToString("\n") { "    $it" }) }
    @Synchronized fun texte(): String = if (vues.isEmpty()) "Aucune" else vues.entries.joinToString("\n") { (k, v) -> "$k, ${v.fois} fois : ${v.trace}" }
    @Synchronized fun vider() = vues.clear()
}
/** Fil principal : une erreur dans une tâche est notée et n'arrête pas les autres. */
internal class FilSur : Handler(Looper.getMainLooper()) { override fun dispatchMessage(msg: Message) { try { super.dispatchMessage(msg) } catch (e: Exception) { Erreurs.noter(e) } } }

/** Reprise après une coupure : 5 essais rapprochés, puis plus espacés, au lieu d'abandonner au bout de 10 secondes. */
internal object Reprise {
    const val MAX = 24
    fun encore(essais: Int) = essais < MAX
    /** 20.0 : la deuxième porte (son idée) : la liaison coupée est rouverte tout de suite, puis à 1 s ; avant, 2 s dès le premier essai. */
    fun delai(essais: Int): Long = if (essais <= 1) 300L else if (essais == 2) 1_000L else if (essais <= 5) 2_000L else 15_000L
    /** Connexion restée « en préparation » : elle est refaite. */
    const val PREPARATION_MS = 20_000L
    /** 20.1 : la porte veilleuse garde l'appli active une heure au plus ; rouverte au plus toutes les 15 s si Android la ferme (fonctions pures, testées). */
    const val VEILLE_MS = 3_600_000L
    fun veille(depuis: Long) = depuis in 0L..VEILLE_MS
    fun delaiVeille(deja: Boolean): Long = if (deja) 15_000L else 500L
    /** 19.9 : une écriture refusée est refaite deux fois (fonction pure, testée). */
    fun refaire(fois: Int) = fois <= 2
    /** 19.9 : la manette est restée sur le profil prêt alors qu'on l'a quitté : on redemande le retour, au plus deux fois, dans les 6 s ; après, c'est le joueur qui l'a choisi (fonction pure, testée). */
    fun redemanderRetour(depuisRetour: Long, fois: Int) = depuisRetour in 1500L..6000L && fois < 2
    /** Envoi sans accusé d'Android : refait, et la liaison est relancée au bout de [BLOCAGES] fois. */
    const val ENVOI_MS = 2_000L; const val BLOCAGES = 3; const val ECHECS = 50
}

internal const val TEXTE_VEILLE = "Manette absente : allume-la, elle se reconnectera toute seule."
