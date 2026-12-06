# Trop Safe Minimal

Anonymous-only adaptation of [SwiftyMedia/Trop](https://github.com/SwiftyMedia/Trop), upstream commit cbe202d1f763c6363df852e72c448a869c9fc1f9. Original author: 686udjie and contributors. GPL-3.0 remains in force; see LICENSE.txt.

This fork keeps the native SwiftUI interface, anonymous YouTube Music browsing/search/playback, background audio, lock-screen controls, local playlists, downloads and equalizer. No CarPlay changes.

Removed: Google login, Cookie import/persistence/renewal, Spotify login/Canvas, Discord SDK/integration, SponsorBlock, external lyrics providers, comments and remote history UI, YouTube playback-history beacons, automatic external cipher-registry downloads. Lyrics can be entered and edited locally.

All new playlists are local, including playlists created from the player. Likes stay local. Account and mutation endpoints are rejected by the vendored transport. Document sharing is disabled. Diagnostic payloads are discarded; no debug files are written. A new bundle identifier, com.squalllee.TropSafe, isolates the app from the upstream app container.

Requires iOS 26 or later. No Google or Spotify account is used. Build on macOS with Xcode and run bash ./build_ipa.sh. Dependencies needed at build time still download from their maintainers; retained native media binaries have not been recursively audited.

See [SECURITY_SCOPE.md](SECURITY_SCOPE.md) for network boundaries, validation and limitations. The safe-minimal branch is the maintained result of this change. The fork's main branch is an unchanged upstream snapshot; do not install it expecting these restrictions.

## Attribution

Trop and SwiftyTube: 686udjie and contributors, [SwiftyMedia](https://github.com/SwiftyMedia). Vendored SwiftyTube v0.1.2 is derived from commit 15bc8fc5b312422d4527918d2bc29f1ab4d51b88; its license and original source headers are preserved under Vendor/SwiftyTube.

Upstream acknowledgements are preserved below as historical attribution; they do not describe the feature set of this fork.

---

## Notable mentions

- [InnerTubeX](https://github.com/MetrolistGroup/innertubex) - eXtended InnerTube API library for Kotlin
- [zemer-cipher](https://github.com/ZemerTeam/zemer-cipher) - YouTube cipher deobfuscation and PoToken generation
- [Metrolist](https://github.com/MetrolistGroup/Metrolist) - YouTube Music client for Android

