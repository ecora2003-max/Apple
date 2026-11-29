# P4-Suchvorschläge und Ergebnisscope

Arbeitsstand für 7.0.0/1614. Ergänzung zu NAV-008, NAV-010 und `p4-search.md`; Soll § 6.5. Die Vorschläge und die Ergebnis-Pager besitzen getrennte native Controller. Eine Einbindung muss die bereits getestete Editor-/IME-Zuständigkeit beibehalten.

- Der native Editor erstellt `SearchViewPagerFragment` unter `SEARCH_VIEW_PAGER_FRAGMENT_TAG` im festen Inhaltscontainer, sobald eine Eingabe Suchinhalt erhält. Dessen tatsächliche `TabLayout`- und `ViewPager2`-Modelle unterscheiden den Apple-Music- und Mediathek-Scope ohne Textauswertung. Umschalten bleibt der nativen Tab-Aktion vorbehalten.
- `SearchHintsEpoxyController` publiziert für Apple Music `Ea.e` (Textvorschlag) und `Ea.g` (Medientreffer). Beide verwenden den echten Zeilenklick. `Ea.d.l` bzw. `Ea.f.U` binden den Suchpräfix des publizierten Modells; dessen Ansicht muss zur aktuellen nativen Query gehören. Die Mediathek hat `Search2LibraryFragment` und `SearchLibraryTopHintsEpoxyController`. Die vollständigen Ergebnis-Reihen nutzen `Search2ResultsPageFragment` und `SearchResultsEpoxyController`.
- Die nächste unabhängige Integration beginnt mit dem nativen Vorschlagsmodell und den tatsächlichen Scope-Tabs. Die bisherigen Phase-2-/P4-Hooks bleiben Voraussetzung. Ergebnis-Shelves, Kontovarianten und sichtbare Tastaturverhalten bleiben bis zu einem separaten Besitzer-/Gerätenachweis offen.

## Cloud-Vorschläge und Scope-Tab · implementierter Teil

- `SearchSuggestionOwner` meldet die tatsächliche native Pagerroute beim vorhandenen Editorowner. Die Material-Tab-Modelle liefern ihre eigenen `TabLayout$i`-Views über `TabLayout.h(int) → TabLayout$g.g`. Position 0 ist Apple Music, Position 1 Mediathek. OK verwendet den Original-Click der TabView. Die native Auswahl bleibt am TabLayout und dessen aktiver Indikator wird im TV-Zweig blau eingefärbt. Beim Verlassen stellt der Owner die vorherige Indikatorfarbe wieder her, wenn sie noch ihm gehört.
- `PinnedSearchHintList` übernimmt die originale Reihenfolge von `Ea.e` und `Ea.g` aus veröffentlichten Cloud-Epoxy-Modellen. Textvorschläge verwenden die native Suchanfrage aus `Search2Hint.getSearchTerm`, Medienvorschläge ihre Medien-ID. Aktiviert wird die tatsächlich gemountete Zeile oder deren belegtes Kontext-Control `Ea.c.i()`. Der eingebettete Editor und seine IME behalten denselben Fensterowner.
- `SearchActivityBaseFragment.r1` meldet nach dem nativen `setCurrentQueryTerm` den normalisierten Suchbegriff. Beim Wechsel verwirft der Owner vorherige Tasten-/Positionsziele. Neue Ziele benötigen ein später veröffentlichtes Epoxy-Modell und einen übereinstimmenden Suchpräfix. Gleiche Vorschläge in unterschiedlichen Generationen erhalten unterschiedliche Schlüssel. Es bleiben native Suche, Suchentprellung und Ergebnis-Requests. Eine unabhängige Beobachtung der Serverantwort-Reihenfolge ist ausstehend.
- Der tatsächliche native Mediathek-Scope ist auswählbar. Der Mediatheks-Hint-Controller trägt in seiner Zeilenbindung keinen vergleichbaren Query-Präfix. Der spätere [Mediathek-Owner](p4-library-hints.md) bindet nachgewiesene Anfragen und Antworten über deren Originalobjekte. Das native Ergebnisrouting, Ergebnis-Shelves, separate Filter/Gruppierungen und Result-Unterseiten sind offen.

## Prüfstand

```sh
java --class-path "$APKEDITOR_JAR" tools/PatchSearchSuggestionOwner.java \
  "$SEARCH_CLASSES3" "$SEARCH_HINTS_CLASSES3"
python3 -B tools/verify_search_suggestions.py --build-tools "$ANDROID_BUILD_TOOLS" \
  "$SEARCH_CLASSES3" "$SEARCH_HINTS_CLASSES3"
bash tools/test-navigation.sh
bash tools/check-navigation-android.sh "$ANDROID_JAR" "$ANDROID_BUILD_TOOLS"
```

Die fünf gepinnten Hook-Stellen, ursprünglichen Verzweigungen und alle übrigen Methoden in `classes3.dex` wurden gegen den P4-Editor-Stand verglichen. Der JVM-Satz mit vier neuen Vorschlags-Graphfixtures sowie SDK-Kompilierung und D8 API 30 liefen erfolgreich. Der gemeinsame Fixture- und Gerätebetrieb bleiben getrennte Nachweise. Keine Daten zur tatsächlichen Suchanfrage werden protokolliert.
