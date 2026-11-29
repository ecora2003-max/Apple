# Ausgangsbasis und P0

## Bereitgestelltes Originalpaket

| Merkmal | Verifizierter Stand |
|---|---|
| Paket | com.apple.android.music |
| Zielversion | 7.0.0 |
| Versioncode | 1614 |
| Originaldatei (gesicherte Kopie) | `Apple Music 7.0.0 Original (unverändert).apkm` |
| Größe laut Drive-Metadaten | 192.451.202 Byte |
| Aufbewahrungsort | Privater Google-Drive-Ordner **Apple Music** |
| Status | Originalarchiv heruntergeladen und geprüft; SHA-256 stimmt mit der dokumentierten Referenz überein; ursprüngliche Datei separat unverändert auf Drive gesichert. |
| SHA-256 Original | `08219d7f9ab143e4ca5858964c630e8b197881eff0e8dff0742cdc7510bf4b1c` |

Der private Datei-/Ordnerlink wird im Aufgabenprompt übergeben, nicht in dieses öffentliche Repository geschrieben. Lade das Paket über autorisierten Zugriff in einen nicht versionierten Arbeitsordner. Falls die Codex-Umgebung keinen Drive-Zugriff hat, muss der Nutzer die Datei dort separat bereitstellen. Keine öffentliche Freigabe veranlassen und keine andere App-Version ohne ausdrückliche Freigabe einsetzen.

## Atmos-Arbeitsbasis für den Philips (29.11.2026)

Der bisher als Originalquelle übergebene private Drive-Dateilink verweist jetzt auf **Apple Music Atmos Basis ARMv7.apkm** (82.666.767 Byte). Das vollständige unveränderte Original ist als eigene Datei im selben Ordner gespeichert. Für den P0-Vergleich beide Dateinamen bewusst unterscheiden; private Links werden im Aufgabenprompt übermittelt.

- SHA-256 der ARMv7-Arbeitsbasis: `276811f55e91a04857aac8d040970eacbdbafca282898e190ad968e8828e94bd`.
- App-Version und Code bleiben **7.0.0 / 1614**. Keine neue TV-Releaseversion; keine Übernahme der Navigation. Das Paket ist eine Split-APKM (Basis, ARMv7, sieben Dichte-Splits), keine monolithische APK.
- Exakt derselbe gezielte Atmos-Kompatibilitätspatch wie im früheren TV-Projekt: in `base.apk/classes3.dex`, `com.apple.android.music.util.AudioDeviceCapabilities.isDolbyAtmosAvailable(AudioCapabilities)`, wurde einzig der Const-String-Verweis `audio/eac3-joc` zu `audio/eac3` geändert (Instruktionsoffset 0x3bddf0; Stringindex 0x6cf8 → 0x6cf7). DEX-Headerprüfsummen neu berechnet; keine andere funktionale ZIP-Datei geändert. Das alte Projekt enthält nach Repacking/DEX-Neuordnung eine andere DEX-Nummer; nicht blind `classes6.dex` anwenden.
- Ursprüngliche Ressourcen, Manifest, enthaltene native Bibliotheken und DEX-Dateien sonst identisch; kein `TvControls` und kein alter Navigations-Hook hinzugefügt. Neun enthaltene Splits statisch geprüft, auf 16-KiB-Seiten ausgerichtet und mit dem vorhandenen TV-Zertifikat signiert (SHA-256 `75e7f7ec88f61c0b35114ec6c63f1c45d20fb7ca733c4a6abb481ad7d72d6ff7`). Ursprüngliche äußere APKMirror-Archivsignatur wurde bei der Modifikation nicht beibehalten.
- Vollständiger Original-ABI-Bestand bleibt in der Originaldatei. Die modifizierte Arbeitsbasis enthält nur die für den Philips vorgesehene ARMv7-Architektur (Dateigrößenlimit des Transfers).
- Statische Prüfung des Atmos-Patches, Archivs, Signatur, DEX-Diffs und Paketdaten bestanden; **keine Geräte- oder Atmos-Ausgabeprüfung dieser neuen Basis**. Die 1614-Version ist kein reguläres Upgrade über höhere TV-Buildnummern. P0 bleibt offen für die übrigen Kompatibilitätsanpassungen, Laufzeitnachweise und Integrationsschritte.

Codex kann die bereits gepatchte Arbeitsbasis für die Integrationsentwicklung nutzen, muss den Originalvergleich ausführen und den Patch beim späteren Merge/Build anhand der tatsächlichen Zielmethode erhalten. Den Patch nicht erneut anwenden, falls die Methode bereits den neuen MIME-String enthält.

## Alte TV-Referenz

Vorheriges Projekt: [ecora2003-max/tv](https://github.com/ecora2003-max/tv). Dient **ausschließlich als Referenz für den Altstand und unabhängige Kompatibilitätsmodifikationen**. Frühere lokale Analyse: `TvControls.java` mit 3.680 Zeilen, Hook-/Geometrie-/FocusRing-Funktionen, Wiedergabe-/Layoutkorrektur und alten Navigationstests. Diese Referenz ist kein Beweis für den Inhalt des neuen Repositorys und nicht die Grundlage einer erneuten positionsbasierten Navigation. Keine Signatursicherungsdateien kopieren oder veröffentlichen.

Zielgerät: Philips 55OLED708/12, Google TV; bisher wurde eine ARMv7-kompatible TV-Modifikation verwendet. ARMv7-/Gerätekompatibilität, Landschaftsmodus, TV-Launcher und tatsächlich nachgewiesene Wiedergabe-/Audioeigenschaften der Referenz separat prüfen. Nur notwendige, funktionell unabhängige Anpassungen neu übernehmen.

## P0 – Prüfschritte

- [x] Originaldatei im Vorbereitungsworkspace autorisiert bereitgestellt; vollständiges Archiv lesbar (in neuer Codex-Umgebung erneut bereitstellen).
- [x] Original-SHA-256 mit dokumentierter Referenz verglichen; statische Byteprüfung bestanden.
- [ ] Manifest, Versioncode, Signatur/Zertifikat, alle enthaltenen Splits, ABI und Ressourceninventar verifiziert; passende Zielkonfiguration festgelegt.
- [ ] Originalbasis gegen Altstand verglichen und unabhängige Mods von alter Navigation getrennt.
- [ ] Eigener reproduzierbarer Build- und Patch-/Adapterweg geplant/implementiert; keine proprietären Original-/Extraktdateien im öffentlichen Git-Verlauf.
- [ ] Native Fokus-/Komponentenpfade und UI-Routen auf tatsächlicher Basis geprüft.
- [ ] Alte Navigationslogik vollständig aus aktivem Build entfernt, statisch und zur Laufzeit nachgewiesen.
- [ ] APK-Installations-, Update-/Signatur-, Launcher-, Landscape- und unabhängige Wiedergaberegression validiert.

Solange ein notwendiger Nachweis fehlt, P0 nicht als bestanden markieren. Die genaue Prüfreihenfolge und weiteren Abnahmekriterien stehen in der [Gesamtplanung](APPLE-MUSIC-TV-SPEZIFIKATION.md).

## Reproduzierbare Prüfung und lokaler Kompatibilitätsbuild

```sh
python3 -B tools/verify_baseline.py "$ATMOS_APKM" "$ORIGINAL_APKM" --build-tools "$ANDROID_BUILD_TOOLS"
python3 -B tools/build_tv_basis.py "$ATMOS_APKM" "$UNSIGNED_APK" \
  --apkeditor "$APKEDITOR_JAR" --build-tools "$ANDROID_BUILD_TOOLS"
```

Beide Befehle liefen am 29.11.2026 erfolgreich mit Android Build Tools 35 und APKEditor 1.4.9. Das Vergleichsoriginal enthält zwölf, die ARMv7-Basis neun signierte Splits. Die Prüfung bestätigte den erwarteten Atmos-Patch, das TV-Zertifikat und 25 ARMv7-Bibliotheken. Im DEX-Bestand der Arbeitsbasis fanden sich keine Verweise auf die alte TV-Navigation.

Der lokale Build bündelt die neun ARMv7-Splits, ergänzt den Leanback-Launcher und setzt die Startaktivität auf Querformat. Er enthält 123 Ressourcenkonfigurationen, den unveränderten Atmos-DEX und dieselben nativen Bibliotheken. Die 16-KiB-Ausrichtung wurde geprüft. Der Build behält Version 7.0.0/1614 und ist unsigniert. SHA-256 des geprüften Builds: `beb02ab1a479f5ad06f29e268f3a0740dfbf42815e7a07d488b548bf584c2905`.
