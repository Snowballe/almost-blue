package com.almostblue.data.oblyk

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class OblykClientTest {

    private val ttlMs = 24L * 60 * 60 * 1000 // doit correspondre à OblykClient

    /** Fetcher factice : sert les fixtures par chemin et journalise les appels. */
    private class FakeFetcher {
        val calls = mutableListOf<Pair<String, Map<String, String>>>()
        var gate: CompletableDeferred<Unit>? = null
        var failWith: Throwable? = null
        var bodies = mapOf(
            "crags/3" to oblykFixture("crag_detail.json"),
            "crags/3/crag_sectors" to oblykFixture("crag_sectors.json"),
            "crags/search" to oblykFixture("crag_search.json"),
        )

        suspend fun fetch(path: String, query: Map<String, String>): String {
            calls += path to query
            gate?.await()
            failWith?.let { throw it }
            return bodies[path] ?: throw IOException("HTTP 404")
        }
    }

    private var now = 1_000_000L
    private val fetcher = FakeFetcher()
    private val client = OblykClient(fetcher::fetch) { now }

    @Test
    fun `getSector - falaise puis secteurs, mappes`() = runTest {
        val sector = client.getSector(3)
        assertNotNull(sector)
        assertEquals("oblyk:crag:3", sector!!.id)
        assertEquals(6, sector.subSectors.size)
        assertEquals(listOf("crags/3", "crags/3/crag_sectors"), fetcher.calls.map { it.first })
    }

    @Test
    fun `cache - reutilise pendant 24h, refetch apres`() = runTest {
        client.getSector(3)
        now += ttlMs - 1
        client.getSector(3)
        assertEquals(2, fetcher.calls.size)
        now += 1
        client.getSector(3)
        assertEquals(4, fetcher.calls.size)
    }

    @Test
    fun `forceRefresh - ignore le cache`() = runTest {
        client.getSector(3)
        client.getSector(3, forceRefresh = true)
        assertEquals(4, fetcher.calls.size)
    }

    @Test
    fun `dedup - deux appels simultanes, un seul fetch`() = runTest {
        fetcher.gate = CompletableDeferred()
        val a = async { client.searchCrags("buoux") }
        val b = async { client.searchCrags("buoux") }
        yield()
        fetcher.gate!!.complete(Unit)
        assertEquals(a.await(), b.await())
        assertEquals(1, fetcher.calls.size)
    }

    @Test
    fun `recherche - requete taillee et cle de cache par requete`() = runTest {
        client.searchCrags("  buoux ")
        client.searchCrags("buoux")
        client.searchCrags("verdon")
        assertEquals(listOf(mapOf("query" to "buoux"), mapOf("query" to "verdon")), fetcher.calls.map { it.second })
    }

    @Test
    fun `recherche vide - aucun appel`() = runTest {
        assertEquals(emptyList<OblykCragDto>(), client.searchCrags("   "))
        assertTrue(fetcher.calls.isEmpty())
    }

    @Test
    fun `erreur - propagee, non mise en cache`() = runTest {
        fetcher.failWith = OblykAccessDeniedException()
        try {
            client.searchCrags("buoux")
            fail("exception attendue")
        } catch (_: OblykAccessDeniedException) {
        }
        fetcher.failWith = null
        assertEquals(1, client.searchCrags("buoux").size)
        assertEquals(2, fetcher.calls.size)
    }

    @Test
    fun `reponse illisible - IOException, non mise en cache`() = runTest {
        fetcher.bodies = fetcher.bodies + ("crags/search" to "<html>maintenance</html>")
        try {
            client.searchCrags("buoux")
            fail("exception attendue")
        } catch (_: IOException) {
        }
        fetcher.bodies = fetcher.bodies + ("crags/search" to oblykFixture("crag_search.json"))
        assertEquals(1, client.searchCrags("buoux").size)
        assertEquals(2, fetcher.calls.size)
    }
}
