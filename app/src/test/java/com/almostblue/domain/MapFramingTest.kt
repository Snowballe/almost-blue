package com.almostblue.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapFramingTest {

    // Bretagne (Primel, Pen-Hir, Impératrice) + deux sites près de Nantes
    private val bretagne = listOf(48.7166 to -3.8179, 48.2584 to -4.6213, 48.3884 to -4.3765)
    private val nantes = listOf(47.30 to -1.70, 47.20 to -1.40)
    private val sud = listOf(43.8297 to 5.3858, 43.7693 to 6.3956)

    @Test
    fun `boite englobante - dynamique, vide donne null`() {
        val b = boundsOf(bretagne + nantes)!!
        assertEquals(GeoBounds(47.20, -4.6213, 48.7166, -1.40), b)
        assertNull(boundsOf(emptyList()))
    }

    @Test
    fun `premier chargement - toujours cadrer, sauf liste vide`() {
        assertTrue(shouldReframe(null, boundsOf(bretagne), userMoved = false))
        assertFalse(shouldReframe(null, null, userMoved = false))
    }

    @Test
    fun `geste utilisateur - plus jamais de recadrage automatique`() {
        assertFalse(shouldReframe(null, boundsOf(bretagne), userMoved = true))
        assertFalse(shouldReframe(boundsOf(bretagne), boundsOf(bretagne + sud), userMoved = true))
    }

    @Test
    fun `secteur ajoute hors du cadrage - recadrer`() {
        assertTrue(shouldReframe(boundsOf(bretagne), boundsOf(bretagne + nantes), userMoved = false))
    }

    @Test
    fun `liste qui retrecit fortement - recadrer (suppression du sud)`() {
        assertTrue(shouldReframe(boundsOf(bretagne + nantes + sud), boundsOf(bretagne + nantes), userMoved = false))
    }

    @Test
    fun `petit changement dans le cadrage - pas de recadrage`() {
        val framed = boundsOf(bretagne + nantes)
        assertFalse(shouldReframe(framed, framed, userMoved = false))
        // Un site de plus au milieu de la Bretagne ne change pas le cadrage
        assertFalse(shouldReframe(framed, boundsOf(bretagne + nantes + listOf(48.0 to -3.0)), userMoved = false))
        // Un léger débord (moins de 10 % de l'étendue) non plus
        assertFalse(shouldReframe(framed, boundsOf(bretagne + nantes + listOf(48.80 to -3.0)), userMoved = false))
    }

    @Test
    fun `un seul secteur - tolerance minimale, pas de division par une etendue nulle`() {
        val one = boundsOf(listOf(48.0 to -3.0))!!
        assertFalse(shouldReframe(one, boundsOf(listOf(48.005 to -3.0)), userMoved = false))
        assertTrue(shouldReframe(one, boundsOf(listOf(48.5 to -3.0)), userMoved = false))
    }
}
