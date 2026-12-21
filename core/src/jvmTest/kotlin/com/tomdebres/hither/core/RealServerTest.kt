package com.tomdebres.hither.core

import com.tomdebres.hither.core.model.DiscoverQuery
import com.tomdebres.hither.core.model.IssueBody
import com.tomdebres.hither.core.model.IssueType
import com.tomdebres.hither.core.model.MediaStatus
import com.tomdebres.hither.core.model.MediaType
import com.tomdebres.hither.core.model.RequestBody
import com.tomdebres.hither.core.model.RequestStatus
import com.tomdebres.hither.core.rules.hasQuickConnect
import com.tomdebres.hither.core.rules.signInMethods
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.net.HttpURLConnection
import java.net.URI

/**
 * Every call the apps make, against a real server: which versions work is known by running this, not by reading them
 * (the README's list). Skipped unless `HITHER_REAL_SEERR` names one or more, so `./verify` and CI never run it:
 *
 *     HITHER_REAL_SEERR=http://127.0.0.1:5157,http://127.0.0.1:5155 ./gradlew :core:jvmTest --tests '*RealServerTest*'
 *
 * The server is a throwaway one with Jellyfin and these made-up accounts, and reaches TMDB: an owner, a member it holds
 * ([MEMBER]), one it does not ([STRANGER]), a local account ([LOCAL]). The tests request, approve and report on it, and
 * take their own titles away again. **Never a server people use.**
 */
@RunWith(Parameterized::class)
class RealServerTest(private val base: String) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun servers(): List<String> = System.getenv("HITHER_REAL_SEERR").orEmpty().split(',').map { it.trim().trimEnd('/') }

        private val OWNER = "jelly-admin" to "jelly-admin-password"
        private val MEMBER = "robin" to "robin-password"
        private val STRANGER = "sasha" to "sasha-password"
        private val LOCAL = "family@example.invalid" to "family-password"

        /** Fight Club and Breaking Bad, for what is requested; TMDB's ids. */
        private const val FILM = 550
        private const val SERIES = 1396
    }

    private val clients = mutableListOf<SeerrClient>()

    private fun seerr() = SeerrClient(OkHttp.create(), base, AcceptAllCookiesStorage()).also { clients += it }
    private suspend fun signedIn(account: Pair<String, String>) = seerr().also { it.signInWithMediaServer(account.first, account.second) }

    @Before
    fun real() {
        assumeTrue("no HITHER_REAL_SEERR", base.isNotEmpty())
        clear()
        // The member may request, and report and see issues.
        owner("POST", "/user/${memberId()}/settings/permissions", """{"permissions":${Permission.REQUEST + Permission.CREATE_ISSUES + Permission.VIEW_ISSUES}}""")
    }

    @After
    fun close() {
        if (base.isNotEmpty()) clear()
        clients.forEach { it.close() }
    }

    @Test
    fun foundByItsAddressWithItsWaysIn() = runBlocking {
        val found = ServerFinder({ SeerrClient(OkHttp.create(), it, AcceptAllCookiesStorage()) }, null).find(base.removePrefix("http://"))
        assertEquals(base, found.baseUrl)
        val version = seerr().status().version
        val methods = signInMethods(found.settings, version)
        println("real server: $version, ${found.settings.applicationTitle}, $methods")
        assertTrue("local sign-in", methods.local)
        assertTrue("Jellyfin sign-in", methods.mediaServerPassword)
        // Offered exactly where the server has it: asked, it starts a code there and answers 404 elsewhere.
        val starts = try { seerr().startQuickConnect(); true } catch (e: SeerrException.Http) { assertEquals(404, e.status); false }
        assertEquals("Quick Connect as the server has it ($version)", starts, methods.quickConnect)
        assertEquals(starts, hasQuickConnect(version))
    }

    @Test
    fun aRefusedSignInSaysWhy() = runBlocking {
        refused<SeerrException.Refused>("Jellyfin, a wrong password") { seerr().signInWithMediaServer(MEMBER.first, "wrong") }
        refused<SeerrException.Refused>("Jellyfin, nobody of that name") { seerr().signInWithMediaServer("nobody", "wrong") }
        refused<SeerrException.NotImported>("Jellyfin, not imported") { seerr().signInWithMediaServer(STRANGER.first, STRANGER.second) }
        refused<SeerrException.Refused>("local, a wrong password") { seerr().signIn(LOCAL.first, "wrong") }
        refused<SeerrException.SignedOut>("no session") { seerr().me() }
    }

    @Test
    fun signsInBothWaysAndOut() = runBlocking {
        for (client in listOf(signedIn(MEMBER), seerr().also { it.signIn(LOCAL.first, LOCAL.second) })) {
            val me = client.me()
            assertTrue("$me may request", Permission.hasAny(me.permissions, Permission.REQUEST))
            assertTrue("$me has a name", me.displayName.isNotBlank())
            client.signOut()
            refused<SeerrException.SignedOut>("after signing out") { client.me() }
        }
    }

    @Test
    fun browses() = runBlocking {
        val client = signedIn(MEMBER)
        assertTrue("Discover's rows", client.discoverSliders().any { it.enabled })
        for ((name, page) in listOf(
            "trending" to client.trending(), "films" to client.popularMovies(), "series" to client.popularSeries(),
            "upcoming films" to client.upcomingMovies(), "upcoming series" to client.upcomingSeries(),
            "search" to client.search("star wars & co"), "search, plain" to client.search("breaking bad"),
            "similar" to client.similar(MediaType.MOVIE, FILM), "recommended" to client.recommendations(MediaType.TV, SERIES),
            "a sorted, filtered page" to client.discover(MediaType.MOVIE, DiscoverQuery(sortBy = "vote_average.desc", genre = "18", watchProviders = "8", watchRegion = "GB")),
            "a sorted page of series" to client.discover(MediaType.TV, DiscoverQuery(sortBy = "popularity.desc", language = "en")),
            "a studio" to client.studioMovies(420), "a network" to client.networkSeries(213),
        )) if (name != "search") assertTrue("$name has titles", page.results.isNotEmpty())
        val film = client.movie(FILM)
        assertEquals("Fight Club", film.title)
        assertTrue("its cast", film.credits.cast.isNotEmpty())
        assertTrue("the series' seasons", client.tv(SERIES).seasons.size >= 5)
        assertNotNull("ratings answer", listOf(client.ratings(MediaType.MOVIE, FILM), client.ratings(MediaType.TV, SERIES)))
        assertTrue("a collection", client.collection(10).parts.size >= 9)
        assertTrue("a person", client.person(287).name == "Brad Pitt" && client.personCredits(287).cast.isNotEmpty())
        assertTrue("the filters' lists", client.genres(MediaType.TV).isNotEmpty() && client.languages().isNotEmpty() && client.watchProviders(MediaType.MOVIE, "GB").isNotEmpty())
        client.quota(client.me().id)
        client.library()
        Unit
    }

    @Test
    fun requestsAndCancels() = runBlocking {
        val client = signedIn(MEMBER)
        val me = client.me().id
        val made = client.request(RequestBody("movie", FILM))
        assertEquals(RequestStatus.PENDING, made.status)
        refused<SeerrException.AlreadyRequested>("the same film again") { client.request(RequestBody("movie", FILM)) }
        assertTrue("on My Requests", client.requests(requestedBy = me).results.any { it.id == made.id && it.media?.tmdbId == FILM })
        val media = client.movie(FILM).mediaInfo
        assertEquals("the film's page", MediaStatus.PENDING, media?.status)
        assertTrue("the film's page lists it", media!!.requests.any { it.id == made.id })
        client.cancelRequest(made.id)
        assertFalse("gone from My Requests", client.requests(requestedBy = me).results.any { it.id == made.id })
        assertTrue("the film can be asked for again", client.movie(FILM).mediaInfo?.status.let { it == null || it == MediaStatus.UNKNOWN })
    }

    @Test
    fun approvesAndDeclines() = runBlocking {
        val member = signedIn(MEMBER)
        val approver = signedIn(OWNER)
        val series = member.request(RequestBody("tv", SERIES, seasons = listOf(1, 2)))
        assertEquals(listOf(1, 2), series.seasons.map { it.seasonNumber }.sorted())
        refused<SeerrException.Refused>("a member approving") { member.decide(series.id, approve = true) }
        assertTrue("waiting", approver.requestCount().pending >= 1)
        assertTrue("in the queue", approver.requests(filter = "pending").results.any { it.id == series.id && it.requestedBy?.id == member.me().id })
        assertEquals(RequestStatus.APPROVED, approver.decide(series.id, approve = true).status)
        // 3.5 refuses a second decision (409); older servers take it again, which the screens never ask for.
        val again = runCatching { approver.decide(series.id, approve = true) }
        assertTrue("again: $again", again.isSuccess || again.exceptionOrNull() is SeerrException.NotPending)
        refused<SeerrException.NothingToRequest>("seasons already asked for") { member.request(RequestBody("tv", SERIES, seasons = listOf(1))) }
        val film = member.request(RequestBody("movie", FILM))
        assertEquals(RequestStatus.DECLINED, approver.decide(film.id, approve = false).status)
        // The same for cancelling an approved one: refused by newer servers, taken by older.
        val cancelled = runCatching { member.cancelRequest(series.id) }
        assertTrue("cancelled: $cancelled", cancelled.isSuccess || cancelled.exceptionOrNull() is SeerrException.Refused)
    }

    @Test
    fun reportsAnIssue() = runBlocking {
        val client = signedIn(MEMBER)
        val media = client.request(RequestBody("movie", FILM)).media!!.id
        owner("POST", "/media/$media/available", """{"is4k":false}""")
        assertEquals("in the library", MediaStatus.AVAILABLE, client.movie(FILM).mediaInfo?.status)
        val made = client.reportIssue(IssueBody(IssueType.AUDIO, "No sound", media))
        assertEquals("No sound", client.issue(made.id).comments.first().message)
        val listed = client.issues(filter = "open").results.first { it.id == made.id }
        assertEquals(FILM, listed.media?.tmdbId)
        assertEquals(IssueType.AUDIO, listed.issueType)
        assertTrue("on the film's page", client.movie(FILM).mediaInfo!!.issues.any { it.id == made.id })
        val local = seerr().also { it.signIn(LOCAL.first, LOCAL.second) }
        refused<SeerrException.Refused>("an account without the right") { local.issues() }
    }

    // ---- the owner's side, which the apps have no calls for ------------------------------------------

    private val ownerCookie: String by lazy {
        val c = open("POST", "/auth/jellyfin", """{"username":"${OWNER.first}","password":"${OWNER.second}"}""", null)
        assertEquals("the owner signs in", 200, c.responseCode)
        // To the last byte: Seerr sends the cookie first and keeps that byte until the session is saved.
        c.inputStream.readBytes()
        c.headerFields.entries.first { it.key.equals("Set-Cookie", ignoreCase = true) }.value.first { it.startsWith("connect.sid") }.substringBefore(';')
    }

    private fun open(method: String, path: String, body: String?, cookie: String?): HttpURLConnection {
        val c = URI("$base/api/v1$path").toURL().openConnection() as HttpURLConnection
        c.requestMethod = method
        cookie?.let { c.setRequestProperty("Cookie", it) }
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        return c
    }

    private fun owner(method: String, path: String, body: String? = null): JsonElement {
        val c = open(method, path, body, ownerCookie)
        assertTrue("$method $path: ${c.responseCode}", c.responseCode in 200..299)
        val text = c.inputStream.bufferedReader().readText()
        return if (text.isBlank()) JsonNull else Json.parseToJsonElement(text)
    }

    private fun memberId() = owner("GET", "/user?take=100").jsonObject["results"]!!.jsonArray.map { it.jsonObject }
        .first { it["jellyfinUsername"]?.jsonPrimitive?.content == MEMBER.first }["id"]!!.jsonPrimitive.int

    /** Takes the tests' two titles off the server, their requests and issues with them. */
    private fun clear() {
        for (path in listOf("/movie/$FILM", "/tv/$SERIES")) {
            val media = owner("GET", path).jsonObject["mediaInfo"] as? JsonObject ?: continue
            owner("DELETE", "/media/${media["id"]!!.jsonPrimitive.int}")
        }
    }

    private suspend inline fun <reified T : SeerrException> refused(what: String, call: () -> Unit) {
        try {
            call()
        } catch (e: SeerrException) {
            assertTrue("$what: ${T::class.simpleName} wanted, got ${e::class.simpleName} (${e.message})", e is T)
            return
        }
        fail("$what: ${T::class.simpleName} wanted, went through")
    }
}
