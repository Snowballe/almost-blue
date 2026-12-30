package com.almostblue.ui.screens

import com.almostblue.data.Sector
import com.almostblue.data.SubSector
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
    fun `explication - 6 lignes, valeurs tirees de ScoreWeights, pas de tiret long`() {
        val lines = scoreExplanationLines()
        assertEquals(6, lines.size)
        val all = lines.joinToString("\n")
        assertTrue(all.contains("${pts(ScoreWeights.THRESHOLD_GOOD)} et plus : grimpable"))
        assertTrue(all.contains("de ${pts(ScoreWeights.THRESHOLD_OK)} à ${pts(ScoreWeights.THRESHOLD_GOOD)} : incertain"))
        assertTrue(all.contains("${pts(ScoreWeights.FAST_RESERVED_PENALTY)} point de réserve"))
        assertTrue(all.contains("${pts(ScoreWeights.WIND_STRONG_THRESHOLD)} km/h"))
        assertFalse(all.contains('—') || all.contains('–'))
    }

    @Test
    fun `points - signe retire, virgule decimale, entier sans decimale`() {
        assertEquals("2,5", pts(-2.5))
        assertEquals("7", pts(7.0))
        assertEquals("0,5", pts(0.5))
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
