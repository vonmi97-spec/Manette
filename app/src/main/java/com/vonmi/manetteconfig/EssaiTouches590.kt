package com.vonmi.manetteconfig

import android.content.Context
import android.os.SystemClock
import android.view.View

/*
 * 3.590 : essai des touches en cache. Chaque profil a sa propre table de boutons : sur un profil libre, Carré et Triangle sont échangés, et la manette y passe tant que L2 est tenue.
 * L'appli ne voit pas les boutons : c'est le joueur qui regarde l'écran de la PS5 et répond. Question décisive : que devient une touche enfoncée au moment où le profil change ?
 * Seul le profil libre est modifié ; il est remis et relu à la fin (et à la connexion suivante si l'appli a été coupée pendant l'essai).
 */
internal const val ESSAI_T_BASCULES = 10
private const val ESSAI_T_ATTENTE = 180_000L
internal const val CLE_REMISE_T = "essaiTouchesRemise"

/** Une étape : ce qu'il faut faire et les réponses ; « bonne » = celle d'un cache utilisable, « bloque » = touche restée enfoncée. */
internal class EtapeT(val nom: String, val consigne: String, val choix: List<String>, val bonne: Int, val bloque: Int = -1)

internal val ETAPES_T = listOf(
    EtapeT("sans L2", "Sans toucher L2 : appuie 3 fois sur Triangle.", listOf("Ça ajoute des espaces", "Autre chose"), 0),
    EtapeT("touche échangée", "Tiens L2. Appuie 3 fois sur Triangle, puis relâche L2.", listOf("Ça efface (touche échangée)", "Ça ajoute des espaces (pas échangée)", "Rien ne se passe", "Autre chose"), 0),
    EtapeT("Triangle tenu, L2 appuyée", "Tiens Triangle. En le gardant, appuie sur L2 et attends 1 seconde. Relâche Triangle, puis L2. Fais-le 3 fois.",
        listOf("Des espaces, puis ça efface : normal", "Ça reste en espaces", "Tout s'arrête quand j'appuie sur L2", "Ça continue après avoir tout relâché", "Autre chose"), 0, 3),
    EtapeT("Triangle tenu, L2 relâchée", "Tiens L2, puis Triangle. En gardant Triangle, relâche L2 et attends 1 seconde. Relâche Triangle. Fais-le 3 fois.",
        listOf("Ça efface, puis des espaces : normal", "Ça continue d'effacer", "Tout s'arrête quand je relâche L2", "Ça continue après avoir tout relâché", "Autre chose"), 0, 3),
    EtapeT("appuis rapides", "Appuie vite et sans arrêt sur Triangle pendant que tu appuies et relâches L2, 10 fois.",
        listOf("Aucun problème", "Des appuis se perdent", "Des appuis comptent double", "Ça continue après avoir tout relâché"), 0, 3)
)

/** 3.593 : deux palettes voisines, pressées avec le même doigt, prennent chacune une action choisie tant que L2 est tenue. */
internal val ETAPES_PAIRE = listOf(
    EtapeT("sans L2", "Sans toucher L2 : presse les deux palettes ensemble, 3 fois.", listOf("Leurs actions normales", "Autre chose"), 0),
    EtapeT("ensemble, L2 tenue", "Tiens L2. Presse les deux palettes ensemble avec le même doigt, 10 fois, puis relâche L2.",
        listOf("Les deux actions partent à chaque fois", "Parfois une seule part", "Toujours une seule", "Les actions n'ont pas changé, ou rien"), 0),
    EtapeT("palettes tenues, L2 appuyée", "Tiens les deux palettes. En les gardant, appuie sur L2 et attends 1 seconde. Relâche tout. Fais-le 3 fois.",
        listOf("Rien ne reste appuyé", "Ça continue après avoir tout relâché", "Autre chose"), 0, 1),
    EtapeT("palettes tenues, L2 relâchée", "Tiens L2, puis les deux palettes. En les gardant, relâche L2 et attends 1 seconde. Relâche tout. Fais-le 3 fois.",
        listOf("Rien ne reste appuyé", "Ça continue après avoir tout relâché", "Autre chose"), 0, 1)
)

/** Conclusion des deux palettes (fonction pure, testée). */
internal fun conclusionPaire(r: List<Int>): String = when {
    r.size >= 2 && r[1] == 3 -> "Les palettes ne changent pas avec L2 : cette solution ne marche pas"
    r.size < ETAPES_PAIRE.size -> "Essai pas terminé : pas de conclusion"
    r[2] == 1 || r[3] == 1 -> "⚠ Une touche peut rester enfoncée : à ne pas utiliser en jeu"
    r[1] == 2 -> "Une seule des deux actions part : cette solution ne marche pas avec ces palettes"
    r.all { it == 0 } -> "✔ Les deux palettes font bien les deux actions ensemble avec L2 tenue"
    r[1] == 1 -> "Les deux actions partent, mais pas à chaque fois : question de doigt ou de palettes, essaie deux palettes plus proches"
    else -> "Les deux actions partent, mais un des gestes a donné un résultat inattendu"
}

/** Deux palettes et leurs actions pendant L2 : (touche, action). */
internal class PaireT(val nom: String, val ecritures: List<Pair<Int, Int>>)

/** Conclusion (fonction pure, testée). */
internal fun conclusionTouches(reponses: List<Int>): String = when {
    reponses.size < ETAPES_T.size -> "Essai pas terminé : pas de conclusion"
    reponses[0] != 0 -> "Le clavier de la PS5 ne réagit pas comme prévu à Triangle : essai à refaire dans un champ de texte"
    reponses[1] != 0 -> "La touche ne change pas avec L2 : les touches en cache ne marchent pas"
    ETAPES_T.indices.any { ETAPES_T[it].bloque >= 0 && reponses[it] == ETAPES_T[it].bloque } -> "⚠ Une touche peut rester enfoncée : à ne pas utiliser en jeu"
    ETAPES_T.indices.all { reponses[it] == ETAPES_T[it].bonne } -> "✔ Les touches en cache marchent, même enfoncées pendant le changement"
    else -> "La touche change bien avec L2, mais le changement a un défaut quand elle est enfoncée : utilisable seulement pour des touches appuyées après L2"
}

internal fun texteEssaiTouches(ecriture: Long?, bascules: List<Long>, rates: Int, enL2: List<Long>, reponses: List<Int>, remis: Boolean?, arret: String?, paire: String? = null): String {
    val etapes = if (paire != null) ETAPES_PAIRE else ETAPES_T
    val l = ArrayList<String>()
    if (arret != null) l.add("arrêté : $arret")
    ecriture?.let { l.add(if (paire != null) "$paire : écrit et relu en $it ms" else "2 touches échangées et relues en $it ms") }
    mediane(bascules)?.let { l.add("changement vers un profil aux touches différentes : $it ms (au pire ${bascules.max()} ms), ${bascules.size} réussis sur ${bascules.size + rates}") }
    mediane(enL2)?.let { l.add("avec L2 : $it ms (au pire ${enL2.max()} ms), ${enL2.size} changements") }
    for ((i, r) in reponses.withIndex()) l.add("${etapes[i].nom} : ${etapes[i].choix[r]}")
    l.add(if (paire != null) conclusionPaire(reponses) else conclusionTouches(reponses))
    l.add(when (remis) { true -> "touches remises comme avant et vérifiées"; false -> "⚠ touches pas remises : écran Boutons, copie celles de ton profil sur les autres"; null -> "⚠ touches pas relues : elles seront remises à la prochaine connexion" })
    return l.joinToString("\n")
}

internal object EssaiTouches { var etapes = ETAPES_T; var etape = -1; var actif = false; var repondre: ((Int) -> Unit)? = null; var arreter: (() -> Unit)? = null; var etat = ""; var vue: android.widget.TextView? = null }

/** Réparation notée par un essai : profil libre, profil joué, touches d'origine ; null si illisible (fonction pure, testée). */
internal class RemiseT(val slot: Int, val joue: Int, val touches: List<Pair<Int, Int>>)
internal fun lireRemiseT(s: String?): RemiseT? {
    val parts = s?.split("|") ?: return null
    val slot = parts.getOrNull(0)?.toIntOrNull()?.takeIf { it in 0..2 } ?: return null
    val joue = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..2 && it != slot } ?: return null
    val t = parts.getOrNull(2).orEmpty().split(",").mapNotNull { e -> val a = e.substringBefore(":").toIntOrNull(); val b = e.substringAfter(":").toIntOrNull(); if (a != null && b != null) a to b else null }
    return if (t.isEmpty()) null else RemiseT(slot, joue, t)
}

/** Les touches lues sont bien celles d'origine (fonction pure, testée). */
internal fun touchesRemises(lues: Map<Int, Int?>?, r: RemiseT): Boolean = lues != null && r.touches.all { (e, s) -> lues[e] == s }

private var remiseEnCours = false

/** Un essai coupé en route est réparé, puis relu ; la note n'est effacée qu'une fois les touches vérifiées (3.591). « suite » : vrai si tout est en ordre. */
internal fun MainActivity.remettreTouchesEssai(essai: Int = 0, suite: (Boolean) -> Unit = {}) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val note = p.getString(CLE_REMISE_T, null)
    if (note == null) { suite(true); return }
    val r = lireRemiseT(note)
    if (r == null) { p.edit().remove(CLE_REMISE_T).apply(); suite(true); return }
    if (EssaiTouches.actif || !scuf.ready || (remiseEnCours && essai == 0)) { suite(false); return }
    remiseEnCours = true
    if (scufActive == r.slot) scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, r.joue))
    for ((e, s) in r.touches) scuf.send(ScufProtocol.writeRemap(r.slot, e, s))
    main.postDelayed({
        Miroir.remapLu.remove(r.slot)
        lectureBoutonsJusqua = System.currentTimeMillis() + 3000L
        scuf.send(ScufProtocol.readRemap(r.slot))
        main.postDelayed({
            val ok = touchesRemises(entreesBoutons(Miroir.remapLu[r.slot])?.filter { it.etat == 1 }?.associate { it.entree to it.sortie }, r)
            if (!ok && essai < 2 && scuf.ready) remettreTouchesEssai(essai + 1, suite)
            else {
                remiseEnCours = false
                if (ok) p.edit().remove(CLE_REMISE_T).apply()
                noterJournal("Boutons", "essai des touches coupé en route", if (ok) "touches du profil ${r.slot + 1} remises et vérifiées" else "touches du profil ${r.slot + 1} pas encore remises", ok)
                suite(ok)
            }
        }, 1000L)
    }, 500L)
}

/** Choix des deux palettes (parmi celles qui ont déjà une action, pour pouvoir la remettre), puis de l'action de chacune pendant L2. */
internal fun MainActivity.choisirPaire() {
    if (EssaiTouches.actif) { EssaiTouches.arreter?.invoke(); return }
    val t = entreesBoutons(Miroir.remapLu[scufProfile])
    if (t == null) { toast("Boutons pas encore lus : attends 15 s après la connexion"); lireBoutonsDesProfils(); return }
    val phys = physMap()
    val palettes = t.filter { it.entree >= 0x11 && it.etat == 1 }.map { e -> Triple(e.entree, phys.entries.firstOrNull { it.value == e.entree }?.let { "Palette ${it.key}" } ?: inName(e.entree), e.sortie!!) }
    val actions = BOUTONS_STANDARD.filter { it != "L2" }.mapNotNull { n -> stdCode(n)?.let { n to it } }
    if (palettes.size < 2 || actions.size < 2) { toast("Il faut au moins deux palettes avec une action et deux touches nommées (écran Boutons)"); return }
    fun demanderPalette(titre: String, sauf: Int?, suite: (Triple<Int, String, Int>) -> Unit) {
        val l = palettes.filter { it.first != sauf }
        dialogue().setTitle(titre).setItems(l.map { "${it.second} (fait ${outName(it.third)})" }.toTypedArray()) { _, i -> suite(l[i]) }.setNegativeButton("Annuler", null).show()
    }
    fun demanderAction(titre: String, sauf: Int?, suite: (Pair<String, Int>) -> Unit) {
        val l = actions.filter { it.second != sauf }
        dialogue().setTitle(titre).setItems(l.map { it.first }.toTypedArray()) { _, i -> suite(l[i]) }.setNegativeButton("Annuler", null).show()
    }
    demanderPalette("Première palette", null) { p1 -> demanderAction("${p1.second} avec L2 tenue", null) { a1 ->
        demanderPalette("Seconde palette, juste à côté", p1.first) { p2 -> demanderAction("${p2.second} avec L2 tenue", a1.second) { a2 ->
            lancerEssaiTouches(PaireT("${p1.second} = ${a1.first}, ${p2.second} = ${a2.first}", listOf(p1.first to a1.second, p2.first to a2.second))); rebuildKeepScroll()
        } } } }
}

internal fun MainActivity.lancerEssaiTouches(paire: PaireT? = null) {
    if (EssaiTouches.actif) { EssaiTouches.arreter?.invoke(); return }
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (bancActif || prechauffeEnCours || jeuTousEnCours || miroirActif() || miroirEnConstruction()) { toast("L'appli prépare les profils : réessaie dans quelques secondes"); return }
    if (scufActive != scufProfile) { toast("Affiche d'abord le profil actif de la manette"); return }
    if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche les gâchettes, puis recommence"); return }
    // 3.591 : un essai précédent a été coupé : ses touches sont réparées et vérifiées d'abord
    if (getSharedPreferences("etat", Context.MODE_PRIVATE).contains(CLE_REMISE_T)) {
        toast("Réparation des touches de l'essai précédent…")
        remettreTouchesEssai { ok -> if (ok) lancerEssaiTouches(paire) else toast("Touches pas encore réparées : réessaie dans quelques secondes") }
        return
    }
    val carre = stdCode("Carré"); val triangle = stdCode("Triangle")
    if (paire == null && (carre == null || triangle == null)) { toast("Carré ou Triangle inconnus de l'appli : nomme-les dans l'écran Boutons"); return }
    val etapes = if (paire != null) ETAPES_PAIRE else ETAPES_T
    /** Touches à changer sur le profil libre ; sans paire choisie, Carré et Triangle échangent leurs sorties. */
    var ecritures: List<Pair<Int, Int>> = paire?.ecritures ?: emptyList()
    val pr = scufProfile; var slot = -1
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val origine = ArrayList<Pair<Int, Int>>()
    val bascules = ArrayList<Long>(); val enL2 = ArrayList<Long>(); var rates = 0; var ecriture: Long? = null
    val reponses = ArrayList<Int>(); var arret: String? = null; var fini = false; var ecrit = false
    var veille = 0

    fun demander(code: Int, trame: ByteArray, suite: (ByteArray?) -> Unit) {
        var clos = false
        bancAttente = { c, pl -> if (!clos && c == code) { clos = true; bancAttente = null; suite(pl) } }
        main.postDelayed({ if (!clos) { clos = true; bancAttente = null; suite(null) } }, 1500L)
        scuf.send(trame)
    }
    fun activer(p: Int, suite: (Boolean) -> Unit) = demander(ScufProtocol.WRITE_ACTIVE_PROFILE, ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, p)) { pl -> suite(pl != null && pl.size >= 3 && pl[2].toInt() == 0) }
    fun touches(p: Int, suite: (Map<Int, Int?>?) -> Unit) = demander(ScufProtocol.READ_REMAP, ScufProtocol.readRemap(p)) { pl -> suite(entreesBoutons(pl)?.filter { it.etat == 1 }?.associate { it.entree to it.sortie }) }

    fun cloturer(remis: Boolean?) {
        bancAttente = null; EssaiGachettes.observateur = null
        EssaiTouches.actif = false; EssaiTouches.etape = -1; EssaiTouches.repondre = null; EssaiTouches.arreter = null; EssaiTouches.etat = ""
        if (remis == true) prefs.edit().remove(CLE_REMISE_T).apply()
        val t = "Essai des touches en cache du ${heure()}\n" + texteEssaiTouches(ecriture, bascules, rates, enL2, reponses, remis, arret, paire?.nom)
        prefs.edit().putString("essaiTouchesTexte", t).apply()
        noterJournal("Profils", "essai des touches en cache", t.replace("\n", " · "), false)
        main.postDelayed({ testProfilsActif = false; bancActif = false; appliquerVoulues(); setStreams(modeFor(currentTab)); toast("Essai des touches terminé"); rebuildKeepScroll(); planifierMiroir(2000L) }, 700L)
    }
    fun terminer(raison: String?) {
        if (fini) return
        fini = true; arret = raison; EssaiTouches.etape = -1; EssaiTouches.etat = "Remise en place…"; rebuildKeepScroll()
        fun remettre(essai: Int) {
            if (!scuf.ready) { cloturer(if (ecrit) null else true); return }
            activer(pr) { ok ->
                if (!ecrit) { cloturer(ok); return@activer }
                for ((e, s) in origine) scuf.send(ScufProtocol.writeRemap(slot, e, s))
                main.postDelayed({ touches(slot) { t -> val bon = ok && t != null && origine.all { (e, s) -> t[e] == s }; if (!bon && essai < 2) remettre(essai + 1) else cloturer(bon) } }, 500L)
            }
        }
        // une réponse encore attendue ne doit pas être prise pour celle de la remise en place
        main.postDelayed({ remettre(0) }, 1600L)
    }

    // ----- L2 tenue : profil aux touches échangées ; lâchée : profil joué -----
    var suivi = false; var voulu = pr; var actuel = pr; var enCours = false
    fun suivre() {
        if (fini || enCours || voulu == actuel) return
        enCours = true; val vers = voulu; val t0 = SystemClock.uptimeMillis()
        activer(vers) { ok -> enCours = false; if (ok) { actuel = vers; if (!fini) enL2.add(SystemClock.uptimeMillis() - t0) } else rates++
            if (!ok && rates >= 5) terminer("changements de profil ratés") else suivre() }
    }
    fun observer(p: ByteArray) {
        if (fini || !suivi || p.size < 6 || p[0].toInt() != 7) return
        val b = p[2].toInt() and 0xFF
        val v = if (b >= GACHETTE_APPUI_MIN) slot else if (b <= GACHETTE_LACHEE_MAX) pr else voulu
        if (v != voulu) { voulu = v; suivre() }
    }
    fun montrer(i: Int) {
        EssaiTouches.etape = i; EssaiTouches.etat = ""; rebuildKeepScroll()
        val v = ++veille
        main.postDelayed({ if (!fini && v == veille) terminer("pas de réponse depuis 3 minutes") }, ESSAI_T_ATTENTE)
    }
    fun basculer(i: Int) {
        if (fini) return
        if (i >= 2 * ESSAI_T_BASCULES) { suivi = true; montrer(0); return }
        val t0 = SystemClock.uptimeMillis()
        activer(if (i % 2 == 0) slot else pr) { ok -> if (fini) return@activer; if (ok) bascules.add(SystemClock.uptimeMillis() - t0) else rates++
            if (rates >= 3) terminer("changements de profil ratés") else main.postDelayed({ basculer(i + 1) }, 60L) }
    }
    fun echanger() {
        prefs.edit().putString(CLE_REMISE_T, "$slot|$pr|" + origine.joinToString(",") { "${it.first}:${it.second}" }).commit()
        ecrit = true; val t0 = SystemClock.uptimeMillis()
        for ((e, a) in ecritures) scuf.send(ScufProtocol.writeRemap(slot, e, a))
        touches(slot) { t ->
            if (fini) return@touches
            if (t == null || ecritures.any { (e, a) -> t[e] != a }) terminer("les touches n'ont pas pu être changées")
            else { ecriture = SystemClock.uptimeMillis() - t0; basculer(0) }
        }
    }
    bancActif = true; testProfilsActif = true
    lectureBoutonsJusqua = System.currentTimeMillis() + 5000L
    scuf.garderLienRapide(600_000L)
    EssaiTouches.actif = true; EssaiTouches.etapes = etapes; EssaiTouches.etat = "Préparation… ne touche pas la manette"
    EssaiTouches.arreter = { terminer("arrêté à la main") }
    EssaiTouches.repondre = { r -> if (!fini && EssaiTouches.etape == reponses.size) { reponses.add(r); if (reponses.size >= etapes.size || (paire != null && reponses.size == 2 && r == 3)) terminer(null) else montrer(reponses.size) } }
    EssaiGachettes.observateur = { observer(it) }   // aucun changement automatique pendant l'essai
    setStreams(3)
    // 3.591 : seulement sur un profil libre qui a exactement les touches du profil joué
    val tables = HashMap<Int, ByteArray>()
    fun lireTables(p: Int) {
        if (fini) return
        if (p <= 2) { demander(ScufProtocol.READ_REMAP, ScufProtocol.readRemap(p)) { pl -> pl?.let { tables[p] = it.copyOf() }; lireTables(p + 1) }; return }
        slot = (0..2).firstOrNull { it != pr && assignationsIdentiques(tables[pr], tables[it]) } ?: -1
        if (slot < 0) { terminer("aucun autre profil n'a les mêmes touches que le profil ${pr + 1} : écran Boutons, copie-les, puis recommence"); return }
        val t = entreesBoutons(tables[slot])?.filter { it.etat == 1 }?.associate { it.entree to it.sortie }
        val entrees = paire?.ecritures?.map { it.first } ?: listOf(carre!!, triangle!!)
        for (e in entrees) { val o = t?.get(e); if (o == null) { terminer("une des touches n'a pas d'action sur le profil ${slot + 1}"); return }; origine.add(e to o) }
        if (paire == null) ecritures = listOf(origine[0].first to origine[1].second, origine[1].first to origine[0].second)
        echanger()
    }
    lireTables(0)
}

internal fun MainActivity.essaiTouchesVues(): List<View> {
    val v = arrayListOf<View>(body("Touches en cache : sur un profil libre, Carré et Triangle sont échangés tant que tu tiens L2. Ouvre un champ de texte sur la PS5 (clavier à l'écran) : normalement Triangle ajoute un espace et Carré efface. Tu fais 5 gestes et tu réponds ici. Environ 3 min, puis tout est remis."))
    val i = EssaiTouches.etape
    if (EssaiTouches.actif && i in EssaiTouches.etapes.indices) {
        val e = EssaiTouches.etapes[i]
        v.add(body("Étape ${i + 1} sur ${EssaiTouches.etapes.size}\n${e.consigne}\n\nQue se passe-t-il à l'écran de la PS5 ?"))
        for ((k, c) in e.choix.withIndex()) v.add(bouton(c) { EssaiTouches.repondre?.invoke(k) })
    } else if (EssaiTouches.actif) v.add(body(EssaiTouches.etat).also { EssaiTouches.vue = it as? android.widget.TextView })
    v.add(bouton(if (EssaiTouches.actif) "Arrêter l'essai des touches" else "🔘 Tester les touches en cache") { lancerEssaiTouches(); rebuildKeepScroll() })
    if (!EssaiTouches.actif) {
        v.add(body("Test automatique : pose la manette, il n'y a rien à faire (environ 2 min). Les 4 combos de FC 24 (R1 + Rond, Croix, Carré, Triangle) passent en cache, la manette dort 1 min, puis tout est vérifié et remis."))
        v.add(bouton("💤 Test automatique des touches") { lancerTouchesAuto(); rebuildKeepScroll() })
        getSharedPreferences("etat", Context.MODE_PRIVATE).getString("touchesAutoTexte", null)?.let { v.add(body(it)) }
        v.add(body("Deux palettes voisines : tant que tu tiens L2, chacune prend l'action que tu choisis, et tu les presses avec le même doigt. Sur le clavier de la PS5, Croix et Triangle sont faciles à voir : une lettre et un espace."))
        v.add(bouton("🖐️ Tester deux palettes ensemble") { choisirPaire(); rebuildKeepScroll() })
    }
    if (!EssaiTouches.actif) getSharedPreferences("etat", Context.MODE_PRIVATE).getString("essaiTouchesTexte", null)?.let { v.add(body(it)) }
    return v
}
