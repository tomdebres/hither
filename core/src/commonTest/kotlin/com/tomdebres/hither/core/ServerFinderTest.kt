package com.tomdebres.hither.core

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.TimeSource

/** Which server a typed address means, against made-up networks: what stands at each base URL, nothing anywhere else. */
class ServerFinderTest {
    private val asked = mutableSetOf<String>()
    private val log = FailureLog({ 0L })

    private val seerr: suspend MockRequestHandleScope.() -> HttpResponseData = { json("""{"initialized":true,"applicationTitle":"Seerr","localLogin":true}""") }
    private val page: suspend MockRequestHandleScope.() -> HttpResponseData = { respond("<html>A router</html>", HttpStatusCode.OK) }
    private val login: suspend MockRequestHandleScope.() -> HttpResponseData = {
        respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://login.elsewhere.test/"))
    }

    private fun MockRequestHandleScope.json(body: String) =
        respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun slow(millis: Long, then: suspend MockRequestHandleScope.() -> HttpResponseData): suspend MockRequestHandleScope.() -> HttpResponseData = {
        delay(millis)
        then()
    }

    private fun finder(vararg network: Pair<String, suspend MockRequestHandleScope.() -> HttpResponseData>, limit: Long = 5_000, grace: Long = 300) =
        ServerFinder({ baseUrl ->
            asked += baseUrl
            val engine = MockEngine { request ->
                assertEquals("$baseUrl/api/v1/settings/public", request.url.toString())
                val there = network.toMap()[baseUrl] ?: throw IOException("nobody there")
                there()
            }
            SeerrClient(engine, baseUrl, AcceptAllCookiesStorage())
        }, log, limit, grace)

    /** In real time: the client works on its own threads, which a test's skipped clock would time out. */
    private fun real(block: suspend () -> Unit) = runTest { withContext(Dispatchers.Default) { block() } }

    private suspend fun failure(finder: ServerFinder, typed: String): SignInFailure = try {
        fail("found ${finder.find(typed).baseUrl}")
    } catch (e: SeerrException) {
        signInFailure(e)
    }

    @Test
    fun `an IP address finds Seerr on its own port`() = real {
        val found = finder("http://192.0.2.10" to page, "http://192.0.2.10:5055" to seerr).find("192.0.2.10")
        assertEquals("http://192.0.2.10:5055", found.baseUrl)
        assertEquals("Seerr", found.settings.applicationTitle)
        assertTrue(log.failures.value.isEmpty(), "the addresses nobody is at are no failures: ${log.failures.value}")
    }

    @Test
    fun `https is taken over http where both answer - even when it is slower`() = real {
        val found = finder("https://nas:5055" to slow(100, seerr), "http://nas:5055" to seerr, grace = 2_000).find("nas")
        assertEquals("https://nas:5055", found.baseUrl)
    }

    @Test
    fun `an address with nobody there holds up no other`() = real {
        val from = TimeSource.Monotonic.markNow()
        val found = finder("https://nas" to slow(60_000, seerr), "http://nas:5055" to seerr, limit = 30_000, grace = 200).find("nas")
        assertEquals("http://nas:5055", found.baseUrl)
        assertTrue(from.elapsedNow().inWholeSeconds < 10, "took ${from.elapsedNow()}")
    }

    @Test
    fun `nothing in time is unreachable`() = real {
        assertEquals(SignInFailure.UNREACHABLE, failure(finder("https://seerr.example.com" to slow(60_000, seerr), limit = 200), "seerr.example.com"))
    }

    @Test
    fun `a sub-path is found under a pasted page - and the root when Seerr is there`() = real {
        assertEquals("https://example.com/seerr", finder("https://example.com/seerr" to seerr, "https://example.com" to page).find("https://example.com/seerr/login").baseUrl)
        assertEquals("https://example.com", finder("https://example.com" to seerr).find("https://example.com/somewhere").baseUrl)
    }

    @Test
    fun `a public name is never signed in to without encryption unasked - but told that it could be`() = real {
        assertEquals(SignInFailure.ONLY_HTTP, failure(finder("http://seerr.example.com" to seerr), "seerr.example.com"))
        assertEquals("http://seerr.example.com", finder("http://seerr.example.com" to seerr).find("http://seerr.example.com").baseUrl)
        assertEquals("https://seerr.example.com", finder("https://seerr.example.com" to seerr, "http://seerr.example.com" to seerr).find("http://seerr.example.com").baseUrl)
    }

    @Test
    fun `a web login in front is told - whatever else answers`() = real {
        assertEquals(SignInFailure.WEB_LOGIN, failure(finder("https://seerr.example.com" to login, "http://seerr.example.com" to seerr), "seerr.example.com"))
        assertTrue("http://seerr.example.com" !in asked, "asked without encryption: $asked")
        assertEquals(SignInFailure.WEB_LOGIN, failure(finder("https://nas" to login, "http://nas" to page), "nas"))
    }

    @Test
    fun `another service is told for the address typed - not for one Hither guessed`() = real {
        assertEquals(SignInFailure.NOT_SEERR, failure(finder("https://example.com" to page), "example.com"))
        assertEquals(SignInFailure.NOT_SEERR, failure(finder("http://nas:8080" to page), "nas:8080"))
        assertEquals(SignInFailure.UNREACHABLE, failure(finder("http://nas" to page), "nas"))
    }

    @Test
    fun `another service's JSON is not a Seerr`() = real {
        assertEquals(SignInFailure.NOT_SEERR, failure(finder("http://nas:8080" to { json("{}") }), "nas:8080"))
    }

    @Test
    fun `a search that fails is one line in Diagnostics`() = real {
        failure(finder(), "nas")
        assertEquals(1, log.failures.value.size, "${log.failures.value}")
        assertEquals("/settings/public", log.failures.value.single().path)
    }
}
