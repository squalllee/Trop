# Safe minimal scope

This branch is a privacy reduction, not a certification that the app or its dependencies are vulnerability-free. Upstream Trop: `cbe202d1f763c6363df852e72c448a869c9fc1f9`. SwiftyTube: `15bc8fc5b312422d4527918d2bc29f1ab4d51b88`.

## Removed or disabled

- Google login WebView, Cookie import, Keychain session persistence, restoration and token renewal, in both Trop and the vendored SwiftyTube source.
- Spotify Cookie/Token harvesting, profile requests and Canvas UI/preloading/storage.
- Discord Swift/Objective-C++ bridge, SDK references, OAuth callback scheme, settings, download action and SDK-specific runtime patching.
- SponsorBlock calls, preloading, startup seeks and settings.
- All ten external lyric providers and their HTTP helpers, provider settings and online lyric search. Local lyric editing/romanization remain.
- Comments and remote-history screens, remote library sync and YouTube playback/watch-time beacons. Local history is controlled by the existing privacy preferences.
- Automatic remote cipher-registry downloads and previously cached remote overlays. Bundled configuration still loads; rotation may require a source update.
- Diagnostic message payloads and disk debug logging. Only fixed, generic warning/error/fault events reach OSLog. mpv message output is disabled and FFmpeg callbacks discard log messages.
- File sharing/document browser flags. The original `altstore.json` feed is removed to avoid installing an upstream build under the impression it has these changes.

## Retained behavior

SwiftUI navigation, anonymous search/browse/stream resolution, background audio, system media controls, local playlists and likes, downloads, equalizer and manual lyrics. New playlist IDs are local UUIDs, including creation through the song menu. No CarPlay integration was added.

`com.squalllee.TropSafe` uses a separate app container. Startup deletes only legacy Trop-owned Keychain service entries accessible to the current signing identity and the current container's `Documents/Debug` directory; it never reads or exports credentials. It cannot clear another installed app's container, inaccessible Keychain groups, OS log archives or previously exported logs. Remove those separately if an older build was used.

## Dependency and network boundary

Xcode links `Vendor/SwiftyTube` as a local package, rather than fetching the original authentication-capable package. Its original license and source attribution remain intact.

Only anonymous `browse`, `search`, `next`, `player`, `music/get_queue` and `music/get_search_suggestions` InnerTube POST endpoints pass the transport gate. Account, write and statistics endpoints fail before transport. Authentication arguments cannot restore a session; credential fields decode to empty/nil. An anonymous visitor ID may live in memory for the current run and is sent to YouTube for service compatibility.

YouTube API/player JavaScript/BotGuard traffic and media/artwork hosts remain necessary: HTTPS under `youtube.com`, `googlevideo.com`, `ytimg.com`, `googleusercontent.com` and `ggpht.com`. Host checks use exact or dot-delimited suffix matching, reject userinfo and nonstandard ports. Library URLSession and Nuke image sessions use ephemeral storage and reject redirects outside this boundary. Hidden cipher and PoToken WebViews use nonpersistent stores and a restrictive Content Security Policy that blocks network connections/subresources; they still execute YouTube-supplied JavaScript. External GitHub/About links and OS share sheets require an explicit user action.

Native mpv/FFmpeg handle media after initial URL validation, including their own redirects and HLS subresources; the Swift URLSession redirect delegate does not govern those native network stacks. Hidden WebView script/subresource behavior is governed by its CSP rather than that delegate and still needs runtime verification. No claim of a universal on-device firewall is made. Verify these paths with device packet capture before treating the host list as a complete observed egress inventory.

Build-time downloads of MPVKit, Nuke, GRDB, Marquee and FFmpeg remain. Their full dependency trees and binary artifacts have not received a recursive security audit. GPL-3.0 and upstream attribution are preserved; building/distributing binaries also requires observing retained dependency licenses.

## Validation

- `python3 scripts/check_privacy.py`: static guards for removed modules/symbols/hosts, SDK steps, sharing flags and retained background/EQ/media-control wiring.
- `swift test --package-path Vendor/SwiftyTube`: selected upstream parser/format/HLS tests plus anonymous headers, legacy decode, session storage, endpoint rejection, host spoofing, bundled cipher loading, local playlist CRUD and local likes.
- GitHub Actions `Safe minimal validation`: runs those checks, parses every app Swift source, validates project/plists, resolves packages and attempts an unsigned iOS build using `build_ipa.sh` on macOS.
- Windows has no Xcode/iOS SDK. Device UI, actual playback, background/lock-screen behavior, equalizer sound, credential cleanup and network capture require an iOS device and remain unverified until explicitly recorded otherwise.

The workflow is restricted to this fork's `safe-minimal` branch. No upstream PR, upstream push, release publication or default-branch change is part of this task.
