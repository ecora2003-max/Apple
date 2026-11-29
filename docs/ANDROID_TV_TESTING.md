# Android-TV-Tests

Der öffentliche GitHub-Workflow prüft einen Google-TV-Emulator mit einer selbst geschriebenen ARMv7-JNI-Probe. Die autorisierte Apple-Music-APK wird anschließend mit demselben Runner in einer privaten Umgebung geprüft. Probe, App-Start und jedes UI-Szenario haben eigene Ergebnisse.

## Öffentlicher Kompatibilitätslauf

Der Workflow [Android TV ARMv7 probe](../.github/workflows/android-tv-probe.yml) läuft bei Änderungen der Prüfdateien auf dem Arbeitsbranch. Auf dem Default-Branch kann er auch über `workflow_dispatch` gestartet werden. Er verwendet Ubuntu 24.04 mit KVM, ein frisches 1080p-AVD und das offizielle Paket `system-images;android-34;google-tv;x86`. Emulatorversion und Image-Revision erscheinen im Joblog. Der offizielle [Google-TV-Paketindex](https://dl.google.com/android/repository/sys-img/google-tv/sys-img2-3.xml) listete beim Einrichten Revision 3 für dieses 32-Bit-x86-Image.

Die Prüfung wartet auf ADB und den abgeschlossenen Android-Boot. Sie verlangt das Leanback-Systemfeature, API 30+, `armeabi-v7a` in der 32-Bit-ABI-Liste und bei x86 eine aktive Native Bridge. Anschließend installiert sie eine mit Wegwerfschlüssel signierte Probe, die ausschließlich ARMv7-Code enthält. Die Instrumentierung muss die tatsächlich per JNI ermittelte Antwort 137 und Exitstatus `INSTRUMENTATION_CODE: -1` liefern. Eine beworbene ABI oder erfolgreicher Installationsdialog allein reicht nicht.

Der Workflow braucht keine Projektgeheimnisse. Er veröffentlicht ausschließlich das strukturierte Ergebnis der synthetischen Probe im Joblog. Er lädt keine APKs, Schlüssel, Screenshots, UI-Dumps oder Logcat-Daten als GitHub-Artefakte hoch.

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

Ein Fall mit fehlenden Voraussetzungen wird als `skipped` protokolliert. Es gehen keine Tasten für diesen Fall ans Gerät. Ein fehlgeschlagener Schutz oder eine unerfüllte Erwartung schreibt `failed` und stoppt weitere Szenarien dieses Laufs. Übersprungene und fehlgeschlagene Fälle führen zu einem Exitcode ungleich null. Die Szenarioreihenfolge bleibt explizit. Mit reproduzierbarem Anfangszustand und heutigen Pilotownern beginnen sinnvolle erste Fälle bei Launcher, oberer Native-Tab-/Menüleiste sowie Suchfeld und Genre-Raster. Mediathek, Refresh, Suchverlauf, Originaldialoge und IME folgen mit ihren tatsächlichen Ownern und passenden Testdaten. Füge bei Scrolltests Kontrollpunkte für Fokus-ID, sichtbare Position, Header-/Viewport-Grenzen und erwartete Endposition hinzu. Belege bei Menüs und Dialogen aktiven Scope, geeigneten OK-Aufruf, Back und Rückkehrfokus an einzelnen Kontrollpunkten.

`result.json` nennt Gerätefingerprint, Auflösung/Dichte, ABI, APK-Hash, Start-/Szenariostatus und Crashsignale. `timeline.jsonl` ordnet Input-Aufruf, Rückkehr und Captures über monotone Zeitstempel zu. Screenshot und UI-Dump entstehen nacheinander und zeigen Kontrollpunkte. Für den Ein-Frame- und Cancel-/Animationsnachweis der Spezifikation eine private Bildschirmaufnahme oder Frame-/Owner-Traces mit demselben Inputablauf aufzeichnen. Aus einzelnen UI-Dumps lassen sich keine Zwischenframes und aus Hostzeitstempeln keine Fernbedienungslatenzen ableiten. Personenbezogene Apps, Logcat-Dateien und Bildschirmaufnahmen ausschließlich in privater Umgebung verwenden.

## Grenzen und bisherige Nachweise

- Im Apple-Music-Repository ist bis `443289f` nur der dokumentierte Offline-Befund auffindbar. Das API-34-TV-Image meldete ARMv7 über `libndk_translation`; zwei Starts ohne KVM erreichten Systemprozesse. ADB blieb offline, daher folgte keine APK-Installation. Die bisherigen Apple-Music-Phasen belegen Modelle und statische Builds.
- Lokaler Stand am 29.11.2026: Host x86_64, kein `/dev/kvm`, kein Emulator installiert, kein Gerät in `adb devices -l`. Das Pilotfixture ist ARMv7-only mit minSdk 30 und Leanback-Activity. Sechs Hosttests bestehen. Java-Teil, D8 und Manifest der Probe wurden mit lokalem SDK 35 statisch geprüft. Harness und YAML wurden geparst. Der Aufruf gegen echtes lokales ADB endet mit „Selected emulator is absent or offline in ADB“. Erster [GitHub-Lauf 46313610631](https://github.com/ecora2003-max/Apple/actions/runs/46313610631): Hosttests und KVM-Gate bestanden, SDK-Setup wegen fehlendem sdkmanager abgebrochen; keine TV-/JNI-Ausführung. Korrektur: exakt gepinnte JDK- und Android-SDK-Setup-Actions aus dem erfolgreichen Referenzworkflow, Zweiter Lauf 46314357318: SDK, TV-Image und KVM erfolgreich, QEMU fehlte libpulse.so.0. Nach Bereitstellung der Hostbibliotheken war [46314883629](https://github.com/ecora2003-max/Apple/actions/runs/46314883629) erfolgreich: Google TV API 34, ARMv7-JNI ausgeführt, 1920×1080 bei 320 dpi; Apple-Music-App-Start nicht ausgeführt.
- Der Philips bleibt erforderlich für echten Fernbedienungs-Langdruck und Repeat, System-/Medientasten, Sichtbarkeit aus Sitzabstand, TV-/HDMI- und Soundbarverhalten sowie tatsächliche Dolby-Atmos-/Lossless-/Cast-Ausgabe. Der Updatepfad mit installiertem Altstand und vorgesehenem Zertifikat braucht einen separaten autorisierten Test gemäß R01. Ein grüner Emulatorlauf belegt nur die tatsächlich ausgeführten Schritte und ersetzt diese Nachweise nicht.
