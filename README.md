# RokidDIY v0.8

RokidDIY ist ein Android-Projekt für eine eigene, schrittweise aufgebaute Spatial-Desktop-Vorschau auf dem Galaxy Z Flip 5 mit Rokid Max 2.

## Aktueller Stand: v0.8

- Erkennt externe Android-Präsentationsdisplays und öffnet dort automatisch eine eigene Ansicht.
- Projiziert drei eigene Flächen als räumliche Karten: Desktop, Browser und Medien.
- Zeichnet eine umschaltbare SBS-Vorschau mit getrennten Links-/Rechtsaugenbildern auf Handy und externem Display.
- Fragt bei einer erkannten Rokid Max 2 den Android-USB-Zugriff an und liest deren IMU-Berichte nur lesend aus.
- Kann auf ausdrücklichen Tastendruck den Max-2-SBS-Modus anfordern, die Rückmeldung prüfen und beim Zurückstellen den vorherigen Modus wiederherstellen.
- Öffnet ein lokales Video über den Android-Dateiauswahldialog und spielt es auf einer externen Anzeige oder ohne Brille auf dem Handy ab.
- Öffnet HTTPS-Seiten und Suchbegriffe im eigenen, auf dem Handy bedienbaren Browser. Mit gestarteter Raumvorschau wird der sichtbare Seiteninhalt ungefähr zweimal pro Sekunde in die Browserfläche der 3DoF-Ansicht kopiert.
- Bewegt die Vorschau experimentell mit den Gyroskopdaten der Max 2; ohne Brille wird der Drehbewegungssensor des Handys verwendet.
- Kann die Mitte neu setzen und zeigt die aktuelle Yaw-, Pitch- und Roll-Schätzung an.
- Zeigt die gleiche Vorschau auf dem Handy, auch ohne angeschlossene Brille.
- Baut per GitHub Actions eine Debug-APK und veröffentlicht sie als Workflow-Artefakt.

### Grenzen der Max-2-Bewegungserkennung

Die USB-Anbindung und die Gyroskop-Auswertung sind experimentell und wurden hier noch nicht mit einer echten Max 2 geprüft. Die aktuelle Brillen-Auswertung integriert Gyroskopwerte; sie kann driften. Achsen, Sensoreinheiten und Kalibrierung müssen mit der Brille abgeglichen werden. Android fragt vor dem ersten USB-Zugriff um Erlaubnis.

Die SBS-Vorschau ist ein stereoskopisches Testbild für RokidDIYs eigene Flächen. Eine separate Taste sendet einen dokumentierten Moduswechsel an die Max 2, prüft den gelesenen Modus und versucht beim Zurückstellen, den zuvor aktiven Modus wiederherzustellen. Diese Steuerung wurde noch nicht an einer echten Brille geprüft; bei einer USB-Trennung kann die Wiederherstellung scheitern. Der lokale Videoplayer gibt die Datei unverändert und im Vollbild wieder; dieses Videofenster ist derzeit nicht 3DoF-verankert. Ein SBS-Video muss bereits als Half-SBS oder Full-SBS vorliegen; die SBS-Brillensteuerung bleibt getrennt. Der eigene Browser kann HTTPS-Seiten laden, ist aber kein VR-/WebXR-Browser. Die sichtbare Webseite wird etwa zweimal pro Sekunde als Bild in die mittlere 3DoF-Fläche kopiert. Das ist keine interaktive Webseite im Raum; Eingaben, Links und Scrollen bedienst du weiterhin im Handy-Browser. Je nach Android/WebView kann die Aufnahme leer oder unvollständig sein, und DRM-Inhalte sind ausgeschlossen. Die Raumansicht reagiert auf 3DoF-Drehung, hat aber noch keine Positionsverfolgung. Andere Android-Apps werden noch nicht als unabhängige Fenster eingeblendet.

## Geplante Ausbaustufen

1. Mit Max 2 am Flip 5 USB-Erkennung, Berichtstakt, Achsen und Einheiten prüfen und die 3DoF-Fusion kalibrieren.
2. SBS-Moduswechsel und Rückstellung durch die Brille validieren; Sensorfusion mit Beschleunigungsdaten gegen Drift verbessern.
3. Videoformate und SBS-Wiedergabe auf dem Flip 5 und später mit der Max 2 prüfen; Medienfenster und Bedienung ausbauen.
4. Browserfenster mit 3DoF-Raumansicht verbinden; lokale Mediathek, VR-Webvideo und optionale Streaming-Integrationen prüfen.
5. Eigenen Launcher und weitere Station-2-ähnliche App-Funktionen ergänzen.

Eine belegte Übersicht der Station-2-Funktionen, dem RokidDIY-Stand und den Hardware-/Systemgrenzen steht in [docs/station-2-feature-matrix.md](docs/station-2-feature-matrix.md).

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
2. Starte **Bewegung starten** und drehe das Handy, um die Vorschau zu bewegen.
3. Tippe auf **Mitte setzen**, um die aktuelle Blickrichtung als Ausgangspunkt zu verwenden.
4. **SBS-Vorschau aktivieren** zeigt auf jeder Hälfte ein eigenes Augenbild.
5. Mit Max 2: Brille über USB-C anschließen, Bewegung starten und den Android-Dialog für den USB-Zugriff bestätigen. Ohne Brille verwendet der Test den Handy-Sensor.
6. **Brille auf SBS umschalten** fordert den Modus an und liest ihn zurück. Mit **Vorherigen Modus wiederherstellen** versucht RokidDIY, den vorherigen Modus wiederherzustellen.
7. Wird ein Präsentationsdisplay erkannt, erscheint die Vorschau auch dort.
8. **Video auswählen** öffnet eine lokale Datei. Mit erkannter externer Anzeige erscheint das Video dort, andernfalls auf dem Handy. Der Handy-Player zeigt native Android-Steuerelemente.
9. Eine HTTPS-Adresse oder ein Suchbegriff im **Browser** öffnet die Seite direkt in der App. Du kannst im Handyfenster scrollen und Links öffnen.
10. Tippe auf **3DoF-Webseitenfläche starten**. Die mittlere Raumkarte erhält dann ungefähr zweimal pro Sekunde ein neues Bild. Das Browserfenster auf dem Handy muss dafür geöffnet bleiben.

Wenn kein Display erscheint, prüfe zuerst, ob das Smartphone über USB-C ein Bild ausgibt. Tippe danach auf **Erneut suchen**.

## Ohne Rokid testen

Auf einem Android-Handy lassen sich Entwickleroptionen einschalten, indem du unter **Einstellungen → Über das Telefon → Build-Nummer** siebenmal tippst. Wähle anschließend unter **Entwickleroptionen → Simulate secondary displays** eine Auflösung aus. Android zeigt das Testdisplay als Überlagerung an. In RokidDIY kannst du parallel **Bewegung starten** verwenden; ohne Max 2 greift der Test auf den Handy-Sensor zurück.
