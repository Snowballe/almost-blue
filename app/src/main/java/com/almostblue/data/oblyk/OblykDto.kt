package com.almostblue.data.oblyk

import java.io.IOException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/**
 * DTO des réponses oblyk-api, calqués sur les sérialiseurs Rails :
 * `Crag#summary_to_json` / `detail_to_json`, `CragSerializer` (JSON:API, recherche)
 * et `CragSector#summary_to_json`. Seuls les champs utiles à Almost Blue sont lus.
 *
 * Les colonnes `decimal` (latitude, longitude, elevation) sortent en chaîne
 * (`"48.716648"`) car ActiveSupport encode les BigDecimal ainsi : on accepte
 * chaîne ou nombre.
 */

@Serializable
data class OblykCragDto(
    val id: Long,
    val name: String,
    val latitude: JsonElement? = null,
    val longitude: JsonElement? = null,
    val elevation: JsonElement? = null,
    val rocks: List<String>? = null,
    val city: String? = null,
    val region: String? = null,
    val north: Boolean? = null,
    @SerialName("north_east") val northEast: Boolean? = null,
    val east: Boolean? = null,
    @SerialName("south_east") val southEast: Boolean? = null,
    val south: Boolean? = null,
    @SerialName("south_west") val southWest: Boolean? = null,
    val west: Boolean? = null,
    @SerialName("north_west") val northWest: Boolean? = null,
) : OblykFaces {
    override val faceFlags get() = listOf(north, northEast, east, southEast, south, southWest, west, northWest)
}

@Serializable
data class OblykCragSectorDto(
    val id: Long,
    @SerialName("crag_id") val cragId: Long? = null,
    val name: String,
    val description: String? = null,
    val latitude: JsonElement? = null,
    val longitude: JsonElement? = null,
    val elevation: JsonElement? = null,
    val north: Boolean? = null,
    @SerialName("north_east") val northEast: Boolean? = null,
    val east: Boolean? = null,
    @SerialName("south_east") val southEast: Boolean? = null,
    val south: Boolean? = null,
    @SerialName("south_west") val southWest: Boolean? = null,
    val west: Boolean? = null,
    @SerialName("north_west") val northWest: Boolean? = null,
) : OblykFaces {
    override val faceFlags get() = listOf(north, northEast, east, southEast, south, southWest, west, northWest)
}

/** Les 8 booléens d'orientation d'Oblyk, dans l'ordre de [com.almostblue.domain.Orientation]. */
interface OblykFaces {
    val faceFlags: List<Boolean?>
}

/** Enveloppe JSON:API de `GET /crags/search` (jsonapi-serializer). */
@Serializable
private data class JsonApiCollection(val data: List<JsonApiResource> = emptyList())

@Serializable
private data class JsonApiResource(val attributes: OblykCragDto)

private val json = Json { ignoreUnknownKeys = true }

/** Chaîne décimale Rails ou nombre JSON → Double ; null, vide ou illisible → null. */
internal fun JsonElement?.decimalOrNull(): Double? =
    (this as? JsonPrimitive)?.takeUnless { it.content == "null" }?.content?.toDoubleOrNull()

private inline fun <T> decode(what: String, block: () -> T): T =
    try {
        block()
    } catch (e: SerializationException) {
        throw IOException("Oblyk : réponse invalide ($what)", e)
    } catch (e: IllegalArgumentException) {
        throw IOException("Oblyk : réponse invalide ($what)", e)
    }

/** `GET /crags/:id` (detail_to_json). */
fun parseOblykCrag(body: String): OblykCragDto =
    decode("falaise") { json.decodeFromString<OblykCragDto>(body) }

/** `GET /crags/:crag_id/crag_sectors` (tableau de summary_to_json). */
fun parseOblykCragSectors(body: String): List<OblykCragSectorDto> =
    decode("secteurs") { json.decodeFromString<List<OblykCragSectorDto>>(body) }

/** `GET /crags/search?query=` (JSON:API) ; une réponse vide (204) donne une liste vide. */
fun parseOblykCragSearch(body: String): List<OblykCragDto> =
    if (body.isBlank()) emptyList()
    else decode("recherche") { json.decodeFromString<JsonApiCollection>(body).data.map { it.attributes } }
