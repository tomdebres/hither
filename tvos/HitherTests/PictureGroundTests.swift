import HitherCore
import SwiftUI
import XCTest
@testable import Hither

/// The picture in the page's ground (DECISIONS 416): how it is painted and when it comes.
@MainActor
final class PictureGroundTests: XCTestCase {
    // MARK: How it is painted

    private static let slate = Dots.RGB(17, 24, 39)

    /// One colour, [width] by [height].
    private nonisolated static func plain(_ r: Double, _ g: Double, _ b: Double, width: Int = 192, height: Int = 80) -> CGImage {
        let context = CGContext(data: nil, width: width, height: height, bitsPerComponent: 8, bytesPerRow: 0,
                                space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue)!
        context.setFillColor(CGColor(srgbRed: r, green: g, blue: b, alpha: 1))
        context.fill(CGRect(x: 0, y: 0, width: width, height: height))
        return context.makeImage()!
    }

    /// The whole page's ground as the TV draws it, [picture] at rest in it.
    private func ground(_ look: PictureLook, _ picture: CGImage?) throws -> Dots {
        let ground = PictureGround(look, fade: 0)
        if let picture { ground.show(try XCTUnwrap(look.paint(picture)), from: "a", still: true) }
        let renderer = ImageRenderer(content: PageGround(picture: AnyView(PictureStrip(ground: ground))).frame(width: 1920, height: 1080))
        renderer.scale = 1
        return try XCTUnwrap(renderer.cgImage.flatMap(Dots.init))
    }

    /// Discover's: a dim red picture shows at the top, under the lights, and is gone by half of the way down (423), where the
    /// ground is the one every page has, with no edge where the strip ends.
    func testTheBandShowsAtTheTopAndEndsInTheGround() throws {
        let bare = try ground(.band, nil), red = try ground(.band, Self.plain(0.4, 0, 0))
        for x in [100, 960, 1800] {
            XCTAssertGreaterThan(red.at(x, 20).r - bare.at(x, 20).r, 25, "red at the top, x \(x): \(red.at(x, 20)) on \(bare.at(x, 20))")
            XCTAssertGreaterThan(red.at(x, 300).r - bare.at(x, 300).r, 10, "still there past a quarter, x \(x): \(red.at(x, 300)) on \(bare.at(x, 300))")
            for y in [536, 539, 540, 541, 700, 1000] {
                XCTAssertLessThanOrEqual(red.at(x, y).far(from: bare.at(x, y)), 2, "the ground itself at \(x), \(y): \(red.at(x, y)), \(bare.at(x, y))")
            }
        }
        // The lights are over it: the same black picture is bluer under the indigo light than away from both.
        let black = try ground(.band, Self.plain(0, 0, 0))
        XCTAssertGreaterThan(black.at(540, 5).b - black.at(10, 260).b, 20, "the indigo light over the picture")
    }

    /// Words read on the brightest picture there can be: white 4.5:1 and more, and the greys that stand there. A dark
    /// picture is left as it is.
    func testABrightPictureIsDimmedUntilWordsRead() throws {
        let band = try ground(.band, Self.plain(1, 1, 1))
        let white = Dots.RGB(255, 255, 255), quiet = Dots.RGB(0xD1, 0xD5, 0xDB)
        for x in stride(from: 80, to: 1840, by: 80) {
            for y in stride(from: 60, through: 240, by: 20) {
                XCTAssertGreaterThan(white.contrast(band.at(x, y)), 4.5, "a tab at \(x), \(y)")
                XCTAssertGreaterThan(quiet.contrast(band.at(x, y)), 3, "a shelf's header, bold, at \(x), \(y)")
            }
        }
        // 0.4 of red, 90% of it at 65%, is what a dark picture keeps: nothing taken from it.
        let strip = try XCTUnwrap(PictureLook.band.paint(Self.plain(0.4, 0, 0)).flatMap(Dots.init))
        let red: Double = 0.4 * 255 * 0.65
        let mixed: Double = 0.9 * red + 0.1 * 17
        XCTAssertEqual(Double(strip.at(960, 5).r), mixed, accuracy: 2)
    }

    /// A picture higher than the band is cropped from its top.
    func testWhereThePictureIsCropped() throws {
        // Red over green over blue, a third each, twice as high as wide.
        let context = CGContext(data: nil, width: 96, height: 192, bitsPerComponent: 8, bytesPerRow: 0,
                                space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue)!
        for (at, colour) in [CGColor(srgbRed: 0, green: 0, blue: 0.5, alpha: 1), CGColor(srgbRed: 0, green: 0.3, blue: 0, alpha: 1),
                             CGColor(srgbRed: 0.5, green: 0, blue: 0, alpha: 1)].enumerated() {
            context.setFillColor(colour)
            context.fill(CGRect(x: 0, y: 64 * at, width: 96, height: 64))
        }
        let picture = context.makeImage()!
        let band = try XCTUnwrap(PictureLook.band.paint(picture).flatMap(Dots.init))
        XCTAssertGreaterThan(band.at(960, 5).r, band.at(960, 5).g + 30, "the band has the picture's top: \(band.at(960, 5))")
    }

    // MARK: When it comes

    /// The addresses asked for, and a picture for each, but those named.
    private final class Asked: @unchecked Sendable {
        private let lock = NSLock()
        private var urls: [String] = []
        var missing: Set<String> = []
        var all: [String] { lock.withLock { urls } }
        func paint(_ url: String) -> CGImage? {
            lock.withLock { urls.append(url) }
            return missing.contains(url) ? nil : PictureGroundTests.plain(0, 0, 0, width: 2, height: 2)
        }
    }

    /// Focus running along a row asks for nothing; the title it rests on is asked for once. A stop with no picture keeps it.
    func testOnlyARestedTitleIsAskedFor() async throws {
        let asked = Asked()
        let picture = FocusedPicture(rest: .milliseconds(300)) { url, _ in asked.paint(url) }
        for title in ["a", "b", "c"] {
            let passing = Task { await picture.follow(title, still: true) }
            try await Task.sleep(for: .milliseconds(40))
            passing.cancel()
            await passing.value
        }
        XCTAssertEqual(asked.all, [], "a run asks for nothing")
        await picture.follow("d", still: true)
        XCTAssertEqual(asked.all, ["d"])
        XCTAssertEqual(picture.ground.url, "d")
        await picture.follow(nil, still: true)
        XCTAssertEqual(picture.ground.url, "d", "See More, the tabs: the last picture stays")
        await picture.follow("d", still: true)
        XCTAssertEqual(asked.all, ["d"], "back on it: nothing asked again")
        asked.missing = ["e"]
        await picture.follow("e", still: true)
        XCTAssertEqual(picture.ground.url, "d", "one that will not come changes nothing")
    }

    /// Reduce Motion cuts; otherwise the last picture stays under the one fading in.
    func testReduceMotionCuts() throws {
        let ground = PictureGround(.band, fade: 20)
        let window = UIWindow(windowScene: try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first))
        window.rootViewController = UIHostingController(rootView: PictureStrip(ground: ground))
        window.isHidden = false
        defer { window.isHidden = true }
        let image = Self.plain(0, 0, 0, width: 2, height: 2)
        func settle() { RunLoop.main.run(until: Date().addingTimeInterval(0.3)) }
        settle()
        ground.show(image, from: "a", still: true)
        settle()
        ground.show(image, from: "b", still: false)
        settle()
        XCTAssertEqual(ground.pictures.map(\.url), ["a", "b"], "one fading in over the last")
        ground.show(image, from: "c", still: true)
        XCTAssertEqual(ground.pictures.map(\.url), ["c"], "a cut leaves nothing under it")
    }

    /// A backdrop is 6 MB and the loader's memory counts pictures, not bytes: its painted strip is kept, not the picture.
    func testABackdropIsNotKeptDecoded() async throws {
        let fake = try XCTUnwrap(ProcessInfo.processInfo.environment["HITHER_FAKE_SEERR"], "run the tests through scripts/tvos-app")
        let url = try XCTUnwrap(URL(string: fake + "/imageproxy/tmdb/t/p/w1920_and_h800_multi_faces/a.jpg")), size = CGSize(width: 1920, height: 800)
        let image = await ImageLoader.shared.image(url, filling: size, keep: false)
        XCTAssertNotNil(image)
        XCTAssertNil(ImageLoader.shared.kept(url, filling: size))
    }
}

/// An image's dots, eight bits each, from the top left.
private struct Dots {
    struct RGB: CustomStringConvertible {
        let r: Int, g: Int, b: Int
        init(_ r: Int, _ g: Int, _ b: Int) { (self.r, self.g, self.b) = (r, g, b) }

        var description: String { String(format: "#%02X%02X%02X", r, g, b) }
        func far(from other: RGB) -> Int { max(abs(r - other.r), abs(g - other.g), abs(b - other.b)) }

        private var luminance: Double {
            func linear(_ c: Int) -> Double {
                let v = Double(c) / 255
                return v <= 0.03928 ? v / 12.92 : pow((v + 0.055) / 1.055, 2.4)
            }
            return 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b)
        }

        /// WCAG's contrast ratio.
        func contrast(_ other: RGB) -> Double {
            (max(luminance, other.luminance) + 0.05) / (min(luminance, other.luminance) + 0.05)
        }
    }

    private let width: Int
    private let bytes: [UInt8]

    init?(_ image: CGImage) {
        width = image.width
        var bytes = [UInt8](repeating: 0, count: 4 * image.width * image.height)
        let drawn = bytes.withUnsafeMutableBytes { buffer -> Bool in
            guard let context = CGContext(data: buffer.baseAddress, width: image.width, height: image.height, bitsPerComponent: 8,
                                          bytesPerRow: 4 * image.width, space: CGColorSpace(name: CGColorSpace.sRGB)!,
                                          bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue) else { return false }
            context.draw(image, in: CGRect(x: 0, y: 0, width: image.width, height: image.height))
            return true
        }
        guard drawn else { return nil }
        self.bytes = bytes
    }

    func at(_ x: Int, _ y: Int) -> RGB {
        let at = 4 * (y * width + x)
        return RGB(Int(bytes[at]), Int(bytes[at + 1]), Int(bytes[at + 2]))
    }
}
