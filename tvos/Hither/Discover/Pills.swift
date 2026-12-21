import HitherCore
import SwiftUI

/// Seerr's pill (`Badge`): a status in its own words on its own colour (DECISIONS 396, in place of 192's glyph and word
/// wherever there is room for words). Seerr's fill, the -500 step at 80%, puts its -100 words at about 3:1; the -700
/// step keeps the colour and reads from the sofa (`PolishTests` holds 4.5:1), with Seerr's -100 words. No outline (Tom,
/// 2026-12-20): Seerr's edges a see-through fill, and beside tvOS's glass a hard line reads as a button.
struct Pill: View {
    let words: String
    let colours: PillColours

    var body: some View {
        Text(words)
            // One size wherever a pill stands, whatever the line beside it is set in.
            .font(.caption.weight(.semibold))
            .foregroundStyle(colours.words)
            .lineLimit(1)
            .padding(.horizontal, 14)
            .padding(.vertical, 3)
            .background { Capsule().fill(colours.fill) }
    }
}

/// A pill's two colours (`Tokens` names them).
struct PillColours {
    let fill: Color
    let words: Color
}

extension BadgeKind {
    var pill: PillColours {
        switch self {
        case .success: Tokens.pillSuccess
        case .primary: Tokens.pillPrimary
        case .warning: Tokens.pillWarning
        case .danger: Tokens.pillDanger
        }
    }
}

/// Seerr's MOVIE and SERIES chip on a poster's top left, only where a row mixes the two (Tom, 2026-12-20: on every poster
/// of Popular Movies it is clutter). VoiceOver hears the kind in the lockup's value instead.
struct KindChip: View {
    let type: MediaType

    var body: some View {
        let colours = type == .movie ? Tokens.chipMovie : Tokens.chipSeries
        Text(type == .movie ? Words.movie : Words.seriesOne)
            .textCase(.uppercase)
            .font(.caption2.weight(.semibold))
            .foregroundStyle(colours.words)
            .lineLimit(1)
            .padding(.horizontal, 11)
            .padding(.vertical, 2)
            .background { Capsule().fill(colours.fill) }
            .accessibilityHidden(true)
    }
}
