import SwiftUI

/// The page's ground (DECISIONS 396, 398): Seerr's slate, and Seerr's two brand colours as light behind its top, indigo from
/// the left and purple from the right, gone by half way down. The glass over it has a colour to carry. Still. A page's
/// picture (`PictureGround`: Discover's) lies between the slate and the lights (DECISIONS 416).
struct PageGround: View {
    var glows = true
    var picture: AnyView?

    /// One of the two lights, in shares of the screen; its reach is in points of tvOS's 1920.
    struct Light {
        let colour: Color
        let strength: Double
        let x: Double, y: Double
        let reach: Double

        /// [under], a colour at (x, y) in shares of the screen, with this light over it (`Gradient.eased`'s own curve).
        func over(_ under: SIMD3<Double>, x atX: Double, y atY: Double) -> SIMD3<Double> {
            let away = (pow((atX - x) * 1920, 2) + pow((atY - y) * 1080, 2)).squareRoot()
            let t = min(1, away / reach)
            let alpha = strength * (1 - t * t * (3 - 2 * t))
            let own = colour.resolve(in: EnvironmentValues())
            return under * (1 - alpha) + SIMD3(Double(own.red), Double(own.green), Double(own.blue)) * alpha
        }
    }

    static let lights = [
        Light(colour: Tokens.accent, strength: 0.42, x: 0.28, y: -0.15, reach: 1050),
        Light(colour: Tokens.glowPurple, strength: 0.30, x: 0.80, y: -0.2, reach: 950),
    ]

    var body: some View {
        ZStack(alignment: .top) {
            Tokens.background
            if let picture { picture }
            if glows {
                ZStack {
                    ForEach(Self.lights.indices, id: \.self) { at in
                        let light = Self.lights[at]
                        RadialGradient(
                            gradient: .eased(light.colour, from: light.strength), center: .init(x: light.x, y: light.y),
                            startRadius: 0, endRadius: light.reach
                        )
                    }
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
