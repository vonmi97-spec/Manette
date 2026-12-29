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
internal fun MainActivity.lireViseeSeule() { val x = ViseeSeule; lireViseeGyro(); lireVitesses(); lireScores(); x.crans.clear(); for ((j, _) in TripleCamera.VISEE) if (vsP().contains(x.CLE + j)) x.crans[j] = vsP().getInt(x.CLE + j, x.DEPART).coerceIn(0, x.CRANS - 1) }
/** À chaque position reçue du stick droit. Kingdom Come 2 n'y est pas : son stick droit y choisit la direction d'attaque. */
internal fun MainActivity.suiviViseeSeule(x: Float, y: Float) { val v = ViseeSeule; if (!Visee.precise || modePrudent() || EnLigne.actif) return
    val jeu = jeuADegres() ?: return; val g = TripleCamera.VISEE[jeu] ?: return; if (jeu == "kcd2") return
    val t = System.currentTimeMillis(); val tenue = gachetteTenue[g] && t - gachetteAppui[g] >= 300L; val m = v.mesures.getOrPut(jeu) { MesureVisee() }
    if (tenue) { m.noter(x, y, t); ScoreVitesse.mesure.noter(kotlin.math.hypot(x, y), t) }; if (v.passe(tenue)) { garderScore(jeu); m.coupure(); jugerVisee(jeu, m) } }
/** 22.5 : le réglage tout seul n'agit que si le joueur l'a choisi pour ce jeu. */
private fun MainActivity.jugerVisee(jeu: String, m: MesureVisee) { val v = ViseeSeule; val avis = m.avis() ?: return; v.mesures.remove(jeu); v.totaux.getOrPut(jeu) { IntArray(2) }.let { it[0] += m.depasses; it[1] += m.courts }; if (!viseeAuto(jeu)) return; if (!v.sens.getOrPut(jeu) { ViseeSeule.Sens() }.suivre(avis)) return
    val a = v.cran(jeu); val b = (a + avis).coerceIn(v.mini(jeu), v.CRANS - 1); if (a == b) return; FreinAppris.mesures.remove(jeu)
    if (ViseeGyro.est(jeu)) { ViseeGyro.crans[jeu] = b; vsP().edit().putInt(ViseeGyro.CLE_CRAN + jeu, b).apply() } else { v.crans[jeu] = b; vsP().edit().putInt(v.CLE + jeu, b).apply() }
    noterJournal("Stick droit", "visée précise, réglée seule", "${m.depasses} fois dépassé, ${m.courts} fois trop court : ${if (avis > 0) "un cran plus lente" else "un cran plus rapide"} (cran ${v.texte(jeu, b)})", false) }
internal fun MainActivity.detailViseeSeule(): String { val v = ViseeSeule; val j = jeuADegres(); return (if (j != null && viseeAuto(j)) "Se règle seule en jouant" else "Choisie par toi") + " : cran ${ViseeLente.texte(j)} (1 : la plus rapide)${if (ViseeGyro.est(j)) ", avec le gyroscope" else ""}" }

/**
 * 22.5 : « Pourquoi je choisis pas le cran moi-même ? » Il choisit, jeu par jeu ; l'appli ne bouge plus la vitesse sans son accord.
 * Le 29/12/2026, dans Horizon, le réglage tout seul était passé de 1 à 5 sur 7 en quatre pas, deux fois deux en une minute, pendant des combats difficiles : il ne regardait que les dépassements, pas le temps perdu.
 */
internal fun MainActivity.viseeAuto(jeu: String): Boolean = vsP().getBoolean("viseeAuto_$jeu", false)
internal fun MainActivity.ligneVitesseVisee(jeu: String): android.view.View { val v = ViseeSeule; val t = v.totaux[jeu]
    return ligne("🏹", "Vitesse de visée : ${ViseeLente.texte(jeu)}", (if (viseeAuto(jeu)) "Se règle seule en jouant" else "Choisie par toi") + ". 1 : la plus rapide" + (if (t == null || t[0] + t[1] < 20) "" else "\nDepuis l'ouverture : ${t[0]} fois dépassé, ${t[1]} fois trop court")) { choisirVitesseVisee(jeu) } }
/** Le nom de chaque vitesse (fonction pure, testée). */
internal fun nomVitesse(i: Int, n: Int): String = "${i + 1} · " + (if (i == 0) "la plus rapide" else VITESSES.getOrElse(i - (n - 7)) { "très rapide, pour le vrai gyroscope" })
private val VITESSES = listOf("très vive", "rapide", "équilibrée", "posée", "fine", "très fine", "la plus lente")
/** 22.6 : à quoi elle sert (fonction pure, testée). */
internal fun aideVitesse(i: Int, n: Int, moitie: Int): String = listOf("tu arrives vite, tu dépasses plus facilement", "pour les cibles qui bougent", "un peu de tout, le réglage de départ", "pour prendre ton temps", "pour les cibles loin et petites", "tout petits gestes seulement", "il faut pousser loin pour tourner").getOrElse(i - (n - 7)) { "avec le poignet pour finir" } + "\nStick à moitié : $moitie % de la vitesse"
internal fun MainActivity.choisirVitesseVisee(jeu: String) { val v = ViseeSeule; val mini = v.mini(jeu); val n = v.CRANS - mini; val auto = viseeAuto(jeu); val l = ViseeLente; val plus = if (DeclicVisee.possible(jeu)) l.COMBIEN else 0; fun moitie(c: Int) = CurvePoints.at(Visee.courbe(AntiRebond.zonePour(1, jeu), c), 50)
    dialogue().setTitle("Vitesse de visée").setSingleChoiceItems((List(n) { (if (plus > 0 && it == n - 1) "${it + 1} · très lente" else nomVitesse(it, n)) + "\n" + aideVitesse(it, n, CurvePoints.at(Visee.courbe(AntiRebond.zonePour(1, jeu), it + mini), 50)) + ScoreVitesse.texte(ScoreVitesse.comptes[ScoreVitesse.cle(jeu, it + mini)]) } + List(plus) { "${n + it + 1} · ${l.NOMS[it]}\nstick à fond : ${l.PARTS[it + 1]} % de la vitesse, à moitié : ${moitie(v.CRANS - 1) * l.PARTS[it + 1] / 100} %" } + "L'appli choisit en jouant\nelle change la vitesse selon tes gestes").toTypedArray(), if (auto) n + plus else v.cran(jeu) - mini + l.de(jeu)) { d, i -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }; if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2, puis recommence"); return@setSingleChoiceItems }
        val e = vsP().edit().putBoolean("viseeAuto_$jeu", i == n + plus); garderViseeLente(jeu, if (i in n until n + plus) i - n + 1 else 0); if (i < n + plus) { val c = minOf(i, n - 1) + mini; if (ViseeGyro.est(jeu)) { ViseeGyro.crans[jeu] = c; e.putInt(ViseeGyro.CLE_CRAN + jeu, c) } else { v.crans[jeu] = c; e.putInt(v.CLE + jeu, c) } }; e.apply()
        v.mesures.remove(jeu); v.totaux.remove(jeu); v.sens.remove(jeu); FreinAppris.mesures.remove(jeu); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        val dit = if (i == n + plus) "l'appli choisit" else "${i + 1} sur ${n + plus}"; noterJournal("Stick droit", "vitesse de visée, choisie", dit, false); toast("Vitesse de visée : $dit"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
