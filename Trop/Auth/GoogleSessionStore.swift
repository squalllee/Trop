import Foundation
import Security

/// Only the user's explicit "Remember" choice writes to this device's Keychain.
enum GoogleSessionStore {
    private static let service = "com.squalllee.TropSafe.google"
    private static let account = "youtube-session"
    private static let disabledKey = "googleSession.disabled"

    struct Record: Codable {
        let cookies: [String: String]
        let expiresAt: Date
    }

    private static var query: [String: Any] {
        [kSecClass as String: kSecClassGenericPassword,
         kSecAttrService as String: service, kSecAttrAccount as String: account,
         kSecAttrSynchronizable as String: false]
    }

    static func save(cookies: [String: String], expiresAt: Date) throws {
        let auth = AuthState(cookies: cookies)
        guard auth.isAuthenticated else { throw SessionError.invalid }
        let record = Record(cookies: auth.cookies, expiresAt: min(expiresAt, Date().addingTimeInterval(7 * 86400)))
        let data = try JSONEncoder().encode(record)
        var item = query
        item[kSecValueData as String] = data
        item[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        let added = SecItemAdd(item as CFDictionary, nil)
        if added == errSecDuplicateItem {
            let attributes: [String: Any] = [kSecValueData as String: data,
                                           kSecAttrAccessible as String: kSecAttrAccessibleWhenUnlockedThisDeviceOnly]
            guard SecItemUpdate(query as CFDictionary, attributes as CFDictionary) == errSecSuccess else {
                throw SessionError.storage
            }
        } else if added != errSecSuccess {
            throw SessionError.storage
        }
        UserDefaults.standard.set(false, forKey: disabledKey)
    }

    static func load() throws -> Record? {
        if UserDefaults.standard.bool(forKey: disabledKey) {
            try delete()
            return nil
        }
        var item = query
        item[kSecReturnData as String] = true
        item[kSecMatchLimit as String] = kSecMatchLimitOne
        var result: CFTypeRef?
        let status = SecItemCopyMatching(item as CFDictionary, &result)
        if status == errSecItemNotFound { return nil }
        guard status == errSecSuccess, let data = result as? Data else { throw SessionError.storage }
        guard let record = try? JSONDecoder().decode(Record.self, from: data),
              record.expiresAt > Date(), AuthState(cookies: record.cookies).isAuthenticated else {
            try delete()
            return nil
        }
        return record
    }

    static func delete() throws {
        // Preserve sign-out intent even if Keychain is temporarily inaccessible.
        UserDefaults.standard.set(true, forKey: disabledKey)
        let status = SecItemDelete(query as CFDictionary)
        guard status == errSecSuccess || status == errSecItemNotFound else { throw SessionError.storage }
    }

    enum SessionError: Error { case invalid, storage }
}
