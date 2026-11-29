# Arbeitsanweisung für Coding-Agenten

## 1. Ziel und verbindliche Quellen

Implementiere die neue TV-Navigation schrittweise als tatsächliches, getestetes Projekt. Lies vor Änderungen vollständig:

1. `README.md` (Projektgrenzen)
2. `docs/APPLE-MUSIC-TV-SPEZIFIKATION.md` (verbindliche vollständige technische Spezifikation und 52 Abnahmetests)
3. `docs/BASELINE.md` (P0, Originaldatei, Altstand und Zugang)
4. `docs/IMPLEMENTATION_STATUS.md` (aktueller Stand und Blocker)

Die Spezifikation ist die fachliche Quelle der Wahrheit; die Kurzfassung in diesem Dokument ersetzt sie nicht. Bei explizit neueren Nutzerentscheidungen ändere die betroffenen Spezifikationsstellen nachvollziehbar. Keine stillschweigende Umdeutung von Anforderungen.

Lies vor jeder Änderung den Index und die betroffenen Einträge in [`DECISIONS.md`](DECISIONS.md). Prüfe ihre Gültigkeit am aktuellen Code und in den referenzierten Tests. Bei Android-Ownern oder Build-Patches sind auch `docs/NATIVE_BINDING_CONTRACT.md` und der jeweilige Abschnitt in `docs/NATIVE_SURFACES.md` heranzuziehen.

## 2. Vorgehen und Gates

- Prüfe zuerst den Repository-/Branch-/Workspace-Zustand, vorhandene weitere AGENTS.md und bestehende Arbeiten; fremde Änderungen nicht überschreiben.
- P0 ist die erste verpflichtende Integrationsstufe. Verifiziere die bereitgestellte Original-APKM samt Paket, Version, Splits, ABI, Zertifikat und SHA-256. Nutze das alte Projekt ausschließlich zur Analyse der bisherigen Modifikationen, nicht als Basis für neue Geometrieheuristiken.
- Entferne den gesamten alten positionsbasierten Navigationspfad einschließlich Install-Aufrufen, alter Callback-/Fokus-/Semantik-/Target-Suchlogik, Scan-/Suchscroll-Schleifen, künstlicher Fokusgrafik und unpassender alter Layout-Patches. Isoliere notwendige, unabhängige TV-Kompatibilitätsanpassungen. Beweise die Entfernung statisch und zur Laufzeit. Der alte Ansatz darf auch nicht als heimlicher Fallback aktiv bleiben.
- Arbeite die Pakete P1–P10 nach den Abhängigkeiten der Spezifikation ab. Implementiere die gemeinsamen Verträge zuerst, dann Seitenadapter. P2 und P3 sowie nachfolgende Seitenpakete dürfen nach geklärtem Kern getrennt entwickelt/getestet werden. Jede Etappe bekommt konkrete Tests und einen dokumentierten Status; keine Scheinimplementierung oder rein kosmetische Lösung.
- Fehlt Zugriff auf die Originaldatei oder ein notwendiges Realgerät, melde den konkreten Blocker und fordere den benötigten Zugriff an. Du darfst isolierte, ausdrücklich als solche deklarierte Fixtures/Kerntests entwickeln, aber keine echte Integration oder Freigabe als bestanden markieren. Keine erfundene APK, keine ungeprüfte Ersatzversion.

## 3. Unverhandelbare technische Invarianten

- Bestimme D-Pad-Ziele über echte Layout-/Modellreihenfolge, stabile IDs, Gruppen, Indizes, explizite Kanten. Kein Ranking sichtbarer Elemente anhand X/Y-Koordinaten, Screenshot, OCR, Pixelnähe oder übersetzter Beschriftungen. Geometrie nur für Viewport, Clipping und Positionsanimation.
- Nutzbare native Komponentenfokuszustände verwenden; keine Overlay-FocusRing-Nachbildung. Selektion, Playing-/Download-/Favorite-/Checked-State und Pressed bleiben vom Fokus getrennt. Kein Klick durch bloßes Fokussieren.
- Reguläre Actions graue Hervorhebung in vorhandener Form; bereits kontraststark gefüllte Hauptaktionen behalten Originalfüllung, werden skaliert. Medienkarten und vertikale Medienlisten 6–8 % visuell skalieren und übrige Elemente der jeweiligen Gruppe dezent abdunkeln. Keine Layout-Reflow-Veränderung. Top-Tabwahl blau, bewegliche graue Fokusblase. Die Stilmatrix im Hauptdokument ist verbindlich.
- Ziel vor Animation bestimmen; noch nicht realisierte Items direkt anhand Index materialisieren. Keine stückweise Scrollsuche. Native Absprung-/Auto-Scroll-Kollisionen vermeiden. Eine gezielte Positionsanimation je erforderlicher Achse, Grenzen clampen, alte Async-Aufträge invalidieren.
- Alle tatsächlich vorhandenen seitenbezogenen Top-Aktionen in einer einzigen horizontalen Gruppe registrieren: Zurück unmittelbar links der mittigen Hauptleiste, rechts native Toolbar-Aktionen, gleicher Gap/Durchmesser/Y-Achse. Menü-Icon Links ↔ Zurück Rechts; Down stellt ursprünglichen Inhalt wieder her. Conditional Actions, Originalmenü und separate lokale Toolbars/Modals gemäß Abschnitt 4.3 behandeln; keine erfundenen oder duplizierten Buttons.
- Anklickbare Shelf-Überschrift und zugehörige horizontale Liste sind getrennte Fokusziele, aber eine gemeinsame visuelle Scroll-Einheit. Statische Überschriften sind keine Klickziele.
- Explizite Navigationskanten, Scope-Trennung, Long-/Short-Press-Regeln, Detailsuche/IME, Fokuswiederherstellung, Zustandswechsel und Handling von nicht vorhandenen Elementen exakt aus der Spezifikation übernehmen. Unbekannte Layouttypen im Abdeckungskatalog dokumentieren, nicht verdeckt geometrisch behandeln.
- Originalaktionen, Authentifizierung, Abonnement/Berechtigungen, Audio-/Wiedergabe-/Streamingfunktionen, Download und tatsächliche Dolby-Atmos-Unterstützung nicht pauschal ändern oder umgehen. Native Systemoberflächen respektieren.

## 4. Qualität, Fortschritt, Commit und Freigabe

- Pro Paket zunächst relevante Originalkomponenten und verfügbare APIs prüfen. Erzeuge reproduzierbare Werkzeuge, Tests und dokumentierte Adapter. Bevorzuge kleine, zusammenhängende Commits mit eindeutiger Paket-/Testreferenz.
- Führe passende Unit-, Integrations- und reale UI-/Gerätetests aus. Der Abnahmekatalog der Spezifikation (N01–N34, F01–F06, M01–M07, D01–D03, R01–R02) ist die verbindliche Prüfliste.
- Aktualisiere `docs/IMPLEMENTATION_STATUS.md` mit tatsächlichen Ergebnissen: Paketstatus, Commit, Befehle, Testnachweise, ungelöste Abweichungen, erreichbare/bedingte/nicht unterstützte Routen und nächsten Schritt. Keine Behauptung einer erfolgreichen Ausführung ohne Nachweis.
- Keine Freigabe vor erfolgreichen erforderlichen Tests. Ungetestete Geräte-/Account-Varianten explizit deklarieren. Vorschlagszeiten, Skalierung und Abstände real validieren.
- Dieser Codebestand ist öffentlich. Committe keine Original-APKs/Splits/Dex, extrahierte proprietäre App-Dateien, Schlüssel, Kennwörter, private Drive-URLs, private Kontodaten oder signierte Outputs. Nur eigene Anpassungen, Dokumentation, Test-Fixtures ohne private Inhalte und geeignete Reproduktionswerkzeuge. `.gitignore` ist zusätzlicher Schutz, kein Ersatz für Prüfung des Git-Diffs.
- Erforderliche Signierung nur mit autorisiert bereitgestelltem, sicher verwaltetem Schlüssel außerhalb des Repositorys; Zertifikat zum installierten TV-Build verifizieren. Nicht automatisch mit einem anderen Schlüssel eine angeblich updatekompatible APK erzeugen.
- Jede geprüfte spätere TV-APK separat im autorisierten privaten Apple-Music-Drive-Ordner hinzufügen. Bestehende Dateien nicht ersetzen. Name nur Apple Music plus TV-Version, z. B. `Apple Music TV.8.apk` nur falls tatsächlich nächste verifizierte TV-Version. Keine Datei oder URL erfinden.

- Automatisiere App- und UI-Laufzeitprüfungen mit dem [Android-TV-Harness](docs/ANDROID_TV_TESTING.md), sobald eine autorisierte signierte Fixture und ein nachgewiesen ARMv7-kompatibler TV-Emulator verfügbar sind. Je Paket deterministische Szenarien mit bestätigtem Ausgangszustand, kontrolliertem Fokus, konkreten Eingaben und überprüften Ergebnissen hinzufügen. JVM-/Hosttests, statische Prüfung, ABI-Sonde, App-Start, UI- und Philips-Tests getrennt mit APK-Hash, Systemkonfiguration und Test-IDs berichten.
- Reserviere je ADB-Instanz exklusiven Zugriff, bündele Szenarien in einem Emulatorlauf und teile Resultate den verantwortlichen Agenten zu. Nicht erreichbare Routen als ausstehend bzw. bedingt dokumentieren. Private APK, Signiermaterial, Kontodaten, UI-Dumps, Logcat und Screenshots bleiben außerhalb des öffentlichen Repositorys und der öffentlichen CI. Öffentliche TV-ABI-Probe nur mit synthetischen Daten. Physische Eingabe, Sitzabstand, tatsächliche Audio-/HDMI-Ausgabe und Updatekompatibilität verbleiben für gezielte Philips-Abnahme.

## 5. Entscheidungsregister und parallele Änderungen

- Neue Subagenten grundsätzlich mit **Reasoning Ultra** starten. High, Medium oder Low nur verwenden, wenn der Nutzer die abweichende Denkstufe für die konkrete Aufgabe ausdrücklich genehmigt. Ist Ultra nicht verfügbar, den Nutzer ausdrücklich darüber informieren; keine automatische Herabstufung. Bereits ausdrücklich genehmigte, laufende Aufgaben unverändert fortsetzen.

- Jeder Agent hält die eigenen wesentlichen Entscheidungen und kleinen, verhaltensrelevanten Besonderheiten unmittelbar fest, solange Code und Begründung präsent sind. Erfasse Geltungsbereich und Status, Dateipfade und betroffene Klassen/Methoden, Grund und verworfene Optionen, Abhängigkeiten und Sonderfälle. Belege kritisches Verhalten mit konkreten Tests oder benenne die ausstehende Prüfung. Verweise auf Sollregeln und Testprotokolle. Widersprüche und bewusst ersetzte Entscheidungen mit IDs verknüpfen. Die Schutzregeln aus Abschnitt 4 gelten auch für Arbeitsnotizen.
- Bei paralleler Arbeit schreibt jeder Agent ausschließlich in die zugewiesene Datei `docs/decision-notes/<aufgabe>.md` oder liefert denselben Eintrag strukturiert an den Hauptagenten, falls kein Dateiauftrag vorliegt. Gemeinsame Register und Statusdateien bearbeitet währenddessen nur der Hauptagent. Kandidaten bis zur Konsolidierung mit Aufgabennamen und bestehende Entscheidungen mit ihren unveränderten IDs referenzieren.
- Bei der Integration gleicht der Hauptagent die Notizen mit den tatsächlichen Änderungen, Tests und Referenzdokumenten ab und übernimmt belastbare Entscheidungen nach `DECISIONS.md`. Er vergibt neue fortlaufende IDs, markiert ersetzte Einträge mit der Nachfolge-ID, aktualisiert Index und betroffene Statusverweise und kennzeichnet offene oder nur statisch belegte Punkte. Verlinke Notizen als Anhänge, solange sie eigenständige Details enthalten. Kritische Verhaltensinvarianten und Fehlerkorrekturen werden soweit möglich mit gezielten Regressionstests abgesichert; fehlende Laufzeitnachweise bleiben explizit offen. Erst nach diesem Abgleich gilt die Dokumentation als vollständig.
