# P5 · Native Charts und Räume

Bezug NAV-003, NAV-007 und Spezifikation § 7.3. Originalpfade statisch geprüft. Die hier beschriebenen Seiten haben noch keinen vollständigen Owner und keine Geräteabnahme.

## Klassische Charts

- `TopChartsFragment.onCreateView` (Klassen 2, 0xf6) bindet den echten `Z6.d`-Adapter an den ursprünglichen vertikalen Recycler. Erst der Modell-Observer `TopChartsFragment$1.onChanged` setzt den Adapter-Callback `browse.d` (0x3a), die echte Datenquelle `browse.p` (0x3c) und meldet das Modell an den Adapter (0x41). `onDestroyView` beendet den Fragment-View-Lebenszyklus.
- `browse.p` enthält einen statischen `CommonHeaderCollectionItem` und eine über `browse.e` gebildete Unterliste. `browse.e.getItemAtIndex` reicht tatsächliche `CollectionItemView`-Objekte durch. `browse.c` hat eigene Layout- und Modellzweige für `PageModule` und weitere Zeilentypen. Der gemeinsame `Z6.d`-Holder kann daher verschiedene Inhalte binden. Die positive lokale Mediathek-ID ist kein allgemeiner Charts-Vertrag. `BaseCollectionItemView.getPersistentId` liefert standardmäßig den numerischen Standardwert `0L`. Der Modellvertrag bietet zusätzlich das originale `getId()` für Store-Identitäten.
- Als nächster Binding-Schritt kommen die konkrete Chart-Modellmeldung und die bereits gepinnten Holder-/Recycle-Aufrufe von `Z6.d` infrage. Der Owner muss vor einer Übernahme die tatsächlichen klickbaren Layoutvarianten und verschachtelten Rollen am jeweiligen Modell nachweisen. Statische Titel bleiben aus dem Fokusgraphen.

## Chart-Raum und Path Room

- `TopChartRoomFragment` nutzt `BaseRoomFragment`. Dessen `onCreateView` (Klassen 3, 0x6d) setzt `Z6.e` und bindet über den originalen `BaseRoomViewModel` unterschiedliche LayoutManager. `BaseMediaApiRoomEpoxyController` existiert daneben für andere Räume. Sein Name belegt keine Epoxy-Anbindung für diesen Chart-Raum.
- Das tatsächliche Genre-Menü von `TopChartRoomFragment.onCreateOptionsMenu` baut die Einträge aus `TopChartRoomViewModel.getChartGenreList()`. Der ursprüngliche ausgewählte Zustand wird über `Link.getId()` verglichen und an das native Menümodell geschrieben. Vor einer Übernahme braucht der Menü-Owner die tatsächliche Oberfläche und den nativen Öffnungs-/Auswahllebenszyklus.
- `room2.PathRoomFragment.PageContent` ist eine eigenständige Compose-Route mit `PathRoomViewModel.getRoomUiStateFlow()`. `PathRoomFragment$b.invoke` (Klassen 3, 0x62) reicht den realen Zustandszweig und dessen Lockup-Factory an `RoomContent`. Dieser Pfad braucht eine eigene Abschnitts- und Klickregistrierung. Er hängt weder vom klassischen Chart-Adapter noch vom Namen eines Epoxy-Controllers ab.
- `RoomContent` unterscheidet `room2.b$b` mit Lade-Renderer `Rb.A1`, den Fehlerzustand `room2.b$a` mit leerem optionalem Callback in `Rb.c1.d` (0x9d) und `room2.b$c` mit den geladenen Inhaltszweigen `za.a/b/c` und `PathRoomFragment$c`. Die Nullprüfung in `Rb.c1.a` überspringt hier den Retry-Button. Der [Empfängernachweis](p5-artist-see-all-routes.md) beschreibt den Registerfluss. Die getrennten Raumvarianten bleiben offen, bis ihre Originalaktionen gebunden sind.
