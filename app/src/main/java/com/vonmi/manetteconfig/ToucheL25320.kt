package com.vonmi.manetteconfig

import android.content.Context
import android.os.SystemClock
import android.view.View

/*
 * 5.32 : L2 tenue change une palette (essai, coupé par défaut, un réglage par jeu). À l'appui de L2, l'action de la palette est réécrite sur les 3 profils (le profil joué d'abord) ; au lâcher, l'action d'origine revient.
 * Les essais 3.590 à 3.594 passaient par un profil libre : ce profil sert maintenant aux tirs et aux gâchettes. Ici les 3 profils gardent les mêmes touches, les caches ne voient rien.
 * Une note dit quoi remettre : si la liaison coupe avec L2 tenue, la palette est réparée à la connexion suivante. L'appli ne voit pas les touches et n'en presse aucune.
 * 5.39 : toutes les touches au choix sauf L2 et R2 (boutons normaux et palettes désactivées compris). Une touche désactivée est notée [ToucheL2.ETEINTE] et redevient désactivée au lâcher.
 * 5.40 : jusqu'à [ToucheL2.MAX] touches à la fois (« touche:action;touche:action »). Toutes les touches du profil joué partent d'abord, puis les autres profils. L2 rappuyée pendant la remise repose tout de suite après, dans l'ordre.
 */
internal class RegleL2(val palette: Int, val action: Int)
/** Palette à remettre : son action sur chaque profil, null si inconnue (alors ce profil n'est pas touché). */
internal class RemiseL2(val palette: Int, val origines: List<Int?>)

internal object ToucheL2 {
    const val ETEINTE = 0
    /** L2 et R2 sont des gâchettes progressives : jamais changées. */
    fun permise(code: Int) = code in 0x01..0x1D && code != 0x0a && code != 0x0d
    fun lire(s: String?): RegleL2? { val p = s?.split(":")?.map { it.toIntOrNull() ?: return null } ?: return null; return if (p.size == 2 && permise(p[0]!!) && p[1]!! > 0) RegleL2(p[0]!!, p[1]!!) else null }
    fun lireRemise(s: String?): RemiseL2? { val a = s?.split(":") ?: return null; val p = a.getOrNull(0)?.toIntOrNull() ?: return null; val o = a.getOrNull(1)?.split(",")?.map { it.toIntOrNull()?.takeIf { x -> x >= 0 } } ?: return null; return if (o.size == 3 && o.any { it != null }) RemiseL2(p, o) else null }
    fun ecrire(r: RemiseL2) = "${r.palette}:" + r.origines.joinToString(",") { "${it ?: -1}" }
    const val MAX = 4
    fun lireTout(s: String?): List<RegleL2> = s.orEmpty().split(";").mapNotNull { lire(it) }.distinctBy { it.palette }.take(MAX)
    fun ecrireTout(l: List<RegleL2>) = l.joinToString(";") { "${it.palette}:${it.action}" }
    fun lireRemises(s: String?): List<RemiseL2> = s.orEmpty().split(";").mapNotNull { lireRemise(it) }
    fun ecrireRemises(l: List<RemiseL2>) = l.joinToString(";") { ecrire(it) }
    /** Ajoute une règle, ou remplace celle de la même touche ; au-delà de [MAX], rien ne change (fonction pure, testée). */
    fun ajouter(l: List<RegleL2>, r: RegleL2): List<RegleL2> = if (l.any { it.palette == r.palette }) l.map { if (it.palette == r.palette) r else it } else if (l.size >= MAX) l else l + r
    /** Toutes les écritures : (profil, touche, valeur), toutes les touches du profil joué d'abord (fonction pure, testée). */
    fun ecritures(actif: Int, l: List<RemiseL2>): List<Triple<Int, Int, Int>> = (listOf(actif) + (0..2).filter { it != actif }).flatMap { p -> l.mapNotNull { r -> r.origines.getOrNull(p)?.let { Triple(p, r.palette, it) } } }
    /** Actions d'origine lues dans les 3 tables ; une table lue pendant que L2 était tenue montre déjà la nouvelle action : [connues] sert alors (fonction pure, testée). */
    fun origines(tables: List<ByteArray?>, r: RegleL2, connues: List<Int?>): List<Int?> = tables.mapIndexed { i, t -> val s = entreesBoutons(t)?.firstOrNull { it.entree == r.palette }?.let { if (it.etat == 0) ETEINTE else if (it.etat == 1) it.sortie else null }; if (s == null || s == r.action) connues.getOrNull(i)?.takeIf { it != r.action } else s }

    @Volatile var enPlace = false; @Volatile var luPendant = false
    val connues = HashMap<Int, List<Int?>>()
    /** Réponses attendues, dans l'ordre : vrai = pose, faux = remise. */
    val attendues = ArrayDeque<Boolean>(); var essais = 0; var jeton = 0
    var poses = 0; var refus = 0; var t0 = 0L; var aPoser = 0; val temps = ArrayDeque<Long>()
}
private fun MainActivity.t2P() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private const val SALE = "toucheL2Sale"
private fun MainActivity.jeuT2(): JeuReglage? = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) }
private fun MainActivity.reglesT2(): List<RegleL2> = jeuT2()?.let { ToucheL2.lireTout(t2P().getString("toucheL2_${it.id}", null)) } ?: emptyList()

/** L2 vient d'être appuyée. */
internal fun MainActivity.toucheL2Appui() { val x = ToucheL2; if (x.enPlace) return; val regles = reglesT2(); if (regles.isEmpty() || t2P().contains("identTouches")) return
    if (!scuf.ready || modePrudent() || bancActif || jeuTousEnCours || prechauffeEnCours) return
    val tables = (0..2).map { Miroir.remapLu[it] }; val actif = scufActive ?: scufProfile
    val l = regles.map { r -> r to RemiseL2(r.palette, x.origines(tables, r, x.connues[r.palette] ?: emptyList())) }.filter { it.second.origines.getOrNull(actif) != null }; if (l.isEmpty()) return
    val note = x.ecrireRemises(l.map { it.second })
    // La remise d'avant n'est pas confirmée : elle passe d'abord. Si elle est déjà en route et identique, la pose suit dans la file.
    if (t2P().contains(SALE) && (x.attendues.isEmpty() || t2P().getString(SALE, null) != note)) { toucheL2Remettre(); return }
    for ((r, o) in l) x.connues[r.palette] = o.origines
    t2P().edit().putString(SALE, note).apply(); x.enPlace = true; x.jeton++; x.poses++; x.t0 = SystemClock.uptimeMillis(); x.aPoser = l.size; x.essais = 0
    val action = l.associate { it.first.palette to it.first.action }
    for ((p, t, _) in x.ecritures(actif, l.map { it.second })) { x.attendues.addLast(true); scuf.send(ScufProtocol.writeRemap(p, t, action.getValue(t)), enTete = true) } }

/** L2 lâchée, réglage coupé, ou connexion après une coupure : les actions d'origine reviennent ; la note n'est effacée que si la manette a tout confirmé. */
internal fun MainActivity.toucheL2Remettre() { val x = ToucheL2; x.enPlace = false; val l = x.lireRemises(t2P().getString(SALE, null)); if (l.isEmpty()) { t2P().edit().remove(SALE).apply(); return }; if (!scuf.ready) return
    val moi = ++x.jeton; for ((p, t, a) in x.ecritures(scufActive ?: scufProfile, l)) { x.attendues.addLast(false); scuf.send(if (a == ToucheL2.ETEINTE) ScufProtocol.writeRemapOff(p, t) else ScufProtocol.writeRemap(p, t, a), enTete = true) }
    main.postDelayed({ if (moi == x.jeton && !x.enPlace && t2P().contains(SALE)) { x.attendues.clear(); if (x.essais++ < 3) toucheL2Remettre() else noterJournal("Boutons", "L2 et touches", "touches pas remises : nouvel essai à la connexion", false) } }, 1500L + 400L * (l.size - 1)) }
internal fun MainActivity.toucheL2Lachee() { if (ToucheL2.enPlace) toucheL2Remettre() }
internal fun MainActivity.toucheL2Connexion() { val x = ToucheL2; x.attendues.clear(); x.enPlace = false; x.essais = 0; if (t2P().contains(SALE)) toucheL2Remettre() }

/** Réponse de la manette à une assignation ; vrai : elle était pour nous (pas de message à l'écran). */
internal fun MainActivity.toucheL2Reponse(ok: Boolean): Boolean { val x = ToucheL2; val pose = x.attendues.removeFirstOrNull() ?: return false; if (!ok) x.refus++
    if (pose && x.t0 > 0L && --x.aPoser <= 0) { x.temps.addLast(SystemClock.uptimeMillis() - x.t0); while (x.temps.size > 50) x.temps.removeFirst(); x.t0 = 0L }
    if (!pose && !ok) x.essais = minOf(x.essais, 2)
    if (!pose && ok && x.attendues.isEmpty() && !x.enPlace) { x.jeton++; x.essais = 0; t2P().edit().remove(SALE).apply(); if (x.luPendant) { x.luPendant = false; main.postDelayed({ if (!x.enPlace) lireBoutonsDesProfils() }, 500L) } }
    return true }

private fun MainActivity.nomTouche(code: Int): String { val id = physMap().entries.firstOrNull { it.value == code }?.key ?: return inName(code); return ScufLayout.SLOTS.values.flatten().firstOrNull { it.id == id }?.label ?: "Palette $id" }
private fun MainActivity.garderReglesL2(jeu: String, l: List<RegleL2>) { val x = ToucheL2; if (t2P().contains(SALE)) toucheL2Remettre(); val e = t2P().edit(); if (l.isEmpty()) e.remove("toucheL2_$jeu") else e.putString("toucheL2_$jeu", x.ecrireTout(l)); e.apply(); x.poses = 0; x.refus = 0; x.temps.clear(); rebuildKeepScroll() }
private fun MainActivity.choisirToucheL2(jeu: String) { val pr = scufProfile; val deja = reglesT2(); val plein = deja.size >= ToucheL2.MAX; val l = entreesBoutons(Miroir.remapLu[pr])?.filter { ToucheL2.permise(it.entree) && it.etat in 0..1 && deja.none { r -> r.palette == it.entree } && !plein && (it.entree < 0x11 || it.entree in physMap().values || it.etat == 1) }?.sortedBy { if (it.entree >= 0x11) 0 else 1 }
    if (l == null) { toast("Je lis les touches : réessaie dans 3 secondes"); lireBoutonsDesProfils(); return }; if (l.isEmpty()) { toast("Aucune touche lue dans la manette"); return }
    dialogue().setTitle("Quelle touche change ?").setItems(l.map { nomTouche(it.entree) + (if (it.etat == 0) " — désactivée" else if (it.sortie == it.entree) "" else " — fait ${outName(it.sortie!!)}") }.toTypedArray()) { _, i -> val e = l[i]; val a = allOutputs().filter { it in outNames && it != 0x0a && it != e.sortie && outNames[it] != "Désactivé" }.map { outName(it) to it }
        dialogue().setTitle("Avec L2 tenue, elle fait…").setItems(a.map { it.first }.toTypedArray()) { _, j -> garderReglesL2(jeu, ToucheL2.ajouter(reglesT2(), RegleL2(e.entree, a[j].second))); noterJournal("Boutons", "L2 et palette", "$jeu : ${nomTouche(e.entree)} = ${a[j].first} avec L2", false) }.setNegativeButton("Annuler", null).show() }.setNegativeButton("Annuler", null).show() }

internal fun MainActivity.carteToucheL2(): View { val g = jeuT2(); val v = arrayListOf<View>(title("🔀 L2 change des touches (essai)").apply { tag = "fixe" }); if (g == null) { v.add(body("Choisis d'abord ton jeu sur l'écran Jouer.")); return card(*v.toTypedArray()) }
    val l = reglesT2(); val x = ToucheL2; fun choisir() { if (!scuf.ready) toast("Connecte d'abord la manette") else choisirToucheL2(g.id) }
    if (l.isEmpty()) { v.add(body("Tant que tu tiens L2, jusqu'à ${ToucheL2.MAX} touches ou palettes font autre chose. L2 lâchée, elles redeviennent normales. Pour ${g.nom}.").apply { maxLines = 4 }); v.add(button("Choisir la touche") { choisir() }) }
    else { v.add(texte("${g.emoji} L2 tenue :", 15f, ACCENT, true)); for (r in l) v.add(button("${nomTouche(r.palette)} fait ${outName(r.action)}   ✕") { dialogue().setTitle("Retirer ${nomTouche(r.palette)} ?").setPositiveButton("Retirer") { _, _ -> garderReglesL2(g.id, reglesT2().filter { it.palette != r.palette }) }.setNegativeButton("Annuler", null).show() })
        if (l.size < ToucheL2.MAX) v.add(button("+ Ajouter une touche") { choisir() })
        v.add(body("Appuie d'abord sur L2, puis sur la touche. Lâche la touche avant L2. Le téléphone doit rester connecté.").apply { maxLines = 4 })
        if (x.poses > 0) v.add(body("Posé ${x.poses} fois" + (mediane(x.temps.toList())?.let { ", ${if (l.size > 1) "toutes prêtes" else "prêt"} en $it ms après L2" } ?: "") + (if (x.refus > 0) ", ${x.refus} refus" else "") + "."))
        v.add(button("Tout arrêter") { garderReglesL2(g.id, emptyList()) }) }
    return card(*v.toTypedArray()) }
