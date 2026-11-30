# NAV-102 – Autorisierter ephemerer App-Lauf über Drive und Actions

**Stand:** 30.11.2026, W17 `93cd61c`. Nutzer hat den dokumentierten Pfad ausdrücklich für echte APK-Laufzeittests autorisiert. W17 bleibt eine Testfixture, keine Release-Freigabe.

## Vertrag und vorherige Nachweise

- [Technische Übergabe, Issue #1](https://github.com/ecora2003-max/Apple/issues/1) beschreibt die fest auf Repository-/Owner-ID, `main`, `.github/workflows/drive-tv.yml` und `workflow_dispatch` gebundene GCP-Workload-Identity-Federation im dedizierten Test-Repository.
- [Transferprobe 46332459713](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46332459713): Authentifizierung per kurzlebigem Token, 50 synthetische private Bytes, vollständiger Größen-/SHA-256-Vergleich und Vorhandensein von /dev/kvm. Kein AVD-Start oder App-Test in dieser Probe.
- [Dispatcher 46332452331](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46332452331): Änderungsanforderung per Connector und daraus ausgelöster Workflow ohne permanenten Schlüssel oder manuelle Anmeldung.
- Festes Dienstkonto erhielt durch die autorisierte konkrete Freigabe nur Reader-Rechte für die W17-APK. Metadaten-Auslese bestätigt Eigentümer plus Dienstkonto als Reader; keine öffentliche Freigabe, kein Ordnerzugriff und kein Schreibrecht. Keine privaten Datei-IDs versionieren.
- Die ältere lokale TCG-/ADB-Blockade besteht weiterhin. Die neue Transportmöglichkeit ersetzt den Zwang zu einem privaten GitHub-Repository, nicht den tatsächlichen Laufzeit- oder Datenschutznachweis.

## Integrations- und Prüfgrenzen

W17-Quelle auf exakten Commit und Fixture auf Größe, SHA-256, bekannte Signatur, Paket/Version und ARMv7 pinnen. Download mit kurzlebigem Drive-Read-only-Token; keine tokenhaltigen Befehlsausgaben. Bei fehlender Berechtigung, Mehrdeutigkeit oder Prüfsummenabweichung abbrechen. Je Runner genau eine Emulatorinstanz; AVD- und JNI-Nachweise separat von realem App-Start. Bei geänderter Fixture nur die konkrete neue Datei autorisieren.

Geschützte Daten (APK, UI-Hierarchie, Screenshots, Video/Frames, Original-Logcat, Kontoinhalte) bleiben im ephemeren Arbeitsbereich; keine öffentlichen Artefakte, Caches oder rohen Logs. Keine Kontenanmeldung oder Kauf-/Accountänderungsautomation. Zeitpunkt, Testkennung, Build-Hash, feste Prüfergebnisse, sichere numerische Zeit-/Frame-Messgrößen und ggf. nicht rückführbare Diagnosen dürfen berichtet werden. Private dauerhaft aufzubewahrende Rohbelege benötigen einen gesonderten, autorisierten Rückkanal; aktueller Drive-Abruf ist read-only. Aufnahme ohne belastbare Kalibrierung ist Kontext, keine dynamische Abnahme.

**Erster realer Lauf:** Umsetzung im Test-Repository durch Runtime-Owner in Arbeit. Der Stand der 52 Abnahmekriterien bleibt bis zu tatsächlich ausgeführten, belegten Szenarien unverändert.
