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
- Der native Handoff schützt die Vollbild-Panes vor einer gleichzeitig steuernden Hauptseite. Der Abschnitt zum Vollbild-Song-Pane dokumentiert die eigene Navigation und die noch nötige Abnahme.
- Queue: `NewPlayerQueueViewFragment` verwendet `NewPlayerQueueViewModel.getDataItems()` und einen eigenen Recycler-Adapter. Die Instanzidentität bei erneut vorkommenden Tracks, History-/Up-Next-/Autoplay-Grenzen und der Reorder-Vertrag müssen vor einer Bindung belegt werden.
- Lyrics und Video: `PlayerLyricsViewFragment` bzw. `FullScreenVideoActivity` sind unterschiedliche native Owner. Fokus/Playback-Zeile/Share-Auswahl, verfügbarer Skip oder Seek sowie Video-Control-Reveal benötigen eigene Laufzeit- und Modellhaken. Cast und Sleep Timer bleiben getrennte native Dialoge.
- N05, N34, F03–F06, M02–M07 und R02 am konkreten TV bzw. mit aktiver Wiedergabe, Konto, Cast-Ziel und realer Audioausgabe prüfen. Der statische Stand belegt keine Atmos- oder Wiedergabeausgabe.

## Vollbild-Song-Pane

**Status:** Separater nativer Owner mit statisch geprüftem DEX-Patch. Verifiziertes Verhalten beim laufenden TV-Player steht aus. Die ursprünglichen Queue- und Lyrics-Panes öffnen über die tatsächlich vorhandenen Tasten und behalten ihre native Steuerung.

- `SongPanelOwner` erhält den tatsächlichen `PlayerSongViewFragment`-Root und prüft dessen Parent-Fragment, originalen BottomSheet-Zustand 3 und sichtbaren Fragmentzustand. Er registriert den Song-Pane als eigene exklusive Fensterregion. Die Hauptseite erhält während des anliegenden Panes keine Eingabe. Play/Pause wird als Einstieg fokussiert. Hardware-Back folgt der ursprünglichen App. Verbergen, Einklappen und Destroy entfernen den Owner. Der Fensterkoordinator restauriert den erfassten Ursprung.
- `PlayerPanelNavigation` umfasst den nativen Video-Einstieg, tatsächliche Titel-/Artist-/Reaktions-/Favorit-/Mehr-Aktionen, originale Fortschrittskomponente, Prev/Play/Pause/Next und Lyrics/Audioausgabe/Queue. Die tatsächlichen `music_player`- bzw. `constraint_player_media_controls`-Controls liefern Android-Fokus und `performClick`. Statische Cast- und Statusbeschriftungen sowie nicht belegte Aktionen erzeugen keinen Fokuspunkt.
- `PlayerSeekBinding` liest das vom Pane geerbte Feld `player.fragment.l.c` (aktuelles natives Content-Objekt), `q8.ma.l0 → q8.t2.h0 → q8.qb.h0` (tatsächlich gerenderter Fortschrittscontroller) sowie aktuelle native Min-/Max-Werte. Der originale Listener `I2.c.onStopTrackingTouch()` ruft `b1.H0(seconds*1000,false)` auf. Dieser Handler ruft `J4.B.seekTo` auf und lässt den Wiedergabestart bei `false` unverändert. Jede Links-/Rechts-Änderung im aktivierten TV-Bearbeitungsmodus nutzt denselben Seek-Befehl. Schrittweite 5 Sekunden und bei gehaltenem Repeat nach 800 ms 15 Sekunden, Repeat-Drossel 200 ms. OK bestätigt die bereits ausgeführten Änderungen, Back beendet den Modus. Track-, Controller-, Range- und Fokuswechsel verwerfen einen noch aktiven Cursor. Der Fortschrittsbalken erhält eine separate native Tönung während der Bearbeitung.
- `PatchPlayerPanelOwner.java` und `verify_player_panel_owner.py` arbeiten auf der vorherigen `classes2.dex`, einschließlich Miniplayer-Hooks. Exakte Zielmethoden sind `PlayerSongViewFragment.onViewCreated` (PC 8), `onDestroyView` (PC 0), `onHiddenChanged` (PC 3), `PlayerMainFragment$i.b(View,float)` (PC 5) und `q8.u2.l()` (PC 0x52f nach originalen Unter-Renderern). Der Verifier vergleicht jede übrige Disassembly-Zeile sowie Originalinstruktionen, Branch- und Exception-Ziele in den Zielmethoden. Die Android-Geräteprüfung von Seek, Back und Rückkehr zum Pane ist offen.
- `PlayerPanelNavigationTest` prüft Play/Pause-Einstieg, vertikale Übergänge über den nativen Seek-Knoten, versteckte Aktionen und RTL. `NativeEditModeTest` enthält wiederverwendete Host-Szenarien zu Änderung, Exit und Invalidierung. Audioausgabe, Fokuskontrast und tatsächlich verfügbare Controls bleiben Gegenstand der TV-Abnahme.

### Nächste native Queue- und Lyrics-Anbindung

`NewPlayerQueueViewFragment.onViewCreated` beobachtet `NewPlayerQueueViewModel.getDataItems()`. Der Originalobserver `Dk.m0` übergibt an `Lea/a.x(List)`, soweit `player.x0` kein Drag-Signal hält. `Lea/a` ist ein ListAdapter. Die aktuelle Reihenfolge ist erst über dessen `w(index)` im übernommenen Modell bindbar, weil der vorherige Submit-Liste ein asynchroner Diff folgt. `Lea/a.l(RecyclerView$D,int)` richtet anklickbare Actions für History (`fa.d`) und Queue-Track (`fa.e`) in bestimmten Holdern ein. Für `fa.e` ist die native Eintragsidentität als `fa.e.b → z3.w.d → z3.y.J` mit Bundle-Schlüssel `com.apple.android.music.playback.metadata.ITEM_QUEUE_ID` belegt. Die History verwendet in `Lea/c` dagegen die Media-ID. Doppelte History-Einträge und tatsächliche Abschnitts-/Autoplay-Optionen müssen vor der vollständigen Integration geprüft werden.

Der Queue-Reorder-Pfad umfasst `Lea/a.A(IIZ)` und `player.x0`; vor einem TV-Bearbeitungsmodus muss die verbindliche Updater- und Commit-Sequenz pro Reorder-Grenze verifiziert werden. Die Queue- und Lyrics-Panes verbleiben bis dahin beim ursprünglichen Handler. Die Seek-Aktion des Song-Panes emuliert weder Drag-and-drop noch Lyrics-Zeilen-Scroll.
