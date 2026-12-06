import SwiftUI
@preconcurrency import WebKit

struct GoogleSignInView: View {
    @Bindable var account: AccountSheetState
    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                Toggle("Remember sign-in on this device", isOn: $account.rememberSession)
                    .padding()
                    .disabled(account.isSigningIn)
                Text("This app can access the sign-in session. Playlists and likes remain local.")
                    .font(.caption).foregroundStyle(.secondary).padding(.horizontal)
                if let error = account.errorMessage {
                    Text(error).font(.caption).foregroundStyle(.red).padding()
                }
                if account.isSigningIn { ProgressView("Verifying sign-in…").padding() }
                GoogleSignInWebView(account: account)
            }
            .navigationTitle("Sign in to Google")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") {
                        account.cancelSignIn()
                        account.isLoginSheetPresented = false
                    }
                }
            }
        }
    }
}

private struct GoogleSignInWebView: UIViewRepresentable {
    let account: AccountSheetState
    func makeCoordinator() -> Coordinator { Coordinator(account: account) }

    func makeUIView(context: Context) -> WKWebView {
        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = .nonPersistent()
        let view = WKWebView(frame: .zero, configuration: configuration)
        view.customUserAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Safari/605.1.15"
        view.navigationDelegate = context.coordinator
        view.uiDelegate = context.coordinator
        view.load(URLRequest(url: URL(string: "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F")!))
        return view
    }
    func updateUIView(_ view: WKWebView, context: Context) {}
    static func dismantleUIView(_ view: WKWebView, coordinator: Coordinator) {
        coordinator.poll?.cancel()
        view.stopLoading()
        view.navigationDelegate = nil
        view.uiDelegate = nil
    }

    @MainActor
    final class Coordinator: NSObject, WKNavigationDelegate, WKUIDelegate {
        let account: AccountSheetState
        var poll: Task<Void, Never>?
        init(account: AccountSheetState) { self.account = account }

        func webView(_ webView: WKWebView, decidePolicyFor navigationAction: WKNavigationAction,
                     decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
            guard let url = navigationAction.request.url, GoogleSessionPolicy.allowsLoginNavigation(url) else {
                decisionHandler(.cancel)
                return
            }
            decisionHandler(.allow)
        }

        func webView(_ webView: WKWebView, createWebViewWith configuration: WKWebViewConfiguration,
                     for navigationAction: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? {
            if let url = navigationAction.request.url, GoogleSessionPolicy.allowsLoginNavigation(url) {
                webView.load(navigationAction.request)
            }
            return nil
        }

        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
            guard webView.url?.scheme == "https", webView.url?.host?.lowercased() == "music.youtube.com",
                  poll == nil else { return }
            poll = Task { @MainActor [weak self, weak webView] in
                guard let self, let webView else { return }
                defer { self.poll = nil }
                var verifications = 0
                for attempt in 1...25 {
                    do { try await Task.sleep(for: .seconds(1)) } catch { return }
                    guard !Task.isCancelled, self.account.isLoginSheetPresented,
                          webView.url?.host?.lowercased() == "music.youtube.com" else { return }
                    let snapshot: [HTTPCookie] = await withCheckedContinuation { continuation in
                        webView.configuration.websiteDataStore.httpCookieStore.getAllCookies {
                            continuation.resume(returning: $0)
                        }
                    }
                    guard !Task.isCancelled, self.account.isLoginSheetPresented else { return }
                    let cookies = snapshot.filter {
                        GoogleSessionPolicy.acceptsCookie(name: $0.name, domain: $0.domain, secure: $0.isSecure)
                            && ($0.expiresDate == nil || $0.expiresDate! > Date())
                    }
                    var values: [String: String] = [:]
                    for cookie in cookies { values[cookie.name] = cookie.value }
                    let auth = AuthState(cookies: values)
                    let rotated = values["__Secure-1PSIDTS"] != nil || values["__Secure-3PSIDTS"] != nil
                    guard auth.isAuthenticated, attempt >= 3, rotated || attempt == 25 else { continue }
                    let expiry = cookies.compactMap(\.expiresDate).min() ?? Date().addingTimeInterval(7 * 86400)
                    verifications += 1
                    await self.account.completeSignIn(cookies: auth.cookies, expiresAt: expiry)
                    if self.account.isLoggedIn || !self.account.isLoginSheetPresented || verifications >= 3 { return }
                }
                self.account.errorMessage = "Sign-in did not finish. Reopen the sign-in page to try again."
            }
        }
    }
}
