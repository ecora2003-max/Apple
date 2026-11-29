# Wiederaufnahmestand

**Stand 30.11.2026 nach Integration von Welle 13.** Der Gesamtplan P0–P10 ist in Arbeit. Die Abnahme der tatsächlichen App und des Philips steht bei **0/52**. Arbeitsregeln, fachliche Anforderungen, Architekturentscheidungen und Nachweise stehen in den verlinkten Quellen. [AGENTS.md](../AGENTS.md) · [Spezifikation](APPLE-MUSIC-TV-SPEZIFIKATION.md) · [Entscheidungsregister](../DECISIONS.md) · [Implementierungsstand](IMPLEMENTATION_STATUS.md) · [Abnahmematrix](acceptance-status.json)

## Verifizierter Stand

| Bereich | Befund |
| --- | --- |
| Git | Welle 13 als `30df127437ca9c8cffbd948af0d8d0cfbfe92d06` auf `codex/apple-music-tv-navigation` und dem zugehörigen GitHub-Branch. Separate W14-Kandidaten sind noch nicht als gemeinsamer Stand integriert. |
| Entscheidungen | NAV-071–077 umfassen Home-Kurz-/Lang-OK, Queue-Verschieben, Playlist-Titelfeld/IME, Download-Speicherort, Replay und Künstlerinfo, AudioQuality-Bestätigung sowie die lokale Laufzeitdiagnose. |
| Code und Build | 49 JVM-Suiten, SDK/D8, 179 exakte Bridge-Deskriptoren, acht sequentielle Patchstufen mit Original-DEX-Vergleichen, vier Home-Layoutverträge, unveränderter Atmos-Methodencode, 25 ARMv7-Bibliotheken sowie ZIP und 16-KiB-Alignment bestanden. Der inkrementelle Nachweis verwendet Welle 12 als Ausgangspunkt. Ein vollständiger Reproduktionslauf ab der Baseline steht aus. |
| Unsignierte Integrationsfixture | SHA-256 `17e0293050baa847e2d8f36aa80918c5bd849d3053ad47ba968c00478f14c665`. |
| Signierte Testfixture | SHA-256 `335ebb9e28f6a106049aa0c0298808467d0c8db6189f23d42ed4f4820a64f852`, v3-Signatur mit TV.7-Zertifikat verifiziert. Version 7.0.0/1614, Leanback-Einstieg. Separater Upload in den autorisierten privaten Apple-Music-Ordner durch die Integration bestätigt. Version 1614 dient einer frischen Testinstallation. Update von TV.7/1621 und Freigabe sind offen. |
| Öffentliche Sonde | KVM, offizielles Google TV API 34 x86 und ARMv7-JNI sind belegt. Synthetische Videoabläufe mit Animationen auf 1× bestanden. [ABI-Lauf 46314883629](https://github.com/ecora2003-max/Apple/actions/runs/46314883629) · [Synthetischer Videolauf 46319534505](https://github.com/ecora2003-max/Apple/actions/runs/46319534505) |
| Private tatsächliche Laufzeit | Lokaler Softwarestart erreichte Android-Systemdienste und das Ende der Bootanimation. ADB blieb `offline` und `adbd` gestoppt. Der Stock-Kaltstart benötigte 7.372,8 MiB freien Speicher und scheiterte bei 2.402,3 MiB. Lokales KVM fehlt. Acht Harness-Hosttests und zwei Szenarioprüfungen bestanden. Es gab keine App-Installation, keinen Apple-Music-Start und keine App-Videoabnahme. [Laufzeitdiagnose](decision-notes/runtime-next.md) |

## Aktive und nächste Aufgaben

| Aufgabe | Zuständig | Status und nächster ausführbarer Schritt |
| --- | --- | --- |
| P4 Home-Modellgrenzen und Integration | Hauptagent | Unabhängiger W13-Audit belegt, dass gefilterte ungebundene Modelle zwischen zwei gebundenen Elementen beim Graphaufbau übersprungen werden können. Echte Grenzen im nativen Modell absichern und gezielt reproduzieren. Statische Überschriften und nicht verfügbare Aktionen gemäß Spezifikation behandeln. |
| P5 Artist-Pager | P5-Owner | W14-Kandidat zur kombinierten Prüfung. Originalmodell, Nachbarschaften und Rückkehr mit der gemeinsamen Positionierung abgleichen. |
| P6 Einstieg in Video-Spurauswahl | P6-Owner | W14-Kandidat zur kombinierten Prüfung. Native Zielbindung, Fokusübergabe und Rückkehr prüfen. |
| P7 Kategorie-Verschieben | P7-Owner | W14-Kandidat zur kombinierten Prüfung. Originalaktion und Editiergrenzen abgleichen. Weitere Kategorien-/Bearbeitungsvarianten bleiben offen. |
| P8 Diagnose und Bearbeiten verknüpfter Apps | P8-Owner | W14-Kandidat zur kombinierten Prüfung. Originalaktionen und Fenster-/Moduswechsel prüfen. AudioQuality und weitere Einstellungen sind teilweise angebunden. |
| P9 Führende Aktion | P9-Owner | W14-Kandidat zur kombinierten Prüfung. Bestätigten nativen Fokus und originalen Rückweg prüfen. |
| Private App-Abnahme | Hauptagent und zuständige Routen-Owner | Blockiert bis autorisiertem privaten KVM-Runner mit Zugriff auf die signierte Testfixture. Zuerst JNI und Leanback-Start prüfen, danach die tatsächlich erreichbaren Oberflächen kalibrieren, Bedienabläufe aufzeichnen und Befunde an die Owner geben. Das öffentliche `Apple-TV-Tests` liefert allein keine geschützte APK-Bereitstellung. [Harness](ANDROID_TV_TESTING.md) · [Private CI](../tools/private-tv-ci/README.md) · [Szenariogerüste](PRIVATE_VISUAL_SCENARIOS.md) |
| Philips, Audio und Upgrade | Hauptagent mit autorisiertem Gerätezugang | Physische Fernbedienung, Sitzabstand, Ausgabe über TV/Soundbar, Originalfunktionen und Updatepfad mit tatsächlichem Altstand verifizieren. Die App-Abnahme am Emulator und die Geräteabnahme getrennt erfassen. [Spezifikation § 14](APPLE-MUSIC-TV-SPEZIFIKATION.md#14-abnahmekatalog-und-teststrategie) |

Die Owner-Bezeichnungen bezeichnen Arbeitspakete. Bei Wiederaufnahme die konkrete Zuweisung und Arbeitskopie prüfen. Die aktuelle Paketabdeckung einschließlich P0–P3 und P10 steht im [Implementierungsstand](IMPLEMENTATION_STATUS.md#arbeitspakete).

## Vor der Fortsetzung

1. Mit `git status --short --branch`, `git log` und dem Remote-Stand den aktuellen Branch und unveröffentlichte Änderungen feststellen. Aktive Agenten, Arbeitskopien, letzte Entscheidungen und ihre Nachweise mit diesem Stand abgleichen. W14-Kandidaten und W13-Build eindeutig auseinanderhalten.
2. Prüflogs und Artefakt-Hashes dem passenden Commit oder Snapshot zuordnen. Bei geänderten Build-Eingaben die relevanten Kombinationsprüfungen wiederholen. Die 52 Einträge mit `python3 -B tools/check_acceptance_coverage.py` validieren und die jeweilige Testebene beibehalten.
3. Den kritischen Pfad zuerst bedienen und frei gewordene Ultra-Agenten auf konkrete Folgeaufgaben setzen. Solange der private Lauf blockiert ist, Kombinationsprüfungen und unabhängige Originalrouten weiter bearbeiten. Sobald private Laufzeit verfügbar ist, vollständige Bedienabläufe bei Animationen auf 1× aufzeichnen, zeitlich isolierte Assertions gesondert prüfen und nur tatsächlich beobachtete Ergebnisse eintragen. [Visueller Abnahmevertrag](VISUAL_ACCEPTANCE.md)
4. Vor Abschluss das Gate in [AGENTS.md § 5.3](../AGENTS.md#53-abschluss-und-unterbrechung) prüfen. Bei Unterbrechung Gründe, offene Aufgaben, Nachweise und den kleinsten konkreten Wiederaufnahmeschritt aktualisieren.
