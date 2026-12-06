// Anonymous-only adaptation of SwiftyTube by 686udjie. GPL-3.0.
import Foundation

public struct AuthState: Sendable, Hashable, Codable {
    public let cookies: [String: String] = [:]
    public let sapisid: String? = nil
    public let dataSyncId: String? = nil
    public let authUserIndex: Int? = nil
    private enum CodingKeys: String, CodingKey { case visitorData }
    public var visitorData: String?
    public init(visitorData: String? = nil) { self.visitorData = visitorData }
    public static let guest = AuthState()
}
