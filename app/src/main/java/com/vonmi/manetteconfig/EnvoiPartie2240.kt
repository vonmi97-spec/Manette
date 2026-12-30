package com.vonmi.manetteconfig

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import android.os.PowerManager
import java.io.File

/**
 * 22.4 : un seul bouton pour tout envoyer. Le fichier contient le journal et seulement ce qui a été joué depuis le dernier envoi ; « Tout l'enregistrement » reste dans les autres actions.
 * Un envoi refait dans la demi-heure reprend le même début : si le premier a été annulé, rien n'est perdu.
 */
internal object EnvoiPartie { const val REPRISE_MS = 30 * 60_000L; var enCours = false; val NOM = Regex("partie-manette-[0-9-]{1,20}\\.zip")
    /** Début de l'envoi (heure du téléphone) et repère à garder ; null : tout envoyer (fonction pure, testée). */
    fun depuis(dernierEnvoi: Long, dernierDebut: Long, maintenant: Long): Long? = if (dernierEnvoi == 0L || dernierEnvoi > maintenant) null else if (maintenant - dernierEnvoi < REPRISE_MS) dernierDebut.takeIf { it > 0L } else dernierEnvoi }
private fun MainActivity.enP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.envoyerPartie() { val x = EnvoiPartie; if (x.enCours) return; val t = System.currentTimeMillis(); sauverRejeu()
    val depuis = x.depuis(enP().getLong("envoiDernier", 0L), enP().getLong("envoiDebut", 0L), t); val c = copieRejeu(depuis); val j = try { texteExportJournal() } catch (e: Throwable) { Erreurs.noter(e); "Journal illisible : ${e.javaClass.simpleName}" }
    x.enCours = true; toast("Je prépare ta partie…"); val nom = "partie-manette-" + java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.FRANCE).format(java.util.Date(t)) + ".zip"
    Thread { val f = try { val d = File(cacheDir, "envoi"); d.deleteRecursively(); d.mkdirs(); File(d, nom).also { g -> g.outputStream().use { ecrireZipRejeu(it, c, j) } } } catch (e: Throwable) { Erreurs.noter(e); null }
        main.post { x.enCours = false; if (f == null) { toast("Envoi impossible. Essaie « Autres actions »"); return@post }
            val uri = Uri.parse("content://$packageName.maj/partie/$nom")
            try { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "application/zip"; putExtra(Intent.EXTRA_STREAM, uri); clipData = android.content.ClipData.newRawUri(nom, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }, "Envoyer ma partie"))
                enP().edit().putLong("envoiDernier", t).putLong("envoiDebut", depuis ?: 0L).apply(); NoteVersion.derniere = "" } catch (_: Throwable) { toast("Envoi impossible. Essaie « Autres actions »") } } }.start() }

/** 22.4 : l'enregistrement dit quelle version et quels effets sont en marche ; réécrit seulement quand ça change. */
internal object NoteVersion { var derniere = ""; var version = "" }
internal fun MainActivity.noterVersionRejeu() { val n = NoteVersion; if (n.version.isEmpty()) n.version = versionInstallee(); val j = jeuADegres()
    fun b(v: Boolean) = if (v) 1 else 0
    val s = "VER:${n.version} eg${if (!EffetGyro.actif) 0 else if (EffetGyro.adapte) 2 else 1} cr${ViseeSeule.cran(j)} vl${ViseeLente.de(j)} fr${FreinAppris.moment(j)} ss${b(TirSansSecousse.actif)} dt${b(PoseSport.actif)} cg${b(Centrifuge.actif)} L2${if (gachetteEstLongue(0)) "l" else "c"} R2${if (gachetteEstLongue(1)) "l" else "c"} v10:${(0..3).joinToString(",") { "${Vitesses.numero(Vitesses.de(j, it))}" }} d${(0..3).joinToString("") { "${b(DemiCourse.agit(j, it))}" }}${Declic.de(j) + 1} dl${DeclicLacher.de(j) + 1} tr${j?.let { TroisReglages.enPlace(it) }?.plus(1) ?: 0} aa${ArretAuto.cran(j) + 1} ds${b(DeclicSeul.stick(j, 1))} df${DepartFerme.de(j, 0)}${DepartFerme.de(j, 1)} sa${if (SansAide.actif) 1 else 0} an${AnneauGauche.niveau} gd${GyroDur.de(j) + 1} sm${SlowMotion.mode}${SlowMotion.force + 1} dv${DeclicVisee.de(j) + 1} ac${(0..3).joinToString("") { "${Acceleration.de(j, it) + 1}" }}" + (if (j == TirAPart.JEU) " t${VitesseTir.niveau?.plus(1) ?: 0}" else "")
    if (s != n.derniere) { n.derniere = s; enregistrerEvenementRejeu(s) } }

/** 22.4 : ce que l'appli coûte à la batterie du téléphone, mesuré manette connectée et téléphone débranché (classe pure, testée). */
internal class BatteriePartie { private var niveau = -1; private var debut = 0L; private var vu = 0L; var perdus = 0; private set; var ms = 0L; private set; var allume = 0L; private set
    fun noter(n: Int, branche: Boolean, ecran: Boolean, t: Long) { if (branche || n !in 0..100) { niveau = -1; return }
        if (niveau < 0 || t - vu > 120_000L || t < vu) { niveau = n; debut = t; vu = t; return }
        if (n < niveau) perdus += niveau - n; niveau = n; ms += t - vu; if (ecran) allume += t - vu; vu = t }
    fun texte(): String = if (ms < 15 * 60_000L) "pas encore assez de temps débranché" else "$perdus % en ${ms / 60_000L} min, soit ${"%.1f".format(java.util.Locale.FRANCE, perdus * 3_600_000.0 / ms)} % par heure, écran allumé ${allume * 100 / ms} % du temps" }
internal val batteriePartie = BatteriePartie()
internal fun MainActivity.suiviBatterie() { if (!scuf.ready) return; try { val b = getSystemService(BatteryManager::class.java); batteriePartie.noter(b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY), b.isCharging, getSystemService(PowerManager::class.java).isInteractive, System.currentTimeMillis()) } catch (e: Throwable) { Erreurs.noter(e) } }
