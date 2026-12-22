package com.vonmi.manetteconfig

import android.content.Context
import android.content.Intent
import android.widget.EditText
import org.json.JSONObject

/*
 * 4.3 : « Votre double » rejoue la partie enregistrée avec plusieurs centaines de réglages de l'arrêt net (hauteur et délai) et propose le meilleur ;
 * il est choisi sur la première moitié de la partie et vérifié sur la seconde. « Duel d'amis » compare les gestes bruts de deux joueurs.
 */
internal class Partie(val t: LongArray, val g: FloatArray, val d: FloatArray)
internal class ScoreArret(val arrets: Int, val prets: Int, val genes: Int) { val note: Float get() = if (arrets == 0) 0f else 100f * (prets - genes) / arrets
    fun texte() = if (arrets == 0) "aucun arrêt" else "arrêt prêt ${100 * prets / arrets} fois sur 100, gêne ${100 * genes / arrets} fois sur 100" }

internal object Double430 {
    /** L'arrêt net est posé [delai] ms après le passage de [seuil], plus le temps d'envoi. Prêt : posé avant le lâcher. Gêne : posé alors que le pouce revient doser (fonction pure, testée). */
    fun rejouer(p: Partie, seuil: Float, delai: Long, de: Int, a: Int, envoi: Long = 54L): ScoreArret {
        var haut = 0L; var pose = 0L; var dehors = 0L; var arrets = 0; var prets = 0; var genes = 0; var pousse = false; var gene = false
        for (i in de until a) { val t = p.t[i]; val x = p.g[i]
            if (i > de && t - p.t[i - 1] > 1500L && x < 0.85f) { haut = 0L; pose = 0L; dehors = 0L; pousse = false }
            if (x > seuil) { if (haut == 0L) haut = t } else { if (haut != 0L && t - haut >= delai) pose = haut + delai + envoi; haut = 0L }
            if (x >= 0.85f) { pousse = true; dehors = 0L; gene = false }
            else if (pousse) { if (dehors == 0L) dehors = t
                val posee = pose != 0L && pose <= dehors
                if (x < 0.10f) { if (t - dehors < 450L) { arrets++; if (posee) prets++ }; pousse = false; dehors = 0L; pose = 0L; haut = 0L }
                else if (x in 0.2f..0.75f && t - dehors > 200L && pose != 0L && !gene) { gene = true; genes++ }
                else if (t - dehors > 600L) { pousse = false; pose = 0L } }
        }
        return ScoreArret(arrets, prets, genes)
    }
    val SEUILS = (84..96).map { it / 100f }; val DELAIS = (60L..400L step 20L).toList()
    class Resultat(val seuil: Float, val delai: Long, val avant: ScoreArret, val apres: ScoreArret, val essais: Int) { val mieux: Boolean get() = avant.arrets >= 15 && apres.note >= avant.note + 2f }
    fun chercher(p: Partie, seuil0: Float, delai0: Long): Resultat? {
        val m = p.t.size / 2; if (m < 500) return null
        var best = seuil0 to delai0; var note = rejouer(p, seuil0, delai0, 0, m).note
        for (s in SEUILS) for (d in DELAIS) { val n = rejouer(p, s, d, 0, m).note; if (n > note + 0.01f) { note = n; best = s to d } }
        return Resultat(best.first, best.second, rejouer(p, seuil0, delai0, m, p.t.size), rejouer(p, best.first, best.second, m, p.t.size), SEUILS.size * DELAIS.size)
    }

    class Carte(val nom: String, val jeu: String, val depart: Int, val arret: Int, val tremble: Int, val gestes: Int)
    /** Départ (15 → 90 %) et arrêt (90 → 15 %) médians en ms, tremblement en millièmes de course (fonction pure, testée). */
    fun carte(nom: String, jeu: String, p: Partie): Carte? {
        val dep = ArrayList<Long>(); val arr = ArrayList<Long>(); val tr = ArrayList<Float>(); var bas = 0L; var haut = 0L; var f0 = 0
        for (i in 1 until p.t.size) { val x = p.g[i]; val t = p.t[i]; if (t - p.t[i - 1] > 1000L) { bas = 0L; haut = if (p.g[i - 1] >= 0.9f) t else 0L; f0 = i }
            if (x <= 0.15f) { if (haut != 0L && t - haut < 400L) arr.add(t - haut); haut = 0L; bas = t } else if (x >= 0.9f) { if (bas != 0L && t - bas < 400L) dep.add(t - bas); bas = 0L; haut = t }
            if (t - p.t[f0] >= 200L) { if (i - f0 >= 5) { var a = 1f; var b = 0f; for (k in f0 until i) { a = minOf(a, p.g[k]); b = maxOf(b, p.g[k]) }; if (b - a < 0.12f && a > 0.1f && b < 0.9f) tr.add(b - a) }; f0 = i } }
        if (dep.size < 10 || arr.size < 10 || tr.size < 5) return null
        return Carte(nom, jeu, dep.sorted()[dep.size / 2].toInt(), arr.sorted()[arr.size / 2].toInt(), Math.round(tr.sorted()[tr.size / 2] * 1000), dep.size + arr.size)
    }
    fun ecrire(c: Carte) = JSONObject().put("manetteDuel", 1).put("nom", c.nom).put("jeu", c.jeu).put("depart", c.depart).put("arret", c.arret).put("tremble", c.tremble).put("gestes", c.gestes).toString()
    fun lire(s: String?): Carte? = try { val o = JSONObject(s!!.take(2000).trim()); val c = Carte(o.getString("nom").replace(Regex("[^\\p{L}\\p{N} _-]"), "").take(20).ifBlank { "Ami" }, o.getString("jeu"), o.getInt("depart"), o.getInt("arret"), o.getInt("tremble"), o.getInt("gestes"))
        if (o.getInt("manetteDuel") == 1 && JEUX_REGLAGE.any { it.id == c.jeu } && c.depart in 1..400 && c.arret in 1..400 && c.tremble in 0..120 && c.gestes in 1..1_000_000) c else null } catch (_: Throwable) { null }
    /** Lignes du duel : épreuve, moi, l'autre, gagnant (−1 moi, 1 l'autre, 0 égalité). */
    fun duel(a: Carte, b: Carte): List<Pair<String, Int>> { fun l(n: String, x: Int, y: Int, u: String, marge: Int) = "$n : $x$u contre $y$u" to if (Math.abs(x - y) <= marge) 0 else if (x < y) -1 else 1
        return listOf(l("Départ", a.depart, b.depart, " ms", 3), l("Arrêt", a.arret, b.arret, " ms", 3), l("Tremblement", a.tremble, b.tremble, " ‰", 1)) }
}

internal fun MainActivity.buildDouble() {
    val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) }; val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (g == null || !DoubleLarge.actif(g.id)) { content.addView(card(title("🌙 Votre double"), body("Active d'abord un jeu, avec la double courbe du stick gauche ou l'arrêt net amélioré. F1 n'est pas concerné."), button("Mes jeux") { showTab(ONGLET_JEUX) })); return }
    content.addView(card(title("🌙 Votre double"), body("Ton double rejoue ta dernière partie de ${g.nom} avec ${Double430.SEUILS.size * Double430.DELAIS.size} réglages de l'arrêt net, et garde celui qui aurait le mieux suivi ton pouce. Quelques secondes suffisent, pas besoin d'attendre la nuit."),
        body("En place : posé au-dessus de ${Math.round(DoubleLarge.seuil(g.id) * 100)} % de course pendant ${DoubleLarge.delai(g.id)} ms."), button("Rejouer ma partie") { rejouerPartie(g) }))
    val r = resultatDouble?.takeIf { it.first == g.id }?.second
    if (r != null) content.addView(card(title("Résultat"), body("Vérifié sur la moitié de la partie que ton double n'avait pas vue :\nAvant : ${r.avant.texte()}\nAprès : ${r.apres.texte()}"),
        if (r.mieux) button("Mettre ${Math.round(r.seuil * 100)} % et ${r.delai} ms") { reglerDouble(g, "${Math.round(r.seuil * 100)},${r.delai}") } else body(if (r.avant.arrets < 15) "Trop peu d'arrêts dans la partie pour conclure." else "Ton réglage actuel est déjà aussi bon : rien à changer.")))
    if (p.contains("doublePerso_${g.id}")) content.addView(button("Remettre le réglage de l'appli") { reglerDouble(g, null) })
}
private var resultatDouble: Pair<String, Double430.Resultat>? = null
private fun MainActivity.rejouerPartie(g: JeuReglage) {
    val p = partieEnregistree(g.id) ?: run { toast("Pas d'enregistrement de ${g.nom} : joue une partie, puis reviens"); return }
    val s = DoubleLarge.seuil(g.id); val d = DoubleLarge.delai(g.id); toast("Ton double joue…")
    Thread { val r = try { Double430.chercher(p, s, d) } catch (_: Throwable) { null }; main.post { if (r == null) toast("Partie trop courte : joue au moins quelques minutes") else { resultatDouble = g.id to r; noterJournal("Votre double", g.nom, "avant : ${r.avant.texte()} ; après ${Math.round(r.seuil * 100)} %, ${r.delai} ms : ${r.apres.texte()}", false); if (currentTab == ONGLET_DOUBLE) rebuildKeepScroll() } } }.start()
}
/** Seuls des nombres de l'appli changent : rien n'est écrit dans la manette. */
private fun MainActivity.reglerDouble(g: JeuReglage, v: String?) { val ed = getSharedPreferences("etat", Context.MODE_PRIVATE).edit(); if (v == null) ed.remove("doublePerso_${g.id}") else ed.putString("doublePerso_${g.id}", v); ed.apply(); resultatDouble = null; lireEtatF1()
    noterJournal("Votre double", "arrêt net", "${g.nom} : ${v ?: "réglage de l'appli"}", false); toast("C'est en place"); rebuildKeepScroll() }

internal fun MainActivity.buildDuel() {
    val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) } ?: run { content.addView(card(title("🥊 Duel d'amis"), body("Active d'abord un jeu."), button("Mes jeux") { showTab(ONGLET_JEUX) })); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val nom = p.getString("duelNom", "Moi") ?: "Moi"; val moi = Double430.lire(p.getString("duelMoi_${g.id}", null)); val lui = Double430.lire(p.getString("duelAmi_${g.id}", null))
    content.addView(card(title("🥊 Duel d'amis — ${g.nom}"), body("Compare les gestes de ton pouce gauche à ceux d'un ami qui a aussi l'appli. Le code envoyé contient ton pseudo et quatre nombres, rien d'autre."),
        twoButtons("Pseudo : $nom", { val e = EditText(this).apply { setText(nom) }; dialogue().setTitle("Ton pseudo").setView(e).setPositiveButton("OK") { _, _ -> p.edit().putString("duelNom", e.text.toString().take(20).ifBlank { "Moi" }).apply(); rebuildKeepScroll() }.setNegativeButton("Annuler", null).show() },
            "Mesurer ma partie", { val x = partieEnregistree(g.id)?.let { Double430.carte(nom, g.id, it) }; if (x == null) toast("Pas assez de gestes enregistrés dans ${g.nom}") else { p.edit().putString("duelMoi_${g.id}", Double430.ecrire(x)).apply(); rebuildKeepScroll() } }),
        body(if (moi == null) "Pas encore de mesure." else "Toi : départ ${moi.depart} ms, arrêt ${moi.arret} ms, tremblement ${moi.tremble} ‰ (${moi.gestes} gestes)."),
        twoButtons("📤 Défier un ami", { if (moi == null) toast("Mesure d'abord ta partie") else try { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, Double430.ecrire(moi)) }, "Envoyer mon défi")) } catch (_: Throwable) { toast("Envoi impossible") } },
            "Coller son code", { val c = (getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString(); val x = Double430.lire(c)
                if (x == null) toast("Ce n'est pas un code de duel") else if (x.jeu != g.id) toast("Ce code est pour un autre jeu") else { p.edit().putString("duelAmi_${g.id}", Double430.ecrire(x)).apply(); rebuildKeepScroll() } })))
    if (moi != null && lui != null) { val d = Double430.duel(moi, lui); val a = d.count { it.second < 0 }; val b = d.count { it.second > 0 }
        content.addView(card(title("${moi.nom} $a — $b ${lui.nom}"), texte(d.joinToString("\n") { (if (it.second < 0) "🏆 " else if (it.second > 0) "❌ " else "🤝 ") + it.first }, 15f, TEXT), body("Le plus petit nombre gagne."))) }
}
