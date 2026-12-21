package com.tomdebres.hither.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.tomdebres.hither.core.ProblemReport
import com.tomdebres.hither.core.SeerrClient
import com.tomdebres.hither.core.model.PublicSettings
import com.tomdebres.hither.core.model.User
import com.tomdebres.hither.session.Screen
import com.tomdebres.hither.session.SeerrAccess
import com.tomdebres.hither.session.Session
import com.tomdebres.hither.ui.components.DpadHost
import com.tomdebres.hither.ui.home.HomeScreen
import com.tomdebres.hither.ui.settings.ReportScreen
import io.ktor.http.Url
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Settings › Report a Problem with Hither (DECISIONS 407), on a device: the code read back off the screen's own pixels
 * carries the three values the screen shows and nothing else, and the page has a way in and out. Needs a device or
 * emulator; CI compiles it only.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ReportScreenTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val session = Session(
        User(id = 8, displayName = "Living room TV", email = "tv@example.invalid", permissions = 32),
        PublicSettings(applicationTitle = "Seerr", localLogin = true),
        baseUrl = "http://seerr.test:5055",
    )

    private val silent = object : SeerrAccess {
        override suspend fun <T> call(call: suspend (SeerrClient) -> T): T = awaitCancellation()
    }

    private fun press(key: Key, times: Int = 1) = repeat(times) {
        rule.onRoot().performKeyInput { pressKey(key) }
        rule.waitForIdle()
    }

    private fun focusedTag(): String = runCatching {
        rule.onNode(isFocused()).fetchSemanticsNode().config.getOrNull(SemanticsProperties.TestTag) ?: "a node without a tag"
    }.getOrElse { "nothing" }

    private fun awaitFocus(tag: String) {
        runCatching { rule.waitUntil(5_000) { focusedTag() == tag } }
        assertEquals("focus", tag, focusedTag())
    }

    private fun words(tag: String): String =
        rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }

    /** The code on the screen, as a camera would have it: the whole page's pixels, nothing cut to it. */
    private fun linkOnScreen(): Url {
        val shot = rule.onRoot().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val pixels = IntArray(shot.width * shot.height).also { shot.getPixels(it, 0, shot.width, 0, 0, shot.width, shot.height) }
        val source = RGBLuminanceSource(shot.width, shot.height, pixels)
        return Url(QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text)
    }

    private fun assertCarriesWhatIsShown(link: Url) {
        assertEquals("https://github.com/tomdebres/hither/issues/new", "${link.protocol.name}://${link.host}${link.encodedPath}")
        val sent = link.parameters.entries().associate { (field, values) -> field to values.single() }
        val shown = mapOf("version" to words("report version value"), "device" to words("report device value"), "system" to words("report system value"))
        assertTrue("every value says something: $shown", shown.values.none { it.isBlank() })
        assertEquals("the link carries what the screen shows and nothing else", shown + mapOf("template" to "problem.yml", "tab" to "1"), sent)
    }

    @Test
    fun settingsOpensItAndTheCodeCarriesWhatTheScreenShows() {
        rule.setContent { DpadHost { HomeScreen(Screen.Home(session), silent, onSignOut = {}) } }
        rule.waitForIdle()
        press(Key.DirectionUp)
        press(Key.DirectionRight, 3)
        awaitFocus("avatar")
        press(Key.DirectionCenter)
        awaitFocus("about")
        press(Key.DirectionDown)
        awaitFocus("report problem")
        press(Key.DirectionCenter)
        awaitFocus("report done")
        val link = linkOnScreen()
        assertCarriesWhatIsShown(link)
        for (secret in listOf("seerr.test", "5055", "Living room", "tv@example.invalid")) assertFalse("$secret in $link", secret in link.toString())
        // Done, then Back: each lands on the row that opened the page
        press(Key.DirectionCenter)
        awaitFocus("report problem")
        press(Key.DirectionCenter)
        awaitFocus("report done")
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        awaitFocus("report problem")
    }

    /** The longest a device can name itself still fits the row, the page and a code a reader takes. */
    @Test
    fun theLongestNameStillReadsAndEverythingIsOnTheScreen() {
        val report = ProblemReport("0.10.12 (1017)", "W".repeat(60), "Android 7.1.2")
        rule.setContent { DpadHost { ReportScreen(onDone = {}, report = report) } }
        awaitFocus("report done")
        assertCarriesWhatIsShown(linkOnScreen())
        val screen = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val list = rule.onNodeWithTag("report version", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        for (tag in listOf("problem code", "problem code caption", "report titles")) {
            val node = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
            // The unclipped size: boundsInRoot is cut to the screen, so a page too tall would pass.
            val foot = node.positionInRoot.y + node.size.height
            assertTrue("$tag ends at $foot of ${screen.bottom}", foot <= screen.bottom - with(rule.density) { 27f * density })
            if (tag.startsWith("problem code")) assertTrue("$tag left of the list", node.positionInRoot.x + node.size.width <= list.left)
        }
    }
}
