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
    fun delai(essais: Int): Long = if (essais <= 5) 2_000L else 15_000L
    /** Connexion restée « en préparation » : elle est refaite. */
    const val PREPARATION_MS = 20_000L
    /** Envoi sans accusé d'Android : refait, et la liaison est relancée au bout de [BLOCAGES] fois. */
    const val ENVOI_MS = 5_000L; const val BLOCAGES = 3; const val ECHECS = 50
}
