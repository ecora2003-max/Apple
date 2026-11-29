# P4-Suchergebnisse · native Ergebniszeilen

Arbeitsstand zu NAV-008 und § 6.5. Die echte Ergebnisroute ist `Search2ResultsPagerFragment`. `J1()` löst aus dem ausgewählten nativen Pagerindex den tatsächlichen `Search2ResultsPageFragment` auf. Sein `SearchResultsEpoxyController` publiziert `Ea.g` und `Ea.n`. Native Row-Klicks und `Ea.c.i()` werden an ihren tatsächlichen Holdern gebunden. Die vorhandene Kategorieanbindung bleibt eigenständig.

Die Query-Grenze ist das native `SearchViewModel.setNewSearchTerm`. Alte Fokus- und Positionsaufträge werden bereits beim Wechsel invalidiert. Solange dem selben Pager keine neue Query-Provenienz zugewiesen werden kann, bleibt der jeweilige neue Query-Zustand bei der Originalbedienung. Die native Netzwerksuche und das Routing erhalten keine zusätzlichen Requests.

## Umgesetzter Teil

- Der Patch hängt nach `Search2ResultsPageFragment.onViewCreated → RecyclerView.setAdapter` (PC `0xbb`) und vor dem nativen Destroy-Lifecycle ein. Die tatsächlich zugewiesene Recycler-/Adapterinstanz und genau die von `Search2ResultsPagerFragment.J1()` gelieferte Seite müssen aktuell sein. Das Scope-Modell nutzt die bereits belegten nativen Kategorietabs und die tatsächlich vorhandenen eingebetteten Headeraktionen. Das originale Ergebnisfeld behält physisches Enter, native IME und Submit.
- `NativeResultPage` übernimmt die Reihenfolge des veröffentlichten Adaptermodells. `Ea.g` und `Ea.n` liefern `MediaEntity`, native Epoxy-ID und Adapterindex. Der aktuelle Holder muss Klasse, Modellsemantik, ID und Medienidentität bestätigen. OK verwendet den vorhandenen Originalklick. Die Kontextkante ist vom Titel getrennt und zeigt genau auf den belegten, tatsächlich verfügbaren `Ea.c.i()`-Button. Gemischte oder unbekannte Modelltypen sowie Lade-, Leer- und Fehlerzustände behalten die Originalbedienung.
- Die beiden statisch nachgewiesenen nativen `setNewSearchTerm`-Aufrufpfade sind die Eingabebestätigung in `SearchActivityBaseFragment.r1` und der Vorschlagsklick in `a.k0`. Die Route vergleicht den aktuellen ViewModel-Term und seine Version. A→B→A macht alte Resultatbindungen dauerhaft ungültig. Ein neu erzeugter nativer Ergebnis-Pager erhält die neue Instanz und Version. Für eine Queryänderung im weiterhin selben Pager übernimmt das Original.
- Down vom realen Tab führt zur ersten Zeile. Up vom ersten Ergebnis führt zur tatsächlich ausgewählten Kategorie, dann zum vorhandenen Eingabeheader. Kontextaktionen bleiben innerhalb der Titelordnung. Direkte Materialisierung nutzt den exakten Recyclerindex. Die Position nutzt `RowBottom`, den nativen Layoutabstand und tatsächliche Schutzgrenzen am Kopf und Miniplayer. Bei einer verlassenen und erneut sichtbaren Ergebnisroute versucht derselbe Pager, den unmittelbar vor dem Originalklick gespeicherten gültigen Ergebnisfokus wiederherzustellen.

## Prüfstand

```sh
java --class-path "$APKEDITOR_JAR" tools/PatchSearchResultBodyOwner.java \
  "$SEARCH_CATEGORIES_CLASSES3" "$SEARCH_BODY_CLASSES3"
python3 -B tools/verify_search_result_body.py --build-tools "$ANDROID_BUILD_TOOLS" \
  "$SEARCH_CATEGORIES_CLASSES3" "$SEARCH_BODY_CLASSES3"
bash tools/test-navigation.sh
bash tools/check-navigation-android.sh "$ANDROID_JAR" "$ANDROID_BUILD_TOOLS"
```

Die drei Zielmethoden, beibehaltenen Originalzweige und der übrige DEX-Disassembly-Digest einschließlich Atmos sind verifiziert. Die JVM-Prüfung deckt vier neue Szenarien ab, darunter Kategoriekanten, tatsächliche Adapterpositionen und A→B→A. Android-Kompilierung und D8 API 30 stehen für die Quellfassung zur Verfügung.

Gerätebelege für sichtbare Resultate nach Eingabe, Layoutanker, aufgelöste IME-Varianten, native Recycler-Fokus-/Scrollinteraktion und Rückkehr aus realen Result-Unterseiten stehen aus. Separate App-Varianten mit Shelves und noch nicht belegten Modellen bleiben bei ihrer Originalbedienung.
