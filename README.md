# RokidDIY v0.20

RokidDIY ist ein Android-Projekt für eine eigene, schrittweise aufgebaute Spatial-Station auf Android-Handys mit Rokid Max 2.

## Aktueller Stand: v0.20

- Bietet eine Station-Oberfläche mit den Bereichen **Station**, **Apps** und **Setup** statt einer einzigen langen Werkzeugliste.
- Kann in Android als Home-App ausgewählt werden. Die Auswahl erfolgt über den Android-Startbildschirm; RokidDIY ersetzt keine privilegierten YodaOS-Systemdienste.
- Erkennt externe Android-Präsentationsdisplays und öffnet dort automatisch eine eigene Ansicht.
- Listet installierte Android-Apps auf und startet sie. Wenn Android App-Aktivitäten auf dem externen Display zulässt, fragt RokidDIY diesen Start an; andernfalls startet die App normal auf dem Handy.
- Projiziert drei eigene Flächen als räumliche Karten: Desktop, Browser und Medien.
- Überträgt nach ausdrücklicher Android-Freigabe eine ausgewählte App oder Anzeige als bewegte Desktop-Fläche auf das externe Display. Die Bildschirmaufnahme läuft in einem sichtbaren Android-Vordergrunddienst.
- Stellt jede eigene Raumfläche unabhängig auf schmal, normal oder breit.
- Verschiebt Desktop, Browser und Medien unabhängig nach links oder rechts und stellt ihren Abstand ein. Größe, Position und IPD bleiben nach einem Neustart gespeichert.
- Bewegt Flächen direkt per Ziehen auf der Vorschau und ändert ihre Größe mit einer Zwei-Finger-Geste; Änderungen erscheinen auch auf dem externen Display und bleiben gespeichert.
- Jedes eigene Fenster lässt sich in Setup schließen, wieder öffnen oder einzeln bildschirmfüllend schalten.
- Jedes RokidDIY-Fenster hat eine **Starten**-Aktion: Desktop fragt die Android-Bildschirmfreigabe an, Browser öffnet die App-Seite und Medien startet die Videoauswahl.
- Bietet einen Handy-Laserpointer, der mit dem Drehsensor die Zielmarke auf der Vorschau und dem externen Display bewegt.
- Zeichnet eine umschaltbare SBS-Vorschau mit getrennten Links-/Rechtsaugenbildern auf Handy und externem Display.
- Passt für die SBS-Vorschau den virtuellen Augenabstand von 53 bis 75 mm an. Rokid nennt denselben Software-IPD-Bereich für Station 2; RokidDIY verändert nur den virtuellen Kameraabstand und kann die optische Linsenposition nicht korrigieren ([Rokid-IPD-Angabe](https://global.rokid.com/blogs/station-2/what-is-the-range-of-pupil-distances-supported-by-station-2)).
- Bietet einen experimentellen Sport-/Wackelfilter: schnelle Winkeländerungen werden adaptiv geglättet. Das verfolgt ein ähnliches Ziel wie Rokids Sportmodus, bildet dessen proprietäre Kalibrierung aber nicht nach und wurde nicht im Auto getestet ([Rokids Beschreibung des Sportmodus](https://global.rokid.com/en-hispano/blogs/station-2/how-does-the-station-2-handle-the-jittery-screen-with-the-max-glasses-the-ar-mode-is-bad-in-a-car-due-to-the-screen-shaking-is-this-fixed)).
- Fragt bei einer erkannten Rokid Max 2 den Android-USB-Zugriff an und liest deren IMU-Berichte nur lesend aus.
- Kann auf ausdrücklichen Tastendruck den Max-2-SBS-Modus anfordern, die Rückmeldung prüfen und beim Zurückstellen den vorherigen Modus wiederherstellen.
- Spielt lokale Videos und unterstützte HTTPS-/RTSP-Netzwerkstreams als bewegte Karte in der 3DoF-Raumansicht ab. Die Wiedergabe hat Pause, Fortschrittsregler und eine Auswahl für 2D, Half-SBS-3D oder Full-SBS-3D.
- Öffnet HTTPS-Seiten und Suchbegriffe im eigenen, auf dem Handy bedienbaren Browser. Mit gestarteter Raumvorschau wird der sichtbare Seiteninhalt ungefähr zweimal pro Sekunde in die Browserfläche der 3DoF-Ansicht kopiert.
- Lädt die Browser-Komponente erst, wenn du den Browser öffnest, damit ein fehlender oder fehlerhafter Android-WebView-Anbieter den Start der Station nicht mehr blockiert.
- Behebt den Startabsturz auf dem S25 Edge: `TextureView` darf keine Hintergrundfarbe über `setBackgroundColor` erhalten.
- Zeigt bei einem abgefangenen Startfehler die betroffene Startphase und den Stacktrace an, statt die App kommentarlos zu schließen.
- Bewegt die Vorschau mit einem Quaternion-Filter aus Gyro- und Beschleunigungsdaten der Max 2; Schwerkraft korrigiert langsame Neigungsfehler, eine Ruhe-Erkennung passt den Gyro-Bias vorsichtig an.
- Bietet eine manuelle sechsekündige Gyro-Bias-Kalibrierung, wenn die Max 2 ruhig auf einer festen Fläche liegt.
- Verwendet ohne Brille den Android-Rotationssensor des Handys.
- Kann die Mitte neu setzen und zeigt die aktuelle Yaw-, Pitch- und Roll-Schätzung an.
- Zeigt die gleiche Vorschau auf dem Handy, auch ohne angeschlossene Brille.
- Baut per GitHub Actions eine Debug-APK und veröffentlicht sie als Workflow-Artefakt.

### Grenzen der Max-2-Bewegungserkennung

Die USB-Anbindung und die Sensorauswertung sind experimentell und wurden hier noch nicht mit einer echten Max 2 geprüft. Das Filtermodell nutzt eine öffentliche Messung des Rokid-Max-Sensorprotokolls und Rokids Angabe, dass Max 1 und Max 2 denselben IMU-Chip verwenden. Sensorachsen, Berichtstakt und Kalibrierwerte müssen trotzdem an einer echten Max 2 bestätigt werden. Die Schwerkraft korrigiert Neigung, aber ohne verlässliche Magnetometerkorrektur kann Yaw weiter driften. Für die manuelle Kalibrierung muss die Brille sechs Sekunden ruhig liegen. Android fragt vor dem ersten USB-Zugriff um Erlaubnis.

Die SBS-Vorschau ist ein stereoskopisches Testbild für RokidDIYs eigene Flächen. Eine separate Taste sendet einen dokumentierten Moduswechsel an die Max 2, prüft den gelesenen Modus und versucht beim Zurückstellen, den zuvor aktiven Modus wiederherzustellen. Diese Steuerung wurde noch nicht an einer echten Brille geprüft; bei einer USB-Trennung kann die Wiederherstellung scheitern. Lokale Videos und unterstützte Netzwerkstreams laufen als 3DoF-Karte; der sichtbare TextureView wird ungefähr zehnmal pro Sekunde in die Raumfläche kopiert. Bei Half-SBS und Full-SBS kann RokidDIY die beiden Augenbilder trennen. Die Datei muss bereits SBS enthalten, und die Brille muss separat in den SBS-Modus geschaltet werden. Android muss den Codec unterstützen; MV-HEVC-Decodierung und Spatial-Video-Umwandlung sind nicht enthalten. HTTPS-Progressive-Streams, HLS mit MPEG-2-TS und RTSP hängen vom Android-Decoder und vom Anbieter ab. Geschützte Videos und Streams mit besonderen Anmeldeverfahren werden nicht zugesichert. Der eigene Browser kann HTTPS-Seiten laden, ist aber kein VR-/WebXR-Browser. Die sichtbare Webseite wird etwa zweimal pro Sekunde als Bild in die mittlere 3DoF-Fläche kopiert. Das ist keine interaktive Webseite im Raum; Eingaben, Links und Scrollen bedienst du weiterhin im Handy-Browser. Je nach Android/WebView kann die Aufnahme leer oder unvollständig sein, und DRM-Inhalte sind ausgeschlossen. Die Bildschirmübertragung fragt vor jeder Sitzung nach Android-Freigabe und überträgt Bild, aber keinen Ton. Auf unterstützten Geräten mit Android 14 und neuer kannst du im Systemdialog eine einzelne App wählen; ältere Android-Versionen bieten nur die ganze Anzeige an. Geschützte Fenster können schwarz bleiben. Die räumliche Vorschau auf dem Handy wird währenddessen eingefroren, damit eine Vollbildaufnahme keine Rückkopplung erzeugt. Die Übertragung wurde noch nicht auf dem Flip 5 mit der Max 2 geprüft. Die Raumansicht reagiert auf 3DoF-Drehung, hat aber noch keine Positionsverfolgung. Andere Android-Apps werden noch nicht als unabhängig verschiebbare Fenster eingeblendet.

### Grenzen der App-Bibliothek

Die App-Bibliothek startet installierte Apps über ihre normalen Android-Startaktivitäten. Android entscheidet, ob eine Aktivität auf dem externen Display laufen darf; dafür müssen Gerät und Display sekundäre App-Aktivitäten unterstützen. Eine gestartete App wird dadurch nicht als unabhängiges, frei verschiebbares Fenster in RokidDIY eingebettet. RokidDIY kann als Android-Home-App ausgewählt werden, erhält dadurch aber keine privilegierten YodaOS-Systemdienste.

Die Größenwahl ändert die relative Breite und Höhe jeder RokidDIY-Karte. Sie zeigt noch keine kalibrierten Zollmaße oder den optischen Bildwinkel der Max 2 an. Die IPD-Vorschau ändert die virtuelle Augenbasis der SBS-Kamera, nicht den optischen Linsenabstand. Der Wert muss an einer echten Max 2 geprüft werden.

## Geplante Ausbaustufen

1. Mit Max 2 am Flip 5 USB-Erkennung, Berichtstakt, Achsen und Einheiten prüfen; danach Bias-Kalibrierung und 3DoF-Langzeitdrift messen.
2. IPD-Vorschau und Bewegungsfilter an Max 2 prüfen; SBS-Moduswechsel und Rückstellung validieren sowie Sensorfusion und Bewegungskomfort abstimmen.
3. Videoformate, SBS-Trennung und flüssige 3DoF-Wiedergabe auf dem Flip 5 und mit der Max 2 prüfen; MV-HEVC und Spatial-Video-Umwandlung untersuchen.
4. Browseraufnahme auf dem Flip prüfen und dann Streaming, lokale Mediathek sowie Eingabegeräte ergänzen.
5. Bildschirmübertragung, externe App-Starts sowie USB-IMU auf dem S25 Edge und mit der Max 2 praktisch prüfen; danach Launcher, Eingabegeräte und Streaming-Clients weiter ausbauen.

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
4. **SBS-Vorschau aktivieren** zeigt auf jeder Hälfte ein eigenes Augenbild. Der IPD-Schieber ändert die virtuelle Augenbasis zwischen 53 und 75 mm; auf dem Handy ist das ein Geometrie-Test, keine Brillenkalibrierung.
5. **Sport-/Wackelfilter** schaltet die experimentelle adaptive Glättung ein oder aus. Du kannst sie ohne Max 2 mit dem Handy-Sensor testen; sie ist nicht Rokids proprietäre Fahrzeugkalibrierung.
6. Mit Max 2: Brille über USB-C anschließen, Bewegung starten und den Android-Dialog für den USB-Zugriff bestätigen. Für die Gyro-Bias-Kalibrierung lege die Brille ruhig ab und tippe **Max 2 ruhig kalibrieren · 6 Sekunden**. Ohne Brille verwendet der Test den Handy-Sensor.
7. **Brille auf SBS umschalten** fordert den Modus an und liest ihn zurück. Mit **Vorherigen Modus wiederherstellen** versucht RokidDIY, den vorherigen Modus wiederherzustellen.
8. Wird ein Präsentationsdisplay erkannt, erscheint die Vorschau auch dort.
9. **Video auswählen** öffnet ein lokales Video. Alternativ gib eine HTTPS- oder RTSP-Adresse ein und tippe **Stream in Raumfläche öffnen**. Unterstützte Streams laufen als bewegte Fläche in der 3DoF-Ansicht; Pause und Position kannst du in der Medienkarte steuern.
10. Bei einem bereits vorhandenen SBS-Video kannst du **Video: 2D**, **Video: Half-SBS 3D** oder **Video: Full-SBS 3D** durchschalten. Wähle die passende Form für deine Datei; die Max 2 muss separat in den SBS-Modus geschaltet sein.
11. Eine HTTPS-Adresse oder ein Suchbegriff im **Browser** öffnet die Seite direkt in der App. Du kannst im Handyfenster scrollen und Links öffnen.
12. Tippe auf **3DoF-Webseitenfläche starten**. Die mittlere Raumkarte erhält dann ungefähr zweimal pro Sekunde ein neues Bild. Das Browserfenster auf dem Handy muss dafür geöffnet bleiben.
13. Tippe auf **Android-App auf Brille teilen** und bestätige die Android-Freigabe. Wähle wenn möglich eine einzelne App. Das Bild erscheint auf der Desktop-Fläche des externen Displays; **Bildschirmübertragung beenden** oder die Android-Systemanzeige stoppt sie.

Wenn kein Display erscheint, prüfe zuerst, ob das Smartphone über USB-C ein Bild ausgibt. Tippe danach auf **Erneut suchen**.

## Ohne Rokid testen

Auf einem Android-Handy lassen sich Entwickleroptionen einschalten, indem du unter **Einstellungen → Über das Telefon → Build-Nummer** siebenmal tippst. Wähle anschließend unter **Entwickleroptionen → Simulate secondary displays** eine Auflösung aus. Android zeigt das Testdisplay als Überlagerung an. In RokidDIY kannst du parallel **Bewegung starten** verwenden; ohne Max 2 greift der Test auf den Handy-Sensor zurück. Eine lokale 2D- oder SBS-Videodatei lässt sich ebenfalls ohne Brille auswählen und in der mittleren Raumkarte ansehen.
