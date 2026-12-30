package com.almostblue.domain

import kotlin.math.hypot

/** Point à l'écran, en pixels (sortie de `projection.toScreenLocation`). */
data class ScreenPoint(val x: Double, val y: Double)

/**
 * IDs des pins à moins de [radiusPx] du tap, du plus proche au plus lointain.
 * Un seul : on ouvre ce secteur. Plusieurs : pins superposés, on propose la liste.
 */
fun pinsNear(tap: ScreenPoint, pins: List<Pair<String, ScreenPoint>>, radiusPx: Double): List<String> =
    pins.asSequence()
        .map { (id, p) -> id to hypot(p.x - tap.x, p.y - tap.y) }
        .filter { (_, distance) -> distance <= radiusPx }
        .sortedBy { (_, distance) -> distance }
        .map { (id, _) -> id }
        .toList()
