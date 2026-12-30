package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 24.8 : durcir le gyroscope (son idée). Après un premier geste, le stick droit résiste : il faut pousser plus loin pour bouger autant, comme une toupie. En visant et sur la caméra des jeux d'aventure.
 * Toute la courbe est décalée vers le bord, le maximum ne bouge pas. Rejoué sur ses gestes qui suivent à moins de 0,6 s dans Horizon, chemin gardé aux crans 2 à 5 :
 * visée, petits gestes 77, 56, 29, 10 % ; vrais gestes 84, 68, 52, 39 %, en retard de 15, 31, 48, 63 ms. Caméra, petits gestes 57, 34, 16, 5 % ; vrais gestes 93, 86, 78, 68 %.
 * Un geste qui continue dans le même sens retrouve la vitesse d'approche, comme avant ; l'arc bandé n'est pas durci. Pas dans 2K26 et FC 24 : leurs dribbles s'enchaînent par petits gestes.
 */
internal object GyroDur { const val DEPART = 1; val niveaux = java.util.concurrent.ConcurrentHashMap<String, Int>(); private val EXPOSANTS = listOf(1.0, 0.85, 0.70, 0.55, 0.42)
    val TITRES = listOf("normal", "ferme", "dur", "très dur", "bloqué"); val AIDES = listOf("comme avant", "les petites retouches bougent un quart de moins", "elles bougent moitié moins", "elles bougent trois fois moins", "seuls les vrais gestes bougent encore le viseur")
    /** 26.1 : avec le déclic seul, le gyroscope est le premier étage du stick droit : toujours fin, sans attendre un geste. Sa dureté en règle la force ; 2, le départ, ne change rien. */
    private val FORCES = listOf(1.25f, 1f, 0.75f, 0.5f, 0.3f)
    val AIDES_ETAGE = listOf("le début du stick droit réagit un quart de plus", "le début du stick droit reste fin, comme au départ", "le début réagit un quart de moins", "le début réagit deux fois moins", "le début bouge à peine, il faut aller au déclic")
    /** 26.5 : où durcir (sa demande) : 0 stick droit, 1 stick gauche, 2 les deux. À gauche, c'est le palier de marche des jeux d'aventure ; la course ne bouge pas. 2K26 et FC 24 n'ont pas de palier à gauche : toujours à droite. */
    val OU = listOf("stick droit", "stick gauche", "les deux sticks"); val lieux = java.util.concurrent.ConcurrentHashMap<String, Int>(); fun cleOu(jeu: String) = "gyroOu_$jeu"
    val AIDES_OU = listOf("le début de la visée et de la caméra", "la marche lente ; la course ne change pas", "la visée, la caméra et la marche lente")
    fun choixOu(jeu: String?) = jeu != null && jeu in JEUX && jeu !in PoseSport.JEUX && jeu in DeclicSeul.JEUX
    fun ou(jeu: String?): Int = if (!choixOu(jeu)) 0 else lieux[jeu!!] ?: 0
    val AIDES_GAUCHE = listOf("tu marches un quart plus vite", "tu marches comme au départ", "tu marches un quart moins vite", "tu marches deux fois moins vite", "tu avances à peine, il faut aller au déclic")
    fun etage(jeu: String?, side: Int = 1): Float = if (jeu == null || jeu !in JEUX || !EffetGyro.actif || ou(jeu) == 1 - side) 1f else if (side == 0 && ou(jeu) == 0) 1f else FORCES[de(jeu)]
    val JEUX: Set<String> = EffetGyro.JEUX + TripleCamera.EXPLORATION + PoseSport.JEUX   // 26.2 : 2K26 et FC 24 aussi, dans le premier étage du déclic
    fun cle(jeu: String) = "gyroDur_$jeu"
    fun de(jeu: String?) = if (jeu == null || jeu !in JEUX || !EffetGyro.actif) 0 else niveaux[jeu] ?: DEPART
    /** La même courbe décalée vers le bord ; ses deux bouts ne bougent pas (fonction pure, testée). */
    fun durcir(c: List<Pair<Int, Int>>, n: Int): List<Pair<Int, Int>> { if (n !in 1..4 || c.size < 3) return c; var avant = c.first().first
        return c.mapIndexed { i, (x, y) -> if (i == 0 || i == c.size - 1) x to y else { avant = Math.round(100 * Math.pow(x / 100.0, EXPOSANTS[n])).toInt().coerceIn(avant + 1, 100 - (c.size - 1 - i)); avant to y } } }
    fun octets(b: ByteArray, n: Int): ByteArray { val k = b.getOrNull(0)?.toInt() ?: return b; if (k < 3 || b.size < 1 + 2 * k) return b; return EnLigne.octets(durcir(List(k) { (b[1 + 2 * it].toInt() and 0xFF) to (b[2 + 2 * it].toInt() and 0xFF) }, n)) }
    /** La caméra des jeux d'aventure, gâchettes lâchées ; The Witcher 3 a déjà l'effet sur la sienne (fonction pure, testée). */
    fun camera(jeu: String?, side: Int, gachette: Boolean): Boolean = side == 1 && !gachette && jeu in TripleCamera.EXPLORATION && jeu !in EffetGyro.CAMERA && de(jeu) > 0 }
private fun MainActivity.gdP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireGyroDur() { val x = GyroDur; x.niveaux.clear(); x.lieux.clear(); for (j in x.JEUX) if (gdP().contains(x.cleOu(j))) x.lieux[j] = gdP().getInt(x.cleOu(j), 0).coerceIn(0, 2)
    for (j in x.JEUX) if (gdP().contains(x.cle(j))) x.niveaux[j] = gdP().getInt(x.cle(j), x.DEPART).coerceIn(0, 4) }
internal fun MainActivity.ligneGyroDur(jeu: String): View { val x = GyroDur; val n = x.de(jeu)
    return ligne("🪨", "Gyroscope : dureté ${n + 1} sur 5, ${x.TITRES[n]}" + (if (x.choixOu(jeu)) " · ${x.OU[x.ou(jeu)]}" else ""), if (!EffetGyro.actif) "Allume d'abord l'effet gyroscope" else if (jeu in PoseSport.JEUX && !DeclicSeul.stick(jeu, 1)) "Sa dureté agit en Nerveux et en Éclair" else if (DeclicSeul.stick(jeu, 1)) "Dans le déclic : ${aideGyro(jeu, n)}" else "Juste après un geste : ${x.AIDES[n]}" + (if (x.ou(jeu) == 0) "" else ". Stick gauche : agit en Nerveux et en Éclair")) { if (EffetGyro.actif) { if (x.choixOu(jeu)) choisirGyroOu(jeu) else choisirGyroDur(jeu) } else choisirEffetGyro() } }
private fun aideGyro(jeu: String, n: Int): String { val x = GyroDur; return when (x.ou(jeu)) { 0 -> x.AIDES_ETAGE[n]; 1 -> x.AIDES_GAUCHE[n]; else -> x.AIDES_ETAGE[n] + " ; " + x.AIDES_GAUCHE[n] } }
private fun MainActivity.choisirGyroOu(jeu: String) { val x = GyroDur
    dialogue().setTitle("🪨 Où durcir le gyroscope ?").setSingleChoiceItems(Array(3) { "${x.OU[it].replaceFirstChar { c -> c.uppercase() }}\n${x.AIDES_OU[it]}" }, x.ou(jeu)) { d, k -> d.dismiss(); if (k != x.ou(jeu)) { x.lieux[jeu] = k; gdP().edit().putInt(x.cleOu(jeu), k).apply()
            oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L); noterJournal("Gyroscope", "où durcir, choisi", x.OU[k], false); rebuildKeepScroll() }
        choisirGyroDur(jeu) }.setNegativeButton("Fermer", null).show() }
private fun MainActivity.choisirGyroDur(jeu: String) { val x = GyroDur
    dialogue().setTitle("🪨 Dureté du gyroscope" + (if (x.choixOu(jeu)) " : ${x.OU[x.ou(jeu)]}" else "")).setSingleChoiceItems(Array(5) { "${it + 1} · ${x.TITRES[it]}\n${if (DeclicSeul.stick(jeu, 1)) aideGyro(jeu, it) else x.AIDES[it]}" }, x.de(jeu)) { d, n -> d.dismiss(); x.niveaux[jeu] = n; gdP().edit().putInt(x.cle(jeu), n).apply()
        if (DeclicSeul.stick(jeu, 1)) { oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L) }
        noterJournal("Gyroscope", "dureté du gyroscope, choisie", "${n + 1} sur 5", false); toast("Dureté du gyroscope : ${n + 1}, ${x.TITRES[n]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
