# Arbeitsanweisung für Coding-Agenten

## 1. Ziel und verbindliche Quellen

Implementiere die neue TV-Navigation schrittweise als tatsächliches, getestetes Projekt. Lies vor Änderungen vollständig:

1. `README.md` (Projektgrenzen)
2. `docs/APPLE-MUSIC-TV-SPEZIFIKATION.md` (verbindliche vollständige technische Spezifikation und 52 Abnahmetests)
3. `docs/BASELINE.md` (P0, Originaldatei, Altstand und Zugang)
4. `docs/IMPLEMENTATION_STATUS.md` (aktueller Stand und Blocker)

Die Spezifikation ist die fachliche Quelle der Wahrheit; die Kurzfassung in diesem Dokument ersetzt sie nicht. Bei explizit neueren Nutzerentscheidungen ändere die betroffenen Spezifikationsstellen nachvollziehbar. Keine stillschweigende Umdeutung von Anforderungen.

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
