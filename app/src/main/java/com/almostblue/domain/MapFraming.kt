package com.almostblue.domain

/**
 * Cadrage automatique de la carte sur les secteurs (logique pure, sans MapLibre).
 *
 * La caméra est recadrée au premier chargement, puis seulement quand la liste change
 * de façon notable, et jamais après un déplacement manuel de l'utilisateur.
 */

data class GeoBounds(val south: Double, val west: Double, val north: Double, val east: Double) {
    val latSpan get() = north - south
    val lonSpan get() = east - west

    fun contains(other: GeoBounds) =
        other.south >= south && other.north <= north && other.west >= west && other.east <= east

    /** Élargit de [fraction] de l'étendue de chaque côté (au moins [minDegrees]). */
    fun expandedBy(fraction: Double, minDegrees: Double = MapFraming.MIN_TOLERANCE_DEGREES): GeoBounds {
        val dLat = maxOf(latSpan * fraction, minDegrees)
        val dLon = maxOf(lonSpan * fraction, minDegrees)
        return GeoBounds(south - dLat, west - dLon, north + dLat, east + dLon)
    }
}

object MapFraming {
    /** Une nouvelle liste qui dépasse le cadrage précédent de plus de 10 % de son étendue est notable. */
    const val OUTSIDE_TOLERANCE = 0.10

    /** Une nouvelle liste dont l'étendue fait moins de la moitié de la précédente est notable (zoom possible). */
    const val SHRINK_RATIO = 0.5

    /** Tolérance minimale, en degrés (~1 km), pour les listes très resserrées ou d'un seul secteur. */
    const val MIN_TOLERANCE_DEGREES = 0.01
}

/** Boîte englobante de points (latitude, longitude) ; null si la liste est vide. */
fun boundsOf(points: List<Pair<Double, Double>>): GeoBounds? {
    if (points.isEmpty()) return null
    return GeoBounds(
        south = points.minOf { it.first },
        west = points.minOf { it.second },
        north = points.maxOf { it.first },
        east = points.maxOf { it.second },
    )
}

/**
 * Faut-il recadrer ? [lastFramed] : boîte du dernier cadrage automatique (null au premier
 * chargement) ; [userMoved] : l'utilisateur a déplacé la carte à la main depuis.
 */
fun shouldReframe(lastFramed: GeoBounds?, next: GeoBounds?, userMoved: Boolean): Boolean {
    if (next == null || userMoved) return false
    if (lastFramed == null) return true
    if (!lastFramed.expandedBy(MapFraming.OUTSIDE_TOLERANCE).contains(next)) return true
    val shrunk = maxOf(next.latSpan, next.lonSpan) < MapFraming.SHRINK_RATIO * maxOf(lastFramed.latSpan, lastFramed.lonSpan)
    return shrunk
}
