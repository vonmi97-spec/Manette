package com.vonmi.manetteconfig

import android.content.Context

/**
 * 21.4 : le frein de l'effet gyroscope apprend son moment, jeu par jeu (son choix, idée 1). Après une longue poussée rapide, le geste suivant dit si la cible était dépassée (sens inverse) ou pas atteinte (même sens).
 * 8 dépassements sur 12 : il freine 0,05 s plus tôt ; 8 trop courts sur 12 : 0,05 s plus tard. Pour repartir dans l'autre sens, il faut deux avis de suite. Rien n'est écrit dans la manette pour ça.
 * Rejoué dans Horizon, dans les deux moitiés de ses parties : freiner à 0,2 s au lieu de 0,4 s, 37 % de longues poussées nettement dépassées au lieu de 49 %. Dans Dragon Age, elles sont surtout trop courtes : le moment n'est pas le même.
 * L'idée 3 (ne plus freiner quand deux corrections se suivent dans le même sens) a été calculée et écartée : sans frein, 73 % de ces poussées dépassent nettement, 34 % avec.
 */
internal class MesureFrein { private var en = false; private var pic = 0f; private var ux = 0f; private var uy = 0f; private var debut = 0L; private var fin = 0L; private var ax = 0f; private var ay = 0f; private var compte = false
    var depasses = 0; private set; var courts = 0; private set
    /** Une position du stick droit ; [rapide] : ce geste n'est pas une correction fine ; [frein] : le moment du frein (classe pure, testée). */
    fun noter(x: Float, y: Float, t: Long, rapide: Boolean, frein: Long) { val r = kotlin.math.hypot(x, y)
        if (!en) { if (r < 0.16f) return; en = true; pic = 0f; debut = t }
        if (r > pic) { pic = r; ux = x / r; uy = y / r }
        if (r >= 0.10f) return
        en = false; if (compte && debut - fin < 600L) { val c = ux * ax + uy * ay; if (c < -0.5f) depasses++ else if (c > 0.5f) courts++; if (kotlin.math.abs(c) > 0.5f) { val h = kotlin.math.abs(ax) > kotlin.math.abs(ay); (if (h) cotes else hautBas)[(if ((if (h) ax else ay) < 0f) 0 else 2) + (if (c < 0f) 0 else 1)]++ } }
        compte = rapide && t - debut >= frein; fin = t; ax = ux; ay = uy }
    /** 21.5 : [gauche dépassées, gauche trop courtes, droite dépassées, droite trop courtes]. */
    val cotes = IntArray(4)
    /** 21.6 : pareil de haut en bas (sa demande) : les deux premiers pour y négatif, les deux autres pour y positif. */
    val hautBas = IntArray(4)
    fun coupure() { en = false; compte = false }
    /** 1 : freiner plus tôt, -1 : plus tard, 0 : bien réglé ; null : pas encore assez de longues poussées. */
    fun avis(): Int? = if (depasses + courts < 12) null else if (depasses * 3 >= (depasses + courts) * 2) 1 else if (courts * 3 >= (depasses + courts) * 2) -1 else 0 }
internal object FreinAppris { const val CLE = "freinGyro_"; const val PAS = 50L; const val MINI = 200L; const val MAXI = 700L
    val moments = java.util.concurrent.ConcurrentHashMap<String, Long>(); val mesures = HashMap<String, MesureFrein>(); private val sens = HashMap<String, ViseeSeule.Sens>()
    fun moment(jeu: String?): Long = jeu?.let { moments[it] } ?: EffetGyro.FREIN_MS
    /**
     * 21.5 : les deux sens de la fibre optique (son choix). Un côté qui dépasse nettement plus que l'autre freine plus tôt, seul ; le moment commun continue d'apprendre avec tous les gestes.
     * Il faut 20 longues poussées ratées de chaque côté et 30 points d'écart : dans Horizon, 69 % à gauche et 58 % à droite, un écart encore trop petit pour agir.
     */
    const val CLE_COTE = "freinCote_"; val ecarts = java.util.concurrent.ConcurrentHashMap<String, Int>(); val comptes = HashMap<String, IntArray>()
    /** L'axe haut-bas est rangé à part, sous ce nom. */
    fun vertical(jeu: String) = "$jeu haut-bas"
    /** [ecart] positif : la gauche freine plus tôt ; négatif : la droite (fonction pure, testée). */
    fun avance(ecart: Int, cote: Int): Long = if (cote < 0 && ecart > 0) ecart * PAS else if (cote > 0 && ecart < 0) -ecart * PAS else 0L
    fun moment(jeu: String?, cote: Int): Long = (moment(jeu) - avance(jeu?.let { ecarts[if (cote == 2 || cote == -2) vertical(it) else it] } ?: 0, cote)).coerceAtLeast(MINI)
    /** 1 : la gauche dépasse plus, -1 : la droite, 0 : pareil ; null : pas encore assez (fonction pure, testée). */
    fun avisCotes(c: IntArray): Int? { val g = c[0] + c[1]; val d = c[2] + c[3]; if (g < 20 || d < 20) return null; val e = c[0].toDouble() / g - c[2].toDouble() / d; return if (e >= 0.30) 1 else if (e <= -0.30) -1 else 0 }
    /** Kingdom Come 2 choisit la direction d'attaque avec ce stick, The Witcher 3 n'a pas de frein : rien à y apprendre. */
    fun apprend(jeu: String) = jeu != "kcd2" && jeu !in EffetGyro.CAMERA
    fun suivant(ms: Long, avis: Int) = (ms - avis * PAS).coerceIn(MINI, MAXI)
    fun accepte(jeu: String, avis: Int) = sens.getOrPut(jeu) { ViseeSeule.Sens() }.suivre(avis)
    /** Le moment ressenti : l'ordre, plus le trajet jusqu'à la manette. */
    fun texte(jeu: String?) = "0,%02d".format((moment(jeu) + 50L) / 10L) + " s" }
private fun MainActivity.faP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireFreinAppris() { val f = FreinAppris; f.moments.clear(); f.mesures.clear(); f.ecarts.clear(); f.comptes.clear(); for (j in TripleCamera.VISEE.keys.flatMap { listOf(it, f.vertical(it)) }) if (faP().contains(f.CLE_COTE + j)) f.ecarts[j] = faP().getInt(f.CLE_COTE + j, 0).coerceIn(-3, 3); for (j in TripleCamera.VISEE.keys) if (faP().contains(f.CLE + j)) f.moments[j] = faP().getLong(f.CLE + j, EffetGyro.FREIN_MS).coerceIn(f.MINI, f.MAXI) }
/** À chaque position du stick droit pendant la visée, avant le suivi de la pose. */
internal fun MainActivity.apprendreFrein(jeu: String, x: Float, y: Float) { val f = FreinAppris; if (!EffetGyro.adapte || !f.apprend(jeu)) return
    val m = f.mesures.getOrPut(jeu) { MesureFrein() }; m.noter(x, y, System.currentTimeMillis(), !EffetGyro.suivi.pose, f.moment(jeu)); val avis = m.avis() ?: return
    f.mesures.remove(jeu); jugerCotes(jeu, m.cotes, false); jugerCotes(f.vertical(jeu), m.hautBas, true); if (!f.accepte(jeu, avis)) return; val a = f.moment(jeu); val b = f.suivant(a, avis); if (a == b) return
    f.moments[jeu] = b; faP().edit().putLong(f.CLE + jeu, b).apply()
    noterJournal("Stick droit", "frein de la visée, appris", "${m.depasses} longues poussées dépassées, ${m.courts} trop courtes : il freine plus ${if (avis > 0) "tôt" else "tard"}, à ${f.texte(jeu)}", false) }
private fun MainActivity.jugerCotes(jeu: String, n: IntArray, v: Boolean) { val f = FreinAppris; val c = f.comptes.getOrPut(jeu) { IntArray(4) }; for (i in 0..3) c[i] += n[i]; val avis = f.avisCotes(c) ?: return; f.comptes.remove(jeu)
    val a = f.ecarts[jeu] ?: 0; val b = (a + avis).coerceIn(-3, 3); if (a == b) return; f.ecarts[jeu] = b; faP().edit().putInt(f.CLE_COTE + jeu, b).apply()
    noterJournal("Stick droit", if (v) "frein de la visée, haut et bas" else "frein de la visée, gauche et droite", "dépassées : ${c[0]} sur ${c[0] + c[1]} ${if (v) "en bas" else "à gauche"}, ${c[2]} sur ${c[2] + c[3]} ${if (v) "en haut" else "à droite"} · ${f.texteCotes(jeu)}", false) }
internal fun FreinAppris.texteCotes(jeu: String?): String { val v = jeu != null && jeu.endsWith(" haut-bas"); val e = jeu?.let { ecarts[it] } ?: 0; return if (e == 0) "même frein des deux côtés" else "il freine ${"0,%02d".format((kotlin.math.abs(e) * PAS / 10L))} s plus tôt vers ${if (v) (if (e > 0) "le bas" else "le haut") else if (e > 0) "la gauche" else "la droite"}" }
