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
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout

/*
 * 5.15 : le suivi en direct. Pendant une partie (sticks en main), l'appli relit les trophées du jeu toutes les 2 minutes sur le compte PlayStation et prévient quand quelque chose change :
 * trophée gagné, compteur presque fini, trophée ratable à faire avant la suite de l'histoire. Sony ne donne ni la quête en cours ni la carte : entre deux signaux, l'appli ne voit rien.
 */
/** [genre] : G gagné, R ratable qui presse, P presque fini, D début de partie, Q quêtes secondaires, S scan, M match déguisé, H SOS, E essai. [trophee] : numéro à ouvrir. */
internal class AlerteTrophee(val genre: Char, val titre: String, val texte: String, val trophee: Int? = null, val liens: List<Pair<String, String>> = emptyList())

internal object SuiviDirect {
    const val PERIODE_MS = 120_000L
    /** Partie reprise après ce temps sans jouer : un nouveau point de départ. */
    const val PAUSE_MS = 45 * 60_000L
    fun nom(t: Trophee) = if (t.cache && !t.acquis) "un trophée caché" else t.nom
    private fun noms(l: List<Trophee>, n: Int) = l.take(n).joinToString(", ") { nom(it) } + if (l.size > n) " et ${l.size - n} de plus" else ""
    /** Ce compteur vient-il de passer un cap : la moitié, 80 %, ou plus que 3, 2, 1 ? (fonction pure, testée) */
    fun cap(avant: Int, apres: Int, but: Int): Boolean { if (but < 2 || apres <= avant || apres >= but) return false; if (but - apres <= 3 && but > 4) return true; return listOf(50, 80).any { avant * 100 < but * it && apres * 100 >= but * it } }
    private fun presse(jeu: String, p: Position?): Pair<List<Trophee>, String?> { val s = p?.let { JALONS[jeu]?.getOrNull(it.pos + 1) } ?: return emptyList<Trophee>() to null; return p.avant.filter { it.second === s }.map { it.first } to s.alerte }
    /** Ce qui mérite de prévenir entre deux lectures (fonction pure, testée). */
    fun alertes(jeu: String, avant: List<Trophee>, apres: List<Trophee>, pAvant: Position?, pApres: Position?): List<AlerteTrophee> {
        val r = ArrayList<AlerteTrophee>(); val vieux = avant.associateBy { it.id }; val neufs = apres.filter { it.acquis && vieux[it.id]?.acquis == false }; val vise = Trophees.aViser(jeu, apres, pApres)
        if (neufs.isNotEmpty()) r.add(AlerteTrophee('G', if (neufs.size == 1) "🏆 Trophée gagné : ${neufs[0].nom}" else "🏆 ${neufs.size} trophées gagnés", (if (neufs.size == 1) "" else noms(neufs, 3) + ". ") + "${apres.count { it.acquis }} sur ${apres.size}." + (vise?.let { " Ensuite : ${nom(it)}." } ?: ""), (vise ?: neufs[0]).id))
        if (pAvant != null && pApres != null && pApres.pos > pAvant.pos) { val (l, alerte) = presse(jeu, pApres); if (l.isNotEmpty() || alerte != null) r.add(AlerteTrophee('R', "⚠️ Avant de continuer l'histoire", listOfNotNull(if (l.isEmpty()) null else "À finir : ${noms(l, 4)}.", alerte).joinToString(" "), l.firstOrNull()?.id)) }
        val pres = apres.filter { t -> !t.acquis && vieux[t.id]?.let { cap(it.fait, t.fait, t.but) } == true }.sortedBy { (it.but - it.fait).toFloat() / it.but }
        if (pres.isNotEmpty()) r.add(AlerteTrophee('P', "⏳ ${nom(pres[0]).replaceFirstChar { it.uppercase() }} : ${pres[0].fait} sur ${pres[0].but}", "Plus que ${pres[0].but - pres[0].fait}." + if (pres.size > 1) " Aussi : " + pres.drop(1).take(2).joinToString(", ") { "${nom(it)} (${it.fait} sur ${it.but})" } + "." else "", pres[0].id))
        return r
    }
    /** Au début d'une partie : où j'en suis, quoi viser, à quoi faire attention (fonction pure, testée). */
    fun debut(jeu: String, nomJeu: String, l: List<Trophee>, p: Position?): AlerteTrophee? { val v = Trophees.aViser(jeu, l, p); val (pr, alerte) = presse(jeu, p); if (v == null && pr.isEmpty()) return null; val ou = p?.let { JALONS[jeu]?.getOrNull(it.pos)?.nom }
        return AlerteTrophee('D', "🎯 $nomJeu : ${l.count { it.acquis }} trophées sur ${l.size}", listOfNotNull(ou?.let { "Tu en es à : $it." }, v?.let { "À viser : ${nom(it)}." }, if (pr.isEmpty()) null else "⚠️ Avant la suite de l'histoire : ${noms(pr, 3)}.", alerte).joinToString(" "), v?.id) }

    /** Ce que le téléphone a fait de la notification (fonction pure, testée). */
    fun verdict(permis: Boolean, importance: Int, presente: Boolean): String = if (!permis) "❌ Le téléphone bloque les notifications de l'appli." else if (importance == 0) "❌ Cette notification est coupée dans les réglages du téléphone." else if (presente) "✅ Le téléphone l'a reçue : glisse le doigt depuis le haut de l'écran pour la voir." else "⚠️ Le téléphone ne la montre pas. Vérifie ses réglages avec le bouton ci-dessous."
    /** Rappel des quêtes secondaires ouvertes ([chapitre] 0 : inconnu) ; null s'il n'y a rien (fonction pure, testée). */
    fun quetes(l: List<Quete>, faites: Set<String>, chapitre: Int): AlerteTrophee? { val r = l.filter { it.cle !in faites && (chapitre == 0 || it.chapitre <= chapitre) }; if (r.isEmpty()) return null; val presse = r.filter { it.ratable }; val m = (presse + r).distinctBy { it.cle }.take(3)
        return AlerteTrophee('Q', "📜 ${r.size} quête${if (r.size > 1) "s" else ""} secondaire${if (r.size > 1) "s" else ""} à faire", (if (presse.isEmpty()) "Par exemple : " else "⚠️ À temps : ") + (if (presse.isEmpty()) m else presse.take(3)).joinToString(", ") { it.nom } + ". Coche celles que tu as finies.") }

    @Volatile var luA = 0L; var etat = ""; var bandeau: View? = null; var joueA = 0L; var jeuVu = ""
}

private const val CANAL_ALERTES = "trophees_alertes"
private const val OUVRIR_QUETES = -2
private const val CANAL_DIRECT = "trophees_suivi"
private const val EXTRA_TROPHEE = "trophee"
private fun MainActivity.sdP() = getSharedPreferences("trophees", Context.MODE_PRIVATE)
internal fun MainActivity.suiviDirectActif() = sdP().getBoolean("direct", true)
private fun MainActivity.notificationsPermises(): Boolean = (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) && (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).areNotificationsEnabled()

private fun MainActivity.ouvrirVers(jeu: String, id: Int?, code: Int): PendingIntent = PendingIntent.getActivity(this, code, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(EXTRA_TROPHEE, "$jeu|${id ?: -1}"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
/**
 * 5.18 : prévenir pour de vrai. Xiaomi coupe d'office le son et la bannière des nouvelles notifications, et une appli ne peut pas les rallumer : la notification part toujours, mais l'appli vibre et sonne elle-même,
 * et montre sa propre bannière quand elle est à l'écran. Ce que le téléphone a fait est vérifié et affiché.
 */
internal fun MainActivity.notifierTrophee(jeu: String, a: AlerteTrophee) { if (!suiviDirectActif()) return
    val m = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager; val n = 570 + "GRPDEQSMH".indexOf(a.genre)
    try {
        for (vieux in listOf("trophees", "trophees_direct")) try { m.deleteNotificationChannel(vieux) } catch (_: Throwable) { }
        m.createNotificationChannel(NotificationChannel(CANAL_ALERTES, "Trophées et quêtes", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); enableVibration(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC })
        m.notify(n, Notification.Builder(this, CANAL_ALERTES).setSmallIcon(android.R.drawable.star_on).setColor(couleurDuJeu(jeu)).setColorized(true).setLargeIcon(pastilleJeu(jeu)).setContentTitle(a.titre).setContentText(a.texte).setStyle(Notification.BigTextStyle().bigText(a.texte)).setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_REMINDER).setContentIntent(ouvrirVers(jeu, if (a.genre in "QSH") OUVRIR_QUETES else a.trophee, n)).setAutoCancel(true)
            .apply { a.liens.forEachIndexed { i, (nom, u) -> addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, nom, PendingIntent.getActivity(this@notifierTrophee, n * 10 + i, lienCarte(u), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()) } }.build())
        SuiviDirect.etat = ""; main.postDelayed({ SuiviDirect.etat = try { SuiviDirect.verdict(notificationsPermises(), m.getNotificationChannel(CANAL_ALERTES)?.importance ?: -1, m.activeNotifications.any { it.id == n }) } catch (e: Throwable) { "Je n'ai pas pu vérifier (${e.javaClass.simpleName})." }; noterJournal("Suivi en direct", "téléphone", SuiviDirect.etat.take(160), false); if (a.genre == 'E' && (currentTab == ONGLET_TROPHEES || currentTab == ONGLET_QUETES)) rebuildKeepScroll() }, 1200L)
    } catch (e: Throwable) { SuiviDirect.etat = "❌ Le téléphone a refusé la notification (${e.javaClass.simpleName})." }
    try { signaler() } catch (_: Throwable) { }; try { if (auPremierPlan) banniere(jeu, a) } catch (_: Throwable) { }
    noterJournal("Suivi en direct", a.titre, a.texte.take(160), false) }
/** Vibration et son faits par l'appli, sans dépendre des réglages du canal. */
private fun MainActivity.signaler() {
    @Suppress("DEPRECATION") val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator; val e = VibrationEffect.createWaveform(longArrayOf(0, 180, 120, 180), -1)
    if (Build.VERSION.SDK_INT >= 33) v.vibrate(e, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_NOTIFICATION)) else @Suppress("DEPRECATION") v.vibrate(e, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
    if (sdP().getBoolean("directSon", true)) RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play()
}
/** Bannière de l'appli, en haut de son écran, pendant 8 secondes. */
private fun MainActivity.banniere(jeu: String, a: AlerteTrophee) { SuiviDirect.bandeau?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }
    val b = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; val encre = texteSur(couleurDuJeu(jeu)); background = rounded(couleurDuJeu(jeu), dp(14).toFloat()); setPadding(dp(16), dp(12), dp(16), dp(12)); elevation = dp(8).toFloat(); addView(texte(a.titre, 16f, encre, true)); addView(texte(a.texte, 14f, encre).apply { maxLines = 4 }) }
    fun fermer() { (b.parent as? android.view.ViewGroup)?.removeView(b); if (SuiviDirect.bandeau === b) SuiviDirect.bandeau = null }
    b.setOnClickListener { fermer(); ouvrirAlerte(jeu, if (a.genre in "QSH") OUVRIR_QUETES else a.trophee ?: -1) }; SuiviDirect.bandeau = b
    addContentView(b, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP).apply { setMargins(dp(12), dp(36), dp(12), 0) }); main.postDelayed({ fermer() }, 8000L) }
/** La ligne discrète, tenue à jour pendant la partie ; elle disparaît seule quand on arrête de jouer. */
private fun MainActivity.ligneDirecte(jeu: String, l: List<Trophee>, p: Position?) { if (!suiviDirectActif()) return; try {
    val g = JEUX_REGLAGE.first { it.id == jeu }; val v = Trophees.aViser(jeu, l, p); val m = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager; m.createNotificationChannel(NotificationChannel(CANAL_DIRECT, "Suivi de la partie", NotificationManager.IMPORTANCE_LOW))
    val t = if (v == null) "Tout ce que je sais suivre est fait." else "À viser : ${SuiviDirect.nom(v)}" + (if (v.but > 1) " (${v.fait} sur ${v.but})" else "") + (prochaineEtape(jeu, v)?.let { "\n$it" } ?: "")
    m.notify(580, Notification.Builder(this, CANAL_DIRECT).setSmallIcon(android.R.drawable.star_off).setColor(couleurDuJeu(jeu)).setColorized(true).setLargeIcon(pastilleJeu(jeu)).setContentTitle("${g.emoji} ${g.nom} : ${l.count { it.acquis }} sur ${l.size}").setContentText(t.substringBefore("\n")).setStyle(Notification.BigTextStyle().bigText(t)).setContentIntent(ouvrirVers(jeu, v?.id, 580)).setOnlyAlertOnce(true).setTimeoutAfter(15 * 60_000L).build()) } catch (_: Throwable) { } }

/** Pendant le jeu (sticks en main), une fois par lecture : début de partie. */
internal fun MainActivity.suiviDebutPartie(jeu: String) { val d = SuiviDirect; val t = System.currentTimeMillis(); val nouveau = jeu != d.jeuVu || t - d.joueA > SuiviDirect.PAUSE_MS; d.joueA = t; if (!nouveau) return; d.jeuVu = jeu
    val l = lus(jeu) ?: return; val p = positionDe(jeu, l); alerteMatch(jeu, l, true)?.let { notifierTrophee(jeu, it); return }   // 5.23 : une seule consigne
    SuiviDirect.debut(jeu, JEUX_REGLAGE.first { it.id == jeu }.nom, l, p)?.let { notifierTrophee(jeu, it) }; alerteQuetes(jeu)?.let { q -> main.postDelayed({ notifierTrophee(jeu, q) }, 12_000L) } }   // 5.18 : après la première, pour les laisser lire
/** Après chaque lecture réussie, sur le fil de l'interface. */
internal fun MainActivity.suiviApresLecture(jeu: String, avant: List<Trophee>, apres: List<Trophee>) { SuiviDirect.luA = System.currentTimeMillis(); val p = positionDe(jeu, apres); for (a in SuiviDirect.alertes(jeu, avant, apres, positionDe(jeu, avant), p)) notifierTrophee(jeu, a); try { suiteMatch(jeu, avant, apres) } catch (_: Throwable) { }; try { cocherLieuxSeuls(jeu, avant, apres) } catch (_: Throwable) { }; ligneDirecte(jeu, apres, p) }

/** Quêtes secondaires : une alerte par partie, avec celles à faire à temps d'abord. */
internal fun MainActivity.alerteQuetes(jeu: String): AlerteTrophee? { if (jeu !in Quetes.JEUX) return null; val chapitre = if (jeu == "dav") (positionDe(jeu, tropheesDe(jeu))?.pos ?: return null) + 2 else 0; return SuiviDirect.quetes(quetesUtiles(jeu), quetesFaites(jeu), chapitre) }

private fun MainActivity.ouvrirAlerte(jeu: String, id: Int) { if (JEUX_REGLAGE.none { it.id == jeu }) return; if (id == OUVRIR_QUETES) { ouvrirQuetes(jeu); return }; Trophees.jeu = jeu; Trophees.ouvert = null; val t = tropheesDe(jeu).firstOrNull { it.id == id }; if (t != null) ouvrirTrophee(t) else showTab(ONGLET_TROPHEES) }
/** Ouvre ce qui est touché dans la notification. */
internal fun MainActivity.tropheeDemandeDepuis(i: Intent?) { val s = i?.getStringExtra(EXTRA_TROPHEE) ?: return; i.removeExtra(EXTRA_TROPHEE); ouvrirAlerte(s.substringBefore("|"), s.substringAfter("|").toIntOrNull() ?: -1) }

private fun MainActivity.reglagesNotification() { try { startActivity(Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName).putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, CANAL_ALERTES)) } catch (_: Throwable) { try { startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)) } catch (_: Throwable) { toast("Ouvre les réglages du téléphone, puis Notifications") } } }
/** Essai : l'alerte des trophées ou celle des quêtes. */
private fun MainActivity.essaiAlerte(jeu: String, quetes: Boolean) { if (quetes) alerteQuetes(jeu)?.let { notifierTrophee(jeu, AlerteTrophee('Q', it.titre, it.texte)); return } ; val l = tropheesDe(jeu); val t = Trophees.aViser(jeu, l, positionDe(jeu, l)); notifierTrophee(jeu, AlerteTrophee('E', "🔔 Essai : je te préviendrai comme ça", t?.let { "À viser : ${SuiviDirect.nom(it)}. Touche pour voir comment." } ?: "Touche pour ouvrir tes trophées.", t?.id)) }

/** Réglages du suivi ; [quetes] : version de l'écran des quêtes. */
internal fun MainActivity.carteSuiviDirect(jeu: String, quetes: Boolean = false): View { val ok = notificationsPermises(); val v = arrayListOf<View>(title("🔔 Suivi en direct").apply { tag = "fixe" }, switchRow("Me prévenir pendant que je joue", suiviDirectActif()) { c -> sdP().edit().putBoolean("direct", c).apply(); if (!c) try { (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).let { m -> for (n in (570..578) + 580) m.cancel(n) } } catch (_: Throwable) { }; rebuildKeepScroll() })
    if (suiviDirectActif()) { v.add(body("Manette connectée, je relis tes trophées toutes les 2 minutes : gagné, presque fini, ou à faire avant la suite de l'histoire." + if (SuiviDirect.luA > 0) " Dernière lecture à ${java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE).format(java.util.Date(SuiviDirect.luA))}." else "").apply { maxLines = 7 })
        if (!ok) { v.add(texte("Les notifications sont bloquées sur le téléphone.", 15f, CouleursSections.ALERTE, true)); v.add(button("Les autoriser") { try { startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)) } catch (_: Throwable) { toast("Ouvre les réglages du téléphone, puis Notifications") } }) }
        v.add(switchRow("Avec un son", sdP().getBoolean("directSon", true)) { c -> sdP().edit().putBoolean("directSon", c).apply() })
        v.add(button("Essayer maintenant") { essaiAlerte(jeu, quetes) }); v.add(button("Essayer dans 5 secondes") { toast("Quitte l'appli : elle arrive dans 5 secondes"); main.postDelayed({ essaiAlerte(jeu, quetes) }, 5000L) })
        if (SuiviDirect.etat.isNotEmpty()) v.add(texte(SuiviDirect.etat, 15f, ACCENT, true)); v.add(button("Afficher en haut de l'écran (réglage du Xiaomi)") { reglagesNotification() }); v.add(body("Sur un Xiaomi, la bannière est coupée d'office : dans la page qui s'ouvre, allume « Notifications flottantes » et « Écran verrouillé ». Les mots peuvent changer un peu.").apply { maxLines = 6 }) }
    return card(*v.toTypedArray()) }
