package com.almostblue.data.remote

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Cache mémoire à durée de vie fixe + déduplication des chargements en vol,
 * partagé par les clients d'API de secteurs (Oblyk, Camptocamp).
 *
 * Seule une valeur chargée sans exception est mise en cache : une erreur réseau
 * ou une réponse illisible est relancée au prochain appel.
 */
class TtlDedupCache(
    private val ttlMs: Long,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    private data class Entry(val value: Any, val ts: Long)

    private val mutex = Mutex()
    private val cache = HashMap<String, Entry>()
    private val pending = HashMap<String, CompletableDeferred<Any>>()

    /** [forceRefresh] ignore la lecture du cache mais garde la dédup et l'écriture. */
    @Suppress("UNCHECKED_CAST")
    suspend fun <T : Any> get(key: String, forceRefresh: Boolean = false, load: suspend () -> T): T {
        var inFlight: CompletableDeferred<Any>? = null
        var owned: CompletableDeferred<Any>? = null
        mutex.withLock {
            if (!forceRefresh) {
                cache[key]?.let { if (nowMs() - it.ts < ttlMs) return it.value as T }
            }
            val existing = pending[key]
            if (existing != null) inFlight = existing
            else owned = CompletableDeferred<Any>().also { pending[key] = it }
        }
        // Attendre hors du mutex : le propriétaire en a besoin pour publier.
        inFlight?.let { return it.await() as T }
        val own = owned!!

        try {
            val value = load()
            mutex.withLock { cache[key] = Entry(value, nowMs()) }
            own.complete(value)
            return value
        } catch (e: Throwable) {
            own.completeExceptionally(e)
            throw e
        } finally {
            mutex.withLock { pending.remove(key) }
        }
    }
}
