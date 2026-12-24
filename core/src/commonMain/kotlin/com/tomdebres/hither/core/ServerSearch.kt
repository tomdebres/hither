package com.tomdebres.hither.core

import com.tomdebres.hither.core.model.PublicSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readString

/**
 * Looks for Seerr servers on the home network (DECISIONS 417). Seerr doesn't announce itself, so each of [places]
 * ("192.168.1.20:5055") is asked for its public settings, as [ServerFinder] asks a typed address: a call that needs no
 * session, carries no cookie and names nobody. It runs only while something collects [found], never signs in, and follows
 * no redirect, so nothing outside [places] is asked.
 *
 * Only a server that is set up is found: one that isn't lets nobody in yet.
 */
class ServerSearch internal constructor(
    private val engine: () -> HttpClientEngine,
    private val places: List<String>,
    /** Calls out at once: a home router's table, and an old Apple TV, are small. */
    private val atOnce: Int,
    /** What one place gets: a server on the same network answers in milliseconds, and most places have nobody there. */
    private val limitMillis: Long,
) {
    constructor(engine: () -> HttpClientEngine, places: List<String>) : this(engine, places, 32, 2_000)

    /** Each server as it answers, and the end once every place has been asked. It never fails: a search that can't be made finds nothing. */
    val found: Flow<FoundServer> = channelFlow {
        if (places.isEmpty()) return@channelFlow
        val engine = engine()
        val http = HttpClient(engine) {
            expectSuccess = false
            followRedirects = false
            install(HttpTimeout) {
                connectTimeoutMillis = limitMillis
                requestTimeoutMillis = limitMillis
            }
        }
        try {
            val turns = Semaphore(atOnce)
            coroutineScope {
                places.forEach { place -> launch { turns.withPermit { ask(http, "http://$place") }?.let { send(it) } } }
            }
        } finally {
            http.close()
            engine.close()
        }
    }.flowOn(Dispatchers.Default)

    private suspend fun ask(http: HttpClient, baseUrl: String): FoundServer? = try {
        withTimeoutOrNull(limitMillis) {
            http.prepareGet("$baseUrl/api/v1/settings/public").execute { response ->
                if (response.status != HttpStatusCode.OK) return@execute null
                // Whatever answers there is a stranger: no more of it is read than a Seerr's settings could be.
                val body = response.bodyAsChannel().readRemaining(MOST_READ).readString()
                SeerrClient.json.decodeFromString(PublicSettings.serializer(), body).takeIf { it.initialized }?.let { FoundServer(baseUrl, it) }
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    companion object {
        /** Where a Seerr on [networks] would be: its own port at each address ([searchable]). */
        fun places(networks: List<HomeNetwork>): List<String> = searchable(networks).map { "$it:${ServerAddress.SEERR_PORT}" }

        private const val MOST_READ = 64L * 1024
    }
}
