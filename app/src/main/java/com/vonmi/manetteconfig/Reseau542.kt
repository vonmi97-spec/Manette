package com.vonmi.manetteconfig

/*
 * 3.542 : réseau de neurones dans l'appli (niveau 11, étape 1 : en observation seulement, il ne pilote rien).
 * Petit réseau 14 → 16 → 3 qui prédit à chaque trame des sticks si un coup rapide ou un tir maintenu arrive dans les 100 ms.
 * Ses poids viennent de vos enregistrements (entraînés de mon côté) et sont livrés dans l'appli (assets/reseau.json).
 * Tant qu'il n'y en a pas, il ne tourne pas. Quand il tourne, le journal compte ses bonnes prédictions, ses fausses alertes,
 * son avance sur la confirmation du geste et son temps de calcul.
 * Traits (mêmes que l'entraînement) : stick droit à t, t−16, t−32, t−48 ms (dernière valeur connue) : x, y, amplitude ; puis L2, R2.
 */
internal object Reseau {
    var essaye = false; var charge = false
    var w1: Array<FloatArray> = emptyArray(); var b1 = FloatArray(0); var w2: Array<FloatArray> = emptyArray(); var b2 = FloatArray(0)
    var pas = 16; var n = 4; var horizon = 100
    val ts = LongArray(64); val xs = FloatArray(64); val ys = FloatArray(64); var tete = 0; var nb = 0
    var calculNs = 0L; var calculs = 0L
    val dernierePrediction = LongArray(3); val consomme = BooleanArray(3); val classePrecedente = IntArray(1)
    val justes = IntArray(3); val fausses = IntArray(3); val manques = IntArray(3); val avanceMs = LongArray(3)
}

/** Sortie du réseau (logits), fonction pure, testée. w1[i] = poids du neurone caché i. */
internal fun sortieReseau(w1: Array<FloatArray>, b1: FloatArray, w2: Array<FloatArray>, b2: FloatArray, x: FloatArray): FloatArray {
    val h = FloatArray(w1.size) { i -> var s = b1[i]; val w = w1[i]; for (k in x.indices) s += w[k] * x[k]; kotlin.math.tanh(s) }
    return FloatArray(w2.size) { j -> var s = b2[j]; val w = w2[j]; for (k in h.indices) s += w[k] * h[k]; s }
}

/** Traits du réseau (fonction pure, testée) : ts/xs/ys triés par temps croissant. */
internal fun traitsReseau(ts: LongArray, xs: FloatArray, ys: FloatArray, nb: Int, t: Long, pas: Int, n: Int, l2: Float, r2: Float): FloatArray {
    val f = FloatArray(n * 3 + 2)
    for (k in 0 until n) {
        val tk = t - k * pas
        var i = nb - 1; while (i >= 0 && ts[i] > tk) i--
        val x = if (i >= 0) xs[i] else 0f; val y = if (i >= 0) ys[i] else 0f
        f[k * 3] = x; f[k * 3 + 1] = y; f[k * 3 + 2] = kotlin.math.hypot(x, y)
    }
    f[n * 3] = l2; f[n * 3 + 1] = r2
    return f
}

private fun MainActivity.chargerReseau() {
    Reseau.essaye = true
    try {
        val j = org.json.JSONObject(assets.open("reseau.json").bufferedReader().readText())
        fun mat(k: String) = j.getJSONArray(k).let { a -> Array(a.length()) { i -> a.getJSONArray(i).let { r -> FloatArray(r.length()) { r.getDouble(it).toFloat() } } } }
        fun vec(k: String) = j.getJSONArray(k).let { a -> FloatArray(a.length()) { a.getDouble(it).toFloat() } }
        Reseau.w1 = mat("w1"); Reseau.b1 = vec("b1"); Reseau.w2 = mat("w2"); Reseau.b2 = vec("b2")
        Reseau.pas = j.optInt("pas", 16); Reseau.n = j.optInt("n", 4); Reseau.horizon = j.optInt("horizon", 100)
        Reseau.charge = Reseau.w1.isNotEmpty() && Reseau.w1[0].size == Reseau.n * 3 + 2 && Reseau.w2.size == 3
    } catch (_: Throwable) { Reseau.charge = false }
}

private const val ATTENTE_GESTE_MS = 150L

/** À chaque trame des sticks. */
internal fun MainActivity.reseauObserver(rx: Float, ry: Float, l2: Float, r2: Float) {
    if (!Reseau.essaye) chargerReseau()
    if (!Reseau.charge) return
    val t = System.currentTimeMillis()
    // historique trié (on garde les 64 dernières trames, dans l'ordre)
    if (Reseau.nb == Reseau.ts.size) { System.arraycopy(Reseau.ts, 1, Reseau.ts, 0, Reseau.nb - 1); System.arraycopy(Reseau.xs, 1, Reseau.xs, 0, Reseau.nb - 1); System.arraycopy(Reseau.ys, 1, Reseau.ys, 0, Reseau.nb - 1); Reseau.nb-- }
    Reseau.ts[Reseau.nb] = t; Reseau.xs[Reseau.nb] = rx; Reseau.ys[Reseau.nb] = ry; Reseau.nb++
    val t0 = System.nanoTime()
    val z = sortieReseau(Reseau.w1, Reseau.b1, Reseau.w2, Reseau.b2, traitsReseau(Reseau.ts, Reseau.xs, Reseau.ys, Reseau.nb, t, Reseau.pas, Reseau.n, l2, r2))
    Reseau.calculNs += System.nanoTime() - t0; Reseau.calculs++
    val c = z.indices.maxByOrNull { z[it] } ?: 0
    // fausses alertes : prédiction restée sans geste
    for (k in 1..2) if (Reseau.dernierePrediction[k] != 0L && !Reseau.consomme[k] && t - Reseau.dernierePrediction[k] > Reseau.horizon + ATTENTE_GESTE_MS) { Reseau.fausses[k]++; Reseau.consomme[k] = true }
    if (c != 0 && c != Reseau.classePrecedente[0] && (Reseau.consomme[c] || Reseau.dernierePrediction[c] == 0L)) { Reseau.dernierePrediction[c] = t; Reseau.consomme[c] = false }
    Reseau.classePrecedente[0] = c
}

/** Événement noté (coup rapide confirmé, tir maintenu). */
internal fun reseauEvenement(action: String) {
    if (!Reseau.charge) return
    val k = when { action == "COUP" -> 1; action.startsWith("TIR") -> 2; else -> return }
    val t = System.currentTimeMillis(); val tp = Reseau.dernierePrediction[k]
    if (tp != 0L && !Reseau.consomme[k] && t - tp <= Reseau.horizon + ATTENTE_GESTE_MS) { Reseau.justes[k]++; Reseau.avanceMs[k] += t - tp; Reseau.consomme[k] = true }
    else Reseau.manques[k]++
}

internal fun texteReseau(): String {
    if (!Reseau.charge) return "Réseau : pas encore de réseau entraîné dans cette version (il faut vos enregistrements)"
    fun ligne(k: Int, nom: String): String {
        val j = Reseau.justes[k]; val tot = j + Reseau.manques[k]
        return "$nom : prévus $j sur $tot${if (tot > 0) " (${j * 100 / tot} %)" else ""}, fausses alertes ${Reseau.fausses[k]}${if (j > 0) ", avance moyenne ${Reseau.avanceMs[k] / j} ms sur la confirmation" else ""}"
    }
    val us = if (Reseau.calculs > 0) Reseau.calculNs / Reseau.calculs / 1000 else 0
    return "Réseau (observation seulement, il ne pilote rien) : ${ligne(1, "coups rapides")} · ${ligne(2, "tirs maintenus")} · calcul $us µs par trame (${Reseau.calculs} trames)"
}
