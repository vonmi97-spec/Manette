package com.vonmi.manetteconfig

import android.content.Context

/**
 * 18.1 : L2 et R2 en un seul changement (son idée : « faudrait que le téléphone fasse une seule chose »). Jeux d'aventure : le profil prêt de L2 et celui de R2 portent aussi leurs palettes, écrites d'avance, rien de tenu.
 * À l'appui, la manette change de profil et y reste jusqu'au lâcher : plus aucune touche réécrite, et le profil joué n'est jamais modifié ; au lâcher tout revient d'un coup.
 * Avant, chaque palette était réécrite à l'appui puis au lâcher : 98 à 207 ms avec plusieurs palettes (journaux du 25 et du 26/12/2026) ; un changement de profil : 18 à 40 ms.
 * Si le profil prêt est quitté pendant la tenue (geste du stick, L2 et R2 ensemble), les palettes s'écrivent comme avant.
 * Pour tout le reste de l'appli, ces palettes d'avance sont invisibles ([masquer]) : la table lue de ce profil est montrée avec les palettes du profil joué. Une note garde ce qu'il faut remettre.
 */
internal object PalettesPretes {
    const val CLE = "palettesPretes"; const val NOTE = "palettesPretesNote"
    /** Une palette d'avance : ce qu'elle fait sur ce profil, et ce qu'elle doit refaire si on l'enlève. */
    data class Avance(val action: Int, val origine: Int)
    @Volatile var actif = false; val note = LinkedHashMap<ToucheL2.Place, Avance>(); val sures = HashSet<ToucheL2.Place>(); val brutes = HashMap<Int, ByteArray>()
    /** Écritures en attente de leur réponse. */
    val attente = LinkedHashMap<ToucheL2.Place, Int>(); var attenteA = 0L; var refus = 0
    /** Gâchette tenue sur son profil prêt ; -1 : aucune. */
    @Volatile var sur = -1
    var fois = 0; var quittees = 0; var boucle = false; var dit = ""
    fun ecrire(n: Map<ToucheL2.Place, Avance>) = n.entries.joinToString(";") { (p, a) -> "${p.profil},${p.touche},${a.action},${a.origine}" }
    fun lire(s: String?): Map<ToucheL2.Place, Avance> = s.orEmpty().split(";").mapNotNull { e -> val v = e.split(",").map { it.toIntOrNull() ?: return@mapNotNull null }; if (v.size == 4 && v[0] in 0..2) ToucheL2.Place(v[0], v[1]) to Avance(v[2], v[3]) else null }.toMap()
    fun valeur(e: EntreeBouton?): Int? = if (e == null) null else if (e.etat == 0) ToucheL2.ETEINTE else if (e.etat == 1) e.sortie else null
    /** Morceaux de la table, par touche ; null : pas reconnue (fonction pure, testée). */
    private fun morceaux(t: ByteArray): LinkedHashMap<Int, ByteArray>? { if (entreesBoutons(t) == null) return null; val m = LinkedHashMap<Int, ByteArray>(); var i = 9
        repeat(t[8].toInt() and 0xFF) { val n = when (t[i + 1].toInt()) { 1 -> 3; 0 -> 2; else -> 6 }; m[t[i].toInt() and 0xFF] = t.copyOfRange(i, minOf(t.size, i + n)); i += n }; return m }
    /** La table du profil [p] telle qu'elle serait sans les palettes d'avance : elles reprennent celles du profil joué [src], sinon leur origine notée (fonction pure, testée). */
    fun masquer(p: Int, table: ByteArray, src: ByteArray?, note: Map<ToucheL2.Place, Avance>): ByteArray { val ici = note.filterKeys { it.profil == p }; if (ici.isEmpty()) return table
        val m = morceaux(table) ?: return table; val e = entreesBoutons(table)!!.associateBy { it.entree }; val ref = src?.let { morceaux(it) }; var change = false
        for ((pl, a) in ici) { if (valeur(e[pl.touche]) != a.action) continue; change = true; m[pl.touche] = ref?.get(pl.touche) ?: if (a.origine == ToucheL2.ETEINTE) byteArrayOf(pl.touche.toByte(), 0) else byteArrayOf(pl.touche.toByte(), 1, a.origine.toByte()) }
        return if (!change) table else table.copyOfRange(0, 9) + m.values.fold(ByteArray(0)) { x, y -> x + y } }
    /** Ce qu'il faut écrire : [remettre] vers la valeur normale, [poser] d'avance. [possible] : l'option peut servir dans ce jeu ; [joue] : le profil joué n'a jamais de palette d'avance (fonction pure, testée). */
    class Plan(val remettre: List<ToucheL2.Place>, val poser: Map<ToucheL2.Place, Int>)
    fun plan(possible: Boolean, voulues: Map<ToucheL2.Place, Int>, note: Map<ToucheL2.Place, Avance>, sures: Set<ToucheL2.Place>, joue: Int): Plan { val pris = voulues.keys.map { it.profil }.toSet()
        return Plan(note.keys.filter { it !in voulues && (!possible || it.profil == joue || it.profil in pris) }, if (!possible) emptyMap() else voulues.filter { (p, a) -> p.profil != joue && (p !in sures || note[p]?.action != a) }) }
}
private fun MainActivity.ppP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun cacheDe(g: Int) = if (g == 0) MiroirL2 else MiroirR2
private fun MainActivity.garderNote() { val x = PalettesPretes; ppP().edit().putString(x.NOTE, x.ecrire(x.note)).apply() }
/** L'option peut-elle servir maintenant ? Pas dans F1, les jeux de sport, ni avec le réglage en ligne. */
private fun MainActivity.palettesPretesPossibles() = PalettesPretes.actif && !LacherTranquille.agit(jeuAnticipation()) && PalettesPretes.refus < 3 && !EnLigne.actif && !SansAide.actif && (cacheSprint() || cacheGachettesJeu() && jeuAnticipation().substringBefore(".") != "f1")
/** 18.4 : dans FC 24, seulement R2 ; ailleurs les deux. */
private fun MainActivity.concernees(): List<Int> = if (jeuAnticipation().substringBefore(".") == "fc24") listOf(1) else listOf(0, 1)
/** Cette gâchette a des palettes à mettre sur son profil : il faut alors ce profil, même si elle ne change aucune courbe. */
internal fun MainActivity.palettesAPreparer(g: Int): Boolean = g in concernees() && palettesPretesPossibles() && reglesEffectives(g).isNotEmpty()
private fun MainActivity.voulues(): Map<ToucheL2.Place, Int> = concernees().flatMap { g -> val m = cacheDe(g); val s = m.slot; if (s == null || !m.pret || m.source != scufProfile) emptyList() else reglesEffectives(g).map { ToucheL2.Place(s, it.palette) to it.action } }.toMap()
/** Toutes les palettes de cette gâchette sont-elles relues ou confirmées sur son profil ? */
internal fun MainActivity.palettesPretes(g: Int): Boolean { val x = PalettesPretes; val m = cacheDe(g); val s = m.slot ?: return false; if (!m.pret || m.source != scufProfile || x.attente.isNotEmpty() || !palettesPretesPossibles()) return false
    val r = reglesEffectives(g); return r.isNotEmpty() && r.all { val p = ToucheL2.Place(s, it.palette); p in x.sures && x.note[p]?.action == it.action } && x.note.keys.filter { it.profil == s }.all { p -> r.any { it.palette == p.touche } } }

/** La manette vient de basculer sur le profil prêt : vrai, il n'y a aucune touche à écrire. */
internal fun MainActivity.resterSurProfilPret(g: Int): Boolean { val x = PalettesPretes; if (!cacheDe(g).actif || gachetteTenue[1 - g] || ToucheL2.enPlace || ppP().contains("toucheL2Sale") || !palettesPretes(g)) return false; x.sur = g; x.fois++; return true }
/** Le profil prêt est quitté : gâchette lâchée, ou autre raison pendant la tenue ; alors les palettes s'écrivent sur le profil joué, comme avant. */
internal fun MainActivity.profilPretQuitte(m: EtatMiroir) { val x = PalettesPretes; val g = x.sur; if (g < 0 || m !== cacheDe(g)) return; x.sur = -1
    if (gachetteTenue[g] && scuf.ready) { x.quittees++; main.post { if (gachetteTenue[g] && x.sur < 0) poserPalettes(g) } } }
/** L'autre gâchette arrive pendant la tenue : il n'y a pas de quatrième profil, tout repasse par le profil joué. Rend la première gâchette, ou -1. */
internal fun MainActivity.quitterPourLesDeux(g: Int): Int { val x = PalettesPretes; val a = x.sur; if (a < 0 || a == g) return -1; x.sur = -1; x.quittees++; retourMiroir("gâchette : L2 et R2 ensemble", cacheDe(a)); return a }

/** 18.2 : les palettes vont être écrites comme avant, y compris sur les profils prêts : plus rien n'y est sûr, tout sera reposé au repos. */
/** 18.4 : profils prêts où l'on ne joue pas : jamais réécrits pendant une tenue, on n'y va qu'avec leur propre gâchette (fonction pure, testée). */
internal fun profilsAEcrire(lesquels: List<Int>, prets: Set<Int>, joue: Int): List<Int> = lesquels.filter { it == joue || it !in prets }
internal fun palettesPretesPerdues() { val x = PalettesPretes; x.sures.clear(); x.attente.clear(); POSES.clear() }

/** Table reçue : gardée telle quelle ici, montrée au reste de l'appli sans les palettes d'avance. */
internal fun MainActivity.tableSansAvance(p: Int, t: ByteArray): ByteArray { val x = PalettesPretes; if (x.note.isEmpty() || p !in 0..2 || ToucheL2.enPlace || entreesBoutons(t) == null) return t.copyOf()
    x.brutes[p] = t.copyOf(); val e = entreesBoutons(t)!!.associateBy { it.entree }
    if (x.attente.isEmpty()) for ((pl, a) in x.note) if (pl.profil == p) { if (x.valeur(e[pl.touche]) == a.action) x.sures.add(pl) else x.sures.remove(pl) }
    return x.masquer(p, t, if (p == scufProfile) null else Miroir.remapLu[scufProfile], x.note) }
/** Réponse de la manette à une palette d'avance ; vrai : elle était pour nous. */
internal fun MainActivity.palettePreteReponse(demande: ByteArray?, ok: Boolean): Boolean { val x = PalettesPretes; if (demande == null) return false; val pl = x.attente.keys.firstOrNull { memeEcriture(demande, it.profil, it.touche) } ?: return false; val v = x.attente.remove(pl)!!
    if (!ok) x.refus++ else { if (x.refus < 3) x.refus = 0; if (x.note[pl]?.action == v && pl in x.aPoser) x.sures.add(pl) else { x.note.remove(pl); x.sures.remove(pl) }; garderNote() }
    x.aPoser.remove(pl); return true }
private val PalettesPretes.aPoser: HashSet<ToucheL2.Place> get() = POSES
private val POSES = HashSet<ToucheL2.Place>()

/** Toutes les 2 s, rien de tenu : pose ce qui manque, enlève ce qui ne sert plus. */
private fun MainActivity.tourPalettesPretes() { val x = PalettesPretes; if (!scuf.ready) { x.boucle = false; x.attente.clear(); POSES.clear(); return }
    main.postDelayed({ tourPalettesPretes() }, 2000L)
    if ((!x.actif && x.note.isEmpty()) || x.refus >= 8) return
    if (x.attente.isNotEmpty()) { if (System.currentTimeMillis() - x.attenteA < 3000L) return; x.attente.clear(); POSES.clear(); x.refus++ }
    if (!auReposMiroir() || miroirActif() || miroirEnConstruction() || touchesOccupees() || PalettesJeu.enCours || bancActif || prechauffeEnCours || jeuTousEnCours || ReparerTouches.enCours || !scuf.inactif() || x.sur >= 0) return
    val src = Miroir.remapLu[scufProfile]?.let { entreesBoutons(it) }?.associateBy { it.entree } ?: return
    val possible = palettesPretesPossibles(); val v = if (possible) voulues() else emptyMap(); val plan = x.plan(possible, v, x.note, x.sures, scufProfile)
    if (plan.remettre.isEmpty() && plan.poser.isEmpty()) { val d = if (v.isEmpty()) "" else (0..1).filter { palettesPretes(it) }.joinToString(", ") { "${if (it == 0) "L2" else "R2"} sur le profil ${(cacheDe(it).slot ?: 0) + 1}" }; if (d != x.dit) { x.dit = d; if (d.isNotEmpty()) noterJournal("Boutons", "palettes prêtes d'avance", d, true) }; return }
    fun envoyer(pl: ToucheL2.Place, a: Int) { x.attente[pl] = a; x.sures.remove(pl); scuf.send(if (a == ToucheL2.ETEINTE) ScufProtocol.writeRemapOff(pl.profil, pl.touche) else ScufProtocol.writeRemap(pl.profil, pl.touche, a)) }
    x.attenteA = System.currentTimeMillis()
    for (pl in plan.remettre) { val o = x.note.getValue(pl).origine; envoyer(pl, if (pl.profil == scufProfile) o else x.valeur(src[pl.touche]) ?: o) }
    // La note est écrite avant la manette : si tout s'arrête ici, on sait quoi remettre
    val poser = plan.poser.filter { (pl, _) -> x.valeur(src[pl.touche]) != null }; for ((pl, a) in poser) x.note[pl] = PalettesPretes.Avance(a, x.valeur(src[pl.touche])!!)
    if (poser.isNotEmpty()) garderNote(); for ((pl, a) in poser) { POSES.add(pl); envoyer(pl, a) } }

internal fun MainActivity.lirePalettesPretes() { val x = PalettesPretes; x.actif = ppP().getBoolean(x.CLE, false); x.refus = 0; x.sur = -1; x.attente.clear(); POSES.clear(); x.sures.clear(); x.note.clear(); x.note.putAll(x.lire(ppP().getString(x.NOTE, null)))
    if (!x.boucle) { x.boucle = true; main.postDelayed({ tourPalettesPretes() }, 5000L) } }
internal fun MainActivity.detailPalettesPretes(): String { val x = PalettesPretes; if (!x.actif) return "Éteint : tes palettes sont réécrites à chaque appui"
    if (x.refus >= 3) return "Arrêté : la manette a refusé, tout marche comme avant"
    if (LacherTranquille.agit(jeuAnticipation())) return "En pause dans ce jeu : les palettes attendent que ton doigt se lève, pour ne plus rester bloquées"
    val l = concernees().filter { reglesEffectives(it).isNotEmpty() }; if (l.isEmpty()) return "Allumé, mais aucune palette ne change avec ${if (concernees().size == 1) "R2" else "L2 ou R2"} dans ce jeu"
    return "Allumé : " + l.joinToString(", ") { "${if (it == 0) "L2" else "R2"} ${if (palettesPretes(it)) "prête" else "en préparation"}" } + (if (x.fois > 0) " · servi ${x.fois} fois" else "") }
internal fun MainActivity.basculerPalettesPretes() { val x = PalettesPretes; if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }; val on = !x.actif
    ppP().edit().putBoolean(x.CLE, on).apply(); x.actif = on; x.refus = 0; if (on && scuf.ready) planifierMiroir(1000L)
    noterJournal("L2 et R2", "un seul changement", if (on) "allumé" else "éteint", false); toast(if (on) "Allumé : lâche tout une dizaine de secondes, je prépare tes palettes" else "Éteint : je remets tes palettes comme avant"); rebuildKeepScroll() }
