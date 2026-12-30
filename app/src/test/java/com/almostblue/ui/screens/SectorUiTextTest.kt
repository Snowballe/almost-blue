package com.almostblue.ui.screens

import com.almostblue.data.Sector
import com.almostblue.data.SubSector
import com.almostblue.data.camptocamp.C2cSearchHit
import com.almostblue.data.camptocamp.C2cWaypointSummary
import com.almostblue.domain.Daylight
import com.almostblue.domain.GoodWindow
import com.almostblue.domain.Orientation
import com.almostblue.domain.RockType
import com.almostblue.domain.ScoreWeights
import com.almostblue.domain.SubSectorSummary
import com.almostblue.domain.WeatherForecast
import com.almostblue.domain.WeatherScore
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SectorUiTextTest {

    // ── Élision et pluriel ─────────────────────────────────────────────────────

    @Test
    fun `elision devant voyelle, accent et h muet`() {
        assertEquals("d'Autoroute", deName("Autoroute"))
        assertEquals("d'Écuador", deName("Écuador"))
        assertEquals("d'Île de Primel", deName("Île de Primel"))
        assertEquals("d'Yosemite", deName("Yosemite"))
        assertEquals("d'Hautecourt", deName("Hautecourt"))
    }

    @Test
    fun `pas d'elision devant consonne ou h aspire`() {
        assertEquals("de Buoux", deName("Buoux"))
        assertEquals("de Haute falaise", deName("Haute falaise"))
        assertEquals("de Hêtre", deName("Hêtre"))
        assertEquals("de L'Impératrice", deName("L'Impératrice"))
    }

    @Test
    fun `pluriel`() {
        assertEquals("0 sous-secteur", countOf(0, "sous-secteur"))
        assertEquals("1 sous-secteur", countOf(1, "sous-secteur"))
        assertEquals("2 sous-secteurs", countOf(2, "sous-secteur"))
        assertEquals("3 travaux", countOf(3, "travail", "travaux"))
    }

    // ── Fenêtre ────────────────────────────────────────────────────────────────

    @Test
    fun `fenetre - jour abrege, plage avec tiret simple`() {
        assertEquals("Prochaine fenêtre grimpable : mer. 30, 14h-17h", nextWindowText(GoodWindow("2026-12-30", 14, 17)))
        assertEquals("mer. 30, 14h", formatWindow(GoodWindow("2026-12-30", 14, 14)))
    }

    @Test
    fun `heure - minutes a deux chiffres, rien a l'heure pile`() {
        assertEquals("17h32", formatClock(17 * 60 + 32))
        assertEquals("8h06", formatClock(8 * 60 + 6))
        assertEquals("17h", formatClock(17 * 60))
    }

    @Test
    fun `fenetre finie avant le coucher - heures pleines, pas d'avertissement`() {
        // L'Impératrice le 1er janvier : lever 8h06, coucher 17h32 ; fenêtre 14h-17h
        val w = GoodWindow("2027-01-01", 14, 17, Daylight(8 * 60 + 6, 17 * 60 + 32))
        assertEquals("ven. 1, 14h-17h", formatWindow(w))
        assertNull(windowNightWarning(w))
        // Fin pile au coucher : pas de débord non plus
        val pile = GoodWindow("2027-01-01", 14, 17, Daylight(8 * 60 + 6, 17 * 60))
        assertEquals("ven. 1, 14h-17h", formatWindow(pile))
        assertNull(windowNightWarning(pile))
    }

    @Test
    fun `fenetre qui deborde sur le coucher - fin au coucher, frontale`() {
        val w = GoodWindow("2027-01-01", 16, 18, Daylight(8 * 60 + 6, 17 * 60 + 32))
        assertEquals("Prochaine fenêtre grimpable : ven. 1, 16h-17h32", nextWindowText(w))
        assertEquals("De nuit après 17h32 : pense à ta frontale.", windowNightWarning(w))
    }

    @Test
    fun `fenetre qui commence avant le lever - debut au lever, encore nuit`() {
        val w = GoodWindow("2027-01-01", 8, 11, Daylight(8 * 60 + 6, 17 * 60 + 32))
        assertEquals("ven. 1, 8h06-11h", formatWindow(w))
        assertEquals("Avant 8h06, il fait encore nuit.", windowNightWarning(w))
        // Toute la journée : les deux avertissements
        val all = GoodWindow("2027-01-01", 8, 18, Daylight(8 * 60 + 6, 17 * 60 + 32))
        assertEquals("ven. 1, 8h06-17h32", formatWindow(all))
        assertEquals(
            "Avant 8h06, il fait encore nuit. De nuit après 17h32 : pense à ta frontale.",
            windowNightWarning(all),
        )
    }

    @Test
    fun `repli sans lever ni coucher - heures pleines, pas d'avertissement`() {
        val w = GoodWindow("2027-01-01", 16, 21)
        assertEquals("ven. 1, 16h-21h", formatWindow(w))
        assertNull(windowNightWarning(w))
    }

    @Test
    fun `fenetre la plus proche, null sans fenetre`() {
        val a = GoodWindow("2026-12-31", 9, 12)
        val b = GoodWindow("2026-12-30", 15, 17)
        val c = GoodWindow("2026-12-30", 10, 11)
        assertEquals(c, earliestWindow(listOf(a, null, b, c)))
        assertNull(earliestWindow(listOf(null, null)))
    }

    @Test
    fun `apercu du secteur - meilleur score et fenetre la plus proche`() {
        val sector = Sector(
            id = "s", name = "S", latitude = 0.0, longitude = 0.0,
            subSectors = listOf(
                SubSector("a", "A", Orientation.S, RockType.FAST),
                SubSector("b", "B", Orientation.N, RockType.SLOW),
            ),
        )
        val summaries = listOf(
            SubSectorSummary(WeatherScore.GOOD, 8.0, GoodWindow("2026-12-31", 10, 12)),
            SubSectorSummary(WeatherScore.GOOD, 9.5, GoodWindow("2026-12-31", 14, 16)),
        )
        val forecast = WeatherForecast(slots = emptyList(), fetchedAt = "2026-12-30T10:00:00Z")
        val o = sectorOutlook(sector, forecast) { _, _, i -> summaries[i] }!!
        assertEquals(9.5, o.best.numericScore, 0.0)
        assertEquals(GoodWindow("2026-12-31", 10, 12), o.nextWindow)
        assertNull(sectorOutlook(sector.copy(subSectors = emptyList()), forecast))
    }

    // ── Explication du score ───────────────────────────────────────────────────

    @Test
    fun `explication - 6 puces libellees, valeurs tirees de ScoreWeights, pas de tiret long`() {
        val lines = scoreExplanationLines()
        assertEquals(
            listOf("Pluie", "Pluie récente", "Température", "Vent", "Conditions excellentes", "Seuils"),
            lines.map { it.label },
        )
        val all = lines.joinToString("\n") { it.text }
        assertTrue(all.contains("${signed(ScoreWeights.PRECIP_ACTIVE_PER_MM)}${NBSP}points par mm/h"))
        assertTrue(all.contains("${signed(ScoreWeights.PRECIP_PROB_WARN)} dès ${pts(ScoreWeights.PRECIP_PROB_WARN_THRESHOLD)}$NNBSP%"))
        assertTrue(all.contains("${pts(ScoreWeights.THRESHOLD_GOOD)} et plus : grimpable"))
        assertTrue(all.contains("de ${pts(ScoreWeights.THRESHOLD_OK)} à ${pts(ScoreWeights.THRESHOLD_GOOD)} : incertain"))
        assertTrue(all.contains("${signed(ScoreWeights.FAST_RESERVED_PENALTY)} de réserve"))
        assertTrue(all.contains("${pts(ScoreWeights.WIND_STRONG_THRESHOLD)}${NNBSP}km/h"))
        assertTrue(all.contains("${pts(ScoreWeights.TEMP_IDEAL_MAX)}$NNBSP°C"))
        assertFalse(all.contains('—') || all.contains('–'))
        // Pas d'espace sécable devant une unité.
        assertFalse(Regex("\\d (%|°C|km/h)").containsMatchIn(all))
    }

    @Test
    fun `unites - espaces insecables`() {
        assertEquals("80\u00A0m", formatAltitude(80))
        assertEquals("40\u202F%", percent(40.0))
        assertEquals("18\u202F°C", celsius(18.0))
        assertEquals("60\u202Fkm/h", kmh(60.0))
        assertEquals("-2,5", signed(-2.5))
        assertEquals("+2", signed(2.0))
    }

    @Test
    fun `points - signe retire, virgule decimale, entier sans decimale`() {
        assertEquals("2,5", pts(-2.5))
        assertEquals("7", pts(7.0))
        assertEquals("0,5", pts(0.5))
    }

    @Test
    fun `notes - insecables entre nombre et unite, cotations et routes intactes`() {
        assertEquals("50\u00A0m", nbspUnits("50 m"))
        assertEquals("12\u00A0m, 5\u00A0voies 6a-7a+", nbspUnits("12 m, 5 voies 6a-7a+"))
        assertEquals("1\u00A0voie, 2\u00A0h, 10\u00A0min, 3\u00A0km, 4\u00A0mm", nbspUnits("1 voie, 2 h, 10 min, 3 km, 4 mm"))
        assertEquals("40\u202F% et 18\u202F°C", nbspUnits("40 % et 18 °C"))
        assertEquals("4-8b", nbspUnits("4-8b"))
        assertEquals("RN 165 dir. Quimper", nbspUnits("RN 165 dir. Quimper"))
        // Mot qui commence par une unité : « 3 mois », « 2 hauteurs » restent.
        assertEquals("3 mois, 2 hauteurs", nbspUnits("3 mois, 2 hauteurs"))
    }

    @Test
    fun `grande police - placeholder court et seuil`() {
        assertEquals("Rechercher un secteur", searchPlaceholder(1.0f))
        assertEquals("Rechercher un secteur", searchPlaceholder(1.29f))
        assertEquals("Rechercher", searchPlaceholder(1.3f))
        assertEquals("Rechercher", searchPlaceholder(2.0f))
        assertFalse(isLargeFont(1.15f))
        assertTrue(isLargeFont(2.0f))
    }

    // ── Orientation, roche, liste, recherche ─────────────────────────────────

    @Test
    fun `suggestion d'orientation d'apres le nom`() {
        assertEquals(Orientation.W, suggestOrientation("Face Ouest"))
        assertEquals(Orientation.SE, suggestOrientation("Pilier Sud-Est"))
        assertEquals(Orientation.NW, suggestOrientation("Paroi nord ouest"))
        assertEquals(Orientation.N, suggestOrientation("Éperon NORD"))
        assertEquals(Orientation.E, suggestOrientation("Mur est"))
        assertNull(suggestOrientation("Autoroute"))
        // Mot entier seulement : « Estérel », « Sudiste », « Nordique » ne suggèrent rien.
        assertNull(suggestOrientation("Estérel"))
        assertNull(suggestOrientation("Dalle sudiste"))
        assertNull(suggestOrientation("Nordique"))
    }

    @Test
    fun `texte source de la rose`() {
        assertEquals("Camptocamp ne donne pas d'orientation", sourceOrientationText(null, isImported = true))
        assertEquals("Le topo ne donne pas d'orientation", sourceOrientationText(null, isImported = false))
        assertEquals("Orientation Camptocamp : S", sourceOrientationText(Orientation.S, isImported = true))
        assertEquals("Orientation du topo : NW", sourceOrientationText(Orientation.NW, isImported = false))
    }

    @Test
    fun `roche commune - une seule mention si identique`() {
        assertEquals(RockType.SLOW, commonRockType(listOf(RockType.SLOW, RockType.SLOW)))
        assertNull(commonRockType(listOf(RockType.SLOW, RockType.FAST)))
        assertNull(commonRockType(emptyList()))
    }

    @Test
    fun `meta de ligne - sous-secteurs et altitude sur une ligne`() {
        val sub = SubSector("a", "A", Orientation.S, RockType.FAST)
        val sector = Sector(id = "s", name = "S", latitude = 0.0, longitude = 0.0, altitude = 80, subSectors = List(8) { sub })
        assertEquals("8 sous-secteurs · 80\u00A0m", sectorMeta(sector))
        assertEquals("1 sous-secteur", sectorMeta(sector.copy(altitude = null, subSectors = listOf(sub))))
    }

    @Test
    fun `resultat d'import - une seule ligne secondaire`() {
        val hit = C2cSearchHit(
            summary = C2cWaypointSummary(documentId = 2, elevation = 450),
            title = "Buoux - Autoroute",
            region = "Vaucluse",
            probableParentId = 1,
            probableParentTitle = "Buoux",
        )
        assertEquals("secteur de Buoux · Vaucluse · 450\u00A0m", searchHitSubtitle(hit))
        assertEquals("Vaucluse", searchHitSubtitle(hit.copy(summary = C2cWaypointSummary(documentId = 2), probableParentId = null)))
        assertNull(searchHitSubtitle(hit.copy(summary = C2cWaypointSummary(documentId = 2), region = null, probableParentId = null)))
    }

    // ── Fraîcheur et erreurs ───────────────────────────────────────────────────

    @Test
    fun `fraicheur`() {
        val now = java.time.Instant.parse("2026-12-30T10:05:00Z").toEpochMilli()
        assertEquals(
            "Mis à jour il y a 5 min · tire vers le bas pour actualiser",
            freshnessText("2026-12-30T10:00:00Z", now),
        )
    }

    @Test
    fun `erreur meteo - hors ligne ou service`() {
        assertEquals(ForecastErrorKind.OFFLINE, forecastErrorKind(IOException("x"), online = false))
        assertEquals(ForecastErrorKind.OFFLINE, forecastErrorKind(UnknownHostException(), online = true))
        assertEquals(ForecastErrorKind.OFFLINE, forecastErrorKind(ConnectException(), online = true))
        assertEquals(ForecastErrorKind.SERVICE, forecastErrorKind(IOException("Open-Meteo : HTTP 503"), online = true))
        assertEquals(ForecastErrorKind.SERVICE, forecastErrorKind(SocketTimeoutException(), online = true))
        assertTrue(forecastErrorMessage(ForecastErrorKind.SERVICE).contains("Tu peux réessayer"))
    }

    // ── Import ─────────────────────────────────────────────────────────────────

    @Test
    fun `snackbar d'import - action Suivre seulement si pas encore suivi`() {
        assertEquals(
            ImportSnackbar("Importé. Tu peux le suivre pour recevoir les alertes.", "Suivre"),
            importSnackbar(alreadyFollowed = false),
        )
        assertNull(importSnackbar(alreadyFollowed = true).actionLabel)
    }
}
