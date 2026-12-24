import SwiftUI
import UIKit

// The rules for buttons and glyphs (the review's X10, DECISIONS 246). `PolishTests` holds what a test can hold.
//
// 1. One `prominentButton()` per screen, indigo glass (`Tokens.accent`): the screen's main action. A button over a page
//    is `glassButton()` (`Glass.swift`, 398); every other is the system's own. No `.tint` on a form, a page or the app
//    (an app-wide tint blanks tvOS's buttons; a form's tint becomes its buttons' words).
// 2. Destructive by role, never by fill: `Button(role: .destructive)` in a form row or an alert, which tvOS draws as
//    red words on its own surface. No red fill.
// 3. Selection is the system's own control (a menu's tick, a picker, a list row). One fill says it too: the side
//    list's chosen row in indigo (`SideRow`), as Seerr's sidebar marks the page it is on (396). Nothing else.
// 4. Status colours on glyphs (`Glyph`) and on Seerr's pills (`Pill`, 396), and nowhere else. A glyph: the disc in Seerr's
//    colour, the mark in the colour that reads on it (white on indigo and red, black on yellow and green), a thin dark
//    ring round it. A pill: the colour's -700 step under its -100 words, 4.5:1 at least.
//
// The fills the plan left for later parts are gone: part 3 took Approve, Decline and Cancel Request into dialogs and
// the Issues and queue filters into the Library split's side list, and part 4 made Remove Admin Account a destructive
// row.

/// Hither's colours on tvOS (Tom, 2026-12-20: "tvos native look but still very seerr ui themed/feel", DECISIONS 396, in
/// place of 189's and 190's black and greys): Seerr's slate for the ground and every surface, its indigo, its status
/// colours; the structure, the focus and the controls stay tvOS's. They are Tailwind 3.4's default palette, with the
/// Tailwind name beside each; this is the one file that names a raw colour.
// glass-lint: allow-file fixed-colour: the theme's palette; the app is always dark, on Seerr's slate, so none has a light twin
enum Tokens {
    /// The page: gray-900, Seerr's `body`.
    static let background = Color(hex: 0x111827)
    /// The glow behind a page's top right (`PageGround`), beside the accent's at its left: purple-600, the other half of
    /// Seerr's brand gradient.
    static let glowPurple = Color(hex: 0x9333EA)
    /// A picture's place until it comes, a lockup with none, and a loading row's placeholders: one colour, a step up from
    /// the page (the review's F36: pictures sat on a lighter grey than the placeholders they replaced).
    static let placeholder = Color(hex: 0x1F2937)
    /// A card's ground, under a request's words and a sheet's rows: gray-800, Seerr's cards and modals.
    static let card = Color(hex: 0x1F2937)
    /// A plain surface on the page (the notices' banner where glass would not hold, DECISIONS 272): gray-700.
    static let surface = Color(hex: 0x374151)
    /// Words a step quieter than white where they lie on a picture or head a shelf: gray-300, Seerr's headings and
    /// attributes. The system's secondary is see-through and goes with a bright backdrop.
    static let quiet = Color(hex: 0xD1D5DB)
    /// Words a step quieter again (a caption, a section's header, a note): gray-400, Seerr's own, 7:1 on the page and 5.8:1
    /// on a card. Solid: the system's secondary is see-through, so it was a different grey on every ground.
    static let note = Color(hex: 0x9CA3AF)
    /// Seerr's brand gradient on a page's title (`.text-overseerr`): indigo-400 to purple-400.
    static let brand = LinearGradient(colors: [Color(hex: 0x818CF8), Color(hex: 0xC084FC)], startPoint: .topLeading, endPoint: .bottomTrailing)
    /// A text field at rest (`EntryField`): a dark wash of what is under it, set into the page, as the system draws its own (read
    /// off the screen on tvOS 26.5 and 27.2: `#101020` where the page is `#181829`; no glass, no blur, no edge). A light wash or
    /// glass stood off the page as a button does (DECISIONS 414).
    static let field = Color.black.opacity(0.28)
    /// A field's hint at rest: gray-400, Seerr's own placeholder, over 4.5:1 on the field (the system's own is about 2.6:1).
    static let fieldPrompt = Color(hex: 0x9CA3AF)
    /// A focused field (`EntryField`): the system's focused white (`#EBEBEB`, read off the screen), black words, and a
    /// placeholder that reads on it, 5.6:1 (the system's own was `#B7B7BD`, 1.7:1: Tom, M8 part 2).
    static let fieldFocused = Color(hex: 0xEBEBEB)
    static let fieldFocusedText = Color.black
    static let fieldFocusedPrompt = Color(hex: 0x5C5C61)

    /// The app's tint: Seerr's indigo-600, its primary buttons' colour.
    static let accent = Color(hex: 0x4F46E5)
    /// Seerr's indigo-400: the request sheet's info mark, legible on the sheet's dark ground.
    static let accentText = Color(hex: 0x818CF8)

    // Seerr's status colours (`StatusBadge`), for the status glyphs and nothing else. The -500 steps: the -600 fills
    // Seerr draws at 80% under white words read too dark as a glyph on black.
    static let success = Color(hex: 0x22C55E)         // green-500: available
    static let primary = Color(hex: 0x6366F1)         // indigo-500: requested, processing
    static let warning = Color(hex: 0xEAB308)         // yellow-500: pending
    static let danger = Color(hex: 0xEF4444)          // red-500: declined, failed, deleted
    /// A form's error words: Seerr's red-400. Its red-500 is 4.7:1 on the page and 3.9:1 on a card.
    static let errorText = Color(hex: 0xF87171)

    // Seerr's pills (`Pill`): the -700 step (yellow's -800) under the -100 words, no outline.
    static let pillSuccess = PillColours(fill: Color(hex: 0x15803D), words: Color(hex: 0xDCFCE7))
    static let pillPrimary = PillColours(fill: Color(hex: 0x4338CA), words: Color(hex: 0xE0E7FF))
    static let pillWarning = PillColours(fill: Color(hex: 0x854D0E), words: Color(hex: 0xFEF9C3))
    static let pillDanger = PillColours(fill: Color(hex: 0xB91C1C), words: Color(hex: 0xFEE2E2))
    /// The MOVIE chip, blue, and the SERIES chip, purple.
    static let chipMovie = PillColours(fill: Color(hex: 0x1D4ED8), words: .white)
    static let chipSeries = PillColours(fill: Color(hex: 0x7E22CE), words: .white)

    /// Under a QR code (`QRCode`): white, as a phone's camera needs it.
    static let codeGround = Color.white

    /// The title page's backdrop fades into the page through this, and the words over it keep their contrast.
    static let scrim = background
}

/// The ten-foot sizes, in points, after Apple's tvOS grid (HIG, "Layout": 80-point sides, 60 at top and bottom; six
/// posters across at 250 points, four 16:9 pictures at 410) rather than Android's dp doubled (DECISIONS 191).
enum Metrics {
    static let sideMargin: CGFloat = 80
    static let topMargin: CGFloat = 60
    /// Under a pushed page's title, to its content (`PageScaffold`).
    static let belowPageTitle: CGFloat = 40

    /// A poster lockup's picture: 2:3, six across.
    static let posterWidth: CGFloat = 250
    static let posterHeight: CGFloat = 375
    /// A backdrop lockup's picture (Recent Requests, a collection): 16:9, four across.
    static let backdropWidth: CGFloat = 410
    static let backdropHeight: CGFloat = 231
    /// A request's card (`RequestFace`): three across Discover, two across beside a side list; the poster on it.
    /// Three and their two gaps fill the 1760 between the margins: at 560 the third ran past the right one.
    static let requestWidth: CGFloat = 554
    static let requestListWidth: CGFloat = 596
    static let requestHeight: CGFloat = 264
    static let requestPoster: CGFloat = 144
    /// A portrait lockup's circle (Cast & Crew, a person in search).
    static let portrait: CGFloat = 200
    /// Between lockups in a row, and between rows of a grid.
    static let lockupGap: CGFloat = 48
    static let gridRowGap: CGFloat = 64
    /// A picture's corners, as tvOS rounds its lockups.
    static let imageRadius: CGFloat = 16
    /// The caption's room under a picture: the title and a subtitle line, with the gap the lifted picture needs.
    static let captionHeight: CGFloat = 96

    /// A shelf's header: the room above it, its line, the room under it. Under it, 40: a lifted lockup grows about 5%
    /// each way, and at 24 a focused poster came within 11 points of the header (the review's F31).
    static let aboveShelf: CGFloat = 36
    static let belowShelfTitle: CGFloat = 40

    /// Where something is typed (`EntryColumn`): the column's width, a field's and the button's, and the mark over it,
    /// small (the sign-in's mark was 520 points wide, the biggest thing in the app: the review's F34).
    static let entryWidth: CGFloat = 800
    static let entryMark: CGFloat = 176
    /// The sign-in column's top, under the safe area's 60: the whole form on the screen at rest, with where the server was
    /// found under its field and another way in at the foot (DECISIONS 400; at 100 that button ran past the safe area).
    static let entryTop: CGFloat = 60
    /// A field (`EntryField`): as high as the system's buttons and rows, 66, so the sign-in's fields and its button are one
    /// size (the system's own field is 70), its words 30 in from the capsule's ends.
    static let entryField: CGFloat = 66
    static let entryFieldInset: CGFloat = 30
    /// The system's text field under Hither's drawing of it: seen by the focus engine (which passes over a view under 1%),
    /// not by a person.
    static let entryFieldTrace: Double = 0.02

    /// A sheet of choices (`FormSheet`): wider than the system's 620, so its rows have room at their sides.
    static let sheetWidth: CGFloat = 800
    static let sheetHeight: CGFloat = 820
    static let sheetSide: CGFloat = 44
    /// The height for [rows] of 80 points between a sheet's title and its foot, at most the screen's inside its margins.
    static func sheetHeight(rows: Int) -> CGFloat { min(920, 350 + CGFloat(rows) * 80) }

    /// Over a `StateView`'s actions when it has no line under its words: the system puts its actions 35 points under a
    /// description and 6 under the words alone (measured, tvOS 26.5), so this makes up the difference.
    static let stateActionsLead: CGFloat = 29

    /// Settings' pages (`SettingsScaffold`), on Apple's Settings' lines: the list 780 points wide to the right safe
    /// edge, the picture in the middle of the 900 points left of it and level with the list's top, 80 between them.
    static let settingsList: CGFloat = 780
    static let settingsMarkArea: CGFloat = 900
    static let settingsGap: CGFloat = 80
    static let settingsMark: CGFloat = 260
}

extension Color {
    init(hex: UInt32, opacity: Double = 1) {
        self.init(
            .sRGB,
            red: Double((hex >> 16) & 0xFF) / 255,
            green: Double((hex >> 8) & 0xFF) / 255,
            blue: Double(hex & 0xFF) / 255,
            opacity: opacity
        )
    }
}
