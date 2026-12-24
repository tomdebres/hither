package com.tomdebres.hither.ui

import android.view.KeyEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tomdebres.hither.core.Permission
import com.tomdebres.hither.core.SeerrClient
import com.tomdebres.hither.core.model.CastMember
import com.tomdebres.hither.core.model.CollectionBrief
import com.tomdebres.hither.core.model.CollectionDetails
import com.tomdebres.hither.core.model.Company
import com.tomdebres.hither.core.model.Country
import com.tomdebres.hither.core.model.CountryReleases
import com.tomdebres.hither.core.model.Credits
import com.tomdebres.hither.core.model.Genre
import com.tomdebres.hither.core.model.Keyword
import com.tomdebres.hither.core.model.MediaInfo
import com.tomdebres.hither.core.model.MediaRequest
import com.tomdebres.hither.core.model.MediaResult
import com.tomdebres.hither.core.model.MediaSeason
import com.tomdebres.hither.core.model.MovieDetails
import com.tomdebres.hither.core.model.Page
import com.tomdebres.hither.core.model.PublicSettings
import com.tomdebres.hither.core.model.ReleaseDate
import com.tomdebres.hither.core.model.Releases
import com.tomdebres.hither.core.model.RequestSeason
import com.tomdebres.hither.core.model.RequestStatus
import com.tomdebres.hither.core.model.SeasonSummary
import com.tomdebres.hither.core.model.TvDetails
import com.tomdebres.hither.core.model.User
import com.tomdebres.hither.core.model.Video
import com.tomdebres.hither.core.model.WatchProvider
import com.tomdebres.hither.core.model.WatchProviders
import com.tomdebres.hither.core.rules.ImageSource
import com.tomdebres.hither.core.rules.MEDIA_SERVER_PLEX
import com.tomdebres.hither.core.rules.MediaPage
import com.tomdebres.hither.core.rules.TitleCard
import com.tomdebres.hither.core.rules.afterRequest
import com.tomdebres.hither.core.rules.moviePage
import com.tomdebres.hither.core.rules.tvPage
import com.tomdebres.hither.session.Screen
import com.tomdebres.hither.session.SeerrAccess
import com.tomdebres.hither.session.Session
import com.tomdebres.hither.ui.components.DpadHost
import com.tomdebres.hither.ui.components.ShowsFocus
import com.tomdebres.hither.ui.media.LocalPlexApp
import com.tomdebres.hither.ui.media.LocalTrailerApp
import com.tomdebres.hither.ui.media.PlexApp
import com.tomdebres.hither.ui.media.TrailerApp
import com.tomdebres.hither.ui.home.HomeScreen
import com.tomdebres.hither.ui.media.MediaModel
import com.tomdebres.hither.ui.media.MediaScreen
import com.tomdebres.hither.ui.media.RequestSender
import com.tomdebres.hither.ui.theme.Metrics
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A title's page (A4; its first screen since DECISIONS 403), on a device:
 *
 * - the first screen: the poster beside the words, the kind as a pill over the title, then "2026 · 1 hr 34 min · genres"
 *   with the certification boxed, the facts under the overview, the next shelf's header showing under it;
 * - a series offers only the seasons still to ask for, as a shelf of cards, newest first, the rest folded into
 *   Information; a season's card opens the request with that season ticked and the primary focused (the review's F9: a
 *   season did nothing on Select), and once that season is asked for, focus goes on along the shelf;
 * - Information takes no focus: a walk down the whole page never lands in it, and the last shelf brings it on screen;
 * - Keywords is one shelf: every chip on one line, the shelf moving sideways under the focus;
 * - "More" opens the whole overview in the reading screen; Down there turns a page and keeps focus (a remote's keys,
 *   through the keyboard's stage, as tv31 sends them), Up turns back; Back returns to the overview;
 * - the collection opens its films and Back returns to it.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class TitlePageTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val showsFocus = SemanticsMatcher.expectValue(ShowsFocus, true)

    /** The page served now: a request made here changes it, as Seerr's would. */
    private var served: MediaPage? = null

    /** The seasons each request asked for. */
    private val asked = CopyOnWriteArrayList<List<Int>>()

    private fun show(page: MediaPage, card: TitleCard = if (page.type.api == "tv") MediaPages.seriesCard(page.tmdbId) else MediaPages.card(page.tmdbId), textSize: Float = 1f) {
        served = page
        rule.setContent {
            val scope = rememberCoroutineScope()
            val model = remember {
                MediaModel(
                    source = { _, _ -> served!! },
                    card = card,
                    scope = scope,
                    requests = RequestSender { body ->
                        asked += body.seasons.orEmpty()
                        MediaRequest(
                            id = 1001,
                            status = RequestStatus.APPROVED,
                            is4k = body.is4k,
                            seasons = body.seasons.orEmpty().map { RequestSeason(seasonNumber = it, status = RequestStatus.APPROVED) },
                        ).also { created ->
                            val now = served!!
                            served = now.withMedia(afterRequest(now.media, created, now.type, now.tmdbId))
                        }
                    },
                )
            }
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, textSize)) { DpadHost { MediaScreen(model) } }
        }
        await("media title")
    }

    private fun await(tag: String, unmerged: Boolean = false) {
        rule.waitUntil(10_000) { rule.onAllNodesWithTag(tag, useUnmergedTree = unmerged).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
    }

    private fun press(key: Key, times: Int = 1) = repeat(times) {
        rule.onRoot().performKeyInput { pressKey(key) }
        rule.waitForIdle()
    }

    /** A remote's press, as tv31 sends it: through the keyboard's stage, where `DpadHost` takes the arrows (A2). */
    private fun remote(code: Int) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.sendKeySync(KeyEvent(KeyEvent.ACTION_DOWN, code))
        instrumentation.sendKeySync(KeyEvent(KeyEvent.ACTION_UP, code))
        rule.waitForIdle()
    }

    private fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    private fun focusedTag(): String = runCatching {
        rule.onNode(isFocused()).fetchSemanticsNode().config.getOrElseNullable(SemanticsProperties.TestTag) { "a node without a tag" } ?: "a node without a tag"
    }.getOrElse { "nothing" }

    private fun assertFocused(tag: String) {
        runCatching { rule.waitUntil(3_000) { focusedTag() == tag } }
        val now = focusedTag()
        if (now != tag) throw AssertionError("expected focus on $tag, it is on $now")
    }

    private val tag: (SemanticsNode) -> String? = { it.config.getOrElseNullable(SemanticsProperties.TestTag) { null } }

    /**
     * Focus on a season's card: asked for directly, and where its shelf hands focus to the card it was left on (a shelf
     * comes back to its entry, A3), on along the shelf to it.
     */
    private fun focusOnSeason(n: Int) {
        rule.onNodeWithTag("series season $n").requestFocus()
        rule.waitForIdle()
        repeat(6) { if (focusedTag() != "series season $n") press(Key.DirectionRight) }
        assertFocused("series season $n")
    }

    private fun tagged(prefix: String, unmerged: Boolean = false): List<SemanticsNode> =
        rule.onAllNodes(SemanticsMatcher("tagged $prefix") { tag(it)?.startsWith(prefix) == true }, useUnmergedTree = unmerged).fetchSemanticsNodes()

    private fun words(node: SemanticsNode): String = node.config.getOrElseNullable(SemanticsProperties.Text) { null }?.joinToString { it.text }.orEmpty()

    private val density get() = rule.density.density

    // ---- the first screen ---------------------------------------------------------------------------------------------

    private fun film(title: String = "Film 7", backdrop: Boolean = true, genres: List<Genre> = listOf(Genre(1, "Drama"), Genre(2, "Thriller"))) = moviePage(
        MovieDetails(
            id = 7,
            title = title,
            tagline = "A tagline.",
            overview = "A film to read about.",
            posterPath = "/poster.jpg",
            backdropPath = if (backdrop) "/backdrop.jpg" else null,
            releaseDate = "2026-09-16",
            runtime = 94,
            status = "Released",
            genres = genres,
            releases = Releases(listOf(CountryReleases("US", listOf(ReleaseDate(certification = "PG-13", type = 3, releaseDate = "2026-09-16"))))),
            credits = Credits(cast = (1..3).map { CastMember(id = it, name = "Person $it", character = "Part $it") }),
        ),
        ImageSource.unknown(MediaPages.BASE),
        MediaPages.server,
        MediaPages.account,
    )

    @Test
    fun theFirstScreenIsTheProductPage() {
        show(film())
        await("action Request")
        rule.onNodeWithTag("media title").assertTextEquals("Film 7")
        // the year first, the runtime as the Apple TV app writes it, the genres, between middle dots
        rule.onNodeWithTag("media attributes").assertTextEquals("2026 · 1 hr 34 min · Drama, Thriller")
        rule.onNode(hasText("PG-13") and hasAnyAncestor(hasTestTag("media certification")), useUnmergedTree = true).assertExists()
        assertPosterBesideTheWords()
        rule.onNode(hasText("MOVIE") and hasAnyAncestor(hasTestTag("media pills")), useUnmergedTree = true).assertExists()
        rule.onNode(hasText("Theatrical Release") and hasAnyAncestor(hasTestTag("media facts")), useUnmergedTree = true).assertExists()
        // the overview under the actions; the next shelf's header shows under the first screen
        val actions = rule.onNodeWithTag("media actions").fetchSemanticsNode()
        val overview = rule.onNodeWithTag("media overview").fetchSemanticsNode()
        assertTrue("the overview is under the actions", overview.positionInRoot.y >= actions.positionInRoot.y + actions.size.height)
        // the page is filled (424): from the top, the facts to the right margin, and the first shelf's portraits whole
        val screen = rule.onRoot().getBoundsInRoot()
        val poster = rule.onNodeWithTag("title poster").getBoundsInRoot()
        val facts = rule.onNodeWithTag("media facts").getBoundsInRoot()
        assertTrue("the poster starts at ${poster.top}", poster.top <= 60.dp)
        assertEquals("the facts are level with the poster", poster.top.value, facts.top.value, 1f)
        assertEquals("the facts end at the right margin", screen.right.value - 48f, facts.right.value, 1f)
        val words = rule.onNodeWithTag("media overview").getBoundsInRoot()
        assertTrue("the overview ($words) stops short of the facts ($facts)", words.right <= facts.left)
        val portrait = rule.onNodeWithTag("person cast:0:1").getBoundsInRoot()
        assertTrue("the first portrait is on the screen whole ($portrait of $screen)", portrait.bottom <= screen.bottom)
    }

    /** However many genres it has, its certification stays in the words' column, short of the facts, and whole. */
    @Test
    fun aLongLineOfGenresKeepsTheCertification() {
        show(film(genres = listOf("Science Fiction", "Adventure", "Animation", "Documentary", "Mystery", "Thriller").mapIndexed { i, name -> Genre(i, name) }))
        await("action Request")
        val box = rule.onNodeWithTag("media certification", useUnmergedTree = true).getBoundsInRoot()
        val words = rule.onNodeWithTag("media title").getBoundsInRoot()
        val end = words.left + Metrics.HeroWords
        assertTrue("the certification's box ends at ${box.right}, the words' column at $end", box.right <= end + 1.dp)
        assertTrue("the certification is whole: ${box.right - box.left} wide", box.right - box.left >= 24.dp)
    }

    @Test
    fun aTitleWithNoBackdropIsLaidOutTheSame() {
        show(film(backdrop = false))
        await("action Request")
        assertPosterBesideTheWords()
    }

    /** The poster at the page's side margin, the words to its right, the pills' top level with its own (403). */
    private fun assertPosterBesideTheWords() {
        await("title poster")
        val poster = rule.onNodeWithTag("title poster").getBoundsInRoot()
        val words = rule.onNodeWithTag("media title").getBoundsInRoot()
        val pills = rule.onNodeWithTag("media pills").getBoundsInRoot()
        assertEquals("the poster starts at the side margin", 48f, poster.left.value, 1f)
        assertTrue("the words are right of the poster ($words, poster $poster)", words.left > poster.right)
        assertEquals("the pills are level with the poster's top", poster.top.value, pills.top.value, 1f)
    }

    // ---- the seasons ----------------------------------------------------------------------------------------------------

    @Test
    fun aSeriesOffersOnlyTheSeasonsStillToAskForAndTheRestFoldIntoInformation() {
        // six seasons, specials off; season 1 is in the library: 6 down to 2 can still be asked for
        show(MediaPages.series())
        await("action Request More")
        val offered = tagged("series season ").map { tag(it) }
        assertEquals("the seasons offered, newest first", (6 downTo 2).map { "series season $it" }, offered)
        rule.onNode(hasText("Available") and hasAnyAncestor(hasTestTag("fact Season 1")), useUnmergedTree = true).assertExists()
        rule.onNode(hasText("12 Episodes") and hasAnyAncestor(hasTestTag("series season 2")), useUnmergedTree = true).assertExists()
        // the actions, the overview, then the shelf's newest season; fenced at its ends
        assertFocused("action Request More")
        press(Key.DirectionDown)
        assertFocused("media overview")
        press(Key.DirectionDown)
        assertFocused("series season 6")
        rule.onNodeWithTag("series season 6").assert(showsFocus)
        press(Key.DirectionLeft)
        assertFocused("series season 6")
        press(Key.DirectionRight, 4)
        assertFocused("series season 2")
        press(Key.DirectionRight)
        assertFocused("series season 2")
    }

    @Test
    fun aSeasonCardOpensTheRequestWithThatSeasonTicked() {
        show(MediaPages.series())
        await("series season 4")
        focusOnSeason(4)
        press(Key.DirectionCenter)
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("request modal").fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        // the season is ticked and the primary has focus, so a second Select asks for it (tvOS's polish 6)
        assertFocused("primary")
        // in the side panel along the right edge (A5), the ticked row in view
        val root = rule.onRoot().getBoundsInRoot()
        val panel = rule.onNodeWithTag("request modal").getBoundsInRoot()
        assertEquals("the panel is 420 dp wide", 420f, (panel.right - panel.left).value, 1f)
        assertEquals("the panel runs to the right edge", root.right.value, panel.right.value, 1f)
        rule.onNodeWithTag("season 4").assertIsDisplayed()
        // the rows the panel shows: season 4 ticked, season 1 on as it is in the library, no other
        val rows = rule.onAllNodes(SemanticsMatcher("a season row") { tag(it)?.matches(Regex("season [0-9]+")) == true }).fetchSemanticsNodes()
        val on = rows.filter { it.config.getOrElseNullable(SemanticsProperties.StateDescription) { null } == "on" }.map { tag(it) }.toSet()
        assertTrue("season 4's row is shown (${rows.map { tag(it) }})", rows.any { tag(it) == "season 4" })
        assertEquals("the rows on", setOf("season 1", "season 4"), on)
        rule.onNodeWithTag("primary").assert(SemanticsMatcher("says Request 1 Season") { node ->
            node.config.getOrElseNullable(SemanticsProperties.Text) { null }?.any { it.text == "Request 1 Season" } == true
        })
        // asked for: the card leaves the shelf, the season is in the facts' box, and focus goes on to the next season along
        press(Key.DirectionCenter)
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("request modal").fetchSemanticsNodes().isEmpty() }
        assertEquals(listOf(listOf(4)), asked.toList())
        assertFocused("series season 3")
        rule.onNodeWithTag("series season 4").assertDoesNotExist()
        await("fact Season 4", unmerged = true)
    }

    @Test
    fun backFromASeasonsRequestReturnsToItsCard() {
        show(MediaPages.series())
        await("series season 5")
        focusOnSeason(5)
        press(Key.DirectionCenter)
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("request modal").fetchSemanticsNodes().isNotEmpty() }
        back()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("request modal").fetchSemanticsNodes().isEmpty() }
        assertFocused("series season 5")
        assertEquals("nothing was asked for", 0, asked.size)
    }

    // ---- the facts and the actions ----------------------------------------------------------------------------------------------------

    private fun filmWithEverything(keywords: List<Keyword> = listOf(Keyword(1, "heist"), Keyword(2, "robbery"), Keyword(3, "bank")), cast: Int = 3) = moviePage(
        MovieDetails(
            id = 7,
            title = "Film 7",
            overview = "A film to read about.",
            status = "Released",
            releaseDate = "2026-09-16",
            originalTitle = "Le Film",
            originalLanguage = "fr",
            revenue = 1_000_000,
            budget = 250_000,
            voteAverage = 7.5,
            voteCount = 100,
            credits = Credits(cast = (1..cast).map { CastMember(id = it, name = "Person $it", character = "Part $it") }),
            keywords = keywords,
            watchProviders = listOf(WatchProviders("US", flatrate = listOf(WatchProvider(8, "Netflix", "/n.png")))),
        ),
        ImageSource.unknown(MediaPages.BASE),
        MediaPages.server,
        MediaPages.account,
    )

    /** Every fact is on the first screen, whole, and takes no focus: nothing has to be scrolled to (424). */
    @Test
    fun theFactsAreOnTheFirstScreenAndTakeNoFocus() {
        show(filmWithEverything())
        await("action Request")
        assertFocused("action Request")
        val inFacts = hasAnyAncestor(hasTestTag("media facts"))
        // Seerr's facts, whole dollars, the language's name, where it streams, the score
        for (words in listOf("Released", "Sep 16, 2026", "Le Film", "$1,000,000", "$250,000", "French", "Netflix", "75%")) {
            rule.onNode(hasText(words) and inFacts, useUnmergedTree = true).assertIsDisplayed()
        }
        val facts = rule.onNodeWithTag("media facts").getBoundsInRoot()
        val screen = rule.onRoot().getBoundsInRoot()
        assertTrue("the facts end on the screen ($facts of $screen)", facts.bottom <= screen.bottom)
        val focusables = rule.onAllNodes(inFacts and SemanticsMatcher.keyIsDefined(SemanticsProperties.Focused), useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals("focusable things in the facts", emptyList<String?>(), focusables.map { tag(it) })
    }

    /** A title with no shelf under it cannot scroll, so its facts must not need to (424; 403's left-over). */
    @Test
    fun aTitleWithNoShelvesStillShowsItsFacts() {
        show(filmWithEverything(keywords = emptyList(), cast = 0))
        await("action Request")
        assertEquals("shelves", 0, tagged("row title").size)
        rule.onNode(hasText("$250,000"), useUnmergedTree = true).assertIsDisplayed()
        rule.onNode(hasText("Netflix"), useUnmergedTree = true).assertIsDisplayed()
    }

    /** A film with [studios] studios and seven countries, and a long overview; [more] adds a release, an original title and a service. */
    private fun crowded(studios: Int, more: Boolean) = moviePage(
        MovieDetails(
            id = 7,
            title = "Film 7",
            originalTitle = "Le Film",
            tagline = "A tagline.",
            overview = "Two brothers become entangled in a scheme that turns out to be too good to be true. ".repeat(8),
            releaseDate = "2026-09-16",
            runtime = 94,
            status = "Released",
            revenue = 6_194_824,
            budget = 15_000_000,
            originalLanguage = if (more) "fr" else "en",
            genres = listOf(Genre(1, "Drama")),
            productionCountries = (1..7).map { Country(name = "Country number $it") },
            productionCompanies = (1..studios).map { Company(id = it, name = "Studio number $it") },
            releases = Releases(listOf(CountryReleases("US", (3..if (more) 5 else 4).map { ReleaseDate(certification = "R", type = it, releaseDate = "2026-1${it - 3}-15") }))),
            credits = Credits(cast = (1..3).map { CastMember(id = it, name = "Person $it", character = "Part $it") }),
            watchProviders = if (more) listOf(WatchProviders("US", flatrate = listOf(WatchProvider(id = 8, name = "Netflix")))) else emptyList(),
        ),
        ImageSource.unknown(MediaPages.BASE),
        MediaPages.server,
        MediaPages.account,
    )

    /** Tom's film on the Shield (425): twelve studios made the box half as tall again as the poster, and the page empty beside it. */
    @Test
    fun aLongListOfStudiosDoesNotPushTheShelfDown() {
        show(crowded(studios = 12, more = false))
        await("fact Studios")
        rule.onNode(hasText("+9", substring = true) and hasAnyAncestor(hasTestTag("fact Studios")), useUnmergedTree = true).assertExists()
        val screen = rule.onRoot().getBoundsInRoot()
        val portrait = rule.onNodeWithTag("person cast:0:1").getBoundsInRoot()
        assertTrue("the first portrait is on the screen whole ($portrait of $screen)", portrait.bottom <= screen.bottom)
    }

    /** Where the facts are taller than the words all the same, the overview takes the room (425), and never more than it. */
    @Test
    fun theOverviewFillsTheRoomBesideTheFacts() {
        show(crowded(studios = 12, more = true))
        await("fact Original Title")
        val facts = rule.onNodeWithTag("media facts").getBoundsInRoot()
        val poster = rule.onNodeWithTag("title poster").getBoundsInRoot()
        assertTrue("the case needs a box taller than the poster ($facts, $poster)", facts.bottom > poster.bottom + 40.dp)
        val words = rule.onNodeWithTag("media overview").getBoundsInRoot()
        assertTrue("the overview ends at ${words.bottom}, the facts at ${facts.bottom}", words.bottom in (facts.bottom - 32.dp)..(facts.bottom + 9.dp))
    }

    /** At the TV's larger text a season's status takes a second line beside a long name, as every fact does, and is not cut. */
    @Test
    fun aSeasonsStatusIsNotCutAtLargerText() {
        val page = tvPage(
            TvDetails(
                id = 9,
                name = "Series 9",
                seasons = (1..12).map { SeasonSummary(seasonNumber = it, episodeCount = 10) },
                mediaInfo = MediaInfo(tmdbId = 9, status = 4, seasons = (1..12).map { MediaSeason(seasonNumber = it, status = if (it < 10) 5 else 4) }),
            ),
            ImageSource.unknown(MediaPages.BASE),
            MediaPages.server.copy(series4kEnabled = false),
            MediaPages.account,
        )
        show(page, textSize = 1.3f)
        await("fact Seasons 10–12")
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNode(hasText("Partially Available") and hasAnyAncestor(hasTestTag("fact Seasons 10–12")), useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
        assertTrue("the status is cut", !layouts.single().hasVisualOverflow)
    }

    /** A film in Plex whose 4K copy can be asked for, with a trailer and the right to report: every kind of action at once. */
    private fun showEveryAction(trailer: Boolean = true, rightToLeft: Boolean = false) {
        val page = moviePage(
            MovieDetails(
                id = 7,
                title = "Film 7",
                overview = "A film to read about.",
                originalLanguage = "fr",
                relatedVideos = if (trailer) listOf(Video(site = "YouTube", key = "abcdefghijk", name = "Trailer", size = 1080, type = "Trailer")) else emptyList(),
                mediaInfo = MediaInfo(id = 3, tmdbId = 7, status = 5, iOSPlexUrl = "plex://preplay/?metadataKey=%2Flibrary%2Fmetadata%2F8531&server=f00dfacecafe0000000000000000000000000000"),
            ),
            ImageSource.unknown(MediaPages.BASE),
            MediaPages.server.copy(mediaServerType = MEDIA_SERVER_PLEX),
            MediaPages.account.copy(permissions = MediaPages.account.permissions!! or Permission.CREATE_ISSUES),
        )
        // the window's, as the TV's language sets it: focus reads the view's direction, not the composition's
        if (rightToLeft) rule.runOnUiThread { rule.activity.window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL }
        rule.setContent {
            val scope = rememberCoroutineScope()
            val model = remember {
                MediaModel(source = { _, _ -> page }, card = MediaPages.card(7), scope = scope, issues = { throw AssertionError("nothing is reported here") })
            }
            CompositionLocalProvider(
                LocalPlexApp provides { _ -> PlexApp { "com.plexapp.android" } },
                LocalTrailerApp provides { _ -> TrailerApp { "com.google.android.youtube.tv" } },
            ) { DpadHost { MediaScreen(model) } }
        }
        await("media title")
    }

    /** Four actions take two lines (424): the remote reaches each, a short line is never jumped, each line is fenced. */
    @Test
    fun theActionsOnTwoLinesAreAllReached() {
        showEveryAction()
        val names = listOf("action Play on Plex", "action Request in 4K", "action watch trailer", "action report issue")
        names.forEach { await(it) }
        val at = names.associateWith { rule.onNodeWithTag(it).getBoundsInRoot() }
        // by their middles: the focused one is lifted
        val lines = at.values.map { Math.round((it.top + it.bottom).value / 2) }.distinct()
        assertEquals("the actions' lines ($at)", 2, lines.size)
        val facts = rule.onNodeWithTag("media facts").getBoundsInRoot()
        assertTrue("the actions stop short of the facts", at.values.all { it.right < facts.left })
        assertFocused(names[0])
        press(Key.DirectionRight)
        assertFocused(names[1])
        press(Key.DirectionRight)
        assertFocused(names[1])
        press(Key.DirectionDown)
        assertFocused(names[3])
        press(Key.DirectionRight)
        assertFocused(names[3])
        press(Key.DirectionLeft)
        assertFocused(names[2])
        press(Key.DirectionLeft)
        assertFocused(names[2])
        press(Key.DirectionDown)
        assertFocused("media overview")
        press(Key.DirectionUp)
        assertFocused(names[2])
        press(Key.DirectionUp)
        assertFocused(names[0])
    }

    /** On a TV read from right to left the first action is at the right: the lines are fenced at their ends, not between. */
    @Test
    fun theActionsAreReachedFromRightToLeftToo() {
        showEveryAction(rightToLeft = true)
        await("action report issue")
        val first = rule.onNodeWithTag("action Play on Plex").getBoundsInRoot()
        val second = rule.onNodeWithTag("action Request in 4K").getBoundsInRoot()
        assertTrue("the case needs the first action at the right ($first, $second)", first.left > second.right)
        assertFocused("action Play on Plex")
        press(Key.DirectionRight)
        assertFocused("action Play on Plex")
        press(Key.DirectionLeft)
        assertFocused("action Request in 4K")
        press(Key.DirectionLeft)
        assertFocused("action Request in 4K")
    }

    /** An action alone on the second line, with nothing of it under the one before: Down still goes to it, not past it. */
    @Test
    fun aShortSecondLineIsNotJumped() {
        showEveryAction(trailer = false)
        await("action report issue")
        press(Key.DirectionRight)
        assertFocused("action Request in 4K")
        val over = rule.onNodeWithTag("action Request in 4K").getBoundsInRoot()
        val under = rule.onNodeWithTag("action report issue").getBoundsInRoot()
        assertTrue("the case needs the second line clear of the first's end ($under, $over)", under.right <= over.left + 4.dp && under.top > over.top)
        press(Key.DirectionDown)
        assertFocused("action report issue")
        press(Key.DirectionDown)
        assertFocused("media overview")
        press(Key.DirectionUp)
        assertFocused("action report issue")
    }

    /** A title too long for two lines at its size gets smaller before it is cut. */
    @Test
    fun aLongTitleIsNotCut() {
        val long = "Dr. Strangelove or: How I Learned to Stop Worrying and Love the Bomb"
        show(film(title = long))
        await("action Request")
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag("media title").fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
        val last = layouts.single().lineCount - 1
        assertTrue("on ${last + 1} lines", last <= 1)
        assertTrue("the title is cut", !layouts.single().isLineEllipsized(last))
    }

    // ---- Keywords -------------------------------------------------------------------------------------------------------

    @Test
    fun keywordsAreOneShelf() {
        val keywords = (1..14).map { Keyword(100 + it, "keyword number $it here") }
        show(filmWithEverything(keywords, cast = 0))
        await("action Request")
        val chip = SemanticsMatcher("a keyword") { node -> tag(node)?.let { it.startsWith("keyword ") && it != "keyword shelf" } == true }
        val tops = rule.onAllNodes(chip).fetchSemanticsNodes().map { Math.round(it.positionInRoot.y / density) }.distinct()
        assertEquals("the keywords lie on ${tops.size} lines ($tops dp)", 1, tops.size)
        // the actions, the overview, the keywords; along them to the last, the shelf moving under the focus
        press(Key.DirectionDown, 2)
        assertFocused("keyword keyword number 1 here")
        val line = rule.onNodeWithTag("keyword keyword number 2 here").fetchSemanticsNode().positionInRoot.y
        press(Key.DirectionRight, 13)
        assertFocused("keyword keyword number 14 here")
        press(Key.DirectionRight)
        assertFocused("keyword keyword number 14 here")
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        val beforeLast = rule.onNodeWithTag("keyword keyword number 13 here").fetchSemanticsNode().positionInRoot.y
        assertEquals("the thirteenth keyword is on the first's line", line / density, beforeLast / density, 1f)
        val first = rule.onAllNodesWithTag("keyword keyword number 1 here").fetchSemanticsNodes()
        assertTrue("the shelf moved sideways: the first keyword has gone off the left", first.isEmpty() || first.single().positionInRoot.x < 0)
    }

    // ---- the overview's More and the reading screen ----------------------------------------------------------------------

    /** About 100 lines in the reading screen: several views, so a turn is never cut short by the text's end. */
    private val longOverview = (1..150).joinToString(" ") { "Sentence $it of an overview long enough to need many lines at ten feet." }

    @Test
    fun moreOpensTheWholeOverviewAndDownTurnsAPage() {
        show(
            moviePage(
                MovieDetails(id = 7, title = "Film 7", tagline = "A tagline.", overview = longOverview, releaseDate = "2026-09-16"),
                ImageSource.unknown(MediaPages.BASE), MediaPages.server, MediaPages.account,
            ),
        )
        await("action Request")
        press(Key.DirectionDown)
        assertFocused("media overview")
        rule.onNodeWithTag("media overview").assert(showsFocus)
        // four lines, and "More" beside the last
        await("media overview more", unmerged = true)
        press(Key.DirectionCenter)
        await("overview screen")
        assertFocused("overview whole")
        rule.onNodeWithTag("reading title", useUnmergedTree = true).assertTextEquals("Film 7")
        val paragraph = hasAnyAncestor(hasTestTag("overview whole")) and hasText("Sentence 1 ", substring = true)
        val top = { rule.onNode(paragraph, useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y }
        val viewport = rule.onNodeWithTag("overview whole").fetchSemanticsNode().size.height
        val start = top()
        // a remote's Down, through the keyboard's stage: a page turned, focus kept
        remote(KeyEvent.KEYCODE_DPAD_DOWN)
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        val turned = start - top()
        assertTrue("Down turned the text ${turned / density} dp, not most of its ${viewport / density} dp view", turned > viewport * 0.6f && turned < viewport)
        assertFocused("overview whole")
        // and the test's own keys, which pass the keyboard's stage by
        press(Key.DirectionDown)
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        assertTrue("a second Down turned on", start - top() > turned * 1.5f)
        remote(KeyEvent.KEYCODE_DPAD_UP)
        remote(KeyEvent.KEYCODE_DPAD_UP)
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        assertEquals("Up turned back to the start", start / density, top() / density, 1f)
        // Left and Right go nowhere: the text keeps focus until Back
        remote(KeyEvent.KEYCODE_DPAD_LEFT)
        remote(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertFocused("overview whole")
        back()
        rule.waitUntil(3_000) { rule.onAllNodesWithTag("overview screen").fetchSemanticsNodes().isEmpty() }
        assertFocused("media overview")
    }

    @Test
    fun aShortOverviewHasNoMore() {
        show(film())
        await("action Request")
        rule.onNodeWithTag("media overview more", useUnmergedTree = true).assertDoesNotExist()
    }

    // ---- the collection --------------------------------------------------------------------------------------------------

    @Test
    fun theCollectionOpensItsFilmsAndBackReturnsToIt() {
        val session = Session(User(id = 8, displayName = "TV", permissions = 32), PublicSettings(applicationTitle = "Seerr", localLogin = true))
        val paths = CopyOnWriteArrayList<String>()
        val client = SeerrClient(
            MockEngine { request ->
                val path = request.url.encodedPath
                paths += path
                val json = SeerrClient.json
                val ok = { body: String -> respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json")) }
                when {
                    path.endsWith("/ratingscombined") -> respond("{}", HttpStatusCode.NotFound, headersOf(HttpHeaders.ContentType, "application/json"))
                    path == "/api/v1/collection/86" -> ok(
                        json.encodeToString(
                            CollectionDetails.serializer(),
                            CollectionDetails(id = 86, name = "Film Collection", parts = (701..703).map { MediaResult(id = it, mediaType = "movie", title = "Part $it") }),
                        ),
                    )
                    path.startsWith("/api/v1/movie/") && !path.endsWith("recommendations") && !path.endsWith("similar") -> {
                        val id = path.substringAfterLast('/').toInt()
                        ok(json.encodeToString(MovieDetails.serializer(), MovieDetails(id = id, title = "Film $id", overview = "About it.", releaseDate = "2026-01-01", collection = CollectionBrief(id = 86, name = "Film Collection"))))
                    }
                    path == "/api/v1/settings/public" -> ok(json.encodeToString(PublicSettings.serializer(), session.settings))
                    path == "/api/v1/auth/me" -> ok(json.encodeToString(User.serializer(), session.user))
                    else -> ok(json.encodeToString(Page.serializer(MediaResult.serializer()), Page(results = (1..6).map { MediaResult(id = it, mediaType = "movie", title = "Film $it") })))
                }
            },
            MediaPages.BASE,
            AcceptAllCookiesStorage(),
        )
        val access = object : SeerrAccess {
            override suspend fun <T> call(call: suspend (SeerrClient) -> T): T = call(client)
        }
        rule.setContent { DpadHost { HomeScreen(Screen.Home(session), access, onSignOut = {}) } }
        await("card movie:1")
        assertFocused("card movie:1")
        press(Key.DirectionCenter)
        await("media collection")
        rule.onNode(hasText("Film Collection") and hasAnyAncestor(hasTestTag("lockup media collection")), useUnmergedTree = true).assertExists()
        // the actions, the overview, the collection (no cast on this page)
        press(Key.DirectionDown, 2)
        assertFocused("media collection")
        rule.onNodeWithTag("media collection").assert(showsFocus)
        press(Key.DirectionCenter)
        await("card movie:701")
        rule.onNodeWithTag("grid heading").assertTextEquals("Film Collection")
        assertEquals("the collection was asked for once", 1, paths.count { it == "/api/v1/collection/86" })
        back()
        assertFocused("media collection")
    }
}
