import CoreGraphics
import Observation
import SwiftUI

/// How a picture lies in the page's ground, between the slate and the lights (`PageGround`): what Tom picked on
/// 21 December 2026, in the numbers Android's `PictureLook` has (DECISIONS 412, 416, 423).
struct PictureLook: Sendable {
    /// How much of the screen's height it covers, from the top.
    let share: Double
    /// The picture's brightness under the slate.
    let brightness: Double
    /// How much slate lies over it, evenly spaced from its top to its foot. Solid at the foot, so it ends in no edge.
    let slate: [Double]
    /// Where words stand on it, shares of the screen's height, and the most light behind them (WCAG's luminance).
    let words: ClosedRange<Double>
    let limit: Double

    /// Discover's: the focused title's, across the top only, at 65% brightness and 90% strength, gone between 7% and half of
    /// the screen's height, behind the first shelf's posters (423). On the brightest the first shelf's header keeps 3.9:1 and the tabs' white 5.8:1.
    static let band = PictureLook(
        share: 0.5, brightness: 0.65,
        slate: (0...32).map { step in
            let t = max(0, (Double(step) / 32 - 0.07 / 0.5) / (1 - 0.07 / 0.5))
            return 0.1 + 0.9 * t * t * (3 - 2 * t)
        },
        words: 0.05...0.23, limit: 0.132
    )
}

extension PictureLook {
    /// The size a ground is painted for: tvOS's points, a 1080p panel's own pixels. A 4K one draws it at twice its size,
    /// as it does TMDB's widest picture.
    static let screen = CGSize(width: 1920, height: 1080)
    private static let dimmest = 0.2

    /// [picture] painted into one opaque strip, so a frame pays for one texture however much was done to it. A picture
    /// brighter than its words can stand is dimmed until they read, tried on a small copy.
    func paint(_ picture: CGImage, for screen: CGSize = screen) -> CGImage? {
        let trial = CGSize(width: 160, height: (160 * screen.height / screen.width).rounded())
        var dim = 1.0
        while dim > Self.dimmest {
            guard let context = strip(picture, for: trial, dim: dim) else { return nil }
            if light(behindTheWordsOf: context, screen: trial) <= limit { break }
            dim *= 0.9
        }
        return strip(picture, for: screen, dim: dim)?.makeImage()
    }

    private func strip(_ picture: CGImage, for screen: CGSize, dim: Double) -> CGContext? {
        let width = screen.width, height = (screen.height * share).rounded()
        // The GPU's own order of bytes, and no alpha: nothing under it is blended.
        guard let sRGB = CGColorSpace(name: CGColorSpace.sRGB),
              let context = CGContext(
                  data: nil, width: Int(width), height: Int(height), bitsPerComponent: 8, bytesPerRow: 0, space: sRGB,
                  bitmapInfo: CGBitmapInfo.byteOrder32Little.rawValue | CGImageAlphaInfo.noneSkipFirst.rawValue
              ) else { return nil }
        let whole = CGRect(x: 0, y: 0, width: width, height: height)
        let ground = UIColor(Tokens.background)
        context.setFillColor(ground.cgColor)
        context.fill(whole)
        let from = CGSize(width: picture.width, height: picture.height)
        // The picture fills the width from the screen's top (a title page's 1920 by 800). Core Graphics counts up from the foot.
        let drawn = CGSize(width: width, height: from.height * width / from.width)
        context.interpolationQuality = .high
        context.draw(picture, in: CGRect(origin: CGPoint(x: 0, y: height - drawn.height), size: drawn))
        context.setFillColor(CGColor(srgbRed: 0, green: 0, blue: 0, alpha: 1 - brightness * dim))
        context.fill(whole)
        let shades = slate.map { ground.withAlphaComponent($0).cgColor } as CFArray
        guard let shade = CGGradient(colorsSpace: sRGB, colors: shades, locations: nil) else { return nil }
        context.drawLinearGradient(shade, start: CGPoint(x: 0, y: height), end: .zero, options: [])
        return context
    }

    /// The light 95 in 100 of the points behind the words stay under, with the page's two lights over the strip.
    private func light(behindTheWordsOf context: CGContext, screen: CGSize) -> Double {
        guard let data = context.data else { return 0 }
        let bytes = data.assumingMemoryBound(to: UInt8.self)
        let rows = Int(screen.height * words.lowerBound)..<min(context.height, Int(screen.height * words.upperBound))
        var found: [Double] = []
        for y in rows {
            for x in 0..<context.width {
                let at = y * context.bytesPerRow + 4 * x
                var colour = SIMD3(Double(bytes[at + 2]), Double(bytes[at + 1]), Double(bytes[at])) / 255
                for light in PageGround.lights {
                    colour = light.over(colour, x: (Double(x) + 0.5) / screen.width, y: (Double(y) + 0.5) / screen.height)
                }
                found.append(Self.luminance(colour))
            }
        }
        return found.isEmpty ? 0 : found.sorted()[found.count * 95 / 100]
    }

    /// WCAG's relative luminance.
    private static func luminance(_ colour: SIMD3<Double>) -> Double {
        func linear(_ v: Double) -> Double { v <= 0.03928 ? v / 12.92 : pow((v + 0.055) / 1.055, 2.4) }
        return 0.2126 * linear(colour.x) + 0.7152 * linear(colour.y) + 0.0722 * linear(colour.z)
    }
}

/// Fetches a picture and paints it for a look, off the main thread; nil when it would not come. Kept on disk with every
/// other picture but not in memory: what is kept there is the painted strip, and the posters need the room.
typealias PicturePaint = @Sendable (_ url: String, _ look: PictureLook) async -> CGImage?

private let paintedFromTheServer: PicturePaint = { url, look in
    guard let address = URL(string: url) else { return nil }
    let size = CGSize(width: PictureLook.screen.width, height: 800)
    guard let picture = await ImageLoader.shared.image(address, filling: size, keep: false)?.cgImage else { return nil }
    return await Task.detached(priority: .utility) { look.paint(picture) }.value
}

/// The picture in a page's ground: the one there, and one fading in over it.
@MainActor
@Observable
final class PictureGround {
    struct Painted: Identifiable {
        let id: Int
        let url: String
        let image: CGImage
    }

    let look: PictureLook
    /// From the back to the front: one at rest, two while the front one fades in.
    private(set) var pictures: [Painted] = []
    private let fade: Double
    private var count = 0

    init(_ look: PictureLook, fade: Double) {
        self.look = look
        self.fade = fade
    }

    var url: String? { pictures.last?.url }

    /// Fades [image] in over the last, which goes once it is covered. With Reduce Motion ([still]) it is a cut.
    func show(_ image: CGImage, from url: String, still: Bool) {
        count += 1
        let id = count
        let painted = Painted(id: id, url: url, image: image)
        guard !still else {
            pictures = [painted]
            return
        }
        withAnimation(.easeInOut(duration: fade * Motion.scale)) {
            pictures.append(painted)
        } completion: { [weak self] in
            guard let self, let at = pictures.firstIndex(where: { $0.id == id }) else { return }
            pictures.removeFirst(at)
        }
    }
}

/// Draws [ground]'s picture where its look has it. A view of its own: a fade draws this again and nothing on the page.
struct PictureStrip: View {
    let ground: PictureGround

    var body: some View {
        GeometryReader { space in
            ZStack {
                ForEach(ground.pictures) { picture in
                    Image(decorative: picture.image, scale: 1)
                        .resizable()
                        .transition(.asymmetric(insertion: .opacity, removal: .identity))
                }
            }
            .frame(width: space.size.width, height: space.size.height * ground.look.share)
        }
    }
}

/// Discover's picture: the focused title's, once focus has rested on it for half a second (Tom's pick), so a run along a
/// row asks the server for nothing. A stop with no picture (See More, the tab bar, a title without a backdrop) leaves the
/// last one, so the page's top never blinks out on the way to the tabs.
@MainActor
final class FocusedPicture {
    let ground = PictureGround(.band, fade: 0.4)
    private let rest: Duration
    private let paint: PicturePaint

    init(rest: Duration = .milliseconds(500), paint: PicturePaint? = nil) {
        self.rest = rest
        self.paint = paint ?? paintedFromTheServer
    }

    /// Focus is on a title with [url]'s picture. Cancelled as focus moves on.
    func follow(_ url: String?, still: Bool) async {
        guard let url, url != ground.url else { return }
        try? await Task.sleep(for: rest)
        guard !Task.isCancelled, let image = await paint(url, ground.look), !Task.isCancelled else { return }
        ground.show(image, from: url, still: still)
    }
}

/// Discover's ground: it alone watches which picture the focused title has, so no row is drawn again for it.
struct FocusedPictureStrip: View {
    let model: DiscoverModel
    @Environment(\.accessibilityReduceMotion) private var still

    var body: some View {
        PictureStrip(ground: model.picture.ground)
            .task(id: model.focusedBackdrop) { await model.picture.follow(model.focusedBackdrop, still: still) }
    }
}
