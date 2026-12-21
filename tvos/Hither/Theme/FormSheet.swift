import SwiftUI

/// A sheet of choices, as tvOS draws its own (the review's X6, F19): its title over the system's
/// rows in sections (choices, a field), the filter sheet's shape and its `List`: in a `Form` on tvOS 26.5 a focused
/// button row kept its white words on the light platter, as a switch's did (DECISIONS 270). Its one action is at its foot,
/// the screen's one prominent button; Menu closes the sheet, so there is no Cancel. A question with no choices is an
/// alert instead.
///
/// What the sheet is about (the title it asks for or reports on) stands under its title, since the sheet covers the page
/// that would say it; its action stays at its foot under the rows, whatever is scrolled (as the last row it showed as a
/// cut-off sliver: Tom, 2026-12-20). On the system's glass, so the page's colour comes through (DECISIONS 398).
struct FormSheet<Content: View, Foot: View>: View {
    let title: String
    /// What it is about, under the title, found as [subjectId].
    var subject: String?
    var subjectId = "sheet subject"
    let id: String
    /// Shorter where the choices are few: a sheet half empty looks unfinished.
    var height: CGFloat = Metrics.sheetHeight
    @ViewBuilder var content: Content
    @ViewBuilder var foot: Foot

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                List {
                    content
                }
                .modifier(SheetLook(title: title, subject: subject, subjectId: subjectId, fadesAtFoot: Foot.self == EmptyView.self))
                foot
            }
            .ignoresSafeArea()
        }
        .frame(width: Metrics.sheetWidth, height: height)
        .presentationSizing(.fitted)
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(id)
    }
}

extension FormSheet where Foot == EmptyView {
    init(_ title: String, id: String, @ViewBuilder content: () -> Content) {
        self.init(title: title, id: id, content: content) { EmptyView() }
    }
}

/// What each list in a `FormSheet` shares: its title over the list in Seerr's brand gradient, as its modals' titles are, and
/// room at the rows' sides. Not the system's navigation title: on tvOS 26 the rows scrolled up under it and the two read
/// through each other (270's note for Tom's eye), and a focused row ran to the sheet's very edge.
struct SheetLook: ViewModifier {
    let title: String
    var subject: String?
    var subjectId = "sheet subject"
    /// The list runs to the sheet's foot, with no action under it: its last line in sight fades there, not cut through.
    var fadesAtFoot = true

    func body(content: Content) -> some View {
        VStack(spacing: 0) {
            VStack(spacing: 4) {
                Text(title)
                    .font(.title3.bold())
                    .foregroundStyle(Tokens.brand)
                    .minimumScaleFactor(0.7)
                    .accessibilityAddTraits(.isHeader)
                    .accessibilityIdentifier("sheet title")
                if let subject {
                    Text(subject)
                        .font(.body)
                        .foregroundStyle(Tokens.quiet)
                        .accessibilityIdentifier(subjectId)
                }
            }
            .lineLimit(1)
            .padding(.top, 44)
            .padding(.bottom, 24)
            .padding(.horizontal, Metrics.sheetSide)
            content
                .modifier(RowRoom(foot: fadesAtFoot ? 90 : 0))
                .padding(.horizontal, Metrics.sheetSide)
        }
        .toolbar(.hidden, for: .navigationBar)
        .ignoresSafeArea()
    }
}

/// Room for a list's focused row, which tvOS draws wider than the list: the list's own clip cut its rounded ends off flat,
/// in the sheets and in Settings (Tom, 2026-12-20). What scrolls past the list's top or foot fades out instead of being
/// cut through.
struct RowRoom: ViewModifier {
    static let side: CGFloat = 40
    static let fade: CGFloat = 24
    /// How much of the list's own foot the fade takes as well.
    var foot: CGFloat = 0

    func body(content: Content) -> some View {
        content
            .scrollClipDisabled()
            .mask {
                VStack(spacing: 0) {
                    LinearGradient(colors: [.clear, .black], startPoint: .top, endPoint: .bottom).frame(height: Self.fade)
                    Color.black
                    LinearGradient(colors: [.black, .clear], startPoint: .top, endPoint: .bottom).frame(height: Self.fade + foot)
                }
                .padding(.horizontal, -Self.side)
                .padding(.vertical, -Self.fade)
            }
    }
}

/// A `FormSheet`'s foot: a sentence on what the action will do, where there is one, and the action, the screen's one
/// prominent button in the app's indigo (rule 1), as wide as the rows.
struct FormAction: View {
    let words: String
    let enabled: Bool
    let id: String
    var note: String?
    var noteId = "sheet note"
    let action: () -> Void

    var body: some View {
        VStack(spacing: 20) {
            if let note {
                Text(note)
                    .font(.caption)
                    .foregroundStyle(Tokens.note)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
                    .accessibilityIdentifier(noteId)
            }
            Button(action: action) {
                Text(words)
                    .prominentWords()
                    .frame(maxWidth: .infinity)
            }
            .prominentButton()
            .disabled(!enabled)
            .accessibilityIdentifier(id)
        }
        .padding(.top, 24)
        .padding(.bottom, 44)
        .padding(.horizontal, Metrics.sheetSide)
    }
}

/// A list's section header, in its own words' case wherever it is (the system sets them in capitals), with room under it
/// for a focused first row, which grows over it.
struct FormHeader: View {
    let words: String

    var body: some View {
        Text(words)
            .textCase(nil)
            .font(.caption.weight(.semibold))
            .foregroundStyle(Tokens.note)
            .padding(.bottom, 10)
    }
}

/// A choice in a `FormSheet`, as the filter sheet draws its own: the system's button row, its words left and a tick
/// right where it is on, Select to flip it. Not a `Toggle`: on tvOS 26.5 a switch's label in a sheet kept its white
/// words on the focused row's light platter (DECISIONS 270). The tick is the row's selected trait to VoiceOver.
struct FormChoice<Label: View>: View {
    let on: Bool
    /// Whether the row draws its tick when on: not where its status already says so (a season in the library).
    var ticks = true
    let id: String
    let action: () -> Void
    @ViewBuilder var label: Label

    var body: some View {
        Button(action: action) {
            HStack(spacing: 24) {
                label
                Spacer(minLength: 0)
                if on && ticks {
                    Image(systemName: "checkmark")
                        .accessibilityHidden(true)
                }
            }
        }
        .accessibilityValue(on ? "on" : "off")
        .accessibilityAddTraits(on ? .isSelected : [])
        .accessibilityIdentifier(id)
    }
}

/// One of a few, in a `FormSheet`: a row as tvOS's Settings draws a choice (its name left, the choice right), which
/// opens the choices as a list of their own with the current one ticked; Select on any goes back with it, Menu goes back
/// without. The filter sheet's Original Language. Not a `.navigationLink` `Picker`: on tvOS 26.5 its list kept white
/// words on the focused row's light platter, and Select on the ticked one did nothing (DECISIONS 270).
///
/// The row carries the choice as its accessibility value; the list is `"<id> list"`, each item in it `"<id>: <words>"`.
struct FormPick<Value: Hashable>: View {
    let title: String
    let choices: [(value: Value, words: String)]
    let selection: Value
    let id: String
    let onPick: (Value) -> Void

    var body: some View {
        let chosen = choices.first { $0.value == selection }?.words ?? ""
        NavigationLink {
            FormPickList(title: title, choices: choices, selection: selection, id: id, onPick: onPick)
        } label: {
            LabeledContent(title) { Text(chosen) }
        }
        .accessibilityValue(chosen)
        .accessibilityIdentifier(id)
    }
}

private struct FormPickList<Value: Hashable>: View {
    let title: String
    let choices: [(value: Value, words: String)]
    let selection: Value
    let id: String
    let onPick: (Value) -> Void

    @Environment(\.dismiss) private var dismiss

    var body: some View {
        List {
            ForEach(choices, id: \.value) { choice in
                FormChoice(on: choice.value == selection, id: "\(id): \(choice.words)", action: {
                    if choice.value != selection { onPick(choice.value) }
                    dismiss()
                }) {
                    Text(choice.words)
                }
            }
        }
        .modifier(SheetLook(title: title))
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("\(id) list")
    }
}
