package com.almostblue.ui.screens

import com.almostblue.data.Sector
import com.almostblue.data.SubSector
import com.almostblue.data.camptocamp.C2cAttribution
import com.almostblue.data.camptocamp.CamptocampRateLimitedException
import com.almostblue.data.camptocamp.c2cFixture
import com.almostblue.data.camptocamp.mapC2cSite
import com.almostblue.data.camptocamp.parseC2cSearch
import com.almostblue.data.camptocamp.parseC2cWaypoint
import com.almostblue.data.camptocamp.toSearchHits
import com.almostblue.data.imported.CatalogEntry
import com.almostblue.data.imported.ImportedSector
import com.almostblue.data.imported.OrientationStatus
import com.almostblue.data.imported.view
import com.almostblue.domain.Orientation
import com.almostblue.domain.RockType
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SectorUiModelsTest {

    // Fixtures réelles : site Buoux, enfants Autoroute (S, mollasse) et Face Ouest (sans orientation)
    private val buoux: ImportedSector = mapC2cSite(
        parseC2cWaypoint(c2cFixture("waypoint_site_buoux.json")),
        listOf(
            parseC2cWaypoint(c2cFixture("waypoint_child_buoux_autoroute.json")),
            parseC2cWaypoint(c2cFixture("waypoint_child_buoux_face_ouest.json")),
        ),
    )!!
    private val autorouteId = buoux.subSectors.first { it.sourceOrientation == Orientation.S }.id
    private val faceOuestId = buoux.subSectors.first { it.sourceOrientation == null }.id

    /** Site sans aucune orientation : uniquement l'enfant Face Ouest. */
    private val allUndefined: ImportedSector = mapC2cSite(
        parseC2cWaypoint(c2cFixture("waypoint_site_buoux.json")),
        listOf(parseC2cWaypoint(c2cFixture("waypoint_child_buoux_face_ouest.json"))),
    )!!.copy(id = "c2c:site:999")

    private val primel = Sector(
        id = "primel", name = "Primel", latitude = 48.7, longitude = -3.8,
        subSectors = listOf(SubSector("primel-a", "Dalle", Orientation.W, RockType.FAST)),
    )

    private fun imported(sector: ImportedSector, overrides: Map<String, Orientation> = emptyMap()) =
        CatalogEntry.Imported(sector.view(overrides), overrides)

    private fun builtIn(overrides: Map<String, Orientation> = emptyMap()) = CatalogEntry.BuiltIn(primel, overrides)

    // ── Détail ─────────────────────────────────────────────────────────────────

    @Test
    fun `detail importe - sous-secteur a definir present, statuts source et undefined`() {
        val d = buildSectorDetail(imported(buoux))
        assertTrue(d.isImported)
        assertEquals(buoux.attributions, d.attributions)
        assertEquals(1, d.undefinedCount)
        val auto = d.rows.first { it.id == autorouteId }
        assertEquals(Orientation.S, auto.orientation)
        assertEquals(OrientationStatus.SOURCE, auto.status)
        val ouest = d.rows.first { it.id == faceOuestId }
        assertNull(ouest.orientation)
        assertEquals(OrientationStatus.UNDEFINED, ouest.status)
        assertNull(resetToSourceLabel(ouest))
    }

    @Test
    fun `detail importe - surcharge utilisateur, retour a la source propose`() {
        val overrides = mapOf(faceOuestId to Orientation.W, autorouteId to Orientation.SE)
        val d = buildSectorDetail(imported(buoux, overrides))
        val ouest = d.rows.first { it.id == faceOuestId }
        assertEquals(Orientation.W, ouest.orientation)
        assertEquals(OrientationStatus.USER, ouest.status)
        assertEquals("Revenir à la source (à définir)", resetToSourceLabel(ouest))
        val auto = d.rows.first { it.id == autorouteId }
        assertEquals("Revenir à la source (S)", resetToSourceLabel(auto))
        assertEquals(0, d.undefinedCount)
    }

    @Test
    fun `detail integre - source Sectors kt, surcharge par ID`() {
        val plain = buildSectorDetail(builtIn())
        assertEquals(false, plain.isImported)
        assertEquals(OrientationStatus.SOURCE, plain.rows.single().status)
        assertNull(resetToSourceLabel(plain.rows.single()))

        val fixed = buildSectorDetail(builtIn(mapOf("primel-a" to Orientation.NW)))
        val row = fixed.rows.single()
        assertEquals(Orientation.NW, row.orientation)
        assertEquals(Orientation.W, row.sourceOrientation)
        assertEquals(OrientationStatus.USER, row.status)
        assertEquals("Revenir à la source (W)", resetToSourceLabel(row))
    }

    @Test
    fun `detail - importe sans aucune orientation reste trouvable`() {
        val d = buildSectorDetail(imported(allUndefined))
        assertEquals(allUndefined.subSectors.size, d.rows.size)
        assertEquals(d.rows.size, d.undefinedCount)
    }

    // ── Liste ──────────────────────────────────────────────────────────────────

    @Test
    fun `importes a completer - seulement ceux sans aucune orientation`() {
        val views = listOf(buoux.view(emptyMap()), allUndefined.view(emptyMap()))
        assertEquals(listOf(allUndefined.id), incompleteImported(views).map { it.sector.id })
        // Une orientation fixée le fait sortir de la section
        val fixed = listOf(allUndefined.view(mapOf(allUndefined.subSectors[0].id to Orientation.W)))
        assertTrue(incompleteImported(fixed).isEmpty())
    }

    @Test
    fun `compte des a definir par secteur, zeros exclus`() {
        val views = listOf(buoux.view(emptyMap()), buoux.copy(id = "c2c:site:2").view(mapOf(faceOuestId to Orientation.W)))
        assertEquals(mapOf(buoux.id to 1), undefinedCounts(views))
    }

    @Test
    fun `recherche sur les importes a completer - secteur ou sous-secteur, sans accents`() {
        val views = listOf(allUndefined.view(emptyMap()))
        assertEquals(1, filterImportedViews(views, "BUOUX").size)
        assertEquals(1, filterImportedViews(views, "face ouest").size)
        assertEquals(1, filterImportedViews(views, "").size)
        assertTrue(filterImportedViews(views, "primel").isEmpty())
    }

    // ── Import ─────────────────────────────────────────────────────────────────

    @Test
    fun `apercu - orientation ou a definir, roche`() {
        val rows = previewRows(buoux)
        val auto = rows.first { it.orientation == Orientation.S }
        assertEquals(RockType.SLOW, auto.rockType)
        assertEquals(false, auto.undefined)
        val ouest = rows.single { it.undefined }
        assertNull(ouest.orientation)
    }

    @Test
    fun `messages d'erreur - limite de requetes, reseau, autre`() {
        assertEquals(
            "Camptocamp limite le nombre de requêtes. Tu peux réessayer dans 12 s.",
            camptocampErrorMessage(CamptocampRateLimitedException(12)),
        )
        assertEquals(
            "Camptocamp limite le nombre de requêtes. Tu peux réessayer dans un instant.",
            camptocampErrorMessage(CamptocampRateLimitedException(null)),
        )
        assertEquals(
            "Camptocamp est injoignable. Tu peux vérifier la connexion et réessayer.",
            camptocampErrorMessage(IOException("HTTP 503")),
        )
        assertEquals("Erreur inattendue pendant l'échange avec Camptocamp.", camptocampErrorMessage(IllegalStateException()))
    }

    @Test
    fun `libelles de roche - une entree par classe`() {
        assertEquals(RockType.entries.size, RockType.entries.map { it.label() }.toSet().size)
    }

    // ── Attribution ────────────────────────────────────────────────────────────

    @Test
    fun `attribution - source, licence avec lien, un lien Modifier par document`() {
        val m = attributionModel(buoux.attributions)!!
        assertEquals("camptocamp.org", m.source.label)
        assertEquals("https://www.camptocamp.org/waypoints/history/102357/en", m.source.url)
        assertEquals(listOf(Link("CC BY-SA 3.0", "https://creativecommons.org/licenses/by-sa/3.0/")), m.licenses)
        assertEquals(3, m.editLinks.size)
        assertEquals(m.editLinks[0], m.siteEditLink)
        assertEquals(2, m.sectorEditLinks.size)
        assertEquals(Link("Modifier « Buoux » sur Camptocamp", "https://www.camptocamp.org/waypoints/102357"), m.editLinks[0])
    }

    @Test
    fun `attribution - licence absente repli CC BY-SA 3_0, liste vide rien`() {
        val bare = C2cAttribution(1, "X", "https://www.camptocamp.org/waypoints/1", null, null, null)
        val m = attributionModel(listOf(bare))!!
        assertEquals("https://www.camptocamp.org/waypoints/1", m.source.url)
        assertEquals("CC BY-SA 3.0", m.licenses.single().label)
        assertNull(attributionModel(emptyList()))
    }

    @Test
    fun `libelle de licence`() {
        assertEquals("CC BY-SA 3.0", licenseLabel("CC-BY-SA-3.0"))
        assertEquals("CC BY-NC-SA 4.0", licenseLabel("CC-BY-NC-SA-4.0"))
        assertEquals("ODbL", licenseLabel("ODbL"))
    }

    // ── Résultats de recherche ─────────────────────────────────────────────────

    @Test
    fun `resultats - sites d'abord, secteurs probables ensuite, ordre de l'API conserve`() {
        // Réponse réelle inversée : les secteurs « Buoux - … » arrivent avant le site Buoux
        val hits = toSearchHits(parseC2cSearch(c2cFixture("waypoints_search_buoux.json")).reversed())
        val ordered = orderSearchHits(hits)
        assertEquals(hits.size, ordered.size)
        assertEquals("Buoux", ordered.first().title)
        assertEquals(hits.filter { it.isProbableSector }.map { it.title }, ordered.drop(1).map { it.title })
        assertEquals(listOf("Buoux - Emoro", "Buoux - Excalibur", "Buoux - DSF", "Buoux - Aiguebrun"), ordered.drop(1).map { it.title })
    }

    @Test
    fun `resultats - mention secteur de parent, rien pour un site`() {
        val hits = toSearchHits(parseC2cSearch(c2cFixture("waypoints_search_buoux.json")))
        assertNull(probableSectorLabel(hits.first { it.title == "Buoux" }))
        assertEquals("secteur de Buoux", probableSectorLabel(hits.first { it.title == "Buoux - DSF" }))
    }

    // ── Coordonnées ────────────────────────────────────────────────────────────

    @Test
    fun `coordonnees - hemisphere selon le signe, valeur absolue`() {
        assertEquals("48.7166°N, 3.8179°O", formatCoordinates(48.716648, -3.817888))
        assertEquals("43.8297°N, 5.5803°E", formatCoordinates(43.8297, 5.5803))
        assertEquals("33.9249°S, 18.4241°E", formatCoordinates(-33.9249, 18.4241))
        assertEquals("0.0000°N, 0.0000°E", formatCoordinates(0.0, 0.0))
    }

    @Test
    fun `message d'echec d'enregistrement - tutoiement, ton qui propose`() {
        assertTrue(IMPORT_SAVE_ERROR.endsWith("Tu peux réessayer."))
    }
}
