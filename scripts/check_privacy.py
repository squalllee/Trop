"""Static regression guards; runtime/network verification still requires iOS."""
from pathlib import Path
import json
import plistlib
import re

ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / "Trop"
DEP = ROOT / "Vendor/SwiftyTube/SwiftyTube"
checks = 0

def check(condition, message):
    global checks
    assert condition, message
    checks += 1

for removed in ["Auth", "Canvas", "Discord", "SponsorBlock", "Audio/Comments"]:
    check(not (APP / removed).exists(), f"Removed module returned: {removed}")

runtime = "\n".join(p.read_text(encoding="utf-8") for base in [APP, DEP] for p in base.rglob("*.swift"))
for name in ["CookieStore", "LoginWebView", "SessionImporter", "SessionTokenRefresher", "CookieHarvest", "LoginWebviewHarvest", "SpotifyAuthWebView", "CanvasVideoView", "SponsorBlockIntegration", "DiscordIntegration", "recordWatchAndTime", "DebugLogStore", "CommentsSheet", "CommentsService", "showComments"]:
    check(name not in runtime, f"Forbidden runtime symbol: {name}")
for host in ["accounts.google.com", "spotify.com", "spotifycdn.com", "discord.com", "sponsor.ajay.app", "lrclib.net", "genius.com", "music.163.com", "kugou.com", "musixmatch.com", "boidu.dev", "paxsenix.org", "lrc.red", "simpmusic.org", "raw.githubusercontent.com"]:
    check(host not in runtime, f"Forbidden runtime host: {host}")

project = (ROOT / "Trop.xcodeproj/project.pbxproj").read_text(encoding="utf-8")
check("discord" not in project.lower(), "Discord build dependency returned")
check("SWIFT_OBJC_BRIDGING_HEADER" not in project, "Obsolete ObjC bridge")
check("XCLocalSwiftPackageReference" in project and "relativePath = Vendor/SwiftyTube" in project, "Local dependency missing")
pins = json.loads((ROOT / "Trop.xcodeproj/project.xcworkspace/xcshareddata/swiftpm/Package.resolved").read_text(encoding="utf-8"))
check(not any(p["identity"] == "swiftytube" for p in pins["pins"]), "Remote SwiftyTube pin")
for p in (ROOT / ".github").rglob("*.yml"):
    check("discord" not in p.read_text(encoding="utf-8").lower(), f"SDK workflow returned: {p}")
check("discord" not in (ROOT / "build_ipa.sh").read_text(encoding="utf-8").lower(), "SDK build script returned")

info = plistlib.loads((APP / "Resources/Info.plist").read_bytes())
for key in ["UIFileSharingEnabled", "LSSupportsOpeningDocumentsInPlace", "UISupportsDocumentBrowser"]:
    check(info.get(key) is False, f"Document sharing enabled: {key}")
check("audio" in info["UIBackgroundModes"], "Background playback removed")
check("CFBundleURLTypes" not in info, "Obsolete OAuth callback")
check((APP / "Settings/EqualizerView.swift").exists(), "Equalizer removed")
check("MPRemoteCommandCenter" in runtime, "Lock screen commands removed")
check("syncWithYouTube" not in runtime and 'Button("Login")' not in runtime, "Account UI returned")
check("static let all: [LyricsProvider] = []" in runtime, "External lyrics providers enabled")
check("logger.error(\"Operation failed\")" in runtime and "@autoclosure" in runtime, "Payload logging returned")
check("SecItemDelete" in runtime, "Legacy credential cleanup missing")
check("InnerTubeClient" not in (APP / "Audio/Lyrics/LyricsService.swift").read_text(encoding="utf-8"), "Lyric metadata network calls returned")
check("connect-src 'none'" in (DEP / "Resources/po_token.html").read_text(encoding="utf-8"), "PoToken page network policy missing")
check("GNU GENERAL PUBLIC LICENSE" in (ROOT / "LICENSE.txt").read_text(encoding="utf-8"), "GPL missing")
check((ROOT / "Vendor/SwiftyTube/LICENSE.txt").exists(), "Dependency license missing")
print(f"PASS: {checks} static privacy regression checks")
