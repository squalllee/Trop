# Google login branch scope

This branch changes the anonymous-only policy at the user's explicit request. The safe-minimal branch and its original IPA remain separate. This is a privacy reduction, not a security certification.

## Credential boundary

Google's login is presented in a nonpersistent WKWebView with an exact HTTPS navigation-host allowlist. The app does not read passwords or inject a JavaScript token hook. It accepts only secure cookies from youtube.com, music.youtube.com or www.youtube.com and an explicit session-cookie-name allowlist. Google-domain cookies are never copied into the app session. Cookie values are filtered for empty, oversized or header-injection content. The first incomplete redirect snapshot is not accepted; the account-menu response must identify a signed-in account.

Authentication is opt-in. Guests still send no Cookie/Authorization/account-index/bootstrap headers. Authenticated headers are added only for login-capable YouTube clients and HTTPS InnerTube paths on music.youtube.com or www.youtube.com. Generic helper, media and image sessions have no cookie jar or credential storage; their redirects strip credentials. Only read-only account/account_menu is added to the prior endpoint allowlist. Mutations, statistics beacons and remote library sync remain disabled.

Remember is off by default. Its Keychain item is nonsynchronizing and WhenUnlockedThisDeviceOnly, with a seven-day maximum and cookie-expiry cap. Active credentials live in memory. Logout clears the client and stream cache, pauses playback, deletes the saved record and records sign-out intent even if Keychain deletion fails. Expired credentials require another explicit sign-in; no silent Google sign-in/renewal, Cookie-file import or backup export is provided. Switching signing identities can make earlier Keychain items inaccessible.

## Data minimization

Diagnostic payload logs remain disabled. The library's JSON response dump writer is now disabled as well, and startup removes the current app container's legacy Debug and sync-debug folders. Account names/photos are used only to show the active account; email is not displayed or persisted. Playback tracking URLs are no longer stored in format rows. File sharing and document-browser flags remain off. Local history still follows the existing local privacy preferences.

Spotify, Discord, SponsorBlock and external lyrics providers remain removed. Background audio, lock-screen controls, local playlists/likes, downloads and equalizer remain; no CarPlay code was added. All copyright notices and GPL-3.0 licenses are preserved.

## Runtime limitations

Google may block the embedded sign-in flow, request MFA or change its private API. The user must perform actual login and verification on their device; no real credentials are used in automated tests. Header/domain/filter/logout tests and compilation do not prove a successful account login or playback. Native mpv/FFmpeg redirects/HLS subresources and hidden WebView behavior still require device packet capture. The explicit Google sign-in WebView loads normal Google resources outside the media URLSession policy. Retained media binaries/dependency trees are not recursively audited. Bundled-only cipher configurations may need manual updates when YouTube changes.

## Validation

python3 scripts/check_privacy.py checks retained exclusions, local package wiring, sharing flags, credential-store options and disabled diagnostics. swift test --package-path Vendor/SwiftyTube covers guest headers, login-host and cookie-domain spoofing, cookie-header injection, authenticated client boundaries, credential clearing, blocked remote writes/statistics, local playlist CRUD/likes, parser/format/HLS behavior and hidden cipher-page policy. CI also parses all app Swift sources, validates plists/project/package resolution, and builds an unsigned iOS IPA. Keychain and the interactive Google flow still need real-device testing.

All pushes are to squalllee/Trop:google-login. No upstream PR or upstream modification is included.
