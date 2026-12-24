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
 * 5.41 : une remise pas confirmée ne bloque plus rien (elle est gardée dans la note, [ToucheL2.fusion]) ; touches pas encore lues : elles sont relues ; extinction refusée : dite à l'écran. La carte montre en direct ce qui se passe.
 * 5.42 : la même chose avec R2 (0 = L2, 1 = R2). Les deux tenues : si elles changent la même touche, la dernière appuyée décide ; quand l'une est lâchée, la touche prend l'action de l'autre, ou la sienne. Seules les différences sont écrites.
 * 5.46 : avec le cache des gâchettes, le profil joué change à l'instant où L2 est appuyée : les touches s'écrivent d'abord sur celui-là ([profilJoueL2]), avant c'était sur l'ancien et les palettes arrivaient en dernier.
 * Les 3 premiers appuis après un réglage sont vérifiés : la table est relue gâchette tenue, et la carte dit quelle touche la manette n'a pas prise.
 * 5.47 : troisième jeu de touches quand L2 et R2 sont tenues ensemble (2). Il passe au-dessus des deux autres.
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
    /** Ce qu'il faudra remettre : une touche déjà dans la note garde son origine notée, celles qui ne servent plus y restent (fonction pure, testée). */
    fun fusion(nouvelles: List<RemiseL2>, note: List<RemiseL2>): List<RemiseL2> = nouvelles.map { n -> note.firstOrNull { it.palette == n.palette } ?: n } + note.filter { v -> nouvelles.none { it.palette == v.palette } }
    /** Toutes les écritures : (profil, touche, valeur), toutes les touches du profil joué d'abord (fonction pure, testée). */
    fun ecritures(actif: Int, l: List<RemiseL2>): List<Triple<Int, Int, Int>> = (listOf(actif) + (0..2).filter { it != actif }).flatMap { p -> l.mapNotNull { r -> r.origines.getOrNull(p)?.let { Triple(p, r.palette, it) } } }
    /** Actions d'origine lues dans les 3 tables ; une table lue pendant que L2 était tenue montre déjà la nouvelle action : [connues] sert alors (fonction pure, testée). */
    fun origines(tables: List<ByteArray?>, r: RegleL2, connues: List<Int?>): List<Int?> = tables.mapIndexed { i, t -> val s = entreesBoutons(t)?.firstOrNull { it.entree == r.palette }?.let { if (it.etat == 0) ETEINTE else if (it.etat == 1) it.sortie else null }; if (s == null || s == r.action) connues.getOrNull(i)?.takeIf { it != r.action } else s }

    /** Ce que chaque touche doit faire avec ces gâchettes tenues, dans l'ordre d'appui : la dernière décide (fonction pure, testée). */
    fun voulu(tenues: List<Int>, valides: Map<Int, List<RegleL2>>): Map<Int, Int> { val m = LinkedHashMap<Int, Int>(); for (g in tenues) for (r in valides[g].orEmpty()) m[r.palette] = r.action; return m }
    /** De « posées » à « voulu » : touches à changer, touches à rendre (fonction pure, testée). */
    fun changements(posees: Map<Int, Int>, voulu: Map<Int, Int>): Pair<Map<Int, Int>, List<Int>> = voulu.filter { (t, a) -> posees[t] != a } to posees.keys.filter { it !in voulu }

    /** Touches qui ne font pas ce qu'on a demandé, d'après la table relue (fonction pure, testée). */
    fun pasPrises(table: ByteArray?, voulu: Map<Int, Int>): List<Int> { val m = entreesBoutons(table)?.associateBy { it.entree } ?: return emptyList(); return voulu.filter { (t, a) -> m[t].let { it == null || it.etat != 1 || it.sortie != a } }.keys.toList() }
    /** Ce que la carte d'une gâchette raconte. */
    class Suivi { var verifs = 0; var constat = ""; var vues = 0; var poses = 0; var raison = ""; val temps = ArrayDeque<Long>(); var ligne: java.lang.ref.WeakReference<android.widget.TextView>? = null; fun vider() { verifs = 0; constat = ""; vues = 0; poses = 0; raison = ""; temps.clear() } }
    val suivis = listOf(Suivi(), Suivi(), Suivi())
    @Volatile var enPlace = false; @Volatile var luPendant = false
    val tenues = ArrayList<Int>(); val valides = HashMap<Int, List<RegleL2>>(); val posees = LinkedHashMap<Int, Int>()
    val connues = HashMap<Int, List<Int?>>()
    /** Réponses attendues, dans l'ordre. */
    class Attente(val pose: Boolean, val touche: Int, val valeur: Int)
    val attendues = ArrayDeque<Attente>(); var rates = 0; val offRefusees = HashSet<Int>(); var essais = 0; var jeton = 0
    var refus = 0; var t0 = 0L; var aPoser = 0; var gT = 0
    fun toutLacher() { tenues.clear(); valides.clear(); posees.clear(); enPlace = false; t0 = 0L }
}
private fun MainActivity.t2P() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private const val SALE = "toucheL2Sale"
private fun nomG(g: Int) = when (g) { 0 -> "L2"; 1 -> "R2"; else -> "L2 + R2" }
internal fun cleRegles(g: Int, jeu: String) = when (g) { 0 -> "toucheL2_$jeu"; 1 -> "toucheR2_$jeu"; else -> "toucheL2R2_$jeu" }
internal fun MainActivity.jeuT2(): JeuReglage? = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) }
internal fun MainActivity.reglesDuJeu(g: Int, jeu: String): List<RegleL2> = ToucheL2.lireTout(t2P().getString(cleRegles(g, jeu), null))
internal fun MainActivity.reglesT2(g: Int): List<RegleL2> = jeuT2()?.let { reglesDuJeu(g, it.id) } ?: emptyList()

private fun MainActivity.texteL2(g: Int): String { val x = ToucheL2; val s = x.suivis[g]; if (s.vues == 0) return "Essai : appuie sur ${nomG(g)}, cette ligne doit changer."
    val miennes = reglesT2(g).map { it.palette }
    return "${nomG(g)} vue ${s.vues} fois, changé ${s.poses} fois" + (mediane(s.temps.toList())?.let { ", prêt en $it ms" } ?: "") + (if (x.refus > 0) ", ${x.refus} refus" else "") + "." + (if (s.constat.isEmpty()) "" else "\n${s.constat}") + (if (s.raison.isEmpty()) "" else "\n⚠ ${s.raison}") + x.offRefusees.filter { it in miennes }.joinToString("") { "\n⚠ La manette refuse d'éteindre ${nomTouche(it)} : choisis-lui une action normale sur le dessin." } }
private fun MainActivity.majLignesL2() { for (g in 0..2) ToucheL2.suivis[g].ligne?.get()?.text = texteL2(g) }
/** Le dessin montre les actions du moment. */
private fun MainActivity.dessinL2() { if (currentTab == 1 && controllerView != null) try { updateLayout() } catch (_: Throwable) { } }

/** Le profil sur lequel on joue vraiment : celui du cache dès que la bascule est demandée. */
private fun MainActivity.profilJoueL2(): Int = miroirs.firstOrNull { it.actif }?.slot ?: scufActive ?: scufProfile
/** Gâchette encore tenue : la table du profil joué est relue et comparée. */
private fun MainActivity.verifierL2(g: Int) { val x = ToucheL2; val s = x.suivis[g]; if (s.verifs >= 3) return; val j = x.jeton
    main.postDelayed({ if (j == x.jeton && g in x.tenues && x.attendues.isEmpty() && scuf.ready) { val p = profilJoueL2(); val avant = Miroir.remapLu[p]; val voulu = LinkedHashMap(x.posees); x.luPendant = true; lectureBoutonsJusqua = System.currentTimeMillis() + 2000L; scuf.send(ScufProtocol.readRemap(p))
        main.postDelayed({ val t = Miroir.remapLu[p]; if (j == x.jeton && g in x.tenues && t !== avant) { s.verifs++; val non = x.pasPrises(t, voulu)
            s.constat = if (non.isEmpty()) "✅ Relu dans la manette : ${voulu.size} touche${if (voulu.size > 1) "s sont bien changées" else " est bien changée"}." else "❌ La manette n'a pas pris : ${non.joinToString(", ") { nomTouche(it) }}."
            if (non.isNotEmpty()) noterJournal("Boutons", "${nomG(g)} et touches", "pas pris sur le profil ${p + 1} : ${non.joinToString { "%02x".format(it) }}\n${texteBoutonsBruts()}", false); majLignesL2() } }, 500L) } }, 700L) }

/** L2 (0) ou R2 (1) vient d'être appuyée. */
internal fun MainActivity.toucheL2Appui(g: Int) { appuiL2(g); if (gachetteTenue[1 - g]) appuiL2(2); dessinL2() }
private fun MainActivity.appuiL2(g: Int) { val regles = reglesT2(g); if (regles.isEmpty()) return; val s = ToucheL2.suivis[g]; s.vues++; s.raison = ""; toucheL2Poser(g, regles); majLignesL2() }
private fun MainActivity.toucheL2Poser(g: Int, regles: List<RegleL2>) { val x = ToucheL2; val s = x.suivis[g]
    fun non(r: String) { s.raison = r }
    if (PalettesJeu.enCours) return non("J'écris les palettes du jeu : réessaie dans un instant."); if (t2P().contains("identTouches")) return non("Des touches de l'ancien essai PS5 restent à remettre : reconnecte la manette.")
    if (!scuf.ready) return non("Manette pas connectée."); if (modePrudent()) return non("Le mode prudent est actif : il empêche les changements."); if (bancActif || jeuTousEnCours || prechauffeEnCours) return non("L'appli prépare la manette : réessaie dans un instant.")
    val tables = (0..2).map { Miroir.remapLu[it] }; val actif = profilJoueL2(); val ancienne = x.lireRemises(t2P().getString(SALE, null))
    if (tables[actif] == null) { lireBoutonsDesProfils(); non("Je lis les touches de la manette : réessaie dans 3 secondes."); if (ancienne.isEmpty()) return }
    for (a in ancienne) x.connues[a.palette] = a.origines
    // Une table lue pendant qu'une gâchette était tenue n'est pas fiable : ce qui est connu passe d'abord
    val l = regles.map { r -> val c = x.connues[r.palette]; r to RemiseL2(r.palette, if (c != null && (x.luPendant || ancienne.any { it.palette == r.palette })) c else x.origines(tables, r, c ?: emptyList())) }.filter { it.second.origines.getOrNull(actif) != null }
    val absentes = regles.filter { r -> l.none { it.first === r } }; if (absentes.isNotEmpty() && tables[actif] != null) non(absentes.joinToString("\n") { "${nomTouche(it.palette)} fait déjà ${outName(it.action)} tout le temps : remets son action normale sur le dessin." })
    if (l.isEmpty()) return
    val note = x.fusion(l.map { it.second }, ancienne); for (r in note) x.connues[r.palette] = r.origines
    t2P().edit().putString(SALE, x.ecrireRemises(note)).apply(); x.tenues.removeAll { it == g }; x.tenues.add(g); x.valides[g] = l.map { it.first }; x.enPlace = true; x.jeton++; s.poses++; x.essais = 0
    x.gT = g; x.t0 = SystemClock.uptimeMillis(); x.aPoser = appliquerL2(note, actif); if (x.aPoser == 0) x.t0 = 0L; verifierL2(g) }
/** Écrit les différences avec ce qui est posé ; rend le nombre de touches changées. */
private fun MainActivity.appliquerL2(note: List<RemiseL2>, actif: Int): Int { val x = ToucheL2; val v = x.voulu(x.tenues, x.valides); val (poser, rendre) = x.changements(x.posees, v)
    for ((p, t, _) in x.ecritures(actif, note.filter { it.palette in poser })) { val a = poser.getValue(t); x.attendues.addLast(ToucheL2.Attente(true, t, a)); scuf.send(ScufProtocol.writeRemap(p, t, a), enTete = true) }
    rendreL2(note.filter { it.palette in rendre }, actif); x.posees.clear(); x.posees.putAll(v); return poser.size }
private fun MainActivity.rendreL2(l: List<RemiseL2>, actif: Int) { for ((p, t, a) in ToucheL2.ecritures(actif, l)) { ToucheL2.attendues.addLast(ToucheL2.Attente(false, t, a)); scuf.send(if (a == ToucheL2.ETEINTE) ScufProtocol.writeRemapOff(p, t) else ScufProtocol.writeRemap(p, t, a), enTete = true) } }

/** Plus rien de tenu, réglage coupé, ou connexion après une coupure : les actions d'origine reviennent ; la note n'est effacée que si la manette a tout confirmé. */
internal fun MainActivity.toucheL2Remettre() { val x = ToucheL2; x.toutLacher(); val l = x.lireRemises(t2P().getString(SALE, null)); if (l.isEmpty()) { t2P().edit().remove(SALE).apply(); return }; if (!scuf.ready) return
    val moi = ++x.jeton; x.rates = 0; rendreL2(l, profilJoueL2())
    main.postDelayed({ if (moi == x.jeton && !x.enPlace && t2P().contains(SALE)) { x.attendues.clear(); if (x.essais++ < 3) toucheL2Remettre() else noterJournal("Boutons", "L2, R2 et touches", "touches pas remises : nouvel essai à la connexion", false) } }, 1500L + 400L * (l.size - 1)) }
internal fun MainActivity.toucheL2Lachee(g: Int) { val x = ToucheL2; if (g !in x.tenues && 2 !in x.tenues) return; for (k in listOf(g, 2)) { x.tenues.removeAll { it == k }; x.valides.remove(k) }
    if (x.tenues.isEmpty() || !scuf.ready) toucheL2Remettre() else appliquerL2(x.lireRemises(t2P().getString(SALE, null)), profilJoueL2()); dessinL2() }
internal fun MainActivity.toucheL2Connexion() { val x = ToucheL2; x.attendues.clear(); x.toutLacher(); x.essais = 0; if (t2P().contains(SALE)) toucheL2Remettre() }

/** Réponse de la manette à une assignation ; vrai : elle était pour nous (pas de message à l'écran). */
internal fun MainActivity.toucheL2Reponse(ok: Boolean): Boolean { val x = ToucheL2; val a = x.attendues.removeFirstOrNull() ?: return false; if (!ok) x.refus++
    if (a.pose) { if (x.t0 > 0L && --x.aPoser <= 0) { val q = x.suivis[x.gT].temps; q.addLast(SystemClock.uptimeMillis() - x.t0); while (q.size > 50) q.removeFirst(); x.t0 = 0L } }
    // Une extinction refusée ne sera jamais acceptée : dite à l'écran, elle ne retient pas les autres touches
    else if (a.valeur == ToucheL2.ETEINTE) { if (ok) x.offRefusees.remove(a.touche) else x.offRefusees.add(a.touche) }
    else if (!ok) { x.rates++; x.essais = minOf(x.essais, 2) }
    if (!a.pose && x.rates == 0 && x.attendues.isEmpty() && !x.enPlace) { x.jeton++; x.essais = 0; t2P().edit().remove(SALE).apply(); if (x.luPendant) main.postDelayed({ if (!x.enPlace) { x.luPendant = false; lireBoutonsDesProfils() } }, 500L) }
    main.post { majLignesL2() }; return true }

private fun MainActivity.nomTouche(code: Int): String { val id = physMap().entries.firstOrNull { it.value == code }?.key ?: return inName(code); return ScufLayout.SLOTS.values.flatten().firstOrNull { it.id == id }?.label ?: "Palette $id" }
internal fun MainActivity.garderReglesL2(g: Int, jeu: String, l: List<RegleL2>) { val x = ToucheL2; if (t2P().contains(SALE)) toucheL2Remettre(); val e = t2P().edit(); if (l.isEmpty()) e.remove(cleRegles(g, jeu)) else e.putString(cleRegles(g, jeu), x.ecrireTout(l)); e.apply(); x.refus = 0; x.offRefusees.clear(); x.suivis[g].vider(); rebuildKeepScroll() }
private fun MainActivity.choisirToucheL2(g: Int, jeu: String) { val deja = reglesT2(g); if (deja.size >= ToucheL2.MAX) return; val moi = when (g) { 0 -> listOf(0x0a); 1 -> listOf(0x0d); else -> listOf(0x0a, 0x0d) }
    val l = entreesBoutons(Miroir.remapLu[scufProfile])?.filter { ToucheL2.permise(it.entree) && it.etat in 0..1 && deja.none { r -> r.palette == it.entree } && (it.entree < 0x11 || it.entree in physMap().values || it.etat == 1) }?.sortedBy { if (it.entree >= 0x11) 0 else 1 }
    if (l == null) { toast("Je lis les touches : réessaie dans 3 secondes"); lireBoutonsDesProfils(); return }; if (l.isEmpty()) { toast("Aucune touche lue dans la manette"); return }
    dialogue().setTitle("Quelle touche change ?").setItems(l.map { nomTouche(it.entree) + (if (it.etat == 0) " — désactivée" else if (it.sortie == it.entree) "" else " — fait ${outName(it.sortie!!)}") }.toTypedArray()) { _, i -> val e = l[i]; val a = allOutputs().filter { it in outNames && it !in moi && it != e.sortie && outNames[it] != "Désactivé" }.map { outName(it) to it }
        dialogue().setTitle("Avec ${nomG(g)} tenue, elle fait…").setItems(a.map { it.first }.toTypedArray()) { _, j -> garderReglesL2(g, jeu, ToucheL2.ajouter(reglesT2(g), RegleL2(e.entree, a[j].second))); noterJournal("Boutons", "${nomG(g)} et touches", "$jeu : ${nomTouche(e.entree)} = ${a[j].first} avec ${nomG(g)}", false) }.setNegativeButton("Annuler", null).show() }.setNegativeButton("Annuler", null).show() }

/** Carte de L2 (0) ou de R2 (1). */
internal fun MainActivity.carteToucheL2(n: Int): View { val g = jeuT2(); val nom = nomG(n); val v = arrayListOf<View>(title("🔀 $nom change des touches" + if (n == 2) " (essai)" else "").apply { tag = "fixe" }); if (g == null) { v.add(body("Choisis d'abord ton jeu sur l'écran Jouer.")); return card(*v.toTypedArray()) }
    val l = reglesT2(n); fun choisir() { if (!scuf.ready) toast("Connecte d'abord la manette") else choisirToucheL2(n, g.id) }
    if (l.isEmpty()) { v.add(body("Tant que tu tiens $nom${if (n == 2) " ensemble" else ""}, jusqu'à ${ToucheL2.MAX} touches ou palettes font autre chose. $nom lâchée, elles redeviennent normales. Pour ${g.nom}.").apply { maxLines = 4 }); v.addAll(boutonsTouchesPretes(n, g)); v.add(button("Choisir la touche") { choisir() }) }
    else { v.add(texte("${g.emoji} $nom tenue :", 15f, ACCENT, true)); for (r in l) v.add(button("${nomTouche(r.palette)} fait ${outName(r.action)}${TouchesPretes.sens(g.id, n, outName(r.action))?.let { " ($it)" } ?: ""}   ✕") { dialogue().setTitle("Retirer ${nomTouche(r.palette)} ?").setPositiveButton("Retirer") { _, _ -> garderReglesL2(n, g.id, reglesT2(n).filter { it.palette != r.palette }) }.setNegativeButton("Annuler", null).show() })
        if (l.size < ToucheL2.MAX) v.add(button("+ Ajouter une touche") { choisir() })
        v.add(body("Appuie d'abord sur $nom, puis sur la touche. Lâche la touche avant $nom. Le téléphone doit rester connecté.").apply { maxLines = 4 })
        v.add(body(texteL2(n)).apply { maxLines = 12; ToucheL2.suivis[n].ligne = java.lang.ref.WeakReference(this) })
        v.addAll(boutonsTouchesPretes(n, g))
        v.add(button("Tout arrêter") { garderReglesL2(n, g.id, emptyList()) }) }
    return card(*v.toTypedArray()) }
