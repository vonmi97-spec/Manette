package com.vonmi.manetteconfig

import android.content.Context

/**
 * 13.2 : tout se règle aussi sans la manette. Ce qui demande une écriture est noté ici, dans l'ordre, puis part à la connexion, manette posée. Une note reste tant que son réglage n'est pas parti.
 * Les réglages gardés dans le téléphone (degrés, hauteur, fermeté, options du jeu) n'ont besoin que d'une note « à refaire » ; les autres gardent leur valeur.
 */
internal object Attente {
    const val CLE = "attente1320"; const val JEU = "jeu"; const val PACK = "pack"; const val COUCHES = "couches"; const val COURSES = "courses"
    @Volatile var notes: Map<String, String> = emptyMap()
    @Volatile var jeton = 0; var essaisJeu = 0; var reluA = 0L; var tablesGardees = false
    fun lire(s: String?): Map<String, String> = LinkedHashMap<String, String>().also { m -> s.orEmpty().split(";").forEach { val i = it.indexOf('='); if (i > 0) m[it.substring(0, i)] = it.substring(i + 1) } }
    fun ecrire(m: Map<String, String>) = m.entries.joinToString(";") { "${it.key}=${it.value}" }
    /** La dernière valeur gagne et passe en dernier. Un jeu choisi refait tout : les réglages du jeu et des courbes notés avant n'ont plus d'objet (fonction pure, testée). */
    fun ajouter(m: Map<String, String>, cle: String, v: String): Map<String, String> = LinkedHashMap(m).also { n -> n.remove(cle); if (cle == JEU) { for (k in listOf(PACK, COUCHES, COURSES)) n.remove(k); n.keys.removeAll { it.startsWith("bloc:") || it.startsWith("tech:") } }; n[cle] = v }
    /** « fc24:1 » : jeu à mettre ou à retirer (fonction pure, testée). */
    fun jeu(m: Map<String, String> = notes): Pair<String, Boolean>? = m[JEU]?.split(":")?.takeIf { it.size == 2 }?.let { it[0] to (it[1] == "1") }
    /** Sans la manette, le jeu noté compte déjà comme choisi (fonction pure, testée). */
    fun actif(id: String, enVrai: Boolean, m: Map<String, String> = notes): Boolean = jeu(m)?.let { (j, on) -> if (on) j == id else j != id && enVrai } ?: enVrai
    /** Ce qui part d'abord : les touches, l'éclairage, le jeu, puis ce qui se pose par-dessus (fonction pure, testée). */
    fun prochaine(m: Map<String, String>): String? { fun rang(k: String): Int { return when { k.startsWith("touche:") -> 0; k.startsWith("eclairage:") || k == "poll" -> 1; k == JEU -> 2; k == PACK -> 3; k.startsWith("tech:") -> 4; k == COUCHES -> 5; k == COURSES -> 6; else -> 7 } }
        return m.keys.minByOrNull { rang(it) } }
    fun resume(m: Map<String, String>, nomJeu: (String) -> String): List<String> { val t = m.keys.filter { it.startsWith("touche:") }.map { it.substringAfterLast(":") }.distinct().size
        return listOfNotNull(jeu(m)?.let { (j, on) -> if (on) "Jeu : ${nomJeu(j)}" else "${nomJeu(j)} à retirer" }, if (PACK in m) "Options du jeu" else null, m.keys.count { it.startsWith("tech:") }.let { if (it > 0) "$it technique${if (it > 1) "s" else ""}" else null }, if (COUCHES in m || COURSES in m || m.keys.any { it.startsWith("bloc:") }) "Courbes, degrés et zones" else null,
            if (t > 0) "$t touche${if (t > 1) "s" else ""}" else null, if (m.keys.any { it.startsWith("eclairage:") }) "Éclairage" else null, if ("poll" in m) "Taux de réponse" else null) }
    fun hexa(b: ByteArray) = b.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    fun deHexa(s: String): ByteArray? = if (s.length % 2 != 0) null else try { ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() } } catch (_: NumberFormatException) { null }
    /** « act~jeu~réglage » : technique choisie à la main sans la manette (fonction pure, testée). */
    fun technique(v: String): Triple<String, String?, String?>? = v.split("~").takeIf { it.size == 3 && it[0].isNotEmpty() }?.let { Triple(it[0], it[1].ifEmpty { null }, it[2].ifEmpty { null }) }
    /** Une lecture perdue bloquait tout jusqu'à la connexion suivante : on relit toutes les 6 s (fonction pure, testée). */
    fun relire(lu: Boolean, depuis: Long, relu: Long, maintenant: Long) = !lu && maintenant - maxOf(depuis, relu) >= 6000L
    /** La table des touches avec cette touche changée, 0 : désactivée ; intacte si la touche n'y est pas (fonction pure, testée). */
    fun tableAvec(t: ByteArray, entree: Int, action: Int): ByteArray { if (entreesBoutons(t)?.any { it.entree == entree } != true) return t
        val r = java.io.ByteArrayOutputStream(); r.write(t, 0, 9); var i = 9
        repeat(t[8].toInt() and 0xFF) { val n = when (t[i + 1].toInt()) { 1 -> 3; 0 -> 2; else -> 6 }; if ((t[i].toInt() and 0xFF) == entree) { r.write(t[i].toInt()); if (action == 0) r.write(0) else { r.write(1); r.write(action) } } else r.write(t, i, n); i += n }
        r.write(t, i, t.size - i); return r.toByteArray() }
}
private fun MainActivity.atP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun MainActivity.garderNotes(m: Map<String, String>) { Attente.notes = m; atP().edit().putString(Attente.CLE, Attente.ecrire(m)).apply() }
/** Note un réglage à envoyer plus tard. */
internal fun MainActivity.noterAttente(cle: String, v: String = "1") { garderNotes(Attente.ajouter(Attente.notes, cle, v)); toast("Gardé ✔ Appliqué dès que la manette est connectée") }
private fun MainActivity.retirerNote(cle: String) = garderNotes(Attente.notes - cle)
/** Au lancement : les notes, et les touches vues la dernière fois, pour les menus sans la manette. */
internal fun MainActivity.lireAttente() { Attente.notes = Attente.lire(atP().getString(Attente.CLE, null)); for (p in 0..2) if (Miroir.remapLu[p] == null) atP().getString("tablesVues_$p", null)?.let { Attente.deHexa(it) }?.takeIf { entreesBoutons(it) != null }?.let { Miroir.remapLu[p] = it; Attente.tablesGardees = true } }
/** Table lue sans rien tenir : gardée pour les menus. */
internal fun MainActivity.garderTable(p: Int, t: ByteArray) { if (p !in 0..2 || ToucheL2.enPlace || atP().contains("toucheL2Sale") || entreesBoutons(t) == null) return; val h = Attente.hexa(t); if (atP().getString("tablesVues_$p", null) != h) atP().edit().putString("tablesVues_$p", h).apply() }
/** Vrai si un réglage peut se faire : manette lue, ou manette absente mais déjà connue. */
internal fun MainActivity.reglable(): Boolean { if (scuf.ready) return layersReady(); if (profilLu(scufProfile)) return true; toast("Connecte la manette une première fois : je dois lire ses réglages"); return false }
internal fun MainActivity.texteLecture() = if (scuf.ready) "Je lis les touches : réessaie dans 3 secondes" else "Connecte la manette une première fois : je retiendrai ses touches"
/** Touche normale changée sans la manette : notée, et le dessin suit tout de suite. */
internal fun MainActivity.noterTouche(profils: List<Int>, entree: Int, action: Int) { var m = Attente.notes; for (p in profils) { m = Attente.ajouter(m, "touche:$p:$entree", "$action"); Miroir.remapLu[p]?.let { val t = Attente.tableAvec(it, entree, action); Miroir.remapLu[p] = t; garderTable(p, t) } }
    garderNotes(m); lastRemap = lastRemap.map { if (it.first == entree) entree to action.takeIf { a -> a > 0 } else it }; saveState(); toast("Gardé ✔ Appliqué dès que la manette est connectée"); rebuildKeepScroll() }
/** Dans Jouer, manette absente : ce qui attend. */
internal fun MainActivity.carteAttente(): android.view.View? { if (scuf.ready) return null; val l = Attente.resume(Attente.notes) { id -> JEUX_REGLAGE.firstOrNull { it.id == id }?.nom ?: id }
    return if (l.isEmpty()) null else card(title("📴 En attente de la manette"), body(l.joinToString("\n") { "• $it" } + "\nAppliqué tout seul à la connexion.").apply { maxLines = 9 }) }

/** À la connexion : les tables gardées ne servent plus, les vraies sont relues ; puis les notes partent. */
internal fun MainActivity.connexionAttente() { if (Attente.tablesGardees) { Attente.tablesGardees = false; for (p in 0..2) Miroir.remapLu.remove(p) }
    val j = ++Attente.jeton; Attente.essaisJeu = 0; if (Attente.notes.isEmpty()) return
    val a = System.currentTimeMillis(); val n = Attente.resume(Attente.notes) { it }.size; toast("J'applique tes réglages : pose la manette un instant"); main.postDelayed({ viderAttente(j, a, n) }, 1500L) }
private fun MainActivity.viderAttente(j: Int, depuis: Long, n: Int) { if (j != Attente.jeton || !scuf.ready) return; fun encore(ms: Long) { main.postDelayed({ viderAttente(j, depuis, n) }, ms) }
    val pr = scufProfile; val lu = scufActive != null && LAYER_CODES.all { c -> (0..1).all { s -> (lectureMs[cfgKey(c, pr, s)] ?: 0L) >= depuis - 3000L } }
    if (!jeuTousEnCours && Attente.relire(lu, depuis, Attente.reluA, System.currentTimeMillis())) { Attente.reluA = System.currentTimeMillis(); noterJournal("Attente", "lecture de la manette incomplète", "relue", false); readConfig(pr) }   // 13.3
    if (!lu || jeuTousEnCours || bancActif || prechauffeEnCours || miroirEnConstruction() || !manetteFinie() || ToucheL2.enPlace || stickAmplitude.any { it > 0.2f } || gachetteTenue.any { it }) { encore(400L); return }
    val cle = Attente.prochaine(Attente.notes); if (cle == null) { noterJournal("Attente", "réglages faits sans la manette", "tous appliqués ($n)", true); toast("✔ Tes réglages sont dans la manette"); readConfig(scufProfile); rebuildKeepScroll(); return }
    val v = Attente.notes.getValue(cle); val c = cle.split(":")
    when {
        c[0] == "touche" -> { retirerNote(cle); val p = c[1].toInt(); val a = v.toInt(); scuf.send(if (a == 0) ScufProtocol.writeRemapOff(p, c[2].toInt()) else ScufProtocol.writeRemap(p, c[2].toInt(), a)); if (Attente.notes.keys.none { it.startsWith("touche:$p:") }) scuf.send(ScufProtocol.readRemap(p)); encore(60L); return }
        c[0] == "eclairage" -> { retirerNote(cle); Attente.deHexa(v)?.let { scuf.send(it) } }
        cle == "poll" -> { retirerNote(cle); scuf.send(ScufProtocol.read(ScufProtocol.WRITE_POLLING, v.toInt())); scuf.send(ScufProtocol.read(ScufProtocol.READ_POLLING)) }
        cle == Attente.JEU -> { val (id, on) = Attente.jeu() ?: ("" to false); val g = JEUX_REGLAGE.firstOrNull { it.id == id }
            // Retirée seulement quand le jeu est vraiment en place : une coupure au milieu, et il repart à la connexion suivante
            if (g == null || Attente.essaisJeu > 0 && jeuReglageActif(g, 0) == on || Attente.essaisJeu >= 3) { if (g != null && jeuReglageActif(g, 0) != on) { noterJournal("Attente", g.nom, "pas pris après 3 essais", false); toast("${g.nom} : la manette ne l'a pas pris, choisis-le de nouveau") }; retirerNote(cle) }
            else { Attente.essaisJeu++; jeuSurTousProfils(g, on, garderPack = true) } }
        cle == Attente.PACK -> { retirerNote(cle); JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, scufProfile) }?.let { jeuReglageAvecPack(it, packChoisi(it)) } }
        c[0] == "tech" -> { retirerNote(cle); Attente.technique(v)?.let { (id, jeu, r) -> val s = if (cle.endsWith("0")) 0 else 1; if (c[1].startsWith("s")) actionStickAppliquer(s, id, jeuId = jeu, reglageId = r) else actionGachetteAppliquer(s, id, jeuId = jeu, reglageId = r) } }
        cle == Attente.COUCHES -> { retirerNote(cle); applyLayers() }
        cle == Attente.COURSES -> { retirerNote(cle); ecrireCourseGachettes(); ecrireZonesDepart() }
        c[0] == "bloc" -> { retirerNote(cle); val code = c[1].toInt(); val p = c[2].toInt(); val s = c[3].toInt(); val d = Attente.deHexa(v); if (d != null) { val k = cfgKey(code, p, s); envoiMs[k] = System.currentTimeMillis(); dernierEnvoi[k] = d.copyOf()
            scuf.send(ScufProtocol.read(code + 1, *(intArrayOf(p, s) + IntArray(d.size) { d[it].toInt() and 0xFF }))); scuf.send(ScufProtocol.read(code, p, s)) } }
        else -> retirerNote(cle) }
    encore(700L) }
