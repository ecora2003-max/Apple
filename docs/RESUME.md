# Wiederaufnahmestand

**Stand 30.11.2026 mit Integrationswelle 14.** Der Gesamtplan P0–P10 ist in Arbeit. Die Abnahme der tatsächlichen App und des Philips steht bei **0/52**. Arbeitsregeln, fachliche Anforderungen, Architekturentscheidungen und Nachweise stehen in den verlinkten Quellen. [AGENTS.md](../AGENTS.md) · [Spezifikation](APPLE-MUSIC-TV-SPEZIFIKATION.md) · [Entscheidungsregister](../DECISIONS.md) · [Implementierungsstand](IMPLEMENTATION_STATUS.md) · [Abnahmematrix](acceptance-status.json)

## Verifizierter Stand

| Bereich | Befund |
| --- | --- |
| Git | W13 `30df127437ca9c8cffbd948af0d8d0cfbfe92d06` und Organisationsregeln `b3e77e7` verifiziert publiziert auf `codex/apple-music-tv-navigation`. W14 `86351738f98cef4019d08d4e5794c2aeef631167` verifiziert publiziert; Remote-Stand bei Wiederaufnahme abgleichen. W15-Kandidaten separat. |
| Entscheidungen | NAV-078–082 ergänzen Leading-Toolbar-Fix, Artist-Pager/-Grid, Video-Spuroptionen, Kategorie-Verschiebeentwurf, Diagnose/LinkedApps. NAV-071–077 bleiben für die vorherigen Teilumfänge maßgeblich. |
| Code und Build | 49 JVM-Suiten plus sechs getrennte Leading-Registry-Assertions, SDK/D8, 189 exakte Bridge-Deskriptoren, sechs sequentielle Patchstufen, Original-Kategorie-Vertrag, unveränderter Atmos-Methodencode, 25 ARMv7-Bibliotheken sowie ZIP und 16-KiB-Alignment bestanden. Der inkrementelle Nachweis verwendet Welle 13 als Ausgangspunkt. Ein vollständiger Reproduktionslauf ab der Baseline steht aus. |
| Unsignierte Integrationsfixture | SHA-256 `59e77eef39ada5f5720d30630f41db24e96c7ee56c10b3e35a4333659b177b6a`. |
| Signierte Testfixture | SHA-256 `ef53437ce3185d63c70bfb8bea1b12a336353a2edbfc2bd65623100c2af8f6f6`, v3-Signatur mit TV.7-Zertifikat verifiziert. Version 7.0.0/1614, Leanback-Einstieg. Separater Upload in den autorisierten privaten Apple-Music-Ordner durch die Integration bestätigt. Version 1614 dient einer frischen Testinstallation. Update von TV.7/1621 und Freigabe sind offen. |
| Öffentliche Sonde | KVM, offizielles Google TV API 34 x86 und ARMv7-JNI sind belegt. Synthetische Videoabläufe mit Animationen auf 1× bestanden. [ABI-Lauf 46314883629](https://github.com/ecora2003-max/Apple/actions/runs/46314883629) · [Synthetischer Videolauf 46319534505](https://github.com/ecora2003-max/Apple/actions/runs/46319534505) |
| Private tatsächliche Laufzeit | Lokaler Softwarestart erreichte Android-Systemdienste und das Ende der Bootanimation. ADB blieb `offline` und `adbd` gestoppt. Der Stock-Kaltstart benötigte 7.372,8 MiB freien Speicher und scheiterte bei 2.402,3 MiB. Lokales KVM fehlt. Acht Harness-Hosttests und zwei Szenarioprüfungen bestanden. Es gab keine App-Installation, keinen Apple-Music-Start und keine App-Videoabnahme. [Laufzeitdiagnose](decision-notes/runtime-next.md) |

## Aktive und nächste Aufgaben

| Aufgabe | Zuständig | Status und nächster ausführbarer Schritt |
| --- | --- | --- |
| P4 Home-Modellgrenzen und Integration | P9-Owner, Hauptagent | Unabhängiger W13-Audit belegt, dass gefilterte ungebundene Modelle zwischen zwei gebundenen Elementen beim Graphaufbau übersprungen werden können. Echte Grenzen im nativen Modell absichern und gezielt reproduzieren. Statische Überschriften und nicht verfügbare Aktionen gemäß Spezifikation behandeln. |
| P5 Artist | P5-Owner | W14-Pager/-Grid geprüft. W15-Single-Column-Slice separat geprüft; Spotlight/Featured, Header, See-All und Gerätebelege offen. |
| P6 Video-Spurauswahl | P6-Owner | W14-Einstieg geprüft. W15 native Sprachauswahl-Dialogkandidaten separat geprüft; kein Beleg für Audio-Umschaltung im Originalcallback, Untertitelmodi weiter in Arbeit. |
| P7 Kategorie/Pin-Verschieben | P7-Owner | W14-Kategoriebindung geprüft, W15 Pin-Verschieben inkl. tatsächlichem Fenster-/Modalbesitz vor verzögerter Mutation in Arbeit; weitere Editorvarianten offen. |
| P8 Diagnose und Bearbeiten verknüpfter Apps | P8-Owner | W14-Bindungen geprüft; W15 AudioQuality-Dialog-FlowRow an tatsächlich gemessene native Gruppierung in Arbeit. |
| Ressourcen-/Infrastrukturmanagement | Infrastruktur-Owner | 20-GiB-Workspace knapp, parallele CPU-/RAM-Beanspruchung, kein KVM. Private Drive-Ordner bestätigt; synthetischer Clip und Manifest bytegenau zurückgerufen, 36 FFmpeg-Frames mit korrekten Zeiten. Getesteter exklusiver Build-Lock. [NAV-083 und Ressourcendetails](decision-notes/resource-management.md). Nur reproduzierbare eigene Zwischenstände bzw. verifizierte und freigegebene Archivkopien bereinigen. |
| Private App-Abnahme | Hauptagent und zuständige Routen-Owner | Blockiert bis autorisiertem privaten KVM-Runner mit Zugriff auf die signierte Testfixture. Zuerst JNI und Leanback-Start prüfen, danach die tatsächlich erreichbaren Oberflächen kalibrieren, Bedienabläufe aufzeichnen und Befunde an die Owner geben. Das öffentliche `Apple-TV-Tests` liefert allein keine geschützte APK-Bereitstellung. [Harness](ANDROID_TV_TESTING.md) · [Private CI](../tools/private-tv-ci/README.md) · [Szenariogerüste](PRIVATE_VISUAL_SCENARIOS.md) |
| Philips, Audio und Upgrade | Hauptagent mit autorisiertem Gerätezugang | Physische Fernbedienung, Sitzabstand, Ausgabe über TV/Soundbar, Originalfunktionen und Updatepfad mit tatsächlichem Altstand verifizieren. Die App-Abnahme am Emulator und die Geräteabnahme getrennt erfassen. [Spezifikation § 14](APPLE-MUSIC-TV-SPEZIFIKATION.md#14-abnahmekatalog-und-teststrategie) |

Die Owner-Bezeichnungen bezeichnen Arbeitspakete. Bei Wiederaufnahme die konkrete Zuweisung und Arbeitskopie prüfen. Die aktuelle Paketabdeckung einschließlich P0–P3 und P10 steht im [Implementierungsstand](IMPLEMENTATION_STATUS.md#arbeitspakete).

## Vor der Fortsetzung

1. Mit `git status --short --branch`, `git log` und dem Remote-Stand den aktuellen Branch und unveröffentlichte Änderungen feststellen. Aktive Agenten, Arbeitskopien, letzte Entscheidungen und ihre Nachweise mit diesem Stand abgleichen. W15-Kandidaten und W14-Build eindeutig auseinanderhalten.
2. Prüflogs und Artefakt-Hashes dem passenden Commit oder Snapshot zuordnen. Bei geänderten Build-Eingaben die relevanten Kombinationsprüfungen wiederholen. Die 52 Einträge mit `python3 -B tools/check_acceptance_coverage.py` validieren und die jeweilige Testebene beibehalten.
3. Den kritischen Pfad zuerst bedienen und frei gewordene Ultra-Agenten auf konkrete Folgeaufgaben setzen. Solange der private Lauf blockiert ist, Kombinationsprüfungen und unabhängige Originalrouten weiter bearbeiten. Sobald private Laufzeit verfügbar ist, vollständige Bedienabläufe bei Animationen auf 1× aufzeichnen, zeitlich isolierte Assertions gesondert prüfen und nur tatsächlich beobachtete Ergebnisse eintragen. [Visueller Abnahmevertrag](VISUAL_ACCEPTANCE.md)
4. Vor Abschluss das Gate in [AGENTS.md § 5.3](../AGENTS.md#53-abschluss-und-unterbrechung) prüfen. Bei Unterbrechung Gründe, offene Aufgaben, Nachweise und den kleinsten konkreten Wiederaufnahmeschritt aktualisieren.
