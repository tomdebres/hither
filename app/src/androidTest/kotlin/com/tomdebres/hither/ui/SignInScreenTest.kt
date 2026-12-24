package com.tomdebres.hither.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tomdebres.hither.core.FoundServer
import com.tomdebres.hither.core.SignInFailure
import com.tomdebres.hither.core.model.PublicSettings
import com.tomdebres.hither.core.rules.MediaServerKind
import com.tomdebres.hither.core.rules.SignInMethods
import com.tomdebres.hither.core.rules.SignInProblem
import com.tomdebres.hither.core.rules.SignInWay
import com.tomdebres.hither.session.Screen
import com.tomdebres.hither.session.ServerOffer
import com.tomdebres.hither.session.SignInStep
import com.tomdebres.hither.ui.components.DpadHost
import com.tomdebres.hither.ui.signin.SignInScreen
import com.tomdebres.hither.ui.signin.SignInSteps
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The sign-in's steps under a D-pad (DECISIONS 418). Needs a device or emulator; CI compiles it only. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class SignInScreenTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf(Screen.SignIn())
    private var server by mutableStateOf("")
    private var email by mutableStateOf("")
    private var password by mutableStateOf("")
    private var submits = 0
    private var searches = 0
    private var searchesEnded = 0
    private val picked = mutableListOf<String>()
    private var addresses = 0
    private var continues = 0
    private val opened = mutableListOf<SignInWay>()
    private var backs = 0

    private fun offer(plex: Boolean = false, password: Boolean = false, quickConnect: Boolean = false, kind: MediaServerKind = MediaServerKind.PLEX) =
        ServerOffer("http://192.168.1.20:5055", "Seerr", SignInMethods(true, plex, password, quickConnect, kind))

    /** The email and password of a server that takes nothing else. */
    private val atPassword = Screen.SignIn(step = SignInStep.PASSWORD, offer = offer())
    private val atWays = Screen.SignIn(step = SignInStep.WAYS, offer = offer(plex = true))

    private fun found(name: String, address: String) = FoundServer(address, PublicSettings(applicationTitle = name))

    private val steps = SignInSteps(
        search = {
            searches++
            try {
                awaitCancellation()
            } catch (e: CancellationException) {
                searchesEnded++
                throw e
            }
        },
        pick = { picked += it.baseUrl },
        enterAddress = { addresses++ },
        continueWithAddress = { continues++ },
        open = { opened += it },
        back = { backs++ },
    )

    private fun show(first: Screen.SignIn) {
        state = first
        rule.setContent {
            DpadHost {
                SignInScreen(state, server, email, password, { server = it }, { email = it }, { password = it }, onSubmit = { submits++ }, steps = steps)
            }
        }
        rule.waitForIdle()
    }

    private fun press(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        rule.waitForIdle()
    }

    private fun focused(tag: String) = rule.waitUntil(3_000) { runCatching { rule.onNodeWithTag(tag).assertIsFocused() }.isSuccess }

    // ---- which server ---------------------------------------------------------------------------------------------

    @Test
    fun whileItLooksItSaysSo_andEnterAnAddressIsThereAndFocused() {
        // The spinner never rests: the clock is driven by hand.
        rule.mainClock.autoAdvance = false
        state = Screen.SignIn(searching = true)
        rule.setContent { DpadHost { SignInScreen(state, "", "", "", {}, {}, {}, onSubmit = {}, steps = steps) } }
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithTag("heading").assertTextEquals("Choose your server")
        rule.onNodeWithTag("search").assertTextEquals("Looking for your server…")
        rule.onNodeWithTag("enter address").assertIsFocused()
        rule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        rule.mainClock.advanceTimeBy(100)
        assertEquals("typing the address waits for no search", 1, addresses)
        assertEquals(1, searches)
        assertEquals("still looking", 0, searchesEnded)
    }

    @Test
    fun theFirstServerFoundTakesFocus_theNextDoesNot_andSelectPicksIt() {
        show(Screen.SignIn(searched = true))
        focused("enter address")
        state = state.copy(found = listOf(found("Films", "http://192.168.1.20:5055")))
        focused("server http://192.168.1.20:5055")
        // its name and its address, without Seerr's own port
        rule.onNodeWithTag("server http://192.168.1.20:5055").assertTextContains("Films").assertTextContains("192.168.1.20")
        state = state.copy(found = state.found + found("Attic", "http://192.168.1.30:5055"))
        rule.waitForIdle()
        rule.onNodeWithTag("server http://192.168.1.20:5055").assertIsFocused()
        press(Key.DirectionDown)
        rule.onNodeWithTag("server http://192.168.1.30:5055").assertIsFocused()
        press(Key.DirectionCenter)
        assertEquals(listOf("http://192.168.1.30:5055"), picked)
        state = state.copy(picked = "http://192.168.1.30:5055", checking = true)
        rule.onNodeWithTag("server http://192.168.1.30:5055").assertTextContains("Checking the server…").assertIsFocused()
        press(Key.DirectionDown)
        rule.onNodeWithTag("enter address").assertIsFocused()
    }

    @Test
    fun theSearchEndsAsItsStepGoes() {
        show(Screen.SignIn(searched = true))
        rule.waitUntil(3_000) { searches == 1 }
        state = state.copy(step = SignInStep.ADDRESS)
        rule.waitUntil(3_000) { searchesEnded == 1 }
        state = state.copy(step = SignInStep.SERVERS)
        rule.waitUntil(3_000) { searches == 2 }
    }

    @Test
    fun nothingFoundAndNotAllowedAreSaidApart() {
        show(Screen.SignIn(searched = true))
        rule.onNodeWithTag("search").assertTextEquals("No server was found on your network.")
        state = state.copy(refused = true)
        rule.onNodeWithTag("search").assertTextEquals("Android isn't letting Hither look on your home network.")
        rule.onNodeWithTag("phone hint").assertIsDisplayed()
    }

    @Test
    fun manyServersAreAllReached() {
        show(Screen.SignIn(searched = true, found = (1..9).map { found("Seerr", "http://192.0.2.$it:5055") }))
        focused("server http://192.0.2.1:5055")
        repeat(9) { press(Key.DirectionDown) }
        focused("enter address")
        rule.waitForIdle()
        val row = rule.onNodeWithTag("enter address").fetchSemanticsNode()
        assertTrue("whole and on screen (${row.boundsInRoot})", row.boundsInRoot.height >= row.size.height - 1f && row.boundsInRoot.bottom <= rule.onRoot().fetchSemanticsNode().size.height)
    }

    // ---- the address ----------------------------------------------------------------------------------------------

    @Test
    fun theAddressIsTypedAndTheKeyboardsOwnKeyGoesOn() {
        show(Screen.SignIn(step = SignInStep.ADDRESS))
        rule.onNodeWithTag("heading").assertTextEquals("Enter your server's address")
        rule.onNodeWithTag("heading detail").assertTextEquals("Ask whoever runs your Seerr for its address.")
        rule.onNodeWithTag("server note").assertTextEquals("For example seerr.example.com or 192.168.1.20")
        focused("server")
        press(Key.DirectionCenter)
        rule.onNodeWithTag("server input").assertIsFocused()
        rule.onNodeWithTag("server input").performTextInput("seerr.test")
        assertEquals("seerr.test", server)
        press(Key.Enter)
        assertEquals(1, continues)
    }

    @Test
    fun continueIsUnderTheField_andSaysWhatHappens() {
        show(Screen.SignIn(step = SignInStep.ADDRESS))
        focused("server")
        press(Key.DirectionDown)
        rule.onNodeWithTag("continue").assertIsFocused().assertTextEquals("Continue")
        press(Key.DirectionCenter)
        assertEquals(1, continues)
        state = state.copy(checking = true)
        rule.onNodeWithTag("continue").assertTextEquals("Checking the server…").assertIsFocused()
        state = state.copy(checking = false, failure = SignInFailure.UNREACHABLE)
        rule.onNodeWithTag("sign-in error").assertTextEquals("Nothing answered at that address. Check it, and that the server is on.")
        rule.onNodeWithTag("continue").assertIsFocused()
        state = state.copy(refused = true)
        rule.onNodeWithTag("sign-in error").assertTextEquals(
            "Nothing answered at that address. If the server is at home, allow Nearby devices for Hither in Android's settings: Apps, Hither, Permissions.",
        )
        state = state.copy(failure = null, problems = setOf(SignInProblem.SERVER))
        rule.onNodeWithTag("server error").assertTextEquals("Enter the server's address.")
    }

    @Test
    fun theAddressSaysWhyItIsThereByItself() {
        show(Screen.SignIn(step = SignInStep.ADDRESS, searched = true))
        rule.onNodeWithTag("heading detail").assertTextEquals("No server was found on your network.\nAsk whoever runs your Seerr for its address.")
        state = state.copy(refused = true)
        rule.onNodeWithTag("heading detail").assertTextEquals("Android isn't letting Hither look on your home network.\nAsk whoever runs your Seerr for its address.")
    }

    // ---- the ways in ----------------------------------------------------------------------------------------------

    @Test
    fun emailAndPasswordAreARowAsLargeBesidePlex() {
        show(atWays)
        rule.onNodeWithTag("heading").assertTextEquals("Sign in to Seerr")
        rule.onNodeWithTag("found").assertTextEquals("192.168.1.20 · Not encrypted")
        focused("plex")
        rule.onNodeWithTag("plex").assertTextContains("Use Your Plex Account").assertTextContains("With a code")
        rule.onNodeWithTag("use email").assertTextContains("Use Your Seerr Account").assertTextContains("With a password").assertIsDisplayed()
        val plex = rule.onNodeWithTag("plex").fetchSemanticsNode().size
        assertEquals(plex, rule.onNodeWithTag("use email").fetchSemanticsNode().size)
        press(Key.DirectionDown)
        rule.onNodeWithTag("use email").assertIsFocused()
        press(Key.DirectionCenter)
        press(Key.DirectionUp)
        press(Key.DirectionCenter)
        assertEquals(listOf(SignInWay.EMAIL, SignInWay.PLEX), opened)
        repeat(2) { press(Key.DirectionDown) }
        rule.onNodeWithTag("change server").assertIsFocused()
        press(Key.DirectionCenter)
        assertEquals(1, backs)
    }

    @Test
    fun jellyfinsWaysAreItsOwnQuickConnectAndSeerrs() {
        show(Screen.SignIn(step = SignInStep.WAYS, offer = offer(password = true, quickConnect = true, kind = MediaServerKind.JELLYFIN)))
        rule.onNodeWithTag("quick connect").assertTextContains("Use Quick Connect").assertTextContains("With a code")
        rule.onNodeWithTag("media server").assertTextContains("Use Your Jellyfin Account").assertTextContains("With a password")
        rule.onNodeWithTag("use email").assertTextContains("Use Your Seerr Account").assertTextContains("With a password")
        rule.onNodeWithTag("plex").assertDoesNotExist()
        state = state.copy(offer = offer(password = true, kind = MediaServerKind.EMBY))
        rule.onNodeWithTag("media server").assertTextContains("Use Your Emby Account")
        rule.onNodeWithTag("quick connect").assertDoesNotExist()
    }

    /** Android's largest usual font size: a way's words take a second line, none lost (DECISIONS 419). */
    @Test
    fun largerTextLosesNoneOfAWaysWords() {
        state = atWays
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.3f)) {
                DpadHost { SignInScreen(state, server, email, password, {}, {}, {}, onSubmit = {}, steps = steps) }
            }
        }
        rule.waitForIdle()
        for (words in listOf("Use Your Plex Account", "With a code", "Use Your Seerr Account", "With a password")) {
            val layouts = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(words, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val drawn = layouts.single()
            assertFalse("$words is cut off", (0 until drawn.lineCount).any(drawn::isLineEllipsized) || drawn.hasVisualOverflow)
        }
    }

    @Test
    fun aClosedPageGivesFocusBackToItsWay() {
        show(atWays.copy(returnTo = SignInWay.EMAIL))
        focused("use email")
    }

    // ---- email and password ---------------------------------------------------------------------------------------

    @Test
    fun theFormStartsOnTheEmailAndDownWalksItWithoutOpeningAKeyboard() {
        show(atPassword)
        focused("email")
        press(Key.DirectionDown)
        rule.onNodeWithTag("password").assertIsFocused()
        press(Key.DirectionDown)
        rule.onNodeWithTag("sign in").assertIsFocused()
        press(Key.DirectionCenter)
        assertEquals(1, submits)
        press(Key.DirectionDown)
        rule.onNodeWithTag("change server").assertIsFocused()
        // the end of the column is fenced: Down again stays put
        press(Key.DirectionDown)
        rule.onNodeWithTag("change server").assertIsFocused()
        repeat(2) { press(Key.DirectionUp) }
        rule.onNodeWithTag("password").assertIsFocused()
    }

    @Test
    fun aServerWithOnlyAPasswordNeverMentionsPlex() {
        show(atPassword)
        for (word in listOf("Plex", "Jellyfin", "code")) {
            assertEquals("\"$word\" on screen", 0, rule.onAllNodesWithText(word, substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        }
    }

    /** A Plex password typed for Seerr's own is refused, so the refusal says where to go (DECISIONS 419); never where there is nowhere else. */
    @Test
    fun aRefusedPasswordNamesTheOtherAccount_whereTheServerTakesOne() {
        val refused = "The email address or password is incorrect."
        show(atPassword.copy(failure = SignInFailure.WRONG_CREDENTIALS))
        rule.onNodeWithTag("sign-in error").assertTextEquals(refused)
        state = state.copy(offer = offer(plex = true))
        rule.onNodeWithTag("sign-in error").assertTextEquals("$refused\nIf you use Plex for Seerr, go back and choose Plex.")
        state = state.copy(offer = offer(password = true, kind = MediaServerKind.JELLYFIN))
        rule.onNodeWithTag("sign-in error").assertTextEquals("$refused\nIf you use Jellyfin for Seerr, go back and choose Jellyfin.")
        // Another failure, and the same one back at the ways, say nothing of it.
        state = state.copy(failure = SignInFailure.OTHER)
        rule.onNodeWithTag("sign-in error").assertTextEquals("Signing in did not work. Try again.")
        state = atWays.copy(failure = SignInFailure.WRONG_CREDENTIALS)
        rule.onNodeWithTag("sign-in error").assertTextEquals(refused)
    }

    @Test
    fun withOtherWaysInBackIsTheWayToThem_notChangeServer() {
        show(atPassword.copy(offer = offer(plex = true)))
        focused("email")
        rule.onNodeWithTag("change server").assertDoesNotExist()
        Espresso.pressBack()
        rule.waitForIdle()
        assertEquals(1, backs)
    }

    @Test
    fun selectOnAFieldOpensItForTypingAndNextCarriesOn() {
        show(atPassword)
        focused("email")
        press(Key.DirectionCenter)
        rule.onNodeWithTag("email input").assertIsFocused()
        rule.onNodeWithTag("email input").performTextInput("tv@example.invalid")
        // the keyboard's action key: on to the password, already open for typing
        press(Key.Enter)
        rule.onNodeWithTag("password input").assertIsFocused()
        rule.onNodeWithTag("password input").performTextInput("secret")
        // Done lands on the button
        press(Key.Enter)
        rule.onNodeWithTag("sign in").assertIsFocused()
        assertEquals("tv@example.invalid", email)
        assertEquals("secret", password)
    }

    @Test
    fun thePasswordIsNeverDrawnInTheClear() {
        password = "secret"
        show(atPassword)
        rule.onNodeWithTag("password input").assertTextEquals("••••••")
    }

    @Test
    fun errorsAreHithersPlainWords() {
        show(atPassword.copy(problems = setOf(SignInProblem.EMAIL, SignInProblem.PASSWORD), failure = SignInFailure.WRONG_CREDENTIALS))
        rule.onNodeWithText("Sign in to Seerr").assertIsDisplayed()
        rule.onNodeWithTag("email error").assertTextEquals("Enter an email address.")
        rule.onNodeWithTag("password error").assertTextEquals("Enter a password.")
        rule.onNodeWithTag("sign-in error").assertTextEquals("The email address or password is incorrect.")
    }

    @Test
    fun whileSigningInTheButtonSaysSo_andTheServerStays() {
        show(atPassword.copy(submitting = true))
        rule.onNodeWithText("Signing In…").assertIsDisplayed()
        rule.onNodeWithTag("change server").assertIsNotEnabled()
    }

    // ---- Back -----------------------------------------------------------------------------------------------------

    @Test
    fun backGoesAStepBack_andLeavesHitherFromTheFirst() {
        show(Screen.SignIn(step = SignInStep.ADDRESS))
        Espresso.pressBack()
        rule.waitForIdle()
        assertEquals(1, backs)
        state = atWays
        rule.waitForIdle()
        Espresso.pressBack()
        rule.waitForIdle()
        assertEquals(2, backs)
        state = Screen.SignIn(searched = true)
        rule.waitForIdle()
        rule.runOnUiThread { assertFalse("the first step keeps Back from leaving", rule.activity.onBackPressedDispatcher.hasEnabledCallbacks()) }
    }
}
