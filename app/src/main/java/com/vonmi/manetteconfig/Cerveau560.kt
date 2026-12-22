package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.560 : niveau 19, l'IA réunie (« le Cerveau »). Un seul réseau remplace le réseau du tir et guide l'Oracle.
 * À 120 ms du début d'un geste du stick droit, avec les mêmes traits que le réseau du tir, il donne 5 probabilités :
 * autre geste (coup rapide…), tir maintenu vers le haut, le bas, la gauche, la droite.
 * Appris sur vos 9 sessions (895 gestes, 385 tirs). Vérifié sur des sessions jamais vues : direction juste pour 376 tirs sur 385 ;
 * au seuil de 90 %, 182 tirs reconnus tôt sur 385, 13 coups sur 510 pris pour des tirs.
 * Ses décisions sont rangées d'avance dans la manette : quand la direction prévue est déjà portée par un profil prêt
 * (miroir « à fond » ou Oracle), la manette bascule dessus dès la décision, sans rien écrire. Sinon, la règle part tôt comme avant.
 * Il continue d'apprendre sur le téléphone à la fin de chaque geste.
 */
internal const val CERVEAU_CLASSES = 5
internal val POIDS_CERVEAU = floatArrayOf(-0.00786f, -0.91540f, -0.86144f, 1.14472f, 0.63999f, -0.75787f, 0.27678f, -0.15622f, 1.30909f, -0.67178f, 1.17850f, -1.03570f, 0.07784f, 0.13765f, -0.35829f, 3.33602f, -1.07664f, -0.67215f, -0.32927f, -1.25797f, 1.62849f, -0.61199f, -0.57406f, -1.01218f, 0.56973f, -1.69035f, -0.10600f, 0.00412f, 0.17635f, 1.61588f, -1.64968f, 0.71051f, 0.42678f, 0.10052f, 0.41188f, -2.62503f, 0.93640f, 0.77769f, 0.65617f, 0.25478f, -0.15784f, -0.02470f, -0.18368f, -3.04851f, 3.41473f, 0.08239f, 3.05187f, -3.26260f, -0.00099f, 0.12933f, 1.45929f, -0.70367f, -3.86903f, 1.68897f, 1.42444f, -0.24501f, 0.12602f, 0.68323f, -1.22005f, 0.65582f, -2.29356f, -0.42984f, 0.50616f, 1.02991f, 1.18732f, -0.16945f, 1.22843f, 0.44487f, -0.62418f, -0.87967f, 0.13739f, 0.02811f, -0.15672f, 0.51993f, -0.52871f, -0.27360f, 0.45407f, -0.31624f, -0.42382f, 0.55960f, 5.23160f, -1.03297f, -1.79815f, -0.95852f, -1.44196f)

/*
 * 3.570 : décision en deux temps (Shooteur). À 64 ms du début du geste, un premier réseau (13 traits, mêmes 5 réponses) décide seulement s'il est sûr
 * à 92 % ; sinon la décision de 120 ms reste comme avant. Vérifié sur des sessions jamais vues : 158 tirs sur 385 décidés dès 64 ms, 189 en tout
 * (182 avant), toujours 13 coups rapides sur 510 pris pour des tirs, 7 petits gestes sur 215 (3 avant).
 */
internal const val CERVEAU_TOT_MS = 64
internal const val CERVEAU_TOT_SEUIL = 0.92f
internal const val CERVEAU_TOT_SEUIL_PRUDENT = 0.97f
internal val POIDS_CERVEAU_64 = floatArrayOf(1.42864f, -0.84597f, -1.13898f, 0.94371f, -0.38740f, -0.63505f, 0.55457f, -0.53236f, 1.06464f, -0.45180f, 0.96888f, -0.80649f, 0.06158f, 0.03974f, -0.26371f, 1.48507f, -0.74242f, -0.14904f, -0.35174f, -0.24187f, -0.03471f, -0.09562f, -0.51840f, -3.13671f, 3.78543f, 0.20139f, 3.22158f, -3.24941f, 0.18820f, -0.36177f, 1.45658f, -0.63107f, -4.25330f, 1.83522f, 1.59257f, -0.55205f, -0.13318f, 1.30158f, -1.26376f, 0.64740f, -2.01568f, -0.14498f, 0.53002f, 0.88415f, 0.74648f, -0.11880f, 1.47368f, -0.07061f, -0.38053f, -0.90375f, -0.02911f, -0.13580f, -0.15234f, 0.68741f, -0.37017f, -0.26270f, 0.86357f, -0.50932f, -0.54398f, 0.45243f, 2.53287f, -0.77200f, -1.45066f, -0.74402f, 0.43381f)

/** Les 13 traits à 64 ms (fonction pure, testée) : 4 amplitudes, puis direction, L2, stick gauche, temps depuis le geste précédent, tir précédent, constante. */
internal fun traits64(x17: FloatArray): FloatArray = x17.copyOfRange(0, 4) + x17.copyOfRange(8, 17)

internal fun MainActivity.poidsCerveau64(): FloatArray {
    Cerveau.poids64?.let { return it }
    val s = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("cerveau64Poids", null)?.split(",")?.mapNotNull { it.toFloatOrNull() }
    return (if (s != null && s.size == POIDS_CERVEAU_64.size) s.toFloatArray() else POIDS_CERVEAU_64.copyOf()).also { Cerveau.poids64 = it }
}

/** Premier temps : vrai si l'IA est déjà assez sûre que c'est un tir. */
internal fun MainActivity.cerveauDeciderTot(x: FloatArray): Boolean {
    val p = probaCerveau(x, poidsCerveau64())
    if (1f - p[0] <= (if (reseauActif()) CERVEAU_TOT_SEUIL else CERVEAU_TOT_SEUIL_PRUDENT)) return false
    var d = 1; for (k in 2 until CERVEAU_CLASSES) if (p[k] > p[d]) d = k
    Cerveau.direction = d - 1; Cerveau.decisionsTot++
    return true
}

internal fun MainActivity.cerveauApprendre64(x: FloatArray, classe: Int) {
    Cerveau.poids64 = apprendreCerveau(poidsCerveau64(), x, classe)
    if (++Cerveau.aSauver64 >= 10) { Cerveau.aSauver64 = 0; getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString("cerveau64Poids", Cerveau.poids64!!.joinToString(",")).apply() }
}

/** 3.570 : temps réel d'une bascule de tir : de l'ordre à la réponse de la manette, et depuis le début du geste. */
internal object TempsBascule {
    var ordre = 0L; var geste = 0L; var n = 0; var ms = 0L; var nGeste = 0; var msGeste = 0L
    fun depart(t: Long) { ordre = t; geste = if (TirTot.enGeste && TirTot.n > 0) TirTot.t[0] else 0L }
    fun reponse(t: Long) { if (ordre == 0L) return; if (t - ordre < 1500L) { n++; ms += t - ordre; if (geste > 0L) { nGeste++; msGeste += t - geste } }; ordre = 0L }
    fun texte() = if (n == 0) "Bascule du tir : pas encore mesurée" else "Bascule du tir : ${ms / n} ms en moyenne entre l'ordre et la réponse de la manette ($n fois)" +
        (if (nGeste > 0) ", ${msGeste / nGeste} ms depuis le début du geste" else "")
}

internal object Cerveau {
    var poids64: FloatArray? = null; var aSauver64 = 0; var decisionsTot = 0   // 3.570
    var poids: FloatArray? = null; var appris = 0; var aSauver = 0
    var direction = -1                 // direction prévue au dernier geste (0 haut, 1 bas, 2 gauche, 3 droite), -1 = pas un tir
    var secteurSommet = -1             // direction réelle au sommet du geste en cours
    var basculeIA: EtatMiroir? = null  // profil sur lequel l'IA a fait basculer la manette pour ce geste
    var bascules = 0; var basculesJustes = 0; var retoursIA = 0; var directionsJustes = 0; var directionsVues = 0
    var packCharge: String? = null
    var prevuTir = false               // 3.562 : décision notée en observation
}

/*
 * 3.562 : l'IA réunie s'adapte à tous les jeux. Chaque pack a ses propres poids, partis de ceux du Shooteur et appris sur le téléphone.
 * Hors Shooteur, elle observe d'abord : elle note ce qu'elle aurait décidé et l'appli vérifie à la fin du geste.
 * Elle prend la main dans un pack après au moins 100 gestes appris, au moins 10 décisions et moins de 5 % d'erreurs.
 */
internal const val CERVEAU_MIN_GESTES = 100
internal const val CERVEAU_MIN_DECISIONS = 10
internal const val CERVEAU_ERREURS_MAX_PCT = 5

/** Le pack a-t-il fait ses preuves ? (fonction pure, testée) */
internal fun cerveauValide(gestes: Int, decisions: Int, erreurs: Int): Boolean =
    gestes >= CERVEAU_MIN_GESTES && decisions >= CERVEAU_MIN_DECISIONS && erreurs * 100 < decisions * CERVEAU_ERREURS_MAX_PCT

private fun MainActivity.clePoids(): String = if (jeuAnticipation() == PACK_TIR_TOT) "cerveauPoids" else "cerveauPoids_${jeuAnticipation()}"

/** L'IA décide-t-elle dans ce pack ? Toujours pour le Shooteur (appris sur vos enregistrements), sinon une fois ses preuves faites. */
internal fun MainActivity.cerveauDecidePack(): Boolean =
    jeuAnticipation() == PACK_TIR_TOT || getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("cerveauValide_${jeuAnticipation()}", false)

private fun MainActivity.obsPack(): IntArray =
    (getSharedPreferences("etat", Context.MODE_PRIVATE).getString("cerveauObs_${jeuAnticipation()}", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }.takeIf { it.size == 3 }?.toIntArray() ?: IntArray(3)

/** Fin d'un geste dans un pack en observation : gestes appris, décisions qu'elle aurait prises, erreurs (un coup rapide pris pour un tir). */
internal fun MainActivity.cerveauObservation(tir: Boolean, coupRapide: Boolean) {
    val k = jeuAnticipation()
    if (!cerveauActif() || k == PACK_TIR_TOT || cerveauDecidePack()) { Cerveau.prevuTir = false; return }
    val o = obsPack(); o[0]++
    if (Cerveau.prevuTir) { o[1]++; if (!tir || coupRapide) o[2]++ }
    Cerveau.prevuTir = false
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val ed = p.edit().putString("cerveauObs_$k", o.joinToString(","))
    if (cerveauValide(o[0], o[1], o[2])) {
        ed.putBoolean("cerveauValide_$k", true)
        noterJournal("IA", "l'IA prend la main dans ce pack", "${o[0]} gestes appris, ${o[1]} tirs qu'elle aurait reconnus tôt, ${o[2]} erreurs", true)
    }
    ed.apply()
}

internal fun MainActivity.cerveauActif(): Boolean = devinerActif() && getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("cerveau", true)

/** Probabilités des 5 réponses (fonction pure, testée). Poids rangés trait par trait (17 × 5). */
internal fun probaCerveau(x: FloatArray, w: FloatArray = POIDS_CERVEAU): FloatArray {
    val z = FloatArray(CERVEAU_CLASSES) { k -> var s = 0f; for (i in x.indices) s += x[i] * w[i * CERVEAU_CLASSES + k]; s }
    val m = z.maxOrNull() ?: 0f; val e = FloatArray(CERVEAU_CLASSES) { kotlin.math.exp(z[it] - m) }; val t = e.sum()
    return FloatArray(CERVEAU_CLASSES) { e[it] / t }
}

/** Une correction après un geste (fonction pure, testée) : descente de gradient de la régression softmax. */
internal fun apprendreCerveau(w: FloatArray, x: FloatArray, classe: Int, pas: Float = APPRENTISSAGE_TIR_TOT): FloatArray {
    val p = probaCerveau(x, w)
    return FloatArray(w.size) { j -> val i = j / CERVEAU_CLASSES; val k = j % CERVEAU_CLASSES; w[j] - pas * (p[k] - (if (k == classe) 1f else 0f)) * x[i] }
}

internal fun MainActivity.poidsCerveau(): FloatArray {
    if (Cerveau.packCharge != jeuAnticipation()) { Cerveau.poids = null; Cerveau.aSauver = 0; Cerveau.packCharge = jeuAnticipation() }   // 3.562 : poids propres à chaque pack
    Cerveau.poids?.let { return it }
    val s = getSharedPreferences("etat", Context.MODE_PRIVATE).getString(clePoids(), null)?.split(",")?.mapNotNull { it.toFloatOrNull() }
    val w = if (s != null && s.size == POIDS_CERVEAU.size) s.toFloatArray() else POIDS_CERVEAU.copyOf()
    Cerveau.poids = w; return w
}

/** Décision à 120 ms : probabilité d'un tir (somme des 4 directions) ; la direction prévue est gardée. */
internal fun MainActivity.cerveauDecider(x: FloatArray): Float {
    val p = probaCerveau(x, poidsCerveau())
    var d = 1; for (k in 2 until CERVEAU_CLASSES) if (p[k] > p[d]) d = k
    Cerveau.direction = d - 1
    return 1f - p[0]
}

/** Règle du tir dans la direction prévue. */
private fun MainActivity.regleDirection(d: Int): String? {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    return (if (directionDabord()) regleDirectionTir(p, pr, d, 1) else null) ?: regleFondTir(p, pr, 1)
}

/** Tir décidé tôt : si un profil prêt porte déjà la règle de la direction prévue, la manette bascule dessus tout de suite. */
internal fun MainActivity.cerveauBascule() {
    if (!cerveauActif() || miroirActif() || Cerveau.direction !in 0..3) return
    val r = regleDirection(Cerveau.direction) ?: return
    if (tirEnPlace(r)) return   // 3.610 : la courbe du tir est déjà en place
    val m = listOf(MiroirFond, MiroirOracle).firstOrNull { m ->
        (if (m === MiroirFond) miroirFondAutorise() else oracleAutorise()) && m.pret && m.source == scufProfile && scufActive == m.source &&
            m.coup?.substringBefore("|").let { memeCourbeTir(it, r) && it != null && suffixeTir(it) == suffixeTir(r) && signatureFond(scufProfile, it) == m.coup }   // 3.598
    } ?: return
    if (basculerMiroir(m)) {
        Cerveau.basculeIA = m; Cerveau.bascules++
        noterJournal("IA", "tir prévu ${DIRECTIONS[Cerveau.direction]}", "bascule sur le profil ${(m.slot ?: 0) + 1} (${nomCourt(r)}) dès la décision : rien écrit", true)
    }
}

/** Au départ du tir (stick droit à fond) : vrai si l'IA a déjà fait basculer la manette sur le bon profil. */
internal fun MainActivity.cerveauDejaBascule(regle: String?): Boolean {
    val m = Cerveau.basculeIA ?: return false
    if (!m.actif) { Cerveau.basculeIA = null; return false }
    if (regle != null && memeCourbeTir(m.reglesSticks[1], regle)) { Cerveau.basculesJustes++; return true }
    Cerveau.basculeIA = null; Cerveau.retoursIA++
    retourMiroir("IA : la direction du tir a changé", m)
    return false
}

/** Fin du geste sans tir : l'IA s'était trompée, la manette revient sur le profil joué. */
internal fun MainActivity.cerveauFinGeste(classe: Int) {
    if (Cerveau.direction in 0..3 && classe > 0) { Cerveau.directionsVues++; if (Cerveau.direction == classe - 1) Cerveau.directionsJustes++ }
    val m = Cerveau.basculeIA ?: return
    Cerveau.basculeIA = null
    if (m.actif && !stickAFond[1]) { Cerveau.retoursIA++; retourMiroir("IA : ce n'était pas un tir", m) }
}

internal fun MainActivity.cerveauApprendre(x: FloatArray, classe: Int) {
    Cerveau.poids = apprendreCerveau(poidsCerveau(), x, classe); Cerveau.appris++
    if (++Cerveau.aSauver >= 10) { Cerveau.aSauver = 0; getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString(clePoids(), Cerveau.poids!!.joinToString(",")).apply() }
}

internal fun MainActivity.texteCerveau(): String {
    val c = Cerveau
    val o = obsPack()
    val etat = if (!devinerActif()) "éteinte dans ce jeu (elle ne devine plus les gestes)" else if (!cerveauActif()) "coupée (le réseau du tir version 6 décide dans NBA 2K26)" else if (cerveauDecidePack()) "active dans ce pack"
        else "en observation dans ce pack (${o[0]} gestes appris sur $CERVEAU_MIN_GESTES, ${o[1]} tirs qu'elle aurait reconnus tôt, ${o[2]} erreurs ; elle prend la main à moins de $CERVEAU_ERREURS_MAX_PCT % d'erreurs)"
    return "IA réunie (niveau 19) : $etat · direction juste pour ${c.directionsJustes} tirs sur ${c.directionsVues} · " +
        "${c.bascules} bascules dès la décision (${c.basculesJustes} gardées pour le tir, ${c.retoursIA} retours) · ${c.appris} gestes appris sur le téléphone cette session" +
        "\nDécisions dès $CERVEAU_TOT_MS ms : ${c.decisionsTot} · petits gestes pris pour des tirs : ${TirTot.petits}\n" + TempsBascule.texte() + "\n" + texteCoupIA() + "\nTirs reconnus juste après un dribble : ${ApresDribble.tirs}\n" + texteFeinte()
}
