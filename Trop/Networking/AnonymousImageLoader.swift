import Foundation
import Nuke

/// Covers initial image URLs and redirects; no cookies or credentials.
final class AnonymousImageLoader: DataLoading, @unchecked Sendable {
    private let loader: DataLoader
    init() {
        let config = URLSessionConfiguration.ephemeral
        config.httpCookieStorage = nil
        config.httpShouldSetCookies = false
        config.urlCredentialStorage = nil
        loader = DataLoader(configuration: config)
        loader.delegate = AnonymousNetwork.makeRedirectDelegate()
    }
    func loadData(with request: URLRequest,
                  didReceiveData: @escaping @Sendable (Data, URLResponse) -> Void,
                  completion: @escaping @Sendable (Swift.Error?) -> Void) -> any Cancellable {
        guard let url = request.url, AnonymousNetwork.allows(url) else {
            completion(URLError(.unsupportedURL))
            return CancelledImageRequest()
        }
        var clean = request
        clean.httpShouldHandleCookies = false
        clean.setValue(nil, forHTTPHeaderField: "Cookie")
        clean.setValue(nil, forHTTPHeaderField: "Authorization")
        return loader.loadData(with: clean, didReceiveData: didReceiveData, completion: completion)
    }
}

private final class CancelledImageRequest: Cancellable, @unchecked Sendable {
    func cancel() {}
}
