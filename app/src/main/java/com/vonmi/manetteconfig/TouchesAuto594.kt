package com.vonmi.manetteconfig

import android.content.Context
import android.os.SystemClock

/*
 * 3.594 : test automatique des touches en cache (manette posée, environ 2 min, rien à faire).
 * 1. Les 4 combos de FC 24 (R1 + Rond, Croix, Carré, Triangle) sont écrits l'un après l'autre sur deux palettes d'un profil libre et relus ;
 *    à chaque fois la manette y passe 0,5 s, comme si L2 était tenue, puis revient.
 * 2. Sommeil : plus aucune lecture ni écriture de l'appli pendant 1 min, liaison au ralenti. Au réveil : premier changement chronométré, touches relues.
 * 3. Tout est remis et relu. L'appli ne voit ni n'appuie les boutons : ce test ne dit pas ce que le jeu reçoit.
 */
internal const val AUTO_T_SOMMEIL = 60_000L
internal val COMBOS_AUTO = listOf("R1" to "Rond", "R1" to "Croix", "R1" to "Carré", "R1" to "Triangle")

internal class ResultatAutoT {
    val combos = ArrayList<Pair<String, Long?>>()   // null = pas gardé par la manette
    val bascules = ArrayList<Long>(); var rates = 0
    var reveil: Long? = null; var gardees: Boolean? = null; var joueIntact: Boolean? = null
}

/** Bilan en clair (fonction pure, testée). */
internal fun texteAutoT(r: ResultatAutoT, palettes: String, remis: Boolean?, arret: String?): String {
    val l = ArrayList<String>()
    if (arret != null) l.add("arrêté : $arret")
    if (palettes.isNotEmpty()) l.add("palettes utilisées : $palettes")
    for ((n, ms) in r.combos) l.add(if (ms != null) "$n : gardé et relu en $ms ms" else "$n : pas gardé par la manette")
    mediane(r.bascules)?.let { l.add("changement de profil : $it ms (au pire ${r.bascules.max()} ms), ${r.bascules.size} réussis sur ${r.bascules.size + r.rates}") }
    r.reveil?.let { l.add("premier changement après 1 min de sommeil : $it ms") }
    r.gardees?.let { l.add(if (it) "touches toujours en cache après le sommeil" else "⚠ touches perdues pendant le sommeil") }
    r.joueIntact?.let { l.add(if (it) "touches du profil joué intactes" else "⚠ touches du profil joué différentes d'avant : vérifie l'écran Boutons") }
    val complet = arret == null && r.combos.size == COMBOS_AUTO.size && r.combos.all { it.second != null } && r.rates == 0 && r.gardees == true && r.reveil != null && r.joueIntact == true && remis == true
    l.add(if (complet) "✔ Les touches tiennent en cache, même après un sommeil" else if (arret != null) "Test pas terminé : pas de conclusion" else "⚠ À voir : une des vérifications a échoué")
    l.add(when (remis) { true -> "touches du cache remises comme avant et vérifiées"; false -> "⚠ touches pas remises : écran Boutons, copie celles de ton profil sur les autres"; null -> "⚠ touches pas relues : elles seront remises à la prochaine connexion" })
    return l.joinToString("\n")
}

/** Manette touchée pendant le test : gâchette ou stick bougé (fonction pure, testée). */
internal fun manetteBougee(p: ByteArray): Boolean = when {
    p.size >= 6 && p[0].toInt() == 7 -> (p[2].toInt() and 0xFF) >= GACHETTE_APPUI_MIN || (p[4].toInt() and 0xFF) >= GACHETTE_APPUI_MIN
    p.size >= 18 && p[0].toInt() == 8 -> {
        fun v(i: Int) = ((p[2 + i * 2].toInt() and 0xFF) or (p[3 + i * 2].toInt() shl 8)).toShort() / 32768f
        kotlin.math.hypot(v(0), v(1)) > 0.3f || kotlin.math.hypot(v(4), v(5)) > 0.3f
    }
    else -> false
}

internal fun MainActivity.lancerTouchesAuto() {
    if (EssaiTouches.actif) { EssaiTouches.arreter?.invoke(); return }
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (bancActif || prechauffeEnCours || jeuTousEnCours || miroirActif() || miroirEnConstruction()) { toast("L'appli prépare les profils : réessaie dans quelques secondes"); return }
    if (scufActive != scufProfile) { toast("Affiche d'abord le profil actif de la manette"); return }
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (prefs.contains(CLE_REMISE_T)) {
        toast("Réparation des touches de l'essai précédent…")
        remettreTouchesEssai { ok -> if (ok) lancerTouchesAuto() else toast("Touches pas encore réparées : réessaie dans quelques secondes") }
        return
    }
    val codes = COMBOS_AUTO.map { (a, b) -> stdCode(a) to stdCode(b) }
    if (codes.any { it.first == null || it.second == null }) { toast("R1, Rond, Croix, Carré ou Triangle sans nom : nomme-les dans l'écran Boutons"); return }
    val pr = scufProfile; var slot = -1
    val r = ResultatAutoT(); val tables = HashMap<Int, ByteArray>()
    val origine = ArrayList<Pair<Int, Int>>(); var palettes = ""
    var fini = false; var ecrit = false; var arret: String? = null

    fun dire(t: String) { EssaiTouches.etat = t; EssaiTouches.vue?.text = t }
    fun demander(code: Int, trame: ByteArray, suite: (ByteArray?) -> Unit) {
        var clos = false
        bancAttente = { c, pl -> if (!clos && c == code) { clos = true; bancAttente = null; suite(pl) } }
        main.postDelayed({ if (!clos) { clos = true; bancAttente = null; suite(null) } }, 1500L)
        scuf.send(trame)
    }
    fun activer(p: Int, suite: (Boolean) -> Unit) = demander(ScufProtocol.WRITE_ACTIVE_PROFILE, ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, p)) { pl -> suite(pl != null && pl.size >= 3 && pl[2].toInt() == 0) }
    fun table(p: Int, suite: (ByteArray?) -> Unit) = demander(ScufProtocol.READ_REMAP, ScufProtocol.readRemap(p)) { suite(it?.copyOf()) }
    fun sorties(pl: ByteArray?) = entreesBoutons(pl)?.filter { it.etat == 1 }?.associate { it.entree to it.sortie }

    fun cloturer(remis: Boolean?) {
        bancAttente = null; EssaiGachettes.observateur = null
        EssaiTouches.actif = false; EssaiTouches.arreter = null; EssaiTouches.etat = ""
        if (remis == true) prefs.edit().remove(CLE_REMISE_T).apply()
        val t = "Test automatique des touches du ${heure()}\n" + texteAutoT(r, palettes, remis, arret)
        prefs.edit().putString("touchesAutoTexte", t).apply()
        noterJournal("Profils", "test automatique des touches", t.replace("\n", " · "), false)
        main.postDelayed({ testProfilsActif = false; bancActif = false; appliquerVoulues(); setStreams(modeFor(currentTab)); toast("Test automatique des touches terminé"); rebuildKeepScroll(); planifierMiroir(2000L) }, 700L)
    }
    fun terminer(raison: String?) {
        if (fini) return
        fini = true; arret = raison; dire("Remise en place…")
        fun remettre(essai: Int) {
            if (!scuf.ready) { cloturer(if (ecrit) null else true); return }
            activer(pr) { ok ->
                if (!ecrit) { cloturer(ok); return@activer }
                for ((e, s) in origine) scuf.send(ScufProtocol.writeRemap(slot, e, s))
                main.postDelayed({ table(slot) { t ->
                    val lues = sorties(t); val bon = ok && lues != null && origine.all { (e, s) -> lues[e] == s }
                    if (!bon && essai < 2) remettre(essai + 1)
                    else table(pr) { j -> if (j != null) r.joueIntact = assignationsIdentiques(tables[pr], j); cloturer(bon) }
                } }, 500L)
            }
        }
        // une réponse encore attendue ne doit pas être prise pour celle de la remise en place
        main.postDelayed({ remettre(0) }, 1600L)
    }
    /** Va sur le cache, y reste comme si L2 était tenue, puis revient. */
    fun allerRetour(tenue: Long, reveil: Boolean = false, suite: () -> Unit) {
        fun un(vers: Int, noter: (Long) -> Unit, apres: () -> Unit) {
            val t0 = SystemClock.uptimeMillis()
            activer(vers) { ok -> if (fini) return@activer; if (ok) noter(SystemClock.uptimeMillis() - t0) else r.rates++
                if (r.rates >= 3) terminer("changements de profil ratés") else apres() }
        }
        un(slot, { if (reveil) r.reveil = it else r.bascules.add(it) }) { main.postDelayed({ if (!fini) un(pr, { r.bascules.add(it) }) { main.postDelayed({ if (!fini) suite() }, 100L) } }, tenue) }
    }
    fun verifierReveil(attendu: List<Pair<Int, Int>>) {
        table(slot) { t -> if (fini) return@table; val lues = sorties(t); r.gardees = lues?.let { m -> attendu.all { (e, a) -> m[e] == a } }
            if (t == null) terminer("la manette n'a pas répondu au réveil") else terminer(null) }
    }
    fun dormir(attendu: List<Pair<Int, Int>>) {
        setStreams(0); scuf.lienEquilibre()
        val debut = SystemClock.uptimeMillis()
        fun attendre() {
            if (fini) return
            if (!scuf.ready) { terminer("la manette s'est déconnectée pendant le sommeil"); return }
            val reste = AUTO_T_SOMMEIL - (SystemClock.uptimeMillis() - debut)
            if (reste > 0) { dire("💤 Sommeil : encore ${(reste + 999) / 1000} s"); main.postDelayed({ attendre() }, minOf(reste, 1000L)); return }
            dire("Réveil…"); allerRetour(500L, reveil = true) { setStreams(3); verifierReveil(attendu) }
        }
        attendre()
    }
    fun combo(i: Int) {
        if (fini) return
        val (a, b) = codes[i]; val nom = "${COMBOS_AUTO[i].first} + ${COMBOS_AUTO[i].second}"
        val voulu = listOf(origine[0].first to a!!, origine[1].first to b!!)
        dire("Combo ${i + 1} sur ${COMBOS_AUTO.size} : $nom")
        val t0 = SystemClock.uptimeMillis()
        for ((e, s) in voulu) scuf.send(ScufProtocol.writeRemap(slot, e, s))
        table(slot) { t ->
            if (fini) return@table
            val lues = sorties(t); val ok = lues != null && voulu.all { (e, s) -> lues[e] == s }
            r.combos.add(nom to if (ok) SystemClock.uptimeMillis() - t0 else null)
            allerRetour(500L) { allerRetour(500L) { if (i + 1 < codes.size) combo(i + 1) else dormir(voulu) } }
        }
    }
    fun lireTables(p: Int) {
        if (fini) return
        if (p <= 2) { table(p) { t -> t?.let { tables[p] = it }; lireTables(p + 1) }; return }
        slot = (0..2).firstOrNull { it != pr && assignationsIdentiques(tables[pr], tables[it]) } ?: -1
        if (slot < 0) { terminer("aucun autre profil n'a les mêmes touches que le profil ${pr + 1} : écran Boutons, copie-les, puis recommence"); return }
        val libres = entreesBoutons(tables[slot]).orEmpty().filter { it.entree >= 0x11 && it.etat == 1 }.take(2)
        if (libres.size < 2) { terminer("il faut deux palettes avec une action"); return }
        for (e in libres) origine.add(e.entree to e.sortie!!)
        val phys = physMap()
        palettes = libres.joinToString(" et ") { e -> phys.entries.firstOrNull { it.value == e.entree }?.key ?: inName(e.entree) }
        prefs.edit().putString(CLE_REMISE_T, "$slot|$pr|" + origine.joinToString(",") { "${it.first}:${it.second}" }).commit()
        ecrit = true; combo(0)
    }
    bancActif = true; testProfilsActif = true
    lectureBoutonsJusqua = System.currentTimeMillis() + 5000L
    scuf.garderLienRapide(30_000L)
    EssaiTouches.actif = true; EssaiTouches.etape = -1; EssaiTouches.repondre = null
    EssaiTouches.arreter = { terminer("arrêté à la main") }
    dire("Préparation… pose la manette et n'y touche plus")
    EssaiGachettes.observateur = { p -> if (!fini && ecrit && manetteBougee(p)) terminer("manette touchée") }   // aucun changement automatique pendant le test
    setStreams(3)
    lireTables(0)
}
