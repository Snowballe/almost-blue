package com.almostblue.data.camptocamp

import com.almostblue.data.imported.ImportedSector
import com.almostblue.data.remote.TtlDedupCache
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Client de l'API publique Camptocamp (`api.camptocamp.org`), sans clé.
 * Cache mémoire 24 h + déduplication en vol ([TtlDedupCache]).
 *
 * Conditions d'usage de l'API (article 1975413, `api_guide.md`) :
 * - chaque requête doit porter un User-Agent qui identifie l'application et donne
 *   un moyen de contact : [userAgent] est donc obligatoire ;
 * - 100 requêtes par 10 s au plus ; au-delà, 429 avec Retry-After ;
 * - chaque document affiché porte son attribution CC BY-SA et un lien « Modifier
 *   sur Camptocamp » ([ImportedSector.attributions]).
 */

private const val CACHE_TTL_MS = 24L * 60 * 60 * 1000 // 24h
const val CAMPTOCAMP_API_URL = "https://api.camptocamp.org"

/** User-Agent exigé par les CGU de l'API : nom de l'application + moyen de contact. */
const val CAMPTOCAMP_USER_AGENT = "AlmostBlue/2.3 (+https://github.com/Snowballe/almost-blue)"

class CamptocampRateLimitedException(val retryAfterSeconds: Long?) :
    IOException("Camptocamp : limite de requêtes atteinte (réessayer dans ${retryAfterSeconds ?: "?"} s)")

/** GET [path] avec [query] ; renvoie le corps. */
typealias CamptocampFetcher = suspend (path: String, query: Map<String, String>) -> String

private val httpClient by lazy { OkHttpClient() }

fun camptocampHttpFetcher(userAgent: String, baseUrl: String = CAMPTOCAMP_API_URL): CamptocampFetcher = { path, query ->
    require(userAgent.isNotBlank()) { "Camptocamp exige un User-Agent identifiant l'application" }
    withContext(Dispatchers.IO) {
        val url = "${baseUrl.trimEnd('/')}/$path".toHttpUrl().newBuilder()
            .apply { query.forEach { (k, v) -> addQueryParameter(k, v) } }
            .build()
        val request = Request.Builder().url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (response.code == 429) throw CamptocampRateLimitedException(response.header("Retry-After")?.toLongOrNull())
            if (!response.isSuccessful) throw IOException("Camptocamp : HTTP ${response.code}")
            response.body?.string() ?: ""
        }
    }
}

class CamptocampClient(
    private val fetch: CamptocampFetcher,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    constructor(userAgent: String, baseUrl: String = CAMPTOCAMP_API_URL) :
        this(camptocampHttpFetcher(userAgent, baseUrl))

    private val cache = TtlDedupCache(CACHE_TTL_MS, nowMs)

    /** Recherche plein texte de sites d'escalade (`waypoints?wtyp=climbing_outdoor&q=`). */
    suspend fun searchSites(query: String, limit: Int = 20, forceRefresh: Boolean = false): List<C2cWaypointSummary> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val params = mapOf("wtyp" to "climbing_outdoor", "q" to q, "limit" to limit.coerceIn(1, 100).toString())
        return get("waypoints", params, forceRefresh, ::parseC2cSearch)
    }

    /** [searchSites] avec titre, région et secteurs probables marqués (voir [toSearchHits]). Même cache. */
    suspend fun searchSiteHits(query: String, limit: Int = 20, forceRefresh: Boolean = false): List<C2cSearchHit> =
        toSearchHits(searchSites(query, limit, forceRefresh))

    /**
     * Site + documents complets de ses secteurs enfants → [ImportedSector] ; null sans GPS.
     * Coût : 1 + N requêtes (N = secteurs enfants `climbing_outdoor`), toutes mises en cache.
     */
    suspend fun getSector(siteId: Long, forceRefresh: Boolean = false): ImportedSector? {
        val site = getWaypoint(siteId, forceRefresh)
        val children = site.associations.waypointChildren
            .filter { it.waypointType == "climbing_outdoor" }
            .map { getWaypoint(it.documentId, forceRefresh) }
        return mapC2cSite(site, children, nowMs())
    }

    private suspend fun getWaypoint(id: Long, forceRefresh: Boolean): C2cWaypoint =
        get("waypoints/$id", emptyMap(), forceRefresh, ::parseC2cWaypoint)

    private suspend fun <T : Any> get(
        path: String,
        query: Map<String, String>,
        forceRefresh: Boolean,
        parse: (String) -> T,
    ): T {
        val key = path + query.entries.sortedBy { it.key }.joinToString("&", prefix = "?") { "${it.key}=${it.value}" }
        return cache.get(key, forceRefresh) { parse(fetch(path, query)) }
    }
}
