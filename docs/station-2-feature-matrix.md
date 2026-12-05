# Rokid Station 2: Funktionsvergleich

Stand: 5. Dezember 2026. Die Liste trennt bestätigte Station-2-Funktionen von dem, was RokidDIY im Moment nachbildet. Eine Android-App kann eigene Inhalte und Ansichten darstellen; sie ersetzt nicht automatisch das Betriebssystem oder die Systemdienste der Station 2.

## Was Station 2 laut Rokid bietet

- Ein eigenes Android-basiertes System namens YodaOS Master und ein App-Angebot.
- Die Station 2 hat 8 GB RAM, 128 GB Speicher, Wi-Fi 6 und Bluetooth 5.2; Rokid nennt 5.000 mAh Akku, 18-W-Laden und rund fünf Stunden Laufzeit.
- Mit Max 2 ein virtuelles Display mit bis zu 300 Zoll Bilddiagonale, 1920 × 1200 Pixeln pro Auge und bis zu 120 Hz (abhängig von Anzeigemodus und Verbindung).
- Bis zu drei gleichzeitig angezeigte App-Fenster auf einer virtuellen Großbildfläche.
- Mit Rokid Max 2 räumlich verankerte Anzeige und 3DoF-Kopfrotation. Rokid beschreibt die Bildschirmverankerung als Zusammenspiel von Station 2 und Max 2.
- 3D-Videowiedergabe in Half-SBS und Full-SBS; Rokid nennt außerdem 4K/30-fps-3D-Video, MV-HEVC-Dateien im Dateibrowser und eine Funktion zum Umwandeln von Spatial Video.
- Einen Browser, der laut Rokid auch VR-Videos anzeigen kann, sowie die Möglichkeit, Streaming-Apps wie Steam Link, Moonlight oder PS Remote Play zu installieren.
- Bedienung über Ray-/Air-Mouse- und Touchpad-Modi sowie Sprache und Fernbedienung; Bluetooth-Tastatur und Maus werden ebenfalls unterstützt.
- Software-IPD-Anpassung. Die tatsächliche optische Schärfe und Linsenposition hängen weiterhin von der Brille und der Person ab.
- Installation eigener APK-Dateien ist laut Rokid möglich; externe Speichererweiterung per OTG oder SD-Karte wird laut FAQ nicht unterstützt.
- OpenXR und ein eigenes UXR-2.0-SDK für Entwickler.
- Drahtlose Übertragung externer Bildschirme. Station 2 hat laut Rokid keinen DisplayPort-Eingang für eine direkt per Kabel angeschlossene Konsole; Cloud- und Remote-Streaming sind die vorgesehene Alternative.

Quellen: [Rokid Station 2 FAQ](https://global.rokid.com/blogs/station-2), [Rokid AR Spatial Produktvorstellung](https://global.rokid.com/en-jp/blogs/articles/rokid-launches-ar-spatial-glasses-with-300-inch-virtual-display), [Rokid Station 2 Produktseite](https://global.rokid.com/products/rokid-station-2), [Rokid AR Spatial Produktvergleich](https://global.rokid.com/ja-jp/collections/rokid-ar-glasses-series), [VR-Video-FAQ](https://global.rokid.com/blogs/station-2/are-there-any-apps-on-the-station-2-that-will-display-vr-video-correctly-on-the-glasses), [Remote-Streaming-FAQ](https://global.rokid.com/blogs/station-2/would-i-be-able-to-remotely-connect-to-a-device-via-the-rokid-station-2-so-that-i-dont-need-to-be-connected-directly-to-the-device-i-need-to-stream), [OpenXR-/SDK-FAQ](https://global.rokid.com/blogs/station-2/is-there-a-unity-sdk-for-the-max-2ar-glasses-or-station2), [Android MediaPlayer](https://developer.android.com/reference/android/media/MediaPlayer), [Android HTTP-Streaming](https://developer.android.com/media/platform/mediaplayer/basics) und [Android-Streamingformate](https://developer.android.com/media/platform/supported-formats).

## Stand in RokidDIY

Die räumliche Medienkarte nutzt Androids [TextureView](https://developer.android.com/reference/android/view/TextureView)-Aufnahme und gibt den Videostream über [MediaPlayer.setSurface](https://developer.android.com/reference/android/media/MediaPlayer#setSurface(android.view.Surface)) aus. Das belegt die Android-Implementierung, ersetzt aber keinen Test mit dem Display des Flip 5 oder der Max 2.

| Bereich | Aktueller Stand | Was noch fehlt oder besondere Voraussetzungen hat |
|---|---|---|
| Externe Anzeige | Erkanntes Android-Präsentationsdisplay bekommt RokidDIYs Ansicht. | USB-C-DisplayPort-Ausgabe und ein von Android gemeldetes externes Display sind erforderlich. Das Flip 5 muss am konkreten Kabel/Adapter geprüft werden. |
| 3DoF-Eingang | App fragt für Max 2 USB-Zugriff an, liest IMU-Berichte am Sensor-Endpunkt und integriert Gyroskopwerte. Ohne Brille bleibt der Handy-Sensor als Vorschau verfügbar. | Mit echter Max 2 noch nicht verifiziert. Gyro-Drift, Einheiten, Achsen und Ausrichtung müssen gemessen und kalibriert werden. Derzeit keine vollständige Sensorfusion. |
| Räumliche Ansicht | Drei eigene Flächen werden als perspektivische Karten in zwei getrennten Augenbildern gerendert; SBS-Testbild, Recenter und Yaw/Pitch/Roll-Anzeige. Eine manuelle Taste fordert SBS 1200p/60 an und prüft die Antwort. | Moduswechsel, Rückstellung und Renderer sind nicht mit der Max 2 geprüft; Bewegungsfusion und dauerhafte Stabilität fehlen. Noch kein fertiges Station-2-3DoF. |
| Drei App-Fenster | Drei Platzhalterflächen Desktop, Browser und Medien. | Keine drei unabhängig laufenden Android-Apps. Eine normale App kann nicht ohne Unterstützung des Android-Systems die gesamte Oberfläche anderer Apps frei anordnen. RokidDIY kann eigene Ansichten in mehreren Panels nachbauen; DRM-, Tastatur- und separate Videooberflächen können Grenzen setzen. |
| Browser und VR-Webvideo | Eigener, bedienbarer WebView im Handyfenster. Auf Wunsch wird dessen sichtbarer Bereich etwa alle 500 ms als Bild in die Browserfläche des 3DoF-Renderers kopiert. | Die Raumkarte ist nur ein Bild: Eingaben und Scrollen erfolgen weiter am Handy. WebView-Zeichnen in ein Bild kann je nach Android leer oder unvollständig sein und muss auf dem Flip geprüft werden. Kein VR-/WebXR-Rendering und keine Mehrfenster-Tabs; DRM und geschützte Streams werden nicht zugesichert. |
| Lokale Medien / SBS-3D | Wählt lokale Videos und spielt sie als bewegte Karte im 3DoF-Renderer ab. Pause, Fortschritt und Position sind bedienbar. 2D-, Half-SBS- und Full-SBS-Modi; bei SBS trennt RokidDIY die Augenbilder für die stereoskopische Vorschau. | Frame-Kopie aus TextureView versucht bis zu etwa 10 Bilder pro Sekunde und muss am Flip geprüft werden. Der Decoder hängt von Android und dem Flip ab. Die Brille muss für 3D separat im SBS-Modus sein. Kein MV-HEVC-Decoder oder Spatial-Video-Konverter. Geschützte Inhalte sind auf der Bildfläche möglicherweise schwarz. |
| Streaming | Medienkarte nimmt HTTPS- oder RTSP-URLs an. Androids MediaPlayer kann progressive Netzwerkdateien sowie HLS mit MPEG-2-TS und RTSP wiedergeben; die Raumfläche erhält denselben 3DoF-Frame-Stream wie bei lokalen Videos. | Anbieter-Login, Cookies, DRM und geschützte Streams sind nicht zugesichert. Auflösung, Codec und Pufferverhalten hängen vom Flip ab. Interaktive Game-Streaming-Apps wie Steam Link, Moonlight und PS Remote Play sind noch nicht eingebettet; andere Apps kann RokidDIY nicht als Fenster erzwingen. |
| Eingabe | Bedienung über das Handy; gekoppelte Bluetooth-Tastatur und Maus kann Android als Eingabe liefern. | Station-2-Touchpad, Ray-/Air-Mouse, Spracheingabe und Fernbedienung sind noch nicht nachgebildet. Dafür braucht es einen eigenen Controller bzw. eigene Android-Bedienoberflächen und passende Berechtigungen. |
| Handtracking | Nicht Teil des Max-2/Station-2-Pakets: Rokid sagt, Max 2 habe keine Kamera für Gestenerkennung. | Eine passende Kameraquelle oder externer Sensor wäre nötig; RokidDIY verwendet derzeit keine Kamera. |
| Bildschirmübertragung | Noch nicht implementiert. | Android-Bildschirmaufnahme braucht eine sichtbare Nutzerfreigabe. Geschützte Inhalte und sichere Fenster können von Android/Apps verborgen werden. Station 2s eigene Casting-Empfänger und Dienste sind proprietär. |
| YodaOS Master, Launcher und App-Store | Nicht enthalten. | Rokids Systemoberfläche, Systemrechte, Signaturschlüssel, Hintergrunddienste und Stations-Firmware sind keine normalen App-Funktionen. RokidDIY kann einen eigenen Launcher und eigene Dienste bauen, aber YodaOS nicht als App kopieren. |
| Station-Hardware | Das Galaxy stellt Rechenleistung, Akku, Android und – sofern verfügbar – DisplayPort-Ausgabe. | Die eigene Batterie, der Speicher, die Funkhardware und die aktive Kühlung der Station 2 lassen sich nicht durch App-Code auf das Handy übertragen. Das Flip 5 hat eigene Hardware und andere Leistungs-/Akkugrenzen. |
| OpenXR / UXR 2.0 | Noch nicht eingebunden. | Rokid nennt OpenXR und UXR 2.0 für Station 2. Ein Laufzeitdienst/SDK auf dem Flip ist nicht automatisch vorhanden; Zugriff auf Rokids proprietäre SDK-Komponenten kann erforderlich sein. |
| 6DoF-Positionstracking | Nicht umgesetzt und nicht Teil des aktuellen 3DoF-Ziels. | Die Max-2-IMU misst Drehung, nicht absolute Kopfposition. 6DoF braucht zusätzliche Positionssensorik, Kameras oder externe Marker und eine separate Kalibrierung. |

## USB-IMU: Sicherheits- und Prüfumfang

RokidDIY sucht ausschließlich nach USB-ID `04D2:2002` mit einem passenden Rokid-Max-Produktnamen. Android muss den Zugriff zuerst freigeben. Für die IMU liest die App Interrupt-IN-Berichte. Nur wenn du **Brille auf SBS umschalten** antippst, sendet sie zusätzlich einen Displaymodus-Befehl für SBS 1200p/60. Vor dem Wechsel liest sie den aktuellen Modus aus; danach prüft sie den bestätigten Modus und versucht beim Zurückstellen oder Beenden, den vorherigen Modus wiederherzustellen. Bei USB-Trennung oder Firmwareabweichung kann diese Rückstellung scheitern.

Die Paketdekodierung folgt den öffentlich dokumentierten Rokid-IMU-Berichtsarten aus dem [MIT-lizenzierten ar-drivers-rs](https://github.com/badicsalex/ar-drivers-rs) und der aktuellen [DroidDeck Max-2-Gerätematrix](https://github.com/Droid-Deck/DroidDeck/blob/main/docs/smart-glasses-support.md). Die Anzeigemodus-Codes und USB-Anfrage-IDs sind in [DroidDecks Rokid-Gerätemodell](https://github.com/Droid-Deck/DroidDeck/blob/main/app/src/main/java/com/droiddeck/launcher/glasses/RokidModel.kt) dokumentiert. Rokid selbst bestätigt, dass Max 1 und Max 2 denselben IMU-Chip verwenden, weist aber darauf hin, dass für gute räumliche Darstellung Kalibrierungsparameter wichtig sind: [Rokid-Kompatibilitäts-FAQ](https://global.rokid.com/blogs/station-2/does-the-station-2-connect-to-the-rokid-max-except-for-the-rokid-max-2-does-air-max-max2-support-3dof-independently).

Der Code in RokidDIY ist neu für Android geschrieben; er übernimmt keinen Programmcode aus DroidDeck. Die Übereinstimmung von Berichtsformat und Max-2-Firmware ist trotzdem erst bestätigt, wenn ein reales Gerät Daten liefert. Die aktuelle Drehschätzung integriert Gyroskopwerte und ist daher driftanfällig. Bis ein Hardwaretest Achsen, Einheiten, Berichtstakt und Recenter bestätigt, ist sie ein Entwicklungsmodus.

## Nächste Milestones

1. Max-2-Verbindung auf dem Flip 5 prüfen: USB-Freigabe, Datenrate, Rohwerte, Drehrichtung und Berichtstabilität.
2. Sensorachsen und Bias kalibrieren; Gyro mit Beschleunigungssensor fusionieren und längerfristigen Drift untersuchen.
3. Max-2-SBS-Moduswechsel und Rückstellung durch die Brille prüfen; bei Bedarf Moduswahl und Rückstellverhalten anpassen.
4. Videoformat, SBS-Trennung und TextureView-Aufnahme auf dem Flip 5 prüfen; danach MV-HEVC und Spatial-Video-Konvertierung evaluieren.
5. Browseraufnahme auf dem Flip testen und Renderingfehler beheben; danach interaktive Streaming-Clients, Eingabegeräte und eigenen Launcher stufenweise ausbauen.

Jede Stufe braucht einen APK-Build. Schritte 1 bis 3 brauchen zusätzlich Max 2 und das Flip 5; für SBS, 3D und Stabilität sind Tests durch die Brille nötig.
