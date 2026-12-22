package com.vonmi.manetteconfig

import android.content.Context
import android.os.SystemClock

/*
 * 3.575 : test des profils (manette posée, environ 15 s). Rien n'est réécrit dans les réglages : l'appli lit et change de profil, c'est tout.
 * 1. Boutons des profils identiques à ceux du profil joué (sans quoi le cache est impossible).
 * 2. Contenu : chaque bloc du profil joué et des profils de cache est relu et comparé à ce que l'appli croit y avoir mis.
 * 3. Changements de profil : aller et retour vers chaque autre profil, chaque fois confirmé par une lecture du profil actif, et chronométré.
 */
internal const val TEST_PROFILS_TOURS = 5
internal var testProfilsActif = false

internal class ResultatProfils(val joue: Int) {
    val boutonsDifferents = ArrayList<Int>(); var boutonsNonLus = 0
    val blocsLus = HashMap<Int, Int>(); val blocsFaux = HashMap<Int, Int>()
    val caches = ArrayList<Pair<Int, String>>()
    val raisons = ArrayList<String>()   // 3.576 : pourquoi un cache n'est pas prêt
    val temps = ArrayList<Long>(); var rates = 0
    var interrompu = false
}

/** Bilan en clair (fonction pure, testée). */
internal fun texteTestProfils(r: ResultatProfils): String {
    val pb = ArrayList<String>(); val l = ArrayList<String>()
    if (r.interrompu) return "Test des profils interrompu : manette touchée ou déconnectée. Pose-la et recommence."
    if (r.boutonsNonLus > 0) pb.add("boutons pas lus sur ${r.boutonsNonLus} profil(s)")
    if (r.boutonsDifferents.isNotEmpty()) pb.add("boutons différents sur le profil ${r.boutonsDifferents.joinToString(" et ") { "${it + 1}" }} : il ne peut pas servir de cache")
    for ((p, n) in r.blocsFaux.toSortedMap()) if (n > 0) pb.add("profil ${p + 1} : $n réglages sur ${r.blocsLus[p] ?: 0} ne sont pas ceux attendus")
    if (r.rates > 0) pb.add("${r.rates} changements de profil ratés sur ${r.temps.size + r.rates}")
    if (r.caches.size < 2) pb.add("${r.caches.size} cache prêt sur 2" + if (r.raisons.isEmpty()) "" else " (${r.raisons.joinToString(" ; ")})")
    l.add(if (pb.isEmpty()) "✔ Tout est bon" else "⚠ À voir : " + pb.joinToString(" ; "))
    l.add("profil joué : ${r.joue + 1}")
    for ((p, tir) in r.caches) l.add("cache : profil ${p + 1}, $tir")
    if (r.blocsLus.isNotEmpty()) l.add("réglages relus : ${r.blocsLus.values.sum()}, faux : ${r.blocsFaux.values.sum()}")
    if (r.temps.isNotEmpty()) l.add("changement de profil : ${mediane(r.temps)} ms (au pire ${r.temps.max()} ms), ${r.temps.size} réussis sur ${r.temps.size + r.rates}")
    return l.joinToString(" · ")
}

internal fun MainActivity.lancerTestProfils() {
    fun touchee() = stickAmplitude[0] > 0.2f || stickAmplitude[1] > 0.2f || gachetteTenue[0] || gachetteTenue[1]
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (bancActif || prechauffeEnCours || jeuTousEnCours || miroirActif() || miroirEnConstruction()) { toast("L'appli prépare les profils : réessaie dans quelques secondes"); return }
    val pr = scufProfile
    if (scufActive != pr) { toast("Affiche d'abord le profil actif de la manette (profil ${(scufActive ?: 0) + 1})"); return }
    if (touchee()) { toast("Pose la manette (sticks et gâchettes lâchés), puis recommence"); return }
    val r = ResultatProfils(pr)
    val prets = (if (cacheGachettesJeu()) listOf(MiroirL2, MiroirR2) else listOf(MiroirFond, MiroirOracle)).filter { it.pret && it.slot != null && it.source == pr }
    for (m in prets) r.caches.add(m.slot!! to nomCourt(m.coup?.substringBefore("|") ?: "?"))
    for ((m, nom) in (if (cacheGachettesJeu()) listOf(MiroirL2 to "cache L2", MiroirR2 to "cache R2") else listOf(MiroirFond to "premier cache", MiroirOracle to "second cache"))) if (m !in prets) r.raisons.add("$nom : ${m.etat}")
    bancActif = true; testProfilsActif = true
    scuf.garderLienRapide(30_000L)
    lectureBoutonsJusqua = System.currentTimeMillis() + 5000L
    toast("Test des profils : ne touche pas la manette (environ 15 s)")

    /** Une demande, une réponse (1,5 s au plus). */
    fun demander(code: Int, trame: ByteArray, suite: (Long?, ByteArray?) -> Unit) {
        val t0 = SystemClock.uptimeMillis(); var clos = false
        bancAttente = { c, pl -> if (!clos && c == code) { clos = true; bancAttente = null; suite(SystemClock.uptimeMillis() - t0, pl) } }
        main.postDelayed({ if (!clos) { clos = true; bancAttente = null; suite(null, null) } }, 1500L)
        scuf.send(trame)
    }
    fun finir() {
        bancAttente = null
        scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, pr))   // toujours finir sur le profil joué
        val t = "Test des profils du ${heure()} : " + texteTestProfils(r)
        getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString("testProfilsTexte", t).apply()
        noterJournal("Profils", "test des profils", t, false)
        main.postDelayed({ testProfilsActif = false; bancActif = false; appliquerVoulues(); toast(texteTestProfils(r).substringBefore(" · ")); rebuildKeepScroll(); planifierMiroir(2000L) }, 700L)
    }
    fun arret(): Boolean { if (scuf.ready && !touchee()) return false; r.interrompu = true; finir(); return true }

    // 3. Changements de profil
    val autres = (0..2).filter { it != pr }
    val trajets = (0 until TEST_PROFILS_TOURS).flatMap { autres.flatMap { a -> listOf(a, pr) } }
    fun changer(i: Int) {
        if (i >= trajets.size) { finir(); return }
        if (arret()) return
        demander(ScufProtocol.WRITE_ACTIVE_PROFILE, ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, trajets[i])) { ms, pl ->
            if (ms == null || pl == null || pl.size < 3 || pl[2].toInt() != 0) { r.rates++; changer(i + 1) }
            else demander(ScufProtocol.ACTIVE_PROFILE, ScufProtocol.read(ScufProtocol.ACTIVE_PROFILE)) { _, lu ->
                if (lu != null && lu.size > 3 && (lu[3].toInt() and 0xFF) == trajets[i]) r.temps.add(ms) else r.rates++
                main.postDelayed({ changer(i + 1) }, 60L)
            }
        }
    }
    // 2. Contenu des profils : ce que l'appli croit avoir écrit
    class Bloc(val profil: Int, val code: Int, val side: Int, val attendu: ByteArray)
    val blocs = ArrayList<Bloc>()
    for (code in ScufProtocol.SIDE_READS) for (side in 0..1) {
        donneesBloc(code, pr, side)?.let { blocs.add(Bloc(pr, code, side, it)) }
        for (m in prets) m.copie["$code:$side"]?.let { blocs.add(Bloc(m.slot!!, code, side, it)) }
    }
    fun relire(i: Int) {
        if (i >= blocs.size) { changer(0); return }
        if (arret()) return
        val b = blocs[i]
        demander(b.code, ScufProtocol.read(b.code, b.profil, b.side)) { _, pl ->
            r.blocsLus[b.profil] = (r.blocsLus[b.profil] ?: 0) + 1
            if (pl == null || pl.size <= 3 || !pl.copyOfRange(3, pl.size).contentEquals(b.attendu)) {
                r.blocsFaux[b.profil] = (r.blocsFaux[b.profil] ?: 0) + 1
                noterJournal("Profils", "réglage inattendu", "profil ${b.profil + 1}, bloc 0x%02x côté %d : lu %s, attendu %s".format(b.code, b.side, pl?.let { ScufProtocol.hex(it) } ?: "rien", ScufProtocol.hex(b.attendu)), false)
            }
            relire(i + 1)
        }
    }
    // 1. Boutons
    val boutons = HashMap<Int, ByteArray>()
    fun lireBoutons(p: Int) {
        if (p > 2) {
            r.boutonsNonLus = (0..2).count { boutons[it] == null }
            for (a in autres) if (boutons[a] != null && boutons[pr] != null && !assignationsIdentiques(boutons[pr], boutons[a])) r.boutonsDifferents.add(a)
            relire(0); return
        }
        if (arret()) return
        demander(ScufProtocol.READ_REMAP, ScufProtocol.readRemap(p)) { _, pl -> pl?.let { boutons[p] = it.copyOf() }; lireBoutons(p + 1) }
    }
    lireBoutons(0)
}
