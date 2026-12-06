// Explicit Google login, with anonymous playback retained. GPL-3.0.
import SwiftUI

@MainActor
@Observable
final class AccountSheetState {
    static let shared = AccountSheetState()
    private(set) var accountName = "Guest"
    private(set) var accountImageUrl: String?
    private(set) var accountChannelId: String?
    private(set) var isLoggedIn = false
    private(set) var isSigningIn = false
    var isLoginSheetPresented = false
    var rememberSession = false
    var errorMessage: String?
    private var didRestore = false
    private var generation = 0
    private init() {}

    func restoreIfNeeded() async {
        guard !didRestore else { return }
        didRestore = true
        do {
            guard let record = try GoogleSessionStore.load() else { return }
            rememberSession = true
            await completeSignIn(cookies: record.cookies, expiresAt: record.expiresAt)
        } catch {
            errorMessage = "Saved sign-in is unavailable. Please sign in again."
        }
    }

    func completeSignIn(cookies: [String: String], expiresAt: Date) async {
        guard !isSigningIn else { return }
        let auth = AuthState(cookies: cookies)
        guard auth.isAuthenticated else { return }
        isSigningIn = true
        errorMessage = nil
        generation += 1
        let attempt = generation
        defer { if generation == attempt { isSigningIn = false } }
        await InnerTubeClient.tropShared.updateAuth(auth)
        guard generation == attempt else { return }
        await StreamCache.shared.clear()
        guard generation == attempt else { return }
        do {
            let info = try await InnerTubeClient.tropShared.accountInfo()
            guard generation == attempt else { return }
            guard !info.name.isEmpty, info.name != "Guest" else { throw GoogleSessionStore.SessionError.invalid }
            if rememberSession {
                try GoogleSessionStore.save(cookies: auth.cookies, expiresAt: expiresAt)
            } else {
                try GoogleSessionStore.delete()
            }
            accountName = info.name
            accountImageUrl = info.thumbnailUrl
            accountChannelId = info.channelId
            isLoggedIn = true
            isLoginSheetPresented = false
        } catch {
            guard generation == attempt else { return }
            await InnerTubeClient.tropShared.updateAuth(.guest)
            guard generation == attempt else { return }
            try? GoogleSessionStore.delete()
            errorMessage = "Could not verify Google sign-in. Please try again."
        }
    }

    func cancelSignIn() {
        guard isSigningIn else { return }
        generation += 1
        isSigningIn = false
        Task { await InnerTubeClient.tropShared.updateAuth(.guest) }
    }

    func signOut() async {
        generation += 1
        let attempt = generation
        isSigningIn = false
        PlayerController.shared.setPaused(true)
        accountName = "Guest"
        accountImageUrl = nil
        accountChannelId = nil
        isLoggedIn = false
        do {
            try GoogleSessionStore.delete()
            errorMessage = nil
        } catch {
            errorMessage = "Signed out for this session, but saved sign-in could not be removed. Try signing out again."
        }
        await InnerTubeClient.tropShared.updateAuth(.guest)
        guard generation == attempt else { return }
        await StreamCache.shared.clear()
    }
}
