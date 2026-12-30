package com.almostblue.data.oblyk

import com.almostblue.data.Sector
import com.almostblue.data.remote.TtlDedupCache
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Client oblyk-api (`/api/v1/public/...`), sur le modèle d'OpenMeteoClient :
 * cache mémoire 24 h + déduplication des requêtes en vol.
 * Chaque appel exige l'en-tête `HttpApiAccessToken` d'une organisation ; sans
 * clé valide l'API répond 403 ([OblykAccessDeniedException]).
 */

private const val CACHE_TTL_MS = 24L * 60 * 60 * 1000 // 24h

class OblykAccessDeniedException : IOException("Oblyk : accès refusé (clé d'API absente ou invalide)")

/** GET [path] avec [query] ; renvoie le corps (vide pour un 204). */
typealias OblykFetcher = suspend (path: String, query: Map<String, String>) -> String

private val httpClient by lazy { OkHttpClient() }

fun oblykHttpFetcher(baseUrl: String, apiToken: String): OblykFetcher = { path, query ->
    withContext(Dispatchers.IO) {
        val url = "${baseUrl.trimEnd('/')}/api/v1/public/$path".toHttpUrl().newBuilder()
            .apply { query.forEach { (k, v) -> addQueryParameter(k, v) } }
            .build()
        val request = Request.Builder().url(url).header("HttpApiAccessToken", apiToken).build()
        httpClient.newCall(request).execute().use { response ->
            if (response.code == 403) throw OblykAccessDeniedException()
            if (!response.isSuccessful) throw IOException("Oblyk : HTTP ${response.code}")
            response.body?.string() ?: ""
        }
    }
}

class OblykClient(
    private val fetch: OblykFetcher,
    nowMs: () -> Long = System::currentTimeMillis,
) {
    constructor(baseUrl: String, apiToken: String) : this(oblykHttpFetcher(baseUrl, apiToken))

    private val cache = TtlDedupCache(CACHE_TTL_MS, nowMs)

    /** Recherche plein texte de falaises (`crags/search`). */
    suspend fun searchCrags(query: String, forceRefresh: Boolean = false): List<OblykCragDto> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return get("crags/search", mapOf("query" to q), forceRefresh, ::parseOblykCragSearch)
    }

    /** Falaise + secteurs → [Sector] ; null si la falaise n'a pas de GPS. */
    suspend fun getSector(cragId: Long, forceRefresh: Boolean = false): Sector? {
        val crag = get("crags/$cragId", emptyMap(), forceRefresh, ::parseOblykCrag)
        val sectors = get("crags/$cragId/crag_sectors", emptyMap(), forceRefresh, ::parseOblykCragSectors)
        return mapOblykCrag(crag, sectors)
    }

    /** Une réponse illisible lève une exception et n'est pas mise en cache. */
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
