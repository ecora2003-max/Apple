# Implementierungsstand

**Stand 29.11.2026:** Planung hinterlegt; vorbereitende Atmos-Arbeitsbasis auf Drive erstellt und statisch geprüft. Noch keine neue Navigationsimplementierung, kein Gerätetest und kein freigegebener TV-Releasebuild.

## Aktueller nächster Schritt

**P0**: Original-APKM und Atmos-Arbeitsbasis aus dem privaten Drive-Ordner bereitstellen; Original-SHA und Original-Splits sind im Vorbereitungsworkspace geprüft, der DEX-Patch der ARMv7-Arbeitsbasis ist statisch bestätigt. Siehe [BASELINE.md](BASELINE.md) für Namen, Prüfsummen, Patch und Signatur. In der Codex-Umgebung diese Dateien erneut verifizieren, den Altstands-Diff und die verbleibenden Kompatibilitäts-/Geräteprüfungen durchführen.

## Arbeitspakete

| Paket | Inhalt | Status | Nachweis |
|---|---|---|---|
| P0 | Originalbasis und Entfernung alter Navigation | Teilweise vorbereitet – Altstands-Diff und Laufzeitprüfung offen | Original- und Atmos-Arbeitsbasis: statische Paketprüfung, siehe BASELINE.md |
| P1 | NavigationGraph, InputRouter, FocusController, Adapter, History | Offen | — |
| P2 | Native Fokus-/Auswahl-/Zustandsdarstellung | Offen | — |
| P3 | Anker, Positionierung, Animation, Clip und Lazy-Adapter | Offen | — |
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
| — | — | Nicht ausgeführt | — | — |

## Abdeckungskatalog

Nach P0 die realen Routen und Originalkomponenten inventarisieren. Keine aus Klassennamen vermutete Route als getestet markieren.

| Route / Scope | Original-Komponente / Rolle | Layouttyp / Anker | Status | Nachweis / Bedingung |
|---|---|---|---|---|
| Noch zu ermitteln | — | — | Nicht inventarisiert | P0 erforderlich |

Status laut Spezifikation: reachable-and-tested, reachable-pending, conditional, native-external, not-applicable (begründet), unsupported.

## Änderungsentscheidungen / Blocker

- Privater APKM-Dateizugriff muss in der späteren Codex-Arbeitsumgebung vorliegen.
- Original-Toolbar-Menüs für Zurück und zusätzliche native Actions inventarisiert, siehe Gesamtplanung Abschnitt 4.3; tatsächliche Sichtbarkeit auf dem TV und N29–N34 bleiben offen.
- Nicht alle server-/kontobedingten UI-Routen sind bestätigt.
- Gerätekalibrierung von Fokus-/Animationsparametern steht aus.
- Reale Signatur- und Upgrade-Kompatibilität nicht geprüft.
- Bei neuen fachlichen Entscheidungen Spezifikation und diesen Nachweis konsistent aktualisieren.
