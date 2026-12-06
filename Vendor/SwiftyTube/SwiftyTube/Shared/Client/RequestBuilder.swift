//
//  RequestBuilder.swift
//  SwiftyTube
//
//  Created by 686udjie on 03/10/2026.
//

import Foundation

/// URLRequests from config + client + auth. No app singletons.
enum RequestBuilder: Sendable {
    static func buildRequest(
        config: SwiftyTubeConfig,
        endpoint: String,
        body: [String: Any],
        client: YouTubeClient,
        auth: AuthState
    ) -> URLRequest {
        let url = config.service.baseURL.appendingPathComponent(endpoint)
        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue("1", forHTTPHeaderField: "X-Goog-Api-Format-Version")
        request.setValue("\(client.clientId)", forHTTPHeaderField: "X-YouTube-Client-Name")
        request.setValue(client.clientVersion, forHTTPHeaderField: "X-YouTube-Client-Version")
        request.setValue(config.service.origin, forHTTPHeaderField: "X-Origin")
        request.setValue(config.service.origin + "/", forHTTPHeaderField: "Referer")
        request.setValue(client.userAgent, forHTTPHeaderField: "User-Agent")
        request.setValue(config.acceptLanguage, forHTTPHeaderField: "Accept-Language")

        if let visitorData = auth.visitorData {
            request.setValue(visitorData, forHTTPHeaderField: "X-Goog-Visitor-Id")
        }

        if auth.isAuthenticated, client.loginSupported, GoogleSessionPolicy.allowsCredentials(url),
           let sapisid = auth.sapisid {
            request.setValue(auth.cookies.keys.sorted().map { "\($0)=\(auth.cookies[$0]!)" }.joined(separator: "; "), forHTTPHeaderField: "Cookie")
            request.setValue(SAPISIDAuth.authorizationHeader(sapisid: sapisid, origin: config.service.origin), forHTTPHeaderField: "Authorization")
            request.setValue("0", forHTTPHeaderField: "X-Goog-AuthUser")
            request.setValue("true", forHTTPHeaderField: "X-Youtube-Bootstrap-Logged-In")
        }

        request.httpShouldHandleCookies = false
        request.httpBody = try? JSONSerialization.data(withJSONObject: body)
        return request
    }
}
