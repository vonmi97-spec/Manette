package com.vonmi.manetteconfig

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews

// Widget d'accueil : profil actif, batterie et état de la manette, plus un bouton par jeu (même effet que les raccourcis de l'icône :
// l'appli s'ouvre, attend la manette, puis applique le jeu). Le widget ne parle jamais à la manette lui-même.

private const val CLE_WIDGET = "widgetEtat"

class WidgetManette : AppWidgetProvider() {

    /** Ajout du widget ou redémarrage du téléphone : on affiche le dernier état enregistré par l'appli. */
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val etat = EtatWidget.depuisChaine(context.getSharedPreferences("etat", Context.MODE_PRIVATE).getString(CLE_WIDGET, null))
            ?: EtatWidget.HORS_LIGNE
        for (id in ids) manager.updateAppWidget(id, vues(context, etat))
    }

    companion object {
        private val BOUTONS: List<Int> = listOf(R.id.w_jeu0, R.id.w_jeu1, R.id.w_jeu2, R.id.w_jeu3, R.id.w_jeu8, R.id.w_jeu10, R.id.w_jeu4, R.id.w_jeu5, R.id.w_jeu6, R.id.w_jeu7, R.id.w_jeu9, R.id.w_jeu11).take(WIDGET_BOUTONS)

        private fun indicateurs() = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

        private fun ouvrirAppli(ctx: Context): PendingIntent = PendingIntent.getActivity(
            ctx, 200,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
            indicateurs(),
        )

        /** Même intention que le raccourci du jeu ; une adresse propre à chaque jeu empêche Android de confondre les boutons entre eux. */
        private fun lancerJeu(ctx: Context, rang: Int, id: String): PendingIntent = PendingIntent.getActivity(
            ctx, 300 + rang,
            Intent(ctx, MainActivity::class.java).setAction("com.vonmi.manetteconfig.JEU").setData(Uri.parse("manetteconfig://jeu/$id"))
                .putExtra("jeu", id).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
            indicateurs(),
        )

        internal fun vues(ctx: Context, e: EtatWidget): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_manette)
            val heure = if (!e.connecte && e.majMs > 0L) android.text.format.DateFormat.getTimeFormat(ctx).format(java.util.Date(e.majMs)) else null
            v.setTextViewText(R.id.w_titre, e.titre())
            v.setTextViewText(R.id.w_ligne, e.ligne(heure))
            v.setTextViewText(R.id.w_batterie, e.texteBatterie() ?: "")
            v.setOnClickPendingIntent(R.id.w_entete, ouvrirAppli(ctx))
            for ((i, vue) in BOUTONS.withIndex()) {
                val g = JEUX_REGLAGE.getOrNull(i)
                if (g == null) { v.setViewVisibility(vue, View.INVISIBLE); continue }
                val actif = g.id in e.jeux
                v.setViewVisibility(vue, View.VISIBLE)
                v.setTextViewText(vue, g.emoji)
                v.setInt(vue, "setBackgroundResource", if (actif) R.drawable.widget_bouton_actif else R.drawable.widget_bouton)
                v.setContentDescription(vue, if (actif) "${g.nom}, appliqué" else g.nom)
                v.setOnClickPendingIntent(vue, lancerJeu(ctx, i, g.id))
            }
            return v
        }

        /** Met à jour tous les widgets posés sur l'écran d'accueil. */
        internal fun rafraichir(ctx: Context, e: EtatWidget) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val composant = ComponentName(ctx, WidgetManette::class.java)
            if (mgr.getAppWidgetIds(composant).isEmpty()) return
            mgr.updateAppWidget(composant, vues(ctx, e))
        }
    }
}

/**
 * Calcule ce que doit montrer le widget, l'enregistre, et met le widget à jour seulement si quelque chose a changé.
 * Appelé quand la connexion, le profil actif, la batterie ou les jeux réglés changent, et quand l'appli se ferme ([hors]).
 * Hors ligne, on garde le dernier profil connu : il reste réglé dans la manette.
 */
internal fun MainActivity.majWidget(hors: Boolean = false) {
    try {
        val pf = getSharedPreferences("etat", Context.MODE_PRIVATE)
        val avant = EtatWidget.depuisChaine(pf.getString(CLE_WIDGET, null))
        val maintenant = System.currentTimeMillis()
        val nouveau = if (!hors && scuf.ready) {
            val p = scufActive
            EtatWidget(true, p, scufBattery?.coerceIn(0, 100), if (p == null) emptyList() else JEUX_REGLAGE.filter { jeuReglageActif(it, p) }.map { it.id }, maintenant)
        } else {
            (avant ?: EtatWidget.HORS_LIGNE).copy(connecte = false, majMs = maintenant)
        }
        if (avant != null && avant.sansHeure() == nouveau.sansHeure()) return
        pf.edit().putString(CLE_WIDGET, nouveau.enChaine()).apply()
        WidgetManette.rafraichir(this, nouveau)
    } catch (_: Throwable) { }
}
