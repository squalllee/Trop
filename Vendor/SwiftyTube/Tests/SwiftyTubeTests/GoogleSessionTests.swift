import Foundation
import XCTest
@testable import SwiftyTube

final class GoogleSessionTests: XCTestCase {
    func testCookieDomainsAreExactAndSecure() {
        for domain in [".youtube.com", "youtube.com", "music.youtube.com", "www.youtube.com"] {
            XCTAssertTrue(GoogleSessionPolicy.acceptsCookie(name: "SAPISID", domain: domain, secure: true))
        }
        for domain in [".google.com", "youtube.com.attacker.test", "evilyoutube.com", "other.youtube.com"] {
            XCTAssertFalse(GoogleSessionPolicy.acceptsCookie(name: "SAPISID", domain: domain, secure: true))
        }
        XCTAssertFalse(GoogleSessionPolicy.acceptsCookie(name: "SAPISID", domain: ".youtube.com", secure: false))
        XCTAssertFalse(GoogleSessionPolicy.acceptsCookie(name: "sp_dc", domain: ".youtube.com", secure: true))
    }

    func testLoginNavigationCannotUseSpoofedDomains() {
        XCTAssertTrue(GoogleSessionPolicy.allowsLoginNavigation(URL(string: "https://accounts.google.com/signin")!))
        XCTAssertTrue(GoogleSessionPolicy.allowsLoginNavigation(URL(string: "https://music.youtube.com/")!))
        for value in ["http://accounts.google.com", "https://accounts.google.com.evil.test", "https://user@accounts.google.com", "https://accounts.google.com:8443", "https://example.com"] {
            XCTAssertFalse(GoogleSessionPolicy.allowsLoginNavigation(URL(string: value)!))
        }
    }

    func testCredentialsOnlyGoToYouTubeAPI() {
        XCTAssertTrue(GoogleSessionPolicy.allowsCredentials(URL(string: "https://music.youtube.com/youtubei/v1/player")!))
        XCTAssertTrue(GoogleSessionPolicy.allowsCredentials(URL(string: "https://www.youtube.com/youtubei/v1/browse")!))
        for value in ["https://accounts.google.com/youtubei/v1/player", "https://rr1.googlevideo.com/youtubei/v1/player", "https://www.youtube.com/watch", "https://music.youtube.com.evil.test/youtubei/v1/player", "http://music.youtube.com/youtubei/v1/player"] {
            XCTAssertFalse(GoogleSessionPolicy.allowsCredentials(URL(string: value)!))
        }
    }

    func testAuthenticatedHeadersAreOptInAndClientScoped() {
        let auth = AuthState(cookies: ["SAPISID": "fake", "SID": "fake", "unknown": "drop"])
        let signed = RequestBuilder.buildRequest(config: .music, endpoint: "player", body: [:], client: .webRemix, auth: auth)
        XCTAssertEqual(signed.value(forHTTPHeaderField: "Cookie"), "SAPISID=fake; SID=fake")
        XCTAssertTrue(signed.value(forHTTPHeaderField: "Authorization")?.hasPrefix("SAPISIDHASH ") == true)
        XCTAssertEqual(signed.value(forHTTPHeaderField: "X-Youtube-Bootstrap-Logged-In"), "true")
        let mobile = RequestBuilder.buildRequest(config: .music, endpoint: "player", body: [:], client: .iOS, auth: auth)
        XCTAssertNil(mobile.value(forHTTPHeaderField: "Cookie"))
        XCTAssertNil(mobile.value(forHTTPHeaderField: "Authorization"))
        let incomplete = RequestBuilder.buildRequest(config: .music, endpoint: "player", body: [:], client: .webRemix, auth: AuthState(cookies: ["SAPISID": "fake"]))
        XCTAssertNil(incomplete.value(forHTTPHeaderField: "Authorization"))
    }

    func testCookieValuesCannotInjectHeaders() {
        for value in ["a\r\nAuthorization: bad", "a;b", String(repeating: "x", count: 4097), ""] {
            XCTAssertNil(AuthState(cookies: ["SAPISID": value, "SID": "fake"]).sapisid)
        }
    }

    func testAccountDiagnosticsCannotWriteFiles() {
        XCTAssertNil(PlaylistDetailService.dumpDiagnosticJSON(playlistId: "account_menu", json: ["email": "private@example.invalid"]))
    }
}
