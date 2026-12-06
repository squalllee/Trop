// Removes legacy sensitive data without reading or exporting it. GPL-3.0.
import Foundation
import Security

@MainActor
enum PrivacyCleanup {
    static func run() {
        // Only services formerly owned by Trop; never enumerate other Keychain data.
        for service in ["com.trop.app", "com.trop.spotify.canvas", "com.trop.discord.token"] {
            let query: [String: Any] = [
                kSecClass as String: kSecClassGenericPassword,
                kSecAttrService as String: service
            ]
            SecItemDelete(query as CFDictionary)
        }
        HTTPCookieStorage.shared.removeCookies(since: .distantPast)
        guard let documents = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first else { return }
        try? FileManager.default.removeItem(at: documents.appendingPathComponent("Debug", isDirectory: true))
        try? FileManager.default.removeItem(at: documents.appendingPathComponent("sync-debug", isDirectory: true))
    }
}
