package com.almostblue.data.camptocamp

import com.almostblue.data.Sector
import com.almostblue.data.SubSector
import com.almostblue.data.remote.worstRockType
import com.almostblue.domain.Orientation
import com.almostblue.domain.RockType

/**
 * Mapping Camptocamp → modèle Almost Blue.
 *
 * - Un site `climbing_outdoor` devient un [Sector], avec le GPS du site (un seul appel météo).
 * - Chaque orientation d'un secteur enfant (`waypoint_children`) devient un [SubSector].
 * - Un enfant sans orientation est **ignoré et signalé** dans [C2cSector.skipped]. Il ne
 *   reprend pas les orientations du site, qui agrègent souvent celles de tous les secteurs
 *   (Buoux : SE, SW, W, S) et créeraient des faces fictives.
 * - Un site sans enfant donne un sous-secteur par orientation du site.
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

/** Site sans secteur enfant : la face est rattachée au site lui-même. */
fun c2cSiteFaceId(siteId: Long, face: Orientation) = "c2c:site:$siteId:face:${face.name}"

/** Lien « Modifier sur Camptocamp » exigé pour chaque document affiché. */
fun c2cDocumentUrl(documentId: Long) = "https://www.camptocamp.org/waypoints/$documentId"

/** Attribution CC BY-SA d'un document : auteur camptocamp.org, lien source, licence. */
data class C2cAttribution(
    val documentId: Long,
    val title: String,
    val documentUrl: String,
    val attributionUrl: String?,
    val licenseId: String?,
    val licenseUrl: String?,
)

/** Résultat du mapping : le [Sector], les secteurs ignorés et les attributions à afficher. */
data class C2cSector(
    val sector: Sector,
    val skipped: List<String>,
    val attributions: List<C2cAttribution>,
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

/**
 * [children] : documents complets des secteurs enfants (le résumé n'a ni orientation ni roche).
 * Null si le site n'a pas de GPS lisible.
 */
fun mapC2cSite(site: C2cWaypoint, children: List<C2cWaypoint>): C2cSector? {
    val position = site.geometry.toLatLon() ?: return null
    val siteTitle = site.locales.bestTitle() ?: "Camptocamp #${site.documentId}"
    val siteRock = c2cRockTypeOrNull(site.rockTypes)
    val skipped = mutableListOf<String>()

    val subSectors = if (children.isEmpty()) {
        val faces = c2cOrientations(site.orientations)
        if (faces.isEmpty()) skipped += siteTitle
        faces.map { face ->
            SubSector(c2cSiteFaceId(site.documentId, face), faceName(siteTitle, face, faces.size), face, siteRock ?: RockType.SLOW)
        }
    } else {
        children.flatMap { child ->
            val name = childName(child.locales.bestTitle() ?: "#${child.documentId}", siteTitle)
            val faces = c2cOrientations(child.orientations)
            if (faces.isEmpty()) skipped += name
            val rock = c2cRockTypeOrNull(child.rockTypes) ?: siteRock ?: RockType.SLOW
            faces.map { face ->
                SubSector(c2cSubSectorId(site.documentId, child.documentId, face), faceName(name, face, faces.size), face, rock)
            }
        }
    }

    return C2cSector(
        sector = Sector(
            id = c2cSectorId(site.documentId),
            name = siteTitle,
            latitude = position.latitude,
            longitude = position.longitude,
            altitude = site.elevation,
            subSectors = subSectors,
        ),
        skipped = skipped,
        attributions = listOf(site.attribution()) + children.map { it.attribution() },
    )
}
