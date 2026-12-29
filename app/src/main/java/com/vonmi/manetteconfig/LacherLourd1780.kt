package com.vonmi.manetteconfig

import android.content.Context

/**
 * 17.8 : lâcher lourd du stick gauche. Après une course à fond, la force tombe d'un coup dès que le pouce revient, comme un poids qu'on lâche.
 * L'arrêt net d'avant coupait vers 48 à 67 % de course ; avec la fermeté « extrême + », la courbe normale coupe déjà là : il ne servait plus à rien (91 ms dans les deux cas pour passer sous 25 % de force).
 * Calculé sur ses lâchers (1 993 dans FC 24, 1 123 dans NBA 2K26, 1 169 dans Dragon Age) : « lourd » 74, 73 et 75 ms ; « très lourd » 61, 60 et 62 ms.
 * En échange, quand le pouce se relâche sans vouloir s'arrêter, la force tombe sous 25 % dans 29 puis 35 % des cas au lieu de 18 (FC 24).
 * 17.9, stick droit : la caméra des jeux d'aventure après un grand mouvement (1 738 lâchers dans Dragon Age) : 60 ms, « lourd » 45, « très lourd » 42 ; la caméra file deux fois moins loin après le lâcher.
 * FC 24 a déjà mieux (geste immédiat), et le tir de NBA 2K26 garde son moment de lâcher : rien n'y change.
 * 17.9, R2 tenue : avec la fermeté, le lâcher net rendait la force plus tard (152 ms) que la courbe normale (134) ; « lourd » 120, « très lourd » 110 (442 lâchers dans FC 24).
 * Aucune écriture de plus : c'est la courbe de l'arrêt net qui change. Le réglage en ligne n'a pas d'arrêt net : il n'y agit pas.
 */
internal object LacherLourd {
    val NOMS = listOf("comme maintenant", "lourd", "très lourd"); @Volatile var niveau = 0; @Volatile var droit = 0; @Volatile var r2 = 0
    fun de(side: Int) = if (side == 0) niveau else droit
    /** Course où la force est presque nulle, puis où elle est entière. */
    private val COUPES = listOf(null, 62 to 76, 68 to 80)
    private val REGLES = setOf("tq_arretlarge", ArretNet.REGLAGE, ArretNet.REGLAGE_VIF)
    /** Courbe à poser à la place de l'arrêt net, null : rien à changer (fonction pure, testée). */
    fun courbe(side: Int, regle: String?, niveau: Int): List<Pair<Int, Int>>? { val (a, b) = COUPES.getOrNull(niveau) ?: return null
        if (regle == null || regle.substringAfter(":").substringBefore("__") !in (if (side == 0) REGLES else setOf(ArretNet.REGLAGE_CAMERA))) return null
        return coupe(a, b) }
    private val COUPES_R2 = listOf(null, 52 to 65, 60 to 72)
    /** R2 tenue, à la place du lâcher net (fonction pure, testée). */
    fun gachette(niveau: Int): List<Pair<Int, Int>>? = COUPES_R2.getOrNull(niveau)?.let { coupe(it.first, it.second) }
    /** Course de R2 à partir de laquelle la courbe peut se poser sans couper l'appui (fonction pure, testée). */
    fun minimumR2(niveau: Int): Int = COUPES_R2.getOrNull(niveau)?.let { it.second + 3 } ?: 0
    internal fun coupe(a: Int, b: Int): List<Pair<Int, Int>>? { val m = (a + b) / 2; return CurvePoints.clean(listOf(0 to 0, a / 4 to 1, a / 2 to 1, a * 3 / 4 to 2, a to 3, m to 51, b to 100, b + (100 - b) / 4 to 100, b + (100 - b) / 2 to 100, b + (100 - b) * 3 / 4 to 100, 100 to 100)) }
    /**
     * 19.0, à sa demande : NBA 2K26, stick droit. Le tir tenu vers le bas (tir à part) passe au lâcher lourd ; les autres tirs tenus ont déjà plus sec, le relâchement net.
     * Calculé sur 282 tirs vers le bas : la force passe sous la moitié 19 ms après le début du lâcher (très lourd 16), contre 67 avec les quatre temps. Le tir part donc plus tôt : son moment de lâcher change.
     */
    @Volatile var nba = 0
    fun tir(): List<Pair<Int, Int>>? = COUPES.getOrNull(nba)?.let { coupe(it.first, it.second) }
    fun signature(side: Int) = if (de(side) > 0) "|ll${de(side)}" else ""
    fun signatureG(side: Int) = if (side == 1 && r2 > 0) "|lr$r2" else ""
}
private fun MainActivity.llP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireLacherLourd() { val x = LacherLourd; x.niveau = llP().getInt("lacherLourd", 0).coerceIn(0, 2); Centrifuge.actif = llP().getBoolean(Centrifuge.CLE, false); x.droit = llP().getInt("lacherLourdD", 0).coerceIn(0, 2); x.nba = llP().getInt("lacherLourdNba", 0).coerceIn(0, 2); x.r2 = llP().getInt("lacherLourdR2", 0).coerceIn(0, 2) }
/** 0 : stick gauche, 1 : stick droit, 2 : R2. */
internal fun detailLacherLourd(i: Int): String = when (i) { 0 -> "Quand tu lâches après une course à fond : "; 1 -> "Quand la caméra s'arrête après un grand mouvement : "; else -> "Quand tu lâches R2 après l'avoir tenue : " } + LacherLourd.NOMS[when (i) { 0 -> LacherLourd.niveau; 1 -> LacherLourd.droit; else -> LacherLourd.r2 }] + (if (i == 0 && Centrifuge.actif && LacherLourd.niveau > 0) " + force centrifuge" else "")
internal fun MainActivity.choisirLacherLourd(i: Int) { val x = LacherLourd; val (a, b, c) = listOf(Triple(91, 74, 61), Triple(60, 45, 42), Triple(152, 120, 110))[i]; val nom = listOf("Stick gauche", "Stick droit", "R2")[i]
    val garde = listOf("garde bien le pouce au bord en courant", "garde bien le pouce au bord en tournant", "garde R2 bien enfoncée")[i]
    dialogue().setTitle("$nom : le lâcher").setSingleChoiceItems(arrayOf("Comme maintenant\nla force tombe en $a ms environ", "Lourd\nenviron $b ms", "Très lourd\nenviron $c ms ; $garde") + (if (i == 0) arrayOf("Lourd + force centrifuge\nlâcher net, et la force tient mieux dans les virages et 1 s après ; plus d'écritures en jeu") else emptyArray()), when (i) { 0 -> if (x.niveau == 1 && Centrifuge.actif) 3 else x.niveau; 1 -> x.droit; else -> x.r2 }) { d, n -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
        llP().edit().putInt(listOf("lacherLourd", "lacherLourdD", "lacherLourdR2")[i], if (n == 3) 1 else n).also { if (i == 0) it.putBoolean(Centrifuge.CLE, n == 3) }.apply(); lireLacherLourd(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        val dit = if (n == 3) "lourd + force centrifuge" else x.NOMS[n]; noterJournal(nom, "lâcher", dit, false); toast("$nom, lâcher : $dit"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
internal fun detailLacherNba(): String = if (!TirAPart.actif(TirAPart.JEU)) "Le tir à part est éteint : tes tirs tenus ont déjà le relâchement net, plus sec" else "Quand tu lâches un tir tenu vers le bas : " + (if (LacherLourd.nba == 0) "comme maintenant (tir à part ${TirAPart.NOMS[TirAPart.niveau]})" else LacherLourd.NOMS[LacherLourd.nba])
internal fun MainActivity.choisirLacherNba() { val x = LacherLourd; if (!TirAPart.actif(TirAPart.JEU)) { toast(detailLacherNba()); return }
    dialogue().setTitle("Stick droit : le lâcher dans 2K26").setSingleChoiceItems(arrayOf("Comme maintenant\ntir à part ${TirAPart.NOMS[TirAPart.niveau]}", "Lourd\nle tir vers le bas part plus tôt, environ 50 ms avant les quatre temps", "Très lourd\nà peine plus tôt ; garde bien le stick au bord"), x.nba) { d, n -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
        llP().edit().putInt("lacherLourdNba", n).apply(); lireLacherLourd(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal("Stick droit", "lâcher 2K26", x.NOMS[n], false); toast("Stick droit, 2K26 : ${x.NOMS[n]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
