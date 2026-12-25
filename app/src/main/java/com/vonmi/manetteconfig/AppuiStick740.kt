package com.vonmi.manetteconfig

import android.content.Context
import android.os.SystemClock

/*
 * 7.4 : une palette, deux boutons, avec le stick gauche à fond (demande du joueur). Une touche ne sort qu'un bouton : il faut qu'un autre bouton soit tenu.
 * Avec L2, c'est le doigt qui tient ; ici, tant que le stick est à fond, L2 devient le premier bouton (R1) et sa courbe sort 100 % même sans appui. La palette fait le second (Rond).
 * Essai : [sur] n'est vrai qu'après une vérification sur la manette (L2 au repos, sa sortie doit monter). Le premier bouton reste tenu pendant toute la course : c'est dit à l'écran.
 * L2 pressée pour de vrai, ou R2 avec ses propres réglages : l'astuce s'efface et L2 redevient L2. Seul le profil joué est touché ; une note garde la vraie courbe et la remet à la connexion.
 */
internal object AppuiStick {
    const val NOTE = "appuiStickNote"; const val SUR = "appuiStickSur"; const val L2 = 0x0a
    /** Dernière courbe de L2 envoyée par l'appli sur chaque profil. */
    val derniere = arrayOfNulls<ByteArray>(3); @Volatile var profil = -1; @Volatile var essai = false; var envoyeA = 0L
    val brut = IntArray(4)
    val actif: Boolean get() = profil >= 0
    fun plate(p: Int) = ScufProtocol.frame(ScufProtocol.HDR_CMD, ScufProtocol.cmd(0x66, p, 0, 11, *(0..10).flatMap { listOf(it * 10, 100) }.toIntArray()))
    /** Courbe lue (code, 0, 0, 11, points) → trame qui la réécrit ; null si ce n'est pas une courbe entière (fonction pure, testée). */
    fun depuisLecture(p: Int, lu: ByteArray?): ByteArray? { if (lu == null || lu.size < 26 || lu[3].toInt() != 11) return null; val v = IntArray(22) { lu[4 + it].toInt() and 0xFF }
        val f = ScufProtocol.frame(ScufProtocol.HDR_CMD, ScufProtocol.cmd(0x66, p, 0, 11, *v)); return f.takeIf { ScufProtocol.refus(it) == null && !estPlate(ScufProtocol.parse(it)?.second) } }
    /** Charge d'une courbe toute à 100 % : la nôtre (fonction pure, testée). */
    fun estPlate(c: ByteArray?): Boolean { if (c == null || c.size < 5) return false; val n = if (c[0].toInt() and 0xFF == 0x65) 3 else 4; if (c.size < n + 23 || c[n].toInt() != 11) return false; return (0..10).all { c[n + 2 + 2 * it].toInt() == 100 } }
    /** Courbe de L2 écrite par le reste de l'appli : profil, sinon -1 (fonction pure, testée). */
    fun profilCourbeL2(c: ByteArray?): Int = if (c == null || c.size < 27 || c[0].toInt() and 0xFF != 0x66 || c[3].toInt() != 0 || estPlate(c)) -1 else c[2].toInt().takeIf { it in 0..2 } ?: -1
    /** La sortie de L2 monte-t-elle sans appui ? [avant], [apres] : les 4 valeurs reçues (fonction pure, testée). 1 : oui, 2 : oui mais la position aussi, 0 : non. */
    fun verdict(avant: IntArray, apres: IntArray): Int { val monte = { i: Int -> apres[i] - avant[i] >= 60 }; return if (monte(0)) 2 else if (monte(1)) 1 else 0 }
    fun ecrireNote(p: Int, f: ByteArray) = "$p|" + ScufProtocol.hex(f).replace(" ", "")
    fun lireNote(s: String?): Pair<Int, ByteArray>? { val q = s?.split("|") ?: return null; val p = q[0].toIntOrNull()?.takeIf { it in 0..2 } ?: return null; val h = q.getOrNull(1) ?: return null; if (h.length % 2 != 0 || h.isEmpty()) return null
        val f = ByteArray(h.length / 2) { (h.substring(it * 2, it * 2 + 2).toIntOrNull(16) ?: return null).toByte() }; return (p to f).takeIf { profilCourbeL2(ScufProtocol.parse(f)?.second) == p } }
}
private fun MainActivity.asP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.appuiStickSur() = asP().getBoolean(AppuiStick.SUR, false)
private fun MainActivity.courbeL2(p: Int): ByteArray? = AppuiStick.derniere[p] ?: AppuiStick.depuisLecture(p, cfg[cfgKey(0x65, p, 0)])
private fun MainActivity.envoyerPlate(p: Int): Boolean { val x = AppuiStick; val vraie = courbeL2(p) ?: return false; asP().edit().putString(x.NOTE, x.ecrireNote(p, vraie)).commit(); x.profil = p; x.envoyeA = SystemClock.uptimeMillis(); scuf.send(x.plate(p), enTete = true); return true }
/** La vraie courbe revient. À appeler avant de rendre L2 à elle-même. */
internal fun MainActivity.appuiStickLacher() { val x = AppuiStick; val n = x.lireNote(asP().getString(x.NOTE, null)); val p = x.profil; x.profil = -1; if (n == null) return; if (!scuf.ready) return
    x.envoyeA = SystemClock.uptimeMillis(); scuf.send((if (p >= 0) x.derniere[p] else null) ?: n.second, enTete = true); asP().edit().remove(x.NOTE).apply() }
/** Met ou retire l'appui, selon ce que L2 fait dans la manette sur le profil joué [joue]. */
internal fun MainActivity.appuiStickSuivre(joue: Int) { val x = AppuiStick; if (x.essai) return; val t = ToucheL2; val voulu = scuf.ready && t.GAUCHE in t.tenues && t.valides[t.GAUCHE].orEmpty().any { it.palette == x.L2 } && !appuiStickInterdit() && t.posees[x.L2] != null && t.ecrit[ToucheL2.Place(joue, x.L2)] == t.posees[x.L2]
    if (x.actif && (!voulu || x.profil != joue)) appuiStickLacher(); if (voulu && !x.actif) envoyerPlate(joue) }
/** L2 pressée pour de vrai, ou une gâchette qui a ses propres réglages : elle passe devant. */
internal fun MainActivity.appuiStickInterdit(): Boolean = !appuiStickSur() || gachetteTenue[0] || ToucheL2.tenues.any { it in 0..2 }
/** L'appli vient d'écrire une courbe de L2 : c'est la nouvelle vraie courbe ; pendant la course, l'appui est remis juste après. */
internal fun MainActivity.appuiStickCourbe(p: Int, f: ByteArray) { val x = AppuiStick; x.derniere[p] = f; if (x.profil == p && !x.essai) envoyerPlate(p) }
internal fun MainActivity.appuiStickConnexion() { AppuiStick.derniere.fill(null); appuiStickLacher() }

/** Vérifie une fois que la manette sait tenir le bouton toute seule, puis [suite]. */
internal fun MainActivity.appuiStickEssayer(suite: () -> Unit) { val x = AppuiStick; if (appuiStickSur()) { suite(); return }
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }; if (ToucheL2.enPlace || asP().contains("toucheL2Sale") || modePrudent()) { toast("Lâche L2, R2 et le stick gauche, attends 2 secondes et recommence"); return }
    dialogue().setTitle("Une vérification").setMessage("Sur la PS5, reste dans un menu. Pose la manette : ne touche à rien pendant 2 secondes.\n\nJe regarde si la manette sait tenir un bouton toute seule quand tu pousses le stick, puis je remets tout comme avant.").setPositiveButton("C'est posé") { _, _ ->
        val p = miroirs.firstOrNull { it.actif }?.slot ?: scufActive ?: scufProfile; val avant = x.brut.copyOf(); x.essai = true
        if (!envoyerPlate(p)) { x.essai = false; toast("Je n'ai pas encore lu la courbe de L2 : touche « Relire » puis recommence"); return@setPositiveButton }
        main.postDelayed({ val apres = x.brut.copyOf(); appuiStickLacher(); x.essai = false; val v = x.verdict(avant, apres)
            noterJournal("Boutons", "appui par le stick", "avant ${avant.joinToString(" ")} · après ${apres.joinToString(" ")} · verdict $v", false)
            if (v == 1) { asP().edit().putBoolean(x.SUR, true).apply(); suite() }
            else dialogue().setTitle("Ça ne passe pas").setMessage(if (v == 2) "La manette tient bien le bouton, mais l'appli ne peut plus savoir si tu appuies vraiment sur L2. Envoie-moi le journal, je peux adapter." else "L2 ne s'enclenche pas sans appui. Rien n'a changé. Envoie-moi le journal : il dit ce que la manette a répondu.").setPositiveButton("OK", null).show() }, 1200L) }.setNegativeButton("Annuler", null).show() }
