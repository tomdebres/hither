import CoreImage
import XCTest

/// tvOS 27's Text Size setting (Settings, Accessibility, Display; DECISIONS 405): every system text style grows with it, so
/// the room round the words must too. The size is given as the setting gives it, by its launch argument; tvOS 26 takes the
/// argument and grows nothing, so these run on 27 alone.
final class LargerTextUITests: HitherUITestCase {
    /// The third step past the size tvOS ships with, the last before the accessibility sizes.
    private static let larger = "UICTContentSizeCategoryXXXL"

    override func setUp() async throws {
        try await super.setUp()
        guard #available(tvOS 27, *) else { throw XCTSkip("tvOS 26 has no Text Size setting") }
    }

    /// Hither signed out at the larger size. [launchSignedOut] sets the arguments afresh, so this launches for itself.
    private func launchLarger() {
        app.launchArguments = ["-hither-reset", "-UIPreferredContentSizeCategoryName", Self.larger]
        app.launch()
        XCTAssertTrue(app.textFields["server"].waitForExistence(timeout: 20), "the sign-in form")
    }

    /// The fields are still as high as the button under them, whose words tvOS grows itself.
    func testSignInFieldsMatchTheButton() {
        launchLarger()
        shoot("larger-sign-in-address")
        enterServer()
        waitForFocus("plex", timeout: 20)
        shoot("larger-sign-in-ways")
        openEmail()
        // From one field's middle to the next's, less the 24 points between them: the capsule Hither draws, which the
        // system's own field inside it is not the size of.
        let email = app.textFields["email"].frame, password = app.secureTextFields["password"].frame
        let field = password.midY - email.midY - 24, button = element("sign in").frame
        shoot("larger-sign-in")
        XCTAssertEqual(field, button.height, accuracy: 3, "a field \(field) high (\(email), \(password)) and the button \(button)")
    }

    /// Discover's captions: a title too long for one line takes a second, the year stays under it, and the next shelf's
    /// header stays clear of both. The bar's own words, a request's card and the title page are kept as screenshots.
    func testCaptionsTakeASecondLine() throws {
        launchLarger()
        signIn()
        waitForDiscover()
        XCTAssertTrue(element("row \(Row.popularMovies.name)").waitForExistence(timeout: 20), "the rows")
        shoot("larger-discover")
        focusCard(Fixture.film.key, row: Fixture.film.row, index: Fixture.film.index)
        press(.up)
        Thread.sleep(forTimeInterval: 1)
        shoot("larger-shelf")
        let titles = app.descendants(matching: .any).matching(identifier: "card title").allElementsBoundByIndex
            .map { (words: $0.label, frame: $0.frame) }
            .filter { app.frame.contains($0.frame) && $0.frame.width <= 251 }
        let single = try XCTUnwrap(titles.map(\.frame.height).min(), "captions on the screen")
        let long = titles.filter { $0.words.count > 16 }
        XCTAssertFalse(long.isEmpty, "a title too long for one line: \(titles)")
        for title in long {
            XCTAssertGreaterThan(title.frame.height, single * 1.6, "\(title.words) on two lines: \(title.frame), one line is \(single)")
        }
        let below = try XCTUnwrap(
            app.descendants(matching: .any).matching(identifier: "row title").allElementsBoundByIndex.map(\.frame)
                .filter { $0.minY > titles[0].frame.minY }.min { $0.minY < $1.minY }, "the next shelf's header"
        )
        let foot = app.descendants(matching: .any).matching(identifier: "card subtitle").allElementsBoundByIndex.map(\.frame)
            .filter { $0.minY > titles[0].frame.minY && $0.minY < below.maxY }.map(\.maxY).max() ?? 0
        XCTAssertGreaterThan(foot, 0, "years on the screen")
        XCTAssertGreaterThanOrEqual(below.minY, foot + 12, "the next header \(below) clear of the captions, which end at \(foot)")
        press(.down)
        waitForFocus(Fixture.film.key)
        press(.select)
        XCTAssertTrue(element("title page").waitForExistence(timeout: 10), "the title page")
        waitForLabel("title name", contains: Fixture.film.title)
        shoot("larger-title")
    }

    /// Report a Problem (407): nothing under Done can be scrolled to, as nothing there takes focus, so the last note has to
    /// end on the screen at the larger size too, and the code still reads.
    func testReportAProblemFitsTheScreen() throws {
        launchLarger()
        signIn()
        openTab("Account", steps: 3, page: "Settings")
        press(.down)
        pressUntilFocus(.down, "report problem")
        press(.select)
        waitForFocus("report done")
        shoot("larger-report")
        for id in ["problem code caption", "report public", "report no account", "report titles"] {
            let frame = element(id, in: "page Report").frame
            XCTAssertLessThanOrEqual(frame.maxY, 1040, "\(id) ends on the screen: \(frame)")
        }
        let shot = try XCTUnwrap(CIImage(image: XCUIScreen.main.screenshot().image))
        let reader = try XCTUnwrap(CIDetector(ofType: CIDetectorTypeQRCode, context: nil, options: [CIDetectorAccuracy: CIDetectorAccuracyHigh]))
        XCTAssertEqual(reader.features(in: shot).count, 1, "the code reads")
    }
}
