package com.almostblue.data.imported

import com.almostblue.data.Sector
import com.almostblue.data.sectors
import com.almostblue.domain.Orientation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Un secteur du catalogue avant résolution : sa source et les surcharges d'orientation,
 * sous-secteurs « à définir » compris (écrans de détail et de correction).
 */
sealed interface CatalogEntry {
    val id: String
    val overrides: Map<String, Orientation>

    /** [Sector] pour la météo et les notifications ; null si aucun sous-secteur n'a d'orientation. */
    fun resolve(): Sector?

    /** Secteur intégré (Sectors.kt) : [source] porte les orientations d'origine. */
    data class BuiltIn(val source: Sector, override val overrides: Map<String, Orientation>) : CatalogEntry {
        override val id: String get() = source.id
        override fun resolve(): Sector = source.withOverrides(overrides)
    }

    data class Imported(val view: ImportedSectorView, override val overrides: Map<String, Orientation>) : CatalogEntry {
        override val id: String get() = view.sector.id
        override fun resolve(): Sector? = view.sector.resolve(overrides)
    }
}

/**
 * Résolution unifiée des secteurs : Sectors.kt + secteurs importés, surcharges
 * d'orientation appliquées. Ne lit que DataStore : jamais d'appel réseau, utilisable
 * par le check de fond et le digest.
 *
 * - Sous-secteur « à définir » : exclu ; secteur importé sans aucun sous-secteur
 *   résolu : exclu de [all] (il reste visible via [entries] et [importedViews]).
 * - Un ID favori sans secteur résolu est ignoré par les appelants, sans être purgé :
 *   un import corrigé retrouve son étoile.
 * - Un ID importé qui collerait à un secteur intégré est ignoré partout (l'intégré prime) :
 *   cette règle n'existe que dans [entries].
 */
class SectorCatalog(
    private val builtIn: List<Sector> = sectors,
    private val imported: ImportedSectorsRepository,
) {
    /** Intégrés puis importés (ordre d'import), priorité appliquée, non résolus. */
    val entries: Flow<List<CatalogEntry>> = combine(imported.sectors, imported.orientationOverrides) { list, overrides ->
        val builtInIds = builtIn.mapTo(HashSet()) { it.id }
        builtIn.map { CatalogEntry.BuiltIn(it, overrides) } +
            list.filter { it.id !in builtInIds }.map { CatalogEntry.Imported(it.view(overrides), overrides) }
    }

    val all: Flow<List<Sector>> = entries.map { list -> list.mapNotNull { it.resolve() } }

    /** Secteurs importés avec le statut d'orientation de chaque sous-secteur (UI d'import et de correction). */
    val importedViews: Flow<List<ImportedSectorView>> =
        entries.map { list -> list.filterIsInstance<CatalogEntry.Imported>().map { it.view } }

    /** Instantané pour le check de fond et le digest. */
    suspend fun current(): List<Sector> = all.first()

    fun find(id: String): Flow<Sector?> = all.map { list -> list.firstOrNull { it.id == id } }

    /** Entrée non résolue d'un secteur, y compris un importé dont tout est « à définir ». */
    fun entry(id: String): Flow<CatalogEntry?> = entries.map { list -> list.firstOrNull { it.id == id } }
}
