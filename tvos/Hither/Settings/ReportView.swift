import CoreImage.CIFilterBuiltins
import HitherCore
import SwiftUI

/// Settings › Report a Problem with Hither (Android's `ReportScreen`, DECISIONS 407), laid out as Settings' other pages
/// (`SettingsScaffold`): the QR code where the mark stands; beside it the three things the form on the phone is filled in
/// with, and what to know before writing: anyone can read it, what to do without a GitHub account, and that a film's or
/// series' problem goes to the server's owner instead (Report an Issue, DECISIONS 106). Hither opens and sends nothing:
/// the person scans, writes and submits. Focus is on Done, as nothing else here does anything.
struct ReportView: View {
    let report: ProblemReport
    let onDone: () -> Void
    @FocusState private var done: Bool

    init(report: ProblemReport = .thisAppleTV, onDone: @escaping () -> Void) {
        self.report = report
        self.onDone = onDone
    }

    var body: some View {
        PageScaffold(.pushed(Words.reportProblem), id: "page Report") {
            SettingsScaffold(mark: .code(report.link, caption: Words.reportScan), markId: "problem code") {
                Section {
                    row(Words.appName, report.version, id: "report version")
                    row(Words.reportDevice, report.device, id: "report device")
                    row(Words.reportSystem, report.system, id: "report system")
                } header: {
                    FormHeader(words: Words.reportFilledIn)
                        .accessibilityIdentifier("report filled in")
                } footer: {
                    Text(Words.reportPublic)
                        .foregroundStyle(Tokens.note)
                        .accessibilityIdentifier("report public")
                }
                Section {
                    Button(Words.done, action: onDone)
                        .focused($done)
                        .accessibilityIdentifier("report done")
                } footer: {
                    VStack(alignment: .leading, spacing: 20) {
                        Text(Words.reportNoAccount)
                            .accessibilityIdentifier("report no account")
                        Text(Words.reportTitles)
                            .accessibilityIdentifier("report titles")
                    }
                    .foregroundStyle(Tokens.note)
                }
            }
        }
        .defaultFocus($done, true)
    }

    private func row(_ label: String, _ value: String, id: String) -> some View {
        LabeledContent(label) {
            Text(value).lineLimit(1)
        }
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier(id)
    }
}

/// A link as a QR code to scan from the sofa: black on white whatever the page, every module the same whole number of
/// points (a stretched image makes some wider than others), with the four modules of white the standard asks for around
/// it. The lowest error correction: a screen is not torn or smudged, and fewer, larger modules read from further away.
struct QRCode: View {
    let link: String
    /// The code's own side at most, with the one module of edge Core Image draws: 12 points a module for an Apple TV 4K's
    /// link, a panel of 636 with its white edge.
    static let side: CGFloat = 570

    var body: some View {
        if let code = Self.image(link) {
            let module = (Self.side / CGFloat(code.width)).rounded(.down)
            Image(decorative: code, scale: 1)
                .interpolation(.none)
                .resizable()
                .frame(width: module * CGFloat(code.width), height: module * CGFloat(code.height))
                // Core Image draws one module of the edge itself.
                .padding(module * 3)
                .background(Tokens.codeGround, in: RoundedRectangle(cornerRadius: Metrics.imageRadius, style: .continuous))
        }
    }

    /// The code, one pixel a module.
    static func image(_ link: String) -> CGImage? {
        let filter = CIFilter.qrCodeGenerator()
        filter.message = Data(link.utf8)
        filter.correctionLevel = "L"
        return filter.outputImage.flatMap { CIContext().createCGImage($0, from: $0.extent) }
    }
}

extension ProblemReport {
    /// This Hither on this Apple TV: the version with its build (two TestFlight builds can share a version), the model and
    /// tvOS's version. Never the Apple TV's own name, which can be a person's or a room's.
    static var thisAppleTV: ProblemReport {
        let build = Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "?"
        return ProblemReport(version: "\(AboutView.version) (\(build))", device: AppleTVModel.name(AppleTVModel.identifier), system: "tvOS \(UIDevice.current.systemVersion)")
    }
}

/// Which Apple TV this is, in Apple's words for it.
enum AppleTVModel {
    /// "AppleTV14,1"; the simulator says which it stands for in its environment (its own machine is the Mac's).
    static var identifier: String {
        #if targetEnvironment(simulator)
        if let simulated = ProcessInfo.processInfo.environment["SIMULATOR_MODEL_IDENTIFIER"] { return simulated }
        #endif
        var info = utsname()
        uname(&info)
        return withUnsafeBytes(of: &info.machine) { String(decoding: $0.prefix { $0 != 0 }, as: UTF8.self) }
    }

    /// A model that came after this build reads as its identifier, which still says which it is.
    static func name(_ identifier: String) -> String {
        switch identifier {
        case "AppleTV5,3": "Apple TV HD"
        case "AppleTV6,2": "Apple TV 4K (1st generation)"
        case "AppleTV11,1": "Apple TV 4K (2nd generation)"
        case "AppleTV14,1": "Apple TV 4K (3rd generation)"
        case "AppleTV18,1": "Apple TV 4K (4th generation)"
        default: identifier
        }
    }
}
