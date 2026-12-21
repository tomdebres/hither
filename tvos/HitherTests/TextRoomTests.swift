import SwiftUI
import XCTest
@testable import Hither

/// The room round words at the TV's text size (DECISIONS 405).
final class TextRoomTests: XCTestCase {
    /// At the size tvOS ships with, and under it, everything is the design's own.
    func testTheDesignsMeasuresAtTheUsualSize() {
        for size in [DynamicTypeSize.xSmall, .large] {
            let room = TextRoom(size)
            XCTAssertEqual(room.captionHeight, Metrics.captionHeight, "\(size)")
            XCTAssertEqual(room.requestHeight, Metrics.requestHeight, "\(size)")
            XCTAssertEqual(room.entryField, Metrics.entryField, "\(size)")
            XCTAssertEqual(room.lines(), 1, "\(size)")
        }
    }

    /// tvOS 26 grows no words, so a caption there never gets a taller line; on 27 the room grows with each step.
    func testTheRoomGrowsWithTheWords() {
        let sizes: [DynamicTypeSize] = [.large, .xLarge, .xxLarge, .xxxLarge, .accessibility1, .accessibility3, .accessibility5]
        let rooms = sizes.map(TextRoom.init)
        for (smaller, bigger) in zip(rooms, rooms.dropFirst()) {
            XCTAssertGreaterThanOrEqual(bigger.captionHeight, smaller.captionHeight)
            XCTAssertGreaterThanOrEqual(bigger.requestHeight, smaller.requestHeight)
        }
        if #available(tvOS 27, *) {
            XCTAssertGreaterThan(rooms[3].requestHeight, Metrics.requestHeight, "a request's card at the last standard size")
            XCTAssertGreaterThan(rooms[3].entryField, Metrics.entryField, "a field at the last standard size")
        }
        XCTAssertEqual(rooms[1].lines(), 2)
    }
}
