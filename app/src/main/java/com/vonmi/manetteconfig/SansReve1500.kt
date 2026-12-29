package com.vonmi.manetteconfig

import android.app.NotificationManager
import android.app.job.JobScheduler
import android.content.Context

/* 15.0 : « La manette rêve » est retirée. Restent ici l'écriture des points d'une courbe (test à l'aveugle) et le repère du jeu dans l'enregistrement. */
internal object PointsTexte {
    fun pts(p: List<Pair<Int, Int>>) = p.joinToString(",") { "${it.first}:${it.second}" }
    fun lire(s: String): List<Pair<Int, Int>>? = s.split(",").map { e -> val q = e.split(":"); if (q.size != 2) return null; (q[0].toIntOrNull() ?: return null) to (q[1].toIntOrNull() ?: return null) }.let { CurvePoints.clean(it) }
}
internal object JeuDuRejeu { var luA = 0L; var pack = "" }
/** Toutes les 2 s : l'enregistrement sait quel jeu tourne. */
internal fun MainActivity.suiviJeuRejeu() { val t = System.currentTimeMillis(); val x = JeuDuRejeu
    if (t - x.luA > 2000L) { x.luA = t; val k = jeuAnticipation(); if (k != x.pack) { x.pack = k; enregistrerEvenementRejeu("JEU:$k") }; noterVersionRejeu() } }

/** Réglage ou résultat du rêve (fonction pure, testée). */
internal fun cleDuReve(k: String): Boolean = k in setOf("reve", "reves", "reveA", "reveLues", "reveTaille", "reveCibles") || k.startsWith("reveJete_") || k.startsWith("reveAvant_")
internal fun MainActivity.nettoyerReve() { val p = getSharedPreferences("etat", Context.MODE_PRIVATE); if (p.getBoolean("reveRetire1500", false)) return
    try { getSystemService(JobScheduler::class.java).cancel(530) } catch (_: Throwable) { }; try { getSystemService(NotificationManager::class.java).deleteNotificationChannel("reve") } catch (_: Throwable) { }
    val e = p.edit(); for (k in p.all.keys.filter { cleDuReve(it) }) e.remove(k); e.putBoolean("reveRetire1500", true).apply() }
