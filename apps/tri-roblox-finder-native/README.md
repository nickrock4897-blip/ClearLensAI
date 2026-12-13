# TRI — Native Roblox 3-Letter Username Finder

Native Android application built with Kotlin and Jetpack Compose.

## Features
- Alphabetical generator for all 17,576 three-letter A-Z combinations.
- Sequential public Roblox username lookup, one username per request.
- 2.5-second minimum delay, 100-request session cap, and automatic pause on API errors / HTTP 429.
- Room database stores checked names and possible matches.
- DataStore persists the search cursor across restarts.
- Compose dark dashboard with progress, status, candidates and recent checks.
- User-approved Android MediaProjection screen sharing.
- On-device ML Kit OCR reads visible text locally and only reports whether a sign-up form may be visible.
- No screen images or recognized text are uploaded or saved.
- The app does not interact with Roblox fields, type names into Roblox, bypass CAPTCHA, or submit forms.
- Copy username, open Roblox and manual registration controls.
- No passwords are requested or stored.

## Roblox lookup limitation
TRI calls Roblox's public **Get users by usernames** endpoint. Roblox labels this endpoint experimental. A username not returned by that endpoint is only a possible match, not a guarantee that Roblox will accept it during registration. Confirm availability directly on Roblox.

## Screen sharing
1. Open TRI.
2. Tap **START SCREEN SHARE**.
3. Approve Android's system screen-capture dialog.
4. Switch to Roblox using the Android app switcher.
5. The visible text is analysed on-device while the persistent notification is present.
6. Return to TRI and tap **STOP SCREEN SHARE** when finished.

Android requires user consent for each MediaProjection session. TRI does not provide an Accessibility Service and does not tap or type into another app.

## Build
GitHub Actions workflow: **Build TRI Native Android APK**.
On branch `tri-native-compose`, each change in this project folder triggers a debug APK build and artifact upload.

Artifact name: `TRI-Native-Android-APK`.

Manual build environment:
- JDK 17
- Android SDK Platform 35
- Build Tools 35.0.0
- Gradle 8.11.1

```bash
gradle --no-daemon :app:assembleDebug
```

APK output:
`app/build/outputs/apk/debug/app-debug.apk`

The debug APK is intended for private testing, not Play Store distribution.
