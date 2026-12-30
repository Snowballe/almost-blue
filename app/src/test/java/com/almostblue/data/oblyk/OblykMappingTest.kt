package com.almostblue.data.oblyk

import com.almostblue.domain.Orientation
import com.almostblue.domain.RockType
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

fun oblykFixture(name: String): String =
    requireNotNull(OblykMappingTest::class.java.getResource("/oblyk/$name")) { "fixture $name absente" }.readText()

class OblykMappingTest {

    private val crag = parseOblykCrag(oblykFixture("crag_detail.json"))
    private val sectors = parseOblykCragSectors(oblykFixture("crag_sectors.json"))

    // ── Parsing ──────────────────────────────────────────────────────────────

    @Test
    fun `detail de falaise - decimales Rails en chaine`() {
        assertEquals(3L, crag.id)
        assertEquals(48.258449, crag.latitude.decimalOrNull()!!, 1e-9)
        assertEquals(-4.621312, crag.longitude.decimalOrNull()!!, 1e-9)
        assertEquals(listOf("quartzite", "sandstone"), crag.rocks)
        assertEquals(listOf(Orientation.N, Orientation.SW, Orientation.W), crag.orientations())
    }

    @Test
    fun `secteurs - faces nulles et GPS nul acceptes`() {
        assertEquals(listOf(11L, 12L, 13L), sectors.map { it.id })
        assertNull(sectors[1].latitude.decimalOrNull())
        assertEquals(emptyList<Orientation>(), sectors[2].orientations())
    }

    @Test
    fun `recherche JSON-API - attributs extraits`() {
        val hits = parseOblykCragSearch(oblykFixture("crag_search.json"))
        assertEquals(1, hits.size)
        assertEquals("Buoux", hits[0].name)
        assertEquals(listOf("limestone"), hits[0].rocks)
    }

    @Test
    fun `recherche - corps vide (204) donne une liste vide`() {
        assertEquals(emptyList<OblykCragDto>(), parseOblykCragSearch(""))
    }

    @Test
    fun `reponse illisible - IOException`() {
        assertThrows(IOException::class.java) { parseOblykCrag("{\"name\": \"sans id\"}") }
        assertThrows(IOException::class.java) { parseOblykCragSectors("<html>") }
    }

    @Test
    fun `decimal - nombre JSON accepte aussi`() {
        val c = parseOblykCrag("""{"id": 1, "name": "x", "latitude": 44.5, "longitude": 5, "elevation": null}""")
        assertEquals(44.5, c.latitude.decimalOrNull()!!, 0.0)
        assertEquals(5.0, c.longitude.decimalOrNull()!!, 0.0)
        assertNull(c.elevation.decimalOrNull())
    }

    // ── Roche ────────────────────────────────────────────────────────────────

    @Test
    fun `roche - la moins bonne l'emporte`() {
        assertEquals(OblykRockClass.FAST, oblykRockClass(listOf("granite")))
        assertEquals(OblykRockClass.FAST_RESERVED, oblykRockClass(listOf("granite", "sandstone")))
        assertEquals(OblykRockClass.SLOW, oblykRockClass(listOf("granite", "limestone", "sandstone")))
        assertEquals(OblykRockClass.SLOW, oblykRockClass(listOf("serpentinite")))
    }

    @Test
    fun `roche - inconnue, resine seule ou absente donne SLOW`() {
        assertEquals(OblykRockClass.SLOW, oblykRockClass(null))
        assertEquals(OblykRockClass.SLOW, oblykRockClass(emptyList()))
        assertEquals(OblykRockClass.SLOW, oblykRockClass(listOf("resin")))
        assertEquals(OblykRockClass.SLOW, oblykRockClass(listOf("kryptonite")))
        assertEquals(OblykRockClass.FAST, oblykRockClass(listOf("resin", "granite")))
    }

    @Test
    fun `roche - classe Oblyk vers RockType en 1 pour 1`() {
        assertEquals(RockType.FAST, OblykRockClass.FAST.toRockType())
        assertEquals(RockType.FAST_RESERVED, OblykRockClass.FAST_RESERVED.toRockType())
        assertEquals(RockType.SLOW, OblykRockClass.SLOW.toRockType())
    }

    // ── Falaise → Sector ─────────────────────────────────────────────────────

    @Test
    fun `falaise - GPS, altitude et notes de la falaise`() {
        val sector = mapOblykCrag(crag, sectors)!!
        assertEquals("oblyk:crag:3", sector.id)
        assertEquals("Pointe de Pen-Hir", sector.name)
        assertEquals(48.258449, sector.latitude, 1e-9)
        assertEquals(-4.621312, sector.longitude, 1e-9)
        assertEquals(50, sector.altitude)
        assertEquals("Camaret-sur-Mer, Finistère", sector.notes)
    }

    @Test
    fun `secteurs - un sous-secteur par face, faces de la falaise par defaut`() {
        val subs = mapOblykCrag(crag, sectors)!!.subSectors
        assertEquals(
            listOf(
                "oblyk:crag:3:sector:11:SW",
                "oblyk:crag:3:sector:11:W",
                "oblyk:crag:3:sector:12:N",
                // secteur 13 sans face : hérite N, SW, W de la falaise
                "oblyk:crag:3:sector:13:N",
                "oblyk:crag:3:sector:13:SW",
                "oblyk:crag:3:sector:13:W",
            ),
            subs.map { it.id },
        )
        assertEquals(listOf("Grande falaise (SW)", "Grande falaise (W)", "Menhir"), subs.take(3).map { it.name })
        assertEquals("Grandes voies, attention à la marée.", subs[0].notes)
        assertNull("description vide → pas de notes", subs[2].notes)
        // quartzite + grès → FAST_RESERVED
        assertTrue(subs.all { it.rockType == RockType.FAST_RESERVED })
    }

    @Test
    fun `falaise sans secteur - sous-secteurs sur les faces de la falaise`() {
        val subs = mapOblykCrag(crag, emptyList())!!.subSectors
        assertEquals(listOf("oblyk:crag:3:face:N", "oblyk:crag:3:face:SW", "oblyk:crag:3:face:W"), subs.map { it.id })
        assertEquals("Pointe de Pen-Hir (N)", subs[0].name)
    }

    @Test
    fun `aucune face nulle part - secteur ignore`() {
        val noFaces = crag.copy(north = false, southWest = false, west = null)
        val subs = mapOblykCrag(noFaces, sectors)!!.subSectors
        assertEquals(listOf("oblyk:crag:3:sector:11:SW", "oblyk:crag:3:sector:11:W", "oblyk:crag:3:sector:12:N"), subs.map { it.id })
    }

    @Test
    fun `falaise sans GPS - null`() {
        assertNull(mapOblykCrag(crag.copy(latitude = null), sectors))
    }

    @Test
    fun `recherche Buoux - calcaire SLOW, faces SE et S`() {
        val buoux = mapOblykCrag(parseOblykCragSearch(oblykFixture("crag_search.json"))[0], emptyList())!!
        assertEquals(420, buoux.altitude)
        assertEquals(listOf(Orientation.SE, Orientation.S), buoux.subSectors.map { it.orientation })
        assertTrue(buoux.subSectors.all { it.rockType == RockType.SLOW })
    }
}
