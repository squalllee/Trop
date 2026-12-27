# Trop for Android 5.1+ (API 22)

Native Kotlin + XML Views port of **Trop** specifically designed to run on **Android 5.1 (Lollipop, API 22)** through modern Android versions.

## Android 5.1 Compatibility Notes

- **Minimum SDK**: `minSdk = 22` (`compileSdk = 34`, `targetSdk = 34`)
- **TLS 1.2 & Root CAs**: `HttpClientProvider` forces TLS 1.2 via a custom `Tls12SocketFactory` on API ≤ 22 and bundles `res/raw/cacert.pem` (copied from `Trop/Resources/cacert.pem`) alongside system trust anchors so modern HTTPS endpoints (YouTube Music, LRCLIB, Netease, SponsorBlock) keep working on older Lollipop devices.
- **No heavy Compose/Media3/KSP overhead**: Uses AppCompat, MaterialComponents XML views, `MediaPlayer` + `MediaSessionCompat` + `NotificationCompat.MediaStyle`, `AudioFX Equalizer`, and built-in `SQLiteOpenHelper` for a fast, lightweight APK.

## Included Features

- **Home / Search / Album & Playlist Browse**: YouTube Music InnerTube API (`InnerTubeClient`)
- **Audio Playback**: Background foreground service (`TropPlaybackService`), queue management (`PlaybackQueue`), lockscreen/notification controls, sleep timer
- **Synced Lyrics**: LRCLIB and Netease Cloud Music with real-time LRC highlighting (`LyricsRepository`)
- **SponsorBlock**: SHA-256 prefix skipSegments lookup & auto-skip (`SponsorBlockClient`)
- **YouTube Music Login**: In-app `WebView` capturing cookies and generating `SAPISIDHASH` headers (`LoginActivity`, `AuthCookieStore`)
- **Offline Downloads & Library**: App-private audio downloads (`TropDownloadManager`) + SQLite storage for Liked Songs, Downloads, History, and Search History (`TropDatabaseHelper`)
- **Equalizer & Settings**: Presets mirroring `Trop/Audio/Equalizer.swift`, custom band sliders, Dark/Light theme, preferred lyrics provider, SponsorBlock toggle

## Build

```bash
cd android
gradle assembleDebug
```

Output APK: `android/app/build/outputs/apk/debug/app-debug.apk`
