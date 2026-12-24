import Foundation

/// Where the search of the home network looks (DECISIONS 417): nil, so the TV's own subnet, always in a release build. A debug
/// build may be given the places instead by its environment, as the tests do, so no test run asks the network it is on:
/// `HITHER_SEARCH=localhost:5056,192.0.2.1:5055`, or `HITHER_SEARCH=none` for nowhere at all.
/// `scripts/tvos-testflight` checks that no release binary carries the switch.
enum SearchPlaces {
    static var named: [String]? { named(ProcessInfo.processInfo.environment) }

    static func named(_ environment: [String: String]) -> [String]? {
        #if DEBUG
        if let places = environment["HITHER_SEARCH"], !places.isEmpty {
            return places == "none" ? [] : places.split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }
        }
        #endif
        return nil
    }
}
