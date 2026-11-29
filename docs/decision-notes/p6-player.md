# P6 · Miniplayer der Originalanwendung

**Status:** Android- und DEX-statisch geprüft. Abnahme des Miniplayers und weiterer Player-Panes auf einem TV mit aktiver Wiedergabe ausstehend. Soll §§ 4.3, 8.1 und 12, Abhängigkeiten NAV-002, NAV-003, NAV-004, NAV-009 und der gemeinsame WindowRouteCoordinator.

## Native Quelle und Reihenfolge

`PlayerMainFragment` besitzt das originale `fragment_player_main` einschließlich eingebundener `mini_player`-Ressource. `DataBinderMapperImpl` wählt `q8.X9`, `q8.Y9`, `q8.Z9` bzw. `q8.aa` für die vier Layoutvarianten. Jede implementiert das `q8.W9`-Binding und installiert die ursprünglichen Klickaktionen im gerenderten Layout. Die originale gemeinsame Aktion des Titel-/Artwork-Bereichs sitzt auf `mini_player_content`. Titel, Untertitel und Artwork-View bekommen keinen separaten Navigationsstopp.

| Native Layoutvariante | Reihenfolge von Start nach Ende |
|---|---|
| Basis | Titel/Artwork, Play/Pause, Weiter |
| w675dp | Zurück zum vorherigen Titel, Play/Pause, Weiter, Titel/Artwork, Mehr |
| w735dp | Shuffle, vorheriger Titel, Play/Pause, Weiter, Repeat, Titel/Artwork, Mehr |
| w830dp | Shuffle, vorheriger Titel, Play/Pause, Weiter, Repeat, Titel/Artwork, Mehr, Lyrics, Queue |

`MiniPlayerNavigation` bildet die XML-Constraints in stabilen Aktionsschlüsseln ab und spiegelt die physischen horizontalen Kanten im RTL-Layout. Primäre Einstiegsaktion ist Play/Pause. Wenn sie vorübergehend fehlt, folgt der erste verfügbare Originalknoten in deklarierter Lesereihenfolge. Die Zonenrückkehr und das Merken des Main-Knotens gehören zum gemeinsamen Koordinator. Ein reiner Trackwechsel ersetzt weder Schlüssel noch Fokusziel.

`MiniPlayerOwner` bindet ausschließlich die versionsgepinnten Original-Views unter `mini_player`. Verfügbarkeit verlangt die zusammengeklappte native BottomSheetBehavior (Zustand 4), ein sichtbares, aktiviertes Steuerelement und dessen tatsächlichen Klicklistener. Das Owner-Layout und der Renderabschluss melden Änderungen. Ausgeblendete UI (Zustand 5) entfernt die Down-Kante. Beim Öffnen, Übergang und im Vollbild übernimmt der genaue Bottom-Handle einen nativen Handoff für das Fenster. Beim Zusammenklappen endet der Handoff nach dem erneuten Abgleich. Nach dem Zustandswechsel kann der Owner sich noch einmal im folgenden Frame mit der bereits aktualisierten Original-View abgleichen. `topInWindow(Activity)` liefert die native sichtbare Leisten-Oberkante für die Content-Viewport-Berechnung.

Jedes Steuerelement verwendet tatsächlichen Android-Fokus und `performClick()` auf seiner ursprünglichen View nach bestätigtem Fokus. Die bestehende DataBinding-Weiterleitung an `b1` und die nativen Verfügbarkeits-, Auswahl-, Audio- und Wiedergabesignale bleiben erhalten. `PlayerFocusBackground` ergänzt die vorhandenen Drawable-Hintergründe um die lokale graue Form, erhält den Original-Ripple und legt die Hervorhebung für den Titel im vorhandenen Textbereich an. Tatsächlicher Fokus, Auswahl-/Wiedergabezeichnung und Originalaktion bleiben unabhängig. Fokuskontrast, benachbarte Abstände und Framework-Fokus auf dem Container hängen von der realen TV-Layoutvariante ab und sind Teil der Geräteabnahme.

## DEX-Hooks und Prüfnachweis

`tools/PatchMiniPlayerOwner.java` akzeptiert die unmittelbar vorherige `classes2.dex`. Geprüfte Einstiegspunkte:

- `PlayerMainFragment.onCreateView(LayoutInflater,ViewGroup,Bundle):View` am ursprünglichen PC `0x1a4`, sobald das originale Root-Binding und die BottomSheetBehavior vorliegen. Beide ursprünglichen Rückkehrpfade gelangen zum Bridge-Aufruf.
- `PlayerMainFragment.onDestroyView():void` am Einstieg, um den aktuellen View-/Focus-Owner eindeutig abzumelden.
- `PlayerMainFragment$i.c(View,int):void` nach dem originalen Owner-Feldzugriff bei `0x2`. Die BottomSheetBehavior hat ihren nativen Zustand an dieser Stelle gesetzt. Der Owner liest deren öffentliches int-Feld `n0`.
- `q8.a5.l():void` bei `0x167` im Fragment-DataBinding, sobald die originale Ausführung des untergeordneten `q8.W9`-Bindings beendet ist. Der Hook erhält genau den ursprünglichen Fragmentroot.

`tools/verify_mini_player_owner.py` prüft unveränderte Disassembly außerhalb der vier Methoden, exakte Hook-Instruktionen und Register sowie die ursprünglichen Instruktionen, Zweigziele und Exception-Tabellen. Insbesondere wird der langlebige Catch-all des ursprünglichen DataBinding-Renderers einschließlich des Bereichs um `monitor-exit` mit korrekten Adressen verglichen. Die Bindung wird am gepinnten APKEditor 1.4.9 einzeln überprüft, ohne den übrigen Build zu ersetzen.

- `bash tools/test-navigation.sh` mit 3 Miniplayer-Szenarien zu allen Breitenreihenfolgen, Verfügbarkeitswechsel und RTL.
- `bash tools/check-navigation-android.sh "$ANDROID_JAR" "$ANDROID_BUILD_TOOLS"` erfolgreich mit SDK 35 und D8 API 30.
- Originale `classes2.dex` aus dem bereits geprüften Pilot-Fixture gegen den Miniplayer-Patch mit dem eigenständigen Verifier verglichen. Alle vier Hook-Verträge und unveränderte übrige Disassembly bestanden.

## Ausstehende P6-Abnahme

- Der kompakte Titelbereich hat im Original einen Long-Click-Kontextpfad. Der gemeinsame OK-Kurzdruck-Dispatcher steuert zurzeit das Öffnen, sein Langdruck auf diesem Ziel ist ausstehend. Die originale Listener-Installation des Long-Click bleibt erhalten.
- Der native Handoff schützt den sichtbaren Vollbildplayer vor einer gleichzeitig steuernden Hauptseite. Eigene Vollbild-Aktionsgruppen, Fokusübergabe an Play/Pause, Pane-Rückkehr und Seek-Bearbeitung sind noch anzuschließen. Originale Lautstärke-/Fortschrittsziele und Medienhandler bleiben auf ihrer ursprünglichen Bedienung.
- Queue: `NewPlayerQueueViewFragment` verwendet `NewPlayerQueueViewModel.getDataItems()` und einen eigenen Recycler-Adapter. Die Instanzidentität bei erneut vorkommenden Tracks, History-/Up-Next-/Autoplay-Grenzen und der Reorder-Vertrag müssen vor einer Bindung belegt werden.
- Lyrics und Video: `PlayerLyricsViewFragment` bzw. `FullScreenVideoActivity` sind unterschiedliche native Owner. Fokus/Playback-Zeile/Share-Auswahl, verfügbarer Skip oder Seek sowie Video-Control-Reveal benötigen eigene Laufzeit- und Modellhaken. Cast und Sleep Timer bleiben getrennte native Dialoge.
- N05, N34, F03–F06, M02–M07 und R02 am konkreten TV bzw. mit aktiver Wiedergabe, Konto, Cast-Ziel und realer Audioausgabe prüfen. Der statische Stand belegt keine Atmos- oder Wiedergabeausgabe.
