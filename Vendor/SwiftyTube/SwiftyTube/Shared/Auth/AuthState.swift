// Opt-in Google session support for this fork. GPL-3.0.
import Foundation

public struct AuthState: Sendable, Hashable {
    public let cookies: [String: String]
    public var sapisid: String? {
        cookies["SAPISID"] ?? cookies["__Secure-3PAPISID"] ?? cookies["__Secure-1PAPISID"]
    }
    public var isAuthenticated: Bool {
        sapisid != nil && (cookies["SID"] != nil || cookies["__Secure-3PSID"] != nil || cookies["__Secure-1PSID"] != nil)
    }
    public let dataSyncId: String? = nil
    public var authUserIndex: Int? { isAuthenticated ? 0 : nil }
    public var visitorData: String?
    public init(cookies: [String: String] = [:], visitorData: String? = nil) {
        self.cookies = GoogleSessionPolicy.sanitized(cookies)
        self.visitorData = visitorData
    }
    public static let guest = AuthState()
}
