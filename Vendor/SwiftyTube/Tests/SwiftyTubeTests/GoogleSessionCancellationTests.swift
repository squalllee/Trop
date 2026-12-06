import Foundation
import XCTest
@testable import SwiftyTube

final class GoogleSessionCancellationTests: XCTestCase {
    func testSigningOutCancelsOutstandingRequestsAndClearsVisitor() async {
        let client = InnerTubeClient(config: .music, auth: AuthState(cookies: ["SAPISID": "fake", "SID": "fake"], visitorData: "old-visitor"))
        let session = await client.session
        let task = session.dataTask(with: URL(string: "https://music.youtube.com/youtubei/v1/browse")!)
        // Keep it suspended: the test performs no real network operation.
        XCTAssertEqual(task.state, .suspended)
        await client.updateAuth(.guest)
        XCTAssertNotEqual(task.state, .suspended)
        let auth = await client.currentAuth()
        XCTAssertEqual(auth, .guest)
        XCTAssertNil(auth.visitorData)
    }
}
