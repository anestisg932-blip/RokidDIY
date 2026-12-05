# RokidDIY v0.2

RokidDIY ist ein Android-Projekt für eine eigene, schrittweise aufgebaute Spatial-Desktop-Vorschau auf dem Galaxy Z Flip 5 mit Rokid Max 2.

## Aktueller Stand: v0.2

- Erkennt externe Android-Präsentationsdisplays und öffnet dort automatisch eine eigene Ansicht.
- Zeigt eine Vorschau mit drei räumlich angeordneten Flächen: Desktop, Browser und Medien.
- Kann die Flächen mit dem Drehbewegungssensor des Handys bewegen und die Mitte neu setzen.
- Zeigt die gleiche Vorschau auf dem Handy, auch ohne angeschlossene Brille.
- Baut per GitHub Actions eine Debug-APK und veröffentlicht sie als Workflow-Artefakt.

### Grenzen der Bewegungsvorschau

Die aktuelle Bewegungsquelle ist der Sensor des Handys. Sie ist eine Entwicklungs- und Rendering-Vorschau; sie liest noch nicht die IMU der Rokid Max 2. Die drei Flächen werden perspektivisch auf einer 2D-Ausgabe dargestellt. Das ist noch kein vollständiges stereoskopisches 3DoF-System und auch kein Ersatz für Station 2.

Für echtes Headtracking braucht es einen verlässlichen Datenzugriff auf die Max-2-IMU, Kalibrierung und Tests mit der Brille. Der Pose-Eingang ist austauschbar angelegt, damit eine spätere Brillenquelle denselben Renderer versorgen kann.

## Geplante Ausbaustufen

1. Max-2-IMU erkennen und Telemetrie auf dem Flip 5 mit angeschlossener Brille verifizieren.
2. 3DoF-Ansicht stabilisieren: Recenter, Sensorfusion und echte räumliche Verankerung.
3. Drei bedienbare App-Flächen, Bluetooth-Tastatur/Maus und Fernbedienung.
4. SBS-3D-Videowiedergabe und Medienoberfläche.
5. Launcher und ein eigener Spatial-Desktop-Rahmen.

Systemfunktionen von YodaOS-Master, Rokid-Treiber und Station-2-spezifische Dienste lassen sich nicht einfach als normale Android-App auf das Flip 5 kopieren. Die App bildet kompatible Funktionen eigenständig nach; Firmware-Funktionen, die Systemrechte oder Station-Hardware benötigen, bleiben gesonderte Integrationspunkte.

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
4. Verbinde später die Rokid-Brille per USB-C; wird ein Präsentationsdisplay erkannt, erscheint die Vorschau auch dort.

Wenn kein Display erscheint, prüfe zuerst, ob das Smartphone über USB-C ein Bild ausgibt. Tippe danach auf **Erneut suchen**.

## Ohne Rokid testen

Auf einem Android-Handy lassen sich Entwickleroptionen einschalten, indem du unter **Einstellungen → Über das Telefon → Build-Nummer** siebenmal tippst. Wähle anschließend unter **Entwickleroptionen → Simulate secondary displays** eine Auflösung aus. Android zeigt das Testdisplay als Überlagerung an. In RokidDIY kannst du parallel **Bewegung starten** verwenden.
