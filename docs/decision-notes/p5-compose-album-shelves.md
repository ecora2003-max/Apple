# P5 Compose-Album · native verwandte Shelves

Stand App 7.0.0 / 1614, ARMv7. Fortsetzung des Compose-Album-Headers und seiner Paging-Tracks. Statisch integrierbarer Teilumfang von § 7.1 und N26–N28.

## Originaldeklaration und native Aktionen

`y7.p.invoke` ruft nach den Tracks und dem bedingten Footer die originale Related-Deklaration `O.d0` (Variante 2) des Albums auf. Der Patch liest `C7.a` in der tatsächlich deklarierten Reihenfolge. Jede nichtleere Gruppe belegt genau einen nativen LazyColumn-Slot mit Schlüssel `related:<key>`. Unbrauchbare Karten-IDs begrenzen den verwalteten Teil auf die davor liegenden Gruppen.

`x7.c` rendert dieselbe Originalentitätenliste über `Rb.K4.a`. Der Defaultmask `0x83cc` setzt für diese Variante eine Karte pro nativer Pagerseite. Der Hook am tatsächlich erzeugten `Rb.I4` bestätigt dies und übernimmt den Originalzustand `X.c`. `r7.e.a` bindet Karten an den Stock-CombinedClickable. Dessen Callback `r7.b` liefert Original-Liste, Kartenindex und den `collection2.fragment.m`-Callback mit der konkreten Fragmentinstanz. Native OK- und Langdruckereignisse verwenden die originale Karte. Der Titel erhält eine eigene Rolle, wenn das Originalmodell die Verlinkung vorsieht und `Rb.Z3.a` den echten `b9.f`-Aufruf im Originalwrapper `N5.P` rendert. Statische Titel werden mitgemessen.

Ein optionaler Footer kann vor dem verwandten Bereich klickbare Copyright-/Credit-Texte enthalten. Diese Footer-Variante ist am Originalmodell erkennbar. Die native Übergabe bewahrt dort die ursprüngliche Reihenfolge der noch nicht verwalteten Aktionen. Der separate Kontextknopf einer Trackzeile bleibt außerhalb dieses Patches.

## Fokus und Position

Der gemeinsame Detailgraph bindet letzte Trackzeile, optionales vollständiges Album, anklickbare Shelf-Überschriften und Karten in Originalreihenfolge. Abwärts ab der Überschrift führt zur gemerkten oder ersten verfügbaren Karte. Ein direkter Indexsprung in der äußeren LazyColumn und ggf. ein direkter horizontaler Sprung nutzen die beiden nativen Scrollzustände. Der Owner prüft aktuelle Compose-Platzierung und den exakten Original-Index und -Schlüssel des äußeren Items.

Der gemessene Outer-Eintrag beinhaltet Titel und Pager. Nach bestätigtem Fokus setzt `PositionPlanner.visualGroupBottom` die Gruppe mit dem originalen Editorial-Shelf-Gutter. Wenn das gesamte Item höher als der nutzbare Bereich ist, übernimmt das native Bring-into-view des tatsächlich fokussierten Controls. Die Pager-Positionierung richtet die gewählte Karte am natürlichen Seitenursprung aus. Richtungswechsel innerhalb derselben Gruppe lassen eine bereits geplante vertikale Bewegung weiterlaufen.

## Nachweise und Grenzen

- `tools/verify_compose_album_shelves.py` prüft vier exakt erlaubte Hook-Einfügungen auf der kombinierten Wave-9-Kette in `classes2.dex` und `classes3.dex`. Die New-Titel-Dekoration in `Rb.Z3.a` steht unverändert vor der zusätzlichen Album-Bindung. Originalinstruktionen und Sprungziele bleiben erhalten.
- `DetailNavigationTest` prüft Folgeaktion → verlinkter Titel → gemerkte Karte, gemeinsame Positionierung sowie den Wechsel zu und von einem statischen Shelf. Die Positionsfixtures prüfen den gemeinsamen Visual-Group-Anker. Android SDK und D8 API 30 kompiliert.
- Offen bleiben Geräte- und Accountprüfung, tatsächliche Scrollbewegung und Clipping im Player-Viewport, Fokusdarstellung, exakte Back-Position bei neu geladenen Daten sowie native Footer-Zwischenaktionen. Andere Album- und Künstler-Renderer benötigen eigene Verträge.
