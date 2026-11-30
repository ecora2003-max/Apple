# Endbegrenzung in klassischen Charts und Chart-Räumen

## Entscheidung

Für Apple Music 7.0.0/1614 bleibt die Endbegrenzung auf diesen beiden Routen offen. Keiner der geprüften TV-Owner übernimmt bereits die fokussierte Chart-Titelzeile, ihren konkreten Modellabschnitt und die nächste echte Gruppe. Der gemeinsame Album-/Playlist-/Artist-Endanschlag benötigt genau diese Zuordnung. Eine pauschale Übernahme des letzten äußeren Recycler-Holders würde je nach Variante einen ganzen Carousel, einen Rastereintrag oder das Ende der gesamten Chartseite als Titelgruppenende behandeln.

## TopChartsFragment

- `TopChartsFragment$1.onChanged` verbindet den echten Adapter `Z6.d` mit `browse.p`. Dessen Konstruktor legt zuerst ein `CommonHeaderCollectionItem` und anschließend eine Quelle `browse.e` aus den `contentIds` und `children` des Root-`PageModule` an. `browse.e.getItemAtIndex` reicht das jeweilige native `CollectionItemView` weiter. Der native Eintrag kann seinerseits ein Modul mit Kindern sein.
- `browse.c.g` verzweigt für `PageModule` zu `kc.c.g`. Diese Funktion berücksichtigt Modulart, Kindinhalte und bei bestimmten Varianten `DisplayType.EXPANDED`. Der tatsächliche Layoutvertrag unterscheidet sich auch bei gleicher äußerer Modulposition. Beide Layoutressourcen `swiping_chart_a2_b` und `swiping_chart_expanded` bestehen aus Titel und `AbsolutePeekCarousel`. Die verschachtelten Recycler von `large_list_a` und `header_a_stacked_grid_a` besitzen eigene innere Itempositionen. `kc.c.b` kann beispielsweise für die Typen 322 und 391 `large_list_a` liefern.
- Der bereits instrumentierte Hook `Z6.d.l` bestätigt die Bindung des **äußeren** Adaptereintrags. `LibraryListOwner` akzeptiert ausschließlich die explizit registrierten Mediathek-Fragmente und deren Einzelquellen. Aus dem Chartmodul allein fehlen die eindeutige native Fokus-/Klickbindung des inneren Titels, die tatsächlich letzte Zeile der betroffenen Unterliste und der zugehörige Scrollcontainer.

## TopChartRoomFragment

- `TopChartRoomViewModel.getPageSectionDataSource(TopChartRoomResponse)` erzeugt `browse.q` mit genau einer `browse.e`-Quelle aus Root-`contentIds` und `contentItems`. `browse.q.getItemAtIndex` und `getItemCount` delegieren an diese Quelle. Die Genre-Links werden separat über `setChartGenreList` gehalten. Die typisierte `updateDataSourceWithNextPageData(TopChartRoomResponse)` kehrt unmittelbar zurück. Die letzte Position eines geladenen Raums belegt noch keinen Übergang von einer endlichen Titelgruppe zu einem unabhängigen Folgeblock.
- `BaseRoomFragment` bindet `Z6.e`. In der Verarbeitung einer neuen Quelle wählt es je nach Inhaltstyp und Tracklist-Darstellung einen vertikalen `LinearLayoutManager` oder einen `GridLayoutManager`. Im Raster stammt die Spannenzahl aus `t1()`, der Span-Lookup `room.c.f` delegiert an `x1()`. `Z6.e.y` bindet den Eintrag unter dem echten Adapterindex und liest bei einem gruppierten `PageModule` die Kind-IDs. Dieser Bindepfad identifiziert keine separate Folgegruppe hinter einer belegten letzten Trackzeile. Die letzte Zelle in einer visuellen Spalte liefert für die anderen Zellen keine Achsengrenze.

## Nachweis und nächster Schritt

Geprüft wurden Methodenkörper und Original-Layoutbäume der lokal hashgeprüften U22-APK (SHA-256 `883cf19a5a4178205fbbfd68b30d59a79aea5da0d1069023fd3429c05b2124ea`). Die Ressourcennamen stammen aus `aapt2 dump resources`, die inneren Widgettypen aus `aapt2 dump xmltree` für die vier genannten Layouts. Der frühere [Charts-/Room-Audit](p5-charts-rooms-audit.md) beschreibt Fragmentlebenszyklus und nativen Router.

Der nächste überprüfbare Kandidat ist ein auf einem TV wirklich ausgeliefertes `large_list_a`-Modul **vor** einem zweiten bedienbaren Modul. Den äußeren Modulschlüssel, die geordneten inneren Track-IDs, den gebundenen inneren Holder, dessen letzte echte Zeile und den scrollenden Recycler gemeinsam verifizieren. Für das Chart-Room-Raster zusätzlich den tatsächlich gewählten LayoutManager und die belegten Zellen derselben letzten **Zeile** nachweisen. Erst mit diesem Vertrag kann die Gruppe den gemeinsamen Endanschlag erhalten. Der echte Modell-/Fokusablauf und eine Philips-Aufzeichnung stehen aus.
