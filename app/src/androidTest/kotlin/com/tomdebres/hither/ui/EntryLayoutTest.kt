package com.tomdebres.hither.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tomdebres.hither.core.model.PublicSettings
import com.tomdebres.hither.core.FoundServer
import com.tomdebres.hither.core.SignInFailure
import com.tomdebres.hither.core.model.User
import com.tomdebres.hither.core.rules.MediaServerKind
import com.tomdebres.hither.core.rules.SignInMethods
import com.tomdebres.hither.core.rules.SignInProblem
import com.tomdebres.hither.data.AdminStorage
import com.tomdebres.hither.data.KeptAdmin
import com.tomdebres.hither.data.PinHash
import com.tomdebres.hither.session.AdminGateway
import com.tomdebres.hither.session.CodeKind
import com.tomdebres.hither.session.CodeState
import com.tomdebres.hither.session.Screen
import com.tomdebres.hither.session.ServerOffer
import com.tomdebres.hither.session.SignInPage
import com.tomdebres.hither.session.SignInStep
import com.tomdebres.hither.ui.components.DpadHost
import com.tomdebres.hither.ui.settings.AdminScreen
import com.tomdebres.hither.ui.settings.AdminSetup
import com.tomdebres.hither.ui.signin.CodeSignInScreen
import com.tomdebres.hither.ui.signin.MediaServerSignInScreen
import com.tomdebres.hither.ui.signin.SignInScreen
import com.tomdebres.hither.ui.theme.Tokens
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/**
 * Where something is typed, as the Apple TV app's (H2's X4; A7): one centred column 400 dp wide, Hither's mark 88 dp
 * wide over it, fields the column's width; each field's error in red words just under it, with nothing behind them
 * (never a row, never inside a card); and one prominent button per screen: every indigo pixel on the screen is the one
 * prominent button's. On the family's sign-in (with the other ways in), Jellyfin's form, a code that ran out, and the
 * approver's sign-in. Needs a device or emulator; CI compiles it only.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class EntryLayoutTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun show(content: @Composable () -> Unit) {
        rule.setContent { DpadHost { content() } }
        rule.waitForIdle()
    }

    private fun await(tag: String) {
        rule.waitUntil(10_000) { rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
    }

    private fun px(dp: Dp) = with(rule.density) { dp.toPx() }

    private fun bounds(tag: String): Rect = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private val screen get() = rule.onRoot().fetchSemanticsNode().size

    private val plexOffer = ServerOffer("http://seerr.test:5055", "Seerr", SignInMethods(true, true, false, false, MediaServerKind.PLEX))

    private val passwordOffer = plexOffer.copy(methods = SignInMethods(true, false, false, false, MediaServerKind.PLEX))
    private val atPassword = Screen.SignIn(step = SignInStep.PASSWORD, offer = passwordOffer)

    private fun signIn(state: Screen.SignIn) = show {
        SignInScreen(state, "", "", "", onServer = {}, onEmail = {}, onPassword = {}, onSubmit = {})
    }

    // ---- the column -----------------------------------------------------------------------------------------------

    /** The fields (and the column holding them) [width] wide and centred on the screen; the mark 88 dp wide over them. */
    private fun assertColumn(fields: List<String>, mark: Boolean, what: String) {
        val middle = screen.width / 2f
        for (field in fields) {
            val box = bounds(field)
            // Its laid-out width: a focused row or button is drawn a little larger.
            val width = rule.onNodeWithTag(field, useUnmergedTree = true).fetchSemanticsNode().size.width.toFloat()
            assertEquals("$what: $field is the column's 400 dp ($width px)", px(400.dp), width, 1.5f)
            assertEquals("$what: $field is centred (${box.left}..${box.right} of ${screen.width})", middle, box.center.x, 1.5f)
        }
        if (mark) {
            val logo = bounds("wordmark")
            assertEquals("$what: the mark is 88 dp wide (${logo.width} px)", px(88.dp), logo.width, 1.5f)
            assertEquals("$what: the mark is centred", middle, logo.center.x, 1.5f)
            assertTrue("$what: the mark is over the fields", logo.bottom <= bounds(fields.first()).top)
        }
    }

    @Test
    fun theSignInIsACentredColumn400dpWideUnderASmallMark() {
        signIn(atPassword)
        await("sign in")
        assertColumn(listOf("email", "password", "sign in"), mark = true, what = "the sign-in")
    }

    @Test
    fun theOtherStepsAreTheSameColumn() {
        var state by mutableStateOf(Screen.SignIn(searched = true, found = listOf(FoundServer("http://192.0.2.10:5055", PublicSettings(applicationTitle = "Seerr")))))
        show { SignInScreen(state, "", "", "", onServer = {}, onEmail = {}, onPassword = {}, onSubmit = {}) }
        await("enter address")
        assertColumn(listOf("server http://192.0.2.10:5055", "enter address"), mark = true, what = "the servers")
        state = Screen.SignIn(step = SignInStep.ADDRESS, searched = true)
        await("continue")
        assertColumn(listOf("server", "continue"), mark = true, what = "the address")
        state = Screen.SignIn(step = SignInStep.WAYS, offer = plexOffer)
        await("plex")
        assertColumn(listOf("plex", "use email"), mark = true, what = "the ways in")
    }

    @Test
    fun jellyfinsFormIsTheSameColumn() {
        show {
            MediaServerSignInScreen(
                SignInPage.MediaServer(MediaServerKind.JELLYFIN),
                "", "", onUsername = {}, onPassword = {}, onSubmit = {}, onBack = {},
            )
        }
        await("media sign in")
        assertColumn(listOf("username", "media password", "media sign in"), mark = false, what = "Jellyfin's form")
    }

    // ---- errors as words under their fields -------------------------------------------------------------------------

    /**
     * [error] just under [field] (no more than 12 dp below its foot, starting within its width), and nothing behind the
     * words: the commonest colour of the error's box is the page's, which has light behind it (403): the colour between the
     * page's either side of the column, as far along as the words are. Not a row's or a card's slate.
     */
    private fun assertUnder(error: String, field: String, image: Bitmap) {
        val words = bounds(error)
        val above = bounds(field)
        assertTrue("$error starts under $field (${words.top} under ${above.bottom})", words.top >= above.bottom - 0.5f)
        assertTrue("$error is just under $field (${words.top - above.bottom} px)", words.top - above.bottom <= px(12.dp))
        assertTrue("$error starts within $field's width", words.left >= above.left && words.left < above.right)
        val ground = commonest(image, words)
        val y = words.center.y.toInt()
        val left = above.left - px(20.dp)
        val right = above.right + px(20.dp)
        val along = (words.center.x - left) / (right - left)
        val page = lerp(Color(image.getPixel(left.toInt(), y)), Color(image.getPixel(right.toInt(), y)), along).toArgb()
        assertTrue("behind $error: ${hex(ground)}, the page's ${hex(page)} expected", near(ground, page, 12))
    }

    @Test
    fun everyErrorIsRedWordsJustUnderItsFieldWithNothingBehindThem() {
        signIn(atPassword.copy(problems = setOf(SignInProblem.EMAIL, SignInProblem.PASSWORD)))
        await("password error")
        val image = rule.onRoot().captureToImage().asAndroidBitmap()
        assertUnder("email error", "email", image)
        assertUnder("password error", "password", image)
        // and the words are red: some of the error's pixels are red-300 (Tokens.ErrorText)
        assertTrue("the error's words are red", count(image, bounds("password error")) { near(it, Tokens.ErrorText.toArgb(), 40) } > 0)
    }

    @Test
    fun anAddressThatIsNoneIsSaidUnderItsField() {
        signIn(Screen.SignIn(step = SignInStep.ADDRESS, problems = setOf(SignInProblem.SERVER)))
        await("server error")
        assertUnder("server error", "server", rule.onRoot().captureToImage().asAndroidBitmap())
    }

    @Test
    fun aFailureIsRedWordsUnderSignInWithNothingBehindThem() {
        signIn(atPassword.copy(failure = SignInFailure.WRONG_CREDENTIALS))
        await("sign-in error")
        val image = rule.onRoot().captureToImage().asAndroidBitmap()
        assertUnder("sign-in error", "sign in", image)
    }

    // ---- one prominent button per screen ---------------------------------------------------------------------------

    /**
     * Every indigo pixel on the screen lies inside [button] (its box grown by the focus scale's 10%), and there are
     * some: the screen's one prominent button. Seerr's indigo-600, `Tokens.Accent`, within a little for blending.
     */
    private fun assertOneProminent(button: String, what: String) {
        rule.waitForIdle()
        val image = rule.onRoot().captureToImage().asAndroidBitmap()
        val box = bounds(button).let { Rect(it.left - it.width * 0.05f - 2, it.top - it.height * 0.05f - 2, it.right + it.width * 0.05f + 2, it.bottom + it.height * 0.05f + 2) }
        var inside = 0
        val outside = mutableListOf<Pair<Int, Int>>()
        for (y in 0 until image.height step 2) for (x in 0 until image.width step 2) {
            if (!near(image.getPixel(x, y), INDIGO, 10)) continue
            if (box.contains(androidx.compose.ui.geometry.Offset(x.toFloat(), y.toFloat()))) inside++ else outside += x to y
        }
        assertTrue("$what: $button is indigo ($inside pixels)", inside > 50)
        assertTrue("$what: indigo outside $button, at ${outside.take(5)} (${outside.size} pixels)", outside.isEmpty())
    }

    @Test
    fun oneProminentButtonOnTheEmailAndPasswordAndOnTheAddress() {
        var state by mutableStateOf(atPassword.copy(problems = setOf(SignInProblem.EMAIL)))
        show { SignInScreen(state, "", "", "", onServer = {}, onEmail = {}, onPassword = {}, onSubmit = {}) }
        await("sign in")
        assertOneProminent("sign in", "the sign-in")
        state = Screen.SignIn(step = SignInStep.ADDRESS)
        await("continue")
        assertOneProminent("continue", "the address")
    }

    @Test
    fun oneProminentButtonOnJellyfinsForm() {
        show {
            MediaServerSignInScreen(
                SignInPage.MediaServer(MediaServerKind.JELLYFIN, failure = SignInFailure.WRONG_CREDENTIALS),
                "", "", onUsername = {}, onPassword = {}, onSubmit = {}, onBack = {},
            )
        }
        await("media sign in")
        assertOneProminent("media sign in", "Jellyfin's form")
    }

    @Test
    fun oneProminentButtonOnACodeThatRanOut() {
        show {
            CodeSignInScreen(
                SignInPage.Code(CodeKind.PLEX, code = "X7K6", state = CodeState.EXPIRED, failure = SignInFailure.CODE_EXPIRED),
                onNewCode = {}, onCancel = {},
            )
        }
        await("cancel")
        assertOneProminent("new code", "a code that ran out")
    }

    // ---- the approver's sign-in -------------------------------------------------------------------------------------

    private class Memory : AdminStorage {
        @Volatile var admin: KeptAdmin? = null
        override suspend fun admin() = admin
        override suspend fun save(admin: KeptAdmin) {
            this.admin = admin
        }
        override suspend fun clear() {
            admin = null
        }
    }

    private val gateway = AdminGateway(Memory(), hash = { PinHash.of(it, iterations = 1_000) }, engine = {
        MockEngine { respond("""{"message":"Access denied."}""", HttpStatusCode.Forbidden, headersOf("Content-Type", "application/json")) }
    })

    @Test
    fun theApproversSignInIsTheSameColumnWithOneProminentButton() {
        show {
            val scope = rememberCoroutineScope()
            val setup = remember { AdminSetup(gateway, User(id = 8, displayName = "Living room TV", permissions = 32), "http://seerr.test:5055", scope) }
            AdminScreen(setup, onBack = {})
        }
        await("admin sign in")
        rule.waitUntil(5_000) { runCatching { rule.onNode(isFocused()).fetchSemanticsNode().config[SemanticsProperties.TestTag] == "admin email" }.getOrDefault(false) }
        assertColumn(listOf("admin email", "admin password", "admin sign in"), mark = false, what = "the approver's sign-in")
        assertOneProminent("admin sign in", "the approver's sign-in")
    }

    // ---- pixels -----------------------------------------------------------------------------------------------------

    private fun count(image: Bitmap, box: Rect, test: (Int) -> Boolean): Int {
        var n = 0
        for (y in box.top.toInt().coerceAtLeast(0) until box.bottom.toInt().coerceAtMost(image.height))
            for (x in box.left.toInt().coerceAtLeast(0) until box.right.toInt().coerceAtMost(image.width))
                if (test(image.getPixel(x, y))) n++
        return n
    }

    private fun commonest(image: Bitmap, box: Rect): Int {
        val seen = HashMap<Int, Int>()
        for (y in box.top.toInt().coerceAtLeast(0) until box.bottom.toInt().coerceAtMost(image.height))
            for (x in box.left.toInt().coerceAtLeast(0) until box.right.toInt().coerceAtMost(image.width))
                seen.merge(image.getPixel(x, y), 1, Int::plus)
        return seen.maxByOrNull { it.value }?.key ?: 0
    }

    private fun near(c: Int, to: Int, within: Int) = (0..2).all { abs(((c ushr (it * 8)) and 0xFF) - ((to ushr (it * 8)) and 0xFF)) <= within }

    private fun hex(c: Int) = "#%08X".format(c)

    private companion object {
        const val INDIGO = 0xFF4F46E5.toInt()
    }
}
