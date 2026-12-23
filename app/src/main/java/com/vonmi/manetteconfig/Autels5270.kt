package com.vonmi.manetteconfig

import android.content.Context

/*
 * 5.27 : la tournée des loups. Les 29 autels de Dragon Age (15 de Fen'Harel : un point de compétence ; 14 des Évanuris : de la vie en plus) s'ajoutent à la région du soir, avec où aller et la solution. Tous finis : trophée « No Real Gods » ; dès qu'il est gagné, plus d'autel proposé.
 * Emplacements résumés le 23/12/2026 d'après gamerant.com, pushsquare.com et game8.co (Fen'Harel), thegameslayer.com (Évanuris). assets/autels/dav.txt : L ou E|lieu|besoin|où est l'autel|la solution.
 */
internal class Autel(val region: String, val loup: Boolean, val lieu: String, val besoin: String, val ou: String, val solution: String) { val cle: String get() = CorrespondanceJeu.normaliser("$region $loup $lieu") }

internal object Autels {
    const val TROPHEE = "No Real Gods"
    /** Lit la liste (fonction pure, testée). */
    fun lire(texte: String): List<Autel> { var r = ""; return texte.lineSequence().mapNotNull { l -> if (l.startsWith("# ")) { r = l.substring(2).trim(); null } else { val p = l.split("|").map { it.trim() }; if (p.size != 5 || p[0] !in listOf("L", "E")) null else Autel(r, p[0] == "L", p[1], p[2], p[3], p[4]) } }.toList() }
    private var liste: List<Autel>? = null
    fun de(c: Context, jeu: String): List<Autel> = if (jeu != "dav") emptyList() else liste ?: (try { lire(c.assets.open("autels/dav.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }) } catch (_: Throwable) { emptyList() }).also { liste = it }
    /** Ce qui reste ; rien si le trophée est gagné (fonction pure, testée). */
    fun restants(l: List<Autel>, faits: Set<String>, trophees: List<Trophee>): List<Autel> = if (trophees.any { it.acquis && CorrespondanceJeu.normaliser(it.nomEn) == CorrespondanceJeu.normaliser(TROPHEE) }) emptyList() else l.filter { it.cle !in faits }
    fun titre(a: Autel) = (if (a.loup) "🐺 " else "❤️ ") + a.lieu + if (a.besoin.isEmpty()) "" else " (${a.besoin})"
    fun suite(a: Autel) = "${a.ou} ${if (a.loup) "La statuette" else "Les glyphes"} : ${a.solution.replaceFirstChar { it.lowercase() }}"
}
internal fun MainActivity.autelsFaits(): Set<String> = getSharedPreferences("trophees", Context.MODE_PRIVATE).getStringSet("tfAutels", null).orEmpty()
internal fun MainActivity.cocherAutel(a: Autel, oui: Boolean) = getSharedPreferences("trophees", Context.MODE_PRIVATE).edit().putStringSet("tfAutels", if (oui) autelsFaits() + a.cle else autelsFaits() - a.cle).apply()
