# Implementierungsstand

**Stand 29.11.2026:** Die Atmos-ARMv7-Arbeitsbasis und das Vergleichsoriginal wurden in der aktuellen Umgebung verifiziert. Der layoutbasierte Navigationskern, die Darstellungsregeln und der Positionsplaner bestehen erste JVM-Tests. Die Laufzeitintegration mit Apple Music und die Geräteabnahme sind offen.

## Aktueller nächster Schritt

Die App-Komponenten an den gemeinsamen Navigationskern anbinden und ihre Aktionen, Layoutmodelle und Fokusereignisse im laufenden Paket prüfen. Die Laufzeitprüfung von P0 benötigt Android mit ARMv7-Unterstützung. `adb devices -l` hat kein verbundenes Gerät gemeldet. Prüfsummen und erwartetes Zertifikat stehen in [BASELINE.md](BASELINE.md).

## Arbeitspakete

| Paket | Inhalt | Status | Nachweis |
|---|---|---|---|
| P0 | Originalbasis und Entfernung alter Navigation | Statischer Teil geprüft, Laufzeitprüfung offen | Paket, Version, Split-Zuordnung, ARMv7-ELF, Ausrichtung, Zertifikate und Atmos-DEX-Diff verifiziert |
| P1 | NavigationGraph, InputRouter, FocusController, Adapter, History | Kern in Arbeit, native App-Adapter offen | `NavigationCoreTest`, `InputRouterTest` |
| P2 | Native Fokus-/Auswahl-/Zustandsdarstellung | Darstellungsvertrag geprüft, App-Anbindung offen | `FocusPresentationTest` |
| P3 | Anker, Positionierung, Animation, Clip und Lazy-Adapter | Planer und Steuerung geprüft, App-Anbindung offen | `PositionFixtureTest` |
| P4 | Top/Bottom, Hauptseiten, Mediathek, Genre-/Suchseiten | Offen | — |
| P5 | Details, Artists, Mehrzeilenlisten und Shelves | Offen | — |
| P6 | Player, Queue, Lyrics, Video, Cast, Timer | Offen | — |
| P7 | Mediathek-/Playlistverwaltung und Downloads | Offen | — |
| P8 | Modals, Einstellungen, Regler, Formulare, IME | Offen | — |
| P9 | Sonderseiten und vollständige Routenabdeckung | Offen | — |
| P10 | Integration, Abnahme, Gerätetest, Release | Offen | — |

Statuswerte: offen, in Arbeit, teilweise vorbereitet, blockiert, implementiert (Nachweis ausstehend), abgenommen. Ein Paket ist erst abgenommen, wenn seine notwendigen Tests tatsächlich bestanden sind. Tests, die wegen Gerätemangel nicht möglich sind, bleiben ausdrücklich offen.

## Abnahmetest-Protokoll

Verbindliche Test-IDs mit exakten Kriterien im [Hauptdokument, Abschnitt 14](APPLE-MUSIC-TV-SPEZIFIKATION.md#14-abnahmekatalog-und-teststrategie): N01–N34, F01–F06, M01–M07, D01–D03, R01–R02. Alle 52 sind initial offen. N29–N34 ergänzen die seitlichen Top-Aktionsblasen (Zurück und alle conditional Toolbar-Actions).

| Datum | Paket / Test-ID | Ergebnis | Befehl / Commit / Geräte- oder anderer Nachweis | Offene Abweichung |
|---|---|---|---|---|
| 29.11.2026 | P1–P3 | JVM-Tests bestanden | `tools/test-navigation.sh` | Die Tests verwenden kontrollierte Modelle und ersetzen keinen Nachweis am tatsächlichen Android-Layout. |

## Abdeckungskatalog

Nach P0 die realen Routen und Originalkomponenten inventarisieren. Keine aus Klassennamen vermutete Route als getestet markieren.

| Route / Scope | Original-Komponente / Rolle | Layouttyp / Anker | Status | Nachweis / Bedingung |
|---|---|---|---|---|
| Noch zu ermitteln | — | — | Nicht inventarisiert | P0 erforderlich |

Status laut Spezifikation: reachable-and-tested, reachable-pending, conditional, native-external, not-applicable (begründet), unsupported.

## Änderungsentscheidungen / Blocker

- Der Drive-Connector konnte die Arbeitsbasis als Dateireferenz bereitstellen. Der Workspace-Transfer per Standardwerkzeug überschritt 32 MiB. Der direkte authentifizierte Download in einen lokalen Arbeitsordner war erfolgreich. Beide Archive werden außerhalb des Repositorys gehalten.
- Original-Toolbar-Menüs für Zurück und zusätzliche native Actions inventarisiert, siehe Gesamtplanung Abschnitt 4.3; tatsächliche Sichtbarkeit auf dem TV und N29–N34 bleiben offen.
- Nicht alle server-/kontobedingten UI-Routen sind bestätigt.
- Gerätekalibrierung von Fokus-/Animationsparametern steht aus.
- Reale Signatur- und Upgrade-Kompatibilität nicht geprüft.
- Bei neuen fachlichen Entscheidungen Spezifikation und diesen Nachweis konsistent aktualisieren.
