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
/*
 * 3.546 : version 2, apprise sur vos 3 sessions (226 gestes : 123 tirs, 103 coups ; tir = au moins 207 ms au sommet).
 * Traits (mêmes que tirtot2.py) : amplitude du stick droit toutes les 16 ms de 0 à 112 ms, direction à 120 ms (cos, sin, cos 2θ, sin 2θ),
 * L2, amplitude du stick gauche, temps depuis le geste précédent (s, max 5, /5), geste précédent = tir, constante. Seuil 98 %.
 * Vérifiée sur des sessions jamais vues : 46 tirs sur 123 reconnus tôt, 2 coups sur 103 pris pour des tirs.
 * Elle continue d'apprendre sur le téléphone : à la fin de chaque geste, l'appli sait si c'était un tir et corrige un peu les poids.
 */
internal val POIDS_TIR_TOT_2 = floatArrayOf(-2.88241f, 2.00537f, -2.54761f, -2.04638f, -2.11570f, 3.52859f, -2.04121f, 4.65962f, 2.55074f, -1.62807f, -2.58298f, 0.11102f, 3.81275f, -0.29632f, -0.17272f, 0.28585f, -0.95571f)
/* 3.547 : mêmes traits, réappris sur vos 4 sessions (300 gestes, 161 tirs). Vérifié sur chaque session laissée de côté : 40 tirs sur 161 reconnus tôt, 1 coup sur 139 pris pour un tir. */
/* 3.551 : réappris sur vos 5 sessions (492 gestes, 250 tirs) ; seuil 95 % : vérifié sur chaque session laissée de côté, 79 tirs sur 250 reconnus tôt, 6 coups sur 242 pris pour des tirs. */
/* 3.554 : réappris sur vos 7 sessions (674 gestes, 313 tirs). Vérifié sur chaque session laissée de côté :
 * seuil 90 % (mode actif) : 130 tirs sur 313 reconnus tôt, 14 coups sur 361 pris pour des tirs ; seuil 95 % (mode prudent) : 76 tirs, 6 coups. */
/** 3.556 : version 6, réapprise sur 8 sessions (147 tirs sur 353 reconnus tôt, 14 coups sur 450 pris pour des tirs, au seuil de 90 %, sur des sessions jamais vues). */
internal val POIDS_TIR_TOT_6 = floatArrayOf(1.17276f, 0.29873f, -1.61882f, -4.45087f, -2.90888f, 4.47497f, 0.81299f, 5.16045f, 1.38016f, -1.21171f, -1.54448f, -0.82530f, 3.73111f, -0.01183f, -0.53748f, 0.65147f, -3.18522f)
internal val POIDS_TIR_TOT_5 = floatArrayOf(1.06438f, 0.35379f, -2.23480f, -3.99565f, -2.19071f, 3.36447f, 0.25081f, 6.13187f, 1.28395f, -1.21069f, -1.33669f, -0.87459f, 4.24446f, -0.02254f, -0.60128f, 0.64475f, -2.97281f)
internal val POIDS_TIR_TOT_4 = floatArrayOf(1.19030f, -0.31238f, -2.23763f, -3.99674f, -0.16179f, 2.80941f, -0.53819f, 5.32990f, 1.48692f, -1.26303f, -1.45432f, -0.69429f, 3.35214f, 0.06168f, -0.86226f, 0.59568f, -2.31648f)
internal val POIDS_TIR_TOT_3 = floatArrayOf(-2.05676f, 0.89525f, -1.63813f, -2.71667f, -2.42380f, 3.50646f, -1.38955f, 4.79991f, 1.78618f, -1.46465f, -1.98288f, -0.44096f, 3.44272f, 0.21861f, -0.01791f, 0.36369f, -1.14061f)
internal const val SOMMET_TIR_MS = 207L
internal const val APPRENTISSAGE_TIR_TOT = 0.01f
internal const val PACK_TIR_TOT = "nba2k26.nbashooteur"
internal const val TIR_TOT_MS = 120
internal const val TIR_TOT_SEUIL = 0.95f
internal const val TIR_TOT_SEUIL_ACTIF = 0.90f
/** 3.554 : mode « actif » (seuil 90 %, coupé après 4 erreurs sur 20) ou « prudent » (95 %, coupé après 2 erreurs sur 20). */
internal fun MainActivity.reseauActif(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("tirTotActif", true)

internal object TirTot {
    @Volatile var decide = false
    var enGeste = false; var evalue = false
    var n = 0
    val t = LongArray(64); val rx = FloatArray(64); val ry = FloatArray(64); val lx = FloatArray(64); val ly = FloatArray(64); val l2 = FloatArray(64); val r2 = FloatArray(64)
    var hautDebut = 0L; var hautFin = 0L
    var decisions = ArrayDeque<Boolean>(); var justes = 0; var erreurs = 0; var evalues = 0; var coupe = false
    var gainMs = 0L
    var finPrec = 0L; var tirPrec = 0.5f
    var modeActif = true
    var traits: FloatArray? = null
    var poids: FloatArray? = null; var appris = 0; var aSauver = 0
}

/** Traits de la version 2 (fonction pure, testée), à 120 ms du début du geste. */
internal fun traitsTirTot2(t: LongArray, rx: FloatArray, ry: FloatArray, lx: FloatArray, ly: FloatArray, l2: FloatArray, n: Int, finPrec: Long, tirPrec: Float, ms: Int = TIR_TOT_MS): FloatArray {
    val t0 = t[0]
    fun indice(tk: Long): Int { var i = 0; while (i + 1 < n && t[i + 1] <= tk) i++; return i }
    val f = FloatArray(17)
    var j = 0
    for (k in 0 until ms step 16) { val i = indice(t0 + k); f[j++] = kotlin.math.hypot(rx[i], ry[i]) }
    val i = indice(t0 + ms); val ang = kotlin.math.atan2(ry[i], rx[i])
    f[8] = kotlin.math.cos(ang); f[9] = kotlin.math.sin(ang); f[10] = kotlin.math.cos(2 * ang); f[11] = kotlin.math.sin(2 * ang)
    f[12] = l2[i]; f[13] = kotlin.math.hypot(lx[i], ly[i])
    f[14] = (minOf((t0 - finPrec) / 1000f, 5f)) / 5f; f[15] = tirPrec; f[16] = 1f
    return f
}

/** Une correction des poids après un geste (fonction pure, testée) : descente de gradient de la régression logistique. */
internal fun apprendreTirTot(w: FloatArray, x: FloatArray, tir: Boolean, pas: Float = APPRENTISSAGE_TIR_TOT): FloatArray {
    val p = probaTirTot(x, w); val e = p - (if (tir) 1f else 0f)
    return FloatArray(w.size) { w[it] - pas * e * x[it] }
}

private fun MainActivity.poidsTirTot(): FloatArray {
    TirTot.poids?.let { return it }
    val sauve = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("tirTotPoids6", null)?.split(",")?.mapNotNull { it.toFloatOrNull() }
    val w = if (sauve != null && sauve.size == POIDS_TIR_TOT_6.size) sauve.toFloatArray() else POIDS_TIR_TOT_6.copyOf()
    TirTot.poids = w; return w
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

internal fun MainActivity.tirTotActif(): Boolean = !TirTot.coupe && !modePrudent() &&
    (jeuAnticipation() == PACK_TIR_TOT || cerveauActif()) &&   // 3.562 : l'IA réunie observe (puis décide) dans tous les packs
    getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("tirTot", true)

/** À chaque trame des sticks, avant le suivi. */
internal fun MainActivity.tirTotObserver(lxv: Float, lyv: Float, rxv: Float, ryv: Float, l2v: Float, r2v: Float) {
    val now = System.currentTimeMillis(); val a = kotlin.math.hypot(rxv, ryv); val T = TirTot
    if (!T.enGeste) {
        if (a > 0.2f && tirTotActif()) {
            T.traits = null; T.enGeste = true; T.evalue = false; T.decide = false; T.n = 0; T.hautDebut = 0L; T.hautFin = 0L; Cerveau.direction = -1; Cerveau.secteurSommet = -1 } else return
    }
    if (T.n < T.t.size) { val i = T.n++; T.t[i] = now; T.rx[i] = rxv; T.ry[i] = ryv; T.lx[i] = lxv; T.ly[i] = lyv; T.l2[i] = l2v; T.r2[i] = r2v }
    if (a >= 0.95f) { if (T.hautDebut == 0L) { T.hautDebut = now; Cerveau.secteurSommet = secteurStick(rxv, ryv) } } else if (T.hautDebut != 0L && T.hautFin == 0L) T.hautFin = now
    if (!T.evalue && now - T.t[0] >= TIR_TOT_MS) {
        T.evalue = true; T.evalues++; T.modeActif = reseauActif()
        val x = traitsTirTot2(T.t, T.rx, T.ry, T.lx, T.ly, T.l2, T.n, T.finPrec, T.tirPrec); T.traits = x
        techniquePredite(x)   // 3.550
        // 3.560 : l'IA réunie décide (tir + direction) ; coupée, le réseau du tir version 6 décide comme avant
        val p = if (cerveauActif()) cerveauDecider(x) else probaTirTot(x, poidsTirTot())
        val auDessus = p > (if (reseauActif()) TIR_TOT_SEUIL_ACTIF else TIR_TOT_SEUIL)
        // 3.562 : dans un pack où l'IA n'a pas encore fait ses preuves, elle observe seulement (sa décision est notée, rien ne change en jeu)
        if (cerveauActif() && !cerveauDecidePack()) Cerveau.prevuTir = auDessus
        else if (auDessus) { T.decide = true; if (cerveauActif()) cerveauBascule() }
    }
    if (a < 0.15f) {
        // Fin du geste : vérification de la décision (un coup rapide quitte le sommet avant le délai appris)
        if (T.decide) {
            val auSommet = (if (T.hautFin != 0L) T.hautFin else now) - T.hautDebut
            val coup = T.hautDebut != 0L && auSommet < delaiFond()
            if (coup) T.erreurs++ else T.justes++
            T.decisions.addLast(!coup); if (T.decisions.size > 20) T.decisions.removeFirst()
            if (T.decisions.count { !it } >= (if (reseauActif()) 4 else 2)) {
                T.coupe = true
                noterJournal("Réseau", "tir maintenu reconnu tôt", "coupé pour la session : trop de coups rapides pris pour des tirs sur les 20 dernières décisions", false)
            }
        }
        // 3.546 : le geste est fini : on sait si c'était un tir (au moins 207 ms au sommet) ; le réseau apprend de ce geste
        techniqueFin(if (T.hautDebut != 0L) (if (T.hautFin != 0L) T.hautFin else now) - T.hautDebut else null)   // 3.550
        val tirFin = T.hautDebut != 0L && ((if (T.hautFin != 0L) T.hautFin else now) - T.hautDebut) >= SOMMET_TIR_MS
        val classe = if (tirFin && Cerveau.secteurSommet in 0..3) 1 + Cerveau.secteurSommet else 0
        cerveauFinGeste(classe)   // 3.560
        if (T.hautDebut != 0L || Cerveau.prevuTir) cerveauObservation(tirFin, T.hautDebut != 0L && ((if (T.hautFin != 0L) T.hautFin else now) - T.hautDebut) < delaiFond())   // 3.562
        if (T.hautDebut != 0L) {
            val tir = tirFin
            T.traits?.let { x -> if (cerveauActif()) cerveauApprendre(x, classe)
                if (jeuAnticipation() == PACK_TIR_TOT) { T.poids = apprendreTirTot(poidsTirTot(), x, tir); T.appris++ }   // 3.562 : l'ancien réseau n'apprend que dans le Shooteur
                if (jeuAnticipation() == PACK_TIR_TOT && T.poids != null && ++T.aSauver >= 10) { T.aSauver = 0; getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString("tirTotPoids6", T.poids!!.joinToString(",")).apply() }
            }
            T.tirPrec = if (tir) 1f else 0f
        }
        T.finPrec = now; T.traits = null
        T.enGeste = false; T.decide = false
    }
}

/** Le réseau a reconnu un tir maintenu : la règle « à fond » peut partir sans attendre le délai. */
internal fun tirTotDecide(): Boolean = TirTot.decide

internal fun noterGainTirTot(ms: Long) { TirTot.gainMs += ms.coerceAtLeast(0L) }

internal fun texteTirTot(): String {
    val T = TirTot; val d = T.justes + T.erreurs
    return "Tir maintenu reconnu tôt (réseau, Shooteur NBA 2K26) : ${if (T.coupe) "coupé pour la session" else "actif"} · ${T.evalues} gestes évalués, $d reconnus tôt (${T.justes} justes, ${T.erreurs} coups rapides pris pour des tirs)" +
        (if (T.justes > 0) " · avance moyenne sur le délai appris : ${T.gainMs / T.justes.coerceAtLeast(1)} ms" else "") +
        " · version 6 (8 sessions), ${if (TirTot.modeActif) "mode actif, seuil 90 %" else "mode prudent, seuil 95 %"}, ${T.appris} gestes appris sur le téléphone cette session"
}
