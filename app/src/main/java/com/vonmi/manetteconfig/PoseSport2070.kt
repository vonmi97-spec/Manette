package com.vonmi.manetteconfig

import android.content.Context

/**
 * 20.7 : l'effet des deux temps dans NBA 2K26 et FC 24, sur les deux sticks (sa demande). On n'y vise pas au stick : après un geste, le petit mouvement qui suit est affaibli pendant 0,6 s ; tout ce qui donne au moins 50 % de force ne change pas.
 * Rejoué sur ses parties : 849 vrais gestes enchaînés, aucun perdu ni retardé ; petits rebonds du stick gauche, 15 à 6 % de force ; 2K26, stick droit : 38 petits gestes, 27 au lieu de 38 passent encore 25 % de force.
 * Une courbe plus vive ou plus fine partout aurait coûté : la moitié des gestes enchaînés de 2K26 s'arrêtent sous 40 % de course. Jamais de zone écrite.
 */
internal class SuiviRetour { private var en = false; private var debut = 0L; private var pic = 0f
    /** Vrai quand le stick vient de revenir au centre après un vrai geste (classe pure, testée). */
    fun suivre(r: Float, t: Long): Boolean { if (!en) { if (r >= 0.16f) { en = true; debut = t; pic = r }; return false }
        if (r > pic) pic = r; if (r >= 0.10f) return false; en = false; return pic >= 0.5f && t - debut >= 30L }
    fun vider() { en = false } }
internal object PoseSport { const val CLE = "poseSport"; const val DUREE_MS = 600L; val JEUX = setOf("nba2k26", "fc24"); @Volatile var actif = false; var poses = 0; var boucle = false
    /**
     * 20.9 : le stick gauche des jeux d'aventure aussi (sa demande), gâchettes lâchées. Rejoué dans Dragon Age et Horizon : 586 vraies relances, aucune perdue ni retardée ; 145 petits rebonds affaiblis.
     * Pas en F1 : ce stick y tient le volant, une courbe qui change ferait bouger la voiture.
     */
    val GAUCHE: Set<String> = JEUX + ArretNet.AVENTURE
    /** L'effet agit-il sur ce stick, dans ce jeu, en ce moment ? (fonction pure, testée) */
    fun agit(jeu: String?, side: Int, gachette: Boolean): Boolean = jeu != null && (jeu in JEUX || side == 0 && jeu in GAUCHE && !gachette)
    class Cote { val suivi = SuiviRetour(); var ou = -1; var source = -1; var base: ByteArray? = null; var fin = 0L; var refaites = 0 }
    val cotes = List(2) { Cote() }
    /** La même courbe, plus faible sous 50 % de force ; null : ce n'est pas une courbe (fonction pure, testée). */
    fun adoucir(b: ByteArray): ByteArray? { val n = b.getOrNull(0)?.toInt() ?: return null; if (n < 2 || b.size < 1 + 2 * n) return null
        return b.copyOf().also { for (i in 0 until n) { val y = it[2 + 2 * i].toInt() and 0xFF; if (y < 50) it[2 + 2 * i] = (y * y / 50).toByte() } } }
}
private fun MainActivity.psP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lirePoseSport() { lireSansSecousse(); PoseSport.actif = psP().getBoolean(PoseSport.CLE, true); for (c in PoseSport.cotes) { c.ou = -1; c.base = null; c.suivi.vider() } 
    // Les 20.5 et 20.6 pouvaient prendre une courbe provisoire pour une perte et couper l'écriture rapide : elle est rallumée une fois
    if (!psP().contains("sansReponse2070")) psP().edit().putBoolean("sansReponse2070", true).putBoolean("sansReponse", true).apply() }
private fun MainActivity.posePossible(side: Int): Boolean = !SlowMotion.actif && jeuAnticipation().substringBefore(".").let { j -> val g = gachetteTenue[0] || gachetteTenue[1]; !DeclicSeul.stick(j, side) && (PoseSport.actif && PoseSport.agit(j, side, g) || GyroDur.camera(j, side, g)) } && scuf.ready && !modePrudent() && !EnLigne.actif && !jeuTousEnCours && !bancActif
/** 20.7 : une courbe provisoire n'est pas une écriture perdue : la relecture en attente de ce bloc est annulée. */
internal fun MainActivity.ecrireProvisoire(p: Int, side: Int, voulu: ByteArray, rapide: Boolean) { val d = TirSansSecousse.filtrer(p, side, voulu); val k = cfgKey(0x63, p, side); attenteVerif.remove(k); envoiMs[k] = System.currentTimeMillis(); envoyerBlocs(p, mapOf("99:$side" to d), rapide && rafalePossible()); noterFilet(p, side) }
internal fun courbeProvisoire(): Boolean = SlowMotion.actif || EffetGyro.ou >= 0 || PoseSport.cotes.any { it.ou >= 0 } || TirSansSecousse.episodes.any { it.ou >= 0 }
/** Ce qui est écrit pour ce stick sur ce profil, en ce moment. */
internal fun MainActivity.courbeEcrite(p: Int, side: Int): ByteArray? = miroirs.firstOrNull { it.actif && it.slot == p }?.copie?.get("99:$side") ?: if (p == scufProfile) dernierEnvoi[cfgKey(0x63, p, side)]?.copyOf() else null

/** À chaque position reçue des sticks. */
internal fun MainActivity.suiviPoseSport(side: Int, x: Float, y: Float) { val c = PoseSport.cotes[side]; if (!posePossible(side)) { c.suivi.vider(); return }
    val t = System.currentTimeMillis(); if (!c.suivi.suivre(kotlin.math.hypot(x, y), t)) return
    if (side == 1 && (stickAFond[1] || tirAPartEnCours())) return
    c.fin = t; c.refaites = 0; if (c.ou < 0) poserSport(side) }
private fun MainActivity.poserSport(side: Int) { val c = PoseSport.cotes[side]; val p = miroirs.firstOrNull { it.actif }?.slot ?: scufProfile; val b = courbeEcrite(p, side) ?: return; val j = jeuAnticipation().substringBefore("."); val d = (if (GyroDur.camera(j, side, false)) GyroDur.octets(b, GyroDur.de(j)) else PoseSport.adoucir(b))?.takeIf { !it.contentEquals(b) } ?: return
    c.ou = p; c.source = scufProfile; c.base = b; PoseSport.poses++; ecrireProvisoire(p, side, d, true); surveillerSport() }
private fun MainActivity.surveillerSport() { val x = PoseSport; if (x.boucle) return; x.boucle = true
    main.postDelayed({ x.boucle = false; val t = System.currentTimeMillis(); for (s in 0..1) suiteSport(s, t); if (x.cotes.any { it.ou >= 0 }) surveillerSport() }, 50L) }
private fun MainActivity.suiteSport(side: Int, t: Long) { val c = PoseSport.cotes[side]; val p = c.ou; val b = c.base; if (p < 0 || b == null) return
    if (!scuf.ready) { c.ou = -1; c.base = null; return }
    if (p == c.source && dernierEnvoi[cfgKey(0x63, p, side)]?.contentEquals(b) != true) { c.ou = -1; c.base = null   // une règle a pris sa place : rien à remettre
        if (posePossible(side) && t - c.fin < 400L && c.refaites < 2 && !(side == 1 && (stickAFond[1] || tirAPartEnCours()))) { c.refaites++; poserSport(side) }; return }
    if (t - c.fin < PoseSport.DUREE_MS && posePossible(side)) return
    c.ou = -1; c.base = null; ecrireProvisoire(p, side, b, false) }
internal fun detailPoseSport(jeu: String) = if (PoseSport.actif && jeu !in PoseSport.JEUX) "Allumé : juste après une course ou un pas, les petits rebonds sont affaiblis. Tes vrais départs ne changent pas" else if (PoseSport.actif) "Allumé, sur les deux sticks : juste après un geste, les petits rebonds sont affaiblis. Tes vrais gestes ne changent pas" else "Éteint"
internal fun MainActivity.basculerPoseSport() { val on = !PoseSport.actif; psP().edit().putBoolean(PoseSport.CLE, on).apply(); PoseSport.actif = on; noterJournal("Sticks", "effet en deux temps", if (on) "allumé" else "éteint", false); toast(if (on) "Effet en deux temps allumé" else "Effet éteint"); rebuildKeepScroll() }
