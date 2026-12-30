package com.almostblue.domain

import com.almostblue.data.Sector
import com.almostblue.data.SubSector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SectorSearchTest {

    private fun sector(id: String, name: String, vararg subs: String) = Sector(
        id = id, name = name, latitude = 0.0, longitude = 0.0,
        subSectors = subs.mapIndexed { i, n -> SubSector("$id-$i", n, Orientation.S, RockType.FAST) },
    )

    private val all = listOf(
        sector("imperatrice", "L'Impératrice", "Grand Toit", "Le Fennec"),
        sector("pen-hir", "Pointe de Pen-Hir", "Dalle des débutants", "Gwen ha du"),
        sector("verdon", "Verdon — Escalès", "Luna Bong"),
    )

    private fun ids(query: String) = filterSectors(all, query).map { it.sector.id }

    @Test
    fun `recherche vide ou blanche - tout, dans l'ordre, sans sous-secteur mis en avant`() {
        for (q in listOf("", "   ")) {
            val r = filterSectors(all, q)
            assertEquals(listOf("imperatrice", "pen-hir", "verdon"), r.map { it.sector.id })
            assertTrue(r.all { it.matchedSubSectors.isEmpty() })
        }
    }

    @Test
    fun `sans accents ni casse sur le nom du secteur`() {
        assertEquals(listOf("imperatrice"), ids("imperatrice"))
        assertEquals(listOf("imperatrice"), ids("IMPÉRATRICE"))
        assertEquals(listOf("verdon"), ids("escales"))
    }

    @Test
    fun `apostrophe typographique equivalente a l'apostrophe droite`() {
        assertEquals(listOf("imperatrice"), ids("l’imp"))
    }

    @Test
    fun `sous-secteur qui correspond - le parent remonte avec le sous-secteur`() {
        val r = filterSectors(all, "debutant")
        assertEquals(listOf("pen-hir"), r.map { it.sector.id })
        assertEquals(listOf("Dalle des débutants"), r.single().matchedSubSectors.map { it.name })
    }

    @Test
    fun `nom du secteur seul - aucun sous-secteur mis en avant`() {
        assertTrue(filterSectors(all, "pen-hir").single().matchedSubSectors.isEmpty())
    }

    @Test
    fun `correspondances multiples - ordre d'entree preserve`() {
        // « an » : Grand Toit et Dalle des débutants (sous-secteurs), pas Verdon
        assertEquals(listOf("imperatrice", "pen-hir"), ids("an"))
    }

    @Test
    fun `espaces en trop ignores`() {
        assertEquals(listOf("imperatrice"), ids("  grand   toit "))
    }

    @Test
    fun `aucune correspondance - liste vide`() {
        assertTrue(filterSectors(all, "buoux").isEmpty())
    }

    @Test
    fun `normalisation - ligatures et accents`() {
        assertEquals("coeur d'escales", normalizeForSearch("Cœur d’Escalès"))
    }
}
