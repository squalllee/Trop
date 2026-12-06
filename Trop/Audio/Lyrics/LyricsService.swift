//
//  LyricsService.swift
//  Trop
//
//  Created by 686udjie on 16/07/2026.
//

import Foundation

extension Notification.Name {
    static let tropLyricsDidUpdate = Notification.Name("TropLyricsDidUpdate")
}

enum LyricsError: Error, LocalizedError {
    case notFound
    var errorDescription: String? { "No local lyrics. Use Edit to add lyrics." }
}

struct LyricLine: Identifiable, Equatable, Sendable {
    let id = UUID()
    let text: String
    let startTime: TimeInterval?

    static let placeholder = LyricLine(text: "♪", startTime: nil)
}

@MainActor
@Observable
final class LyricsState {
    static let shared = LyricsState()

    /// Songs with confirmed lyrics. Populated by preload/fetch.
    var availableVideoIds: Set<String> = []
    var providerName: String?
    var refreshToken: Int = 0

    private init() {}
}

actor LyricsService {
    static let shared = LyricsService()

    private var cache: [String: [LyricLine]] = [:]
    /// Provider that produced each cached lookup, so the "Lyrics from …"
    /// label survives cache hits and is not lost after a view reload.
    private var providerNames: [String: String] = [:]
    private var customs: [String: (lines: [LyricLine], providerName: String)] = [:]
    private init() {}

    private static func customKey(_ videoId: String) -> String { "lyrics.custom.\(videoId)" }
    private static func customProviderKey(_ videoId: String) -> String { "lyrics.customProvider.\(videoId)" }

    func fetchLyrics(videoId: String) async throws -> [LyricLine] {
        if let custom = customEntry(for: videoId) {
            await updateAvailability(videoId: videoId, available: true, providerName: custom.providerName)
            return custom.lines
        }
        if let cached = cache[videoId] {
            await updateAvailability(
                videoId: videoId,
                available: !cached.isEmpty,
                providerName: providerNames[videoId]
            )
            return cached
        }
        throw LyricsError.notFound
    }

    // MARK: - Manual Manipulations (edit / refetch / search selection / copy)

    /// Raw text of the active lyrics for the editor.
    func editableText(videoId: String) -> String {
        if let custom = customEntry(for: videoId) {
            return LyricsParsing.serializeLines(custom.lines)
        }
        if let cached = cache[videoId] {
            return LyricsParsing.serializeLines(cached)
        }
        return ""
    }

    /// Plain text without timestamps for the clipboard.
    func plainTextForCopy(videoId: String) -> String? {
        if let custom = customEntry(for: videoId) {
            return LyricsParsing.plainText(custom.lines)
        }
        if let cached = cache[videoId] {
            return LyricsParsing.plainText(cached)
        }
        return nil
    }

    /// Stores edited or search-selected lyrics and signals the view to reload.
    func saveCustom(videoId: String, rawText: String, providerName: String?) {
        let lines = LyricsParsing.parseStoredText(rawText)
        guard !lines.isEmpty else { return }
        // Edits keep the existing provider; fresh selections pass their own.
        let provider = providerName
            ?? customs[videoId]?.providerName
            ?? UserDefaults.standard.string(forKey: Self.customProviderKey(videoId))
            ?? "Manual"
        customs[videoId] = (lines, provider)
        UserDefaults.standard.set(rawText, forKey: Self.customKey(videoId))
        UserDefaults.standard.set(provider, forKey: Self.customProviderKey(videoId))
        cache.removeValue(forKey: videoId)
        Task {
            await MainActor.run {
                LyricsState.shared.availableVideoIds.insert(videoId)
                LyricsState.shared.providerName = provider
                LyricsState.shared.refreshToken += 1
            }
        }
    }

    private func customEntry(for videoId: String) -> (lines: [LyricLine], providerName: String)? {
        if let entry = customs[videoId] { return entry }
        guard let raw = UserDefaults.standard.string(forKey: Self.customKey(videoId)) else { return nil }
        let lines = LyricsParsing.parseStoredText(raw)
        guard !lines.isEmpty else { return nil }
        let provider = UserDefaults.standard.string(forKey: Self.customProviderKey(videoId)) ?? "Manual"
        let entry = (lines, provider)
        customs[videoId] = entry
        return entry
    }

    func preload(videoId: String, upcoming: [String] = []) async {
        _ = try? await fetchLyrics(videoId: videoId)
        for id in upcoming where cache[id] == nil && customEntry(for: id) == nil {
            _ = try? await fetchLyrics(videoId: id)
        }
    }

    /// Re-runs a lookup after playback resolves authoritative title, artist,
    /// and duration metadata. A first lookup may have started from stale queue
    /// metadata before the player response arrived.
    func refresh(videoId: String) async {
        cache.removeValue(forKey: videoId)
        providerNames.removeValue(forKey: videoId)
        _ = try? await fetchLyrics(videoId: videoId)
    }

    private func updateAvailability(videoId: String, available: Bool, providerName: String? = nil) async {
        await MainActor.run {
            if available {
                LyricsState.shared.availableVideoIds.insert(videoId)
            } else {
                LyricsState.shared.availableVideoIds.remove(videoId)
            }
        }
        let currentId = await MainActor.run { NowPlaying.shared.videoId }
        guard currentId == videoId else { return }
        await MainActor.run {
            if available { LyricsState.shared.providerName = providerName }
        }
    }

}
