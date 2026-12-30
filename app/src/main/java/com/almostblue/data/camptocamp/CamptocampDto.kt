package com.almostblue.data.camptocamp

import java.io.IOException
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/**
 * DTO de l'API Camptocamp v6 (`api.camptocamp.org`), calqués sur des réponses réelles
 * de `GET /waypoints/{id}` et `GET /waypoints?wtyp=climbing_outdoor&q=`.
 * Valeurs possibles (`c2corg_api/models/common/attributes.py`) :
 * - orientations : N, NE, E, SE, S, SW, W, NW
 * - rock_types : basalte, calcaire, conglomerat, craie, gneiss, gres, granit, migmatite,
 *   mollasse_calcaire, pouding, quartzite, rhyolite, schiste, trachyte, artificial
 */

@Serializable
data class C2cLocale(val lang: String, val title: String? = null, val summary: String? = null)

/** `geom` est une chaîne GeoJSON (Point) en EPSG:3857. */
@Serializable
data class C2cGeometry(val geom: String? = null)

@Serializable
data class C2cLicense(
    val id: String? = null,
    val url: String? = null,
    @SerialName("attribution_url") val attributionUrl: String? = null,
)

/** Zone géographique rattachée à un document (`area_type` : country, admin_limits, range). */
@Serializable
data class C2cArea(
    @SerialName("document_id") val documentId: Long,
    @SerialName("area_type") val areaType: String? = null,
    val locales: List<C2cLocale> = emptyList(),
)

/**
 * Résumé d'un waypoint : résultats de recherche et associations. Sans orientation, sans
 * roche et sans lien parent/enfant (l'API n'en donne aucun dans les listes).
 */
@Serializable
data class C2cWaypointSummary(
    @SerialName("document_id") val documentId: Long,
    @SerialName("waypoint_type") val waypointType: String? = null,
    val elevation: Int? = null,
    val geometry: C2cGeometry? = null,
    val locales: List<C2cLocale> = emptyList(),
    val areas: List<C2cArea> = emptyList(),
)

@Serializable
data class C2cAssociations(
    @SerialName("waypoint_children") val waypointChildren: List<C2cWaypointSummary> = emptyList(),
)

/** Document complet `GET /waypoints/{id}`. */
@Serializable
data class C2cWaypoint(
    @SerialName("document_id") val documentId: Long,
    @SerialName("waypoint_type") val waypointType: String? = null,
    val elevation: Int? = null,
    val geometry: C2cGeometry? = null,
    val locales: List<C2cLocale> = emptyList(),
    val orientations: List<String>? = null,
    @SerialName("rock_types") val rockTypes: List<String>? = null,
    @SerialName("rain_proof") val rainProof: String? = null,
    @SerialName("best_periods") val bestPeriods: List<String>? = null,
    val license: C2cLicense? = null,
    val associations: C2cAssociations = C2cAssociations(),
)

@Serializable
private data class C2cSearchResponse(val documents: List<C2cWaypointSummary> = emptyList(), val total: Int = 0)

private val json = Json { ignoreUnknownKeys = true }

private inline fun <T> decode(what: String, block: () -> T): T =
    try {
        block()
    } catch (e: SerializationException) {
        throw IOException("Camptocamp : réponse invalide ($what)", e)
    } catch (e: IllegalArgumentException) {
        throw IOException("Camptocamp : réponse invalide ($what)", e)
    }

fun parseC2cWaypoint(body: String): C2cWaypoint =
    decode("waypoint") { json.decodeFromString<C2cWaypoint>(body) }

fun parseC2cSearch(body: String): List<C2cWaypointSummary> =
    decode("recherche") { json.decodeFromString<C2cSearchResponse>(body).documents }

// ── Géométrie ────────────────────────────────────────────────────────────────

data class LatLon(val latitude: Double, val longitude: Double)

private const val EARTH_RADIUS_M = 6378137.0

/** Web Mercator (EPSG:3857, mètres) → WGS84 (EPSG:4326, degrés). */
fun webMercatorToWgs84(x: Double, y: Double): LatLon = LatLon(
    latitude = (2 * atan(exp(y / EARTH_RADIUS_M)) - PI / 2) * 180 / PI,
    longitude = x / EARTH_RADIUS_M * 180 / PI,
)

/** Point GeoJSON EPSG:3857 de [C2cGeometry.geom] → WGS84 ; null si absent ou illisible. */
fun C2cGeometry?.toLatLon(): LatLon? {
    val geom = this?.geom ?: return null
    return try {
        val obj = json.parseToJsonElement(geom) as? JsonObject ?: return null
        if (obj["type"]?.jsonPrimitive?.content != "Point") return null
        val coords = obj["coordinates"]?.jsonArray as? JsonArray ?: return null
        webMercatorToWgs84(coords[0].jsonPrimitive.double, coords[1].jsonPrimitive.double)
    } catch (e: RuntimeException) {
        null
    }
}

/** Titre : français, sinon anglais, sinon le premier disponible. */
fun List<C2cLocale>.bestTitle(): String? =
    (firstOrNull { it.lang == "fr" } ?: firstOrNull { it.lang == "en" } ?: firstOrNull())?.title?.trim()

/** Région affichable : département ou équivalent (admin_limits), sinon massif, sinon pays. */
fun C2cWaypointSummary.region(): String? =
    listOf("admin_limits", "range", "country").firstNotNullOfOrNull { type ->
        areas.firstOrNull { it.areaType == type }?.locales?.bestTitle()
    }
