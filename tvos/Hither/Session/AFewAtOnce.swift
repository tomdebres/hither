import Foundation

/// Runs [work] for each of [items] in order, at most [limit] at a time, and returns when all are done. The first error ends the
/// rest and is thrown.
@MainActor
func aFewAtOnce<Item>(_ items: [Item], limit: Int, _ work: @escaping @MainActor (Item) async throws -> Void) async throws {
    try await withThrowingTaskGroup(of: Void.self) { group in
        var waiting = items.makeIterator()
        for _ in 0..<limit {
            guard let item = waiting.next() else { break }
            group.addTask { try await work(item) }
        }
        while try await group.next() != nil {
            guard let item = waiting.next() else { continue }
            group.addTask { try await work(item) }
        }
    }
}
