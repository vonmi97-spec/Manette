package com.vonmi.manetteconfig

import android.content.Context
import android.view.View
import android.widget.TextView

/**
 * 18.9 : test hors jeu de la zone à deux états du stick gauche. De 12.1 à 12.6, la zone morte était réécrite stick poussé et le stick s'est bloqué deux fois dans la manette (débrancher le débloquait).
 * Ici rien n'est écrit pendant le geste : un autre profil porte la même courbe avec une autre zone, et la manette change seulement de profil. Question posée : supporte-t-elle ce changement stick poussé ?
 * 1. Quinze poussées normales : petite zone au départ, grande zone une fois à fond ; l'appli mesure à quelle course la force sort. 2. Changements serrés tant que le stick est poussé, jusqu'à [SERRES] :
 * les deux blocages d'avant sont venus en environ une heure et demie de jeu, quelques changements ne prouveraient rien.
 * Le profil joué n'est jamais modifié ; l'autre est remis comme avant, même après une coupure (note [NOTE]).
 */
internal class GardeStick {
    private var x = 0f; private var y = 0f; private var change = 0L; private var sortie = 0L; var brut = 0f; private set
    fun noter(nx: Float, ny: Float, force: Float, t: Long) {
        if (change == 0L || kotlin.math.abs(nx - x) > 0.002f || kotlin.math.abs(ny - y) > 0.002f) { change = t; x = nx; y = ny }
        brut = kotlin.math.hypot(nx, ny); if (brut < 0.04f && force > 0.10f) { if (sortie == 0L) sortie = t } else sortie = 0L }
    /** Position exactement pareille depuis 4 s, loin du centre : bloqué, ou tenu très fort ; il faut demander de lâcher. */
    fun fige(t: Long) = change != 0L && brut > 0.30f && t - change >= 4000L
    /** Stick au centre, mais la manette envoie encore de la force depuis une demi-seconde : bloqué, sans doute possible. */
    fun forceBloquee(t: Long) = sortie != 0L && t - sortie >= 500L
    fun reprendre(t: Long) { change = t }
}
internal object TestZone {
    const val NOTE = "testZoneNote"; const val RESULTAT = "testZoneResultat"; const val POUSSEES = 15; const val SERRES = 1500; const val DUREE_MS = 360_000L; const val ENTRE_MS = 60L
    val CODES = listOf(0x63, 0x11, 0x13)
    @Volatile var actif = false; var vue: TextView? = null; var garde = GardeStick(); var phase = 0; var joue = 0; var autre = 0; var petit = 0; var grand = 0; var zPetite = 0; var zGrande = 0
    var surPetit = false; var faits = 0; var perdus = 0; var deSuite = 0; var poussees = 0; var debut = 0L; var ordreA = 0L; var attend = false; var fondA = 0L; var calmeA = 0L; var lacherA = 0L; var recuA = 0L; var trou = 0L
    /** Départs mesurés : course où la force sort avec la petite zone, et avance sur la grande zone, en ms. */
    val courses = ArrayList<Int>(); val avances = ArrayList<Long>(); var depart = 0L; var sortiA = 0L
    /** Contenu d'un bloc lu ; null : pas lisible. 19.0 : les blocs de zones sont courts, la 18.9 les prenait pour des lectures ratées et le test s'arrêtait là (fonction pure, testée). */
    fun donnees(code: Int, lu: ByteArray?): ByteArray? = lu?.takeIf { it.size >= 3 + (if (code == 0x11) 2 else 1) && it[2].toInt() == 0 }?.let { it.copyOfRange(3, it.size) }
    /** L'autre zone à essayer : nettement différente de celle du stick (fonction pure, testée). */
    fun autreZone(z: Int) = if (z >= 10) 6 else 16
    /** Bloc de zones avec une autre zone de départ (fonction pure, testée). */
    fun avecZone(b: ByteArray, z: Int): ByteArray = b.copyOf().also { it[0] = 0; it[1] = z.toByte() }
    fun ecrire(autre: Int, joue: Int, blocs: Map<Int, ByteArray>) = "$autre|$joue|" + blocs.entries.joinToString(";") { (c, b) -> "$c=" + b.joinToString("") { "%02x".format(it.toInt() and 0xFF) } }
    fun lire(s: String?): Triple<Int, Int, Map<Int, ByteArray>>? { val p = s?.split("|") ?: return null; if (p.size != 3) return null; val a = p[0].toIntOrNull(); val j = p[1].toIntOrNull(); if (a !in 0..2 || j !in 0..2 || a == j) return null
        val m = p[2].split(";").associate { e -> val k = e.substringBefore("=").toIntOrNull() ?: return null; val h = e.substringAfter("=", ""); if (k !in CODES || h.isEmpty() || h.length % 2 != 0) return null; k to ByteArray(h.length / 2) { i -> (h.substring(2 * i, 2 * i + 2).toIntOrNull(16) ?: return null).toByte() } }
        return Triple(a!!, j!!, m) }
    fun vider() { garde = GardeStick(); phase = 0; surPetit = false; faits = 0; perdus = 0; deSuite = 0; poussees = 0; ordreA = 0L; attend = false; fondA = 0L; calmeA = 0L; lacherA = 0L; recuA = 0L; trou = 0L; courses.clear(); avances.clear(); depart = 0L; sortiA = 0L }
}
private fun MainActivity.tzP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun zEcrire(code: Int, pr: Int, d: ByteArray) = ScufProtocol.read(code + 1, pr, 0, *IntArray(d.size) { d[it].toInt() and 0xFF })

/** Trame des sticks pendant le test : vrai, elle lui est réservée. */
internal fun testZoneRecoit(p: ByteArray): Boolean { val z = TestZone; if (!z.actif) return false; if (p[0].toInt() != 8 || p.size < 18) return true
    fun v(i: Int) = ((p[2 + i * 2].toInt() and 0xFF) or (p[3 + i * 2].toInt() shl 8)).toShort() / 32768f
    val t = System.currentTimeMillis(); val f = kotlin.math.hypot(v(2), v(3)); val avant = z.garde.brut; z.garde.noter(v(0), v(1), f, t); val r = z.garde.brut
    if (z.recuA != 0L && avant > 0.2f) z.trou = maxOf(z.trou, t - z.recuA); z.recuA = t
    if (z.phase == 1 && z.surPetit) {
        if (r < 0.05f) { z.depart = t; z.sortiA = 0L }
        else if (z.depart != 0L) { if (z.sortiA == 0L && f > 0.005f) { z.sortiA = t; z.courses.add(Math.round(r * 100)) }
            if (r * 100 >= z.zGrande) { if (z.sortiA != 0L && t - z.depart < 400L) z.avances.add(t - z.sortiA); z.depart = 0L } } }
    return true }

internal fun MainActivity.lancerTestZone() { val z = TestZone
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (z.actif || jeuTousEnCours || bancActif || prechauffeEnCours || etapesEcriture > 0 || miroirActif() || miroirEnConstruction() || EnLigne.actif || !auReposMiroir() || scufActive != scufProfile) { toast("Lâche les sticks et les gâchettes, puis réessaie dans quelques secondes"); return }
    z.vider(); z.actif = true; bancActif = true; z.joue = scufProfile; z.autre = (0..2).first { it != z.joue }; z.debut = System.currentTimeMillis()
    restaurerMiroir("test de la zone"); setStreams(3); rebuildKeepScroll(); main.postDelayed({ lireAutreProfil(0) }, 600L) }
private fun MainActivity.attendreLibre(limite: Long, suite: (Boolean) -> Unit) { val t0 = System.currentTimeMillis()
    fun voir() { if (!TestZone.actif) return; if (!scuf.ready || System.currentTimeMillis() - t0 > limite) suite(false) else if (scuf.inactif()) suite(true) else main.postDelayed({ voir() }, 50L) }
    main.postDelayed({ voir() }, 100L) }
private fun MainActivity.lus(pr: Int, depuis: Long) = TestZone.CODES.all { (lectureMs[cfgKey(it, pr, 0)] ?: 0L) >= depuis }
private fun MainActivity.contenu(code: Int, pr: Int): ByteArray? = TestZone.donnees(code, cfg[cfgKey(code, pr, 0)])
private fun MainActivity.relireZ(pr: Int, essai: Int, suite: (Boolean) -> Unit) { val t0 = System.currentTimeMillis(); for (c in TestZone.CODES) scuf.send(ScufProtocol.read(c, pr, 0))
    fun voir() { if (!TestZone.actif) return; if (lus(pr, t0)) suite(true) else if (!scuf.ready || System.currentTimeMillis() - t0 > 3000L) { if (scuf.ready && essai < 1) relireZ(pr, essai + 1, suite) else suite(false) } else main.postDelayed({ voir() }, 50L) }
    main.postDelayed({ voir() }, 100L) }
private fun MainActivity.lireAutreProfil(essai: Int) { val z = TestZone
    attendreLibre(6000L) { libre -> if (!libre) { finTestZone("la manette n'a pas répondu"); return@attendreLibre }
        relireZ(z.autre, 0) { a -> if (!a) finTestZone("profil ${z.autre + 1} illisible") else relireZ(z.joue, 0) { b -> if (!b) finTestZone("profil ${z.joue + 1} illisible") else preparerAutreProfil() } } } }
private fun MainActivity.preparerAutreProfil() { val z = TestZone; val garder = z.CODES.associateWith { contenu(it, z.autre) }; val moi = z.CODES.associateWith { contenu(it, z.joue) }
    if (garder.values.any { it == null } || moi.values.any { it == null }) { finTestZone("réglages illisibles (" + (garder.entries.map { "profil ${z.autre + 1}" to it } + moi.entries.map { "profil ${z.joue + 1}" to it }).filter { it.second.value == null }.joinToString { (p, e) -> "$p bloc ${e.key} : ${cfg[cfgKey(e.key, if (p.endsWith("${z.autre + 1}")) z.autre else z.joue, 0)]?.size ?: 0} octets" } + ")"); return }
    val bloc = moi.getValue(0x11)!!; val mienne = (bloc[0].toInt() and 0xFF) * 256 + (bloc[1].toInt() and 0xFF); val sienne = z.autreZone(mienne)
    z.petit = if (sienne < mienne) z.autre else z.joue; z.grand = if (sienne < mienne) z.joue else z.autre; z.zPetite = minOf(sienne, mienne); z.zGrande = maxOf(sienne, mienne)
    tzP().edit().putString(z.NOTE, z.ecrire(z.autre, z.joue, garder.mapValues { it.value!! })).commit()   // avant la première écriture
    val voulu = moi.mapValues { (c, b) -> if (c == 0x11) z.avecZone(b!!, sienne) else b!! }
    for ((c, b) in voulu) scuf.send(zEcrire(c, z.autre, b))
    attendreLibre(4000L) { libre -> if (!libre) { finTestZone("la manette n'a pas répondu"); return@attendreLibre }
        relireZ(z.autre, 0) { ok -> if (!ok || voulu.any { (c, b) -> contenu(c, z.autre)?.contentEquals(b) != true }) finTestZone("le profil d'essai n'a pas été écrit comme prévu")
            else { z.phase = 1; z.debut = System.currentTimeMillis(); z.garde = GardeStick(); basculerZone(true); tournerTestZone() } } } }

private fun MainActivity.basculerZone(petit: Boolean) { val z = TestZone; z.surPetit = petit; z.ordreA = System.currentTimeMillis(); z.attend = true; z.faits++
    bancAttente = { code, _ -> if (code == ScufProtocol.WRITE_ACTIVE_PROFILE) { z.attend = false; z.deSuite = 0 } }
    scuf.lienRapide(); scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, if (petit) z.petit else z.grand), enTete = true) }
private fun MainActivity.tournerTestZone() { val z = TestZone; if (!z.actif) return; val t = System.currentTimeMillis(); val g = z.garde; val r = g.brut
    if (!scuf.ready) { finTestZone("manette déconnectée"); return }; if (!auPremierPlan) { finTestZone("arrêté : l'appli n'était plus à l'écran"); return }
    if (g.forceBloquee(t)) { finTestZone("bloqué", true); return }
    if (z.attend && t - z.ordreA > 500L) { z.attend = false; z.perdus++; z.deSuite++; if (z.deSuite >= 5) { finTestZone("la manette ne répond plus aux changements"); return } }
    if (z.lacherA != 0L || g.fige(t)) { if (z.lacherA == 0L) z.lacherA = t
        if (r < 0.15f) { z.lacherA = 0L; g.reprendre(t) } else { z.vue?.text = "Lâche complètement le stick gauche, je vérifie…"; if (t - z.lacherA > 5000L) { finTestZone("bloqué", true); return } }
        main.postDelayed({ tournerTestZone() }, 20L); return }
    if (z.phase == 1) {
        if (z.surPetit) { if (r >= 0.85f) { if (z.fondA == 0L) z.fondA = t else if (t - z.fondA >= 80L && !z.attend) { z.fondA = 0L; z.calmeA = 0L; basculerZone(false) } } else z.fondA = 0L }
        else if (r < 0.12f) { if (z.calmeA == 0L) z.calmeA = t else if (t - z.calmeA >= 250L && !z.attend) { z.poussees++; z.fondA = 0L; basculerZone(true); if (z.poussees >= z.POUSSEES) z.phase = 2 } } else z.calmeA = 0L
        z.vue?.text = "1 sur 2 · Stick gauche : pousse à fond, garde un instant, lâche, attends une seconde.\n${z.poussees} sur ${z.POUSSEES}"
    } else {
        if (r > 0.20f && !z.attend && t - z.ordreA >= z.ENTRE_MS) basculerZone(!z.surPetit)
        z.vue?.text = "2 sur 2 · Stick gauche : fais des cercles, pousse et lâche, sans t'arrêter.\n${z.faits} changements sur ${z.SERRES}"
        if (z.faits >= z.SERRES) { finTestZone(null); return } }
    if (t - z.debut > z.DUREE_MS) { finTestZone("temps écoulé"); return }
    main.postDelayed({ tournerTestZone() }, 20L) }

/** Texte du résultat (fonction pure, testée). */
internal fun texteTestZone(raison: String?, bloque: Boolean, faits: Int, perdus: Int, trou: Long, courses: List<Int>, avances: List<Long>): String {
    val m = if (avances.isEmpty()) "" else "\nDépart avec la petite zone : la force sort à ${courses.sorted().getOrNull(courses.size / 2) ?: 0} % de course, ${avances.sorted()[avances.size / 2]} ms avant la grande zone (${avances.size} départs)."
    val fin = "\n$faits changements, $perdus sans réponse, plus long silence de la manette : $trou ms." + m
    return (if (bloque) "❌ Le stick s'est bloqué." else if (raison == null) "✅ Pas de blocage vu par l'appli." else "Test pas terminé : $raison.") + fin }
private fun MainActivity.remettreAutreProfil() { val p = tzP(); val n = TestZone.lire(p.getString(TestZone.NOTE, null)); if (n == null) { p.edit().remove(TestZone.NOTE).apply(); return }; if (!scuf.ready) return
    scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, n.second)); for ((c, b) in n.third) scuf.send(zEcrire(c, n.first, b)); p.edit().remove(TestZone.NOTE).apply() }
internal fun MainActivity.finTestZone(raison: String?, bloque: Boolean = false) { val z = TestZone; if (!z.actif || z.phase == 9) return; z.phase = 9; bancAttente = null
    val dit = texteTestZone(raison, bloque, z.faits, z.perdus, z.trou, z.courses, z.avances); remettreAutreProfil(); for (c in z.CODES) { dernierEnvoi.remove(cfgKey(c, z.autre, 0)); cfg.remove(cfgKey(c, z.autre, 0)) }
    noterJournal("Stick gauche", "test de la zone à deux états", dit.replace("\n", " "), false); tzP().edit().putString(z.RESULTAT, dit).apply()
    main.postDelayed({ z.actif = false; z.vue = null; bancActif = false; Miroir.reponsesEcriture = 0; setStreams(modeFor(currentTab)); appliquerVoulues(); rebuildKeepScroll(); planifierMiroir(2000L)
        if (bloque) dialogue().setTitle("Le stick s'est bloqué").setMessage("Débranche la manette, puis rebranche-la : il doit revenir. L'idée est abandonnée, rien n'a été ajouté à ton jeu.").setPositiveButton("Fermer", null).show()
        else if (z.faits > 100) dialogue().setTitle("Ton stick gauche marche-t-il ?").setMessage("Pousse-le dans tous les sens et regarde la PS5. L'appli ne peut pas tout voir : c'est toi qui le sais.").setPositiveButton("Oui, normal") { _, _ -> reponseTestZone("Et toi, tu as dit : il marche.") }.setNegativeButton("Non, bloqué") { _, _ -> reponseTestZone("Mais tu as dit : bloqué. Débranche et rebranche la manette.") }.show() }, 800L) }
private fun MainActivity.reponseTestZone(r: String) { tzP().edit().putString(TestZone.RESULTAT, tzP().getString(TestZone.RESULTAT, "") + "\n" + r).apply(); noterJournal("Stick gauche", "test de la zone : ta réponse", r, false); rebuildKeepScroll() }
/** À la connexion : un test coupé en route laisse un profil à remettre. */
internal fun MainActivity.testZoneConnexion() { if (!TestZone.actif && tzP().contains(TestZone.NOTE)) { Miroir.ackAttendus++; main.postDelayed({ Miroir.ackAttendus = 0 }, 1500L); remettreAutreProfil(); noterJournal("Stick gauche", "test de la zone", "profil d'essai remis comme avant", false) } }
internal fun MainActivity.carteTestZone(): View { val z = TestZone; val t = title("🧪 Zone à deux états : le test").apply { tag = "fixe" }
    if (z.actif) { val c = texte("Je prépare la manette, lâche tout…", 16f, TEXT).apply { keepScreenOn = true }; z.vue = c; return card(t, c, button("Arrêter") { finTestZone("arrêté par toi") }) }
    val r = tzP().getString(z.RESULTAT, null)
    return card(*listOfNotNull(t, body("4 minutes environ, jamais pendant un jeu : laisse la PS5 sur son écran d'accueil. Si le stick se bloque, débranche la manette. Tes réglages ne changent pas.").apply { maxLines = 6 }, r?.let { body(it).apply { maxLines = 9 } }, button(if (r == null) "Commencer le test" else "Refaire le test") { lancerTestZone() }).toTypedArray()) }
