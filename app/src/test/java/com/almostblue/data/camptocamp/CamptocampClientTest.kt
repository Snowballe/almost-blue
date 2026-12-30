package com.almostblue.data.camptocamp

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CamptocampClientTest {

    private val ttlMs = 24L * 60 * 60 * 1000 // doit correspondre à CamptocampClient

    /** Sert le site réel ; chaque enfant reçoit le document réel d'Autoroute, renuméroté. */
    private class FakeFetcher {
        val calls = mutableListOf<Pair<String, Map<String, String>>>()
        var gate: CompletableDeferred<Unit>? = null
        var failWith: Throwable? = null
        private val site = c2cFixture("waypoint_site_buoux.json")
        private val child = c2cFixture("waypoint_child_buoux_autoroute.json")
        private val search = c2cFixture("waypoints_search_buoux.json")

        suspend fun fetch(path: String, query: Map<String, String>): String {
            calls += path to query
            gate?.await()
            failWith?.let { throw it }
            return when {
                path == "waypoints" -> search
                path == "waypoints/102357" -> site
                path.startsWith("waypoints/") -> child.replace("103119", path.removePrefix("waypoints/"))
                else -> throw IOException("HTTP 404")
            }
        }
    }

    private var now = 1_000_000L
    private val fetcher = FakeFetcher()
    private val client = CamptocampClient(fetcher::fetch) { now }

    @Test
    fun `getSector - site puis ses 12 enfants`() = runTest {
        val result = client.getSector(102357)!!
        assertEquals(13, fetcher.calls.size)
        assertEquals("waypoints/102357", fetcher.calls[0].first)
        assertEquals(12, result.sector.subSectors.size) // 12 enfants × 1 orientation
        assertEquals(13, result.attributions.size)
    }

    @Test
    fun `cache - 24h puis refetch`() = runTest {
        client.getSector(102357)
        now += ttlMs - 1
        client.getSector(102357)
        assertEquals(13, fetcher.calls.size)
        now += 1
        client.getSector(102357)
        assertEquals(26, fetcher.calls.size)
    }

    @Test
    fun `forceRefresh - ignore le cache`() = runTest {
        client.getSector(102357)
        client.getSector(102357, forceRefresh = true)
        assertEquals(26, fetcher.calls.size)
    }

    @Test
    fun `dedup - deux recherches simultanees, un seul fetch`() = runTest {
        fetcher.gate = CompletableDeferred()
        val a = async { client.searchSites("buoux") }
        val b = async { client.searchSites("buoux") }
        yield()
        fetcher.gate!!.complete(Unit)
        assertEquals(a.await(), b.await())
        assertEquals(1, fetcher.calls.size)
    }

    @Test
    fun `recherche - parametres envoyes, limite bornee`() = runTest {
        client.searchSites("  buoux ", limit = 500)
        assertEquals(
            mapOf("wtyp" to "climbing_outdoor", "q" to "buoux", "limit" to "100"),
            fetcher.calls.single().second,
        )
    }

    @Test
    fun `recherche vide - aucun appel`() = runTest {
        assertTrue(client.searchSites(" ").isEmpty())
        assertTrue(fetcher.calls.isEmpty())
    }

    @Test
    fun `429 - propage, non mis en cache`() = runTest {
        fetcher.failWith = CamptocampRateLimitedException(10)
        try {
            client.searchSites("buoux")
            fail("exception attendue")
        } catch (e: CamptocampRateLimitedException) {
            assertEquals(10L, e.retryAfterSeconds)
        }
        fetcher.failWith = null
        assertEquals(5, client.searchSites("buoux").size)
        assertEquals(2, fetcher.calls.size)
    }

    @Test
    fun `User-Agent vide - refuse avant tout appel reseau`() = runTest {
        try {
            camptocampHttpFetcher(" ")("waypoints/1", emptyMap())
            fail("exception attendue")
        } catch (_: IllegalArgumentException) {
        }
    }
}
