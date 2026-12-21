import SwiftUI
import UIKit

/// The room round words at the TV's text size (DECISIONS 405). tvOS 27 has a Text Size setting and every system text style
/// follows it; a height or a line count drawn for the size tvOS ships with then cuts the words short. At that size (and on
/// tvOS 26, which has no setting) every measure here is the design's own (`Metrics`).
struct TextRoom: Equatable {
    /// Bigger than the size tvOS ships with.
    let larger: Bool
    /// How much the captions, and the body text, have grown: 1 at the size tvOS ships with, never under it.
    let caption: CGFloat
    let body: CGFloat

    init(_ size: DynamicTypeSize) {
        larger = size > .large
        guard larger else {
            caption = 1
            body = 1
            return
        }
        let traits = UITraitCollection(preferredContentSizeCategory: UIContentSizeCategory(size))
        let usual = UITraitCollection(preferredContentSizeCategory: .large)
        func growth(_ style: UIFont.TextStyle) -> CGFloat {
            max(1, UIFont.preferredFont(forTextStyle: style, compatibleWith: traits).lineHeight
                / UIFont.preferredFont(forTextStyle: style, compatibleWith: usual).lineHeight)
        }
        caption = growth(.caption1)
        body = growth(.body)
    }

    /// The lines a one-line label may take: a second where the words are bigger and its width is not.
    func lines(_ usual: Int = 1) -> Int { larger ? max(2, usual) : usual }

    /// The caption's room under a picture: with larger words a second line for the title.
    var captionHeight: CGFloat { larger ? (Metrics.captionHeight + Self.line) * caption : Metrics.captionHeight }
    /// A poster lockup's height, picture and caption.
    var lockupHeight: CGFloat { Metrics.posterHeight + captionHeight }
    /// A request card's height: the poster on it keeps its size, the words beside it take what they need.
    var requestHeight: CGFloat { (Metrics.requestHeight + Self.requestWords * (body - 1)).rounded() }
    /// A field's height, as high as the system's buttons, whose words grow inside the same padding.
    var entryField: CGFloat { larger ? (Metrics.entryField + Self.bodyLine * (body - 1)).rounded() : Metrics.entryField }

    /// A caption's line, and a body's, at the size tvOS ships with.
    private static let line: CGFloat = 30
    private static let bodyLine: CGFloat = 38
    /// A request card's words from top to foot: the year, two lines of title, who asked, the pill.
    private static let requestWords: CGFloat = 172
}

extension EnvironmentValues {
    var textRoom: TextRoom { TextRoom(dynamicTypeSize) }
}
