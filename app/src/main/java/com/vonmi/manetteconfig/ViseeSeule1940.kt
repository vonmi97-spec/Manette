package com.vonmi.manetteconfig

import android.content.Context

/**
 * 19.4 : la visée précise se règle seule, jeu par jeu : le joueur n'a pas à toucher la sensibilité du jeu.
 * Pendant qu'il vise, l'appli compare deux corrections de suite. En sens inverse : il avait dépassé sa cible. Dans le même sens : il était trop court. Presque toujours dépassé : un cran plus lent ; presque toujours trop court : un cran plus rapide.
 * 19.7 : avant, elle attendait de voir le stick collé au bord pour accélérer ; il ne l'est que 1 à 4 % du temps en visant, elle ne pouvait que ralentir. Vérifié sur ses 114 visées dans Horizon : 195 dépassées, 206 trop courtes, 22 avis, tous « bien réglé ».
 * L'avis tombe après 8 comparaisons si elles sont presque toutes pareilles, 16 sinon (10 à 20 s de visée). Gâchette et stick lâchés ; rien n'est écrit pour ça : la nouvelle courbe sert à la visée suivante.
 */
internal class MesureVisee {
    private var en = false; private var pic = 0f; private var ux = 0f; private var uy = 0f; private var debut = 0L; private var fin = 0L; private var ax = 0f; private var ay = 0f
    var depasses = 0; private set; var courts = 0; private set
    /** Une position du stick droit pendant la visée (classe pure, testée). */
    fun noter(x: Float, y: Float, t: Long) { val r = kotlin.math.hypot(x, y)
        if (!en) { if (r < 0.16f) return; en = true; pic = 0f; debut = t }
        if (r > pic) { pic = r; ux = x / r; uy = y / r }
        if (r >= 0.10f) return
        en = false; if (fin != 0L && debut - fin < 600L) { val c = ux * ax + uy * ay; if (c < -0.5f) depasses++ else if (c > 0.5f) courts++ }
        fin = t; ax = ux; ay = uy }
    fun coupure() { en = false; fin = 0L }
    /** 1 : plus lente, -1 : plus rapide, 0 : bien réglée ; null : pas encore assez de visée. */
    fun avis(): Int? { val n = depasses + courts; if (n < 8) return null; val p = depasses.toDouble() / n
        return if (n >= 16) (if (p >= 0.75) 1 else if (p <= 0.25) -1 else 0) else if (p >= 0.875) 1 else if (p <= 0.125) -1 else null }
}
internal object ViseeSeule {
    const val CRANS = 7; const val DEPART = 2; const val CLE = "viseeCran_"
    val crans = java.util.concurrent.ConcurrentHashMap<String, Int>(); val mesures = HashMap<String, MesureVisee>(); val totaux = HashMap<String, IntArray>(); private var vise = false
    fun cran(jeu: String?): Int = if (ViseeGyro.est(jeu)) ViseeGyro.crans[jeu!!] ?: ViseeGyro.DEPART else jeu?.let { crans[it] } ?: DEPART
    /** Le cran le plus rapide permis : le gyroscope en a trois de plus (20.4). */
    fun mini(jeu: String?) = if (ViseeGyro.est(jeu)) ViseeGyro.MIN else 0
    fun texte(jeu: String?, c: Int) = "${c - mini(jeu) + 1} sur ${CRANS - mini(jeu)}"
    /** Pente du début : plus elle est grande, plus la visée est lente au début et au milieu ; le maximum ne bouge pas (fonction pure, testée). */
    fun exposant(cran: Int) = 1.30 + 0.15 * cran.coerceIn(ViseeGyro.MIN, CRANS - 1)
    /** 19.5 : 10 s au lieu de 30, à sa demande. Un essai court se trompe plus souvent : pour repartir dans l'autre sens, il faut deux avis de suite, sinon la visée ferait des allers-retours (fonction pure, testée). */
    class Sens { var dernier = 0; private var attente = 0
        fun suivre(avis: Int): Boolean { if (avis == 0) { attente = 0; return false }; if (dernier == 0 || avis == dernier) { dernier = avis; attente = 0; return true }
            attente++; if (attente < 2) return false; dernier = avis; attente = 0; return true } }
    val sens = HashMap<String, Sens>()
    fun signature() = crans.entries.sortedBy { it.key }.joinToString("") { "${it.key}${it.value}" } + ViseeGyro.signature()
    fun passe(maintenant: Boolean): Boolean { val fini = vise && !maintenant; vise = maintenant; return fini }
}
private fun MainActivity.vsP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireViseeSeule() { val x = ViseeSeule; lireViseeGyro(); x.crans.clear(); for ((j, _) in TripleCamera.VISEE) if (vsP().contains(x.CLE + j)) x.crans[j] = vsP().getInt(x.CLE + j, x.DEPART).coerceIn(0, x.CRANS - 1) }
/** À chaque position reçue du stick droit. Kingdom Come 2 n'y est pas : son stick droit y choisit la direction d'attaque. */
internal fun MainActivity.suiviViseeSeule(x: Float, y: Float) { val v = ViseeSeule; if (!Visee.precise || modePrudent() || EnLigne.actif) return
    val jeu = jeuADegres() ?: return; val g = TripleCamera.VISEE[jeu] ?: return; if (jeu == "kcd2") return
    val t = System.currentTimeMillis(); val tenue = gachetteTenue[g] && t - gachetteAppui[g] >= 300L; val m = v.mesures.getOrPut(jeu) { MesureVisee() }
    if (tenue) m.noter(x, y, t); if (v.passe(tenue)) { m.coupure(); jugerVisee(jeu, m) } }
private fun MainActivity.jugerVisee(jeu: String, m: MesureVisee) { val v = ViseeSeule; val avis = m.avis() ?: return; v.mesures.remove(jeu); v.totaux.getOrPut(jeu) { IntArray(2) }.let { it[0] += m.depasses; it[1] += m.courts }; if (!v.sens.getOrPut(jeu) { ViseeSeule.Sens() }.suivre(avis)) return
    val a = v.cran(jeu); val b = (a + avis).coerceIn(v.mini(jeu), v.CRANS - 1); if (a == b) return; FreinAppris.mesures.remove(jeu)
    if (ViseeGyro.est(jeu)) { ViseeGyro.crans[jeu] = b; vsP().edit().putInt(ViseeGyro.CLE_CRAN + jeu, b).apply() } else { v.crans[jeu] = b; vsP().edit().putInt(v.CLE + jeu, b).apply() }
    noterJournal("Stick droit", "visée précise, réglée seule", "${m.depasses} fois dépassé, ${m.courts} fois trop court : ${if (avis > 0) "un cran plus lente" else "un cran plus rapide"} (cran ${v.texte(jeu, b)})", false) }
internal fun MainActivity.detailViseeSeule(): String { val v = ViseeSeule; val j = jeuADegres(); return "Se règle seule en jouant : cran ${v.texte(j, v.cran(j))} (1 : la plus rapide)${if (ViseeGyro.est(j)) ", avec le gyroscope" else ""}" }
