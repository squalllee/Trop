// Anonymous transport policy for this fork. GPL-3.0.
import Foundation

public enum AnonymousNetwork {
    public static func allows(_ url: URL) -> Bool {
        guard url.scheme?.lowercased() == "https", url.user == nil, url.password == nil,
              url.port == nil || url.port == 443, let host = url.host?.lowercased() else { return false }
        let roots = ["youtube.com", "googlevideo.com", "ytimg.com", "googleusercontent.com", "ggpht.com"]
        return roots.contains { host == $0 || host.hasSuffix("." + $0) }
    }

    public static func allowsEndpoint(_ endpoint: String) -> Bool {
        ["browse", "search", "next", "player", "music/get_queue", "music/get_search_suggestions", "account/account_menu"].contains(endpoint)
    }

    public static func validate(_ url: URL?) throws {
        guard let url, allows(url) else { throw URLError(.unsupportedURL) }
    }

    public static func makeSession() -> URLSession {
        let config = URLSessionConfiguration.ephemeral
        config.httpCookieStorage = nil
        config.httpShouldSetCookies = false
        config.urlCredentialStorage = nil
        return URLSession(configuration: config, delegate: RedirectPolicy(), delegateQueue: nil)
    }

    public static func makeRedirectDelegate() -> any URLSessionTaskDelegate { RedirectPolicy() }

    public static let session = makeSession()
}

private final class RedirectPolicy: NSObject, URLSessionTaskDelegate, @unchecked Sendable {
    func urlSession(_ session: URLSession, task: URLSessionTask,
                    willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest,
                    completionHandler: @escaping (URLRequest?) -> Void) {
        guard let url = request.url, AnonymousNetwork.allows(url) else {
            completionHandler(nil)
            return
        }
        var clean = request
        clean.httpShouldHandleCookies = false
        clean.setValue(nil, forHTTPHeaderField: "Cookie")
        clean.setValue(nil, forHTTPHeaderField: "Authorization")
        completionHandler(clean)
    }
}
