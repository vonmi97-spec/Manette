package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 13.5 : réglage fixe pour jouer en ligne à 2K26. Une courbe par stick et par gâchette, écrite avant la partie ; plus aucun changement automatique, même si le téléphone reste connecté.
 * Degrés choisis sur 187 min de ses parties de 2K26 : le stick gauche passe 64 % du temps à fond ; maximum à 10°, il y arrive en 122 ms, à 13,5° en 179 ms, à 20,5° en 313 ms ; le droit, 69, 88 et 119 ms.
 * « Vif » : le maximum arrive plus tôt, pour rattraper une partie du retard d'internet ; moins de place pour doser.
 */
internal object EnLigne {
    const val JEU = "nba2k26"; const val CLE = "enLigne1350"; const val CLE_VERSION = "enLigneVersion"
    val NOMS = listOf("Équilibré", "Vif")
    @Volatile var actif = false; @Volatile var enCours = false; var version = 0; var etat = ""
    /** Quart, moitié, trois quarts, maximum en demi-degrés : [version][côté]. */
    private val DEGRES = listOf(listOf(listOf(6, 13, 20, 26), listOf(5, 11, 17, 24)), listOf(listOf(5, 10, 16, 21), listOf(4, 9, 14, 19)))
    fun degres(version: Int, side: Int): Map<Int, Int> = listOf(25, 50, 75, 98).zip(DEGRES[version.coerceIn(0, 1)][side]).toMap()
    /** Avec la fermeté et la latitude du joueur (fonction pure, testée). */
    fun regles(version: Int, side: Int, fermete: Int, latitude: Int, longitude: Int = Longitude.NORMALE) = NiveauxReguliers.repartir(AmplitudeS.adapter(Longitude.adapter(Latitude.adapter(Fermete.adapter(degres(version, side), fermete), latitude, JEU), longitude, JEU), AmplitudeS.niveaux.get(side), JEU), NiveauxReguliers.actif, JEU)   // 17.5, 17.7
    fun courbe(version: Int, side: Int, fermete: Int, latitude: Int, longitude: Int = Longitude.NORMALE, altitude: Int = Altitude.NORMALE) = (if (Sgl.agit(side, JEU, null)) Sgl.courbe(regles(version, side, fermete, latitude, longitude)) else null) ?: AnglesSticks.parAngles(regles(version, side, fermete, latitude, longitude).mapValues { CourseSticks.pourcent(it.value) }, altitude)
    /** Le bloc de la manette : le nombre de points, puis chaque point (fonction pure, testée). */
    fun octets(p: List<Pair<Int, Int>>) = byteArrayOf(p.size.toByte()) + ByteArray(p.size * 2) { i -> (if (i % 2 == 0) p[i / 2].first else p[i / 2].second).toByte() }
    fun enPlace(voulu: ByteArray, lu: ByteArray?) = lu != null && lu.size >= voulu.size + 3 && lu.copyOfRange(3, 3 + voulu.size).contentEquals(voulu)
}
private fun MainActivity.elP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireEnLigne() { EnLigne.version = elP().getInt(EnLigne.CLE_VERSION, 0).coerceIn(0, 1); EnLigne.actif = elP().getBoolean(EnLigne.CLE, false) }
private fun MainActivity.garderEnLigne(on: Boolean) { EnLigne.actif = on; elP().edit().putBoolean(EnLigne.CLE, on).putInt(EnLigne.CLE_VERSION, EnLigne.version).apply(); if (on) fileAuto.vider() }
/** Un jeu ou un pack se pose : le réglage en ligne n'est plus en place. */
internal fun MainActivity.quitterEnLigne(raison: String) { if (!EnLigne.actif || EnLigne.enCours) return; garderEnLigne(false); noterJournal("En ligne", "réglage fixe", "coupé : $raison", false) }
private fun MainActivity.octetsEnLigne(s: Int) = EnLigne.octets(EnLigne.courbe(EnLigne.version, s, Fermete.niveaux[s], Latitude.niveaux.get(s), Longitude.niveaux.get(s), Altitude.niveaux.get(s)))

internal fun MainActivity.choisirEnLigne() { val x = EnLigne
    fun ligne(v: Int) = (0..1).joinToString("\n") { s -> "${if (s == 0) "gauche" else "droit"} : maximum à ${CourseSticks.texteDegres(x.regles(v, s, Fermete.niveaux[s], Latitude.niveaux.get(s)).getValue(98))}" }
    dialogue().setTitle("Prêt pour le en ligne\nUne courbe fixe, plus rien ne change tout seul").setItems(arrayOf("Équilibré\nrapide, avec de la place pour doser\n${ligne(0)}", "Vif\nle maximum arrive plus tôt, pour rattraper un peu du retard d'internet\n${ligne(1)}")) { _, i -> poserEnLigne(i) }.setNegativeButton("Annuler", null).show() }

/** Écrit le réglage fixe en une fois, puis relit la manette avant de dire que c'est prêt. */
internal fun MainActivity.poserEnLigne(version: Int, silencieux: Boolean = false) { val x = EnLigne
    if (!scuf.ready) { toast("Connecte d'abord la manette : je dois vérifier ce qu'elle garde"); return }
    if (JEUX_REGLAGE.none { it.id == x.JEU && jeuReglageActif(it, 0) }) { toast("Choisis d'abord NBA 2K26"); return }
    if (scufActive != 0 || scufProfile != 0) { toast("Passe la manette sur le profil 1"); return }
    if (x.enCours) return
    if (ToucheL2.enPlace || elP().contains("toucheL2Sale") || stickAmplitude.any { it > 0.2f } || gachetteTenue.any { it } || !uneEcriturePossible()) { toast(if (modePrudent()) "Coupe d'abord le mode prudent" else "Lâche tout, attends 3 secondes et recommence"); return }
    x.enCours = true; x.version = version; x.etat = "J'écris le réglage…"; val cibles = ciblesRepos(); fileAuto.vider()
    enUneFois("réglage en ligne", { for (c in cibles) appliquerCible(c, "réglage en ligne"); for (s in 0..1) UneEcriture.capture?.put("${0x63}:$s", octetsEnLigne(s)) }) { }
    garderEnLigne(true); rebuildKeepScroll(); main.postDelayed({ verifierEnLigne(0, 0L, silencieux) }, 400L) }
private fun MainActivity.verifierEnLigne(essai: Int, demandeA: Long, silencieux: Boolean) { val x = EnLigne; val k = (0..1).map { cfgKey(0x63, 0, it) }
    fun fin(ok: Boolean, pourquoi: String) { x.enCours = false; x.etat = if (ok) "✔ Relu dans la manette" else pourquoi; noterJournal("En ligne", "réglage fixe ${x.NOMS[x.version].lowercase()}", if (ok) "écrit et relu" else pourquoi, ok)
        if (!ok && scuf.ready) { garderEnLigne(false); JEUX_REGLAGE.firstOrNull { it.id == x.JEU }?.let { jeuReglageAvecPack(it, packChoisi(it)) } }
        if (!silencieux) dialogue().setTitle(if (ok) "🌐 C'est prêt" else "⚠ Pas pris").setMessage(if (ok) "La manette a gardé ton réglage en ligne.\n\nCoupe le Bluetooth du téléphone, puis joue sur le profil 1.\n\nPour revenir à tes réglages contre l'IA : écran Jouer, « Revenir contre l'IA »." else "$pourquoi.\nTes réglages contre l'IA sont remis. Tu peux recommencer.").setPositiveButton("OK", null).show(); rebuildKeepScroll() }
    if (!scuf.ready) { garderEnLigne(false); fin(false, "La connexion a coupé pendant l'écriture"); return }
    if (essai > 75) { fin(false, "La manette n'a pas répondu à temps"); return }
    if (demandeA == 0L) { if (bancActif || !manetteFinie()) { main.postDelayed({ verifierEnLigne(essai + 1, 0L, silencieux) }, 200L); return }
        val t = System.currentTimeMillis(); for (s in 0..1) scuf.send(ScufProtocol.read(0x63, 0, s)); main.postDelayed({ verifierEnLigne(essai + 1, t, silencieux) }, 200L); return }
    if (k.any { (lectureMs[it] ?: 0L) < demandeA }) { main.postDelayed({ verifierEnLigne(essai + 1, demandeA, silencieux) }, 200L); return }
    val ok = (0..1).all { x.enPlace(octetsEnLigne(it), cfg[k[it]]) }; fin(ok, "La manette n'a pas gardé les courbes") }
/** Fermeté, latitude ou courbe changée pendant que le réglage en ligne est actif : il est refait avec. */
internal fun MainActivity.refaireEnLigne() { if (scuf.ready && !EnLigne.enCours) { main.removeCallbacks(refaireEnLigneR); main.postDelayed(refaireEnLigneR, 600L) } }
/** À la connexion, réglage en ligne actif : rien n'est changé s'il est en place, sinon il est refait. */
internal fun MainActivity.connexionEnLigne() { val ok = scufProfile == 0 && (0..1).all { EnLigne.enPlace(octetsEnLigne(it), cfg[cfgKey(0x63, 0, it)]) }
    noterJournal("En ligne", "réglage fixe", if (ok) "toujours en place" else "différent : refait", !ok); if (ok) EnLigne.etat = "✔ Relu dans la manette" else poserEnLigne(EnLigne.version, true) }
internal fun MainActivity.revenirContreIA() { if (EnLigne.enCours) { toast("Patiente un instant"); return }; val g = JEUX_REGLAGE.firstOrNull { it.id == EnLigne.JEU } ?: return
    if (jeuTousEnCours || bancActif) { toast("Patiente : un jeu est en train de se régler"); return }
    garderEnLigne(false); EnLigne.etat = ""; noterJournal("En ligne", "réglage fixe", "coupé, retour contre l'IA", false); jeuReglageAvecPack(g, packChoisi(g)); if (scuf.ready) { toast("Tes réglages contre l'IA reviennent"); planifierMiroir(12_000L) }; rebuildKeepScroll() }

/** Écran Jouer, 2K26 seulement. */
internal fun MainActivity.vueEnLigne(jeu: String): View? = if (jeu != EnLigne.JEU) null else if (EnLigne.actif) card(title("🌐 Réglage en ligne actif : ${EnLigne.NOMS[EnLigne.version].lowercase()}"),
    body(EnLigne.etat.ifEmpty { "Écrit dans la manette" } + "\nPlus rien ne change tout seul. " + if (scuf.ready) "Coupe le Bluetooth du téléphone avant de jouer." else "Manette déconnectée : tu peux jouer."), button("Revenir contre l'IA") { revenirContreIA() })
    else ligne("🌐", "Prêt pour le en ligne", "Une courbe fixe, sans aucun changement automatique") { choisirEnLigne() }
