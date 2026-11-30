# Wiederaufnahmestand

**Stand 30.11.2026 mit Integrationswelle 15.** Der Gesamtplan P0–P10 ist in Arbeit. Die Abnahme der tatsächlichen App und des Philips steht bei **0/52**. Arbeitsregeln, fachliche Anforderungen, Architekturentscheidungen und Nachweise stehen in den verlinkten Quellen. [AGENTS.md](../AGENTS.md) · [Spezifikation](APPLE-MUSIC-TV-SPEZIFIKATION.md) · [Entscheidungsregister](../DECISIONS.md) · [Implementierungsstand](IMPLEMENTATION_STATUS.md) · [Abnahmematrix](acceptance-status.json)

## Verifizierter Stand

| Bereich | Befund |
| --- | --- |
| Git | W13 `30df127437ca9c8cffbd948af0d8d0cfbfe92d06` und Organisationsregeln `b3e77e7` verifiziert publiziert auf `codex/apple-music-tv-navigation`. W14 `86351738f98cef4019d08d4e5794c2aeef631167` und Ressourcenstrategie `6825441` verifiziert publiziert; der Commit mit dieser Fassung enthält den gemeinsam geprüften W15-Stand. Remote bei Wiederaufnahme abgleichen. |
| Entscheidungen | NAV-084–089 ergänzen Home-Grenzen, Artist-Single, Video-Spur- und Subtitle-Dialoge, Pin/Kategorie-Fensterbesitz, native FlowRow und Abnahmematrix. NAV-083 Ressourcenstrategie; vorherige Entscheidungen bleiben maßgeblich. |
| Code und Build | 52 JVM-Suiten, SDK/D8, 194 exakte Bridge-Deskriptoren, fünf sequentielle Patchstufen, Home/Kategorie/Pin und Reflection-Arity, unveränderter Atmos-Methodencode, 25 ARMv7-Bibliotheken sowie ZIP und 16-KiB-Alignment bestanden. Der inkrementelle Nachweis verwendet Welle 14 als Ausgangspunkt. Ein vollständiger Reproduktionslauf ab der Baseline steht aus. |
| Unsignierte Integrationsfixture | SHA-256 `17244c93c36b208e50e48cefb6bc6f3d6b4ad4ac733464c924d6ea48957e3160`. |
| Signierte Testfixture | SHA-256 `65fcbfb2547ec6e36a65396406266e9b0e1129537d3ffd57ce0634fa5698e4bb`, v3-Signatur mit TV.7-Zertifikat verifiziert. Version 7.0.0/1614, Leanback-Einstieg. Separater Upload in den autorisierten privaten Apple-Music-Ordner durch die Integration bestätigt. Version 1614 dient einer frischen Testinstallation. Update von TV.7/1621 und Freigabe sind offen. |
| Öffentliche Sonde | KVM, offizielles Google TV API 34 x86 und ARMv7-JNI sind belegt. Synthetische Videoabläufe mit Animationen auf 1× bestanden. [ABI-Lauf 46314883629](https://github.com/ecora2003-max/Apple/actions/runs/46314883629) · [Synthetischer Videolauf 46319534505](https://github.com/ecora2003-max/Apple/actions/runs/46319534505) |
| Private tatsächliche Laufzeit | Lokaler Softwarestart erreichte Android-Systemdienste und das Ende der Bootanimation. ADB blieb `offline` und `adbd` gestoppt. Der Stock-Kaltstart benötigte 7.372,8 MiB freien Speicher und scheiterte bei 2.402,3 MiB. Lokales KVM fehlt. Acht Harness-Hosttests und zwei Szenarioprüfungen bestanden. Es gab keine App-Installation, keinen Apple-Music-Start und keine App-Videoabnahme. [Laufzeitdiagnose](decision-notes/runtime-next.md) |

## Aktive und nächste Aufgaben

| Aufgabe | Zuständig | Status und nächster ausführbarer Schritt |
| --- | --- | --- |
| P4 Home-Modellgrenzen und Integration | P9-Owner, Hauptagent | W15 behebt den W13-Auditbefund durch echte Slot-STOP-Grenzen. Fehlende Modellvarianten bleiben unsupported; zur Freigabe reale Home-Modelle und Übergänge beobachten und offene Varianten anbinden. |
| P5 Artist | P5-Owner | W15-Pager/-Grid/-Single statisch geprüft; Spotlight/Featured, Header, See-All und Gerätebelege offen. |
| P6 Video-Spurauswahl | P6-Owner | W15 Video-Sprachauswahl-/Subtitle-Dialoge statisch integriert. Kein Beleg für Audio-Umschaltung im Originalcallback. Lyrics-Share, Cast-Chooser, tatsächliche Track-/Queue-Aktionen und Gerätebelege offen. |
| P7 Kategorie/Pin-Verschieben | P7-Owner | W15 Pin-/Kategorie-Verschieben und Fenster-/Modalbesitz statisch geprüft; weitere Editorvarianten und tatsächlicher Entwurf offen. |
| P8 Diagnose und Bearbeiten verknüpfter Apps | P8-Owner | W15 AudioQuality-FlowRow und Download-Warnung statisch integriert; echte Bedingungen und verbleibende Konto-/Systemrouten offen. |
| Ressourcen-/Infrastrukturmanagement | Infrastruktur-Owner | 20-GiB-Workspace knapp, parallele CPU-/RAM-Beanspruchung, kein KVM. Private Drive-Ordner bestätigt; synthetischer Clip und Manifest bytegenau zurückgerufen, 36 FFmpeg-Frames mit korrekten Zeiten. Getesteter und für W15 angewandter exklusiver Build-Lock; 464,5 MiB durch fünf bytegenau reproduzierbare, unbenötigte Alignment-Zwischenprodukte freigegeben, privates Rekonstruktionsmanifest zurückgerufen. [NAV-083 und Ressourcendetails](decision-notes/resource-management.md). Nur reproduzierbare eigene Zwischenstände bzw. verifizierte und freigegebene Archivkopien bereinigen. |
| Abnahme-Harness | P9-Owner | [Fachliche 52er-Matrix](decision-notes/acceptance-next.md) vollständig deklariert; private Wiederverwendung einer vorbereiteten verifizierten Installation wird implementiert. Keine fiktiven UI-Guards. |
| Private App-Abnahme | Hauptagent und zuständige Routen-Owner | Blockiert bis autorisiertem privaten KVM-Runner mit Zugriff auf die signierte Testfixture. Zuerst JNI und Leanback-Start prüfen, danach die tatsächlich erreichbaren Oberflächen kalibrieren, Bedienabläufe aufzeichnen und Befunde an die Owner geben. Das öffentliche `Apple-TV-Tests` liefert allein keine geschützte APK-Bereitstellung. [Harness](ANDROID_TV_TESTING.md) · [Private CI](../tools/private-tv-ci/README.md) · [Szenariogerüste](PRIVATE_VISUAL_SCENARIOS.md) |
| Philips, Audio und Upgrade | Hauptagent mit autorisiertem Gerätezugang | Physische Fernbedienung, Sitzabstand, Ausgabe über TV/Soundbar, Originalfunktionen und Updatepfad mit tatsächlichem Altstand verifizieren. Die App-Abnahme am Emulator und die Geräteabnahme getrennt erfassen. [Spezifikation § 14](APPLE-MUSIC-TV-SPEZIFIKATION.md#14-abnahmekatalog-und-teststrategie) |

Die Owner-Bezeichnungen bezeichnen Arbeitspakete. Bei Wiederaufnahme die konkrete Zuweisung und Arbeitskopie prüfen. Die aktuelle Paketabdeckung einschließlich P0–P3 und P10 steht im [Implementierungsstand](IMPLEMENTATION_STATUS.md#arbeitspakete).

## Vor der Fortsetzung

1. Mit `git status --short --branch`, `git log` und dem Remote-Stand den aktuellen Branch und unveröffentlichte Änderungen feststellen. Aktive Agenten, Arbeitskopien, letzte Entscheidungen und ihre Nachweise mit diesem Stand abgleichen. Neue Kandidaten und W15-Build eindeutig auseinanderhalten.
2. Prüflogs und Artefakt-Hashes dem passenden Commit oder Snapshot zuordnen. Bei geänderten Build-Eingaben die relevanten Kombinationsprüfungen wiederholen. Die 52 Einträge mit `python3 -B tools/check_acceptance_coverage.py` validieren und die jeweilige Testebene beibehalten.
3. Den kritischen Pfad zuerst bedienen und frei gewordene Ultra-Agenten auf konkrete Folgeaufgaben setzen. Solange der private Lauf blockiert ist, Kombinationsprüfungen und unabhängige Originalrouten weiter bearbeiten. Sobald private Laufzeit verfügbar ist, vollständige Bedienabläufe bei Animationen auf 1× aufzeichnen, zeitlich isolierte Assertions gesondert prüfen und nur tatsächlich beobachtete Ergebnisse eintragen. [Visueller Abnahmevertrag](VISUAL_ACCEPTANCE.md)
4. Vor Abschluss das Gate in [AGENTS.md § 5.3](../AGENTS.md#53-abschluss-und-unterbrechung) prüfen. Bei Unterbrechung Gründe, offene Aufgaben, Nachweise und den kleinsten konkreten Wiederaufnahmeschritt aktualisieren.
