import Foundation
@testable import SwiftyTube

actor MockSyncStore: LibrarySyncStore {
    var appliedSections: [String] = []
    var playlists: [String: SyncPlaylist] = [:]
    var entries: [String: SyncPlaylistEntry] = [:]
    var songs: [String: SyncSong] = [:]

    func applyArtistSync(items: [ParsedArtist]) async throws -> Set<String> {
        appliedSections.append("artists")
        return Set(items.map(\.browseId))
    }

    func applyPlaylistSync(items: [ParsedPlaylist]) async throws -> Set<String> {
        appliedSections.append("playlists")
        return Set(items.map(\.browseId))
    }

    func applyAlbumSync(items: [ParsedAlbum]) async throws -> Set<String> {
        appliedSections.append("albums")
        return Set(items.map(\.browseId))
    }

    func applyPodcastSync(items: [ParsedPodcast]) async throws -> Set<String> {
        appliedSections.append("podcasts")
        return Set(items.map(\.browseId))
    }

    func likedPlaylistSongIdsOrdered(playlistId: String) async throws -> [String] { [] }
    func mirrorLikedSongs(orderedIds: [String], baseDate: Date) async throws {}
    func unmarkStaleLikedSongs(excluding ids: Set<String>, graceCutoff: Date) async throws {}
    func deletePlaylistRows(playlistId: String) async throws {}
    func fetchPlaylist(id: String) async throws -> SyncPlaylist? { playlists[id] }
    func savePlaylist(_ playlist: SyncPlaylist) async throws { playlists[playlist.id] = playlist }
    func insertOrReplacePlaylist(_ playlist: SyncPlaylist) async throws -> SyncPlaylist { playlists[playlist.id] = playlist; return playlist }
    func deletePlaylist(id: String) async throws { playlists[id] = nil }
    func deleteMapsForPlaylist(playlistId: String) async throws { entries = entries.filter { $0.value.playlistId != playlistId } }
    func insertMapIgnoringConflicts(_ entry: SyncPlaylistEntry) async throws { entries[entry.playlistId + entry.songId] = entry }
    func fetchMapEntry(playlistId: String, songId: String) async throws -> SyncPlaylistEntry? { entries[playlistId + songId] }
    func deleteMapEntry(playlistId: String, songId: String) async throws { entries[playlistId + songId] = nil }
    func fetchSong(id: String) async throws -> SyncSong? { songs[id] }
    func saveSong(_ song: SyncSong) async throws { songs[song.id] = song }
    func insertSongIgnoringConflicts(_ song: SyncSong) async throws {}
    func fetchOrphanSongIds() async throws -> [String] { [] }
    func fetchArtist(id: String) async throws -> SyncArtist? { nil }
    func saveArtist(_ artist: SyncArtist) async throws {}
    func fetchAlbum(id: String) async throws -> SyncAlbum? { nil }
    func saveAlbum(_ album: SyncAlbum) async throws {}
    func fetchPodcast(id: String) async throws -> SyncPodcast? { nil }
    func savePodcast(_ podcast: SyncPodcast) async throws {}
}