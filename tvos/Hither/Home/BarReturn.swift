import SwiftUI
import UIKit

/// Focus on the tab bar brings the page under it back to its top, so the bar is on the screen (DECISIONS 404). tvOS 26
/// does this itself when Menu goes from a page's content to the bar; tvOS 27 moves focus and leaves the page where it was,
/// with the bar still scrolled away and nothing on the screen in focus. Every tab page at once: whichever page the focus
/// came from is the one that scrolls.
struct BarReturn: ViewModifier {
    func body(content: Content) -> some View {
        if #available(tvOS 27, *) {
            content.onReceive(NotificationCenter.default.publisher(for: UIFocusSystem.didUpdateNotification)) { note in
                guard let context = note.userInfo?[UIFocusSystem.focusUpdateContextUserInfoKey] as? UIFocusUpdateContext else { return }
                Self.focusMoved(from: context.previouslyFocusedItem, to: context.nextFocusedItem)
            }
        } else {
            content
        }
    }

    private static func focusMoved(from: UIFocusItem?, to: UIFocusItem?) {
        guard let to, isInTabBar(to), let from, !isInTabBar(from), let page = pageScroll(of: from) else { return }
        let top = -page.adjustedContentInset.top
        guard page.contentOffset.y > top + 1 else { return }
        page.setContentOffset(CGPoint(x: page.contentOffset.x, y: top), animated: true)
    }

    private static func environments(of item: UIFocusItem) -> some Sequence<UIFocusEnvironment> {
        sequence(first: item as UIFocusEnvironment) { $0.parentFocusEnvironment }
    }

    private static func isInTabBar(_ item: UIFocusItem) -> Bool {
        environments(of: item).contains { $0 is UITabBar }
    }

    /// The page's own scroll view: the outermost that scrolls up and down (a shelf inside it scrolls sideways only).
    private static func pageScroll(of item: UIFocusItem) -> UIScrollView? {
        environments(of: item)
            .compactMap { $0 as? UIScrollView }
            .last { $0.contentSize.height + $0.adjustedContentInset.top + $0.adjustedContentInset.bottom > $0.bounds.height + 1 }
    }
}
