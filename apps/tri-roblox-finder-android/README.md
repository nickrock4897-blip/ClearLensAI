# TRI — Roblox 3-Letter Finder (Android)

Eigenständige Android-App für die veröffentlichte TRI-Web-App:

https://roblox-3-letter-finder.nickrock4897.executor.website

## APK herunterladen

Öffne in GitHub **Actions → Build TRI Android APK**, wähle den neuesten erfolgreichen Lauf und lade das Artefakt **TRI-Username-Finder-Android-APK** herunter. Entpacke die ZIP-Datei; darin liegt `app-debug.apk`.

## Sicherheit

- Die App lädt die Finder-Webseite über HTTPS in einer Android WebView.
- JavaScript und DOM-Speicher sind für die Web-App aktiviert; lokaler Datei- und Content-Zugriff bleiben deaktiviert.
- Nur die exakte Finder-Webadresse bleibt in der WebView. Roblox und andere externe Ziele öffnen im Systembrowser.
- Keine Passwörter werden gespeichert oder abgefragt; die Registrierung wird von dir selbst ausgeführt.
- Keine CAPTCHA- oder Roblox-Sicherheitsprüfung wird umgangen.

## Technisch

- Java / Android SDK
- Minimum Android 7.0 (API 24)
- Compile SDK 35
- Android Gradle Plugin 8.7.3
