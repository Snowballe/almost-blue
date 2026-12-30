package com.almostblue.data.camptocamp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sur des réponses réelles de GET /waypoints?wtyp=climbing_outdoor&q=… */
class CamptocampSearchTest {

    private fun hits(fixture: String) = toSearchHits(parseC2cSearch(c2cFixture(fixture)))

    @Test
    fun `buoux - site racine non marque, secteurs rattaches au site`() {
        val hits = hits("waypoints_search_buoux.json")
        val site = hits.first { it.summary.documentId == 102357L }
        assertFalse(site.isProbableSector)
        val dsf = hits.first { it.title == "Buoux - DSF" }
        assertTrue(dsf.isProbableSector)
        assertEquals(102357L, dsf.probableParentId)
        assertEquals("Buoux", dsf.probableParentTitle)
        assertEquals(4, hits.count { it.isProbableSector })
    }

    @Test
    fun `pen-hir - 7 secteurs sous le site`() {
        val hits = hits("waypoints_search_pen_hir.json")
        assertEquals(listOf(102193L), hits.filterNot { it.isProbableSector }.map { it.summary.documentId })
        assertTrue(hits.filter { it.isProbableSector }.all { it.probableParentId == 102193L })
        assertEquals(7, hits.count { it.isProbableSector })
    }

    @Test
    fun `morgiou - prefixe absent de la liste, rien de marque`() {
        // « Calanques - Morgiou - X » : le site s'appelle « Calanque de Morgiou »
        assertTrue(hits("waypoints_search_morgiou.json").none { it.isProbableSector })
    }

    @Test
    fun `region - departement, sinon massif, sinon pays, sinon null`() {
        val buoux = hits("waypoints_search_buoux.json").first()
        assertEquals("Vaucluse", buoux.region)
        val summary = buoux.summary
        assertEquals("Luberon - Baronnies - Saoû", summary.copy(areas = summary.areas.filter { it.areaType != "admin_limits" }).region())
        assertEquals("France", summary.copy(areas = summary.areas.filter { it.areaType == "country" }).region())
        assertNull(summary.copy(areas = emptyList()).region())
        // Morgiou réel : des résultats sans département retombent sur le massif ou le pays
        val morgiou = hits("waypoints_search_morgiou.json")
        val noDept = morgiou.filter { h -> h.summary.areas.none { it.areaType == "admin_limits" } }
        assertTrue(noDept.isNotEmpty())
        assertTrue(noDept.all { it.region != null && it.region != "Bouches-du-Rhône" })
    }

    @Test
    fun `titre sans parent ni tiret - non marque, pas d'auto-reference`() {
        val loc = listOf(C2cLocale("fr", "A - A"))
        val hits = toSearchHits(
            listOf(
                C2cWaypointSummary(1, locales = listOf(C2cLocale("fr", "A"))),
                C2cWaypointSummary(2, locales = loc),
                C2cWaypointSummary(3, locales = listOf(C2cLocale("fr", "B"))),
            ),
        )
        assertEquals(listOf(null, 1L, null), hits.map { it.probableParentId })
    }
}
