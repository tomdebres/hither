import XCTest

/// What Hither shows coming to the front (Android's `Notices` and `LifecycleStartEffect`, DECISIONS 79): each change to
/// the user's requests since the last look as a notice, shown once, in the one banner left (Tom's D4: a small glass
/// capsule top right, opaque where glass would not hold the words up); and the statuses on Discover read again.
final class NoticesUITests: HitherUITestCase {
    func testANoticeIsShownOnce() {
        Fake.set("/fake/account?autoapprove=0")
        Fake.set("/fake/ask?title=movie:354912")
        // Every arrival looks (core's floor is a minute; a debug build only).
        app.launchEnvironment["HITHER_LOOK_DUE"] = "always"
        launchSignedOut()
        signIn()
        waitForDiscover()
        // The first look records the requests and announces nothing.
        XCTAssertFalse(element("notice").waitForExistence(timeout: 6), "no notice after the first look")

        // The server's owner approves it; Hither comes back: one notice, Seerr's word and the title.
        Fake.set("/fake/move?title=movie:354912&to=approved")
        app.terminate()
        launchAsLeft()
        waitForDiscover()
        waitForLabel("notice", contains: "Approved: Coco", timeout: 30)
        shoot("tvos-notice")
        assertToastInTheCorner("notice")
        // The system's Liquid Glass on an Apple TV 4K, a capsule sized to its words.
        XCTAssertEqual(element("notice").value as? String, "glass", "glass where tvOS 26 draws it")
        assertCapsule(element("notice"))

        // Taken once shown: the next arrival has nothing to say.
        app.terminate()
        launchAsLeft()
        waitForDiscover()
        XCTAssertFalse(element("notice").waitForExistence(timeout: 8), "a notice is shown once")

        // On the Apple TV HD (the tester's: an A8, where glass may not draw), the same banner on the opaque surface.
        Fake.set("/fake/move?title=movie:354912&to=available")
        app.terminate()
        app.launchEnvironment["HITHER_DEVICE_MODEL"] = "AppleTV5,3"
        launchAsLeft()
        waitForDiscover()
        waitForLabel("notice", contains: "Coco", timeout: 30)
        XCTAssertEqual(element("notice").value as? String, "opaque", "the Apple TV HD's banner is opaque")
        assertToastInTheCorner("notice")
        // Opaque: the surface's one colour (Tokens.surface, gray-700 #374151) at the banner's ends, nothing through it.
        let frame = element("notice").frame
        let shot = XCUIScreen.main.screenshot()
        for x in [frame.minX + frame.height / 2, frame.maxX - frame.height / 2] {
            let colour = colours(in: CGRect(x: x.rounded(), y: (frame.maxY - 6).rounded(), width: 1, height: 1), of: shot)?.rgb(0, 0)
            XCTAssertNotNil(colour)
            if let colour {
                for (channel, expected) in [(colour.0, 0x37), (colour.1, 0x41), (colour.2, 0x51)] {
                    XCTAssertEqual(channel, expected, accuracy: 3, "the opaque surface's gray-700 at x = \(x): \(colour)")
                }
            }
        }
        shoot("tvos-notice-opaque")
    }

    /// The banner is a capsule: its ends are round, so the glass's bright rim runs along the top but not into the frame's
    /// top-left corner. The rim is what shows its shape: the glass itself is within 4 of the page's glow (DECISIONS 396),
    /// so a colour read inside it told a square from a capsule no better than a coin.
    private func assertCapsule(_ banner: XCUIElement, file: StaticString = #filePath, line: UInt = #line) {
        let frame = banner.frame
        let shot = XCUIScreen.main.screenshot()
        // The brightest step from the page down the first points under the banner's top edge, [x] points along it.
        func rim(_ x: CGFloat) -> Int? {
            guard let page = colours(in: CGRect(x: frame.minX.rounded() - 24, y: frame.minY.rounded(), width: 1, height: 6), of: shot),
                  let edge = colours(in: CGRect(x: x.rounded(), y: frame.minY.rounded(), width: 1, height: 6), of: shot) else { return nil }
            return (0..<6).map { y -> Int in
                let a = edge.rgb(0, y), b = page.rgb(0, y)
                return max(abs(a.0 - b.0), abs(a.1 - b.1), abs(a.2 - b.2))
            }.max()
        }
        guard let along = rim(frame.minX + frame.height), let corner = rim(frame.minX + 4) else {
            return XCTFail("the banner's top edge not read off the screen: \(frame)", file: file, line: line)
        }
        XCTContext.runActivity(named: "the banner at \(frame): its rim \(along) along the top, \(corner) in the corner") { _ in }
        XCTAssertGreaterThanOrEqual(along, 20, "the glass's rim along the banner's top", file: file, line: line)
        XCTAssertLessThan(corner * 3, along, "no rim in the frame's corner: a round end", file: file, line: line)
    }

    func testComingBackReadsTheStatusesAgain() {
        launchSignedOut()
        signIn()
        let coco = Fixture.coco
        focusCard(coco.key, row: coco.row, index: coco.index)
        XCTAssertFalse(inside(coco.key, "badge Requested").exists, "nobody has asked for Coco yet")

        // Asked for while Hither is away (another TV, the web): coming back, the card shows it.
        remote.press(.home)
        XCTAssertTrue(app.wait(for: .runningBackgroundSuspended, timeout: 10) || app.state == .runningBackground, "Hither in the background")
        Fake.set("/fake/ask?title=movie:354912")
        app.activate()
        XCTAssertTrue(inside(coco.key, "badge Requested").waitForExistence(timeout: 20), "the card's status read again on coming back")
        waitForFocus(coco.key, "focus kept on the card")
    }
}
