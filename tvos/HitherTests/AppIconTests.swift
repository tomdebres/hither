import UIKit
import XCTest
@testable import Hither

/// The app icon and the Top Shelf images (DECISIONS 214), written by `scripts/tvos-icons` from docs/brand. actool names
/// them in the built Info.plist only when the build points at the brand assets, and upload validation refuses a tvOS
/// build without them.
final class AppIconTests: XCTestCase {
    func testTheIconAndTheTopShelfImagesAreInTheBuild() throws {
        let info = try XCTUnwrap(Bundle.main.infoDictionary)
        let icons = try XCTUnwrap(info["CFBundleIcons"] as? [String: Any], "no CFBundleIcons: the build has no app icon")
        XCTAssertEqual(icons["CFBundlePrimaryIcon"] as? String, "App Icon")
        let shelf = try XCTUnwrap(info["TVTopShelfImage"] as? [String: Any], "no TVTopShelfImage: the build has no Top Shelf image")
        XCTAssertEqual(shelf["TVTopShelfPrimaryImage"] as? String, "Top Shelf Image")
        XCTAssertEqual(shelf["TVTopShelfPrimaryImageWide"] as? String, "Top Shelf Image Wide")
        // The images at tvOS's sizes, in points.
        XCTAssertEqual(UIImage(named: "Top Shelf Image")?.size, CGSize(width: 1920, height: 720))
        XCTAssertEqual(UIImage(named: "Top Shelf Image Wide")?.size, CGSize(width: 2320, height: 720))
    }

    /// The ground is the app's own (DECISIONS 408): indigo light behind its top left, purple behind its top right, and the
    /// flat dark at its foot, read in the right corner: the indigo still reaches the middle.
    func testTheTopShelfHasTheAppsGlow() throws {
        let shelf = try XCTUnwrap(UIImage(named: "Top Shelf Image")?.cgImage)
        let indigo = try colour(of: shelf, x: 0.28, y: 0.01), purple = try colour(of: shelf, x: 0.8, y: 0.01), foot = try colour(of: shelf, x: 0.99, y: 0.99)
        XCTAssertGreaterThan(indigo.blue, foot.blue + 40, "indigo at the top left: \(indigo), the foot \(foot)")
        XCTAssertGreaterThan(purple.red, foot.red + 20, "purple at the top right: \(purple), the foot \(foot)")
        XCTAssertGreaterThan(purple.red, indigo.red, "purple right of indigo: \(purple), \(indigo)")
        for (part, want) in [(foot.red, 0x13), (foot.green, 0x19), (foot.blue, 0x28)] { XCTAssertEqual(part, want, accuracy: 2, "the foot: \(foot)") }
    }

    /// The colour at ([x], [y]), shares of the picture from its top left.
    private func colour(of image: CGImage, x: Double, y: Double) throws -> (red: Int, green: Int, blue: Int) {
        let pixel = try XCTUnwrap(image.cropping(to: CGRect(x: Int(Double(image.width) * x), y: Int(Double(image.height) * y), width: 1, height: 1)))
        var bytes = [UInt8](repeating: 0, count: 4)
        let context = try XCTUnwrap(CGContext(data: &bytes, width: 1, height: 1, bitsPerComponent: 8, bytesPerRow: 4,
                                              space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue))
        context.draw(pixel, in: CGRect(x: 0, y: 0, width: 1, height: 1))
        return (Int(bytes[0]), Int(bytes[1]), Int(bytes[2]))
    }
}
