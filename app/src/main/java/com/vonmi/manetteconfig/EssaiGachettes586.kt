package com.vonmi.manetteconfig

import android.content.Context
import android.os.SystemClock
import android.widget.TextView

/*
 * 3.586 : essai du cache sur les gâchettes (manette en main, environ 1 min 30). Avant de s'en servir en jeu, on mesure deux choses :
 * 1. à l'appui sur L2 ou R2, basculer sur un profil déjà prêt est-il plus rapide que d'écrire les courbes des deux sticks ?
 * 2. ce que la manette envoie (gâchette tenue, stick gauche poussé) a-t-il un accroc pendant la bascule ?
 * Trois sortes d'appuis en alternance : sans rien changer (référence), par le cache, en écrivant. Les courbes changent de 1 % seulement ; tout est remis et relu à la fin.
 */
internal const val ESSAI_G_TOURS = 5
internal const val ESSAI_G_TENUE = 500L
private const val ESSAI_G_ATTENTE = 30_000L

internal object EssaiGachettes {
    var observateur: ((ByteArray) -> Unit)? = null
    var arreter: (() -> Unit)? = null
    var consigne = ""
    var vue: TextView? = null
}

/** Une mesure : moment, position réelle (brut) et valeur envoyée au jeu (sortie). */
internal class PointG(val t: Long, val brut: Float, val sortie: Float)

/** Accroc : la position réelle reste au fond (95 % de son maximum), mais la valeur envoyée tombe sous la moitié de son maximum (fonction pure, testée). */
internal fun aUnAccroc(l: List<PointG>): Boolean {
    val haut = l.maxOfOrNull { it.brut } ?: return false
    if (haut <= 0f) return false
    val fond = l.filter { it.brut >= 0.95f * haut }
    // le début de l'appui ne compte pas : la sortie peut arriver un message après la position
    val apres = fond.dropWhile { it.sortie < 0.5f * (fond.maxOf { p -> p.sortie }) }
    val max = apres.maxOfOrNull { it.sortie } ?: return false
    return max > 0f && apres.any { it.sortie < 0.5f * max }
}

/** Temps entre le premier mouvement de la gâchette et 35 % de sa course, là où l'appli la dit « tenue » (fonction pure, testée). */
internal fun tempsJusquaTenue(l: List<PointG>): Long? {
    val haut = l.maxOfOrNull { it.brut } ?: return null
    val debut = l.firstOrNull { it.brut > GACHETTE_LACHEE_MAX } ?: return null
    return l.firstOrNull { it.t >= debut.t && it.brut >= 0.35f * haut }?.let { it.t - debut.t }
}

internal class ModeG(val nom: String) {
    val aller = ArrayList<Long>(); val retour = ArrayList<Long>(); var rates = 0
    var appuis = 0; var accrocsGachette = 0; var sticksVus = 0; var accrocsStick = 0; var trou = 0L
}

/** Bilan en clair (fonction pure, testée). */
internal fun texteEssaiGachettes(modes: List<ModeG>, montee: List<Long>, slot: Int, remis: Boolean?, arret: String?): String {
    val l = ArrayList<String>()
    if (arret != null) l.add("arrêté : $arret")
    for (m in modes) if (m.appuis > 0) l.add(m.nom + " : ${m.appuis} appuis" +
        (mediane(m.aller)?.let { ", appui $it ms (au pire ${m.aller.max()})" } ?: "") + (mediane(m.retour)?.let { ", retour $it ms (au pire ${m.retour.max()})" } ?: "") +
        (if (m.rates > 0) ", ${m.rates} ratés" else "") + ", accrocs de gâchette ${m.accrocsGachette}" +
        (if (m.sticksVus > 0) ", accrocs du stick gauche ${m.accrocsStick} sur ${m.sticksVus}" else ", stick gauche pas poussé") + ", plus long silence ${m.trou} ms")
    val (rien, cache, ecrit) = modes
    if (arret == null) {
        val a = mediane(cache.aller); val b = mediane(ecrit.aller)
        l.add(when {
            cache.rates > 0 || a == null -> "⚠ La bascule sur le cache n'est pas fiable"
            cache.accrocsGachette > rien.accrocsGachette || cache.accrocsStick > rien.accrocsStick -> "⚠ La bascule fait des accrocs : à ne pas utiliser en jeu"
            b == null -> "✔ Bascule sans accroc, mais pas de comparaison avec l'écriture"
            a < b -> "✔ Bascule sans accroc, plus rapide que l'écriture de ${b - a} ms"
            else -> "Bascule sans accroc, mais pas plus rapide que l'écriture ($a ms contre $b ms)" })
    }
    mediane(montee)?.let { l.add("du premier mouvement à « gâchette tenue » : $it ms, puis l'appli attend aujourd'hui $TENUE_MIN_MS ms avant une règle « tenue »") }
    l.add(when (remis) { true -> "tout est remis comme avant et vérifié"; false -> "⚠ pas remis exactement : réapplique ton jeu"; null -> "⚠ pas relu (profil ${slot + 1}) : réapplique ton jeu" })
    return l.joinToString("\n")
}

internal fun MainActivity.lancerEssaiGachettes() {
    if (EssaiTouches.actif) { toast("L'essai des touches est en cours"); return }
    if (EssaiGachettes.observateur != null) { EssaiGachettes.arreter?.invoke(); return }
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (bancActif || prechauffeEnCours || jeuTousEnCours || miroirActif() || miroirEnConstruction()) { toast("L'appli prépare les profils : réessaie dans quelques secondes"); return }
    if (scufActive != scufProfile) { toast("Affiche d'abord le profil actif de la manette"); return }
    if (stickAmplitude[0] > 0.2f || stickAmplitude[1] > 0.2f || gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche les sticks et les gâchettes, puis recommence"); return }
    val pr = scufProfile
    var slot = -1
    val blocs = ScufProtocol.SIDE_READS.flatMap { c -> listOf(c to 0, c to 1) }
    val sticks = listOf(0x63 to 0, 0x63 to 1)
    val origSlot = LinkedHashMap<Pair<Int, Int>, ByteArray>(); val origJoue = LinkedHashMap<Pair<Int, Int>, ByteArray>()
    val modes = listOf(ModeG("Sans rien changer"), ModeG("Par le cache"), ModeG("En écrivant les 2 sticks"))
    val montee = ArrayList<Long>()
    var arret: String? = null; var fini = false; var ecritSlot = false
    val rafale = rafalePossible()

    fun dire(t: String) { EssaiGachettes.consigne = t; EssaiGachettes.vue?.text = t }
    fun trame(p: Int, b: Pair<Int, Int>, d: ByteArray) = ScufProtocol.read(b.first + 1, p, b.second, *IntArray(d.size) { d[it].toInt() and 0xFF })
    fun demander(code: Int, trame: ByteArray, suite: (ByteArray?) -> Unit) {
        var clos = false
        bancAttente = { c, pl -> if (!clos && c == code) { clos = true; bancAttente = null; suite(pl) } }
        main.postDelayed({ if (!clos) { clos = true; bancAttente = null; suite(null) } }, 1500L)
        scuf.send(trame)
    }
    fun lire(p: Int, b: Pair<Int, Int>, suite: (ByteArray?) -> Unit) = demander(b.first, ScufProtocol.read(b.first, p, b.second)) { pl -> suite(if (pl != null && pl.size > 3) pl.copyOfRange(3, pl.size) else null) }
    fun verifier(p: Int, attendu: Map<Pair<Int, Int>, ByteArray>, suite: (Boolean) -> Unit) {
        val l = attendu.keys.toList()
        fun un(i: Int) { if (i >= l.size) suite(true) else lire(p, l[i]) { lu -> if (lu != null && lu.contentEquals(attendu[l[i]]!!)) un(i + 1) else suite(false) } }
        un(0)
    }
    fun activer(p: Int, suite: (Boolean) -> Unit) = demander(ScufProtocol.WRITE_ACTIVE_PROFILE, ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, p)) { pl -> suite(pl != null && pl.size >= 3 && pl[2].toInt() == 0) }

    fun cloturer(remis: Boolean?) {
        bancAttente = null; EssaiGachettes.observateur = null; EssaiGachettes.arreter = null; dire("")
        val t = "Essai du cache sur les gâchettes du ${heure()}\n" + texteEssaiGachettes(modes, montee, maxOf(slot, 0), remis, arret)
        getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString("essaiGachettesTexte", t).apply()
        noterJournal("Profils", "essai du cache sur les gâchettes", t.replace("\n", " · "), false)
        main.postDelayed({ testProfilsActif = false; bancActif = false; appliquerVoulues(); setStreams(modeFor(currentTab)); toast("Essai des gâchettes terminé"); rebuildKeepScroll(); planifierMiroir(2000L) }, 700L)
    }
    /** Toujours : profil joué remis actif, puis les deux profils réécrits et relus. */
    fun terminer(raison: String?) {
        if (fini) return
        fini = true; arret = raison
        dire("Remise en place…")
        if (!ecritSlot) { cloturer(if (origSlot.isEmpty()) true else scuf.ready); return }
        fun remettre(essai: Int) {
            if (!scuf.ready) { cloturer(null); return }
            activer(pr) { actif ->
                for ((b, d) in origSlot) scuf.send(trame(slot, b, d))
                for (b in sticks) scuf.send(trame(pr, b, origJoue[b]!!))
                main.postDelayed({ verifier(slot, origSlot) { a -> verifier(pr, sticks.associateWith { origJoue[it]!! }) { b -> if (!(actif && a && b) && essai < 2) remettre(essai + 1) else cloturer(actif && a && b) } } }, 1200L)
            }
        }
        // une réponse encore attendue ne doit pas être prise pour celle de la remise en place
        main.postDelayed({ remettre(0) }, 1600L)
    }

    // ----- Les appuis : L2 puis R2, les trois sortes en alternance -----
    val total = 2 * 3 * ESSAI_G_TOURS
    var n = 0
    var phase = 0            // 0 = attend l'appui, 1 = appuyée, 2 = retour en cours
    var arme = false; var actionFinie = true; var relachee = false
    var debutAppui = 0L; var dernierMessage = 0L; var signal = false; var veille = 0
    val pg = ArrayList<PointG>(); val ps = ArrayList<PointG>()
    var trou = 0L
    var variantes: Map<Pair<Int, Int>, ByteArray> = emptyMap()
    fun gachette() = if (n < total / 2) 0 else 1
    fun demanderAppui() {
        dire("Pousse le stick gauche à fond vers l'avant et garde-le.\nAppuie à fond sur ${if (gachette() == 0) "L2" else "R2"}, tiens 1 seconde, relâche.\nAppui ${n % (total / 2) + 1} sur ${total / 2}")
        val v = ++veille
        main.postDelayed({ if (!fini && v == veille) terminer(if (signal) "pas d'appui depuis 30 s" else "aucun signal reçu de la manette") }, ESSAI_G_ATTENTE)
    }
    fun ecrireSticks(d: Map<Pair<Int, Int>, ByteArray>, suite: (Boolean) -> Unit) {
        for (b in sticks) scuf.send(trame(pr, b, d[b]!!), sansReponse = rafale)
        lire(pr, sticks[1]) { lu -> suite(lu != null && lu.contentEquals(d[sticks[1]]!!)) }
    }
    fun agir(aller: Boolean, suite: () -> Unit) {
        val m = modes[n % 3]; val t0 = SystemClock.uptimeMillis()
        fun note(ok: Boolean) { if (fini) return; if (ok) (if (aller) m.aller else m.retour).add(SystemClock.uptimeMillis() - t0) else m.rates++; suite() }
        when (n % 3) { 0 -> suite(); 1 -> activer(if (aller) slot else pr) { note(it) }; else -> ecrireSticks(if (aller) variantes else origJoue) { note(it) } }
    }
    fun finAppui() {
        val m = modes[n % 3]
        m.appuis++
        if (aUnAccroc(pg)) m.accrocsGachette++
        if ((ps.maxOfOrNull { it.brut } ?: 0f) > 0.9f) { m.sticksVus++; if (aUnAccroc(ps)) m.accrocsStick++ }
        m.trou = maxOf(m.trou, trou); tempsJusquaTenue(pg)?.let { montee.add(it) }
        n++
        if (n >= total) { terminer(null); return }
        phase = 0; arme = false; pg.clear(); ps.clear(); trou = 0L; demanderAppui()
    }
    fun retour() {
        if (fini || phase != 1 || !relachee || !actionFinie) return
        phase = 2
        val court = pg.isNotEmpty() && pg.last().t - debutAppui < ESSAI_G_TENUE
        agir(false) { main.postDelayed({ if (!fini) { if (court) { phase = 0; arme = false; pg.clear(); ps.clear(); trou = 0L; toast("Appui trop court : tiens 1 seconde"); demanderAppui() } else finAppui() } }, 150L) }
    }
    fun observer(p: ByteArray) {
        if (fini || p.size < 2 || variantes.isEmpty()) return
        if (!scuf.ready) { terminer("manette déconnectée"); return }
        val t = SystemClock.uptimeMillis(); signal = true
        if (phase == 1 && !relachee && dernierMessage > 0L) trou = maxOf(trou, t - dernierMessage)
        dernierMessage = t
        when (p[0].toInt()) {
            8 -> if (p.size >= 18 && phase != 0) {
                fun v(i: Int) = ((p[2 + i * 2].toInt() and 0xFF) or (p[3 + i * 2].toInt() shl 8)).toShort() / 32768f
                ps.add(PointG(t, kotlin.math.hypot(v(0), v(1)), kotlin.math.hypot(v(2), v(3))))
            }
            7 -> if (p.size >= 6) {
                val g = gachette(); val b = p[2 + 2 * g].toInt() and 0xFF; val s = p[3 + 2 * g].toInt() and 0xFF
                if (phase == 0) {
                    if (b <= GACHETTE_LACHEE_MAX) { arme = true; pg.clear(); return }
                    if (!arme) return
                    pg.add(PointG(t, b.toFloat(), s.toFloat()))
                    if (b < GACHETTE_APPUI_MIN) return
                    phase = 1; relachee = false; actionFinie = false; debutAppui = pg[0].t; veille++
                    agir(true) { actionFinie = true; retour() }
                    val v = ++veille
                    main.postDelayed({ if (!fini && v == veille) terminer("gâchette restée enfoncée") }, ESSAI_G_ATTENTE)
                } else if (phase == 1 && !relachee) {
                    pg.add(PointG(t, b.toFloat(), s.toFloat()))
                    if (b <= GACHETTE_LACHEE_MAX) { relachee = true; retour() }
                }
            }
        }
    }

    // ----- Préparation : boutons, lecture des deux profils, cache prêt -----
    fun preparerCache() {
        val v = sticks.associateWith { varianteCourbe(origJoue[it]!!) ?: origJoue[it]!! }
        val contenu = LinkedHashMap<Pair<Int, Int>, ByteArray>().apply { putAll(origJoue); putAll(v) }
        ecritSlot = true
        for ((b, d) in contenu) scuf.send(trame(slot, b, d))
        main.postDelayed({ if (!fini) verifier(slot, contenu) { ok -> if (!fini) { if (!ok) terminer("le cache n'a pas pu être préparé") else { variantes = v; demanderAppui() } } } }, 800L)
    }
    fun lireProfil(p: Int, vers: LinkedHashMap<Pair<Int, Int>, ByteArray>, i: Int, suite: () -> Unit) {
        if (fini) return
        if (i >= blocs.size) { suite(); return }
        lire(p, blocs[i]) { lu -> if (fini) Unit else if (lu == null) terminer("la manette n'a pas répondu") else { vers[blocs[i]] = lu; lireProfil(p, vers, i + 1, suite) } }
    }
    val boutons = HashMap<Int, ByteArray>()
    fun lireBoutons(p: Int) {
        if (fini) return
        if (p > 2) {
            slot = (0..2).firstOrNull { it != pr && assignationsIdentiques(boutons[pr], boutons[it]) } ?: -1
            if (slot < 0) { terminer("aucun autre profil n'a les mêmes boutons (écran Boutons : recopier)"); return }
            lireProfil(pr, origJoue, 0) { lireProfil(slot, origSlot, 0) { preparerCache() } }
            return
        }
        demander(ScufProtocol.READ_REMAP, ScufProtocol.readRemap(p)) { pl -> pl?.let { boutons[p] = it.copyOf() }; lireBoutons(p + 1) }
    }
    bancActif = true; testProfilsActif = true
    lectureBoutonsJusqua = System.currentTimeMillis() + 5000L
    scuf.garderLienRapide(240_000L)
    EssaiGachettes.observateur = { observer(it) }
    EssaiGachettes.arreter = { terminer("arrêté à la main") }
    dire("Préparation… ne touche pas la manette")
    setStreams(3)
    lireBoutons(0)
}
