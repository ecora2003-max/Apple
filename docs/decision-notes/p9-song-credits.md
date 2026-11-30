# P9 · Song-Credits, Mitwirkende und passive Zeilen

Der im Navigationsgraph unter `song_credits_fragment` deklarierte Typ ist `songcredits2.SongCreditsFragment`. Er rendert den geladenen Zustand mit Compose. Der separate Epoxy-Controller und die ähnlich benannte XML-Menüressource sind keine Belege für Fokusziele auf dieser Route. Für F06 entstehen zwei konkrete Prüffälle: Audio-Merkmale und Angaben zur KI-Nutzung haben im Modell weder Kurz- noch Langaktion, erhalten jedoch denselben aktivierten Compose-Klickmodifier wie Mitwirkende.

## Slots und originale Aktionen

`gb.p.a` trennt Laden, Fehler und Erfolg. Der geprüfte Fehlerzweig gibt den optionalen Retry-Callback als null weiter. Erst der Erfolgszweig erzeugt die LazyColumn mit eigenem Listenzustand. `gb.n.invoke` baut die Slots in dieser Reihenfolge auf:

1. Der erste Slot enthält den Kopf mit dem ursprünglichen Play-Callback.
2. Ein zweiter Slot mit eigenem Lyrics-Button entsteht nur bei gesetztem Flag des geladenen Zustands. Der zugehörige Handler prüft die vorliegenden Songdaten und übergibt das Stück an die native Lyrics-Navigation.
3. Jede Gruppe mit vorhandener, nichtleerer Eintragsliste erhält genau einen weiteren Slot. Die Überschrift, ein optionaler Beschreibungstext und sämtliche Kindzeilen liegen innerhalb dieses Slots. `gb.h.c` iteriert die ursprüngliche Liste in Modellreihenfolge. Leere Gruppen belegen keinen Slot. Der an den Gruppenrenderer übergebene Modellindex steigt trotzdem für jede Gruppe. Der an die Mitwirkenden-Callbacks übergebene Kindindex beginnt je Gruppe wieder bei null.

| Gerenderte Kindzeile | Kurzes OK | Langer Druck |
|---|---|---|
| Mitwirkende mit verknüpfter Künstler-Entität (`CreditArtist`) | Der Fragmenthandler übergibt die verknüpfte `MediaEntity` und den lokalen Zeilenindex an den nativen Mediencontroller. | Das native Menü bietet „Problem melden“ an. |
| Mitwirkende ohne verknüpfte Künstler-Entität | Der Fragmenthandler beendet den Aufruf. | Das Meldemenü bleibt verfügbar. |
| Audio-Merkmal (`AudioTrait`) oder Angabe zur KI-Nutzung (`AiTrait`) | Der native Wrapper kehrt ohne Aktion zurück. | Der Renderer erhält keinen Langdruckhandler. |

Die Zuordnung hängt von der tatsächlich gefüllten Künstlerbeziehung des Originalmodells ab. Der kurze Mitwirkendenpfad verpackt Navigationsmetadaten am Controller in einer neuen View. Diese Referenz identifiziert die ursprüngliche fokussierte Credits-Zeile nicht. Das Fragment deklariert keine eigene Wiederherstellung des Zeilenfokus nach Back. Rückkehr aus Künstlerseite, Lyrics und Meldemenü bleibt am Gerät zu prüfen.

## Konsequenz für die TV-Bindung

Die beiden passiven Varianten übergeben in `gb.h.c` null für beide Aktionsargumente. In `gb.h.a` wird selbst bei null ein parameterloser `Rb.M2`-Kurzcallback erzeugt. Variante 2 delegiert nur bei vorhandenem Originalcallback. Der Aufruf `K.S.d` wählt über seine Default-Maske 444 einen aktivierten kombinierten Klick-/Langdruckknoten. Ein Test auf Klickmodifier, sichtbaren Text, einen Wrapper oder eine verfügbare Künstler-Entität würde aktive und passive Fälle falsch einordnen.

Eine zukünftige Inhaltsbindung benötigt Gruppen-Slot und Kindidentität sowie die getrennte Prüfung von Kurz- und Langaktion. Ein auf TV ausgeführter Listenplatzwechsel muss innerhalb der richtigen Gruppe wieder auf dem tatsächlich materialisierten Kind enden. Die beiden Merkmalsvarianten gehören in die Lesefläche. Für die vorhandene Compose-Implementierung fehlt hier ein geprüfter, auf D-Pad-Eingaben begrenzter Anschluss, der nur passive Kindfoki unterbindet und das native Lese-/Accessibility-Verhalten erhält. Die Untersuchung ändert deshalb keinen Renderer.

Der Fragment-Getter liefert `activity_collection_page` (`0x7f0f0001`). `onOptionsItemSelected` behandelt `action_overflow` (`0x7f0a0081`) abhängig von den verfügbaren Songdaten. Im Erfolgszweig übergibt der Compose-Renderer seinen bestehenden Callback an die lokale Toolbar. Dessen Variante 9 ruft den Originalhandler mit genau dieser Overflow-ID auf. Die separate Datei `activity_song_credits.xml` enthält `action_more` (`0x7f0a007d`). Welche Aktionen der tatsächliche Host im jeweiligen Zustand sichtbar und fokussierbar zeigt, muss im Credits-Fenster geprüft werden.

## Nachweis

`tools/verify_song_credits_contract.py` vergleicht den lokalen TV-Kandidaten mit der SHA-256-gepinnten Original-`base.apk`. Berücksichtigt werden Navigationsgraph und Menüressourcen, das deklarierte Fragment, die Slot- und Zeilenrenderer, die Originalcallbacks und der gemeinsame Compose-Klickknoten. Der Vergleich berücksichtigt auch die rohen Switch-Zieltabellen der obfuskierten Callbackvarianten. Zwei Credits-Negativtests erkennen das Vertauschen bzw. Gleichsetzen der beiden gleich typisierten Callback-Felder und eine neue Tastenüberschreibung in vollständig geprüften Renderern. Drei synthetische Negativtests zum gemeinsamen DEX-Vergleich decken veränderte Sprungtabellen, unvollständige Methoden und Catch-Tabellen sowie geänderte Ressourcenvarianten ab.

```sh
python tools/test_picture_crop_contract.py
python tools/test_song_credits_contract.py
python tools/verify_song_credits_contract.py --build-tools "$ANDROID_BUILD_TOOLS" "$STOCK_BASE_APK" "$TV_APK"
```

Die statische Prüfung bestand auf W19 unsigned und auf der signierten W19-Datei. Der bisherige P7-Crop-Aufruf bestand nach Auslagerung des gemeinsamen Vergleichers ebenfalls auf der signierten W19-Datei. Reale D-Pad-Erreichbarkeit, Fokussichtbarkeit, exakter Rückfokus und Scrollposition sowie Fehler-, Konto- und Gerätevarianten sind offen. Es wurden keine Wiedergabe, Meldung oder andere Nutzeraktion ausgelöst.
