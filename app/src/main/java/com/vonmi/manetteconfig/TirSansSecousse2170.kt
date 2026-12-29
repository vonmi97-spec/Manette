package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 21.7 : le tir sans secousse, l'idée du gyroscope à diapason (son choix) : ignorer ce qui bouge à cause d'un choc. Ici, le choc est l'appui sur R2.
 * Mesuré dans Horizon, 153 tirs stick droit calme : un petit écart (8 à 25 % de course) dans les 0,45 s, 26 fois sur 100 ; sans tir, 5. Il arrive 0,2 s après le début de R2. Avec le début de courbe adouci 60 ms après R2 : 18 % du chemin de ces écarts reste, 89 % de celui des vrais gestes.
 * Sa demande : tous les jeux, les deux sticks. Ailleurs, ses parties ne montrent aucune secousse (stick droit : 0 sur 100 dans 2K26, FC 24, Dragon Age, F1 ; stick gauche : autant qu'au hasard).
 * L'appli compte donc dans chaque jeu et sur chaque stick, et s'allume là où il y en a. F1, stick gauche : jamais, il tient le volant.
 */
internal object TirSansSecousse { const val CLE = "sansSecousse"; const val DUREE_MS = 450L; const val CALME_MS = 120L; const val LOT = 40; @Volatile var actif = false
    /** Jeux où l'on vise avec L2 et tire avec R2, stick droit : allumé d'emblée. Kingdom Come 2 aussi, à l'arc. */
    val DEPART: Set<String> = TripleCamera.VISEE.filterValues { it == 0 }.keys
    class Compte(var n: Int = 0, var petits: Int = 0)
    class Episode { var debut = 0L; var max = 0f; var ou = -1; var source = -1; var regle: ByteArray? = null; var retour: ByteArray? = null; var refaites = 0; var agit = false }
    val episodes = List(2) { Episode() }; val bouge = LongArray(2); val comptes = HashMap<String, Compte>(); val allumes = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    val provisoires = HashMap<String, ByteArray>(); var tenue = false; var lachee = 0L; var poses = 0; var boucle = false; var ecritMoi = false
    fun cle(jeu: String, side: Int) = "$jeu:$side"
    fun permis(jeu: String, side: Int) = !(jeu == "f1" && side == 0)
    fun allume(jeu: String, side: Int): Boolean = permis(jeu, side) && (allumes[cle(jeu, side)] ?: (side == 1 && jeu in DEPART))
    /** Après 40 appuis stick calme : true, il y a des secousses (15 sur 100) ; false, presque aucune (moins de 8) ; null, on garde (fonction pure, testée). */
    fun avis(n: Int, petits: Int): Boolean? = if (n < LOT) null else if (petits * 100 >= 15 * n) true else if (petits * 100 < 8 * n) false else null
    fun petit(max: Float) = max >= 0.08f && max < 0.25f
    /** La même courbe, presque muette jusqu'à 20 % de course, rejointe à 32 % ; null : ce n'est pas une courbe ou rien ne change (fonction pure, testée). */
    fun adoucir(b: ByteArray): ByteArray? { val n = b.getOrNull(0)?.toInt() ?: return null; if (n < 3 || b.size < 1 + 2 * n) return null; val d = b.copyOf(); fun x(i: Int) = d[1 + 2 * i].toInt() and 0xFF
        var dernier = -1; for (i in 0 until n) if (x(i) <= 20) dernier = i
        for (i in 0 until n) { val a = x(i); val y = d[2 + 2 * i].toInt() and 0xFF; if (a < 32) d[2 + 2 * i] = (if (a <= 20) minOf(y, 1) else y * (a - 20) / 12).toByte() }
        if (dernier in 1 until n - 1) d[1 + 2 * dernier] = 20
        return d.takeIf { !it.contentEquals(b) } }
    /** Une autre écriture provisoire arrive pendant l'épisode : elle est adoucie, et c'est elle qui sera remise à la fin. */
    fun filtrer(p: Int, side: Int, d: ByteArray): ByteArray { if (ecritMoi) return d; provisoires["$p:$side"] = d; val e = episodes[side]; if (e.ou != p) return d; e.retour = d; return adoucir(d) ?: d }
}
private fun MainActivity.tsP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireSansSecousse() { val x = TirSansSecousse; x.actif = tsP().getBoolean(x.CLE, true); x.comptes.clear(); x.allumes.clear(); x.provisoires.clear(); for (e in x.episodes) { e.debut = 0L; e.ou = -1 }
    for ((k, v) in tsP().all) if (k.startsWith("secousse_") && v is Boolean) x.allumes[k.removePrefix("secousse_")] = v }
private fun MainActivity.secoussePossible() = !SlowMotion.actif && TirSansSecousse.actif && scuf.ready && !modePrudent() && !EnLigne.actif && !jeuTousEnCours && !bancActif
/** À chaque position des sticks. */
internal fun MainActivity.secousseStick(side: Int, r: Float) { val x = TirSansSecousse; val e = x.episodes[side]; if (r >= 0.08f) x.bouge[side] = System.currentTimeMillis(); if (e.debut != 0L && r > e.max) e.max = r }
/** À chaque position de R2 : l'épisode part dès le premier mouvement, sur chaque stick calme. */
internal fun MainActivity.secousseR2(v: Float) { val x = TirSansSecousse; val t = System.currentTimeMillis()
    if (v <= 0.05f) { if (x.tenue) { x.tenue = false; x.lachee = t }; return }; if (x.tenue) return; x.tenue = true; if (t - x.lachee < 300L || !secoussePossible()) return
    val jeu = jeuAnticipation().substringBefore(".")
    for (s in 0..1) { val e = x.episodes[s]; if (!x.permis(jeu, s) || DeclicSeul.stick(jeu, s) || e.debut != 0L || stickAmplitude[s] >= 0.08f || t - x.bouge[s] < x.CALME_MS) continue
        if (s == 1 && jeu in x.DEPART && !gachetteTenue[0]) continue   // la visée seule : sans L2, R2 est un coup de lance
        e.debut = t; e.max = stickAmplitude[s]; e.refaites = 0; e.agit = x.allume(jeu, s); if (e.agit) poserSecousse(s) }
    if (x.episodes.any { it.debut != 0L }) surveillerSecousse(jeu) }
private fun MainActivity.poserSecousse(s: Int) { val x = TirSansSecousse; val e = x.episodes[s]; val p = miroirs.firstOrNull { it.actif }?.slot ?: scufProfile; val regle = courbeEcrite(p, s) ?: return
    val provisoire = (s == 1 && EffetGyro.ou == p) || PoseSport.cotes[s].ou == p; val b = (if (provisoire) x.provisoires["$p:$s"] else null) ?: regle; val d = x.adoucir(b) ?: return
    e.ou = p; e.source = scufProfile; e.regle = regle; e.retour = b; x.poses++; ecrireMoi(p, s, d) }
private fun MainActivity.ecrireMoi(p: Int, s: Int, d: ByteArray, vite: Boolean = true) { TirSansSecousse.ecritMoi = true; try { ecrireProvisoire(p, s, d, vite) } finally { TirSansSecousse.ecritMoi = false } }
/** Une règle a-t-elle écrit sa propre courbe entre-temps ? */
private fun MainActivity.reglePassee(s: Int): Boolean { val e = TirSansSecousse.episodes[s]; return e.ou == scufProfile && miroirs.none { it.actif } && courbeEcrite(e.ou, s)?.contentEquals(e.regle ?: return true) != true }
private fun MainActivity.surveillerSecousse(jeu: String) { val x = TirSansSecousse; if (x.boucle) return; x.boucle = true
    main.postDelayed({ x.boucle = false; val t = System.currentTimeMillis(); for (s in 0..1) suiteSecousse(jeu, s, t); if (x.episodes.any { it.debut != 0L }) surveillerSecousse(jeu) }, 50L) }
private fun MainActivity.suiteSecousse(jeu: String, s: Int, t: Long) { val x = TirSansSecousse; val e = x.episodes[s]; if (e.debut == 0L) return; if (!scuf.ready) { e.debut = 0L; e.ou = -1; return }
    val fini = t - e.debut >= x.DUREE_MS || !secoussePossible()
    if (e.ou >= 0 && reglePassee(s)) { e.ou = -1; if (!fini && e.refaites < 2) { e.refaites++; poserSecousse(s) } }
    else if (e.ou >= 0 && !fini && e.refaites < 2 && e.ou != (miroirs.firstOrNull { it.actif }?.slot ?: scufProfile)) { rendreSecousse(s); e.refaites++; poserSecousse(s) }   // le profil a changé avec R2
    if (!fini) return
    if (e.ou >= 0) rendreSecousse(s); e.debut = 0L; compterSecousse(jeu, s, e.max) }
private fun MainActivity.rendreSecousse(s: Int) { val e = TirSansSecousse.episodes[s]; val p = e.ou; val b = e.retour; e.ou = -1; e.retour = null; if (b != null) ecrireMoi(p, s, b, false) }
private fun MainActivity.compterSecousse(jeu: String, s: Int, max: Float) { val x = TirSansSecousse; val k = x.cle(jeu, s); val c = x.comptes.getOrPut(k) { TirSansSecousse.Compte() }; c.n++; if (x.petit(max)) c.petits++
    if (c.n < x.LOT) return; x.comptes.remove(k); val avis = x.avis(c.n, c.petits) ?: return; if (avis == x.allume(jeu, s)) return
    x.allumes[k] = avis; tsP().edit().putBoolean("secousse_$k", avis).apply()
    noterJournal(if (s == 0) "Stick gauche" else "Stick droit", "tir sans secousse", "${c.petits} petits écarts sur ${c.n} appuis de R2 : ${if (avis) "allumé" else "éteint"} dans ce jeu", false) }
internal fun MainActivity.ligneSansSecousse(jeu: String): View = ligne("🎼", "Tir sans secousse", detailSansSecousse(jeu)) { basculerSansSecousse() }
internal fun detailSansSecousse(jeu: String): String { val x = TirSansSecousse; if (!x.actif) return "Éteint"; val d = x.allume(jeu, 1); val g = x.allume(jeu, 0)
    return if (d || g) "Allumé, stick ${if (d && g) "gauche et droit" else if (d) "droit" else "gauche"} : quand R2 part, un petit écart du pouce ne bouge presque plus la visée. Tes vrais gestes passent"
        else if (jeu == "f1") "Surveille le stick droit. Jamais le gauche : il tient ton volant" else "Surveille les deux sticks : il s'allume seul si R2 les fait bouger" }
private fun MainActivity.basculerSansSecousse() { val x = TirSansSecousse; val on = !x.actif; tsP().edit().putBoolean(x.CLE, on).apply(); x.actif = on; noterJournal("Sticks", "tir sans secousse", if (on) "allumé" else "éteint", false); toast(if (on) "Tir sans secousse allumé" else "Tir sans secousse éteint"); rebuildKeepScroll() }
internal fun journalSansSecousse(): String { val x = TirSansSecousse; return if (!x.actif) "éteint" else "${x.poses} poses · appuis de R2 stick calme : " + x.comptes.entries.sortedBy { it.key }.joinToString(", ") { "${it.key.replace(":0", " gauche").replace(":1", " droit")} ${it.value.petits} écarts sur ${it.value.n}" }.ifEmpty { "aucun" } + x.allumes.entries.sortedBy { it.key }.joinToString("") { " · ${it.key.replace(":0", " gauche").replace(":1", " droit")} ${if (it.value) "allumé" else "éteint"} tout seul" } }
