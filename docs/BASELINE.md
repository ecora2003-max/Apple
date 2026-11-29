# Ausgangsbasis und P0

## Bereitgestelltes Originalpaket

| Merkmal | Metadatenstand |
|---|---|
| Erwartetes Paket | com.apple.android.music |
| Zielversion | 7.0.0 |
| Erwarteter Versioncode | 1614 |
| Datei | `com.apple.android.music_7.0.0-1614_4arch_7dpi_2ec5994ecd4a506baa029ce20492c349_apkmirror.com.apkm` |
| Größe laut Drive-Metadaten | 192.451.202 Byte |
| Aufbewahrungsort | Privater Google-Drive-Ordner **Apple Music** |
| Status | Datei anhand autorisierter Drive-Metadaten gefunden; Originalität, Signaturen, Split-/ABI-Inhalt und SHA-256 noch nicht durch Byteprüfung bestätigt |

Der private Datei-/Ordnerlink wird im Aufgabenprompt übergeben, nicht in dieses öffentliche Repository geschrieben. Lade das Paket über autorisierten Zugriff in einen nicht versionierten Arbeitsordner. Falls die Codex-Umgebung keinen Drive-Zugriff hat, muss der Nutzer die Datei dort separat bereitstellen. Keine öffentliche Freigabe veranlassen und keine andere App-Version ohne ausdrückliche Freigabe einsetzen.

## Alte TV-Referenz

Vorheriges Projekt: [ecora2003-max/tv](https://github.com/ecora2003-max/tv). Dient **ausschließlich als Referenz für den Altstand und unabhängige Kompatibilitätsmodifikationen**. Frühere lokale Analyse: `TvControls.java` mit 3.680 Zeilen, Hook-/Geometrie-/FocusRing-Funktionen, Wiedergabe-/Layoutkorrektur und alten Navigationstests. Diese Referenz ist kein Beweis für den Inhalt des neuen Repositorys und nicht die Grundlage einer erneuten positionsbasierten Navigation. Keine Signatursicherungsdateien kopieren oder veröffentlichen.

Zielgerät: Philips 55OLED708/12, Google TV; bisher wurde eine ARMv7-kompatible TV-Modifikation verwendet. ARMv7-/Gerätekompatibilität, Landschaftsmodus, TV-Launcher und tatsächlich nachgewiesene Wiedergabe-/Audioeigenschaften der Referenz separat prüfen. Nur notwendige, funktionell unabhängige Anpassungen neu übernehmen.

## P0 – Prüfschritte

- [ ] Datei autorisiert lokal bereitgestellt; vollständiges Archiv lesbar.
- [ ] SHA-256 ermittelt und mit verlässlich bereitgestelltem Originalreferenz-Hash verglichen; Quelle/Prüfergebnis dokumentiert. Keine unbestätigte Originalität behaupten.
- [ ] Manifest, Versioncode, Signatur/Zertifikat, alle enthaltenen Splits, ABI und Ressourceninventar verifiziert; passende Zielkonfiguration festgelegt.
- [ ] Originalbasis gegen Altstand verglichen und unabhängige Mods von alter Navigation getrennt.
- [ ] Eigener reproduzierbarer Build- und Patch-/Adapterweg geplant/implementiert; keine proprietären Original-/Extraktdateien im öffentlichen Git-Verlauf.
- [ ] Native Fokus-/Komponentenpfade und UI-Routen auf tatsächlicher Basis geprüft.
- [ ] Alte Navigationslogik vollständig aus aktivem Build entfernt, statisch und zur Laufzeit nachgewiesen.
- [ ] APK-Installations-, Update-/Signatur-, Launcher-, Landscape- und unabhängige Wiedergaberegression validiert.

Solange ein notwendiger Nachweis fehlt, P0 nicht als bestanden markieren. Die genaue Prüfreihenfolge und weiteren Abnahmekriterien stehen in der [Gesamtplanung](APPLE-MUSIC-TV-SPEZIFIKATION.md).
