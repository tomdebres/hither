import HitherCore
import SwiftUI

/// A request as Seerr's own card (`RequestCard`; Tom, 2026-12-20, DECISIONS 397): the title's backdrop under slate, on it
/// the year, the title, a line (who asked, or when) and the status's pill, and the poster at its right. One picture to
/// tvOS: the whole card takes the system's highlight, as a poster does. Discover's Recent Requests, My Requests and the
/// approval queue all draw a request this way.
struct RequestFace<Line: View>: View {
    let title: RequestTitle?
    /// The title's name; nil while it is being read.
    let name: String?
    let badge: StatusBadge?
    var width: CGFloat = Metrics.requestWidth
    var titleId = "card title"
    @ViewBuilder var line: Line
    @Environment(\.textRoom) private var room

    var body: some View {
        LockupImage(url: title?.backdrop, width: width, height: room.requestHeight, overlayAlignment: .center) {
            ZStack {
                // Solid where the words start, clearing to the picture at its far side: at 95% to 60% all over it was neither
                // a card nor a picture (Tom, 2026-12-20).
                LinearGradient(
                    gradient: .eased(Tokens.card, from: 1, to: 0.25, between: 0.35...1),
                    startPoint: .leading, endPoint: .trailing
                )
                HStack(spacing: 20) {
                    VStack(alignment: .leading, spacing: 8) {
                        // Seerr's order. A title with no year keeps the line, so titles sit level along a row.
                        Text(title?.year ?? " ")
                            .font(.caption)
                            .foregroundStyle(Tokens.quiet)
                        Text(name ?? Words.loadingTitle)
                            .font(.body.bold())
                            .foregroundStyle(.white)
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)
                            .accessibilityIdentifier(name == nil ? "" : titleId)
                            // VoiceOver starts with the title, not the year over it.
                            .accessibilitySortPriority(1)
                        Spacer(minLength: 0)
                        line
                            .font(.caption)
                            .foregroundStyle(Tokens.quiet)
                            .lineLimit(1)
                        if let badge { StatusLabel(badge: badge) }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .redacted(reason: name == nil ? .placeholder : [])
                    ProxyImage(url: title?.poster)
                        .frame(width: Metrics.requestPoster, height: Metrics.requestPoster * 1.5)
                        .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                        .accessibilityHidden(true)
                }
                .padding(24)
            }
        }
    }
}

/// A request in a list (My Requests, the queue): Seerr's card with [line] under the title ("3 days ago by User 8"), or
/// [short] where the whole does not fit. VoiceOver reads the title, the status, the whole line and [details].
struct RequestLockup: View {
    let title: RequestTitle?
    let name: String?
    let badge: StatusBadge?
    let line: String?
    let short: String?
    let id: String
    let details: String?
    let onSelect: () -> Void

    var body: some View {
        Button(action: onSelect) {
            RequestFace(title: title, name: name, badge: badge, width: Metrics.requestListWidth) {
                ViewThatFits(in: .horizontal) {
                    Text(line ?? " ")
                    if let short { Text(short) }
                }
                .accessibilityElement(children: .combine)
                .accessibilityHidden(line == nil)
                .accessibilityIdentifier("card when")
            }
        }
        .lockupButton()
        .accessibilityElement(children: .contain)
        .accessibilityLabel(name ?? "")
        .accessibilityValue(Formats.join([badge?.text, line, details]) ?? "")
        .accessibilityIdentifier(id)
    }
}

/// A request card's place while its list loads.
struct PlaceholderRequest: View {
    var width: CGFloat = Metrics.requestWidth
    @Environment(\.textRoom) private var room

    var body: some View {
        RoundedRectangle(cornerRadius: Metrics.imageRadius, style: .continuous)
            .fill(Tokens.placeholder)
            .frame(width: width, height: room.requestHeight)
            .accessibilityHidden(true)
    }
}
