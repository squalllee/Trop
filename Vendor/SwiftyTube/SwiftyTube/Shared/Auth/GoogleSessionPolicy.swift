import Foundation

/// Explicit login boundaries for this fork. No Cookie import or silent refresh.
public enum GoogleSessionPolicy {
    public static let cookieNames: Set<String> = [
        "SAPISID", "APISID", "SID", "HSID", "SSID", "SIDCC",
        "__Secure-1PAPISID", "__Secure-3PAPISID", "__Secure-1PSID", "__Secure-3PSID",
        "__Secure-1PSIDTS", "__Secure-3PSIDTS", "__Secure-1PSIDCC", "__Secure-3PSIDCC"
    ]

    public static func acceptsCookie(name: String, domain: String, secure: Bool) -> Bool {
        let host = domain.lowercased().trimmingCharacters(in: CharacterSet(charactersIn: "."))
        return secure && cookieNames.contains(name)
            && ["youtube.com", "music.youtube.com", "www.youtube.com"].contains(host)
    }

    public static func sanitized(_ cookies: [String: String]) -> [String: String] {
        cookies.filter { name, value in
            cookieNames.contains(name) && !value.isEmpty && value.utf8.count <= 4096
                && !value.unicodeScalars.contains { $0.value < 0x20 || $0.value == 0x7f || $0 == ";" }
        }
    }

    public static func allowsLoginNavigation(_ url: URL) -> Bool {
        guard validHTTPS(url), let host = url.host?.lowercased() else { return false }
        return ["accounts.google.com", "accounts.youtube.com", "www.google.com",
                "consent.google.com", "consent.youtube.com", "music.youtube.com",
                "www.youtube.com"].contains(host)
    }

    public static func allowsCredentials(_ url: URL) -> Bool {
        guard validHTTPS(url), let host = url.host?.lowercased() else { return false }
        return ["music.youtube.com", "www.youtube.com"].contains(host)
            && url.path.hasPrefix("/youtubei/v1/")
    }

    private static func validHTTPS(_ url: URL) -> Bool {
        url.scheme?.lowercased() == "https" && url.user == nil && url.password == nil
            && (url.port == nil || url.port == 443)
    }
}
