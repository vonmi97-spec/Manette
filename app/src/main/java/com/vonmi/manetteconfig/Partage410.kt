package com.vonmi.manetteconfig

import android.content.Context
import android.content.Intent
import android.view.View
import org.json.JSONObject

/*
 * 4.1 : partager le réglage d'un jeu. Le fichier ne contient que les choix du jeu (options, courbes sur mesure, vivacité), jamais d'octets destinés à la manette ni rien de personnel :
 * l'appli de l'ami refait le pack avec ces choix. À la réception, seuls les choix connus et valides sont gardés, et le réglage d'avant est mis de côté.
 */
internal const val DEMANDE_PARTAGE = 4815
internal const val DEMANDE_RECEVOIR = 4816
internal class ReglagePartage(val jeu: String, val version: Int, val choix: Map<String, Any>, val ignores: Int)

/** Choix d'un jeu qu'on accepte de partager : nom connu et valeur du bon type (fonction pure, testée). */
internal fun choixPartageable(k: String, v: Any?, jeu: String): Any? {
    if (!cleReglageJeu(k, jeu)) return null
    return when {
        k.startsWith("surMesure_") -> (v as? String)?.let { s ->
            if (BoutonsRapides.toutes(jeu).none { SurMesure.cleCourbe(it.cle) == k }) null else {
                val p = s.split(",").mapNotNull { e -> e.split(":").takeIf { it.size == 2 }?.let { (it[0].toIntOrNull() ?: return@mapNotNull null) to (it[1].toIntOrNull() ?: return@mapNotNull null) } }
                if (p.size == 11 && p.first() == 0 to 0 && p.last() == 100 to 100 && CurvePoints.clean(p) == p) s else null
            } }
        k.startsWith("vif_") -> (v as? Int)?.takeIf { it in -BoutonsRapides.MAX..BoutonsRapides.MAX && k.substringAfter(":") in listOf("0", "1") }
        k.startsWith("vifStick_") -> (v as? Int)?.takeIf { it in 0..1 }
        k.startsWith("orVivant_") -> (v as? String)?.takeIf { jeu in DepartOr.JEUX && OrVivant.valides(it) != null }
        k.startsWith("departOr_") -> (v as? Int)?.takeIf { it in 0..2 }
        k.startsWith("zoneJeu_") -> (v as? Int)?.takeIf { it in 0..100 }
        else -> v as? Boolean
    }
}

internal fun ecrirePartage(jeu: String, version: Int, tous: Map<String, *>): String {
    val c = JSONObject()
    for ((k, v) in tous.toSortedMap()) when (val x = choixPartageable(k, v, jeu)) { is Boolean -> c.put(k, "b$x"); is Int -> c.put(k, "i$x"); is String -> c.put(k, "s$x") }
    return JSONObject().put("manetteConfig", 1).put("version", version).put("jeu", jeu).put("choix", c).toString()
}

/** Réglage reçu, ou null si ce n'en est pas un (fonction pure, testée). */
internal fun lirePartage(t: String): ReglagePartage? = try {
    if (t.length > 20_000) null else {
        val o = JSONObject(t.trim()); val jeu = o.getString("jeu")
        if (o.getInt("manetteConfig") != 1 || JEUX_REGLAGE.none { it.id == jeu }) null else {
            val c = o.getJSONObject("choix"); val m = LinkedHashMap<String, Any>(); var n = 0
            for (k in c.keys()) { val s = c.getString(k); val b: Any? = when (s.firstOrNull()) { 'b' -> when (s) { "btrue" -> true; "bfalse" -> false; else -> null }; 'i' -> s.substring(1).toIntOrNull(); 's' -> s.substring(1); else -> null }
                val x = choixPartageable(k, b, jeu); if (x == null) n++ else m[k] = x }
            ReglagePartage(jeu, o.getInt("version"), m, n)
        }
    }
} catch (_: Throwable) { null }

private fun MainActivity.versionAppli(): Int = packageManager.getPackageInfo(packageName, 0).longVersionCode.toInt()
private fun MainActivity.textePartage(g: JeuReglage) = ecrirePartage(g.id, versionAppli(), getSharedPreferences("etat", Context.MODE_PRIVATE).all)

private var jeuAPartager: String? = null
internal fun MainActivity.enregistrerPartage(g: JeuReglage) {
    jeuAPartager = g.id
    try { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "application/json"; putExtra(Intent.EXTRA_TITLE, "reglage-${g.id}.json") }, DEMANDE_PARTAGE) }
    catch (_: Throwable) { toast("Enregistrement impossible sur ce téléphone") }
}
internal fun MainActivity.partageVers(uri: android.net.Uri) {
    val g = JEUX_REGLAGE.firstOrNull { it.id == jeuAPartager } ?: run { toast("Recommence : le jeu à partager a été oublié"); return }
    try { contentResolver.openOutputStream(uri)?.use { it.write(textePartage(g).toByteArray(Charsets.UTF_8)) } ?: throw IllegalStateException(); toast("Réglage enregistré : envoie ce fichier à qui tu veux") } catch (_: Throwable) { toast("Le fichier n'a pas pu être écrit") }
}
internal fun MainActivity.envoyerPartage(g: JeuReglage) {
    try { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, "Réglage ${g.nom}"); putExtra(Intent.EXTRA_TEXT, textePartage(g)) }, "Envoyer le réglage")) } catch (_: Throwable) { toast("Envoi impossible sur ce téléphone") }
}
internal fun MainActivity.choisirPartage() {
    try { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "*/*" }, DEMANDE_RECEVOIR) } catch (_: Throwable) { toast("Ouverture impossible sur ce téléphone") }
}
internal fun MainActivity.partageDepuis(uri: android.net.Uri) {
    val t = try { contentResolver.openInputStream(uri)?.use { f -> val b = ByteArray(20_001); var n = 0; while (n < b.size) { val k = f.read(b, n, b.size - n); if (k < 0) break; n += k }; String(b, 0, n, Charsets.UTF_8) } } catch (_: Throwable) { null }
    // Le retour du sélecteur arrive avant le retour à l'écran : la fenêtre attend un peu
    main.postDelayed({ proposerPartage(t) }, 400L)
}
internal fun MainActivity.collerPartage() {
    val t = (getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
    proposerPartage(t)
}

private fun MainActivity.proposerPartage(t: String?) {
    val r = t?.let { lirePartage(it) } ?: run { toast("Ce n'est pas un réglage de Manette Config"); return }
    val g = JEUX_REGLAGE.first { it.id == r.jeu }
    dialogue().setTitle("Recevoir le réglage ${g.nom} ?")
        .setMessage("${r.choix.size} choix : options du jeu, courbes sur mesure et vivacité. Tes choix actuels pour ce jeu sont mis de côté, tu pourras y revenir." +
            (if (r.version > versionAppli()) "\n\nIl vient d'une appli plus récente que la tienne : mets-la à jour pour tout recevoir." else "") + (if (r.ignores > 0) "\n\n${r.ignores} élément(s) inconnu(s) seront ignorés." else ""))
        .setPositiveButton("Recevoir") { _, _ -> appliquerPartage(g, r, garder = true) }.setNegativeButton("Annuler", null).show()
}

private fun MainActivity.appliquerPartage(g: JeuReglage, r: ReglagePartage, garder: Boolean) {
    val actif = jeuReglageActif(g, 0)
    if (actif && !scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (jeuTousEnCours || bancActif || etapesEcriture > 0) { toast("Patiente : un jeu est en train de se régler"); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val avant = textePartage(g); val ed = p.edit()
    for (k in p.all.keys) if (cleReglageJeu(k, g.id)) ed.remove(k)
    for ((k, v) in r.choix) when (v) { is Boolean -> ed.putBoolean(k, v); is Int -> ed.putInt(k, v); is String -> ed.putString(k, v) }
    if (garder) ed.putString("partageAvant_${g.id}", avant) else ed.remove("partageAvant_${g.id}")
    ed.apply(); lireEtatF1(); oublierTramesPretes(); SurMesure.cacheA = 0L
    noterJournal("Partage", if (garder) "réglage reçu" else "retour à mon réglage", "${g.nom} : ${r.choix.size} choix", false)
    if (actif) jeuReglageAvecPack(g, packChoisi(g))
    majBoutonsRapides(); toast(if (actif) "${g.nom} : réglage mis en place" else "${g.nom} : réglage reçu, active le jeu pour l'utiliser"); rebuildKeepScroll()
}

internal fun MainActivity.partageVues(g: JeuReglage): List<View> {
    val v = arrayListOf<View>(twoButtons("📤 Envoyer", { envoyerPartage(g) }, "💾 En fichier", { enregistrerPartage(g) }))
    getSharedPreferences("etat", Context.MODE_PRIVATE).getString("partageAvant_${g.id}", null)?.let { lirePartage(it) }?.let { r -> v.add(button("Revenir à mon réglage d'avant") { appliquerPartage(g, r, garder = false) }) }
    return v
}
internal fun MainActivity.carteRecevoir(): View = card(title("📥 Recevoir un réglage"),
    body("Un ami t'a envoyé son réglage d'un jeu : ouvre le fichier, ou copie le texte reçu puis touche « Coller »."), twoButtons("Ouvrir le fichier", { choisirPartage() }, "Coller", { collerPartage() }))
