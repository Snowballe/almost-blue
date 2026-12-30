package com.almostblue.data.imported

import com.almostblue.data.Sector
import com.almostblue.data.SubSector
import com.almostblue.data.camptocamp.C2cAttribution
import com.almostblue.domain.Orientation
import com.almostblue.domain.RockType
import kotlinx.serialization.Serializable

/**
 * Secteur importé d'une source externe (Camptocamp), tel que persisté.
 * L'orientation de la source est gardée telle quelle ([ImportedSubSector.sourceOrientation]) ;
 * les corrections de l'utilisateur vivent à part (surcharges par ID de sous-secteur)
 * pour survivre à un ré-import.
 */
@Serializable
data class ImportedSector(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val altitude: Int? = null,
    val subSectors: List<ImportedSubSector>,
    val attributions: List<C2cAttribution> = emptyList(),
    val importedAtMs: Long = 0,
)

@Serializable
data class ImportedSubSector(
    val id: String,
    val name: String,
    /** Null quand la source ne donne pas d'orientation : « à définir ». */
    val sourceOrientation: Orientation?,
    val rockType: RockType,
    val notes: String? = null,
)

/** D'où vient l'orientation effective d'un sous-secteur. */
enum class OrientationStatus {
    /** Orientation de la source (Camptocamp, ou Sectors.kt pour un secteur intégré). */
    SOURCE,

    /** Fixée ou corrigée à la main. */
    USER,

    /** Ni source ni utilisateur : exclu des checks tant qu'elle n'est pas fixée. */
    UNDEFINED,
}

data class SubSectorView(
    val subSector: ImportedSubSector,
    val orientation: Orientation?,
    val status: OrientationStatus,
)

data class ImportedSectorView(
    val sector: ImportedSector,
    val subSectors: List<SubSectorView>,
)

/** Surcharge, sinon source, sinon « à définir ». */
fun ImportedSubSector.view(overrides: Map<String, Orientation>): SubSectorView {
    val override = overrides[id]
    return when {
        override != null -> SubSectorView(this, override, OrientationStatus.USER)
        sourceOrientation != null -> SubSectorView(this, sourceOrientation, OrientationStatus.SOURCE)
        else -> SubSectorView(this, null, OrientationStatus.UNDEFINED)
    }
}

fun ImportedSector.view(overrides: Map<String, Orientation>) =
    ImportedSectorView(this, subSectors.map { it.view(overrides) })

/**
 * [Sector] utilisable par la météo et les notifications : sous-secteurs « à définir »
 * exclus ; null si aucun n'a d'orientation.
 */
fun ImportedSector.resolve(overrides: Map<String, Orientation>): Sector? {
    val resolved = subSectors.mapNotNull { ss ->
        val orientation = ss.view(overrides).orientation ?: return@mapNotNull null
        SubSector(ss.id, ss.name, orientation, ss.rockType, ss.notes)
    }
    if (resolved.isEmpty()) return null
    return Sector(id, name, latitude, longitude, altitude, notes = null, subSectors = resolved)
}

/** Surcharges appliquées à un secteur intégré (Sectors.kt) : même règle, par ID. */
fun Sector.withOverrides(overrides: Map<String, Orientation>): Sector =
    if (subSectors.none { it.id in overrides }) this
    else copy(subSectors = subSectors.map { ss -> overrides[ss.id]?.let { ss.copy(orientation = it) } ?: ss })
