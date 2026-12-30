package com.almostblue.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapHitTestTest {

    private val radius = 63.0 // 24 dp à 2,625 px/dp

    @Test
    fun `aucun pin dans le rayon - liste vide`() {
        assertTrue(pinsNear(ScreenPoint(0.0, 0.0), listOf("a" to ScreenPoint(100.0, 0.0)), radius).isEmpty())
    }

    @Test
    fun `un seul pin - ouvert directement`() {
        val pins = listOf("a" to ScreenPoint(10.0, 10.0), "b" to ScreenPoint(300.0, 300.0))
        assertEquals(listOf("a"), pinsNear(ScreenPoint(0.0, 0.0), pins, radius))
    }

    @Test
    fun `pins superposes - tous rendus, du plus proche au plus lointain`() {
        // Pont Caffino et Roche Ballue au cadrage par défaut : environ 30 px d'écart
        val pins = listOf(
            "roche-ballue" to ScreenPoint(130.0, 100.0),
            "pont-caffino" to ScreenPoint(100.0, 100.0),
            "loin" to ScreenPoint(400.0, 100.0),
        )
        assertEquals(listOf("pont-caffino", "roche-ballue"), pinsNear(ScreenPoint(105.0, 100.0), pins, radius))
    }

    @Test
    fun `bord du rayon inclus, au-dela exclu`() {
        val pins = listOf("bord" to ScreenPoint(radius, 0.0), "dehors" to ScreenPoint(radius + 0.1, 0.0))
        assertEquals(listOf("bord"), pinsNear(ScreenPoint(0.0, 0.0), pins, radius))
    }

    @Test
    fun `meme position GPS - les deux pins proposes`() {
        val same = ScreenPoint(50.0, 50.0)
        assertEquals(setOf("a", "b"), pinsNear(same, listOf("a" to same, "b" to same), radius).toSet())
    }
}
