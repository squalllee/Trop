# Vendored SwiftyTube

Source: https://github.com/SwiftyMedia/SwiftyTube
Version: v0.1.2
Commit: 15bc8fc5b312422d4527918d2bc29f1ab4d51b88
Author: 686udjie and contributors
License: GPL-3.0 (LICENSE.txt)

This copy retains the safe-minimal restrictions and adds optional, explicitly supplied Google sessions. Only filtered YouTube session-cookie names are accepted; authenticated headers are scoped to exact YouTube InnerTube API hosts and supported client profiles. Account-menu reads are enabled; remote mutations and statistics remain blocked. Cookie import, silent renewal, cookie jars, automatic remote cipher configuration, diagnostic payload logging and response-file dumps remain unavailable. Local playlist/like changes stay local.

Trop's app layer owns the nonpersistent login WebView, explicit remember choice, device-only Keychain record and logout. Tests cover both anonymous behavior and opt-in credential boundaries. See the repository SECURITY_SCOPE.md.
