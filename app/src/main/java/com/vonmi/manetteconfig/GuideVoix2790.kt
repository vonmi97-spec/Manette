package com.vonmi.manetteconfig

import android.Manifest
import android.content.Context
import android.view.View
import java.text.Normalizer

/*
 * 27.9 : « je veux que tu m'aides à faire certaines choses, comme les reliques ». Un guide lu dans le casque, une étape à la fois : une ruine ne change jamais, l'appli n'a donc pas besoin de voir l'écran.
 * Quand il a rejoué puis que ses mains s'arrêtent, la voix demande « La suite ? » ; il répond oui, répète, retour, non ou stop. Sans micro ou sans casque Bluetooth, il avance depuis l'appli.
 * Les ruines d'Horizon sont écrites pour l'appli d'après GameSkinny, Gameranx, Tseret et GameActuality, recoupés le 31/12/2026 ; pour The Witcher 3, Ghost of Tsushima et Dragon Age, ce sont les étapes des trophées (ETAPES).
 * 29.1 : Grands-cous, creusets et camps d'Horizon, d'après PowerPyx, GamesRadar, Game8 et Gamer Guides, relevés le 01/01/2027. « # nom|clés » relie un guide à sa chose à faire ; arrivé près d'elle, la voix le propose.
 */
internal class GuideAudio(val nom: String, val etapes: List<String>, val depart: Int = 0, val cles: List<String> = emptyList())
internal object GuideVoix {
    @Volatile var actif = false; var jeu = ""; var nom = ""; var etapes: List<String> = emptyList(); var i = 0
    private var bouge = 0L; private var parle = 0L; private var rejoue = 0; var occupe = false
    const val CALME_MS = 7000L; const val ECART_MS = 20_000L; const val ACTION = 4
    val JEUX = setOf("horizon") + ETAPES.keys
    val MOTS = listOf("oui", "la suite", "répète", "retour", "non", "stop")
    /** Lien des images, puis les guides (fonction pure, testée). */
    fun lire(texte: String): Pair<String?, List<GuideAudio>> { var lien: String? = null; val r = ArrayList<Pair<String, ArrayList<String>>>()
        for (l in texte.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }) if (l.startsWith("! ")) lien = l.substring(2) else if (l.startsWith("# ")) r.add(l.substring(2) to ArrayList()) else r.last().second.add(l)
        return lien to r.map { GuideAudio(it.first.substringBefore("|"), it.second, 0, it.first.substringAfter("|", "").split(",").filter { c -> c.isNotEmpty() }) } }
    /** 29.1 : le guide à proposer parmi ce qui reste ici ([ici], la voix dit les premiers d'abord). Du bon côté du lieu d'abord, jamais du côté opposé (fonction pure, testée). */
    fun aProposer(ici: List<Pair<AFaire, String>>, guides: List<GuideAudio>, refuses: Set<String>): Pair<AFaire, GuideAudio>? = ici.filter { "opposé" !in it.second && it.first.cle !in refuses }.sortedBy { if ("bon côté" in it.second) 0 else 1 }.firstNotNullOfOrNull { (a, _) -> guides.firstOrNull { a.cle in it.cles }?.let { a to it } }
    val refuses = HashMap<String, Long>(); const val REFUS_MS = 45 * 60_000L; var propose: Pair<String, GuideAudio>? = null
    /** Une étape de trophée, sans ses marques. */
    fun propre(e: String) = e.replace(Regex("^@[^@]*@"), "").trim().removePrefix("§").trim()
    /** O : suite, R : répète, P : étape d'avant, N : pas encore, S : arrêter, null : pas compris (fonction pure, testée). */
    fun reponse(entendu: List<String>): Char? { for (t in entendu) { val m = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").split(Regex("[^a-z]+")).toSet()
            fun un(vararg x: String) = x.any { it in m }
            val r = when { un("stop", "arrete", "arreter", "termine") -> 'S'; un("non", "nan", "attends", "attend", "attendre", "pas") -> 'N'; un("repete", "repeter", "encore", "redis", "pardon", "quoi", "comment") -> 'R'; un("retour", "avant", "precedente", "precedent") -> 'P'; un("oui", "ouais", "suite", "suivante", "suivant", "ok", "vas", "continue", "allez", "go", "fini", "fait") -> 'O'; else -> null }
            if (r != null) return r }
        return null }
    /** Il a parlé ou il commence : on attend qu'il rejoue. */
    fun dit(t: Long) { parle = t; bouge = t; rejoue = 0 }
    /** Un tic par seconde : vrai quand il a rejoué quelques secondes puis posé ses mains (fonction testée). */
    fun tic(t: Long, mains: Boolean): Boolean { if (mains) { bouge = t; rejoue++ }; return !occupe && rejoue >= ACTION && t - parle >= ECART_MS && t - bouge >= CALME_MS }
}
private fun MainActivity.gvP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun MainActivity.nomDuJeu(jeu: String) = JEUX_REGLAGE.firstOrNull { it.id == jeu }?.nom ?: jeu
private fun MainActivity.fichierGuides(jeu: String): Pair<String?, List<GuideAudio>> = try { GuideVoix.lire(assets.open("guides/$jeu.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }) } catch (_: Throwable) { null to emptyList() }
private fun MainActivity.guidesDe(jeu: String): List<GuideAudio> = fichierGuides(jeu).second + (if (jeu !in ETAPES) emptyList() else tropheesDe(jeu).filter { !it.acquis }.mapNotNull { t ->
    val e = Trophees.chemin(jeu, t)?.etapes.orEmpty(); if (e.size < 3) return@mapNotNull null; val f = etapesFaites(jeu, t); GuideAudio(t.nom, e.map { GuideVoix.propre(it) }, e.indices.firstOrNull { it !in f } ?: 0) }.sortedBy { it.nom })
private fun MainActivity.oreillePrete() = EcouteMachine.accord(this) && EcouteMachine.possible(this) && casqueSansFil()

private fun MainActivity.commencerGuide(jeu: String, g: GuideAudio) { val x = GuideVoix; x.jeu = jeu; x.nom = g.nom; x.etapes = g.etapes; x.i = g.depart; x.occupe = false; x.actif = true
    main.removeCallbacks(ticAstuces); main.postDelayed(ticAstuces, 1000L); setStreams(modeFor(currentTab)); noterJournal("Guide", g.nom, "commencé", false)
    if (EcouteMachine.possible(this) && !EcouteMachine.accord(this)) requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), EcouteMachine.DEMANDE) else majMaintien()
    direEtape(); rebuildKeepScroll() }
internal fun MainActivity.arreterGuide(mot: String = "arrêté") { val x = GuideVoix; if (!x.actif) return; x.actif = false; x.occupe = false; if (mot == "fini") { guideDeLieuFini(x.jeu, fichierGuides(x.jeu).second.firstOrNull { it.nom == x.nom }?.cles.orEmpty()); if (x.propose?.second?.nom == x.nom) x.propose = null }; noterJournal("Guide", x.nom, "$mot à l'étape ${x.i + 1} sur ${x.etapes.size}", false); setStreams(modeFor(currentTab)); majMaintien(); if (auPremierPlan) rebuildKeepScroll() }
/** L'étape en cours, dans le casque s'il y en a un. */
private fun MainActivity.direEtape() { val x = GuideVoix; x.dit(System.currentTimeMillis()); val t = x.etapes.getOrNull(x.i) ?: return; if (casquePret()) parlerAuCasque(t) }
private fun MainActivity.avancerGuide(de: Int) { val x = GuideVoix; val n = x.i + de; if (n >= x.etapes.size) { arreterGuide("fini"); return }; x.i = n.coerceAtLeast(0); direEtape(); rebuildKeepScroll() }

/** Chaque seconde pendant un guide. */
internal fun MainActivity.unTicGuide() { val x = GuideVoix; val t = System.currentTimeMillis(); if (!scuf.ready) return
    val mains = stickAmplitude[0] > 0.12f || stickAmplitude[1] > 0.12f || gachetteVal[0] > 0.1f || gachetteVal[1] > 0.1f; if (!x.tic(t, mains)) return
    if (!casquePret() || !oreillePrete()) return
    x.occupe = true; val derniere = x.i == x.etapes.size - 1; var fin = false; var mot = "fini"
    demanderVoix(if (derniere) "C'est réussi ?" else "La suite ?", GuideVoix.MOTS, casquesConnus(), { l ->
        when (x.reponse(l)) { 'O' -> if (derniere) { fin = true; "Bien joué. Le guide est fini." } else { x.i++; x.etapes[x.i] }; 'R' -> x.etapes[x.i]; 'P' -> { x.i = (x.i - 1).coerceAtLeast(0); x.etapes[x.i] }; 'S' -> { fin = true; mot = "arrêté"; "D'accord, j'arrête le guide." }; 'N' -> "D'accord."; else -> "Je n'ai pas compris." }
    }) { r, _, _ -> x.occupe = false; x.dit(System.currentTimeMillis()); if (r != "réponse dite") noterJournal("Guide", x.nom, r, false); if (fin) arreterGuide(mot) else if (auPremierPlan) rebuildKeepScroll() } }

/** 29.1 : après « où je suis ». Micro déjà permis : la voix demande ; sinon elle dit que le guide attend dans Jouer. Vrai si elle a parlé. */
internal fun MainActivity.proposerGuide(jeu: String, reponse: String, ici: List<Pair<AFaire, String>>): Boolean { val x = GuideVoix; if (x.actif) return false; val t = System.currentTimeMillis(); x.refuses.values.removeAll { t - it > x.REFUS_MS }
    val (a, g) = x.aProposer(ici, fichierGuides(jeu).second, x.refuses.keys.toSet()) ?: run { x.propose = null; return false }; x.propose = jeu to g; if (!casquePret()) return false
    if (!EcouteMachine.voulue(this) || !oreillePrete()) { parlerAuCasque("$reponse J'ai un guide pour ${a.nom} : ouvre Jouer pour le lancer."); return true }
    var oui = false; x.occupe = true
    demanderVoix("$reponse Je t'aide pour ${a.nom} ?", x.MOTS, casquesConnus(), { l -> when (x.reponse(l)) { 'O' -> { oui = true; "C'est parti." }; 'N', 'S' -> { x.refuses[a.cle] = System.currentTimeMillis(); "D'accord." }; else -> "Je n'ai pas compris. Le guide attend dans Jouer." } }) { r, _, _ -> x.occupe = false; noterJournal("Guide", "proposé", "${g.nom} : ${if (oui) "oui" else r}", false); if (oui) main.postDelayed({ if (!x.actif) commencerGuide(jeu, g) }, 800L) else if (auPremierPlan) rebuildKeepScroll() }
    return true }
/** 29.2 : les guides de ce qui reste ici, pour les boutons de « Je suis ici ». */
internal fun MainActivity.guidesIci(jeu: String, cles: List<String>): List<GuideAudio> = fichierGuides(jeu).second.filter { g -> g.cles.any { it in cles } }.sortedBy { g -> g.cles.minOf { c -> cles.indexOf(c).let { if (it < 0) 999 else it } } }
internal fun MainActivity.lancerGuide(jeu: String, g: GuideAudio) { arreterGuide(); commencerGuide(jeu, g) }
private fun MainActivity.choisirGuide(jeu: String) { val faits = lieuxCoches(jeu); val l = guidesDe(jeu).filter { g -> g.cles.isEmpty() || g.cles.any { it !in faits } }.sortedBy { if (it.nom == GuideVoix.propose?.takeIf { p -> p.first == jeu }?.second?.nom) 0 else 1 }; if (l.isEmpty()) { toast("Aucun guide pour l'instant"); return }
    dialogue().setTitle("🧭 Quel guide ?").setItems(l.map { "${it.nom} (${it.etapes.size} étapes)" }.toTypedArray()) { _, i -> val g = l[i]
        dialogue().setTitle(g.nom).setMessage("La voix donne une étape à la fois dans ton casque.\n\nQuand tes mains s'arrêtent, elle demande « La suite ? ». Après le bip, réponds : oui, répète, retour, non, ou stop.\n\n" + (if (casquePret()) "" else "Aucun casque reconnu : tu liras les étapes ici. Pour le reconnaître : Astuces à l'oreille, Écouter un exemple.\n\n") + "Étape ${g.depart + 1} : ${g.etapes[g.depart]}").setPositiveButton("Commencer") { _, _ -> commencerGuide(jeu, g) }.setNeutralButton("🖼 Voir les images") { _, _ -> imagesDuGuide(jeu, g.nom) }.setNegativeButton("Fermer", null).show() }.setNegativeButton("Fermer", null).show() }
private fun MainActivity.imagesDuGuide(jeu: String, nom: String) { val u = fichierGuides(jeu).first?.takeIf { nom.startsWith("Ruine") || nom.startsWith("Quête") } ?: Sos.recherche(nomDuJeu(jeu), nom, true); try { startActivity(lienCarte(u)) } catch (_: Throwable) { toast("Aucun navigateur ne s'ouvre") } }
/** Dans Jouer : le guide en cours, ou la ligne pour en choisir un. */
internal fun MainActivity.vueGuideVoix(jeu: String): View { val x = GuideVoix
    if (!x.actif || x.jeu != jeu) return ligne("🧭", "Guide à la voix", x.propose?.takeIf { it.first == jeu }?.let { "📍 Près de toi : ${it.second.nom}" } ?: if (jeu == "horizon") "Grands-cous, creusets, camps et ruines, étape par étape" else "Tes trophées, étape par étape dans ton casque") { choisirGuide(jeu) }
    return card(title("🧭 ${x.nom}"), body("Étape ${x.i + 1} sur ${x.etapes.size}\n\n${x.etapes[x.i]}"), button(if (x.i == x.etapes.size - 1) "C'est fini" else "Étape suivante") { avancerGuide(1) }, button("Répéter") { avancerGuide(0) }, button("Étape d'avant") { avancerGuide(-1) }, button("🖼 Voir les images") { imagesDuGuide(jeu, x.nom) }, button("Arrêter le guide") { arreterGuide() }) }
