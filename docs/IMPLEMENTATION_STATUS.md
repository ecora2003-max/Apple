# Implementierungsstand

**Stand 30.11.2026 – kombinierte zwanzigste Integrationswelle statisch geprüft, tatsächliche W17/W18/W19-Installation/Start und Kontextvideos ausgeführt, vollständige Laufzeitabnahme offen.** Die TV-/ARMv7-Laufzeitsonde auf GitHub ist erfolgreich. Die neu integrierten Teilowner sind nicht mit vollständiger Routenabdeckung oder Freigabe gleichzusetzen.

## Priorisierte U19-Philips-Regression (NAV-121)

Nutzer-Rückmeldung am tatsächlichen Zielgerät: D-Pad-Reihenfolge und Fokusgestaltung erheblich abweichend, ursprünglicher schwacher Fokus dominant, Scrollanimation zufriedenstellend. Gemeinsame Kernnavigation, echte Fokusdarstellung und tatsächliche Video-/Frameprüfung priorisiert; Sonderrouten zurückgestellt. [Strategie und Beleggrenzen](decision-notes/philips-u19-visual-regression.md). Noch kein neuer App- oder Philips-Pass.

**U21-Abnahme weiterhin offen:** acht reale U19/U21/DIAG-Läufe, 1193 Frames, fünf D-Pad-Eingaben, zwei valide visuelle Endpunkte ohne Verbesserungsnachweis. Passive [Diagnose 46350301882](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46350301882) bestätigt nativen MENU-Startfokus und ausgeführte eigene Draw-Funktion, nicht deren visuelle Qualität. Keine neue vollständige Abnahme der 52 Kriterien. Privater Rohvideo-Rückkanal und tatsächliche befüllte Philips-Oberfläche fehlen; sporadischer Start-NPE offen. [Details und nächster Schritt](decision-notes/philips-u19-visual-regression.md).

### U22 · Kernregression / laufende Integration

U21-Quell-/Bildvergleich erneut ausgewertet, nicht blind wiederholt. NAV-129: Neu-Originaleintritt nur mit vollständig belegter erster nativer Position vor Fokusübernahme; Teilgraph mit unbekanntem Vorspann restauriert nur den exakten verfügbaren Verlaufsschlüssel. NAV-130: native Library-Artwork-RGB, Fokusdarstellung an gültigen Scope/Fenster/Fokussystem gebunden. Vorhandene Scrollpositionierung und Originalaktionen unverändert. NAV-133: native Genre-Titel-Farbe dimmt unabhängig vom Original-Artwork (alpha-erhaltend), keine Layout-/Positionierungsänderung. U22-VersionCode 1624 aus signatur-/hash-geprüftem U21 gebaut und mit dem bestehenden v3-Zertifikat signiert; 203 Bridges, vier Original-DEX und 25 ARMv7 bytegleich. 61 JVM-Suiten, SDK35/D8 und 3+4 Build-Hosttests sowie unabhängige Review grün. U22 bleibt Testkandidat; Private neue U22-Datei hochgeladen, authentifiziert bytegenau zurückgerufen; ausschließlich Eigentümer plus konkreter Test-Runner-Reader. Tatsächlicher U21→U22-In-place-Upgrade [46404169465](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46404169465) bestanden (beide installierten Hashes, UID/User/Erstinstallationszeit/CE-Inode gleich, Updatezeit fortgeschritten, stabile Starts ohne Crash/ANR). Individuelle App-Werte, Philips und UI nicht geprüft. Die 52 vollständigen Abnahmen bleiben offen; Source-/SDK-/D8-Nachweise sind keine visuelle App-Abnahme. Privater Video-Rückkanal erneut synthetisch geprüft, Drive-Anlage scheitert an fehlender SA-Speicherquote, GCS-Bucket-Zugriff an Berechtigung. Neue tatsächliche Suchroutenprüfung [46403150992](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46403150992) belegt auf U21-DIAG fünf deklarierte TOP-Right-Kanten MENU→HOME→NEW→RADIO→LIBRARY→SEARCH und ein Search-OK; SearchLandingFragment gesehen, Header/Genres nicht erreicht. 218 Frames/6 PNG-Paare, 1×, kein Crash, keine Animation-/Medienabnahme. Read-only SA-Inventar [46403960973](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46403960973) bestätigt vollständigen schreibfreien Zugriff auf neun Objekte; eng kontrollierter Rückkanal braucht gesonderte Scope-Entscheidung.

## W17-Laufzeitfortsetzung (NAV-102)

- [Technische Übergabe in Issue #1](https://github.com/ecora2003-max/Apple/issues/1): synthetischer 50-Byte-Transfer per OIDC, Integrität, KVM-Device und Connector-Dispatcher nachweislich bestanden. Konkrete W17-Datei für das vorhandene Dienstkonto nur lesend freigegeben, keine öffentliche Bereitstellung; kein separates privates GitHub-Repository mehr erforderlich für diesen beschränkten Transportpfad.
- [NAV-102](decision-notes/drive-oidc-runtime.md) trennt ephemere geschützte Verarbeitung und öffentliche numerische/abgeleitete Prüfergebnisse. Der [tatsächliche erste W17-Installations-/Startlauf 46334513512](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46334513512) bestand; KVM/API-34-Boot, ARMv7-JNI, APK-Installation, Leanback-Start, lebender Prozess und Crash-/ANR-Suche unabhängig im Job-Log bestätigt. Der [reale Kontextvideolauf 46334919790](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46334919790) bestätigte installierten SHA, echte Gast-KVM, App-Vordergrund, 1× und 93 Frames in 9,96 s (maximale Lücke 2,055 s), aber 0 Richtungstasten wegen unbestätigtem Guard. Kein dynamischer Navigationstest, 52 vollständige Abnahme-IDs unverändert; Upgrade offen.

## Ergänzende P5/P6/P7- und P10-Verträge nach W19

- P5 Live-Provider-/Karten-Emit-Originalbedingungen und P7 native Crop-/Save-/Profilpfade geprüft. Keine ungenutzten Scheinziele oder ungeprüften Crop-Key-Handler in die Produktion übernommen. P6 Press-/Provenienz-Modell bleibt Test-only. NAV-111–113.
- NAV-114: separate U19-Emulator-Upgradefixture von W19 mit ausschließlich Manifest-Code 1622 statt 1614 und unverändertem Versionsnamen. Signed SHA `2dc8fef669c7f8b7db5aa6e5c0a709028fd33ce56c6d75b9c0a0c670d3780beb`, 94.958.056 Bytes; exakter TV.7-Signer und alle W19-Nutzdaten/ZIP-Kompression außer Manifest/Signatur, Android-XML- und Alignment-Prüfung. Bytegleicher unsigned Neuaufbau und authentifizierter privater Rückabruf bestanden. Keine Upgrade- oder Release-Abnahme.
- W19-Realtest [46338921251](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46338921251) bestanden für tatsächliche Installation/Start/KVM/JNI/Hash, kein Crash/ANR; 218 Frames, native Beobachtung Source19/Guard18, 0 Eingaben. 19 Java- und 8 Python-Vorabgruppen grün. U19 bleibt separate Upgradefixture; beide Upgrade-Dateien einzeln für technischen Reader freigegeben. Keine fachliche Navigation nachgewiesen.

- NAV-115: nativer paginierter Künstlerraum mit geladenen Stationszeilen, bedingtem Retry, stabiler Originalmodell-ID und fragmentseitigem Epoxy-Lifecycle. 27 vollständige Methoden in W18 und beiden W19-APKs geprüft, zwei Negativkontrollen. Kein neuer Owner oder realer Rückkehrnachweis.

- NAV-116: Song-Credits-Gruppenslots und separate Kurz-/Langaktionen (auch Künstler ohne Link), passive Merkmalsvarianten trotz originalem Klickmodifier. Statischer Vergleich beider W19-APKs und fünf synthetische Kontrollen (inklusive P7-Crop), gemeinsame lesende DEX-Verifikation. Kein produktiver Credits-Owner oder Geräteabnahme.

- R01 tatsächliches [TV.7→U19-Upgrade 46340253419](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46340253419) erfolgreich (beide APK-Hashes, User/UID/Erstinstallationszeit/CE-Inode gleich, Aktualisierungszeit fortgeschritten, beide Starts stabil ohne Crash/ANR). Kein Nachweis eines Appwertes oder finaler Philips-Release. Passives U19-Inventar verifiziert aktiven SET_PROGRESS-Regler, nicht bloß Fortschrittsanzeige; 0 D-Pad-Eingaben.

## Zwanzigste Integrationswelle (P8, P9 und P10)

- NAV-095: Revoke-Receiver-Identität und aktive sichtbare Fragmentwurzel/Compose-Host zusätzlich geprüft, Originalcallback niemals vom Owner aufgerufen. Exakter Originalvergleich W19 DEX2/3/4 einschließlich normalisierter bestehender Hooks, Kotlin-Receiver und nav_graph.xml grün. 60 lokale JVM-Testklassen, zielgerichtete SDK35-Kompilierung und unabhängige Prüfung bestanden. Konto-/Rückkehrlaufzeit offen.
- NAV-117: neuer W20 Companion-only-Builder schützt präzise W19-Eingabe durch hashverifizierten privaten Snapshot. Vollständige Nicht-Companion-Payloads, alle Kompressionsmethoden, Reihenfolge, Zeitstempel und Alignment werden verglichen. Drei synthetische Gruppen, tatsächlicher vollständiger No-op ZIP-Rewrite bytegleich (W19-SHA, 94.418.091 Bytes). Tatsächlicher W20-Build bestanden (203 Bridges, vier unveränderte Original-DEX und 25 ARMv7-Libs). Unsigned SHA `20e9a0fa19b78bef912f0160d217be02e55a1ba8fb1355bfdd184821bd7a2a33`; signed SHA `0545aa3a383ace7736a93c18eaf1a403d48007a2748d7d5369ce4c52d6bd31d5`, 94.433.569 Bytes, TV.7-Zertifikat, v3, 7.0.0/1614, Leanback/ARMv7/16-KiB/CRC und identische signierte Nutzdaten. Separate private Datei `Apple Music TV W20.apk`; Eigentümer-ACL und vollständiger authentifizierter SHA-Rückabruf exakt bestätigt. Keine Gerätefreigabe. Source [`0e4c9dc`](https://github.com/ecora2003-max/Apple/commit/0e4c9dca28362a6d8ed6ad116f015051ab1c9189), [Source-CI 46341086455](https://github.com/ecora2003-max/Apple/actions/runs/46341086455) und [Inventory 46341086450](https://github.com/ecora2003-max/Apple/actions/runs/46341086450) grün.
- NAV-118: eindeutiger aktiver U19-Regler verhindert weitere ungezielte D-Pad-Eingaben. [Evidenzgrenzen und nächste Voraussetzung](decision-notes/w19-anonymous-focus-gate.md).

- NAV-119: paginierter Retry nur nach bestätigter nativer DataBinding-/Pre-Draw-/Fragmentprovenienz, Listener allein reicht nicht. Sechs zusätzliche Methoden auf beiden W19-APKs verifiziert. W20 erhält keinen Originalhook; separate Kandidatenarbeit ergab NAV-120.

- NAV-120: zwei reproduzierbare, unabhängig bestätigte W20-Host-Diagnosen (`WindowRouteCoordinatorTest --probe-classic-retry`): eine neue Content-Registrierung verdrängt einen fremden native input handoff; suspendierter Fensterzustand kann dennoch einen Ursprungsframe liefern. Produktive Retry-Bindung zurückgestellt; sicherer atomarer Publish-/Remove-Vertrag und tatsächliche UI-Kalibrierung erforderlich. Keine Produktions- oder APK-Änderung.

## Neunzehnte Integrationswelle (P5–P7)

- NAV-107–110: lesende Originalverträge für Konzert-Room (inkl. tatsächlich separate More-Options-Kindaktion) und Lyrics-Holder (13 Methode-/Originalklick-/Generationsverträge) bestätigt auf W17 und W18. Keine neuen produktiven Kanten aus ungesicherter Modell-/Listeneridentität; Korrektur des nicht vorhandenen PathRoom-Retry-Callbacks.
- P7 Fotoquellenliste übernimmt initialen D-Pad-Fokus nach tatsächlichem Attach, Fenster-/Fragmentbesitz und erneuter Gültigkeitsprüfung nach nativer Fokusanforderung. Die zwei unabhängigen Reviewbefunde sind korrigiert. Auswahl, Permission, Kamera, Crop/Save und Systemaktionen bleiben originär.
- 58 lokale JVM-Suiten und zehn gezielte synthetische Preflight-/Originalvertragsfälle grün. W19-Builder führt eine neue native `classes3.dex`-Stufe durch und prüft den konkreten Atmos-Methodenvertrag unabhängig. Vollständiger gepinnter W19-Incremental in 74,152 s, 203 native Bridge-Deskriptoren, Kategorie/Pin/Modal/Arity, 25 unveränderte ARMv7-Libs, unveränderter konkreter Atmos-Methodenvertrag, Original-Artefakte außerhalb der neuen Hookmethode, DEX/CRC/16KiB/ZIP-Payloadvergleich bestanden. W19 `classes3.dex` als Ganzes geändert. Pflegevertrag [NAV-110](../DECISIONS.md). [Source-CI 46337444660](https://github.com/ecora2003-max/Apple/actions/runs/46337444660) in 47 s und [Inventory-CI 46337444715](https://github.com/ecora2003-max/Apple/actions/runs/46337444715) grün. Quellstand [`f9e4fb7`](https://github.com/ecora2003-max/Apple/commit/f9e4fb7c21429c8f6434608f6809fbfd6d1e8689), Tree `a5da4b1c0a746a066fa7d791e2dd705e2ec488c7`, unsigned SHA `2af2a06b33810fe6060376586c50447a67e59bf55062ad788312e5043d8fdd76`.
- Signiert mit bisherigem v3-Zertifikat (94.958.056 Bytes, SHA `1f55b791c258b0f1fbf2c76bfb206963305d5b835097204df2a072de5096bab6`), neue separate private W19-Datei, Eigentümer-ACL und vollständiger authentifizierter Rückabruf mit exakt gleichem SHA und Größe bestätigt. Keine Releasefreigabe; tatsächlicher W19-Kontextlauf dokumentiert, fachliche Abnahme offen.

## Achtzehnte Integrationswelle (P5–P7)

- [Quellstand `b1367bf`](https://github.com/ecora2003-max/Apple/commit/b1367bf622721c60b0e1d46697c32d594640f290), Tree `1b8cb4fe3b8e527fbfcb3a93cf680227a5f23baf`: drei neue native Modellbindungen, echte Fensterbesitz-/Restore-Gates und Schutz vor Fokusmehrdeutigkeit. NAV-103–106. 57 lokale JVM-Suiten, 14 synthetische ZIP-/Preflight-Tests und sechs Owner-Registry-Assertions bestanden. Alle drei Kandidaten unabhängig auf Quell-/Modell-Ebene geprüft. [Source-CI 46336158076](https://github.com/ecora2003-max/Apple/actions/runs/46336158076) (47 s; alle JVM-/ZIP-/Preflight-/SDK/D8-/Reflection-/Registry-Schritte), [Abnahmeinventar-CI 46336158120](https://github.com/ecora2003-max/Apple/actions/runs/46336158120) erfolgreich; keine private APK in Source-CI.
- W18 aus exakt gepinnter W17-Fixture in 88,845 s gebaut. Drei native DEX-Stufen, 202 Bridge-Deskriptoren, Kategorie/Pin/Modal-/Reflection-Vertrag, SDK/D8, vollständiger Payload-/CRC-/DEX-Integritätsvergleich, 25 unveränderte ARMv7-Libs und unverändertes Atmos-relevantes `classes3.dex`, 16-KiB-Alignment und kanonische Companion-Metadaten bestätigt. Unsigned SHA-256 `d8ec6df9de3ffff4f0889d9334e307976174dc193dd3b8c1c80f011e76cee3b8`.
- W18-Testfixture mit demselben v3-Zertifikat signiert, 94.958.056 Bytes, SHA-256 `5fa7a520805bebc2ef51762958baf87644c84cebaef0d5f1c07f024410eae044`. Separate private Datei Apple Music TV W18.apk angelegt, Eigentümer-ACL sowie vollständigen authentifizierten Rückabruf (94.958.056 Bytes, exakt gleicher SHA-256) bestätigt; für die nächste reale Prüfung genau das vorhandene Dienstkonto als Reader verifiziert. W18 tatsächlicher Installations-/Kontextvideolauf durchgeführt, keine fachliche Navigation oder Release.
- [W17-Guard- und Crashdiagnose](decision-notes/drive-oidc-runtime.md#zweiter-realer-videolauf-guard--und-fehlerdiagnose) im Lauf 46335673320: echtes Java-/Prozess-Crashsignal bei später lebendem Prozess, keine Einordnung der Ursache, 109 Frames/13,088 s, 0 Richtungseingaben. Nächster [Diagnoselauf 46336773429](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46336773429) mit strikter PID-/Phasenklassifikation grün, frühere Ursache nicht reproduziert. 176 Frames/16,754 s, Guard18/source2 ohne Eingabe; erster echter W18-Lauf [46337515094](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46337515094) erfolgreich (Hash/KVM/ARMv7/Installation/Leanback/Crash), 114 Frames/15,532 s, zweite unbrauchbare UI-Hierarchie (Guard 2), keine Richtungseingabe. 52 vollständige Kriterien unverändert.

## Siebzehnte Integrationswelle (P5/P7/Infrastruktur)

- [NAV-097–101](../DECISIONS.md): deterministische ZIP-Metadaten ausschließlich eigener erzeugter Einträge, nativer Artist-Banner mit RTL/Prelude/Held-Grenzen, modaler Playlist-Titel mit widerrufbarer Back-Aktion, Callback-Retirement und IME-Timeout-Schutz. Unabhängige Reviewbefunde und gezielte Negativregressionen sind in den jeweiligen Entscheidungen dokumentiert. Lyrics-Share-Originaleinstieg und Auswahl-Callback sind belegt, dynamische Holder-/Zielbindung bleibt offen.
- [Source-CI 46330627702](https://github.com/ecora2003-max/Apple/actions/runs/46330627702) auf dem exakten Kandidaten `88d081912929f4f8e9ac60dbeadcb538b4d196d8`: **55 JVM-Suiten**, fünf synthetische ZIP-Metadatenregressionen, je drei W16/W17-Preflight-Tests, SDK/D8/Reflection und sechs Owner-Registry-Assertions bestanden in 43 s, ohne private Original-APK.
- **Eine neue native DEX-Stufe**, 200 exakte Bridge-Deskriptoren, Kategorie/Pin/Modal- und Reflection-Verträge, SDK/D8, 25 unveränderte ARMv7-Libs, unverändertes Atmos-relevantes `classes3.dex`, vollständiger ZIP-Payloadvergleich, 16-KiB-Alignment und kanonischer eigener Companion-Zeitstempel bestanden. W17 unsignierte SHA-256 `f641faeb3bc8e07adc8e27ca10517b38c3d46f69121a183606b59e3067744a19`; signierte SHA-256 `1d847db46ee8268d7a9efb1990ff27b70c0ae09279f8e6697b34ab80655b9644`, 94.949.864 Bytes, TV.7-Zertifikat/v3, 7.0.0/1614, ARMv7/Leanback; separate private Ablage, Eigentümerzugriff und vollständiger authentifizierter Bytevergleich bestätigt. Keine Freigabe oder Update von 1621.
- Vollständige W15-Payload-Reproduktion in 23 min 54 s, inkrementeller W16-Lauf in 115 s und W17 in 53 s (Logspannen, unterschiedlicher Prüfumfang). Echte W17-APK zeigt Zeitstempel 1980-01-01 für eigenes `classes5.dex`. Keine Behauptung eines vollständigen W17-Neuaufbaus mit identischer Gesamtdatei.
- **0/52 tatsächliche Abnahmen.** Weitere Banner-Producer, Spotlight/Featured, Lyrics-Share, weitere native Editor- und Accountpfade, Private-App-UI, Video/Animationen, Philips-/Dolby-Atmos-Ausgabe und Upgrade bleiben offen. [Privater Testpfad](../tools/private-tv-ci/README.md).

## Sechzehnte Integrationswelle (P5–P8)

- [NAV-092–096](../DECISIONS.md): nativer alternativer Künstlerheader mit RTL und Native-Prelude-Grenze, Cast-Chooser mit stabiler Route/Accessibility- und Recycling-Schutz, Playlist-Beschreibung mit IME- und Fokus-Timeout-Schutz, native LinkedApps-Toolbar. Vorherige W16-Quellreview-Befunde korrigiert; [vier konkrete private Abnahmevarianten](decision-notes/w16-acceptance-variants.md) bleiben offen.
- [Source-CI 46329008926](https://github.com/ecora2003-max/Apple/actions/runs/46329008926) bestand **54 JVM-Suiten**, 3 inkrementelle Preflight-Tests, SDK/D8/Reflection und 6 Owner-Registry-Assertions ohne Original-APK. Die verifizierte Anwendungsquelle blieb bei der Korrektur des realen ersten DEX-Laufs unverändert. Der Playlist-Patcher überspringt jetzt ausschließlich registerlose Instruktionen; der zweite vollständige inkrementelle W16-Lauf bestand.
- **Vier native Patchstufen, 198 exakte Bridge-Deskriptoren, Kategorie/Pin, Modal- und Atmos-Verträge, SDK/D8, kompiliertes Reflection-Arity, fünf DEX, 25 ARMv7-Libs, vollständiger ZIP-Payloadvergleich und 16-KiB-Alignment bestanden.** Eingefrorener Kandidat `9628f4f`, Patchkorrektur `69206ac`; W16 unsignierte SHA-256 `659796b4c46ec7e029099dc89a6ba0fbbab2ef8764fe1b61b513b2a5bde15ced`. Signierter Testbuild SHA-256 `124b0bdeb04cc3a9e6aaefc5071c0111372258145fce38e79f8d2191211a2e8c`, 94.945.768 Bytes, v3 und TV.7-Zertifikat bestätigt, Versioncode 1614 / Versionname 7.0.0, ARMv7 und Leanback. Separater privater Upload bestätigt; authentifizierter Rückabruf bytegleich per cmp, SHA-256, Größe und Eigentümerzugriff. Kein Upgrade von 1621 oder Release.
- Separater [W15-Vollreproduktionsvergleich](decision-notes/w15-reproduction.md) bewies 6.436 bytegleiche ZIP-Payloads; exakt sechs ZIP-Zeitstempelbytes weichen ab. Eine spätere Metadatenkorrektur ist im isolierten W17-Kandidaten vorbereitet.
- **0/52 tatsächliche Abnahmen.** Bedingte Banner/Spotlight, weitere native Formulare/-Share, echte Cast-Geräte/Trackausgabe, UI-Video-/Philips- und Upgradeabnahme bleiben offen.

## Private Testvorbereitung

[NAV-090](../DECISIONS.md): Der neue explizite `--reuse-installed`-Modus des Harness prüft eine bytegleiche installierte private Basis-APK, aktuellen Benutzer, tatsächlichen Ausgangsguard und ABI. Die laufende App wird weder neu gestartet noch deinstalliert. Alle 37 Python-Hosttests bestanden; die tatsächlichen ADB-/Gerätepfade sind noch nicht ausgeführt. Der ursprüngliche frische Installationsmodus bleibt Standard. Die vollständige fachliche [52-Punkte-Matrix](decision-notes/acceptance-next.md) ist deklariert, echte Abnahme 0/52.

## Fünfzehnte Integrationswelle (P3–P8)

- [NAV-084–088](../DECISIONS.md): Home-Lücken stoppen kurze Kanten ohne alte Geometrie-Navigation; einspaltige native Künstlerabschnitte; tatsächliche Video-Sprachauswahl- und Subtitle-Dialogmodelle mit exaktem Decor-Besitz; Pin-/Kategorie-Verschiebeaktionen ausschließlich bei gültiger Fensterzuständigkeit; native AudioQuality-Layoutgruppen und Download-Warnung.
- **52 JVM-Suiten, SDK/D8, 194 exakte Bridge-Deskriptoren, 5 sequentielle DEX-Patchstufen, Original-Home/Kategorie/Pin- und modal/Atmos-Verträge sowie kompiliertes Reflection-Arity, 25 ARMv7-Libs, ZIP und 16-KiB-Alignment bestanden.** Inkrementell ab Welle 14, unsignierte Fixture SHA-256 `17244c93c36b208e50e48cefb6bc6f3d6b4ad4ac733464c924d6ea48957e3160`; signierte Testfixture SHA-256 `65fcbfb2547ec6e36a65396406266e9b0e1129537d3ffd57ce0634fa5698e4bb` mit demselben TV.7-Zertifikat (Versioncode 1614, kein Upgrade/Release). Der gemeinsame Buildabschluss lief unter exklusiver Ressourcen-Lease. Die signierte W15-Testdatei wurde separat im autorisierten privaten Drive-Ordner hinzugefügt. 464,5 MiB reproduzierbare Alignment-Zwischenprodukte nach geprüftem Manifest bereinigt.
- Grenzen: Original-Audiosprache-Callback schließt nur Dialog, kein belegter Audio-Trackwechsel. Home nicht gebundene Modelle bleiben unsupported und werden pro Typ gemeldet. Weitere Artist-/Editor-/Feed-/Player-/Account- und bedingte Originalvarianten offen. **0/52 tatsächliche App-/Philips-Abnahmen**; 52 Hosttestsuiten zählen nicht als Abnahmekriterien.
- Ressourcen [NAV-083](../DECISIONS.md): private Drive-Unterordner, byteidentischer Upload/Rückabruf synthetischer Clip und Manifest, 36 FFmpeg-Frames und Zeitstempel, exklusiver Build-Lock; keine echte App-Videoaufzeichnung. Private Runner-/Geräte-Laufzeitblocker unverändert.

- Vollständiger, unabhängiger [W15-Reproduktionsvergleich](decision-notes/w15-reproduction.md): alle 6.436 ZIP-Einträge einschließlich fünf DEX und 25 ARMv7-Libraries bytegleiche Payloads; genau sechs Bytes der DOS-Zeitstempelfelder des generierten Companion-Dex verschieden. Nicht identische Gesamtdatei, keine App-Laufzeit.

## Vierzehnte Integrationswelle (P4–P8)

- [NAV-078–082](../DECISIONS.md): Leading-Aktion der gemeinsamen Compose-Toolbar an tatsächlichen Callback-Wrapper übertragen, Künstler-Pager und reguläres mehrspaltiges Raster, native Video-Track-Aktionsleiste, Kategorie-Verschieben über Originalentwurf und tatsächliche Slots, Diagnose-Viewport und LinkedApps-Auswahl im Editzustand. Keine neue Konto- oder Wiedergabetransaktion.
- **49 JVM-Suiten, 6 gesonderte Leading-Registry-Assertions, SDK/D8, 189 exakte Bridge-Deskriptoren, 6 sequentielle Patchstufen (zwei davon über je zwei DEX-Dateien), Original-Kategorie-Vertrag einschließlich kompiliertem Reflection-Arity-Nachweis, unveränderter Atmos-Methodencode/25 ARMv7-Libs, ZIP und 16-KiB-Alignment bestanden.** Inkrementell ab Welle 13; unsigniertes Fixture SHA-256 `59e77eef39ada5f5720d30630f41db24e96c7ee56c10b3e35a4333659b177b6a`, signierte Testfixture SHA-256 `ef53437ce3185d63c70bfb8bea1b12a336353a2edbfc2bd65623100c2af8f6f6`; TV.7-Zertifikat bestätigt, Versioncode 1614, separate Testdatei im autorisierten privaten Drive-Ordner hinzugefügt, kein Update-/Release-Nachweis.
- Unabhängige Prüfung: Home-Graph kann nicht registrierte Modelle zwischen gebundenen Elementen überspringen (Korrektur in Arbeit). Kategorie-Callback-Signatur mit vier Parametern stimmt; zusätzlich geplante Generation-/Fensterbesitz-Prüfung vor verzögerter Originalaktion. Weitere P5-, P6-, P7-, P8-Slices in Arbeit. **0/52 tatsächliche Abnahmen**, geschützter KVM-Runner-Zugriff bleibt blockiert.
- Organisation: [AGENTS.md](../AGENTS.md) und [RESUME.md](RESUME.md) mit kontinuierlichem Abnahmegate und Wiederaufnahmestand in separatem Commit `b3e77e7` verankert.

## Dreizehnte Integrationswelle (P4, P6–P9)

- [NAV-071–077](../DECISIONS.md): Home-Kurz-/Lang-OK mit bestätigt gebundener Originalaktion und Ursprungsframe; echte Queue-Vorschau/Verschiebeaktion und Korrektur des Song-Edit-Eingabemodus; ursprüngliches Playlist-Titelfeld mit nativer IME; Download-Speicherort, Replay- und modal dargestellte Künstlerinfo-Schließenaktion, AudioQuality-Bestätigung. Teilbereiche, keine Gesamtfreigabe.
- **49 JVM-Suiten, SDK/D8, 179 exakte Bridge-Deskriptoren, 8 sequentielle Patchstufen mit Original-DEX-Vergleichen (einschließlich der zwei DEX-Dateien für Künstlerinfo), 4 native Home-Layoutverträge, unveränderter Atmos-Methodencode/25 ARMv7-Libs sowie ZIP/16-KiB-Alignment bestanden.** Privates unsigniertes Fixture SHA-256 `17e0293050baa847e2d8f36aa80918c5bd849d3053ad47ba968c00478f14c665`. Der kombinierte inkrementelle Build wurde gegenüber Welle 12 geprüft; ein vollständiger erneuter Aufbau ab der Baseline bleibt gesondert.
- Lokale tatsächliche Google-TV-Softwarestartversuche: Android-Systemdienste und Ende der Bootanimation erreicht, ADB blieb offline, adbd gestoppt. Stock-Kaltstart mangels 7.372,8 MiB freiem Speicher blockiert. Keine App-Installation, kein echter App-Lauf und kein App-Video. 8 Harness-Hosttests und 2 Szenarioprüfungen bestanden. [Diagnose](decision-notes/runtime-next.md). Der nachgewiesene KVM/ARMv7-JNI-Runner braucht die autorisierte private APK-Übergabe. **0/52 tatsächliche Abnahmen.**

## Zwölfte Integrationswelle (P4, P5, P8)

- [NAV-068–070](../DECISIONS.md): weitere echte Home-Karten/Carousel-Produzenten, tatsächlich separate Albumtiteloptionen, native Wiedergabe-, Daten-, Bewegungs-, Benachrichtigungs- und AudioQuality-Optionen. Keine Änderung der originalen Aktionen.
- **48 JVM-Suiten, SDK/D8, 168 exakte Bridge-Deskriptoren, zwei sequentielle DEX-Stufen, 4 native Home-Layoutverträge, Atmos-Methodencode/25 ARMv7-Libs, ZIP/16-KiB-Alignment bestanden.** Privates unsigniertes Fixture SHA-256 `44eedf5a5130c7e1ec4ed07347cdd8bdb55f9afc858546fe1b102e082bf4839d`. Kein realer UI-/Philips-Pass und kein Release.
- Weitere native Varianten sowie private Laufzeitverifikation in Arbeit.

## Elfte Integrationswelle (P3–P5, P8)

- [NAV-064–067](../DECISIONS.md): echte Compose-Album-Related-Shelves (gebundene Ein-Karten-Pager), neuer GiftCard-Dialogowner, Neu-/Radio-Ursprung vor der Originalaktion und gemessene Legacy-Epoxy-Viewportbegrenzung. Die vorherigen Auditbefunde bleiben durch Regressionen abgesichert.
- Nachweis: **47 JVM-Suiten, SDK/D8, 166 exakte Bridge-Deskriptoren, drei sequentielle Original-DEX-Prüfstufen, unveränderter Atmos-Methodencode/25 ARMv7-Libs, ZIP/16-KiB-Alignment bestanden.** Privates unsigniertes Fixture SHA-256 `eb55b3848b3a46d9380aa29cb6faa864822d9f72a5286f10db695152b2d8fbd1`; testweise signierter Build SHA-256 `8be57aaa64dd2b0aefadcaa09f40633982389581d15ffd97d86d753e61664aba` mit demselben TV.7-Zertifikat (v3), Paketversion 1614/7.0.0 und Leanback MainActivity. Nur für neue private Emulator-Testinstallation, kein Upgrade von 1621 und kein Release.
- Der signierte Testbuild wurde neu im autorisierten privaten Drive-Ordner abgelegt, ältere APKs nicht ersetzt. Größe und private Sichtbarkeit anhand der Metadaten zurückgelesen; keine Installation. [Abnahme-Inventar-CI 46322194550](https://github.com/ecora2003-max/Apple/actions/runs/46322194550) bestanden; weiterhin 0/52 echte App-Abnahmen. Der zusätzliche Wiederholungsbuild der älteren Welle 10 wurde wegen knappem Scratch-Speicher vor Abschluss beendet (kein vollständiger Reproduktionsnachweis); alle elf inkrementellen Stufen und der letzte kombinierte Build sind separat geprüft.
- Weiterhin offen: nicht gebundene Modellvarianten (z. B. mehrspaltige Related-Pager, separate Track-Optionen, Formulare, Sonderseiten), private tatsächliche App-Abnahme 0/52. Keine Freigabe. Die öffentlichen dynamischen Video-Sonden testen ausschließlich synthetische Inhalte.

## Zehnte Integrationswelle (P1–P3, P6, P7, P9)

- [NAV-059–063](../DECISIONS.md): tatsächlicher Video-Seek mit nativer Bestätigung und exklusiver Fokusabgabe, moderne Download-Speicherzeilen, statische Lyrics-Leseoberfläche. Unabhängige QA-Korrekturen für PendingFocus-Nativabgabe, abgebrochene Shelf-Positionierung und sichtbare Mediathek-Unterlisten-Grenzen.
- **45 JVM-Suiten, 15 Cross-Region-Szenarien, 11 Position-Szenarien, sieben Video-Szenarien, SDK/D8, 159 exakte Bridge-Deskriptoren, sequentielle DEX-Vergleiche, Atmos-Methodencode/25 ARMv7-Libs und ZIP/16-KiB-Alignment bestanden.** Privates unsigniertes Fixture SHA-256 `6019aba2630a0220f68064c257697934f311761ac41d4479f812b2fd59f666a5`. Negativkontrolle: unveränderter Coordinator scheitert am neuen Pending-Boundary-Test. Keine echte App-/Philips-Abnahme.
- Offen: abweichende native Routen/Modelle, insbesondere verwandte Compose-Album-Shelves, native Video-Spurauswahl, Queue-/Kategorie-Reorder, Chart/Room/Sonderseiten, Formulare und vollständige Abnahme. Weitere Auditkorrekturen für Feed-Origin und Epoxy-Viewport in Arbeit. Private Runner-Übergabe fehlt.

## Neunte Integrationswelle (P5, P8)

- [NAV-057/058](../DECISIONS.md): Compose-Album-Header mit Originalaktionen und eindeutige geladene native Paging-Titel, optionaler Vollalbum-CTA; native Konto-/Restriction-Listen über vorhandenen Model-Owner. Ungebundene Related-Gruppen/Options und Formulare bleiben explizite Grenzen.
- **43 JVM-Suiten, 13 Cross-Region-Szenarien, 20 Toolbar-Assertions, SDK/D8, 156 exakte Bridge-Deskriptoren, sequentielle DEX-Stufenverifikation, unveränderter Atmos-Methodencode/25 ARMv7-Libs, ZIP/16-KiB-Alignment bestanden.** Privates unsigniertes Fixture SHA-256 `da777f87ab105a3e316d5020099887bebaa03ff54f6c6c14d932d9c24a470e34`.
- Privates signiertes Wave9-Emulatorfixture SHA-256 `2b54985dad49d8c98b71323c15f93bd4d78291b7b784d5deaf7ea451033a415f`, v3-Signatur, Zertifikat wie TV.7: `75e7f7ec88f61c0b35114ec6c63f1c45d20fb7ca733c4a6abb481ad7d72d6ff7`. Leanback MainActivity, Version 1614/7.0.0; keine Upgradeversion für 1621 und keine Releasefreigabe. Keine Installation.
- Unabhängiger Prüfbefund: nativ delegierte DOWN-Kante vom Video-Transport kann alten Focus-Scope behalten; nächste Welle bindet den nativen Slider und muss Fokusabgabe/Restore nochmals prüfen. Private App-Abnahme weiterhin 0/52. Alle verfügbaren GitHub-Repositories sind öffentlich; der lokale CLI-Zugang ist nicht authentifiziert. Autorisierte private Laufzeitumgebung fehlt.

## Achte Integrationswelle (P4, P6, P7, P8)

- [NAV-052–056](../DECISIONS.md): Radio-Breitraster und tatsächliche CTA-Nachbarschaften, fünf Original-Video-Controls/Reveal, nativer Downloadstatus-Dialog (Pause/Resume, Cancel-All), Crossfade-Dauer im abgegrenzten Modus. Chart/Room- und Kontoformular-Audits trennen Originalaktionen von offenen Varianten.
- **42 JVM-Suiten, 13 Cross-Region-Szenarien, 20 Toolbar-Assertions, SDK/D8, 146 exakte Bridge-Deskriptoren, DEX-Stufenvergleiche, unveränderte Atmos-Methode/25 ARMv7-Libs und ZIP/16-KiB-Alignment bestanden.** Privates unsigniertes Fixture SHA-256 `4791f8bbc6d9e9a391c02002cfbba02a5dd0dad1a987bd0eec2ae7aac631b640`.
- Private Videoabnahme blockiert: kein ADB-Gerät und kein lokales KVM. [Private CI-Vorlage](../tools/private-tv-ci/README.md) ist vorbereitet und noch nicht privat ausgeführt. Nur synthetische Videoaufnahmen und ARMv7-Laufzeit auf öffentlichem Runner nachgewiesen (siehe Welle 7).
- Weitere Teilowner für Compose-Album/Paging, native Kontolisten, tatsächliche Speicherverwaltung, Videofortschritt und Sonderseiten in Arbeit. Freigabe und aktuelle TV.8-Veröffentlichung ausdrücklich offen.

## Siebte Integrationswelle (P4, P7, P8)

- [NAV-045–047](../DECISIONS.md): tatsächlich verlinkte Neu-Überschriften und Karten einer LazyColumn-Gruppe; regulärer nativer Playlist-Picker samt festem Suchfeld und IME; Haupteinstellungen/Crossfade-Optionen, native Atmos-Preference-Liste. Das gerätespezifische externe EQ-Systempanel bleibt original.
- **38 JVM-Suiten, 13 Cross-Region-Szenarien, 20 Toolbar-Assertions, SDK/D8, 130 exakte Bridge-Deskriptoren, sequentielle DEX-Prüfung, unveränderter Atmos-Methodencode und alle 25 ARMv7-Libs, 16-KiB-Alignment bestanden.** Privates unsigniertes Fixture SHA-256 `2b1693d70e02ba9681a198324bcb80a6c7c3e68670ccc43e992389c28478a321`.
- In Arbeit: Video-Steuerung, weitere Radio-CTA-Nachbarschaften, Compose-Album-Header und Paging-Zeilen, Download-Modal, Crossfade-Edit-Modus. Weitere Varianten und tatsächliche UI-Erreichbarkeit offen.
- **[CI 46319534505](https://github.com/ecora2003-max/Apple/actions/runs/46319534505) bestanden:** TV API 34/ARMv7-JNI, drei tatsächlich aufgezeichnete synthetische Fälle bei Animationen 1×, Display 1280×720, Capture 640×360. Positiv 46 Frames, max. Gap 69,47 ms und 21 Zwischenpositionen, Fokus 34,90 ms vor beobachteter Bewegung. Negativ 18 Überlagerungsframes erkannt (max. Gap 36,24 ms); Rapid max. Gap 37,33 ms, konservative Input-Trennung 320 ms. HWUI-Deadline-Verletzungen 93/119, 95/119, 81/120 separat diagnostisch, kein physischer Smoothness-Nachweis. [Maskierte synthetische Videos und Zeitreihen](https://github.com/ecora2003-max/Apple/actions/runs/46319534505/artifacts/15333750895), Ablauf 06.12.2026 UTC. Keine privaten Aufnahmen. Volle private Kontextaufnahme überspringt keine bewertbare Eingabe unbemerkt; sie bleibt dennoch getrennt von isolierten Frame-Assertions. Private App-/Philips-Abnahme weiterhin ausstehend.

## Sechste Integrationswelle (P4, P5, P6, P7)

- [NAV-040–043](../DECISIONS.md): nativer Pin-Editor, tatsächliche Adjazen­z unlinked Neu-Regale, Compose-Artist-Header und Top-Songs-Modell, modaler Sleep Timer. Keine vollständige Routenabdeckung.
- **36 JVM-Suiten, 13 Cross-Region-Szenarien, 20 Toolbar-Assertions, SDK/D8, 123 exakte Bridge-Deskriptoren, sequentielle DEX-Komparatoren, Atmos-Methodencode, unveränderte 25 ARMv7-Libs und 16-KiB-Alignment bestanden.** Unsigniertes privates Fixture SHA-256 `eef38b99154cc1a805e7e04c3289e52571e0d05fbea0d4fb3d662aa81f3cc5e0`.
- Das vorherige private signierte Wave5-Testfixture SHA-256 `bad5426193959223559ed5d4f5e700def2220211d45f30825b8919495183ed4a`, Paket com.apple.android.music, Version 1614/7.0.0, hat laut apksigner dasselbe Zertifikat wie TV.7 (SHA-256 `75e7f7ec88f61c0b35114ec6c63f1c45d20fb7ca733c4a6abb481ad7d72d6ff7`). Kein Update für TV.7/1621, kein Release und keine Geräteinstallation.
- [Synthetische Video-CI 46318682193](https://github.com/ecora2003-max/Apple/actions/runs/46318682193): negativer Überlagerungstest erkennt den eingebauten Fehler in 18 Frames (max. Gap 38,76 ms); schneller Eingabeablauf bestanden (max. Gap 38,27 ms). Positiver Ablauf: sechs Einzelprüfungen positiv, 19 Zwischenpositionen, Fokus vor Bewegung um 45,16 ms; Gesamtstatus inconclusive wegen 155,16 ms Frame-Gap gegenüber 140 ms Limit. Keine Apple-App-Abnahme.
- Durchgehende private Mehrschrittaufnahme mit aktivierten Animationen, Zeitbezug, Input-/Endguards und 180-s-Aufnahmegrenze ergänzt; Hosttests bestanden. Separater Lauf zu isolierten Frame-Assertions, privater Durchlauf noch nicht möglich. [NAV-044](../DECISIONS.md).
- Offen: weitere Feed-/Album-/Verwaltungs-/Video-/Einstellungstypen, vollständige Abnahme und Philips/Atmos-Ausgabe. Private Laufzeitinfrastruktur unverändert blockiert.

## Fünfte Integrationswelle (P4, P6, P7, P8)

- [NAV-035](../DECISIONS.md): isolierte Feed-Teilbereiche geben nur die ausdrücklich nicht modellierten Grenzen nativ weiter; vorhandene Modellkanten/Long-Press und bestätigte native OK-Aktionen behalten Vorrang.
- [NAV-036](../DECISIONS.md): echte Suchergebniszeilen mit Modellindex, Kategorie und Originalaktionen; Mediathek-Vorschläge nur nach bestätigter Query-/Response-Provenienz. Unklare Modelle/Query-Wiederholungen bleiben nativ.
- [NAV-037](../DECISIONS.md): nativer Kategorie-Toggle-Editor und Original-Done; [NAV-038](../DECISIONS.md): synchronisierte Lyrics mit explizitem Lesemodus und unabhängigem Playback-Highlight, verbundener Cast-Dialog mit originalem Lautstärkehandler. [NAV-039](../DECISIONS.md): einzelne native Präferenzoptionen.
- **32 JVM-Suiten, 13 Cross-Region-Szenarien, 20 Toolbar-Assertions, SDK/D8, kombinierte DEX-Stufenprüfung, 105 genaue Bridge-Deskriptoren, Atmos-Methode, 25 ARMv7-Bibliotheken, ZIP und 16-KiB-Alignment bestanden.** Privates unsigniertes Fixture SHA-256 `dd4eecfb3b6cedfa07baf99ad8f580ee7da6992c456472c5d387613c403b77d0`.
- Synthetische Video-CI [46318063201](https://github.com/ecora2003-max/Apple/actions/runs/46318063201) analysierte 24 von 135 Frames; alle sechs Einzelchecks positiv (Fokus, monotone Bewegung, stationärer Header, kein Übertritt, Reihenfolge). Gesamtstatus **inconclusive**: Frame-Lücke 177,18 ms gegenüber 140-ms-Samplinglimit. Kein smoothness-/Apple-Abnahmenachweis. Neue öffentliche Probe mit 720p und unverändertem Samplinglimit, private 1080p unverändert; CI [46318682193](https://github.com/ecora2003-max/Apple/actions/runs/46318682193) läuft. Die getestete TV-ABI und die 52-IDs-Inventarprüfung bleiben grün.
- Nicht abgeschlossen: vollständige Feed-/Artist-/Compose-/Chart-Varianten, volle Verwaltungs-/Reorder-/Share-Flows, Hauptsettings/Regler, Video/Sonderrouten und gesamte tatsächliche Apple-Music-/Philips-Abnahme. Kein Release.

## Vierte Integrationswelle (P4/NAV-Core/P7)

- Native Radio-Erfolgsansicht (tatsächliche CTA-Spalte) und eine echte Neu-Pager-Variante (eine Karte pro Seite); weitere Feed-Varianten und ihre gemeinsamen vertikalen Kanten offen. Bekannter Integrationsbefund: Isolierte Teilowner können Richtungen an ungebundenen Nachbarn konsumieren. In Welle fünf durch NAV-035 begrenzt korrigiert; keine Freigabe vor Laufzeitprüfung. [NAV-032](../DECISIONS.md).
- Wiederherstellung bereits gebundener Mediathek-Unterseiten-Holder per Originalindex bzw. direkt fokussiertem Holder; Native-CombinedClickable-OK nur auf bestätigtem Fokus. [NAV-033/034](../DECISIONS.md).
- **27 JVM-Suiten (12 Cross-Region-Szenarien), SDK/D8, kombinierte DEX-Stufen, 83 exakte Bridge-Deskriptoren, finale Atmos-Methode, alle 25 ARMv7-Bibliotheken und ZIP/Alignment bestanden.** Privates unsigniertes Fixture SHA-256 `b3cd79e8203b4dd5c44f3573c9d2ec2d6826827e3055d0b122cba99006ee4c8f`. Keine Laufzeitabnahme, kein Release.
- Synthetischer Recording-Lauf 46316953762 erreichte Fokusguard und Videozeitbasis, aber Zeitfenster unvollständig. Folgelauf 46317480179: 16 aufgezeichnete Frames, 2515,9 ms fehlende Nachlaufabdeckung; 115 HWUI-Zeilen, 61 mit Deadline-Verfehlung. Kein visueller Pass. Reduzierte synthetische Capture-Last/Encoderdrain (private Auflösung unverändert), ohne Messkriterien zu lockern. Der [Abnahme-Inventar-CI-Lauf 46317340641](https://github.com/ecora2003-max/Apple/actions/runs/46317340641) war erfolgreich.

## Dritte Integrationswelle (Teile P4, P6, P7)

- Native Mediathek-Unterseiten-Listen/Raster, skalare und abschnittsbezogene nachgewiesene Modelle; Gruppen-/Editvarianten offen. [NAV-027](../DECISIONS.md).
- Ergebnis-Kategorie-Tabs im tatsächlichen Pager, Originalauswahl und native Klicks; Result-Body noch offen. Einspaltiger Radio-Sendeplan mit echten Modellindizes und Lockup-Aktion, alternative Layouts offen. [NAV-028, NAV-030](../DECISIONS.md).
- Queue/History-Modell und tatsächliche Zeilenbindung; Reorder und Lyrics offen. [NAV-029](../DECISIONS.md).
- **27 JVM-Suiten, Android SDK/D8, kombinierte DEX-Stufenprüfung, 78 genaue Bridge-Deskriptoren, Atmos-Zielmethode, alle 25 ARMv7-Bibliotheken, ZIP-Payload und Alignment bestanden.** Unsigniertes privates Integrationsfixture SHA-256 `f06cf7cfe0a8cc11ba3e3764b551701fe14fb33f6fef6e78c3ac45ae3fde4d5d`. Die echte Apple-Music-Laufzeit ist weiterhin nicht ausgeführt.
- [Abnahmestatus](acceptance-status.json), 52 voneinander unabhängige Prüfkriterien mit separatem Evidenzniveau. Aktuell 0 echte App-, 0 echte visuelle und 0 Philips-Abnahmen. Die TV-/ABI-Sonde ist nachgewiesen. Erstes synthetisches Recording-CI 46316334124: Installation erfolgreich, Leanback-Startauflösung fehlgeschlagen; korrigierter Lauf [46316953762](https://github.com/ecora2003-max/Apple/actions/runs/46316953762) in Arbeit.

## Zweite Integrationswelle (Teile P4 und P6)

- Erweiterter Song-Player (native Play/Pause, vorige/nächste, echte bedingte Links, weitere Aktionen und Seek 5 s/15 s mit Track-/Dauerguard), exklusive Panel-Ownership. Queue/Lyrics/Video bleiben separate Aufgaben. [NAV-023](../DECISIONS.md).
- Originale New/Radio Retry-Modelle (keine behauptete Normalfeed-Abnahme), [NAV-024](../DECISIONS.md). Apple-Music-Cloud-Suchvorschläge und tatsächliche Scope-Tabs mit Query-Epoch; Mediathek-Hints und vollständige Result-/Shelf-Owner offen, [NAV-025](../DECISIONS.md).
- Zusätzliche Namensraumprüfung verhindert beschädigte Registrierung bei Konflikten. **24 JVM-Suiten, elf Cross-Region- und sechs Modal-Szenarien, Android-SDK/D8, sequentielle DEX-Prüfung, 63 exakte Bridge-Deskriptoren, Payload, Alignment und alle 25 ARMv7-Bibliotheken bestanden.** Unsigniertes privates Fixture SHA-256 `591c4ece27dcd966f07bd97f291e6d48c39f14c8435889e6c91e015317f22e1b`.
- [Visual-CI 526ed63](https://github.com/ecora2003-max/Apple/commit/526ed633f83c0821c29b533dffb7918d2e312559): mit aktivierten Animationen, zeitbezogenen MP4-Frames und synthetischem positiven/negativen Test. Hosttests bestanden, tatsächlicher Recording-Lauf in Arbeit. [Dynamischer Abnahmevertrag](VISUAL_ACCEPTANCE.md). Private App-Laufzeit weiter offen.

## Erste Integrationswelle (P1–P8, Teilabdeckung)

| Bereich | Statisch belegter Umfang / Offene Prüfung |
|---|---|
| Kern | Gemeinsamer Fenstergraph, atomare Panel- und Modalübergänge, vollständige Key-sequence-Ownership; unabhängige Auditkorrekturen mit zehn Cross-Region- und sechs Modal-Szenarien. [NAV-016](../DECISIONS.md), [Audit](decision-notes/route-coordinator.md). |
| P4 Top | Native Compose-Tab-/Side-Owner und Positionsbindung, bedingte Varianten und Laufzeit offen. [Toolbar](decision-notes/p4-toolbar.md). |
| P4 Suche | Genre, Suchfeld, Verlauf, native IME und PreIME-Back; tatsächliche Hinweise/Results und Laufzeit offen. [Suche](decision-notes/p4-search.md). |
| P4 Mediathek | Native Kategorien, Pins und Recently Added Grid/Artwork, Refresh bleibt erhalten; genaue Scrollanimation und N10–12 am Gerät offen. [Mediathek](decision-notes/p4-library.md). |
| P4 Startseite / P5 Legacy | Nativ geordnete unterstützte Empfehlungs-Shelves und bestimmte Album/Playlist-Header, Tracks, Related Shelves. Weitere Compose-/Artist-/Layout-Varianten offen. [Home/Detail](decision-notes/p4-home-p5-legacy.md). |
| P6 Mini | Native kompakte Playerleiste und Handoff, weitere Vollbild-/Queue-/Lyrics-Owner in Entwicklung. [Player](decision-notes/p6-player.md). |
| P8 ActionSheet | Standard-ActionSheet ohne Header mit nativer Zeilenreihenfolge, Originalklick, Back, Ursprung. Weitere Modals und tatsächliche Laufzeit offen. [Modals](decision-notes/p8-modals.md). |
| Kombinierte Prüfung | 22 JVM-Suiten, Android SDK 35, D8 API30, vollständige sequentielle native Patchverifikation (51 genaue Bridge-Deskriptoren), ZIP-Payload-Prüfung und Alignment bestanden. Finales privates unsigniertes Fixture SHA-256 `9f0f42c709402cae1de8bfddf4632438a234b3b73c2a3de8061fee6e242bf6d7`; 25 ARMv7-Libs unverändert. Atmos-Zielmethode per unverändertem Methodencode außerhalb erlaubter Hooks erhalten. Kein Release. |
| Privates Testpaket | Identisch signiertes frisches Emulator-Fixture mit verifiziertem bisherigen Zertifikat, Version 1614/7.0.0 (kein Update für TV.7/1621), SHA-256 `15fe54f8bf8023640cbf78c4b208b23a0a392104fd7dcd963e8d48b7121820fd`. ADB-Geräteliste leer; nicht installiert/getestet, nicht auf Drive veröffentlicht. |
| Laufzeit | [CI 46314883629](https://github.com/ecora2003-max/Apple/actions/runs/46314883629): Google TV API34, 1920×1080, JNI ARMv7 tatsächlich bestanden. Private App-Installation nicht ausgeführt; visuelle Video-Infrastruktur in Arbeit. |

Offene Arbeit: weitere P4 Neu/Radio und Suchergebnisse, P5 andere Detail-/Artist-/Chart-/Room-Varianten, P6 Vollbild/Queue/Lyrics/Video, P7 Unterseiten/Verwaltung, P8 Einstellungen/weitere Modals und P9 Abdeckung. P10 erst nach nachgewiesener Geräteabnahme. Keine tatsächliche Apple-Music-Laufzeit, keine Veröffentlichung oder Drive-Freigabe.

**Fortsetzungsphase 1 abgeschlossen:** Der Codex-Arbeitsstand `443289f` wurde übernommen; die lokal vorhandenen, gepinnten APKM-Archive wurden erneut verifiziert. 77 JVM-Modellszenarien, Android-SDK-Kompilierung, D8 und die statischen Basis-/Refresh-Builds sind erneut bestanden. Der bisherige TV-Signaturschlüssel ist in der Fortsetzungsumgebung lokal verfügbar und durch eine Signaturprobe bestätigt. Die übrige native App-Anbindung und die Geräteabnahme bleiben offen.

## Aktueller nächster Schritt

Die zwölf Integrationswellen und die visuellen Testwerkzeuge sind getrennt nach Modell-/SDK-/DEX- und tatsächlichen Emulatornachweisen zu beurteilen. Vor der nächsten vollständigen Implementierungs- und Korrekturwelle ist eine autorisierte private ARMv7-fähige Android-TV-Laufzeit bereitzustellen. Siehe [private CI-Vorlage](../tools/private-tv-ci/README.md), [52-Punkte-Register](acceptance-status.json) und [visuelle Sollkriterien](VISUAL_ACCEPTANCE.md). Auf diesem Host kein erreichbares ADB-Gerät bzw. KVM; zugängliche GitHub-Repositories öffentlich. Die private App darf nicht in öffentliche CI oder öffentliches Repo hochgeladen werden. Nach realem App-Start private Szenarien kalibrieren, mit Animationen 1× Video aufnehmen, instabile Owner vor weiteren breiten statischen Änderungen korrigieren und die noch offenen Varianten anschließen. Kein APK-Release oder tatsächlicher Atmos-Nachweis ohne Laufzeitprüfung.

## Fortsetzungsphase 1 – Arbeitsumgebung und Wiederholungsnachweis

| Kontrolle | Nachweis vom 29.11.2026 |
|---|---|
| Übernommener Stand | `443289f0c821d780aeded29cb1dc9e9cddb6b9fe`, Branch `codex/apple-music-tv-navigation`, unveränderte Implementierung übernommen |
| Original und Atmos-APKM | Beide Dateien im privaten Drive-Ordner identifiziert; lokal bereits vorhanden. SHA-256 beider Archive stimmt mit BASELINE.md überein. `tools/verify_baseline.py` vollständig bestanden: 12 Original-/9 Arbeitsbasis-Splits (darunter 25 ARMv7-ELF-Bibliotheken), Paket/Version, Signer, Alignment, exakt erwarteter Atmos-Patch und kein alter `TvControls`-Hook in der gepinnten Arbeitsbasis. |
| Toolchain | Java 21 mit `jdk.compiler`, Python 3, Android SDK 35, Build Tools 35.0.0, APKEditor 1.4.9 mit exakt gepinntem SHA-256, ADB 37.0.3 bereitgestellt. |
| JVM-Regression | `bash tools/test-navigation.sh`: alle 11 Testsuiten, insgesamt 77 Modellszenarien bestanden. |
| Android und DEX | `bash tools/check-navigation-android.sh "$ANDROID_JAR" "$ANDROID_BUILD_TOOLS"`: Kompilierung und D8 für API 30 bestanden. |
| Basis-Build | Im Refresh-Fixture-Build erneut komplett erstellt und statisch geprüft, SHA-256 `beb02ab1a479f5ad06f29e268f3a0740dfbf42815e7a07d488b548bf584c2905` (bytegleich zum Codex-Nachweis). |
| Mediathek-Refresh | `tools/build_refresh_fixture.py` erneut vollständig bestanden; unsignierter lokaler Fixture SHA-256 `111e125ecdbf15347619a3c2d5e45051a5d31c3934b7e83b9113e9ba01c25989`. Die DEX-/Payload-Prüfungen bestanden; der APK-Gesamthash unterscheidet sich vom früheren Fixture (kein Nachweis für byteidentischen ZIP-Build). N12 bleibt ohne Gerätetest offen. |
| Signierung | Autorisierter alter Schlüssel lokal aufgefunden, Schlüsselzugriff durch temporäre Signaturprobe getestet; Zertifikat `75e7f7ec88f61c0b35114ec6c63f1c45d20fb7ca733c4a6abb481ad7d72d6ff7` stimmt mit TV.7 überein. Kein Release signiert. |
| Gerät | `adb devices -l` leer, kein `/dev/kvm` vorhanden. Alle echten Laufzeit-/Geräteabnahmen bleiben offen. |

Die Fortsetzungsphase 1 ist eine Arbeitsumgebungs-Wiederherstellung und **nicht die Abnahme von P0 oder P1–P10**. Nächster Schritt ist Fortsetzungsphase 2: native App-Anbindung (NavigationGraph/InputRouter/FocusController, Adapter für Views/Recycler/Epoxy und Compose, echte Fokusbestätigung und gezielte Positionssteuerung). Die Arbeitsbasis, Tools, Key-Datei und Build-Artefakte bleiben außerhalb des öffentlichen Repositorys. Die vollständige App-Integration, Signierung einer Release-APK und TV-Tests sind nicht durchgeführt.

## Fortsetzungsphase 2 – gemeinsame native Integrationsschicht

Zwischenstand des Commit `4a8b3f8` (vor den Pilotownern):

| Kontrolle | Ergebnis vom 29.11.2026 |
|---|---|
| Fenster-/Scope-Vertrag | `BoundNavigationSession` mit tokenbasierter Route, InputRouter, History, Suspend-/Resume-Handoff; `AndroidWindowNavigation` mit nativem Fensterlifecycle, bewusstem Opt-in und Originaldispatch für noch nicht registrierte Routen. |
| Tatsächlicher Eingabeeinstieg | `PatchNavigationDispatch.java` patcht die finale native AppCompat-Methode `Lk/d;->dispatchKeyEvent(Landroid/view/KeyEvent;)Z` in `classes.dex`. Statischer Nachweis: exakt der 7-Code-Units-Präfix, ursprüngliche Instruktionen/relative Verzweigungen erhalten, übriger DEX-Disassembly-Digest identisch. Debug-Metadaten der Zielmethode allein entfernt; keine Debug- oder Codeänderung an übrigen Methoden nach Disassembly-Prüfung. |
| Stable-ID-/Modelladapter | `RegisteredComponentAdapter`, `IndexedContainer`, `NativeViewControl`, `NativeComposeControl`; explizite Modellindizes und aktuelle Binding-Identitäten; asynchrone Native-Fokusbestätigung, keine Screen-/Koordinatensuche oder Klicks beim Fokussieren. Versionierte echte RecyclerView-Indexoperation `q0(int)`, Scroll-Stopp `y0()`, native Compose-FocusRequester-Operation `T0.A.a(T0.A):Z` statisch geprüft. |
| Darstellung / Position | `FocusPresentationGroup` verbindet die registrierten nativen Control-Ports mit der bestehenden Fokus-Stilmatrix; `NativeScrollAxis` verbindet PositionController mit nativer Bewegung. Originale Seitenzeichnungen/Modifier, LazyCompose-Container, Clip und tatsächliche Layoutanker offen. |
| Regression | `bash tools/test-navigation.sh`: alle 13 Testsuiten, **90 Modellszenarien** (77 bisherige + 10 Bindungs-/Lifecycle-Szenarien + 3 Gruppen-Fokus-Szenarien) bestanden. `bash tools/check-navigation-android.sh "$ANDROID_JAR" "$ANDROID_BUILD_TOOLS"`: SDK-Kompilierung/D8 API 30 bestanden. Keine Android-Laufzeittests. |
| Privater Integrationsbuild | `tools/build_navigation_fixture.py`, unsignierter Fixture SHA-256 `5a26e0f36f5567d239fd7eb81d3c6c13ee9ccfb302a067402f98992df7494e76`. Gegenüber dem bereits geprüften Refresh-Build ausschließlich `classes.dex` und `classes5.dex` geändert; ZIP-Prüfung/16-KiB-Alignment und native API-Verträge bestanden. `classes3.dex` (Atmos) SHA-256 `3db9d6910041c0feccfeef32dec84fcc94a2e424aadd63a9f813ac09ef1189df` und alle 25 ARMv7-Bibliotheken bytegenau erhalten. Mediathek-Refresh enthalten. |
| Abnahme / verbleibende Integration | Keine native Routenregistrierung an den Original-Render-/Holder-Ownern aktiviert. Neuer Dispatcher beansprucht noch keine Bediensequenzen für solche Routen; TV-Basis startet nicht nachweislich, da kein ADB-Gerät erreichbar. **Nicht als fertig integrierte TV-Version oder P1–P3-Abnahme behandeln.** Alle 52 Laufzeitabnahmen offen. Kein Release und kein Drive-Upload. |

### Ergänzung: Pilotowner und Integration nach `4a8b3f8`

| Kontrolle | Ergebnis |
|---|---|
| Core / Lifecycle | Scope-basierter Handoff, Wiederabgleich des tatsächlichen nativen Fokus nach Suspendierung, Abbruch alter Requests/Armed-Holds/Scrollanimationen, einmaliger Recycler-Timeout, aktuelle Control-Identität und Peers bei geänderter Fokusberechtigung. [NAV-010](../DECISIONS.md#fortsetzungsphase-2). |
| Recycler/Epoxy | `SearchLandingOwner` nutzt echte native Headeraktion, deklarierte Y0-Modellids/-Indizes und tatsächlich montierte Holder. Ältere Modellviews werden nur bei identisch belegter Tile-ID/Zeile/Spalte akzeptiert. Direkte native Indexmaterialisierung und Clip-/Artwork-Positionierung, keine Koordinaten-Zielsuche. [NAV-012](../DECISIONS.md#fortsetzungsphase-2). |
| Compose | `PinnedTopComposeOwner` ergänzt die echten Compose-Modifier um FocusRequester/onFocusChanged und RememberObserver-Lifecycle; Originalaktionen und Tabzustand bleiben erhalten. Modellreihenfolge der nativen Menü-/Tabzeile. Seitliche Aktionen, visuelle Tabblase sowie explizite Content-/Top-Kanten noch P4. [NAV-011](../DECISIONS.md#fortsetzungsphase-2). |
| Tests | Alle 16 JVM-Testsuiten bestanden, darunter 24 Binding-Integration-Szenarien, 5 Fokusgruppen-Szenarien, 9 Compose-Tab-Assertions und separate Genre-Modell-/Holder-Identitätsfixtures. Android-SDK-Kompilierung und D8 API 30 bestanden. |
| Build-Gates | Search-Hooks an `onViewCreated/onDestroyView` und Compose-Hooks an fünf tatsächlichen Render-/Modellmethoden; geprüfte Instruktionsfolge, Branchziele, unveränderte übrige Disassembly und kontrollierte Negativfälle. Die neue Search-Anbindung ändert `classes3.dex`; Atmos-Zielmethode statisch unverändert, alle 25 Bibliotheken byteidentisch. [NAV-013](../DECISIONS.md#fortsetzungsphase-2). |
| Finaler privater Integrationsbuild | SHA-256 `20a752c4062e9b37e4eb85969bedd495127bc2ec300d826230cd46c2d5a868ac`; erneuter `patch_fixture`-Lauf mit bereits verifiziertem Refresh-Fixture und finalem Quellcode bestanden. Der vollständige APKM-Builder wurde vor dem letzten Pilot-Quellcode-Fix ebenfalls erfolgreich ausgeführt. Ausschließlich classes.dex/classes2.dex/classes3.dex/classes5.dex gegenüber Refresh-Fixture ersetzt; DEX-Header, exakte Companion-Methoden, ZIP und 16-KiB-Alignment geprüft. |
| Freigabegrenze | Die gemeinsame Integrationsschicht ist für weitere Owner vorbereitet. Die Pilotowner sind kein abgeschlossener P4; tatsächliche Route-/Holder-Callbacks, Maße, Fokusdarstellung und Laufzeitabläufe müssen am Gerät bestätigt werden. Alle 52 Laufzeitabnahmen verbleiben offen. Keine signierte Release-APK/kein Drive-Upload. |

Die Entscheidungsdetails sind im [persistenten Entscheidungsregister](../DECISIONS.md) und dessen Detailnotizen festgehalten. Das Register ersetzt weder Soll-Spezifikation noch Abnahmeprotokoll.

Detaillierter Wiederaufnahmevertrag und native APIs: [NATIVE_BINDING_CONTRACT.md](NATIVE_BINDING_CONTRACT.md). Fortschrittscommit erfolgt auf dem bestehenden Arbeitsbranch. Das private APK-Integrationsfixture bleibt außerhalb des Repositorys.

## Arbeitspakete

| Paket | Inhalt | Status | Nachweis |
|---|---|---|---|
| P0 | Originalbasis und Entfernung alter Navigation | Statischer Teil und Kompatibilitätsbuild geprüft, Laufzeit offen | Commit `4bef090`, siehe [BASELINE.md](BASELINE.md) |
| P1 | NavigationGraph, InputRouter, FocusController, Adapter, History | Kern, native Ports/Dispatch und Scope-/Pending-/Origin-Verträge implementiert, echte Laufzeit offen | `BindingIntegrationTest`, `NavigationCoreTest`, `WindowRouteCoordinatorTest` |
| P2 | Native Fokus-/Auswahl-/Zustandsdarstellung | Native Gruppen, Views und Compose-Modifikatoren teilweise angebunden; rendererabhängige Ausprägungen visuell offen | `FocusPresentationTest`, `FocusPresentationGroupTest` |
| P3 | Anker, Positionierung, Animation, Clip und Lazy-Adapter | Planer und native Ports, Genre-/Listen-/Shelf-/Epoxy-Anker teilweise angebunden; tatsächliche Bewegung offen | `PositionFixtureTest`, dynamische synthetische Video-CI |
| P4 | Top/Bottom, Hauptseiten, Mediathek, Genre-/Suchseiten | Native Toolbar einschließlich Leading, Genre, Editor, Verlauf, Result-Kategorien/Body, Home/Neu/Radio-Teilowner, Refresh und Origin integriert; Home-STOP an ungebundenen Modellvarianten, weitere dynamische Varianten und Laufzeit offen | NAV-025–036, 041, 045, 052, 066, 078, 084 |
| P5 | Details, Artists, Mehrzeilenlisten und Shelves | Legacy-Details, Compose-Album mit Track-Optionen und Related, Artist-Pager/-Grid/-Single und alternativer Aktionsheader inklusive RTL/Prelude und die nativen alternativen/responsiven Banner-Producer im W18-Quellkandidaten; Spotlight/Featured, andere Header-/See-All-Modelle, Charts/Rooms und echte Rückkehr offen | NAV-042, 056, 057, 064, 069, 079, 085, 092, 098, 103 |
| P6 | Player, Queue, Lyrics, Video, Cast, Timer | Mini-/Song-Panel, Queue-Reorder, Lyrics, Video/Seek, Track-/Subtitle-Dialoge, Cast-Gerätewahl/Timer teilweise angebunden; Reorder-Dienstbestätigung, Audio-Trackwechsel, Lyrics-Share, weitere Cast-Varianten und echte Wiedergabe offen (W18-Kandidat bindet Dialog-Rückkehr, nicht Lyrics-Zeilen/Share-Ziele) | NAV-029, 038, 043, 053, 059, 072, 080, 086, 093, 105, 108 |
| P7 | Mediathek-/Playlistverwaltung und Downloads | Unterlisten, Kategorie-/Pin-Editor und Verschiebemodus, Picker, Titelfeld/IME/Playlist-Beschreibung und modaler Titelpfad, Downloadstatus und moderne Storage-Zeilen integriert; W18-Quellkandidat ergänzt Cover-Indikatoren; weitere Editor-/Cover-/Kollaborationsvarianten, Legacy Storage und Laufzeit offen | NAV-034, 037, 040, 046, 054, 060, 063, 073, 087, 094, 099, 104, 109 |
| P8 | Modals, Einstellungen, Regler, Formulare, IME | Modal, Standardsettings, Atmos/Crossfade, Konto-/Restriction-Listen, GiftCard, weitere Playback-/Display-Settings, Quality-/Download-Warnungen, Diagnose und LinkedApps-Edit/Lokaltoolbar teilweise integriert; sonstige Formulare/Presets und Sicherheitsabläufe nativ, Laufzeit offen | NAV-039, 047, 055, 058, 065, 070, 074, 076, 082, 088, 095 |
| P9 | Sonderseiten und vollständige Routenabdeckung | Statisches Inventar, statische Lyrics, Replay- und modale ArtistInfo-Schließenaktion integriert; eingebettete ArtistInfo, Credits/Concert/Social/bedingte Ansichten und vollständige Variantenabdeckung offen | [Native Layouts und Handler](NATIVE_SURFACES.md), NAV-061, 075 |
| P10 | Integration, Abnahme, Gerätetest, Release | Statische Integration, W17-Installation und Leanback im echten KVM-TV-Emulator sowie zwei Kontextvideos; gezielte Crash-/Guard-Diagnose, 0/52 vollständige private UI-Abnahmen, Release blockiert | [Abnahme-Gate](VISUAL_ACCEPTANCE.md), [private CI-Vorlage](../tools/private-tv-ci/README.md) |

Statuswerte: offen, in Arbeit, teilweise vorbereitet, blockiert, implementiert (Nachweis ausstehend), abgenommen. Ein Paket ist erst abgenommen, wenn seine notwendigen Tests tatsächlich bestanden sind. Tests, die wegen Gerätemangel nicht möglich sind, bleiben ausdrücklich offen.

## Automatisierte Android-TV-Laufzeitprüfung

[Harness und Teststrategie](ANDROID_TV_TESTING.md), [NAV-014](../DECISIONS.md#fortsetzungsphase-2): 6 Hosttests bestanden, Probe-Java/DEX und Manifest statisch geprüft. Der frühere Ernährungsprojekt-Referenzlauf auf KVM wurde bestätigt (keine TV-ARMv7-Abnahme). Erster [CI-Lauf 46313610631](https://github.com/ecora2003-max/Apple/actions/runs/46313610631): Hosttests/KVM erfolgreich; SDK-Setup wegen fehlendem sdkmanager abgebrochen. Gepinnte Setup-Actions ergänzt; nach zweitem Lauf mit fehlendem libpulse wurde auch die Hostbibliothek installiert und CI 46314883629 hat TV/ARMv7-JNI tatsächlich bestanden; private App-Installation/Start, D-Pad-Szenarien und alle 52 Runtime-Abnahmen offen. Keine private APK oder Nutzerdaten im CI-Workflow.

## Abnahmetest-Protokoll

Verbindliche Test-IDs mit exakten Kriterien im [Hauptdokument, Abschnitt 14](APPLE-MUSIC-TV-SPEZIFIKATION.md#14-abnahmekatalog-und-teststrategie): N01–N34, F01–F06, M01–M07, D01–D03, R01–R02. Alle 52 sind initial offen. N29–N34 ergänzen die seitlichen Top-Aktionsblasen (Zurück und alle conditional Toolbar-Actions).

| Datum | Paket / Test-ID | Ergebnis | Befehl / Commit / Geräte- oder anderer Nachweis | Offene Abweichung |
|---|---|---|---|---|
| 29.11.2026 | P1–P3, Fortsetzungsphase 2 | 90 Modelltests, native SDK-Kompilierung, D8 und statischer Integrationsbuild bestanden | `BindingIntegrationTest`, `FocusPresentationGroupTest`, `tools/build_navigation_fixture.py` | Zwischenstand vor Pilotownern; Laufzeit offen, keine Abnahme. |
| 29.11.2026 | P1–P3 | JVM-Tests bestanden | `tools/test-navigation.sh` | Die Tests verwenden kontrollierte Modelle und ersetzen keinen Nachweis am tatsächlichen Android-Layout. |
| 29.11.2026 | P4–P5 | JVM-Tests bestanden | `tools/test-navigation.sh` | Einschließlich seitlicher Toolbar-Aktionen, Rückkehr aus Top und natürlicher Rastergrenze. Sichtbarkeit, Maße und native Callbacks im App-Prozess offen. |
| 29.11.2026 | P6–P8 | JVM-Tests bestanden | `NativeEditModeTest`, `MediaInputTest` | Bestätigen, Abbrechen, Umordnen, verdeckte Videoelemente und manuelle Liedtextnavigation mit kontrollierten nativen Schnittstellen. |
| 29.11.2026 | P1–P5 | Android-Kompilierung und DEX-Konvertierung bestanden | `tools/check-navigation-android.sh "$ANDROID_JAR" "$ANDROID_BUILD_TOOLS"` | Android SDK 35 und D8 für API 30. |

| Abnahmetest-IDs | Belegter Anteil | Ausstehender Nachweis |
|---|---|---|
| N01–N11, N13–N15, N19–N34 | Modellprüfungen zu Graph, Eingabe, Darstellung, Toolbar, Suche und Positionsankern | Live-Layouts und Benutzerinteraktion für sämtliche IDs |
| N12 | Statische Einbindung in den nativen Mediathek-Overflow verifiziert | Sichtbarkeit, Einzelaufruf, Erfolg/Fehler, Fokus und TV-Gesten im App-Prozess |
| N16–N18 | Eingaberoute untersucht und native IME-Anforderung kompiliert | Eingabeseite, native IME und Bestätigung im App-Prozess |
| F01–F06 | Fokus- und Zustandsregeln in Fixtures geprüft, Android-View-Adapter kompiliert | Echte Darstellung, Recycling und Sitzabstand am Gerät |
| M01–M07 | Eingabemodi, Modalpriorität und Abgabe an native Oberflächen in Fixtures geprüft | Originale Player-, Editier-, Share- und Betriebssystemoberflächen |
| D01–D03 | Veraltete Fokusaufträge im Modell geprüft. Unbekannte Layouts im Inventar erfasst | Native Datenaktualisierung, Nachladen, Fehlerpfade und unbekannte Typen |
| R01–R02 | Paketidentität, Ausrichtung, Atmos-DEX und Bibliotheken statisch geprüft | Installation/Update mit vorgesehenem Schlüssel und Wiedergabe am Philips |

### Mediathek-Refresh

Der versionsgebundene Eingriff ergänzt im Original-Overflow einen Eintrag „Neu laden“ (Englisch „Reload“ als Rückfalltext). Er ruft den vorhandenen Aktualisierungs-Handler auf und liest dessen laufenden Status vor einem erneuten Aufruf. Der buildseitige Nachweis umfasst Original-Methodensignaturen, den Hook an der ursprünglichen Menülistenübergabe und die Ressourcen-ID.

```sh
python3 -B tools/build_refresh_fixture.py "$ATMOS_APKM" "$UNSIGNED_REFRESH_APK" \
  --apkeditor "$APKEDITOR_JAR" --build-tools "$ANDROID_BUILD_TOOLS" --android-jar "$ANDROID_JAR"
```

Der unsignierte Testbuild wurde am 29.11.2026 erstellt. SHA-256: `2b8e8bd0b4620012bb385dc46ccfc9d3da99e05be81aba5fee8b6dda01b2e0e3`. Gegenüber dem TV-Kompatibilitätsbuild ändern sich im APK-Payload nur `classes2.dex` und die neue `classes5.dex`. Der native Menüaufruf und die unveränderte Atmos-DEX-Datei sind statisch belegt. N12 bleibt bis zum Laufzeittest offen.

## Abdeckungskatalog

Nach P0 die realen Routen und Originalkomponenten inventarisieren. Keine aus Klassennamen vermutete Route als getestet markieren.

| Route / Scope | Original-Komponente / Rolle | Layouttyp / Anker | Status | Nachweis / Bedingung |
|---|---|---|---|---|
| Hauptseiten, Suche, Detail, Player, Verwaltung, Einstellungen und Sonderseiten | Siehe [statisches Inventar](NATIVE_SURFACES.md) | View, Epoxy/RecyclerView, Compose und Systemoberflächen | Laufzeitprüfung offen | Referenzen aus Layout-, Navigations- und Bytecodeanalyse der ARMv7-Basis |

Status laut Spezifikation: reachable-and-tested, reachable-pending, conditional, native-external, not-applicable (begründet), unsupported.

## Änderungsentscheidungen / Blocker

- Der Drive-Connector konnte die Arbeitsbasis als Dateireferenz bereitstellen. Der Workspace-Transfer per Standardwerkzeug überschritt 32 MiB. Der direkte authentifizierte Download in einen lokalen Arbeitsordner war erfolgreich. Beide Archive werden außerhalb des Repositorys gehalten.
- Original-Toolbar-Menüs für Zurück und zusätzliche native Actions inventarisiert, siehe Gesamtplanung Abschnitt 4.3; tatsächliche Sichtbarkeit auf dem TV und N29–N34 bleiben offen.
- Nicht alle server-/kontobedingten UI-Routen sind bestätigt.
- Gerätekalibrierung von Fokus-/Animationsparametern steht aus.
- Das offizielle Google-TV-Image für API 34 deklariert ARMv7 über `libndk_translation`. Der Host hat keinen KVM-Zugriff. Zwei begrenzte Softwarestarts mit Emulator 37.3.10, darunter ein Versuch mit `-no-direct-adb`, erreichten Android-Systemprozesse. ADB blieb offline und `adbd` gestoppt. Es kam zu keinem APK-Installationsversuch.
- Reale Signatur- und Upgrade-Kompatibilität nicht geprüft.
- Der frühere Signaturschlüssel-Blocker ist in der Fortsetzungsumgebung behoben: Ein lokaler autorisierter PrivateKeyEntry konnte einen temporären Split signieren; `apksigner verify` bestätigte dasselbe Zertifikat wie beim lokal vorhandenen TV.7 (7.0.0-TV.7 / 1621). Keine Geheimnisse, Schlüssel oder signierten Outputs werden versioniert. Die tatsächliche auf dem Philips installierte Version und Upgrade-Kompatibilität bleiben ungeprüft. TV.8 (7.0.0-TV.8 / 1622) bleibt bis dahin ein Kandidat.

## Wiederaufnahme

Der GitHub-Arbeitsbranch `codex/apple-music-tv-navigation` enthält die einzeln geprüften Stände für Kern (`2f5ca05`), ARMv7-Basis (`4bef090`), Top-/Seitengraphen (`847e3f4`), Eingabemodi (`27fce25`) und den Mediathek-Refresh (`aad8167`). Die Bindungspunkte der Originalkomponenten und die genaue verbleibende IME-Aufrufkette stehen in [NATIVE_SURFACES.md](NATIVE_SURFACES.md). Test- und Buildbefehle stehen in diesem Dokument und in [BASELINE.md](BASELINE.md).
- Bei neuen fachlichen Entscheidungen Spezifikation und diesen Nachweis konsistent aktualisieren.

## U21-Kernkorrekturen (nach U19-Philips-Feedback)

NAV-122–128 adressieren die registrierte Fokus-Lebensdauer, aktive native Input-Ownership, Render- und Kartenholder-Bindung für Hauptansichten/Mediathek/Suche/Album/Artist. Quellen- und Modellspezifikation decken 107 % Skalierung, 0,8 Dimmung definierter Medienlayer und graue Aktionsfüllung ab, nicht jedoch jede sichtbare App-Variante. Keine Veränderung der Scroll-Anker. Detail-Peer-Dimmung bei ungetrennten Indikatorlayern weiterhin ausstehend. Tatsächlicher U19-Vergleichslauf 46344825781 in Arbeit; keine neue laufzeitbasierte Abnahme und keine Freigabe.

U21-Build `b2d12ce`: gemeinsame JVM-Suite sowie Build mit 203 Bridges bestanden, vier ursprüngliche DEX und alle 25 ARMv7-Libraries unverändert. Signatur/ZIP/Version 1623/Alignment und privater Rückabruf bytegenau. Signierte SHA-256 `42c074c9d7fefb37fcb4854db294ce3c7082c1c7eca52189e74b766dca2f0278`. Die tatsächliche Fokus-/Scroll- und Upgradeprüfung steht noch aus; kein neuer Abnahmepass.

## Neue Philips-Nutzungsbefunde – U23 Arbeitswelle (30.11.2026)

Die neue reale Nutzerbeobachtung liefert die Prioritäten in der [Wiederaufnahme](RESUME.md#fortsetzung--philips-nutzungsbefunde-3011-neue-arbeitswelle-u23). U22 ist eine verifizierte private Update-Testbasis, nicht vollständig visuell abgenommen. Unveränderte Abnahmematrix mit 52 IDs und **0 vollständigen App-/Philips-Abnahmen**. Alle neuen Sollanforderungen sind in die bestehende Matrix integriert; kein Pass aus Fotos/Modelltests. Native Pull-to-refresh-Bindung an Nested Scroll und erneuter ArtworkCenter-Aufruf bei gleicher Rasterzeile sind statisch konkret lokalisiert; der Anteil am tatsächlichen Ruckeln muss im Gerätetest separat isoliert werden.

NAV-134–142: integrierte Quellkorrekturen zu horizontaler Position, TV-Refresh, New-Pager-Restore, Albumheader/kurzer OK/Back, Kachel- und Genre-Zeichenreihenfolge, Top-Selektions- und Fokusfläche. Erster kombinierter Hostlauf (vor abschließenden Top-/Genre-/Menüänderungen) erfolgreich inkl. acht Builder-, zwölf Visual-Harness- sowie vier Inventory-Fällen. Dies ist keine APK-/Runtime-Abnahme; vollständiger SDK/D8, exakt gepinnter Originalpayload-Build, Signatur und privater Rückabruf nach Freeze.

NAV-143–149: Standard-Menü-Erstfokus und Toolbar-Popup, nativer Vollalbum-Row-Fokus, card-first Shelf-Graph, Blur/Side-Controls, Link-Text-Fokus und belegte Endanschläge der Legacy-/Compose-Album-/Playlist-/Artist-Titellisten integriert. Gemeinsamer JVM-Lauf auf 1038302 inklusive vier Inventory-/zwei Szenariofällen grün. Kein neues visuelles Pass. Erste U23-Gesamtpipeline stoppte geschützt an eigenständiger Toolbar-Menu-Eingangs-Hashprüfung nach der Tab-Bounds-Stufe; exakte Kettenvalidierung in Korrektur. Horizontaler Shelf-Endpunkt und Mini-Player-Gesamtfokus/Bottom-Erstziel aktuell getrennt in Bearbeitung.

NAV-150: native Compose-Pager-Endgrenzen für Album/Artist/Neu, zwei im Host reproduzierte gemeinsame Kern-Rücksprunglücken sowie Legacy-Epoxy-Endfix integriert. Separate Chart-/Room-Analyse ([Originalverträge](decision-notes/chart-track-end-contract.md)) bestätigt verschachtelte Module, aber keinen ausreichend bestätigten inneren TV-Owner für eine abgegrenzte endliche Titelgruppe; ohne tatsächlichen Modell-/Holderbeleg kein Chart-Globalclamp. Neuer Nutzerbefund (vom Nutzer unmittelbar korrigiert): U22 Künstlerdetail nur native Android-Fokussierung; sämtliche Fotos dieser Arbeitswelle nach Nutzerangabe U22. Exakter Gerätehash/konkrete Renderer-Variante nicht separat erhoben. U22/U23-Owneraudit läuft.
