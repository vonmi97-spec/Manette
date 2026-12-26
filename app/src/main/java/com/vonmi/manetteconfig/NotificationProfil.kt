package com.vonmi.manetteconfig

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings

// Notification du profil actif : à la connexion de la manette et à chaque changement de profil sur la manette, visible sur l'écran verrouillé.

internal const val CANAL_PROFIL = "profil2"
private const val ANCIEN_CANAL_PROFIL = "profil"
internal const val NOTIF_PROFIL_ID = 8

/** Notification de profil allumée (par défaut oui). */
internal fun MainActivity.notifProfilActif(): Boolean =
    getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("notifProfil", true)

/** Interrupteur des réglages : allume ou coupe la notification et le suivi du profil. */
internal fun MainActivity.reglerNotifProfil(on: Boolean) {
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putBoolean("notifProfil", on).apply()
    scuf.suivreProfil = scuf.ready
    if (on) demanderNotifs() else retirerNotifProfil()
    majMaintien()
}

/** Retire la notification de profil (manette déconnectée, appli fermée ou notification coupée). */
internal fun MainActivity.retirerNotifProfil() {
    notifProfil = null
    main.removeCallbacks(notifSecours)
    try { (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIF_PROFIL_ID) } catch (_: Throwable) { }
}

/** Demande une seule fois l'autorisation d'afficher des notifications (Android 13 et plus). */
internal fun MainActivity.demanderNotifs() {
    if (Build.VERSION.SDK_INT < 33) return
    val pf = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (pf.getBoolean("notifDemandee", false)) return
    if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
    pf.edit().putBoolean("notifDemandee", true).apply()
    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 44)
}

/**
 * Réponse de la manette à la lecture du profil actif (0x0D). Tant que le profil ne change pas, rien ne bouge.
 * Première lecture après la connexion : l'écran suit le profil actif, et la notification de connexion part.
 * Changement ensuite (bouton de profil de la manette) : le profil réglé par l'appli suit (3.445), la notification part.
 */
internal fun MainActivity.profilActifRecu(nouveau: Int) {
    val avant = scufActive
    if (avant == nouveau) return
    scufActive = nouveau
    val connexion = avant == null
    var dejaLu = false
    if (connexion) {
        // Pendant un réglage sur les 3 profils, le profil édité est géré par la séquence
        if (!jeuTousEnCours) { scufProfile = nouveau; readConfig(nouveau); dejaLu = true }
        refreshHeader()
        if (currentTab != 5) showTab(currentTab)
        connexionAttente()   // 13.2
        toucheL2Connexion()   // 5.32 ; 6.0 : tout de suite. Avant, au plus tôt 8 s après, et jamais si on jouait déjà
        planifierVerificationDemarrage()   // 3.519
    } else {
        // 3.445 : le profil réglé par l'appli (et ses changements automatiques) suit le profil choisi sur la manette ;
        // avant, l'appli continuait d'écrire sur l'ancien profil et la notification ne correspondait pas à ce qui changeait.
        if (!jeuTousEnCours) { scufProfile = nouveau; readConfig(nouveau); dejaLu = true }
        refreshHeader()
        if (currentTab != 5) showTab(currentTab) else scheduleRefresh()
    }
    avertirProfilCache(nouveau)   // 3.600
    if (!notifProfilActif()) return
    if (connexion) demanderNotifs()
    notifProfil = nouveau; notifAvant = avant; notifConnexion = connexion
    notifDepuis = System.currentTimeMillis()
    // Lecture seule des zones du profil pour décrire ce qu'il contient vraiment (déjà demandées par readConfig à la connexion)
    if (!dejaLu) for (side in 0..1) for (c in listOf(0x11, 0x15)) scuf.send(ScufProtocol.read(c, nouveau, side))
    main.removeCallbacks(notifSecours)
    main.postDelayed(notifSecours, 3000)
}

/** Appelé à chaque lecture de bloc : dès que les zones du profil attendu sont lues, la notification part. */
internal fun MainActivity.notifProfilVerifier() {
    val pr = notifProfil ?: return
    val toutes = listOf(0x11, 0x15).all { c -> (0..1).all { s -> blocFrais(c, pr, s) } }
    if (toutes) notifProfilEnvoyer()
}

/** Envoie la notification en attente avec ce qui a été lu ; ce qui n'a pas été relu depuis le changement n'y figure pas. */
internal fun MainActivity.notifProfilEnvoyer() {
    val pr = notifProfil ?: return
    notifProfil = null
    main.removeCallbacks(notifSecours)
    if (!scuf.ready) return
    notifierProfil(pr, notifConnexion, notifAvant)
}

/** Vrai si ce bloc a été lu sur la manette après le dernier changement de profil. */
private fun MainActivity.blocFrais(code: Int, pr: Int, side: Int): Boolean =
    (lectureMs[cfgKey(code, pr, side)] ?: 0L) >= notifDepuis

private fun MainActivity.octetPr(code: Int, pr: Int, side: Int, idx: Int): Int? {
    val p = cfg[cfgKey(code, pr, side)] ?: return null
    if (p.size < 3 || p[2].toInt() != 0) return null
    return p.getOrNull(3 + idx)?.toInt()?.and(0xFF)
}

/** Zone sur 16 bits d'un profil donné, comme l'affichent les curseurs de zones : poids fort puis poids faible. */
private fun MainActivity.zonePr(code: Int, pr: Int, side: Int, hi: Int): Int? {
    val h = octetPr(code, pr, side, hi) ?: return null
    val l = octetPr(code, pr, side, hi + 1) ?: return null
    return h * 256 + l
}

private fun MainActivity.ligneZones(titre: String, code: Int, pr: Int, gauche: String, droite: String): String? {
    fun cote(side: Int): String? {
        if (!blocFrais(code, pr, side)) return null
        val i = zonePr(code, pr, side, 0) ?: return null
        val e = zonePr(code, pr, side, 2) ?: return null
        return "zone intérieure $i %, extérieure $e %"
    }
    val g = cote(0); val d = cote(1)
    if (g == null && d == null) return null
    return "$titre — $gauche : ${g ?: "pas relu"} · $droite : ${d ?: "pas relu"}"
}

/** Nom du pack d'un jeu sur un profil, comme le choisit l'appli (à défaut, le pack par défaut du profil). */
private fun MainActivity.packNomPour(g: JeuReglage, pr: Int): String {
    val packs = packsDuJeu(g)
    val choix = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("packJeu_${pr}_${g.id}", null)
    val id = packRetenu(choix, packParDefaut(pr, g.id), packs.map { it.id })
    val pack = packs.firstOrNull { it.id == id }
    return if (pack == null) "aucun pack" else "pack ${pack.nom}"
}

/** Les jeux réglés par l'appli sur ce profil, avec leur pack. */
private fun MainActivity.jeuxDuProfil(pr: Int): List<String> =
    JEUX_REGLAGE.filter { jeuReglageActif(it, pr) }.map { "${it.nom} (${packNomPour(it, pr)})" }

/** Texte complet de la notification : ce que la manette a répondu et ce que l'appli a posé sur ce profil. */
internal fun MainActivity.descriptionProfil(pr: Int, avant: Int?): String {
    val l = mutableListOf<String>()
    if (avant != null && avant != pr) l.add("Passage du profil ${avant + 1} au profil ${pr + 1}.")
    ligneZones("Sticks", 0x11, pr, "gauche", "droit")?.let { l.add(it) }
    ligneZones("Gâchettes", 0x15, pr, "L2", "R2")?.let { l.add(it) }
    val jeux = jeuxDuProfil(pr)
    l.add(if (jeux.isEmpty()) "Aucun préréglage de jeu posé par l'appli sur ce profil." else "Posé par l'appli : " + jeux.joinToString(", ") + ".")
    return l.joinToString("\n")
}

/** Affiche la notification : visible sur l'écran verrouillé, sans son ni vibration, remplace la précédente. */
internal fun MainActivity.notifierProfil(pr: Int, connexion: Boolean, avant: Int?) {
    if (!notifProfilActif()) return
    try {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.areNotificationsEnabled()) return
        creerCanalProfil(nm)
        val ouvrir = PendingIntent.getActivity(
            this, 1,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val titre = if (connexion) "Manette connectée — profil ${pr + 1} actif" else "Profil ${pr + 1} actif"
        val jeux = jeuxDuProfil(pr)
        val court = if (jeux.isEmpty()) "Aucun préréglage de jeu posé par l'appli" else jeux.joinToString(", ")
        val n = Notification.Builder(this, CANAL_PROFIL)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(titre)
            .setContentText(court)
            .setStyle(Notification.BigTextStyle().bigText(descriptionProfil(pr, avant)))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(ouvrir)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIF_PROFIL_ID, n)
    } catch (e: Throwable) {
        onLog("⚠ notification du profil impossible : ${e.message}")
    }
}

/** Crée le canal de la notification : haute importance, sans son ni vibration, contenu visible sur l'écran verrouillé. L'ancien canal est supprimé, car le téléphone garde les réglages d'un canal une fois créé. */
internal fun MainActivity.creerCanalProfil(nm: NotificationManager) {
    try { nm.deleteNotificationChannel(ANCIEN_CANAL_PROFIL) } catch (_: Throwable) { }
    val canal = NotificationChannel(CANAL_PROFIL, "Profil de la manette", NotificationManager.IMPORTANCE_HIGH).apply {
        description = "Profil actif de la manette, à la connexion et à chaque changement de profil"
        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        enableVibration(false); enableLights(false); setSound(null, null); setShowBadge(false)
    }
    nm.createNotificationChannel(canal)
}

/** Ce que le téléphone a retenu du canal (il peut avoir changé l'importance ou l'écran verrouillé), pour comprendre une notification absente. */
internal fun MainActivity.etatCanalProfil(): String = try {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (!nm.areNotificationsEnabled()) "Les notifications de l'appli sont refusées dans les réglages du téléphone."
    else {
        val c = nm.getNotificationChannel(CANAL_PROFIL)
        if (c == null) "Le canal de la notification sera créé à la première notification (bouton Tester)."
        else {
            val imp = when (c.importance) {
                NotificationManager.IMPORTANCE_NONE -> "bloquée"
                NotificationManager.IMPORTANCE_MIN -> "minimale"
                NotificationManager.IMPORTANCE_LOW -> "basse (silencieuse)"
                NotificationManager.IMPORTANCE_DEFAULT -> "par défaut"
                NotificationManager.IMPORTANCE_HIGH -> "haute"
                else -> "très haute"
            }
            val ecran = when (c.lockscreenVisibility) {
                Notification.VISIBILITY_PUBLIC -> "contenu affiché"
                Notification.VISIBILITY_PRIVATE -> "contenu masqué"
                Notification.VISIBILITY_SECRET -> "rien affiché"
                else -> "selon les réglages du téléphone"
            }
            "État du canal d'après le téléphone : importance $imp, écran verrouillé : $ecran."
        }
    }
} catch (_: Throwable) { "" }

/** Ouvre les réglages du téléphone pour la notification du profil (écran verrouillé, importance), ou ceux de l'appli à défaut. */
internal fun MainActivity.ouvrirReglagesNotif() {
    try {
        creerCanalProfil(getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
        startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName).putExtra(Settings.EXTRA_CHANNEL_ID, CANAL_PROFIL))
    } catch (_: Throwable) {
        try { startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) }
        catch (_: Throwable) { toast("Impossible d'ouvrir les réglages du téléphone") }
    }
}

/** Envoie la notification du profil dans 5 secondes pour pouvoir verrouiller l'écran et la voir. */
internal fun MainActivity.testerNotifProfil() {
    if (!notifProfilActif()) { toast("Allume d'abord « Notifier le profil actif »"); return }
    toast("La notification arrive dans 5 secondes : verrouille l'écran")
    main.postDelayed({ notifierProfil(scufActive ?: scufProfile, false, null) }, 5000)
}


/**
 * Remet à jour la notification du profil actif sans attendre un changement de profil (3.448) : après un changement de pack ou un jeu appliqué,
 * elle montrait encore l'ancien pack, puisqu'elle ne partait qu'à la connexion et au changement de profil.
 */
internal fun MainActivity.rafraichirNotifProfil() {
    val pr = scufActive ?: return
    if (!notifProfilActif() || !scuf.ready) return
    notifierProfil(pr, false, null)
}
