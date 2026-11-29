# P5 Compose-Album · Header und Paging-Tracks

Stand App 7.0.0 / 1614, ARMv7. Statisch integrierbarer Teilumfang von § 7.1 und N22–N24. Der gemeinsame Fensterkoordinator und der bereits integrierte Legacy-Album-Owner bleiben getrennte Abhängigkeiten.

## Originalmodell und Fokus

`collection2.fragment.AlbumPageFragment` übergibt in `w1` das echte Header-Modell `B7.c`. Dessen Originalaktionen für Play, Shuffle und die bedingte Add-/Download-Taste erhalten in `v7.s.b` jeweils den Fokus-Modifier der konkreten Stock-Schaltfläche. `v7.E.invoke` dekoriert den tatsächlich verlinkten Künstlertext. `v7.F.b` erfasst den separaten Original-Callback für vorhandene redaktionelle Hinweise. Statische Titel erhalten keinen Fokuspunkt. Der Owner setzt den Einstieg erst nach Platzierung der echten Play-Aktion. Derselbe Fragment-Lifecycle kann die letzte exakt bestätigte Fokus-ID wiederherstellen. Das native Layout und die Laufzeitprüfung entscheiden, ob diese ID noch verfügbar ist.

`AlbumPageFragment.v1` liefert den nativen `U.P`-State, den ursprünglichen Track-Flow und die originale Event-Callbackinstanz. `y7.p.invoke` deklariert die Paging-Slots nach den tatsächlichen Header-Slots. `U.o.a → W.v0.b` bestimmt den Anfang des Trackintervalls. Der bereits vorliegende `T4.B`-Snapshot repräsentiert geladene Modelle und die Anzahl der Platzhalter. Der originale `LO4/F`-Callback des Key-Adapters liefert stabile Schlüssel für konkrete Trackmodelle `D7.p$b`. Disc-/Werküberschriften und Platzhalter behalten ihren nativen Index. Ausstehende Daten werden durch die Original-Paging-Implementierung geladen.

Der genaue Clickable-Einstieg `y7.E.f → K.S.d` bindet die jeweilige originale Zeile in beiden gerenderten Trackvarianten. Eine Identitätsprüfung koppelt das Originalereignis und das tatsächliche Zeilenmodell an die Paging-Deklaration. Der Owner übernimmt die native Enabled-Angabe der gerenderten Zeile. OK und Langdruck verwenden bei exakt bestätigtem Originalfokus den unveränderten nativen CombinedClickable. Die zusätzliche Kontextschaltfläche als eigenes Rechts-Ziel ist außerhalb dieses Teilumfangs.

`y7.p` deklariert `show_complete_album` optional hinter Trackintervall und bedingtem Footer. Der Hook in `collection2.fragment.p.invoke` bindet den Originalcallback am echten `u7.f`-Link. Der Owner nutzt den separaten Graphknoten hinter der letzten Trackzeile. Die restlichen Related-Shelves bleiben bedingt am nativen Down-Übergang erreichbar und benötigen eigene Deklarations-, Klick- und Layoutverträge.

## Position und Lifecycle

Die Navigation wählt im Modell einen einzelnen Originalschlüssel. Falls er noch nicht platziert ist, wird sein Index einmal über `U.P.k(index, 0)` realisiert. Aktuelle Compose-Koordinaten und das gemessene Index-/Key-Paar müssen übereinstimmen. Nach bestätigtem Fokus plant `PositionPlanner.rowBottom` die Track-Unterkante mit dem vorhandenen Gutter-Resourcewert `0x7f07012d` in den nativen LazyList-Grenzen. `U.P.e(delta)` begrenzt die tatsächliche Scrollbewegung. Eine veraltete oder ausbleibende Bindung endet nach einmaligem Timeout. Touch Exploration, Add-Music und ungeeignete Window-Hosts behalten ihren Originalpfad.

## Nachweise und offene Abnahme

- Vier JVM-Szenarien prüfen wirkliche Modellidentität, Indexversatz durch strukturelle Zeilen und doppelte Originalschlüssel. `tools/test-navigation.sh` führt sie neben den vorhandenen Detailgraph- und Positionstests aus.
- `tools/check-navigation-android.sh "$ANDROID_JAR" "$ANDROID_BUILD_TOOLS"` kompiliert den Companion mit Android SDK 35 und D8 für API 30.
- `tools/PatchComposeAlbumOwner.java` ändert ausschließlich gepinnte `classes2.dex`-Methoden. `tools/verify_compose_album_owner.py` verifiziert elf Hook-Einfügungen in acht Methoden auf Stock und dem kombinierten Wave-7-Vorgänger, einschließlich unveränderter Originalinstruktionen und Sprungziele. Eine erneute Anwendung wird ohne Ausgabe abgelehnt.
- Offen bleiben echter kontobasierter Play-Eintritt, Trackposition relativ zur Playerleiste, Fokusdarstellung, Back/Scrollposition zur ursprünglichen Karte, Kontextschaltfläche, bereits vorhandene Related-Shelves und die Auswirkung realer Paging-Wechsel. Die Prüfungen belegen die injizierten Bytecode-Verträge und das Modell. Eine Apple-Music-/Philips-Geräteabnahme liegt aus.
