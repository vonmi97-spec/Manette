package com.vonmi.manetteconfig

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint

/*
 * 5.19 : une couleur par jeu, choisie pour l'appli d'après l'ambiance du jeu (aucun logo ni image du jeu). Sur les notifications, Android n'autorise pas une appli ordinaire à colorer tout le fond :
 * la couleur va dans la pastille et les accents. La bannière de l'appli, elle, prend toute la couleur.
 */
internal val COULEURS_JEUX: Map<String, Int> = mapOf(
    "dav" to 0xFF6A3FBF, "got" to 0xFFA8371F, "w3" to 0xFF465A66, "cp2077" to 0xFFF4DF2C, "horizon" to 0xFF0B7480, "swo" to 0xFFE08A1E, "kcd2" to 0xFF7D5A14, "wolong" to 0xFF8A1F4D, "banishers" to 0xFF2F5D8C,
    "nba2k26" to 0xFFC2461A, "fc24" to 0xFF0B7F45, "f1" to 0xFFC91C1C).mapValues { it.value.toInt() }
internal fun couleurDuJeu(jeu: String): Int = COULEURS_JEUX[jeu] ?: ACCENT
/** Luminance relative, de 0 à 1 (fonction pure, testée). */
internal fun luminance(c: Int): Double { fun l(v: Int): Double { val x = v / 255.0; return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4) }; return 0.2126 * l(c shr 16 and 255) + 0.7152 * l(c shr 8 and 255) + 0.0722 * l(c and 255) }
/** Noir ou blanc, ce qui se lit le mieux sur cette couleur (fonction pure, testée). */
internal fun texteSur(fond: Int): Int = if ((luminance(fond) + 0.05) / 0.05 >= 1.05 / (luminance(fond) + 0.05)) 0xFF101010.toInt() else 0xFFFFFFFF.toInt()
/** Pastille ronde à la couleur du jeu, avec son symbole. */
internal fun Context.pastilleJeu(jeu: String): Bitmap { val d = (56 * resources.displayMetrics.density).toInt().coerceIn(96, 256); val b = Bitmap.createBitmap(d, d, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = couleurDuJeu(jeu) }; c.drawCircle(d / 2f, d / 2f, d / 2f, p)
    val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = d * 0.52f; textAlign = Paint.Align.CENTER; color = texteSur(couleurDuJeu(jeu)) }; c.drawText(JEUX_REGLAGE.firstOrNull { it.id == jeu }?.emoji ?: "🎮", d / 2f, d / 2f - (t.ascent() + t.descent()) / 2f, t); return b }
