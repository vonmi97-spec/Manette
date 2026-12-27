package com.vonmi.manetteconfig

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.TextView

/**
 * 17.1 : une touche rebondit-elle ? Manette reliée au téléphone comme une manette de jeu : l'appli note chaque appui et chaque relâchement.
 * Un rebond : la même touche revient 30 ms au plus après avoir été relâchée ; un pouce ne sait pas faire si vite. L'appli lit seulement.
 */
internal class CompteurTouches {
    class Une { var appuis = 0; var rebonds = 0; var plusCourt = Long.MAX_VALUE; var bas = 0L; var haut = 0L; var tenue = false }
    val touches = LinkedHashMap<String, Une>()
    fun appui(nom: String, t: Long) { val u = touches.getOrPut(nom) { Une() }; if (u.tenue) return
        u.tenue = true; if (u.haut != 0L && t - u.haut <= REBOND_MS) { u.rebonds++; u.plusCourt = minOf(u.plusCourt, t - u.haut) } else u.appuis++; u.bas = t }
    fun lache(nom: String, t: Long) { val u = touches[nom] ?: return; if (u.tenue) { u.tenue = false; u.haut = t } }
    val total: Int get() = touches.values.sumOf { it.appuis }
    fun texte(): String = if (touches.isEmpty()) "Aucune touche vue pour l'instant" else touches.entries.joinToString("\n") { (n, u) -> "$n : ${u.appuis} appuis, " + (if (u.rebonds == 0) "aucun rebond" else "${u.rebonds} rebonds (le plus court : ${u.plusCourt} ms)") }
    companion object { const val REBOND_MS = 30L }
}
internal object TestTouches {
    @Volatile var actif = false; var compteur = CompteurTouches(); var vue: TextView? = null
    private val NOMS = mapOf(KeyEvent.KEYCODE_BUTTON_A to "Croix", KeyEvent.KEYCODE_BUTTON_B to "Rond", KeyEvent.KEYCODE_BUTTON_X to "Carré", KeyEvent.KEYCODE_BUTTON_Y to "Triangle", KeyEvent.KEYCODE_BUTTON_L1 to "L1", KeyEvent.KEYCODE_BUTTON_R1 to "R1",
        KeyEvent.KEYCODE_BUTTON_L2 to "L2", KeyEvent.KEYCODE_BUTTON_R2 to "R2", KeyEvent.KEYCODE_BUTTON_THUMBL to "L3", KeyEvent.KEYCODE_BUTTON_THUMBR to "R3", KeyEvent.KEYCODE_BUTTON_START to "Options", KeyEvent.KEYCODE_BUTTON_SELECT to "Create",
        KeyEvent.KEYCODE_DPAD_UP to "Flèche haut", KeyEvent.KEYCODE_DPAD_DOWN to "Flèche bas", KeyEvent.KEYCODE_DPAD_LEFT to "Flèche gauche", KeyEvent.KEYCODE_DPAD_RIGHT to "Flèche droite")
    /** Nom de la touche ; les touches du téléphone ne comptent pas. */
    fun nom(code: Int): String? = NOMS[code] ?: if (KeyEvent.isGamepadButton(code)) "Touche $code" else null
    fun manette(source: Int) = source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD || source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK || source and InputDevice.SOURCE_DPAD == InputDevice.SOURCE_DPAD
    /** Croix directionnelle envoyée comme un axe : -1, 0 ou 1 (fonction pure). */
    fun fleches(x: Float, y: Float): Map<String, Boolean> = mapOf("Flèche gauche" to (x < -0.5f), "Flèche droite" to (x > 0.5f), "Flèche haut" to (y < -0.5f), "Flèche bas" to (y > 0.5f))
    private fun noter(nom: String, bas: Boolean, t: Long) { if (bas) compteur.appui(nom, t) else compteur.lache(nom, t) }
    /** Vrai : l'événement appartient au test. */
    fun touche(ev: KeyEvent): Boolean { if (!actif || !manette(ev.source)) return false; val n = nom(ev.keyCode) ?: return false
        if (ev.repeatCount == 0) { noter(n, ev.action == KeyEvent.ACTION_DOWN, ev.eventTime); vue?.text = compteur.texte() }; return true }
    fun axes(ev: MotionEvent) { if (!actif || !manette(ev.source)) return
        fun lire(x: Float, y: Float, t: Long) { for ((n, b) in fleches(x, y)) if (b || compteur.touches[n]?.tenue == true) noter(n, b, t) }
        for (i in 0 until ev.historySize) lire(ev.getHistoricalAxisValue(MotionEvent.AXIS_HAT_X, i), ev.getHistoricalAxisValue(MotionEvent.AXIS_HAT_Y, i), ev.getHistoricalEventTime(i))
        lire(ev.getAxisValue(MotionEvent.AXIS_HAT_X), ev.getAxisValue(MotionEvent.AXIS_HAT_Y), ev.eventTime); vue?.text = compteur.texte() }
}
internal fun MainActivity.carteTestTouches(): View { val x = TestTouches
    val corps = body(if (x.actif || x.compteur.total > 0) x.compteur.texte() else "Débranche la manette de la PS5 et relie-la au téléphone comme une manette, en câble ou en Bluetooth. Appuie ensuite 20 fois sur chaque touche. L'appli lit seulement."); x.vue = corps
    val v = arrayListOf<View>(title("🔘 Tester les touches").apply { tag = "fixe" }, corps, button(if (x.actif) "Arrêter le test" else "Commencer le test") {
        if (x.actif) { x.actif = false; noterJournal("Touches", "test des rebonds", x.compteur.texte().replace("\n", " · "), false) } else { x.compteur = CompteurTouches(); x.actif = true }
        rebuildKeepScroll() })
    return card(*v.toTypedArray()) }
