package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.545 : premier rôle du réseau : « tir maintenu reconnu tôt ». À 120 ms du début d'un geste du stick droit, un petit modèle appris sur vos
 * enregistrements (Shooteur NBA 2K26, sessions de 11:25 et 12:23, 130 gestes) donne la probabilité que ce soit un tir maintenu.
 * Au-dessus de 90 %, la règle « à fond » part tout de suite au lieu d'attendre le délai appris (environ 150 ms gagnées).
 * Essai croisé (appris sur une session, vérifié sur l'autre) : 25 tirs sur 85 reconnus tôt, 0 coup rapide pris pour un tir.
 * Sécurité : si 2 des 20 dernières décisions étaient en fait des coups rapides, il se coupe pour la session.
 * Traits (mêmes que tirtot.py) : amplitude du stick droit (dernière, maximum, recul), temps pour arriver à 95 % (/100 ms), direction (cos, sin),
 * L2, R2, amplitude du stick gauche, constante.
 */
internal val POIDS_TIR_TOT = floatArrayOf(0.30393f, -4.79879f, -5.10272f, 1.26591f, 1.39641f, -2.11091f, 0.81709f, 0.00000f, 0.59743f, 2.93900f)
internal const val PACK_TIR_TOT = "nba2k26.nbashooteur"
internal const val TIR_TOT_MS = 120
internal const val TIR_TOT_SEUIL = 0.9f

internal object TirTot {
    @Volatile var decide = false
    var enGeste = false; var evalue = false
    var n = 0
    val t = LongArray(64); val rx = FloatArray(64); val ry = FloatArray(64); val lx = FloatArray(64); val ly = FloatArray(64); val l2 = FloatArray(64); val r2 = FloatArray(64)
    var hautDebut = 0L; var hautFin = 0L
    var decisions = ArrayDeque<Boolean>(); var justes = 0; var erreurs = 0; var evalues = 0; var coupe = false
    var gainMs = 0L
}

/** Traits à « ms » du début du geste (fonction pure, testée). Échantillons du geste dans l'ordre, le premier au-dessus de 20 %. */
internal fun traitsTirTot(t: LongArray, rx: FloatArray, ry: FloatArray, lx: FloatArray, ly: FloatArray, l2: FloatArray, r2: FloatArray, n: Int, ms: Int): FloatArray {
    val t0 = t[0]; var k = 0; while (k + 1 < n && t[k + 1] - t0 <= ms) k++
    var mx = 0f; var t95 = -1L
    for (i in 0..k) { val a = kotlin.math.hypot(rx[i], ry[i]); if (a > mx) mx = a; if (t95 < 0 && a >= 0.95f) t95 = t[i] - t0 }
    val a = kotlin.math.hypot(rx[k], ry[k]); val ang = kotlin.math.atan2(ry[k], rx[k])
    return floatArrayOf(a, mx, mx - a, (if (t95 < 0) ms.toLong() else t95) / 100f, kotlin.math.cos(ang), kotlin.math.sin(ang), l2[k], r2[k], kotlin.math.hypot(lx[k], ly[k]), 1f)
}

internal fun probaTirTot(x: FloatArray, w: FloatArray = POIDS_TIR_TOT): Float {
    var s = 0f; for (i in x.indices) s += w[i] * x[i]
    return 1f / (1f + kotlin.math.exp(-s))
}

internal fun MainActivity.tirTotActif(): Boolean = !TirTot.coupe && !modePrudent() && jeuAnticipation() == PACK_TIR_TOT &&
    getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("tirTot", true)

/** À chaque trame des sticks, avant le suivi. */
internal fun MainActivity.tirTotObserver(lxv: Float, lyv: Float, rxv: Float, ryv: Float, l2v: Float, r2v: Float) {
    val now = System.currentTimeMillis(); val a = kotlin.math.hypot(rxv, ryv); val T = TirTot
    if (!T.enGeste) {
        if (a > 0.2f && tirTotActif()) { T.enGeste = true; T.evalue = false; T.decide = false; T.n = 0; T.hautDebut = 0L; T.hautFin = 0L } else return
    }
    if (T.n < T.t.size) { val i = T.n++; T.t[i] = now; T.rx[i] = rxv; T.ry[i] = ryv; T.lx[i] = lxv; T.ly[i] = lyv; T.l2[i] = l2v; T.r2[i] = r2v }
    if (a >= 0.95f) { if (T.hautDebut == 0L) T.hautDebut = now } else if (T.hautDebut != 0L && T.hautFin == 0L) T.hautFin = now
    if (!T.evalue && now - T.t[0] >= TIR_TOT_MS) {
        T.evalue = true; T.evalues++
        val p = probaTirTot(traitsTirTot(T.t, T.rx, T.ry, T.lx, T.ly, T.l2, T.r2, T.n, TIR_TOT_MS))
        if (p > TIR_TOT_SEUIL) T.decide = true
    }
    if (a < 0.15f) {
        // Fin du geste : vérification de la décision (un coup rapide quitte le sommet avant le délai appris)
        if (T.decide) {
            val auSommet = (if (T.hautFin != 0L) T.hautFin else now) - T.hautDebut
            val coup = T.hautDebut != 0L && auSommet < delaiFond()
            if (coup) T.erreurs++ else T.justes++
            T.decisions.addLast(!coup); if (T.decisions.size > 20) T.decisions.removeFirst()
            if (T.decisions.count { !it } >= 2) {
                T.coupe = true
                noterJournal("Réseau", "tir maintenu reconnu tôt", "coupé pour la session : 2 coups rapides pris pour des tirs sur les 20 dernières décisions", false)
            }
        }
        T.enGeste = false; T.decide = false
    }
}

/** Le réseau a reconnu un tir maintenu : la règle « à fond » peut partir sans attendre le délai. */
internal fun tirTotDecide(): Boolean = TirTot.decide

internal fun noterGainTirTot(ms: Long) { TirTot.gainMs += ms.coerceAtLeast(0L) }

internal fun texteTirTot(): String {
    val T = TirTot; val d = T.justes + T.erreurs
    return "Tir maintenu reconnu tôt (réseau, Shooteur NBA 2K26) : ${if (T.coupe) "coupé pour la session" else "actif"} · ${T.evalues} gestes évalués, $d reconnus tôt (${T.justes} justes, ${T.erreurs} coups rapides pris pour des tirs)" +
        if (T.justes > 0) " · avance moyenne sur le délai appris : ${T.gainMs / T.justes.coerceAtLeast(1)} ms" else ""
}
