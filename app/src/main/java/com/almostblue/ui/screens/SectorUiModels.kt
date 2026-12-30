package com.almostblue.ui.screens

import com.almostblue.data.camptocamp.C2cAttribution
import com.almostblue.data.camptocamp.C2cSearchHit
import com.almostblue.data.camptocamp.CamptocampRateLimitedException
import com.almostblue.data.imported.CatalogEntry
import com.almostblue.data.imported.ImportedSector
import com.almostblue.data.imported.ImportedSectorView
import com.almostblue.data.imported.OrientationStatus
import com.almostblue.data.imported.view
import com.almostblue.domain.Orientation
import com.almostblue.domain.RockType
import com.almostblue.domain.label
import com.almostblue.domain.normalizeForSearch
import java.io.IOException

/**
 * Modèles d'écran purs (sans Compose ni Android) des écrans secteurs : détail avec
 * correction d'orientation, import Camptocamp, attribution CC BY-SA.
 */

// ─── Libellés ────────────────────────────────────────────────────────────────

fun RockType.label(): String = when (this) {
    RockType.FAST -> "Séchage rapide : granite, quartzite"
    RockType.FAST_RESERVED -> "Séchage rapide, fragile humide : grès, schiste"
    RockType.SLOW -> "Séchage lent : calcaire, conglomérat"
}

const val UNDEFINED_ORIENTATION_LABEL = "à définir"

fun orientationLabel(orientation: Orientation?): String = orientation?.label ?: UNDEFINED_ORIENTATION_LABEL

// ─── Détail d'un secteur ─────────────────────────────────────────────────────

data class SubSectorRowModel(
    val id: String,
    val name: String,
    val rockType: RockType,
    val notes: String?,
    /** Orientation effective ; null = « à définir » (exclu des alertes). */
    val orientation: Orientation?,
    val status: OrientationStatus,
    /** Orientation de la source (Camptocamp ou Sectors.kt) ; null si la source n'en donne pas. */
    val sourceOrientation: Orientation?,
)

data class SectorDetailModel(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val altitude: Int?,
    val notes: String?,
    val isImported: Boolean,
    val attributions: List<C2cAttribution>,
    val rows: List<SubSectorRowModel>,
) {
    val undefinedCount: Int get() = rows.count { it.status == OrientationStatus.UNDEFINED }
}

/** Détail d'une entrée du catalogue, sous-secteurs « à définir » compris (le catalogue résolu les exclut). */
fun buildSectorDetail(entry: CatalogEntry): SectorDetailModel = when (entry) {
    is CatalogEntry.BuiltIn -> {
        val sector = entry.source
        SectorDetailModel(
            id = sector.id,
            name = sector.name,
            latitude = sector.latitude,
            longitude = sector.longitude,
            altitude = sector.altitude,
            notes = sector.notes,
            isImported = false,
            attributions = emptyList(),
            rows = sector.subSectors.map { ss ->
                val override = entry.overrides[ss.id]
                SubSectorRowModel(
                    id = ss.id,
                    name = ss.name,
                    rockType = ss.rockType,
                    notes = ss.notes,
                    orientation = override ?: ss.orientation,
                    status = if (override != null) OrientationStatus.USER else OrientationStatus.SOURCE,
                    sourceOrientation = ss.orientation,
                )
            },
        )
    }
    is CatalogEntry.Imported -> {
        val sector = entry.view.sector
        SectorDetailModel(
            id = sector.id,
            name = sector.name,
            latitude = sector.latitude,
            longitude = sector.longitude,
            altitude = sector.altitude,
            notes = null,
            isImported = true,
            attributions = sector.attributions,
            rows = entry.view.subSectors.map { v ->
                SubSectorRowModel(
                    id = v.subSector.id,
                    name = v.subSector.name,
                    rockType = v.subSector.rockType,
                    notes = v.subSector.notes,
                    orientation = v.orientation,
                    status = v.status,
                    sourceOrientation = v.subSector.sourceOrientation,
                )
            },
        )
    }
}

/** Libellé de l'action « retour à la source » ; null quand il n'y a rien à annuler. */
fun resetToSourceLabel(row: SubSectorRowModel): String? {
    if (row.status != OrientationStatus.USER) return null
    return "Revenir à la source (${orientationLabel(row.sourceOrientation)})"
}

// ─── Liste des secteurs ──────────────────────────────────────────────────────

/** Importés dont aucun sous-secteur n'a d'orientation : absents du catalogue, à compléter. */
fun incompleteImported(views: List<ImportedSectorView>): List<ImportedSectorView> =
    views.filter { v -> v.subSectors.none { it.orientation != null } }

/** ID de secteur importé → nombre de sous-secteurs « à définir » (0 exclus). */
fun undefinedCounts(views: List<ImportedSectorView>): Map<String, Int> =
    views.associate { v -> v.sector.id to v.subSectors.count { it.status == OrientationStatus.UNDEFINED } }
        .filterValues { it > 0 }

/** Même règle que [com.almostblue.domain.filterSectors] : nom du secteur ou d'un sous-secteur. */
fun filterImportedViews(views: List<ImportedSectorView>, query: String): List<ImportedSectorView> {
    val q = normalizeForSearch(query)
    if (q.isEmpty()) return views
    return views.filter { v ->
        q in normalizeForSearch(v.sector.name) || v.subSectors.any { q in normalizeForSearch(it.subSector.name) }
    }
}

// ─── Import Camptocamp ───────────────────────────────────────────────────────

data class PreviewRow(val name: String, val orientation: Orientation?, val rockType: RockType) {
    val undefined: Boolean get() = orientation == null
}

/** Aperçu avant import : orientation de la source (« à définir » si absente) et roche. */
fun previewRows(sector: ImportedSector): List<PreviewRow> = sector.view(emptyMap()).subSectors.map { v ->
    PreviewRow(name = v.subSector.name, orientation = v.orientation, rockType = v.subSector.rockType)
}

/** Message d'erreur affichable d'un appel Camptocamp. */
fun camptocampErrorMessage(error: Throwable): String = when (error) {
    is CamptocampRateLimitedException -> {
        val delay = error.retryAfterSeconds?.let { "dans $it s" } ?: "dans un instant"
        "Camptocamp limite le nombre de requêtes. Tu peux réessayer $delay."
    }
    is IOException -> "Camptocamp est injoignable. Tu peux vérifier la connexion et réessayer."
    else -> "Erreur inattendue pendant l'échange avec Camptocamp."
}

const val IMPORT_SAVE_ERROR = "Import impossible : l'enregistrement sur l'appareil a échoué. Tu peux réessayer."

const val NO_GPS_MESSAGE = "Ce site n'a pas de coordonnées GPS sur Camptocamp : import impossible."

// ─── Attribution CC BY-SA ────────────────────────────────────────────────────

data class Link(val label: String, val url: String)

data class AttributionModel(
    /** « camptocamp.org », vers l'historique des auteurs du site. */
    val source: Link,
    val licenses: List<Link>,
    /** « Modifier « <site> » sur Camptocamp », toujours visible. */
    val siteEditLink: Link,
    /** Un lien par secteur enfant, dans un bloc repliable (on ne les supprime pas : CGU). */
    val sectorEditLinks: List<Link>,
) {
    /** Tous les liens « Modifier », un par document affiché (site puis secteurs). */
    val editLinks: List<Link> get() = listOf(siteEditLink) + sectorEditLinks
}

/** Licence des documents collaboratifs Camptocamp, quand la réponse n'en donne pas. */
private val DEFAULT_LICENSE = Link("CC BY-SA 3.0", "https://creativecommons.org/licenses/by-sa/3.0/")

private val CC_LICENSE_ID = Regex("^CC-([A-Z]+(?:-[A-Z]+)*)-(\\d+(?:\\.\\d+)?)$")

/** « CC-BY-SA-3.0 » → « CC BY-SA 3.0 ». */
fun licenseLabel(licenseId: String?): String {
    if (licenseId.isNullOrBlank()) return DEFAULT_LICENSE.label
    val m = CC_LICENSE_ID.matchEntire(licenseId) ?: return licenseId
    return "CC ${m.groupValues[1]} ${m.groupValues[2]}"
}

fun attributionModel(attributions: List<C2cAttribution>): AttributionModel? {
    val first = attributions.firstOrNull() ?: return null
    val licenses = attributions
        .map { a -> if (a.licenseId == null && a.licenseUrl == null) DEFAULT_LICENSE else Link(licenseLabel(a.licenseId), a.licenseUrl ?: DEFAULT_LICENSE.url) }
        .distinct()
    val links = attributions.distinctBy { it.documentId }.map { Link("Modifier « ${it.title} » sur Camptocamp", it.documentUrl) }
    return AttributionModel(
        source = Link("camptocamp.org", first.attributionUrl ?: first.documentUrl),
        licenses = licenses,
        siteEditLink = links.first(),
        sectorEditLinks = links.drop(1),
    )
}

// ─── Résultats de recherche Camptocamp ───────────────────────────────────────

/**
 * Sites d'abord, puis les secteurs probables (heuristique sur les noms : on ne masque
 * rien) ; ordre de l'API conservé dans chaque groupe.
 */
fun orderSearchHits(hits: List<C2cSearchHit>): List<C2cSearchHit> {
    val (sectors, sites) = hits.partition { it.isProbableSector }
    return sites + sectors
}

/** « secteur de Buoux » pour un secteur probable ; null pour un site. */
fun probableSectorLabel(hit: C2cSearchHit): String? =
    hit.probableParentTitle?.takeIf { hit.isProbableSector }?.let { "secteur de $it" }

// ─── Coordonnées ─────────────────────────────────────────────────────────────

/** « 48.7166°N, 3.8179°O » : hémisphère selon le signe, valeur absolue, 4 décimales. */
fun formatCoordinates(latitude: Double, longitude: Double): String {
    val lat = "%.4f°%s".format(java.util.Locale.US, kotlin.math.abs(latitude), if (latitude < 0) "S" else "N")
    val lon = "%.4f°%s".format(java.util.Locale.US, kotlin.math.abs(longitude), if (longitude < 0) "O" else "E")
    return "$lat, $lon"
}
