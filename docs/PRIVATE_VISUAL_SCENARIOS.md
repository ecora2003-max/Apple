# Private visuelle Prüffälle vorbereiten

Diese Ablaufgerüste stammen aus der Spezifikation und den statisch bestätigten Originalbindungen. Sie sind keine ausführbaren Szenarien. Für jeden Kontrollpunkt zuerst die echte UI auf der autorisierten APK mit festen Testdaten und der vorgesehenen Auflösung erfassen. `package` für App-Knoten ist `com.apple.android.music`. Compose-Modell-IDs, Fragmentnamen und Layoutnamen sind keine garantierten UIAutomator-Selektoren. Nur im tatsächlichen UI-Dump eindeutige Ressourcennamen oder Komponentenmerkmale übernehmen. Textdaten, Auswahlzustände, Viewport, Bildmerkmale und Toleranzen privat protokollieren.

| Fall | Startzustand und Eingaben | Geprüfter Endzustand und Video |
|---|---|---|
| N07 Top-Rückkehr | Aktive Rubrik und exakt fokussierte Inhaltskarte verifizieren. Vorab einen Inhaltseinstieg mit expliziter Hoch-Kante zur Top-Bar festlegen. `UP` → aktiver Tab; `RIGHT` → tatsächlich vorhandener Nachbartab; `DOWN` → Ursprung. Vor jeder Taste den erwarteten Fokus bestätigen. | Nachbartab fokussiert, aktive Auswahl bleibt am Eingangstab. Ursprüngliche Karten-ID und Scrollposition wiederhergestellt, Alt-Hervorhebung entfernt. Top stationär, blaue Auswahl und graue Fokusbewegung getrennt messen. [Toolbar-Bindung](decision-notes/p4-toolbar.md) |
| N13–N15 Suche/Genres | Aktiver Suchtab fokussiert, echtes Startfeld und vollständige erste Genrezeile im Ausgangsbild. `DOWN` → Startfeld, `DOWN` → erstes verifiziertes Genre. Tiefer je `DOWN`/ `UP` die nächste/vorige logische Zeile derselben Spalte prüfen. Von einer tiefen Kachel lang `UP` → Startfeld, danach kurz `UP` → aktiver Suchtab. | Suchfeld stationär. Erste Reihe vollständig vor der ersten Rasterfokussierung. Kein Genrepixel oberhalb von Suchfeld plus G, natürliche Untergrenze und stabile Randposition. Langdruck hat ein breiteres Gerätezeitintervall als Kurzdruck. [SearchLandingOwner](decision-notes/p4-search.md) |
| N16/N18 Editor und IME | Auf der Genreübersicht vor isoliertem `OK` den fokussierten realen Startbutton prüfen. Editor und IME anhand tatsächlich sichtbarer nativer UI prüfen. Bei N18 nach einmaligem `BACK` ohne IME im Editor bleiben, Feld bei Bedarf über seine verifizierte Kante fokussieren, erst dann isoliert `OK`. | Der statisch bestätigte Editor heißt `search_src_text` und liegt im echten Header `search_bar` mit nativer Back-Aktion `btn_back`. Die tatsächliche UI-Dump-Exposition jedes Knotens bestätigen. Endposition des neuen Felds vor Sichtbarwerden der IME; jedes Auftreten des neuen Editors an der alten vertikalen Position verwerfen. IME-Paket und Submit-Aktion am konkreten Gerät bestimmen. [Originalbindungen](NATIVE_SURFACES.md#suchfeld-ime-und-zurück) |
| N19/N20 Suchverlauf | Editor ohne IME, Verlauf mit fünf bekannten Testeinträgen A–E und tatsächlichem Lösch-Control. `DOWN` vom Feld über Löschen und dann einzeln zu A, B, C, D, E. Fokus und Richtung vor/nach jeder Taste. Rückweg einzeln `UP` bis A, Löschen und Feld. Separater Fall bei fehlendem Lösch-Control. | A–C ohne Hauptscroll; D am vorab im ersten Bild gemessenen C-Anker soweit möglich. E darunter bei natürlichem Ende. Auf dem Rückweg keine übersprungene Verlaufzeile; Löschen wird nur fokussiert. Fester Header und verbleibender Abstand zum Player. [Verlauf und Scroll-Anker](decision-notes/p4-search.md) |
| N10/N11 Mediathek-Raster | Tatsächlich letzter aktiver Kategorieeintrag fokussiert, erste Rasterreihe verifiziert. `DOWN` → vereinbartes gültiges Element der obersten Reihe, `UP` → exakt letzte aktive Kategorie. Bezeichnung und Anzahl der sichtbaren Kategorien vorher feststellen. Separat vertikalen Schritt in gleicher logischer Rasterspalte prüfen. | Bei UP genau ein Scroll zu natürlichem Anfang. Bei Rasterbewegung Bildmitte zwischen aktuell sichtbarer oberer und unterer Kante, begrenzt am natürlichen Anschlag. Text unter dem Bild bleibt sichtbar. Keine Zwischenüberschrift als Ziel, Leisten stationär. [Mediathek-Bindung](decision-notes/p4-library.md) |
| N22–N24 Album-/Playlist-Detail | Autorisierte Testkarte mit reproduzierbarer Original-Detailvariante und zwei tatsächlich vorhandenen Tracks. `OK` allein und nur mit verifiziertem Kartenfokus. Neue Route → echte Play-Aktion fokussiert. `DOWN` → erste und erneut `DOWN` → zweite Titelzeile. `BACK` separat zum exakt zuvor gespeicherten Ursprung prüfen. | Keine Wiedergabe allein durch Fokus. Sichtbarer nächster Titelfokus vor gerichteter Bewegung zum unteren Abstand G. Keine mehrfachen Scrollwege, native Grenze bei sichtbarem Player. Ursprüngliche Karten-ID und Position wiederhergestellt. [Original-Detailrouten](NATIVE_SURFACES.md) |
| N26/N27 Detail-Shelf | Testdetail mit identifiziertem folgendem Shelf und verifiziertem verlinkten Titel. Start an der letzten davor liegenden echten Action; `DOWN` → Titel; `DOWN` → gültige Shelf-Karte; `RIGHT`/ `LEFT` einzeln. Eigener Fall ohne Titelaktion verwendet direkt die erste oder gespeicherte Karte. | Überschrift und Shelf als Einheit am unteren Anker. Vom Titel zur Karte kein zweiter vertikaler Scroll. Horizontale Bewegung erreicht den ersten Slot soweit möglich, stoppt am natürlichen Ende und verschiebt die Hauptseite nicht. Beim erneuten Eintritt gespeicherte Karten-ID prüfen. [Spezifikation § 7.1](APPLE-MUSIC-TV-SPEZIFIKATION.md#71-album-single-playlistseite-formale-ereignisarchitektur) |

## In eine ausführbare Szene übertragen

Pro Fall `id` mit fachlicher ID beginnen, etwa `N16-genre-editor`. Pro Anfangszustand eine eindeutige `focus`- und bei Bedarf ergänzende `present`-Erwartung angeben. Für jedes `OK` allein und unmittelbar davor den realen fokussierten Control aus Paket plus eindeutiger Kennung prüfen. Jedes Ziel erhält eine `expect`-Prüfung; Geometrieartefakte unterstützen sie. Keine UI-Aktionen senden, solange die beobachtete Ausgangslage fehlt.

`visual`-Vorgaben erst nach einer privaten Baseline definieren. Feste Leisten separat messen. Farbtracks bei stabiler Beleuchtung/Artwork mit eindeutigen Regionen kalibrieren. Anforderungen an Datenidentität, tatsächliche Scrollaufträge, Wiedergabestart und Systemfokus bei Bedarf mit passenden nativen Traces ergänzen. Die visuelle Prüfung kann diese Signale aus komprimierten Frames nicht sicher rekonstruieren.

Unvollständiges N16-Gerüst. Das zusätzliche Kalibrierungsfeld hält diese Vorlage von der Ausführung ab.

```json
{
  "calibration_pending": true,
  "cases": [{
    "id": "N16-genre-editor",
    "preconditions": [{"kind": "focus", "node": {"package": "com.apple.android.music", "resource-id": "CALIBRATE_LANDING_FIELD"}}],
    "steps": [{
      "keys": ["OK"],
      "before": [{"kind": "focus", "node": {"package": "com.apple.android.music", "resource-id": "CALIBRATE_LANDING_FIELD"}}],
      "expect": [
        {"kind": "present", "node": {"package": "com.apple.android.music", "resource-id": "com.apple.android.music:id/search_src_text"}},
        {"kind": "present", "node": {"package": "CALIBRATE_IME_PACKAGE", "resource-id": "CALIBRATE_IME_KEY"}}
      ],
      "capture": true
    }]
  }]
}
```

Vor der Ausführung die markierten Selektoren und `search_src_text` im realen Dump bestätigen, die kalibrierten temporalen `visual`-Prüfungen hinzufügen und das Kalibrierungsfeld entfernen.

```bash
python3 -B tools/test_android_tv.py --validate-scenario "$PRIVATE_SCENARIO"
python3 -B tools/check_scenario_declarations.py "$PRIVATE_SCENARIO"
```

Der zweite Befehl listet lediglich deklarierte, fehlende und nicht zugeordnete Abnahme-IDs. Er startet keine App und ändert keinen Abnahmestatus. Anschließend den [privaten Lauf](ANDROID_TV_TESTING.md#privater-apk-lauf) mit eigener Evidenz ausführen.
