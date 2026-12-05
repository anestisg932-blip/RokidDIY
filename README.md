# RokidDIY v0.1

RokidDIY v0.1 ist ein kleines Android-Projekt für den ersten Display-Test mit einer Rokid-Brille. Die App erkennt sekundäre Android-Präsentationsdisplays und öffnet dort automatisch einen eigenen Vollbild-Testbildschirm mit Farbbalken.

## Umfang

- Kotlin-App mit automatischer Erkennung und laufender Überwachung von Präsentationsdisplays
- Eigene `Presentation` für die externe Bildschirmausgabe
- Schaltflächen zum erneuten Suchen und Schließen des Testbildschirms
- Android-Projekt mit Gradle Wrapper
- GitHub Actions Workflow, der bei Push, Pull Request oder manuellem Start eine Debug-APK baut und als Artefakt bereitstellt

Diese Version testet die Displayausgabe. Sie enthält noch kein Rokid-IMU-Protokoll, Headtracking, 3DoF oder Spatial Desktop.

## Voraussetzungen

- Android Studio mit Android SDK Platform 37 und JDK 17 oder neuer
- Android 9 (API 28) oder neuer zum Installieren der App
- Ein Smartphone mit USB-C-DisplayPort-Ausgabe und eine kompatible externe Anzeige

Die Brille muss vom Smartphone und dessen USB-C-Ausgabe unterstützt werden. Android meldet geeignete sekundäre oder drahtlose Bildschirme als Präsentationsdisplays; Geräte ohne Präsentationsanzeige erscheinen in der App nicht als erkannt.

## Bauen

Windows:

```powershell
.\gradlew.bat assembleDebug
```

macOS oder Linux:

```bash
bash ./gradlew assembleDebug
```

Die Debug-APK liegt anschließend unter `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions

Der Workflow unter `.github/workflows/android.yml` baut die Debug-APK auf GitHub-hosted Ubuntu mit Java 17. Das Ergebnis wird für 14 Tage als Workflow-Artefakt gespeichert. Es wird kein Signierschlüssel benötigt; die APK ist eine Debug-APK und nicht für eine Veröffentlichung im Play Store signiert.

## Gerätestart

1. Installiere die Debug-APK auf dem Android-Gerät.
2. Verbinde die Rokid-Brille per USB-C.
3. Öffne RokidDIY. Wird ein geeignetes Präsentationsdisplay erkannt, öffnet sich die Testfläche automatisch.
4. Prüfe, ob Titel und Farbbalken in der Brille sichtbar sind.

Wenn kein Display erscheint, prüfe zuerst, ob das Smartphone über USB-C überhaupt ein Bild ausgibt. Tippe danach auf **Erneut suchen**.
