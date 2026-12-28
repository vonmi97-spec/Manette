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
 * 5.49 : les écritures ne s'empilent plus. Avant, chaque appui et chaque lâcher ajoutaient jusqu'à 12 écritures à la file ; des appuis rapprochés la remplissaient, et une réponse perdue décalait la suite.
 * Maintenant l'appli compare ce qui est dans la manette à ce qu'il faut ([ToucheL2.prochaine]) : 4 écritures en route au plus, le profil joué d'abord, les autres seulement s'ils servent de cache et une fois les appuis calmés ;
 * un aller-retour devenu inutile n'est jamais écrit. Sans réponse après 1,2 s, l'écriture est refaite.
 * 5.50 : deux boutons d'un seul appui (essai). Une touche ne sort qu'un bouton ; mais avec L2 et R2 tenues, L2 elle-même devient le premier bouton (R1 par exemple) et la touche fait le second (Rond) :
 * le jeu reçoit les deux. C'est le doigt du joueur qui tient L2, l'appli n'appuie sur rien. Si la manette ne montre plus L2 une fois changée, l'essai s'arrête tout seul ([ToucheL2.clignote]).
 * 5.51 : la même astuce avec une seule gâchette, au choix (essai réussi sur sa manette avec L2). R2 tenue : c'est R2 qui devient le premier bouton.
 * 5.56 : quatrième jeu de touches (3), stick droit poussé. Le stick doit rester poussé [StickPousse.POUSSE_MS] : un coup de pouce plus bref ne change rien. L2 et R2 passent au-dessus. Un stick ne peut pas devenir un bouton : une seule action par touche.
 * 7.1 : cinquième jeu de touches (4), stick gauche poussé à fond (courir). Il bouge presque tout le temps : il faut aller au bout, et un relâchement de moins de 0,4 s ne compte pas. L2 et R2 passent au-dessus.
 * 7.2 : le stick droit ne change plus de touches (demande du joueur) ; ses anciens réglages restent enregistrés mais ne servent plus.
 * 7.6 : plus aucun stick ne change de touches (demande du joueur). Les anciens réglages des sticks (3 et 4) restent enregistrés mais ne servent plus.
 */
internal class RegleL2(val palette: Int, val action: Int)
/** Palette à remettre : son action sur chaque profil, null si inconnue (alors ce profil n'est pas touché). */
internal class RemiseL2(val palette: Int, val origines: List<Int?>)

/** 5.56 : stick droit poussé ou relâché, sans clignoter (classe pure, testée). */
internal class StickPousse(private val haut: Float = HAUT, private val bas: Float = BAS, private val lacheMs: Long = LACHE_MS) { var tenu = false; private var depuis = 0L
    /** 1 : poussé, 2 : relâché, 3 : à revoir après le délai, 0 : rien. */
    fun suivre(force: Float, t: Long): Int { if (if (tenu) force >= bas else force <= haut) { depuis = 0L; return 0 }; if (depuis == 0L) { depuis = t; return 3 }
        if (t - depuis < delai()) return 0; depuis = 0L; tenu = !tenu; return if (tenu) 1 else 2 }
    fun delai() = if (tenu) lacheMs else POUSSE_MS
    fun vider() { tenu = false; depuis = 0L }
    companion object { const val HAUT = 0.35f; const val BAS = 0.25f; const val POUSSE_MS = 150L; const val LACHE_MS = 150L } }

internal object ToucheL2 {
    const val STICK = 3; val stick = StickPousse()
    /** 7.1 : stick gauche à fond ; mesuré sur ses parties de Dragon Age : 17 changements par minute au lieu de 23, presque plus de faux relâchements. */
    const val GAUCHE = 4; val stickG = StickPousse(0.9f, 0.6f, 400L); val TOUS = listOf(0, 1, 2)
    fun estStick(g: Int) = g == STICK || g == GAUCHE
    const val ETEINTE = 0
    /** L2 et R2 sont des gâchettes progressives : jamais changées. */
    fun permise(code: Int) = code in 0x01..0x1D && code != 0x0a && code != 0x0d
    fun lire(s: String?): RegleL2? { val p = s?.split(":")?.map { it.toIntOrNull() ?: return null } ?: return null; return if (p.size == 2 && permise(p[0]!!) && p[1]!! > 0) RegleL2(p[0]!!, p[1]!!) else null }
    fun lireRemise(s: String?): RemiseL2? { val a = s?.split(":") ?: return null; val p = a.getOrNull(0)?.toIntOrNull() ?: return null; val o = a.getOrNull(1)?.split(",")?.map { it.toIntOrNull()?.takeIf { x -> x >= 0 } } ?: return null; return if (o.size == 3 && o.any { it != null }) RemiseL2(p, o) else null }
    fun ecrire(r: RemiseL2) = "${r.palette}:" + r.origines.joinToString(",") { "${it ?: -1}" }
    /** 6.4 : 8 au lieu de 4, pour les boutons des côtés et les touches G ; les palettes partent toujours en premier. */
    const val MAX = 8
    /** Les deux gâchettes tenues d'un coup : une seule série d'écritures, celle des deux. */
    var retenir = false
    fun lireTout(s: String?): List<RegleL2> = s.orEmpty().split(";").mapNotNull { lire(it) }.distinctBy { it.palette }.take(MAX)
    fun ecrireTout(l: List<RegleL2>) = l.joinToString(";") { "${it.palette}:${it.action}" }
    fun lireRemises(s: String?): List<RemiseL2> = s.orEmpty().split(";").mapNotNull { lireRemise(it) }
    fun ecrireRemises(l: List<RemiseL2>) = l.joinToString(";") { ecrire(it) }
    /** Ajoute une règle, ou remplace celle de la même touche ; au-delà de [MAX], rien ne change (fonction pure, testée). */
    fun ajouter(l: List<RegleL2>, r: RegleL2): List<RegleL2> = if (l.any { it.palette == r.palette }) l.map { if (it.palette == r.palette) r else it } else if (l.size >= MAX) l else l + r
    /** Ce qu'il faudra remettre : une touche déjà dans la note garde son origine notée, celles qui ne servent plus y restent (fonction pure, testée). */
    fun fusion(nouvelles: List<RemiseL2>, note: List<RemiseL2>): List<RemiseL2> = nouvelles.map { n -> note.firstOrNull { it.palette == n.palette } ?: n } + note.filter { v -> nouvelles.none { it.palette == v.palette } }
    /** 15.1 : le joueur vient de choisir l'action normale d'une touche : c'est elle qui revient au lâcher, plus l'ancienne (fonction pure, testée). */
    fun changerOrigine(l: List<RemiseL2>, touche: Int, profils: Collection<Int>, action: Int): List<RemiseL2> = l.map { r -> if (r.palette != touche) r else RemiseL2(touche, r.origines.mapIndexed { p, o -> if (p in profils) action else o }) }
    /** Toutes les écritures : (profil, touche, valeur), toutes les touches du profil joué d'abord (fonction pure, testée). */
    fun ecritures(actif: Int, l: List<RemiseL2>): List<Triple<Int, Int, Int>> = (listOf(actif) + (0..2).filter { it != actif }).flatMap { p -> l.mapNotNull { r -> r.origines.getOrNull(p)?.let { Triple(p, r.palette, it) } } }
    /** Actions d'origine lues dans les 3 tables ; une table lue pendant que L2 était tenue montre déjà la nouvelle action : [connues] sert alors (fonction pure, testée). */
    /** 7.5 : [sur] : table lue sans rien tenir. Une palette qui fait déjà l'action demandée garde alors sa règle : avant, elle était oubliée, et le réglage du stick (ou un profil différent) passait à la place. */
    fun origines(tables: List<ByteArray?>, r: RegleL2, connues: List<Int?>, sur: Boolean = false): List<Int?> = tables.mapIndexed { i, t -> val s = entreesBoutons(t)?.firstOrNull { it.entree == r.palette }?.let { if (it.etat == 0) ETEINTE else if (it.etat == 1) it.sortie else null }; if (s == null || s == r.action) (connues.getOrNull(i)?.takeIf { it != r.action } ?: s.takeIf { sur }) else s }

    /** Ce que chaque touche doit faire avec ces gâchettes tenues, dans l'ordre d'appui : la dernière décide (fonction pure, testée). */
    fun voulu(tenues: List<Int>, valides: Map<Int, List<RegleL2>>): Map<Int, Int> { val m = LinkedHashMap<Int, Int>(); for (g in tenues.sortedBy { if (it == GAUCHE) 0 else if (it == STICK) 1 else 2 }) for (r in valides[g].orEmpty()) m[r.palette] = r.action   // 5.56 : la gâchette passe au-dessus du stick
        // 5.55, 5.59 : les deux tenues : leur carte dit seule ce que L2 et R2 deviennent ; une gâchette dont elle ne parle pas redevient elle-même (R2 : le sprint)
        val deux = valides[2].orEmpty(); if (2 in tenues && deux.isNotEmpty()) for (t in listOf(0x0a, 0x0d)) if (deux.none { it.palette == t }) m.remove(t)
        return m }
    /** De « posées » à « voulu » : touches à changer, touches à rendre (fonction pure, testée). */
    fun changements(posees: Map<Int, Int>, voulu: Map<Int, Int>): Pair<Map<Int, Int>, List<Int>> = voulu.filter { (t, a) -> posees[t] != a } to posees.keys.filter { it !in voulu }

    /** Touches qui ne font pas ce qu'on a demandé, d'après la table relue (fonction pure, testée). */
    fun pasPrises(table: ByteArray?, voulu: Map<Int, Int>): List<Int> { val m = entreesBoutons(table)?.associateBy { it.entree } ?: return emptyList(); return voulu.filter { (t, a) -> m[t].let { it == null || it.etat != 1 || it.sortie != a } }.keys.toList() }
    /** La gâchette qui devient un bouton : R2 quand R2 est tenue seule, sinon L2. */
    fun gachette(g: Int) = if (g == 1) 0x0d else 0x0a
    /** La gâchette tenue devient aussi un bouton (fonction pure, testée). */
    fun avecTenu(l: List<RegleL2>, bouton: Int, g: Int = 2): List<RegleL2> = if (bouton <= 0 || bouton == gachette(g) || l.isEmpty()) l else l + RegleL2(gachette(g), bouton)
    /** 5.59 : avec les deux tenues, R2 peut aussi devenir un bouton ([b]) ; et une gâchette peut devenir un bouton sans aucune palette changée (fonction pure, testée). */
    fun avecTenus(l: List<RegleL2>, a: Int, b: Int, g: Int): List<RegleL2> = (if (l.isEmpty() && a > 0 && a != gachette(g)) listOf(RegleL2(gachette(g), a)) else avecTenu(l, a, g)) + (if (g == 2 && b > 0 && b != 0x0d) listOf(RegleL2(0x0d, b)) else emptyList())
    /** 7.7 : deux boutons d'un appui : une palette sans réglage garde l'action du jeu, écrite elle aussi, après les autres (fonction pure, testée). */
    fun avecPalettes(l: List<RegleL2>, jeu: Map<Int, Int>, palettes: Collection<Int>): List<RegleL2> = l + jeu.filter { (c, a) -> c in palettes && a > 0 && l.none { it.palette == c } }.map { RegleL2(it.key, it.value) }
    /** 7.7 : une touche qui fait déjà l'action voulue est écrite quand même : ce que l'appli croit de la manette peut être faux (fonction pure, testée). */
    fun aForcer(note: List<RemiseL2>, regles: List<RegleL2>): List<Place> = regles.flatMap { r -> note.firstOrNull { it.palette == r.palette }?.origines.orEmpty().mapIndexedNotNull { p, o -> if (o == r.action) Place(p, r.palette) else null } }
    /** 8.1 : une seule palette est réglée et l'ordre des palettes n'est pas vérifié : celles qui ne servent à rien au repos ([libres]) font la même chose, l'appui passe donc toujours (fonction pure, testée). */
    fun partout(l: List<RegleL2>, palettes: Collection<Int>, libres: Collection<Int>, sures: Collection<Int> = emptyList()): List<RegleL2> { val r = l.filter { it.palette in palettes }; if (r.size != 1 || r[0].palette in sures) return l;   // 10.6, 10.7 : [sures] : les deux palettes de droite
        return l + libres.filter { it != r[0].palette }.map { RegleL2(it, r[0].action) } }
    /** 16.1 : trois palettes sont confirmées et la quatrième, à gauche en bas, est donc connue par élimination : une technique sur elle n'est plus copiée sur les trois autres (fonction pure, testée). */
    fun confirmees(places: Map<String, Int>): List<Int> { val l = listOfNotNull(places["P2"], places["P3"], places["P4"]); val p1 = places["P1"]
        return if (p1 != null && l.distinct().size == 3 && p1 !in l) l + p1 else l }
    /** Les trois demandées, à leurs places habituelles. */
    val TROIS = listOf("P4" to "Triangle", "P1" to "Rond", "P3" to "Carré")
    val lacheeA = LongArray(2); val clignotements = IntArray(2)
    /** L2 disparaît dès qu'elle est changée et revient dès qu'elle est remise : trois fois de suite, ce n'est pas un doigt (fonction pure, testée). */
    fun clignote(depuisLacher: Long, deja: Int): Int = if (depuisLacher in 0..120) deja + 1 else 0
    /** Une touche d'un profil. */
    data class Place(val profil: Int, val touche: Int)
    /** Ce que cette place doit faire : l'action de la gâchette tenue, sinon son origine ; null : inconnue, on n'y touche pas (fonction pure, testée). */
    fun cible(p: Place, note: List<RemiseL2>, voulu: Map<Int, Int>): Int? { val o = note.firstOrNull { it.palette == p.touche }?.origines?.getOrNull(p.profil) ?: return null; return voulu[p.touche] ?: o }
    /** La prochaine écriture : profils joués d'abord, les autres si [autres] ; [ecrit] : ce qui est déjà dans la manette ou en route (fonction pure, testée). */
    fun prochaine(note: List<RemiseL2>, voulu: Map<Int, Int>, ecrit: Map<Place, Int>, joues: List<Int>, autres: Boolean, lesquels: List<Int> = listOf(0, 1, 2)): Pair<Place, Int>? {
        for (p in joues.distinct() + (if (autres) lesquels.filter { it !in joues } else emptyList())) for (n in note) { val pl = Place(p, n.palette); val c = cible(pl, note, voulu) ?: continue; if (ecrit[pl] != c) return pl to c }
        return null }
    /** Une réponse en retard, après une écriture refaite : elle est encore pour nous. */
    fun recente(t: Long) = change > 0L && t - change < 5000L
    const val EN_ROUTE = 4; const val CALME_MS = 250L; const val PERDUE_MS = 1200L; const val ABANDON = 8
    /** Ce que la carte d'une gâchette raconte. */
    class Suivi { var verifs = 0; var constat = ""; var vues = 0; var poses = 0; var raison = ""; val temps = ArrayDeque<Long>(); var ligne: java.lang.ref.WeakReference<android.widget.TextView>? = null; fun vider() { verifs = 0; constat = ""; vues = 0; poses = 0; raison = ""; temps.clear() } }
    val suivis = List(5) { Suivi() }
    @Volatile var enPlace = false; @Volatile var luPendant = false
    val tenues = ArrayList<Int>(); val valides = HashMap<Int, List<RegleL2>>(); val posees = LinkedHashMap<Int, Int>()
    val connues = HashMap<Int, List<Int?>>()
    class Attente(val place: Place, val valeur: Int, val a: Long)
    /** Écritures parties, dans l'ordre ; leur réponse arrive dans le même ordre. */
    val enRoute = ArrayDeque<Attente>(); val ecrit = HashMap<Place, Int>(); val offRefusees = HashSet<Int>(); var jeton = 0; var change = 0L; var rates = 0; var perdues = 0
    var refus = 0; var t0 = 0L; var gT = 0
    fun toutLacher() { tenues.clear(); valides.clear(); posees.clear(); enPlace = false; t0 = 0L; stick.vider(); stickG.vider() }
}
private fun MainActivity.t2P() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private const val SALE = "toucheL2Sale"
internal fun nomG(g: Int) = when (g) { 0 -> "L2"; 1 -> "R2"; ToucheL2.STICK -> "Stick droit"; ToucheL2.GAUCHE -> "Stick gauche"; else -> "L2 + R2" }
/** « L2 tenue », « stick droit poussé ». */
internal fun nomTenu(g: Int) = when (g) { ToucheL2.STICK -> "stick droit poussé"; ToucheL2.GAUCHE -> "stick gauche à fond"; 2 -> "L2 + R2 tenues"; else -> "${nomG(g)} tenue" }
internal fun cleRegles(g: Int, jeu: String) = when (g) { 0 -> "toucheL2_$jeu"; 1 -> "toucheR2_$jeu"; ToucheL2.STICK -> "toucheStick_$jeu"; ToucheL2.GAUCHE -> "toucheStickG_$jeu"; else -> "toucheL2R2_$jeu" }
internal fun MainActivity.jeuT2(): JeuReglage? = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) }
internal fun MainActivity.reglesDuJeu(g: Int, jeu: String): List<RegleL2> = ToucheL2.lireTout(t2P().getString(cleRegles(g, jeu), null))
internal fun MainActivity.reglesT2(g: Int): List<RegleL2> = jeuT2()?.let { reglesDuJeu(g, it.id) } ?: emptyList()

private fun MainActivity.texteL2(g: Int): String { val x = ToucheL2; val s = x.suivis[g]; if (s.vues == 0) return if (x.estStick(g)) "Essai : garde le ${nomTenu(g)}, cette ligne doit changer." else "Essai : appuie sur ${nomG(g)}, cette ligne doit changer."
    val miennes = reglesT2(g).map { it.palette }
    return "${if (x.estStick(g)) nomTenu(g).replaceFirstChar { it.uppercase() } else "${nomG(g)} vue"} ${s.vues} fois, changé ${s.poses} fois" + (mediane(s.temps.toList())?.let { ", prêt en $it ms" } ?: "") + (if (x.refus > 0) ", ${x.refus} refus" else "") + (if (x.perdues > 0) ", ${x.perdues} réponses perdues" else "") + "." + (if (s.constat.isEmpty()) "" else "\n${s.constat}") + (if (s.raison.isEmpty()) "" else "\n⚠ ${s.raison}") + x.offRefusees.filter { it in miennes }.joinToString("") { "\n⚠ La manette refuse d'éteindre ${nomTouche(it)} : choisis-lui une action normale sur le dessin." } }
private fun MainActivity.majLignesL2() { for (g in ToucheL2.TOUS) ToucheL2.suivis[g].ligne?.get()?.text = texteL2(g) }
/** 5.52 : dans le journal exporté : ce que chaque gâchette doit changer, et ce que la manette en a dit. */
internal fun MainActivity.texteTouchesL2(): String { val g = jeuT2() ?: return "Aucun jeu"; return ToucheL2.TOUS.joinToString("\n") { n -> val l = reglesT2(n)
    "${nomG(n)} (${g.id}) : " + if (l.isEmpty()) "rien" else l.joinToString(", ") { "${nomTouche(it.palette)} = ${outName(it.action)}" } + (texteRoles(n).let { if (it.isEmpty()) "" else ", $it" }) + ". " + (if (ToucheL2.suivis[n].vues == 0) "Pas encore vu." else texteL2(n)) } + "\n" + texteReparations() + "\n" + texteCodesTouches() + "\nÀ remettre : ${t2P().getString(SALE, null) ?: "rien"}" }
/** Le dessin montre les actions du moment. */
private fun MainActivity.dessinL2() { if (currentTab == 1 && controllerView != null) try { updateLayout() } catch (_: Throwable) { } }

/** Le profil sur lequel on joue vraiment : celui du cache dès que la bascule est demandée. */
private fun MainActivity.profilJoueL2(): Int = miroirs.firstOrNull { it.actif }?.slot ?: scufActive ?: scufProfile
/** Gâchette encore tenue : la table du profil joué est relue et comparée. */
private fun MainActivity.verifierL2(g: Int) { val x = ToucheL2; val s = x.suivis[g]; val j = x.jeton   // 10.6 : à chaque appui, avant : les 3 premiers seulement
    main.postDelayed({ if (j == x.jeton && g in x.tenues && x.enRoute.isEmpty() && scuf.ready) { val p = profilJoueL2(); val avant = Miroir.remapLu[p]; val voulu = LinkedHashMap(x.posees); x.luPendant = true; lectureBoutonsJusqua = System.currentTimeMillis() + 2000L; scuf.send(ScufProtocol.readRemap(p))
        main.postDelayed({ val t = Miroir.remapLu[p]; if (j == x.jeton && g in x.tenues && t !== avant) { s.verifs++; val non = x.pasPrises(t, voulu)
            s.constat = if (non.isEmpty()) "✅ Relu dans la manette : ${voulu.size} touche${if (voulu.size > 1) "s sont bien changées" else " est bien changée"}." else "❌ La manette n'a pas pris : ${non.joinToString(", ") { nomTouche(it) }}."
            if (non.isNotEmpty()) { ReparerTouches.pertes++; for (t0 in non) for (q in 0..2) x.ecrit.remove(ToucheL2.Place(q, t0)); x.rates = 0; pousserL2() }   // 10.6 : réécrites tout de suite
            if (non.isNotEmpty() || s.verifs <= 3) noterJournal("Boutons", "${nomG(g)} et touches", if (non.isEmpty()) "relu sur le profil ${p + 1} : ${voulu.entries.joinToString(", ") { "${nomTouche(it.key)} = ${outName(it.value)}" }}" else "pas pris sur le profil ${p + 1} : ${non.joinToString { "%02x".format(it) }}\n${texteBoutonsBruts()}", false); majLignesL2() } }, 500L) } }, 700L) }

/** L2 (0) ou R2 (1) vient d'être appuyée. */
internal fun MainActivity.toucheL2Appui(g: Int) { val x = ToucheL2; LacherTranquille.jetons[g]++   // 20.8
    x.lacheeA[g] = 0L   // 7.8 : l'arrêt automatique « R2 disparaît » est retiré : ses parties montrent que ces reprises rapides de R2 arrivent aussi sans rien changer
    if (resterSurProfilPret(g)) { dessinL2(); return }; val avant = quitterPourLesDeux(g)   // 18.1
    if (gachetteTenue[1 - g]) { x.retenir = true; try { if (avant >= 0) appuiL2(avant); appuiL2(g); appuiL2(2) } finally { x.retenir = false }; pousserL2() } else appuiL2(g); dessinL2() }
internal fun cleTenu(g: Int, jeu: String) = when (g) { 0 -> "tenuL2_$jeu"; 1 -> "tenuR2_$jeu"; ToucheL2.STICK -> "tenuStick_$jeu"; ToucheL2.GAUCHE -> "tenuStickG_$jeu"; else -> "tenuL2R2_$jeu" }
/** 5.59 : ce que R2 devient quand L2 et R2 sont tenues ensemble. */
internal fun cleTenu2(jeu: String) = "tenu2L2R2_$jeu"
private fun MainActivity.boutonTenu2(g: Int): Int = if (g != 2) 0 else jeuT2()?.let { t2P().getInt(cleTenu2(it.id), 0) } ?: 0
/** « L2 fait L1 et R2 fait R1 », vide si les gâchettes restent elles-mêmes. */
private fun MainActivity.texteRoles(g: Int): String = listOfNotNull(boutonTenu(g).takeIf { it > 0 }?.let { if (g == ToucheL2.GAUCHE) "${outName(it)} tenu pendant la course" else "${if (g == 1) "R2" else "L2"} fait ${outName(it)}" }, boutonTenu2(g).takeIf { it > 0 }?.let { "R2 fait ${outName(it)}" }).joinToString(" et ")
/** Le bouton que fait la gâchette tenue, 0 : aucun. */
private fun MainActivity.boutonTenu(g: Int): Int = jeuT2()?.let { t2P().getInt(cleTenu(g, it.id), 0) } ?: 0
/** 8.1 : pause : L2, R2 et les palettes restent normales, les réglages sont gardés. */
internal fun MainActivity.touchesEnPause() = t2P().getBoolean("touchesPause", false)
internal fun MainActivity.pauseTouches() { val p = !touchesEnPause(); t2P().edit().putBoolean("touchesPause", p).apply(); if (p) { if (t2P().contains(SALE)) toucheL2Remettre() else ToucheL2.toutLacher() }; noterJournal("Boutons", "L2, R2 et touches", if (p) "en pause" else "de nouveau actives", false); toast(if (p) "En pause : L2 et R2 sont normales" else "Tes touches de L2 et R2 sont de nouveau actives"); rebuildKeepScroll() }
/** 18.1 : ce que cette gâchette change vraiment, copies de prudence comprises. */
internal fun MainActivity.reglesEffectives(g: Int): List<RegleL2> { if (touchesEnPause() || ModeStable.actif) return emptyList(); val palettes = physMap().filterKeys { it in PalettesJeu.TOUCHES }.values; val regles = PackTechniques.parImportance(ToucheL2.avecTenus(reglesT2(g), boutonTenu(g), boutonTenu2(g), g), palettes).let { if (boutonTenu(g) > 0) ToucheL2.avecPalettes(it, palettesDuJeu(), palettes) else it }.let { l -> if (palettesSures()) l else { val jeu = palettesDuJeu(); val t = if (ToucheL2.luPendant) null else entreesBoutons(Miroir.remapLu[scufProfile])?.associateBy { it.entree }; ToucheL2.partout(l, palettes, palettes.filter { c -> jeu[c]?.let { it == 0 } ?: (t?.get(c)?.etat == 0) }, ToucheL2.confirmees(physMap())) } }; return regles }
internal fun MainActivity.poserPalettes(g: Int) { appuiL2(g); dessinL2() }
private fun MainActivity.appuiL2(g: Int) { val regles = reglesEffectives(g); if (regles.isEmpty()) return; val s = ToucheL2.suivis[g]; s.vues++; s.raison = ""; toucheL2Poser(g, regles); majLignesL2() }
private fun MainActivity.toucheL2Poser(g: Int, regles: List<RegleL2>) { val x = ToucheL2; val s = x.suivis[g]
    fun non(r: String) { s.raison = r }
    if (PalettesJeu.enCours) return non("J'écris les palettes du jeu : réessaie dans un instant."); if (t2P().contains("identTouches")) return non("Des touches de l'ancien essai PS5 restent à remettre : reconnecte la manette.")
    if (!scuf.ready) return non("Manette pas connectée."); if (modePrudent()) return non("Le mode prudent est actif : il empêche les changements."); if (bancActif || jeuTousEnCours || prechauffeEnCours) return non("L'appli prépare la manette : réessaie dans un instant.")
    val tables = (0..2).map { Miroir.remapLu[it] }; val actif = profilJoueL2(); val ancienne = x.lireRemises(t2P().getString(SALE, null))
    if (tables[actif] == null) { lireBoutonsDesProfils(); non("Je lis les touches de la manette : réessaie dans 3 secondes."); if (ancienne.isEmpty()) return }
    for (a in ancienne) x.connues[a.palette] = a.origines
    // Une table lue pendant qu'une gâchette était tenue n'est pas fiable : ce qui est connu passe d'abord
    val l = regles.map { r -> val c = x.connues[r.palette]; r to RemiseL2(r.palette, if (c != null && (x.luPendant || ancienne.any { it.palette == r.palette })) c else x.origines(tables, r, c ?: emptyList(), !x.luPendant)) }.filter { it.second.origines.getOrNull(actif) != null }
    val absentes = regles.filter { r -> l.none { it.first === r } }; if (absentes.isNotEmpty() && tables[actif] != null && texteRoles(g).isEmpty()) non(absentes.joinToString("\n") { "${nomTouche(it.palette)} fait déjà ${outName(it.action)} même sans rien tenir : rien à changer." })
    if (l.isEmpty()) return
    val note = x.fusion(l.map { it.second }, ancienne); for (r in note) x.connues[r.palette] = r.origines
    // Les touches qui n'étaient pas dans la note font leur action d'origine en ce moment
    for (n in note) if (ancienne.none { it.palette == n.palette }) for (p in 0..2) n.origines.getOrNull(p)?.let { x.ecrit[ToucheL2.Place(p, n.palette)] = it }
    val joues = setOf(actif, scufProfile); for (pl in x.aForcer(note, l.map { it.first })) if (pl.profil in joues) x.ecrit.remove(pl)   // 7.7
    t2P().edit().putString(SALE, x.ecrireRemises(note)).apply(); x.tenues.removeAll { it == g }; x.tenues.add(g); x.valides[g] = l.map { it.first }; x.enPlace = true; s.poses++; x.rates = 0
    if (PalettesPretes.attente.isNotEmpty() || PalettesPretes.note.keys.any { it.profil == actif }) palettesPretesPerdues()   // 18.2, 18.4
    x.gT = g; x.t0 = SystemClock.uptimeMillis(); changerL2(); verifierL2(g) }

/** Les gâchettes tenues ont changé. */
private fun MainActivity.changerL2() { val x = ToucheL2; x.posees.clear(); x.posees.putAll(x.voulu(x.tenues, x.valides)); x.enPlace = x.tenues.isNotEmpty(); x.jeton++; x.change = SystemClock.uptimeMillis(); if (!x.retenir) pousserL2() }
/** Envoie ce qui manque, sans jamais remplir la file ; tout remis et confirmé : la note s'efface. */
private fun MainActivity.pousserL2() { val x = ToucheL2; val note = x.lireRemises(t2P().getString(SALE, null)); if (note.isEmpty() || !scuf.ready) return
    val joues = listOf(profilJoueL2(), scufProfile); val now = SystemClock.uptimeMillis(); val calme = now - x.change >= x.CALME_MS; val toutes = !x.enPlace || miroirs.any { it.pret || it.slot != null }; val lesquels = profilsAEcrire(if (x.enPlace) miroirs.mapNotNull { it.slot }.distinct() else listOf(0, 1, 2), if (x.enPlace) PalettesPretes.note.keys.map { it.profil }.toSet() else emptySet(), profilJoueL2())   // 10.6 : un profil qui ne sert à rien n'est plus écrit à chaque appui
    while (x.enRoute.size < x.EN_ROUTE) { val (pl, v) = x.prochaine(note, x.posees, x.ecrit, joues, toutes && calme, lesquels) ?: break
        x.ecrit[pl] = v; x.enRoute.addLast(ToucheL2.Attente(pl, v, now)); scuf.send(if (v == ToucheL2.ETEINTE) ScufProtocol.writeRemapOff(pl.profil, pl.touche) else ScufProtocol.writeRemap(pl.profil, pl.touche, v), enTete = true) }
    if (x.enRoute.isNotEmpty()) { val premier = x.enRoute.first(); main.postDelayed({ if (x.enRoute.firstOrNull() === premier) { x.perdues++; scuf.oublierAttentes(ScufProtocol.WRITE_REMAP); for (a in x.enRoute) x.ecrit.remove(a.place); x.enRoute.clear(); if (x.perdues % 5 == 1) noterJournal("Boutons", "L2, R2 et touches", "réponse perdue (${x.perdues}) : j'écris de nouveau", false); if (++x.rates <= x.ABANDON) pousserL2() } }, x.PERDUE_MS); return }
    if (x.t0 > 0L && x.prochaine(note, x.posees, x.ecrit, joues, false) == null) { val q = x.suivis[x.gT].temps; q.addLast(now - x.t0); while (q.size > 50) q.removeFirst(); x.t0 = 0L }
    if (x.prochaine(note, x.posees, x.ecrit, joues, toutes, lesquels) != null) { if (x.rates <= x.ABANDON) main.postDelayed({ pousserL2() }, x.CALME_MS); return }
    if (!x.enPlace) { ReparerTouches.repos = note; t2P().edit().remove(SALE).apply(); x.ecrit.clear(); if (x.luPendant) main.postDelayed({ if (!x.enPlace) { x.luPendant = false; lireBoutonsDesProfils() } }, 500L) } }

/** Plus rien de tenu, réglage coupé, ou connexion après une coupure : les actions d'origine reviennent ; la note n'est effacée que si la manette a tout confirmé. */
internal fun MainActivity.toucheL2Remettre() { ToucheL2.toutLacher(); ToucheL2.rates = 0; changerL2() }
internal fun MainActivity.lacherTouches(g: Int) { val x = ToucheL2; if (g !in x.tenues && 2 !in x.tenues) return; x.lacheeA[g] = if (x.gachette(g) in x.posees) SystemClock.uptimeMillis() else 0L; for (k in listOf(g, 2)) { x.tenues.removeAll { it == k }; x.valides.remove(k) }; x.t0 = 0L; changerL2(); dessinL2() }
internal fun MainActivity.toucheL2Connexion() { courseSticksConnexion(); rebondConnexion(); testZoneConnexion(); rebrancherConnexion(); rangerCodes(); remettreR2Fc(); appuiStickConnexion(); val x = ToucheL2; x.enRoute.clear(); x.ecrit.clear(); if (t2P().contains(SALE)) toucheL2Remettre() else { x.connues.clear(); x.toutLacher() } }

/** Réponse de la manette à une assignation ; vrai : elle était pour nous (pas de message à l'écran). */
internal fun MainActivity.toucheL2Reponse(ok: Boolean, demande: ByteArray? = null): Boolean { if (ToucheL2.enRoute.none { demande != null && memeEcriture(demande, it.place.profil, it.place.touche) } && palettePreteReponse(demande, ok)) return true; val x = ToucheL2; val i = if (demande == null) 0 else x.enRoute.indexOfFirst { memeEcriture(demande, it.place.profil, it.place.touche) }
    if (i !in x.enRoute.indices) return demande != null && x.recente(SystemClock.uptimeMillis()); val a = x.enRoute.removeAt(i)
    // Une extinction refusée ne sera jamais acceptée : dite à l'écran, elle ne retient pas les autres touches
    if (a.valeur == ToucheL2.ETEINTE) { if (ok) x.offRefusees.remove(a.place.touche) else x.offRefusees.add(a.place.touche) }
    if (ok) x.rates = 0 else { x.refus++; if (a.valeur != ToucheL2.ETEINTE && ++x.rates <= x.ABANDON) x.ecrit.remove(a.place); if (x.refus % 20 == 1) noterJournal("Boutons", "L2, R2 et touches", "refus de la manette (${x.refus})", false) }
    pousserL2(); main.post { majLignesL2() }; return true }

/** 6.0 : la demande [d] (code, réservé, profil, … touche en 8e) est-elle cette écriture ? Avant, les réponses étaient supposées dans l'ordre (fonction pure, testée). */
internal fun memeEcriture(d: ByteArray, profil: Int, touche: Int): Boolean = d.size > 8 && d[2].toInt() == profil && (d[8].toInt() and 0xFF) == touche

internal fun MainActivity.nomTouche(code: Int): String { val id = physMap().entries.firstOrNull { it.value == code }?.key ?: return inName(code); return ScufLayout.SLOTS.values.flatten().firstOrNull { it.id == id }?.label ?: "Palette $id" }
internal fun MainActivity.garderReglesL2(g: Int, jeu: String, l: List<RegleL2>, garderRole: Boolean = false) { val x = ToucheL2; if (t2P().contains(SALE)) toucheL2Remettre(); val e = t2P().edit(); if (l.isEmpty() && !garderRole) { e.remove(cleTenu(g, jeu)); if (g == 2) e.remove(cleTenu2(jeu)) }; if (l.isEmpty()) e.remove(cleRegles(g, jeu)) else e.putString(cleRegles(g, jeu), x.ecrireTout(l)); e.apply(); x.refus = 0; x.perdues = 0; x.offRefusees.clear(); x.suivis[g].vider(); rebuildKeepScroll(); prevenirStable(g, l) }
private fun MainActivity.choisirToucheL2(g: Int, jeu: String) { val deja = reglesT2(g); if (deja.size >= ToucheL2.MAX) return; val moi = when (g) { 0 -> listOf(0x0a); 1 -> listOf(0x0d); ToucheL2.STICK, ToucheL2.GAUCHE -> emptyList(); else -> listOf(0x0a, 0x0d) }
    val l = entreesBoutons(Miroir.remapLu[scufProfile])?.filter { ToucheL2.permise(it.entree) && it.etat in 0..1 && deja.none { r -> r.palette == it.entree } && (it.entree < 0x11 || it.entree in physMap().values || it.etat == 1) }?.sortedBy { if (it.entree >= 0x11) 0 else 1 }
    if (l == null) { toast(texteLecture()); lireBoutonsDesProfils(); return }; if (l.isEmpty()) { toast("Aucune touche lue dans la manette"); return }
    dialogue().setTitle("Quelle touche change ?").setItems(l.map { nomTouche(it.entree) + (if (it.etat == 0) " — désactivée" else if (it.sortie == it.entree) "" else " — fait ${outName(it.sortie!!)}") }.toTypedArray()) { _, i -> val e = l[i]; val a = allOutputs().filter { it in outNames && it !in moi && it != e.sortie && outNames[it] != "Désactivé" }.map { outName(it) to it }
        dialogue().setTitle("Avec ${nomTenu(g)}, elle fait…").setItems(a.map { it.first }.toTypedArray()) { _, j -> garderReglesL2(g, jeu, ToucheL2.ajouter(reglesT2(g), RegleL2(e.entree, a[j].second))); noterJournal("Boutons", "${nomG(g)} et touches", "$jeu : ${nomTouche(e.entree)} = ${a[j].first} avec ${nomG(g)}", false) }.setNegativeButton("Annuler", null).show() }.setNegativeButton("Annuler", null).show() }

/** Une touche, deux boutons : la gâchette tenue fait le premier, la touche le second. */
private fun MainActivity.choisirDeuxBoutons(g: Int, jeu: String) {
    val l = entreesBoutons(Miroir.remapLu[scufProfile])?.filter { it.entree >= 0x11 && it.etat in 0..1 && it.entree in physMap().values }; if (l == null) { toast(texteLecture()); lireBoutonsDesProfils(); return }; if (l.isEmpty()) { toast("Identifie d'abord tes palettes sur cet écran"); return }
    fun poser(g: Int, a: String, choix: List<Pair<Int, String>>) { var n = reglesT2(g); for ((t, b) in choix) n = ToucheL2.ajouter(n, RegleL2(t, stdCode(b) ?: continue))
        if (choix.any { (t, _) -> n.none { it.palette == t } }) { toast("${ToucheL2.MAX} touches au plus : retires-en d'abord"); return }; val bouton = stdCode(a) ?: return
        t2P().edit().putInt(cleTenu(g, jeu), bouton).also { if (g == 2) it.remove(cleTenu2(jeu)) }.apply(); ToucheL2.clignotements.fill(0); garderReglesL2(g, jeu, n); noterJournal("Boutons", "deux boutons d'un appui", "$jeu, ${nomG(g)} : " + choix.joinToString(", ") { "${nomTouche(it.first)} = $a + ${it.second}" }, false) }
    // 7.9 : une gâchette n'a qu'un premier bouton ; le changer change toutes ses palettes. Avant, rien ne le disait
    fun garder(a: String, choix: List<Pair<Int, String>>) { val b = stdCode(a) ?: return; val autres = PremierBouton.touchees(reglesT2(g), boutonTenu(g), b, choix.map { it.first }); if (autres.isEmpty()) { poser(g, a, choix); return }
        val deja = boutonTenu(g).takeIf { it > 0 }?.let { outName(it) }; val ailleurs = PremierBouton.ailleurs(g, b, (0..1).associateWith { boutonTenu(it) }, (0..1).associateWith { reglesT2(it).size }, choix.map { it.first }, reglesT2(0).map { it.palette }.toSet(), reglesT2(1).map { it.palette }.toSet())
        val d = dialogue().setTitle(if (deja != null) "${nomG(g)} fait déjà $deja" else "${nomG(g)} : tes autres touches vont changer").setMessage("Une gâchette n'a qu'un premier bouton à la fois. Si tu mets $a ici, ces touches changent aussi :\n" + autres.joinToString("\n") { r -> val o = outName(r.action); "• ${nomTouche(r.palette)} : ${if (deja != null) "$deja + $o" else o} devient $a + $o" } + (if (ailleurs != null) "\n\nPour garder les deux, mets $a sur ${nomG(ailleurs)}." else ""))
            .setNegativeButton("Annuler", null)
        if (ailleurs != null) d.setPositiveButton("Mettre sur ${nomG(ailleurs)}") { _, _ -> poser(ailleurs, a, choix); toast("${nomTenu(ailleurs).replaceFirstChar { it.uppercase() }} : c'est prêt ✔") }.setNeutralButton("Tout changer") { _, _ -> poser(g, a, choix) } else d.setPositiveButton("Tout changer") { _, _ -> poser(g, a, choix) }
        d.show() }
    val paires = (listOf("Triangle", "Rond", "Carré", "Croix").map { "R1" to it } + listOf("Triangle", "Rond", "Carré", "Croix").map { "L1" to it }).filter { stdCode(it.first) != null && stdCode(it.second) != null }
    val m = physMap(); val trois = ToucheL2.TROIS.mapNotNull { (id, b) -> m[id]?.let { c -> if (l.any { it.entree == c }) c to b else null } }.takeIf { it.size == 3 }
    val noms = listOfNotNull(trois?.let { "⭐ Les trois : R1 + Triangle, R1 + Rond, R1 + Carré" }) + paires.map { "${it.first} + ${it.second}" }
    dialogue().setTitle("Quels deux boutons d'un coup ?").setItems(noms.toTypedArray()) { _, k ->
        if (trois != null && k == 0) dialogue().setTitle("${nomG(g)} tenue${if (g == 2) "s" else ""}").setMessage(trois.joinToString("\n") { "• ${nomTouche(it.first)} : R1 + ${it.second}" } + (if (g == ToucheL2.GAUCHE) "\n\nTant que tu cours, R1 reste appuyé dans le jeu." else "\n\nPendant ce temps, ${if (g == 1) "R2" else "L2"} fait R1 dans le jeu, et plus ${if (g == 1) "R2" else "L2"}.")).setPositiveButton("Installer") { _, _ -> garder("R1", trois) }.setNegativeButton("Annuler", null).show()
        else { val (a, b) = paires[k - (if (trois != null) 1 else 0)]; dialogue().setTitle("$a + $b : sur quelle touche ?").setItems(l.map { nomTouche(it.entree) }.toTypedArray()) { _, i -> garder(a, listOf(l[i].entree to b)) }.setNegativeButton("Annuler", null).show() } }.setNegativeButton("Annuler", null).show() }

/** Carte de L2 (0) ou de R2 (1). */
internal fun MainActivity.carteToucheL2(n: Int): View { val g = jeuT2(); val nom = nomG(n); val v = arrayListOf<View>(title("🔀 $nom change${if (n == 2) "nt" else ""} des touches").apply { tag = "fixe" }); if (g == null) { v.add(body("Choisis d'abord ton jeu sur l'écran Jouer.")); return card(*v.toTypedArray()) }
    if (ModeStable.actif) v.add(body("🛡️ Mode stable allumé : $nom ne change aucune touche."))   // 20.3
    val l = reglesT2(n); fun choisir() = choisirToucheL2(n, g.id)
    val roles = texteRoles(n); if (l.isEmpty() && roles.isEmpty()) { v.add(body("Tant que tu tiens $nom${if (n == 2) " ensemble" else ""}, jusqu'à ${ToucheL2.MAX} touches ou palettes font autre chose. $nom lâchée, elles redeviennent normales. Pour ${g.nom}.").apply { maxLines = 4 }); v.addAll(boutonsTouchesPretes(n, g)); v.add(button("Choisir la touche") { choisir() }); if (g.id != "f1") { if (n == 2) { v.add(button("Deux boutons d'un seul appui") { choisirDeuxBoutons(n, g.id) }); v.add(button("Trois boutons d'un seul appui (essai)") { choisirTroisBoutons(g.id) }); v.add(button("Quatre boutons, deux palettes ensemble (essai)") { choisirQuatreBoutons(g.id) }) } } }
    else { val plus = listOf(boutonTenu(n), boutonTenu2(n)).filter { it > 0 }.joinToString("") { "${outName(it)} + " }; v.add(texte("${g.emoji} $nom ${if (n == 2) "tenues" else "tenue"} :", 15f, ACCENT, true)); for (r in l) v.add(button("${nomTouche(r.palette)} fait $plus${outName(r.action)}${sensTouche(g.id, n, outName(r.action), plus.isEmpty())?.let { " ($it)" } ?: ""}   ✕") { dialogue().setTitle("Retirer ${nomTouche(r.palette)} ?").setPositiveButton("Retirer") { _, _ -> garderReglesL2(n, g.id, reglesT2(n).filter { it.palette != r.palette }) }.setNegativeButton("Annuler", null).show() })
        if (l.size < ToucheL2.MAX) v.add(button("+ Ajouter une touche") { choisir() })
        v.add(body("Appuie d'abord sur $nom, puis sur la touche. Lâche la touche avant $nom. Le téléphone doit rester connecté.").apply { maxLines = 4 })
        v.add(body(texteL2(n)).apply { maxLines = 12; ToucheL2.suivis[n].ligne = java.lang.ref.WeakReference(this) })
        if (roles.isNotEmpty()) { v.add(body("Pendant ce temps, dans le jeu : $roles.").apply { maxLines = 3 }); v.add(button(if (n == 2) "L2 et R2 redeviennent normales" else "$nom redevient normale") { t2P().edit().remove(cleTenu(n, g.id)).also { if (n == 2) it.remove(cleTenu2(g.id)) }.apply(); garderReglesL2(n, g.id, reglesT2(n)) }) }
        if (g.id != "f1") { if (n == 2) { v.add(button("Deux boutons d'un seul appui") { choisirDeuxBoutons(n, g.id) }); v.add(button("Trois boutons d'un seul appui (essai)") { choisirTroisBoutons(g.id) }); v.add(button("Quatre boutons, deux palettes ensemble (essai)") { choisirQuatreBoutons(g.id) }) } }
        v.addAll(boutonsTouchesPretes(n, g))
        v.add(button("Tout arrêter") { garderReglesL2(n, g.id, emptyList()) }) }
    return card(*v.toTypedArray()) }
