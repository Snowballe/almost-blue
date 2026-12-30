package com.almostblue.data.imported

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.almostblue.data.Sector
import com.almostblue.data.SubSector
import com.almostblue.data.camptocamp.c2cFixture
import com.almostblue.data.camptocamp.mapC2cSite
import com.almostblue.data.camptocamp.parseC2cWaypoint
import com.almostblue.domain.Orientation
import com.almostblue.domain.RockType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Entrées non résolues du catalogue (détail et correction d'orientation). */
class SectorCatalogTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private var storeCount = 0

    private fun TestScope.newRepo() = ImportedSectorsRepository(
        PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { tmp.newFile("catalog-${storeCount++}.preferences_pb") },
        ),
    )

    /** Buoux réel : Autoroute (S) + Face Ouest (sans orientation). */
    private val buoux: ImportedSector = mapC2cSite(
        parseC2cWaypoint(c2cFixture("waypoint_site_buoux.json")),
        listOf(
            parseC2cWaypoint(c2cFixture("waypoint_child_buoux_autoroute.json")),
            parseC2cWaypoint(c2cFixture("waypoint_child_buoux_face_ouest.json")),
        ),
    )!!
    private val faceOuestId = "c2c:site:102357:sector:1297017"

    private val local = Sector(
        id = "local", name = "Local", latitude = 44.0, longitude = 5.0,
        subSectors = listOf(SubSector("local-a", "A", Orientation.S, RockType.SLOW)),
    )

    @Test
    fun `entree integree - source intacte, surcharge a cote`() = runTest {
        val repo = newRepo()
        val catalog = SectorCatalog(builtIn = listOf(local), imported = repo)
        repo.setOrientation("local-a", Orientation.N)

        val entry = catalog.entry("local").first() as CatalogEntry.BuiltIn
        assertEquals(Orientation.S, entry.source.subSectors.single().orientation)
        assertEquals(mapOf("local-a" to Orientation.N), entry.overrides)
        assertEquals(Orientation.N, entry.resolve().subSectors.single().orientation)
    }

    @Test
    fun `entree importee sans orientation - absente de find, presente dans entry`() = runTest {
        val repo = newRepo()
        val catalog = SectorCatalog(builtIn = listOf(local), imported = repo)
        repo.upsert(buoux.copy(subSectors = buoux.subSectors.filter { it.sourceOrientation == null }))

        assertNull(catalog.find(buoux.id).first())
        val entry = catalog.entry(buoux.id).first() as CatalogEntry.Imported
        assertEquals(OrientationStatus.UNDEFINED, entry.view.subSectors.single().status)
        assertNull(entry.resolve())

        repo.setOrientation(faceOuestId, Orientation.W)
        val fixed = catalog.entry(buoux.id).first() as CatalogEntry.Imported
        assertEquals(OrientationStatus.USER, fixed.view.subSectors.single().status)
        assertEquals(Orientation.W, fixed.resolve()?.subSectors?.single()?.orientation)
    }

    @Test
    fun `priorite unique - import de meme ID ignore dans entries, all et importedViews`() = runTest {
        val repo = newRepo()
        val catalog = SectorCatalog(builtIn = listOf(local), imported = repo)
        repo.upsert(buoux.copy(id = "local", name = "Imposteur"))
        repo.upsert(buoux)

        assertTrue(catalog.entry("local").first() is CatalogEntry.BuiltIn)
        assertEquals(listOf("local", buoux.id), catalog.entries.first().map { it.id })
        assertEquals(listOf("Local", buoux.name), catalog.current().map { it.name })
        assertEquals(listOf(buoux.id), catalog.importedViews.first().map { it.sector.id })
    }

    @Test
    fun `all derive des entrees - meme ordre, non resolus exclus`() = runTest {
        val repo = newRepo()
        val catalog = SectorCatalog(builtIn = listOf(local), imported = repo)
        repo.upsert(buoux.copy(id = "c2c:site:9", subSectors = buoux.subSectors.filter { it.sourceOrientation == null }))
        repo.upsert(buoux)

        val entries = catalog.entries.first()
        assertEquals(entries.mapNotNull { it.resolve() }, catalog.current())
        assertEquals(listOf("local", buoux.id), catalog.current().map { it.id })
    }

    @Test
    fun `entree inconnue - null`() = runTest {
        val catalog = SectorCatalog(builtIn = listOf(local), imported = newRepo())
        assertNull(catalog.entry("inconnu").first())
    }
}
