package com.tomdebres.hither.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import com.tomdebres.hither.core.model.MediaResult
import com.tomdebres.hither.core.model.Page
import com.tomdebres.hither.core.model.PublicSettings
import com.tomdebres.hither.core.model.User
import com.tomdebres.hither.core.rules.DiscoverRow
import com.tomdebres.hither.core.rules.ImageSource
import com.tomdebres.hither.core.rules.MediaServerKind
import com.tomdebres.hither.core.rules.SignInMethods
import com.tomdebres.hither.session.Screen
import com.tomdebres.hither.session.ServerOffer
import com.tomdebres.hither.session.Session
import com.tomdebres.hither.session.SignInStep
import com.tomdebres.hither.ui.components.DpadHost
import com.tomdebres.hither.ui.components.LocalRecompositionProbe
import com.tomdebres.hither.ui.discover.DiscoverModel
import com.tomdebres.hither.ui.discover.DiscoverPage
import com.tomdebres.hither.ui.discover.DiscoverScreen
import com.tomdebres.hither.ui.discover.DiscoverSource
import com.tomdebres.hither.ui.signin.SignInScreen
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The picture in the page's ground (DECISIONS 412), by the screen's own pixels: Discover's follows the title with focus
 * once focus has rested, across the top only, and costs the rows nothing; the sign-in has none (422). Every colour is held
 * against the same pixel before the picture came: the ground glows, so "not black" would pass on the ground alone.
 *
 * Pictures are one flat colour each, by the file's name; Coil's loader is a stand-in, and keeps what it was asked for.
 */
@OptIn(ExperimentalTestApi::class, DelicateCoilApi::class)
@RunWith(AndroidJUnit4::class)
class PictureGroundTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val asked = CopyOnWriteArrayList<String>()
    private lateinit var before: ImageLoader

    @Before
    fun standIn() {
        val context = rule.activity.applicationContext
        before = SingletonImageLoader.get(context)
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(context).components {
                add(Interceptor { chain ->
                    val url = chain.request.data.toString()
                    asked += url
                    val colour = when (url.substringAfterLast('/').substringBefore('.')) {
                        "red" -> Color.Red
                        "green" -> Color.Green
                        "white" -> Color.White
                        else -> null
                    }
                    if (colour == null) {
                        ErrorResult(null, chain.request, IOException("no such picture"))
                    } else {
                        val bitmap = Bitmap.createBitmap(192, 80, Bitmap.Config.ARGB_8888).apply { eraseColor(colour.toArgb()) }
                        SuccessResult(bitmap.asImage(), chain.request, DataSource.NETWORK)
                    }
                })
            }.build(),
        )
    }

    @After
    fun putBack() = SingletonImageLoader.setUnsafe(before)

    // ---- Discover ------------------------------------------------------------------------------------------------

    private val counts = HashMap<String, Int>()

    /** Trending's first films have [pictures], in order (null: a title without one); every other title has none. */
    private fun discover(vararg pictures: String?) {
        val rows = DiscoverSource { row, _ ->
            DiscoverPage(
                ImageSource.unknown("http://seerr.test"),
                Page(results = (1..8).map { n ->
                    val picture = pictures.getOrNull(n - 1)?.takeIf { row == DiscoverRow.TRENDING }
                    MediaResult(id = row.ordinal * 100 + n, mediaType = "movie", title = "Film", backdropPath = picture?.let { "/$it.jpg" })
                }),
            )
        }
        rule.mainClock.autoAdvance = true
        rule.setContent {
            CompositionLocalProvider(LocalRecompositionProbe provides { name -> counts[name] = (counts[name] ?: 0) + 1 }) {
                val scope = rememberCoroutineScope()
                val model = remember {
                    DiscoverModel(rows, Session(User(id = 8, displayName = "TV", permissions = 32), PublicSettings(applicationTitle = "Seerr", localLogin = true)), scope)
                }
                DpadHost { DiscoverScreen(model, onOpen = {}) }
            }
        }
        rule.waitUntil(10_000) { rule.onAllNodesWithTag("card movie:1").fetchSemanticsNodes().isNotEmpty() }
        rule.waitUntil(5_000) { rule.waitForIdle(); focused() == "card movie:1" }
    }

    private fun focused(): String = runCatching {
        rule.onNode(isFocused()).fetchSemanticsNode().config.getOrElseNullable(SemanticsProperties.TestTag) { "?" } ?: "?"
    }.getOrElse { "nothing" }

    private fun press(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        rule.waitForIdle()
    }

    /** The screen's colour at [x], [y] in dp of its 960 by 540. */
    private fun at(x: Float, y: Float): Color {
        val map = rule.onRoot().captureToImage().toPixelMap()
        return map[(map.width * x / 960).toInt(), (map.height * y / 540).toInt()]
    }

    /** Over the bar, between its parts: nothing but the ground, in the picture's strongest part. */
    private fun top() = at(480f, 12f)

    /** Time for [rest] and a fade, giving the paint, on its own thread, the real time it takes. */
    private fun until(what: String, holds: () -> Boolean) {
        val held = runCatching {
            rule.waitUntil(20_000) {
                rule.mainClock.advanceTimeBy(500)
                rule.waitForIdle()
                Thread.sleep(20)
                holds()
            }
        }.isSuccess
        assertTrue("$what: the top is ${top()}, asked for $asked", held)
    }

    private fun rest() {
        repeat(10) {
            rule.mainClock.advanceTimeBy(300)
            rule.waitForIdle()
            Thread.sleep(30)
        }
    }

    private fun backdrops() = asked.filter { "w1920" in it }.map { it.substringAfterLast('/') }

    private fun assertClose(what: String, want: Color, got: Color, within: Int) =
        assertTrue("$what: $got, not $want", listOf(want.red - got.red, want.green - got.green, want.blue - got.blue).all { abs(it) * 255 <= within })

    @Test
    fun theFocusedTitlesPictureComesAcrossTheTopAndGoesBehindTheFirstRow() {
        discover("none", "red", "green")
        rest()
        val ground = top()
        // the ground at the first row's line and lower, right of the last whole poster's gap
        val lower = at(180f, 138f)
        val gap = at(180f, 300f)
        press(Key.DirectionRight)
        until("the second film's red picture") { top().red > ground.red + 0.3f }
        rest()
        // 65% of the picture, at 90%, the rest slate, the lights over it: 0.585 of full red before them
        assertTrue("under the lights, not over them: ${top()}", top().red in 0.42f..0.62f && top().blue > 0.1f)
        // a quarter down, over the posters, it is on its way out; past half, between them, it has gone (423)
        assertTrue("a quarter down: ${at(180f, 138f)} on $lower", at(180f, 138f).red - lower.red in 0.1f..0.4f)
        assertClose("between the posters, past half", gap, at(180f, 300f), 1)
        press(Key.DirectionRight)
        until("the third film's green picture") { top().green > ground.green + 0.2f && top().red < 0.2f }
    }

    @Test
    fun aRunAlongARowAsksForNothingAndRestAsksOnce() {
        discover("none", "red", "red", "red", "green")
        rest()
        asked.clear()
        rule.mainClock.autoAdvance = false
        repeat(4) {
            rule.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
            rule.mainClock.advanceTimeBy(200)
        }
        rule.mainClock.advanceTimeBy(200)
        Thread.sleep(200)
        assertEquals("a run asked for pictures", emptyList<String>(), backdrops())
        rule.mainClock.autoAdvance = true
        until("the film rested on") { backdrops().isNotEmpty() }
        rest()
        assertEquals(listOf("green.jpg"), backdrops())
    }

    @Test
    fun aStopWithNoPictureKeepsTheLast() {
        discover("red")
        until("the first film's picture") { top().red > 0.4f }
        rest()
        val shown = top()
        press(Key.DirectionRight)
        rest()
        assertClose("on a title without one", shown, top(), 2)
        press(Key.DirectionUp)
        rest()
        assertTrue("focus is on ${focused()}, not the bar", focused().startsWith("nav "))
        assertClose("on the bar", shown, top(), 2)
    }

    @Test
    fun aPictureComingInRecomposesNothingInTheRows() {
        discover("none", "red")
        press(Key.DirectionRight)
        rule.mainClock.advanceTimeBy(450)
        rule.waitForIdle()
        rule.runOnIdle { counts.clear() }
        until("the picture") { top().red > 0.4f }
        rest()
        assertEquals("recomposed as the picture came in", emptyMap<String, Int>(), HashMap(counts))
    }

    /** The words on the bar over a white picture: the worst there is. */
    @Test
    fun aWhitePictureIsDimmedUntilTheBarReadsOnIt() {
        discover("white")
        val ground = top()
        until("the white picture") { top().green > ground.green + 0.15f }
        rest()
        val map = rule.onRoot().captureToImage().toPixelMap()
        // the bar's line, between its parts
        val behind = (0 until map.width step 7).map { map[it, (map.height * 0.06f).toInt()].luminance() }.sorted()
        val most = behind[behind.size * 95 / 100]
        assertTrue("grey words are ${(0.49f + 0.05f) / (most + 0.05f)}:1 there", (0.49f + 0.05f) / (most + 0.05f) >= 2.9f)
    }

    // ---- sign-in ---------------------------------------------------------------------------------------------------

    /** The glow alone behind it, before a server is found and after (DECISIONS 422). */
    @Test
    fun theSignInHasNoPicture() {
        var state by mutableStateOf(Screen.SignIn(searched = true))
        rule.setContent { DpadHost { SignInScreen(state, "", "", "", {}, {}, {}, onSubmit = {}) } }
        rest()
        val glow = at(100f, 12f)
        val offer = ServerOffer("http://seerr.test", "Seerr", SignInMethods(local = true, plex = true, mediaServerPassword = false, quickConnect = false, mediaServer = MediaServerKind.PLEX))
        state = state.copy(offer = offer, step = SignInStep.WAYS)
        rest()
        assertClose("a server found", glow, at(100f, 12f), 1)
        assertEquals("pictures asked for", emptyList<String>(), asked)
    }
}
