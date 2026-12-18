package com.vonmi.manetteconfig

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le widget d'accueil : l'état enregistré se relit à l'identique, tout ce qui est abîmé est refusé, les textes sont justes et les ressources du widget sont complètes. */
class WidgetTest {
    private val g0 = JEUX_REGLAGE[0]
    private val g1 = JEUX_REGLAGE[1]

    private fun ressource(chemin: String): String? {
        val f = listOf(File(chemin), File("app/$chemin")).firstOrNull { it.exists() } ?: return null
        return f.readText(Charsets.UTF_8)
    }

    @Test
    fun lEtatSeRelitALIdentique() {
        val etats = listOf(
            EtatWidget.HORS_LIGNE,
            EtatWidget(false, 1, 80, listOf(g0.id), 1_765_000_000_000L),
            EtatWidget(true, null, null, emptyList(), 5L),
            EtatWidget(true, 0, 0, emptyList(), 1L),
            EtatWidget(true, 2, 100, listOf(g0.id, g1.id), 1_765_000_000_123L),
        )
        for (e in etats) assertEquals(e, EtatWidget.depuisChaine(e.enChaine()))
    }

    @Test
    fun toutEtatAbimeEstRefuse() {
        val mauvais = listOf(
            null, "", "|", "1|0|50|", "1|0|50||0|", "1|0|50||0|1",
            "2|0|50||0", "oui|0|50||0", "1|3||x|0", "1|-1||x|0", "1|a||x|0",
            "1|0|101||0", "1|0|-1||0", "1|0|abc||0", "1|0|50||abc", "1|0|50||",
        )
        for (m in mauvais) assertNull("« $m » aurait dû être refusé", EtatWidget.depuisChaine(m))
        assertNotNull(EtatWidget.depuisChaine("1|0|50||0"))
        assertNotNull(EtatWidget.depuisChaine("0|||a,b|0"))
    }

    @Test
    fun lHeureNeCompteQuePourLAffichage() {
        val a = EtatWidget(true, 1, 70, listOf(g0.id), 10L)
        assertEquals(a.sansHeure(), a.copy(majMs = 99L).sansHeure())
        assertNotEquals(a.sansHeure(), a.copy(batterie = 69).sansHeure())
        assertNotEquals(a.sansHeure(), a.copy(profil = 2).sansHeure())
        assertNotEquals(a.sansHeure(), a.copy(connecte = false).sansHeure())
        assertNotEquals(a.sansHeure(), a.copy(jeux = emptyList()).sansHeure())
    }

    @Test
    fun leTitreEtLaBatterie() {
        assertEquals("Manette hors ligne", EtatWidget.HORS_LIGNE.titre())
        assertEquals("Manette hors ligne", EtatWidget(false, 2, 90, emptyList(), 1L).titre())
        assertEquals("Manette connectée", EtatWidget(true, null, 90, emptyList(), 1L).titre())
        assertEquals("Profil 1 actif", EtatWidget(true, 0, null, emptyList(), 1L).titre())
        assertEquals("Profil 3 actif", EtatWidget(true, 2, null, emptyList(), 1L).titre())
        assertEquals("⚡ 87 %", EtatWidget(true, 1, 87, emptyList(), 1L).texteBatterie())
        assertEquals("⚡ 0 %", EtatWidget(true, 1, 0, emptyList(), 1L).texteBatterie())
        assertNull(EtatWidget(true, 1, null, emptyList(), 1L).texteBatterie())
        // Hors ligne, la batterie serait périmée : rien ne s'affiche
        assertNull(EtatWidget(false, 1, 87, emptyList(), 1L).texteBatterie())
    }

    @Test
    fun laLigneDesJeux() {
        assertEquals("Lecture du profil…", EtatWidget(true, null, 50, emptyList(), 1L).ligne(null))
        assertEquals("Aucun jeu réglé sur ce profil", EtatWidget(true, 0, 50, emptyList(), 1L).ligne(null))
        assertEquals("${g0.emoji} ${g0.nom}", EtatWidget(true, 0, 50, listOf(g0.id), 1L).ligne(null))
        // Plusieurs jeux : les emojis dans l'ordre des jeux de l'appli, pas dans l'ordre enregistré
        assertEquals("${g0.emoji} ${g1.emoji} · 2 jeux", EtatWidget(true, 0, 50, listOf(g1.id, g0.id), 1L).ligne(null))
        // Un identifiant qui n'existe plus est ignoré
        assertEquals("Aucun jeu réglé sur ce profil", EtatWidget(true, 0, 50, listOf("jeu-disparu"), 1L).ligne(null))
        assertEquals("${g1.emoji} ${g1.nom}", EtatWidget(true, 0, 50, listOf("jeu-disparu", g1.id), 1L).ligne(null))
    }

    @Test
    fun laLigneHorsLigne() {
        assertEquals("Touche un jeu : l'appli attend la manette", EtatWidget.HORS_LIGNE.ligne(null))
        assertEquals("Dernier profil : 2", EtatWidget(false, 1, 50, listOf(g0.id), 1L).ligne(null))
        assertEquals("Dernier profil : 2", EtatWidget(false, 1, 50, listOf(g0.id), 1L).ligne(""))
        assertEquals("Dernier profil : 3 · depuis 14:32", EtatWidget(false, 2, 50, emptyList(), 1L).ligne("14:32"))
    }

    @Test
    fun ilYADeLaPlacePourTousLesJeux() {
        assertTrue("le widget n'a que $WIDGET_BOUTONS boutons pour ${JEUX_REGLAGE.size} jeux", JEUX_REGLAGE.size <= WIDGET_BOUTONS)
        // Un emoji par jeu, tous différents : c'est la seule étiquette d'un bouton
        assertTrue(JEUX_REGLAGE.all { it.emoji.isNotEmpty() })
        assertEquals(JEUX_REGLAGE.size, JEUX_REGLAGE.map { it.emoji }.toSet().size)
    }

    /** Nombre de fois où la mise en page déclare cet identifiant. */
    private fun declarations(xml: String, id: String): Int = xml.split("@+id/" + id + "\"").size - 1

    @Test
    fun laMiseEnPageContientTousLesBoutons() {
        val xml = ressource("src/main/res/layout/widget_manette.xml") ?: return
        for (i in 0 until WIDGET_BOUTONS) assertEquals("bouton w_jeu$i", 1, declarations(xml, "w_jeu$i"))
        assertEquals("un bouton de trop dans la mise en page", 0, declarations(xml, "w_jeu$WIDGET_BOUTONS"))
        for (id in listOf("w_entete", "w_titre", "w_ligne", "w_batterie")) assertEquals(id, 1, declarations(xml, id))
    }

    @Test
    fun leWidgetEstDeclareDansLeManifeste() {
        val m = ressource("src/main/AndroidManifest.xml") ?: return
        assertTrue(m.contains("android:name=\".WidgetManette\""))
        assertTrue(m.contains("android.appwidget.action.APPWIDGET_UPDATE"))
        assertTrue(m.contains("android:resource=\"@xml/widget_manette_info\""))
        assertNotNull(ressource("src/main/res/xml/widget_manette_info.xml"))
        assertNotNull(ressource("src/main/res/xml-v31/widget_manette_info.xml"))
        for (d in listOf("widget_fond", "widget_bouton", "widget_bouton_actif")) assertNotNull(d, ressource("src/main/res/drawable/$d.xml"))
    }
}
