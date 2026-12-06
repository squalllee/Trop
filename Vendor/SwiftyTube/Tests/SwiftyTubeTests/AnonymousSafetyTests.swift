import Foundation
import XCTest
@testable import SwiftyTube

final class AnonymousSafetyTests: XCTestCase {
    func testRequestHasNoAccountHeaders() throws {
        let request = RequestBuilder.buildRequest(
            config: .music, endpoint: "search", body: ["query": "test"],
            client: .webRemix, auth: AuthState(visitorData: "anonymous-visitor")
        )
        for header in ["Cookie", "Authorization", "X-Goog-AuthUser", "X-Youtube-Bootstrap-Logged-In"] {
            XCTAssertNil(request.value(forHTTPHeaderField: header))
        }
        XCTAssertFalse(request.httpShouldHandleCookies)
        XCTAssertEqual(request.url?.host, "music.youtube.com")
    }

    func testLegacyCredentialFieldsCannotBeDecoded() throws {
        let legacy = Data(#"{"cookies":{"SAPISID":"secret"},"sapisid":"secret","dataSyncId":"user"}"#.utf8)
        let auth = try JSONDecoder().decode(AuthState.self, from: legacy)
        XCTAssertTrue(auth.cookies.isEmpty)
        XCTAssertNil(auth.sapisid)
        XCTAssertNil(auth.dataSyncId)
    }

    func testClientCannotRestoreSession() async {
        let client = InnerTubeClient(config: .music, auth: AuthState(visitorData: "old"))
        var auth = await client.currentAuth()
        XCTAssertEqual(auth, .guest)
        await client.updateAuth(AuthState(visitorData: "old"))
        auth = await client.currentAuth()
        XCTAssertEqual(auth, .guest)
        let configuration = await client.session.configuration
        XCTAssertNil(configuration.httpCookieStorage)
        XCTAssertFalse(configuration.httpShouldSetCookies)
        XCTAssertNil(configuration.urlCredentialStorage)
    }

    func testAnonymousSearchAndQueueEndpointsRemainAvailable() {
        for endpoint in ["browse", "search", "next", "player", "music/get_queue", "music/get_search_suggestions"] {
            XCTAssertTrue(AnonymousNetwork.allowsEndpoint(endpoint))
        }
        XCTAssertFalse(AnonymousNetwork.allowsEndpoint("account/account_menu"))
    }

    func testAccountMutationAndStatisticsEndpointsAreRejected() async {
        let client = InnerTubeClient(config: .music)
        for endpoint in ["account/account_menu", "playlist/create", "browse/edit_playlist", "like/like", "feedback", "api/stats/playback", "api/stats/watchtime", "att/get"] {
            do {
                _ = try await client.postData(endpoint: endpoint, body: [:], client: nil)
                XCTFail("Forbidden endpoint was accepted: \(endpoint)")
            } catch {
                guard case InnerTubeError.invalidResponse = error else {
                    XCTFail("Expected rejection before transport, got \(error)")
                    continue
                }
            }
        }
    }

    func testNetworkPolicyRejectsSpoofedHostsAndNonHTTPS() {
        for url in ["https://music.youtube.com/youtubei/v1/search", "https://rr1.googlevideo.com/videoplayback", "https://i.ytimg.com/vi/test/hqdefault.jpg"] {
            XCTAssertTrue(AnonymousNetwork.allows(URL(string: url)!))
        }
        for url in ["http://music.youtube.com", "https://music.youtube.com.attacker.test", "https://evilyoutube.com", "https://user:pass@www.youtube.com", "https://www.youtube.com:8443", "https://api.spotify.com", "https://raw.githubusercontent.com", "file:///etc/passwd"] {
            XCTAssertFalse(AnonymousNetwork.allows(URL(string: url)!))
        }
    }

    func testThirdPartyRequestRejectedBeforeTransport() async {
        do {
            _ = try await HttpClient.data(from: URL(string: "https://example.invalid/lyrics")!)
            XCTFail("Third party URL accepted")
        } catch let error as URLError {
            XCTAssertEqual(error.code, .unsupportedURL)
        } catch {
            XCTFail("Unexpected error: \(error)")
        }
    }

    func testHiddenWebViewsHaveNoNetworkPolicy() {
        let cipherHTML = CipherHTMLBuilder.buildFileBasedHTML(playerHash: "10733253")
        let poHTML = PoTokenGenerator.html() ?? ""
        for html in [cipherHTML, poHTML] {
            XCTAssertTrue(html.contains("Content-Security-Policy"))
            XCTAssertTrue(html.contains("connect-src 'none'"))
            XCTAssertTrue(html.contains("default-src 'none'"))
        }
    }

    func testBundledCipherConfigurationStillLoads() async {
        let store = PlayerConfigStore()
        let config = await store.config(for: "10733253")
        XCTAssertNotNil(config)
        let refreshed = await store.forceRefresh(missingHash: "00000000")
        XCTAssertFalse(refreshed)
    }

    func testLocalPlaylistCRUDDoesNotRequireNetwork() async throws {
        let store = MockSyncStore()
        let service = MutationService(client: InnerTubeClient(config: .music), store: store)
        let id = try await service.createPlaylist(title: "Local")
        var playlist = try await store.fetchPlaylist(id: id)
        XCTAssertNotNil(UUID(uuidString: id))
        XCTAssertNil(playlist?.browseId)
        try await service.addToPlaylist(playlistId: id, songId: "video")
        let entry = try await store.fetchMapEntry(playlistId: id, songId: "video")
        XCTAssertNotNil(entry)
        try await service.renamePlaylist(playlistId: id, newName: "Renamed")
        playlist = try await store.fetchPlaylist(id: id)
        XCTAssertEqual(playlist?.name, "Renamed")
        try await service.removeFromPlaylist(playlistId: id, songId: "video", setVideoId: "")
        let removed = try await store.fetchMapEntry(playlistId: id, songId: "video")
        XCTAssertNil(removed)
        try await service.deletePlaylist(playlistId: id)
        playlist = try await store.fetchPlaylist(id: id)
        XCTAssertNil(playlist)
    }

    func testLocalLikeSurvivesWithoutRemoteMutation() async throws {
        let store = MockSyncStore()
        var song = SyncSong.skeleton(id: "test", liked: false)
        song.title = "Local metadata"
        try await store.saveSong(song)
        let service = MutationService(client: InnerTubeClient(config: .music), store: store)
        try await service.likeSong(videoId: "test")
        var result = try await store.fetchSong(id: "test")
        XCTAssertEqual(result?.liked, true)
        try await service.unlikeSong(videoId: "test")
        result = try await store.fetchSong(id: "test")
        XCTAssertEqual(result?.liked, false)
    }
}
