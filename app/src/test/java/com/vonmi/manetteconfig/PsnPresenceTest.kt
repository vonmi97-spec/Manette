package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** Essai de lecture du jeu en cours sur le compte PlayStation : fonctions pures (jeton collé, adresses, réponses de Sony). Le réseau n'est pas testé. */
class PsnPresenceTest {
    private val npsso64 = "AbCdEfGh1234567890AbCdEfGh1234567890AbCdEfGh1234567890AbCdEfGh12"

    @Test
    fun leJetonCollePeutEtreSeulOuLaReponseCompleteDeSony() {
        assertEquals(64, npsso64.length)
        assertEquals(npsso64, PsnPresence.npsso(npsso64))
        assertEquals(npsso64, PsnPresence.npsso("  $npsso64 \n"))
        assertEquals(npsso64, PsnPresence.npsso("\"$npsso64\""))
        assertEquals(npsso64, PsnPresence.npsso("{\"npsso\":\"$npsso64\"}"))
        assertEquals(npsso64, PsnPresence.npsso("{ \"npsso\" : \"$npsso64\" }\n"))
    }

    @Test
    fun unTexteQuiNEstPasUnJetonEstRefuse() {
        assertNull(PsnPresence.npsso(""))
        assertNull(PsnPresence.npsso("abc"))
        assertNull(PsnPresence.npsso("$npsso64 $npsso64"))
        assertNull(PsnPresence.npsso("{\"error\":\"not logged in\"}"))
        assertNull(PsnPresence.npsso("https://ca.account.sony.com/api/v1/ssocookie"))
    }

    @Test
    fun leJetonNeVaJamaisDansLesAdressesNiLesCorps() {
        val url = PsnPresence.urlAutorisation()
        assertTrue(url, url.startsWith("https://ca.account.sony.com/api/authz/v3/oauth/authorize?"))
        assertTrue(url, url.contains("client_id=09515159-7237-4370-9b40-3806e67c0891"))
        assertTrue(url, url.contains("access_type=offline") && url.contains("response_type=code"))
        assertTrue(url, url.contains("redirect_uri=com.scee.psxandroid.scecompcall%3A%2F%2Fredirect"))
        assertTrue(url, url.contains("scope=psn%3Amobile.v2.core+psn%3Aclientapp"))
        assertTrue(url, !url.contains(npsso64))
        val corps = PsnPresence.corpsCode("v3.AbC")
        assertTrue(corps, corps.contains("code=v3.AbC") && corps.contains("grant_type=authorization_code") && corps.contains("token_format=jwt"))
        val renouv = PsnPresence.corpsRenouvellement("r.efresh")
        assertTrue(renouv, renouv.contains("refresh_token=r.efresh") && renouv.contains("grant_type=refresh_token") && renouv.contains("scope=psn%3Amobile.v2.core"))
    }

    @Test
    fun lesIdentifiantsDeLAppliPlayStationCorrespondentAuClientId() {
        assertTrue(PsnPresence.BASIC.startsWith("Basic "))
        val decode = String(Base64.getDecoder().decode(PsnPresence.BASIC.removePrefix("Basic ")), Charsets.UTF_8)
        assertTrue(decode, decode.startsWith(PsnPresence.CLIENT_ID + ":"))
    }

    @Test
    fun leCodeEstLuDansLAdresseDeRedirection() {
        assertEquals("v3.AbC123", PsnPresence.codeRedirection("com.scee.psxandroid.scecompcall://redirect/?code=v3.AbC123&cid=xyz"))
        assertEquals("v3.x", PsnPresence.codeRedirection("com.scee.psxandroid.scecompcall://redirect/?cid=1&code=v3.x"))
        assertEquals("v3.a b", PsnPresence.codeRedirection("com.scee.psxandroid.scecompcall://redirect/?code=v3.a%20b"))
        assertNull(PsnPresence.codeRedirection(null))
        assertNull(PsnPresence.codeRedirection("https://my.account.sony.com/sonyacct/signin/"))
        assertNull(PsnPresence.codeRedirection("com.scee.psxandroid.scecompcall://redirect/?error=access_denied"))
        assertNull(PsnPresence.codeRedirection("com.scee.psxandroid.scecompcall://redirect/?code="))
    }

    @Test
    fun lesJetonsSontLusEtLesHeuresDExpirationCalculees() {
        val json = "{\"access_token\":\"eyJ.acces\",\"token_type\":\"bearer\",\"expires_in\":3599,\"refresh_token\":\"r.enouv\",\"refresh_token_expires_in\":5183999,\"scope\":\"psn:mobile.v2.core psn:clientapp\"}"
        val j = PsnPresence.jetons(json, 1_000_000L)!!
        assertEquals("eyJ.acces", j.acces)
        assertEquals("r.enouv", j.renouvellement)
        assertEquals(1_000_000L + 3_599_000L, j.accesFinMs)
        assertEquals(1_000_000L + 5_183_999_000L, j.renouvellementFinMs)
    }

    @Test
    fun uneReponseSansAccesNeDonneAucunJeton() {
        assertNull(PsnPresence.jetons("{\"error\":\"invalid_grant\",\"error_description\":\"Invalid refresh token\"}", 0L))
        assertNull(PsnPresence.jetons("", 0L))
        assertNull(PsnPresence.jetons("<html>erreur</html>", 0L))
        assertNull(PsnPresence.jetons("{\"access_token\":null}", 0L))
        assertNull(PsnPresence.jetons("{\"access_token\":\"\"}", 0L))
    }

    @Test
    fun unRenouvellementSansNouveauJetonGardeLAncien() {
        val ancien = JetonsPsn("vieux", 10L, "r.ancien", 99L)
        val sans = PsnPresence.fusionner(ancien, JetonsPsn("neuf", 20L, null, 0L))
        assertEquals("neuf", sans.acces)
        assertEquals(20L, sans.accesFinMs)
        assertEquals("r.ancien", sans.renouvellement)
        assertEquals(99L, sans.renouvellementFinMs)
        val avec = PsnPresence.fusionner(ancien, JetonsPsn("neuf", 20L, "r.neuf", 120L))
        assertEquals("r.neuf", avec.renouvellement)
        assertEquals(120L, avec.renouvellementFinMs)
    }

    @Test
    fun laPresenceDonneLeJeuEnCours() {
        val json = "{\"basicPresence\":{\"availability\":\"availableToPlay\",\"primaryPlatformInfo\":{\"onlineStatus\":\"online\",\"platform\":\"PS5\",\"lastOnlineDate\":\"2026-12-18T10:00:00Z\"}," +
            "\"gameTitleInfoList\":[{\"npTitleId\":\"PPSA01521_00\",\"titleName\":\"F1\\u00ae 25\",\"format\":\"PS5\",\"launchPlatform\":\"PS5\",\"conceptIconUrl\":\"https://image.api.playstation.com/x.png\"}]}}"
        val p = PsnPresence.presence(json)!!
        assertEquals("online", p.statut)
        assertEquals("PS5", p.plateforme)
        assertEquals("F1® 25", p.jeu)
        assertEquals("PPSA01521_00", p.idTitre)
        val r = PsnPresence.resume(p)
        assertTrue(r, r.contains("en ligne") && r.contains("PS5") && r.contains("F1® 25") && r.contains("PPSA01521_00"))
    }

    @Test
    fun horsLigneOuSansJeuLaPresenceNIndiqueAucunJeu() {
        val horsLigne = "{\"basicPresence\":{\"availability\":\"unavailable\",\"primaryPlatformInfo\":{\"onlineStatus\":\"offline\",\"platform\":\"PS5\",\"lastOnlineDate\":\"2026-12-17T22:00:00Z\"}}}"
        val p = PsnPresence.presence(horsLigne)!!
        assertEquals("offline", p.statut)
        assertNull(p.jeu)
        assertNull(p.idTitre)
        val r = PsnPresence.resume(p)
        assertTrue(r, r.contains("hors ligne") && r.contains("aucun jeu indiqué"))
        val enLigneSansJeu = "{\"basicPresence\":{\"availability\":\"availableToPlay\",\"primaryPlatformInfo\":{\"onlineStatus\":\"online\",\"platform\":\"PS5\"},\"gameTitleInfoList\":[]}}"
        assertNull(PsnPresence.presence(enLigneSansJeu)!!.jeu)
    }

    @Test
    fun uneReponseDErreurOuIllisibleNeDonneAucunePresence() {
        assertNull(PsnPresence.presence("{\"error\":{\"code\":2240526,\"message\":\"Not found\"}}"))
        assertNull(PsnPresence.presence("pas du json"))
        assertNull(PsnPresence.presence(""))
        assertNotNull(PsnPresence.presence("{\"basicPresence\":{}}"))
        assertEquals("Statut : inconnu (?)\nJeu : aucun jeu indiqué", PsnPresence.resume(PsnPresence.presence("{\"basicPresence\":{}}")!!))
    }

    @Test
    fun laLigneDEtatDuCompteSuitLesJetons() {
        // 2027-02-17 à midi (UTC) : la même date dans tous les fuseaux d'Europe et d'Amérique
        val fin = 1_802_865_600_000L
        assertEquals("Compte non relié.", PsnPresence.statut(null, 0L))
        val relie = PsnPresence.statut(JetonsPsn("a", 0L, "r", fin), fin - 86_400_000L)
        assertTrue(relie, relie.startsWith("Compte relié ✔") && relie.contains("/02/2027"))
        assertEquals("Compte relié ✔", PsnPresence.statut(JetonsPsn("a", 0L, "r", 0L), 5L))
        assertEquals("Accès expiré : relie de nouveau le compte.", PsnPresence.statut(JetonsPsn("a", 0L, "r", fin), fin + 1L))
    }
}
