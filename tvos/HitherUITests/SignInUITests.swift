import XCTest

/// Sign-in against fake-seerr's made-up accounts, driven with the Siri Remote: the form, Seerr's words for each
/// failure, and ATS for a LAN server over plain http by IP address.
final class SignInUITests: HitherUITestCase {
    /// The address, the ways in, the email and password, each one centred column as tvOS's own sign-in screens (the review's
    /// F21, F34): the mark small over the heading, everything under it the column's 800 points.
    func testGoodSignInOpensDiscover() {
        launchSignedOut()
        XCTAssertEqual(element("heading").label, "Enter your server's address")
        XCTAssertEqual(element("heading detail").label, "No server was found on your network.\nAsk whoever runs your Seerr for its address.")
        XCTAssertEqual(element("address example").label, "For example seerr.example.com or 192.168.1.20")
        Thread.sleep(forTimeInterval: 1)
        shoot("signin-address")
        assertOneColumn(["server"], buttons: ["address continue"])
        assertIndigoButton("address continue")
        XCTAssertEqual(element("phone hint").label, "Type with your iPhone: tap its notification")
        XCTAssertLessThanOrEqual(element("phone hint").frame.width, 800, "in the column: \(element("phone hint").frame)")
        XCTAssertLessThan(element("phone hint").frame.height, 60, "on one line: \(element("phone hint").frame)")
        enterServer()
        waitForFocus("plex", timeout: 20, "the first way in")
        XCTAssertEqual(element("heading").label, "Sign in to Seerr", "the server's own name")
        openEmail()
        // The focused field in the column as the one under it, its placeholder readable on it (Tom, M8 part 2).
        assertFocusedFieldInColumn("email", beside: "password")
        assertOneColumn(["email", "password"], buttons: ["sign in"])
        // Sign In is the screen's one prominent button: Seerr's indigo with white words (the review's F3: in the form its
        // words were indigo on dark grey, 2.8:1).
        assertIndigoButton("sign in")
        XCTAssertFalse(element("change server").exists, "Menu goes back to the ways")
        press(.select)
        typeAndReturn(Fake.email, "next")
        typeAndReturn(Fake.password, "done")
        waitForFocus("sign in", "Done on the password lands on Sign In")
        press(.select)
        waitForDiscover()
        XCTAssertTrue(tabBar.exists, "the tab bar over Discover")
        waitForTabOrder(["tab Discover", "tab Requests", "tab Search", "tab Account"], "the account's tab last")
    }

    func testWrongPasswordInSeerrsWords() {
        launchSignedOut()
        signIn(password: "wrong-password")
        let error = element("sign-in error")
        XCTAssertTrue(error.waitForExistence(timeout: 20), "an error under the form")
        // The recorded server takes Plex accounts too, so it says where those go (DECISIONS 419).
        XCTAssertEqual(error.label, "The email address or password is incorrect.\nIf you use Plex for Seerr, go back and choose Plex.")
        // Words under Sign In, not a row of a form (the review's F8: the server's answer was an eighth capsule).
        assertWordsUnder("sign-in error", "sign in")
        Thread.sleep(forTimeInterval: 1)
        shoot("signin-wrong-password")
        // Each field its column's size once the keyboard has gone (the one it opened on came back 82 high).
        assertFieldsAlike(["email", "password"])
        XCTAssertEqual(element("heading").label, "Sign in to Seerr")
        XCTAssertFalse(element("page Discover").exists)
    }

    /// An address nobody answers at is said under Continue, the address kept to be put right; what is typed next clears it.
    func testUnreachableServerInSeerrsWords() {
        launchSignedOut()
        // Nothing listens on port 1.
        enterServer("http://localhost:1")
        let error = element("sign-in error")
        XCTAssertTrue(error.waitForExistence(timeout: 40), "an error under the form")
        XCTAssertEqual(error.label, "Nothing answered at that address. Check it, and that the server is on.")
        assertWordsUnder("sign-in error", "address continue")
        XCTAssertEqual(element("server").value as? String, "http://localhost:1")
        shoot("signin-unreachable")
        waitForFocus("server", "back on the address")
        press(.select)
        typeAndReturn("2", "continue")
        XCTAssertTrue(app.keyboards.firstMatch.waitForNonExistence(timeout: 10))
        XCTAssertEqual(element("server").value as? String, "http://localhost:12", "carried on from what was typed")
    }

    /// An address typed the way people write it (DECISIONS 400): no scheme, and Hither finds the server (https asked first,
    /// http answering), says where before anything is typed for it, that it is not encrypted, and signs in there.
    func testABareAddressIsFoundAndSaysWhere() throws {
        let bare = Fake.address.replacingOccurrences(of: "http://", with: "")
        XCTAssertFalse(bare.contains("://"), bare)
        launchSignedOut()
        enterServer(bare)
        XCTAssertTrue(waitForLabel("found", "\(bare) · Not encrypted", timeout: 20), "where a password will go, on the ways in")
        openEmail()
        XCTAssertEqual(element("found").label, "\(bare) · Not encrypted", "and over the password")
        press(.select)
        typeAndReturn(Fake.email, "next")
        typeAndReturn(Fake.password, "done")
        waitForFocus("sign in", "Done on the password lands on Sign In")
        press(.select)
        waitForDiscover()
    }

    /// Each field that is still empty is named under it.
    func testEmptyFormNamesEachField() {
        launchSignedOut()
        pressUntilFocus(.down, "address continue")
        press(.select)
        XCTAssertTrue(element("server error").waitForExistence(timeout: 10))
        // Short plain sentences saying what to type (the review's S14: Seerr's "You must provide…").
        XCTAssertEqual(element("server error").label, "Enter the server's address.")
        assertWordsUnder("server error", "server")
        pressUntilFocus(.up, "server")
        enterServer()
        openEmail()
        pressUntilFocus(.down, "sign in")
        press(.select)
        XCTAssertTrue(element("email error").waitForExistence(timeout: 10))
        XCTAssertEqual(element("email error").label, "Enter an email address.")
        XCTAssertEqual(element("password error").label, "Enter a password.")
        // Each in red words under its own field, not a row of its own in a form, which drew it as one more capsule like
        // the fields (the review's F8).
        for field in ["email", "password"] {
            assertWordsUnder("\(field) error", field)
        }
        XCTAssertLessThan(element("password error").frame.maxY, element("sign in").frame.minY, "the errors above Sign In")
        Thread.sleep(forTimeInterval: 1)
        shoot("signin-field-errors")
    }

    /// ATS (DECISIONS 167): a Seerr on the household's network by its local name (`.local`) over plain http is reached,
    /// with no ATS exception: ATS does not judge `.local` names (a public name over http is refused, -1022).
    func testLocalNameOverHttp() throws {
        let named = try XCTUnwrap(Fake.localNameAddress, "no Bonjour name for the Mac")
        XCTAssertTrue(named.contains(".local:"), named)
        launchSignedOut()
        signIn(server: named)
        waitForDiscover()
    }

    /// ATS (DECISIONS 167): a Seerr on the household's network by IP address over plain http is reached, its posters
    /// too, with no ATS exception: ATS does not judge IP addresses.
    func testLanAddressOverHttp() throws {
        let lan = try XCTUnwrap(Fake.lanAddress, "no LAN fake-seerr: the Mac has no LAN address")
        XCTAssertFalse(lan.contains("localhost") || lan.contains("127.0.0.1"), "the proof needs a LAN address, not \(lan)")
        Fake.reset(lan)
        launchSignedOut()
        signIn(server: lan)
        waitForDiscover()
        // The posters come over http from the same address, through its image proxy.
        let poster = app.descendants(matching: .any).matching(NSPredicate(format: "identifier BEGINSWITH 'card '")).firstMatch
        XCTAssertTrue(poster.waitForExistence(timeout: 20), "a card on Discover")
    }
}

/// Which server, found on the home network with nothing typed (DECISIONS 417). The places searched are the run's own fakes; the
/// one on the Mac's LAN address made slower than the search waits is a network where nobody answers.
final class ServerSearchUITests: HitherUITestCase {
    /// [count] places with nobody there: 32 are asked at once, 2 s each.
    private func nobody(_ count: Int) throws -> [String] {
        let lan = try XCTUnwrap(Fake.lanAddress, "no LAN fake-seerr: the Mac has no LAN address")
        Fake.set("/fake/server?slow=4", on: lan)
        return Array(repeating: place(lan), count: count)
    }

    override func tearDown() async throws {
        if let lan = Fake.lanAddress { Fake.reset(lan) }
        try await super.tearDown()
    }

    private func place(_ address: String) -> String { address.replacingOccurrences(of: "http://", with: "") }

    private func launch(searching places: [String]) {
        app.launchEnvironment["HITHER_SEARCH"] = places.joined(separator: ",")
        app.launchArguments = ["-hither-reset"]
        app.launch()
        XCTAssertTrue(element("enter address").waitForExistence(timeout: 20), "Enter an Address, whatever the search does")
    }

    /// One server found: a row with its name and address, focused, and on by one press to its ways in. Menu goes back a step at
    /// a time. Signed in with Plex, nothing has been typed on the TV at all.
    func testAFoundServerNeedsNoTyping() {
        Fake.set("/fake/server?title=Home%20Seerr")
        launch(searching: ["localhost:1", place(Fake.address)])
        let row = "server \(Fake.address)"
        waitForFocus(row, timeout: 20, "the server found has focus")
        XCTAssertEqual(element("heading").label, "Choose your server")
        XCTAssertEqual(element(row).label, "Home Seerr")
        XCTAssertEqual(element(row).value as? String, place(Fake.address))
        assertOneColumn([], buttons: [row, "enter address"])
        Thread.sleep(forTimeInterval: 3)
        shoot("signin-one-found")
        press(.select)
        waitForFocus("plex", timeout: 20)
        XCTAssertEqual(element("heading").label, "Sign in to Home Seerr")
        press(.menu)
        waitForFocus(row, "Menu returns to the server picked")
        press(.select)
        waitForFocus("plex", timeout: 20)
        press(.select)
        Fake.set("/fake/plex/link?code=\(waitForCode())&account=member")
        waitForDiscover()
    }

    /// Two servers, told apart by name and address; the one with email and password alone opens on them.
    func testSeveralFound() throws {
        let lan = try XCTUnwrap(Fake.lanAddress, "no LAN fake-seerr: the Mac has no LAN address")
        Fake.reset(lan)
        Fake.set("/fake/server?title=Home%20Seerr")
        Fake.set("/fake/server?title=Attic", on: lan)
        Fake.set("/fake/signin?mediaserver=0", on: lan)
        launch(searching: [place(Fake.address), place(lan)])
        XCTAssertTrue(element("server \(Fake.address)").waitForExistence(timeout: 20))
        XCTAssertTrue(element("server \(lan)").waitForExistence(timeout: 20))
        Thread.sleep(forTimeInterval: 1)
        // Either may answer first, and has focus.
        for _ in 0..<2 where !hasFocus("server \(lan)") { press(.down) }
        if !hasFocus("server \(lan)") { pressUntilFocus(.up, "server \(lan)") }
        if ProcessInfo.processInfo.environment["HITHER_SHOTS"] != nil { shoot("signin-several-found") }
        press(.select)
        waitForFocus("email", timeout: 20, "email and password at once")
        XCTAssertEqual(element("heading").label, "Sign in to Attic")
    }

    /// Nobody there: Hither says it is looking, then goes on to the address by itself; Menu from there says there was none.
    func testNothingFoundGoesOnToTheAddress() throws {
        launch(searching: try nobody(120))
        XCTAssertEqual(element("search").label, "Looking for your server…")
        waitForFocus("enter address")
        // Where a found server's row will be, not centred: nothing moves sideways when one answers.
        XCTAssertEqual(element("search").frame.minX, element("enter address").frame.minX, accuracy: 60, "looking, at the column's left")
        shoot("signin-looking")
        XCTAssertTrue(app.textFields["server"].waitForExistence(timeout: 40), "on to the address by itself")
        XCTAssertTrue(element("heading detail").label.hasPrefix("No server was found on your network."), element("heading detail").label)
        waitForFocus("server")
        press(.menu)
        waitForFocus("enter address", "Menu goes back a step")
        XCTAssertTrue(waitForLabel("search", "No server was found on your network.", timeout: 40))
        Thread.sleep(forTimeInterval: 1)
        shoot("signin-none-found")
        press(.select)
        waitForFocus("server")
    }

    /// The address can be typed while the search is still out, and signs in.
    func testTypingWhileItLooks() throws {
        launch(searching: try nobody(1000))
        waitForFocus("enter address")
        XCTAssertEqual(element("search").label, "Looking for your server…")
        press(.select)
        XCTAssertEqual(element("heading detail").label, "Ask whoever runs your Seerr for its address.", "no word on a search that has not ended")
        signIn()
        waitForDiscover()
    }

    /// Menu on the first step leaves Hither, as on any app's first screen.
    func testMenuLeavesFromTheFirstStep() {
        launch(searching: ["localhost:1", place(Fake.address)])
        waitForFocus("server \(Fake.address)", timeout: 20)
        press(.menu)
        XCTAssertTrue(app.wait(for: .runningBackground, timeout: 10) || app.wait(for: .runningBackgroundSuspended, timeout: 10), "\(app.state.rawValue)")
    }
}

extension HitherUITestCase {
    /// The mark, the heading, then [fields] (as drawn: their capsules) and [buttons], each the column's 800 points, centred on
    /// the screen, one under the other, and the last inside the foot's margin.
    func assertOneColumn(_ fields: [String], buttons: [String], file: StaticString = #filePath, line: UInt = #line) {
        let mark = element("wordmark").frame, heading = element("heading").frame
        XCTAssertLessThanOrEqual(mark.width, 200, "the mark small: \(mark)", file: file, line: line)
        XCTAssertEqual(mark.midX, 960, accuracy: 4, "the mark centred: \(mark)", file: file, line: line)
        XCTAssertLessThan(mark.maxY, heading.minY, "the mark over the heading", file: file, line: line)
        var above = heading
        let shot = XCUIScreen.main.screenshot()
        for id in fields + buttons {
            let frame = buttons.contains(id) ? element(id).frame : (capsule(around: element(id).frame, in: shot) ?? .zero)
            XCTAssertEqual(frame.midX, 960, accuracy: 4, "\(id) centred: \(frame)", file: file, line: line)
            XCTAssertEqual(frame.width, 800, accuracy: 60, "\(id) the column's width: \(frame)", file: file, line: line)
            XCTAssertGreaterThan(frame.minY, above.maxY, "\(id) under what is above it: \(frame), \(above)", file: file, line: line)
            above = frame
        }
        XCTAssertLessThanOrEqual(above.maxY, 1020, "inside the foot's margin: \(above)", file: file, line: line)
    }

    /// [id] is a screen's prominent button, at rest: Seerr's indigo (`#4F46E5`) filling it, white words on it at 4.5:1
    /// at least, read off the screen (the review's F3 and X10's first rule).
    func assertIndigoButton(_ id: String, file: StaticString = #filePath, line: UInt = #line) {
        let button = element(id)
        XCTAssertTrue(button.waitForExistence(timeout: 10), id, file: file, line: line)
        XCTAssertFalse(hasFocus(id), "\(id) at rest", file: file, line: line)
        // Inside the capsule's round ends.
        let frame = button.frame.insetBy(dx: button.frame.height / 2, dy: 8).integral
        guard let colours = colours(in: frame) else { return XCTFail("\(id) not on the screen: \(button.frame)", file: file, line: line) }
        var counts: [Int: Int] = [:]
        var brightest = (0, 0, 0)
        for y in 0..<colours.height {
            for x in 0..<colours.width {
                let (r, g, b) = colours.rgb(x, y)
                counts[r << 16 | g << 8 | b, default: 0] += 1
                if Self.luminance(r, g, b) > Self.luminance(brightest.0, brightest.1, brightest.2) { brightest = (r, g, b) }
            }
        }
        let common = counts.max { $0.value < $1.value }?.key ?? 0
        let fill = (common >> 16 & 0xFF, common >> 8 & 0xFF, common & 0xFF)
        let indigo = (0x4F, 0x46, 0xE5)
        XCTAssertTrue(abs(fill.0 - indigo.0) <= 16 && abs(fill.1 - indigo.1) <= 16 && abs(fill.2 - indigo.2) <= 16,
                      "\(id) filled with Seerr's indigo (79, 70, 229): its commonest colour is \(fill)", file: file, line: line)
        let ratio = (Self.luminance(brightest.0, brightest.1, brightest.2) + 0.05) / (Self.luminance(fill.0, fill.1, fill.2) + 0.05)
        XCTAssertGreaterThanOrEqual(ratio, 4.5, "\(id)'s words \(brightest) on its fill \(fill): \(String(format: "%.1f", ratio)):1", file: file, line: line)
    }

    /// WCAG's relative luminance of an sRGB colour.
    static func luminance(_ r: Int, _ g: Int, _ b: Int) -> Double {
        func linear(_ c: Int) -> Double {
            let v = Double(c) / 255
            return v <= 0.03928 ? v / 12.92 : pow((v + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b)
    }

    /// [words] (an error) sits under [control] as plain words: below it and starting where it does, and in no row of a
    /// form (a cell), as it was when the sign-in was a `Form` (the review's F8).
    func assertWordsUnder(_ words: String, _ control: String, file: StaticString = #filePath, line: UInt = #line) {
        let text = element(words), above = element(control)
        XCTAssertTrue(text.waitForExistence(timeout: 10), words, file: file, line: line)
        XCTAssertGreaterThanOrEqual(text.frame.minY, above.frame.maxY, "\(words) under \(control): \(text.frame), \(above.frame)", file: file, line: line)
        XCTAssertLessThanOrEqual(text.frame.minY - above.frame.maxY, 40, "\(words) close under \(control): \(text.frame), \(above.frame)", file: file, line: line)
        XCTAssertEqual(text.frame.minX, above.frame.minX, accuracy: 40, "\(words) starting where \(control) does: \(text.frame), \(above.frame)", file: file, line: line)
        XCTAssertEqual(app.cells.containing(.any, identifier: words).count, 0, "\(words) a row of a form", file: file, line: line)
    }
}

/// The session in the Keychain: kept across a relaunch, renewed from the stored account when Seerr forgets it, and
/// gone with Sign Out.
final class SessionUITests: HitherUITestCase {
    func testSessionSurvivesRelaunch() {
        launchSignedOut()
        signIn()
        waitForDiscover()
        app.terminate()
        launchAsLeft()
        waitForDiscover()
        XCTAssertFalse(element("server").exists, "no sign-in form after a relaunch")
    }

    func testSessionRenewedWhenTheServerForgetsIt() {
        launchSignedOut()
        signIn()
        waitForDiscover()
        app.terminate()
        // Seerr's own 403 for every session it had: the stored account signs in again on launch.
        Fake.set("/fake/expire")
        launchAsLeft()
        waitForDiscover()
        XCTAssertFalse(element("server").exists, "no sign-in form after the server forgot the session")
    }

    func testSignOutForgetsTheAccount() {
        launchSignedOut()
        signIn()
        waitForDiscover()
        // The account's tab ends the bar: Up from the rows, then Right to its end; Settings shows, Down into it.
        press(.up)
        waitForFocus("tab Discover")
        press(.right, times: 3)
        waitForFocus("tab Account")
        XCTAssertTrue(element("page Settings").waitForExistence(timeout: 10), "Settings behind the account's tab")
        // Down into it lands on About (Android's order, DECISIONS 203); Sign Out is the last row.
        press(.down)
        waitForFocus("about")
        pressUntilFocus(.down, "sign out")
        press(.select)
        // Sign Out asks first, in the system's alert (DECISIONS 194): Cancel has focus, Sign Out confirms.
        XCTAssertTrue(app.alerts.firstMatch.waitForExistence(timeout: 10), "Sign Out asks first")
        XCTAssertTrue(element("confirm sign out").waitForExistence(timeout: 5), "the alert's Sign Out")
        waitForFocus("cancel sign out", "Cancel has focus (DECISIONS 80)")
        // Seerr's own account: signing in again takes its password (the words go by the way in, DECISIONS 282).
        XCTAssertTrue(alertSays("Signing in again takes this account's password, typed with the remote."), "the password, for a Seerr account")
        Thread.sleep(forTimeInterval: 1)
        shoot("settings-sign-out")
        // tvOS 26's alert sets them side by side, Cancel first, as Android's panel.
        press(.right)
        waitForFocus("confirm sign out", timeout: 3, "Sign Out right of Cancel")
        press(.select)
        XCTAssertTrue(app.textFields["server"].waitForExistence(timeout: 20), "the sign-in form after Sign Out")
        app.terminate()
        launchAsLeft()
        XCTAssertTrue(app.textFields["server"].waitForExistence(timeout: 20), "still signed out after a relaunch")
        XCTAssertFalse(element("page Discover").exists)
    }
}
