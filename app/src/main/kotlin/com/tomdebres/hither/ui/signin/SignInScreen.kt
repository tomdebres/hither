package com.tomdebres.hither.ui.signin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.tomdebres.hither.R
import com.tomdebres.hither.core.FoundServer
import com.tomdebres.hither.core.ServerAddress
import com.tomdebres.hither.core.SignInFailure
import com.tomdebres.hither.core.rules.MediaServerKind
import com.tomdebres.hither.core.rules.SignInProblem
import com.tomdebres.hither.core.rules.SignInWay
import com.tomdebres.hither.session.Screen
import com.tomdebres.hither.session.ServerOffer
import com.tomdebres.hither.session.SignInStep
import com.tomdebres.hither.ui.components.EntryField
import com.tomdebres.hither.ui.components.EntryLift
import com.tomdebres.hither.ui.components.FocusOnArrival
import com.tomdebres.hither.ui.components.HitherIcons
import com.tomdebres.hither.ui.components.liftAboveKeyboard
import com.tomdebres.hither.ui.components.rememberEntryFieldState
import com.tomdebres.hither.ui.components.rememberEntryLift
import com.tomdebres.hither.ui.theme.EntryColumn
import com.tomdebres.hither.ui.theme.EntryNote
import com.tomdebres.hither.ui.theme.EntryProblem
import com.tomdebres.hither.ui.theme.EntryRow
import com.tomdebres.hither.ui.theme.HitherType
import com.tomdebres.hither.ui.theme.Metrics
import com.tomdebres.hither.ui.theme.Page
import com.tomdebres.hither.ui.theme.PageKind
import com.tomdebres.hither.ui.theme.PlainButton
import com.tomdebres.hither.ui.theme.ProminentButton
import com.tomdebres.hither.ui.theme.Spinner
import com.tomdebres.hither.ui.theme.Tokens

/** What the sign-in's steps ask for, each a call of `SessionViewModel`'s of the same name. */
@Stable
class SignInSteps(
    /** Runs while the servers' step is on screen and Hither in front. */
    val search: suspend () -> Unit = {},
    val pick: (FoundServer) -> Unit = {},
    val enterAddress: () -> Unit = {},
    val continueWithAddress: () -> Unit = {},
    val open: (SignInWay) -> Unit = {},
    val back: () -> Unit = {},
)

/**
 * Signing in, one step at a time (DECISIONS 417, 418, Tom's pick; tvOS's `SignInSteps`): which server ([ServersStep], or
 * [AddressStep] to type it), then its ways in ([WaysStep]), then for Seerr's own account the email and password
 * ([PasswordStep]). A server with one way in goes straight to it. Each is an [EntryColumn]: Hither's mark, a heading, a line
 * of help. Back goes a step back, and leaves Hither from the first. Errors are plain sentences in red words under what they
 * are about.
 */
@Composable
fun SignInScreen(
    state: Screen.SignIn,
    server: String,
    email: String,
    password: String,
    onServer: (String) -> Unit,
    onEmail: (String) -> Unit,
    onPassword: (String) -> Unit,
    onSubmit: () -> Unit,
    steps: SignInSteps = remember { SignInSteps() },
) {
    val lift = rememberEntryLift()
    BackHandler(enabled = state.step != SignInStep.SERVERS) { steps.back() }
    Page(PageKind.Screen, modifier = Modifier.liftAboveKeyboard(lift), bleed = true) {
        when (state.step) {
            SignInStep.SERVERS -> ServersStep(state, steps, lift)
            SignInStep.ADDRESS -> AddressStep(state, server, onServer, steps, lift)
            SignInStep.WAYS -> WaysStep(state, steps, lift)
            SignInStep.PASSWORD -> PasswordStep(state, email, password, onEmail, onPassword, onSubmit, steps, lift)
        }
    }
}

/** An [EntryColumn] where the sign-in's stand. */
@Composable
private fun StepColumn(
    title: String,
    detail: String?,
    lift: EntryLift,
    detailTag: String = "heading detail",
    fields: @Composable ColumnScope.() -> Unit,
    action: @Composable ColumnScope.() -> Unit,
) = EntryColumn(title = title, lift = lift, top = Metrics.TopMargin + Metrics.EntryTop, detail = detail, detailTag = detailTag, fields = fields, action = action)

/**
 * Which server: those on the home network, each a row with its name and address as it answers, and Enter an Address, always
 * there. The rows' place is held while it looks, so nothing moves when the first one comes; focus goes to that one only if it
 * is still where the screen put it.
 */
@Composable
private fun ServersStep(state: Screen.SignIn, steps: SignInSteps, lift: EntryLift) {
    val address = remember { FocusRequester() }
    val first = remember { FocusRequester() }
    var onAddress by remember { mutableStateOf(false) }
    // The server picked last, else the first one found: the row focus comes to.
    val wanted = remember(state.found.isEmpty()) { (state.found.firstOrNull { it.baseUrl == state.picked } ?: state.found.firstOrNull())?.baseUrl }
    val arrivedEmpty = remember { state.found.isEmpty() }

    FocusOnArrival(if (arrivedEmpty) address else first)
    LaunchedEffect(state.found.isEmpty()) {
        if (state.found.isNotEmpty() && arrivedEmpty && onAddress) first.requestFocus()
    }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(steps, owner) { owner.repeatOnLifecycle(Lifecycle.State.STARTED) { steps.search() } }

    StepColumn(
        title = stringResource(R.string.choose_server),
        detail = stringResource(R.string.choose_server_detail),
        lift = lift,
        fields = {
            BasicText(
                stringResource(R.string.on_your_network),
                style = HitherType.Caption.copy(color = Tokens.TextSecondary, fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(horizontal = Metrics.EntryFieldInset).semantics { heading() }.testTag("on your network"),
            )
            if (state.found.isEmpty()) NobodyYet(state)
            state.found.forEach { found ->
                key(found.baseUrl) {
                    EntryRow(
                        icon = HitherIcons.Server,
                        title = found.settings.applicationTitle,
                        value = ServerAddress.brief(found.baseUrl),
                        busy = state.checking && state.picked == found.baseUrl,
                        onClick = { steps.pick(found) },
                        modifier = (if (found.baseUrl == wanted) Modifier.focusRequester(first) else Modifier).testTag("server ${found.baseUrl}"),
                    )
                }
            }
            Spacer(Modifier.height(0.dp))
            EntryRow(
                icon = HitherIcons.Pencil,
                title = stringResource(R.string.enter_address),
                onClick = steps.enterAddress,
                modifier = Modifier.focusRequester(address).onFocusChanged { onAddress = it.hasFocus }.testTag("enter address"),
            )
        },
    ) {
        Trouble(state)
        PhoneHint()
    }
}

/** In a found server's place: that Hither is looking, that there is none, or that Android will not let it look. */
@Composable
private fun NobodyYet(state: Screen.SignIn) {
    val looking = !state.searched || state.searching
    Row(
        Modifier.fillMaxWidth().heightIn(min = Metrics.EntryField).padding(horizontal = Metrics.EntryFieldInset),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (looking) Spinner(Modifier.size(18.dp))
        BasicText(
            stringResource(if (looking) R.string.searching_network else if (state.refused) R.string.network_refused else R.string.no_server_found),
            style = HitherType.Body.copy(color = Tokens.TextSecondary),
            modifier = Modifier.testTag("search"),
        )
    }
}

/**
 * The server's address typed: what one looks like and who to ask for it, the field, Continue. The keyboard's own Next goes on
 * by itself. It works whatever the search did: nothing here waits for it.
 */
@Composable
private fun AddressStep(state: Screen.SignIn, server: String, onServer: (String) -> Unit, steps: SignInSteps, lift: EntryLift) {
    val field = rememberEntryFieldState()
    FocusOnArrival(field.focus)
    val ask = stringResource(R.string.address_ask)
    val none = when {
        !state.searched || state.found.isNotEmpty() -> null
        state.refused -> stringResource(R.string.network_refused)
        else -> stringResource(R.string.no_server_found)
    }
    StepColumn(
        title = stringResource(R.string.address_heading),
        detail = if (none != null) "$none\n$ask" else ask,
        lift = lift,
        fields = {
            EntryField(
                value = server,
                onValueChange = onServer,
                placeholder = stringResource(R.string.field_server),
                modifier = Modifier.fillMaxWidth(),
                state = field,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go,
                tag = "server",
                error = if (SignInProblem.SERVER in state.problems) stringResource(R.string.error_server) else null,
                note = stringResource(R.string.address_example),
                onImeAction = steps.continueWithAddress,
            )
        },
    ) {
        ProminentButton(
            text = stringResource(if (state.checking) R.string.sign_in_checking else R.string.continue_on),
            onClick = steps.continueWithAddress,
            centred = true,
            modifier = Modifier.fillMaxWidth().testTag("continue"),
        )
        Trouble(state)
        Spacer(Modifier.height(4.dp))
        PhoneHint()
    }
}

/** The ways in the server offers (core's `signInWays`): those with a code first, email and password a row as large beside them; then Change Server. */
@Composable
private fun WaysStep(state: Screen.SignIn, steps: SignInSteps, lift: EntryLift) {
    val first = remember { FocusRequester() }
    val wanted = remember(state.ways, state.returnTo) { state.returnTo?.takeIf { it in state.ways } ?: state.ways.firstOrNull() }
    if (wanted != null) FocusOnArrival(first)
    StepColumn(
        title = stringResource(R.string.sign_in_heading_server, state.offer?.title.orEmpty()),
        detail = state.offer?.address(),
        detailTag = "found",
        lift = lift,
        fields = {
            state.ways.forEach { way ->
                key(way) {
                    val modifier = if (way == wanted) Modifier.focusRequester(first) else Modifier
                    val open = { steps.open(way) }
                    val code = stringResource(R.string.with_code)
                    val typed = stringResource(R.string.with_password)
                    when (way) {
                        SignInWay.PLEX -> EntryRow(HitherIcons.Phone, stringResource(R.string.use_plex), open, modifier.testTag("plex"), code)
                        SignInWay.QUICK_CONNECT -> EntryRow(HitherIcons.Hash, stringResource(R.string.use_quick_connect), open, modifier.testTag("quick connect"), code)
                        SignInWay.MEDIA_SERVER -> EntryRow(
                            HitherIcons.User, stringResource(R.string.use_media_server, state.offer?.methods?.mediaServer?.title.orEmpty()), open,
                            modifier.testTag("media server"), typed,
                        )
                        SignInWay.EMAIL -> EntryRow(HitherIcons.Mail, stringResource(R.string.use_seerr), open, modifier.testTag("use email"), typed)
                    }
                }
            }
        },
    ) {
        Trouble(state)
        ChangeServer(state, steps)
    }
}

/**
 * Seerr's own account: Email Address and Password, then Sign In, the screen's one prominent button. Select on a field opens the
 * keyboard, whose Next carries on to the following field and whose Done lands on Sign In. Where it is the server's only way in,
 * Change Server is under it, as there are no ways to go back to.
 */
@Composable
private fun PasswordStep(
    state: Screen.SignIn, email: String, password: String, onEmail: (String) -> Unit, onPassword: (String) -> Unit, onSubmit: () -> Unit, steps: SignInSteps,
    lift: EntryLift,
) {
    val emailField = rememberEntryFieldState()
    val passwordField = rememberEntryFieldState()
    val button = remember { FocusRequester() }
    FocusOnArrival(emailField.focus)
    StepColumn(
        title = stringResource(R.string.sign_in_heading_server, state.offer?.title.orEmpty()),
        detail = state.offer?.address(),
        detailTag = "found",
        lift = lift,
        fields = {
            EntryField(
                value = email,
                onValueChange = onEmail,
                placeholder = stringResource(R.string.field_email),
                modifier = Modifier.fillMaxWidth(),
                state = emailField,
                keyboardType = KeyboardType.Email,
                enabled = !state.submitting,
                tag = "email",
                error = if (SignInProblem.EMAIL in state.problems) stringResource(R.string.error_email) else null,
                onImeAction = { passwordField.focus.requestFocus(); passwordField.edit() },
            )
            EntryField(
                value = password,
                onValueChange = onPassword,
                placeholder = stringResource(R.string.field_password),
                modifier = Modifier.fillMaxWidth(),
                state = passwordField,
                imeAction = ImeAction.Done,
                password = true,
                enabled = !state.submitting,
                tag = "password",
                error = if (SignInProblem.PASSWORD in state.problems) stringResource(R.string.error_password) else null,
                onImeAction = { button.requestFocus() },
            )
        },
    ) {
        ProminentButton(
            text = stringResource(if (state.submitting) R.string.signing_in else R.string.sign_in),
            onClick = onSubmit,
            centred = true,
            modifier = Modifier.fillMaxWidth().focusRequester(button).testTag("sign in"),
        )
        Trouble(state)
        if (state.ways.size == 1) ChangeServer(state, steps)
    }
}

@Composable
private fun ColumnScope.ChangeServer(state: Screen.SignIn, steps: SignInSteps) {
    PlainButton(
        text = stringResource(R.string.change_server),
        onClick = steps.back,
        enabled = !state.submitting,
        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).testTag("change server"),
    )
}

/** What went wrong with the last try, under what was pressed. */
@Composable
private fun Trouble(state: Screen.SignIn) {
    val failure = state.failure ?: return
    val methods = state.offer?.methods
    // Android 17 kept from the home network looks like a server that is off: say which it may be (DECISIONS 418).
    val said = if (state.refused && failure == SignInFailure.UNREACHABLE) stringResource(R.string.error_network_refused) else failure.message(methods?.mediaServer)
    // Seerr's own password refused, where the server takes its media server's accounts too: those often have none in Seerr, and
    // Plex's password is easily typed here instead (DECISIONS 419).
    val other = methods?.takeIf { failure == SignInFailure.WRONG_CREDENTIALS && state.step == SignInStep.PASSWORD && it.anyMediaServer }
    EntryProblem(if (other == null) said else said + "\n" + stringResource(R.string.error_other_account, other.mediaServer.title), "sign-in error")
}

/** That a phone can do the typing: the Google TV app is a remote with a keyboard for any Android TV; a Fire TV has none of it. */
@Composable
private fun ColumnScope.PhoneHint() {
    val context = LocalContext.current
    if (remember(context) { context.packageManager.hasSystemFeature("amazon.hardware.fire_tv") }) return
    Row(
        Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp).semantics(mergeDescendants = true) { }.testTag("phone hint"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(HitherIcons.Phone, contentDescription = null, modifier = Modifier.size(18.dp), colorFilter = ColorFilter.tint(Tokens.TextSecondary))
        BasicText(stringResource(R.string.phone_hint), style = HitherType.Body.copy(color = Tokens.TextSecondary))
    }
}

/** Where a password will go, as a person writes it, and whether it goes in the clear (DECISIONS 400). */
@Composable
internal fun ServerOffer.address(): String {
    val address = ServerAddress.brief(baseUrl)
    return if (ServerAddress.isUnencrypted(baseUrl)) stringResource(R.string.not_encrypted, address) else address
}

/** The words for a failure that is about the server's address (core's `isAboutTheAddress`). */
internal fun SignInFailure.addressWords(): Int = when (this) {
    SignInFailure.NOT_SEERR -> R.string.error_not_seerr
    SignInFailure.WEB_LOGIN -> R.string.error_web_login
    SignInFailure.BAD_CERTIFICATE -> R.string.error_certificate
    SignInFailure.NEEDS_HTTPS -> R.string.error_needs_https
    SignInFailure.ONLY_HTTP -> R.string.error_only_http
    SignInFailure.HTTP_BLOCKED -> R.string.error_http_blocked
    else -> R.string.error_unreachable
}

/** The form's words for a failure; [server] names the media server in those about it. */
@Composable
internal fun SignInFailure.message(server: MediaServerKind?): String {
    val name = server?.title?.takeIf { it.isNotEmpty() } ?: "media server"
    return when (this) {
        SignInFailure.WRONG_CREDENTIALS -> stringResource(R.string.error_credentials)
        SignInFailure.LOCAL_LOGIN_DISABLED -> stringResource(R.string.error_local_login_off)
        SignInFailure.UNREACHABLE, SignInFailure.NOT_SEERR, SignInFailure.WEB_LOGIN, SignInFailure.BAD_CERTIFICATE, SignInFailure.NEEDS_HTTPS,
        SignInFailure.ONLY_HTTP, SignInFailure.HTTP_BLOCKED -> stringResource(addressWords())
        SignInFailure.CSRF_NEEDS_HTTPS -> stringResource(R.string.error_csrf)
        SignInFailure.OTHER -> stringResource(R.string.error_sign_in)
        SignInFailure.NOT_IMPORTED ->
            if (server == MediaServerKind.PLEX) stringResource(R.string.error_not_imported_plex) else stringResource(R.string.error_not_imported, name)
        SignInFailure.METHOD_OFF -> stringResource(R.string.error_method_off, name)
        SignInFailure.MEDIA_SERVER_UNREACHABLE -> stringResource(R.string.error_media_server_unreachable, name)
        SignInFailure.CODE_EXPIRED -> stringResource(if (server == MediaServerKind.PLEX) R.string.plex_expired else R.string.quick_connect_expired)
        SignInFailure.PLEX_UNREACHABLE -> stringResource(R.string.plex_unreachable)
        SignInFailure.QUICK_CONNECT_UNAVAILABLE -> stringResource(R.string.quick_connect_unavailable)
        SignInFailure.SESSION_ENDED -> stringResource(R.string.error_session_ended)
    }
}
