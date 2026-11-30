# Android-TV-Tests

Der öffentliche GitHub-Workflow prüft einen Google-TV-Emulator mit eigener ARMv7-JNI-Probe und synthetischer visueller Test-App. Der Harness unterstützt einen separaten Lauf mit autorisierter Apple-Music-APK in einer privaten Umgebung. Probe, App-Start, Szenarien und visuelle Schritte haben eigene Ergebnisse.

## Öffentlicher Kompatibilitätslauf

Der Workflow [Android TV ARMv7 probe](../.github/workflows/android-tv-probe.yml) läuft bei Änderungen der Prüfdateien auf dem Arbeitsbranch. Auf dem Default-Branch kann er auch über `workflow_dispatch` gestartet werden. Er verwendet Ubuntu 24.04 mit KVM und das offizielle Paket `system-images;android-34;google-tv;x86`. Die erste ABI-Prüfung lief auf 1080p. Der öffentliche synthetische Videolauf nutzt ein frisches `tv_720p`-AVD, um die Last auf dem Software-Renderer zu senken. Der private 1080p-Aufruf ist unten separat dokumentiert. Emulatorversion und Image-Revision erscheinen im Joblog. Der offizielle [Google-TV-Paketindex](https://dl.google.com/android/repository/sys-img/google-tv/sys-img2-3.xml) listete beim Einrichten Revision 3 für dieses 32-Bit-x86-Image.

Die Prüfung wartet auf ADB und den abgeschlossenen Android-Boot. Sie verlangt das Leanback-Systemfeature, API 30+, `armeabi-v7a` in der 32-Bit-ABI-Liste und bei x86 eine aktive Native Bridge. Anschließend installiert sie eine mit Wegwerfschlüssel signierte Probe, die ausschließlich ARMv7-Code enthält. Die Instrumentierung muss die tatsächlich per JNI ermittelte Antwort 137 und Exitstatus `INSTRUMENTATION_CODE: -1` liefern. Eine beworbene ABI oder erfolgreicher Installationsdialog allein reicht nicht.

Der Workflow braucht keine Projektgeheimnisse. Aus der synthetischen App berichtet er strukturierte Ergebnisse, darunter den sichtbaren Fokus-/Animationsablauf, eine absichtlich fehlerhafte vorübergehende Überlagerung und die Rückkehr bei zwei aufeinanderfolgenden Eingaben. Nach einem vollständig erfolgreichen synthetischen Lauf darf das Review-Artefakt sieben Tage lang maskierte Clips und numerische Frame-Zeitdaten bereitstellen. Der Exporter prüft Paket, APK-Hash, Szenarien, Zeitachse und die fest definierten Farbmarken. Er färbt ausschließlich erkannte synthetische Konturen in der vorgegebenen Palette und schwärzt den Rest. Rohvideos, APKs, Schlüssel, Screenshots, UI-Dumps und Logcat-Dateien werden nicht veröffentlicht.

Wiederverwendet wurden der KVM-fähige Ubuntu-Runner und die separaten Boot-/Instrumentierungsprüfungen aus dem [erfolgreichen Referenzlauf 45933104974](https://github.com/ecora2003-max/Ernaerungsgedaechnis/actions/runs/45933104974). Dort liefen Smartphoneprofile mit `google_apis` auf API 35/x86_64 und API 26/x86. Das bestätigt KVM und Android-Instrumentierung auf GitHub für jenen Lauf. Der separate TV-/ARMv7-Nachweis ist Aufgabe dieses Workflows.

## Privater APK-Lauf

Linux x86_64 mit lauffähigem KVM, Android SDK und Java-Werkzeugen verwenden. Einen frischen AVD nur für diese Tests anlegen. Der folgende Aufruf **löscht den Inhalt des angegebenen AVD** beim Start. Für einen bereits gestarteten, leeren Testemulator `--avd` weglassen und den gewünschten `--serial emulator-5554` angeben. Der Runner akzeptiert ausschließlich Android-TV-Emulatoren. Läuft ein Test, sperrt er den ADB-Port für weitere Aufrufe unter demselben Hostbenutzer. Auf einer geteilten Maschine einen dedizierten Testbenutzer und Emulator reservieren.

```bash
sdkmanager --install 'platform-tools' 'emulator' 'platforms;android-34' \
  'build-tools;35.0.0' 'ndk;27.3.13750724' 'system-images;android-34;google-tv;x86'
printf 'no\n' | avdmanager create avd --name apple-tv-probe \
  --package 'system-images;android-34;google-tv;x86' --device 'tv_1080p'

tv_test_dir=$(mktemp -d)
tools/android_tv_probe/build.sh "$tv_test_dir/arm-probe.apk"
python3 -B tools/test_android_tv.py --avd apple-tv-probe \
  --probe-apk "$tv_test_dir/arm-probe.apk" --out "$tv_test_dir/results-probe"
python3 -B tools/test_android_tv.py --avd apple-tv-probe \
  --probe-apk "$tv_test_dir/arm-probe.apk" --apk "$AUTHORIZED_SIGNED_FIXTURE" \
  --out "$tv_test_dir/results-app"
```

Für den App-Start ist eine autorisiert signierte monolithische APK mit ARMv7, Apple-Music-Paketname und Leanback-Activity erforderlich. Die Integrationsfixtures im Build-Stand sind unsigniert. Die Probe erzeugt ihren Schlüssel ausschließlich für das eigene synthetische Paket. Der Runner signiert Apple Music nicht. Ein bereits installiertes Paket wird nicht überschrieben. Ein privat bereitgestelltes Fixture bleibt außerhalb des Repositorys. Für automatisierte private Läufe kann ein autorisierter, dedizierter KVM-Runner das Fixture lokal bereitstellen und denselben Befehl ausführen. Private Fixtures, private Szenarien und Ergebnisdateien gehören in die geschützte Umgebung.

Der App-Smoke-Test erfasst APK-Hash und Versionscode, die native APK-Installation sowie den Start über die Leanback-Kategorie. Er verlangt einen lebenden App-Prozess und prüft Java-/Native-Crashes und ANRs im Logcat seit Start. Ohne Szenariodatei bleiben D-Pad-Routen offen. Erst Szenarien, die am tatsächlichen Bildschirm geprüfte Voraussetzungen und Erwartungen haben, liefern Nachweise zur Navigation.

## Szenarien und Nachweise

Die JSON-Datei enthält `cases`. Jeder Fall hat `id`, `preconditions` und `steps`. Jeder Schritt benötigt mindestens eine beobachtbare `expect`-Prüfung. `keys` akzeptiert UP, DOWN, LEFT, RIGHT, OK, BACK und MENU. Die Reihenfolge der Tasten wird vorgegeben. OK steht einzeln und erfordert unmittelbar davor `before` mit einem fokussierten Ziel aus dem erwarteten Paket und einer konkreten UI-Identität. Bestätige auf autorisierten Testdaten nur die im Szenario vorgesehene Aktion. `long_press: true` erzeugt einen synthetischen Android-Langdruck für genau eine Taste. `capture: true` reserviert am Kontrollpunkt zusätzlich einen Screenshot. `timeout_s` ist optional und standardmäßig 8 Sekunden, zuzüglich einer bereits laufenden ADB-Operation.

Selektoren vergleichen exakte Werte der UIAutomator-Attribute `package`, `resource-id`, `class`, `text`, `content-desc`, `selected`, `checked` und `enabled`. Bevorzuge Ressourcen-IDs und stabile öffentliche Testdaten. `focus` verlangt genau einen Knoten mit Android-Eingabefokus `focused=true`, der dem Selektor entspricht. `present` und `absent` prüfen Knoten im sichtbaren Baum. `below` und `inside` vergleichen Grenzen zweier eindeutig identifizierter Knoten. `bounds-same` und `bounds-changed` vergleichen die Grenzen desselben eindeutig identifizierten Knotens vor und nach einem Schritt. UI-Hierarchie, Koordinaten und Screenshots sind Beobachtungen des Tests. Die App bestimmt alle Navigationsziele.

Das folgende Beispiel verwendet frei erfundene IDs. Für Apple Music müssen die Selektoren auf einer tatsächlich erreichten Route mit Testdaten geprüft werden.

```json
{
  "cases": [{
    "id": "N15-search-tab",
    "preconditions": [{
      "kind": "focus",
      "node": {"package": "com.example.fixture", "resource-id": "com.example.fixture:id/search_tab"}
    }],
    "steps": [{
      "keys": ["DOWN"],
      "expect": [{
        "kind": "focus",
        "node": {"package": "com.example.fixture", "resource-id": "com.example.fixture:id/search_field"}
      }],
      "capture": true
    }]
  }]
}
```

```bash
python3 -B tools/test_android_tv.py --validate-scenario "$PRIVATE_SCENARIO"
python3 -B tools/test_android_tv.py --avd apple-tv-probe \
  --probe-apk "$tv_test_dir/arm-probe.apk" --apk "$AUTHORIZED_SIGNED_FIXTURE" \
  --scenario "$PRIVATE_SCENARIO" --out "$tv_test_dir/results-ui"
```

Ein Fall mit fehlenden Voraussetzungen wird als `skipped` protokolliert. Es gehen keine Tasten für diesen Fall ans Gerät. Ein fehlgeschlagener Schutz oder eine unerfüllte Erwartung schreibt `failed` und stoppt weitere Szenarien dieses Laufs. Im synthetischen Lauf darf nach einem reinen Videofehler das nächste Szenario mit eigenem Guard beginnen, sofern der aktuelle UI-Endzustand bestätigt wurde. Übersprungene und fehlgeschlagene Fälle führen zu einem Exitcode ungleich null. Die Szenarioreihenfolge bleibt explizit. Mit reproduzierbarem Anfangszustand und heutigen Pilotownern beginnen sinnvolle erste Fälle bei Launcher, oberer Native-Tab-/Menüleiste sowie Suchfeld und Genre-Raster. Mediathek, Refresh, Suchverlauf, Originaldialoge und IME folgen mit ihren tatsächlichen Ownern und passenden Testdaten. Füge bei Scrolltests Kontrollpunkte für Fokus-ID, sichtbare Position, Header-/Viewport-Grenzen und erwartete Endposition hinzu. Belege bei Menüs und Dialogen aktiven Scope, geeigneten OK-Aufruf, Back und Rückkehrfokus an einzelnen Kontrollpunkten.

`result.json` nennt Gerätefingerprint, Auflösung/Dichte, ABI, APK-Hash, Start-/Szenariostatus und Crashsignale. `timeline.jsonl` ordnet Hostaufrufe und Captures über monotone Zeitstempel zu. Screenshot und UI-Dump entstehen nacheinander und zeigen Kontrollpunkte. Für Übergänge sind die separaten zeitbezogenen Videoaussagen maßgeblich.

## Dynamische visuelle Prüfung

Benötigt zusätzlich FFmpeg mit `ffprobe` und Python mit NumPy. `--scenario` unterstützt pro Schritt `visual`. Vor dem aufgezeichneten D-Pad-Schritt muss eine `before`-Fokuserwartung erfüllt sein; `expect` prüft wie bisher den Endzustand. Der Harness aktiviert Window-, Transition- und Animator-Skala auf 1,0, überprüft die Werte und stellt die vorherigen Einstellungen beim Verlassen des Laufs wieder her. Das gilt auch nach Fehlern. Der [visuelle Abnahmevertrag](VISUAL_ACCEPTANCE.md) beschreibt die Apple-Music-Sollfälle; [synthetische Szenarien](../tools/android_tv_visual_fixture/scenario.json) zeigen gültige JSON-Konfigurationen.

Die [privaten Ablaufgerüste](PRIVATE_VISUAL_SCENARIOS.md) verknüpfen die Startzustände, D-Pad-Folgen und benötigten Messungen der priorisierten App-Routen mit ihren statisch bestätigten Bindungen.

- `watch_ms` legt den Beobachtungszeitraum nach dem letzten Gerätezeitintervall fest, `final_ms` die geprüfte Endhaltephase (Standard 120 ms). Mindestens zwei Ausgangsframes und ein erfasstes Ausgangsfenster von mindestens 100 ms sind erforderlich. `max_frame_gap_ms` verlangt eine definierte Abtastdichte, auch an den beiden Grenzen. `max_input_bracket_ms` begrenzt die Zeitunsicherheit einer Eingabe (Standard 350 ms). Bei mehreren Tasten sind `inter_key_ms` und `max_input_gap_ms` erforderlich. Berichtet wird die konservative maximale Trennung zweier tatsächlicher Gerätezeitintervalle, die über dem gewünschten Pausewert liegen kann.
- `tracks` bezeichnet definierte Regionen `[links, oben, rechts, unten]` in Anteilen der Bildbreite und -höhe. `rgb`, `tolerance` und `min_pixels` erlauben das robuste Auffinden eines vorher kalibrierten, visuell eindeutig unterscheidbaren Merkmals. Ein Track mit `percentile` erfasst stattdessen die gewichtete Rec.709-Luma der gesamten Region, etwa den Median eines stabilen Bildausschnitts für einen Abdunkelungstest. Keine Markierungen in die private App einsetzen.
- `visible`, `absent`, `inside`, `no-overlap` und `gap` prüfen die gewählte `phase` (`before`, `after`, `final`, `all`). `gap` misst bei `axis: "x"` oder `"y"` den Abstand von der hinteren Kante (`track`) zur vorderen Kante (`other`) gegen `range`. `static` begrenzt Kantenverschiebung über den gesamten Übergang. `scale` vergleicht Breiten- und Höhenverhältnis und `brightness` die Luma mit dem Ausgangsframe. Für Fokusgröße und Dimmen die gemessene Originalbasis und Aufnahmetoleranz angeben; beispielsweise 1,06–1,08 bzw. ein kalibriertes Verhältnis nahe 0,80. Veränderung der XML-Layoutgrenzen separat über `bounds-same` prüfen.
- `arrival` verlangt, dass ein vorher abwesendes Merkmal innerhalb der Frist sichtbar wird und bleibt. `motion` prüft die X- oder Y-Position gegen Start und Endintervall, Zahl der Zwischenpositionen, Sprung, Umkehr, Stillstand, Beginn, Ende und Haltephase. Optionales `via` fordert bei zwei oder mehr Tasten eine genau begrenzte beobachtete Auslenkung und anschließende Rückführung. `order` vergleicht zwei `arrival`-/`motion`-Anfänge auf maximalen Zeitabstand, etwa sichtbares Fokusmerkmal vor dem Überschreiten des Startintervalls der Positionsbewegung.
- Der private Lauf zeichnet mit 1280×720 auf; der öffentliche synthetische Lauf erfasst und analysiert 640×360, um den Software-Encoder zu entlasten. Auch private Aufnahmen werden bei 640×360 analysiert. `*.frames.jsonl` enthält pro ausgewertetem Bild den MP4-PTS, den Gerätezeitstempel und die gemessenen Merkmale. Vorher-/Nachher-PNG und UI-Hierarchien, Zeitachse, Beispielzwischenbilder, Logcat und HWUI-Rohdaten ergänzen die Aufnahme. `result.json` hält u. a. den längsten Bildabstand, die Fehlerliste und den Bereich für Reaktions- und Settling-Zeiten. `hwui_diagnostic` zählt vorhandene HWUI-Deadline-Verletzungen seit dem separaten Reset. Diese Messung umfasst das Aufzeichnungsumfeld und wird keinem einzelnen Übergangsbild zugerechnet.

Der Harness gleicht die MP4-Zeitstempel mit den Gerätezeitstempeln aus den Winscope-Metadaten ab. Vor und nach jeder Eingabe wird die Geräte-Uptime auf 10 ms genau erfasst; Reaktionswerte sind konservative Intervalle zwischen Eingang und erstem beobachteten Bild. Fehlt ein Randbild, stimmen die Zeitbasen nicht überein oder überschreitet die Aufnahme die vorgegebene Bildlücke, bleibt der dynamische Nachweis offen und der Lauf endet mit Fehler. Bildschirmaufnahmen können Frames auslassen und Last verursachen, besonders bei statischem Bildinhalt. Die synthetische App hält die Abtastung mit einem isolierten Bildsignal aufrecht. Android-Frame-/Owner-Traces und die physische Fernbedienung bleiben für präzisere Frame-, Input- und Render-Jank-Aussagen erforderlich. Die Kodierung, Skalierung und ROI-Kalibrierung begrenzen Farb- und Geometriegenauigkeit. Ein Rahmenvergleich kann sichtbare Überlappung von Rechtecken prüfen; für überdeckte oder komplex geformte Inhalte zusätzlich passende Abwesenheitsregionen und native Kontrollpunkte vorsehen. [Android-14-Recorder-Quellcode](https://android.googlesource.com/platform/frameworks/av/+/refs/tags/android-14.0.0_r1/cmds/screenrecord/screenrecord.cpp)

Private Szenarien zunächst mit der tatsächlich erreichbaren UI kalibrieren. Für N14 z. B. Header stationär messen, Genres oberhalb der Clip-Grenze ausschließen und Gap/Endposition prüfen. Für N16 das alte Suchfeld im Startbereich bei Editorwechsel ausschließen und die Position des neuen Felds sowie die sichtbare IME-Reihenfolge prüfen. Für N19 explizit die dritte Zeile als Endposition und den natürlichen Anschlag der letzten Zeile prüfen. Für N24/N26 Positionsspur, Header und Playerleiste, die Fokus-vor-Scroll-Reihenfolge und den gemeinsamen Gap zwischen Shelf-Überschrift und Karte messen. Alle visuellen Messungen beobachten den Lauf; die App bestimmt Fokus und Ziel.

### Vollständige Bedienfolge am Stück aufnehmen

Für eine private Kontextaufnahme `--full-case-video` setzen. Pro Fall läuft nach bestätigtem Startzustand genau ein Recorder über alle Schritt-Guards, Eingaben und Endkontrollpunkte. Das Video erfasst die Bedienfolge bis zum bestätigten Endzustand. `result.json`, `timeline.jsonl` und das zugehörige `*-full.frames.jsonl` enthalten Beginn, Ende, Gerätezeitintervalle pro Taste, bestätigte Endkontrollpunkte und Frame-Zeiten. Der Harness verlangt, dass die Bildzeitachse beide Grenzen und alle Eingaben umfasst und in jedes Eingabe-Schrittfenster mindestens ein eigenes aufgezeichnetes Bild fällt. Der Recorder stoppt spätestens nach der Android-Grenze von 180 s. Ein früherer Stopp, ein fehlendes Schrittbild oder eine abgeschnittene Zeitachse führen zu einem Fehler.

```bash
python3 -B tools/test_android_tv.py --avd apple-tv-probe \
  --probe-apk "$tv_test_dir/arm-probe.apk" --apk "$AUTHORIZED_SIGNED_FIXTURE" \
  --scenario "$PRIVATE_SCENARIO" --full-case-video --out "$tv_test_dir/results-full"
```

Dieser separate Lauf prüft dieselben Hierarchie- und Fokusbedingungen. Das Ergebnis führt den funktionalen Status und die Aufnahme als `continuous-context` getrennt und setzt `visual_assertions` ausdrücklich auf `not-run`. Zeitlich isolierte `visual`-Assertions laufen im normalen Aufruf ohne `--full-case-video`; bei einem zusätzlichen Lauf den definierten Startzustand wiederherstellen. Das Kontextvideo berichtet seine Bildlücken. Die zeitliche Abnahmedichte wird in den isolierten Schritten geprüft. Der vollständige Modus wurde mit Testvideos und nachgebildeten Guards auf dem Host geprüft; Apple-Music-Laufzeit bleibt offen.

## Grenzen und bisherige Nachweise

- Im Apple-Music-Repository ist bis `443289f` nur der dokumentierte Offline-Befund auffindbar. Das API-34-TV-Image meldete ARMv7 über `libndk_translation`; zwei Starts ohne KVM erreichten Systemprozesse. ADB blieb offline, daher folgte keine APK-Installation. Die bisherigen Apple-Music-Phasen belegen Modelle und statische Builds.
- Lokaler Stand am 29.11.2026: Host x86_64, kein `/dev/kvm`, kein Emulator installiert, kein Gerät in `adb devices -l`. Das Pilotfixture ist ARMv7-only mit minSdk 30 und Leanback-Activity. Sechs Hosttests bestehen. Java-Teil, D8 und Manifest der Probe wurden mit lokalem SDK 35 statisch geprüft. Harness und YAML wurden geparst. Der Aufruf gegen echtes lokales ADB endet mit „Selected emulator is absent or offline in ADB“. Erster [GitHub-Lauf 46313610631](https://github.com/ecora2003-max/Apple/actions/runs/46313610631): Hosttests und KVM-Gate bestanden, SDK-Setup wegen fehlendem sdkmanager abgebrochen; keine TV-/JNI-Ausführung. Korrektur: exakt gepinnte JDK- und Android-SDK-Setup-Actions aus dem erfolgreichen Referenzworkflow, Zweiter Lauf 46314357318: SDK, TV-Image und KVM erfolgreich, QEMU fehlte libpulse.so.0. Nach Bereitstellung der Hostbibliotheken war [46314883629](https://github.com/ecora2003-max/Apple/actions/runs/46314883629) erfolgreich: Google TV API 34, ARMv7-JNI ausgeführt, 1920×1080 bei 320 dpi; Apple-Music-App-Start nicht ausgeführt.
- Der Philips bleibt erforderlich für echten Fernbedienungs-Langdruck und Repeat, System-/Medientasten, Sichtbarkeit aus Sitzabstand, TV-/HDMI- und Soundbarverhalten sowie tatsächliche Dolby-Atmos-/Lossless-/Cast-Ausgabe. Der Updatepfad mit installiertem Altstand und vorgesehenem Zertifikat braucht einen separaten autorisierten Test gemäß R01. Ein grüner Emulatorlauf belegt nur die tatsächlich ausgeführten Schritte und ersetzt diese Nachweise nicht.

## Optionale autorisierte private CI

Die [private CI-Vorlage](../tools/private-tv-ci/README.md) ist für ein separat autorisiertes privates Repository vorbereitet. Sie prüft die Sichtbarkeit doppelt, lädt ausschließlich die dort bereitgestellte signierte Fixture und bewahrt Rohbelege nur nach ausdrücklicher Anforderung im privaten Lauf auf. Sie ist nicht als öffentlicher Workflow installiert und noch nicht privat ausgeführt.

## Autorisierter ephemerer Testpfad (NAV-102)

Die [Drive→Actions-Übergabe in Issue #1](https://github.com/ecora2003-max/Apple/issues/1) und [NAV-102](decision-notes/drive-oidc-runtime.md) ermöglichen den ausdrücklich genehmigten realen APK-Lauf im dedizierten Test-Repository ohne permanente Zugangsdaten. Für dieses Verfahren wird keine zusätzliche private GitHub-Repository-Bereitstellung verlangt. Der Workflow bezieht ausschließlich die konkrete freigegebene, gepinnte Datei; geschützte APK, Video, Screenshots, DUMPs und Logcat bleiben ephemer im Runner, keine öffentlichen Rohartefakte, Logs oder Caches. Der erste [tatsächliche W17-App-Probelauf 46334513512](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46334513512) bestand TV-Boot, synthetische ARMv7-JNI-ABI-Sonde, echte Installations-/Leanback-Start-/Prozess- und Crash-/ANR-Gates. Es ist kein Navigations- oder Video-Abnahmenachweis.
