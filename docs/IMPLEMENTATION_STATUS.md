# Implementierungsstand

**Stand 29.11.2026:** Die Atmos-ARMv7-Arbeitsbasis und das Vergleichsoriginal wurden in der aktuellen Umgebung verifiziert. 77 JVM-Modellszenarien und der SDK-/DEX-Build bestanden. Der Mediathek-Refresh ist statisch in den Original-Overflow eingebunden. Die übrige App-Anbindung und die Geräteabnahme sind offen.

## Aktueller nächster Schritt

Die App-Komponenten an den gemeinsamen Navigationskern anbinden und ihre Aktionen, Layoutmodelle und Fokusereignisse im laufenden Paket prüfen. Die Laufzeitprüfung von P0 benötigt ein per ADB erreichbares Gerät mit ARMv7-Unterstützung. Der physische Philips war in der Umgebung nicht verbunden. Prüfsummen und erwartetes Zertifikat stehen in [BASELINE.md](BASELINE.md).

## Arbeitspakete

| Paket | Inhalt | Status | Nachweis |
|---|---|---|---|
| P0 | Originalbasis und Entfernung alter Navigation | Statischer Teil und Kompatibilitätsbuild geprüft, Laufzeit offen | Commit `4bef090`, siehe [BASELINE.md](BASELINE.md) |
| P1 | NavigationGraph, InputRouter, FocusController, Adapter, History | Kern in Arbeit, native App-Adapter offen | `NavigationCoreTest`, `InputRouterTest` |
| P2 | Native Fokus-/Auswahl-/Zustandsdarstellung | Darstellungsvertrag geprüft, App-Anbindung offen | `FocusPresentationTest` |
| P3 | Anker, Positionierung, Animation, Clip und Lazy-Adapter | Planer und Steuerung geprüft, App-Anbindung offen | `PositionFixtureTest` |
| P4 | Top/Bottom, Hauptseiten, Mediathek, Genre-/Suchseiten | Graphen geprüft, Mediathek-Refresh statisch eingebunden | `TopToolbarTest`, `ToolbarRegistrationTest`, `MainContentNavigationTest`, `SearchNavigationTest`. Laufzeitprüfung und übrige App-Anbindung offen |
| P5 | Details, Artists, Mehrzeilenlisten und Shelves | Detailgraph geprüft, App-Anbindung offen | `DetailNavigationTest` |
| P6 | Player, Queue, Lyrics, Video, Cast, Timer | Seek-, Queue-, Video- und Lyrics-Modi auf Modellebene geprüft | `NativeEditModeTest`, `MediaInputTest`. Native Medienrouten und Ausgabefunktionen offen |
| P7 | Mediathek-/Playlistverwaltung und Downloads | Umordnungsmodus auf Modellebene geprüft | `NativeEditModeTest`. Native Verwaltungsrouten offen |
| P8 | Modals, Einstellungen, Regler, Formulare, IME | Modal- und Reglerlogik geprüft, native IME-Anforderung kompiliert | `InputRouterTest`, `NativeEditModeTest`, `NativeImeRequest`. App-Einbindung offen |
| P9 | Sonderseiten und vollständige Routenabdeckung | Statisches Inventar, Laufzeitabdeckung offen | [Native Layouts und Handler](NATIVE_SURFACES.md) |
| P10 | Integration, Abnahme, Gerätetest, Release | Offen | — |

Statuswerte: offen, in Arbeit, teilweise vorbereitet, blockiert, implementiert (Nachweis ausstehend), abgenommen. Ein Paket ist erst abgenommen, wenn seine notwendigen Tests tatsächlich bestanden sind. Tests, die wegen Gerätemangel nicht möglich sind, bleiben ausdrücklich offen.

## Abnahmetest-Protokoll

Verbindliche Test-IDs mit exakten Kriterien im [Hauptdokument, Abschnitt 14](APPLE-MUSIC-TV-SPEZIFIKATION.md#14-abnahmekatalog-und-teststrategie): N01–N34, F01–F06, M01–M07, D01–D03, R01–R02. Alle 52 sind initial offen. N29–N34 ergänzen die seitlichen Top-Aktionsblasen (Zurück und alle conditional Toolbar-Actions).

| Datum | Paket / Test-ID | Ergebnis | Befehl / Commit / Geräte- oder anderer Nachweis | Offene Abweichung |
|---|---|---|---|---|
| 29.11.2026 | P1–P3 | JVM-Tests bestanden | `tools/test-navigation.sh` | Die Tests verwenden kontrollierte Modelle und ersetzen keinen Nachweis am tatsächlichen Android-Layout. |
| 29.11.2026 | P4–P5 | JVM-Tests bestanden | `tools/test-navigation.sh` | Einschließlich seitlicher Toolbar-Aktionen, Rückkehr aus Top und natürlicher Rastergrenze. Sichtbarkeit, Maße und native Callbacks im App-Prozess offen. |
| 29.11.2026 | P6–P8 | JVM-Tests bestanden | `NativeEditModeTest`, `MediaInputTest` | Bestätigen, Abbrechen, Umordnen, verdeckte Videoelemente und manuelle Liedtextnavigation mit kontrollierten nativen Schnittstellen. |
| 29.11.2026 | P1–P5 | Android-Kompilierung und DEX-Konvertierung bestanden | `tools/check-navigation-android.sh "$ANDROID_JAR" "$ANDROID_BUILD_TOOLS"` | Android SDK 35 und D8 für API 30. |

| Abnahmetest-IDs | Belegter Anteil | Ausstehender Nachweis |
|---|---|---|
| N01–N11, N13–N15, N19–N34 | Modellprüfungen zu Graph, Eingabe, Darstellung, Toolbar, Suche und Positionsankern | Live-Layouts und Benutzerinteraktion für sämtliche IDs |
| N12 | Statische Einbindung in den nativen Mediathek-Overflow verifiziert | Sichtbarkeit, Einzelaufruf, Erfolg/Fehler, Fokus und TV-Gesten im App-Prozess |
| N16–N18 | Eingaberoute untersucht und native IME-Anforderung kompiliert | Eingabeseite, native IME und Bestätigung im App-Prozess |
| F01–F06 | Fokus- und Zustandsregeln in Fixtures geprüft, Android-View-Adapter kompiliert | Echte Darstellung, Recycling und Sitzabstand am Gerät |
| M01–M07 | Eingabemodi, Modalpriorität und Abgabe an native Oberflächen in Fixtures geprüft | Originale Player-, Editier-, Share- und Betriebssystemoberflächen |
| D01–D03 | Veraltete Fokusaufträge im Modell geprüft. Unbekannte Layouts im Inventar erfasst | Native Datenaktualisierung, Nachladen, Fehlerpfade und unbekannte Typen |
| R01–R02 | Paketidentität, Ausrichtung, Atmos-DEX und Bibliotheken statisch geprüft | Installation/Update mit vorgesehenem Schlüssel und Wiedergabe am Philips |

### Mediathek-Refresh

Der versionsgebundene Eingriff ergänzt im Original-Overflow einen Eintrag „Neu laden“ (Englisch „Reload“ als Rückfalltext). Er ruft den vorhandenen Aktualisierungs-Handler auf und liest dessen laufenden Status vor einem erneuten Aufruf. Der buildseitige Nachweis umfasst Original-Methodensignaturen, den Hook an der ursprünglichen Menülistenübergabe und die Ressourcen-ID.

```sh
python3 -B tools/build_refresh_fixture.py "$ATMOS_APKM" "$UNSIGNED_REFRESH_APK" \
  --apkeditor "$APKEDITOR_JAR" --build-tools "$ANDROID_BUILD_TOOLS" --android-jar "$ANDROID_JAR"
```

Der unsignierte Testbuild wurde am 29.11.2026 erstellt. SHA-256: `2b8e8bd0b4620012bb385dc46ccfc9d3da99e05be81aba5fee8b6dda01b2e0e3`. Gegenüber dem TV-Kompatibilitätsbuild ändern sich im APK-Payload nur `classes2.dex` und die neue `classes5.dex`. Der native Menüaufruf und die unveränderte Atmos-DEX-Datei sind statisch belegt. N12 bleibt bis zum Laufzeittest offen.

## Abdeckungskatalog

Nach P0 die realen Routen und Originalkomponenten inventarisieren. Keine aus Klassennamen vermutete Route als getestet markieren.

| Route / Scope | Original-Komponente / Rolle | Layouttyp / Anker | Status | Nachweis / Bedingung |
|---|---|---|---|---|
| Hauptseiten, Suche, Detail, Player, Verwaltung, Einstellungen und Sonderseiten | Siehe [statisches Inventar](NATIVE_SURFACES.md) | View, Epoxy/RecyclerView, Compose und Systemoberflächen | Laufzeitprüfung offen | Referenzen aus Layout-, Navigations- und Bytecodeanalyse der ARMv7-Basis |

Status laut Spezifikation: reachable-and-tested, reachable-pending, conditional, native-external, not-applicable (begründet), unsupported.

## Änderungsentscheidungen / Blocker

- Der Drive-Connector konnte die Arbeitsbasis als Dateireferenz bereitstellen. Der Workspace-Transfer per Standardwerkzeug überschritt 32 MiB. Der direkte authentifizierte Download in einen lokalen Arbeitsordner war erfolgreich. Beide Archive werden außerhalb des Repositorys gehalten.
- Original-Toolbar-Menüs für Zurück und zusätzliche native Actions inventarisiert, siehe Gesamtplanung Abschnitt 4.3; tatsächliche Sichtbarkeit auf dem TV und N29–N34 bleiben offen.
- Nicht alle server-/kontobedingten UI-Routen sind bestätigt.
- Gerätekalibrierung von Fokus-/Animationsparametern steht aus.
- Das offizielle Google-TV-Image für API 34 deklariert ARMv7 über `libndk_translation`. Der Host hat keinen KVM-Zugriff. Zwei begrenzte Softwarestarts mit Emulator 37.3.10, darunter ein Versuch mit `-no-direct-adb`, erreichten Android-Systemprozesse. ADB blieb offline und `adbd` gestoppt. Es kam zu keinem APK-Installationsversuch.
- Reale Signatur- und Upgrade-Kompatibilität nicht geprüft.
- Die Umgebung hat keine autorisierte Signaturschlüssel-Bindung. Der letzte dokumentierte TV-Stand ist TV.7 (7.0.0-TV.7 / 1621). TV.8 (7.0.0-TV.8 / 1622) bleibt bis zur Prüfung des installierten Stands ein Kandidat.

## Wiederaufnahme

Der GitHub-Arbeitsbranch `codex/apple-music-tv-navigation` enthält die einzeln geprüften Stände für Kern (`2f5ca05`), ARMv7-Basis (`4bef090`), Top-/Seitengraphen (`847e3f4`), Eingabemodi (`27fce25`) und den Mediathek-Refresh (`aad8167`). Die Bindungspunkte der Originalkomponenten und die genaue verbleibende IME-Aufrufkette stehen in [NATIVE_SURFACES.md](NATIVE_SURFACES.md). Test- und Buildbefehle stehen in diesem Dokument und in [BASELINE.md](BASELINE.md).
- Bei neuen fachlichen Entscheidungen Spezifikation und diesen Nachweis konsistent aktualisieren.
