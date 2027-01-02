package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 28.0 : « stick droit, la visée, faut l'améliorer ». Avec le déclic, la caméra passe de 18 à 100 % entre 45 et 60 % de course, et ses visées d'Horizon y passent 17 % du temps.
 * Rejoué sur 657 visées : pouce presque immobile, la caméra saute de plus de 15 % dans 16 cas sur 100 avec le déclic, 6 en souple, 0 en très souple. Grands gestes : 106 ms, 113, 145.
 * En échange, sous 45 % de course, le souple bouge un peu plus sous le pouce (2,5 % au lieu de 1,4). Jeux d'aventure seulement ; 2K26 garde son tir, FC 24 ses gestes.
 */
internal object ViseeSouple { const val CLE = "viseeSouple2800"; val NOMS = listOf("Déclic", "Souple", "Très souple", "4 vitesses", "Souris"); const val BOITE = 4; const val SOURIS = 5
    /** Ce que chaque bouton pose ; 3 est la courbe de la visée à part. */
    val NIVEAUX = listOf(0, 1, 2, BOITE, SOURIS); val JEUX = TripleCamera.EXPLORATION
    @Volatile var niveau = 1
    val AIDES = listOf("La caméra passe d'un coup de lente à rapide. Comme avant", "Moins de sauts de caméra en visant, grands gestes presque aussi rapides", "Aucun saut : le plus facile à doser, mais les grands gestes arrivent un peu plus tard", "Quatre crans : viser, suivre doucement, suivre vite, tourner. Ton pouce peut trembler dans un cran, la vitesse bouge très peu", "Le début suit ton pouce en ligne droite, comme une souris, puis le déclic")
    /** 28.1 : la visée à part : plus de course pour doser ; toute la force à 80 % au plus, là où l'anneau arrête son pouce. */
    private fun visee(lo: Int, part: Float): List<Pair<Int, Int>> { val k = part.coerceIn(0.5f, 1f); val x = listOf(8, 24, 42, 56, 66, 74, 80); val y = listOf(1, maxOf(2, Math.round(lo * 0.33f)), maxOf(3, Math.round(lo * 0.83f))) + listOf(0.11f, 0.366f, 0.707f, 1f).map { Math.round(lo + (100 - lo) * it) }
        val r = arrayListOf(0 to 0); for (i in x.indices) r.add(maxOf(Math.round(x[i] * k), r.last().first + 1) to y[i]); val d = r.last().first; for (i in 1..3) r.add(d + (100 - d) * i / 3 to 100); return r }
    /** 28.5 : la boîte à quatre vitesses (son accord du 31/12). Rejouée sur ses visées d'Horizon : pouce tenu, vitesse constante 69 % du temps au lieu de 48 en souple ; la caméra bouge de 3,9 au lieu de 5,3 ; grand geste 132 ms, pareil. */
    private fun boite(lo: Int, part: Float): List<Pair<Int, Int>> { val k = part.coerceIn(0.4f, 1.55f); val un = maxOf(2, Math.round(lo * 0.34f)); val deux = maxOf(un + 2, lo - 1); val trois = Math.round(deux + (100 - deux) * 0.30f)
        val r = arrayListOf(0 to 0); for ((x, y) in listOf(5 to 1, 8 to un, 24 to un + 1, 27 to deux, 40 to deux + 1, 43 to trois, 56 to trois + 1, 60 to 100)) r.add(maxOf(Math.round(x * k), r.last().first + 1) to y); val d = r.last().first; for (i in 1..2) r.add(d + (100 - d) * i / 2 to 100); return r }
    /**
     * 30.4 : « peut-être un déclic souris, fais un test ». Un début en ligne droite jusqu'à la moitié de la course, puis le déclic. Rejouée sur 1164 visées d'Horizon, contre la souple :
     * pouce tenu, la caméra bouge de 2,4 au lieu de 5,3 ; sauts de plus de 10 % : 5 cas sur 100 au lieu de 18 ; elle glisse pareil au lâcher ; grand geste 149 ms au lieu de 130. Caméra : 2,3 au lieu de 4,6, grand geste 94 ms au lieu de 89.
     * 30.5 : « tu oublies que j'ai des anneaux ». Toute la force à 64 % au lieu de 70 : avec ses anneaux, 31 grands gestes de visée sur 100 n'arrivaient pas à 80 %, 18 maintenant, 15 en souple. Visées avec anneau : la caméra bouge de 3,5 au lieu de 5,4 en souple, grand geste 90 ms, pareil.
     */
    /**
     * 30.9 : « je suis sûr que tu peux allonger la ligne encore ». Fin de la ligne droite, puis toute la force. Rejoué sur ses 977 visées sans anneau, de la normale à la maximum :
     * pouce tenu, la caméra bouge de 4,1, 1,4, 1,0, 0,9 ; grand geste 104, 117, 134, 138 ms ; grands gestes qui n'arrivent pas à la vitesse rapide : 4, 16, 30, 38 sur 100. Avec l'anneau, seule la normale convient.
     */
    val LIGNES = listOf(48 to 64, 56 to 74, 66 to 84, 72 to 90); val NOMS_LIGNES = listOf("Normale", "Longue", "Très longue", "Max"); const val CLE_LIGNE = "sourisLigne3090"; @Volatile var ligne = 0
    val AIDES_LIGNES = listOf("La seule qui convient avec l'anneau", "Visée bien plus stable, grands gestes un peu plus lents", "Très stable, mais il faut pousser presque au bout pour tourner vite", "La plus longue : toute la force seulement tout au bout")
    /** 31.7 : « faudrait intégrer les 8 lignes » : après les quatre longueurs, les quatre forces de la visée de FC 24. Elles ne suivent ni la finesse ni la vitesse de la caméra. */
    private fun souris(lo: Int, part: Float, l: Int = ligne): List<Pair<Int, Int>> { if (l >= 8) return SourisStick.touteDroite(AnneauGauche.niveau, SourisStick.DROITES[(l - 8).coerceIn(0, 2)]); if (l >= 4) return SourisStick.visee(AnneauGauche.niveau, SourisStick.FORCES[(l - 4).coerceIn(0, 3)]); val (a, b) = LIGNES[l.coerceIn(0, 3)]; val k = part.coerceIn(0.4f, 95f / b); val e = b - a; val x = listOf(6, 6 + (a - 6) / 3, 6 + 2 * (a - 6) / 3, a, a + Math.round(0.28f * e), a + Math.round(0.56f * e), a + Math.round(0.78f * e), b); val y = listOf(1, Math.round(1 + (lo - 1) * (x[1] - 6) / (a - 6f)), Math.round(1 + (lo - 1) * (x[2] - 6) / (a - 6f)), lo) + listOf(0.24f, 0.54f, 0.8f, 1f).map { Math.round(lo + (100 - lo) * it) }
        val r = arrayListOf(0 to 0); for (i in x.indices) r.add(maxOf(Math.round(x[i] * k), r.last().first + 1) to y[i]); val d = r.last().first; for (i in 1..2) r.add(d + (100 - d) * i / 2 to 100); return r }
    /** Les quatre longueurs, pour le stick gauche de FC 24 (fonction pure, testée). */
    fun longueur(l: Int) = souris(18, 1f, l.coerceIn(0, 3))
    /** Même force que le déclic à la fin de l'étage fin, puis une montée régulière au lieu d'un saut (fonction pure, testée). */
    fun courbe(niveau: Int, finesse: Int, part: Float, dur: Float = 1f): List<Pair<Int, Int>> { val lo = Math.round(DeclicSeul.FINESSES[finesse.coerceIn(1, 10) - 1] * dur).coerceIn(4, 60); val doux = niveau >= 2
        if (niveau == 3) return visee(lo, part); if (niveau == BOITE) return boite(lo, part); if (niveau == SOURIS) return souris(lo, part); val x = if (doux) listOf(8, 24, 40, 52, 62, 72, 80) else listOf(8, 22, 38, 46, 52, 58, 65); val k = part.coerceIn(0.4f, 95f / x.last()); val f = if (doux) listOf(0.146f, 0.415f, 0.756f, 1f) else listOf(0.195f, 0.44f, 0.73f, 1f)
        val y = listOf(1, maxOf(2, Math.round(lo * (if (doux) 0.45f else 0.4f))), lo) + f.map { Math.round(lo + (100 - lo) * it) }
        val r = arrayListOf(0 to 0); for (i in x.indices) r.add(maxOf(Math.round(x[i] * k), r.last().first + 1) to y[i]); val d = r.last().first; for (i in 1..3) r.add(d + (100 - d) * i / 3 to 100); return r } }
private fun MainActivity.vsP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireViseeSouple() { ViseeSouple.ligne = vsP().getInt(ViseeSouple.CLE_LIGNE, 0).coerceIn(0, 10); ViseeSouple.niveau = vsP().getInt(ViseeSouple.CLE, 1).let { if (it in ViseeSouple.NIVEAUX) it else 1 } }
/** Dans Jouer, pour les jeux d'aventure ; rien quand une seule courbe ne tient pas le stick droit. */
internal fun MainActivity.carteViseeSouple(jeu: String): View? { val x = ViseeSouple; if (jeu !in x.JEUX || !DeclicSeul.stick(jeu, 1)) return null
    return card(title("🎯 Visée du stick droit"), chipRow(x.NOMS.take(3), x.NIVEAUX.indexOf(x.niveau), ACCENT2) { choisirViseeSouple(x.NIVEAUX[it]) }, chipRow(x.NOMS.drop(3), x.NIVEAUX.indexOf(x.niveau) - 3, ACCENT2) { choisirViseeSouple(x.NIVEAUX[it + 3]) }, body(x.AIDES[x.NIVEAUX.indexOf(x.niveau).coerceAtLeast(0)] + ". Dans tous tes jeux d'aventure"),
        *(if (x.niveau != x.SOURIS) emptyArray() else arrayOf<View>(body("Ligne toute droite, comme une vraie souris"), chipRow(SourisStick.NOMS_DROITES, x.ligne - 8, ACCENT) { choisirLigneSouris(it + 8) }, body("Ligne, par longueur"), chipRow(x.NOMS_LIGNES, x.ligne, ACCENT) { choisirLigneSouris(it) }, body("Ligne, par force"), chipRow(SourisStick.FORCES.map { "$it %" }, x.ligne - 4, ACCENT) { choisirLigneSouris(it + 4) }, body(SourisStick.aideLigne(x.ligne, true) + (if (x.ligne in 1..3 && AnneauGauche.niveau > 0) ". ⚠ Tu as dit que tu as l'anneau : tes grands gestes risquent d'être trop lents" else "")))),
        *(if (jeu !in ViseeAPart.JEUX) emptyArray() else arrayOf<View>(body("Visée à part, quand tu tiens ${if (TripleCamera.VISEE[jeu] == 1) "R2" else "L2"}"), chipRow(listOf("Éteinte", "Allumée"), if (ViseeAPart.actif) 1 else 0, ACCENT) { choisirViseeAPart(it == 1) }, body(if (ViseeAPart.actif) "Plus précise en visant ; les grands gestes y sont un peu plus lents. L'appli écrit cette courbe en jouant, stick au centre" else "Allume-la pour viser plus finement")))) }
private fun MainActivity.choisirLigneSouris(n: Int) { val x = ViseeSouple; if (n == x.ligne) return; if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours) { toast("Lâche L2 et R2, puis recommence"); return }
    vsP().edit().putInt(x.CLE_LIGNE, n).apply(); x.ligne = n; oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L); noterJournal("Réglage", "ligne de la souris", SourisStick.nomLigne(n), false); toast("🖱️ Ligne droite : ${SourisStick.nomLigne(n)}"); rebuildKeepScroll() }
private fun MainActivity.choisirViseeSouple(n: Int) { val x = ViseeSouple; if (n == x.niveau) return; if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours) { toast("Lâche L2 et R2, puis recommence"); return }
    vsP().edit().putInt(x.CLE, n).apply(); x.niveau = n; oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L); noterJournal("Réglage", "visée du stick droit", x.NOMS[x.NIVEAUX.indexOf(n)], false); toast("🎯 Visée : ${x.NOMS[x.NIVEAUX.indexOf(n)]}"); rebuildKeepScroll() }
