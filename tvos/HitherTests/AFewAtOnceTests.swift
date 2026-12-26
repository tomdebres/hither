import XCTest
@testable import Hither

/// How Recently Added asks for its titles (DECISIONS 446).
@MainActor
final class AFewAtOnceTests: XCTestCase {
    private struct Stop: Error {}

    /// Every item is worked on once, started in order, never more than the limit at a time and never fewer while some wait.
    func testNeverMoreThanTheLimit() async throws {
        var started: [Int] = [], running = 0, most = 0
        try await aFewAtOnce(Array(1...20), limit: 6) { item in
            started.append(item)
            running += 1
            most = max(most, running)
            try await Task.sleep(for: .milliseconds(5))
            running -= 1
        }
        XCTAssertEqual(started.sorted(), Array(1...20))
        XCTAssertEqual(running, 0, "all done on return")
        XCTAssertEqual(most, 6)
    }

    func testFewerThanTheLimitAndNone() async throws {
        var done: Set<Int> = []
        try await aFewAtOnce([1, 2], limit: 6) { done.insert($0) }
        XCTAssertEqual(done, [1, 2])
        try await aFewAtOnce([Int](), limit: 6) { done.insert($0) }
        XCTAssertEqual(done.count, 2)
    }

    /// An error (an ended session) is thrown, and what was still waiting is never started.
    func testAnErrorEndsTheRest() async {
        var started = 0
        do {
            try await aFewAtOnce(Array(1...20), limit: 2) { item in
                started += 1
                if item == 2 { throw Stop() }
                try await Task.sleep(for: .seconds(5))
            }
            XCTFail("the error was swallowed")
        } catch {
            XCTAssertTrue(error is Stop)
        }
        XCTAssertEqual(started, 2)
    }
}
