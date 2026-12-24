package com.tomdebres.hither.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tomdebres.hither.core.ServerAddress
import com.tomdebres.hither.data.AccountMethod
import com.tomdebres.hither.core.SignInFailure
import com.tomdebres.hither.core.FoundServer
import com.tomdebres.hither.core.rules.MediaServerKind
import com.tomdebres.hither.core.rules.SignInProblem
import com.tomdebres.hither.core.rules.SignInRequest
import com.tomdebres.hither.core.rules.SignInWay
import com.tomdebres.hither.core.rules.checkSignIn
import com.tomdebres.hither.core.rules.signInWays
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/** Which screen is up. */
sealed interface Screen {
    /** Reading the stored account and asking the server. */
    data object Starting : Screen

    /** Signing in, one step at a time (DECISIONS 417, 418), as tvOS's `SignInForm`. */
    data class SignIn(
        val step: SignInStep = SignInStep.SERVERS,
        /** The step the server was named on, for Back and Change Server to go back to. */
        val origin: SignInStep = SignInStep.SERVERS,
        /** The servers found on the home network, in the order they answered, so none moves under the remote. */
        val found: List<FoundServer> = emptyList(),
        /** The home network is being searched. */
        val searching: Boolean = false,
        /** A search has ended since the sign-in opened. */
        val searched: Boolean = false,
        /** The address step has been shown: until then, a search that finds nothing goes on to it by itself. */
        val beenToAddress: Boolean = false,
        /** Android was asked for the home network ([HomeNetworkAccess]) and the person said no. */
        val refused: Boolean = false,
        /** The found server picked last, for focus to come back to, and to be marked busy while it is read. */
        val picked: String? = null,
        val problems: Set<SignInProblem> = emptySet(),
        val failure: SignInFailure? = null,
        val submitting: Boolean = false,
        /** What the server named last offers (M8), once read. */
        val offer: ServerOffer? = null,
        /** The server's offer is being read. */
        val checking: Boolean = false,
        /** A page in front of the steps (M8): the Jellyfin or Emby form, or a code. */
        val page: SignInPage? = null,
        /** The way in focus goes to when the ways show again: the one that opened a page, or after a session that ended, the way back in. */
        val returnTo: SignInWay? = null,
    ) : Screen {
        /** The ways in the server offers, in core's order. */
        val ways: List<SignInWay> get() = offer?.let { signInWays(it.methods) }.orEmpty()
    }

    /** Signed in: Discover and the pages behind it. */
    data class Home(val session: Session) : Screen {
        /** The name `auth/me` gave, or the email when it gave none. */
        val displayName: String get() = session.user.displayName.ifBlank { session.user.email.orEmpty() }
        val serverTitle: String get() = session.settings.applicationTitle
    }

    /**
     * A stored account whose server is not answering, or ([csrfNeedsHttps]) refuses to sign it in
     * again over http because of its CSRF protection (DECISIONS 70). [server] is its address, to name.
     */
    data class Unavailable(
        val retrying: Boolean = false,
        val csrfNeedsHttps: Boolean = false,
        val server: String? = null,
        /** The stored account's way in, for Sign Out's words. */
        val method: AccountMethod = AccountMethod.LOCAL,
        /** Android was asked for the home network ([HomeNetworkAccess]) and the person said no: why, it may be. */
        val refused: Boolean = false,
    ) : Screen
}

/** Where the sign-in is (DECISIONS 417), one step at a time: which server, then a way in that it offers. */
enum class SignInStep {
    /** The servers found on the home network, and Enter an Address. */
    SERVERS,

    /** Typing the server's address. */
    ADDRESS,

    /** The ways in the server offers, when there is more than one. */
    WAYS,

    /** Seerr's own email and password. */
    PASSWORD,
}

/** A page in front of the sign-in form (M8). */
sealed interface SignInPage {
    /** Jellyfin or Emby ([kind]): username and password. */
    data class MediaServer(
        val kind: MediaServerKind,
        val problems: Set<SignInProblem> = emptySet(),
        val failure: SignInFailure? = null,
        val submitting: Boolean = false,
    ) : SignInPage

    /**
     * A code to enter or approve elsewhere: Plex's at plex.tv/link, or Jellyfin's Quick Connect. [code] is null until
     * it has come; [approveAt] is where Jellyfin is for people, when the server says.
     */
    data class Code(
        val kind: CodeKind,
        val code: String? = null,
        val state: CodeState = CodeState.STARTING,
        val failure: SignInFailure? = null,
        val approveAt: String? = null,
    ) : SignInPage
}

enum class CodeKind(val way: SignInWay) { PLEX(SignInWay.PLEX), QUICK_CONNECT(SignInWay.QUICK_CONNECT) }

enum class CodeState {
    /** Asking for a code. */
    STARTING,

    /** The code is on screen; waiting for it to be entered or approved. */
    WAITING,

    /** It ran out first: a new code is offered. */
    EXPIRED,

    /** No code could be had (plex.tv unreachable, Quick Connect off): Try Again is offered. */
    FAILED,
}

/**
 * Sign-in, the session and sign-out. The form's text lives here so a rotation or a keyboard
 * coming and going cannot lose it; the password is dropped from memory as soon as it has been
 * used.
 */
class SessionViewModel(
    private val gateway: SessionGateway,
    private val network: HomeNetworkAccess = HomeNetworkAccess.Open,
) : ViewModel() {
    var screen: Screen by mutableStateOf(Screen.Starting)
        private set
    var server by mutableStateOf("")
        private set
    var email by mutableStateOf("")
        private set
    var password by mutableStateOf("")
        private set

    /** The Jellyfin or Emby form's fields (M8), apart from Seerr's own. */
    var username by mutableStateOf("")
        private set
    var mediaPassword by mutableStateOf("")
        private set

    /** Reading the named server's offer. */
    private var offerJob: Job? = null

    /** The search's one question about the home network: a search begun again, as the question's own window can make it, waits for the same answer. */
    private var question: Deferred<Boolean>? = null


    /** A code's wait: Cancel and Back cancel it. */
    private var codeJob: Job? = null

    /** The form as it is now changed, while it is the screen. */
    private fun form(change: (Screen.SignIn) -> Screen.SignIn) {
        screen = change(screen as? Screen.SignIn ?: return)
    }

    /** The sign-in from its start. */
    private fun startOver(failure: SignInFailure? = null) {
        question = null
        screen = Screen.SignIn(failure = failure)
    }

    /**
     * Looks for servers on the home network while the step that lists them is on screen: leaving it, or Hither leaving the front,
     * cancels the caller and with it every call still out (DECISIONS 417). The servers found before stay. Android 17 is asked
     * for the home network first; refused, the search is one that found nothing.
     */
    suspend fun search() {
        if ((screen as? Screen.SignIn)?.step != SignInStep.SERVERS) return
        form { it.copy(searching = true) }
        val allowed = network.allowed || (question ?: viewModelScope.async { network.ask() }.also { question = it }).await() || network.allowed
        if (allowed) {
            gateway.search().collect { server ->
                form { form -> if (form.found.any { it.baseUrl == server.baseUrl }) form else form.copy(found = form.found + server) }
            }
        }
        form { form ->
            // Nothing found: on to the address, once. Back from there, whoever went, it stays, and says so.
            val on = form.step == SignInStep.SERVERS && form.found.isEmpty() && !form.beenToAddress
            form.copy(searching = false, searched = true, refused = !allowed, step = if (on) SignInStep.ADDRESS else form.step, beenToAddress = form.beenToAddress || on)
        }
    }

    /** Select on a found server. */
    fun pick(server: FoundServer) {
        if ((screen as? Screen.SignIn)?.checking != false) return
        form { it.copy(picked = server.baseUrl) }
        read(server.baseUrl)
    }

    /** Select on Enter an Address. */
    fun enterAddress() {
        stopReading()
        form { it.copy(step = SignInStep.ADDRESS, beenToAddress = true, failure = null) }
    }

    /** The address changed: what was wrong with the last one, and a read still out for it, no longer apply. */
    fun onServer(text: String) {
        if (text == server) return
        server = text
        stopReading()
        form { it.copy(problems = emptySet(), failure = null) }
    }

    /** Continue, or the keyboard's own: the typed address's server is found and read. */
    fun continueWithAddress() {
        if ((screen as? Screen.SignIn)?.checking != false) return
        if (ServerAddress.normalise(server) == null) {
            form { it.copy(problems = setOf(SignInProblem.SERVER), failure = null) }
            return
        }
        form { it.copy(problems = emptySet()) }
        read(server)
    }

    fun onUsername(text: String) {
        username = text
        val form = screen as? Screen.SignIn ?: return
        val page = form.page as? SignInPage.MediaServer ?: return
        if (SignInProblem.EMAIL in page.problems) screen = form.copy(page = page.copy(problems = page.problems - SignInProblem.EMAIL))
    }

    fun onMediaPassword(text: String) {
        mediaPassword = text
    }

    private fun stopReading() {
        offerJob?.cancel()
        form { it.copy(checking = false) }
    }

    /** Finds the server [address] means and reads what it offers, then goes on to its ways in. */
    private fun read(address: String) {
        offerJob?.cancel()
        // A session that ended stays to be read, until the way back in is there.
        form { it.copy(checking = true, failure = it.failure.takeIf { why -> why == SignInFailure.SESSION_ENDED }) }
        offerJob = viewModelScope.launch {
            val answer = reaching(address, { it.exceptionOrNull()?.let { e -> (e as SignInFailed).failure } == SignInFailure.UNREACHABLE }) {
                try { Result.success(gateway.offer(address)) } catch (e: SignInFailed) { Result.failure(e) }
            }
            val offer = answer.getOrElse { e ->
                val failure = (e as SignInFailed).failure
                form { it.copy(checking = false, failure = failure, refused = !network.allowed) }
                return@launch
            }
            form { arrive(it.copy(checking = false), offer) }
            // A server with one code to give is already asking for it.
            if ((screen as? Screen.SignIn)?.page is SignInPage.Code) startCode()
        }
    }

    /**
     * [call], to a server at [address] (null: not known), with Android 17's leave for the home network asked for: before it where
     * the address is plainly in the home, else after a call that did not get through, as a name can be the home's too. Then, once
     * allowed, [call] again.
     */
    private suspend fun <T> reaching(address: String?, silent: (T) -> Boolean, call: suspend () -> T): T {
        val ahead = !network.allowed && address != null && ServerAddress.isLocalName(address)
        if (ahead) network.ask()
        val answer = call()
        return if (silent(answer) && !ahead && !network.allowed && network.ask()) call() else answer
    }

    /**
     * The server has answered: its ways in, or straight to the only one. After a session that ended (Plex, Quick Connect) the
     * ways show even when there is one, with the reason and focus on the way back in.
     */
    private fun arrive(form: Screen.SignIn, offer: ServerOffer): Screen.SignIn {
        // What was typed for one server is never sent to another.
        if (offer.baseUrl != form.offer?.baseUrl) {
            password = ""
            mediaPassword = ""
        }
        val here = form.copy(
            offer = offer, origin = if (form.step == SignInStep.ADDRESS) SignInStep.ADDRESS else SignInStep.SERVERS, problems = emptySet(), returnTo = null,
        )
        val ways = here.ways
        return when {
            form.failure == SignInFailure.SESSION_ENDED -> here.copy(step = SignInStep.WAYS, returnTo = ways.firstOrNull())
            ways.isEmpty() -> here.copy(failure = SignInFailure.LOCAL_LOGIN_DISABLED)
            ways.size == 1 -> opened(here, ways.single())
            else -> here.copy(step = SignInStep.WAYS)
        }
    }

    /** Select on a way in. */
    fun open(way: SignInWay) {
        val form = screen as? Screen.SignIn ?: return
        if (form.page != null || way !in form.ways) return
        screen = opened(form, way)
        if (way == SignInWay.PLEX || way == SignInWay.QUICK_CONNECT) startCode()
    }

    private fun opened(from: Screen.SignIn, way: SignInWay): Screen.SignIn {
        val form = from.copy(failure = null, problems = emptySet())
        return when (way) {
            SignInWay.EMAIL -> form.copy(step = SignInStep.PASSWORD)
            SignInWay.MEDIA_SERVER -> form.copy(page = SignInPage.MediaServer(form.offer?.methods?.mediaServer ?: MediaServerKind.JELLYFIN))
            SignInWay.PLEX -> form.copy(page = SignInPage.Code(CodeKind.PLEX))
            SignInWay.QUICK_CONNECT -> form.copy(page = SignInPage.Code(CodeKind.QUICK_CONNECT, approveAt = form.offer?.approveAt))
        }
    }

    /** Back, and Change Server: the step before this one. Not while a sign-in is out. */
    fun back() {
        if ((screen as? Screen.SignIn)?.submitting != false) return
        stopReading()
        form { form ->
            val here = form.copy(failure = null, problems = emptySet())
            when (form.step) {
                SignInStep.SERVERS -> here
                SignInStep.ADDRESS -> here.copy(step = SignInStep.SERVERS)
                SignInStep.WAYS -> here.copy(step = form.origin)
                SignInStep.PASSWORD ->
                    if (form.ways.size > 1) here.copy(step = SignInStep.WAYS, returnTo = SignInWay.EMAIL) else here.copy(step = form.origin)
            }
        }
    }

    /** Select on Sign In on the Jellyfin or Emby form. A second press while the first is out does nothing. */
    fun submitMediaServer() {
        val form = screen as? Screen.SignIn ?: return
        val page = form.page as? SignInPage.MediaServer ?: return
        val offer = form.offer ?: return
        if (page.submitting) return
        // Seerr's own form asks for the username only: a Jellyfin account may have no password.
        if (username.isBlank()) {
            screen = form.copy(page = page.copy(problems = setOf(SignInProblem.EMAIL), failure = null))
            return
        }
        val request = SignInRequest(offer.baseUrl, username.trim(), mediaPassword)
        screen = form.copy(page = page.copy(problems = emptySet(), failure = null, submitting = true))
        viewModelScope.launch {
            try {
                signedIn(gateway.signInWithMediaServer(request))
            } catch (e: SignInFailed) {
                val now = screen as? Screen.SignIn ?: return@launch
                val open = now.page as? SignInPage.MediaServer ?: return@launch
                screen = now.copy(page = open.copy(submitting = false, failure = e.failure))
            }
        }
    }

    /** Get a New Code, or Try Again, on a code's page. */
    fun newCode() {
        val page = (screen as? Screen.SignIn)?.page as? SignInPage.Code ?: return
        if (page.state == CodeState.STARTING || page.state == CodeState.WAITING) return
        startCode()
    }

    /**
     * Cancel or Back on a page: a code's wait is cancelled (nothing more is asked of plex.tv or Seerr) and the page
     * closes to the step it was opened from, focus on the way that opened it. Back on the Jellyfin form while it signs in
     * waits for the answer.
     */
    fun closePage() {
        when (val page = (screen as? Screen.SignIn)?.page) {
            is SignInPage.Code -> {
                codeJob?.cancel()
                form { it.copy(page = null, returnTo = page.kind.way) }
            }
            is SignInPage.MediaServer -> if (!page.submitting) form { it.copy(page = null, returnTo = SignInWay.MEDIA_SERVER) }
            null -> Unit
        }
    }

    /**
     * Hither has left the front (Home, another app): a code's wait stops with it, so plex.tv is asked only while its code
     * is on screen (M8, DECISIONS 235). The page closes as Cancel closes it; coming back is a new code.
     */
    fun leftFront() {
        if ((screen as? Screen.SignIn)?.page is SignInPage.Code) closePage()
    }

    private fun updateCode(change: (SignInPage.Code) -> SignInPage.Code) {
        val form = screen as? Screen.SignIn ?: return
        val page = form.page as? SignInPage.Code ?: return
        screen = form.copy(page = change(page))
    }

    private fun startCode() {
        val form = screen as? Screen.SignIn ?: return
        val page = form.page as? SignInPage.Code ?: return
        val baseUrl = form.offer?.baseUrl ?: return
        codeJob?.cancel()
        screen = form.copy(page = page.copy(code = null, state = CodeState.STARTING, failure = null))
        codeJob = viewModelScope.launch {
            try {
                val code = if (page.kind == CodeKind.PLEX) gateway.newPlexCode() else gateway.newQuickConnectCode(baseUrl)
                updateCode { it.copy(code = code.code, state = CodeState.WAITING) }
                val session = if (page.kind == CodeKind.PLEX) gateway.signInWithPlex(baseUrl, code) else gateway.signInWithQuickConnect(baseUrl, code)
                signedIn(session)
            } catch (e: SignInFailed) {
                when (e.failure) {
                    SignInFailure.CODE_EXPIRED -> updateCode { it.copy(state = CodeState.EXPIRED, failure = e.failure) }
                    SignInFailure.PLEX_UNREACHABLE, SignInFailure.QUICK_CONNECT_UNAVAILABLE, SignInFailure.UNREACHABLE ->
                        updateCode { it.copy(state = CodeState.FAILED, failure = e.failure) }
                    // Seerr's answer about the account (not imported, switched off, …): the ways in, with the reason, as a refused
                    // password is, even where this is the only one.
                    else -> form { it.copy(page = null, failure = e.failure, returnTo = page.kind.way, step = SignInStep.WAYS) }
                }
            }
        }
    }

    /** Signed in, by any way: the form's text forgotten, home. */
    private fun signedIn(session: Session) {
        server = ""
        email = ""
        password = ""
        username = ""
        mediaPassword = ""
        screen = home(session)
    }

    fun onEmail(text: String) {
        email = text
        forget(SignInProblem.EMAIL)
    }

    fun onPassword(text: String) {
        password = text
        forget(SignInProblem.PASSWORD)
    }

    private fun forget(problem: SignInProblem) {
        val form = screen as? Screen.SignIn ?: return
        if (problem in form.problems) screen = form.copy(problems = form.problems - problem)
    }

    init {
        restore()
        viewModelScope.launch {
            // The server refused the stored password while a screen was renewing the session:
            // the account is gone, so back to the form with the reason.
            gateway.lost.collect { failure ->
                // A session Hither cannot renew by itself (Plex, Quick Connect) has ended: the form offers its server
                // again, read at once, so signing in again is a button away (M8).
                val was = (screen as? Screen.Home)?.session?.baseUrl
                startOver(failure)
                if (failure == SignInFailure.SESSION_ENDED && !was.isNullOrBlank()) offerAgain(was)
            }
        }
        viewModelScope.launch {
            // A renewal the server's CSRF check refused: the account is kept, and the app says why.
            gateway.stuck.collect { screen = Screen.Unavailable(csrfNeedsHttps = true) }
        }
    }

    private fun restore() {
        viewModelScope.launch {
            val restored = reaching(gateway.storedServer(), { it == Restored.ServerUnavailable }) { gateway.restore() }
            when (restored) {
                Restored.NoAccount -> startOver()
                is Restored.SignedIn -> screen = home(restored.session)
                Restored.ServerUnavailable -> screen = Screen.Unavailable(
                    server = gateway.storedServer(), method = gateway.storedMethod() ?: AccountMethod.LOCAL, refused = !network.allowed,
                )
                Restored.CsrfNeedsHttps -> screen = Screen.Unavailable(csrfNeedsHttps = true)
                is Restored.Rejected -> {
                    startOver(restored.failure)
                    restored.server?.let { offerAgain(it) }
                }
            }
        }
    }

    /** The form with [baseUrl] as its address and read, after a session that could not be renewed. */
    private fun offerAgain(baseUrl: String) {
        server = baseUrl
        form { it.copy(step = SignInStep.ADDRESS, beenToAddress = true) }
        read(baseUrl)
    }

    /** Select on "Sign In" on the email and password. A second press while the first is still out does nothing. */
    fun submit() {
        val form = screen as? Screen.SignIn ?: return
        val offer = form.offer ?: return
        if (form.submitting) return
        // The password goes to the address the form has shown (DECISIONS 400).
        val (request, problems) = checkSignIn(offer.baseUrl, email, password)
        if (request == null) {
            screen = form.copy(problems = problems, failure = null)
            return
        }
        screen = form.copy(problems = emptySet(), failure = null, submitting = true)
        viewModelScope.launch {
            try {
                signedIn(gateway.signIn(request.copy(baseUrl = offer.baseUrl)))
            } catch (e: SignInFailed) {
                form { it.copy(failure = e.failure, submitting = false) }
            }
        }
    }

    fun retry() {
        val current = screen as? Screen.Unavailable ?: return
        if (current.retrying) return
        screen = current.copy(retrying = true)
        restore()
    }

    fun signOut() {
        if (screen is Screen.Starting) return
        screen = Screen.Starting
        viewModelScope.launch {
            gateway.signOut()
            startOver()
        }
    }

    private fun home(session: Session) = Screen.Home(session)

    class Factory(private val gateway: SessionGateway, private val network: HomeNetworkAccess = HomeNetworkAccess.Open) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = SessionViewModel(gateway, network) as T
    }
}
