package com.tomdebres.hither.core

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.TimeSource

/** The search of the home network (DECISIONS 417): which addresses it may ask, and what it makes of who answers. */
class ServerSearchTest {
    private val lock = Mutex()
    private val asked = mutableListOf<String>()
    private var out = 0
    private var most = 0

    private val seerr: suspend MockRequestHandleScope.() -> HttpResponseData = { json("""{"initialized":true,"applicationTitle":"Home Seerr","localLogin":true}""") }

    private fun MockRequestHandleScope.json(body: String) =
        respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun search(
        places: List<String>, vararg there: Pair<String, suspend MockRequestHandleScope.() -> HttpResponseData>, atOnce: Int = 32, limit: Long = 5_000,
        nobody: suspend () -> Unit = {},
    ) = ServerSearch({
        MockEngine { request ->
            val place = "${request.url.host}:${request.url.port}"
            lock.withLock {
                asked += request.url.toString()
                out++
                most = maxOf(most, out)
            }
            try {
                assertEquals(HttpMethod.Get, request.method)
                assertEquals(null, request.headers[HttpHeaders.Cookie])
                assertEquals(null, request.headers[HttpHeaders.Authorization])
                there.toMap()[place]?.invoke(this) ?: run {
                    nobody()
                    throw IOException("nobody there")
                }
            } finally {
                lock.withLock { out-- }
            }
        }
    }, places, atOnce, limit)

    /** In real time: the client works on its own threads, which a test's skipped clock would time out. */
    private fun real(block: suspend () -> Unit) = runTest { withContext(Dispatchers.Default) { block() } }

    @Test
    fun `the TV's own subnet - every address of it and nothing beyond`() {
        val all = searchable(listOf(HomeNetwork("192.168.4.77", 24)))
        assertEquals(254, all.size)
        assertEquals("192.168.4.1" to "192.168.4.254", all.first() to all.last())
        assertEquals((65..126).map { "10.0.0.$it" }, searchable(listOf(HomeNetwork("10.0.0.70", 26))))
        assertEquals("192.168.4.1:5055", ServerSearch.places(listOf(HomeNetwork("192.168.4.77", 24))).first())
    }

    @Test
    fun `a wider subnet is asked only round the TV itself`() {
        for (prefix in listOf(8, 16, 22, 23)) {
            assertEquals((1..254).map { "10.7.9.$it" }, searchable(listOf(HomeNetwork("10.7.9.200", prefix))), "/$prefix")
        }
    }

    @Test
    fun `only a home's own ranges - never a public neighbour's - nor a link between two machines`() {
        for (own in listOf("203.0.113.9", "172.15.0.1", "172.32.0.1", "192.169.0.1", "100.64.0.3", "169.254.10.1", "11.0.0.1")) {
            assertEquals(emptyList(), searchable(listOf(HomeNetwork(own, 24))), own)
        }
        for (own in listOf("172.16.0.5", "172.31.255.5")) assertEquals(254, searchable(listOf(HomeNetwork(own, 24))).size, own)
        assertEquals(emptyList(), searchable(listOf(HomeNetwork("10.0.0.5", 32), HomeNetwork("10.0.0.5", 31), HomeNetwork("10.0.0.5", 0))))
        assertEquals(emptyList(), searchable(listOf(HomeNetwork("fe80::1", 24), HomeNetwork("not an address", 24), HomeNetwork("10.0.0.300", 24))))
        assertEquals(emptyList(), searchable(emptyList()))
    }

    @Test
    fun `a wire and Wi-Fi on one network are asked once - and never more than two networks`() {
        assertEquals(254, searchable(listOf(HomeNetwork("192.168.1.5", 24), HomeNetwork("192.168.1.6", 24))).size)
        assertEquals(508, searchable((1..5).map { HomeNetwork("192.168.$it.5", 24) }).size)
    }

    @Test
    fun `each server is told as it answers - with its name and its address`() = real {
        val places = (1..20).map { "10.0.0.$it:5055" }
        val slow: suspend MockRequestHandleScope.() -> HttpResponseData = {
            delay(300)
            json("""{"initialized":true,"applicationTitle":"Attic"}""")
        }
        val found = search(places, "10.0.0.3:5055" to slow, "10.0.0.9:5055" to seerr).found.toList()
        assertEquals(listOf("http://10.0.0.9:5055" to "Home Seerr", "http://10.0.0.3:5055" to "Attic"), found.map { it.baseUrl to it.settings.applicationTitle })
        assertEquals(places.map { "http://$it/api/v1/settings/public" }.toSet(), asked.toSet())
        assertEquals(places.size, asked.size, "each asked once")
    }

    @Test
    fun `what isn't a Seerr that is set up is passed over`() = real {
        val found = search(
            (1..7).map { "10.0.0.$it:5055" },
            "10.0.0.1:5055" to { respond("<html>A router</html>", HttpStatusCode.OK) },
            "10.0.0.2:5055" to { json("""{"name":"another service"}""") },
            "10.0.0.3:5055" to { json("""{"initialized":false,"localLogin":true}""") },
            "10.0.0.4:5055" to { respond("""{"initialized":true}""", HttpStatusCode.Forbidden) },
            "10.0.0.5:5055" to { respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "http://elsewhere.test/api/v1/settings/public")) },
            "10.0.0.6:5055" to { respond(ByteReadChannel("""{"initialized":true,"x":"${"a".repeat(200_000)}"}"""), HttpStatusCode.OK) },
        ).found.toList()
        assertEquals(emptyList(), found)
        assertTrue(asked.none { "elsewhere" in it }, "a redirect followed off the network: $asked")
    }

    @Test
    fun `no more calls out at once than the cap`() = real {
        search((1..40).map { "10.0.0.$it:5055" }, atOnce = 6, nobody = { delay(20) }).found.toList()
        assertEquals(40, asked.size)
        assertEquals(6, most)
    }

    @Test
    fun `an address that never answers holds the search only so long`() = real {
        val from = TimeSource.Monotonic.markNow()
        val found = search(listOf("10.0.0.1:5055", "10.0.0.2:5055"), "10.0.0.2:5055" to seerr, atOnce = 1, limit = 200, nobody = { delay(60_000) }).found.toList()
        assertEquals(1, found.size)
        assertTrue(from.elapsedNow().inWholeSeconds < 10, "took ${from.elapsedNow()}")
    }

    @Test
    fun `leaving the screen ends the search - nobody else is asked`() = real {
        val search = search((1..200).map { "10.0.0.$it:5055" }, "10.0.0.1:5055" to seerr, atOnce = 2, nobody = { delay(100) })
        search.found.first()
        val then = lock.withLock { asked.size }
        delay(600)
        assertTrue(lock.withLock { asked.size } <= then + 2, "$then asked when it ended, ${asked.size} after")
        assertTrue(then < 100, "$then")
    }

    @Test
    fun `nowhere to look finds nothing`() = real {
        assertEquals(emptyList(), search(emptyList()).found.toList())
    }

    @Test
    fun `the device's own networks are read`() {
        for (network in homeNetworks()) {
            assertEquals(4, network.address.split('.').size, "$network")
            assertTrue(network.address != "127.0.0.1" && network.prefix in 1..32, "$network")
        }
    }
}
