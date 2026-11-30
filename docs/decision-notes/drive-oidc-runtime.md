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

## Tatsächlicher W17-Installations-/Startnachweis

[Dispatcher 46334506282](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46334506282) startete den [realen Lauf 46334513512](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46334513512) auf dem Test-Repository-Commit `21c5508`, mit gepinntem Apple-Harness `93cd61cf42c8bd8876a6a1a53b473d2b9b13af40`. Resultat: **success**. Hauptagent hat Job 141571655836 und feste Ergebniszeilen unabhängig abgeglichen.

- Tatsächlicher authentifizierter Download: 94.949.864 Bytes, SHA-256 `1d847db46ee8268d7a9efb1990ff27b70c0ae09279f8e6697b34ab80655b9644`; v3-Zertifikat, Package 7.0.0/1614, Leanback und 25 ARMv7-ELFs geprüft.
- Google TV API 34 x86 auf KVM bootete; ARMv7 JNI der synthetischen Probe tatsächlich ausgeführt. W17 selbst installiert, Leanback-Start vom Activity Manager bestätigt, App-Prozess blieb bis zum letzten Smoke-Kontrollpunkt bestehen; App-Crash-/ANR-Suche fand keine Signale. Harness erfolgreich; Cleanup-Schritt erfolgreich.
- Der Smoke belegt Installation und Launch, nicht vollständige sichtbare Navigation, exakten Foreground-Fokus, Account-Routen oder tatsächliche Audioausgabe. Es wurde noch kein kalibrierter UI-/Videofall ausgeführt. R01 verlangt zusätzlich den Upgradepfad mit dem Altstand; deshalb keiner der 52 vollständigen Abnahmepunkte als bestanden eingetragen.
- Folgeauftrag: gesonderter Lauf mit eigenem tatsächlich beobachtetem Foreground-Guard, 1×-Animationen, Screenrecord und zeitbezogener Frameanalyse; ausschließlich numerische/feste aggregierte Rückmeldung.


## Tatsächlicher W17-Kontextvideolauf

[46334919790](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46334919790), Job 141572925304, W17 SHA unverändert. Hauptagent und Runtime-Owner bestätigten die ausschließlich numerischen Ergebnisfelder unabhängig. Erfolgreich: API-34/Leanback, echte KVM-VM-FD im QEMU-Prozess, ARMv7 JNI, frische APK-Installation und installierter Base-APK-SHA-256, bestätigter App-Vordergrund, zweiter Kaltstart, Animation auf 1× sowie Wiederherstellung, Prozess nach Aufnahme und keine Crash-/ANR-Signale. Cleanup erfolgreich, keine öffentlichen Artefakte.

1280×720: 93 dekodierte nichtflache Frames in 9.960 ms, acht veränderte Framepaare, maximale Lücke 2.055 ms; Winscope-/PTS-Zeitbasis und Startintervall gedeckt. Keine Aussage zur Flüssigkeit der Navigation, insbesondere zu Ruckeln oder Frame-Latenz. Die tatsächliche Hierarchie meldete 49 App-Knoten, sieben fokussierbare und einen fokussierten Knoten, kein Fremdpaket. Die fünf vorab definierten Welcome/Privacy/Terms/Signin/Nav-Marker fehlten. Der Down-Guard meldete unklare/instabile Ausgangsbedingung, **null** Richtungseingaben. Kein beobachtetes D-Pad-/Scrollverhalten. Route mit gezielteren begrenzten Schutzmerkmalen identifizieren; keine hypothetische Route und keine Lockerung auf unbestätigte Aktionen. Vollständige Abnahmematrix weiterhin ohne Pässe.

Gemessener erster Lauf: 13 s SDK-Grundeinrichtung, 110 s Host/KVM/Image/AVD/JNI-Probe, 24 s Transfer, 62 s Harness. Zweiter Lauf: 10+95 s Setup, 30 s Transfer, 77 s Harness mit Video. Wiederholung nur für konkrete neue Prüffälle, keine geschützten Caches.

## Gesonderter privater Rückkanal (synthetische Prüfung)

Eine neu erzeugte 29-Byte-Synthetikdatei wurde im autorisierten privaten Ordner angelegt. Eigentümerzugriff und anschließend genau eine Writer-ACL für das vorhandene Dienstkonto verifiziert; keine weiteren Freigaben und keine Schreibrechte an der APK. Der Schreibversuch erfolgt ausschließlich auf dieser Datei mit separat angefordertem kurzlebigem `drive.file`-Token, exakter Identität und Originalhash. Erfolg erst nach authentifiziertem Eigentümer-Rückabruf mit exaktem Zielhash und Dateigröße; keine umfassende `drive`-Schreibberechtigung und kein tatsächlicher Video-Upload ohne vorherigen synthetischen Nachweis. Diese separate eigene Testdatei anschließend bereinigen, ohne Nutzerdateien zu verändern. Bei fehlender Scope-Freigabe/nicht verfügbarer eng begrenzter ACL bleibt Writer-Pfad offen.

[Synthetischer Rückkanal 46335580201](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46335580201): Read-only-Auflösung fand die eindeutige Datei mit Original-SHA, 29 Bytes und `canEdit`. Der separate `drive.file`-Token erhielt bereits beim Preimage-GET HTTP 404. Kein PATCH wurde gesendet. Der Hauptagent rief die 29 Originalbytes authentifiziert als Eigentümer ab und bestätigte SHA-256 `4ac65f21ca7585c5160da4d9756e8b3adb2671909f0d3d07842a752b891e8de1`; anschließend ausschließlich diese eigene entbehrliche Datei wiederherstellbar in den Papierkorb verschoben. Kein breiterer Scope, kein tatsächlicher Video-Upload. Die eigentliche APK bleibt lesbar und unverändert; ephemere numerische Frameanalyse bleibt möglich.

## Zweiter realer Videolauf: Guard- und Fehlerdiagnose

[46335673320](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46335673320), Job 141575349790: gleicher W17-Hash, tatsächliche Installation/ARMv7-JNI/KVM/Leanback/1× und App-Prozess nach Aufzeichnung bestätigt. Ergebnis `ok=false`: Java-/Prozess-Crashsignal im Diagnoseintervall, kein ANR, Native-Crash oder Native-Load-Fehler gemeldet. Prozess später lebendig; weder konkrete Ursache noch Code-/Phasenzuordnung belegt. 109 dekodierte/nichtflache Frames in 13.088 ms, 14 veränderte Paare, größte Lücke 3.205 ms. Guard 11: Kandidatenliste zwischen zwei Kontrollpunkten verändert, eindeutige native Ressourcen-ID nicht als stabile Ersatzidentität belegt. Kein Web/Edit/Password/Range/Checkable-Control und keine bekannten Route-Marker, 49 eigene Knoten/7 fokussierbar/1 fokussiert. Keine Eingabe gesendet. Als nächste Revision feste Crash-Kategorien pro Startphase und exakte Prozessidentität, tatsächliche Android-Input-Fokusidentität vor reiner Richtungstaste; keine automatische Aktivierung von Zustimmungs-/Account-Aktionen. Kein Abnahmepunkt bestanden.
