// Anonymous UI state. Upstream Trop by 686udjie; GPL-3.0.
import SwiftUI

@MainActor
@Observable
final class AccountSheetState {
    static let shared = AccountSheetState()
    let accountName = "Guest"
    let accountImageUrl: String? = nil
    let accountChannelId: String? = nil
    let isLoggedIn = false
    private init() {}
}
