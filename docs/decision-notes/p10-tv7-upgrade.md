# P10 · TV.7 als Ausgangspunkt für R01 im Emulator

Für den Emulator ist ein gezielter Versionsschritt von TV.7 (1621) auf eine getrennte W19-Testvariante (1622) statisch möglich. Als Ausgangspunkt dient das exakt gepinnte, unsignierte W19 (1614). Der reguläre W19-Build behält seinen Versionscode. Der eigentliche Updateversuch und die physische Philips-Prüfung stehen aus.

## Befund an den vorhandenen APKs

| Merkmal | TV.7 | W19 |
| --- | --- | --- |
| Version | 7.0.0-TV.7 / 1621 | 7.0.0 / 1614 |
| Signierte APK SHA-256 | `c6d4ed4c5fc0b5aabf62a773112b25d35a1658147506e95fcb1b085a09bf8259` | `1f55b791c258b0f1fbf2c76bfb206963305d5b835097204df2a072de5096bab6` |
| Signatur | Ein v3-Signer | Dasselbe TV-Zertifikat |
| ABI | 25 ELF32/ARM-Dateien, little-endian | Sämtliche 25 Bibliotheken einzeln bytegleich |

Beide Pakete verwenden `com.apple.android.music`, die gemeinsame UID `com.apple.android`, MinSDK 30, TargetSDK 36 und dieselbe Leanback-MainActivity. Beide bestehen die Alignment-Prüfung. Das getestete Google-TV-Image API 34/x86 hat eine funktionierende ARMv7-Übersetzung. Damit sind SDK und native Architektur des Altstands grundsätzlich geeignet. Installation und Start von TV.7 einschließlich der sichtbaren App-Route müssen noch nachgewiesen werden.

## Reproduzierbare Testvariante

Der Prüfer bindet die drei vollständigen lokalen Eingaben an ihre SHA-256. Er ändert ausschließlich im Arbeitsspeicher den Integer-Payload des Root-Attributs `android:versionCode` (Ressourcen-ID `0x0101021b`) an Offset `0x6a0c` des gepinnten W19-Binärmanifests. Von den 57.260 Bytes ändert sich genau eines. Der Android-Parser bestätigt am temporären reinen Manifest-Archiv denselben vollständigen XML-Baum mit dem Code 1622. Der Versionsname bleibt `7.0.0`. Das neue Manifest hat SHA-256 `f8f19aada50a24f7c8bec7ac543a3f9239348019b5f2d0328f9a85cd5ad91b4a`.

```sh
python3 -B tools/verify_tv7_upgrade_contract.py --build-tools "$BUILD_TOOLS" "$TV7" "$W19_UNSIGNED" "$W19_SIGNED"
python3 -B tools/test_tv7_upgrade_contract.py
```

Für eine später autorisierte Emulator-Fixture kann der private Builder genau diese Manifestbytes über die vorhandene `replace_payload`-Funktion in eine neue Ausgabedatei schreiben und den üblichen Alignment-/Signierpfad verwenden. Danach den Prüfer mit `--signed-upgrade` und festgehaltener `--signed-sha256` erneut ausführen. Er vergleicht Paket, Signer, Binärmanifest, übrige Nutzdaten, ZIP-Kompressionsmethoden und Alignment. Der Versionsname beansprucht keine nächste TV-Releaseversion. Eine Autorisierung zum Transport einzelner früherer Fixtures gilt nicht automatisch für diese zwei Dateien.

## Späterer Lauf und Datenerhalt

1. Exklusive frische KVM-AVD mit bestätigter ARMv7-JNI-Ausführung verwenden. Android-Benutzer und Image erfassen. Ausgangspaket muss fehlen. Bei einem Konflikt der gemeinsamen UID eine neue leere Test-AVD verwenden. Die Eingabe-Hashes vorher und nach dem Installieren anhand des tatsächlich installierten Base-APK-Pfads prüfen.
2. TV.7 einmal frisch installieren. Aktuellen Android-Benutzer, PackageManager-UID, `firstInstallTime`, `lastUpdateTime` und Versionscode erfassen. Leanback starten, Prozess und erwartete Vordergrundroute sowie den absturzfreien Prüfzeitraum bestätigen. Über Original-UI einen erreichbaren, konto- und kostenfreien, lokal persistenten Appwert abweichend vom frischen Standard setzen. Nach vollständigem Prozessneustart erneut über die UI bestätigen.
3. Auf derselben AVD und für denselben Benutzer die neue Datei ausschließlich als normalen Paket-Ersatz (`adb install -r`) installieren. Zwischen den Messungen keine Deinstallation, Datenlöschung, Snapshot-Wiederherstellung, automatische Sicherungswiederherstellung oder Downgrade-Option verwenden. Der bisherige Fresh-Install-Harness hat eine eigene Deinstallation im Teardown. Er würde den Prüffall unterbrechen.
4. Installierte Base-APK erneut hashen. Signer, neuen Versionscode, identische UID, identische Erstinstallationszeit und fortgeschrittene Aktualisierungszeit dokumentieren. Die beiden Installationen zeitlich unterscheidbar machen. Leanback neu starten, dieselbe App-Einstellung an derselben Original-UI prüfen, anschließend auf Crash/ANR prüfen. PackageManager-Metadaten allein belegen keinen Erhalt interner App-Daten. Scheitert schon der Zugriff auf die Original-UI, bleiben App-Datenerhalt und vollständiger R01-Lauf offen.
5. Für R01 festhalten, welche APK, Emulatorversion, Android-Benutzer und Evidenz tatsächlich geprüft wurden. An den Philips gehören der reale installierte Stand und eine eigens verifizierte Freigabedatei. Die Emulator-Fixture verbleibt außerhalb des Geräts und des öffentlichen Repositorys. [R01 und Öffnungsbedingungen](../APPLE-MUSIC-TV-SPEZIFIKATION.md#14-abnahmekatalog-und-teststrategie)

## Separate U19-Fixture vorbereitet

`tools/build_tv7_upgrade_fixture.py` erzeugt nur bei exakt verifizierten Eingaben und neuer privater Ausgabedatei die kanonische Manifest-Testvariante, prüft vollständige übrige Payloads/Kompression, ZIP-CRC, XML-Baum und 16-KiB-Alignment. Drei synthetische Preflight-Gegenproben schützen einen bestehenden Output, verweigern fehlendes Ausgabeverzeichnis und verhindern die Veröffentlichung bei einem Hash-Lesefehler (Digest vor Hardlink). Tatsächlich gebaut: unsigned SHA `618ce4f8016b08f0eaaa62f01fb059c6e18712bfb8220c52ac2565e8c632eb8a`; signiert mit bisherigem TV-Zertifikat, 94.958.056 Bytes, SHA `2dc8fef669c7f8b7db5aa6e5c0a709028fd33ce56c6d75b9c0a0c670d3780beb`. Vollständiger optionaler Kandidatenprüfer mit Code 1622 und unverändertem Versionsnamen, Original-Manifestvergleich und allen übrigen W19-Nutzdaten bestand. Separate private Testdatei Apple Music TV U19.apk, keine Release-/Geräte- oder Updatefreigabe.

Nach unabhängigem Review korrigierten Ausgabepfad erneut ausgeführt: vollständige unsigned U19-Reproduktion bytegleich (cmp, SHA), signierte U19 vollständig authentifiziert aus dem privaten Drive-Ordner zurückgerufen (exakt 94.958.056 Bytes, SHA-256 identisch), Eigentümer-only. Keine ältere Datei ersetzt, keine Dienstkonto-Freigabe, bis Upgrade-Szenario abgeglichen.

TV.7 wurde zusätzlich separat als `Apple Music TV.7.apk` (97.950.913 Bytes) im privaten Apple-Music-Ordner abgelegt; vollständiger authentifizierter SHA-256-Rückabruf exakt wie Ausgangsdatei. Eigentümer-ACL verifiziert. Die separate Fixture-Auswahl TV.7→U19 ist an beide Namen, Größen, Versionen und SHA-256 gebunden. Ausschließlich der schon genehmigte Testdienst erhält vor dem konkret geprüften Lauf die zwei Einzeldateien als Reader, keine Verzeichnisfreigabe.

## Tatsächlicher Emulator-Upgrade-Nachweis

[GitHub Actions 46340253419](https://github.com/ecora2003-max/Apple-TV-Tests/actions/runs/46340253419), Job 141589971369: beide privaten APKs exakt als jeweilige v3-signierte Versionen und 25 ARMv7-Libs verifiziert. Real KVM/API34, ARMv7-JNI, frische TV.7-Installation, SHA der installierten Datei; dann genau ein erfolgreiches `adb install --no-streaming -r` auf U19. Derselbe Android-Benutzer, Paket-UID, Erstinstallationszeit, Zeitzone und CE-Datenverzeichnis-Inode, spätere Aktualisierungszeit, korrekter neuer Hash. Beide Leanback-Starts im Vordergrund mit stabiler PID; keine App-Crash-/ANR-Signale. `app_value_preservation_tested=false`: konkrete App-Einstellungen nicht nachgewiesen. Testfixture-U19 ist keine freigegebene Releaseversion; Philips und finale Gesamtfreigabe bleiben offen. R01-Teilnachweis, kein vollständiger Geräteabnahmepass.
