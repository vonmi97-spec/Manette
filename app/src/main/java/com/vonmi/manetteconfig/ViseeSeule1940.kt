package com.vonmi.manetteconfig

import android.content.Context

/**
 * 19.4 : la visée précise se règle seule, jeu par jeu : le joueur n'a pas à toucher la sensibilité du jeu.
 * Pendant qu'il vise, l'appli regarde son pouce. Beaucoup de demi-tours vifs : il dépasse sa cible, la visée ralentit d'un cran. Presque aucun, et le stick collé au bord : elle est trop lente, elle accélère d'un cran.
 * Un cran au plus par [ASSEZ_MS] de visée, gâchette et stick lâchés ; rien n'est écrit pour ça : la nouvelle courbe sert à la visée suivante. Les seuils sont estimés : il n'existe presque aucun enregistrement de lui en train de viser.
 */
internal class MesureVisee {
    private var dx = 0f; private var dy = 0f; private var quand = 0L; private var avant = 0L; var demiTours = 0; private set; var actifMs = 0L; private set; private var bordMs = 0L
    /** Une position du stick droit pendant la visée (classe pure, testée). */
    fun noter(x: Float, y: Float, t: Long) { val r = kotlin.math.hypot(x, y); val dt = if (avant == 0L) 0L else (t - avant).coerceIn(0L, 100L); avant = t
        if (r >= 0.16f) actifMs += dt; if (r >= 0.90f) bordMs += dt
        // Sous 35 %, un retour peut n'être que le rebond du stick
        if (r < 0.35f) return
        val ux = x / r; val uy = y / r; if (quand != 0L && t - quand <= 300L && ux * dx + uy * dy < -0.5f) demiTours++
        dx = ux; dy = uy; quand = t }
    fun coupure() { avant = 0L; quand = 0L }
    /** 1 : plus lente, -1 : plus rapide, 0 : rien ; null : pas encore assez de visée. */
    fun avis(): Int? { if (actifMs < ViseeSeule.ASSEZ_MS) return null; val parMin = demiTours * 60_000.0 / actifMs; val bord = bordMs.toDouble() / actifMs
        return if (parMin > ViseeSeule.TROP) 1 else if (parMin < ViseeSeule.PEU && bord > 0.45) -1 else 0 }
}
internal object ViseeSeule {
    const val ASSEZ_MS = 10_000L; const val TROP = 30.0; const val PEU = 10.0; const val CRANS = 7; const val DEPART = 2; const val CLE = "viseeCran_"
    val crans = java.util.concurrent.ConcurrentHashMap<String, Int>(); val mesures = HashMap<String, MesureVisee>(); private var vise = false
    fun cran(jeu: String?) = jeu?.let { crans[it] } ?: DEPART
    /** Pente du début : plus elle est grande, plus la visée est lente au début et au milieu ; le maximum ne bouge pas (fonction pure, testée). */
    fun exposant(cran: Int) = 1.30 + 0.15 * cran.coerceIn(0, CRANS - 1)
    /** 19.5 : 10 s au lieu de 30, à sa demande. Un essai court se trompe plus souvent : pour repartir dans l'autre sens, il faut deux avis de suite, sinon la visée ferait des allers-retours (fonction pure, testée). */
    class Sens { var dernier = 0; private var attente = 0
        fun suivre(avis: Int): Boolean { if (avis == 0) { attente = 0; return false }; if (dernier == 0 || avis == dernier) { dernier = avis; attente = 0; return true }
            attente++; if (attente < 2) return false; dernier = avis; attente = 0; return true } }
    val sens = HashMap<String, Sens>()
    fun signature() = crans.entries.sortedBy { it.key }.joinToString("") { "${it.key}${it.value}" }
    fun passe(maintenant: Boolean): Boolean { val fini = vise && !maintenant; vise = maintenant; return fini }
}
private fun MainActivity.vsP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireViseeSeule() { val x = ViseeSeule; x.crans.clear(); for ((j, _) in TripleCamera.VISEE) if (vsP().contains(x.CLE + j)) x.crans[j] = vsP().getInt(x.CLE + j, x.DEPART).coerceIn(0, x.CRANS - 1) }
/** À chaque position reçue du stick droit. Kingdom Come 2 n'y est pas : son stick droit y choisit la direction d'attaque. */
internal fun MainActivity.suiviViseeSeule(x: Float, y: Float) { val v = ViseeSeule; if (!Visee.precise || modePrudent() || EnLigne.actif) return
    val jeu = jeuADegres() ?: return; val g = TripleCamera.VISEE[jeu] ?: return; if (jeu == "kcd2") return
    val t = System.currentTimeMillis(); val tenue = gachetteTenue[g] && t - gachetteAppui[g] >= 300L; val m = v.mesures.getOrPut(jeu) { MesureVisee() }
    if (tenue) m.noter(x, y, t); if (v.passe(tenue)) { m.coupure(); jugerVisee(jeu, m) } }
private fun MainActivity.jugerVisee(jeu: String, m: MesureVisee) { val v = ViseeSeule; val avis = m.avis() ?: return; v.mesures.remove(jeu); if (!v.sens.getOrPut(jeu) { ViseeSeule.Sens() }.suivre(avis)) return
    val a = v.cran(jeu); val b = (a + avis).coerceIn(0, v.CRANS - 1); if (a == b) return
    v.crans[jeu] = b; vsP().edit().putInt(v.CLE + jeu, b).apply()
    noterJournal("Stick droit", "visée précise, réglée seule", "${m.demiTours} demi-tours en ${m.actifMs / 1000} s de visée : ${if (avis > 0) "un cran plus lente" else "un cran plus rapide"} (cran ${b + 1} sur ${v.CRANS})", false) }
internal fun MainActivity.detailViseeSeule(): String { val v = ViseeSeule; val j = jeuADegres(); return "Se règle seule en jouant : cran ${v.cran(j) + 1} sur ${v.CRANS} (1 : la plus rapide)" }
