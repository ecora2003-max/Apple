# P4-Suchvorschläge · native Mediathek

Ergänzt NAV-008 und die Cloud-Anbindung in [p4-search-hints.md](p4-search-hints.md). Geltungsbereich ist der tatsächlich ausgewählte Mediathek-Tab der nativen Suchvorschläge in 7.0.0/1614.

- `Search2PageResultsViewModel.performSearch` meldet nach dem originalen `setLastSearchedTerm` die neue native Mediathek-Anfrage. Im originalen `notifyResults` steht der rohe `MediaApiSearchResultsResponse` mit `getSearchTerm` und `getSearchSessionType` noch neben dem später veröffentlichten `AppSearchResultsResponse`. `SearchLibraryHintOwner` übernimmt die Provenienz nur für denselben aktuellen Suchbegriff und die native Session `LIBRARY`.
- Der originale Observer `I9.b.invoke` übergibt `AppSearchResultsResponse.getTop()` an `SearchLibraryTopHintsEpoxyController.setData`. Der Owner vergleicht das tatsächliche Antwortobjekt über Referenzidentität mit `libraryTopHintsResponseApp`. Ein strukturell gleiches Antwortobjekt genügt nicht. Für jede veröffentlichte `Ea.g`-Zeile muss die tatsächliche `MediaEntity`-Instanz aus `getData()` stammen. Damit kann ein früher gepublishtes Modell nach einer neuen Controller-Zuweisung nicht die aktuelle Antwortprovenienz übernehmen.
- `LibraryHintQuery` hält genau den aktuellen nativen Anfragebegriff und dessen belegtes Antwortobjekt im Prozessspeicher. Verspätete andere Begriffe, neue Wiederholungsanfragen mit demselben Begriff und A→B→A werden zur Originalbedienung übergeben, solange dem Native-Response keine individuelle Request-ID zugeordnet werden kann. Bereits belegte unveränderte Cacheobjekte sind anhand ihrer Referenzidentität weiter prüfbar. Andere Cache-Antworten, leere und gemischte Modelle bleiben beim Original.
- Die Mediatheksliste nutzt den gemeinsamen Such-Pager, Editor/IME, native Scope-Tabs und bereits vorhandenen Index-/Holdervertrag. Auswahl und Klick bleiben die tatsächlichen Originalaktionen. Native Kontextmenüs verwenden `Ea.c.i()` nur beim tatsächlich verfügbaren Control. Apple Music und Mediathek verwenden getrennte logische Zeilenidentitäten. Ein alter Scrollauftrag oder Klick kann beim Scopewechsel den vorherigen Recycler nicht weiter bedienen.

## Prüfstand

```sh
java --class-path "$APKEDITOR_JAR" tools/PatchSearchLibraryHintOwner.java \
  "$SEARCH_BODY_CLASSES3" "$SEARCH_LIBRARY_CLASSES3"
python3 -B tools/verify_search_library_hints.py --build-tools "$ANDROID_BUILD_TOOLS" \
  "$SEARCH_BODY_CLASSES3" "$SEARCH_LIBRARY_CLASSES3"
bash tools/test-navigation.sh
bash tools/check-navigation-android.sh "$ANDROID_JAR" "$ANDROID_BUILD_TOOLS"
```

Die vier Hookmethoden, ursprünglichen Instruktionen und Sprungziele sowie alle übrigen `classes3.dex`-Methoden einschließlich Atmos sind statisch geprüft. Das JVM-Modell prüft fremde und verspätete Antworten, Referenzidentität, wiederholte Suchbegriffe und A→B→A. Gerätesichtbarkeit, tatsächlicher Cachepfad, native Suchaktionen und kontobedingte Varianten bleiben offen.
