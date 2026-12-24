package com.tomdebres.hither.session

import com.tomdebres.hither.core.FoundServer
import com.tomdebres.hither.core.SignInFailure
import com.tomdebres.hither.core.model.PublicSettings
import com.tomdebres.hither.core.rules.MediaServerKind
import com.tomdebres.hither.core.rules.SignInMethods
import com.tomdebres.hither.core.rules.SignInProblem
import com.tomdebres.hither.core.rules.SignInRequest
import com.tomdebres.hither.core.rules.SignInWay
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The sign-in's steps (DECISIONS 417, 418): the search of the home network, the way from a server to its ways in, and Back. */
@OptIn(ExperimentalCoroutinesApi::class)
class SignInStepsTest {
    private val dispatcher = StandardTestDispatcher()

    /** A server for each address a test names, answering at once; a search that gives out what the test sends. */
    private class Fake(var restored: Restored = Restored.NoAccount) : SessionGateway {
        val offers = mutableListOf<String>()
        val servers = mutableMapOf<String, SignInMethods>()
        /** What is said for an address no server is at; a test may answer by how often it was asked. */
        var silence: () -> SignInMethods? = { null }
        val signIns = mutableListOf<SignInRequest>()
        var finding = Channel<FoundServer>(Channel.UNLIMITED)
        var searches = 0
        var searchesEnded = 0
        var restores = 0
        var stored: String? = null

        override val lost: Flow<SignInFailure> = emptyFlow()
        override val stuck: Flow<SignInFailure> = emptyFlow()
        override suspend fun restore(): Restored = restored.also { restores++ }
        override suspend fun storedServer() = stored
        override suspend fun signIn(request: SignInRequest): Session {
            signIns += request
            awaitCancellation()
        }
        override suspend fun signOut() = Unit
        override suspend fun offer(typed: String): ServerOffer {
            offers += typed
            val methods = servers[typed] ?: silence() ?: throw SignInFailed(SignInFailure.UNREACHABLE, null)
            return ServerOffer(if ("://" in typed) typed else "http://$typed", "Seerr", methods)
        }
        override suspend fun newPlexCode(): PendingCode = awaitCancellation()
        override fun search(): Flow<FoundServer> = flow {
            searches++
            finding.receiveAsFlow().collect { emit(it) }
        }.onCompletion { searchesEnded++ }
    }

    /** Android 17's question, answered by the test. */
    private class Asked(var answer: Boolean?, override var allowed: Boolean = false) : HomeNetworkAccess {
        var times = 0
        val pending = CompletableDeferred<Boolean>()
        override suspend fun ask(): Boolean {
            times++
            allowed = answer ?: pending.await()
            return allowed
        }
    }

    private val passwordOnly = SignInMethods(true, false, false, false, MediaServerKind.PLEX)
    private val plexToo = SignInMethods(true, true, false, false, MediaServerKind.PLEX)
    private fun found(address: String) = FoundServer(address, PublicSettings(applicationTitle = "Seerr"))
    private val home = "http://192.0.2.10:5055"
    private val other = "http://192.0.2.20:5055"

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val SessionViewModel.form get() = screen as Screen.SignIn

    private fun TestScope.started(gateway: Fake, network: HomeNetworkAccess = HomeNetworkAccess.Open) =
        SessionViewModel(gateway, network).also { advanceUntilIdle() }

    private fun TestScope.typed(gateway: Fake, address: String, network: HomeNetworkAccess = HomeNetworkAccess.Open) = started(gateway, network).also {
        it.enterAddress()
        it.onServer(address)
        it.continueWithAddress()
        advanceUntilIdle()
    }

    // ---- the search ---------------------------------------------------------------------------------------------

    @Test
    fun `servers are listed as they answer - each once - and none moves`() = runTest(dispatcher) {
        val gateway = Fake()
        val vm = started(gateway)
        assertEquals(SignInStep.SERVERS, vm.form.step)
        launch { vm.search() }
        advanceUntilIdle()
        assertTrue(vm.form.searching)
        gateway.finding.send(found(other))
        gateway.finding.send(found(home))
        gateway.finding.send(found(other))
        advanceUntilIdle()
        assertEquals(listOf(other, home), vm.form.found.map { it.baseUrl })
        gateway.finding.close()
        advanceUntilIdle()
        assertFalse(vm.form.searching)
        assertEquals("a server was found: it stays to be picked", SignInStep.SERVERS, vm.form.step)
    }

    @Test
    fun `a search that finds nothing goes on to the address - once - Back stays`() = runTest(dispatcher) {
        val gateway = Fake()
        val vm = started(gateway)
        gateway.finding.close()
        vm.search()
        assertEquals(SignInStep.ADDRESS, vm.form.step)
        vm.back()
        assertEquals(SignInStep.SERVERS, vm.form.step)
        vm.search()
        assertEquals(2, gateway.searches)
        assertEquals("searched again, and it stays", SignInStep.SERVERS, vm.form.step)
        assertFalse(vm.form.searching)
        assertTrue(vm.form.searched)
    }

    @Test
    fun `Enter an Address chosen before the search ended is going on to it - Back stays then too`() = runTest(dispatcher) {
        val gateway = Fake()
        val vm = started(gateway)
        val looking = launch { vm.search() }
        runCurrent()
        vm.enterAddress()
        looking.cancel()
        runCurrent()
        vm.back()
        gateway.finding.close()
        vm.search()
        assertEquals(SignInStep.SERVERS, vm.form.step)
        assertTrue(vm.form.searched)
    }

    @Test
    fun `an ended session's address counts as been to - Back stays`() = runTest(dispatcher) {
        val gateway = Fake(Restored.Rejected(SignInFailure.SESSION_ENDED, home))
        val vm = started(gateway)
        assertEquals("its server does not answer", SignInStep.ADDRESS, vm.form.step)
        vm.back()
        gateway.finding.close()
        vm.search()
        assertEquals(SignInStep.SERVERS, vm.form.step)
    }

    @Test
    fun `leaving the step ends the search - and none runs on another step`() = runTest(dispatcher) {
        val gateway = Fake()
        val vm = started(gateway)
        val search = launch { vm.search() }
        advanceUntilIdle()
        vm.enterAddress()
        search.cancel()
        advanceUntilIdle()
        assertEquals(1, gateway.searchesEnded)
        vm.search()
        assertEquals("not on the address", 1, gateway.searches)
    }

    @Test
    fun `an address is typed while the search still runs`() = runTest(dispatcher) {
        val gateway = Fake().apply { servers["seerr.test"] = passwordOnly }
        val vm = started(gateway)
        val search = launch { vm.search() }
        advanceUntilIdle()
        vm.enterAddress()
        vm.onServer("seerr.test")
        vm.continueWithAddress()
        advanceUntilIdle()
        assertEquals(SignInStep.PASSWORD, vm.form.step)
        // The search ending with nothing moves nobody.
        gateway.finding.close()
        advanceUntilIdle()
        assertEquals(SignInStep.PASSWORD, vm.form.step)
        search.cancel()
    }

    @Test
    fun `a found server is never signed in to by itself`() = runTest(dispatcher) {
        val gateway = Fake().apply { servers[home] = passwordOnly }
        val vm = started(gateway)
        gateway.finding.send(found(home))
        gateway.finding.close()
        vm.search()
        advanceUntilIdle()
        assertTrue(gateway.offers.isEmpty())
        assertTrue(gateway.signIns.isEmpty())
        assertEquals(SignInStep.SERVERS, vm.form.step)
    }

    // ---- Android 17's leave for the home network ---------------------------------------------------------------

    @Test
    fun `the home network is asked for once - at the search - and nothing is called before the answer`() = runTest(dispatcher) {
        val gateway = Fake()
        val network = Asked(answer = null)
        val vm = started(gateway, network)
        assertEquals("not at the start", 0, network.times)
        val first = launch { vm.search() }
        advanceUntilIdle()
        assertEquals(1, network.times)
        assertEquals(0, gateway.searches)
        // The question's own window takes the front: the search ends, and begins again as it goes.
        first.cancel()
        advanceUntilIdle()
        launch { vm.search() }
        advanceUntilIdle()
        assertEquals("the same question", 1, network.times)
        gateway.finding.send(found(home))
        gateway.finding.close()
        network.pending.complete(true)
        advanceUntilIdle()
        assertEquals(1, gateway.searches)
        assertEquals(listOf(home), vm.form.found.map { it.baseUrl })
        assertFalse(vm.form.refused)
    }

    @Test
    fun `refused - no search - on to typing the address - which works`() = runTest(dispatcher) {
        val gateway = Fake().apply { servers["seerr.test"] = passwordOnly }
        val network = Asked(answer = false)
        val vm = started(gateway, network)
        vm.search()
        assertEquals(0, gateway.searches)
        assertTrue(vm.form.refused)
        assertEquals(SignInStep.ADDRESS, vm.form.step)
        vm.onServer("seerr.test")
        vm.continueWithAddress()
        advanceUntilIdle()
        assertEquals(SignInStep.PASSWORD, vm.form.step)
        assertEquals("a server that answers asks for nothing", 1, network.times)
    }

    @Test
    fun `a typed home address asks before it is called`() = runTest(dispatcher) {
        val network = Asked(answer = true)
        val gateway = Fake().apply { silence = { if (network.allowed) passwordOnly else null } }
        val vm = typed(gateway, "192.168.1.10", network)
        assertEquals(1, network.times)
        assertEquals("called once: allowed by then", listOf("192.168.1.10"), gateway.offers)
        assertEquals(SignInStep.PASSWORD, vm.form.step)
    }

    @Test
    fun `a name that turns out to be in the home asks after no answer - and is called again`() = runTest(dispatcher) {
        val network = Asked(answer = true)
        val gateway = Fake().apply { silence = { if (network.allowed) passwordOnly else null } }
        val vm = typed(gateway, "requests.example.test", network)
        assertEquals(1, network.times)
        assertEquals(2, gateway.offers.size)
        assertEquals(SignInStep.PASSWORD, vm.form.step)
        assertNull(vm.form.failure)
    }

    @Test
    fun `refused - a server that does not answer says the home network may be why`() = runTest(dispatcher) {
        val network = Asked(answer = false)
        val vm = typed(Fake(), "192.168.1.10", network)
        assertEquals(SignInFailure.UNREACHABLE, vm.form.failure)
        assertTrue(vm.form.refused)
        assertEquals("asked once for the one try", 1, network.times)
    }

    @Test
    fun `an account kept from before the update - at home - asks at the start and signs in`() = runTest(dispatcher) {
        val network = Asked(answer = true)
        val gateway = Fake(Restored.ServerUnavailable).apply { stored = home.replace("192.0.2", "192.168.1") }
        started(gateway, network)
        assertEquals(1, network.times)
        assertEquals("asked before the call, which is then made once", 1, gateway.restores)
    }

    @Test
    fun `an account whose server has a name - asks when it does not answer - then tries again`() = runTest(dispatcher) {
        val network = Asked(answer = true)
        val gateway = Fake(Restored.ServerUnavailable).apply { stored = "https://requests.example.test" }
        started(gateway, network)
        assertEquals(1, network.times)
        assertEquals(2, gateway.restores)
    }

    @Test
    fun `an account whose server answers is never asked`() = runTest(dispatcher) {
        val network = Asked(answer = true)
        val gateway = Fake(Restored.Rejected(SignInFailure.WRONG_CREDENTIALS)).apply { stored = "https://requests.example.test" }
        started(gateway, network)
        assertEquals(0, network.times)
        assertEquals(1, gateway.restores)
    }

    @Test
    fun `an account whose server does not answer - refused - says so`() = runTest(dispatcher) {
        val gateway = Fake(Restored.ServerUnavailable).apply { stored = home }
        val vm = started(gateway, Asked(answer = false))
        assertTrue((vm.screen as Screen.Unavailable).refused)
        assertFalse((started(gateway).screen as Screen.Unavailable).refused)
    }

    // ---- from a server to its ways in ---------------------------------------------------------------------------

    @Test
    fun `one way in goes straight to it - Plex is not there to press`() = runTest(dispatcher) {
        val gateway = Fake().apply { servers["seerr.test"] = passwordOnly }
        val vm = typed(gateway, "seerr.test")
        assertEquals(SignInStep.PASSWORD, vm.form.step)
        vm.open(SignInWay.PLEX)
        assertNull(vm.form.page)
        vm.back()
        assertEquals("Back, to where it was typed", SignInStep.ADDRESS, vm.form.step)
        assertEquals("seerr.test", vm.server)
    }

    @Test
    fun `Plex alone asks for its code at once - Back shows the way in`() = runTest(dispatcher) {
        val gateway = Fake().apply { servers["seerr.test"] = SignInMethods(false, true, false, false, MediaServerKind.PLEX) }
        val vm = typed(gateway, "seerr.test")
        assertEquals(SignInPage.Code(CodeKind.PLEX), vm.form.page)
        vm.closePage()
        assertNull(vm.form.page)
        assertEquals(SignInStep.ADDRESS, vm.form.step)
    }

    @Test
    fun `a server with no way in says so and stays where it was named`() = runTest(dispatcher) {
        val gateway = Fake().apply { servers["seerr.test"] = SignInMethods(false, false, false, false, MediaServerKind.PLEX) }
        val vm = typed(gateway, "seerr.test")
        assertEquals(SignInFailure.LOCAL_LOGIN_DISABLED, vm.form.failure)
        assertEquals(SignInStep.ADDRESS, vm.form.step)
    }

    @Test
    fun `two ways in are both there - Back from the email comes back to it`() = runTest(dispatcher) {
        val gateway = Fake().apply { servers[home] = plexToo }
        val vm = started(gateway)
        gateway.finding.send(found(home))
        gateway.finding.close()
        vm.search()
        vm.pick(vm.form.found.single())
        assertEquals(home, vm.form.picked)
        advanceUntilIdle()
        assertEquals(SignInStep.WAYS, vm.form.step)
        assertEquals(listOf(SignInWay.PLEX, SignInWay.EMAIL), vm.form.ways)
        vm.open(SignInWay.EMAIL)
        assertEquals(SignInStep.PASSWORD, vm.form.step)
        vm.back()
        assertEquals(SignInStep.WAYS, vm.form.step)
        assertEquals(SignInWay.EMAIL, vm.form.returnTo)
        vm.back()
        assertEquals("the server was picked, not typed", SignInStep.SERVERS, vm.form.step)
        assertEquals(home, vm.form.picked)
    }

    @Test
    fun `a password typed for one server is gone when another is named - and stays for the same one`() = runTest(dispatcher) {
        val gateway = Fake().apply { servers["one.test"] = passwordOnly; servers["two.test"] = passwordOnly }
        val vm = typed(gateway, "one.test")
        vm.onEmail("tv@example.invalid")
        vm.onPassword("secret")
        vm.back()
        vm.continueWithAddress()
        advanceUntilIdle()
        assertEquals("the same server", "secret", vm.password)
        vm.back()
        vm.onServer("two.test")
        vm.continueWithAddress()
        advanceUntilIdle()
        assertEquals("", vm.password)
        assertEquals("the email may well be the same", "tv@example.invalid", vm.email)
    }

    @Test
    fun `Back does nothing while a sign-in is out`() = runTest(dispatcher) {
        val gateway = Fake().apply { servers["seerr.test"] = passwordOnly }
        val vm = typed(gateway, "seerr.test")
        vm.onEmail("tv@example.invalid")
        vm.onPassword("secret")
        vm.submit()
        vm.back()
        assertEquals(SignInStep.PASSWORD, vm.form.step)
        assertTrue(vm.form.submitting)
    }

    @Test
    fun `Back takes what was wrong with it`() = runTest(dispatcher) {
        val gateway = Fake().apply { servers["seerr.test"] = passwordOnly }
        val vm = typed(gateway, "seerr.test")
        vm.submit()
        assertEquals(setOf(SignInProblem.EMAIL, SignInProblem.PASSWORD), vm.form.problems)
        vm.back()
        assertEquals(emptySet<SignInProblem>(), vm.form.problems)
    }
}
