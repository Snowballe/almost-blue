package com.almostblue.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/** Port 1:1 de spec/__tests__/utils/orientationUtils.test.ts. */
class OrientationUtilsTest {

    @Test
    fun `label - notation des topos, sans fleche`() {
        for (o in Orientation.entries) {
            assertEquals(o.name, o.label)
        }
    }

    @Test
    fun `ordre des entrees - 45 degres par cran depuis le nord (OrientationLabel)`() {
        assertEquals(
            listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW"),
            Orientation.entries.map { it.name },
        )
    }

    @Test
    fun `noms francais exacts`() {
        val expected = mapOf(
            Orientation.N to "Nord", Orientation.NE to "Nord-Est", Orientation.E to "Est",
            Orientation.SE to "Sud-Est", Orientation.S to "Sud", Orientation.SW to "Sud-Ouest",
            Orientation.W to "Ouest", Orientation.NW to "Nord-Ouest",
        )
        for ((o, name) in expected) {
            assertEquals(name, o.frenchName)
        }
    }
}
