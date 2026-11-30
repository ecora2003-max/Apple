# Ressourcensteuerung und überprüfbare Artefaktablage

Stand 30.11.2026 nach Welle 14. Bezug [AGENTS.md § 5.4](../../AGENTS.md#54-ressourcen-und-ablage) und [Wiederaufnahmestand](../RESUME.md).

## Betrieb und Exklusivzugriff

- Bei der Messung vor W15 waren auf dem 20-GiB-Workspace rund 1,6 GiB und unter `/tmp` rund 1,6 GiB frei. Der Prozess hatte Zugriff auf neun logische CPUs. Die Hostlast lag bei 24,61 / 14,60 / 8,91, von 10,2 GB RAM waren 3,51 GB verfügbar. Es gab keinen Swap und kein `/dev/kvm`. `/dev/shm` belegt RAM. Die Prozessliste war je Ausführung isoliert und erlaubte keine globale Aussage über Leerlauf. Offene Build- und Geräteaufträge deshalb zusätzlich mit den verantwortlichen Agenten abgleichen.
- Zum Zeitpunkt der Messung belegten der Referenz-/Ausgangsbaum etwa 4.666 MiB, die privaten Build-Arbeitsdateien 3.959 MiB (davon der aktive W14-Arbeitsordner 287 MiB) und die gemeinsam verwendete Toolchain 331 MiB. Der zusammengeführte W14-Build ist inzwischen auf `86351738f98cef4019d08d4e5794c2aeef631167` veröffentlicht. Freien Platz vor dem nächsten Build erneut messen. Der W14-Owner verwaltet seine Zwischenprodukte. Diese Prüfung entfernte keine Projektdatei.
- Führe im gemeinsamen privaten Arbeitsbereich eine Liste der ausstehenden und aktiven schweren Aufträge mit Owner, Eingabe-Commit oder Fixture-Hash, Arbeitsbereich, benötigter Ressource und geplantem Freigabepunkt. Verwende einen gemeinsamen Build-Lock, wenn mehrere Agenten den Integrationsbuild starten können. `flock -n -E 75 "$PRIVATE_LEASE_DIR/integration.lock" <build-befehl>` beendet einen konkurrierenden Start mit Status 75. Behalte den Lock bis zum geprüften Output oder dokumentierten Fehler. Derselbe Lock war im Test aus einer unabhängigen Ausführung belegt und sofort nach Freigabe wieder nutzbar. Den ADB-Lock des [Harness](../ANDROID_TV_TESTING.md) je Emulator zusätzlich beachten. Für private CI gilt das vorhandene Workflow-Concurrency-Limit.
- GitHub bietet eine nachgewiesene KVM-Umgebung für die öffentliche synthetische TV-Sonde. Die acht geprüften Branch-Läufe waren abgeschlossen, zuletzt [46325438095](https://github.com/ecora2003-max/Apple/actions/runs/46325438095). Daraus folgt keine Aussage über private CI-Kapazität. Für den privaten App-Lauf den [autorisierten CI-Ablauf](../../tools/private-tv-ci/README.md) mit einem privaten Release-Asset, einen dedizierten lokalen KVM-Emulator oder den später ausdrücklich autorisierten [NAV-102-Pfad](drive-oidc-runtime.md) verwenden. Planung und statische Prüfungen können bis dahin weiterlaufen. [Lokale Emulator-Diagnose](runtime-next.md)

## Ablage und Transfer

Die öffentliche Ablage eigener unbedenklicher Projekt- und Testdateien ist erlaubt. Entscheide für diese Dateien nach Aufwand, Größe, Zugriff, Wiederverwendung und reproduzierbarer Zuordnung zwischen GitHub und einer autorisierten privaten Ablage. Drive ist ergänzend; geschützte fremde Inhalte, personenbezogene Daten und Zugangsdaten dürfen nicht öffentlich abgelegt werden. Die private versionierte TV-APK-Ablage bleibt bestehen.

| Inhalt | Ziel und Prüfung |
| --- | --- |
| Eigener Quellcode, Harness, freigegebene synthetische Fixtures und kleine unbedenkliche Ergebnisse | GitHub, nach Prüfung von Herkunft und Inhalt. Bei öffentlichen Videos nur unbedenkliche synthetische Frames und Zeitreihen verwenden. |
| App-nahe Video-/Bildnachweise, Messdaten und Diagnosen oder umfangreiche Build-Zwischenstände mit Wiederaufnahmewert | Autorisierter privater Apple-Music-Ordner. Die Unterordner `Testvideos`, `Messdaten` und `Diagnosen und Build-Archiv` wurden mit erwarteter Elternzuordnung und Eigentümerzugriff bestätigt. |
| Signierte TV-APK | Separat nach Abschnitt 4 in den autorisierten privaten Apple-Music-Ordner. Einen Build erst bei erfüllter Abnahme als Release bezeichnen. |
| Schlüssel, Zugangsdaten und konto- oder personenbezogene Inhalte | Geschützt am jeweils autorisierten Ort halten. Für veröffentlichungsfähige Ergebnisse unbedenkliche Daten verwenden. |

Erfasse lokal vor dem Upload `stat`-Dateigröße, `sha256sum`, Name, Eingabefassung oder Git-Commit, Testart und erwarteten Inhalt. Prüfe Metadaten des Zielordners und der neu hochgeladenen Datei. Lade die Originalbytes über die authentifizierte Dateireferenz in eine frische private Datei, kontrolliere erneut Größe und SHA-256 und nutze bei zwei verfügbaren Dateien zusätzlich `cmp`. Trage Transferstatus und Nachweis ins Manifest ein. Erst bei erfolgreichem Rückabruf ist die Ablage als Wiederherstellung belegt. Befehls- und Testausgaben prüfen, ohne Bearer-Links, private Pfade oder personenbezogene Rohdaten zu protokollieren.

## Synthetischer Transfer- und Frame-Nachweis

Ein eigens erzeugter FFmpeg-Clip hat 160 × 90 Pixel bei 24 Bildern/s. FFmpeg dekodierte 36 Bilder. Eine weiße 24 × 24-Markierung lag je zwölf Frames bei X = 16, 64 und 112. Der erwartete Zeitstempel `Frame / 24` stimmte für jedes Bild. Die größte beobachtete Bildlücke betrug 41,667 ms. `ffprobe` gab nach dem Rückabruf dieselben Zeitstempel aus. Clip und Messmanifest wurden privat jeweils neu hinzugefügt, der Elternordner, Eigentümerzugriff und die erwartete Größe wurden zurückgelesen. Der authentifizierte Rohabruf beider Dateien war bytegleich.

| Datei | Bytes | SHA-256 |
| --- | ---: | --- |
| `Synthetischer Transfer-Pruefclip.mp4` | 2.692 | `3ed3e3e0b05e035ff3fb2327892f6bc9d78589c6d88b5737f7d5dce9c90e5a93` |
| `Synthetischer Transfer-Messnachweis.json` | 6.808 | `8d30dfdef4dd22c311d0ae3071cb29407c690b105d58426583b7d2a8af606759` |

Die Transfer- und Messprüfung enthält ausschließlich synthetische Testdaten. Apple-Music-App-, Video- und Philips-Abnahmen wurden dadurch nicht ausgeführt.

## Geprüfte Bereinigung und angewandte Lease (W15)

Fünf ausschließlich temporäre, unsignierte TV3–TV7-Ausrichtungsdateien wurden je aus dem bewahrten versionierten Input mit Build Tools 35.0.0 und `zipalign -f -P 16 4` in einer neuen temporären Datei rekonstruiert und per `cmp` bytegenau bestätigt. Keine Referenz in den aktiven oder eingefrorenen Code-/Testarbeitsständen; reguläre Einzeldateien ohne weitere Hardlinks oder Symlinks. Nach Zustimmung des Integrations-Owners ausschließlich diese fünf redundanten Zwischenprodukte entfernt, insgesamt 487.104.578 Bytes (464,5 MiB). Originale, versionierte Eingaben, signierte APKs, Schlüssel und sonst nicht gesicherte historische Varianten bleiben erhalten. Das private Rekonstruktionsmanifest mit individuellen Eingabe-/Ausgabe-Prüfsummen und Befehlen (2.042 Bytes, SHA-256 `d5cd43095d7f4ea620fdb07ac4fafa866ab2bf784026704b5a93a69788c8b106`) wurde im Archiv neu abgelegt, Eigentümerzugriff bestätigt und bytegenau zurückgerufen. Gemessener freier Platz stieg während W15 von 1.326.891.008 auf 1.814.011.904 Bytes. Der kombinierte W15-Companion-/APK-Build und die Signierung nutzten den etablierten exklusiven Integrationslock. Die lokalen Hardware- und privaten CI-Grenzen bleiben unverändert.

## Ausgelagerte Quellcodeprüfungen

Die [Navigation source regression](../../.github/workflows/navigation-source.yml) soll bei Änderungen an eigenen Navigation-Quellen, Build- und Verifier-Schnittstellen separat von der Emulator-Sonde laufen. Sie benötigt weder Original-APK noch private Zugangsdaten, baut ausschließlich den eigenen Companion gegen das öffentliche Android-SDK 35, prüft D8 (min API 30), die kompilierte Reflection-Arity sowie JVM-Regressionsfälle und die Owner-Registry im Host-Fixture. Ein branchbezogener Concurrency-Key ersetzt veraltete Läufe. Die vollständige native Integration, exakte Original-Bridge-Deskriptoren und tatsächliche Laufzeit bleiben separate private Prüfungen. Erster [CI-Lauf 46328274784](https://github.com/ecora2003-max/Apple/actions/runs/46328274784) auf Commit `76919ef7a4cb06cc438f8954b23b72643ea6b658` in 42 s erfolgreich. Die Steps für Modelltests, SDK/D8/Reflection und sechs Owner-Registry-Assertions sind laut Jobdaten und Log bestanden. Der Companion hat SHA-256 `813397fa0d2c6497ae1b1f731394dc63cb2d4066b55522a0c38b454069c25a73`. Keine APK geladen oder Geräteprüfung ausgeführt.

## Gemessene Auswirkung W16/W17

Die öffentliche Source-CI bestand die integrierte W16-Quelle in 46 s ([46330400889](https://github.com/ecora2003-max/Apple/actions/runs/46330400889)) und den W17-Kandidaten mit 55 JVM-Suiten und elf Infrastrukturtests in 43 s ([46330627702](https://github.com/ecora2003-max/Apple/actions/runs/46330627702)). Unabhängig davon dauerte die vollständige private W15-Reproduktion 23 min 54 s und ergab 6.436 identische ZIP-Payloads; nur sechs Zeitstempelbytes wichen ab. Die danach gepinnten privaten Incremental-Builds W16 (115 s, erfolgreicher Wiederholungslauf nach korrigiertem Patcher) und W17 (53 s) verifizierten ihre tatsächlich geänderten DEX-Stufen, sämtliche nativen Bridge-Verträge und den Gesamt-Payloadvergleich unter derselben exklusiven Lease. Die Laufzeiten sind Logspannen verschiedener Prüfumfänge, kein Ersatz für Vollreproduktion. W17 canonicalisiert die nachweislich abweichende eigene ZIP-Metadatenklasse, belegt durch fünf synthetische Tests und tatsächlichen Endcontainer.

W16 und W17 separat privat hochgeladen und vollständig authentifiziert rückgelesen; Größe, SHA-256 und cmp stimmen jeweils. Ausschließlich die beiden neu erzeugten Rückabruf-Duplikate durften nach erfolgtem Vergleich lokal entfernt werden; signierte Originaldateien und private Drive-Versionen bleiben gespeichert. Keine private APK wurde in die öffentliche Source-CI übertragen. Die Geräte-/UI-Abnahme bleibt blockiert bis zum autorisierten privaten Runner.
