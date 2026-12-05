# RokidDIY v0.3

RokidDIY ist ein Android-Projekt für eine eigene, schrittweise aufgebaute Spatial-Desktop-Vorschau auf dem Galaxy Z Flip 5 mit Rokid Max 2.

## Aktueller Stand: v0.3

- Erkennt externe Android-Präsentationsdisplays und öffnet dort automatisch eine eigene Ansicht.
- Zeigt eine Vorschau mit drei räumlich angeordneten Flächen: Desktop, Browser und Medien.
- Fragt bei einer erkannten Rokid Max 2 den Android-USB-Zugriff an und liest deren IMU-Berichte nur lesend aus.
- Bewegt die Vorschau experimentell mit den Gyroskopdaten der Max 2; ohne Brille wird der Drehbewegungssensor des Handys verwendet.
- Kann die Mitte neu setzen und zeigt die aktuelle Yaw-, Pitch- und Roll-Schätzung an.
- Zeigt die gleiche Vorschau auf dem Handy, auch ohne angeschlossene Brille.
- Baut per GitHub Actions eine Debug-APK und veröffentlicht sie als Workflow-Artefakt.

### Grenzen der Max-2-Bewegungserkennung

Die USB-Anbindung und die Gyroskop-Auswertung sind experimentell und wurden hier noch nicht mit einer echten Max 2 geprüft. Die aktuelle Brillen-Auswertung integriert Gyroskopwerte; sie kann driften. Achsen, Sensoreinheiten und Kalibrierung müssen mit der Brille abgeglichen werden. Android fragt vor dem ersten USB-Zugriff um Erlaubnis.

Die drei Flächen sind derzeit eine perspektivische 2D-Vorschau. Es gibt noch keine stereoskopische Darstellung, echte Raumverankerung oder Station-2-ähnliche Mehrfenster-Ausführung anderer Apps.

## Geplante Ausbaustufen

1. Mit Max 2 am Flip 5 USB-Erkennung, Berichtstakt, Achsen und Einheiten prüfen und die 3DoF-Fusion kalibrieren.
2. Stereoskopische Raumansicht und Recenter mit stabiler Sensorfusion bauen.
3. Bedienbare eigene Flächen, Bluetooth-Eingaben und lokale Medien ergänzen.
4. SBS-3D-Player und Browser-/Streaming-Integrationen umsetzen.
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
4. Mit Max 2: Brille über USB-C anschließen, Bewegungstest starten und den Android-Dialog für den USB-Zugriff bestätigen. Ohne Brille verwendet der Test weiter den Handy-Sensor.
5. Wird ein Präsentationsdisplay erkannt, erscheint die Vorschau auch dort.

Wenn kein Display erscheint, prüfe zuerst, ob das Smartphone über USB-C ein Bild ausgibt. Tippe danach auf **Erneut suchen**.

## Ohne Rokid testen

Auf einem Android-Handy lassen sich Entwickleroptionen einschalten, indem du unter **Einstellungen → Über das Telefon → Build-Nummer** siebenmal tippst. Wähle anschließend unter **Entwickleroptionen → Simulate secondary displays** eine Auflösung aus. Android zeigt das Testdisplay als Überlagerung an. In RokidDIY kannst du parallel **Bewegung starten** verwenden; ohne Max 2 greift der Test auf den Handy-Sensor zurück.
