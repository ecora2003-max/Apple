# P7 Mediathek-Unterseiten – native Listen und Raster

## Gebundene Routen

Der Owner gilt für den normalen Medieninhalt von `LibraryDetailsPageFragment` und `LibraryRecentlyAddedFragment` im TV-Fenster. `LibraryDetailsFragment` übergibt die Kategorie-Unterseiten an `LibraryDetailsPageFragment`. Das native `onCreateView` weist dort den `Z6.d`-Adapter zu. Die neue Bindung erfolgt bei `onViewCreated` nach Aufruf der Basisklasse und wird vor dem Original-`onDestroyView` gelöst. Die Tasten übernehmen weiterhin die gemeinsame Fenster- und Scope-Verwaltung.

- Der Adapter liefert den abgeschlossenen nativen Datenstand `Z6.f`. Unterstützt sind skalare `f9.b`-Quellen und `f9.d` mit echten nativen Abschnittseinträgen. Für Datenbankabfragen liefert `com.apple.android.medialibrary.results.l.i()` den geordneten Persistent-ID-Vektor. Der Owner erzeugt keine vollständigen Medienobjekte und startet keine Pagingabfrage, um Index oder Ziel zu finden. Für bereits vorhandene In-Memory-Daten liest er die passenden Originalmodelle.
- Die Positionen der Originalheader aus `U/T/W`, die optionale vorgelagerte Mediengruppe aus `k` und ihr natives Drei-Einträge-Schema bleiben bei absoluten Adapterindizes berücksichtigt. Statische Header und fehlende IDs erhalten keinen Fokus. Die gleiche Medien-ID in einem vorgelagerten Eintrag und in der regulären Liste hat zwei stabile Instanzschlüssel.
- Das echte Recycler-Layout liefert Zeilen- oder Rasterstruktur, Spaltenzahl und bei den geprüften Varianten den `GridLayoutManager`-Span-Lookup. `LibraryListLayout` bildet die daraus resultierenden vorhandenen Zeilen und Spalten einschließlich RTL. Der Fokus nach Ortung des Modellziels erfolgt direkt per Adapterindex und Original-`View`-Fokus.
- `Z6.d.l` meldet nach Aufruf von `y` den tatsächlichen Holder und ursprünglichen Bindungsindex. `Z6.d$b.A`, aktuelle Bindungsposition und der committete Modellschlüssel müssen zusammenpassen. Das erlaubt auch native Diff-Verschiebungen eines unverändert gebundenen Holders. Bereits vor dem Scope montierte Holder werden für den nativen Fokus über `RecyclerView.N(View)` und für ein bekanntes Modellziel über `RecyclerView.J(int)` direkt wiedergewonnen. Die Sichtbarkeit erfordert den angehängten, sichtbaren Recycler und das aktive, nicht verborgene Fragment. Es gibt keine Sichtfeldsuche. `Z6.d.A` meldet den Austausch der nativen Quelle. `Z6.d.s` löst die Bindung vor Recycling. OK ruft den vorhandenen Klick des bestätigten, weiterhin echten anklickbaren Controls auf. Medientitel, Wiedergabe- und Downloadzustand bleiben in den Original-Renderern.
- Die bekannte Listenzeile verwendet `RowBottom` mit dem nativen Abstand `default_padding`. Rasterkarten werden anhand des vorhandenen Artwork-Views `image` beziehungsweise `image_view` positioniert. Liegt kein gemessenes Artwork vor, gilt Sichtbarkeit der vorhandenen Karte. Scrollgrenzen bleiben beim originalen RecyclerView. Die Darstellung nutzt seine Schichten für Größenänderung und Dimmung.

## Grenzen

Gebundene Varianten hängen vom tatsächlich ausgelieferten skalaren Datentyp, dem Layoutmanager und den vorhandenen Klicksteuerungen ab. `f9.f`-Gruppenmodelle (mehrere Medienbindungen im selben Holder), Show-Unterseiten mit separatem Owner, unbekannte Layoutvarianten, fehlende Persistent-IDs und Bearbeitungs-/Mehrfachauswahlmodi bleiben außerhalb dieses ersten Adapters. Die native Sortierung, Filter- und Suchaktion wird nicht ersetzt. Eine vollständige TV-Fokusgruppe für die AppCompat-Aktionen und separate Zeilen-Kontextmenüs ist hier nicht eingebunden. Laufende Downloads, Speicherverwaltung, Kategorie-/Pin-Reorder, Playlist- und Coverbearbeitung liegen außerhalb dieses Proofs. Zugehörige UI-Abnahme erfordert den konkreten Gerätezustand und echte Daten.

## Prüfungen vom 29.11.2026

- `bash tools/test-navigation.sh` bestanden. `LibraryListLayoutTest` prüft fünf Szenarien zu nativen Abschnitts- und Medienindizes, statischen Zeilen, Spans, RTL, IDs bei Datenwechsel und fehlerhaften Quellmetadaten.
- Android-SDK-Kompilierung und D8 für API 30 über `tools/check-navigation-android.sh` bestanden.
- `PatchLibraryListOwner.java` und `verify_library_list_owner.py` gegen das private integrierte Wave-1-`classes2.dex` getestet. Sieben exakt gepinnte Aufrufe in sieben Methoden. Originalinstruktionen, Sprungziele und übrige DEX-Methoden unverändert. Eine zweite Anwendung wird abgelehnt. Stage-Eingang SHA-256 `82db49809bb3da05240106af6eb5fd1bbf7a907e0968461a0a0f9ad5fdc6343f`, Stage-Ausgang SHA-256 `8788549a260b62ade5f1083f8052db8ab71facf45f94cded57413f6efbf09bfb`.
- Die Geräteabnahme, insbesondere gefilterte und sortierte Varianten, echte Zeilenklicks, Fokusrückkehr, Abstände und Animationen, bleibt offen.

Bezug zu NAV-001, NAV-003 bis NAV-005, Spezifikation §9 sowie D01/D02.

## Geprüfte Anschlussstellen der Verwaltung

- Die moderne Hauptmediathek verwendet die Originalzustände `LIBRARY_EDIT_CATEGORIES` und `LIBRARY_EDIT_PINS`. Die Kategorieaktion `library3.J.invoke` mutiert den echten `LibrarySections.enabled`-Zustand. Die Drag-Callbacks `LibraryComposeContentFragment$i/$j` übersetzen die nativen LazyGrid-Indizes um die Originalheader und rufen `notifyHeadersChanged` beziehungsweise `notifyPinItemsChanged` auf. Die beiden sichtbaren Original-Fertigaktionen haben separate `Aa.C.f`-Callsites in `v1`. Eine TV-Bindung muss die echte Fertigaktion und den getrennten Umordnungsmodus gemeinsam berücksichtigen.
- `DownloadingFragment.loadDownloadingData` verbindet den Originaladapter `DownloadingFragment$b : Z6.d` mit `DownloadingViewModel.dataSourceMutableLiveData`. Die separate Dialogroute und die tatsächlichen zeilenlokalen Downloadaktionen benötigen einen eigenen Modal-/Control-Owner.
- `SelectPlaylistFragment` registriert den tatsächlichen `SelectPlaylistPageController` und nutzt separate Originaldatenquellen für vorgeschlagene, eigene und gesuchte Playlists. Header, Suche und der native Dialoglifecycle sind eigenständige Bindungsstellen.
