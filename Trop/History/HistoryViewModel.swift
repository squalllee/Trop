//
//  HistoryViewModel.swift
//  Trop
//
//  Created by 686udjie on 13/07/2026.
//

import Foundation

@MainActor
@Observable
final class HistoryView {
    var groupedEntries: [(title: String, entries: [DatabaseService.HistoryEntry])] = []
    var isLoading = true

    private let db = DatabaseService.shared

    func load() async {
        isLoading = true
        await loadLocal()
        isLoading = false
    }

    func loadLocal() async {
        do {
            let raw = try await db.fetchHistory(limit: 100)
            groupedEntries = Self.groupByDate(raw)
        } catch {
            Log.historyView.error("Failed to load local history: \(error)")
        }
    }

    // MARK: - Local group by date

    private static func groupByDate(_ entries: [DatabaseService.HistoryEntry]) -> [(String, [DatabaseService.HistoryEntry])] {
        guard !entries.isEmpty else { return [] }

        let calendar = Calendar.current
        let grouped = Dictionary(grouping: entries) { entry in
            calendar.startOfDay(for: entry.event.timestamp)
        }

        return grouped.keys
            .sorted(by: >)
            .compactMap { day -> (String, [DatabaseService.HistoryEntry])? in
                guard let dayEntries = grouped[day], !dayEntries.isEmpty else { return nil }
                let sorted = dayEntries.sorted { $0.event.timestamp > $1.event.timestamp }
                return (title(for: day), sorted)
            }
    }

    private static func title(for day: Date) -> String {
        let cal = Calendar.current
        if cal.isDateInToday(day) { return "Today" }
        if cal.isDateInYesterday(day) { return "Yesterday" }
        return dayFormatter.string(from: day)
    }

    private static let dayFormatter: DateFormatter = {
        let f = DateFormatter()
        f.locale = Locale.current
        f.dateStyle = .medium
        f.timeStyle = .none
        return f
    }()

    func deleteEvents(_ events: [Event]) async {
        for event in events {
            _ = try? await db.delete(event)
        }
        await loadLocal()
    }

}
