package com.almostblue.data.oblyk

import com.almostblue.data.Sector
import com.almostblue.data.SubSector
import com.almostblue.domain.Orientation
import com.almostblue.domain.RockType
import kotlin.math.roundToInt

/**
 * Mapping Oblyk → modèle Almost Blue.
 *
 * - Une falaise Oblyk devient un [Sector] (GPS de la falaise : un seul appel météo).
 * - Chaque face cochée d'un secteur Oblyk devient un [SubSector] ; un secteur sans
 *   face reprend celles de la falaise ; sans face nulle part, il est ignoré
 *   (pas de score possible sans orientation).
 * - Une falaise sans secteur donne un sous-secteur par face de la falaise.
 * - La roche est celle de la falaise (Oblyk n'en stocke pas par secteur).
 */

/** Classe de séchage côté Oblyk (`CragWeather::RockClass`, PR oblyk-api#38). */
enum class OblykRockClass { FAST, FAST_RESERVED, SLOW }

/** Table `CragWeather::RockClass::BY_ROCK` ; `resin` (prises artificielles) ignorée exprès. */
private val ROCK_CLASS_BY_ROCK: Map<String, OblykRockClass> = mapOf(
    "granite" to OblykRockClass.FAST,
    "gneiss" to OblykRockClass.FAST,
    "migmatite" to OblykRockClass.FAST,
    "gabbro" to OblykRockClass.FAST,
    "quartzite" to OblykRockClass.FAST,
    "rhyolite" to OblykRockClass.FAST,
    "andesite" to OblykRockClass.FAST,
    "phonolite" to OblykRockClass.FAST,
    "sandstone" to OblykRockClass.FAST_RESERVED,
    "slate" to OblykRockClass.FAST_RESERVED,
    "schist" to OblykRockClass.FAST_RESERVED,
    "basalt" to OblykRockClass.FAST_RESERVED,
    "silex" to OblykRockClass.FAST_RESERVED,
    "limestone" to OblykRockClass.SLOW,
    "conglomerate" to OblykRockClass.SLOW,
    "molasses" to OblykRockClass.SLOW,
    "serpentinite" to OblykRockClass.SLOW,
)

/** Plusieurs roches : la moins bonne l'emporte. Aucune roche connue → SLOW. */
fun oblykRockClass(rocks: List<String>?): OblykRockClass =
    rocks.orEmpty().mapNotNull { ROCK_CLASS_BY_ROCK[it] }.maxByOrNull { it.ordinal } ?: OblykRockClass.SLOW

/** Seul point de passage de la classe Oblyk vers [RockType] (correspondance 1:1). */
fun OblykRockClass.toRockType(): RockType = when (this) {
    OblykRockClass.FAST -> RockType.FAST
    OblykRockClass.FAST_RESERVED -> RockType.FAST_RESERVED
    OblykRockClass.SLOW -> RockType.SLOW
}

fun OblykFaces.orientations(): List<Orientation> =
    Orientation.entries.filterIndexed { i, _ -> faceFlags[i] == true }

fun oblykCragId(cragId: Long) = "oblyk:crag:$cragId"

fun oblykSubSectorId(cragId: Long, sectorId: Long, face: Orientation) =
    "oblyk:crag:$cragId:sector:$sectorId:${face.name}"

/** Falaise sans secteur : la face est rattachée à la falaise elle-même. */
fun oblykCragFaceId(cragId: Long, face: Orientation) = "oblyk:crag:$cragId:face:${face.name}"

/** Le nom porte la face dès qu'un secteur en a plusieurs. */
private fun subSectorName(name: String, face: Orientation, faceCount: Int) =
    if (faceCount > 1) "$name (${face.name})" else name

/**
 * Construit le [Sector] d'une falaise et de ses secteurs.
 * Null si la falaise n'a pas de GPS lisible (pas d'appel météo possible).
 */
fun mapOblykCrag(crag: OblykCragDto, sectors: List<OblykCragSectorDto>): Sector? {
    val latitude = crag.latitude.decimalOrNull() ?: return null
    val longitude = crag.longitude.decimalOrNull() ?: return null
    val rockType = oblykRockClass(crag.rocks).toRockType()
    val cragFaces = crag.orientations()

    val subSectors = if (sectors.isEmpty()) {
        cragFaces.map { face ->
            SubSector(oblykCragFaceId(crag.id, face), subSectorName(crag.name, face, cragFaces.size), face, rockType)
        }
    } else {
        sectors.flatMap { sector ->
            val faces = sector.orientations().ifEmpty { cragFaces }
            faces.map { face ->
                SubSector(
                    id = oblykSubSectorId(crag.id, sector.id, face),
                    name = subSectorName(sector.name, face, faces.size),
                    orientation = face,
                    rockType = rockType,
                    notes = sector.description?.takeIf { it.isNotBlank() },
                )
            }
        }
    }

    return Sector(
        id = oblykCragId(crag.id),
        name = crag.name,
        latitude = latitude,
        longitude = longitude,
        altitude = crag.elevation.decimalOrNull()?.roundToInt(),
        notes = listOfNotNull(crag.city, crag.region).joinToString(", ").ifEmpty { null },
        subSectors = subSectors,
    )
}
