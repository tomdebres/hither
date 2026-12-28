package com.tomdebres.hither.ready

import com.tomdebres.hither.core.Permission
import com.tomdebres.hither.core.SeerrException
import com.tomdebres.hither.core.model.MediaInfo
import com.tomdebres.hither.core.model.MediaRequest
import com.tomdebres.hither.core.model.MediaStatus
import com.tomdebres.hither.core.model.MediaType
import com.tomdebres.hither.core.model.RequestCount
import com.tomdebres.hither.core.model.RequestStatus
import com.tomdebres.hither.core.model.User
import com.tomdebres.hither.core.rules.RequestChange
import com.tomdebres.hither.core.rules.ImageSource
import com.tomdebres.hither.core.rules.TitleArt
import com.tomdebres.hither.core.rules.TmdbImage
import com.tomdebres.hither.core.rules.imageUrl
import com.tomdebres.hither.core.rules.lastSeenJson
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** The home screen's look on the JVM: a scripted server, the device's state in memory, the cards in a list. */
class ReadyLookTest {
    private companion object {
        const val SERVER = "http://seerr.example.invalid:5055"
    }

    private val minute = 60_000L
    private val day = 24 * 60 * minute
    private var now = Instant.parse("2026-11-11T20:00:00Z").toEpochMilli()

    private fun iso(ms: Long) = Instant.ofEpochMilli(ms).toString()

    private inner class Server : ReadySource {
        var requests = listOf<MediaRequest>()
        var down = false

        /** While set, `auth/me` answers only once it completes. */
        var hangs: CompletableDeferred<Unit>? = null
        var artDown = setOf<Int>()
        var permissions = Permission.REQUEST
        var pending = 3
        var countDown = false
        val asked = mutableListOf<String>()
        var images = ImageSource(SERVER, cacheImages = true, tmdbImages = ImageSource.TMDB_IMAGES)

        override suspend fun me(): Pair<User, String> {
            asked += "me"
            hangs?.await()
            if (down) throw SeerrException.Unreachable(java.io.IOException("down"))
            return User(id = 8, permissions = permissions) to SERVER
        }

        override suspend fun requestCount(): RequestCount {
            asked += "count"
            if (countDown) throw SeerrException.Unreachable(java.io.IOException("down"))
            return RequestCount(pending = pending)
        }

        override suspend fun requests(userId: Int): List<MediaRequest> {
            asked += "requests"
            if (down) throw SeerrException.Unreachable(java.io.IOException("down"))
            return requests
        }

        override suspend fun art(type: MediaType, tmdbId: Int): TitleArt {
            asked += "art $tmdbId"
            if (tmdbId in artDown) throw SeerrException.Unreachable(java.io.IOException("down"))
            return TitleArt("Title $tmdbId", "2020", imageUrl(images, "/p$tmdbId.jpg", TmdbImage.POSTER), imageUrl(images, "/b$tmdbId.jpg", TmdbImage.WIDE))
        }

        override suspend fun images(): ImageSource = images
    }

    private class Memory : ReadyStorage {
        var state = ReadyState()

        override suspend fun read() = state

        override suspend fun update(change: (ReadyState) -> ReadyState) {
            state = change(state)
        }

        override suspend fun clear() {
            state = ReadyState()
        }
    }

    private class Screen : HomePublisher {
        var channel = listOf<String>()
        var readyAt = mapOf<String, Long?>()

        /** What 0.8.2 left in Watch Next: nothing here can add to it. */
        var watchNext = listOf<String>()
        var emptied = 0
        var refuses = false
        var publishes = 0
        var cleared = 0

        override suspend fun publish(items: List<HomeItem>) {
            publishes++
            channel = items.map { it.key }
            readyAt = items.associate { it.key to it.readyAt }
        }

        override suspend fun emptyWatchNext(): Boolean {
            emptied++
            if (refuses) return false
            watchNext = emptyList()
            return true
        }

        override suspend fun clear() {
            cleared++
            channel = emptyList()
            watchNext = emptyList()
        }
    }

    private val server = Server()
    private val memory = Memory()
    private val screen = Screen()
    private val ready = ReadyLook(server, memory, screen) { now }

    private fun request(id: Int, status: Int, copy: Int, changed: Long, tmdbId: Int = 100 + id) = MediaRequest(
        id = id,
        status = status,
        type = "movie",
        updatedAt = iso(changed),
        media = MediaInfo(mediaType = "movie", tmdbId = tmdbId, status = copy),
        requestedBy = User(id = 8),
    )

    private fun readyAgo(id: Int, ago: Long) = request(id, RequestStatus.COMPLETED, MediaStatus.AVAILABLE, now - ago)

    private fun pending(id: Int) = request(id, RequestStatus.PENDING, MediaStatus.PENDING, now - day)

    @Test
    fun `the first look puts the ready titles on the home screen, newest first`() = runBlocking {
        server.requests = listOf(readyAgo(1, 20 * day), readyAgo(2, minute), readyAgo(3, 3 * day), pending(4)) +
            (10..20).map { readyAgo(it, 30 * day + it * minute) }
        val look = ready.look(background = false)
        assertNotNull(look)
        assertEquals(emptyList<Any>(), look!!.since.events)
        assertEquals(listOf("movie:102", "movie:103", "movie:101") + (10..16).map { "movie:${100 + it}" }, screen.channel)
        // Each card's title asked once, and kept.
        assertEquals(10, server.asked.count { it.startsWith("art") })
        now += 2 * minute
        ready.look(background = false)
        assertEquals(10, server.asked.count { it.startsWith("art") })
        assertEquals("Title 102", ready.art("movie:102")?.title)
    }

    @Test
    fun `a failed look leaves the home screen and the device as they were`() = runBlocking {
        server.requests = listOf(readyAgo(1, minute), pending(2))
        ready.look(background = false)
        val before = memory.state
        val shown = screen.channel
        val publishes = screen.publishes

        server.down = true
        now += 2 * minute
        assertNull(ready.look(background = false))
        assertEquals(before.copy(lastLookAt = now), memory.state)
        assertEquals(shown, screen.channel)
        assertEquals(publishes, screen.publishes)
    }

    @Test
    fun `a title whose name does not come is left off until a later look gets it`() = runBlocking {
        server.requests = listOf(readyAgo(1, minute), readyAgo(2, 2 * minute))
        server.artDown = setOf(101)
        ready.look(background = false)
        assertEquals(listOf("movie:102"), screen.channel)
        server.artDown = emptySet()
        now += 2 * minute
        ready.look(background = false)
        assertEquals(listOf("movie:101", "movie:102"), screen.channel)
    }

    @Test
    fun `kept titles are asked again once the server's pictures come from elsewhere, and keep theirs if that fails`() = runBlocking {
        server.requests = listOf(readyAgo(1, minute), readyAgo(2, 2 * minute))
        ready.look(background = false)
        assertEquals("$SERVER/imageproxy/tmdb/t/p/w300_and_h450_face/p101.jpg", ready.art("movie:101")?.poster)
        assertEquals(2, server.asked.count { it.startsWith("art") })

        // The owner turns Image Caching off (Seerr 3.5.2's proxy then refuses every picture): the next look asks again.
        server.images = ImageSource(SERVER, cacheImages = false, tmdbImages = ImageSource.TMDB_IMAGES)
        server.artDown = setOf(102)
        now += 2 * minute
        ready.look(background = false)
        assertEquals(4, server.asked.count { it.startsWith("art") })
        assertEquals("https://image.tmdb.org/t/p/w300_and_h450_face/p101.jpg", ready.art("movie:101")?.poster)
        assertEquals("https://image.tmdb.org/t/p/w780/b101.jpg", ready.art("movie:101")?.backdrop)
        assertEquals("a title that did not come keeps what it had", "$SERVER/imageproxy/tmdb/t/p/w300_and_h450_face/p102.jpg", ready.art("movie:102")?.poster)
        assertEquals(listOf("movie:101", "movie:102"), screen.channel)

        // Once each is from where the server's pictures come from, nothing is asked again.
        server.artDown = emptySet()
        now += 2 * minute
        ready.look(background = false)
        assertEquals(5, server.asked.count { it.startsWith("art") })
        now += 2 * minute
        ready.look(background = false)
        assertEquals(5, server.asked.count { it.startsWith("art") })
    }

    @Test
    fun `the server is asked at most once a minute from the app and every 25 minutes from the background`() = runBlocking {
        server.requests = listOf(readyAgo(1, minute))
        ready.look(background = false)
        val asked = server.asked.size
        now += 30_000
        assertNull(ready.look(background = false))
        now += 10 * minute
        assertNull(ready.look(background = true))
        assertEquals(asked, server.asked.size)
        now += 15 * minute
        assertNotNull(ready.look(background = true))
        assertTrue(server.asked.size > asked)
    }

    /** The state as 0.8.2 stored it, with the ready titles and the opened times it kept for Watch Next. */
    private val from082 = """{"lastSeen":{"snapshot":{"account":"$SERVER#8","requests":[]}},"ready":[{"key":"movie:101","readyAt":1800000000000}],""" +
        """"art":{"movie:101":{"title":"Title 101"}},"dismissed":{"movie:102":1800000000000},"lastLookAt":1800000000000}"""

    @Test
    fun `an update takes the old Watch Next entries out once, whatever the server or the account say`() = runBlocking {
        memory.state = lastSeenJson.decodeFromString(ReadyState.serializer(), from082)
        assertEquals("what 0.8.2 kept still reads", "Title 101", ready.art("movie:101")?.title)
        screen.watchNext = listOf("movie:101", "movie:102")
        screen.channel = listOf("movie:101")
        // Nothing asked of a server that is off, and no look made: signed out, or nothing ready, is the same.
        server.down = true
        ready.emptyWatchNext()
        assertEquals(emptyList<String>(), screen.watchNext)
        assertEquals("the channel stays", listOf("movie:101"), screen.channel)
        assertEquals(emptyList<String>(), server.asked)
        // Done: later starts ask the TV's provider nothing.
        ready.emptyWatchNext()
        assertEquals(1, screen.emptied)
    }

    @Test
    fun `each card says when its title became ready, but not one opened before the update, until it is ready again`() = runBlocking {
        // 0.8.2 had 102 opened an hour ago (it had been ready for a day) and 103 opened 14 days ago.
        val opened = """{"dismissed":{"movie:102":${now - 60 * minute},"movie:103":${now - 14 * day}}}"""
        memory.state = lastSeenJson.decodeFromString(ReadyState.serializer(), opened)
        ready.emptyWatchNext()
        server.requests = listOf(readyAgo(1, minute), readyAgo(2, day), readyAgo(3, 20 * day))
        val (first, third) = (now - minute) to (now - 20 * day)
        ready.look(background = false)
        assertEquals(listOf("movie:101", "movie:102", "movie:103"), screen.channel)
        assertEquals(mapOf("movie:101" to first, "movie:102" to null, "movie:103" to third), screen.readyAt)
        // Kept only as long as it can matter.
        assertEquals(setOf("movie:102"), memory.state.openedBefore.keys)

        // Its 4K copy, or a later season, ready afterwards: news again.
        now += 2 * minute
        server.requests = listOf(request(4, RequestStatus.COMPLETED, MediaStatus.AVAILABLE, now, tmdbId = 102))
        ready.look(background = false)
        assertEquals(mapOf("movie:102" to now), screen.readyAt)
    }

    @Test
    fun `a provider that refuses is asked again at the next start`() = runBlocking {
        screen.watchNext = listOf("movie:101")
        screen.refuses = true
        ready.emptyWatchNext()
        assertEquals(listOf("movie:101"), screen.watchNext)
        screen.refuses = false
        ready.emptyWatchNext()
        assertEquals(emptyList<String>(), screen.watchNext)
    }

    @Test
    fun `a look that is waiting for the server does not hold the old entries back`() = runBlocking {
        screen.watchNext = listOf("movie:101")
        server.hangs = CompletableDeferred()
        val look = launch { ready.look(background = true) }
        yield()
        assertEquals(listOf("me"), server.asked)
        withTimeout(5_000) { ready.emptyWatchNext() }
        assertEquals(emptyList<String>(), screen.watchNext)
        server.hangs?.complete(Unit)
        look.join()
    }

    @Test
    fun `changes found in the background wait for the app, with their titles kept`() = runBlocking {
        server.requests = listOf(pending(1), pending(2))
        ready.look(background = true)
        server.requests = listOf(request(1, RequestStatus.APPROVED, MediaStatus.PROCESSING, now), request(2, RequestStatus.DECLINED, MediaStatus.UNKNOWN, now))
        now += 30 * minute
        val look = ready.look(background = true)!!
        assertEquals(listOf(RequestChange.APPROVED, RequestChange.DECLINED), look.since.events.map { it.change })
        assertEquals(look.since.events, memory.state.lastSeen?.unshown)
        // Not ready, but named in a change still to be shown: their names are kept.
        assertEquals("Title 101", ready.art("movie:101")?.title)
        assertEquals("Title 102", ready.art("movie:102")?.title)
    }

    @Test
    fun `coming to the front gives each change once, with its title, and the bar's count until My Requests opens`() = runBlocking {
        server.requests = listOf(pending(1), pending(2), readyAgo(3, 30 * day))
        val first = ready.front()
        assertEquals(Front(emptyList(), requestsCount = 0, waiting = null), first)

        // Changes found in the background while Hither was away...
        server.requests = listOf(request(1, RequestStatus.APPROVED, MediaStatus.PROCESSING, now), request(2, RequestStatus.DECLINED, MediaStatus.UNKNOWN, now), readyAgo(3, 30 * day))
        now += 30 * minute
        ready.look(background = true)
        server.requests = listOf(request(1, RequestStatus.COMPLETED, MediaStatus.AVAILABLE, now), request(2, RequestStatus.DECLINED, MediaStatus.UNKNOWN, now), readyAgo(3, 30 * day))
        now += 30 * minute
        // ...and one more found as it comes back: all of them, oldest first, with their names.
        val front = ready.front()
        assertEquals(
            listOf(RequestChange.APPROVED to "Title 101", RequestChange.DECLINED to "Title 102", RequestChange.AVAILABLE to "Title 101"),
            front.notices.map { it.event.change to it.title },
        )
        assertEquals(3, front.requestsCount)
        // Shown once: coming back again shows nothing new, and the count stays until My Requests opens.
        now += 2 * minute
        val again = ready.front()
        assertEquals(emptyList<Notice>(), again.notices)
        assertEquals(3, again.requestsCount)
        ready.requestsOpened()
        now += 2 * minute
        assertEquals(0, ready.front().requestsCount)
    }

    @Test
    fun `waiting for approval is read only for an account that may approve, as it is now`() = runBlocking {
        server.requests = listOf(pending(1))
        assertEquals(null, ready.front().waiting)
        assertTrue("count asked without the right: ${server.asked}", "count" !in server.asked)

        server.permissions = Permission.REQUEST + Permission.MANAGE_REQUESTS
        now += 2 * minute
        assertEquals(3, ready.front().waiting)
        // A failed count keeps the last one.
        server.countDown = true
        server.pending = 5
        now += 2 * minute
        assertEquals(3, ready.front().waiting)
        // The right taken away: none.
        server.permissions = Permission.REQUEST
        server.countDown = false
        now += 2 * minute
        assertEquals(null, ready.front().waiting)
        // An admin holds it too.
        server.permissions = Permission.ADMIN
        now += 2 * minute
        assertEquals(5, ready.front().waiting)
    }

    @Test
    fun `forgetting clears the device and the home screen`() = runBlocking {
        server.requests = listOf(readyAgo(1, minute))
        ready.look(background = false)
        ready.forget()
        assertEquals(ReadyState(), memory.state)
        assertEquals(1, screen.cleared)
        assertEquals(emptyList<String>(), screen.channel)
    }
}
