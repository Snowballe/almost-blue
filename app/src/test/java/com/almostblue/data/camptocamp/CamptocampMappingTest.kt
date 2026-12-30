package com.almostblue.data.camptocamp

import com.almostblue.domain.Orientation
import com.almostblue.domain.RockType
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

fun c2cFixture(name: String): String =
    requireNotNull(CamptocampMappingTest::class.java.getResource("/camptocamp/$name")) { "fixture $name absente" }.readText()

class CamptocampMappingTest {

    // Réponse réelle de GET /waypoints/102357 (élaguée), et enfant synthétique
    private val site = parseC2cWaypoint(c2cFixture("waypoint_site_buoux.json"))
    private val child = parseC2cWaypoint(c2cFixture("waypoint_child_synthetic.json"))

    // ── Parsing (réponses réelles) ───────────────────────────────────────────

    @Test
    fun `site reel - champs utiles lus`() {
        assertEquals(102357L, site.documentId)
        assertEquals("climbing_outdoor", site.waypointType)
        assertEquals("Buoux", site.locales.bestTitle())
        assertEquals(listOf("SE", "SW", "W", "S"), site.orientations)
        assertEquals(listOf("calcaire", "mollasse_calcaire"), site.rockTypes)
        assertEquals(450, site.elevation)
        assertEquals("CC-BY-SA-3.0", site.license?.id)
        assertEquals(12, site.associations.waypointChildren.size)
        assertTrue(site.associations.waypointChildren.all { it.waypointType == "climbing_outdoor" })
    }

    @Test
    fun `recherche reelle - resumes sans orientation`() {
        val hits = parseC2cSearch(c2cFixture("waypoints_search_buoux.json"))
        assertEquals(5, hits.size)
        assertEquals(102357L, hits[0].documentId)
        assertTrue(hits.all { it.geometry.toLatLon() != null })
    }

    @Test
    fun `reponse illisible - IOException`() {
        assertThrows(IOException::class.java) { parseC2cWaypoint("{\"locales\": []}") }
        assertThrows(IOException::class.java) { parseC2cSearch("<html>") }
    }

    // ── Géométrie ────────────────────────────────────────────────────────────

    @Test
    fun `EPSG 3857 vers WGS84 - Buoux`() {
        val p = site.geometry.toLatLon()!!
        // OSM « Escalade Buoux » : 43.8272, 5.3858
        assertEquals(43.83, p.latitude, 0.01)
        assertEquals(5.381, p.longitude, 0.01)
    }

    @Test
    fun `EPSG 3857 - origine et hemisphere ouest`() {
        assertEquals(LatLon(0.0, 0.0), webMercatorToWgs84(0.0, 0.0))
        // Pen-Hir ≈ 48.2584, -4.6213
        val p = webMercatorToWgs84(-514440.8, 6149951.6)
        assertEquals(48.2584, p.latitude, 1e-4)
        assertEquals(-4.6213, p.longitude, 1e-4)
    }

    @Test
    fun `geometrie absente ou illisible - null`() {
        assertNull((null as C2cGeometry?).toLatLon())
        assertNull(C2cGeometry("pas du json").toLatLon())
        assertNull(C2cGeometry("""{"type": "LineString", "coordinates": [[0, 0], [1, 1]]}""").toLatLon())
    }

    // ── Roche ────────────────────────────────────────────────────────────────

    @Test
    fun `roche - la moins bonne l'emporte`() {
        assertEquals(RockType.FAST, c2cRockTypeOrNull(listOf("granit", "quartzite")))
        assertEquals(RockType.FAST_RESERVED, c2cRockTypeOrNull(listOf("granit", "gres")))
        assertEquals(RockType.SLOW, c2cRockTypeOrNull(listOf("gres", "calcaire", "granit")))
        assertEquals(RockType.SLOW, c2cRockTypeOrNull(listOf("calcaire", "mollasse_calcaire")))
    }

    @Test
    fun `roche - inconnue, artificielle ou absente donne null`() {
        assertNull(c2cRockTypeOrNull(null))
        assertNull(c2cRockTypeOrNull(listOf("artificial")))
        assertNull(c2cRockTypeOrNull(listOf("kryptonite")))
        assertEquals(RockType.FAST, c2cRockTypeOrNull(listOf("artificial", "granit")))
    }

    // ── Site → Sector ────────────────────────────────────────────────────────

    @Test
    fun `site - GPS converti, altitude, attribution`() {
        val result = mapC2cSite(site, listOf(child))!!
        assertEquals("c2c:site:102357", result.sector.id)
        assertEquals("Buoux", result.sector.name)
        assertEquals(43.83, result.sector.latitude, 0.01)
        assertEquals(450, result.sector.altitude)
        val attribution = result.attributions.first()
        assertEquals("https://www.camptocamp.org/waypoints/102357", attribution.documentUrl)
        assertEquals("https://www.camptocamp.org/waypoints/history/102357/en", attribution.attributionUrl)
        assertEquals("https://creativecommons.org/licenses/by-sa/3.0/", attribution.licenseUrl)
        assertEquals(listOf(102357L, 103119L), result.attributions.map { it.documentId })
    }

    @Test
    fun `enfant - un sous-secteur par orientation, prefixe du site retire, roche du site heritee`() {
        val subs = mapC2cSite(site, listOf(child))!!.sector.subSectors
        assertEquals(listOf("c2c:site:102357:sector:103119:S", "c2c:site:102357:sector:103119:SW"), subs.map { it.id })
        assertEquals(listOf("Autoroute (S)", "Autoroute (SW)"), subs.map { it.name })
        assertEquals(listOf(Orientation.S, Orientation.SW), subs.map { it.orientation })
        // l'enfant n'a pas de roche : calcaire du site → SLOW
        assertTrue(subs.all { it.rockType == RockType.SLOW })
    }

    @Test
    fun `enfant - sa propre roche prime`() {
        val granite = child.copy(rockTypes = listOf("granit"))
        assertTrue(mapC2cSite(site, listOf(granite))!!.sector.subSectors.all { it.rockType == RockType.FAST })
    }

    @Test
    fun `enfant sans orientation - ignore et signale, sans heriter du site`() {
        val blind = child.copy(documentId = 103120, orientations = null)
        val result = mapC2cSite(site, listOf(child, blind))!!
        assertEquals(2, result.sector.subSectors.size)
        assertEquals(listOf("Autoroute"), result.skipped)
    }

    @Test
    fun `site sans enfant - sous-secteurs sur les orientations du site`() {
        val alone = site.copy(associations = C2cAssociations())
        val subs = mapC2cSite(alone, emptyList())!!.sector.subSectors
        assertEquals(
            listOf("c2c:site:102357:face:SE", "c2c:site:102357:face:S", "c2c:site:102357:face:SW", "c2c:site:102357:face:W"),
            subs.map { it.id },
        )
        assertEquals("Buoux (SE)", subs[0].name)
    }

    @Test
    fun `site sans enfant ni orientation - signale`() {
        val result = mapC2cSite(site.copy(orientations = emptyList()), emptyList())!!
        assertTrue(result.sector.subSectors.isEmpty())
        assertEquals(listOf("Buoux"), result.skipped)
    }

    @Test
    fun `site sans roche connue - SLOW`() {
        val subs = mapC2cSite(site.copy(rockTypes = null), listOf(child))!!.sector.subSectors
        assertTrue(subs.all { it.rockType == RockType.SLOW })
    }

    @Test
    fun `site sans GPS - null`() {
        assertNull(mapC2cSite(site.copy(geometry = null), emptyList()))
    }
}
