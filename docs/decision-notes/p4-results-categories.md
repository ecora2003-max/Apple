# P4-Suchergebnisse · native Kategorien

Arbeitsstand zu § 6.5 und NAV-008. Der Ergebnis-Pager ist eine eigene Route. Seine Kategorien sind die tatsächlichen `z9/f`-Enums aus dem positionsindizierten nativen Adapter `Search2ResultsPagerFragment$a.n`. Die Tab-Ziele sind die über `TabLayout.h(int)` gebundenen Material-TabViews. Das Ergebnis-Suchfeld ist ein eigenes `CustomSearchView`. Der Abschnitt geht ohne Ersatz für dessen Original-IME und ohne Annahmen über Ergebnisgruppen vor.

## Umgesetzter Teil

- `SearchResultCategoryOwner` hängt nach der nativen ViewPager2-Zuweisung im `Search2ResultsPagerFragment` ein. Die vollständige kategorisierte Modellfolge muss mit dem tatsächlichen Pageradapter und genau einem gebundenen Material-`TabView` pro Adapterindex übereinstimmen. Kein Fokusziel wird anhand einer Beschriftung oder Bildschirmposition bestimmt.
- Die realen TabViews erhalten explizite native Links-/Rechts-Kanten ihrer Modellreihenfolge, abhängig von der Leserichtung. Am Rand bleibt der Fokus in der Gruppe. Die Auswahl und der Pagerwechsel erfolgen über den nativen TabView-Klick. Der Originalindikator zeigt die aktive Kategorie in Blau. Der native Fokus verändert weder Auswahl noch Suchanfrage.
- Wiederverwendete TabViews, geänderte Kategorien und Layoutwechsel werden neu gebunden. Geänderte View-IDs, Fokusflags, Kanten und Indikatorfarbe werden nur zurückgesetzt, während der Owner seine Werte noch besitzt. Nicht vollständig zuordenbare Layouts behalten die ursprüngliche Bedienung. Up, Down, Ergebniskarten, Original-IME und die Back-Aktion bleiben bei der App und beanspruchen hier keine neue Eingabezuständigkeit.

## Prüfung

```sh
java --class-path "$APKEDITOR_JAR" tools/PatchSearchResultCategoryOwner.java \
  "$SEARCH_HINTS_CLASSES3" "$SEARCH_CATEGORIES_CLASSES3"
python3 -B tools/verify_search_result_categories.py --build-tools "$ANDROID_BUILD_TOOLS" \
  "$SEARCH_HINTS_CLASSES3" "$SEARCH_CATEGORIES_CLASSES3"
bash tools/test-navigation.sh
bash tools/check-navigation-android.sh "$ANDROID_JAR" "$ANDROID_BUILD_TOOLS"
```

Die beiden DEX-Hooks, native Register und Sprungziele und der übrige Disassembly-Digest wurden erfolgreich verglichen. Native JVM-Modellprüfung für Reihenfolge, RTL, Randverhalten und widersprüchliche Modelle sowie SDK-Kompilierung und D8 API 30 bestanden. Gerätetest, Filter-/Kategorienwechsel und sichtbarer Indikator bleiben offen.

## Offene Ergebnisliste

`Search2ResultsPageFragment.onViewCreated` bindet den tatsächlichen Result-Recyclerview bei DEX-PC `0xbb`. Sein `SearchResultsEpoxyController` publiziert `Ea.g` und `Ea.n`, bewahrt die Kategorie `mSearchSectionType` und den Suchbegriff `mCurrentlySearchingTerm`. Die Originalzeile und ihre Kontextaktionen sind in `onModelBound` und den Holder-Callbacks gebunden. Die Listen benötigen noch getrennte Belege für die aktive Pagerkategorie, die aktuell publizierte Query, die jeweiligen Medienaktionen und Rückkehranker. Andere Resultatvarianten, Kontoabhängigkeiten, „Alle anzeigen“ und Unterseiten bleiben ebenfalls offen.
