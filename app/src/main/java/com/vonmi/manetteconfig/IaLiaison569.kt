package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.569 : IA de liaison, en observation seulement (elle ne bloque rien). À chaque écriture ordinaire du stick droit, de L2 ou de R2, elle estime
 * si le réglage servira avant d'être remplacé ; à l'écriture suivante, l'appli vérifie. Jamais les tirs, les coups, l'armement ni les retours de base.
 * Modèle : régression logistique par pack, partie du taux « a servi » de chaque déclencheur, corrigée par la situation. Elle apprend sur le téléphone.
 * Simulée sur les journaux de 17:24 et 18:05 : environ 20 écritures évitées sur 193 jugées, sans erreur, presque toutes « L2 tenue longtemps ».
 * Le stick gauche n'est pas jugé : il bouge presque tout le temps.
 */
internal const val LIAISON_SEUIL = 0.15f
internal const val LIAISON_MIN = 10
private const val LIAISON_PAS = 0.05f
internal const val LIAISON_TRAITS = 6

private class PariLiaison(val cle: String, val x: FloatArray, val eviter: Boolean, var servi: Boolean)
private class EtatLiaison(val w: FloatArray, val comptes: HashMap<String, IntArray>, var juges: Int, var evitees: Int, var erreurs: Int)

private object Liaison {
    var pack = ""; var etat: EtatLiaison? = null; var aSauver = 0
    val paris = arrayOfNulls<PariLiaison>(3); val dernierUsage = LongArray(3)
}

/** Traits d'une écriture (fonction pure, testée). servis / total : passé de ce déclencheur. */
internal fun traitsLiaison(servis: Int, total: Int, l2: Boolean, course: Boolean, depuisUsageMs: Long, stickBouge: Boolean): FloatArray {
    val q = (servis + 2f) / (total + 4f)
    return floatArrayOf(1f, kotlin.math.ln(q / (1f - q)), if (l2) 1f else 0f, if (course) 1f else 0f, minOf(depuisUsageMs, 5000L) / 5000f, if (stickBouge) 1f else 0f)
}
internal fun probaLiaison(w: FloatArray, x: FloatArray): Float { var s = 0f; for (i in x.indices) s += w[i] * x[i]; return 1f / (1f + kotlin.math.exp(-s)) }
/** Écriture que l'IA aurait évitée (fonction pure, testée) : déclencheur déjà vu au moins 10 fois et moins de 15 % de chances de servir. */
internal fun eviterLiaison(p: Float, total: Int): Boolean = total >= LIAISON_MIN && p < LIAISON_SEUIL
internal fun apprendreLiaison(w: FloatArray, x: FloatArray, servi: Boolean): FloatArray { val e = probaLiaison(w, x) - (if (servi) 1f else 0f); return FloatArray(w.size) { w[it] - LIAISON_PAS * e * x[it] } }

private fun MainActivity.etatLiaison(): EtatLiaison {
    val k = jeuAnticipation(); Liaison.etat?.let { if (Liaison.pack == k) return it }
    sauverLiaison(); Liaison.pack = k; Liaison.paris.fill(null)
    val p = (getSharedPreferences("etat", Context.MODE_PRIVATE).getString("liaison_$k", "") ?: "").split("§")
    val w = p.getOrNull(0)?.split(",")?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == LIAISON_TRAITS }?.toFloatArray() ?: floatArrayOf(0f, 1f, 0f, 0f, 0f, 0f)
    val n = p.getOrNull(1)?.split(",")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 3 } ?: listOf(0, 0, 0)
    val c = HashMap<String, IntArray>()
    p.drop(2).forEach { e -> val v = e.substringAfterLast("=").split(",").mapNotNull { it.toIntOrNull() }; if (v.size == 4) c[e.substringBeforeLast("=")] = v.toIntArray() }
    return EtatLiaison(w, c, n[0], n[1], n[2]).also { Liaison.etat = it }
}

private fun MainActivity.sauverLiaison() {
    val e = Liaison.etat ?: return
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString("liaison_${Liaison.pack}",
        (listOf(e.w.joinToString(","), "${e.juges},${e.evitees},${e.erreurs}") + e.comptes.map { "${it.key}=${it.value.joinToString(",")}" }).joinToString("§")).apply()
}

/** Une écriture vient de partir : l'ancien pari de cet élément est jugé, puis un nouveau est pris si l'écriture est ordinaire. */
internal fun MainActivity.iaLiaisonEcriture(element: String, raison: String) {
    if (!devinerActif()) return   // 3.630 : observation seulement, inutile quand l'IA ne devine plus
    val i = when (element) { "Stick droit" -> 0; "L2" -> 1; "R2" -> 2; else -> return }
    val e = etatLiaison(); val r = raison.substringBefore(" : ").substringBefore(" (")
    Liaison.paris[i]?.let { b ->
        val c = e.comptes.getOrPut(b.cle) { IntArray(4) }   // servies, total, évitées, erreurs
        if (b.servi) c[0]++; c[1]++
        e.juges++
        if (b.eviter) { e.evitees++; c[2]++; if (b.servi) { e.erreurs++; c[3]++ } }
        apprendreLiaison(e.w, b.x, b.servi).copyInto(e.w)
        if (++Liaison.aSauver >= 20) { Liaison.aSauver = 0; sauverLiaison() }
    }
    Liaison.paris[i] = null
    if (!(if (i == 0) declencheurCoupable(r) else declencheurGachetteCoupable(r))) return
    val cle = "$element · $r"; val c = e.comptes[cle]
    val enUsage = if (i == 0) stickAmplitude[1] > 0.2f else gachetteTenue[i - 1]   // déjà en train de servir
    val x = traitsLiaison(c?.get(0) ?: 0, c?.get(1) ?: 0, gachetteTenue[0], stickAmplitude[0] > 0.9f, System.currentTimeMillis() - Liaison.dernierUsage[i], stickAmplitude[1] > 0.05f)
    Liaison.paris[i] = PariLiaison(cle, x, eviterLiaison(probaLiaison(e.w, x), c?.get(1) ?: 0), enUsage)
}

internal fun iaLiaisonUtilisation(action: String) {
    val i = when { action == "COUP" || action.startsWith("TIR") || action == "SDp" -> 0; action == "L2t" -> 1; action == "R2t" -> 2; else -> return }
    Liaison.dernierUsage[i] = System.currentTimeMillis(); Liaison.paris[i]?.servi = true
}

internal fun oublierLiaison() { Liaison.etat = null; Liaison.paris.fill(null) }

internal fun MainActivity.texteLiaisonIA(): String {
    val e = etatLiaison(); sauverLiaison()
    val t = e.comptes.entries.filter { it.value[2] > 0 }.sortedByDescending { it.value[2] }.take(6)
    return "IA de liaison (observation, elle ne bloque rien) : ${e.juges} écritures jugées, ${e.evitees} qu'elle aurait évitées, dont ${e.erreurs} à tort" +
        (if (t.isEmpty()) "" else "\n" + t.joinToString("\n") { (k, v) -> "  $k : ${v[2]} évitées, ${v[3]} à tort (a servi ${v[0]} fois sur ${v[1]})" })
}
