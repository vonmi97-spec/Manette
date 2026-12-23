package com.vonmi.manetteconfig

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import android.view.View
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/*
 * 5.29 : l'image de la caméra en direct, en couleur, envoyée tout droit à l'écran. Avant, l'aperçu était recalculé en gris, 2 à 7 fois par seconde. Les mesures ne changent pas : elles gardent leur petite image à part.
 * Si le téléphone refuse les deux images à la fois, l'ancien aperçu gris revient.
 */
internal object ApercuDirect {
    @Volatile var direct = false
    @Volatile private var texture: SurfaceTexture? = null
    @Volatile private var prete = CountDownLatch(1)
    @Volatile var largeur = 640; @Volatile var hauteur = 480
    private var vue: TextureView? = null
    fun preparer() { direct = false; texture = null; prete = CountDownLatch(1) }
    /** La plus grande image de même forme que celle des mesures, sans dépasser 1440 points de large (fonction pure, testée). */
    fun taille(l: List<Pair<Int, Int>>, mesure: Pair<Int, Int>): Pair<Int, Int> = l.filter { it.first <= 1440 && Math.abs(it.first * mesure.second - it.second * mesure.first) <= mesure.first * it.second / 50 }.maxByOrNull { it.first * it.second } ?: mesure
    /** Surface de l'écran, attendue sur le fil de la caméra ; null : pas prête à temps. */
    fun surface(l: Int, h: Int): Surface? { if (!prete.await(1500, TimeUnit.MILLISECONDS)) return null; val t = texture ?: return null; largeur = l; hauteur = h; return try { t.setDefaultBufferSize(l, h); Surface(t) } catch (_: Throwable) { null } }

    fun creer(a: MainActivity): View = TextureView(a).apply { vue = this; texture?.let { try { setSurfaceTexture(it) } catch (_: Throwable) { } }   // l'écran a été redessiné : la même image continue
        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(s: SurfaceTexture, l: Int, h: Int) { texture = s; tourner(this@apply, a); prete.countDown() }
            override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, l: Int, h: Int) = tourner(this@apply, a)
            override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean = Oeil.mode == 0
            override fun onSurfaceTextureUpdated(s: SurfaceTexture) { } }
        addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> tourner(this, a) } }
    fun retourner(a: MainActivity) { vue?.let { tourner(it, a) } }
    /** Image droite aussi quand le téléphone est couché. */
    private fun tourner(v: TextureView, a: MainActivity) { val l = v.width.toFloat(); val h = v.height.toFloat(); if (l <= 0f || h <= 0f) return; val r = a.currentDisplay()?.rotation ?: 0; val m = Matrix()
        if (r == Surface.ROTATION_90 || r == Surface.ROTATION_270) { val ecran = RectF(0f, 0f, l, h); val image = RectF(0f, 0f, hauteur.toFloat(), largeur.toFloat()); image.offset(ecran.centerX() - image.centerX(), ecran.centerY() - image.centerY())
            m.setRectToRect(ecran, image, Matrix.ScaleToFit.FILL); val e = maxOf(h / hauteur, l / largeur); m.postScale(e, e, ecran.centerX(), ecran.centerY()); m.postRotate(90f * (r - 2), ecran.centerX(), ecran.centerY()) }
        else if (r == Surface.ROTATION_180) m.postRotate(180f, l / 2, h / 2)
        v.setTransform(m) }
}
/** Le cadre orange à remplir avec la télé, posé sur l'image. */
@SuppressLint("ViewConstructor")
internal class CadreTele(c: Context, epaisseur: Float) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = epaisseur; color = ACCENT }
    override fun onDraw(canvas: Canvas) { canvas.drawRect(width * CADRE_G, height * 0.15f, width * CADRE_D, height * 0.85f, p) }
}
