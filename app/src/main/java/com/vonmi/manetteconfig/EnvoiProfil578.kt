package com.vonmi.manetteconfig

import android.content.Context
import android.os.SystemClock

/*
 * 3.578 : essai d'envoi d'un profil complet en une seule fois (manette posée, environ 1 min).
 * 3.579 : vers le premier profil de cache, puis vers le second, l'un après l'autre.
 * Les 12 blocs d'un profil libre (pas celui qu'on joue) sont envoyés de quatre façons, puis les 12 blocs sont relus : une seule valeur fausse = essai perdu.
 * Chaque essai change les courbes des deux sticks de 1 % (3.580 : plus celles des gâchettes, l'essai les croyait perdues) ; le contenu d'origine du profil est remis et relu à la fin. L'essai mesure : il ne change aucun réglage de l'appli.
 */
internal const val ENVOI_TOURS = 6

internal class ModeEnvoi(val nom: String) { val temps = ArrayList<Long>(); var perdus = 0; var paquets = 0; var arrete = false; val fautes = LinkedHashMap<String, Int>() }

/** Répartit des trames dans le moins de paquets possible, sans changer l'ordre (fonction pure, testée). */
internal fun repartirPaquets(tailles: List<Int>, place: Int): List<List<Int>> {
    val l = ArrayList<ArrayList<Int>>(); var reste = 0
    for ((i, t) in tailles.withIndex()) { if (l.isEmpty() || t > reste) { l.add(ArrayList()); reste = place }; l.last().add(i); reste -= t }
    return l
}

/** Bilan en clair (fonction pure, testée). */
internal fun texteEnvoiProfil(profil: Int, modes: List<ModeEnvoi>, remis: Boolean?, interrompu: Boolean): String {
    val l = ArrayList<String>()
    if (interrompu) l.add("interrompu : manette touchée ou déconnectée")
    for (m in modes) if (m.temps.size + m.perdus > 0) l.add(m.nom + (if (m.paquets > 0) " (${m.paquets} paquets)" else "") + " : " +
        (mediane(m.temps)?.let { "$it ms" } ?: "jamais bien reçu") + ", ${m.temps.size} bien reçus sur ${m.temps.size + m.perdus}" + (if (m.fautes.isEmpty()) "" else " (faux : " + m.fautes.entries.joinToString(", ") { "${it.key} ${it.value} fois" } + ")") + if (m.arrete) ", arrêté" else "")
    val bons = modes.dropLast(1).filter { it.perdus == 0 && it.temps.size >= ENVOI_TOURS }
    if (!interrompu) l.add(bons.minByOrNull { mediane(it.temps)!! }?.let { "Le plus rapide sans perte pour tout le profil : ${it.nom}" } ?: "Aucune façon d'envoyer tout le profil n'est sans perte")
    l.add(when (remis) { true -> "profil ${profil + 1} remis comme avant et vérifié"; false -> "⚠ profil ${profil + 1} pas remis exactement : éteins et rallume la manette"; null -> "profil ${profil + 1} pas relu" })
    return l.joinToString(" · ")
}

/** Nom d'un bloc pour le bilan (fonction pure, testée). */
internal fun nomBlocEnvoi(code: Int, side: Int): String = when (code) {
    0x63 -> "courbe du stick ${if (side == 0) "gauche" else "droit"}"; 0x65 -> "courbe de ${if (side == 0) "L2" else "R2"}"
    else -> "bloc 0x%02x côté %d".format(code, side) }

internal fun MainActivity.lancerEssaiEnvoiProfil() {
    fun touchee() = stickAmplitude[0] > 0.2f || stickAmplitude[1] > 0.2f || gachetteTenue[0] || gachetteTenue[1]
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (bancActif || prechauffeEnCours || jeuTousEnCours || miroirActif() || MiroirFond.construction || MiroirOracle.construction) { toast("L'appli prépare les profils : réessaie dans quelques secondes"); return }
    if (scufActive != scufProfile) { toast("Affiche d'abord le profil actif de la manette"); return }
    if (!scuf.sansReponsePossible()) { toast("Cette manette n'accepte pas l'envoi sans réponse"); return }
    if (touchee()) { toast("Pose la manette (sticks et gâchettes lâchés), puis recommence"); return }
    val cibles = (0..2).filter { it != scufProfile }   // 3.579 : les deux profils de cache, l'un après l'autre
    var rang = 0; var cible = cibles[0]
    val resultats = ArrayList<String>()
    val blocs = ScufProtocol.SIDE_READS.flatMap { c -> listOf(c to 0, c to 1) }
    val origine = LinkedHashMap<Pair<Int, Int>, ByteArray>()
    val courbes = blocs.filter { it.first == 0x63 || it.first == 0x65 }
    fun nouveauxModes() = listOf(ModeEnvoi("un bloc après l'autre, avec réponse"), ModeEnvoi("en rafale, sans réponse"), ModeEnvoi("regroupé en paquets pleins"), ModeEnvoi("seulement la courbe du stick droit"))
    var modes = nouveauxModes()
    var interrompu = false
    var detailsNotes = 0
    lateinit var profilSuivant: () -> Unit
    bancActif = true; testProfilsActif = true
    scuf.garderLienRapide(180_000L)
    toast("Essai d'envoi vers les profils ${cibles.joinToString(" puis ") { "${it + 1}" }} : ne touche pas la manette (1 à 2 min)")

    fun trame(b: Pair<Int, Int>, d: ByteArray) = ScufProtocol.read(b.first + 1, cible, b.second, *IntArray(d.size) { d[it].toInt() and 0xFF })
    /** Lit un bloc du profil visé ; null si pas de réponse en 1,5 s. */
    fun lire(b: Pair<Int, Int>, suite: (ByteArray?) -> Unit) {
        var clos = false
        bancAttente = { c, pl -> if (!clos && c == b.first) { clos = true; bancAttente = null; suite(if (pl.size > 3) pl.copyOfRange(3, pl.size) else null) } }
        main.postDelayed({ if (!clos) { clos = true; bancAttente = null; suite(null) } }, 1500L)
        scuf.send(ScufProtocol.read(b.first, cible, b.second))
    }
    fun verifier(l: List<Pair<Int, Int>>, attendu: Map<Pair<Int, Int>, ByteArray>, i: Int = 0, faux: List<Pair<Int, Int>> = emptyList(), suite: (List<Pair<Int, Int>>) -> Unit) {
        if (i >= l.size) { suite(faux); return }
        lire(l[i]) { lu ->
            val ok = lu != null && lu.contentEquals(attendu[l[i]]!!)
            if (!ok && detailsNotes++ < 6) noterJournal("Profils", "bloc différent pendant l'essai d'envoi", "profil ${cible + 1}, ${nomBlocEnvoi(l[i].first, l[i].second)} : lu ${lu?.let { ScufProtocol.hex(it) } ?: "rien"}, attendu ${ScufProtocol.hex(attendu[l[i]]!!)}", false)
            verifier(l, attendu, i + 1, if (ok) faux else faux + l[i], suite)
        }
    }
    fun finir(remis: Boolean?) {
        bancAttente = null
        resultats.add("Vers le profil ${cible + 1} : " + texteEnvoiProfil(cible, modes, remis, interrompu))
        // le second profil n'est essayé que si le premier est bien remis comme avant
        if (!interrompu && remis == true && rang + 1 < cibles.size) { rang++; cible = cibles[rang]; modes = nouveauxModes(); origine.clear(); main.postDelayed({ profilSuivant() }, 300L); return }
        val t = "Envoi en une fois du ${heure()}\n" + resultats.joinToString("\n")
        getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString("envoiProfilTexte", t).apply()
        for (r in resultats) noterJournal("Profils", "essai d'envoi en une fois", r, false)
        main.postDelayed({ testProfilsActif = false; bancActif = false; appliquerVoulues(); toast("Essai d'envoi terminé"); rebuildKeepScroll(); planifierMiroir(2000L) }, 700L)
    }
    fun remettre(essai: Int = 0) {
        if (!scuf.ready || origine.size < blocs.size) { finir(if (origine.size < blocs.size) null else false); return }
        for ((b, d) in origine) scuf.send(trame(b, d))
        main.postDelayed({ verifier(blocs, origine) { faux -> if (faux.isNotEmpty() && essai < 2) remettre(essai + 1) else finir(faux.isEmpty()) } }, 1200L)
    }
    fun variante(k: Int): Map<Pair<Int, Int>, ByteArray> = origine.mapValues { (b, d) ->
        if (b.first != 0x63 || d.size < 3 || k % 2 == 1) d else d.copyOf().also { val i = it.size - 1; val y = it[i].toInt() and 0xFF; it[i] = (if (y > 0) y - 1 else y + 1).toByte() } }
    fun tour(m: Int, k: Int) {
        if (m >= modes.size) { remettre(); return }
        if (!scuf.ready || touchee()) { interrompu = true; remettre(); return }
        val mode = modes[m]
        if (k >= ENVOI_TOURS || mode.arrete) { tour(m + 1, 0); return }
        val v = variante(k)
        // le bloc relu pour chronométrer est la dernière courbe envoyée ; les courbes sont en tête et en fin d'envoi pour voir une perte partout
        val droit = 0x63 to 1
        val ordre = if (m == 3) listOf(droit) else listOf(0x65 to 0, 0x65 to 1) + blocs.filter { it !in courbes } + listOf(0x63 to 0, droit)
        val trames = ordre.map { trame(it, v[it]!!) }
        val t0 = SystemClock.uptimeMillis()
        when (m) {
            0 -> for (t in trames) scuf.send(t)
            2 -> {
                val paquets = repartirPaquets(trames.map { it.size }, scuf.placePaquet()); mode.paquets = paquets.size
                for (p in paquets) if (p.size == 1) scuf.send(trames[p[0]], sansReponse = true) else if (!scuf.sendGroupe(p.map { trames[it] })) mode.arrete = true
            }
            else -> for (t in trames) scuf.send(t, sansReponse = true)
        }
        lire(droit) { lu ->
            val ms = SystemClock.uptimeMillis() - t0
            fun juge(faux: List<Pair<Int, Int>>) { if (faux.isEmpty()) mode.temps.add(ms) else { mode.perdus++; for (f in faux) { val n = nomBlocEnvoi(f.first, f.second); mode.fautes[n] = (mode.fautes[n] ?: 0) + 1 }; if (mode.perdus >= 3) mode.arrete = true }; main.postDelayed({ tour(m, k + 1) }, 120L) }
            val debut = if (lu == null || !lu.contentEquals(v[droit]!!)) listOf(droit) else emptyList()
            if (m == 3) juge(debut) else verifier(blocs.filter { it != droit }, v, faux = debut) { juge(it) }
        }
    }
    fun lireTout(i: Int) {
        if (i >= blocs.size) { tour(0, 0); return }
        lire(blocs[i]) { lu -> if (lu == null) { interrompu = true; origine.clear(); finir(null) } else { origine[blocs[i]] = lu; lireTout(i + 1) } }
    }
    profilSuivant = { lireTout(0) }
    profilSuivant()
}
