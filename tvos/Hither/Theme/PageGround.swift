import SwiftUI

/// The page's ground (DECISIONS 396, 398): Seerr's slate, and Seerr's two brand colours as light behind its top, indigo from
/// the left and purple from the right, gone by half way down. The glass over it has a colour to carry. Still.
struct PageGround: View {
    var glows = true

    var body: some View {
        ZStack(alignment: .top) {
            Tokens.background
            if glows {
                ZStack {
                    RadialGradient(gradient: .eased(Tokens.accent, from: 0.42), center: .init(x: 0.28, y: -0.15), startRadius: 0, endRadius: 1050)
                    RadialGradient(gradient: .eased(Tokens.glowPurple, from: 0.30), center: .init(x: 0.80, y: -0.2), startRadius: 0, endRadius: 950)
                }
                // The space it is given, never a size of its own: a fixed 1920 by 1080 here made the root's stack the
                // screen's size, and the notice laid over it sat in the screen's corner, outside the safe area.
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .accessibilityHidden(true)
            }
        }
    }
}

extension Gradient {
    /// [colour] fading from one opacity to another along a smooth curve, [between] two points of the gradient's length. A
    /// straight fade stops dead, and the eye sees a line where it does.
    static func eased(_ colour: Color, from start: Double, to end: Double = 0, between: ClosedRange<Double> = 0...1) -> Gradient {
        Gradient(stops: (0...8).map { step in
            let t = Double(step) / 8
            let curve = t * t * (3 - 2 * t)
            return .init(color: colour.opacity(start + (end - start) * curve), location: between.lowerBound + (between.upperBound - between.lowerBound) * t)
        })
    }
}
