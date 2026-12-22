package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 3.623 : triple caméra des jeux d'aventure (stick droit).
 *   sans L2          → exploration élargie : 5 à 30 % de vitesse sur 43 % de la course (17 ou 34 % avant) ;
 *   L2 tenue (visée) → visée élargie : la même zone sur 52 % de la course, et la caméra bouge dès 6 % ;
 *   tenu à fond      → caméra nette (3.616).
 * Deux défauts corrigés : les courbes de visée, baissées de 10 points par leur objectif « précis », ne sortaient rien avant 54 % de course ;
 * la caméra vive (coda → racine cubique) montait de 29 points en 5 % de course, vers 30 %.
 * Pas de changement quand le stick est seulement incliné : la caméra aurait sauté sous le pouce. Calculé sur les courbes, aucun enregistrement de ces jeux.
 */
internal object TripleCamera {
    /** Kingdom Come 2 n'y est pas : son stick droit choisit la direction d'attaque. */
    val EXPLORATION = listOf("cp2077", "swo", "horizon", "got", "w3", "dav")
    /** Gâchette de la visée (0 L2, 1 R2) ; The Witcher 3 garde la sienne, Veilguard vise avec R2 (L2 ouvre la roue). */
    val VISEE = mapOf("cp2077" to 0, "swo" to 0, "horizon" to 0, "got" to 0, "kcd2" to 0, "dav" to 1)
    val JEUX = ArretNet.AVENTURE
    @Volatile private var actifs: Set<String> = JEUX.toSet()
    fun lire(pref: (String) -> Boolean) { actifs = JEUX.filter { pref("cameraLarge_$it") }.toSet() }
    fun actif(jeu: String): Boolean = jeu in actifs
    fun exploration(jeu: String): String = "$jeu:tq_camexploration"
    fun visee(jeu: String): String = "$jeu:tq_camvisee"

    /** Nouvelle règle d'un menu du stick droit (nom sans profil ni côté, ex. « sTient_0 »), ou null s'il garde la sienne (fonction pure, testée). */
    fun regle(jeu: String, menu: String): String? {
        if (!actif(jeu)) return null
        val g = VISEE[jeu]
        if (g != null && (menu == "sTient_$g" || menu == "sLong_$g" || (g == 0 && menu in listOf("sStable", "sCoupL2", "sApresTir")) || (menu == "sDeux" && jeu !in listOf("kcd2", "dav")))) return visee(jeu)
        if (jeu in EXPLORATION && (menu in listOf("sRepos", "sPousse", "sRetour", "sRelache_0", "sRelache_1", "sDeuxSticks") || (g != 1 && (menu == "sTient_1" || menu == "sLong_1")))) return exploration(jeu)
        return null
    }
    val MENUS = listOf("sTient_0", "sTient_1", "sLong_0", "sLong_1", "sStable", "sCoupL2", "sApresTir", "sDeux", "sRepos", "sPousse", "sRetour", "sRelache_0", "sRelache_1", "sDeuxSticks")
    /** Nom complet du menu dans les réglages du profil : « sTient_0 » → « sTient_{profil}_0_1 ». */
    fun cle(menu: String, pr: Int): String = menu.substringBefore("_") + "_$pr" + (if ("_" in menu) "_" + menu.substringAfter("_") else "") + "_1"
}

/** Courbe lisse et toujours croissante qui passe par des points (Fritsch-Carlson, pentes en moyenne harmonique). */
internal class CourbeParPoints(private vararg val p: Pair<Float, Float>) {
    private val pente = FloatArray(p.size).also { m ->
        fun s(i: Int) = (p[i + 1].second - p[i].second) / (p[i + 1].first - p[i].first)
        for (i in 1 until p.size - 1) { val a = s(i - 1); val b = s(i); m[i] = if (a <= 0f || b <= 0f) 0f else 2f * a * b / (a + b) }
        m[0] = s(0); m[p.size - 1] = s(p.size - 2)
    }
    fun y(x: Float): Float {
        if (x <= p.first().first) return p.first().second
        if (x >= p.last().first) return p.last().second
        val i = p.indexOfLast { it.first <= x }; val d = p[i + 1].first - p[i].first; val t = (x - p[i].first) / d
        return p[i].second * (1f + 2f * t) * (1f - t) * (1f - t) + p[i + 1].second * t * t * (3f - 2f * t) + d * (pente[i] * t * (1f - t) * (1f - t) + pente[i + 1] * t * t * (t - 1f))
    }
}
internal val CAMERA_EXPLORATION = CourbeParPoints(0f to 0f, 0.1f to 0.06f, 0.3f to 0.18f, 0.6f to 0.36f, 0.8f to 0.63f, 0.92f to 0.86f, 1f to 1f)
internal val CAMERA_VISEE = CourbeParPoints(0f to 0f, 0.1f to 0.03f, 0.3f to 0.09f, 0.6f to 0.22f, 0.8f to 0.45f, 0.92f to 0.78f, 1f to 1f)

internal fun reglagesTripleCamera(): List<ReglageStick> {
    fun r(cle: String, nom: String, objectif: String, c: Curve) = ReglageStick(cle.substringBefore(":"), 1, cle.substringAfter(":"), "Technique — $nom", objectif,
        ajuste = -placeObjectif(objectif), regles = List(3) { cle }, formes = listOf(c), explicite = true)
    return TripleCamera.EXPLORATION.map { r(TripleCamera.exploration(it), "Caméra élargie (exploration)", objectifDeBase(it, 1), Curve.CAMERA_LARGE) } +
        TripleCamera.VISEE.keys.map { r(TripleCamera.visee(it), "Visée élargie", "precis", Curve.VISEE_LARGE) }
}

/** Après l'écriture des règles du pack : les menus de caméra et de visée prennent les courbes élargies ; ceux qui répètent la base sont retirés. */
internal fun MainActivity.poserTripleCamera(jeu: String) {
    if (!TripleCamera.actif(jeu)) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val ed = p.edit(); val pr = scufProfile
    for (m in TripleCamera.MENUS) { val k = TripleCamera.cle(m, pr); if (p.contains(k)) TripleCamera.regle(jeu, m)?.let { ed.putString(k, it) } }
    ed.apply()
    sansReglesIdentiquesStick(pr, 1)
}

internal fun MainActivity.tripleCameraVues(g: JeuReglage): List<View> = listOf(
    switchRow(if (g.id == "kcd2") "🎥 Visée élargie : L2 tenue, le viseur suit dès les petits gestes" else "🎥 Triple caméra : exploration, visée, arrêt", TripleCamera.actif(g.id)) { c -> changerTripleCamera(g, c) },
    body((if (g.id == "kcd2") "Les directions d'attaque ne changent pas. " else if (g.id == "w3") "L2 garde sa courbe. " else "") +
        "La zone lente prend plus de place : la caméra est plus facile à doser. Pour te retourner vite, pousse le stick jusqu'au bord. Trop vif ou trop lent : change d'abord la sensibilité dans le jeu.")
)

internal fun MainActivity.changerTripleCamera(g: JeuReglage, on: Boolean) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); rebuildKeepScroll(); return }
    val actif = jeuReglageActif(g, scufProfile)
    if (actif && !scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    p.edit().putBoolean("cameraLarge_${g.id}", on).apply()
    TripleCamera.lire { p.getBoolean(it, true) }
    noterJournal("Stick droit", "triple caméra", "${g.nom} : ${if (on) "allumée" else "coupée"}", false)
    if (actif) jeuReglageAvecPack(g, packChoisi(g))
    rebuildKeepScroll()
}
