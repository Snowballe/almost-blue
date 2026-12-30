package com.almostblue.data.imported

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.almostblue.data.Sector
import com.almostblue.data.SubSector
import com.almostblue.data.camptocamp.c2cFixture
import com.almostblue.data.camptocamp.mapC2cSite
import com.almostblue.data.camptocamp.parseC2cWaypoint
import com.almostblue.data.sectors
import com.almostblue.domain.Orientation
import com.almostblue.domain.RockType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ImportedSectorsTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private var storeCount = 0

    private fun TestScope.newStore(): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { tmp.newFile("imported-${storeCount++}.preferences_pb") },
        )

    /** Buoux réel : Autoroute (S, mollasse) + Face Ouest (sans orientation). */
    private val buoux: ImportedSector = mapC2cSite(
        parseC2cWaypoint(c2cFixture("waypoint_site_buoux.json")),
        listOf(
            parseC2cWaypoint(c2cFixture("waypoint_child_buoux_autoroute.json")),
            parseC2cWaypoint(c2cFixture("waypoint_child_buoux_face_ouest.json")),
        ),
        nowMs = 1_000,
    )!!
    private val autorouteId = "c2c:site:102357:sector:103119:S"
    private val faceOuestId = "c2c:site:102357:sector:1297017"

    private val other = ImportedSector(
        id = "c2c:site:1", name = "Autre", latitude = 45.0, longitude = 6.0,
        subSectors = listOf(ImportedSubSector("c2c:site:1:face:N", "Autre", Orientation.N, RockType.FAST)),
    )

    private val builtIn = listOf(
        Sector(
            id = "local", name = "Local", latitude = 44.0, longitude = 5.0,
            subSectors = listOf(SubSector("local-a", "A", Orientation.S, RockType.SLOW)),
        ),
    )

    // ── Vues et résolution (pur) ─────────────────────────────────────────────

    @Test
    fun `statut - source, utilisateur, a definir`() {
        val views = buoux.view(emptyMap()).subSectors
        assertEquals(listOf(OrientationStatus.SOURCE, OrientationStatus.UNDEFINED), views.map { it.status })
        assertEquals(listOf(Orientation.S, null), views.map { it.orientation })

        val fixed = buoux.view(mapOf(faceOuestId to Orientation.W, autorouteId to Orientation.SE)).subSectors
        assertEquals(listOf(OrientationStatus.USER, OrientationStatus.USER), fixed.map { it.status })
        assertEquals(listOf(Orientation.SE, Orientation.W), fixed.map { it.orientation })
        // L'orientation de la source reste visible pour l'UI (« revenir à C2C »)
        assertEquals(Orientation.S, fixed[0].subSector.sourceOrientation)
    }

    @Test
    fun `resolution - sous-secteur a definir exclu, inclus une fois fixe`() {
        assertEquals(listOf(autorouteId), buoux.resolve(emptyMap())!!.subSectors.map { it.id })
        val resolved = buoux.resolve(mapOf(faceOuestId to Orientation.W))!!
        assertEquals(listOf(autorouteId, faceOuestId), resolved.subSectors.map { it.id })
        assertEquals(Orientation.W, resolved.subSectors[1].orientation)
        assertEquals(buoux.latitude, resolved.latitude, 0.0)
    }

    @Test
    fun `resolution - aucun sous-secteur oriente donne null`() {
        val blind = buoux.copy(subSectors = buoux.subSectors.filter { it.sourceOrientation == null })
        assertNull(blind.resolve(emptyMap()))
    }

    @Test
    fun `secteur integre - surcharge appliquee par ID, sinon instance inchangee`() {
        val sector = builtIn.single()
        assertSame(sector, sector.withOverrides(mapOf("ailleurs" to Orientation.N)))
        assertEquals(Orientation.N, sector.withOverrides(mapOf("local-a" to Orientation.N)).subSectors.single().orientation)
    }

    // ── Repository ───────────────────────────────────────────────────────────

    @Test
    fun `repository - vide au depart`() = runTest {
        val repo = ImportedSectorsRepository(newStore())
        assertTrue(repo.sectors.first().isEmpty())
        assertTrue(repo.orientationOverrides.first().isEmpty())
    }

    @Test
    fun `repository - upsert ajoute en fin, re-import remplace en place`() = runTest {
        val repo = ImportedSectorsRepository(newStore())
        repo.upsert(buoux)
        repo.upsert(other)
        val renamed = buoux.copy(name = "Buoux (maj)", importedAtMs = 2_000)
        repo.upsert(renamed)
        assertEquals(listOf("Buoux (maj)", "Autre"), repo.sectors.first().map { it.name })
        assertEquals(buoux.attributions, repo.sectors.first()[0].attributions)
    }

    @Test
    fun `repository - surcharges conservees au re-import`() = runTest {
        val repo = ImportedSectorsRepository(newStore())
        repo.upsert(buoux)
        repo.setOrientation(faceOuestId, Orientation.W)
        repo.upsert(buoux.copy(importedAtMs = 2_000))
        assertEquals(mapOf(faceOuestId to Orientation.W), repo.orientationOverrides.first())
    }

    @Test
    fun `repository - setOrientation null revient a la source`() = runTest {
        val repo = ImportedSectorsRepository(newStore())
        repo.setOrientation(autorouteId, Orientation.N)
        repo.setOrientation("local-a", Orientation.E)
        repo.setOrientation(autorouteId, null)
        assertEquals(mapOf("local-a" to Orientation.E), repo.orientationOverrides.first())
    }

    @Test
    fun `repository - remove purge le secteur et ses surcharges seulement`() = runTest {
        val repo = ImportedSectorsRepository(newStore())
        repo.upsert(buoux)
        repo.upsert(other)
        repo.setOrientation(faceOuestId, Orientation.W)
        repo.setOrientation("local-a", Orientation.E)
        repo.remove(buoux.id)
        repo.remove("inconnu")
        assertEquals(listOf("c2c:site:1"), repo.sectors.first().map { it.id })
        assertEquals(mapOf("local-a" to Orientation.E), repo.orientationOverrides.first())
    }

    @Test
    fun `repository - blob illisible journalise et lu vide, puis reecrit`() = runTest {
        val store = newStore()
        store.edit {
            it[stringPreferencesKey("sectors")] = "{pas du json"
            it[stringPreferencesKey("orientationOverrides")] = """{"x": "NNE"}"""
        }
        val corrupt = mutableListOf<String>()
        val repo = ImportedSectorsRepository(store) { key, _ -> corrupt += key }
        assertTrue(repo.sectors.first().isEmpty())
        assertTrue(repo.orientationOverrides.first().isEmpty())
        assertTrue("sectors" in corrupt && "orientationOverrides" in corrupt)

        repo.upsert(other)
        assertEquals(listOf("c2c:site:1"), repo.sectors.first().map { it.id })
    }

    @Test
    fun `repository - logger par defaut ne plante pas hors Android`() = runTest {
        val store = newStore()
        store.edit { it[stringPreferencesKey("sectors")] = "[" }
        assertTrue(ImportedSectorsRepository(store).sectors.first().isEmpty())
    }

    // ── Catalogue ────────────────────────────────────────────────────────────

    @Test
    fun `catalogue - integres puis importes resolus, surcharges partout`() = runTest {
        val repo = ImportedSectorsRepository(newStore())
        val catalog = SectorCatalog(builtIn = builtIn, imported = repo)
        assertEquals(listOf("local"), catalog.current().map { it.id })

        repo.upsert(buoux)
        repo.setOrientation("local-a", Orientation.N)
        val all = catalog.current()
        assertEquals(listOf("local", buoux.id), all.map { it.id })
        assertEquals(Orientation.N, all[0].subSectors.single().orientation)
        assertEquals(listOf(autorouteId), all[1].subSectors.map { it.id })
    }

    @Test
    fun `catalogue - secteur importe sans orientation absent de all, present dans importedViews`() = runTest {
        val repo = ImportedSectorsRepository(newStore())
        val catalog = SectorCatalog(builtIn = builtIn, imported = repo)
        val blind = buoux.copy(subSectors = buoux.subSectors.filter { it.sourceOrientation == null })
        repo.upsert(blind)
        assertEquals(listOf("local"), catalog.current().map { it.id })
        assertNull(catalog.find(buoux.id).first())
        assertEquals(OrientationStatus.UNDEFINED, catalog.importedViews.first().single().subSectors.single().status)

        repo.setOrientation(faceOuestId, Orientation.W)
        assertEquals(buoux.id, catalog.find(buoux.id).first()?.id)
    }

    @Test
    fun `catalogue - un import ne masque pas un secteur integre de meme ID`() = runTest {
        val repo = ImportedSectorsRepository(newStore())
        val catalog = SectorCatalog(builtIn = builtIn, imported = repo)
        repo.upsert(other.copy(id = "local", name = "Imposteur"))
        assertEquals(listOf("Local"), catalog.current().map { it.name })
    }

    @Test
    fun `catalogue - par defaut, Sectors kt en tete`() = runTest {
        val catalog = SectorCatalog(imported = ImportedSectorsRepository(newStore()))
        assertEquals(sectors.map { it.id }, catalog.current().map { it.id })
    }
}
