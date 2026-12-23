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
import android.view.View

/*
 * 5.15 : le suivi en direct. Pendant une partie (sticks en main), l'appli relit les trophées du jeu toutes les 2 minutes sur le compte PlayStation et prévient quand quelque chose change :
 * trophée gagné, compteur presque fini, trophée ratable à faire avant la suite de l'histoire. Sony ne donne ni la quête en cours ni la carte : entre deux signaux, l'appli ne voit rien.
 */
/** [genre] : G gagné, R ratable qui presse, P presque fini, D début de partie, E essai. [trophee] : numéro à ouvrir. */
internal class AlerteTrophee(val genre: Char, val titre: String, val texte: String, val trophee: Int? = null)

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

    @Volatile var luA = 0L; var joueA = 0L; var jeuVu = ""
}

private const val CANAL_ALERTES = "trophees_direct"
private const val CANAL_DIRECT = "trophees_suivi"
private const val EXTRA_TROPHEE = "trophee"
private fun MainActivity.sdP() = getSharedPreferences("trophees", Context.MODE_PRIVATE)
internal fun MainActivity.suiviDirectActif() = sdP().getBoolean("direct", true)
private fun MainActivity.notificationsPermises(): Boolean = (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) && (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).areNotificationsEnabled()

private fun MainActivity.ouvrirVers(jeu: String, id: Int?, code: Int): PendingIntent = PendingIntent.getActivity(this, code, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(EXTRA_TROPHEE, "$jeu|${id ?: -1}"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
internal fun MainActivity.notifierTrophee(jeu: String, a: AlerteTrophee) { if (!suiviDirectActif()) return; try {
    val m = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager; m.createNotificationChannel(NotificationChannel(CANAL_ALERTES, "Trophées en direct", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); enableVibration(true); vibrationPattern = longArrayOf(0, 180, 120, 180) })
    val n = 570 + "GRPDE".indexOf(a.genre)
    m.notify(n, Notification.Builder(this, CANAL_ALERTES).setSmallIcon(android.R.drawable.star_on).setContentTitle(a.titre).setContentText(a.texte).setStyle(Notification.BigTextStyle().bigText(a.texte)).setContentIntent(ouvrirVers(jeu, a.trophee, n)).setAutoCancel(true).build())
    noterJournal("Suivi en direct", a.titre, a.texte.take(160), false) } catch (_: Throwable) { } }
/** La ligne discrète, tenue à jour pendant la partie ; elle disparaît seule quand on arrête de jouer. */
private fun MainActivity.ligneDirecte(jeu: String, l: List<Trophee>, p: Position?) { if (!suiviDirectActif()) return; try {
    val g = JEUX_REGLAGE.first { it.id == jeu }; val v = Trophees.aViser(jeu, l, p); val m = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager; m.createNotificationChannel(NotificationChannel(CANAL_DIRECT, "Suivi de la partie", NotificationManager.IMPORTANCE_LOW))
    val t = if (v == null) "Tout ce que je sais suivre est fait." else "À viser : ${SuiviDirect.nom(v)}" + (if (v.but > 1) " (${v.fait} sur ${v.but})" else "") + (prochaineEtape(jeu, v)?.let { "\n$it" } ?: "")
    m.notify(580, Notification.Builder(this, CANAL_DIRECT).setSmallIcon(android.R.drawable.star_off).setContentTitle("${g.emoji} ${g.nom} : ${l.count { it.acquis }} sur ${l.size}").setContentText(t.substringBefore("\n")).setStyle(Notification.BigTextStyle().bigText(t)).setContentIntent(ouvrirVers(jeu, v?.id, 580)).setOnlyAlertOnce(true).setTimeoutAfter(15 * 60_000L).build()) } catch (_: Throwable) { } }

/** Pendant le jeu (sticks en main), une fois par lecture : début de partie. */
internal fun MainActivity.suiviDebutPartie(jeu: String) { val d = SuiviDirect; val t = System.currentTimeMillis(); val nouveau = jeu != d.jeuVu || t - d.joueA > SuiviDirect.PAUSE_MS; d.joueA = t; if (!nouveau) return; d.jeuVu = jeu
    val l = lus(jeu) ?: return; val p = positionDe(jeu, l); SuiviDirect.debut(jeu, JEUX_REGLAGE.first { it.id == jeu }.nom, l, p)?.let { notifierTrophee(jeu, it) } }
/** Après chaque lecture réussie, sur le fil de l'interface. */
internal fun MainActivity.suiviApresLecture(jeu: String, avant: List<Trophee>, apres: List<Trophee>) { SuiviDirect.luA = System.currentTimeMillis(); val p = positionDe(jeu, apres); for (a in SuiviDirect.alertes(jeu, avant, apres, positionDe(jeu, avant), p)) notifierTrophee(jeu, a); ligneDirecte(jeu, apres, p) }

/** Ouvre le trophée touché dans la notification. */
internal fun MainActivity.tropheeDemandeDepuis(i: Intent?) { val s = i?.getStringExtra(EXTRA_TROPHEE) ?: return; i.removeExtra(EXTRA_TROPHEE); val jeu = s.substringBefore("|"); if (JEUX_REGLAGE.none { it.id == jeu }) return; Trophees.jeu = jeu; Trophees.ouvert = null
    val t = s.substringAfter("|").toIntOrNull()?.let { n -> tropheesDe(jeu).firstOrNull { it.id == n } }; if (t != null) ouvrirTrophee(t) else showTab(ONGLET_TROPHEES) }

internal fun MainActivity.carteSuiviDirect(jeu: String): View { val ok = notificationsPermises(); val v = arrayListOf<View>(title("🔔 Suivi en direct").apply { tag = "fixe" }, switchRow("Me prévenir pendant que je joue", suiviDirectActif()) { c -> sdP().edit().putBoolean("direct", c).apply(); if (!c) try { (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).let { m -> for (n in (570..574) + 580) m.cancel(n) } } catch (_: Throwable) { }; rebuildKeepScroll() })
    if (suiviDirectActif()) { v.add(body("Manette connectée, je relis tes trophées toutes les 2 minutes : gagné, presque fini, ou à faire avant la suite de l'histoire." + if (SuiviDirect.luA > 0) " Dernière lecture à ${java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE).format(java.util.Date(SuiviDirect.luA))}." else "").apply { maxLines = 7 })
        if (!ok) { v.add(texte("Les notifications sont bloquées sur le téléphone.", 15f, CouleursSections.ALERTE, true)); v.add(button("Les autoriser") { try { startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)) } catch (_: Throwable) { toast("Ouvre les réglages du téléphone, puis Notifications") } }) }
        else v.add(button("Essayer une notification") { val l = tropheesDe(jeu); val t = Trophees.aViser(jeu, l, positionDe(jeu, l)); notifierTrophee(jeu, AlerteTrophee('E', "🔔 Essai : je te préviendrai comme ça", t?.let { "À viser : ${SuiviDirect.nom(it)}. Touche pour voir comment." } ?: "Touche pour ouvrir tes trophées.", t?.id)) }) }
    return card(*v.toTypedArray()) }
