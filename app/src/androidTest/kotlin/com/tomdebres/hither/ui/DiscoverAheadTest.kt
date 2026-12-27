package com.tomdebres.hither.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tomdebres.hither.core.model.MediaInfo
import com.tomdebres.hither.core.model.MediaRequest
import com.tomdebres.hither.core.model.MediaResult
import com.tomdebres.hither.core.model.MediaType
import com.tomdebres.hither.core.model.Page
import com.tomdebres.hither.core.model.PageInfo
import com.tomdebres.hither.core.model.PublicSettings
import com.tomdebres.hither.core.model.RequestPage
import com.tomdebres.hither.core.model.RequestStatus
import com.tomdebres.hither.core.model.User
import com.tomdebres.hither.core.rules.DiscoverRow
import com.tomdebres.hither.core.rules.ImageSource
import com.tomdebres.hither.session.Session
import com.tomdebres.hither.ui.components.DpadHost
import com.tomdebres.hither.ui.components.LocalBuildProbe
import com.tomdebres.hither.ui.discover.DiscoverModel
import com.tomdebres.hither.ui.discover.DiscoverPage
import com.tomdebres.hither.ui.discover.DiscoverScreen
import com.tomdebres.hither.ui.discover.DiscoverSource
import com.tomdebres.hither.core.rules.RequestTitle
import com.tomdebres.hither.ui.requests.RequestsModel
import com.tomdebres.hither.ui.requests.RequestsSource
import java.util.Collections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * No lockup is built in the frame that shows it (451): with the page at rest between presses, the rows a press brings in
 * are there already, down the page, back up it and after a turn. And they were built one by one, so a slow TV can spread a row
 * over several frames. Told apart by the stack a lockup is composed on: a lazy list builds what it lacks while it measures,
 * and what it will need from its prefetch.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class DiscoverAheadTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val ahead = Collections.synchronizedList(ArrayList<String>())

    /** Of those, the ones a row lacked when it was measured ahead: built all in one go, which a slow TV cannot spread out. */
    private val together = Collections.synchronizedList(ArrayList<String>())
    private val late = Collections.synchronizedList(ArrayList<String>())

    private fun built(name: String) {
        if (!name.startsWith("card item") && !name.startsWith("recent item")) return
        val stack = Throwable().stackTrace.map { it.className }
        when {
            stack.any { "Prefetch" in it } -> {
                ahead += name
                if (stack.any { "LazyListMeasure" in it }) together += name
            }
            stack.any { "LazyListMeasure" in it } -> late += name
            // else it was there, and recomposed
        }
    }

    private class Requests : RequestsSource {
        private val list = (10 downTo 1).map {
            MediaRequest(
                id = it, status = RequestStatus.PENDING, type = "movie", createdAt = "2026-11-12T20:00:00.000Z",
                media = MediaInfo(mediaType = "movie", tmdbId = it * 100, status = 2), requestedBy = User(id = 8, displayName = "TV"),
            )
        }

        override suspend fun page(skip: Int, take: Int): RequestPage =
            if (skip == 0) RequestPage(PageInfo(results = list.size), list) else RequestPage()

        override suspend fun title(type: MediaType, tmdbId: Int) = RequestTitle("Film $tmdbId", "2026", null, null)
    }

    private val source = DiscoverSource { row, _ ->
        DiscoverPage(
            ImageSource.unknown("http://seerr.test"),
            Page(page = 1, totalPages = 1, results = (1..20).map { MediaResult(id = row.ordinal * 100 + it, mediaType = "movie", title = "Film $it") }),
        )
    }

    private fun show() {
        val session = Session(User(id = 8, displayName = "TV", permissions = 32), PublicSettings(applicationTitle = "Seerr", localLogin = true))
        rule.setContent {
            CompositionLocalProvider(LocalBuildProbe provides ::built) {
                val scope = rememberCoroutineScope()
                val model = remember { DiscoverModel(source, session, scope) }
                val recent = remember { RequestsModel(Requests(), scope) }
                LaunchedEffect(recent) { recent.open() }
                DpadHost { DiscoverScreen(model, onOpen = {}, recent = recent) }
            }
        }
        rule.waitUntil(10_000) { rule.onAllNodesWithTag("recent request:10").fetchSemanticsNodes().isNotEmpty() }
        rule.waitUntil(10_000) { rule.onAllNodesWithTag("card movie:${DiscoverRow.TRENDING.ordinal * 100 + 1}").fetchSemanticsNodes().isNotEmpty() }
        rest()
    }

    /** The page at rest: what moves has stopped, and what is built ahead is (between frames, so nothing says when it is done). */
    private fun rest() {
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
        var before = -1
        while (before != ahead.size) {
            before = ahead.size
            Thread.sleep(250)
            rule.waitForIdle()
        }
    }

    private fun focused() = rule.onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull()?.config?.getOrNull(SemanticsProperties.TestTag)

    @Test
    fun aRowIsBuiltBeforeAPressBringsItIn() {
        show()
        assertEquals("focus at the start", "recent request:10", focused())
        ahead.clear()
        together.clear()
        late.clear()
        val walk = List(5) { Key.DirectionDown } + List(5) { Key.DirectionUp } + List(3) { Key.DirectionDown }
        for ((n, key) in walk.withIndex()) {
            val from = focused()
            rule.onRoot().performKeyInput { pressKey(key) }
            rest()
            assertTrue("press ${n + 1} moved nothing from $from", focused() != from)
            assertEquals("built while the page moved, at press ${n + 1}", emptyList<String>(), late.toList())
            assertTrue("built ahead, but in one go, at press ${n + 1}: $together", together.size <= 1)
            together.clear()
        }
        // and the walk did bring rows in, a screen's width of lockups each
        assertTrue("built ahead in all: ${ahead.size}", ahead.size >= 7 * 4)
    }
}
