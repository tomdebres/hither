import Foundation
import HitherCore
import Observation

/// Where the sign-in is (DECISIONS 417), one step at a time: which server, then a way in that it offers.
enum SignInStep: Equatable {
    /// The servers found on the home network, and Enter an Address.
    case servers
    /// Typing the server's address.
    case address
    /// The ways in the server offers, when there is more than one.
    case ways
    /// Seerr's own email and password.
    case password
}

/// The sign-in's state: the step, what was typed, what is wrong with it, and how the last try went.
struct SignInForm {
    var step = SignInStep.servers
    /// The step the server was named on, for Menu and Change Server to go back to.
    var origin = SignInStep.servers

    /// The servers found on the home network, in the order they answered, so none moves under the remote.
    var found: [FoundServer] = []
    /// The home network is being searched.
    var searching = false
    /// A search has ended since the sign-in opened.
    var searched = false
    /// The address step has been shown: until then, a search that finds nothing goes on to it by itself.
    var beenToAddress = false
    /// The found server picked last, for focus to come back to, and to be marked busy while it is read.
    var picked: String?

    var server = ""
    var email = ""
    var password = ""
    var problems: Set<SignInProblem> = []
    var failure: SignInFailure?
    var submitting = false

    // M8 (Android's `Screen.SignIn`): what the server offers, and the pages in front of the form.
    /// What the server named last offers, once read.
    var offer: ServerOffer?
    /// The server's offer is being read.
    var checking = false
    /// A page in front of the form: Jellyfin's or Emby's, or a code.
    var page: SignInPage?
    /// The way in focus goes to when the ways show again (the one that opened a page), or after a session that ended, the
    /// way back in. The form takes it once.
    var returnTo: SignInWay?
    /// Jellyfin's or Emby's form's fields, apart from Seerr's own.
    var username = ""
    var mediaPassword = ""

    /// The ways in the server offers, in core's order.
    var ways: [SignInWay] { offer.map { signInWays(methods: $0.methods) } ?? [] }
}

/// A page in front of the sign-in form (M8).
enum SignInPage {
    case mediaServer(MediaServerPage)
    case code(CodePage)
}

/// Jellyfin or Emby ([kind]): username and password.
struct MediaServerPage {
    var kind: MediaServerKind
    var usernameMissing = false
    var failure: SignInFailure?
    var submitting = false
}

enum CodeKind: Equatable {
    case plex, quickConnect

    var way: SignInWay { self == .plex ? .plex : .quickConnect }
}

enum CodeState: Equatable {
    /// Asking for a code.
    case starting
    /// The code is on screen; waiting for it to be entered or approved.
    case waiting
    /// It ran out first: a new code is offered.
    case expired
    /// No code could be had (plex.tv unreachable, Quick Connect off): Try Again is offered.
    case failed
}

/// A code to enter or approve elsewhere: Plex's at plex.tv/link, or Jellyfin's Quick Connect. [code] is nil until it
/// has come; [approveAt] is where Jellyfin is for people, when the server says.
struct CodePage {
    var kind: CodeKind
    var code: String?
    var state: CodeState = .starting
    var failure: SignInFailure?
    var approveAt: String?
}

/// Which screen the app is on, as Android's `SessionViewModel` decides it.
@MainActor
@Observable
final class AppModel {
    enum Screen: Equatable {
        /// The stored account is being tried.
        case starting
        case signIn
        case home
        /// A stored account whose server is not answering: Try Again, Sign Out.
        case unavailable
    }

    private(set) var screen: Screen = .starting
    private(set) var session: Session?
    var form = SignInForm()
    /// The address to name on the unavailable screen; and whether it is the CSRF lock-out rather than silence.
    private(set) var unavailableServer: String?
    private(set) var csrfStuck = false
    /// A title a link asked for (the Top Shelf's `hither://title/<type>/<id>`), kept until the home has opened it: a link
    /// that comes while signed out or starting opens once signed in.
    var link: TitleLink?

    let gateway: SessionGateway
    /// The TV's admin account (M5): the app's one, so it outlives a page; it belongs to the family's account and server,
    /// and goes with them (Android's `onAccountGone`, DECISIONS 92).
    let admin: AdminGateway

    /// Reading the named server's offer (M8).
    private var offerTask: Task<Void, Never>?
    /// A code's wait: Cancel, Menu and Hither leaving the front cancel it (M8).
    private var codeTask: Task<Void, Never>?

    init(gateway: SessionGateway? = nil, admin: AdminGateway? = nil) {
        let gateway = gateway ?? SessionGateway()
        self.gateway = gateway
        self.admin = admin ?? AdminGateway(idleMs: Self.adminIdleMs)
        gateway.onLost = { [weak self] failure, server in
            guard let self else { return }
            // The account is gone (its password refused, or a session Hither cannot renew ended): nothing of it stays
            // (Android's `onAccountGone`), the admin with it.
            ReadyLook.forget()
            Task { await self.admin.remove() }
            self.session = nil
            self.form = SignInForm(failure: failure)
            self.screen = .signIn
            // A Plex or Quick Connect session ended: its server is read again at once, so signing in again is a button
            // away (M8).
            if failure == .sessionEnded, let server, !server.isEmpty { self.offerAgain(server) }
        }
    }

    /// Core's 10 idle minutes; a debug build's `HITHER_ADMIN_IDLE_MS` shortens them for a UI test of the idle clock.
    private static var adminIdleMs: Int64 {
        #if DEBUG
        if let ms = ProcessInfo.processInfo.environment["HITHER_ADMIN_IDLE_MS"].flatMap(Int64.init) { return ms }
        #endif
        return AdminGuardKt.ADMIN_IDLE_MS
    }

    func start() async {
        screen = .starting
        #if DEBUG
        if let session = await testSession() { return await signedIn(session) }
        #endif
        apply(await gateway.restore())
    }

    #if DEBUG
    /// A UI test's `HITHER_SIGN_IN` (the server, the email and the password, a line each), signed in by the form's own call.
    /// Only beside `-hither-reset`, so a relaunch starts as it was left.
    private func testSession() async -> Session? {
        guard CommandLine.arguments.contains("-hither-reset"),
              let lines = ProcessInfo.processInfo.environment["HITHER_SIGN_IN"]?.components(separatedBy: "\n"), lines.count == 3
        else { return nil }
        return try? await gateway.signIn(SignInRequest(baseUrl: lines[0], email: lines[1], password: lines[2]))
    }
    #endif

    func tryAgain() async {
        await start()
    }

    private func apply(_ restored: Restored) {
        switch restored {
        case .noAccount:
            screen = .signIn
        case .signedIn(let session):
            self.session = session
            screen = .home
        case .serverUnavailable(let server):
            unavailableServer = server
            csrfStuck = false
            screen = .unavailable
        case .csrfNeedsHttps:
            unavailableServer = gateway.storedServer()
            csrfStuck = true
            screen = .unavailable
        case .rejected(let failure, let server):
            // The account has gone while Hither was away: nothing of it stays, as when it goes under a page (438).
            ReadyLook.forget()
            Task { await admin.remove() }
            form = SignInForm(failure: failure)
            screen = .signIn
            if let server { offerAgain(server) }
        }
    }

    /// Sign In on the email and password: core's form check first (`checkSignIn`), then the server, at the address that
    /// answered, which the form shows (DECISIONS 400).
    func submit() async {
        guard !form.submitting, let offer = form.offer else { return }
        let checked = SignInFormKt.checkSignIn(server: offer.baseUrl, email: form.email, password: form.password)
        form.problems = (checked.second as? Set<SignInProblem>) ?? []
        form.failure = nil
        guard let request = checked.first else { return }
        form.submitting = true
        do {
            await signedIn(try await gateway.signIn(SignInRequest(baseUrl: offer.baseUrl, email: request.email, password: request.password)))
        } catch {
            form.submitting = false
            form.failure = (error as? SignInFailed)?.failure ?? .other
        }
    }

    /// Signed in, by any way: the form's text forgotten, home.
    private func signedIn(_ session: Session) async {
        offerTask?.cancel()
        codeTask?.cancel()
        // A new sign-in: an admin of an account before it is not this one's.
        if admin.kept() != nil { await admin.remove() }
        form = SignInForm()
        self.session = session
        screen = .home
    }

    // MARK: - M8: what the server offers, and the ways in through its media server (Android's `SessionViewModel`)

    /// Looks for servers on the home network, while the step that lists them is on screen: leaving it, or Hither leaving the
    /// front, cancels the caller's task and with it every call still out (DECISIONS 417). The servers found before stay.
    func search() async {
        guard screen == .signIn, form.step == .servers else { return }
        form.searching = true
        for await server in gateway.search() {
            guard !Task.isCancelled else { break }
            if !form.found.contains(where: { $0.baseUrl == server.baseUrl }) { form.found.append(server) }
        }
        // Cancelled: a search begun since may be running, and says so itself.
        guard !Task.isCancelled, screen == .signIn, form.step == .servers else { return }
        form.searching = false
        // Nothing found: on to the address, once. Back from there, whoever went, it stays, and says so.
        if form.found.isEmpty, !form.beenToAddress {
            form.step = .address
            form.beenToAddress = true
        }
        form.searched = true
    }

    /// Select on a found server.
    func pick(_ server: FoundServer) {
        guard !form.checking else { return }
        form.picked = server.baseUrl
        read(server.baseUrl)
    }

    /// Select on Enter an Address.
    func enterAddress() {
        stopReading()
        form.failure = nil
        form.step = .address
        form.beenToAddress = true
    }

    /// The address changed: what was wrong with the last one, and a read still out for it, no longer apply.
    func addressChanged() {
        stopReading()
        form.problems = []
        form.failure = nil
    }

    /// Continue, or the keyboard's own: the typed address's server is found and read.
    func continueWithAddress() {
        guard !form.checking else { return }
        guard ServerAddress.shared.normalise(typed: form.server) != nil else {
            form.problems = [.server]
            form.failure = nil
            return
        }
        form.problems = []
        read(form.server)
    }

    private func stopReading() {
        offerTask?.cancel()
        form.checking = false
    }

    /// Finds the server [address] means and reads what it offers, then goes on to its ways in.
    private func read(_ address: String) {
        guard screen == .signIn else { return }
        offerTask?.cancel()
        form.checking = true
        // A session that ended stays to be read, until the way back in is there.
        if form.failure != .sessionEnded { form.failure = nil }
        offerTask = Task { [gateway] in
            let offer: ServerOffer
            do {
                offer = try await gateway.offer(address)
            } catch {
                guard !Task.isCancelled, screen == .signIn else { return }
                form.checking = false
                form.failure = (error as? SignInFailed)?.failure ?? .other
                return
            }
            guard !Task.isCancelled, screen == .signIn else { return }
            form.checking = false
            arrive(offer)
        }
    }

    /// The server has answered: its ways in, or straight to the only one. After a session that ended (Plex, Quick Connect)
    /// the ways show even when there is one, with the reason and focus on the way back in.
    private func arrive(_ offer: ServerOffer) {
        // What was typed for one server is never sent to another.
        if offer.baseUrl != form.offer?.baseUrl {
            form.password = ""
            form.mediaPassword = ""
        }
        form.offer = offer
        form.origin = form.step == .address ? .address : .servers
        form.problems = []
        form.returnTo = nil
        let ways = form.ways
        if form.failure == .sessionEnded {
            form.returnTo = ways.first
            form.step = .ways
        } else if ways.isEmpty {
            form.failure = .localLoginDisabled
        } else if ways.count == 1 {
            open(ways[0])
        } else {
            form.step = .ways
        }
    }

    /// Select on a way in, or the server's only one.
    func open(_ way: SignInWay) {
        guard screen == .signIn, form.page == nil, let offer = form.offer else { return }
        form.failure = nil
        form.problems = []
        switch way {
        case .email:
            form.step = .password
        case .mediaServer:
            form.page = .mediaServer(MediaServerPage(kind: offer.methods.mediaServer))
        case .plex:
            form.page = .code(CodePage(kind: .plex))
            startCode()
        case .quickConnect:
            form.page = .code(CodePage(kind: .quickConnect, approveAt: offer.approveAt))
            startCode()
        }
    }

    /// Menu, and Change Server: the step before this one. Not while a sign-in is out.
    func back() {
        guard !form.submitting else { return }
        stopReading()
        form.failure = nil
        form.problems = []
        switch form.step {
        case .servers: break
        case .address: form.step = .servers
        case .ways: form.step = form.origin
        case .password:
            if form.ways.count > 1 {
                form.returnTo = .email
                form.step = .ways
            } else {
                form.step = form.origin
            }
        }
    }

    /// The server's address filled in and read, after a session that could not be renewed.
    private func offerAgain(_ baseUrl: String) {
        form.server = baseUrl
        form.step = .address
        form.beenToAddress = true
        read(baseUrl)
    }

    /// Select on Sign In on the Jellyfin or Emby form. A second press while the first is out does nothing. Seerr's own
    /// form asks for the username only: a Jellyfin account may have no password.
    func submitMediaServer() async {
        guard case .mediaServer(var page) = form.page, let offer = form.offer, !page.submitting else { return }
        let username = form.username.trimmingCharacters(in: .whitespacesAndNewlines)
        if username.isEmpty {
            page.usernameMissing = true
            page.failure = nil
            form.page = .mediaServer(page)
            return
        }
        page.usernameMissing = false
        page.failure = nil
        page.submitting = true
        form.page = .mediaServer(page)
        let request = SignInRequest(baseUrl: offer.baseUrl, email: username, password: form.mediaPassword)
        do {
            await signedIn(try await gateway.signInWithMediaServer(request))
        } catch {
            guard screen == .signIn, case .mediaServer(var open) = form.page else { return }
            open.submitting = false
            open.failure = (error as? SignInFailed)?.failure ?? .other
            form.page = .mediaServer(open)
        }
    }

    /// Get a New Code, or Try Again, on a code's page.
    func newCode() {
        guard case .code(let page) = form.page, page.state == .expired || page.state == .failed else { return }
        startCode()
    }

    /// Cancel or Menu on a page: a code's wait is cancelled (nothing more is asked of plex.tv or Seerr) and the page
    /// closes to where it was opened, focus on the way that opened it. Menu on the Jellyfin form while it signs in
    /// waits for the answer.
    func closePage() {
        switch form.page {
        case .code(let page):
            codeTask?.cancel()
            codeTask = nil
            form.page = nil
            form.returnTo = page.kind.way
        case .mediaServer(let page):
            if !page.submitting {
                form.page = nil
                form.returnTo = .mediaServer
            }
        case nil:
            break
        }
    }

    /// Hither has left the front (Home, another app): a code's wait stops with it, so plex.tv is asked only while its
    /// code is on screen (DECISIONS 235). The page closes as Cancel closes it; coming back is a new code.
    func leftFront() {
        guard screen == .signIn, case .code = form.page else { return }
        closePage()
    }

    private func updateCode(_ change: (inout CodePage) -> Void) {
        guard screen == .signIn, case .code(var page) = form.page else { return }
        change(&page)
        form.page = .code(page)
    }

    private func startCode() {
        guard case .code(var page) = form.page, let baseUrl = form.offer?.baseUrl else { return }
        codeTask?.cancel()
        page.code = nil
        page.state = .starting
        page.failure = nil
        form.page = .code(page)
        let kind = page.kind
        codeTask = Task { [gateway] in
            do {
                let code = kind == .plex ? try await gateway.newPlexCode() : try await gateway.newQuickConnectCode(baseUrl)
                try Task.checkCancellation()
                updateCode { $0.code = code.code; $0.state = .waiting }
                let session = kind == .plex
                    ? try await gateway.signInWithPlex(baseUrl, code)
                    : try await gateway.signInWithQuickConnect(baseUrl, code)
                // Signed in and kept, even if Cancel came as the answer did: the account is stored.
                guard screen == .signIn else { return }
                await signedIn(session)
            } catch {
                guard !Task.isCancelled, let failure = (error as? SignInFailed)?.failure else { return }
                switch failure {
                case .codeExpired:
                    updateCode { $0.state = .expired; $0.failure = failure }
                case .plexUnreachable, .quickConnectUnavailable, .unreachable:
                    updateCode { $0.state = .failed; $0.failure = failure }
                default:
                    // Seerr's answer about the account (not imported, switched off, ...): the ways in, with the reason, as a
                    // refused password is, even where this is the only one.
                    guard screen == .signIn, case .code = form.page else { return }
                    form.page = nil
                    form.failure = failure
                    form.returnTo = kind.way
                    form.step = .ways
                }
            }
        }
    }

    /// A link Hither was opened with: only core's exact `hither://title/<movie|tv>/<id>` names a title (`parseTitleLink`);
    /// anything else is ignored.
    func open(_ url: URL) {
        if let title = HomeRowsKt.parseTitleLink(uri: url.absoluteString) { link = title }
    }

    func signOut() async {
        offerTask?.cancel()
        codeTask?.cancel()
        // Nothing of the last account's stays (Android's `ReadyLook.forget`): the requests' snapshot, the count, the
        // titles' names, the pictures and the Top Shelf. Before the servers are told, which may take a while (438).
        ReadyLook.forget()
        // The admin goes with the family's account: each leaves the TV first, then its session on the server.
        async let approver: Void = admin.remove()
        await gateway.signOut()
        await approver
        // And what the page behind drew meanwhile.
        ImageLoader.shared.forget()
        session = nil
        form = SignInForm()
        screen = .signIn
    }
}
