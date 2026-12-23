package com.vonmi.manetteconfig

import android.app.ActivityManager
import android.content.Context
import android.view.View

/*
 * 5.12 : les règles de confidentialité, écrites dans l'appli. Chaque règle décrit ce que le code fait vraiment : changer l'un oblige à changer l'autre (tests : adresses contactées, sauvegarde Google).
 */
internal const val ONGLET_CONFIDENTIALITE = 27

internal val REGLES_CONFIDENTIALITE: List<Pair<String, String>> = listOf(
    "🌐 Internet : Sony, et les mises à jour" to "L'appli ne contacte que ton compte PlayStation et le stockage où Sony range tes captures, et seulement si tu as relié ton compte. Elle demande aussi à GitHub s'il y a une nouvelle version : GitHub voit ton adresse Internet, comme tout site, mais ni ton nom, ni ton téléphone, ni tes jeux. Tu peux couper cette recherche dans Avancé. Pas de publicité, pas de statistiques, pas de serveur caché. Le bouton « carte » des coffres ouvre la page d'un guide dans ton navigateur : l'appli ne lui envoie rien. Les boutons « Soluce » et « Images » du SOS y lancent une recherche Google avec le nom du jeu et de la quête, seulement si tu les touches.",
    "🔑 Ton mot de passe n'est jamais demandé" to "Le jeton que tu copies sert une fois et n'est pas gardé. L'accès donné par Sony reste dans l'espace privé de l'appli. Il n'entre dans aucune sauvegarde.",
    "👀 Ton compte est seulement lu" to "L'appli lit tes jeux, ton temps de jeu, tes trophées, le jeu lancé et, si le scan est allumé, les captures de tes jeux d'aventure. Elle ne change rien sur ton compte.",
    "📷 Tes photos restent ici" to "Une photo ou une vidéo du jeu est lue sur le téléphone, puis sa copie est effacée. Pareil pour une capture de la PS5. L'original n'est pas touché.",
    "🎥 La caméra, seulement quand tu la lances" to "Elle sert aux essais du Labo. Seul l'arbitre des tirs garde des images, et tu peux les effacer.",
    "📤 Rien ne part sans toi" to "Journal, enregistrement, sauvegarde ou réglage : c'est toi qui les partages, et tu choisis avec qui.",
    "☁️ La sauvegarde Google" to "Si elle est active sur ton téléphone, elle contient seulement tes réglages et ce que l'appli a appris de tes gestes. Pas tes parties enregistrées, ni tes images, ni ton compte PlayStation, ni tes trophées.")

/** Ce que « Oublier le compte » efface dans le fichier des trophées : tout ce qui vient de Sony, pas ce que le joueur a coché (fonction pure, testée). */
internal fun vientDeSony(cle: String): Boolean = cle.startsWith("l_") || cle.startsWith("t_") || cle.startsWith("pb_") || cle in setOf("lu", "psnJeux", "psnJeuxA", "capVues")

internal fun MainActivity.oublierCompte() {
    getSharedPreferences("psn", Context.MODE_PRIVATE).edit().clear().commit()   // d'abord l'accès : une lecture en cours ne garde plus rien
    val p = getSharedPreferences("trophees", Context.MODE_PRIVATE); val e = p.edit(); for (k in p.all.keys.filter { vientDeSony(it) }) e.remove(k); e.commit()
    JeuxPsn.ouvert = null; JeuxPsn.liste = null; JeuxPsn.memoire = null; JeuxPsn.message = ""; Trophees.ouvert = null; Trophees.message = ""; PsnPresence.etatLien = ""
    SondeJeu.titre = null; SondeJeu.dernier = null; SondeJeu.lectureMs = 0L; SondeJeu.expire = false; majMaintien(); noterJournal("Compte PlayStation", "oublié", "accès, jeux et trophées effacés", false); toast("Compte oublié"); rebuildKeepScroll()
}
/** Parties enregistrées, journal, statistiques et images : les réglages restent. */
internal fun MainActivity.effacerParties() {
    scuf.effacerMesures(); journalAuto.clear(); journalExport.clear(); effacerEnregistrement(); effacerStatsAuto()
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().remove("tirsVus").apply(); java.io.File(filesDir, "tirs").deleteRecursively(); cacheDir.listFiles()?.filter { it.name.startsWith("photo_jeu") }?.forEach { it.delete() }; getSharedPreferences("crash", Context.MODE_PRIVATE).edit().clear().apply()
}
private fun MainActivity.demanderEffacerParties() { dialogue().setTitle("Effacer mes parties ?").setMessage("Les parties enregistrées, le journal, les statistiques et les images de l'arbitre des tirs seront effacés. Tes réglages, tes techniques cochées et tes trophées restent.\n\nC'est définitif.").setPositiveButton("Effacer") { _, _ -> effacerParties(); toast("Parties effacées"); rebuildKeepScroll() }.setNegativeButton("Annuler", null).show() }
private fun MainActivity.demanderToutEffacer() {
    dialogue().setTitle("Tout effacer ?").setMessage("L'appli redeviendra comme neuve : réglages, packs, apprentissages, techniques cochées, parties et compte PlayStation. Les réglages déjà dans la manette ne changent pas.\n\nFais une sauvegarde avant si tu veux pouvoir revenir.")
        .setPositiveButton("Continuer") { _, _ -> dialogue().setTitle("Vraiment tout effacer ?").setMessage("C'est définitif. L'appli va se fermer.").setPositiveButton("Tout effacer") { _, _ ->
            val ok = try { (getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).clearApplicationUserData() } catch (_: Throwable) { false }
            if (!ok) dialogue().setTitle("Effacement refusé").setMessage("Le téléphone a refusé. Passe par ses réglages : Applications, Manette Config, Stockage, puis Effacer les données.").setPositiveButton("OK", null).show()
        }.setNegativeButton("Annuler", null).show() }
        .setNeutralButton("Sauvegarder d'abord") { _, _ -> demanderSauvegarde() }.setNegativeButton("Annuler", null).show()
}

internal fun MainActivity.buildConfidentialite() {
    val v = arrayListOf<View>(title("🔒 Tes données, mes règles").apply { tag = "fixe" }); for ((t, d) in REGLES_CONFIDENTIALITE) { v.add(texte(t, 16f, TEXT, true).apply { setPadding(0, dp(12), 0, dp(2)) }); v.add(body(d).apply { maxLines = 8 }) }; content.addView(card(*v.toTypedArray()))
    val images = java.io.File(filesDir, "tirs").listFiles()?.size ?: 0; val jeux = jeuxPsn().size; val relie = jetonsGardes() != null
    content.addView(card(title("📦 Ce qui est gardé ici").apply { tag = "fixe" }, body(listOf(texteEnregistrementActuel(), "Images de l'arbitre des tirs : ${if (images == 0) "aucune" else "$images"}", "Compte PlayStation : ${if (relie) "relié" else "non relié"}" + if (jeux > 0) ", $jeux jeux lus" else "").joinToString("\n")).apply { maxLines = 8 },
        *(if (relie || jeux > 0) arrayOf<View>(button("Oublier mon compte PlayStation") { demanderOublier() }) else emptyArray()), button("Effacer mes parties") { demanderEffacerParties() }, button("Tout effacer") { demanderToutEffacer() }))
    content.addView(card(title("⚠️ De ton côté").apply { tag = "fixe" }, body("Le jeton PlayStation ouvre ton compte : ne le montre à personne. Avant d'envoyer une photo, regarde ce qu'il y a autour de la télé : une capture de la PS5 est plus sûre.").apply { maxLines = 8 }))
}
internal fun MainActivity.demanderOublier() { dialogue().setTitle("Oublier le compte ?").setMessage("L'accès, les jeux et les trophées lus chez Sony seront effacés de l'appli. Tes étapes cochées et ta position dans les jeux restent. Rien ne change sur ton compte.").setPositiveButton("Oublier") { _, _ -> oublierCompte() }.setNegativeButton("Annuler", null).show() }
