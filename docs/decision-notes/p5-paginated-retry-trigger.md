# P5 · Retry im paginierten Künstlerraum

Der [Vertrag für die Stationszeile](p5-paginated-station.md) wurde getrennt auf dem unsignierten und dem signierten W19-Paket geprüft. Alle 27 Methoden stimmen auf beiden Paketen überein. Die APK-Signatur des TV-Pakets wurde mit Schema v3 bestätigt.

| W19-Paket | SHA-256 |
| --- | --- |
| Unsigned | `2af2a06b33810fe6060376586c50447a67e59bf55062ad788312e5043d8fdd76` |
| Signiert | `1f55b791c258b0f1fbf2c76bfb206963305d5b835097204df2a072de5096bab6` |

Die Pagingquelle kann bei einem Socket-Timeout im aktiven Fehlerpfad `FAIL_RETRY_SUGGESTED` publizieren. Der Raum-Observer führt diesen Zustand zu `showResponseErrorPage(true)`. Der gewöhnliche Fehler führt zu `false`, der Netzwerkfehler zu einer eigenen Oberfläche. Der Button-Listener wird auch für den verborgenen Fall installiert. Im XML hat der umgebende Frame zunächst keine GONE-Vorgabe. Erst die Ausführung von `q8.V3.l` setzt die native Sichtbarkeit anhand von BR 381. Der Fehlerzustand und der Registrierungszeitpunkt des Listeners reichen zusammen für eine Fokusübergabe noch nicht aus.

**Engster originaler Beobachtungspunkt.** In `W7.b.a` steht bei `0x2b`, direkt nach der Listenerinstallation und vor dem Überschreiben von `v4`, die Kombination aus konkretem DataBinding (`v4`), ursprünglichem Button (`v5`) und Listener (`v8`) zur Verfügung. Für den paginierten Raum muss der Listener exakt `common.fragment.a$b` sein und denselben `PaginatedPathRoomFragment` referenzieren. Das verwendete Fehlermodell kommt auch im Activity-Fehlerpfad vor. Hier lässt sich eine erwartete Bindung vormerken; die Fragmentmethode weist das Fehleroverlay erst nach der Rückkehr aus `W7.b.a` zu und hängt es bei `0x4a` ein.

Eine nachfolgende Integration kann erst an einem tatsächlichen Layout-/Pre-Draw-Ereignis einen Retry-Fokusplatz veröffentlichen. Erforderlich sind gleichzeitig:

- Die aktuelle Fragment-View, der exakt zugeordnete Button `binding.X`, der Binding-Root `binding.d` als gegenwärtige `fragment.errorPage` und ihr tatsächlicher Parent `fragment.rootView` stimmen nach Identität überein. Der über die native View-Hierarchie ermittelte Fragment-Owner `F.F(view)` muss derselbe sein. Die übergeordnete primäre Fragmentkette lässt sich über `F.P(fragment)` prüfen.
- Das Fragment ist aktiv und sichtbar im fokussierten TV-Hauptfenster. BR 381 (`binding.c0`) ist true, die Bindung meldet keine offene Aktualisierung (`V3.v()`), der tatsächlich gebundene Frame `V3.f0` ist VISIBLE und der ursprüngliche Button ist sichtbar, angehängt, aktiviert und fokussierbar. Die False-Variante bleibt auch während der ersten Layoutphase ausgeschlossen.
- Bei einer späteren Fokus- oder OK-Anfrage gelten dieselben Identitäts- und Sichtbarkeitsbedingungen erneut. Eine Aktivierung gehört nur zur bestätigten Eingabe auf dem tatsächlich fokussierten Button. Entfernung, Ersatz oder Fensterwechsel entwerten die frühere Bindung. Falls der native PagedList-Slot `fragment.g` fehlt, kann der ursprüngliche Reload keine aktuelle Datenquelle invalidieren.

Ein Companion-DEX allein erhält das native Tripel nicht. Der erforderliche Original-DEX2-Hook ist für W20 zurückgestellt. Auf einem aktiven privaten Raum fehlen die Beobachtungen des positiven und verborgenen Fehlerfalls über DataBinding und Pre-Draw, der bestätigte D-Pad-Eintritt sowie die einmalige Zustellung an den Originalbutton.

**Rückkehr zur Künstlerseite.** Die Error-View enthält keine Referenz auf die auslösende Künstler-Überschrift. Beim Ablösen seiner View entfernt `ArtistContentOwner` seinen Handle. Der Coordinator kann nur einen weiterhin registrierten Ursprung direkt wiederherstellen. Für eine verlässliche Rückkehr müssen bei der tatsächlichen See-All-Aktivierung der bestätigte Artist-Key, das konkrete Navigationsziel und der zugehörige Back-Stack-Eintrag zusammen erfasst werden. Nach Back braucht es die aktive, gegebenenfalls neu erzeugte Artist-View und denselben wieder gebundenen Key. Die wiederhergestellte Recyclerposition des Raums belegt diese Zuordnung nicht.

Lesende Reproduktion mit `tools/verify_artist_paginated_room.py BUILD_TOOLS classes2.dex classes3.dex` und `tools/verify_classic_room_retry_trigger.py BUILD_TOOLS classes.dex classes2.dex classes3.dex`.

## W20 · Diagnose der Registrierung

Am Stand `c0b602f` hat die optionale JVM-Gegenprobe zwei voneinander unabhängige Fälle reproduziert.

1. Ein realer Coordinator-Handle des modellierten Raums besitzt die Übergabe an die native Eingabe. Registriert sich das zeitversetzte Fehleroverlay über `registerContent`, bleibt der alte Handle registriert, verliert aber die Übergabe. Sein anschließender Freigabeversuch liefert `false`. Die Registrierung fügt vor `refresh()` den Inhalt hinzu und kann den bisherigen Handoff über `clearHandoff()` räumen.
2. Ein Toolbar-Control behält den einzigen bestätigten nativen Fokus. Nach `session.suspend()` ist `ownsInput(toolbar)` falsch, während `captureFocusedOrigin()` weiterhin einen Frame liefert. Ein solcher Frame belegt den Fokus, erteilt dem Overlay aber keine Freigabe zur Änderung des Eingabeeigentümers.

Eine sichere Veröffentlichung müsste auf demselben UI-Thread im Coordinator atomar prüfen, ob das Fenster die Navigation zulässt und ob ein fremder Handoff, ein Panel oder ein anderer aktiver Scope die Übernahme ausschließt. Bei Ablehnung müssten Handle, Fokus, Modell und ursprünglicher Handoff erhalten bleiben. Der Receipt besitzt den fremden Handle nicht. Seine Fenster-, Fragment-, Datenbindungs- und Sichtbarkeitsprüfungen beantworten die Eingabefrage nicht.

Für einen späteren Positivtest ist auch die vollständige sichtbare Elternkette Button → Frame → Fehlerseite → Fragment-View zu bestätigen. Der ursprüngliche PagedList-Slot muss noch zu derselben Fehlergeneration gehören. Geeignete Einstiege sind ein tatsächliches D-Pad vom bestätigten Toolbar-Control und ein bereits nativ auf dem Button liegender Fokus. Registrierung allein belegt keinen erfolgreichen Einstieg. Im laufenden W20 wurde kein Retry-Hook aufgenommen.

Reproduktion im Snapshot mit JDK 17 oder neuer unter Bash:

```sh
out=$(mktemp -d)
mapfile -d '' files < <(find navigation/src/main/java -name '*.java' -print0)
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:all,-options -Werror \
    -d "$out" "${files[@]}" navigation/src/test/java/tv/applemusic/navigation/WindowRouteCoordinatorTest.java
java -ea -cp "$out" tv.applemusic.navigation.WindowRouteCoordinatorTest --probe-classic-retry
```

Die beiden Fälle sind nur über dieses Argument aufrufbar. Der übliche Testlauf prüft die regulären Szenarien des Coordinators.
