package com.vonmi.manetteconfig

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.Canvas
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h820dp-xhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MenusTest {
    private lateinit var a: Activity
    @Before fun ouvrir() { a = Robolectric.buildActivity(Activity::class.java).also { it.get().setTheme(R.style.AppTheme) }.setup().get(); Menus.ouvreur = null }
    private fun menu(): AlertDialog.Builder = MenuDialogue(a) { true }
    private fun tour() = shadowOf(android.os.Looper.getMainLooper()).idle()
    private fun dernier() = ShadowDialog.getLatestDialog() as AlertDialog
    private fun toucher(i: Int) { val l = dernier().listView; l.performItemClick(l.adapter.getView(i, null, l), i, i.toLong()); tour() }
    private fun image(nom: String) { val v = dernier().window!!.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFF111111.toInt()); v.draw(c)
        val o = java.io.ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.PNG, 100, o); java.util.Base64.getEncoder().encodeToString(o.toByteArray()).chunked(3000).forEach { println("IMG:$nom:$it") } }

    @Test
    fun leRetourRouvreLeMenuPrecedent() {
        var choix = -1
        menu().setTitle("Stick gauche : ses angles").setItems(arrayOf("Départ : 1°", "Quart : 7°, 1,9 mm (préréglage)", "Tout remettre à la normale")) { _, i ->
            menu().setTitle("Stick gauche : hauteur\n23,9 mm au lieu de 16 mm").setSingleChoiceItems(arrayOf("Entre les deux\n6° · 11° · 15,5° · 17,5°", "Même geste du pouce\n4,5° · 9° · 12,5° · 14°", "Mêmes degrés, rien ne change\n7° · 13,5° · 18,5° · 21°"), 1) { d, k -> d.dismiss(); choix = i * 10 + k }.setNegativeButton("Fermer", null).show() }.setNegativeButton("Fermer", null).show()
        tour(); image("un"); assertEquals("pas de retour au premier menu", true, dernier().getButton(AlertDialog.BUTTON_NEUTRAL).text.isEmpty())
        val premier = dernier(); toucher(1); val second = dernier(); assertNotSame(premier, second); image("deux")
        assertEquals("‹ Retour", second.getButton(AlertDialog.BUTTON_NEUTRAL).text.toString()); second.getButton(AlertDialog.BUTTON_NEUTRAL).performClick(); tour()
        assertNotSame(second, dernier()); assertEquals("le premier est rouvert", 3, dernier().listView.adapter.count); assertEquals("Départ", dernier().listView.adapter.getItem(0)); assertEquals(-1, choix)
        toucher(0); toucher(2); assertEquals("le choix arrive bien", 2, choix); assertFalse(dernier().isShowing); assertNull(Menus.ouvreur)
    }
    @Test
    fun lesAutresFenetresMarchentToujours() {
        var oui = false; menu().setTitle("Rien à copier").setMessage("Les profils ont déjà les mêmes touches.").setPositiveButton("OK") { _, _ -> oui = true }.setNegativeButton("Annuler", null).show(); tour(); image("trois"); dernier().getButton(AlertDialog.BUTTON_POSITIVE).performClick(); tour(); assertTrue(oui)
        menu().setTitle("Étape").setItems(arrayOf("A", "B")) { _, _ -> menu().setTitle("Suite").setItems(arrayOf("C")) { _, _ -> }.setCancelable(false).show() }.show(); tour(); toucher(0); assertTrue("une étape obligatoire n'a pas de retour", dernier().getButton(AlertDialog.BUTTON_NEUTRAL).text.isEmpty())
        val n = ShadowDialog.getShownDialogs().size; MenuDialogue(a) { false }.setTitle("Caché").setItems(arrayOf("A"), null).show(); assertEquals("appli en arrière-plan : rien ne s'ouvre", n, ShadowDialog.getShownDialogs().size)
    }
    @Test
    fun lesLignesSontBienCoupees() {
        val m = Menus; assertEquals("Attaque" to "sprint vif\ngauche 6°", m.decouper("Attaque\nsprint vif\ngauche 6°")); assertEquals("🏀 NBA 2K26" to "3 sur 8", m.decouper("🏀 NBA 2K26 — 3 sur 8")); assertEquals("Profil 1" to "(actif sur la manette)", m.decouper("Profil 1  (actif sur la manette)")); assertEquals("Quart" to "7°", m.decouper("Quart : 7°")); assertEquals("L1 + R1 + Carré" to "", m.decouper("L1 + R1 + Carré"))
        assertEquals("même début : lignes entières", listOf("Le curseur va : Haut" to "", "Le curseur va : Bas" to ""), m.lignes(listOf("Le curseur va : Haut", "Le curseur va : Bas"))); assertEquals(emptyList<Pair<String, String>>(), m.lignes(emptyList()))
    }
}
