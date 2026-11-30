# Apple Music TV – Layoutbasierte Fernbedienungsnavigation

Ziel dieses Projekts ist eine nachvollziehbare, layoutbasierte TV-Bedienung der vorhandenen Apple Music Android-App für Google TV (insbesondere Philips 55OLED708/12). Die neue Navigation soll den früheren geometrischen Fokus- und Suchscroll-Ansatz vollständig ersetzen. Echte Komponentenaktionen und native Fokuszustände werden von der logischen Navigation und animierten Scrollposition getrennt.

**Status:** U22 ist ein separat signierter, privat gesicherter Testkandidat (Code 1624) mit korrigiertem primärem Navigationseinstieg und Fokusdarstellung. Die horizontale Hauptleiste und die Search-Aktivierung wurden in einer tatsächlichen U21-Diagnose geprüft, aber die Sichtprüfung der Medienkacheln, vollständige Navigation/Animation, 52 Einzelkriterien und Philips-/Audio-Abnahme sind offen. Der tatsächliche U21→U22-In-place-Upgrade im API34-TV-Emulator ist bestanden; einzelne App-Einstellungen und Philips bleiben ungetestet. Maßgeblich sind [Wiederaufnahmestand](docs/RESUME.md) und [Implementierungsstand](docs/IMPLEMENTATION_STATUS.md).

## Verbindliche Dokumentation

| Datei | Zweck |
|---|---|
| [AGENTS.md](AGENTS.md) | Verbindliche Arbeitsanweisungen und Sicherheitsregeln für Codex und andere Coding-Agenten |
| [DECISIONS.md](DECISIONS.md) | Persistentes, suchbares Entscheidungsregister mit Code-, Test- und Abhängigkeitsverweisen; vor Änderungen konsultieren |
| [Gesamtplanung](docs/APPLE-MUSIC-TV-SPEZIFIKATION.md) | Technische Soll-Spezifikation: Architektur, Stilregeln, konkrete Seiten-/Tastenkanten, Positionierungsanker, Sonderfälle, P0–P10 und 52 Abnahmetests |
| [Ausgangsbasis](docs/BASELINE.md) | Erwartete Originaldatei, Referenzprojekt, Verifikations- und Build-Gates |
| [Native Bindungsschicht](docs/NATIVE_BINDING_CONTRACT.md) | Native API-Verträge, Window-/Scope- und Holder-Lifecycle, Position- und Fokusports, Wiederaufnahme der konkreten Original-Owner |
| [Android-TV-Tests](docs/ANDROID_TV_TESTING.md) | Reproduzierbarer Emulator-/ARMv7-Kompatibilitätsprobe und privater App-Laufzeitharness |
| [Implementierungsstand](docs/IMPLEMENTATION_STATUS.md) | Zu aktualisierender Fortschritts-, Test- und Blocker-Nachweis |

## Implementierungsreihenfolge

1. **P0:** Verifizierte Originalbasis, Alt-Navigation vollständig entfernen, unabhängige Geräteanpassungen isolieren.
2. **P1–P3:** Deterministischer Navigationskern, echte native Fokus-/Auswahlzustände, gezielte Positionsanimationen.
3. **P4–P9:** Alle registrierten Hauptseiten, Detailseiten, Mediensteuerung, Verwaltung, Dialoge und Sonderseiten nach den gemeinsamen Verträgen.
4. **P10:** Vollständiger Abdeckungsnachweis, Regression, Gerätetests und erst dann ein geprüfter Build.

Die gemeinsame Spezifikation ist maßgeblich; diese Übersicht ersetzt keine Detailanforderungen. Statuswerte dürfen nur nach dokumentierter Implementierung und tatsächlicher Abnahme geändert werden.

## Ausgangsdateien und Artefakte

Die bereitgestellte Original-APKM liegt im privaten Google-Drive-Ordner **Apple Music**; die genaue Datei und der Verifikationsablauf stehen in BASELINE.md. Zugriff über die autorisierte Arbeitsumgebung bzw. den privaten Aufgabenprompt. Das öffentliche Repository enthält ausschließlich dokumentierte Anforderungen und später selbst erstellte Anpassungs-/Test-/Buildskripte, keine Original-APK, extrahierten proprietären Code, privaten Links oder Signaturschlüssel.

Spätere geprüfte APK-Versionen erhalten eine eindeutige interne TV-Versionskennung und werden als **neue Datei**, nicht als Ersatz einer bestehenden, im privaten Drive-Ordner abgelegt. Weiteres siehe Gesamtplanung Abschnitt 15. Keine Veröffentlichung einer ungetesteten APK.
