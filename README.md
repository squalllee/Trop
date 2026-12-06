# Trop — optional Google login

This google-login branch extends [the anonymous safe-minimal version](https://github.com/squalllee/Trop/tree/safe-minimal) with explicit Google sign-in for YouTube Music browsing and playback. Upstream: [SwiftyMedia/Trop](https://github.com/SwiftyMedia/Trop), commit cbe202d1f763c6363df852e72c448a869c9fc1f9. Original author: 686udjie and contributors. GPL-3.0 remains in force.

## Sign in

Open Settings → Sign in to Google. Complete Google's login in the app's nonpersistent browser. Only secure, explicitly allowlisted YouTube-domain session cookies are accepted after the redirect to music.youtube.com, and the account menu must verify the session before it is accepted.

Remember sign-in on this device is off by default. If selected, the app stores only filtered session cookies in a nonsynchronizing, WhenUnlockedThisDeviceOnly Keychain item, for at most seven days or the cookie expiry, whichever comes first. There is no Cookie-file import, password storage, JavaScript token hook or silent Google session-renewal WebView. An expired/rejected session requires signing in again. One Google account is supported at a time.

Sign out clears the active client session, stream cache and saved Keychain item, pauses playback, and records a non-sensitive signed-out flag to prevent restoration if deletion temporarily fails. The login browser is discarded after dismissal. This build uses the same bundle ID as the anonymous variant, com.squalllee.TropSafe, so an update can retain local playlists.

## Still local / removed

Playlists and likes remain local; remote library sync, remote writes, comments and playback-history beacons remain disabled. Spotify/Canvas, Discord/SDK, SponsorBlock, all external lyrics providers and external cipher-registry downloads remain removed. SwiftUI, background audio, lock-screen controls, downloads and equalizer remain. No CarPlay changes.

API credentials are restricted to HTTPS YouTube InnerTube endpoints on music.youtube.com or www.youtube.com and login-capable client profiles. Image/media/helper sessions never receive those headers; redirect delegates always strip them. Logs discard payloads and account/library diagnostic JSON dumps are disabled. Google sign-in pages can load Google's normal sign-in assets; this additional traffic is confined to the explicit login flow.

See [SECURITY_SCOPE.md](SECURITY_SCOPE.md) for limitations. Build on macOS with Xcode using bash ./build_ipa.sh. Google may refuse an embedded browser or require device verification; successful real-account login and playback must be tested on a device by the user.

## Attribution

Trop and SwiftyTube: 686udjie and contributors, [SwiftyMedia](https://github.com/SwiftyMedia). Vendored SwiftyTube v0.1.2 is derived from 15bc8fc5b312422d4527918d2bc29f1ab4d51b88. Original licenses and headers remain in LICENSE.txt and Vendor/SwiftyTube/LICENSE.txt. Upstream acknowledgements: [InnerTubeX](https://github.com/MetrolistGroup/innertubex), [zemer-cipher](https://github.com/ZemerTeam/zemer-cipher), and [Metrolist](https://github.com/MetrolistGroup/Metrolist).
