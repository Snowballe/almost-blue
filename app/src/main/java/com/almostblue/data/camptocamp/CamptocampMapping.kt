package com.almostblue.data.camptocamp

import com.almostblue.data.imported.ImportedSector
import com.almostblue.data.imported.ImportedSubSector
import com.almostblue.data.remote.worstRockType
import com.almostblue.domain.Orientation
import com.almostblue.domain.RockType
import kotlinx.serialization.Serializable

/**
 * Mapping Camptocamp → [ImportedSector].
 *
 * - Un site `climbing_outdoor` devient un secteur, avec le GPS du site (un seul appel météo).
 * - Chaque orientation d'un secteur enfant (`waypoint_children`) devient un sous-secteur.
 * - Un enfant sans orientation donne UN sous-secteur « à définir »
 *   (`sourceOrientation = null`, ID sans face) : l'utilisateur la fixe à la main. Il ne
 *   reprend pas les orientations du site, qui agrègent souvent celles de tous les secteurs
 *   (Buoux : SE, SW, W, S) et créeraient des faces fictives.
 * - Un site sans enfant donne un sous-secteur par orientation du site, ou un seul
 *   « à définir » s'il n'en a pas.
 * - Roche : celle de l'enfant, sinon celle du site. La moins bonne l'emporte, et une roche
 *   inconnue ou absente donne SLOW.
 */

/**
 * Classement des valeurs `rock_types` de Camptocamp, aligné sur la table Oblyk
 * (`CragWeather::RockClass`). `artificial` est ignoré.
 * Ajouts propres à Camptocamp : craie, pouding (conglomérat) et mollasse_calcaire → SLOW ;
 * trachyte (volcanique, comme andésite et phonolite) → FAST.
 */
private val ROCK_TYPE_BY_C2C: Map<String, RockType> = mapOf(
    "granit" to RockType.FAST,
    "gneiss" to RockType.FAST,
    "migmatite" to RockType.FAST,
    "quartzite" to RockType.FAST,
    "rhyolite" to RockType.FAST,
    "trachyte" to RockType.FAST,
    "gres" to RockType.FAST_RESERVED,
    "schiste" to RockType.FAST_RESERVED,
    "basalte" to RockType.FAST_RESERVED,
    "calcaire" to RockType.SLOW,
    "mollasse_calcaire" to RockType.SLOW,
    "conglomerat" to RockType.SLOW,
    "pouding" to RockType.SLOW,
    "craie" to RockType.SLOW,
)

/** Null si aucune roche connue : l'appelant décide (hériter du site, ou SLOW). */
fun c2cRockTypeOrNull(rockTypes: List<String>?): RockType? =
    worstRockType(rockTypes.orEmpty().mapNotNull { ROCK_TYPE_BY_C2C[it] })

fun c2cOrientations(values: List<String>?): List<Orientation> {
    val set = values.orEmpty().toSet()
    return Orientation.entries.filter { it.name in set }
}

fun c2cSectorId(siteId: Long) = "c2c:site:$siteId"

fun c2cSubSectorId(siteId: Long, childId: Long, face: Orientation) = "c2c:site:$siteId:sector:$childId:${face.name}"

/** Enfant sans orientation : l'ID ne porte pas de face, il reste stable quand l'utilisateur la fixe. */
fun c2cUndefinedSubSectorId(siteId: Long, childId: Long) = "c2c:site:$siteId:sector:$childId"

/** Site sans secteur enfant : la face est rattachée au site lui-même. */
fun c2cSiteFaceId(siteId: Long, face: Orientation) = "c2c:site:$siteId:face:${face.name}"

/** Site sans enfant ni orientation. */
fun c2cUndefinedSiteFaceId(siteId: Long) = "c2c:site:$siteId:face"

/** Lien « Modifier sur Camptocamp » exigé pour chaque document affiché. */
fun c2cDocumentUrl(documentId: Long) = "https://www.camptocamp.org/waypoints/$documentId"

/** Attribution CC BY-SA d'un document : auteur camptocamp.org, lien source, licence. */
@Serializable
data class C2cAttribution(
    val documentId: Long,
    val title: String,
    val documentUrl: String,
    val attributionUrl: String?,
    val licenseId: String?,
    val licenseUrl: String?,
)

fun C2cWaypoint.attribution() = C2cAttribution(
    documentId = documentId,
    title = locales.bestTitle() ?: "#$documentId",
    documentUrl = c2cDocumentUrl(documentId),
    attributionUrl = license?.attributionUrl,
    licenseId = license?.id,
    licenseUrl = license?.url,
)

/** « Buoux - Autoroute » sous le site « Buoux » → « Autoroute ». */
private fun childName(childTitle: String, siteTitle: String): String {
    val prefix = "$siteTitle - "
    return if (childTitle.startsWith(prefix, ignoreCase = true) && childTitle.length > prefix.length) {
        childTitle.substring(prefix.length)
    } else {
        childTitle
    }
}

private fun faceName(name: String, face: Orientation, faceCount: Int) =
    if (faceCount > 1) "$name (${face.name})" else name

/** Un sous-secteur par face, ou un seul « à définir » sans face. */
private fun subSectorsOf(
    name: String,
    faces: List<Orientation>,
    rock: RockType,
    faceId: (Orientation) -> String,
    undefinedId: String,
): List<ImportedSubSector> =
    if (faces.isEmpty()) listOf(ImportedSubSector(undefinedId, name, null, rock))
    else faces.map { face -> ImportedSubSector(faceId(face), faceName(name, face, faces.size), face, rock) }

/**
 * [children] : documents complets des secteurs enfants (le résumé n'a ni orientation ni roche).
 * Null si le site n'a pas de GPS lisible.
 */
fun mapC2cSite(site: C2cWaypoint, children: List<C2cWaypoint>, nowMs: Long = 0): ImportedSector? {
    val position = site.geometry.toLatLon() ?: return null
    val siteId = site.documentId
    val siteTitle = site.locales.bestTitle() ?: "Camptocamp #$siteId"
    val siteRock = c2cRockTypeOrNull(site.rockTypes)

    val subSectors = if (children.isEmpty()) {
        subSectorsOf(
            name = siteTitle,
            faces = c2cOrientations(site.orientations),
            rock = siteRock ?: RockType.SLOW,
            faceId = { c2cSiteFaceId(siteId, it) },
            undefinedId = c2cUndefinedSiteFaceId(siteId),
        )
    } else {
        children.flatMap { child ->
            subSectorsOf(
                name = childName(child.locales.bestTitle() ?: "#${child.documentId}", siteTitle),
                faces = c2cOrientations(child.orientations),
                rock = c2cRockTypeOrNull(child.rockTypes) ?: siteRock ?: RockType.SLOW,
                faceId = { c2cSubSectorId(siteId, child.documentId, it) },
                undefinedId = c2cUndefinedSubSectorId(siteId, child.documentId),
            )
        }
    }

    return ImportedSector(
        id = c2cSectorId(siteId),
        name = siteTitle,
        latitude = position.latitude,
        longitude = position.longitude,
        altitude = site.elevation,
        subSectors = subSectors,
        attributions = listOf(site.attribution()) + children.map { it.attribution() },
        importedAtMs = nowMs,
    )
}
