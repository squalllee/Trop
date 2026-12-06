# SwiftyTube vendoring record

Source: https://github.com/SwiftyMedia/SwiftyTube
Version: v0.1.2
Commit: 15bc8fc5b312422d4527918d2bc29f1ab4d51b88
Author: 686udjie and contributors
License: GPL-3.0 (LICENSE.txt)

This is a modified, anonymous-only copy. Cookie import/harvesting/Keychain/session renewal and playback beacons are removed. Client auth input is ignored. Cookie jars and persistent WebView stores are disabled. Only browse/search/next/player and anonymous music queue/search-suggestion POST endpoints are enabled. URLSession redirects and image requests are limited to YouTube/media hosts. The external cipher registry and cached remote overlays are disabled; bundled configurations remain.

Mutations retain local state without calling remote closures; playlist creation produces local UUIDs. Public parsers and read-only browse helpers are retained. Selected upstream parser/formatting/HLS tests remain; login/remote-mutation/live tests were removed because those contracts are intentionally unavailable. AnonymousSafetyTests covers the new boundaries and local playlist/like behavior.
