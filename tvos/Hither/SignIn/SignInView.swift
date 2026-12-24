import HitherCore
import SwiftUI

/// Signing in, one step at a time (DECISIONS 417, Tom's pick), or a page in front of it (M8): Jellyfin's or Emby's form
/// (`MediaServerSignInView`), or a code to enter elsewhere (`CodeSignInView`: Plex's link code, Jellyfin's Quick Connect).
struct SignInView: View {
    @Bindable var model: AppModel

    var body: some View {
        switch model.form.page {
        case .mediaServer(let page):
            MediaServerSignInView(model: model, page: page)
        case .code(let page):
            CodeSignInView(model: model, page: page)
        case nil:
            SignInSteps(model: model)
        }
    }
}

/// The steps: which server (`ServersStep`, or `AddressStep` to type it), then its ways in (`WaysStep`), then for Seerr's own
/// account the email and password (`PasswordStep`). A server with one way in goes straight to it. Each is an `EntryColumn`,
/// as tvOS's own sign-in screens are: Hither's mark, a heading, a line of help. Menu goes a step back, and leaves Hither
/// from the first. Errors are Seerr's own sentences in red words under what they are about.
private struct SignInSteps: View {
    @Bindable var model: AppModel

    var body: some View {
        PageScaffold(.screen, id: "page Sign In") {
            Group {
                switch model.form.step {
                case .servers: ServersStep(model: model)
                case .address: AddressStep(model: model)
                case .ways: WaysStep(model: model)
                case .password: PasswordStep(model: model)
                }
            }
            .padding(.top, Metrics.entryTop)
        }
        .onExitCommand(perform: model.form.step == .servers ? nil : { model.back() })
    }
}

/// What went wrong with the last try, under what was pressed.
private struct SignInTrouble: View {
    let form: SignInForm

    var body: some View {
        if let failure = form.failure {
            EntryProblem(text: words(failure), id: "sign-in error")
        }
    }

    /// Seerr's own password refused, where the server takes its media server's accounts too: those often have none in Seerr,
    /// and Plex's password is easily typed here instead (DECISIONS 419).
    private func words(_ failure: SignInFailure) -> String {
        let said = Words.signInFailure(failure, server: form.offer?.methods.mediaServer)
        guard failure == .wrongCredentials, form.step == .password, let methods = form.offer?.methods, methods.anyMediaServer else { return said }
        return said + "\n" + Words.errorOtherAccount(methods.mediaServer.title)
    }
}

/// That a phone can do the typing: tvOS offers it to an iPhone nearby as its keyboard opens, and Hither has no say in it.
private struct PhoneHint: View {
    var body: some View {
        HStack(spacing: 20) {
            Image(systemName: "iphone").foregroundStyle(Tokens.accentText)
            Text(Words.phoneHint).foregroundStyle(Tokens.quiet)
        }
        .font(.body)
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("phone hint")
    }
}

/// Which server: those on the home network, each a row with its name and address as it answers, and Enter an Address, always
/// there. The search runs while this is on screen and Hither in front. The rows' place is held while it looks, so nothing
/// moves when the first one comes; focus goes to that one only if it is still where the screen put it.
private struct ServersStep: View {
    let model: AppModel
    @Environment(\.scenePhase) private var scenePhase
    @FocusState private var focus: Field?

    private enum Field: Hashable {
        case server(String)
        case address
    }

    /// The server picked last, else the first one found, else Enter an Address.
    private var first: Field {
        let form = model.form
        return (form.found.first { $0.baseUrl == form.picked } ?? form.found.first).map { .server($0.baseUrl) } ?? .address
    }

    var body: some View {
        let form = model.form
        EntryColumn(title: Words.chooseServer, detail: Words.chooseServerDetail, clearer: true) {
            VStack(alignment: .leading, spacing: 20) {
                Text(Words.onYourNetwork)
                    .font(.caption.bold())
                    .foregroundStyle(Tokens.quiet)
                    .padding(.leading, Metrics.entryFieldInset)
                    .accessibilityAddTraits(.isHeader)
                if form.found.isEmpty { nobodyYet }
                ForEach(form.found, id: \.baseUrl) { server in
                    EntryRow(
                        symbol: "server.rack", title: server.settings.applicationTitle, value: ServerAddress.shared.brief(baseUrl: server.baseUrl),
                        busy: form.checking && form.picked == server.baseUrl
                    ) { model.pick(server) }
                        .focused($focus, equals: .server(server.baseUrl))
                        .accessibilityIdentifier("server \(server.baseUrl)")
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            EntryRow(symbol: "pencil", title: Words.enterAddress) { model.enterAddress() }
                .focused($focus, equals: .address)
                .accessibilityIdentifier("enter address")
                .padding(.top, 12)
        } action: {
            SignInTrouble(form: form)
            PhoneHint()
        }
        .defaultFocus($focus, first)
        .onChange(of: form.found.isEmpty) { _, none in
            if !none, focus == nil || focus == .address { focus = first }
        }
        .task {
            try? await Task.sleep(for: .milliseconds(150))
            if focus == nil { focus = first }
        }
        .task(id: scenePhase == .background) {
            if scenePhase != .background { await model.search() }
        }
    }

    /// In a found server's place: that Hither is looking, or that there is none.
    private var nobodyYet: some View {
        HStack(spacing: 20) {
            if !model.form.searched || model.form.searching { ProgressView().controlSize(.mini) }
            Text(model.form.searched && !model.form.searching ? Words.noServerFound : Words.searchingNetwork)
                .font(.body)
                .foregroundStyle(Tokens.quiet)
        }
        .padding(.leading, Metrics.entryFieldInset)
        .frame(minHeight: Metrics.entryField)
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("search")
    }
}

/// The server's address typed: what one looks like and who to ask for it, the field, Continue. The keyboard's own Continue
/// goes on by itself. It works whatever the search did: nothing here waits for it.
private struct AddressStep: View {
    @Bindable var model: AppModel
    @FocusState private var focus: Field?

    private enum Field: Hashable { case server, submit }

    var body: some View {
        let form = model.form
        EntryColumn(title: Words.addressHeading, detail: detail, clearer: true) {
            VStack(spacing: 12) {
                EntryField(
                    Words.fieldServer, text: form.server, focused: focus == .server, error: form.problems.contains(.server) ? Words.errorServer : nil,
                    errorId: "server error"
                ) {
                    TextField(Words.fieldServer, text: $model.form.server)
                        .textContentType(.URL)
                        .keyboardType(.URL)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                        .submitLabel(.continue)
                        .focused($focus, equals: .server)
                        .onSubmit { model.continueWithAddress() }
                        .accessibilityIdentifier("server")
                }
                Text(Words.addressExample)
                    .font(.body)
                    .foregroundStyle(Tokens.quiet)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, Metrics.entryFieldInset)
                    .accessibilityIdentifier("address example")
            }
        } action: {
            // Not disabled while it looks: a busy button keeps focus, and the model takes one press at a time.
            EntryButton(title: form.checking ? Words.signInChecking : Words.continueOn) { model.continueWithAddress() }
                .focused($focus, equals: .submit)
                .accessibilityIdentifier("address continue")
            SignInTrouble(form: form)
            PhoneHint().padding(.top, 24)
        }
        .defaultFocus($focus, .server)
        .onChange(of: form.server) { model.addressChanged() }
        .task {
            try? await Task.sleep(for: .milliseconds(150))
            if focus == nil { focus = .server }
        }
    }

    private var detail: String {
        let form = model.form
        return form.searched && form.found.isEmpty ? "\(Words.noServerFound)\n\(Words.addressAsk)" : Words.addressAsk
    }
}

/// The ways in the server offers (core's `signInWays`): those with a code first, email and password a row as large beside
/// them; then Change Server.
private struct WaysStep: View {
    let model: AppModel
    @FocusState private var focus: Field?

    private enum Field: Hashable {
        case way(SignInWay)
        case change
    }

    private var first: Field? { (model.form.returnTo ?? model.form.ways.first).map { .way($0) } }

    var body: some View {
        let form = model.form
        EntryColumn(
            title: Words.signInHeading(server: form.offer?.title ?? ""), detail: form.offer.map(Words.address), detailId: "found", clearer: true
        ) {
            ForEach(form.ways, id: \.self) { way in
                row(way)
                    .focused($focus, equals: .way(way))
            }
        } action: {
            SignInTrouble(form: form)
            ChangeServer(model: model)
                .focused($focus, equals: .change)
        }
        .defaultFocus($focus, first)
        // Back from a page, or after a session that ended: focus on the way back in, once.
        .task {
            let target = first
            try? await Task.sleep(for: .milliseconds(150))
            guard !Task.isCancelled else { return }
            focus = target
            model.form.returnTo = nil
        }
    }

    @ViewBuilder
    private func row(_ way: SignInWay) -> some View {
        switch way {
        case .plex:
            EntryRow(symbol: "iphone", title: Words.usePlex, value: Words.withCode) { model.open(way) }
                .accessibilityIdentifier("plex")
        case .quickConnect:
            EntryRow(symbol: "number", title: Words.useQuickConnect, value: Words.withCode) { model.open(way) }
                .accessibilityIdentifier("quick connect")
        case .mediaServer:
            EntryRow(symbol: "person", title: Words.useMediaServer(model.form.offer?.methods.mediaServer.title ?? ""), value: Words.withPassword) { model.open(way) }
                .accessibilityIdentifier("media server")
        case .email:
            EntryRow(symbol: "envelope", title: Words.useSeerr, value: Words.withPassword) { model.open(way) }
                .accessibilityIdentifier("use email")
        }
    }
}

/// Seerr's own account: Email Address and Password, then Sign In, indigo with white words. Select on a field opens tvOS's
/// keyboard, whose Next carries on to the following field and whose Done lands on Sign In. Where it is the server's only way
/// in, Change Server is under it, as there are no ways to go back to.
private struct PasswordStep: View {
    @Bindable var model: AppModel
    @FocusState private var focus: Field?
    /// Where focus goes once tvOS's keyboard has handed it back (`KeyboardHandOff`).
    @State private var handOff: Field?

    private enum Field: Hashable { case email, password, submit, change }

    var body: some View {
        let form = model.form
        EntryColumn(
            title: Words.signInHeading(server: form.offer?.title ?? ""), detail: form.offer.map(Words.address), detailId: "found", clearer: true
        ) {
            EntryField(
                Words.fieldEmail, text: form.email, focused: focus == .email, error: form.problems.contains(.email) ? Words.errorEmail : nil,
                errorId: "email error"
            ) {
                TextField(Words.fieldEmail, text: $model.form.email)
                    .textContentType(.username)
                    .keyboardType(.emailAddress)
                    .autocorrectionDisabled()
                    .textInputAutocapitalization(.never)
                    .submitLabel(.next)
                    .focused($focus, equals: .email)
                    .onSubmit { focus = .password }
                    .accessibilityIdentifier("email")
            }
            EntryField(
                Words.fieldPassword, text: form.password, secure: true, focused: focus == .password, error: form.problems.contains(.password) ? Words.errorPassword : nil,
                errorId: "password error"
            ) {
                SecureField(Words.fieldPassword, text: $model.form.password)
                    .textContentType(.password)
                    .submitLabel(.done)
                    .focused($focus, equals: .password)
                    .onSubmit { handOn(to: .submit) }
                    .accessibilityIdentifier("password")
            }
        } action: {
            EntryButton(title: form.submitting ? Words.signingIn : Words.signIn) {
                Task { await model.submit() }
            }
            .disabled(form.submitting)
            .focused($focus, equals: .submit)
            .accessibilityIdentifier("sign in")
            SignInTrouble(form: form)
            if form.ways.count == 1 {
                ChangeServer(model: model)
                    .focused($focus, equals: .change)
                    .padding(.top, 24)
            }
        }
        .defaultFocus($focus, .email)
        .onChange(of: focus) { old, new in
            if let target = KeyboardHandOff.target(handOff, from: old, to: new) {
                handOff = nil
                Task { focus = target }
            }
        }
        .task {
            try? await Task.sleep(for: .milliseconds(150))
            if focus == nil { focus = .email }
        }
    }

    /// Focus to [target] once tvOS's keyboard has closed and handed focus back (`KeyboardHandOff`).
    private func handOn(to target: Field) {
        handOff = target
        Task { await KeyboardHandOff.fallback(target, pending: { handOff }, focused: { focus != nil }) { handOff = nil; focus = target } }
    }
}

private struct ChangeServer: View {
    let model: AppModel

    var body: some View {
        Button(Words.changeServer) { model.back() }
            .glassButton()
            .disabled(model.form.submitting)
            .accessibilityIdentifier("change server")
    }
}
