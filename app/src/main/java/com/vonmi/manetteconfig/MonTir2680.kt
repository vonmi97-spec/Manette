package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 26.8 : NBA 2K26, une carte pour le tir avec l'anneau (sa demande), directement dans Jouer. Une vitesse et ses mesures pour chaque cas, avec et sans l'anneau : il touche, tout change ensemble.
 * Elle mesure ses vrais tirs : stick droit tenu en bas, puis lâché. Pour chacune des 7 vitesses, quand le jeu verrait ce lâcher, et de combien ça change d'un tir à l'autre.
 * Rejoué sur 121 de ses tirs du 29/12 : 12, 20, 26, 34, 44, 52 et 65 ms, à 6, 7, 8, 11, 13, 15 et 18 ms près. Plus le tir part tard, moins il est régulier.
 * Si l'anneau empêche le stick d'aller au bout, le tir est reconnu plus tôt et la courbe recule d'autant. Avec le sien, tenu en bas, il atteint encore 99 % : rien ne bouge.
 */
internal class LacherTir { private val r = ArrayList<Float>(); private val t = ArrayList<Long>(); private var en = false; private var fini = 0; class Tir(val haut: Float, val ms: List<Int>)
    /** À chaque position ; rend le tir quand le stick est revenu ([milieux] : course où la force passe la moitié, par vitesse ; classe pure, testée). */
    fun suivre(x: Float, y: Float, maintenant: Long, libre: Boolean, milieux: List<Float>): Tir? { val a = kotlin.math.hypot(x, y)
        if (!en) { if (a >= DEBUT && -y > kotlin.math.abs(x) && libre) { en = true; r.clear(); t.clear(); fini = 0; r.add(a); t.add(maintenant) }; return null }
        r.add(a); t.add(maintenant); if (r.size > 4000) { en = false; return null }
        if (fini == 0) { if (a >= DEBUT) return null; if (maintenant - t[0] < 300L) { en = false; return null }; fini = r.size - 1 }
        if (a > milieux.min() && maintenant - t[fini] < 400L) return null   // le stick n'est pas encore assez revenu
        en = false; val total = t[fini] - t[0]; var c = 0L; val haut = (0 until fini).sortedBy { r[it] }.first { c += t[it + 1] - t[it]; c * 2 >= total }.let { r[it] }; val k = (0 until fini).last { r[it] >= 0.93f * haut }
        val ms = milieux.map { m -> val u = (k + 1 until r.size).firstOrNull { r[it] < m } ?: return null; if (r[u - 1] <= m) (t[u - 1] - t[k]).toInt() else (t[u - 1] - t[k] + (t[u] - t[u - 1]) * (r[u - 1] - m) / (r[u - 1] - r[u])).toInt() }
        return if (ms.max() > 400) null else Tir(haut, ms) }
    fun pause() { en = false }
    companion object { const val DEBUT = 0.60f } }
internal object MonTir { const val AVEC = "tirAvecAnneau"; const val GARDES = 30; const val ASSEZ = 5; @Volatile var avec = true; val lacher = LacherTir(); val tirs = ArrayDeque<LacherTir.Tir>()
    fun cle(a: Boolean) = "tirsAnneau_${if (a) 1 else 0}"; fun cleVitesse(a: Boolean) = "vitesseTirAnneau_${if (a) 1 else 0}"
    fun ecrire(l: Collection<LacherTir.Tir>) = l.joinToString(";") { "${Math.round(it.haut * 100)}," + it.ms.joinToString(",") }
    fun lire(s: String?): List<LacherTir.Tir> = s?.split(";")?.mapNotNull { e -> val n = e.split(",").map { it.toIntOrNull() ?: return@mapNotNull null }; if (n.size != 8) null else LacherTir.Tir(n[0] / 100f, n.drop(1)) } ?: emptyList()
    private fun milieu(l: List<Int>) = l.sorted()[l.size / 2]
    /** Moment où le jeu voit le lâcher à cette vitesse, et son écart habituel ; null avant 5 tirs (fonction pure, testée). */
    fun mesure(l: Collection<LacherTir.Tir>, n: Int): Pair<Int, Int>? { if (l.size < ASSEZ) return null; val v = l.map { it.ms[n] }; val m = milieu(v); return m to milieu(v.map { kotlin.math.abs(it - m) }) }
    /** De combien reculer, en points : 0 tant que le stick tenu en bas va presque au bout (fonction pure, testée). */
    fun recul(l: Collection<LacherTir.Tir>): Int { if (l.size < 8) return 0; val h = milieu(l.map { Math.round(it.haut * 100) }); return if (h >= 93) 0 else (100 - h).coerceAtMost(25) }
    @Volatile var recul = 0
    fun seuil(x: Float): Float = if (recul == 0) x else x - recul / 100f
    fun secondes(ms: Int) = "0,%03d s".format(ms.coerceIn(0, 999)) }
private fun MainActivity.mtP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireMonTir() { val x = MonTir; x.avec = mtP().getBoolean(x.AVEC, true); x.tirs.clear(); x.tirs.addAll(x.lire(mtP().getString(x.cle(x.avec), null))); x.recul = x.recul(x.tirs) }
/** À chaque position du stick droit, dans 2K26 seulement. */
internal fun MainActivity.suiviMonTir(px: Float, py: Float) { val x = MonTir; if (jeuAnticipation().substringBefore(".") != TirAPart.JEU) { x.lacher.pause(); return }
    val tir = x.lacher.suivre(px, py, System.currentTimeMillis(), !gachetteTenue[0], VitesseTir.milieux()) ?: return
    x.tirs.addLast(tir); while (x.tirs.size > x.GARDES) x.tirs.removeFirst(); mtP().edit().putString(x.cle(x.avec), x.ecrire(x.tirs)).apply()
    val n = x.recul(x.tirs); if (kotlin.math.abs(n - x.recul) >= 3 || n == 0 && x.recul != 0) { x.recul = n; noterJournal("Stick droit", "tir avec l'anneau", if (n == 0) "le stick va au bout" else "reconnu $n points plus tôt", false); poserMonTir(0) } }
private fun MainActivity.poserMonTir(essai: Int) { if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours || stickAmplitude.any { it >= 0.1f }) { if (essai < 900) main.postDelayed({ poserMonTir(essai + 1) }, 200L); return }
    oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L) }
private fun MainActivity.changerCasTir(a: Boolean) { val x = MonTir; if (a == x.avec) return; if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }; if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2, puis recommence"); return }
    val e = mtP().edit().putInt(x.cleVitesse(x.avec), VitesseTir.niveau ?: -1).putBoolean(x.AVEC, a); if (mtP().contains(x.cleVitesse(a))) { val v = mtP().getInt(x.cleVitesse(a), -1); if (v in 0..6) e.putInt(VitesseTir.CLE, v) else e.remove(VitesseTir.CLE) }
    e.apply(); x.lacher.pause(); lireMonTir(); lireTirAPart(); poserMonTir(0); noterJournal("Stick droit", "mon tir", if (a) "avec l'anneau" else "sans l'anneau", false); toast(if (a) "Tir avec l'anneau" else "Tir sans l'anneau"); rebuildKeepScroll() }
/** Dans Jouer, NBA 2K26. */
internal fun MainActivity.carteMonTir(): View { val x = MonTir; val n = VitesseTir.enPlace(VitesseTir.niveau, LacherLourd.nba); val m = n?.let { x.mesure(x.tirs, it) }
    return card(title("🏀 Mon tir"), chipRow(listOf("⭕ Avec l'anneau", "Sans l'anneau"), if (x.avec) 0 else 1, ACCENT2) { changerCasTir(it == 0) },
        label("Vitesse du tir : ${titreVitesseTir()}"), chipRow(List(7) { "${it + 1}" }, n ?: -1, ACCENT) { poserVitesseTir(it) }, body("1 : le tir part le plus tôt. 7 : le plus tard"),
        body(if (m == null) "Tire : ${x.tirs.size} tirs vus sur ${x.ASSEZ}. Ensuite, tes vrais chiffres s'affichent ici" else "Tes ${x.tirs.size} derniers tirs : le jeu voit ton lâcher après ${x.secondes(m.first)}, à ${x.secondes(m.second)} près"),
        button("Comparer les 7 vitesses") { choisirVitesseTir() }) }
