import Foundation
import XCTest
@testable import SwiftyTube

final class GoogleSessionCancellationTests: XCTestCase {
    func testSigningOutCancelsOutstandingRequestsAndClearsVisitor() async {
        let started = expectation(description: "offline request started")
        let stopped = expectation(description: "offline request cancelled")
        HangingProtocol.onStart = { started.fulfill() }
        HangingProtocol.onStop = { stopped.fulfill() }
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [HangingProtocol.self]
        let session = URLSession(configuration: configuration)
        defer {
            session.invalidateAndCancel()
            HangingProtocol.onStart = nil
            HangingProtocol.onStop = nil
        }
        let client = InnerTubeClient(config: .music, auth: AuthState(cookies: ["SAPISID": "fake", "SID": "fake"], visitorData: "old-visitor"), testSession: session)
        let task = session.dataTask(with: URL(string: "https://music.youtube.com/youtubei/v1/browse")!)
        // URLProtocol intercepts the request; no real network is used.
        task.resume()
        await fulfillment(of: [started], timeout: 5)
        await client.updateAuth(.guest)
        await fulfillment(of: [stopped], timeout: 5)
        XCTAssertNotEqual(task.state, .running)
        let auth = await client.currentAuth()
        XCTAssertEqual(auth, .guest)
        XCTAssertNil(auth.visitorData)
    }
}

private final class HangingProtocol: URLProtocol, @unchecked Sendable {
    static var onStart: (() -> Void)?
    static var onStop: (() -> Void)?
    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }
    override func startLoading() { Self.onStart?() }
    override func stopLoading() { Self.onStop?() }
}
