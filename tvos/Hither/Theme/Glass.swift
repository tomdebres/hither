import SwiftUI

// Liquid Glass is for what floats over a page: its buttons, its sheets (DECISIONS 398). What is read (a pill, a chip, a
// request's card, a picture) is solid, in Seerr's colours. Every button Hither styles itself goes through these, and each
// says its shape: a tester's Apple TV drew Sign In with squarer corners than the fields over it, where the simulators' glass is
// a capsule unasked (DECISIONS 414).

extension View {
    /// The screen's main action (rule 1): Seerr's indigo in the system's glass, white words.
    func prominentButton() -> some View {
        modifier(ProminentGlass())
    }

    /// Any other button that floats over the page. Over a picture its glass holds some slate, so its words read on a bright
    /// one; over the plain ground ([overPicture] false) it holds none, as a menu's glass takes no tint and the two would
    /// not match side by side.
    func glassButton(overPicture: Bool = true) -> some View {
        buttonStyle(.glass(overPicture ? .regular.tint(Tokens.surface.opacity(0.55)) : .regular)).buttonBorderShape(.capsule)
    }
}

extension View {
    /// A side list's row, indigo while it is the chosen one, as Seerr's sidebar marks the page it is on (rule 3's one
    /// exception, DECISIONS 396); the system's white platter takes its place with focus. One style whichever it is: an `if`
    /// between two made the row a new button as it was chosen, and focus fell from it to the list's first row (398).
    func sideRowGlass(chosen: Bool) -> some View {
        buttonStyle(.glass(.regular.tint(chosen ? Tokens.accent : Tokens.surface.opacity(0.55)))).buttonBorderShape(.capsule)
    }
}

/// Indigo while it can be pressed; the system leaves a tinted glass button bright when it is disabled, so then its glass is
/// plain slate.
private struct ProminentGlass: ViewModifier {
    @Environment(\.isEnabled) private var enabled

    func body(content: Content) -> some View {
        content.buttonStyle(.glass(.regular.tint(enabled ? Tokens.accent : Tokens.surface.opacity(0.35)))).buttonBorderShape(.capsule)
    }
}

extension View {
    /// The words of a prominent button that can be disabled, on its label. tvOS 26.5 leaves a glass button's words as dim as
    /// they were disabled once it can be pressed, until focus has been on it: "Request 2 Seasons" at half white.
    func prominentWords() -> some View {
        modifier(ProminentWords())
    }
}

private struct ProminentWords: ViewModifier {
    @Environment(\.isEnabled) private var enabled
    @Environment(\.isFocused) private var focused

    func body(content: Content) -> some View {
        content.foregroundStyle(focused ? Color.black : enabled ? .white : Tokens.note)
    }
}
