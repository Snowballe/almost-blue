package com.almostblue.data.imported

import com.almostblue.data.Sector
import com.almostblue.data.sectors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Résolution unifiée des secteurs : Sectors.kt + secteurs importés, surcharges
 * d'orientation appliquées. Ne lit que DataStore : jamais d'appel réseau, utilisable
 * par le check de fond et le digest.
 *
 * - Sous-secteur « à définir » : exclu ; secteur importé sans aucun sous-secteur
 *   résolu : exclu (il reste visible via [importedViews]).
 * - Un ID favori sans secteur résolu est ignoré par les appelants, sans être purgé :
 *   un import corrigé retrouve son étoile.
 * - Un ID importé qui collerait à un secteur intégré est ignoré (l'intégré prime).
 */
class SectorCatalog(
    private val builtIn: List<Sector> = sectors,
    private val imported: ImportedSectorsRepository,
) {
    val all: Flow<List<Sector>> = combine(imported.sectors, imported.orientationOverrides) { list, overrides ->
        val builtInIds = builtIn.mapTo(HashSet()) { it.id }
        builtIn.map { it.withOverrides(overrides) } +
            list.filter { it.id !in builtInIds }.mapNotNull { it.resolve(overrides) }
    }

    /** Secteurs importés avec le statut d'orientation de chaque sous-secteur (UI d'import et de correction). */
    val importedViews: Flow<List<ImportedSectorView>> =
        combine(imported.sectors, imported.orientationOverrides) { list, overrides -> list.map { it.view(overrides) } }

    /** Instantané pour le check de fond et le digest. */
    suspend fun current(): List<Sector> = all.first()

    fun find(id: String): Flow<Sector?> = all.map { list -> list.firstOrNull { it.id == id } }
}
