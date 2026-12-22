package com.vonmi.manetteconfig

import android.content.Context
import android.os.SystemClock

/*
 * 3.599 : test de fusion (manette posée, environ 1 min). Le jeu actif est appliqué sur un profil libre de deux façons, trois fois chacune, depuis le même départ :
 *  - aujourd'hui : préréglage du jeu écrit, relu, puis pack écrit par-dessus (le vrai chemin d'activation de l'appli) ;
 *  - fusion : le même calcul, mais rien ne part ; seul le résultat final est envoyé en une fois, puis relu.
 * Les 12 blocs lus dans la manette sont comparés entre les deux façons. À la fin, le profil et les réglages de l'appli sont remis comme avant.
 */
internal const val FUSION_TOURS = 3
internal const val CLE_REMISE_F = "essaiFusionRemise"

internal object FusionEssai {
    var actif = false
    /** Quand elle est là, les écritures de blocs y sont notées (« code:côté ») au lieu de partir vers la manette. */
    var capture: LinkedHashMap<String, ByteArray>? = null
}

internal class ResultatFusion {
    val avant = ArrayList<Long>(); val fusion = ArrayList<Long>(); val calcul = ArrayList<Long>()
    var compares = 0; val differents = LinkedHashSet<String>(); var echecs = 0
}

/** Blocs dont le contenu n'est pas le même (fonction pure, testée). */
internal fun blocsDifferents(a: Map<String, ByteArray>, b: Map<String, ByteArray>): List<String> =
    (a.keys + b.keys).filter { k -> val x = a[k]; val y = b[k]; x == null || y == null || !x.contentEquals(y) }

/** Bilan en clair (fonction pure, testée). */
internal fun texteFusion(jeu: String, profil: Int, r: ResultatFusion, remis: Boolean?, arret: String?): String {
    val l = ArrayList<String>()
    l.add("$jeu, essayé sur le profil ${profil + 1}")
    if (arret != null) l.add("arrêté : $arret")
    val a = mediane(r.avant); val f = mediane(r.fusion)
    if (a != null) l.add("aujourd'hui (préréglage puis pack) : $a ms (de ${r.avant.min()} à ${r.avant.max()}), ${r.avant.size} essais")
    if (f != null) l.add("fusion (une seule écriture) : $f ms (de ${r.fusion.min()} à ${r.fusion.max()}), ${r.fusion.size} essais, dont ${mediane(r.calcul) ?: 0} ms de calcul")
    if (r.echecs > 0) l.add("⚠ fusion mal reçue ${r.echecs} fois")
    if (r.compares > 0) l.add(if (r.differents.isEmpty()) "réglages dans la manette : identiques, ${r.compares} comparaisons sur 12 blocs"
        else "⚠ réglages différents : " + r.differents.joinToString(", ") { nomBlocEnvoi(it.substringBefore(":").toInt(), it.substringAfter(":").toInt()) })
    val complet = arret == null && r.compares == FUSION_TOURS && r.differents.isEmpty() && r.echecs == 0 && a != null && f != null
    l.add(when {
        !complet -> if (arret != null) "Test pas terminé : pas de conclusion" else "⚠ La fusion ne donne pas le même résultat : à corriger avant de l'utiliser"
        f!! < a!! -> "✔ Même résultat, ${a - f} ms gagnées par profil"
        else -> "Même résultat, mais la fusion n'est pas plus rapide"
    })
    l.add(when (remis) { true -> "profil remis comme avant et vérifié"; false -> "⚠ profil pas encore remis : il le sera à la prochaine connexion"; null -> "⚠ profil pas relu : il sera remis à la prochaine connexion" })
    return l.joinToString("\n")
}

internal fun noteFusion(slot: Int, blocs: Map<String, ByteArray>): String = "$slot|" + blocs.entries.joinToString(";") { (k, d) -> k + "=" + d.joinToString("") { "%02x".format(it.toInt() and 0xFF) } }
/** Note de remise en place relue ; null si elle est abîmée (fonction pure, testée). */
internal fun lireNoteFusion(s: String): Pair<Int, Map<String, ByteArray>>? = try {
    val slot = s.substringBefore("|").toInt()
    val m = s.substringAfter("|").split(";").associate { e -> val h = e.substringAfter("="); e.substringBefore("=") to ByteArray(h.length / 2) { h.substring(it * 2, it * 2 + 2).toInt(16).toByte() } }
    if (slot in 0..2 && m.size == ScufProtocol.SIDE_READS.size * 2 && m.values.none { it.isEmpty() }) slot to m else null
} catch (_: Throwable) { null }

/** Un test coupé en route : le profil libre reprend son contenu à la connexion. */
internal fun MainActivity.remettreFusion() {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val note = p.getString(CLE_REMISE_F, null) ?: return
    if (FusionEssai.actif || bancActif || !scuf.ready) return
    val (slot, blocs) = lireNoteFusion(note) ?: run { p.edit().remove(CLE_REMISE_F).apply(); return }
    bancActif = true   // le cache attend la fin de la remise
    ecrireEtVerifier(slot, blocs) { ok ->
        bancActif = false; Miroir.reponsesEcriture = 0
        if (ok) p.edit().remove(CLE_REMISE_F).apply()
        noterJournal("Profils", "test de fusion coupé en route", "profil ${slot + 1} " + if (ok) "remis et vérifié" else "pas encore remis", ok)
        if (scuf.ready) readConfig(slot)
        planifierMiroir(2000L)
    }
}

/** Remet tous les réglages de l'appli tels qu'ils étaient (le test ne laisse aucune trace). */
private fun MainActivity.remettrePrefs(avant: Map<String, *>) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val ed = p.edit(); val la = p.all
    for (k in la.keys) if (k !in avant && k != CLE_REMISE_F) ed.remove(k)
    for ((k, v) in avant) if (la[k] != v) when (v) {
        is String -> ed.putString(k, v); is Int -> ed.putInt(k, v); is Boolean -> ed.putBoolean(k, v)
        is Long -> ed.putLong(k, v); is Float -> ed.putFloat(k, v)
        is Set<*> -> ed.putStringSet(k, v.filterIsInstance<String>().toSet())
    }
    ed.apply()
}

internal fun MainActivity.lancerEssaiFusion() {
    fun touchee() = stickAmplitude[0] > 0.2f || stickAmplitude[1] > 0.2f || gachetteTenue[0] || gachetteTenue[1]
    if (FusionEssai.actif) return
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (bancActif || prechauffeEnCours || jeuTousEnCours || miroirActif() || miroirEnConstruction() || etapesEcriture > 0) { toast("L'appli prépare les profils : réessaie dans quelques secondes"); return }
    if (scufActive != scufProfile) { toast("Affiche d'abord le profil actif de la manette"); return }
    if (!rafalePossible()) { toast("Cette manette n'accepte pas l'envoi en une fois"); return }
    if (touchee()) { toast("Pose la manette (sticks et gâchettes lâchés), puis recommence"); return }
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (prefs.contains(CLE_REMISE_F)) { toast("Remise en place du test précédent : réessaie dans quelques secondes"); remettreFusion(); return }
    val pr = scufProfile
    val trouve = (0..2).filter { it != pr }.firstNotNullOfOrNull { p -> JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, p) }?.let { p to it } }
    if (trouve == null) { toast("Active d'abord un jeu sur les 3 profils"); return }
    val (cible, jeu) = trouve
    val blocs = ScufProtocol.SIDE_READS.flatMap { c -> listOf("$c:0", "$c:1") }
    fun cle(k: String) = cfgKey(k.substringBefore(":").toInt(), cible, k.substringAfter(":").toInt())
    val r = ResultatFusion(); var arret: String? = null; var bougee = false
    var origine: Map<String, ByteArray> = emptyMap(); var depart: Map<String, ByteArray> = emptyMap(); val tetes = HashMap<String, ByteArray>()
    val prof = store.active
    val memoire = listOf(trigMode.copyOf(), trigStart.copyOf(), trigEnd.copyOf()); val choix = HashMap(presetSel)
    val diag = listOf(prof.leftAxial, prof.leftPenta, prof.rightAxial, prof.rightPenta)
    val textes = dernierChangementStick to dernierChangementGachette
    var reglages: Map<String, *> = emptyMap<String, Any>()
    var lus: Map<String, ByteArray> = emptyMap()

    toast("Test de fusion sur le profil ${cible + 1} : ne touche pas la manette (environ 1 min)")
    FusionEssai.actif = true; bancActif = true; jeuTousEnCours = true
    EssaiGachettes.observateur = { p -> if (manetteBougee(p)) bougee = true }   // aucun changement automatique pendant le test
    scuf.garderLienRapide(120_000L)

    /** Lit les 12 blocs du profil d'essai ; null s'il en manque après 3 s. */
    fun lireProfil(suite: (Map<String, ByteArray>?) -> Unit) {
        for (k in blocs) { lectureMs.remove(cle(k)); scuf.send(ScufProtocol.read(k.substringBefore(":").toInt(), cible, k.substringAfter(":").toInt())) }
        fun attendre(n: Int) {
            if (blocs.all { lectureMs[cle(it)] != null }) {
                val m = blocs.associateWith { k -> cfg[cle(k)]!!.let { if (it.size > 3) it.copyOfRange(3, it.size) else ByteArray(0) } }
                suite(if (m.values.any { it.isEmpty() }) null else m)
            } else if (n >= 60 || !scuf.ready) suite(null) else main.postDelayed({ attendre(n + 1) }, 50L)
        }
        attendre(0)
    }
    fun remettreAppli() {
        remettrePrefs(reglages)
        memoire[0].copyInto(trigMode); memoire[1].copyInto(trigStart); memoire[2].copyInto(trigEnd)
        presetSel.clear(); presetSel.putAll(choix)
        prof.leftAxial = diag[0]; prof.leftPenta = diag[1]; prof.rightAxial = diag[2]; prof.rightPenta = diag[3]; store.save()
        dernierChangementStick = textes.first; dernierChangementGachette = textes.second
        tramesPretes.clear()   // relues dans le téléphone au besoin
        main.removeCallbacks(verifyRun); verifyExpect.clear(); verifSilencieuse = false
    }
    fun finir(remis: Boolean?) {
        scufProfile = pr
        if (reglages.isNotEmpty()) remettreAppli()
        if (remis == true) prefs.edit().remove(CLE_REMISE_F).apply()
        val t = "Test de fusion du ${heure()}\n" + texteFusion(jeu.nom, cible, r, remis, arret)
        prefs.edit().putString("fusionTexte", t).apply()
        main.postDelayed({
            Miroir.reponsesEcriture = 0
            EssaiGachettes.observateur = null; jeuTousEnCours = false; bancActif = false; FusionEssai.actif = false
            noterJournal("Profils", "test de fusion", t.replace("\n", " · "), false)
            if (scuf.ready) { readConfig(cible); readConfig(pr) }
            appliquerVoulues(); setStreams(modeFor(currentTab)); refreshHeader(); toast("Test de fusion terminé"); rebuildKeepScroll(); planifierMiroir(3000L)
        }, 2000L)   // les derniers contrôles différés des zones passent pendant que les messages sont coupés
    }
    fun terminer(raison: String?) {
        arret = raison; scufProfile = pr
        if (origine.isEmpty()) { finir(true); return }
        if (!scuf.ready) { finir(null); return }
        ecrireEtVerifier(cible, origine) { ok -> finir(ok) }
    }
    /** Même départ pour chaque essai : contenu d'origine avec les 4 courbes changées de 1 %, et réglages de l'appli d'avant. */
    fun preparer(suite: () -> Unit) {
        scufProfile = pr
        if (!scuf.ready) { terminer("manette déconnectée"); return }
        if (bougee) { terminer("manette touchée"); return }
        remettreAppli()
        ecrireEtVerifier(cible, depart) { ok ->
            if (!ok) { terminer("le départ de l'essai n'est pas passé"); return@ecrireEtVerifier }
            for ((k, d) in depart) { cfg[cle(k)] = tetes[k]!! + d; dernierEnvoi.remove(cle(k)); envoiMs.remove(cle(k)) }
            main.postDelayed({ suite() }, 200L)
        }
    }
    lateinit var tour: (Int) -> Unit
    fun fusionner(k: Int) = preparer {
        val t0 = SystemClock.uptimeMillis(); val m = LinkedHashMap<String, ByteArray>()
        try { scufProfile = cible; FusionEssai.capture = m; jeuReglageAvecPack(jeu, packChoisi(jeu)) }
        catch (e: Throwable) { terminer("calcul de la fusion : ${e.javaClass.simpleName}"); return@preparer }
        finally { FusionEssai.capture = null; scufProfile = pr }
        val calcul = SystemClock.uptimeMillis() - t0
        ecrireEtVerifier(cible, m) { ok ->
            val ms = SystemClock.uptimeMillis() - t0
            if (ok) { r.fusion.add(ms); r.calcul.add(calcul) } else r.echecs++
            lireProfil { b ->
                if (b == null) { terminer("la manette n'a pas répondu"); return@lireProfil }
                r.compares++; r.differents.addAll(blocsDifferents(lus, b))
                tour(k + 1)
            }
        }
    }
    tour = { k ->
        if (k >= FUSION_TOURS) terminer(null)
        else preparer {
            val t0 = SystemClock.uptimeMillis()
            scufProfile = cible
            jeuReglageAvecPack(jeu, packChoisi(jeu))
            var calmes = 0
            fun attendre() {
                calmes = if (manetteFinie()) calmes + 1 else 0
                val ms = SystemClock.uptimeMillis() - t0
                if (calmes >= 2) {
                    r.avant.add(ms); scufProfile = pr
                    lireProfil { a -> if (a == null) terminer("la manette n'a pas répondu") else { lus = a; fusionner(k) } }
                } else if (!scuf.ready) terminer("manette déconnectée")
                else if (ms > 15_000L) {
                    if (etapesEcriture > 0 && ms < 25_000L) main.postDelayed({ attendre() }, 100L) else terminer("l'activation n'a pas fini en 15 s")
                } else main.postDelayed({ attendre() }, 100L)
            }
            attendre()
        }
    }
    restaurerMiroir("test de fusion")   // les profils de cache reprennent d'abord leur vrai contenu
    main.postDelayed({
        lireProfil { o ->
            if (o == null) { terminer("la manette n'a pas répondu"); return@lireProfil }
            for (k in blocs) tetes[k] = cfg[cle(k)]!!.copyOfRange(0, 3)
            reglages = prefs.all.toMap()
            prefs.edit().putString(CLE_REMISE_F, noteFusion(cible, o)).commit()
            origine = o
            depart = o.mapValues { (k, d) -> if (k.startsWith("${0x63}:") || k.startsWith("${0x65}:")) varianteCourbe(d) ?: d else d }
            tour(0)
        }
    }, 1500L)
}
