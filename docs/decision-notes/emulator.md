# Entscheidungsvorschlag · Android-TV-Laufzeitprüfungen

**Stand 29.11.2026: Harness hostseitig geprüft.** Die ersten GitHub-/App-Laufzeitresultate sind separat nach Ausführung zu dokumentieren. Bezug: P0, P4–P10 und § 14 der [Spezifikation](../APPLE-MUSIC-TV-SPEZIFIKATION.md). Unabhängig von den Owner-Entscheidungen NAV-010 bis NAV-013; Home-/Suchszenarien benötigen die tatsächlichen Pilot-Bindungen, weitere Fälle ihre jeweils dokumentierten Owner.

- `.github/workflows/android-tv-probe.yml` nutzt die in einem erfolgreichen GitHub-Android-Referenzlauf belegte KVM-Runnerklasse. Der [Referenzlauf 45933104974](https://github.com/ecora2003-max/Ernaerungsgedaechnis/actions/runs/45933104974) belegt keinen TV- oder ARMv7-Lauf. Für Apple Music ist der dokumentierte ältere Befund in `443289f` ADB offline, ohne Installation.
- `tools/android_tv_probe/build.sh`, `ArmProbe` und `native.c` bauen/prüfen ein eigenes privates Wegwerf-APK zur Laufzeitvalidierung. `Tv.start` prüft TV, API und ABI. `Tv.run_probe` fordert tatsächliche JNI-Ausführung. Ein Android-Handset-Image oder reine ABI-Angaben genügen für den TV-/ARMv7-Nachweis nicht. 32-Bit-x86-Google-TV-API 34 ist der erste Kandidat, weil Google das Paket anbietet und der frühere Start die ARMv7-Bridge meldete.
- `Tv.run_app` und `run_case` trennen App-Start und einzelne Szenarien, machen fehlende Voraussetzungen sichtbar und bestätigen OK nur bei kontrolliertem Fokusziel. Feste Portwahl, Hostlock, Workflow-Concurrency, ADB-/Boot-Zeitgrenzen und ein frisches AVD schließen konkurrierende Prüfläufe aus. Die öffentliche CI verwendet nur die künstliche Probe. App, APK-Signierung, Daten und Nachweise bleiben privat. Dokumentiert in [ANDROID_TV_TESTING.md](../ANDROID_TV_TESTING.md).
- `tools/test_android_tv_harness.py` sichert den Nachweispfad lokal ab: ungeführtes OK, echte Fokusattribute, Bounds-Änderung, zeit-/paketgebundene Crashsignale, Indiz für ausgeführten JNI-Aufruf und keinerlei Tasten bei fehlender Ausgangslage. Es handelt sich um Hosttests des Werkzeugs.

## Vorschlag für AGENTS.md § 4

- Automatisiere App- und UI-Laufzeitprüfungen mit dem [Android-TV-Harness](docs/ANDROID_TV_TESTING.md), sobald eine autorisierte signierte Fixture und ein nachgewiesen ARMv7-kompatibler TV-Emulator verfügbar sind. Prüfe je Arbeitspaket die geänderten erreichbaren Routen und füge Abnahmekriterien als deterministische Szenarien mit bestätigtem Ausgangszustand, kontrolliertem Fokus, konkreten Tastenfolgen und überprüften Ergebnissen hinzu. Modellausführung, ABI-Sonde, App-Start, UI- und Gerätetest getrennt mit APK-Hash, Systemkonfiguration und Test-IDs berichten.
- Dokumentiere nicht erreichbare oder nicht deterministisch prüfbare Routen als ausstehend bzw. bedingt. Private APK, Signiermaterial, Kontodaten, UI-Dumps, Logcat und Screenshots bleiben außerhalb des öffentlichen Repositorys und der öffentlichen CI. Öffentliche TV-ABI-Probe ausschließlich mit eigenen synthetischen Daten. Halte Verhalten von physischer Fernbedienung, Sitzabstand und Gerätenutzungs-/Audioausgabeeigenschaften für gezielte Philips-Abnahme offen.

## CI-Fortsetzung

Run 46314357318: Hosttests, Java/SDK, KVM und TV-Image-Installation erfolgreich. QEMU-Startvorprüfung scheiterte vor JNI-Ausführung an fehlendem `libpulse.so.0`. Workflow installiert fehlende Hostbibliotheken explizit; nächster Probe-Lauf bleibt eine separate ABI-Prüfung.
