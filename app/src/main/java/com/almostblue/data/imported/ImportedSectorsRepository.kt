package com.almostblue.data.imported

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.almostblue.domain.Orientation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Secteurs importés + surcharges d'orientation, dans un store dédié (`imported_sectors`) :
 * le blob importé n'est pas réécrit à chaque bascule de favori, et un blob illisible ne
 * touche pas aux favoris.
 *
 * Un blob illisible est journalisé et lu comme vide (jamais d'exception vers l'appelant) ;
 * il n'est écrasé qu'à la prochaine écriture de la même clé.
 */
class ImportedSectorsRepository(
    private val dataStore: DataStore<Preferences>,
    private val onCorrupt: (key: String, error: Throwable) -> Unit = ::logCorrupt,
) {
    private val sectorsKey = stringPreferencesKey("sectors")
    private val overridesKey = stringPreferencesKey("orientationOverrides")

    /** Ordre d'import préservé ; un ré-import garde sa place. */
    val sectors: Flow<List<ImportedSector>> = dataStore.data.map { readSectors(it) }

    /** ID de sous-secteur (importé ou de Sectors.kt) → orientation fixée à la main. */
    val orientationOverrides: Flow<Map<String, Orientation>> = dataStore.data.map { readOverrides(it) }

    /** Ajoute ou remplace (ré-import) un secteur ; les surcharges sont conservées. */
    suspend fun upsert(sector: ImportedSector) {
        dataStore.edit { p ->
            val current = readSectors(p)
            val next = if (current.any { it.id == sector.id }) {
                current.map { if (it.id == sector.id) sector else it }
            } else {
                current + sector
            }
            p[sectorsKey] = json.encodeToString(next)
        }
    }

    /** Retire un secteur importé et les surcharges de ses sous-secteurs. Les favoris ne sont pas touchés. */
    suspend fun remove(sectorId: String) {
        dataStore.edit { p ->
            val current = readSectors(p)
            val removed = current.firstOrNull { it.id == sectorId } ?: return@edit
            p[sectorsKey] = json.encodeToString(current - removed)
            val ids = removed.subSectors.mapTo(HashSet()) { it.id }
            writeOverrides(p, readOverrides(p).filterKeys { it !in ids })
        }
    }

    /** Fixe l'orientation d'un sous-secteur ; null revient à celle de la source (ou « à définir »). */
    suspend fun setOrientation(subSectorId: String, orientation: Orientation?) {
        dataStore.edit { p ->
            val current = readOverrides(p)
            writeOverrides(p, if (orientation == null) current - subSectorId else current + (subSectorId to orientation))
        }
    }

    private fun readSectors(p: Preferences): List<ImportedSector> =
        p[sectorsKey]?.let { raw ->
            runCatching { json.decodeFromString<List<ImportedSector>>(raw) }
                .getOrElse { onCorrupt(sectorsKey.name, it); emptyList() }
        } ?: emptyList()

    private fun readOverrides(p: Preferences): Map<String, Orientation> =
        p[overridesKey]?.let { raw ->
            runCatching { json.decodeFromString<Map<String, Orientation>>(raw) }
                .getOrElse { onCorrupt(overridesKey.name, it); emptyMap() }
        } ?: emptyMap()

    private fun writeOverrides(p: MutablePreferences, overrides: Map<String, Orientation>) {
        if (overrides.isEmpty()) p.remove(overridesKey) else p[overridesKey] = json.encodeToString(overrides)
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}

private fun logCorrupt(key: String, error: Throwable) {
    // runCatching : android.util.Log n'existe pas dans les tests JVM.
    runCatching { Log.w("ImportedSectors", "Clé $key illisible, lue comme vide", error) }
}
