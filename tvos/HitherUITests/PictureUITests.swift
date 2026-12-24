import XCTest

/// The picture in the ground (DECISIONS 416), read off the screen's own corner, where nothing else is drawn.
final class PictureUITests: HitherUITestCase {
    private func corner() -> (Int, Int, Int)? { colours(in: CGRect(x: 12, y: 12, width: 8, height: 8))?.rgb(4, 4) }

    private func far(_ a: (Int, Int, Int), _ b: (Int, Int, Int)) -> Int { max(abs(a.0 - b.0), abs(a.1 - b.1), abs(a.2 - b.2)) }

    /// The corner's colour once it is at least 12 from [other] and has stopped changing; nil when it never is.
    private func corner(apartFrom other: (Int, Int, Int), timeout: TimeInterval = 20) -> (Int, Int, Int)? {
        let deadline = Date().addingTimeInterval(timeout)
        while Date() < deadline {
            Thread.sleep(forTimeInterval: 0.5)
            guard let first = corner(), far(first, other) >= 12 else { continue }
            Thread.sleep(forTimeInterval: 0.7)
            if let second = corner(), far(first, second) <= 1 { return second }
        }
        return nil
    }

    /// Discover's follows the focused title, stays on the way to the tabs, and is Discover's alone.
    func testDiscoversPictureFollowsFocus() throws {
        launchSignedOut()
        let bare = try XCTUnwrap(corner(), "the form's ground, no server yet")
        signIn()
        waitForDiscover()
        let first = try XCTUnwrap(corner(apartFrom: bare), "the first title's picture")
        shoot("picture-discover-first")
        press(.right)
        let second = try XCTUnwrap(corner(apartFrom: first), "the next title's picture")
        shoot("picture-discover-second")
        press(.up)
        Thread.sleep(forTimeInterval: 2)
        XCTAssertLessThanOrEqual(far(try XCTUnwrap(corner()), second), 1, "kept with focus on the tabs")
        press(.right)
        let other = try XCTUnwrap(corner(apartFrom: second), "another tab has the glow alone")
        XCTAssertLessThanOrEqual(far(other, bare), 1, "\(other) on \(bare)")
    }

    /// Sign-in has the glow alone, on every step, with a server found too (DECISIONS 422).
    func testTheSignInHasNoPicture() throws {
        launchSignedOut()
        waitForFocus("server")
        let bare = try XCTUnwrap(corner())
        enterServer()
        waitForFocus("plex", timeout: 20)
        Thread.sleep(forTimeInterval: 4)
        XCTAssertLessThanOrEqual(far(try XCTUnwrap(corner()), bare), 1, "the ways in, the server found")
        shoot("sign-in-plain-ways")
        openEmail()
        XCTAssertLessThanOrEqual(far(try XCTUnwrap(corner()), bare), 1, "the email and password")
        shoot("sign-in-plain-password")
    }
}
