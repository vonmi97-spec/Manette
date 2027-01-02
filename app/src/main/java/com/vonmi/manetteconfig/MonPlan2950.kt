package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 29.5 : le plan jusqu'au platine, étape par étape, à cocher. Horizon d'abord. Un trophée gagné coche sa ligne tout seul, d'après la dernière lecture des trophées.
 * Écrit le 01/01/2027 d'après PowerPyx (trophées, armes), Push Square (arène) et Game8 (quêtes). Fichier : « # numéro|étape », « ? conseil », « - identifiant|texte|début des noms anglais de trophées, séparés par / ; = devant un nom : le nom entier ».
 * 29.6 : NBA 2K26 et F1 25 d'après Nerdburglars, FC 24 d'après FIFAUTeam, lus le 01/01/2027. 29.8 : les huit autres jeux d'aventure, d'après PowerPyx, Nerdburglars (The Witcher 3) et Gamepressure (Banishers). & entre deux trophées : il les faut tous.
 */
internal class ChosePlan(val id: String, val texte: String, val trophees: List<String>, val tous: Boolean = false)
internal class EtapePlan(val id: String, val nom: String, val conseil: String, val choses: List<ChosePlan>) { /** 29.7 : contre des joueurs ; à part, il ne joue pas en ligne. */ val enLigne get() = nom.startsWith("🌐") || nom.startsWith("➕") }
internal object MonPlan {
    val JEUX = listOf("horizon", "nba2k26", "fc24", "f1", "cp2077", "swo", "got", "w3", "dav", "kcd2", "wolong", "banishers")
    /** 29.9 : FC 24, gagner chaque championnat en carrière de joueur. Même fiche, sans trophée. Liste d'après FIFAUTeam. */
    const val TITRES = "fc24_titres"
    /** 30.0 : NBA 2K26, son ailier et l'ordre des améliorations. Même fiche, sans trophée. */
    const val AILIER = "nba2k26_ailier"
    /** 30.1 : The Witcher 3, compétences et équipement du début en Marche de la mort (Remastered 5.02, d'après ConsolePulse et Witcher Hour). */
    const val GERALT = "w3_geralt"
    /** 30.2 : The Witcher 3, le suivi des trophées dans l'ordre de l'histoire ; FC 24, son buteur. */
    const val SUIVI_W3 = "w3_suivi"
    const val BUTEUR = "fc24_buteur"
    /** Icône et nom des fiches qui ne sont pas des plans de trophées. */
    val FICHES = mapOf(TITRES to ("⚽" to "Mes championnats gagnés"), AILIER to ("🏀" to "Mon ailier"), GERALT to ("⚔️" to "Mon Geralt"), SUIVI_W3 to ("📍" to "Mon suivi des trophées"), BUTEUR to ("🎯" to "Mon buteur"))
    /** Le jeu dont une fiche lit les trophées (fonction pure, testée). */
    fun jeuDe(fiche: String) = fiche.substringBefore("_")
    /** Les étapes du fichier (fonction pure, testée). */
    fun lire(texte: String): List<EtapePlan> {
        val r = ArrayList<EtapePlan>()
        for (l in texte.lineSequence().map { it.trim() }) {
            if (l.startsWith("# ")) { val m = l.substring(2).split("|"); r.add(EtapePlan(m[0], m[1], "", emptyList())) }
            val e = r.lastOrNull() ?: continue
            if (l.startsWith("? ")) r[r.size - 1] = EtapePlan(e.id, e.nom, l.substring(2), e.choses)
            if (l.startsWith("- ")) { val m = l.substring(2).split("|"); r[r.size - 1] = EtapePlan(e.id, e.nom, e.conseil, e.choses + ChosePlan(m[0], m[1], m[2].split("/", "&").filter { it.isNotEmpty() }, "&" in m[2])) }
        }
        return r
    }
    /** Le trophée de cette ligne est-il gagné (fonction pure, testée). [acquis] : noms anglais mis à plat. */
    fun gagne(c: ChosePlan, acquis: Collection<String>) = if (c.tous) combien(c, acquis) == c.trophees.size else combien(c, acquis) > 0
    fun combien(c: ChosePlan, acquis: Collection<String>) = c.trophees.count { t -> acquis.any { vise(t, it) } }
    /** [t] du fichier désigne-t-il le trophée [nom], mis à plat (fonction pure, testée). */
    fun vise(t: String, nom: String) = if (t.startsWith("=")) nom == t.substring(1) else nom.startsWith(t)
    fun faite(c: ChosePlan, coches: Set<String>, acquis: Collection<String>) = c.id in coches || gagne(c, acquis)
    /** La première chose pas encore faite (fonction pure, testée). */
    fun prochaine(l: List<EtapePlan>, coches: Set<String>, acquis: Collection<String>): ChosePlan? = l.filter { !it.enLigne }.flatMap { it.choses }.firstOrNull { !faite(it, coches, acquis) }
}
private fun MainActivity.planP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun MainActivity.planCoches(jeu: String): Set<String> = planP().getStringSet("plan_$jeu", null).orEmpty().toSet()
private fun MainActivity.planAcquis(jeu: String): List<String> = lus(MonPlan.jeuDe(jeu)).orEmpty().filter { it.acquis }.map { CeQuiReste.plat(it.nomEn) }
private fun MainActivity.planDe(jeu: String): List<EtapePlan> = try { MonPlan.lire(assets.open("plans/$jeu.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }) } catch (_: Throwable) { emptyList() }
/** 29.5 : la ligne sur l'écran du jeu, avec la prochaine chose à faire. */
internal fun MainActivity.ligneMonPlan(jeu: String): View? {
    val l = planDe(jeu); if (l.isEmpty()) return null
    val f = planCoches(jeu); val a = planAcquis(jeu); val tout = l.filter { !it.enLigne }.flatMap { it.choses }; val nom = MonPlan.FICHES[jeu]?.second ?: if (l.any { it.enLigne }) "Mon plan sans jouer en ligne" else "Mon plan jusqu'au platine"
    return ligne(MonPlan.FICHES[jeu]?.first ?: "🗺️", "$nom : ${tout.count { MonPlan.faite(it, f, a) }} sur ${tout.size}", MonPlan.prochaine(l, f, a)?.let { "Ensuite : ${it.texte}" } ?: "Tout est fait") { ouvrirPlan(jeu) }
}
private fun MainActivity.ouvrirPlan(jeu: String) {
    val l = planDe(jeu); val f = planCoches(jeu); val a = planAcquis(jeu)
    val noms = l.map { e -> if (e.choses.isEmpty()) e.nom else { val n = e.choses.count { MonPlan.faite(it, f, a) }; (if (n == e.choses.size) "✅ " else "") + (if (e.enLigne) e.nom else "Étape ${e.id} : ${e.nom}") + " ($n sur ${e.choses.size})" } }
    dialogue().setTitle(MonPlan.FICHES[jeu]?.let { "${it.first} ${it.second}" } ?: "🗺️ Mon plan").setItems(noms.toTypedArray()) { _, i -> if (l[i].choses.isEmpty()) conseilPlan(jeu, l[i]) else ouvrirEtape(jeu, l[i]) }.setNegativeButton("Fermer", null).apply { if (jeu in MonPlan.FICHES && f.isNotEmpty()) setNeutralButton("Tout décocher") { _, _ -> toutDecocher(jeu) } }.show()
}
/** 30.3 : repartir de zéro sur une fiche, après accord. Les trophées gagnés restent cochés. */
private fun MainActivity.toutDecocher(jeu: String) { dialogue().setTitle("Tout décocher ?").setMessage("« ${MonPlan.FICHES[jeu]?.second} » repart de zéro. Les trophées déjà gagnés restent cochés, et tes autres fiches ne changent pas.").setPositiveButton("Décocher") { _, _ -> planP().edit().remove("plan_$jeu").apply(); rebuildKeepScroll(); ouvrirPlan(jeu) }.setNegativeButton("Annuler", null).show() }
private fun MainActivity.conseilPlan(jeu: String, e: EtapePlan) { dialogue().setTitle(e.nom).setMessage(e.conseil).setPositiveButton("OK") { _, _ -> if (e.choses.isEmpty()) ouvrirPlan(jeu) else ouvrirEtape(jeu, e) }.show() }
private fun MainActivity.ouvrirEtape(jeu: String, e: EtapePlan) {
    val a = planAcquis(jeu); val f = planCoches(jeu).toMutableSet(); val t = lus(MonPlan.jeuDe(jeu)).orEmpty()
    fun garder() { planP().edit().putStringSet("plan_$jeu", f.toSet()).apply(); rebuildKeepScroll() }
    fun nom(c: ChosePlan): String { if (MonPlan.gagne(c, a)) return "🏆 ${c.texte}"; if (c.tous) return "${c.texte} (${MonPlan.combien(c, a)} sur ${c.trophees.size})"; val p = t.firstOrNull { x -> x.but > 1 && c.trophees.any { MonPlan.vise(it, CeQuiReste.plat(x.nomEn)) } }; return c.texte + if (p == null) "" else " (${p.fait} sur ${p.but})" }
    dialogue().setTitle(if (e.enLigne) e.nom else "Étape ${e.id} : ${e.nom}").setMultiChoiceItems(e.choses.map { nom(it) }.toTypedArray(), BooleanArray(e.choses.size) { MonPlan.faite(e.choses[it], f, a) }) { _, i, oui -> if (oui) f.add(e.choses[i].id) else f.remove(e.choses[i].id) }
        .setPositiveButton("OK") { _, _ -> garder(); ouvrirPlan(jeu) }.setNeutralButton("Conseils") { _, _ -> garder(); conseilPlan(jeu, e) }.setNegativeButton("Annuler", null).show()
}
