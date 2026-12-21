import SwiftUI
import UIKit

/// Whether a dialog, an alert, a sheet or a full-screen cover is over the page, or still on its way out (DECISIONS 406).
/// While one is, focus asked for on the page under it is not kept: as the last of it goes, tvOS puts focus back where it was
/// before. The PIN takes about 0.5 s to go and a dialog 0.7 (measured, tvOS 26.5), so a fixed short wait lost the race.
///
/// Asked of the window's root alone, which presents them all. Not of the pages inside it: the Search tab keeps a search
/// controller presented for good, off the screen.
@MainActor
enum Covering {
    static var page: Bool {
        UIApplication.shared.connectedScenes
            .compactMap { ($0 as? UIWindowScene)?.keyWindow?.rootViewController }
            .contains { $0.presentedViewController?.viewIfLoaded?.window != nil }
    }

    /// Returns once nothing is over the page, and a moment after, when tvOS has given focus back; at once when nothing was,
    /// but for that moment. At most three seconds: a dialog opened meanwhile keeps its own focus.
    static func gone() async {
        let deadline = ContinuousClock.now + .seconds(3)
        while page, ContinuousClock.now < deadline {
            try? await Task.sleep(for: .milliseconds(50))
        }
        try? await Task.sleep(for: .milliseconds(150))
    }
}
